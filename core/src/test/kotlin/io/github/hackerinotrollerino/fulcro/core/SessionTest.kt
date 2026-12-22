package io.github.hackerinotrollerino.fulcro.core

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionTest {
    private val today = LocalDate.of(2026, 1, 10)
    private val policy = Policy(Effort.MODERATO, 13, 130, true, false, emptyList())
    private fun item(id: String, block: Block, sets: Int = 2, target: Int = 10, rest: Int = 60) =
        PlannedExercise(Catalog.get(id), block, sets, target, rest, "")
    private fun runner(p: Policy = policy) = SessionRunner(
        Plan.Session(listOf(item("squat", Block.PRINCIPALE), item("marcia", Block.PRINCIPALE, 1, 60), item("apertura_petto", Block.DEFATICAMENTO, 1, 20)), p), today, 0,
    )

    @Test fun `svolgimento completo fino alla fine`() {
        val r = runner()
        var now = 0L
        repeat(2) { r.start(now); now += 40_000; r.finishSet(now); now += 60_000; r.tick(now) }
        assertEquals("marcia", r.item.exercise.id)
        r.start(now); now += 61_000; r.tick(now)
        assertEquals(Phase.RECUPERO, r.state.phase)
        r.skipRest(now); r.start(now)
        now += 19_000; assertFalse(r.secondSide(now))
        now += 2_000; assertTrue(r.secondSide(now))
        now += 20_000; r.tick(now)
        assertEquals(Phase.FINE, r.state.phase)
        assertEquals(listOf("squat", "squat", "marcia", "apertura_petto"), r.records.map { it.exerciseId })
        assertTrue(r.records.all { it.done == it.target })
    }

    @Test fun `un solo valore alto non ferma, tre secondi si`() {
        val r = runner(); r.start(0)
        r.heart(1_000, 140); r.heart(2_000, 120)
        assertEquals(Phase.SERIE, r.state.phase)
        r.heart(3_000, 135); r.heart(5_000, 136)
        assertEquals(Phase.SERIE, r.state.phase)
        r.heart(6_000, 137)
        assertEquals(Phase.FERMO, r.state.phase)
        assertTrue(r.records.single().overLimit)
    }

    @Test fun `si riparte solo a battito sceso e dopo un minuto`() {
        val r = runner(); r.start(0)
        r.heart(0, 140); r.heart(3_000, 140)
        r.heart(30_000, 100); assertFalse(r.canResume(30_000))
        r.heart(70_000, 120); assertFalse(r.canResume(70_000))
        r.heart(80_000, 115); assertTrue(r.canResume(80_000))
        r.resume(80_000)
        assertEquals(Phase.PRONTO, r.state.phase)
    }

    @Test fun `senza orologio dopo una fermata serve una pausa lunga`() {
        val r = runner(); r.start(0)
        r.heart(0, 140); r.heart(3_000, 140)
        assertFalse(r.canResume(100_000)); assertTrue(r.canResume(190_000))
    }

    @Test fun `due fermate portano al defaticamento`() {
        val r = runner()
        r.start(0); r.heart(0, 140); r.heart(3_000, 140); r.heart(70_000, 100); r.resume(70_000)
        assertEquals("squat", r.item.exercise.id)
        r.start(80_000); r.heart(81_000, 140); r.heart(84_000, 140); r.heart(150_000, 100); r.resume(150_000)
        assertEquals(Block.DEFATICAMENTO, r.item.block)
    }

    @Test fun `il battito ferma anche durante il recupero`() {
        val r = runner(); r.start(0); r.finishSet(30_000)
        r.heart(31_000, 140); r.heart(34_000, 140)
        assertEquals(Phase.FERMO, r.state.phase)
        assertEquals(1, r.records.size)
    }

    @Test fun `senza limite del medico il battito si registra ma non ferma`() {
        val r = runner(policy.copy(maxHeartRate = null)); r.start(0)
        r.heart(0, 180); r.heart(9_000, 180)
        assertEquals(Phase.SERIE, r.state.phase)
        r.finishSet(10_000); assertEquals(180, r.records.single().hrPeak)
    }

    @Test fun `sforzo oltre il tetto riduce le ripetizioni e allunga il recupero`() {
        val r = runner(); r.start(0); r.finishSet(40_000)
        r.rate(15)
        assertEquals(8, r.state.target); assertEquals(90_000L, r.state.restMs)
        r.rate(17)
        assertEquals("ripetere il voto non riduce due volte", 8, r.state.target)
        r.correct(7); assertEquals(7, r.records.single().done); assertEquals(17, r.records.single().rpe)
    }

    @Test fun `il recupero del battito si misura solo a un minuto di riposo`() {
        val r = runner(); r.start(0); r.heart(39_000, 120); r.finishSet(40_000)
        r.heart(70_000, 110); assertNull(r.records.single().recovery60)
        r.heart(101_000, 95); assertEquals(25, r.records.single().recovery60)
    }

    @Test fun `una serie a tempo interrotta conta solo i secondi fatti`() {
        val r = runner(); r.skipExercise(0); r.start(0); r.stopSet(30_000)
        assertEquals(30, r.records.single().done); assertEquals(60, r.records.single().target)
    }

    @Test fun `i dati salvati si rileggono identici`() {
        val r = runner(); r.start(0); r.heart(1_000, 100); r.finishSet(2_000)
        val d = AppData(
            limits = MedicalLimits(true, 130, 13, reviewBy = today), test = mapOf(Area.POSTURA to 15), testDate = today, feelings = mapOf(today to 3),
            history = r.records, sessions = listOf(r.summary(5_000, true)), symptoms = listOf(SymptomRecord(today, Symptom.AFFANNO)),
            health = listOf(DayHealth(today, 400, 60, 45.5)),
        )
        assertEquals(d, AppData.fromJson(d.toJson()))
        assertEquals(AppData(), AppData.fromJson("{\"version\":1,\"campo_futuro\":5}"))
    }

    @Test fun `chi inizia non fa mai tre serie`() {
        val d = AppData(limits = MedicalLimits(true, 130, 13, strengthAllowed = true), minutes = 45)
        assertTrue((d.plan(today) as Plan.Session).items.all { it.sets <= 2 })
        assertTrue((d.copy(minutes = 25).plan(today) as Plan.Session).items.count { it.block == Block.PRINCIPALE } <= 5)
        val done = (1L..6L).map { SetRecord("ponte", today.minusDays(it * 2), 8, 8, 11) }
        assertTrue((d.copy(history = done).plan(today) as Plan.Session).items.any { it.sets == 3 })
    }

    @Test fun `allarme al polso resta finche il cuore non scende`() {
        val a = WristAlarm(130)
        assertFalse(a.sample(0, 140)); assertFalse(a.sample(2_000, 141)); assertTrue(a.sample(3_000, 141))
        assertTrue("sotto il limite, ma e' passato troppo poco", a.sample(10_000, 100))
        assertTrue("un minuto passato, ma il battito e' ancora alto", a.sample(70_000, 120))
        assertFalse(a.sample(71_000, 115))
        repeat(4) { a.sample(80_000L + it * 1_000, 150) }
        assertTrue(a.active); a.release(); assertFalse(a.active)
        val free = WristAlarm(null); repeat(9) { assertFalse(free.sample(it * 1_000L, 190)) }
    }

    @Test fun `messaggi con orologio`() {
        val v = WatchView(Phase.SERIE, "Squat", "Serie 1 di 2", "Fatto", 1_000, 130)
        assertEquals(v, Wire.decode(Wire.encode(v))); assertNull(Wire.decode("boh".encodeToByteArray()))
        assertEquals(88, Wire.decodeBpm(Wire.encode(88))); assertNull(Wire.decodeBpm(Wire.encode(0)))
        assertEquals(Command.SINTOMO, Wire.decodeCommand(Wire.encode(Command.SINTOMO)))
    }

    @Test fun `test iniziale copre esercizi esistenti e leggeri`() {
        SelfTest.steps.forEach { assertEquals(Effort.LEGGERO, Catalog.get(it.exerciseId).effort) }
        assertEquals(SelfTest.steps.size, SelfTest.steps.map { it.area }.distinct().size)
    }

    @Test fun `release letta e file rovinato rifiutato`() {
        val r = Release.parse("""{"code":2,"name":"0.2.0","phone":{"file":"a.apk","sha256":"aa"},"extra":1}""")
        assertEquals(2, r?.code); assertNull(r?.watch); assertNull(Release.parse("<html>404</html>"))
    }
}
