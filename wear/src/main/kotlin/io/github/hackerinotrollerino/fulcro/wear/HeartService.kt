package io.github.hackerinotrollerino.fulcro.wear

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibratorManager
import android.util.Log
import androidx.concurrent.futures.await
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.health.services.client.ExerciseUpdateCallback
import androidx.health.services.client.HealthServices
import androidx.health.services.client.data.Availability
import androidx.health.services.client.data.BatchingMode
import androidx.health.services.client.data.DataType
import androidx.health.services.client.data.DataTypeAvailability
import androidx.health.services.client.data.ExerciseConfig
import androidx.health.services.client.data.ExerciseLapSummary
import androidx.health.services.client.data.ExerciseTrackedStatus
import androidx.health.services.client.data.ExerciseType
import androidx.health.services.client.data.ExerciseUpdate
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.Wearable
import io.github.hackerinotrollerino.fulcro.core.Command
import io.github.hackerinotrollerino.fulcro.core.Phase
import io.github.hackerinotrollerino.fulcro.core.WatchView
import io.github.hackerinotrollerino.fulcro.core.Wire
import io.github.hackerinotrollerino.fulcro.core.WristAlarm
import io.github.hackerinotrollerino.fulcro.updates.Updater
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

data class WatchState(
    val running: Boolean = false,
    val bpm: Int? = null,
    val bpmAt: Long = 0,
    val view: WatchView? = null,
    /** Ora locale di arrivo dell'ultimo messaggio dal telefono. */
    val viewAt: Long = 0,
    /** Limite superato, visto direttamente dall'orologio. */
    val alarm: Boolean = false,
    /** Premuto "Non sto bene": l'avviso compare qui anche se il telefono non risponde. */
    val symptom: Boolean = false,
    val problem: String? = null,
)

/**
 * Legge il battito per tutta la sessione, anche a schermo spento, e lo manda al telefono.
 * L'allarme sul limite scatta qui: funziona anche se il telefono si scollega.
 */
class HeartService : LifecycleService() {
    private val exercise by lazy { HealthServices.getClient(this).exerciseClient }
    private val messages by lazy { Wearable.getMessageClient(this) }
    private val vibrator by lazy { getSystemService(VibratorManager::class.java).defaultVibrator }
    private var phone: String? = null
    private var wrist = WristAlarm(null)
    private var limit: Int? = null
    private var started = false
    private var buzzing: Job? = null

    private val listener = MessageClient.OnMessageReceivedListener { m ->
        if (m.path == Wire.STATO) Wire.decode(m.data)?.let { phone = m.sourceNodeId; show(it) }
    }

    private val callback = object : ExerciseUpdateCallback {
        override fun onExerciseUpdateReceived(update: ExerciseUpdate) {
            update.latestMetrics.getData(DataType.HEART_RATE_BPM).lastOrNull()?.value?.toInt()?.takeIf { it > 0 }?.let(::beat)
            if (update.exerciseStateInfo.state.isEnded && started) {
                started = false
                current.update { it.copy(problem = "Un'altra app ha preso il sensore") }
            }
        }
        override fun onLapSummaryReceived(lapSummary: ExerciseLapSummary) = Unit
        override fun onRegistered() = Unit
        override fun onRegistrationFailed(throwable: Throwable) = fail(throwable)
        override fun onAvailabilityChanged(dataType: DataType<*, *>, availability: Availability) {
            val message = if (availability == DataTypeAvailability.UNAVAILABLE_DEVICE_OFF_BODY) "Stringi il cinturino" else null
            current.update { it.copy(problem = message) }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == STOP) { finish(); return START_NOT_STICKY }
        if (started) return START_NOT_STICKY
        started = true
        ServiceCompat.startForeground(this, 1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH)
        current.value = WatchState(running = true)
        Updater.busy = true
        messages.addListener(listener)
        lifecycleScope.launch {
            runCatching {
                phone = Wearable.getCapabilityClient(this@HeartService).getCapability(Wire.CAPACITA_TELEFONO, CapabilityClient.FILTER_REACHABLE)
                    .await().nodes.let { n -> n.firstOrNull { it.isNearby } ?: n.firstOrNull() }?.id
            }.onFailure { Log.i(TAG, "Telefono non raggiungibile: ${it.message}") }
        }
        lifecycleScope.launch { measure() }
        lifecycleScope.launch {
            // Senza notizie dal telefono per mezz'ora la sessione e' finita male: non consumare batteria.
            while (true) {
                delay(60_000)
                if (SystemClock.elapsedRealtime() - maxOf(current.value.viewAt, begun) > 30 * 60_000) finish()
            }
        }
        return START_NOT_STICKY
    }

    private val begun = SystemClock.elapsedRealtime()

    private suspend fun measure() = runCatching {
        val info = exercise.getCurrentExerciseInfoAsync().await()
        if (info.exerciseTrackedStatus == ExerciseTrackedStatus.OTHER_APP_IN_PROGRESS) {
            current.update { it.copy(problem = "Chiudi l'altro allenamento in corso") }
            return@runCatching
        }
        val all = exercise.getCapabilitiesAsync().await()
        val type = listOf(ExerciseType.CALISTHENICS, ExerciseType.WORKOUT).first { it in all.supportedExerciseTypes }
        val can = all.getExerciseTypeCapabilities(type)
        if (DataType.HEART_RATE_BPM !in can.supportedDataTypes) {
            current.update { it.copy(problem = "Sensore del battito non disponibile") }
            return@runCatching
        }
        exercise.setUpdateCallback(callback)
        val config = ExerciseConfig.builder(type).setDataTypes(setOf(DataType.HEART_RATE_BPM)).setIsAutoPauseAndResumeEnabled(false).setIsGpsEnabled(false)
        // A schermo spento i dati arriverebbero a blocchi: per l'allarme servono subito.
        val quick = all.supportedBatchingModeOverrides.filter { it == BatchingMode.HEART_RATE_5_SECONDS }.toSet()
        if (quick.isNotEmpty()) config.setBatchingModeOverrides(quick)
        exercise.startExerciseAsync(config.build()).await()
        Unit
    }.onFailure(::fail)

