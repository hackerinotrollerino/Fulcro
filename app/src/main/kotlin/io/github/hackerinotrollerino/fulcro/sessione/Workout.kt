package io.github.hackerinotrollerino.fulcro.sessione

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.hackerinotrollerino.fulcro.core.AppData
import io.github.hackerinotrollerino.fulcro.core.Coach
import io.github.hackerinotrollerino.fulcro.core.Command
import io.github.hackerinotrollerino.fulcro.core.Dose
import io.github.hackerinotrollerino.fulcro.core.Feel
import io.github.hackerinotrollerino.fulcro.core.Phase
import io.github.hackerinotrollerino.fulcro.core.Plan
import io.github.hackerinotrollerino.fulcro.core.SavedSession
import io.github.hackerinotrollerino.fulcro.core.SessionRunner
import io.github.hackerinotrollerino.fulcro.core.SessionState
import io.github.hackerinotrollerino.fulcro.core.SetRecord
import io.github.hackerinotrollerino.fulcro.core.Step
import io.github.hackerinotrollerino.fulcro.core.Vitality
import io.github.hackerinotrollerino.fulcro.core.WatchView
import io.github.hackerinotrollerino.fulcro.core.Water
import io.github.hackerinotrollerino.fulcro.dati.Diary
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** L'ora della sessione. Parte da quella vera e poi va avanti da sola: cambiare l'ora del telefono non sposta i conti alla rovescia. */
interface Clock {
    /** Riallinea all'ora vera: si fa solo quando una sessione parte o riprende. */
    fun align()
    fun now(): Long
}

/** Quello che della sessione esce dallo schermo: voce, suoni, vibrazione, orologio e notifica. Nelle prove è finto. */
interface Outside {
    fun open(voice: Boolean)
    fun voice(on: Boolean)
    fun say(text: String)
    /** Gli ultimi tre secondi. */
    fun beep()
    /** Il ritmo delle ripetizioni. */
    fun tick()
    fun quiet()
    fun buzz(times: Int, alarm: Boolean = false)
    /** Nella notifica. Finché c'è, Android non congela l'app. Con [counting] il telefono non si addormenta nemmeno a schermo spento. */
    fun show(view: WatchView, counting: Boolean)
    /** All'orologio. */
    fun send(view: WatchView)
    /** Finita: resta aperto solo il riepilogo. */
    fun finished()
    fun close()
}

/**
 * La sessione in corso. Vive quanto il processo e non quanto la schermata: cambiando app va avanti, e se Android chiude tutto
 * si ritrova in [pending] alla riapertura.
 */
class Workout(private val diary: Diary, private val out: Outside, private val clock: Clock, private val scope: CoroutineScope) {
    var runner by mutableStateOf<SessionRunner?>(null)
        private set
    var live by mutableStateOf<SessionState?>(null)
        private set
    var now by mutableLongStateOf(clock.now())
        private set
    /** Chiesto dall'orologio: la schermata apre l'elenco dei sintomi. */
    var askSymptom by mutableStateOf(false)
    /** Una sessione lasciata a metà, da riprendere o da chiudere. */
    var pending by mutableStateOf(diary.session()?.takeIf { s -> s.records.isNotEmpty() && diary.data.sessions.none { it.startedAt == s.startedAt } })
        private set

    /** Nel recupero in corso conviene bere un sorso. */
    var sip by mutableStateOf(false)
        private set
    /** Le calorie della sessione, dall'orologio; null se non le ha mandate. */
    var kcal by mutableStateOf<Int?>(null)
        private set

    private var sipAt = 0L
    /** Le calorie prima di un'interruzione: l'orologio poi ricomincia da zero. */
    private var spent = 0
    private var before: List<SetRecord> = emptyList()
    private var ticking: Job? = null
    private var sent: WatchView? = null
    private var sentAt = 0L
    private var step: Step? = null
    private var beeped = 0L
    private var rep = 0
    private var saved = false
    /** Quello che l'orologio mostra alla fine. */
    private var closing = FINITA
    private var score: Int? = null

