package io.github.hackerinotrollerino.fulcro.core

import java.time.LocalDate
import kotlin.math.abs

enum class Block(val label: String) { RISCALDAMENTO("Riscaldamento"), POSTURA("Postura"), PRINCIPALE("Parte principale"), DEFATICAMENTO("Defaticamento") }

data class PlannedExercise(
    val exercise: Exercise, val block: Block, val sets: Int, val target: Int, val restSeconds: Int, val reason: String,
    /** L'esercizio al posto del quale è stato scelto a mano. */
    val instead: String? = null,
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
    /** Una respirazione lenta almeno ogni tanti giorni, anche nelle sessioni corte. */
    private const val GIORNI_RESPIRO = 7L

    /** Le aree in cui il bisogno decide cosa entra nella parte principale. Postura e respiro hanno un posto loro. */
    val MAIN = Area.entries.filter { it.isStrength || it == Area.FIATO || it == Area.MOBILITA || it == Area.EQUILIBRIO }.toSet()

    /** In ordine di preferenza: il primo che si può fare con quello che c'è in casa. */
    private val START = listOf("marcia" to "Scalda le gambe e il fiato", "passo_laterale" to "Scalda le gambe e il fiato", "cerniera_anca" to "Scalda le gambe")
    private val LOOSEN = listOf("gatto_mucca" to "Scioglie la schiena", "passo_laterale" to "Scalda i fianchi", "cerniera_anca" to "Scioglie le anche")
    private val STRETCH = listOf(
        "apertura_petto" to "Allunga il petto dopo il lavoro", "libro_aperto" to "Apre il petto e scioglie la schiena",
        "flessori_anca" to "Allunga le anche dopo il lavoro", "cerniera_anca" to "Allunga il retro delle gambe",
    )

    private fun pause(e: Exercise) = when (e.effort) { Effort.LEGGERO -> 20; Effort.MODERATO -> 45; Effort.IMPEGNATIVO -> 75; Effort.INTENSO -> 90 }
    private fun seasoned(history: List<SetRecord>) = history.distinctBy { it.date }.size >= GIORNI_AVVIO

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

    /** Lo sforzo più alto dichiarato quel giorno. Un voto dimenticato non conta, purché ce ne sia almeno la metà. */
    private fun felt(sets: List<SetRecord>): Int? = sets.mapNotNull { it.rpe }.takeIf { it.isNotEmpty() && it.size * 2 >= sets.size }?.max()

    /** Padroneggiato: ultimi due allenamenti completi al massimo delle ripetizioni, senza arrivare al limite. */
    fun mastered(id: String, history: List<SetRecord>): Boolean {
        val exercise = Catalog.find(id) ?: return false
        val last = history.filter { it.exerciseId == id }.groupBy { it.date }.toSortedMap().values.toList().takeLast(2)
        return last.size == 2 && last.all { day -> (felt(day) ?: 20) <= 13 && day.all { it.done >= it.target && it.target >= exercise.dose.max && !it.overLimit } }
    }

    /** Troppo duro per ora: già al minimo, l'ultima volta non è riuscito o è stato durissimo. */
    fun tooHard(exercise: Exercise, history: List<SetRecord>): Boolean =
        lastDay(exercise.id, history).any { it.target <= exercise.dose.min && (it.done < it.target || (it.rpe ?: 0) >= 17) }

    /**
     * Una variante si apre con il livello uscito dal test o padroneggiando quella prima.
     * Se poi si rivela troppo dura, quella prima va padroneggiata di nuovo da quel giorno in poi: averla fatta bene un mese fa non basta più.
     */
    fun unlocked(exercise: Exercise, history: List<SetRecord>, test: Map<Area, Int>): Boolean {
        val easier = exercise.easier ?: return true
        val failed = if (tooHard(exercise, history)) lastDay(exercise.id, history).first().date else null
        if (mastered(easier, if (failed == null) history else history.filter { it.date > failed })) return true
        if (failed != null) return false
        val level = test[exercise.area] ?: LIVELLO_MEDIO
        return level >= when (exercise.effort) { Effort.LEGGERO -> 0; Effort.MODERATO -> 40; else -> 75 }
    }

    /** Sale in fretta se è stato facile, piano se è stato giusto, scende subito se è stato troppo. */
    fun nextTarget(exercise: Exercise, history: List<SetRecord>, policy: Policy): Int {
        val dose = exercise.dose
        val last = lastDay(exercise.id, history).ifEmpty { return dose.min }
        val target = last.maxOf { it.target }
        val step = if (dose is Dose.Seconds) 5 else 1
        val rpe = felt(last)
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
        gear: Set<Gear> = Gear.entries.toSet(), test: Map<Area, Int> = emptyMap(), avoided: Set<String> = emptySet(), swaps: Map<String, String> = emptyMap(),
        /** Il nome dell'uscita che ha già stancato le gambe. */
        legs: String? = null,
    ): Plan {
        Safety.blockingSymptom(symptoms)?.let { return Plan.Blocked(it) }
        val policy = Safety.policy(limits, readiness).let {
            if (it.strength && strengthRestDue(history, today)) it.copy(strength = false, notes = it.notes + "Oggi i muscoli recuperano: fiato e mobilità.") else it
        }.let { if (legs == null) it else it.copy(notes = it.notes + "Le gambe hanno già lavorato ($legs): oggi parte alta e mobilità.") }
        val possible = Catalog.all.filter { e -> Safety.allows(e, policy) && gear.containsAll(e.gear) && e.id !in avoided }
        val usable = possible.filter { unlocked(it, history, test) }
        // Chi fa le flessioni a terra non torna a quelle al muro, ma quelle strette non cancellano le classiche.
        val surpassed = usable.flatMap { e -> generateSequence(e.easier) { Catalog.get(it).easier } }.filter { Catalog.get(it).stepping }.toSet()
        val lastDone = history.groupBy { it.exerciseId }.mapValues { (_, s) -> s.maxOf { it.date } }
        val byNeed = needs.associateBy { it.area }
        val used = mutableSetOf<String>()

        /** Quello che manca da più tempo, a parità il più impegnativo: così gli esercizi ruotano. */
        fun pick(area: Area): Exercise? = usable.filter { it.area == area && it.id !in used && it.id !in surpassed }
            .sortedWith(compareBy<Exercise> { lastDone[it.id] ?: LocalDate.MIN }.thenByDescending { it.effort }).firstOrNull()

        fun make(e: Exercise, block: Block, sets: Int, why: String): PlannedExercise {
            used += e.id
            return PlannedExercise(e, block, sets, nextTarget(e, history, policy), pause(e), why)
        }

        fun first(from: List<Pair<String, String>>, block: Block): PlannedExercise? =
            from.firstOrNull { (id, _) -> id !in used && possible.any { it.id == id } }?.let { (id, why) -> make(Catalog.get(id), block, 1, why) }

        // Con due serie al massimo servono più esercizi per riempire lo stesso tempo.
        val sets = if (readiness.level == ReadinessLevel.PIENO && seasoned(history)) 3 else 2
        val budget = maxOf(minutes, MINUTI_MINIMI) * 60
        // Il defaticamento si prenota prima di tutto il resto: non salta mai.
        val cool = buildList {
            first(STRETCH, Block.DEFATICAMENTO)?.let(::add)
            val breathed = lastDone["respirazione"]?.let { it > today.minusDays(GIORNI_RESPIRO) } == true
            if (minutes >= 35 || (minutes >= 20 && !breathed)) first(listOf("respirazione" to "Riporta giù il battito"), Block.DEFATICAMENTO)?.let(::add)
        }
        val warm = buildList {
            // Se non resta niente da proporre si cammina comunque: una sessione vuota non esiste.
            add((first(START, Block.RISCALDAMENTO) ?: make(Catalog.get("marcia"), Block.RISCALDAMENTO, 1, "Scalda le gambe e il fiato"))
                .let { if (it.exercise.dose is Dose.Seconds) it.copy(target = 40, restSeconds = 10) else it })
            if (minutes >= 15) first(LOOSEN, Block.RISCALDAMENTO)?.let(::add)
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
        val order = when {
            // Dopo una corsa o una pedalata gambe e fiato hanno già dato: il tempo va al resto.
            legs != null -> strength - Area.GAMBE + Area.MOBILITA
            policy.strength -> strength + Area.FIATO
            else -> listOf(Area.FIATO) + rest + strength
        }
        val most = maxOf(3, minutes * 3 / (5 * sets)) // Pochi esercizi fatti bene: cambiare posizione di continuo stanca e basta.
        var progress = true
        while (progress) {
            progress = false
            for (area in if (main.isEmpty()) order else (order + rest).distinct()) {
                if (main.size >= most) break
                val e = pick(area) ?: continue
                val why = byNeed[area]?.reasons?.firstOrNull() ?: area.label
                val item = (sets downTo 1).map { make(e, Block.PRINCIPALE, it, why) }.firstOrNull { it.seconds <= left }
                if (item == null) { used -= e.id; continue }
                main += item; left -= item.seconds; progress = true
            }
        }
        // Prima la forza, a muscoli freschi, poi il fiato, poi il resto.
        val turn = { a: Area -> if (a.isStrength) 0 else if (a == Area.FIATO) 1 else 2 }
        val items = warm + posture + main.sortedWith(compareBy<PlannedExercise> { turn(it.exercise.area) }.thenByDescending { it.exercise.effort }) + cool

        /** Il cambio chiesto dall'utente, se l'esercizio si può ancora fare. Le serie si adattano al tempo di quello di prima. */
        fun swapped(item: PlannedExercise): PlannedExercise {
            val e = swaps[item.exercise.id]?.let { id -> usable.firstOrNull { it.id == id && id !in used } } ?: return item
            return (item.sets downTo 1).map { make(e, item.block, it, item.reason) }.let { l -> l.firstOrNull { it.seconds <= item.seconds + 30 } ?: l.last() }.copy(instead = item.exercise.id)
        }
        return Plan.Session(items.map(::swapped), policy)
    }

    /** Con cosa si può cambiare un esercizio di [plan]: prima quello che c'era, poi la stessa area e uno sforzo simile. */
    fun alternatives(plan: Plan.Session, item: PlannedExercise, history: List<SetRecord>, gear: Set<Gear>, test: Map<Area, Int>, avoided: Set<String>): List<Exercise> {
        val taken = plan.items.map { it.exercise.id }.toSet() + avoided
        val gentle = item.block == Block.RISCALDAMENTO || item.block == Block.DEFATICAMENTO
        // Chi ha già cambiato deve poter tornare indietro, anche se quello di prima era di un'altra area.
        val areas = listOfNotNull(item.exercise.area, item.instead?.let(Catalog::find)?.area) + if (gentle) listOf(Area.MOBILITA, Area.POSTURA) else emptyList()
        val lastDone = history.groupBy { it.exerciseId }.mapValues { (_, s) -> s.maxOf { it.date } }
        val free = Catalog.all.filter { e ->
            e.id !in taken && gear.containsAll(e.gear) && Safety.allows(e, plan.policy) && unlocked(e, history, test) && (!gentle || e.effort == Effort.LEGGERO)
        }
        // Nelle aree piccole può non restare niente: allora si cerca fra chi allena gli stessi muscoli.
        return free.filter { it.area in areas }.ifEmpty { free.filter { e -> e.primary.any { it in item.exercise.primary } } }.sortedWith(
            compareBy<Exercise>({ it.id != item.instead }, { it.area != item.exercise.area }, { it.stepping }, { abs(it.effort.ordinal - item.exercise.effort.ordinal) }, { lastDone[it.id] ?: LocalDate.MIN }),
        ).take(3)
    }

    /** Un esercizio solo, scelto a mano: con il suo riscaldamento, e mai oltre lo sforzo di oggi. Null se è troppo. */
    fun single(e: Exercise, limits: Limits, readiness: Readiness, history: List<SetRecord>, symptoms: List<SymptomRecord>): Plan? {
        Safety.blockingSymptom(symptoms)?.let { return Plan.Blocked(it) }
        val policy = Safety.policy(limits, readiness)
        if (e.effort > policy.maxEffort) return null
        val sets = if (readiness.level == ReadinessLevel.PIENO && seasoned(history)) 3 else 2
        val warm = PlannedExercise(Catalog.get("marcia"), Block.RISCALDAMENTO, 1, 40, 10, "Scalda le gambe e il fiato").takeIf { e.effort > Effort.LEGGERO }
        return Plan.Session(listOfNotNull(warm, PlannedExercise(e, Block.PRINCIPALE, sets, nextTarget(e, history, policy), pause(e), "Scelto da te")), policy)
    }
}
