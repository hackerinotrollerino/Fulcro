package io.github.hackerinotrollerino.fulcro.core

import java.time.LocalDate

enum class Block(val label: String) { RISCALDAMENTO("Riscaldamento"), POSTURA("Postura"), PRINCIPALE("Parte principale"), DEFATICAMENTO("Defaticamento") }

data class PlannedExercise(
    val exercise: Exercise, val block: Block, val sets: Int, val target: Int, val restSeconds: Int, val reason: String,
) {
    /** Include il recupero e il tempo per cambiare posizione. */
    val seconds get() = sets * (exercise.dose.seconds(target) + restSeconds) + Planner.CAMBIO_SECONDI
}

sealed interface Plan {
    data class Session(val items: List<PlannedExercise>, val policy: Policy) : Plan {
        val seconds get() = items.sumOf { it.seconds }

        /** Le aree della parte principale, da quella con più tempo. */
        val focus: List<Area> get() = items.filter { it.block == Block.PRINCIPALE }.groupBy { it.exercise.area }
            .entries.sortedByDescending { (_, l) -> l.sumOf { it.seconds } }.map { it.key }
    }
    data class Blocked(val symptom: SymptomRecord) : Plan
}

object Planner {
    const val CAMBIO_SECONDI = 20
    const val MINUTI_MINIMI = 10
    private const val GIORNI_FORZA_SETTIMANA = 3
    /** Nei primi giorni i muscoli si abituano: due serie, poi tre. */
    const val GIORNI_AVVIO = 3
    /** Livello di partenza di chi non ha fatto il test. */
    private const val LIVELLO_MEDIO = 50

    /** Giorni con almeno una serie di forza non leggera. */
    fun strengthDays(history: List<SetRecord>): Set<LocalDate> = history.filter {
        val e = Catalog.find(it.exerciseId)
        e != null && e.area.isStrength && e.effort > Effort.LEGGERO
    }.map { it.date }.toSet()

    /** Massimo 3 giorni di forza su 7 e mai 3 di fila: è nel recupero che i muscoli crescono. */
    fun strengthRestDue(history: List<SetRecord>, today: LocalDate): Boolean {
        val days = strengthDays(history)
        val week = days.count { it < today && it > today.minusDays(7) }
        return week >= GIORNI_FORZA_SETTIMANA || (today.minusDays(1) in days && today.minusDays(2) in days)
    }

    private fun lastDay(id: String, history: List<SetRecord>): List<SetRecord> {
        val own = history.filter { it.exerciseId == id }
        val day = own.maxOfOrNull { it.date }
        return own.filter { it.date == day }
    }

    /** Padroneggiato: ultimi due allenamenti completi al massimo delle ripetizioni, senza arrivare al limite. */
    fun mastered(id: String, history: List<SetRecord>): Boolean {
        val exercise = Catalog.find(id) ?: return false
        val last = history.filter { it.exerciseId == id }.groupBy { it.date }.toSortedMap().values.toList().takeLast(2)
        return last.size == 2 && last.flatten().all {
            it.done >= it.target && it.target >= exercise.dose.max && !it.overLimit && (it.rpe ?: 20) <= 13
        }
    }

    /** Troppo duro per ora: già al minimo, l'ultima volta non è riuscito o è stato durissimo. */
    fun tooHard(exercise: Exercise, history: List<SetRecord>): Boolean =
        lastDay(exercise.id, history).any { it.target <= exercise.dose.min && (it.done < it.target || (it.rpe ?: 0) >= 17) }

    /** Una variante si apre con il livello uscito dal test o padroneggiando quella prima. */
    fun unlocked(exercise: Exercise, history: List<SetRecord>, test: Map<Area, Int>): Boolean {
        val easier = exercise.easier ?: return true
        if (mastered(easier, history)) return true
        if (tooHard(exercise, history)) return false
        val level = test[exercise.area] ?: LIVELLO_MEDIO
        return level >= when (exercise.effort) { Effort.LEGGERO -> 0; Effort.MODERATO -> 40; else -> 75 }
    }

    /** Sale in fretta se è stato facile, piano se è stato giusto, scende subito se è stato troppo. */
    fun nextTarget(exercise: Exercise, history: List<SetRecord>, policy: Policy): Int {
        val dose = exercise.dose
        val last = lastDay(exercise.id, history).ifEmpty { return dose.min }
        val target = last.maxOf { it.target }
        val step = if (dose is Dose.Seconds) 5 else 1
        val rpe = last.mapNotNull { it.rpe }.takeIf { it.size == last.size }?.max()
        val next = when {
            last.any { it.overLimit || it.done < it.target || (it.rpe ?: 0) > policy.maxRpe } -> target - 2 * step
            rpe == null || rpe >= policy.maxRpe -> target
            rpe <= 9 -> target + 3 * step
            rpe <= 11 -> target + 2 * step
            else -> target + step
        }
        return next.coerceIn(dose.min, dose.max)
    }

