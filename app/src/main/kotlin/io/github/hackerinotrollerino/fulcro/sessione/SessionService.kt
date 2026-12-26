package io.github.hackerinotrollerino.fulcro.sessione

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.hackerinotrollerino.fulcro.MainActivity
import io.github.hackerinotrollerino.fulcro.R
import io.github.hackerinotrollerino.fulcro.core.Command
import io.github.hackerinotrollerino.fulcro.core.Phase
import io.github.hackerinotrollerino.fulcro.core.WatchView
import io.github.hackerinotrollerino.fulcro.fulcro

/**
 * Tiene viva la sessione quando si passa a un'altra app o si spegne lo schermo: senza, Android congela Fulcro dopo circa un minuto,
 * e con lui timer, voce e controllo del battito. La sessione vera sta in [Workout]: qui ci sono solo la notifica e i suoi tasti.
 */
class SessionService : Service() {
    private val wake by lazy { getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "fulcro:sessione").apply { setReferenceCounted(false) } }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        running = this
        val workout = fulcro.workout
        when (intent?.action) {
            NEXT -> workout.command(Command.AVANTI)
            PAUSE -> workout.pause()
        }
        // Android pretende la notifica anche se nel frattempo la sessione è finita.
        val view = workout.view()
        runCatching { ServiceCompat.startForeground(this, ID, notification(this, view), ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH) }
            .onFailure { Log.w(TAG, "Servizio non avviato", it); stopSelf() }
        if (view == null || !wanted) stopSelf() else keepAwake(workout.counting)
        return START_NOT_STICKY
    }

    /** Il processore resta sveglio solo mentre c'è qualcosa da contare. Con un tetto, per sicurezza. */
    private fun keepAwake(counting: Boolean) {
        if (counting) wake.acquire(30 * 60_000L) else if (wake.isHeld) wake.release()
    }

    /** L'app è stata tolta dalle recenti: la sessione si mette da parte e si ritrova alla prossima apertura. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        fulcro.workout.putAside()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        if (running === this) running = null
        if (wake.isHeld) wake.release()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val TAG = "Fulcro"
        /** Diverso da tutti gli altri avvisi dell'app: con lo stesso numero la sessione cancellerebbe quello dell'acqua. */
        private const val ID = 12
        private const val CHANNEL = "sessione"
        private const val NEXT = "fulcro.AVANTI"
        private const val PAUSE = "fulcro.PAUSA"
        private var running: SessionService? = null
        /** Falso se la sessione è finita prima che il servizio facesse in tempo a partire. */
        private var wanted = false

        fun show(context: Context, view: WatchView, counting: Boolean) {
            wanted = true
            val service = running
            if (service == null) return runCatching { ContextCompat.startForegroundService(context, Intent(context, SessionService::class.java)) }
                .onFailure { Log.w(TAG, "Servizio non avviato", it) }.let { }
            service.keepAwake(counting)
            if (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
                NotificationManagerCompat.from(context).notify(ID, notification(context, view))
        }

        fun stop() {
            wanted = false
            running?.stopSelf()
            // Da qui in poi non conta più: una sessione che parte subito dopo deve avviarne uno nuovo.
            running = null
        }

        private fun notification(context: Context, view: WatchView?): Notification {
            NotificationManagerCompat.from(context).createNotificationChannel(
                NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_LOW).setName("Sessione in corso").build())
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            fun press(action: String, code: Int) = PendingIntent.getService(context, code, Intent(context, SessionService::class.java).setAction(action), flags)
            val open = PendingIntent.getActivity(context, 3, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), flags)
            val b = NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_avviso).setColor(context.getColor(android.R.color.system_accent1_600))
                .setContentTitle(view?.title ?: "Fulcro").setContentText(view?.detail).setContentIntent(open)
                .setOngoing(true).setOnlyAlertOnce(true).setSilent(true).setLocalOnly(true).setCategory(NotificationCompat.CATEGORY_WORKOUT)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            // Il conto alla rovescia lo fa andare avanti Android: non serve riscrivere la notifica ogni secondo.
            val left = view?.remainingMs
            if (left != null) b.setWhen(System.currentTimeMillis() + left).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true) else b.setShowWhen(false)
            val action = view?.action
            if (action != null) b.addAction(0, action, press(NEXT, 4))
            if (view != null && view.phase != Phase.FERMO && action != "Continua") b.addAction(0, "Pausa", press(PAUSE, 5))
            return b.build()
        }
    }
}
