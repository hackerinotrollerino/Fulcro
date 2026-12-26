package io.github.hackerinotrollerino.fulcro.avvisi

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import io.github.hackerinotrollerino.fulcro.MainActivity
import io.github.hackerinotrollerino.fulcro.R
import io.github.hackerinotrollerino.fulcro.core.AppData
import io.github.hackerinotrollerino.fulcro.core.Drink
import io.github.hackerinotrollerino.fulcro.core.Water
import io.github.hackerinotrollerino.fulcro.core.WaterPlan
import io.github.hackerinotrollerino.fulcro.core.drink
import io.github.hackerinotrollerino.fulcro.fulcro
import io.github.hackerinotrollerino.fulcro.orologio.Guard
import io.github.hackerinotrollerino.fulcro.updates.Updater
import java.time.LocalDate
import kotlin.concurrent.thread
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

/**
 * Gli avvisi per bere, visti dal telefono. Di solito suona l'orologio, che fa gli stessi conti per suo conto;
 * il telefono tiene la stessa sveglia e parla solo se l'orologio non c'è, è lontano o non ha il permesso di avvisare.
 */
object WaterNudges {
    internal const val FIRE = "fulcro.BEVI"
    internal const val DRUNK = "fulcro.BEVUTO"
    internal const val LATER = "fulcro.BEVI_DOPO"
    internal const val ML = "ml"
    /** L'ora dell'avviso di prima, se anche quello va segnato. */
    internal const val BEFORE = "prima"
    private const val ID = 9
    private const val CHANNEL = "acqua"
    private const val BUSY = 10 * 60_000L
    private const val TAG = "Acqua"

    private fun prefs(context: Context) = context.getSharedPreferences("acqua", Context.MODE_PRIVATE)
    /** Un'ora nel futuro vuol dire che l'orologio di sistema è tornato indietro: non deve far tacere tutto fino ad allora. */
    private fun ring(context: Context) = prefs(context).getLong("avviso", 0).takeIf { it <= System.currentTimeMillis() } ?: 0
    private fun later(context: Context) = prefs(context).getLong("rimandato", 0).takeIf { it <= System.currentTimeMillis() + WaterPlan.LATER } ?: 0
    /** Vero se l'ultimo avviso è comparso qui e non sull'orologio: solo allora il silenzio può valere come risposta. */
    private fun shown(context: Context) = prefs(context).getBoolean("mostrato", false)

    fun plan(d: AppData): WaterPlan = Water.plan(d, LocalDate.now())

    /** Quando arriverà il prossimo avviso, da qui o dall'orologio. */
    fun next(context: Context, plan: WaterPlan, now: Long = System.currentTimeMillis()): Long? = plan.next(now, ring(context), later(context))

    /** I dati sono cambiati: l'orologio lo deve sapere, la sveglia si sposta e un avviso ormai inutile sparisce. */
    fun changed(context: Context, d: AppData) {
        val plan = plan(d)
        context.fulcro.water.publish(plan)
        schedule(context, plan)
        val answered = (plan.drinks.lastOrNull()?.at ?: 0) >= ring(context)
        if (answered || !plan.on || plan.goal(LocalDate.now()) <= plan.drunk(LocalDate.now())) NotificationManagerCompat.from(context).cancel(ID)
        WaterWidget.refresh(context, plan)
    }