    fun plan(
        today: LocalDate, minutes: Int, limits: Limits, readiness: Readiness, history: List<SetRecord>,
        symptoms: List<SymptomRecord> = emptyList(), needs: List<AreaNeed> = Analysis.needs(history, today),
        gear: Set<Gear> = Gear.entries.toSet(), test: Map<Area, Int> = emptyMap(),
    ): Plan {
        Safety.blockingSymptom(symptoms)?.let { return Plan.Blocked(it) }
        val policy = Safety.policy(limits, readiness).let {
            if (it.strength && strengthRestDue(history, today)) it.copy(strength = false, notes = it.notes + "Oggi i muscoli recuperano: fiato e mobilità.") else it
        }
        val usable = Catalog.all.filter { e -> Safety.allows(e, policy) && gear.containsAll(e.gear) && unlocked(e, history, test) }
        // Chi fa le flessioni a terra non torna a quelle al muro.
        val surpassed = usable.flatMap { e -> generateSequence(e.easier) { Catalog.get(it).easier } }.toSet()
        val lastDone = history.groupBy { it.exerciseId }.mapValues { (_, s) -> s.maxOf { it.date } }
        val byNeed = needs.associateBy { it.area }
        val used = mutableSetOf<String>()

        /** Quello che manca da più tempo, a parità il più impegnativo: così gli esercizi ruotano. */
        fun pick(area: Area): Exercise? = usable.filter { it.area == area && it.id !in used && it.id !in surpassed }
            .sortedWith(compareBy<Exercise> { lastDone[it.id] ?: LocalDate.MIN }.thenByDescending { it.effort }).firstOrNull()

        fun make(e: Exercise, block: Block, sets: Int, why: String): PlannedExercise {
            used += e.id
            val pause = when (e.effort) { Effort.LEGGERO -> 20; Effort.MODERATO -> 45; Effort.IMPEGNATIVO -> 75; Effort.INTENSO -> 90 }
            return PlannedExercise(e, block, sets, nextTarget(e, history, policy), pause, why)
        }

        val seasoned = history.distinctBy { it.date }.size >= GIORNI_AVVIO
        val budget = maxOf(minutes, MINUTI_MINIMI) * 60
        val warm = buildList {
            add(PlannedExercise(Catalog.get("marcia"), Block.RISCALDAMENTO, 1, 40, 10, "Scalda le gambe e il fiato").also { used += it.exercise.id })
            if (minutes >= 15) add(make(Catalog.get("gatto_mucca"), Block.RISCALDAMENTO, 1, "Scioglie la schiena"))
        }
        // Il defaticamento si prenota prima della parte principale: non salta mai.
        val cool = buildList {
            add(make(Catalog.get("apertura_petto"), Block.DEFATICAMENTO, 1, "Allunga il petto dopo il lavoro"))
            if (minutes >= 35) add(make(Catalog.get("respirazione"), Block.DEFATICAMENTO, 1, "Riporta giù il battito"))
        }
        var left = budget - (warm + cool).sumOf { it.seconds }

        val posture = mutableListOf<PlannedExercise>()
        repeat(if (minutes < 35) 1 else 2) {
            val e = pick(Area.POSTURA) ?: return@repeat
            val item = make(e, Block.POSTURA, if (minutes < 20) 1 else 2, "Schiena dritta, un po' ogni volta")
            if (item.seconds <= left || posture.isEmpty()) { posture += item; left -= item.seconds } else used -= e.id
        }

        val main = mutableListOf<PlannedExercise>()
        val byWeakness = needs.map { it.area }
        val strength = byWeakness.filter { it.isStrength }
        val rest = byWeakness.filter { it == Area.MOBILITA || it == Area.EQUILIBRIO }
        // Nei giorni di forza ogni giro tocca tutto il corpo; negli altri comandano fiato e mobilità.
        val order = if (policy.strength) strength + Area.FIATO else listOf(Area.FIATO) + rest + strength
        val most = maxOf(3, minutes / 5) // Pochi esercizi fatti bene: cambiare posizione di continuo stanca e basta.
        var progress = true
        while (progress) {
            progress = false
            for (area in if (main.isEmpty()) order else (order + rest).distinct()) {
                if (main.size >= most) break
                val e = pick(area) ?: continue
                val why = byNeed[area]?.reasons?.firstOrNull() ?: area.label
                val item = listOf(3, 2, 1).filter { it < 3 || (readiness.level == ReadinessLevel.PIENO && seasoned) }
                    .map { make(e, Block.PRINCIPALE, it, why) }.firstOrNull { it.seconds <= left }
                if (item == null) { used -= e.id; continue }
                main += item; left -= item.seconds; progress = true
            }
        }
        // Prima la forza, a muscoli freschi, poi il fiato, poi il resto.
        val turn = { a: Area -> if (a.isStrength) 0 else if (a == Area.FIATO) 1 else 2 }
        return Plan.Session(warm + posture + main.sortedWith(compareBy<PlannedExercise> { turn(it.exercise.area) }.thenByDescending { it.exercise.effort }) + cool, policy)
    }
}
