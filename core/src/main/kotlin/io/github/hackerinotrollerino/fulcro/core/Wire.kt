package io.github.hackerinotrollerino.fulcro.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Messaggi fra telefono e orologio. Gli orologi interni possono differire: viaggiano durate, non orari. */
object Wire {
    const val STATO = "/fulcro/stato"
    const val BATTITO = "/fulcro/battito"
    /** Più battiti insieme, ognuno con la sua età: a schermo spento il sensore li consegna a gruppi. */
    const val BATTITI = "/fulcro/battiti"
    const val COMANDO = "/fulcro/comando"
    const val CAPACITA_OROLOGIO = "fulcro_orologio"
    const val CAPACITA_TELEFONO = "fulcro_telefono"
    const val LINK = "fulcro://sessione"

    private val RANGE = 25..260
    private val json = Json { ignoreUnknownKeys = true }
    fun encode(view: WatchView): ByteArray = json.encodeToString(WatchView.serializer(), view).encodeToByteArray()
    fun decode(bytes: ByteArray): WatchView? = runCatching { json.decodeFromString(WatchView.serializer(), bytes.decodeToString()) }.getOrNull()
    fun encode(bpm: Int): ByteArray = bpm.toString().encodeToByteArray()
    fun decodeBpm(bytes: ByteArray): Int? = bytes.decodeToString().toIntOrNull()?.takeIf { it in RANGE }
    /** Coppie di battito ed età in millisecondi, dal più vecchio. */
    fun encode(beats: List<Pair<Int, Long>>): ByteArray = beats.joinToString(";") { (bpm, age) -> "$bpm,$age" }.encodeToByteArray()
    fun decodeBeats(bytes: ByteArray): List<Pair<Int, Long>> = bytes.decodeToString().split(';').mapNotNull { one ->
        val (bpm, age) = one.split(',').takeIf { it.size == 2 } ?: return@mapNotNull null
        (bpm.toIntOrNull()?.takeIf { it in RANGE } ?: return@mapNotNull null) to (age.toLongOrNull()?.takeIf { it in 0..60_000 } ?: return@mapNotNull null)
    }
    fun encode(command: Command): ByteArray = command.name.encodeToByteArray()
    fun decodeCommand(bytes: ByteArray): Command? = Command.entries.find { it.name == bytes.decodeToString() }
}

enum class Command { AVANTI, SINTOMO }

/** Quello che l'orologio mostra. [score]: alla fine, la salute da 0 a 100. [totalMs] è la durata intera del conto alla rovescia, per l'anello. [limit] serve per l'allarme al polso anche se il telefono si scollega. */
@Serializable
data class WatchView(
    val phase: Phase, val title: String, val detail: String, val action: String? = null, val remainingMs: Long? = null, val limit: Int? = null,
    val totalMs: Long? = null, val score: Int? = null,
)
