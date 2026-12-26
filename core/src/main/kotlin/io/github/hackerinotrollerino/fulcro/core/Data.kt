@file:UseSerializers(DateSerializer::class)

package io.github.hackerinotrollerino.fulcro.core

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject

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
    val holds: Int = 0,
    /** La traccia del battito. Sul telefono sta in un file suo: qui c'è solo dentro una copia, o a sessione appena finita. */
    val heart: List<HeartSample> = emptyList(),
    val hrAvg: Int? = null,
    /** Secondi di esercizio fatti davvero. Manca nelle sessioni più vecchie. */
    val worked: Int? = null,
    /** Millisecondi in cui non ci si stava allenando: sessione in sospeso, in pausa, o ferma a lungo prima di una serie. */
    val away: Long = 0,
    /** Ancora da scrivere in Connessione Salute. */
    val unsent: Boolean = false,
    /** Le calorie bruciate durante la sessione, misurate dall'orologio. */
    val kcal: Int? = null,
) {
    val minutes get() = ((endedAt - startedAt - away).coerceAtLeast(0) / 60_000).toInt()

    /** Vale come allenamento del giorno: almeno 5 minuti, anche se interrotta, con dentro un minimo di esercizio vero. */
    val counts get() = minutes >= MINUTI_MINIMI && (worked == null || worked >= LAVORO_MINIMO)

    companion object {
        const val MINUTI_MINIMI = 5
        private const val LAVORO_MINIMO = 60
    }
}

/** Esercizi sostituiti a mano: valgono solo per il giorno [date]. Da quello proposto a quello scelto. */
@Serializable
data class Swaps(val date: LocalDate, val map: Map<String, String>)

/** Un file scelto dall'utente che non si può usare: il messaggio è già scritto per lui. */
class BackupException(message: String) : Exception(message)

/** Dati letti da un file. [lost]: quanti elementi sono rimasti fuori perché non si capivano. */
class Reading(val data: AppData, val lost: Int)