    // ---- Dall'inizio alla fine

    fun start(plan: Plan.Session) {
        if (runner != null || pending != null) return
        clock.align()
        spent = 0
        kcal = null
        begin(SessionRunner(plan, LocalDate.now(), clock.now()), diary.data.history)
    }

    /** Dal tasto della notifica: prepara subito una sessione di quella durata. La prima serie parte comunque con un tocco. */
    fun start(minutes: Int) { (diary.data.copy(minutes = minutes).plan(LocalDate.now()) as? Plan.Session)?.let(::start) }

    private fun begin(r: SessionRunner, history: List<SetRecord>) {
        before = history
        now = clock.now()
        runner = r
        live = r.state
        step = null
        beeped = 0
        rep = 0
        saved = false
        score = null
        closing = FINITA
        sip = false
        sipAt = now
        out.open(diary.data.voice)
        out.say(Coach.phase(r))
        diary.keep(save(r))
        sync(true)
        ticking = scope.launch { while (true) { delay(200); tick() } }
    }

    internal fun tick() {
        now = clock.now()
        act { it.tick(now) }
        val r = runner ?: return
        guide(r)
        sync(false)
        if (r.state.phase != Phase.FINE && r.idle(now) > DIMENTICATA_MS) putAside()
    }

    /** Lasciata a metà, per scelta o per dimenticanza: si ferma tutto e alla prossima apertura si decide. */
    fun putAside() {
        val r = runner ?: return
        if (r.state.phase == Phase.FINE) return close()
        val s = save(r).takeIf { it.records.isNotEmpty() }
        diary.keep(s)
        out.send(WatchView(Phase.FINE, "Sessione in sospeso", "Riprendila dal telefono"))
        clear()
        pending = s
    }

    fun resume() {
        val s = pending ?: return
        clock.align()
        val r = SessionRunner.restore(s, clock.now()) ?: return closePending()
        pending = null
        // Se l'orologio ha ricominciato da zero se ne accorge burnt: qui non si può sapere.
        spent = 0
        kcal = s.kcal
        begin(r, diary.data.history.take(s.before))
    }

    /** Chiude quella in sospeso: resta quello che è stato fatto. */
    fun closePending() {
        val s = pending ?: return
        pending = null
        diary.add(s.closed(), diary.data.history)
        diary.keep(null)
        out.finished()
    }

    /** I dati sono stati sostituiti: la sessione in sospeso apparteneva a quelli di prima. */
    fun forget() {
        pending = null
        diary.keep(null)
    }

    /** Chiude la schermata della sessione. */
    fun close() {
        val r = runner ?: return
        if (r.state.phase != Phase.FINE) {
            // Senza passare da act: chi chiude perché sta male non deve sentirsi dire "ottimo lavoro".
            r.end(clock.now())
            finish(r)
        }
        sync(true)
        diary.keep(null)
        clear()
    }

    private fun clear() {
        ticking?.cancel()
        ticking = null
        out.close()
        runner = null
        live = null
        sent = null
        askSymptom = false
    }

    // ---- Comandi

    /** Esegue un'azione sulla sessione e reagisce ai cambi di fase con vibrazione, salvataggio e orologio. */
    fun act(action: (SessionRunner) -> Unit) {
        val r = runner ?: return
        val old = r.state
        val count = r.records.size
        action(r)
        val new = r.state
        live = new
        if (r.records.size != count) diary.update { it.copy(history = before + r.records) }
        if (new.phase != old.phase) {
            thirst(new.phase)
            when (new.phase) {
                Phase.FERMO -> out.buzz(4, true)
                Phase.PRONTO -> if (old.phase == Phase.RECUPERO) out.buzz(1)
                Phase.RECUPERO -> out.buzz(2)
                else -> Unit
            }
            if (new.phase == Phase.SERIE) { step = r.timed(now)?.step; rep = 0 }
            if (new.pausedAt == null) out.say(Coach.phase(r) + if (sip) " Bevi un sorso." else "")
            if (new.phase == Phase.FINE) finish(r)
        } else if (new.pausedAt != null && old.pausedAt == null) out.quiet()
        if (new.phase != old.phase || new.pausedAt != old.pausedAt) {
            if (new.phase != Phase.FINE) diary.keep(save(r))
            sync(true)
        }
    }

