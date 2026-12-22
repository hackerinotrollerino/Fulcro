@file:UseSerializers(DateSerializer::class)

package io.github.hackerinotrollerino.fulcro.core

import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

/**
 * Limiti decisi dal medico e inseriti dall'utente. L'app non ne calcola mai uno da sola:
 * le formule per età (tipo 220 - età) non valgono per chi ha una risposta del battito non standard.
 */
@Serializable
data class MedicalLimits(
    val cleared: Boolean = false,
    val maxHeartRate: Int? = null,
    val maxRpe: Int? = null,
    val strengthAllowed: Boolean = false,
    val staticAllowed: Boolean = false,
    val vigorousAllowed: Boolean = false,
    val reviewBy: LocalDate? = null,
)

data class Policy(
    val maxEffort: Effort,
    val maxRpe: Int,
    val maxHeartRate: Int?,
    val strengthAllowed: Boolean,
    val staticAllowed: Boolean,
    val notes: List<String>,
)

enum class HeartStatus { SCONOSCIUTO, OK, VICINO, OLTRE }

object Safety {
    const val RPE_PRUDENTE = 11
    const val RPE_MODERATO = 13
    private const val RPE_TETTO = 16
    private const val MARGINE_BATTITO = 8

    /** Sintomo ancora da chiarire: nessuna sessione, nemmeno leggera. */
    fun blockingSymptom(symptoms: List<SymptomRecord>): SymptomRecord? =
        symptoms.filterNot { it.cleared }.maxByOrNull { it.date }

    fun policy(limits: MedicalLimits, readiness: Readiness, today: LocalDate): Policy {
        val notes = mutableListOf<String>()
        val expired = limits.reviewBy?.isBefore(today) == true
        val cleared = limits.cleared && !expired
        if (!cleared) {
            notes += if (expired) "I limiti del medico sono da rivedere: oggi solo lavoro leggero."
            else "Finché non inserisci le indicazioni del medico, solo lavoro leggero."
            return Policy(Effort.LEGGERO, RPE_PRUDENTE, limits.maxHeartRate, false, false, notes)
        }
        val base = when {
            // Senza un battito massimo del medico non si va oltre il moderato.
            limits.vigorousAllowed && limits.maxHeartRate != null -> Effort.IMPEGNATIVO
            else -> Effort.MODERATO
        }
        val effort = when (readiness.level) {
            ReadinessLevel.PIENO -> base
            ReadinessLevel.RIDOTTO -> minOf(base, Effort.MODERATO)
            ReadinessLevel.RECUPERO -> Effort.LEGGERO
        }
        notes += readiness.reasons
        val rpeCap = if (readiness.level == ReadinessLevel.PIENO) (limits.maxRpe ?: RPE_MODERATO) else RPE_MODERATO
        val rpe = if (effort == Effort.LEGGERO) RPE_PRUDENTE else rpeCap
        return Policy(
            maxEffort = effort,
            maxRpe = minOf(rpe, limits.maxRpe ?: RPE_TETTO, RPE_TETTO),
            maxHeartRate = limits.maxHeartRate,
            strengthAllowed = limits.strengthAllowed && effort != Effort.LEGGERO,
            staticAllowed = limits.staticAllowed && effort != Effort.LEGGERO,
            notes = notes,
        )
    }

    fun allows(exercise: Exercise, policy: Policy): Boolean = when {
        exercise.effort > policy.maxEffort -> false
        exercise.static && !policy.staticAllowed -> false
        exercise.area.isStrength && exercise.effort > Effort.LEGGERO && !policy.strengthAllowed -> false
        else -> true
    }

    fun heartStatus(bpm: Int?, limit: Int?): HeartStatus = when {
        bpm == null || bpm <= 0 || limit == null -> HeartStatus.SCONOSCIUTO
        bpm > limit -> HeartStatus.OLTRE
        bpm >= limit - MARGINE_BATTITO -> HeartStatus.VICINO
        else -> HeartStatus.OK
    }
}
