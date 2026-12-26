@file:UseSerializers(DateSerializer::class)

package io.github.hackerinotrollerino.fulcro.core

import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

enum class Muscle(val label: String) {
    COLLO("Collo"), PETTO("Petto"), SPALLE("Spalle"), BRACCIA("Braccia"),
    DORSO_ALTO("Parte alta della schiena"), DORSALI("Dorsali"), LOMBARI("Zona lombare"),
    ADDOME("Addome"), OBLIQUI("Obliqui"), GLUTEI("Glutei"), FLESSORI_ANCA("Flessori dell'anca"),
    QUADRICIPITI("Quadricipiti"), FEMORALI("Femorali"), POLPACCI("Polpacci"),
}

/** [short] serve dentro una frase: "Petto, addominali e gambe". */
enum class Area(val label: String, val short: String) {
    SPINTA("Petto e braccia", "petto"), CORE("Addominali", "addominali"), GAMBE("Gambe e glutei", "gambe"), TRAZIONE("Schiena", "schiena"), FIATO("Fiato", "fiato"),
    POSTURA("Postura", "postura"), MOBILITA("Mobilità", "mobilità"), EQUILIBRIO("Equilibrio", "equilibrio"), RESPIRO("Respirazione", "respiro");

    /** Aree in cui un esercizio almeno moderato conta come allenamento di forza. */
    val isStrength get() = this == CORE || this == GAMBE || this == SPINTA || this == TRAZIONE
}

enum class Gear(val label: String) {
    TAPPETINO("Tappetino"), SEDIA("Sedia stabile"), TAVOLO("Tavolo robusto"), MURO("Muro"), ELASTICO("Elastico");

    /** Come lo si dice quando manca. */
    val missing get() = when (this) { TAPPETINO -> "Non ho il tappetino"; SEDIA -> "Non ho una sedia stabile"; TAVOLO -> "Non ho un tavolo robusto"; MURO -> "Non ho un muro libero"; ELASTICO -> "Non ho l'elastico" }

    companion object {
        /** Quello che si trova in ogni casa. */
        val HOME = setOf(MURO, SEDIA, TAPPETINO)
    }
}

enum class Effort(val label: String) { LEGGERO("Leggero"), MODERATO("Moderato"), IMPEGNATIVO("Impegnativo"), INTENSO("Intenso") }

sealed interface Dose {
    val perSide: Boolean
    val min: Int
    val max: Int
    fun seconds(target: Int): Int

    data class Reps(
        override val min: Int, override val max: Int,
        override val perSide: Boolean = false, val secondsPerRep: Int = 4,
    ) : Dose {
        override fun seconds(target: Int) = target * secondsPerRep * if (perSide) 2 else 1
    }

    data class Seconds(
        override val min: Int, override val max: Int, override val perSide: Boolean = false,
    ) : Dose {
        override fun seconds(target: Int) = target * if (perSide) 2 else 1
    }

    /** "12", "40 s per lato"; con [long] "12 ripetizioni", "40 secondi per lato". */
    fun label(target: Int, long: Boolean = false): String =
        "$target" + (if (this is Seconds) (if (long) " secondi" else " s") else if (long) " ripetizioni" else "") + if (perSide) " per lato" else ""
}

data class Exercise(
    val id: String,
    val name: String,
    val area: Area,
    val effort: Effort,
    val primary: Set<Muscle>,
    val secondary: Set<Muscle> = emptySet(),
    val gear: Set<Gear> = emptySet(),
    val dose: Dose,
    val steps: List<String>,
    val breathing: String,
    val mistakes: List<String>,
    /** Variante da padroneggiare prima di questa. */
    val easier: String? = null,
    /** Solo di passaggio: chi fa le varianti più dure non la rivede. Le altre tornano sempre, anche a chi è forte. */
    val stepping: Boolean = false,
)

/** Una serie eseguita. I valori del battito mancano se l'orologio non c'era. */
@Serializable
data class SetRecord(
    val exerciseId: String,
    val date: LocalDate,
    val target: Int,
    val done: Int,
    /** Scala di Borg 6-20. */
    val rpe: Int? = null,
    val hrAvg: Int? = null,
    val hrPeak: Int? = null,
    /** Calo del battito nel minuto dopo la serie: lo misuravano le versioni fino alla 0.6. */
    val recovery60: Int? = null,
    val overLimit: Boolean = false,
    /** Calo del battito nel mezzo minuto dopo la serie: ci sta anche nei recuperi più corti. */
    val recovery30: Int? = null,
    /** Interrotta da un malessere o dal limite del battito: [done] è una stima. */
    val stopped: Boolean = false,
    /** La sessione a cui appartiene, con l'ora di inizio. */
    val session: Long? = null,
)

/** Quelli [serious] fermano gli allenamenti finché non sono chiariti, gli altri alleggeriscono il giorno dopo. */
enum class Symptom(val label: String, val serious: Boolean) {
    DOLORE_PETTO("Dolore o pressione al petto", true), AFFANNO("Affanno insolito", true),
    CAPOGIRO("Capogiro o sensazione di svenire", true), PALPITAZIONI("Palpitazioni", true),
    GAMBE_GONFIE("Gambe gonfie", true), NAUSEA("Nausea o vomito", false), SFINIMENTO("Sfinimento", false),
}

/** [cleared] diventa vero quando l'utente conferma di aver chiarito il sintomo, il giorno [clearedOn]. */
@Serializable
data class SymptomRecord(val date: LocalDate, val symptom: Symptom, val cleared: Boolean = false, val clearedOn: LocalDate? = null)

@Serializable
data class DayHealth(
    val date: LocalDate, val sleepMinutes: Int? = null, val restingHr: Int? = null, val hrvMs: Double? = null,
    /** A che ora ti sei svegliato, in minuti dalla mezzanotte. */
    val woke: Int? = null,
    /** A che ora ti sei addormentato, contando dalla mezzanotte: prima è negativo. */
    val bed: Int? = null,
)
