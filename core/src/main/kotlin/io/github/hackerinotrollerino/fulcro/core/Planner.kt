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
    }
    data class Blocked(val symptom: SymptomRecord) : Plan
}

object Planner {
    const val CAMBIO_SECONDI = 20
    const val MINUTI_MINIMI = 10
    private const val GIORNI_FORZA_SETTIMANA = 3
    /** Prima di questi giorni di allenamento il corpo si sta ancora abituando: al massimo due serie. */
    const val GIORNI_AVVIO = 6

    /** Giorni con almeno una serie di forza non leggera. */
    fun strengthDays(history: List<SetRecord>): Set<LocalDate> = history.filter {
        val e = Catalog.find(it.exerciseId)
        e != null && e.area.isStrength && e.effort > Effort.LEGGERO
    }.map { it.date }.toSet()

    /** Massimo 3 giorni di forza su 7 e mai 3 di fila. */
    fun strengthRestDue(history: List<SetRecord>, today: LocalDate): Boolean {
        val days = strengthDays(history)
        val week = days.count { it < today && it > today.minusDays(7) }
        return week >= GIORNI_FORZA_SETTIMANA || (today.minusDays(1) in days && today.minusDays(2) in days)
    }

    /** Padroneggiato: ultimi due allenamenti completi, con sforzo contenuto e battito nei limiti. */
    fun mastered(id: String, history: List<SetRecord>): Boolean {
        val exercise = Catalog.find(id) ?: return false
        val last = history.filter { it.exerciseId == id }.groupBy { it.date }.toSortedMap().values.toList().takeLast(2)
        return last.size == 2 && last.flatten().all {
            it.done >= it.target && it.target >= exercise.dose.max && !it.overLimit && (it.rpe ?: 20) <= Safety.RPE_PRUDENTE + 1
        }
    }

    /** Sale poco alla volta se è andata bene, scende subito se è stata dura. */
    fun nextTarget(exercise: Exercise, history: List<SetRecord>, policy: Policy): Int {
        val dose = exercise.dose
        val own = history.filter { it.exerciseId == exercise.id }
        val day = own.maxOfOrNull { it.date } ?: return dose.min
        val last = own.filter { it.date == day }
        val target = last.maxOf { it.target }
        val step = if (dose is Dose.Seconds) 5 else 1
        val next = when {
            last.any { it.overLimit || it.done < it.target || (it.rpe ?: 0) > policy.maxRpe } -> target - 2 * step
            last.all { it.rpe != null && it.rpe <= policy.maxRpe - 1 } -> target + step
            else -> target
        }
        return next.coerceIn(dose.min, dose.max)
    }

    fun plan(
        today: LocalDate, minutes: Int, limits: MedicalLimits, readiness: Readiness, history: List<SetRecord>,
        symptoms: List<SymptomRecord> = emptyList(), needs: List<AreaNeed> = Analysis.needs(history, today),
        gear: Set<Gear> = Gear.entries.toSet(),
    ): Plan {
        Safety.blockingSymptom(symptoms)?.let { return Plan.Blocked(it) }
        val rest = strengthRestDue(history, today)
        val policy = Safety.policy(limits, readiness, today).let {
            if (rest && it.strengthAllowed) it.copy(strengthAllowed = false, notes = it.notes + "Oggi i muscoli recuperano: niente forza.") else it
        }
        val usable = Catalog.all.filter { e ->
            Safety.allows(e, policy) && gear.containsAll(e.gear) && (e.easier == null || mastered(e.easier, history))
        }
        val lastDone = history.groupBy { it.exerciseId }.mapValues { (_, s) -> s.maxOf { it.date } }
        val byNeed = needs.associateBy { it.area }
        val used = mutableSetOf<String>()

        /** Preferisce la variante più avanzata sbloccata, poi quella che manca da più tempo. */
        fun pick(area: Area): Exercise? = usable.filter { it.area == area && it.id !in used }
            .sortedWith(compareByDescending<Exercise> { it.easier != null }.thenBy { lastDone[it.id] ?: LocalDate.MIN }.thenBy { it.id })
            .firstOrNull()

        fun make(e: Exercise, block: Block, sets: Int, why: String): PlannedExercise {
            used += e.id
            val pause = when (e.effort) { Effort.LEGGERO -> 20; Effort.MODERATO -> 60; Effort.IMPEGNATIVO -> 90 }
            return PlannedExercise(e, block, sets, nextTarget(e, history, policy), pause, why)
        }

        val seasoned = history.distinctBy { it.date }.size >= GIORNI_AVVIO
        val budget = maxOf(minutes, MINUTI_MINIMI) * 60
        val warm = listOf(
            make(Catalog.get("respirazione"), Block.RISCALDAMENTO, 1, "Prepara il respiro"),
            make(Catalog.get("gatto_mucca"), Block.RISCALDAMENTO, 1, "Scioglie la schiena"),
        )
        // Il defaticamento si prenota prima della parte principale: non salta mai.
        val cool = listOf(make(Catalog.get("apertura_petto"), Block.DEFATICAMENTO, 1, "Riapre il petto e abbassa il battito"))
        var left = budget - (warm + cool).sumOf { it.seconds }

        val posture = mutableListOf<PlannedExercise>()
        val postureCount = if (minutes < 20) 1 else if (minutes < 35) 2 else 3
        repeat(postureCount) {
            val e = pick(Area.POSTURA) ?: return@repeat
            val item = make(e, Block.POSTURA, if (minutes < 20) 1 else 2, "La postura c'è in ogni sessione")
            if (item.seconds <= left || posture.isEmpty()) { posture += item; left -= item.seconds } else used -= e.id
        }

        val main = mutableListOf<PlannedExercise>()
        val order = needs.map { it.area }.filter { it != Area.POSTURA && it != Area.RESPIRO }
        var progress = true
        val most = maxOf(3, minutes / 5) // Pochi esercizi fatti bene: cambiare posizione di continuo stanca e basta.
        while (progress) {
            progress = false
            for (area in order) {
                if (main.size >= most) break
                val e = pick(area) ?: continue
                val why = byNeed[area]?.reasons?.firstOrNull() ?: area.label
                val item = listOf(3, 2, 1).filter { it < 3 || (readiness.level == ReadinessLevel.PIENO && seasoned) }
                    .map { make(e, Block.PRINCIPALE, it, why) }.firstOrNull { it.seconds <= left }
                if (item == null) { used -= e.id; continue }
                main += item; left -= item.seconds; progress = true
            }
        }
        // Prima ciò che alza di più il battito, poi a scendere.
        return Plan.Session(warm + posture + main.sortedByDescending { it.exercise.effort } + cool, policy)
    }
}
