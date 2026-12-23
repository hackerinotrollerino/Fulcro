package io.github.hackerinotrollerino.fulcro.core

import kotlinx.serialization.Serializable

/** Quanto spingere, scelto dall'utente. Il tetto di sforzo resta sotto il massimale: si migliora senza arrivarci. */
enum class Drive(val label: String, val note: String, val effort: Effort, val maxRpe: Int) {
    TRANQUILLO("Tranquillo", "Lavoro moderato, si parla sempre bene.", Effort.MODERATO, 13),
    NORMALE("Normale", "Allenamento completo: forza, addominali e fiato.", Effort.IMPEGNATIVO, 15),
    INTENSO("Intenso", "Aggiunge salti e burpee. Se hai dubbi sulla tua salute, sentiti prima con il medico.", Effort.INTENSO, 16),
}

/** [maxHeartRate] è facoltativo e lo decide l'utente: l'app non lo calcola con formule per età. */
@Serializable
data class Limits(val drive: Drive = Drive.NORMALE, val maxHeartRate: Int? = null) {
    companion object { val HEART = 60..220 }
}

@Serializable
data class Policy(val maxEffort: Effort, val maxRpe: Int, val maxHeartRate: Int?, val strength: Boolean = true, val notes: List<String> = emptyList())

enum class HeartStatus { SCONOSCIUTO, OK, VICINO, OLTRE }

object Safety {
    private const val RPE_RECUPERO = 11
    private const val MARGINE_BATTITO = 8

    /** Sintomo serio ancora da chiarire: niente allenamento. */
    fun blockingSymptom(symptoms: List<SymptomRecord>): SymptomRecord? =
        symptoms.filter { it.symptom.serious && !it.cleared }.maxByOrNull { it.date }

    fun policy(limits: Limits, readiness: Readiness): Policy {
        val d = limits.drive
        return when (readiness.level) {
            ReadinessLevel.PIENO -> Policy(d.effort, d.maxRpe, limits.maxHeartRate, true, readiness.reasons)
            ReadinessLevel.RIDOTTO -> Policy(minOf(d.effort, Effort.MODERATO), minOf(d.maxRpe, 13), limits.maxHeartRate, true, readiness.reasons)
            ReadinessLevel.RECUPERO -> Policy(Effort.LEGGERO, RPE_RECUPERO, limits.maxHeartRate, false, readiness.reasons)
        }
    }

    fun allows(exercise: Exercise, policy: Policy): Boolean =
        exercise.effort <= policy.maxEffort && (policy.strength || !exercise.area.isStrength || exercise.effort == Effort.LEGGERO)

    fun heartStatus(bpm: Int?, limit: Int?): HeartStatus = when {
        bpm == null || bpm <= 0 || limit == null -> HeartStatus.SCONOSCIUTO
        bpm > limit -> HeartStatus.OLTRE
        bpm >= limit - MARGINE_BATTITO -> HeartStatus.VICINO
        else -> HeartStatus.OK
    }
}
