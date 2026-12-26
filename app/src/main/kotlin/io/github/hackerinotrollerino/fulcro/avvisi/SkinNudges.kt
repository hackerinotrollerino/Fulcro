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
import io.github.hackerinotrollerino.fulcro.core.Skin
import io.github.hackerinotrollerino.fulcro.core.SkinCall
import io.github.hackerinotrollerino.fulcro.core.SkinMoment
import io.github.hackerinotrollerino.fulcro.core.skinRoutine
import io.github.hackerinotrollerino.fulcro.fulcro
import io.github.hackerinotrollerino.fulcro.updates.Updater
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.concurrent.thread
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

/**
 * Gli avvisi della cura della pelle: al massimo uno la mattina e uno la sera, e solo se la routine manca ancora.
 * Li dà il telefono; Android li porta anche al polso, con gli stessi tasti.
 */
object SkinNudges {
    internal const val FIRE = "fulcro.PELLE"
    internal const val DONE = "fulcro.PELLE_FATTA"
    internal const val LATER = "fulcro.PELLE_DOPO"
    internal const val MOMENT = "momento"
    /** Il giorno della routine: "Fatto" può arrivare dopo mezzanotte. */
    internal const val DAY = "giorno"
    /** Una sveglia rimandata: suona anche se per oggi un avviso c'è già stato. */
    internal const val AGAIN = "ancora"
    private const val ID = 10
    private const val CHANNEL = "pelle"
    private const val WAIT = 45 * 60_000L
    private const val BUSY = 15 * 60_000L
    /** Un avviso vecchio di ore non serve più a nessuno. */
    private const val STALE = 4 * 3_600_000L

    private fun prefs(context: Context) = context.getSharedPreferences("pelle", Context.MODE_PRIVATE)

    /** I dati sono cambiati: la sveglia si sposta, e un avviso ormai inutile sparisce. */
    fun changed(context: Context, d: AppData) {
        val now = LocalDateTime.now()
        val alarms = context.getSystemService(AlarmManager::class.java)
        val next = Skin.next(d, now)
        if (next == null) alarms.cancel(send(context, FIRE, 0, SkinMoment.SERA, Skin.day(now)))
        else Nudges.ring(alarms, next.first.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), send(context, FIRE, 0, next.second, Skin.day(next.first)))
        val shown = prefs(context).getString("avviso", null)
        if (!d.skin.on || SkinMoment.entries.any { Skin.kept(d, Skin.day(now), it) && shown == name(Skin.day(now), it) }) clear(context)
    }

    private fun name(day: LocalDate, moment: SkinMoment) = "$day ${moment.name}"

    internal fun clear(context: Context) = NotificationManagerCompat.from(context).cancel(ID)

    private fun send(context: Context, action: String, code: Int, moment: SkinMoment, day: LocalDate) = PendingIntent.getBroadcast(
        context, code, Intent(context, SkinReceiver::class.java).setAction(action).putExtra(MOMENT, moment.name).putExtra(DAY, day.toEpochDay()).putExtra(AGAIN, code == 1),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    internal fun postpone(context: Context, moment: SkinMoment, day: LocalDate, by: Long = WAIT) {
        clear(context)
        Nudges.ring(context.getSystemService(AlarmManager::class.java), System.currentTimeMillis() + by, send(context, FIRE, 1, moment, day))
    }

    internal fun fire(context: Context, d: AppData, moment: SkinMoment, day: LocalDate, again: Boolean) {
        // L'ora segue il risveglio e può spostarsi in avanti: lo stesso avviso non deve arrivare due volte.
        if (Updater.visible || !again && prefs(context).getString("avviso", null) == name(day, moment)) return
        val call = Skin.call(d, day, moment) ?: return
        if (Updater.busy) return postpone(context, moment, day, BUSY)
        show(context, call, day)
        prefs(context).edit(commit = true) { putString("avviso", name(day, moment)) }
    }

    internal suspend fun record(context: Context, moment: SkinMoment, day: LocalDate) {
        clear(context)
        withContext(Dispatchers.Main) { context.fulcro.diary.update { it.skinRoutine(day, moment) } }
        context.fulcro.diary.settled()
    }

    @SuppressLint("MissingPermission")
    private fun show(context: Context, call: SkinCall, day: LocalDate) {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = NotificationManagerCompat.from(context)
        manager.createNotificationChannel(NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_DEFAULT).setName("Cura della pelle").build())
        val open = PendingIntent.getActivity(context, 10, Intent(context, MainActivity::class.java).setAction(MainActivity.APRI_PELLE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(MainActivity.PELLE, true), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        manager.notify(ID, NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_cura).setColor(context.getColor(android.R.color.system_accent1_600))
            .setContentTitle(call.title).setContentText(call.text).setStyle(NotificationCompat.BigTextStyle().bigText(call.text))
            .setCategory(NotificationCompat.CATEGORY_REMINDER).setAutoCancel(true).setContentIntent(open).setTimeoutAfter(STALE)
            .addAction(0, "Fatto", send(context, DONE, 2, call.moment, day)).addAction(0, "Più tardi", send(context, LATER, 3, call.moment, day)).build())
        Log.i("Pelle", "Avviso ${call.moment}")
    }
}

/** La sveglia e i tasti della cura della pelle. Riavvio, aggiornamento e cambio d'ora rimettono tutto a posto. */
class SkinReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val pending = goAsync()
        thread {
            try {
                val moment = runCatching { SkinMoment.valueOf(intent.getStringExtra(SkinNudges.MOMENT)!!) }.getOrNull()
                val day = LocalDate.ofEpochDay(intent.getLongExtra(SkinNudges.DAY, LocalDate.now().toEpochDay()))
                if (moment != null) when (intent.action) {
                    SkinNudges.FIRE -> SkinNudges.fire(app, app.fulcro.diary.data, moment, day, intent.getBooleanExtra(SkinNudges.AGAIN, false))
                    SkinNudges.LATER -> SkinNudges.postpone(app, moment, day)
                    SkinNudges.DONE -> runBlocking { SkinNudges.record(app, moment, day) }
                }
                SkinNudges.changed(app, app.fulcro.diary.data)
            } catch (e: Exception) {
                Log.e("Pelle", "Avviso non riuscito", e)
            } finally {
                pending.finish()
            }
        }
    }
}
