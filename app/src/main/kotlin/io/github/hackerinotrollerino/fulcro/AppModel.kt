package io.github.hackerinotrollerino.fulcro

import android.app.Application
import android.net.Uri
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibratorManager
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.hackerinotrollerino.fulcro.avvisi.Nudges
import io.github.hackerinotrollerino.fulcro.core.AppData
import io.github.hackerinotrollerino.fulcro.core.Coach
import io.github.hackerinotrollerino.fulcro.core.Command
import io.github.hackerinotrollerino.fulcro.core.Dose
import io.github.hackerinotrollerino.fulcro.core.Feel
import io.github.hackerinotrollerino.fulcro.core.Phase
import io.github.hackerinotrollerino.fulcro.core.Plan
import io.github.hackerinotrollerino.fulcro.core.SessionRunner
import io.github.hackerinotrollerino.fulcro.core.SessionState
import io.github.hackerinotrollerino.fulcro.core.SetRecord
import io.github.hackerinotrollerino.fulcro.core.Step
import io.github.hackerinotrollerino.fulcro.core.Symptom
import io.github.hackerinotrollerino.fulcro.core.SymptomRecord
import io.github.hackerinotrollerino.fulcro.core.Vitality
import io.github.hackerinotrollerino.fulcro.core.WatchView
import io.github.hackerinotrollerino.fulcro.dati.Health
import io.github.hackerinotrollerino.fulcro.dati.Store
import io.github.hackerinotrollerino.fulcro.orologio.WatchLink
import io.github.hackerinotrollerino.fulcro.updates.UpdateState
import io.github.hackerinotrollerino.fulcro.updates.Updater
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AppModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    private val health = Health(app)
    private val link = WatchLink(app, ::beat, ::command)
    private val vibrator = app.getSystemService(VibratorManager::class.java).defaultVibrator
    /** Sopravvive alla chiusura della schermata: i salvataggi non si interrompono a metà. */
    private val writes = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    var data by mutableStateOf(store.load())
        private set
    var today: LocalDate by mutableStateOf(LocalDate.now())
        private set
    var healthGranted by mutableStateOf<Set<String>>(emptySet())
        private set
    var watchName by mutableStateOf<String?>(null)
        private set
    val healthAvailable = health.available
    /** Il telefono lascia mandare le notifiche. */
    var nudged by mutableStateOf(Nudges.allowed(app))
        private set

    // ---- Sessione in corso
    var runner by mutableStateOf<SessionRunner?>(null)
        private set
    var live by mutableStateOf<SessionState?>(null)
        private set
    var now by mutableLongStateOf(System.currentTimeMillis())
        private set
    /** Chiesto dall'orologio: la schermata apre l'elenco dei sintomi. */
    var askSymptom by mutableStateOf(false)
    private var before: List<SetRecord> = emptyList()
    private var clock: Job? = null
    private var sent: WatchView? = null
    private var sentAt = 0L
    private var voice: Voice? = null
    private var step: Step? = null
    private var beeped = 0L

    fun update(change: (AppData) -> AppData) {
        val next = change(data)
        if (next.reminders != data.reminders || next.sessions !== data.sessions) Nudges.schedule(getApplication(), next)
        data = next
        writes.launch { runCatching { store.save(next) }.onFailure { Log.e(TAG, "Salvataggio non riuscito", it) } }
    }

    /** A ogni ritorno in primo piano: giorno, salute, orologio e aggiornamenti. */
    fun refresh() {
        today = LocalDate.now()
        nudged = Nudges.allowed(getApplication())
        Nudges.clear(getApplication())
        Nudges.schedule(getApplication(), data)
        viewModelScope.launch { syncHealth() }
        viewModelScope.launch { watchName = link.find() }
        viewModelScope.launch { if (Updater.state.value !is UpdateState.Ready) Updater.prepare(getApplication()) }
    }

    suspend fun syncHealth() {
        if (!healthAvailable) return
        runCatching {
            healthGranted = withContext(Dispatchers.IO) { health.granted() }
            if (healthGranted.isEmpty()) return
            val fresh = withContext(Dispatchers.IO) { health.read(today) }
            val days = (data.health.associateBy { it.date } + fresh.associateBy { it.date }).values.sortedBy { it.date }
            if (days != data.health) update { it.copy(health = days) }
        }.onFailure { Log.w(TAG, "Lettura salute non riuscita", it) }
    }

    fun start(plan: Plan.Session) {
        before = data.history
        now = System.currentTimeMillis()
        runner = SessionRunner(plan, today, now).also { live = it.state }
        Updater.busy = true
        step = null
        beeped = 0
        if (data.voice) voice = Voice(getApplication()).also { it.say(Coach.phase(runner!!)) }
        link.listen()
        viewModelScope.launch {
            watchName = link.find()
            sync(true)
            link.openOnWatch()
        }
        clock = viewModelScope.launch {
            while (true) {
                delay(200)
                now = System.currentTimeMillis()
                act { it.tick(now) }
                val r = runner ?: break
                guide(r)
                sync(false)
            }
        }
    }

    /** Dal tasto della notifica: prepara subito una sessione di quella durata. La prima serie parte comunque con un tocco. */
    fun startNow(minutes: Int) { if (runner == null) (data.copy(minutes = minutes).plan(LocalDate.now()) as? Plan.Session)?.let(::start) }

    /** Voce, segnali acustici e vibrazione dentro una serie a tempo o nel recupero. */
    private fun guide(r: SessionRunner) {
        val current = r.timed(now)?.step
        if (current != step) {
            step = current
            current?.let(Coach::step)?.let { voice?.say(it); buzz(2) }
        }
        val left = if (r.state.pausedAt != null) 0 else r.remaining(now)?.let { (it + 999) / 1000 }?.takeIf { it in 1..3 } ?: 0
        if (left != beeped) {
            beeped = left
            if (left > 0) voice?.beep()
        }
    }

    /** Accende o spegne la voce, anche a sessione iniziata. */
    fun speak(on: Boolean) {
        update { it.copy(voice = on) }
        if (!on) { voice?.close(); voice = null }
        else if (runner != null && voice == null) voice = Voice(getApplication()).also { it.say("Voce attiva.") }
    }

    fun hide(hint: String) { if (hint !in data.hidden) update { it.copy(hidden = it.hidden + hint) } }

    /** Esegue un'azione sulla sessione e reagisce ai cambi di fase con vibrazione, salvataggio e orologio. */
    fun act(action: (SessionRunner) -> Unit) {
        val r = runner ?: return
        val old = r.state
        val count = r.records.size
        action(r)
        val new = r.state
        live = new
        if (r.records.size != count) update { it.copy(history = before + r.records) }
        if (new.phase != old.phase) {
            when (new.phase) {
                Phase.FERMO -> buzz(4, true)
                Phase.PRONTO -> if (old.phase == Phase.RECUPERO) buzz(1)
                Phase.RECUPERO -> buzz(2)
                else -> Unit
            }
            if (new.phase == Phase.SERIE) step = r.timed(now)?.step
            voice?.say(Coach.phase(r))
            if (new.phase == Phase.FINE) finish(true)
        } else if (new.pausedAt != null && old.pausedAt == null) voice?.quiet()
        if (new.phase != old.phase || new.pausedAt != old.pausedAt) sync(true)
    }

    private fun beat(bpm: Int) = act { it.heart(System.currentTimeMillis(), bpm) }

    private fun command(c: Command) {
        now = System.currentTimeMillis()
        when (c) {
            Command.SINTOMO -> { act { it.stopSet(now) }; askSymptom = true }
            Command.AVANTI -> act {
                if (it.state.pausedAt != null) it.unpause(now) else when (it.state.phase) {
                    Phase.PRONTO -> it.start(now)
                    Phase.SERIE -> it.stopSet(now)
                    Phase.RECUPERO -> it.skipRest(now)
                    Phase.FERMO -> it.resume(now)
                    Phase.FINE -> Unit
                }
            }
        }
    }

    /** Dal recupero si passa direttamente alla serie, con un tocco solo. */
    fun startSet() = act { it.skipRest(now); it.start(now) }

    fun rate(feel: Feel) { act { it.rate(feel.rpe) }; saveRecords() }
    fun correct(count: Int) { act { it.correct(count) }; saveRecords() }
    private fun saveRecords() {
        val r = runner ?: return
        update { it.copy(history = before + r.records) }
        // L'ultima serie si valuta a sessione finita, e può cambiare quanto vale.
        if (saved) { settle(r); sync(true) }
    }

    private var saved = false
    /** Quello che l'orologio mostra alla fine. */
    private var closing = "Sessione finita"
    private var score: Int? = null
    private fun finish(completed: Boolean) {
        val r = runner ?: return
        if (saved || r.records.isEmpty()) return
        saved = true
        val record = r.summary(System.currentTimeMillis(), completed)
        update { it.copy(history = before + r.records, sessions = it.sessions + record) }
        settle(r)
        writes.launch { runCatching { health.write(record) }.onFailure { Log.w(TAG, "Scrittura salute non riuscita", it) } }
    }

    /** La salute dopo la sessione, e quanto è salita. */
    private fun settle(r: SessionRunner) {
        val was = Vitality.of(data.copy(sessions = data.sessions.filter { it.startedAt != r.startedAt }, history = before), today).value
        val value = Vitality.of(data, today).value
        score = value
        closing = if (value > was) "Salute +${value - was}" else "Salute"
    }

    /** Chiude la schermata della sessione. */
    fun close() {
        if (live?.phase != Phase.FINE) finish(false)
        runner?.end()
        sync(true)
        clock?.cancel()
        link.stop()
        voice?.close()
        voice = null
        runner = null
        live = null
        saved = false
        score = null
        closing = "Sessione finita"
        askSymptom = false
        Updater.busy = false
    }

    fun report(symptom: Symptom) = update { it.copy(symptoms = it.symptoms + SymptomRecord(today, symptom)) }
    fun clearSymptoms() = update { d -> d.copy(symptoms = d.symptoms.map { if (it.cleared) it else it.copy(cleared = true, clearedOn = today) }) }

    private fun sync(force: Boolean) {
        val r = runner ?: return
        val view = view(r)
        if (!force && sent?.copy(remainingMs = null) == view.copy(remainingMs = null) && now - sentAt < 5_000) return
        sent = view
        sentAt = now
        viewModelScope.launch { link.send(view) }
    }

    private fun view(r: SessionRunner): WatchView {
        val s = r.state
        val reps = r.item.exercise.dose is Dose.Reps
        val timed = r.timed(now)
        val action = if (s.pausedAt != null) "Continua" else when (s.phase) {
            Phase.PRONTO -> "Inizia"
            Phase.SERIE -> if (reps) "Fatto" else "Ferma"
            Phase.RECUPERO -> "Pronto"
            Phase.FERMO -> if (r.canResume(now)) "Riprendi" else null
            Phase.FINE -> null
        }
        val detail = when {
            s.phase == Phase.FERMO -> "Siediti e respira"
            s.phase == Phase.FINE -> closing
            s.pausedAt != null -> "In pausa"
            s.phase == Phase.RECUPERO -> "Recupero"
            timed?.step == Step.PREPARATI -> "Mettiti in posizione"
            timed?.step == Step.CAMBIA -> "Cambia lato"
            else -> "Serie ${s.set} di ${r.item.sets}, ${r.item.exercise.dose.label(s.target)}"
        }
        // In pausa il conto è fermo: all'orologio non arriva, altrimenti lo farebbe correre da solo.
        val left = r.remaining(now).takeIf { s.pausedAt == null }
        val end = s.phase == Phase.FINE
        return WatchView(s.phase, if (end) "Fatto!" else r.item.exercise.name, detail, action, left, r.plan.policy.maxHeartRate, left?.let { timed?.totalMs ?: s.restMs }, score.takeIf { end })
    }

    private fun buzz(times: Int, alarm: Boolean = false) {
        val pattern = LongArray(times * 2) { if (it % 2 == 0) 120 else 180 }
        val effect = VibrationEffect.createWaveform(pattern, -1)
        // Marcata come allarme passa anche con "Non disturbare".
        if (Build.VERSION.SDK_INT >= 33) vibrator.vibrate(effect, VibrationAttributes.createForUsage(if (alarm) VibrationAttributes.USAGE_ALARM else VibrationAttributes.USAGE_MEDIA))
        else vibrator.vibrate(effect)
    }

    // ---- Dati
    fun export(to: Uri, done: (String) -> Unit) = viewModelScope.launch {
        done(withContext(Dispatchers.IO) { runCatching { store.export(data, to) }.fold({ "Copia salvata." }, { "Copia non riuscita: ${it.message}" }) })
    }

    fun import(from: Uri, done: (String) -> Unit) = viewModelScope.launch {
        withContext(Dispatchers.IO) { runCatching { store.import(from) } }
            .onSuccess { d -> update { d }; done("Dati ripristinati.") }
            .onFailure { done("Questo file non è una copia di Fulcro.") }
    }

    private companion object { const val TAG = "Fulcro" }
}
