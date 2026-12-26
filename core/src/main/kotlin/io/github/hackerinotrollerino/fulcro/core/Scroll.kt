@file:UseSerializers(DateSerializer::class)

package io.github.hackerinotrollerino.fulcro.core

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

/** Perché si entra. Dirlo prima aiuta a non restare per altro: ogni motivo ha i suoi [minutes], poi la pausa torna. */
enum class ScrollReason(val label: String, val short: String, val minutes: Int) {
    MESSAGGIO("Rispondo a qualcuno", "Messaggi", 3), CERCO("Cerco una cosa precisa", "Cercavi qualcosa", 5),
    PAUSA("Mi prendo una pausa", "Una pausa", 10), NIENTE("Nessun motivo", "Nessun motivo", 5),
}

/** Un limite che vale dal giorno [from]; senza [minutes], da quel giorno non ce n'è più uno. */
@Serializable
data class ScrollLimit(val minutes: Int?, val from: LocalDate)

@Serializable
data class ScrollSettings(
    /** La pausa prima di entrare. */
    val gate: Boolean = false,
    /** I minuti al giorno scelti dall'utente. */
    val limit: Int? = null,
    /** Un limite più largo aspetta il giorno dopo: nel momento in cui si vuole scorrere sarebbe troppo facile alzarlo. */
    val next: ScrollLimit? = null,
    /** Il giorno in cui è stato scelto: finché dura si può correggere liberamente. */
    val limited: LocalDate? = null,
    /** Quanto dura il respiro, in secondi. */
    val breath: Int = 6,
    /** Prima di dormire il respiro è più lungo. */
    val evening: Boolean = true,
    /** Il primo giorno con la pausa: quello che c'è prima fa da confronto. */
    val start: LocalDate? = null,
) {
    internal fun clean() = copy(limit = limit?.takeIf { it in LIMITS }, next = next?.takeIf { it.minutes == null || it.minutes in LIMITS }, breath = breath.coerceIn(BREATHS))

    companion object {
        val LIMITS = 5..240
        val BREATHS = 3..20
    }
}

/**
 * Un giorno di Instagram. [seconds], [opens] e [bands] li misura Android; [left] e [reasons] li sa solo la pausa.
 * [bands]: i secondi in ogni fascia di tre ore, da mezzanotte; vuoto se non c'è niente.
 */
@Serializable
data class ScrollDay(val seconds: Int = 0, val opens: Int = 0, val bands: List<Int> = emptyList(), val left: Int = 0, val reasons: Map<ScrollReason, Int> = emptyMap()) {
    /** Le volte in cui si è provato ad aprirlo, comprese quelle lasciate stare. */
    val tries get() = maxOf(opens, reasons.values.sum()) + left

    internal fun clean() = ScrollDay(seconds.coerceIn(0, 24 * 3600), opens.coerceAtLeast(0), bands.takeIf { l -> l.size == Scroll.BANDS && l.all { it in 0..5 * 3600 } }.orEmpty(), left.coerceAtLeast(0), reasons.filterValues { it > 0 })
}

/** Una schermata di Instagram che compare ([open]) o sparisce. Senza [page] riguarda tutto il telefono: schermo spento o riavvio. */
class ScreenEvent(val at: Long, val page: String?, val open: Boolean)

/** Un periodo con Instagram davanti agli occhi. */
class Use(val from: Long, val to: Long)

enum class InsteadKind { DORMI, ALLENATI, BEVI, PELLE, ALTRO }

/** Qualcosa da fare al posto di scorrere. */
class Instead(val kind: InsteadKind, val title: String, val text: String)

/**
 * Il tempo su Instagram: quanto, quando e perché, e la pausa prima di entrare.
 * La pausa segue quello che ha funzionato negli studi su one sec: conta soprattutto poter dire "lascia stare", e aspettare aiuta.
 * I secondi, le soglie e il quarto in meno del limite proposto sono scelte di Fulcro.
 */
object Scroll {
    const val BANDS = 8
    /** Il respiro più lungo: oltre diventa una punizione, e la si spegne. */
    const val LONGEST = 30
    /** Superato il limite si entra ancora, ma al massimo per questi minuti. */
    const val OVER = 5
    /** Uscire per meno di così e tornare è la stessa apertura. */
    private const val GAP = 60_000L
    /** Il lampo che si vede prima che arrivi la pausa. */
    private const val FLASH = 3_000L
    /** Le prime aperture del giorno hanno il respiro normale. */
    private const val CALM = 3
    private const val ENOUGH = 3
    private const val DAWN = 5 * 60
    private val NIGHT = 21 * 60..25 * 60
    private val TRAIN = LocalTime.of(7, 0)..LocalTime.of(21, 30)
    private val names = listOf("fra mezzanotte e le 3", "fra le 3 e le 6", "fra le 6 e le 9", "fra le 9 e mezzogiorno", "fra mezzogiorno e le 15", "fra le 15 e le 18", "fra le 18 e le 21", "fra le 21 e mezzanotte")

