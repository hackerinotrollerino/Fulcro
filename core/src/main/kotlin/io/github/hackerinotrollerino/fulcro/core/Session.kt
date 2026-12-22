package io.github.hackerinotrollerino.fulcro.core

import java.time.LocalDate

/**
 * Sorveglia il battito rispetto al limite del medico. Usata uguale su telefono e orologio.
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
)

/** Svolgimento di una sessione. Non legge mai l'orologio da solo: l'ora arriva sempre da fuori. */
class SessionRunner(val plan: Plan.Session, private val date: LocalDate, now: Long) {
    private val policy = plan.policy
    private val guard = HeartGuard(policy.maxHeartRate)
    private val samples = mutableListOf<Int>()
    private var lastEnd: Pair<Int, Long>? = null
    private var endBpm: Int? = null
    private val done = mutableListOf<SetRecord>()
    private val trace = mutableListOf<HeartSample>()
    val startedAt = now
    val records: List<SetRecord> get() = done

    var state = SessionState(since = now, target = plan.items.first().target)
        private set

    val item: PlannedExercise get() = plan.items[state.index]
    val next: PlannedExercise? get() = plan.items.getOrNull(state.index + 1)

    /** Millisecondi che mancano nella serie a tempo o nel recupero; null se non c'è un conto alla rovescia. */
    fun remaining(now: Long): Long? = when (state.phase) {
        Phase.SERIE -> if (item.exercise.dose is Dose.Seconds) workMs() - (now - state.since) else null
        Phase.RECUPERO -> state.restMs - (now - state.since)
        else -> null
    }?.coerceAtLeast(0)

    /** Nelle serie a tempo per lato: vero nella seconda metà. */
    fun secondSide(now: Long): Boolean =
        state.phase == Phase.SERIE && item.exercise.dose is Dose.Seconds && item.exercise.dose.perSide && now - state.since >= workMs() / 2

    private fun workMs() = item.exercise.dose.seconds(state.target) * 1000L

    fun start(now: Long) {
        if (state.phase != Phase.PRONTO) return
        samples.clear()
        lastEnd = null
        state = state.copy(phase = Phase.SERIE, since = now, toRate = null)
    }

    /** Fa avanzare i conti alla rovescia. */
    fun tick(now: Long) {
        when (state.phase) {
            Phase.SERIE -> if (remaining(now) == 0L) finishSet(now)
            Phase.RECUPERO -> if (remaining(now) == 0L) state = state.copy(phase = Phase.PRONTO, since = now)
            else -> Unit
        }
    }

    fun finishSet(now: Long, count: Int = state.target) {
        if (state.phase != Phase.SERIE) return
        record(now, count, false)
        val rest = item.restSeconds * 1000L
        advance()
        state = if (state.phase == Phase.FINE) state else state.copy(phase = Phase.RECUPERO, since = now, restMs = rest, toRate = done.lastIndex)
    }

    /** Interrompe la serie in corso contando solo quanto fatto: nelle serie a tempo lo ricava dal cronometro. */
    fun stopSet(now: Long) {
        if (state.phase != Phase.SERIE) return
        finishSet(now, partial(now))
    }

    private fun partial(now: Long): Int = when (item.exercise.dose) {
        is Dose.Seconds -> (state.target * (now - state.since) / workMs()).toInt().coerceIn(0, state.target)
        is Dose.Reps -> state.target
    }

    private fun record(now: Long, count: Int, over: Boolean) {
        done += SetRecord(
            item.exercise.id, date, state.target, count,
            hrAvg = samples.takeIf { it.isNotEmpty() }?.average()?.toInt(), hrPeak = samples.maxOrNull(), overLimit = over,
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
        if (state.phase == Phase.RECUPERO) state = state.copy(phase = Phase.PRONTO, since = now)
    }

    fun skipExercise(now: Long) {
        if (state.phase == Phase.FINE || state.phase == Phase.FERMO) return
        state = state.copy(set = item.sets)
        advance()
        if (state.phase != Phase.FINE) state = state.copy(phase = Phase.PRONTO, since = now)
    }

    fun correct(count: Int) {
        val i = state.toRate ?: return
        done[i] = done[i].copy(done = count.coerceAtLeast(0))
    }

    /** Sforzo percepito dell'ultima serie. Oltre il tetto di oggi: più recupero e meno ripetizioni da subito. */
    fun rate(rpe: Int) {
        val i = state.toRate ?: return
        val before = done[i].rpe ?: 0
        done[i] = done[i].copy(rpe = rpe)
        if (rpe > policy.maxRpe && before <= policy.maxRpe && state.phase == Phase.RECUPERO) {
            val same = item.exercise.id == done[i].exerciseId
            val step = if (item.exercise.dose is Dose.Seconds) 10 else 2
            state = state.copy(
                restMs = state.restMs + 30_000,
                target = if (same) (state.target - step).coerceAtLeast(minOf(state.target, item.exercise.dose.min)) else state.target,
            )
        }
    }

    fun heart(now: Long, bpm: Int) {
        if (bpm <= 0) return
        state = state.copy(bpm = bpm, bpmAt = now)
        if (trace.lastOrNull()?.let { now - it.at >= CAMPIONE_MS } != false) trace += HeartSample(now, bpm)
        if (state.phase == Phase.SERIE) samples += bpm
        lastEnd?.let { (i, end) ->
            val e = endBpm
            if (e != null && now - end in 60_000L..75_000L && done[i].recovery60 == null) done[i] = done[i].copy(recovery60 = (e - bpm).coerceAtLeast(0))
        }
        if (guard.sample(now, bpm) && state.phase != Phase.FERMO && state.phase != Phase.FINE) hold(now)
    }

    private fun hold(now: Long) {
        if (state.phase == Phase.SERIE) {
            record(now, partial(now).let { if (item.exercise.dose is Dose.Reps) minOf(it, state.target / 2) else it }, true)
            advance()
        }
        state = state.copy(phase = if (state.phase == Phase.FINE) Phase.FINE else Phase.FERMO, since = now, holds = state.holds + 1, toRate = null)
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
        if (state.holds >= FERMATE_MASSIME && item.block != Block.DEFATICAMENTO) {
            val cool = plan.items.indexOfLast { it.block == Block.DEFATICAMENTO }
            state = if (cool < 0) state.copy(phase = Phase.FINE) else state.copy(index = cool, set = 1, target = plan.items[cool].target, phase = Phase.PRONTO, since = now)
        } else state = state.copy(phase = Phase.PRONTO, since = now)
    }

    fun end() {
        state = state.copy(phase = Phase.FINE)
    }

    fun summary(now: Long, completed: Boolean) = SessionRecord(date, startedAt, now, completed, state.holds, trace.toList())

    companion object {
        const val PAUSA_MINIMA_MS = 60_000L
        const val PAUSA_SENZA_BATTITO_MS = 180_000L
        const val BATTITO_VECCHIO_MS = 15_000L
        const val DISCESA = 15
        const val FERMATE_MASSIME = 2
        private const val CAMPIONE_MS = 5_000L
    }
}

/** Sforzo percepito in parole: i numeri sono quelli della scala di Borg 6-20. */
enum class Feel(val rpe: Int, val label: String) {
    MOLTO_LEGGERO(9, "Molto leggero"), LEGGERO(11, "Leggero"), MEDIO(13, "Un po' duro"), DURO(15, "Duro"), MOLTO_DURO(17, "Molto duro"),
}
