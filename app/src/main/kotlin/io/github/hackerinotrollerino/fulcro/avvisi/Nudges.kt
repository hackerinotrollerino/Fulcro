package io.github.hackerinotrollerino.fulcro.avvisi

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import io.github.hackerinotrollerino.fulcro.MainActivity
import io.github.hackerinotrollerino.fulcro.R
import io.github.hackerinotrollerino.fulcro.core.AppData
import io.github.hackerinotrollerino.fulcro.core.Nudge
import io.github.hackerinotrollerino.fulcro.core.NudgeKind
import io.github.hackerinotrollerino.fulcro.core.Reminders
import io.github.hackerinotrollerino.fulcro.fulcro
import io.github.hackerinotrollerino.fulcro.updates.Updater
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlin.concurrent.thread

/** I promemoria: una sveglia alla volta, quella del prossimo avviso. Se avvisare davvero si decide in quel momento, con i dati di allora. */
object Nudges {
    /** Quanti minuti deve durare la sessione aperta dal tasto della notifica. */
    const val MINUTES = "minuti"
    internal const val KIND = "tipo"
    internal const val LATE = "rimandato"
    /** La porta da cui si entra con i minuti già scelti: non è esportata, così solo Fulcro può far partire una sessione. */
    const val ENTRANCE = "io.github.hackerinotrollerino.fulcro.Inizia"
    internal const val FIRE = "fulcro.AVVISA"
    internal const val LATER = "fulcro.PIU_TARDI"
    private const val ID = 7
    private const val ID_RECAP = 8
    private const val HOUR = 3_600_000L
    private const val TAG = "Fulcro"

    fun allowed(context: Context) = NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** Prepara la sveglia del prossimo avviso, al posto di quella di prima. */
    fun schedule(context: Context, d: AppData) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val (at, kind) = Reminders.next(d, LocalDateTime.now()) ?: return alarms.cancel(alarm(context, NudgeKind.PROMEMORIA, 0))
        ring(alarms, at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), alarm(context, kind, 0))
    }

    internal fun ring(alarms: AlarmManager, at: Long, alarm: PendingIntent) =
        if (alarms.canScheduleExactAlarms()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm) else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm)

    internal fun later(context: Context) {
        clear(context)
        ring(context.getSystemService(AlarmManager::class.java), System.currentTimeMillis() + HOUR, alarm(context, NudgeKind.PROMEMORIA, 1))
    }

    fun clear(context: Context) = NotificationManagerCompat.from(context).run { cancel(ID); cancel(ID_RECAP) }

    /** [code] 1: la sveglia di "Fra un'ora". */
    private fun alarm(context: Context, kind: NudgeKind, code: Int) = PendingIntent.getBroadcast(
        context, code, Intent(context, NudgeReceiver::class.java).setAction(FIRE).putExtra(KIND, kind.name).putExtra(LATE, code == 1), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** Avvisa, se c'è un motivo: non mentre l'app è aperta, e di notte solo se l'ora l'ha scelta l'utente. */
    internal fun fire(context: Context, d: AppData, kind: NudgeKind, later: Boolean) {
        if (Updater.visible || Updater.busy || Reminders.muted(d, kind, LocalTime.now(), later)) return
        Reminders.message(d, LocalDate.now(), kind)?.let { show(context, it) }
    }

    @SuppressLint("MissingPermission")
    private fun show(context: Context, n: Nudge) {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val recap = n.kind == NudgeKind.RIEPILOGO
        val channel = if (recap) "riepilogo" else "promemoria"
        val manager = NotificationManagerCompat.from(context)
        manager.createNotificationChannel(NotificationChannelCompat.Builder(channel, if (recap) NotificationManagerCompat.IMPORTANCE_LOW else NotificationManagerCompat.IMPORTANCE_DEFAULT)
            .setName(if (recap) "Riepilogo della settimana" else "Promemoria per allenarti").build())
        fun open(minutes: Int) = PendingIntent.getActivity(context, if (minutes > 0) 1 else 0,
            Intent().setClassName(context, if (minutes > 0) ENTRANCE else MainActivity::class.java.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP).putExtra(MINUTES, minutes),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val b = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_avviso).setColor(context.getColor(android.R.color.system_accent1_600)).setLargeIcon(badge(context, n.value))
            .setContentTitle(n.title).setContentText(n.text).setStyle(NotificationCompat.BigTextStyle().bigText(n.text))
            .setCategory(NotificationCompat.CATEGORY_REMINDER).setAutoCancel(true).setContentIntent(open(0))
        if (n.minutes > 0) {
            b.addAction(0, "Inizia", open(n.minutes))
            if (n.kind == NudgeKind.PROMEMORIA) b.addAction(0, "Fra un'ora",
                PendingIntent.getBroadcast(context, 2, Intent(context, NudgeReceiver::class.java).setAction(LATER), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        }
        manager.notify(if (recap) ID_RECAP else ID, b.build())
        Log.i(TAG, "Avviso ${n.kind}")
    }

    /** L'anello della salute, disegnato per la notifica con i colori del telefono. */
    private fun badge(context: Context, value: Int): Bitmap {
        val size = 192
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = context.getColor(android.R.color.system_accent1_50)
        c.drawCircle(size / 2f, size / 2f, size / 2f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 17f
        paint.strokeCap = Paint.Cap.ROUND
        val box = RectF(24f, 24f, size - 24f, size - 24f)
        paint.color = context.getColor(android.R.color.system_accent1_200)
        c.drawArc(box, 0f, 360f, false, paint)
        paint.color = context.getColor(android.R.color.system_accent1_600)
        if (value > 0) c.drawArc(box, -90f, 3.6f * value, false, paint)
        paint.style = Paint.Style.FILL
        paint.color = context.getColor(android.R.color.system_accent1_900)
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.create(Typeface.DEFAULT, 700, false)
        paint.textSize = 66f
        c.drawText("$value", size / 2f, size / 2f - (paint.ascent() + paint.descent()) / 2, paint)
        return out
    }
}

/** Suona all'ora giusta. Riceve anche riavvio, aggiornamento e cambio d'ora, che cancellano o spostano le sveglie. */
class NudgeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val pending = goAsync()
        thread {
            try {
                val d = app.fulcro.diary.data
                when (intent.action) {
                    Nudges.FIRE -> Nudges.fire(app, d, runCatching { NudgeKind.valueOf(intent.getStringExtra(Nudges.KIND)!!) }.getOrDefault(NudgeKind.PROMEMORIA), intent.getBooleanExtra(Nudges.LATE, false))
                    Nudges.LATER -> Nudges.later(app)
                }
                Nudges.schedule(app, d)
            } catch (e: Exception) {
                Log.e("Fulcro", "Avviso non riuscito", e)
            } finally {
                pending.finish()
            }
        }
    }
}
