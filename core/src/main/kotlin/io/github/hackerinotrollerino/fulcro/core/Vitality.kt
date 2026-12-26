package io.github.hackerinotrollerino.fulcro.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * La "salute" da 0 a 100: sale ogni giorno in cui ti alleni e scende poco alla volta quando salti.
 * Conta quanto lavori: una sessione dura vale più di una leggera (vedi [Work]). Le sessioni dello stesso giorno si sommano, fino a quanto vale una dura.
 * Vale anche quello che fai altrove, se Connessione Salute lo racconta ([outside]).
 */
class Vitality private constructor(val days: List<Day>, private val today: LocalDate, private val data: AppData) {
    enum class Kind { ALLENATO, RIPOSO, FERMO, SALTATO }

    /** [value]: quanto valeva a fine giornata. */
    class Day(val date: LocalDate, val value: Int, val change: Int, val kind: Kind)

    val value: Int get() = days.lastOrNull()?.value ?: 0

    /** Quanto è cambiata oggi: zero finché la giornata è aperta. */
    val todayChange: Int get() = days.lastOrNull()?.takeIf { it.date == today }?.change ?: 0
    val doneToday: Boolean get() = days.lastOrNull()?.let { it.date == today && it.kind == Kind.ALLENATO } == true

    /** Quanto salirebbe finendo la sessione di oggi, e quanto scenderebbe senza. */
    val gain: Int by lazy { (data.plan(today) as? Plan.Session)?.let(::gain) ?: 0 }
    val loss: Int by lazy { if (doneToday) 0 else -next(days, today, null, frozen = data.stopped(today)).change }

    /** Quanto salirebbe finendo [plan], anche dopo quello che oggi è già stato fatto. */
    fun gain(plan: Plan.Session): Int {
        val before = value - todayChange
        val work = if (doneToday) data.work(today).points else 0.0
        return (rise(before, Work(work + Work.of(plan).points)) - todayChange).coerceAtLeast(0)
    }

    /** Giorni allenati di fila: riposo guadagnato e giorni fermi non interrompono. */
    val run: Int get() = days.takeLastWhile { it.kind != Kind.SALTATO }.count { it.kind == Kind.ALLENATO }

    /** Settimane di fila con almeno [WEEK_GOAL] allenamenti. Quella in corso conta appena ci arriva, e fino a domenica non interrompe. */
    val weeks: Int by lazy {
        val byWeek = days.groupBy { it.date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) }
        var week = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        var count = if (good(byWeek[week])) 1 else 0
        while (true) {
            week = week.minusWeeks(1)
            val l = byWeek[week] ?: break
            if (good(l)) count++ else if (l.count { it.kind == Kind.FERMO } < 4) break
        }
        count
    }

    val best: Int get() = days.maxOfOrNull { it.value } ?: 0

    companion object {
        const val WEEK_GOAL = 3
        /** Allenamenti in sette giorni che valgono un giorno di riposo gratis. */
        const val REST_EARNED = 5
        private const val SPEED = 0.16
        private const val WORST = 6

        private fun good(days: List<Day>?) = days.orEmpty().count { it.kind == Kind.ALLENATO } >= WEEK_GOAL

        /** Sale in fretta quando è bassa, piano vicino a 100, e più il lavoro è duro più sale. */
        fun rise(from: Int, work: Work): Int =
            maxOf(1, (2 * work.share).roundToInt(), ceil((100 - from) * SPEED * work.share).toInt()).coerceAtMost(100 - from)

        /** [work]: il lavoro del giorno, o niente se non ti sei allenato. */
        private fun next(before: List<Day>, date: LocalDate, work: Work?, frozen: Boolean): Day {
            val from = before.lastOrNull()?.value ?: 0
            val kind = when {
                work != null -> Kind.ALLENATO
                frozen -> Kind.FERMO
                before.takeLast(6).count { it.kind == Kind.ALLENATO } >= REST_EARNED -> Kind.RIPOSO
                else -> Kind.SALTATO
            }
            val change = when (kind) {
                Kind.ALLENATO -> rise(from, work!!)
                // Il primo giorno saltato toglie 2, il secondo 4, dal terzo 6.
                Kind.SALTATO -> -(2 * (before.takeLastWhile { it.kind != Kind.ALLENATO }.count { it.kind == Kind.SALTATO } + 1)).coerceAtMost(WORST).coerceAtMost(from)
                else -> 0
            }
            return Day(date, from + change, change, kind)
        }

        private class Memo(val data: AppData, val today: LocalDate, val result: Vitality)
        @Volatile private var memo: Memo? = null

        /** Ricavata dal diario: non c'è un numero da salvare che possa andare fuori posto. Si rifà solo quando cambiano i dati. */
        fun of(d: AppData, today: LocalDate): Vitality =
            memo?.takeIf { it.data === d && it.today == today }?.result ?: count(d, today).also { memo = Memo(d, today, it) }

        private fun count(d: AppData, today: LocalDate): Vitality {
            val outside = d.outside().filterKeys { it <= today }
            val trained = d.sessions.filter { it.counts && it.date <= today }.map { it.date }.toSet() + outside.keys
            val days = mutableListOf<Day>()
            var day = trained.minOrNull() ?: return Vitality(days, today, d)
            val sets = d.history.groupBy { it.date }
            while (day <= today) {
                // La giornata di oggi si chiude solo allenandosi: prima di mezzanotte non si perde niente.
                if (day < today || day in trained) d.stopped(day).let { off -> days += next(days, day, if (day in trained) work(sets[day].orEmpty(), outside[day], felt = !off) else null, off) }
                day = day.plusDays(1)
            }
            return Vitality(days, today, d)
        }
    }
}

