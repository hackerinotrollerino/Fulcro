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

    private fun sets(id: String, day: LocalDate, count: Int, target: Int, rpe: Int? = null) = List(count) { SetRecord(id, day, target, target, rpe) }
    /** Dieci minuti di squat, oppure otto di marcia e una serie sola. */
    private fun hard(day: LocalDate) = sets("squat", day, 10, 15)
    private fun light(day: LocalDate) = sets("marcia", day, 8, 60) + sets("squat", day, 1, 15)

    /** "x" sessione dura, "l" leggera, "." saltato. */
    private fun data(pattern: String): AppData {
        val days = pattern.mapIndexedNotNull { i, c -> if (c == '.') null else start.plusDays(i.toLong()) to c }
        return AppData(sessions = days.map { session(it.first) }, history = days.flatMap { (day, c) -> if (c == 'x') hard(day) else light(day) })
    }
    private fun of(pattern: String, d: AppData = data(pattern)) = Vitality.of(d, start.plusDays(pattern.length - 1L))

    @Test
    fun `ogni giorno sale fino a 100 e ci resta`() {
        val v = of("x".repeat(40))
        assertTrue(v.days.zipWithNext().all { (a, b) -> b.value > a.value || a.value == 100 })
        val full = v.days.indexOfFirst { it.value == 100 } + 1
        assertTrue("arriva a 100 in $full giorni", full in 15..24)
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
        assertTrue(v.gain > 0)
    }

    @Test
    fun `non scende sotto zero e riparte`() {
        val v = of("x" + ".".repeat(20) + "x")
        assertTrue(v.days.all { it.value in 0..100 })
        assertEquals(0, v.days[v.days.size - 2].value)
        assertEquals(16, v.value)
    }

    @Test
    fun `tre volte a settimana tiene un livello buono, non cento`() {
        val v = of("x.x.x..".repeat(20))
        assertTrue("${v.value}", v.value in 70..88)
        assertEquals(20, v.weeks)
        // Le stesse tre volte, ma leggere, tengono un livello molto più basso.
        val soft = of("l.l.l..".repeat(20))
        assertTrue("${soft.value}", soft.value in 10..40)
    }

    @Test
    fun `una sessione leggera vale meno di una dura, a qualunque livello`() {
        val (l, m, h) = listOf(8.0, 20.0, 30.0).map(::Work)
        assertEquals(listOf(Load.LEGGERA, Load.MEDIA, Load.DURA), listOf(l, m, h).map { it.load })
        for (from in 0..98) assertTrue("$from", Vitality.rise(from, l) in 1..<Vitality.rise(from, h) && Vitality.rise(from, m) in Vitality.rise(from, l)..Vitality.rise(from, h))
        assertEquals(listOf(5, 11, 16), listOf(l, m, h).map { Vitality.rise(0, it) })
        assertEquals(0, Vitality.rise(100, h))
        assertTrue(of("lllll").value < of("xxxxx").value)
        // Una leggera tutti i giorni: ci si arriva lo stesso, ma ci vuole più del doppio.
        fun full(c: String) = of(c.repeat(120)).days.indexOfFirst { it.value == 100 } + 1
        assertTrue("${full("l")} contro ${full("x")}", full("l") > 2 * full("x"))
    }

    @Test
    fun `le sessioni dello stesso giorno si sommano fino a una dura`() {
        val one = data("x")
        val two = one.copy(sessions = one.sessions + one.sessions, history = one.history + one.history)
        assertEquals(of("x").value, of("x", two).value)
        val soft = data("l")
        val both = soft.copy(sessions = soft.sessions + session(start, hour = 20), history = soft.history + soft.history)
        assertTrue(of("l", both).value in of("l").value + 1..<of("x").value)
    }

    @Test
    fun `il lavoro conta quello che chiede il programma, non di più`() {
        val asked = Work.of(sets("squat", start, 3, 12))
        assertEquals(asked.points, Work.of(sets("squat", start, 3, 12).map { it.copy(done = 40) }).points, 0.001)
        assertEquals(asked.points / 2, Work.of(sets("squat", start, 3, 12).map { it.copy(done = 6) }).points, 0.001)
        assertEquals(0.0, Work.of(sets("squat", start, 3, 12).map { it.copy(done = 0) }).points, 0.001)
        // A parità di tempo pesa di più l'esercizio più duro.
        assertTrue(Work.of(sets("squat", start, 1, 15)).points > Work.of(sets("marcia", start, 1, 60)).points)
    }

    @Test
    fun `lo sforzo dichiarato aggiunge, non toglie, e arrivare al limite non paga`() {
        fun felt(rpe: Int?, over: Boolean = false) = Work.of(sets("squat", start, 3, 12, rpe).map { it.copy(overLimit = over) }).points
        assertEquals(felt(null), felt(9), 0.001)
        assertTrue(felt(15) > felt(null))
        assertEquals(felt(15), felt(17), 0.001)
        assertEquals("oltre il battito scelto non aggiunge", felt(null), felt(15, over = true), 0.001)
        // In un giorno di recupero averla sentita dura non la fa valere di più.
        val tough = AppData(sessions = listOf(session(start)), history = sets("marcia", start, 8, 60, 15))
        assertTrue(tough.work(start).points > tough.copy(feelings = mapOf(start to 1)).work(start).points)
    }

    @Test
    fun `chi finisce il programma prende almeno quello promesso, e seguirlo ogni giorno porta a 100`() {
        for (minutes in listOf(10, 25, 45)) {
            var d = AppData(minutes = minutes)
            var full = 0
            for (i in 0 until 90) {
                val day = start.plusDays(i.toLong())
                val plan = d.plan(day) as Plan.Session
                val told = Vitality.of(d, day)
                d = d.copy(
                    sessions = d.sessions + session(day, minutes),
                    history = d.history + plan.items.flatMap { p -> List(p.sets) { SetRecord(p.exercise.id, day, p.target, p.target, listOf(null, 11, 15)[i % 3]) } },
                )
                val now = Vitality.of(d, day)
                assertTrue("$minutes minuti, giorno $i", now.value >= told.value + told.gain && now.todayChange > 0 == told.value < 100)
                if (full == 0 && now.value == 100) full = i + 1
            }
            assertTrue("$minutes minuti: 100 in $full giorni", full in when (minutes) { 10 -> 45..85; 25 -> 20..40; else -> 15..28 })
        }
    }

    @Test
    fun `una giornata di mobilità, anche lunga, vale meno di una di forza`() {
        for (gear in listOf(Gear.entries.toSet(), Gear.HOME)) for (level in listOf(null, 20, 90)) for (minutes in listOf(25, 35, 45)) {
            var d = AppData(minutes = minutes, gear = gear, test = level?.let { l -> Area.entries.associateWith { l } } ?: emptyMap())
            val shares = mapOf(true to mutableListOf<Double>(), false to mutableListOf())
            for (i in 0L until 42L) {
                val day = start.plusDays(i)
                val plan = d.plan(day) as Plan.Session
                val work = Work.of(plan)
                if (i > 3) shares.getValue(plan.policy.strength) += work.share
                // Con i soli attrezzi di casa le sessioni lunghe hanno meno esercizi leggeri fra cui scegliere: lì conta la media.
                if (!plan.policy.strength && gear != Gear.HOME) assertTrue("$level $minutes $day ${work.share}", work.load < Load.DURA)
                d = d.copy(history = d.history + plan.items.flatMap { p -> List(p.sets) { SetRecord(p.exercise.id, day, p.target, p.target, 13) } })
            }
            assertTrue("$gear $level $minutes", shares.getValue(true).average() > 1.25 * shares.getValue(false).average())
        }
    }

    @Test
    fun `una sessione più lunga promette di più, e dopo una leggera c'è ancora spazio`() {
        val gains = listOf(10, 25, 45).map { Vitality.of(AppData(minutes = it), start).gain }
        assertTrue("$gains", gains[0] < gains[1] && gains[1] < gains[2])
        val d = data("l").copy(minutes = 45)
        val plan = d.plan(start) as Plan.Session
        val v = Vitality.of(d, start)
        assertTrue(v.doneToday && v.gain(plan) > 0)
        assertEquals("dopo una dura no", 0, Vitality.of(data("x"), start).gain(plan))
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
    fun `un malessere di oggi non riscrive i giorni passati`() {
        val before = data("xx..x....x.")
        val after = before.copy(symptoms = listOf(SymptomRecord(start.plusDays(10), Symptom.NAUSEA)))
        fun story(d: AppData) = of("xx..x....x.", d).let { v -> Triple(v.value, v.run, v.days.map { it.date to it.kind }) }
        assertEquals(story(before), story(after))
        assertEquals("oggi e domani invece si sta fermi", listOf(false, true, true, false), (9L..12L).map { after.stopped(start.plusDays(it)) })
    }

    private fun activity(day: LocalDate, minutes: Int, rpe: Int = 15) = day.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli().let { Activity(it, it + minutes * 60_000L, rpe, "Corsa") }

    @Test
    fun `anche la corsa di un'altra app vale come allenamento`() {
        val today = start.plusDays(3)
        val d = data("xx..")
        val ran = d.copy(activities = listOf(activity(today.minusDays(1), 60), activity(today, 60)))
        val v = Vitality.of(ran, today)
        assertTrue(v.doneToday && v.run == 4 && v.value > Vitality.of(d, today).value)
        assertEquals("un'ora di corsa è una giornata dura", Load.DURA, ran.work(today).load)
        assertNull("il promemoria tace", Reminders.message(ran, today, NudgeKind.PROMEMORIA)); assertNull(Reminders.message(ran, today, NudgeKind.SECONDO))
        for (short in listOf(activity(today, 15), activity(today, 25, rpe = 9))) assertFalse("troppo poco per chiudere la giornata", Vitality.of(d.copy(activities = listOf(short)), today).doneToday)
        assertEquals(Load.LEGGERA, d.copy(activities = listOf(activity(today, 45, rpe = 9))).work(today).load)
        assertEquals("la stessa corsa raccontata da due app", ran.work(today).points, ran.copy(activities = ran.activities + activity(today, 58)).work(today).points, 0.001)
        // La sessione di Fulcro vista anche dall'orologio non si conta due volte.
        val own = data("x"); val seen = own.sessions.single().let { Activity(it.startedAt, it.endedAt, 12, "Allenamento") }
        assertEquals(own.work(start).points, own.copy(activities = listOf(seen)).work(start).points, 0.001)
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
        assertTrue(v.gain in 5..15)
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
    fun `il secondo avviso tace quando non c'è niente da perdere`() {
        val today = start.plusDays(3)
        val d = data("xxx")
        assertTrue(Reminders.message(d, today, NudgeKind.SECONDO) != null)
        val tired = d.copy(feelings = mapOf(today to 1))
        assertNull(Reminders.message(tired, today, NudgeKind.SECONDO))
        assertEquals("la salute è ferma: saltare non toglie niente", 0, Vitality.of(tired, today).loss)
        assertEquals(2, Vitality.of(d, today).loss)
    }

    @Test
    fun `l'ora scelta a mano vale sempre, quella imparata mai di notte`() {
        for (h in 0..23) for (m in listOf(0, 30)) {
            val at = LocalTime.of(h, m)
            val chosen = AppData(reminders = ReminderSettings(minute = h * 60 + m))
            assertEquals(at, Reminders.time(chosen, zone))
            assertEquals(start.atTime(at), generateSequence(Reminders.next(chosen, start.minusDays(1).atTime(23, 59), zone)) { Reminders.next(chosen, it.first, zone) }.first { it.second == NudgeKind.PROMEMORIA }.first)
            assertFalse("$at scelta da te", Reminders.muted(chosen, NudgeKind.PROMEMORIA, at))
            assertFalse("$at, fra un'ora", Reminders.muted(AppData(), NudgeKind.PROMEMORIA, at, later = true))
            assertEquals("$at imparata", h < 6 || (h == 6 && m < 30) || h == 23, Reminders.muted(AppData(), NudgeKind.PROMEMORIA, at) && at != LocalTime.of(22, 30))
        }
        assertTrue("il secondo avviso non l'hai scelto tu", Reminders.muted(AppData(reminders = ReminderSettings(minute = 180)), NudgeKind.SECONDO, LocalTime.of(5, 30)))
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
        assertTrue("da 0: con oggi arriva a ${Vitality.of(AppData(), start).gain}" in Reminders.message(AppData(), start, NudgeKind.PROMEMORIA)!!.text)
        // Il secondo avviso propone dieci minuti: promette quello che valgono dieci minuti.
        val short = Reminders.message(data("x"), start.plusDays(1), NudgeKind.SECONDO)!!
        val two = Vitality.of(data("x"), start.plusDays(1))
        val ten = Vitality.of(data("x").copy(minutes = 10), start.plusDays(1)).gain
        assertTrue(short.text, ten < two.gain && "da ${two.value} a ${two.value + ten}." in short.text)
        val week = Reminders.message(data("x.x.x..x"), start.plusDays(7), NudgeKind.RIEPILOGO)!!
        assertEquals("La tua settimana: 3 sessioni, 1 h e 15 min", week.title)
        assertNull(Reminders.message(AppData(), start, NudgeKind.RIEPILOGO))
    }
}