    /** Il tasto che manda avanti, da qualunque parte arrivi. Un secondo tocco subito dopo il primo cadrebbe sulla fase nuova, che sta nello stesso punto: non vale. */
    fun forward(action: (SessionRunner) -> Unit) {
        now = clock.now()
        act { if (it.ready(now)) action(it) }
    }

    /** I battiti letti al polso, ognuno con la sua età in millisecondi, dal più vecchio. */
    fun beats(beats: List<Pair<Int, Long>>) {
        val at = clock.now()
        for ((bpm, age) in beats) act { it.heart(at - age, bpm) }
    }

    /** Le calorie bruciate finora, contate dall'orologio. Se tornano indietro vuol dire che ha ricominciato. */
    fun burnt(total: Int) {
        if (runner == null || live?.phase == Phase.FINE) return
        val now = total + spent
        if (now < (kcal ?: 0)) spent = kcal ?: 0
        kcal = total + spent
    }

    /** Un sorso ogni tanto, solo nei recuperi e solo nelle sessioni abbastanza lunghe da averne bisogno. */
    private fun thirst(phase: Phase) {
        val d = diary.data
        if (phase == Phase.RECUPERO && d.water.on && d.water.sips && !Water.paused(d) && now - sipAt >= SORSO_MS) { sip = true; sipAt = now }
        else if (phase == Phase.SERIE || phase == Phase.FINE || phase == Phase.FERMO) sip = false
    }

    fun sipped() { sip = false }

    private fun save(r: SessionRunner) = r.save(before.size).copy(kcal = kcal)