    private fun schedule(context: Context, plan: WaterPlan, atLeast: Long = 0) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val alarm = send(context, FIRE, 0)
        val at = plan.wake(System.currentTimeMillis(), ring(context), later(context)) ?: return alarms.cancel(alarm)
        Nudges.ring(alarms, maxOf(at, atLeast), alarm)
    }

    private fun send(context: Context, action: String, code: Int, fill: Intent.() -> Unit = {}) = PendingIntent.getBroadcast(
        context, code, Intent(context, WaterReceiver::class.java).setAction(action).apply(fill), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** Quello che si tocca nel widget e nella notifica. */
    fun drunk(context: Context, code: Int, ml: Int, before: Long = 0) = send(context, DRUNK, code) { putExtra(ML, ml).putExtra(BEFORE, before) }

    /** La sveglia è suonata: se è davvero il momento, avvisa chi può farlo meglio. */
    internal suspend fun fire(context: Context) {
        val now = System.currentTimeMillis()
        val app = context.fulcro
        val quiet = if (shown(context)) plan(app.diary.data).silent(now, ring(context), later(context)) else null
        if (quiet != null) record(context, listOf(quiet))
        val plan = plan(app.diary.data)
        // Durante la sessione ci sono già i sorsi nei recuperi.
        if (Updater.busy) return schedule(context, plan, now + BUSY)
        if (plan.due(now, ring(context), later(context))) {
            val guard = app.water.look()
            val before = ring(context).takeIf { shown(context) && !plan.auto && plan.missed(now, it, later(context)) } ?: 0
            if (guard != Guard.OROLOGIO) show(context, plan, before, local = guard == Guard.LONTANO)
            prefs(context).edit(commit = true) { putLong("avviso", now); putBoolean("mostrato", guard != Guard.OROLOGIO) }
        }
        app.water.publish(plan)
        schedule(context, plan)
    }

    /**
     * L'orologio ha cambiato idea. Se si è tirato indietro proprio adesso (è in carica, o gli hanno tolto il permesso)
     * l'avviso appena lasciato a lui è caduto nel vuoto: lo dà il telefono.
     */
    internal suspend fun takeOver(context: Context) {
        val app = context.fulcro
        val now = System.currentTimeMillis()
        val ring = ring(context)
        val plan = plan(app.diary.data)
        if (app.water.look() != Guard.TELEFONO || shown(context) || Updater.busy || now - ring > BUSY || !plan.on || !plan.missed(now, ring, later(context))) return
        if (plan.drunk(LocalDate.now()) >= plan.goal(LocalDate.now())) return
        show(context, plan, 0, local = false)
        prefs(context).edit(commit = true) { putBoolean("mostrato", true) }
    }

    internal suspend fun record(context: Context, drinks: List<Drink>) {
        val app = context.fulcro
        withContext(Dispatchers.Main) {
            app.diary.update { d -> drinks.fold(d) { all, one -> all.drink(one.at, one.ml) } }
            app.sendWater()
        }
        app.diary.settled()
    }

    internal fun postpone(context: Context) {
        NotificationManagerCompat.from(context).cancel(ID)
        prefs(context).edit(commit = true) { putLong("rimandato", System.currentTimeMillis() + WaterPlan.LATER) }
        schedule(context, plan(context.fulcro.diary.data))
    }

    /** [local]: l'orologio c'è ma è lontano, e avviserà da solo: la notifica non deve raggiungerlo una seconda volta quando torna. */
    @SuppressLint("MissingPermission")
    private fun show(context: Context, plan: WaterPlan, before: Long, local: Boolean) {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val now = System.currentTimeMillis()
        val call = plan.call(now)
        val text = call.text + if (plan.auto) " Se bevi non serve toccare niente." else ""
        val manager = NotificationManagerCompat.from(context)
        manager.createNotificationChannel(NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_DEFAULT).setName("Quando bere").build())
        val open = PendingIntent.getActivity(context, 9, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(MainActivity.ACQUA, true), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val b = NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_goccia).setColor(context.getColor(android.R.color.system_accent1_600))
            .setContentTitle(call.title).setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_REMINDER).setAutoCancel(true).setLocalOnly(local).setContentIntent(open)
            // Un avviso vecchio di ore non serve più a nessuno.
            .setTimeoutAfter(((plan.next(now + 1, now) ?: 0) - now).coerceAtLeast(30 * 60_000L))
            .addAction(0, "Bevuto", drunk(context, 1, call.ml))
        if (before > 0) b.addAction(0, "Bevuti 2", drunk(context, 2, call.ml, before))
        b.addAction(0, "Più tardi", send(context, LATER, 3))
        manager.notify(ID, b.build())
        Log.i(TAG, "Avviso ${call.moment}")
    }
}

/** La sveglia e i tasti dell'acqua. Riavvio, aggiornamento e cambio d'ora rimettono tutto a posto. */
class WaterReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val pending = goAsync()
        thread {
            try {
                runBlocking {
                    when (intent.action) {
                        WaterNudges.FIRE -> WaterNudges.fire(app)
                        WaterNudges.LATER -> WaterNudges.postpone(app)
                        WaterNudges.DRUNK -> {
                            val ml = intent.getIntExtra(WaterNudges.ML, 0)
                            val before = intent.getLongExtra(WaterNudges.BEFORE, 0)
                            if (ml > 0) WaterNudges.record(app, listOfNotNull(Drink(before, ml).takeIf { before > 0 }, Drink(System.currentTimeMillis(), ml)))
                        }
                        else -> WaterNudges.changed(app, app.fulcro.diary.data)
                    }
                }
            } catch (e: Exception) {
                Log.e("Acqua", "Avviso non riuscito", e)
            } finally {
                pending.finish()
            }
        }
    }
}
