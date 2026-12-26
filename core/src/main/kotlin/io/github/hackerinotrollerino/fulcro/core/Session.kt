@file:UseSerializers(DateSerializer::class)

package io.github.hackerinotrollerino.fulcro.core

import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

/**
 * Sorveglia il battito rispetto al limite scelto. Usata uguale su telefono e orologio.
 * Un solo valore alto può essere un errore di lettura: scatta se resta oltre per [CONFERMA_MS].
 */
class HeartGuard(private val limit: Int?) {
    private var overSince: Long? = null

    /** Vero quando il superamento è confermato. */
    fun sample(now: Long, bpm: Int): Boolean {
        if (Safety.heartStatus(bpm, limit) != HeartStatus.OLTRE) {
            overSince = null
            return false
        }
        val since = overSince ?: now.also { overSince = it }
        return now - since >= CONFERMA_MS
    }

    companion object { const val CONFERMA_MS = 3_000L }
}

/** Allarme al polso: vale anche senza telefono e si spegne con la stessa regola della sessione. */
class WristAlarm(private val limit: Int?) {
    private val guard = HeartGuard(limit)
    private var since: Long? = null
    val active get() = since != null

    fun sample(now: Long, bpm: Int): Boolean {
        val over = guard.sample(now, bpm)
        val start = since
        if (start == null) { if (over) since = now }
        else if (limit == null || (now - start >= SessionRunner.PAUSA_MINIMA_MS && bpm <= limit - SessionRunner.DISCESA)) since = null
        return active
    }

    /** Il telefono ha fatto ripartire la sessione. */
    fun release() { since = null }
}

enum class Phase { PRONTO, SERIE, RECUPERO, FERMO, FINE }

/** Momenti di una serie a tempo: prima ci si mette in posizione, e fra un lato e l'altro ci si gira. */
enum class Step { PREPARATI, TIENI, CAMBIA }

data class Timed(val step: Step, val leftMs: Long, val totalMs: Long, val second: Boolean = false)

@Serializable
data class SessionState(
    val index: Int = 0,
    val set: Int = 1,
    val phase: Phase = Phase.PRONTO,
    val since: Long,
    /** Durata del recupero in corso. */
    val restMs: Long = 0,
    val target: Int,
    val bpm: Int? = null,
    val bpmAt: Long = 0,
    val holds: Int = 0,
    /** Indice della serie da valutare durante il recupero. */
    val toRate: Int? = null,
    /** Da quando la sessione è in pausa. */
    val pausedAt: Long? = null,
    /** Correzioni alle serie già fatte: cambia lo stato, così lo schermo si aggiorna. */
    val edits: Int = 0,
    /** La fermata per il battito è arrivata nell'ultima serie: dopo c'è solo il riepilogo. */
    val last: Boolean = false,
    /** Recupero e obiettivo com'erano prima di un voto oltre il tetto: servono a chi si corregge. */
    val eased: Eased? = null,
)

@Serializable
data class Eased(val restMs: Long, val target: Int)

@Serializable
data class SavedItem(val id: String, val block: Block, val sets: Int, val target: Int, val rest: Int, val reason: String)

/** Una sessione messa da parte, con tutto quello che serve per riprenderla o per chiuderla. [before]: quante serie c'erano già nel diario. */
@Serializable
data class SavedSession(
    val items: List<SavedItem>, val policy: Policy, val date: LocalDate, val startedAt: Long, val savedAt: Long, val away: Long,
    val state: SessionState, val records: List<SetRecord>, val trace: List<HeartSample>, val before: Int,
    /** Le calorie contate dall'orologio fino a quel momento. */
    val kcal: Int? = null,
) {
    /** La sessione chiusa così com'è, all'ora in cui è stata lasciata. */
    fun closed() = record(date, startedAt, savedAt, away, state.holds, records, trace, complete = false).copy(kcal = kcal)

    fun toJson(): String = AppData.json.encodeToString(serializer(), this)

    companion object {
        fun fromJson(text: String): SavedSession? = runCatching { AppData.json.decodeFromString(serializer(), text) }.getOrNull()

        internal fun record(date: LocalDate, from: Long, to: Long, away: Long, holds: Int, records: List<SetRecord>, trace: List<HeartSample>, complete: Boolean) = SessionRecord(
            date, from, to, complete, holds, trace, trace.takeIf { it.isNotEmpty() }?.map { it.bpm }?.average()?.toInt(),
            worked = records.sumOf { Catalog.find(it.exerciseId)?.dose?.seconds(it.counted) ?: 0 }, away = away, unsent = true,
        )
    }
}

