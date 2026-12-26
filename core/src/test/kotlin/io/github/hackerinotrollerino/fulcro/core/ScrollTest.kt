package io.github.hackerinotrollerino.fulcro.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ScrollTest {
    private val rome = ZoneId.of("Europe/Rome")
    private val day = LocalDate.of(2026, 12, 16)
    private fun at(hour: Int, minute: Int = 0, second: Int = 0, on: LocalDate = day) = on.atTime(hour, minute, second).atZone(rome).toInstant().toEpochMilli()
    private fun open(at: Long, page: String = "Home") = ScreenEvent(at, page, true)
    private fun shut(at: Long, page: String = "Home") = ScreenEvent(at, page, false)
    private fun off(at: Long) = ScreenEvent(at, null, false)
    private fun spent(minutes: Int, opens: Int = 5) = ScrollDay(minutes * 60, opens)
    /** [minutes]: i giorni prima di oggi, dal più vecchio a ieri. */
    private fun past(vararg minutes: Int, scroll: ScrollSettings = ScrollSettings()) =
        AppData(scroll = scroll, scrolls = minutes.withIndex().associate { (i, m) -> day.minusDays((minutes.size - i).toLong()) to spent(m) })
    private fun with(minutes: Int, limit: Int? = null, opens: Int = 1) = AppData(scroll = ScrollSettings(limit = limit), scrolls = mapOf(day to spent(minutes, opens)))
    private fun List<Use>.pairs() = map { it.from to it.to }

    // ---- Dagli eventi di Android ai minuti

    @Test fun `da quando compare a quando sparisce`() {
        assertEquals(listOf(at(10) to at(10, 5)), Scroll.uses(listOf(open(at(10)), shut(at(10, 5))), at(12)).pairs())
        assertTrue(Scroll.uses(emptyList(), at(12)).isEmpty())
    }

    @Test fun `passando da una schermata all'altra resta un uso solo`() {
        val events = listOf(open(at(10)), open(at(10, 1), "Reel"), shut(at(10, 1, 1)), shut(at(10, 6), "Reel"))
        assertEquals(listOf(at(10) to at(10, 6)), Scroll.uses(events, at(12)).pairs())
    }

    @Test fun `schermo spento e riavvio chiudono quello che era aperto`() {
        assertEquals(listOf(at(10) to at(10, 3)), Scroll.uses(listOf(open(at(10)), off(at(10, 3)), shut(at(11))), at(12)).pairs())
        assertTrue("senza Instagram aperto non vuol dire niente", Scroll.uses(listOf(off(at(10))), at(12)).isEmpty())
    }

    @Test fun `quello ancora aperto conta fino a adesso`() =
        assertEquals(listOf(at(10) to at(10, 7)), Scroll.uses(listOf(open(at(10))), at(10, 7)).pairs())

    @Test fun `un evento datato nel futuro non conta`() =
        assertTrue(Scroll.uses(listOf(open(at(15))), at(12)).isEmpty())

    @Test fun `una chiusura senza apertura non inventa tempo`() =
        assertTrue(Scroll.uses(listOf(shut(at(10))), at(12)).isEmpty())

    // ---- Dai minuti ai giorni

    private fun days(vararg uses: Use, first: LocalDate = day) = Scroll.days(uses.toList(), first, day, rome)

    @Test fun `uscire e rientrare entro un minuto è la stessa apertura`() {
        assertEquals(1, days(Use(at(10), at(10, 2)), Use(at(10, 2, 40), at(10, 5))).getValue(day).opens)
        assertEquals(2, days(Use(at(10), at(10, 2)), Use(at(10, 4), at(10, 5))).getValue(day).opens)
    }

    @Test fun `il lampo prima della pausa non è un'apertura`() {
        val d = days(Use(at(10), at(10, 0, 1))).getValue(day)
        assertEquals(0, d.opens); assertEquals(0, d.seconds)
    }

    @Test fun `a cavallo della mezzanotte ogni giorno ha i suoi minuti`() {
        val before = day.minusDays(1)
        val d = days(Use(at(23, 50, on = before), at(0, 20)), first = before)
        assertEquals(10 * 60, d.getValue(before).seconds); assertEquals(20 * 60, d.getValue(day).seconds)
        assertEquals("si conta dove comincia", listOf(1, 0), listOf(d.getValue(before).opens, d.getValue(day).opens))
    }

    @Test fun `le fasce di tre ore si dividono il tempo`() {
        val d = days(Use(at(20, 30), at(21, 30))).getValue(day)
        assertEquals(listOf(0, 0, 0, 0, 0, 0, 30 * 60, 30 * 60), d.bands); assertEquals(d.seconds, d.bands.sum())
    }

    @Test fun `un giorno senza Instagram vale zero, non manca`() {
        val d = days(first = day.minusDays(2))
        assertEquals(3, d.size); assertTrue(d.values.all { it.seconds == 0 })
    }

    @Test fun `il giorno in cui cambia l'ora non perde e non inventa niente`() {
        for (change in listOf(LocalDate.of(2026, 10, 25), LocalDate.of(2026, 3, 29))) {
            val from = change.atStartOfDay(rome).toInstant().toEpochMilli()
            val d = Scroll.days(listOf(Use(from, from + 6 * 3_600_000L)), change, change, rome).getValue(change)
            assertEquals(6 * 3600, d.seconds); assertEquals(6 * 3600, d.bands.sum())
        }
    }

    // ---- Quello che resta nel diario

    @Test fun `una lettura parziale non cancella quello che si sapeva`() {
        val d = with(40).scrollLeft(day).scrolled(mapOf(day to spent(12)))
        assertEquals(40 * 60, d.scrolls.getValue(day).seconds)
        val more = d.scrolled(mapOf(day to spent(50, 9)))
        assertEquals(50 * 60, more.scrolls.getValue(day).seconds); assertEquals(9, more.scrolls.getValue(day).opens)
        assertEquals("le rinunce le sa solo Fulcro", 1, more.scrolls.getValue(day).left)
    }

    @Test fun `se non è cambiato niente non si riscrive il diario`() = with(40).let { assertSame(it, it.scrolled(mapOf(day to spent(40, 1)))) }

    @Test fun `ogni pausa finisce con una rinuncia o con un motivo`() {
        val d = AppData().scrollLeft(day).scrollLeft(day).scrollIn(day, ScrollReason.MESSAGGIO).scrolls.getValue(day)
        assertEquals(2, d.left); assertEquals(mapOf(ScrollReason.MESSAGGIO to 1), d.reasons); assertEquals(3, d.tries)
    }

    @Test fun `il diario si salva e si rilegge, e i valori impossibili non passano`() {
        val d = with(40, 30).scrollIn(day, ScrollReason.PAUSA)
        assertEquals(d, AppData.fromJson(d.toJson()))
        val odd = AppData(scroll = ScrollSettings(limit = -5, breath = 900), scrolls = mapOf(day to ScrollDay(999_999, -3, listOf(1, 2), -1))).toJson().let(AppData::fromJson)
        assertNull(odd.scroll.limit); assertTrue(odd.scroll.breath in ScrollSettings.BREATHS)
        assertEquals(ScrollDay(24 * 3600), odd.scrolls.getValue(day))
    }

    @Test fun `un diario di prima si apre senza Instagram`() {
        val old = AppData.fromJson("""{"version":2,"history":[],"sessions":[]}""")
        assertEquals(ScrollSettings(), old.scroll); assertFalse(old.scroll.gate); assertTrue(old.scrolls.isEmpty())
    }

    // ---- Il limite

    @Test fun `abbassare il limite vale subito, alzarlo da domani`() {
        val d = past(60, scroll = ScrollSettings(limit = 30, limited = day.minusDays(9)))
        assertEquals(15, Scroll.limit(d.scrollLimit(day, 15), day))
        val up = d.scrollLimit(day, 60)
        assertEquals(30, Scroll.limit(up, day)); assertEquals(60, Scroll.limit(up, day.plusDays(1)))
        val off = d.scrollLimit(day, null)
        assertEquals(30, Scroll.limit(off, day)); assertNull(Scroll.limit(off, day.plusDays(1)))
        assertEquals("un ripensamento cancella il cambio in arrivo", 30, Scroll.limit(up.scrollLimit(day, 30), day.plusDays(1)))
    }

    @Test fun `il giorno in cui si sceglie si può ancora correggere`() {
        val first = AppData().scrollLimit(day, 15)
        assertEquals(60, Scroll.limit(first.scrollLimit(day, 60), day))
        assertNull(Scroll.limit(first.scrollLimit(day, null), day))
        assertEquals(15, Scroll.limit(first.scrollLimit(day.plusDays(1), 60), day.plusDays(1)))
    }

    @Test fun `quanto resta oggi`() {
        assertNull(Scroll.left(with(10), day))
        assertEquals(20, Scroll.left(with(10, 30), day)); assertEquals(0, Scroll.left(with(45, 30), day))
    }

    @Test fun `il limite proposto è un quarto in meno di adesso`() {
        assertNull(Scroll.suggest(past(60), day))
        assertEquals(45, Scroll.suggest(past(60, 60, 60), day)); assertEquals(15, Scroll.suggest(past(10, 10, 10), day))
        assertTrue(Scroll.suggest(past(400, 400, 400), day)!! in ScrollSettings.LIMITS)
    }

    // ---- La pausa

    private val noon = day.atTime(12, 0)

    @Test fun `il respiro si allunga con le aperture, oltre il limite e la sera`() {
        assertEquals(6, Scroll.wait(AppData(), noon))
        assertEquals(6, Scroll.wait(with(10, opens = 3), noon)); assertTrue(Scroll.wait(with(10, opens = 8), noon) > 6)
        assertEquals("non diventa una punizione", Scroll.LONGEST, Scroll.wait(with(10, opens = 80), noon))
        assertTrue(Scroll.wait(with(31, 30), noon) >= 18); assertTrue(Scroll.wait(AppData(), day.atTime(23, 0)) >= 18)
        assertEquals(6, Scroll.wait(AppData(scroll = ScrollSettings(evening = false)), day.atTime(23, 0)))
    }

    @Test fun `la sera comincia un'ora prima di quando dormi`() {
        fun night(d: AppData, hour: Int, minute: Int = 0) = Scroll.night(d, day.atTime(hour, minute))
        assertFalse(night(AppData(), 22)); assertTrue(night(AppData(), 22, 30)); assertTrue(night(AppData(), 3)); assertFalse(night(AppData(), 6))
        val late = AppData(health = (1L..5L).map { DayHealth(day.minusDays(it), bed = 90) })
        assertFalse(night(late, 23, 50)); assertTrue(night(late, 0, 40))
        val early = AppData(health = (1L..5L).map { DayHealth(day.minusDays(it), bed = -90) })
        assertTrue(night(early, 21, 45))
    }

    @Test fun `il motivo decide quanto si resta, e il limite lo accorcia`() {
        for (r in ScrollReason.entries) assertEquals(r.minutes, Scroll.minutes(with(10), day, r))
        assertEquals(4, Scroll.minutes(with(26, 30), day, ScrollReason.PAUSA)); assertEquals(3, Scroll.minutes(with(26, 30), day, ScrollReason.MESSAGGIO))
        assertTrue("oltre il limite si entra ancora, ma poco", ScrollReason.entries.all { Scroll.minutes(with(50, 30), day, it) in 1..Scroll.OVER })
    }

    @Test fun `la pausa dice i fatti di oggi`() {
        assertEquals("È la prima volta oggi.", Scroll.facts(AppData(), day))
        assertEquals("Oggi: 34 min in 7 aperture. Ne restano 11.", Scroll.facts(with(34, 45, 7), day))
        assertEquals("Oggi: 34 min in 1 apertura.", Scroll.facts(with(34), day))
        assertEquals("Oggi: 50 min in 7 aperture. Il limite era 45.", Scroll.facts(with(50, 45, 7), day))
        assertEquals("Oggi nessuna apertura: l'hai lasciato stare 2 volte.", Scroll.facts(AppData().scrollLeft(day).scrollLeft(day), day))
    }

    // ---- Cosa fare invece

    @Test fun `prima di dormire si propone solo di dormire`() =
        assertEquals(InsteadKind.DORMI, Scroll.instead(AppData(), day.atTime(23, 30), rome).kind)

    @Test fun `di notte fonda non manca poco a quando ti addormenti`() {
        fun text(d: AppData, hour: Int, minute: Int = 0) = Scroll.instead(d, day.atTime(hour, minute), rome).text
        assertTrue("Manca poco" in text(AppData(), 22, 45)); for (h in listOf(0, 3, 4)) assertTrue("dormi già" in text(AppData(), h, 30))
        val owl = AppData(health = (0L..5L).map { DayHealth(day.minusDays(it), 450, bed = 60) })
        assertTrue("chi va a letto all'una", "Manca poco" in text(owl, 0, 30) && "dormi già" in text(owl, 1, 30))
    }

    @Test fun `la sessione si propone finché non è fatta e mai a chi sta male`() {
        fun kinds(d: AppData) = (0..11).map { Scroll.instead(d.copy(scrolls = mapOf(day to ScrollDay(left = it))), noon, rome).kind }.toSet()
        assertTrue(InsteadKind.ALLENATI in kinds(AppData()))
        val done = AppData(sessions = listOf(SessionRecord(day, at(8), at(8, 30), true)))
        assertFalse(InsteadKind.ALLENATI in kinds(done))
        assertFalse(InsteadKind.ALLENATI in kinds(AppData(symptoms = listOf(SymptomRecord(day, Symptom.NAUSEA)))))
    }

    @Test fun `l'acqua si propone solo a chi è indietro`() {
        fun kinds(d: AppData) = (0..11).map { Scroll.instead(d.copy(scrolls = mapOf(day to ScrollDay(left = it))), noon, rome).kind }.toSet()
        assertTrue(InsteadKind.BEVI in kinds(AppData()))
        assertFalse(InsteadKind.BEVI in kinds(AppData(drinks = listOf(Drink(at(9), 1500)))))
        assertFalse("con gli avvisi spenti non se ne parla", InsteadKind.BEVI in kinds(AppData(water = WaterSettings(on = false))))
    }

    @Test fun `la proposta cambia da una volta all'altra`() {
        val all = (0..11).map { Scroll.instead(AppData(scrolls = mapOf(day to ScrollDay(left = it))), noon, rome).title }
        assertTrue(all.toSet().size >= 4); assertTrue(all.zipWithNext().all { (a, b) -> a != b })
    }

    // ---- Come sta andando

    @Test fun `la media guarda gli ultimi sette giorni interi`() {
        val d = past(90, 90, 90, 90, 90, 90, 90, 30, 30, 30, 30, 30, 30, 30).let { it.copy(scrolls = it.scrolls + (day to spent(500))) }
        assertEquals(30 * 60, Scroll.average(d, day)); assertEquals(90 * 60, Scroll.average(d, day.minusDays(7)))
        assertNull("due giorni non fanno una media", Scroll.average(past(10, 10), day))
    }

    @Test fun `il tempo ripreso si misura da quando è cominciata la pausa`() {
        val start = day.minusDays(4)
        val d = past(60, 60, 60, 60, 40, 40, 40, scroll = ScrollSettings(gate = true, start = start))
        assertEquals(60 * 60, Scroll.before(d)); assertEquals(20, Scroll.saved(d, day))
        assertNull(Scroll.saved(past(60, 60, 60, 60, 40, 40, 40), day))
        assertNull("il primo giorno è presto per dirlo", Scroll.saved(d, start.plusDays(1)))
        assertTrue("se è peggiorata si dice", Scroll.saved(past(30, 30, 30, 30, 50, 50, 50, scroll = ScrollSettings(start = start)), day)!! < 0)
    }

    @Test fun `la pausa comincia una volta sola`() {
        val d = AppData().scrollGate(day, true)
        assertTrue(d.scroll.gate); assertEquals(day, d.scroll.start)
        assertEquals("spegnerla e riaccenderla non sposta il confronto", day, d.scrollGate(day.plusDays(3), false).scrollGate(day.plusDays(9), true).scroll.start)
    }

    @Test fun `una cosa sola da sapere`() {
        assertNull(Scroll.habit(AppData(), day))
        val evening = ScrollDay(3600, 5, listOf(0, 0, 0, 0, 0, 0, 600, 3000))
        val late = AppData(scrolls = (1L..6L).associate { day.minusDays(it) to evening })
        assertTrue(Scroll.habit(late, day)!!.contains("fra le 21 e mezzanotte"))
        val bored = late.copy(scrolls = late.scrolls + (day to ScrollDay(reasons = mapOf(ScrollReason.NIENTE to 6, ScrollReason.MESSAGGIO to 4))))
        assertTrue(Scroll.habit(bored, day)!!.contains("6 volte su 10"))
        val even = AppData(scrolls = (1L..6L).associate { day.minusDays(it) to ScrollDay(800, 5, List(8) { 100 }) })
        assertNull("un uso sparso non ha un momento peggiore", Scroll.habit(even, day))
    }

    @Test fun `le durate si leggono come si dicono`() {
        assertEquals(listOf("0 min", "1 min", "59 min", "1 h", "1 h 5 min"), listOf(0, 40, 59 * 60, 3600, 3900).map(Scroll::time))
    }

    @Test fun `quanti giorni interi all'anno`() = assertEquals(15, Scroll.yearly(3600))

    @Test fun `il lunedì si racconta la settimana`() {
        val monday = LocalDate.of(2026, 12, 14)
        val session = (1L..7L).map { monday.minusDays(it) }.map { SessionRecord(it, at(8, on = it), at(8, 30, on = it), true) }
        val d = AppData(sessions = session, scrolls = (1L..14L).associate { monday.minusDays(it) to spent(if (it <= 7) 30 else 50) })
        assertTrue(Reminders.message(d, monday, NudgeKind.RIEPILOGO)!!.text.contains("Instagram: 30 min al giorno, 20 in meno."))
        assertFalse(Reminders.message(d.copy(scrolls = emptyMap()), monday, NudgeKind.RIEPILOGO)!!.text.contains("Instagram"))
    }

    @Test fun `ogni fonte e ogni idea si può aprire`() {
        assertTrue(ScrollGuide.sources.size >= 3 && ScrollGuide.ideas.size >= 5)
        for (s in ScrollGuide.sources + ScrollGuide.ideas) { assertTrue(s.url.startsWith("https://")); assertTrue(s.name.isNotBlank() && s.about.isNotBlank()) }
    }
}
