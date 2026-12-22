@file:UseSerializers(DateSerializer::class)

package io.github.hackerinotrollerino.fulcro.core

import java.time.LocalDate
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json

object DateSerializer : KSerializer<LocalDate> {
    override val descriptor = PrimitiveSerialDescriptor("LocalDate", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: LocalDate) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): LocalDate = LocalDate.parse(decoder.decodeString())
}

/** Battito a un certo istante: [at] sono millisecondi dall'epoca. */
@Serializable
data class HeartSample(val at: Long, val bpm: Int)

@Serializable
data class SessionRecord(
    val date: LocalDate, val startedAt: Long, val endedAt: Long, val completed: Boolean,
    val holds: Int = 0, val heart: List<HeartSample> = emptyList(),
) {
    val minutes get() = ((endedAt - startedAt) / 60_000).toInt()

    /** Vale come allenamento del giorno: almeno 5 minuti, anche se interrotta. Saltare tutti gli esercizi non basta. */
    val counts get() = minutes >= MINUTI_MINIMI

    companion object { const val MINUTI_MINIMI = 5 }
}

/** Tutto quello che l'app ricorda. Vive in un solo file sul telefono. */
@Serializable
data class AppData(
    val version: Int = 1,
    val limits: Limits = Limits(),
    val gear: Set<Gear> = Gear.entries.toSet(),
    val minutes: Int = 25,
    val test: Map<Area, Int> = emptyMap(),
    val testDate: LocalDate? = null,
    val feelings: Map<LocalDate, Int> = emptyMap(),
    val history: List<SetRecord> = emptyList(),
    val sessions: List<SessionRecord> = emptyList(),
    val symptoms: List<SymptomRecord> = emptyList(),
    val health: List<DayHealth> = emptyList(),
    /** Voce guida durante la sessione. */
    val voice: Boolean = true,
    /** Suggerimenti già chiusi. */
    val hidden: Set<String> = emptySet(),
    val reminders: ReminderSettings = ReminderSettings(),
) {
    /** Mediana recente del battito a riposo: serve per leggere la fatica. */
    fun restingHr(today: LocalDate): Int? =
        health.filter { it.date > today.minusDays(28) }.mapNotNull { it.restingHr?.toDouble() }.medianOrNull()?.toInt()

    fun readiness(today: LocalDate): Readiness {
        val unwell = symptoms.any { !it.symptom.serious && it.date >= today.minusDays(1) }
        return if (unwell) Readiness(ReadinessLevel.RECUPERO, listOf("Non stavi bene: oggi solo movimento leggero.")) else Readiness.of(health, today, feelings[today])
    }

    /** Le serie dell'ultimo giorno in cui l'esercizio è stato fatto. */
    fun lastTime(id: String): List<SetRecord> = history.filter { it.exerciseId == id }.let { own -> own.filter { it.date == own.last().date } }

    fun needs(today: LocalDate) = Analysis.needs(history, today, restingHr(today), test)

    fun plan(today: LocalDate): Plan =
        Planner.plan(today, minutes, limits, readiness(today), history, symptoms, needs(today), gear, test)

    fun toJson(): String = json.encodeToString(serializer(), this)

    companion object {
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; coerceInputValues = true }
        fun fromJson(text: String): AppData = json.decodeFromString(serializer(), text)
    }
}
