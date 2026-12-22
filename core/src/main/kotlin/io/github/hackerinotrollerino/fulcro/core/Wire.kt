package io.github.hackerinotrollerino.fulcro.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Messaggi fra telefono e orologio. Gli orologi interni possono differire: viaggiano durate, non orari. */
object Wire {
    const val STATO = "/fulcro/stato"
    const val BATTITO = "/fulcro/battito"
    const val COMANDO = "/fulcro/comando"
    const val CAPACITA_OROLOGIO = "fulcro_orologio"
    const val CAPACITA_TELEFONO = "fulcro_telefono"
    const val LINK = "fulcro://sessione"

    private val json = Json { ignoreUnknownKeys = true }
    fun encode(view: WatchView): ByteArray = json.encodeToString(WatchView.serializer(), view).encodeToByteArray()
    fun decode(bytes: ByteArray): WatchView? = runCatching { json.decodeFromString(WatchView.serializer(), bytes.decodeToString()) }.getOrNull()
    fun encode(bpm: Int): ByteArray = bpm.toString().encodeToByteArray()
    fun decodeBpm(bytes: ByteArray): Int? = bytes.decodeToString().toIntOrNull()?.takeIf { it in 25..260 }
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
