package io.github.hackerinotrollerino.fulcro.core

import io.github.hackerinotrollerino.fulcro.core.Vitality.Kind
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VitalityTest {
    /** Un lunedì. */
    private val start = LocalDate.of(2026, 3, 2)
    private val zone: ZoneId = ZoneOffset.UTC

    private fun session(day: LocalDate, minutes: Int = 25, hour: Int = 18) =
        day.atTime(hour, 0).toInstant(ZoneOffset.UTC).toEpochMilli().let { SessionRecord(day, it, it + minutes * 60_000L, true) }

    /** "x" allenato, "." saltato. */
    private fun data(pattern: String) = AppData(sessions = pattern.mapIndexedNotNull { i, c -> if (c == 'x') session(start.plusDays(i.toLong())) else null })
    private fun of(pattern: String, d: AppData = data(pattern)) = Vitality.of(d, start.plusDays(pattern.length - 1L))

    @Test
    fun `ogni giorno sale fino a 100 e ci resta`() {
        val v = of("x".repeat(40))
        assertTrue(v.days.zipWithNext().all { (a, b) -> b.value > a.value || a.value == 100 })
        val full = v.days.indexOfFirst { it.value == 100 } + 1
        assertTrue("arriva a 100 in $full giorni", full in 20..28)
        assertEquals(100, v.value)
        assertEquals(0, v.gain)
    }

    @Test
    fun `saltando scende, prima piano`() {
        val v = of("x".repeat(30) + ".....")
        // Il primo giorno è riposo guadagnato, il secondo anche: nei sei giorni prima ce ne sono cinque allenati.
        assertEquals(listOf(Kind.RIPOSO, Kind.RIPOSO, Kind.SALTATO, Kind.SALTATO), v.days.takeLast(4).map { it.kind })
        assertEquals(listOf(0, 0, -2, -4), v.days.takeLast(4).map { it.change })
        assertEquals(94, v.value)
    }

    @Test
    fun `oggi non toglie niente finché la giornata è aperta`() {
        val v = of("xx.")
        assertEquals(2, v.days.size)
        assertFalse(v.doneToday)
        assertEquals(2, v.loss)
        assertEquals(Vitality.rise(v.value), v.gain)
    }

    @Test
    fun `non scende sotto zero e riparte`() {
        val v = of("x" + ".".repeat(20) + "x")
        assertTrue(v.days.all { it.value in 0..100 })
        assertEquals(0, v.days[v.days.size - 2].value)
        assertEquals(12, v.value)
    }

    @Test
    fun `tre volte a settimana tiene un livello buono, non cento`() {
        val v = of("x.x.x..".repeat(20))
        assertTrue("${v.value}", v.value in 55..80)
        assertEquals(20, v.weeks)
    }

    @Test
    fun `la seconda sessione del giorno non aggiunge niente`() {
        val d = data("x").let { it.copy(sessions = it.sessions + it.sessions) }
        assertEquals(of("x").value, of("x", d).value)
    }

    @Test
    fun `malessere e pausa per un sintomo la fermano, anche dopo averlo chiarito`() {
        val sick = data("xxx.......").copy(symptoms = listOf(SymptomRecord(start.plusDays(3), Symptom.CAPOGIRO)))
        val high = of("xxx").value
        assertEquals(high, of("xxx.......", sick).value)
        val cleared = sick.copy(symptoms = sick.symptoms.map { it.copy(cleared = true, clearedOn = start.plusDays(6)) })
        // Fermi dal terzo al sesto giorno, poi due giorni saltati e oggi ancora aperto.
        assertEquals(high - 2 - 4, of("xxx.......", cleared).value)
        val tired = data("xxx..").copy(feelings = mapOf(start.plusDays(3) to 1))
        assertEquals(Kind.FERMO, of("xxx..", tired).days.last().kind)
    }

    @Test
    fun `giorni di fila`() {
        assertEquals(6, of("xxxxxx").run)
        assertEquals("il riposo guadagnato non interrompe", 7, of("xxxxxx.x").run)
        assertEquals(1, of("xx..x").run)
        assertEquals(0, of("xx....").run)
    }

    @Test
    fun `settimane di fila, quella in corso non interrompe`() {
        assertEquals(2, of("x.x.x..xxx....x").weeks)
        assertEquals(3, of("x.x.x..xxx....x.x.x").weeks)
        assertEquals(0, of("x.x.x..x......x").weeks)
    }

    @Test
    fun `senza sessioni vale zero e invita a partire`() {
        val v = Vitality.of(AppData(), start)
        assertEquals(0, v.value)
        assertEquals(12, v.gain)
        assertEquals(0, v.loss)
        assertEquals(0, v.weeks)
    }

    // ---- Traguardi

    @Test
    fun `i traguardi hanno il giorno in cui sono arrivati`() {
        val d = data("x".repeat(12))
        val goals = Goals.of(d, start.plusDays(11))
        assertEquals(start, goals.single { it.id == "SESSIONI1" }.on)
        assertEquals(start.plusDays(9), goals.single { it.id == "SESSIONI10" }.on)
        assertEquals(12, goals.single { it.id == "SESSIONI25" }.have)
        assertNull(goals.single { it.id == "SESSIONI25" }.on)
        assertEquals("due settimane con tre allenamenti", start.plusDays(9), goals.single { it.id == "SETTIMANE2" }.on)
        assertEquals(start.plusDays(11), goals.single { it.id == "ORE5" }.on)
        assertTrue(Goals.next(goals).none { it.done })
        assertEquals(goals.size, goals.distinctBy { it.id }.size)
    }

    @Test
    fun `un passo avanti è fare quello che chiede il programma, non di più`() {
        fun set(target: Int, done: Int) = SetRecord("squat", start, target, done)
        assertTrue(Steps.of(emptyList(), listOf(set(10, 10))).isEmpty())
        assertTrue(Steps.of(listOf(set(10, 10)), listOf(set(10, 15))).isEmpty())
        val step = Steps.of(listOf(set(10, 10)), listOf(set(12, 11), set(12, 12))).single()
        assertEquals(10 to 12, step.from to step.to)
    }

    // ---- Promemoria

    @Test
    fun `l'ora si impara dalle ultime sessioni`() {
        assertEquals(LocalTime.of(18, 0), Reminders.time(AppData(), zone))
        val d = AppData(sessions = List(5) { session(start.plusDays(it.toLong()), hour = 7 + it % 2) })
        assertEquals(LocalTime.of(7, 0), Reminders.time(d.copy(sessions = d.sessions.take(3)), zone))
        assertEquals(LocalTime.of(20, 30), Reminders.time(d.copy(reminders = ReminderSettings(minute = 20 * 60 + 30)), zone))
    }

    @Test
    fun `quando avvisare`() {
        val d = AppData(reminders = ReminderSettings(minute = 18 * 60))
        assertEquals(start.atTime(9, 0) to NudgeKind.RIEPILOGO, Reminders.next(d, start.atTime(8, 0), zone))
        assertEquals(start.atTime(18, 0) to NudgeKind.PROMEMORIA, Reminders.next(d, start.atTime(9, 0), zone))
        assertEquals(start.atTime(20, 30) to NudgeKind.SECONDO, Reminders.next(d, start.atTime(18, 0), zone))
        assertEquals(start.plusDays(1).atTime(18, 0) to NudgeKind.PROMEMORIA, Reminders.next(d, start.atTime(20, 30), zone))
        assertNull(Reminders.next(d.copy(reminders = ReminderSettings(on = false)), start.atTime(8, 0), zone))
        val late = AppData(reminders = ReminderSettings(minute = 21 * 60))
        assertEquals("troppo tardi per un secondo avviso", start.plusDays(1).atTime(21, 0) to NudgeKind.PROMEMORIA, Reminders.next(late, start.atTime(21, 0), zone))
        // Qualunque sia l'ora di adesso, il prossimo avviso è sempre nel futuro.
        var now: LocalDateTime = start.atTime(0, 0)
        repeat(40) { val (at, _) = Reminders.next(d, now, zone)!!; assertTrue(at > now); now = at }
    }

    @Test
    fun `non disturba chi si è già allenato, sta male o è in pausa`() {
        val today = start.plusDays(2)
        assertNull(Reminders.message(data("xxx"), today, NudgeKind.PROMEMORIA))
        val d = data("xx")
        assertEquals("È ora di allenarti", Reminders.message(d, today, NudgeKind.PROMEMORIA)!!.title)
        assertNull(Reminders.message(d.copy(symptoms = listOf(SymptomRecord(today, Symptom.NAUSEA))), today, NudgeKind.PROMEMORIA))
        assertNull(Reminders.message(d.copy(symptoms = listOf(SymptomRecord(start, Symptom.CAPOGIRO))), today.plusDays(5), NudgeKind.PROMEMORIA))
        assertNull(Reminders.message(d.copy(reminders = ReminderSettings(on = false)), today, NudgeKind.PROMEMORIA))
    }

    @Test
    fun `dopo una pausa lunga si dirada`() {
        val d = data("x")
        val told = (1L..60L).filter { Reminders.message(d, start.plusDays(it), NudgeKind.PROMEMORIA) != null }
        assertEquals((1L..7L).toList(), told.filter { it <= 7 })
        assertEquals(listOf(8L, 10L, 12L, 14L, 16L, 18L, 20L), told.filter { it in 8..21 })
        assertEquals(listOf(28L, 35L, 42L, 49L, 56L), told.filter { it > 21 })
        assertTrue((4L..60L).all { Reminders.message(d, start.plusDays(it), NudgeKind.SECONDO) == null })
    }

    @Test
    fun `i testi dicono numeri veri`() {
        val d = data("xxx")
        val m = Reminders.message(d, start.plusDays(3), NudgeKind.PROMEMORIA)!!
        val v = Vitality.of(d, start.plusDays(3))
        assertEquals("3 giorni di fila: continui?", m.title)
        assertTrue(m.text, "da ${v.value} a ${v.value + v.gain}" in m.text && m.minutes == 25 && Regex("\\d+ minuti") in m.text)
        assertTrue("da 0: con oggi arriva a 12" in Reminders.message(AppData(), start, NudgeKind.PROMEMORIA)!!.text)
        val week = Reminders.message(data("x.x.x..x"), start.plusDays(7), NudgeKind.RIEPILOGO)!!
        assertEquals("La tua settimana: 3 sessioni, 1 h e 15 min", week.title)
        assertNull(Reminders.message(AppData(), start, NudgeKind.RIEPILOGO))
    }
}
