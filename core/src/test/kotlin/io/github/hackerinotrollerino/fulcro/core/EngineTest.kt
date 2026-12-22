package io.github.hackerinotrollerino.fulcro.core

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineTest {
    private val today = LocalDate.of(2027, 1, 20)
    private val ready = Readiness(ReadinessLevel.PIENO)
    private val strong = Area.entries.associateWith { 90 }

    private fun session(
        minutes: Int = 30, drive: Drive = Drive.NORMALE, readiness: Readiness = ready, history: List<SetRecord> = emptyList(), test: Map<Area, Int> = emptyMap(),
    ) = Planner.plan(today, minutes, Limits(drive), readiness, history, test = test) as Plan.Session

    private fun done(id: String, daysAgo: Long, rpe: Int = 11, target: Int = Catalog.get(id).dose.max, done: Int = target, over: Boolean = false) =
        SetRecord(id, today.minusDays(daysAgo), target, done, rpe, overLimit = over)

    private val masteredAll = Catalog.all.flatMap { listOf(done(it.id, 9), done(it.id, 8)) }

    @Test fun `catalogo coerente`() {
        assertEquals(Catalog.all.size, Catalog.all.map { it.id }.toSet().size)
        for (e in Catalog.all) {
            assertTrue(e.id, e.steps.size >= 3 && e.mistakes.isNotEmpty() && e.dose.min < e.dose.max)
            e.easier?.let { assertTrue(e.id, Catalog.get(it).area == e.area && Catalog.get(it).effort <= e.effort) }
            assertTrue("${e.id}: catena senza fine", generateSequence(e.easier) { Catalog.get(it).easier }.take(20).count() < 10)
        }
        for (area in Area.entries) assertTrue(area.name, Catalog.all.any { it.area == area && it.easier == null })
        for (id in listOf("piegamenti", "plank", "crunch", "squat", "affondo_indietro", "dip_sedia", "jumping_jack", "burpee")) assertTrue(id, Catalog.find(id) != null)
    }

    @Test fun `appena installata propone un allenamento completo`() {
        val areas = session(30).items.filter { it.block == Block.PRINCIPALE }.map { it.exercise.area }.toSet()
        assertTrue("$areas", areas.containsAll(setOf(Area.SPINTA, Area.CORE, Area.GAMBE, Area.TRAZIONE, Area.FIATO)))
        assertTrue(session(30).policy.notes.isEmpty())
    }

    @Test fun `chi e forte parte dalle varianti vere`() {
        val ids = session(45, test = strong).items.map { it.exercise.id }
        assertTrue("$ids", "piegamenti" in ids || "piegamenti_stretti" in ids)
        assertTrue("$ids", "squat" !in ids && "alzata_sedia" !in ids && "piegamenti_muro" !in ids)
        val weak = session(45, test = Area.entries.associateWith { 15 }).items.map { it.exercise.id }
        assertTrue("$weak", "piegamenti_muro" in weak && "piegamenti" !in weak)
    }

    @Test fun `salti e burpee solo con intenso`() {
        for (d in Drive.entries) for (m in listOf(25, 45, 60)) {
            val s = session(m, d, test = strong, history = masteredAll)
            assertTrue(s.items.all { it.exercise.effort <= d.effort })
            assertTrue(s.policy.maxRpe <= 16)
        }
        assertTrue(session(60, Drive.INTENSO, test = strong).items.any { it.exercise.effort == Effort.INTENSO })
    }

    @Test fun `se il corpo e stanco la sessione si alleggerisce`() {
        assertTrue(session(30, readiness = Readiness(ReadinessLevel.RIDOTTO), test = strong).items.all { it.exercise.effort <= Effort.MODERATO })
        assertTrue(session(30, readiness = Readiness(ReadinessLevel.RECUPERO), test = strong).items.all { it.exercise.effort == Effort.LEGGERO })
        val d = AppData(symptoms = listOf(SymptomRecord(today.minusDays(1), Symptom.SFINIMENTO)))
        assertTrue((d.plan(today) as Plan.Session).items.all { it.exercise.effort == Effort.LEGGERO })
    }

    @Test fun `gli esercizi ruotano da un giorno all'altro`() {
        val first = session(30, test = strong).items.first { it.exercise.area == Area.SPINTA }.exercise.id
        val next = session(30, test = strong, history = listOf(done(first, 3))).items.first { it.exercise.area == Area.SPINTA }.exercise.id
        assertTrue("$first poi $next", first != next)
    }

    @Test fun `se una variante e troppo dura si torna a quella prima`() {
        val failed = listOf(done("piegamenti", 3, 17, 5, 2), done("piegamenti_stretti", 3, 17, 5, 1))
        val ids = session(45, test = strong, history = failed).items.map { it.exercise.id }
        assertTrue("$ids", "piegamenti" !in ids && "piegamenti_stretti" !in ids)
    }

    @Test fun `un sintomo da chiarire blocca la sessione`() {
        val s = SymptomRecord(today.minusDays(3), Symptom.CAPOGIRO)
        assertTrue(Planner.plan(today, 30, Limits(), ready, emptyList(), listOf(s)) is Plan.Blocked)
        assertTrue(Planner.plan(today, 30, Limits(), ready, emptyList(), listOf(s.copy(cleared = true))) is Plan.Session)
    }

    @Test fun `ogni sessione ha riscaldamento postura e defaticamento e sta nel tempo`() {
        for (m in 10..60 step 5) for (h in listOf(emptyList(), masteredAll)) {
            val s = session(m, history = h)
            assertEquals(Block.RISCALDAMENTO, s.items.first().block)
            assertEquals(Block.DEFATICAMENTO, s.items.last().block)
            assertTrue("$m min", s.items.any { it.block == Block.POSTURA })
            assertTrue("$m min: ${s.seconds}s", s.seconds <= m * 60)
            assertEquals("$m min: doppioni", s.items.size, s.items.map { it.exercise.id }.toSet().size)
        }
    }

    @Test fun `mai tre giorni di forza di fila ne piu di tre a settimana`() {
        assertTrue(Planner.strengthRestDue(listOf(done("squat", 1), done("squat", 2)), today))
        assertTrue(Planner.strengthRestDue(listOf(done("squat", 1), done("squat", 3), done("squat", 5)), today))
        assertFalse(Planner.strengthRestDue(listOf(done("squat", 1), done("squat", 4)), today))
        assertFalse(Planner.strengthRestDue(listOf(done("ponte", 1), done("ponte", 2)), today))
    }

    @Test fun `la variante dura si sblocca padroneggiando quella prima`() {
        val e = Catalog.get("affondo_indietro")
        assertFalse(Planner.unlocked(e, emptyList(), emptyMap())); assertTrue(Planner.unlocked(e, emptyList(), strong))
        assertTrue(Planner.unlocked(e, listOf(done("squat", 5), done("squat", 2)), emptyMap()))
        assertFalse(Planner.mastered("squat", listOf(done("squat", 5), done("squat", 2, over = true))))
        assertFalse(Planner.mastered("squat", listOf(done("squat", 5), done("squat", 2, rpe = 15))))
        assertFalse(Planner.mastered("squat", listOf(done("squat", 2))))
    }

    @Test fun `le ripetizioni seguono la fatica`() {
        val e = Catalog.get("ponte"); val p = Safety.policy(Limits(), ready)
        fun next(rpe: Int, over: Boolean = false) = Planner.nextTarget(e, listOf(done("ponte", 2, rpe, 14, over = over)), p)
        assertEquals(10, Planner.nextTarget(e, emptyList(), p))
        assertEquals(listOf(17, 16, 15, 14, 12), listOf(9, 11, 13, 15, 17).map { next(it) })
        assertEquals(12, next(11, over = true))
        assertEquals(20, Planner.nextTarget(e, listOf(done("ponte", 2, 11, 20)), p))
    }

    @Test fun `battito rispetto al limite`() {
        assertEquals(HeartStatus.SCONOSCIUTO, Safety.heartStatus(120, null))
        assertEquals(HeartStatus.SCONOSCIUTO, Safety.heartStatus(0, 140))
        assertEquals(HeartStatus.OK, Safety.heartStatus(131, 140))
        assertEquals(HeartStatus.VICINO, Safety.heartStatus(132, 140))
        assertEquals(HeartStatus.VICINO, Safety.heartStatus(140, 140))
        assertEquals(HeartStatus.OLTRE, Safety.heartStatus(141, 140))
    }

    @Test fun `recupero confrontato con i valori personali`() {
        val past = (1L..10L).map { DayHealth(today.minusDays(it), 450, 60, 50.0) }
        fun level(d: DayHealth, feeling: Int? = null) = Readiness.of(past + d, today, feeling).level
        assertEquals(ReadinessLevel.PIENO, level(DayHealth(today, 450, 61, 49.0)))
        assertEquals(ReadinessLevel.RIDOTTO, level(DayHealth(today, 450, 66, 49.0)))
        assertEquals(ReadinessLevel.RECUPERO, level(DayHealth(today, 280, 71, 30.0)))
        assertEquals(ReadinessLevel.RECUPERO, level(DayHealth(today, 450, 60, 50.0), feeling = 1))
        assertEquals(ReadinessLevel.PIENO, Readiness.of(past.take(3) + DayHealth(today, restingHr = 90), today).level)
    }

    @Test fun `trova punti deboli ed esercizi faticosi`() {
        assertEquals(Area.POSTURA, Analysis.needs(emptyList(), today).first().area)
        val weakLegs = Analysis.needs(emptyList(), today, test = mapOf(Area.GAMBE to 0, Area.POSTURA to 90))
        assertEquals(Area.GAMBE, weakLegs.first().area)
        val stats = Analysis.exerciseStats(listOf(done("ponte", 1, 9), done("marcia", 1, 15)), 60)
        assertEquals("marcia", stats.first().exercise.id)
        assertEquals(Trend.POCHI_DATI, stats.first().trend)
        assertNull(Analysis.fatigue(emptyList(), 60))
    }

    @Test fun `andamento nel tempo`() {
        fun series(vararg rpe: Int) = rpe.mapIndexed { i, r -> done("ponte", (rpe.size - i).toLong(), r) }
        assertEquals(Trend.MIGLIORA, Analysis.trend(series(15, 15, 11, 10), null))
        assertEquals(Trend.PEGGIORA, Analysis.trend(series(10, 10, 14, 15), null))
        assertEquals(Trend.STABILE, Analysis.trend(series(12, 12, 12, 12), null))
    }
}
