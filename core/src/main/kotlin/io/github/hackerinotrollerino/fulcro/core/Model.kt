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

enum class Area(val label: String) {
    POSTURA("Postura"), RESPIRO("Respirazione"), MOBILITA("Mobilità"), CORE("Addome e zona lombare"),
    GAMBE("Gambe e glutei"), SPINTA("Petto e spalle"), TRAZIONE("Schiena"),
    EQUILIBRIO("Equilibrio"), FIATO("Resistenza");

    /** Aree in cui un esercizio almeno moderato conta come allenamento di forza. */
    val isStrength get() = this == CORE || this == GAMBE || this == SPINTA || this == TRAZIONE
}

enum class Gear(val label: String) {
    TAPPETINO("Tappetino"), SEDIA("Sedia stabile"), TAVOLO("Tavolo robusto"), MURO("Muro"), ELASTICO("Elastico"),
}

enum class Effort { LEGGERO, MODERATO, IMPEGNATIVO }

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
    /** Contrazione mantenuta contro resistenza: alza la pressione più del lavoro in movimento. */
    val static: Boolean = false,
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
    /** Calo del battito nel minuto dopo la serie. */
    val recovery60: Int? = null,
    val overLimit: Boolean = false,
)

enum class Symptom(val label: String) {
    DOLORE_PETTO("Dolore o pressione al petto"), AFFANNO("Affanno insolito"),
    CAPOGIRO("Capogiro o sensazione di svenire"), PALPITAZIONI("Palpitazioni"),
    NAUSEA("Nausea o vomito"), GAMBE_GONFIE("Gambe gonfie"), SFINIMENTO("Sfinimento il giorno dopo"),
}

/** [cleared] diventa vero solo quando l'utente conferma di averne parlato con il medico. */
@Serializable
data class SymptomRecord(val date: LocalDate, val symptom: Symptom, val cleared: Boolean = false)

@Serializable
data class DayHealth(
    val date: LocalDate, val sleepMinutes: Int? = null, val restingHr: Int? = null, val hrvMs: Double? = null,
)