/** Tutto quello che l'app ricorda. Vive in un solo file sul telefono. */
@Serializable
data class AppData(
    val version: Int = VERSION,
    val limits: Limits = Limits(),
    /** Quello che c'è in casa. Finché non lo dice l'utente si conta solo su quello che c'è ovunque. */
    val gear: Set<Gear> = Gear.HOME,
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
    /** Il ritmo delle ripetizioni: un tocco a ogni ripetizione, e la voce che conta. */
    val pace: Boolean = true,
    /** Esercizi che l'utente non vuole più vedere. */
    val avoided: Set<String> = emptySet(),
    val swaps: Swaps? = null,
    val water: WaterSettings = WaterSettings(),
    /** Quello che hai bevuto, dal più vecchio. */
    val drinks: List<Drink> = emptyList(),
    /** L'obiettivo di base dei giorni passati, com'era allora. */
    val bases: Map<LocalDate, Int> = emptyMap(),
    val shades: Map<LocalDate, Shade> = emptyMap(),
    /** Le giornate calde, segnate a mano. */
    val hot: Set<LocalDate> = emptySet(),
    /** Gli allenamenti fatti con altre app, da Connessione Salute. */
    val activities: List<Activity> = emptyList(),
    /** Passi, calorie e risveglio, giorno per giorno. */
    val moves: Map<LocalDate, Move> = emptyMap(),
    /** Il peso letto da Connessione Salute: quello scritto a mano sta in [water] e vince. */
    val kilos: Int? = null,
    val skin: SkinSettings = SkinSettings(),
    /** I passi della cura della pelle segnati, giorno per giorno. */
    val skinDone: Map<LocalDate, Set<SkinStep>> = emptyMap(),
    /** Come stava la pelle, una volta a settimana, dal più vecchio. */
    val skinChecks: List<SkinCheck> = emptyList(),
    /** Shampoo, rasature e il resto che non si fa ogni giorno, dal più vecchio. */
    val skinEvents: List<SkinEvent> = emptyList(),
    val scroll: ScrollSettings = ScrollSettings(),
    /** Il tempo su Instagram, giorno per giorno: Android ricorda solo gli ultimi. */
    val scrolls: Map<LocalDate, ScrollDay> = emptyMap(),
) {
    /** Mediana recente del battito a riposo: serve per leggere la fatica. */
    fun restingHr(today: LocalDate): Int? =
        health.filter { it.date > today.minusDays(28) }.mapNotNull { it.restingHr?.toDouble() }.medianOrNull()?.toInt()

    fun readiness(today: LocalDate): Readiness {
        val unwell = symptoms.any { !it.symptom.serious && it.date in today.minusDays(1)..today }
        return if (unwell) Readiness(ReadinessLevel.RECUPERO, listOf("Non stavi bene: oggi solo movimento leggero.")) else Readiness.of(health, today, feelings[today])
    }

    /** Le serie dell'ultimo giorno in cui l'esercizio è stato fatto. */
    fun lastTime(id: String): List<SetRecord> = history.filter { it.exerciseId == id }.let { own -> own.filter { it.date == own.last().date } }

    fun needs(today: LocalDate) = Analysis.needs(history, today, restingHr(today), test)

    fun plan(today: LocalDate): Plan =
        Planner.plan(today, minutes, limits, readiness(today), history, symptoms, needs(today), gear, test, avoided, swaps?.takeIf { it.date == today }?.map.orEmpty(), legs(today)?.name)

    /** Con cosa si può cambiare [item]: al massimo tre, il più adatto per primo. */
    fun alternatives(plan: Plan.Session, item: PlannedExercise, today: LocalDate): List<Exercise> =
        Planner.alternatives(plan, item, history.filter { it.date <= today }, gear, test, avoided)

    /** Per oggi [item] diventa [to]. Rimettere quello di partenza toglie il cambio. */
    fun swap(today: LocalDate, item: PlannedExercise, to: Exercise): AppData {
        val from = item.instead ?: item.exercise.id
        val map = swaps?.takeIf { it.date == today }?.map.orEmpty() - from
        return copy(swaps = Swaps(today, if (to.id == from) map else map + (from to to.id)))
    }

    /** Un esercizio solo, scelto a mano; null se oggi è troppo. */
    fun single(e: Exercise, today: LocalDate): Plan? = Planner.single(e, limits, readiness(today), history, symptoms)

    /** Le serie fatte in quella sessione. */
    fun setsOf(s: SessionRecord): List<SetRecord> = history.filter { it.session == s.startedAt }.ifEmpty {
        // Le serie più vecchie dicono solo il giorno: con due sessioni non si può sapere di quale fossero.
        if (sessions.count { it.date == s.date } == 1) history.filter { it.date == s.date && it.session == null } else emptyList()
    }

    /** Toglie una sessione e le sue serie: Salute, progressi e acqua si rifanno da soli, perché vengono tutti dal diario. */
    fun without(s: SessionRecord): AppData = setsOf(s).toSet().let { gone -> copy(sessions = sessions.filter { it.startedAt != s.startedAt }, history = history.filter { it !in gone }) }

    /** Rimette una sessione tolta per sbaglio, con le sue [sets], al posto di prima. */
    fun with(s: SessionRecord, sets: List<SetRecord>): AppData {
        if (sessions.any { it.startedAt == s.startedAt }) return this
        val at = history.indexOfFirst { it.date > s.date || it.date == s.date && (it.session ?: 0) > s.startedAt }.let { if (it < 0) history.size else it }
        return copy(sessions = (sessions + s).sortedBy { it.startedAt }, history = history.take(at) + sets + history.drop(at))
    }

    /** Toglie un malessere segnato per sbaglio. */
    fun without(s: SymptomRecord): AppData = copy(symptoms = symptoms - s)

    /** Cosa c'è dentro, in una frase: si legge prima di sostituire i dati con una copia. */
    fun contents(today: LocalDate): String {
        if (sessions.isEmpty()) return if (history.isEmpty()) "Nessun allenamento" else "Nessuna sessione, ${history.size} serie"
        val first = sessions.minOf { it.date }
        val last = sessions.maxOf { it.date }
        val form = DateTimeFormatter.ofPattern(if (first.year == today.year && last.year == today.year) "d MMMM" else "d MMMM yyyy", Locale.ITALIAN)
        val period = if (first == last) "il ${first.format(form)}" else "dal ${first.format(form)} al ${last.format(form)}"
        return "${sessions.size} ${if (sessions.size == 1) "sessione" else "sessioni"}, $period"
    }

    /** Separa le tracce del battito, che da sole sono quattro quinti del peso. Nella sessione resta la media. */
    fun detached(): Pair<AppData, Map<Long, List<HeartSample>>> {
        val traces = sessions.filter { it.heart.isNotEmpty() }.associate { it.startedAt to it.heart }
        if (traces.isEmpty()) return this to traces
        return copy(sessions = sessions.map { s -> if (s.heart.isEmpty()) s else s.copy(heart = emptyList(), hrAvg = s.hrAvg ?: s.heart.map { it.bpm }.average().toInt()) }) to traces
    }

    /** Il contrario: per una copia, che deve contenere tutto. */
    fun attached(trace: (Long) -> List<HeartSample>): AppData = copy(sessions = sessions.map { if (it.heart.isEmpty()) it.copy(heart = trace(it.startedAt)) else it })

    /** Rimette nei limiti i valori che l'app non scriverebbe mai: un file ritoccato non deve farla cadere. */
    private fun clean(): AppData = copy(
        minutes = minutes.coerceIn(5, 90),
        limits = limits.copy(maxHeartRate = limits.maxHeartRate?.takeIf { it in Limits.HEART }),
        test = test.mapValues { it.value.coerceIn(0, 100) },
        feelings = feelings.filterValues { it in 1..5 },
        history = history.filter { it.target > 0 && it.done >= 0 && it.date.year >= FIRST_YEAR },
        sessions = sessions.filter { it.endedAt >= it.startedAt && it.date.year >= FIRST_YEAR },
        reminders = reminders.copy(minute = reminders.minute?.takeIf { it in 0 until 24 * 60 }),
        water = water.clean(),
        drinks = drinks.filter { it.ml in 1..3000 && it.at > 0 }.distinctBy { it.at }.sortedBy { it.at },
        bases = bases.filterValues { it in WaterSettings.GOAL },
        activities = activities.filter { it.end > it.start && it.end - it.start < 24 * 3_600_000L },
        moves = moves.filterValues { (it.steps ?: 0) in 0..200_000 && (it.kcal ?: 0) in 0..20_000 },
        kilos = kilos?.takeIf { it in WaterSettings.KILOS },
        skin = skin.clean(),
        skinDone = skinDone.filterValues { it.isNotEmpty() },
        skinChecks = skinChecks.sortedBy { it.date },
        skinEvents = skinEvents.sortedBy { it.date },
        scroll = scroll.clean(),
        scrolls = scrolls.mapValues { it.value.clean() },
    )

    fun toJson(): String = json.encodeToString(serializer(), this)

    companion object {
        /** 2: le tracce del battito stanno in file separati, le sessioni ne tengono la media. */
        const val VERSION = 2
        private const val FIRST_YEAR = 2000
        internal val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; coerceInputValues = true }

        fun fromJson(text: String): AppData = read(text).data

        /** Legge il file dell'app. Se qualche elemento non si capisce lascia fuori solo quello. */
        fun read(text: String): Reading {
            val whole = runCatching { json.decodeFromString(serializer(), text) }.getOrNull()
            return if (whole != null) Reading(whole.upgraded(), 0) else salvage(json.parseToJsonElement(text).jsonObject)
        }

        /** Legge una copia scelta dall'utente: solo file che ha scritto Fulcro, altrimenti un file qualsiasi passerebbe per un archivio vuoto. */
        fun fromBackup(text: String): Reading {
            val no = "Questo file non è una copia di Fulcro."
            val root = runCatching { json.parseToJsonElement(text) }.getOrNull() as? JsonObject ?: throw BackupException(no)
            val version = (root["version"] as? JsonPrimitive)?.intOrNull ?: throw BackupException(no)
            if (root["history"] !is JsonArray || root["sessions"] !is JsonArray) throw BackupException(no)
            if (version > VERSION) throw BackupException("Questa copia viene da una versione più recente di Fulcro. Aggiorna l'app e riprova.")
            val reading = runCatching { read(text) }.getOrElse { throw BackupException(no) }
            if (reading.lost > 0 && reading.data.history.isEmpty() && reading.data.sessions.isEmpty()) throw BackupException(no)
            return reading
        }

        private fun AppData.upgraded() = copy(version = VERSION).clean()

        /** Prova ogni campo da solo, e negli elenchi ogni elemento: quello che non si legge resta fuori, il resto si salva. */
        private fun salvage(root: JsonObject): Reading {
            var lost = 0
            fun good(key: String, value: JsonElement) = runCatching { json.decodeFromJsonElement(serializer(), JsonObject(mapOf(key to value))) }.isSuccess
            val kept = buildMap {
                for ((key, value) in root) when {
                    good(key, value) -> put(key, value)
                    value is JsonArray -> put(key, JsonArray(value.filter { one -> good(key, JsonArray(listOf(one))).also { if (!it) lost++ } }))
                    value is JsonObject -> JsonObject(value.filter { (k, v) -> good(key, JsonObject(mapOf(k to v))).also { if (!it) lost++ } }).let { if (good(key, it)) put(key, it) }
                    else -> lost++
                }
            }
            return Reading(json.decodeFromJsonElement(serializer(), JsonObject(kept)).upgraded(), lost)
        }
    }
}