    // ---- Dagli eventi di Android ai giorni

    /** Mette in fila gli eventi: Instagram è davanti finché almeno una sua schermata è aperta. */
    fun uses(events: List<ScreenEvent>, now: Long): List<Use> {
        val pages = mutableSetOf<String>()
        var since = 0L
        val out = mutableListOf<Use>()
        for (e in events.filter { it.at <= now }.sortedBy { it.at }) {
            val before = pages.isNotEmpty()
            if (e.page == null) pages.clear() else if (e.open) pages += e.page else pages -= e.page
            if (!before && pages.isNotEmpty()) since = e.at
            if (before && pages.isEmpty()) out += Use(since, e.at)
        }
        if (pages.isNotEmpty()) out += Use(since, now)
        return out
    }

    /** I giorni da [first] a [today], anche quelli a zero: un giorno senza Instagram è una notizia, non un buco. */
    fun days(uses: List<Use>, first: LocalDate, today: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Map<LocalDate, ScrollDay> {
        val visits = uses.sortedBy { it.from }.fold(mutableListOf<MutableList<Use>>()) { all, u ->
            if (all.isNotEmpty() && u.from - all.last().last().to < GAP) all.last() += u else all += mutableListOf(u)
            all
        }.filter { v -> v.sumOf { it.to - it.from } >= FLASH }
        val spent = mutableMapOf<LocalDate, LongArray>()
        for (u in visits.flatten()) {
            var at = u.from
            while (at < u.to) {
                val t = Instant.ofEpochMilli(at).atZone(zone)
                val band = t.hour / 3
                val end = t.toLocalDate().atTime(band * 3, 0).plusHours(3).atZone(zone).toInstant().toEpochMilli().coerceIn(at + 1, u.to)
                spent.getOrPut(t.toLocalDate()) { LongArray(BANDS) }[band] += end - at
                at = end
            }
        }
        val opens = visits.groupingBy { Water.date(it.first().from, zone) }.eachCount()
        return generateSequence(first) { it.plusDays(1) }.takeWhile { it <= today }.associateWith { day ->
            val bands = spent[day]?.map { (it / 1000.0).roundToInt() }.orEmpty()
            ScrollDay(bands.sum(), opens[day] ?: 0, bands)
        }
    }

    // ---- Il limite

    fun limit(d: AppData, today: LocalDate): Int? = d.scroll.next?.takeIf { it.from <= today }.let { if (it != null) it.minutes else d.scroll.limit }

    /** I minuti che restano oggi; niente se non c'è un limite. */
    fun left(d: AppData, today: LocalDate): Int? = limit(d, today)?.let { (it - seconds(d, today) / 60).coerceAtLeast(0) }

    /** Un quarto in meno di adesso: abbastanza da sentirsi, non tanto da rinunciarci. */
    fun suggest(d: AppData, today: LocalDate): Int? = average(d, today)?.let { ((it / 60.0 * 0.75 / 15).roundToInt() * 15).coerceIn(15, ScrollSettings.LIMITS.last) }

    // ---- La pausa

    private fun seconds(d: AppData, day: LocalDate) = d.scrolls[day]?.seconds ?: 0

    /** Da un'ora prima di quando ti addormenti di solito, fino all'alba. */
    fun night(d: AppData, now: LocalDateTime): Boolean {
        return late(now) >= (bed(d, now) - 60).coerceIn(NIGHT)
    }

    /** Quando ti addormenti di solito, in minuti dalla mezzanotte prima: può passare le 24 ore. */
    private fun bed(d: AppData, now: LocalDateTime) = Water.usual(d, now.toLocalDate()) { it.bed }?.let { it + 24 * 60 } ?: (23 * 60 + 30)

    /** I minuti dalla mezzanotte; dopo mezzanotte, finché non è l'alba, è ancora la sera di prima. */
    private fun late(now: LocalDateTime) = (now.hour * 60 + now.minute).let { if (it < DAWN) it + 24 * 60 else it }

    /** Quanti secondi aspettare prima di poter entrare. */
    fun wait(d: AppData, now: LocalDateTime): Int {
        val today = now.toLocalDate()
        val base = d.scroll.breath
        val grown = base + 2 * ((d.scrolls[today]?.tries ?: 0) - CALM).coerceAtLeast(0)
        val slow = left(d, today) == 0 || d.scroll.evening && night(d, now)
        return (if (slow) maxOf(grown, base * 3) else grown).coerceAtMost(LONGEST)
    }

    /** Per quanto si entra con quel motivo. */
    fun minutes(d: AppData, today: LocalDate, reason: ScrollReason): Int = when (val left = left(d, today)) {
        null -> reason.minutes
        0 -> minOf(reason.minutes, OVER)
        else -> minOf(reason.minutes, left)
    }

    /** I fatti di oggi, senza giudizi. */
    fun facts(d: AppData, today: LocalDate): String {
        val t = d.scrolls[today]
        if (t == null || t.tries == 0) return "È la prima volta oggi."
        if (t.opens == 0) return "Oggi nessuna apertura: l'hai lasciato stare ${t.left} ${if (t.left == 1) "volta" else "volte"}."
        val rest = when (val left = left(d, today)) { null -> ""; 0 -> " Il limite era ${limit(d, today)}."; 1 -> " Ne resta 1."; else -> " Ne restano $left." }
        return "Oggi: ${time(t.seconds)} in ${t.opens} ${if (t.opens == 1) "apertura" else "aperture"}.$rest"
    }

    /** Cosa fare al posto di scorrere: prima quello che oggi manca davvero, a rotazione perché non diventi carta da parati. */
    fun instead(d: AppData, now: LocalDateTime, zone: ZoneId = ZoneId.systemDefault()): Instead {
        if (night(d, now)) return Instead(InsteadKind.DORMI, "Posa il telefono e dormi", if (late(now) < bed(d, now)) "Manca poco a quando ti addormenti di solito." else "A quest'ora di solito dormi già.")
        val today = now.toLocalDate()
        val list = buildList {
            val trained = Vitality.of(d, today).doneToday
            if (!trained && now.toLocalTime() in TRAIN && d.symptoms.none { it.date >= today.minusDays(1) } && d.plan(today) is Plan.Session)
                add(Instead(InsteadKind.ALLENATI, "${Reminders.SHORT_MINUTES} minuti di allenamento", "Bastano per salvare la giornata."))
            val water = Water.plan(d, today, zone)
            val at = now.atZone(zone).toInstant().toEpochMilli()
            if (water.on && water.pace(at, zone) - water.drunk(today, zone) >= water.glass) add(Instead(InsteadKind.BEVI, "Un bicchiere d'acqua", "Oggi sei un po' indietro."))
            val day = Skin.day(now)
            val moment = Skin.now(d, now, zone)
            if (Skin.ready(d) && !Skin.kept(d, day, moment) && now.toLocalTime() >= Skin.time(d, day, moment, zone)) add(Instead(InsteadKind.PELLE, "La routine della pelle", "Due o tre minuti, e per oggi è fatta."))
            add(Instead(InsteadKind.ALTRO, "Alzati e fai due passi", "Anche solo fino alla finestra."))
            add(Instead(InsteadKind.ALTRO, "Scrivi a una persona", "A una sola, e per davvero."))
            add(Instead(InsteadKind.ALTRO, "Resta senza fare niente", "Un minuto, guardando fuori."))
        }
        return list[(d.scrolls[today]?.tries ?: 0) % list.size]
    }

    // ---- Come sta andando

    private fun mean(days: List<ScrollDay>): Int? = days.takeIf { it.size >= ENOUGH }?.map { it.seconds }?.average()?.roundToInt()
    private fun span(d: AppData, from: LocalDate, until: LocalDate) = d.scrolls.filterKeys { it >= from && it < until }.toSortedMap().values.toList()

    /** I secondi al giorno nei sette giorni interi prima di [today]. */
    fun average(d: AppData, today: LocalDate): Int? = mean(span(d, today.minusDays(7), today))

    /** I secondi al giorno di prima che cominciasse la pausa. */
    fun before(d: AppData): Int? = d.scroll.start?.let { mean(span(d, it.minusDays(14), it)) }

    /** I minuti al giorno ripresi da quando c'è la pausa; sotto zero se è andata al contrario. */
    fun saved(d: AppData, today: LocalDate): Int? {
        val start = d.scroll.start ?: return null
        val now = mean(span(d, maxOf(start.plusDays(1), today.minusDays(7)), today)) ?: return null
        return before(d)?.let { ((it - now) / 60.0).roundToInt() }
    }

    /** I motivi degli ultimi sette giorni, oggi compreso, dal più frequente. */
    fun reasons(d: AppData, today: LocalDate): List<Pair<ScrollReason, Int>> =
        span(d, today.minusDays(6), today.plusDays(1)).flatMap { it.reasons.entries }.groupBy({ it.key }, { it.value }).map { (r, l) -> r to l.sum() }.sortedByDescending { it.second }

    /** Quanto tempo in ogni fascia di tre ore, negli ultimi quattordici giorni. */
    fun bands(d: AppData, today: LocalDate): List<Int> = span(d, today.minusDays(14), today.plusDays(1)).filter { it.bands.size == BANDS }.let { l -> List(BANDS) { i -> l.sumOf { it.bands[i] } } }

    /** Una cosa sola da sapere, se ce n'è una che vale la pena. */
    fun habit(d: AppData, today: LocalDate): String? {
        val why = reasons(d, today)
        val all = why.sumOf { it.second }
        val none = why.firstOrNull { it.first == ScrollReason.NIENTE }?.second ?: 0
        if (all >= 8 && none * 10 >= all * 4) return "${(none * 10.0 / all).roundToInt()} volte su 10 entri senza un motivo: sono le più facili da lasciare stare."
        if (span(d, today.minusDays(14), today).count { it.bands.isNotEmpty() } < 4) return null
        val bands = bands(d, today)
        val top = bands.indices.maxBy { bands[it] }
        val share = bands[top] * 100 / bands.sum().coerceAtLeast(1)
        return if (share >= 30) "Soprattutto ${names[top]}: il $share% del tempo. In quelle ore tieni il telefono lontano." else null
    }

    /** Per il riepilogo del lunedì. */
    internal fun recap(d: AppData, monday: LocalDate): String? {
        val week = (average(d, monday) ?: return null) / 60
        val change = average(d, monday.minusDays(7))?.let { week - it / 60 } ?: 0
        return "Instagram: $week min al giorno" + (if (change < 0) ", ${-change} in meno" else if (change > 0) ", $change in più" else "") + "."
    }

    /** I giorni interi, ventiquattr'ore su ventiquattro, che in un anno se ne vanno a questo ritmo. */
    fun yearly(seconds: Int): Int = (seconds * 365.0 / 86_400).roundToInt()

    /** "34 min", "1 h 5 min". */
    fun time(seconds: Int): String {
        val minutes = if (seconds in 1..59) 1 else seconds / 60
        return if (minutes < 60) "$minutes min" else "${minutes / 60} h" + if (minutes % 60 > 0) " ${minutes % 60} min" else ""
    }
}

/** Aggiunge quello che ha misurato Android. I totali possono solo crescere: una lettura parziale non toglie niente. */
fun AppData.scrolled(measured: Map<LocalDate, ScrollDay>): AppData {
    val fresh = measured.mapValues { (day, m) -> scrolls[day]?.let { old -> if (old.seconds >= m.seconds) old else old.copy(seconds = m.seconds, opens = m.opens, bands = m.bands) } ?: m }
    return if (fresh.all { (day, one) -> scrolls[day] == one }) this else copy(scrolls = scrolls + fresh)
}

private fun AppData.scroll(day: LocalDate, change: (ScrollDay) -> ScrollDay) = copy(scrolls = scrolls + (day to change(scrolls[day] ?: ScrollDay())))
fun AppData.scrollLeft(day: LocalDate): AppData = scroll(day) { it.copy(left = it.left + 1) }
fun AppData.scrollIn(day: LocalDate, reason: ScrollReason): AppData = scroll(day) { it.copy(reasons = it.reasons + (reason to (it.reasons[reason] ?: 0) + 1)) }

/** Accende o spegne la pausa. Il confronto con prima parte dalla prima volta. */
fun AppData.scrollGate(today: LocalDate, on: Boolean): AppData = copy(scroll = scroll.copy(gate = on, start = scroll.start ?: today.takeIf { on }))

/** Cambia il limite: più stretto vale subito, più largo o nessuno da domani. */
fun AppData.scrollLimit(today: LocalDate, minutes: Int?): AppData {
    val now = Scroll.limit(this, today)
    val free = now == null || scroll.limited == today || minutes != null && minutes <= now
    return copy(scroll = if (free) scroll.copy(limit = minutes, next = null, limited = if (now == null) today else scroll.limited)
    else scroll.copy(limit = now, next = ScrollLimit(minutes, today.plusDays(1))))
}
