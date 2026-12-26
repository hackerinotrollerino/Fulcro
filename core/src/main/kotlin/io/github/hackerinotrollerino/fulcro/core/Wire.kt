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
    /** Dal telefono: la giornata dell'acqua. Resta scritta finché non cambia, così arriva anche a un orologio che era spento. */
    const val ACQUA = "/fulcro/acqua"
    /** Dall'orologio: una bevuta, con l'ora in fondo al percorso. Il telefono la segna e la toglie. */
    const val BEVUTO = "/fulcro/bevuto"
    /** Dentro il percorso di una bevuta che nessuno ha segnato. Sta nel mezzo, così un telefono non aggiornato la legge come tutte le altre. */
    private const val DA_SOLA = "$BEVUTO/auto"
    /** Dall'orologio: l'ultimo avviso dato al polso e quando è stato rimandato. Quello del telefono viaggia dentro la giornata. */
    const val AVVISO = "/fulcro/avviso"
    /** Dall'orologio: la quantità scelta per il tasto principale, con l'ora della scelta in fondo al percorso. Il telefono la salva e la toglie. */
    const val BICCHIERE = "/fulcro/bicchiere"
    /** Dall'orologio: passi, calorie e risveglio di oggi. */
    const val GIORNATA = "/fulcro/giornata"
    /** Dall'orologio, durante la sessione: le calorie bruciate finora. */
    const val CALORIE = "/fulcro/calorie"
    /** L'orologio la dichiara quando può avvisare da solo: allora il telefono tace. */
    const val CAPACITA_ACQUA = "fulcro_acqua"
    /** L'orologio la dichiara quando il widget dell'acqua è accanto al quadrante: finché manca, il telefono spiega come metterlo. */
    const val CAPACITA_RIQUADRO = "fulcro_riquadro"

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
    fun encode(plan: WaterPlan): ByteArray = json.encodeToString(WaterPlan.serializer(), plan).encodeToByteArray()
    fun decodeWater(bytes: ByteArray): WaterPlan? = runCatching { json.decodeFromString(WaterPlan.serializer(), bytes.decodeToString()) }.getOrNull()
        // Con valori impossibili gli avvisi non avrebbero senso: meglio aspettare il prossimo messaggio.
        ?.takeIf { it.glass > 0 && it.from in 0 until 24 * 60 && it.to in it.from + 1 until 24 * 60 }
    fun encode(move: Move): ByteArray = json.encodeToString(Move.serializer(), move).encodeToByteArray()
    fun decodeMove(bytes: ByteArray): Move? = runCatching { json.decodeFromString(Move.serializer(), bytes.decodeToString()) }.getOrNull()
        ?.takeIf { (it.steps ?: 0) in 0..200_000 && (it.kcal ?: 0) in 0..20_000 }
    fun decodeCalories(bytes: ByteArray): Int? = bytes.decodeToString().toIntOrNull()?.takeIf { it in 1..5000 }
    /** Il percorso di una bevuta e il suo contrario. */
    fun path(drink: Drink) = "${if (drink.auto) DA_SOLA else BEVUTO}/${drink.at}"
    fun encode(drink: Drink): ByteArray = drink.ml.toString().encodeToByteArray()
    fun decodeDrink(path: String?, bytes: ByteArray?): Drink? {
        val at = path?.takeIf { it.startsWith("$BEVUTO/") }?.substringAfterLast('/')?.toLongOrNull() ?: return null
        return Drink(at, bytes?.decodeToString()?.toIntOrNull()?.takeIf { it in 1..3000 } ?: return null, path.startsWith("$DA_SOLA/"))
    }
    fun path(glass: Glass) = "$BICCHIERE/${glass.at}"
    fun encode(glass: Glass): ByteArray = glass.ml.toString().encodeToByteArray()
    fun decodeGlass(path: String?, bytes: ByteArray?): Glass? {
        val at = path?.takeIf { it.startsWith("$BICCHIERE/") }?.substringAfterLast('/')?.toLongOrNull()?.takeIf { it > 0 } ?: return null
        return Glass(bytes?.decodeToString()?.toIntOrNull()?.takeIf { it in WaterSettings.GLASS } ?: return null, at)
    }
    fun encode(ring: Ring): ByteArray = json.encodeToString(Ring.serializer(), ring).encodeToByteArray()
    fun decodeRing(bytes: ByteArray): Ring? = runCatching { json.decodeFromString(Ring.serializer(), bytes.decodeToString()) }.getOrNull()?.takeIf { it.at > 0 }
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
