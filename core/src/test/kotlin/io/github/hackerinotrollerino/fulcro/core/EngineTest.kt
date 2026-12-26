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
        assertTrue("$ids", Catalog.all.none { it.stepping && it.id in ids && it.id != "marcia" })
        val weak = session(45, test = Area.entries.associateWith { 15 }).items.map { it.exercise.id }
        assertTrue("$weak", "piegamenti_muro" in weak && "piegamenti" !in weak)
    }

    @Test fun `gli esercizi classici tornano a ogni livello`() {
        for (level in listOf(50, 90)) for (drive in listOf(Drive.NORMALE, Drive.INTENSO)) {
            var d = AppData(limits = Limits(drive), test = Area.entries.associateWith { level })
            val seen = mutableMapOf<String, Int>()
            for (i in 0L until 60L) {
                val day = today.plusDays(i * 2)
                val plan = d.plan(day) as Plan.Session
                plan.items.forEach { seen.merge(it.exercise.id, 1, Int::plus) }
                // Nei giorni in cui i muscoli recuperano le varianti leggere vanno bene per tutti.
                if (level == 90 && plan.policy.strength) assertTrue("$drive: ${plan.items.map { it.exercise.id }}", plan.items.none { it.exercise.stepping && it.exercise.id != "marcia" })
                d = d.copy(history = d.history + plan.items.flatMap { p -> List(p.sets) { SetRecord(p.exercise.id, day, p.target, p.target, 13) } })
            }
            for (id in listOf("piegamenti", "plank", "crunch", "squat", "jumping_jack")) assertTrue("$level $drive $id: $seen", (seen[id] ?: 0) >= 4)
            assertTrue("il respiro torna ogni tanto: $seen", (seen["respirazione"] ?: 0) >= 10)
        }
    }

    @Test fun `propone solo cose che si possono fare con quello che c'è in casa`() {
        val sets = Gear.entries.map { setOf(it) } + listOf(emptySet(), setOf(Gear.SEDIA, Gear.TAVOLO), setOf(Gear.TAPPETINO, Gear.SEDIA))
        for (gear in sets) for (minutes in listOf(10, 25, 45)) for (feeling in listOf(null, 1)) {
            val s = AppData(gear = gear, minutes = minutes, feelings = feeling?.let { mapOf(today to it) } ?: emptyMap()).plan(today) as Plan.Session
            assertTrue("$gear: ${s.items.map { it.exercise.id }}", s.items.all { gear.containsAll(it.exercise.gear) })
            assertEquals(Block.RISCALDAMENTO, s.items.first().block); assertEquals("$gear", Block.DEFATICAMENTO, s.items.last().block)
            assertEquals(s.items.size, s.items.distinctBy { it.exercise.id }.size)
        }
    }

    @Test fun `anche le prime sessioni riempiono il tempo chiesto`() {
        for (m in listOf(15, 25, 35)) assertTrue("$m: ${session(m).seconds / 60.0}", session(m).seconds >= m * 60 - 150)
    }

    @Test fun `un voto dimenticato non blocca i progressi`() {
        val e = Catalog.get("squat"); val p = Safety.policy(Limits(), ready)
        fun next(vararg rpe: Int?) = Planner.nextTarget(e, rpe.map { SetRecord("squat", today.minusDays(2), 12, 12, it) }, p)
        assertEquals(15, next(9, 9, 9)); assertEquals(15, next(9, null, 9)); assertEquals(15, next(9, null))
        assertEquals("un voto su tre non basta", 12, next(9, null, null)); assertEquals(12, next(null, null))
        assertEquals("conta sempre il più duro", 13, next(9, 13, null))
        fun day(ago: Long, vararg rpe: Int?) = rpe.map { SetRecord("squat", today.minusDays(ago), 20, 20, it) }
        assertTrue(Planner.mastered("squat", day(5, 11, 11, null) + day(2, 11, null))); assertFalse(Planner.mastered("squat", day(5, 11, null, null) + day(2, 11, 11)))
    }

    @Test fun `un esercizio si può cambiare con uno della stessa area`() {
        val d = AppData(minutes = 30, test = strong)
        val plan = d.plan(today) as Plan.Session
        for (item in plan.items) {
            val others = d.alternatives(plan, item, today)
            assertTrue(item.exercise.id, others.size in 1..3 && others.none { o -> plan.items.any { it.exercise.id == o.id } })
            if (item.block == Block.PRINCIPALE || item.block == Block.POSTURA) assertTrue(others.all { it.area == item.exercise.area || it.primary.any { m -> m in item.exercise.primary } })
            val new = d.swap(today, item, others.first()).plan(today) as Plan.Session
            assertEquals(plan.items.map { if (it === item) others.first().id else it.exercise.id }, new.items.map { it.exercise.id })
            assertTrue(new.seconds <= plan.seconds + 90)
            val put = new.items.single { it.exercise.id == others.first().id }
            assertEquals(item.exercise.id, put.instead)
            assertEquals("tornare indietro è la prima scelta", item.exercise.id, d.swap(today, item, others.first()).alternatives(new, put, today).first().id)
            assertEquals(d, d.swap(today, item, others.first()).swap(today, put, item.exercise).copy(swaps = null))
        }
        val item = plan.items.first { it.block == Block.PRINCIPALE }
        val moved = d.swap(today, item, d.alternatives(plan, item, today).first())
        assertEquals("vale solo per oggi", (d.plan(today.plusDays(1)) as Plan.Session).items, (moved.plan(today.plusDays(1)) as Plan.Session).items)
    }

    @Test fun `quello che non vuoi non torna più`() {
        val d = AppData(minutes = 45, avoided = setOf("squat", "marcia", "apertura_petto", "gatto_mucca"))
        for (i in 0L..20L) assertTrue((d.plan(today.plusDays(i)) as Plan.Session).items.none { it.exercise.id in d.avoided })
        val none = AppData(avoided = Catalog.all.map { it.id }.toSet()).plan(today) as Plan.Session
        assertTrue("una sessione vuota non si può avviare", none.items.isNotEmpty())
    }

    @Test fun `un esercizio da solo, mai oltre lo sforzo di oggi`() {
        val d = AppData()
        val s = d.single(Catalog.get("squat"), today) as Plan.Session
        assertEquals(listOf("marcia", "squat"), s.items.map { it.exercise.id }); assertEquals(Block.PRINCIPALE, s.items.last().block)
        assertEquals(listOf("ponte"), (d.single(Catalog.get("ponte"), today) as Plan.Session).items.map { it.exercise.id })
        assertNull("i salti solo con Intenso", d.single(Catalog.get("burpee"), today))
        assertNull("non nei giorni di recupero", d.copy(feelings = mapOf(today to 1)).single(Catalog.get("squat"), today))
        assertTrue(d.copy(symptoms = listOf(SymptomRecord(today, Symptom.CAPOGIRO))).single(Catalog.get("ponte"), today) is Plan.Blocked)
    }

    @Test fun `media di sette giorni`() {
        val days = (0L..9L).map { today.plusDays(it) to it.toDouble() }
        val soft = Analysis.rolling(days)
        assertEquals(10, soft.size); assertEquals(0.0, soft.first().second, 0.001); assertEquals(6.0, soft.last().second, 0.001)
        assertEquals("i giorni senza misura non contano", 5.0, Analysis.rolling(listOf(today to 9.0, today.plusDays(8) to 5.0)).last().second, 0.001)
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

    @Test fun `chi sblocca una variante e non ci riesce torna a quella prima`() {
        val e = Catalog.get("piegamenti"); val easier = e.easier!!
        fun fail(ago: Long) = done(e.id, ago, 17, e.dose.min, 2)
        val opened = listOf(done(easier, 20), done(easier, 18))
        assertTrue(Planner.unlocked(e, opened, emptyMap())); assertFalse("troppo dura: averla sbloccata un mese fa non basta", Planner.unlocked(e, opened + fail(10), emptyMap()))
        assertFalse("una volta sola non basta", Planner.unlocked(e, opened + fail(10) + done(easier, 7), strong))
        assertTrue("due volte bene, e si riprova", Planner.unlocked(e, opened + fail(10) + done(easier, 7) + done(easier, 5), emptyMap()))
        // Quindici flessioni sulle ginocchia ma solo due a terra: per otto mesi non deve restare bloccato su quelle a terra.
        var d = AppData(gear = Gear.entries.toSet()); var tries = 0; val after = mutableListOf<String>()
        for (i in 0L until 240L) {
            val day = today.plusDays(i)
            val plan = d.plan(day) as Plan.Session
            d = d.copy(history = d.history + plan.items.flatMap { p ->
                val floor = p.exercise.id == e.id || generateSequence(p.exercise.easier) { Catalog.get(it).easier }.any { it == e.id }
                if (floor) tries++
                if (tries > 0 && p.exercise.id == easier) after += p.exercise.id
                List(p.sets) { if (floor) SetRecord(p.exercise.id, day, p.target, 2, 17) else SetRecord(p.exercise.id, day, p.target, p.target, 11) }
            })
        }
        assertTrue("$tries tentativi a terra, ${after.size} volte sulle ginocchia dopo il primo", tries > 0 && after.size > tries)
    }

    @Test fun `appena installata non dà per scontati elastico e tavolo`() {
        for (i in 0L until 14L) for (m in listOf(10, 25, 45)) {
            val s = AppData(minutes = m).plan(today.plusDays(i)) as Plan.Session
            assertTrue("${s.items.map { it.exercise.id }}", s.items.none { Gear.ELASTICO in it.exercise.gear || Gear.TAVOLO in it.exercise.gear })
            assertTrue("$m: ${s.seconds / 60}", s.seconds >= m * 60 - 240)
        }
        assertEquals("chi aveva già detto cosa ha in casa non se ne accorge", Gear.entries.toSet(), AppData.fromJson(AppData(gear = Gear.entries.toSet()).toJson()).gear)
    }

    @Test fun `dopo una corsa la sessione lascia stare le gambe`() {
        fun run(ago: Long, minutes: Int = 60, legs: Boolean = true) = today.minusDays(ago).atTime(12, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
            .let { Activity(it, it + minutes * 60_000L, 15, "Corsa", legs = legs) }
        fun areas(d: AppData) = (d.plan(today) as Plan.Session).items.filter { it.block == Block.PRINCIPALE }.map { it.exercise.area }.toSet()
        val d = AppData(minutes = 30, test = strong)
        assertTrue(Area.GAMBE in areas(d) && Area.FIATO in areas(d))
        for (ago in 0L..1L) {
            val tired = d.copy(activities = listOf(run(ago)))
            assertTrue("${areas(tired)}", areas(tired).none { it == Area.GAMBE || it == Area.FIATO } && Area.SPINTA in areas(tired) && Area.MOBILITA in areas(tired))
            val plan = tired.plan(today) as Plan.Session
            assertTrue(plan.policy.notes.any { "Corsa" in it }); assertTrue("riempie comunque il tempo: ${plan.seconds / 60}", plan.seconds >= 24 * 60)
        }
        for (other in listOf(run(2), run(1, minutes = 15), run(1, legs = false))) assertEquals(areas(d), areas(d.copy(activities = listOf(other))))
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