    private fun fail(e: Throwable) {
        Log.e(TAG, "Battito non disponibile", e)
        current.update { it.copy(problem = "Battito non disponibile") }
    }

    private fun beat(bpm: Int) {
        val now = SystemClock.elapsedRealtime()
        val was = wrist.active
        val active = wrist.sample(now, bpm)
        current.update { it.copy(bpm = bpm, bpmAt = now, alarm = active, problem = null) }
        if (active && !was) alarm()
        send(Wire.BATTITO, Wire.encode(bpm))
    }

    private fun alarm() {
        buzzing?.cancel()
        buzzing = lifecycleScope.launch {
            // Insiste finche' il battito resta sopra il limite: prima fitto, poi ogni 8 secondi.
            var times = 0
            while (times < 5 || (current.value.alarm && (current.value.bpm ?: 0) > (limit ?: Int.MAX_VALUE))) {
                buzz(longArrayOf(0, 400, 150, 400), VibrationAttributes.USAGE_ALARM)
                delay(if (++times < 5) 2_500 else 8_000)
            }
        }
    }

    /** Marcata come allarme passa anche con "Non disturbare". */
    private fun buzz(pattern: LongArray, usage: Int) =
        vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1), VibrationAttributes.createForUsage(usage))

    private fun show(view: WatchView) {
        if (view.limit != limit) { limit = view.limit; wrist = WristAlarm(limit) }
        val old = current.value.view
        if (old?.phase == Phase.FERMO && view.phase != Phase.FERMO) { wrist.release(); buzzing?.cancel() }
        current.update { it.copy(view = view, viewAt = SystemClock.elapsedRealtime(), alarm = wrist.active) }
        // Nelle serie a tempo cambia il testo anche dentro la fase: "Via" e "Cambia lato" si sentono al polso.
        val changed = old != null && (old.phase != view.phase || (view.phase == Phase.SERIE && view.totalMs != null && old.detail != view.detail && old.action == view.action))
        if (changed) when (view.phase) {
            Phase.PRONTO, Phase.RECUPERO -> buzz(longArrayOf(0, 200), VibrationAttributes.USAGE_MEDIA)
            Phase.SERIE -> buzz(longArrayOf(0, 120, 120, 120), VibrationAttributes.USAGE_MEDIA)
            else -> Unit
        }
        if (view.phase == Phase.FINE) lifecycleScope.launch { delay(8_000); finish() }
    }

    private fun send(path: String, data: ByteArray) {
        val node = phone ?: return
        messages.sendMessage(node, path, data).addOnFailureListener { Log.i(TAG, "Messaggio perso: ${it.message}") }
    }

    fun command(c: Command) {
        if (c == Command.SINTOMO) current.update { it.copy(symptom = true) }
        send(Wire.COMANDO, Wire.encode(c))
    }

    private fun finish() {
        buzzing?.cancel()
        lifecycleScope.launch {
            if (started) runCatching { exercise.endExerciseAsync().await() }.onFailure { Log.w(TAG, "Chiusura non riuscita", it) }
            started = false
            stopSelf()
        }
    }

    override fun onCreate() { super.onCreate(); instance = this }

    override fun onDestroy() {
        instance = null
        messages.removeListener(listener)
        runCatching { exercise.clearUpdateCallbackAsync(callback) }
        current.value = WatchState()
        Updater.busy = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent): IBinder? { super.onBind(intent); return null }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, "Sessione in corso", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(this, 0, Intent(this, WatchActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val builder = NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_fronte).setContentTitle("Fulcro").setContentText("Leggo il battito")
            .setOngoing(true).setCategory(NotificationCompat.CATEGORY_WORKOUT).setContentIntent(open)
        OngoingActivity.Builder(this, 1, builder).setStaticIcon(R.drawable.ic_fronte).setTouchIntent(open)
            .setStatus(Status.Builder().addTemplate("Sessione in corso").build()).build().apply(this)
        return builder.build()
    }

    companion object {
        private const val TAG = "Battito"
        private const val CHANNEL = "sessione"
        private const val STOP = "ferma"
        private val current = MutableStateFlow(WatchState())
        val state: StateFlow<WatchState> = current
        private var instance: HeartService? = null

        fun start(context: Context) = ContextCompat.startForegroundService(context, Intent(context, HeartService::class.java))
        fun stop(context: Context) { if (state.value.running) context.startService(Intent(context, HeartService::class.java).setAction(STOP)) }
        fun send(c: Command) { instance?.command(c) }
        fun closeSymptom() = current.update { it.copy(symptom = false) }

        /** Solo nella versione di prova: battito e messaggi del telefono finti, da adb. */
        fun simulate(bpm: Int, view: String?) {
            if (bpm > 0) instance?.beat(bpm)
            view?.let { Wire.decode(it.encodeToByteArray()) }?.let { instance?.show(it) }
        }
    }
}