/** Svolgimento di una sessione. Non legge mai l'orologio da solo: l'ora arriva sempre da fuori. */
class SessionRunner private constructor(
    val plan: Plan.Session, val date: LocalDate, val startedAt: Long, initial: SessionState, records: List<SetRecord>, beats: List<HeartSample>,
    /** Il tempo in cui non ci si stava allenando. */
    private var away: Long,
    /** L'ultima volta che è cambiato qualcosa: la fase, o l'inizio e la fine di una pausa. */
    private var touched: Long,
) {
    constructor(plan: Plan.Session, date: LocalDate, now: Long) : this(plan, date, now, SessionState(since = now, target = plan.items.first().target), emptyList(), emptyList(), 0, now)

    private val policy = plan.policy
    private val guard = HeartGuard(policy.maxHeartRate)
    private val samples = mutableListOf<Int>()
    private var lastEnd: Pair<Int, Long>? = null
    private var endBpm: Int? = null
    private val done = records.toMutableList()
    private val trace = beats.toMutableList()
    val records: List<SetRecord> get() = done
    val beats: List<HeartSample> get() = trace

    var state = initial
        private set

    val item: PlannedExercise get() = plan.items[state.index]
    val next: PlannedExercise? get() = plan.items.getOrNull(state.index + 1)

    /** Tempo passato nella fase; negativo mentre ci si mette in posizione, fermo durante la pausa. */
    private fun elapsed(now: Long) = (state.pausedAt ?: now) - state.since

    private fun holdMs() = state.target * 1000L

    /** Quante ripetizioni ha contato finora il ritmo, sui due lati insieme; null se non è una serie a ripetizioni. Prima lascia il tempo di mettersi in posizione. */
    fun paced(now: Long): Int? {
        val dose = item.exercise.dose
        if (state.phase != Phase.SERIE || dose !is Dose.Reps) return null
        return ((elapsed(now) - PREPARAZIONE_MS) / (dose.secondsPerRep * 1000L)).toInt().coerceIn(0, total)
    }

    /** Le ripetizioni della serie, sui due lati insieme. */
    val total get() = state.target * if (item.exercise.dose.perSide) 2 else 1

    /** Da quanto non succede niente: una sessione dimenticata va messa da parte. */
    fun idle(now: Long): Long = now - active

    private val active get() = maxOf(state.since, state.pausedAt ?: state.since)

    /** Vero se sono state fatte tutte le serie previste, senza interruzioni. */
    val complete get() = plan.items.all { p -> done.count { it.exerciseId == p.exercise.id && it.done > 0 && !it.stopped } >= p.sets }

    /** A che punto è la serie a tempo; null negli altri momenti. */
    fun timed(now: Long): Timed? {
        val dose = item.exercise.dose
        if (state.phase != Phase.SERIE || dose !is Dose.Seconds) return null
        val e = elapsed(now)
        val hold = holdMs()
        return when {
            e < 0 -> Timed(Step.PREPARATI, -e, PREPARAZIONE_MS)
            e < hold || !dose.perSide -> Timed(Step.TIENI, (hold - e).coerceAtLeast(0), hold)
            e < hold + CAMBIO_LATO_MS -> Timed(Step.CAMBIA, hold + CAMBIO_LATO_MS - e, CAMBIO_LATO_MS, true)
            else -> Timed(Step.TIENI, (2 * hold + CAMBIO_LATO_MS - e).coerceAtLeast(0), hold, true)
        }
    }

    /** Millisecondi del conto alla rovescia sullo schermo; null se non ce n'è uno. */
    fun remaining(now: Long): Long? = if (state.phase == Phase.RECUPERO) (state.restMs - elapsed(now)).coerceAtLeast(0) else timed(now)?.leftMs

    /** Quanta parte della sessione è alle spalle, da 0 a 1 per ogni esercizio. */
    fun progress(index: Int): Float = when {
        state.phase == Phase.FINE || index < state.index -> 1f
        index > state.index -> 0f
        else -> (state.set - 1f) / item.sets
    }

    /**
     * Vero se il tasto principale può rispondere. A ogni fase cambia significato ma resta nello stesso punto:
     * un secondo tocco subito dopo il primo è uno di troppo, e farebbe partire la serie dopo.
     */
    fun ready(now: Long): Boolean = now - touched !in 0 until DOPPIO_TOCCO_MS

    /** Da chiamare prima di ogni cambio di fase. La pausa ancora aperta non è allenamento, e nemmeno un'attesa troppo lunga prima di una serie. */
    private fun leave(now: Long) {
        unpause(now)
        if (state.phase == Phase.PRONTO) away += (now - state.since - ATTESA_MS).coerceAtLeast(0)
        touched = now
    }

    fun start(now: Long) {
        if (state.phase != Phase.PRONTO) return
        leave(now)
        samples.clear()
        lastEnd = null
        val ready = if (item.exercise.dose is Dose.Seconds) PREPARAZIONE_MS else 0
        state = state.copy(phase = Phase.SERIE, since = now + ready, toRate = null, eased = null)
    }

    fun pause(now: Long) {
        if (state.phase != Phase.FINE && state.phase != Phase.FERMO && state.pausedAt == null) {
            state = state.copy(pausedAt = now)
            touched = now
        }
    }

    /** I conti alla rovescia riprendono da dove erano, e la pausa non vale come allenamento. */
    fun unpause(now: Long) {
        val from = state.pausedAt ?: return
        away += (now - from).coerceAtLeast(0)
        touched = now
        state = state.copy(since = state.since + (now - from), pausedAt = null)
    }

    /** Fa avanzare i conti alla rovescia. */
    fun tick(now: Long) {
        if (state.pausedAt != null) return
        when (state.phase) {
            Phase.SERIE -> timed(now)?.let { if (it.step == Step.TIENI && it.leftMs == 0L) finishSet(now) }
            Phase.RECUPERO -> if (remaining(now) == 0L) { leave(now); state = state.copy(phase = Phase.PRONTO, since = now) }
            else -> Unit
        }
    }

    fun finishSet(now: Long, count: Int = state.target) {
        if (state.phase != Phase.SERIE) return
        leave(now)
        record(now, count)
        rest(now)
    }

    /** Dopo una serie: il recupero, o la fine se era l'ultima. */
    private fun rest(now: Long) {
        val rest = item.restSeconds * 1000L
        advance()
        state = if (state.phase == Phase.FINE) state else state.copy(phase = Phase.RECUPERO, since = now, restMs = rest, toRate = done.lastIndex, eased = null)
    }

    /** Interrompe la serie in corso contando solo quanto fatto: nelle serie a tempo lo ricava dal cronometro. */
    fun stopSet(now: Long) {
        if (state.phase != Phase.SERIE) return
        if (timed(now)?.step == Step.PREPARATI) giveUp(now)
        else finishSet(now, if (item.exercise.dose is Dose.Reps) state.target else partial(now))
    }

    /** Interrotta perché non si sta bene: non è un "Fatto". Registra una stima prudente e segna la serie come non finita. */
    fun abortSet(now: Long) {
        if (state.phase != Phase.SERIE) return
        if (elapsed(now) < 0) return giveUp(now)
        val count = partial(now)
        leave(now)
        record(now, count, stopped = true)
        rest(now)
    }

    /** Fermata mentre ci si metteva in posizione: la serie non è mai cominciata. */
    private fun giveUp(now: Long) {
        leave(now)
        state = state.copy(phase = Phase.PRONTO, since = now)
    }

    /** Quanto è stato fatto finora: i secondi del cronometro, oppure le ripetizioni che stanno nel tempo passato. */
    private fun partial(now: Long): Int = when (val dose = item.exercise.dose) {
        is Dose.Reps -> (elapsed(now).coerceAtLeast(0) / dose.seconds(1) / 1000).toInt().coerceAtMost(state.target)
        is Dose.Seconds -> {
            val e = elapsed(now)
            val first = e.coerceIn(0, holdMs())
            val both = if (dose.perSide) (first + (e - holdMs() - CAMBIO_LATO_MS).coerceIn(0, holdMs())) / 2 else first
            (both / 1000).toInt()
        }
    }

    private fun record(now: Long, count: Int, over: Boolean = false, stopped: Boolean = over) {
        done += SetRecord(
            item.exercise.id, date, state.target, count,
            hrAvg = samples.takeIf { it.isNotEmpty() }?.average()?.toInt(), hrPeak = samples.maxOrNull(), overLimit = over,
            stopped = stopped, session = startedAt,
        )
        lastEnd = done.lastIndex to now
        endBpm = samples.lastOrNull()
    }

    private fun advance() {
        val more = state.set < item.sets
        val following = if (more) state.index else state.index + 1
        state = when {
            more -> state.copy(set = state.set + 1)
            following < plan.items.size -> state.copy(index = following, set = 1, target = plan.items[following].target)
            else -> state.copy(phase = Phase.FINE, toRate = done.lastIndex)
        }
    }

    fun skipRest(now: Long) {
        if (state.phase != Phase.RECUPERO) return
        leave(now)
        state = state.copy(phase = Phase.PRONTO, since = now)
    }

    fun skipExercise(now: Long) {
        if (state.phase == Phase.FINE || state.phase == Phase.FERMO) return
        leave(now)
        state = state.copy(set = item.sets, eased = null)
        advance()
        if (state.phase != Phase.FINE) state = state.copy(phase = Phase.PRONTO, since = now)
    }

    fun correct(count: Int) {
        val i = state.toRate ?: return
        done[i] = done[i].copy(done = count.coerceAtLeast(0))
        state = state.copy(edits = state.edits + 1)
    }

    /** Sforzo percepito dell'ultima serie. Oltre il tetto di oggi: più recupero e meno ripetizioni da subito. Se era la faccina sbagliata, torna tutto com'era. */
    fun rate(rpe: Int) {
        val i = state.toRate ?: return
        val before = done[i].rpe ?: 0
        done[i] = done[i].copy(rpe = rpe)
        state = state.copy(edits = state.edits + 1)
        if (state.phase != Phase.RECUPERO && state.phase != Phase.PRONTO) return
        val eased = state.eased
        if (rpe <= policy.maxRpe) {
            if (eased != null) state = state.copy(restMs = eased.restMs, target = eased.target, eased = null)
        } else if (before <= policy.maxRpe) {
            val same = item.exercise.id == done[i].exerciseId
            val step = if (item.exercise.dose is Dose.Seconds) 10 else 2
            state = state.copy(
                restMs = state.restMs + 30_000,
                target = if (same) (state.target - step).coerceAtLeast(minOf(state.target, item.exercise.dose.min)) else state.target,
                eased = Eased(state.restMs, state.target),
            )
        }
    }

    fun heart(now: Long, bpm: Int) {
        if (bpm <= 0) return
        state = state.copy(bpm = bpm, bpmAt = now)
        if (trace.lastOrNull()?.let { now - it.at >= CAMPIONE_MS } != false) trace += HeartSample(now, bpm)
        if (state.phase == Phase.SERIE && state.pausedAt == null && now >= state.since) samples += bpm
        lastEnd?.let { (i, end) ->
            val e = endBpm
            if (e != null && now - end in RIPRESA_MS && done[i].recovery30 == null) done[i] = done[i].copy(recovery30 = (e - bpm).coerceAtLeast(0))
        }
        if (guard.sample(now, bpm) && state.phase != Phase.FERMO && state.phase != Phase.FINE) hold(now)
    }

    private fun hold(now: Long) {
        leave(now)
        if (state.phase == Phase.SERIE && elapsed(now) >= 0) {
            record(now, partial(now).let { if (item.exercise.dose is Dose.Reps) minOf(it, state.target / 2) else it }, over = true)
            advance()
        }
        // Anche nell'ultima serie ci si ferma e si aspetta che il battito scenda: il riepilogo viene dopo.
        state = state.copy(phase = Phase.FERMO, since = now, holds = state.holds + 1, toRate = null, eased = null, last = state.phase == Phase.FINE)
    }

    /** Si riparte solo a battito sceso; se l'orologio non risponde più, dopo una pausa più lunga. */
    fun canResume(now: Long): Boolean {
        if (state.phase != Phase.FERMO) return false
        val waited = now - state.since
        val bpm = state.bpm.takeIf { now - state.bpmAt < BATTITO_VECCHIO_MS } ?: return waited >= PAUSA_SENZA_BATTITO_MS
        val limit = policy.maxHeartRate ?: return true
        return waited >= PAUSA_MINIMA_MS && bpm <= limit - DISCESA
    }

    /** Dopo due fermate non si riparte con la parte principale: resta solo il defaticamento. */
    fun resume(now: Long) {
        if (!canResume(now)) return
        if (state.last) return end(now)
        leave(now)
        if (state.holds >= FERMATE_MASSIME && item.block != Block.DEFATICAMENTO) {
            val cool = plan.items.indexOfLast { it.block == Block.DEFATICAMENTO }
            state = if (cool < 0) state.copy(phase = Phase.FINE) else state.copy(index = cool, set = 1, target = plan.items[cool].target, phase = Phase.PRONTO, since = now)
        } else state = state.copy(phase = Phase.PRONTO, since = now)
    }

    fun end(now: Long) {
        if (state.phase == Phase.FINE) return
        leave(now)
        state = state.copy(phase = Phase.FINE)
    }

    fun summary(now: Long) = SavedSession.record(date, startedAt, now, away, state.holds, done, trace.toList(), complete)

    /** La sessione com'è adesso, da mettere da parte. L'ora è quella dell'ultima cosa successa. */
    fun save(before: Int) = SavedSession(
        plan.items.map { SavedItem(it.exercise.id, it.block, it.sets, it.target, it.restSeconds, it.reason) }, policy, date, startedAt, maxOf(active, touched), away, state, done.toList(), trace.toList(), before,
    )

    companion object {
        /** Riprende una sessione messa da parte; null se nel frattempo un esercizio non c'è più. La serie lasciata a metà si rifà da capo. */
        fun restore(s: SavedSession, now: Long): SessionRunner? {
            val items = s.items.map { PlannedExercise(Catalog.find(it.id) ?: return null, it.block, it.sets, it.target, it.rest, it.reason) }
            if (s.state.index !in items.indices || s.state.phase == Phase.FINE) return null
            val stopped = s.state.phase == Phase.FERMO
            val state = s.state.copy(phase = if (stopped) Phase.FERMO else Phase.PRONTO, since = if (stopped) s.state.since else now, pausedAt = null, bpm = null, bpmAt = 0)
            return SessionRunner(Plan.Session(items, s.policy), s.date, s.startedAt, state, s.records, s.trace, s.away + (now - s.savedAt).coerceAtLeast(0), now)
        }

        const val PREPARAZIONE_MS = 5_000L
        const val CAMBIO_LATO_MS = 5_000L
        const val PAUSA_MINIMA_MS = 60_000L
        const val PAUSA_SENZA_BATTITO_MS = 180_000L
        const val BATTITO_VECCHIO_MS = 15_000L
        const val DISCESA = 15
        const val FERMATE_MASSIME = 2
        /** Quanto si può aspettare prima di una serie senza che smetta di contare come allenamento. */
        const val ATTESA_MS = 120_000L
        /** Per quanto il tasto principale ignora un secondo tocco. Pausa e "Non sto bene" invece rispondono sempre. */
        const val DOPPIO_TOCCO_MS = 700L
        private const val CAMPIONE_MS = 5_000L
        /** Quando si misura di quanto è sceso il battito dopo una serie. */
        private val RIPRESA_MS = 30_000L..45_000L
    }
}

/** Sforzo percepito in parole: i numeri sono quelli della scala di Borg 6-20. */
enum class Feel(val rpe: Int, val label: String) {
    MOLTO_LEGGERO(9, "Molto leggero"), LEGGERO(11, "Leggero"), MEDIO(13, "Un po' duro"), DURO(15, "Duro"), MOLTO_DURO(17, "Molto duro"),
}