/** Il lavoro fatto in un giorno. Se non era un giorno da spingere, averlo sentito duro non aggiunge valore. */
fun AppData.work(day: LocalDate) = work(history.filter { it.date == day }, outside(day)[day], felt = !stopped(day))

private fun work(sets: List<SetRecord>, outside: List<Sweat>?, felt: Boolean) =
    Work(Work.of(sets, felt).points + outside.orEmpty().sumOf { Work.of(it.minutes, it.activity!!.rpe).points })

/** Uno sforzo vero conta da venti minuti in su; una camminata o lo yoga da mezz'ora. */
private const val TRAINING_MINUTES = 20
private const val GENTLE_MINUTES = 30
private const val GENTLE_RPE = 10

/** Gli allenamenti fatti con altre app che bastano per la giornata, giorno per giorno. Quello che si sovrappone a una sessione di Fulcro non si conta due volte. [only]: un giorno solo. */
fun AppData.outside(only: LocalDate? = null, zone: ZoneId = ZoneId.systemDefault()): Map<LocalDate, List<Sweat>> =
    activities.map { Water.date(it.start, zone) }.distinct().filter { only == null || it == only }.associateWith { day ->
        Water.sweat(this, day, zone).filter { s -> s.activity != null && s.minutes >= if (s.activity.rpe <= GENTLE_RPE) GENTLE_MINUTES else TRAINING_MINUTES }
    }.filterValues { it.isNotEmpty() }