    /** Dal polso o dalla notifica. */
    fun command(c: Command) {
        now = clock.now()
        when (c) {
            Command.SINTOMO -> {
                act { it.abortSet(now); it.pause(now) }
                if (runner != null) askSymptom = true
            }
            Command.AVANTI -> forward {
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

    fun pause() {
        now = clock.now()
        act { if (it.state.pausedAt == null) it.pause(now) else it.unpause(now) }
    }

    fun rate(feel: Feel) { act { it.rate(feel.rpe) }; saveRecords() }
    fun correct(count: Int) { act { it.correct(count) }; saveRecords() }

    private fun saveRecords() {
        val r = runner ?: return
        diary.update { it.copy(history = before + r.records) }
        // L'ultima serie si valuta a sessione finita, e può cambiare quanto vale.
        if (saved) { settle(r); sync(true) } else diary.keep(save(r))
    }

    /** Accende o spegne la voce, anche a sessione iniziata. */
    fun speak(on: Boolean) {
        if (runner == null) return
        out.voice(on)
        if (on) out.say("Voce attiva.")
    }

    /** L'orologio si è fatto vivo: gli serve subito lo stato, anche se la sessione era già iniziata. */
    fun greet() = sync(true)

    // ---- Quello che ne segue

    /** Voce, segnali acustici e vibrazione dentro una serie o nel recupero. */
    private fun guide(r: SessionRunner) {
        val current = r.timed(now)?.step
        if (current != step) {
            step = current
            current?.let(Coach::step)?.let { out.say(it); out.buzz(2) }
        }
        val left = if (r.state.pausedAt != null) 0 else r.remaining(now)?.let { (it + 999) / 1000 }?.takeIf { it in 1..3 } ?: 0
        if (left != beeped) {
            beeped = left
            if (left > 0) out.beep()
        }
        val count = r.paced(now) ?: 0
        if (count != rep) {
            rep = count
            if (count > 0 && diary.data.pace) { out.tick(); Coach.count(r, count)?.let(out::say) }
        }
    }

    private fun finish(r: SessionRunner) {
        if (!saved && r.records.isNotEmpty()) {
            saved = true
            diary.add(r.summary(clock.now()).copy(kcal = kcal), before + r.records)
            settle(r)
        }
        // Solo dopo averla salvata: se Android chiude proprio qui, meglio trovarla due volte che nessuna.
        diary.keep(null)
        out.finished()
    }

    /** La salute dopo la sessione, e quanto è salita. */
    private fun settle(r: SessionRunner) {
        val d: AppData = diary.data
        val was = Vitality.of(d.copy(sessions = d.sessions.filter { it.startedAt != r.startedAt }, history = before), r.date).value
        val value = Vitality.of(d, r.date).value
        score = value
        closing = if (value > was) "Salute +${value - was}" else "Salute"
    }

    private fun sync(force: Boolean) {
        val r = runner ?: return
        val view = view(r)
        val changed = force || sent?.copy(remainingMs = null) != view.copy(remainingMs = null)
        if (!changed && now - sentAt < RIPETI_MS) return
        sent = view
        sentAt = now
        if (changed && view.phase != Phase.FINE) out.show(view, counting(r.state))
        out.send(view)
    }

    /** Vero se c'è un conto da tenere o un battito da sorvegliare; falso se si aspetta un tocco. */
    private fun counting(s: SessionState) = s.pausedAt == null && s.phase != Phase.PRONTO && s.phase != Phase.FINE
    val counting get() = live?.let(::counting) == true

    /** Come si presenta la sessione al polso e nella notifica; null se non ce n'è una. */
    fun view(): WatchView? = runner?.let(::view)

    private fun view(r: SessionRunner): WatchView {
        val s = r.state
        val reps = r.item.exercise.dose is Dose.Reps
        val timed = r.timed(now)
        val action = if (s.pausedAt != null) "Continua" else when (s.phase) {
            Phase.PRONTO -> "Inizia"
            Phase.SERIE -> if (reps) "Fatto" else "Ferma"
            Phase.RECUPERO -> "Pronto"
            Phase.FERMO -> if (!r.canResume(now)) null else if (s.last) "Avanti" else "Riprendi"
            Phase.FINE -> null
        }
        val detail = when {
            s.phase == Phase.FERMO -> "Siediti e respira"
            s.phase == Phase.FINE -> closing
            s.pausedAt != null -> "In pausa"
            s.phase == Phase.RECUPERO -> if (sip) "Bevi un sorso" else "Recupero"
            timed?.step == Step.PREPARATI -> "Mettiti in posizione"
            timed?.step == Step.CAMBIA -> "Cambia lato"
            r.item.sets == 1 -> r.item.exercise.dose.label(s.target, true)
            else -> "Serie ${s.set} di ${r.item.sets}, ${r.item.exercise.dose.label(s.target, true)}"
        }
        // In pausa il conto è fermo: all'orologio non arriva, altrimenti lo farebbe correre da solo.
        val left = r.remaining(now).takeIf { s.pausedAt == null }
        val end = s.phase == Phase.FINE
        return WatchView(s.phase, if (end) "Fatto!" else r.item.exercise.name, detail, action, left, r.plan.policy.maxHeartRate, left?.let { timed?.totalMs ?: s.restMs }, score.takeIf { end })
    }

    private companion object {
        const val FINITA = "Sessione finita"
        /** Ogni quanto si rimanda lo stato all'orologio anche se non è cambiato. */
        const val RIPETI_MS = 5_000L
        /** Dopo tanto tempo senza che succeda niente la sessione si mette da parte: non deve consumare batteria per ore. */
        const val DIMENTICATA_MS = 45 * 60_000L
        /** Ogni quanto si ricorda di bere un sorso. */
        const val SORSO_MS = 12 * 60_000L
    }
}
