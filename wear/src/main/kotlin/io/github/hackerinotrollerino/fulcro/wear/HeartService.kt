package io.github.hackerinotrollerino.fulcro.wear

import android.annotation.SuppressLint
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
import kotlinx.coroutines.CancellationException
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
    /** Il battito è sparito mentre l'allarme era acceso: non si sa più se è sceso. */
    val lost: Boolean = false,
    /** Letto e capito con il telefono lontano: l'avviso si toglie, finché non ne arriva un altro. */
    val heard: Boolean = false,
    /** Perché il battito non c'è. Sta al posto del numero: quello che si sta facendo deve restare leggibile. */
    val problem: String? = null,
) {
    /** Il battito, solo se è di adesso: un sensore che si ferma lascia scritto l'ultimo numero. Vale per lo schermo, acceso o in ambiente, e per l'allarme. */
    fun fresh(now: Long): Int? = bpm?.takeIf { now - bpmAt < FRESH }

    /** Lo schermo rosso. */
    val stop get() = symptom || (alarm || view?.phase == Phase.FERMO) && !heard
    /** Il telefono non si fa sentire: di solito rimanda lo stato ogni pochi secondi. */
    fun alone(now: Long) = view != null && now - viewAt > 15_000

    companion object { const val FRESH = 15_000L }
}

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
    /** Vero se la misura in corso è la nostra: il sensore può averlo un'altra app. */
    private var reading = false
    private var seeking: Job? = null
    /** Le calorie dette per ultime al telefono. */
    private var burnt = 0
    /** L'ultima richiesta di avvio: se ne arriva una mentre si sta chiudendo, si riparte. */
    private var latest = 0
    private var buzzing: Job? = null
    /** La chiusura programmata dopo la fine di una sessione. */
    private var closing: Job? = null
    private var patience: Job? = null

    private val listener = MessageClient.OnMessageReceivedListener { m ->
        if (m.path == Wire.STATO) Wire.decode(m.data)?.let { phone = m.sourceNodeId; show(it) }
    }

    private val callback = object : ExerciseUpdateCallback {
        override fun onExerciseUpdateReceived(update: ExerciseUpdate) {
            // A schermo spento i valori arrivano a gruppi: vanno guardati tutti, ognuno con la sua ora, o un picco può sfuggire.
            val now = SystemClock.elapsedRealtime()
            update.latestMetrics.getData(DataType.HEART_RATE_BPM).filter { it.value > 0 }
                .map { it.value.toInt() to it.timeDurationFromBoot.toMillis().coerceIn(now - 60_000, now) }.sortedBy { it.second }
                .takeIf { it.isNotEmpty() }?.let(::beats)
            update.latestMetrics.getData(DataType.CALORIES_TOTAL)?.total?.toInt()?.takeIf { it > 0 && it != burnt }?.let { burnt = it; send(Wire.CALORIE, Wire.encode(it)); if (BuildConfig.DEBUG) Log.d(TAG, "Calorie $it") }
            if (update.exerciseStateInfo.state.isEnded && reading) {
                reading = false
                current.update { it.copy(problem = "Un'altra app usa il sensore") }
                seek()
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
        latest = startId
        closing?.cancel()
        if (!started) begin()
        return START_NOT_STICKY
    }

    private fun begin() {
        started = true
        burnt = 0
        begun = SystemClock.elapsedRealtime()
        ServiceCompat.startForeground(this, 1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH)
        current.value = WatchState(running = true)
        Updater.busy = true
        messages.removeListener(listener)
        messages.addListener(listener)
        lifecycleScope.launch {
            runCatching {
                phone = Wearable.getCapabilityClient(this@HeartService).getCapability(Wire.CAPACITA_TELEFONO, CapabilityClient.FILTER_REACHABLE)
                    .await().nodes.let { n -> n.firstOrNull { it.isNearby } ?: n.firstOrNull() }?.id
            }.onFailure { Log.i(TAG, "Telefono non raggiungibile: ${it.message}") }
        }
        seek()
        patience?.cancel()
        patience = lifecycleScope.launch {
            // Senza notizie dal telefono per mezz'ora la sessione e' finita male: non consumare batteria.
            while (true) {
                delay(60_000)
                if (SystemClock.elapsedRealtime() - maxOf(current.value.viewAt, begun) > 30 * 60_000) finish()
            }
        }
    }

    private var begun = 0L

    /** Prova a leggere il battito finché un'altra app non lascia libero il sensore: chi chiude l'altro allenamento non deve fare altro. */
    private fun seek() {
        seeking?.cancel()
        seeking = lifecycleScope.launch { while (busy()) delay(AGAIN) }
    }

    /** Fa partire la misura. Vero se il sensore è occupato, e bisogna riprovare. */
    private suspend fun busy(): Boolean = try { measure() } catch (e: CancellationException) { throw e } catch (e: Exception) { reading = false; fail(e); false }

    /** La costante che dice "un'altra app sta già misurando" è pubblica nella documentazione e riservata nella libreria: non c'è altro modo di leggerla. */
    @SuppressLint("RestrictedApi")
    private suspend fun measure(): Boolean {
        val info = exercise.getCurrentExerciseInfoAsync().await()
        if (info.exerciseTrackedStatus == ExerciseTrackedStatus.OTHER_APP_IN_PROGRESS) {
            current.update { it.copy(problem = "Chiudi l'altro allenamento") }
            return true
        }
        val all = exercise.getCapabilitiesAsync().await()
        val type = listOf(ExerciseType.CALISTHENICS, ExerciseType.WORKOUT).first { it in all.supportedExerciseTypes }
        val can = all.getExerciseTypeCapabilities(type)
        if (DataType.HEART_RATE_BPM !in can.supportedDataTypes) {
            current.update { it.copy(problem = "Sensore non disponibile") }
            return false
        }
        exercise.setUpdateCallback(callback)
        // A schermo spento i dati arriverebbero a blocchi: per l'allarme servono subito.
        val quick = all.supportedBatchingModeOverrides.filter { it == BatchingMode.HEART_RATE_5_SECONDS }.toSet()
        fun config(types: Set<DataType<*, *>>) = ExerciseConfig.builder(type).setDataTypes(types).setIsAutoPauseAndResumeEnabled(false).setIsGpsEnabled(false)
            .apply { if (quick.isNotEmpty()) setBatchingModeOverrides(quick) }.build()
        val heart = setOf(DataType.HEART_RATE_BPM)
        // Da qui in poi, se si chiude, la misura va fermata anche se non ha ancora risposto.
        reading = true
        // Le calorie sono un di più: se per qualche motivo non si possono avere, il battito parte lo stesso.
        runCatching { exercise.startExerciseAsync(config(heart + listOf(DataType.CALORIES_TOTAL).filter { it in can.supportedDataTypes })).await() }
            .onFailure { if (it is CancellationException) throw it; Log.w(TAG, "Senza calorie", it); exercise.startExerciseAsync(config(heart)).await() }
        current.update { it.copy(problem = null) }
        return false
    }

    private fun fail(e: Throwable) {
        Log.e(TAG, "Battito non disponibile", e)
        current.update { it.copy(problem = "Battito non disponibile") }
    }

    /** Battiti con l'ora in cui sono stati letti, dal più vecchio. */
    private fun beats(beats: List<Pair<Int, Long>>) {
        for ((bpm, at) in beats) {
            val was = wrist.active
            val lost = current.value.lost
            val active = wrist.sample(at, bpm)
            current.update { it.copy(bpm = bpm, bpmAt = at, alarm = active, lost = false, problem = null) }
            // Anche se era sparito a metà di un allarme e torna ancora troppo alto.
            if (active && (!was || (lost && bpm > (limit ?: Int.MAX_VALUE)))) alarm()
        }
        val now = SystemClock.elapsedRealtime()
        send(Wire.BATTITI, Wire.encode(beats.map { (bpm, at) -> bpm to now - at }))
        // Per un telefono che non si è ancora aggiornato e capisce solo un valore alla volta.
        send(Wire.BATTITO, Wire.encode(beats.last().first))
    }

    private fun alarm() {
        buzzing?.cancel()
        current.update { it.copy(heard = false) }
        buzzing = lifecycleScope.launch {
            // Insiste finche' il battito resta sopra il limite: prima fitto, poi ogni 8 secondi.
            var times = 0
            while (true) {
                val s = current.value
                val bpm = s.fresh(SystemClock.elapsedRealtime())
                if (s.alarm && bpm == null) {
                    // Un allarme che suona a vuoto insegna a ignorarlo: lo dice una volta, in modo diverso, e tace.
                    current.update { it.copy(lost = true) }
                    buzz(longArrayOf(0, 900, 400, 900), VibrationAttributes.USAGE_ALARM)
                    break
                }
                if (times >= 5 && !(s.alarm && (bpm ?: 0) > (limit ?: Int.MAX_VALUE))) break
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
        current.update { it.copy(view = view, viewAt = SystemClock.elapsedRealtime(), alarm = wrist.active, lost = it.lost && wrist.active, heard = false) }
        // Nelle serie a tempo cambia il testo anche dentro la fase: "Via" e "Cambia lato" si sentono al polso.
        val changed = old != null && (old.phase != view.phase || (view.phase == Phase.SERIE && view.totalMs != null && old.detail != view.detail && old.action == view.action))
        if (changed) when (view.phase) {
            Phase.PRONTO, Phase.RECUPERO -> buzz(longArrayOf(0, 200), VibrationAttributes.USAGE_MEDIA)
            Phase.SERIE -> buzz(longArrayOf(0, 120, 120, 120), VibrationAttributes.USAGE_MEDIA)
            else -> Unit
        }
        if (view.phase != Phase.FINE) closing?.cancel()
        else if (closing?.isActive != true) closing = lifecycleScope.launch { delay(8_000); finish() }
    }

    private fun send(path: String, data: ByteArray) {
        val node = phone ?: return
        messages.sendMessage(node, path, data).addOnFailureListener { Log.i(TAG, "Messaggio perso: ${it.message}") }
    }

    fun command(c: Command) {
        if (c == Command.SINTOMO) current.update { it.copy(symptom = true) }
        send(Wire.COMANDO, Wire.encode(c))
    }

    /** "Ho capito", con il telefono lontano: smette di vibrare e toglie il rosso. Se il battito torna troppo alto si ricomincia da capo. */
    private fun calm() {
        buzzing?.cancel()
        wrist.release()
        current.update { it.copy(alarm = false, lost = false, heard = true) }
    }

    private fun finish() {
        buzzing?.cancel()
        seeking?.cancel()
        val mine = latest
        lifecycleScope.launch {
            val ours = reading
            reading = false
            if (ours) runCatching { exercise.endExerciseAsync().await() }.onFailure { Log.w(TAG, "Chiusura non riuscita", it) }
            started = false
            // Una sessione nuova partita proprio adesso resterebbe senza battito.
            if (latest != mine) begin() else stopSelf()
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
        /** Ogni quanto si riprova se il sensore è occupato. */
        private const val AGAIN = 8_000L
        private val current = MutableStateFlow(WatchState())
        val state: StateFlow<WatchState> = current
        private var instance: HeartService? = null

        fun start(context: Context) = ContextCompat.startForegroundService(context, Intent(context, HeartService::class.java))
        fun stop(context: Context) { if (state.value.running) context.startService(Intent(context, HeartService::class.java).setAction(STOP)) }
        fun send(c: Command) { instance?.command(c) }
        fun calm() { instance?.calm() }
        fun closeSymptom() = current.update { it.copy(symptom = false) }

        /** Solo nella versione di prova: battito e messaggi del telefono finti, da adb. */
        fun simulate(bpm: Int, view: String?) {
            if (bpm > 0) instance?.beats(listOf(bpm to SystemClock.elapsedRealtime()))
            view?.let { Wire.decode(it.encodeToByteArray()) }?.let { instance?.show(it) }
        }
    }
}