/** L'uscita di ieri o di oggi che ha già fatto lavorare le gambe, se c'è stata. */
fun AppData.legs(today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Activity? =
    activities.lastOrNull { it.legs && it.rpe > GENTLE_RPE && it.end - it.start >= 30 * 60_000L && Water.date(it.start, zone) in today.minusDays(1)..today }

/** Un giorno in cui non allenarsi era giusto: malessere, pausa per un sintomo, oppure recupero basso. */
fun AppData.stopped(day: LocalDate): Boolean = symptoms.any { s ->
    val until = if (!s.symptom.serious) s.date.plusDays(1) else if (s.cleared) s.clearedOn ?: s.date.plusDays(1) else LocalDate.MAX
    day in s.date..until
} || readiness(day).level == ReadinessLevel.RECUPERO

/** Un traguardo: [have] su [need]. [on]: il giorno in cui è stato raggiunto. */
class Goal(val id: String, val family: Family, val need: Int, val have: Int, val on: LocalDate?) {
    enum class Family { SALUTE, SESSIONI, SETTIMANE, ORE, ESERCIZI }

    val done get() = on != null
    val title: String get() = when (family) {
        Family.SALUTE -> "Salute a $need"
        Family.SESSIONI -> if (need == 1) "Prima sessione" else "$need sessioni"
        Family.SETTIMANE -> "$need settimane di fila"
        Family.ORE -> if (need == 1) "Prima ora" else "$need ore di allenamento"
        Family.ESERCIZI -> if (need == Catalog.all.size) "Tutti gli esercizi provati" else "$need esercizi provati"
    }
}

object Goals {
    private val steps = mapOf(
        Goal.Family.SALUTE to listOf(25, 50, 75, 100), Goal.Family.SESSIONI to listOf(1, 5, 10, 25, 50, 100, 200, 365),
        Goal.Family.SETTIMANE to listOf(2, 4, 8, 12, 26, 52), Goal.Family.ORE to listOf(1, 5, 10, 25, 50, 100),
        Goal.Family.ESERCIZI to listOf(10, 20, 30, Catalog.all.size),
    )

    fun of(d: AppData, today: LocalDate): List<Goal> {
        val vitality = Vitality.of(d, today)
        val sessions = d.sessions.filter { it.counts }.sortedBy { it.startedAt }
        /** Il valore giorno per giorno: serve per sapere quando un traguardo è stato raggiunto. */
        val tracks: Map<Goal.Family, List<Pair<LocalDate, Int>>> = mapOf(
            Goal.Family.SALUTE to vitality.days.map { it.date to it.value },
            Goal.Family.SESSIONI to sessions.mapIndexed { i, s -> s.date to i + 1 },
            Goal.Family.SETTIMANE to weeks(vitality.days),
            Goal.Family.ORE to sessions.runningFold(LocalDate.MIN to 0) { (_, m), s -> s.date to m + s.minutes }.drop(1).map { (day, m) -> day to m / 60 },
            Goal.Family.ESERCIZI to HashSet<String>().let { seen -> d.history.map { r -> seen += r.exerciseId; r.date to seen.size } },
        )
        return steps.flatMap { (family, needs) ->
            val track = tracks.getValue(family)
            val now = when (family) { Goal.Family.SALUTE -> vitality.value; Goal.Family.SETTIMANE -> vitality.weeks; else -> track.lastOrNull()?.second ?: 0 }
            needs.map { need -> Goal("${family.name}$need", family, need, now, track.firstOrNull { it.second >= need }?.first) }
        }
    }

    /** Le settimane di fila, nel giorno in cui ognuna arriva all'obiettivo. */
    private fun weeks(days: List<Vitality.Day>): List<Pair<LocalDate, Int>> {
        var row = 0
        return days.groupBy { it.date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) }.values.mapNotNull { week ->
            val reached = week.filter { it.kind == Vitality.Kind.ALLENATO }.getOrNull(Vitality.WEEK_GOAL - 1)
            if (reached != null) reached.date to ++row
            else { if (week.count { it.kind == Vitality.Kind.FERMO } < 4) row = 0; null }
        }
    }

    /** Il prossimo traguardo di ogni famiglia, dal più vicino. */
    fun next(goals: List<Goal>): List<Goal> =
        goals.groupBy { it.family }.values.mapNotNull { l -> l.firstOrNull { !it.done } }.sortedByDescending { it.have.toFloat() / it.need }
}

/** Un esercizio in cui l'ultima volta sei arrivato più in là di sempre, dentro quello che il programma chiedeva. */
class Advance(val exercise: Exercise, val from: Int, val to: Int)

object Steps {
    /** Confronta le serie della sessione con tutte quelle di prima. Quello fatto oltre il richiesto non conta: non è una gara. */
    fun of(before: List<SetRecord>, session: List<SetRecord>): List<Advance> = session.groupBy { it.exerciseId }.mapNotNull { (id, now) ->
        val old = before.filter { it.exerciseId == id }.maxOfOrNull { minOf(it.done, it.target) } ?: return@mapNotNull null
        val top = now.maxOf { minOf(it.done, it.target) }
        Catalog.find(id)?.takeIf { top > old }?.let { Advance(it, old, top) }
    }.sortedByDescending { (it.to - it.from).toFloat() / it.from.coerceAtLeast(1) }
}
