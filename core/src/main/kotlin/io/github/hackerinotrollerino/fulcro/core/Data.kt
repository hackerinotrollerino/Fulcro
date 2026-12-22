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
}

/** Tutto quello che l'app ricorda. Vive in un solo file sul telefono. */
@Serializable
data class AppData(
    val version: Int = 1,
    val limits: MedicalLimits = MedicalLimits(),
    val gear: Set<Gear> = Gear.entries.toSet(),
    val minutes: Int = 25,
    val test: Map<Area, Int> = emptyMap(),
    val testDate: LocalDate? = null,
    val feelings: Map<LocalDate, Int> = emptyMap(),
    val history: List<SetRecord> = emptyList(),
    val sessions: List<SessionRecord> = emptyList(),
    val symptoms: List<SymptomRecord> = emptyList(),
    val health: List<DayHealth> = emptyList(),
) {
    /** Mediana recente del battito a riposo: serve per leggere la fatica. */
    fun restingHr(today: LocalDate): Int? =
        health.filter { it.date > today.minusDays(28) }.mapNotNull { it.restingHr?.toDouble() }.medianOrNull()?.toInt()

    fun readiness(today: LocalDate) = Readiness.of(health, today, feelings[today])

    fun needs(today: LocalDate) = Analysis.needs(history, today, restingHr(today), test)

    fun plan(today: LocalDate): Plan =
        Planner.plan(today, minutes, limits, readiness(today), history, symptoms, needs(today), gear)

    fun toJson(): String = json.encodeToString(serializer(), this)

    companion object {
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        fun fromJson(text: String): AppData = json.decodeFromString(serializer(), text)
    }
}
