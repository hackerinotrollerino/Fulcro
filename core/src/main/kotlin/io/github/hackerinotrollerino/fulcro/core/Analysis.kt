package io.github.hackerinotrollerino.fulcro.core

import java.time.LocalDate

enum class Trend(val label: String) { MIGLIORA("In miglioramento"), STABILE("Stabile"), PEGGIORA("Più faticoso"), POCHI_DATI("Servono più dati") }

data class ExerciseStats(
    val exercise: Exercise, val sessions: Int, val fatigue: Double, val avgRpe: Double?, val avgHr: Double?, val trend: Trend,
)

data class AreaNeed(val area: Area, val score: Double, val reasons: List<String>)

object Analysis {
    /** Serie in una settimana oltre le quali un muscolo ha lavorato bene. */
    private const val SERIE_PIENE = 10.0

    /** Quanto ha lavorato ogni muscolo negli ultimi 7 giorni, da 0 a 1: una serie vale metà dove il muscolo aiuta soltanto. */
    fun muscleLoad(history: List<SetRecord>, today: LocalDate): Map<Muscle, Double> {
        val load = mutableMapOf<Muscle, Double>()
        for (s in history) {
            if (s.date <= today.minusDays(7) || s.date > today || s.done == 0) continue
            val e = Catalog.find(s.exerciseId) ?: continue
            e.primary.forEach { load.merge(it, 1.0, Double::plus) }
            e.secondary.forEach { load.merge(it, 0.5, Double::plus) }
        }
        return load.mapValues { (it.value / SERIE_PIENE).coerceAtMost(1.0) }
    }

    /** Serie desiderate in 14 giorni. */
    private val target = mapOf(
        Area.SPINTA to 12, Area.CORE to 12, Area.GAMBE to 12, Area.TRAZIONE to 10, Area.FIATO to 8,
        Area.POSTURA to 10, Area.MOBILITA to 6, Area.EQUILIBRIO to 2, Area.RESPIRO to 2,
    )

    /** Piccola spinta a postura e schiena, che a corpo libero si trascurano facilmente. */
    val defaultPriority = mapOf(Area.POSTURA to 8, Area.TRAZIONE to 5)

    /** Fatica 0-1: media pesata dei soli dati presenti. [restingHr] serve per leggere il battito. */
    fun fatigue(sets: List<SetRecord>, restingHr: Int?): Double? {
        val parts = mutableListOf<Pair<Double, Double>>()
        sets.mapNotNull { it.rpe }.takeIf { it.isNotEmpty() }?.let { parts += (it.average() - 6) / 14 to 0.45 }
        sets.filter { it.target > 0 }.takeIf { it.isNotEmpty() }
            ?.let { l -> parts += l.map { 1 - it.done.toDouble() / it.target }.average() to 0.2 }
        if (restingHr != null) sets.mapNotNull { it.hrAvg }.takeIf { it.isNotEmpty() }
            ?.let { parts += (it.average() - restingHr) / 70 to 0.2 }
        // In mezzo minuto il battito scende di poco più della metà che in uno intero.
        sets.mapNotNull { s -> s.recovery30?.let { it / 18.0 } ?: s.recovery60?.let { it / 30.0 } }.takeIf { it.isNotEmpty() }?.let { parts += 1 - it.average() to 0.15 }
        if (parts.isEmpty()) return null
        return parts.sumOf { (v, w) -> v.coerceIn(0.0, 1.0) * w } / parts.sumOf { it.second }
    }

    /** Ogni giorno la media dei sette fino a quello: nelle misure che ballano si vede dove si sta andando. */
    fun rolling(points: List<Pair<LocalDate, Double>>): List<Pair<LocalDate, Double>> =
        points.map { (day, _) -> day to points.filter { it.first <= day && it.first > day.minusDays(7) }.map { it.second }.average() }

    fun trend(sets: List<SetRecord>, restingHr: Int?): Trend {
        val days = sets.groupBy { it.date }.toSortedMap().values.mapNotNull { fatigue(it, restingHr) }
        if (days.size < 4) return Trend.POCHI_DATI
        val half = days.size / 2
        val diff = days.takeLast(half).average() - days.take(half).average()
        return if (diff < -0.05) Trend.MIGLIORA else if (diff > 0.05) Trend.PEGGIORA else Trend.STABILE
    }

    /** Dal più faticoso al meno faticoso. */
    fun exerciseStats(history: List<SetRecord>, restingHr: Int?): List<ExerciseStats> =
        history.groupBy { it.exerciseId }.mapNotNull { (id, sets) ->
            val exercise = Catalog.find(id) ?: return@mapNotNull null
            val recentDays = sets.map { it.date }.distinct().sorted().takeLast(5).toSet()
            val recent = sets.filter { it.date in recentDays }
            val f = fatigue(recent, restingHr) ?: return@mapNotNull null
            ExerciseStats(
                exercise, sets.distinctBy { it.date }.size, f,
                recent.mapNotNull { it.rpe }.takeIf { it.isNotEmpty() }?.average(),
                recent.mapNotNull { it.hrAvg }.takeIf { it.isNotEmpty() }?.average(),
                trend(sets, restingHr),
            )
        }.sortedByDescending { it.fatigue }

    /**
     * Quanto ogni area ha bisogno di lavoro, da 0 a 100: esito del test iniziale (40), poco allenata
     * negli ultimi 14 giorni (30), fatica (30), più la priorità. [test] va da 0 (debole) a 100 (forte).
     */
    fun needs(
        history: List<SetRecord>, today: LocalDate, restingHr: Int? = null,
        test: Map<Area, Int> = emptyMap(), priority: Map<Area, Int> = defaultPriority,
    ): List<AreaNeed> {
        val recent = history.filter { it.date > today.minusDays(14) && it.date <= today }.groupBy { Catalog.find(it.exerciseId)?.area }
        return Area.entries.map { area ->
            val sets = recent[area].orEmpty()
            val reasons = mutableListOf<String>()
            val tested = test[area]
            val fromTest = 40 * (1 - (tested ?: 50).coerceIn(0, 100) / 100.0)
            if (tested != null && tested < 40) reasons += "Punto debole nel test"
            val missing = 1 - (sets.size.toDouble() / target.getValue(area)).coerceAtMost(1.0)
            if (missing > 0.5 && history.isNotEmpty()) reasons += "Poco allenata nelle ultime due settimane"
            val fatigue = fatigue(sets, restingHr)
            if (fatigue != null && fatigue > 0.5) reasons += "Qui fai più fatica"
            val score = fromTest + 30 * missing + 30 * (fatigue ?: 0.3) + (priority[area] ?: 0)
            AreaNeed(area, score.coerceIn(0.0, 100.0), reasons)
        }.sortedByDescending { it.score }
    }
}
