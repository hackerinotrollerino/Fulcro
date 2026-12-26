package io.github.hackerinotrollerino.fulcro.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WaterTest {
    private val rome = ZoneId.of("Europe/Rome")
    private val day = LocalDate.of(2026, 12, 16)
    private fun at(hour: Int, minute: Int = 0, date: LocalDate = day) = date.atTime(hour, minute).atZone(rome).toInstant().toEpochMilli()
    private fun time(at: Long?): LocalDateTime? = at?.let { java.time.Instant.ofEpochMilli(it).atZone(rome).toLocalDateTime() }
    private val man = AppData(water = WaterSettings(sex = Sex.UOMO, kilos = 70))
    private fun plan(d: AppData, today: LocalDate = day) = Water.plan(d, today, rome)

    /** Una sessione di [minutes] minuti con dentro serie da un minuto, tutte dello stesso esercizio. */
    private fun AppData.trained(id: String, minutes: Int, from: Long = at(18), rpe: Int? = null, date: LocalDate = day): AppData {
        val e = Catalog.get(id)
        val target = (1..200).first { e.dose.seconds(it) >= 60 }
        return copy(sessions = sessions + SessionRecord(date, from, from + minutes * 60_000L, true, worked = minutes * 30),
            history = history + List((minutes / 2).coerceAtLeast(1)) { SetRecord(id, date, target, target, rpe = rpe, session = from) })
    }
    private val soft = Catalog.all.first { it.effort == Effort.LEGGERO }.id
    private val hard = Catalog.all.first { it.effort == Effort.INTENSO }.id

    private fun WaterPlan.next(now: Long, ring: Long, later: Long, zone: ZoneId) = next(now, Ring(ring, later), zone)
    private fun WaterPlan.wake(now: Long, ring: Long, later: Long, zone: ZoneId) = wake(now, Ring(ring, later), zone)
    private fun WaterPlan.due(now: Long, ring: Long, later: Long, zone: ZoneId) = due(now, Ring(ring, later), zone)
    private fun WaterPlan.missed(now: Long, ring: Long, later: Long, zone: ZoneId) = missed(now, Ring(ring, later), zone)
    private fun WaterPlan.silent(now: Long, ring: Long, later: Long, zone: ZoneId) = silent(now, Ring(ring, later), zone)

    // ---- Quanto

    @Test fun `il punto di partenza segue sesso e peso`() {
        assertEquals(1800, Water.base(AppData()))
        assertEquals(2000, Water.base(man)); assertEquals(1600, Water.base(AppData(water = WaterSettings(sex = Sex.DONNA))))
        assertEquals(2300, Water.base(AppData(water = WaterSettings(sex = Sex.UOMO, kilos = 80))))
        assertEquals("mai sotto e mai sopra il ragionevole", 1400 to 3000, Water.base(AppData(water = WaterSettings(sex = Sex.DONNA, kilos = 35))) to Water.base(AppData(water = WaterSettings(kilos = 200))))
        assertEquals("vale il peso letto, se non ce n'è uno scritto a mano", 2300 to 2000, Water.base(AppData(water = WaterSettings(sex = Sex.UOMO), kilos = 80)) to Water.base(man.copy(kilos = 80)))
        assertEquals("l'obiettivo scelto a mano vince", 2500, Water.base(man.copy(water = man.water.copy(goal = 2500))))
    }

    @Test fun `allenarsi alza l'obiettivo, di più se è lungo e se è duro`() {
        val goals = listOf(man, man.trained(soft, 20), man.trained(hard, 20), man.trained(hard, 45)).map { Water.goal(it, day).total }
        assertEquals("$goals", goals.sorted().distinct(), goals)
        assertTrue("20 minuti leggeri valgono meno di mezzo bicchiere e 45 duri più di due: $goals", goals[1] - 2000 in 50..150 && goals[3] - 2000 in 500..900)
        assertTrue("conta la fatica dichiarata", Water.sweat(man.trained(soft, 30, rpe = 15), day).single().ml > Water.sweat(man.trained(soft, 30), day).single().ml)
        assertTrue("chi pesa di più suda di più", Water.sweat(man.copy(water = man.water.copy(kilos = 90)).trained(hard, 30), day).single().ml > Water.sweat(man.trained(hard, 30), day).single().ml)
        assertEquals("il giorno dopo torna quello di sempre", 2000, Water.goal(man.trained(hard, 45), day.plusDays(1)).total)
    }

    @Test fun `la sudorazione sta nei valori misurati`() {
        // ACSM 2007: fra 0,4 e 0,8 litri all'ora da reintegrare per esercizio da moderato a intenso, a 70 chili circa.
        assertEquals(480, Water.sweat(60, 12.0, 70), 20); assertEquals(780, Water.sweat(60, 17.0, 70), 20); assertEquals(240, Water.sweat(60, 6.0, 70), 20)
    }
    private fun assertEquals(expected: Int, real: Int, gap: Int) = assertTrue("$real, atteso $expected", real in expected - gap..expected + gap)

    @Test fun `caldo e colore si aggiungono e la somma ha un tetto`() {
        assertEquals(2500, Water.goal(man.copy(hot = setOf(day)), day).total)
        assertEquals(2500, Water.goal(man.copy(shades = mapOf(day to Shade.SCURA)), day).total)
        val all = man.copy(water = man.water.copy(goal = 4000), hot = setOf(day), shades = mapOf(day to Shade.SCURA)).trained(hard, 90)
        assertEquals(Water.MOST, Water.goal(all, day).total)
    }

    @Test fun `gli allenamenti delle altre app contano una volta sola`() {
        val run = Activity(at(7), at(7, 40), 14, "Corsa")
        val one = Water.sweat(man.copy(activities = listOf(run)), day, rome)
        assertEquals("Corsa" to 40, one.single().name to one.single().minutes)
        assertEquals("la stessa corsa da due app", 1, Water.sweat(man.copy(activities = listOf(run, run.copy(start = at(7, 2), name = "Corsa 2"))), day, rome).size)
        val session = man.trained(hard, 30).copy(activities = listOf(Activity(at(18), at(18, 32), 12, "Allenamento")))
        assertNull("la sessione di Fulcro vista anche dall'orologio", Water.sweat(session, day, rome).single().name)
        assertEquals("quello che avanza conta", listOf(null, "Camminata"), Water.sweat(man.trained(hard, 30).copy(activities = listOf(Activity(at(18, 20), at(19), 9, "Camminata"))), day, rome).map { it.name })
    }

    @Test fun `con le calorie dell'orologio il sudore si calcola da quelle`() {
        val d = man.trained(hard, 30)
        fun with(kcal: Int?) = Water.sweat(d.copy(sessions = d.sessions.map { it.copy(kcal = kcal) }), day, rome).single().ml
        assertEquals("tolte quelle che si bruciano stando fermi", 265, with(300))
        assertTrue(with(400) > with(300)); assertEquals("un numero impossibile non conta", with(null), with(5)); assertEquals(with(null), with(4000))
        assertTrue("stima e misura si somigliano", with(300) in with(null) * 6 / 10..with(null) * 14 / 10)
    }

    @Test fun `una giornata movimentata alza l'obiettivo, una normale no`() {
        fun goal(steps: Int?, kcal: Int?, d: AppData = man) = Water.goal(d.copy(moves = mapOf(day to Move(day, at(23, 59), steps, kcal))), day, zone = rome).total
        assertEquals(listOf(2000, 2000), listOf(goal(6000, null), goal(null, 2100)))
        assertTrue("${goal(20_000, null)}", goal(20_000, null) in 2550..2750); assertTrue("${goal(null, 2850)}", goal(null, 2850) in 2550..2750)
        val d = man.trained(hard, 45)
        assertEquals("l'allenamento non si conta due volte", Water.goal(d, day, zone = rome).total, goal(null, 2250 + Water.sweat(d, day, rome).single().ml, d))
        val noon = man.copy(moves = mapOf(day to Move(day, at(12), 5000, 1100)))
        assertEquals("a mezzogiorno si toglie mezza giornata a riposo", 2000, Water.goal(noon, day, zone = rome).total)
        assertTrue(goal(90_000, null) <= 2000 + 1500)
    }

    @Test fun `le letture di telefono e orologio si uniscono senza tornare indietro`() {
        val a = Move(day, at(12), 5000, 1200, woke = at(7, 10))
        val b = Move(day, at(13), 4800, 1300, woke = at(7, 30), sweatAt = at(12, 30))
        val both = Move(day, at(13), 5000, 1300, at(7, 10), at(12, 30))
        assertEquals(both, a.merge(b)); assertEquals(both, b.merge(a)); assertEquals(a, a.merge(a)); assertEquals(a, Wire.decodeMove(Wire.encode(a)))
        assertNull(Wire.decodeMove(Wire.encode(a.copy(steps = -4)))); assertEquals(120, Wire.decodeCalories("120".encodeToByteArray())); assertNull(Wire.decodeCalories("x".encodeToByteArray()))
    }

    // ---- Quando

    @Test fun `il primo avviso arriva quando ti svegli davvero`() {
        val lazy = Move(day, at(10, 20), woke = at(10, 20))
        assertEquals(10 * 60 + 20, Water.from(man.copy(moves = mapOf(day to lazy)), day, rome))
        assertEquals("sull'orologio vale subito, prima che lo sappia il telefono", day.atTime(10, 20), time(plan(man).seen(lazy, rome).next(at(10, 20), at(21, 0, day.minusDays(1)), 0, rome)))
        val fixed = man.copy(water = man.water.copy(from = 9 * 60))
        assertEquals("l'ora scelta a mano resta", 9 * 60 to 9 * 60, Water.from(fixed.copy(moves = mapOf(day to lazy)), day, rome) to plan(fixed).seen(lazy, rome).from)
        assertEquals("domani si torna all'ora solita", day.plusDays(1).atTime(8, 0), time(plan(man.copy(moves = mapOf(day to lazy))).next(at(23), at(21), 0, rome)))
        val tomorrow = Move(day.plusDays(1), at(6, 30, day.plusDays(1)), woke = at(6, 30, day.plusDays(1)))
        val fresh = plan(man.copy(moves = mapOf(day to lazy)).drink(at(12), 2000, rome).trained(hard, 45)).seen(tomorrow, rome)
        assertEquals("la mattina dopo l'orologio non aspetta il telefono", day.plusDays(1).atTime(6, 30) to 2000, time(fresh.next(at(6, 30, day.plusDays(1)), at(21), 0, rome)) to fresh.goal(day.plusDays(1)))
        val stale = plan(man.copy(moves = mapOf(day to lazy)).trained(hard, 45))
        assertEquals("senza notizie dal telefono si riparte da capo", Triple(8 * 60, 2000, null), stale.rolled(day.plusDays(1)).let { Triple(it.from, it.goal, it.sweatAt) }); assertEquals(stale, stale.rolled(day))
        assertEquals("quello di ieri non conta", plan(man), plan(man).seen(lazy.copy(date = day.minusDays(1)), rome))
    }

    @Test fun `un allenamento fatto con un'altra app si riconosce`() {
        val p = plan(man.drink(at(9), 250, rome)).seen(Move(day, at(12), sweatAt = at(12)), rome)
        assertEquals(day.atTime(12, 5), time(p.next(at(12, 1), at(11), 0, rome))); assertEquals(WaterMoment.ALLENAMENTO, p.call(at(12, 5), rome).moment)
        assertEquals("anche dal telefono", at(12), plan(man.copy(moves = mapOf(day to Move(day, at(12), sweatAt = at(12))))).sweatAt)
    }

    @Test fun `con segna da solo chi non risponde ha bevuto`() {
        val manual = plan(man)
        val auto = plan(man.copy(water = man.water.copy(auto = true)))
        val ring = at(10)
        assertTrue(manual.missed(ring + 1, ring, 0, rome)); assertNull(manual.silent(at(11), ring, 0, rome))
        assertNull("prima si aspetta", auto.silent(ring + 60_000, ring, 0, rome)); assertEquals(Drink(ring, 250, auto = true), auto.silent(at(10, 20), ring, 0, rome))
        assertNull("ha detto più tardi", auto.silent(at(10, 25), ring, ring + WaterPlan.LATER, rome)); assertNull("ieri", auto.silent(at(9), at(20, 0, day.minusDays(1)), 0, rome))
        assertEquals("il prossimo avviso non cambia quando la bevuta si segna", auto.next(at(10, 1), ring, 0, rome), auto.plus(listOf(Drink(ring, 250))).next(at(10, 21), ring, 0, rome))
        assertEquals("la sveglia suona anche per segnarla", at(10, 20) to auto.next(at(10, 1), ring, 0, rome), auto.wake(at(10, 1), ring, 0, rome) to manual.plus(listOf(Drink(ring, 250))).wake(at(10, 1), ring, 0, rome))
        assertFalse("ma non è un avviso", auto.due(at(10, 20), ring, 0, rome))
        // Una giornata intera senza toccare niente.
        var d = man.copy(water = man.water.copy(auto = true)); var last = 0L; var now = at(6); var rings = 0
        while (true) {
            now = plan(d).wake(now, last, 0, rome)!!
            if (Water.date(now, rome) != day) break
            plan(d).silent(now, last, 0, rome)?.let { d = d.drink(it.at, it.ml, rome) }
            if (plan(d).due(now, last, 0, rome)) { last = now; rings++ }
            now += 1000
        }
        assertEquals(2000 to 8, Water.drunk(d, day, rome) to rings)
    }

    @Test fun `gli orari si imparano dal sonno`() {
        assertEquals(8 * 60 to 21 * 60 + 30, Water.from(man, day) to Water.to(man, day))
        val night = man.copy(health = (1L..5L).map { DayHealth(day.minusDays(it), 450, woke = 7 * 60 + 2, bed = 10) })
        assertEquals(7 * 60 to 22 * 60 + 10, Water.from(night, day) to Water.to(night, day))
        val early = man.copy(health = (1L..5L).map { DayHealth(day.minusDays(it), 450, woke = 6 * 60, bed = -90) })
        assertEquals("a letto alle 22:30, l'ultimo alle 20:30", 20 * 60 + 30, Water.to(early, day))
        assertEquals("due notti non bastano", 8 * 60, Water.from(man.copy(health = night.health.take(2)), day))
        assertEquals("quelli scelti vincono", 9 * 60, Water.from(night.copy(water = night.water.copy(from = 9 * 60)), day))
        assertTrue("la fine non viene mai prima dell'inizio", Water.to(man.copy(water = man.water.copy(from = 22 * 60, to = 3 * 60)), day) > 22 * 60)
    }

    /** Una giornata simulata: a ogni avviso si beve oppure no. Torna gli avvisi dati. */
    private fun live(d: AppData, drinks: (Int) -> Boolean): Pair<List<LocalDateTime>, AppData> {
        var data = d
        var ring = Ring()
        var now = at(6)
        val rings = mutableListOf<LocalDateTime>()
        while (true) {
            val next = plan(data).next(now, ring, rome)!!
            if (Water.date(next, rome) != day) return rings to data
            assertTrue("gli avvisi vanno sempre avanti", next >= now)
            now = next
            ring = plan(data).rung(next, ring, true, rome)
            rings += time(next)!!
            if (drinks(rings.size)) data = data.drink(now + 60_000, data.water.glass, rome).also { now += 60_000 }
            assertTrue(rings.size < 40)
        }
    }

    @Test fun `chi beve a ogni avviso arriva all'obiettivo in tempo e distribuito sulla giornata`() {
        for (goal in listOf(1400, 1800, 2000, 2300, 3000)) {
            val (rings, d) = live(man.copy(water = man.water.copy(goal = goal))) { true }
            assertTrue("$goal: ${Water.drunk(d, day, rome)}", Water.drunk(d, day, rome) in goal..goal + 249)
            assertEquals("il primo quando ti svegli", day.atTime(8, 0), rings.first())
            assertTrue("$goal: $rings", rings.last().toLocalTime().let { it.hour * 60 + it.minute } in 18 * 60 + 30..21 * 60 + 30)
            val gaps = rings.zipWithNext { a, b -> java.time.Duration.between(a, b).toMinutes() }
            assertTrue("$goal: $gaps", gaps.all { it in 45..181 } && gaps.max() - gaps.min() <= 25)
        }
    }

    private fun gaps(rings: List<LocalDateTime>) = rings.zipWithNext { a, b -> java.time.Duration.between(a, b).toMinutes() }

    @Test fun `chi ignora gli avvisi non viene assillato`() {
        for (goal in listOf(1400, 1650, 2150, 3000)) {
            val (rings, _) = live(man.copy(water = man.water.copy(goal = goal))) { false }
            val (answered, _) = live(man.copy(water = man.water.copy(goal = goal))) { true }
            assertEquals("due come sempre, uno dopo tre ore almeno, e l'ultimo della sera: $rings", 4, rings.size)
            assertTrue("$rings", gaps(rings).drop(1).all { it >= 180 } && gaps(rings).first() >= 60)
            assertTrue("mai più di chi risponde", rings.size <= answered.size)
            assertTrue("l'ultimo è quello della sera, e mai dopo l'ultima ora", rings.last() in day.atTime(21, 0)..day.atTime(21, 30))
        }
        val (tired, _) = live(man) { it <= 3 }
        assertTrue("dopo due senza risposta si allarga: $tired", tired.size <= 7 && gaps(tired).takeLast(2).all { it >= 120 })
        val (back, _) = live(man) { it != 2 && it != 3 }
        assertTrue("chi ricomincia a rispondere ritrova il ritmo di sempre: $back", back.size >= 7)
    }

    @Test fun `dopo tre giorni senza segnare niente bastano due avvisi`() {
        val since = man.copy(water = man.water.copy(since = day))
        /** Gli avvisi di un giorno in cui non si tocca niente. */
        fun rings(d: AppData, date: LocalDate): List<LocalDateTime> {
            var ring = Ring(); var now = at(5, 0, date); val all = mutableListOf<LocalDateTime>()
            while (true) {
                now = Water.plan(d, date, rome).next(now, ring, rome)!!
                if (Water.date(now, rome) != date) return all
                ring = Water.plan(d, date, rome).rung(now, ring, true, rome); all += time(now)!!; now += 1000
            }
        }
        assertEquals(listOf(4, 4, 4) + List(25) { 2 }, (0L until 28L).map { rings(since, day.plusDays(it)).size })
        val late = day.plusDays(9)
        assertEquals("uno quando ti svegli e uno a metà giornata", listOf(8, 14), rings(since, late).map { it.hour })
        assertEquals("un bicchiere segnato e si ricomincia", 4, rings(since.drink(at(9, 0, late), 250, rome), late.plusDays(1)).size)
        val today = Water.plan(since, late, rome); assertTrue(today.rare)
        assertTrue("anche se il telefono non lo sa ancora", today.plus(listOf(Drink(at(15, 0, late), 250)), rome).next(at(15, 1, late), Ring(at(14, 45, late), row = 2), rome)!! < at(19, 0, late))
        assertTrue("senza sapere da quando gli avvisi sono accesi non si conta", !Water.plan(man, late, rome).rare)
        assertEquals("al terzo giorno si chiede", listOf(false, false, true, true), (0L..3L).map { Water.ask(since, day.plusDays(it), rome) })
        assertFalse("una volta sola", Water.ask(since.copy(hidden = setOf(Water.ASK)), late, rome)); assertFalse(Water.ask(since.copy(water = since.water.copy(auto = true)), late, rome))
        assertFalse("chi segna non c'entra", Water.ask(since.drink(at(9, 0, late), 250, rome), late.plusDays(1), rome))
    }

    @Test fun `un avviso mai comparso non vale come bevuto`() {
        val auto = plan(man.copy(water = man.water.copy(auto = true)))
        val hidden = Ring(at(10), seen = false)
        assertNull(auto.silent(at(10, 30), hidden, rome)); assertNotNull(auto.silent(at(10, 30), hidden.copy(seen = true), rome))
        assertEquals("e nei conti del prossimo il bicchiere manca ancora", plan(man).next(at(10, 1), hidden, rome), auto.next(at(10, 1), hidden, rome))
        assertEquals("la sveglia per segnarla non serve", auto.next(at(10, 1), hidden, rome), auto.wake(at(10, 1), hidden, rome))
        val there = Ring(at(10))
        assertEquals("quello comparso sull'altro lo segna l'altro", auto.next(at(10, 25), there, rome), auto.wake(at(10, 25), there, rome, here = false))
        assertEquals("già segnato lì vicino: niente da segnare, e la sveglia non gira a vuoto", null to true, auto.plus(listOf(Drink(at(9, 50), 250)), rome).let { it.silent(at(10, 25), there, rome) to (it.wake(at(10, 25), there, rome)!! > at(10, 30)) })
    }

    @Test fun `raggiunto l'obiettivo si tace fino a domani`() {
        val d = man.drink(at(10), 1000, rome).drink(at(14), 1000, rome)
        assertEquals(day.plusDays(1).atTime(8, 0), time(plan(d).next(at(15), 0, 0, rome)))
        assertNull(plan(man.copy(water = man.water.copy(on = false))).next(at(15), 0, 0, rome))
    }

    @Test fun `dopo la sessione l'avviso arriva subito, anche la sera tardi`() {
        val d = (0..3).fold(man) { d, i -> d.drink(at(9 + 2 * i), 250, rome) }.trained(hard, 30)
        val end = at(18, 30)
        assertEquals(day.atTime(18, 35), time(plan(d).next(end + 1000, at(17), 0, rome)))
        assertEquals(WaterMoment.ALLENAMENTO, plan(d).call(end + 300_000, rome).moment)
        assertTrue("una volta sola", plan(d).next(end + 300_001, end + 300_000, 0, rome)!! > end + 3_000_000)
        assertTrue("se hai già bevuto non serve", plan(d.drink(end + 60_000, 250, rome)).next(end + 120_000, at(17), 0, rome)!! > end + 40 * 60_000)
        assertEquals(day.atTime(22, 35), time(plan(man.trained(hard, 30, at(22))).next(at(22, 31), at(21, 30), 0, rome)))
    }

    @Test fun `più tardi vuol dire mezz'ora, e bere lo annulla`() {
        val p = plan(man)
        val ring = at(11)
        val later = ring + WaterPlan.LATER
        assertEquals(later, p.next(ring + 60_000, ring, later, rome))
        assertTrue("suona anche se arriva con un po' di ritardo", p.due(later + 5_000, ring, later, rome))
        assertTrue("dopo aver suonato riparte il ritmo normale", p.next(later + 10_000, later + 5_000, later, rome)!! >= later + 3_600_000)
        assertTrue(plan(man.drink(ring + 120_000, 250, rome)).next(ring + 180_000, ring, later, rome)!! > later)
        assertEquals("un rinvio di ieri non conta", at(8), p.next(at(7), at(21, 0, day.minusDays(1)), at(21, 30, day.minusDays(1)), rome))
    }

    @Test fun `mai più di un litro in un'ora`() {
        val d = man.copy(water = man.water.copy(goal = 3500)).drink(at(10), 500, rome).drink(at(10, 20), 500, rome)
        assertTrue(plan(d).next(at(10, 21), 0, 0, rome)!! >= at(11, 20)); assertFalse(plan(d).tooFast(at(10, 21)))
        val more = plan(d.drink(at(10, 30), 250, rome))
        assertTrue(more.tooFast(at(10, 31))); assertTrue(more.mood(at(10, 31), rome).contains("pausa")); assertFalse(more.tooFast(at(11, 31)))
    }

    @Test fun `con le gambe gonfie gli avvisi tacciono finché non è chiarito`() {
        val swollen = SymptomRecord(day, Symptom.GAMBE_GONFIE)
        assertNull(plan(man.copy(symptoms = listOf(swollen))).next(at(10), 0, 0, rome))
        assertNotNull(plan(man.copy(symptoms = listOf(swollen.copy(cleared = true)))).next(at(10), 0, 0, rome))
        assertTrue(plan(man.copy(symptoms = listOf(SymptomRecord(day, Symptom.NAUSEA)))).call(at(12), rome).text.contains("un sorso alla volta"))
    }

    @Test fun `di notte e a cavallo dell'ora legale si resta nella giornata`() {
        assertEquals(at(8), plan(man).next(at(2), at(21, 30, day.minusDays(1)), 0, rome))
        val spring = LocalDate.of(2027, 3, 28)
        assertEquals(spring.atTime(8, 0), time(plan(man, spring).next(at(1, 30, spring), 0, 0, rome)))
    }

    // ---- Cosa dire

    @Test fun `le parole seguono il momento`() {
        fun moment(d: AppData, at: Long) = plan(d).call(at, rome).moment
        assertEquals(WaterMoment.RISVEGLIO, moment(man, at(8)))
        assertEquals(WaterMoment.INDIETRO, moment(man, at(16)))
        assertEquals(WaterMoment.SOLITO, moment(man.drink(at(8), 250, rome).drink(at(10), 250, rome), at(12)))
        assertEquals(WaterMoment.QUASI, moment(man.drink(at(8), 1750, rome), at(20)))
        assertEquals(WaterMoment.ULTIMO, moment(man.drink(at(8), 1500, rome), at(21, 30)))
        assertEquals("Un bicchiere d'acqua. Sei a 0,5 di 2 litri.", plan(man.drink(at(8), 500, rome)).call(at(11), rome).text)
        assertEquals("Obiettivo raggiunto", plan(man.drink(at(8), 1000, rome).drink(at(12), 1000, rome)).mood(at(15), rome))
        assertEquals("Per oggi va bene così", plan(man.drink(at(8), 500, rome)).mood(at(22), rome)); assertEquals("Sei un po' indietro", plan(man.drink(at(8), 500, rome)).mood(at(18), rome))
        assertEquals("A buon ritmo: mancano 6 bicchieri", plan(man.drink(at(8), 500, rome)).mood(at(10), rome))
    }

    @Test fun `i litri si leggono all'italiana`() {
        assertEquals(listOf("0", "0,25", "1", "1,5", "2,05"), listOf(0, 250, 1000, 1500, 2050).map(Water::litres))
        assertEquals(listOf("250 ml", "1 litro", "2,25 litri"), listOf(250, 1000, 2250).map(Water::amount))
    }

    // ---- Storia

    @Test fun `i giorni passati tengono il loro obiettivo`() {
        val d = man.drink(at(10, 0, day.minusDays(1)), 2000, rome)
        val heavier = d.copy(water = d.water.copy(goal = 3000))
        assertEquals(listOf(true, false), Water.days(heavier, day, 7, rome).map { it.reached }); assertEquals(3000, Water.days(heavier, day, 7, rome).last().goal)
        assertEquals("oggi aperto non interrompe la fila", 1, Water.run(heavier, day, rome))
        assertTrue(Water.days(man, day, 7, rome).isEmpty())
    }

    @Test fun `le abitudini si raccontano solo quando c'è qualcosa da dire`() {
        fun week(vararg hours: Int) = (1L..6L).fold(man) { d, i -> hours.fold(d) { e, h -> e.drink(at(h, 0, day.minusDays(i)), 2000 / hours.size, rome) } }
        assertNull(Water.habit(man, day, rome))
        assertTrue(Water.habit(week(8, 10, 12, 14, 16, 18, 20, 21), day, rome)!!.contains("regolarità"))
        assertTrue(Water.habit(week(8, 9, 10, 11, 18, 19, 20), day, rome)!!.startsWith("Il pomeriggio"))
        assertTrue(Water.habit(week(9, 13, 20, 21), day, rome)!!.contains("la sera"))
        val dark = week(8, 10, 12, 14, 16, 18, 20, 21).copy(shades = (1L..3L).associate { day.minusDays(it) to Shade.GIALLA })
        assertNotNull(Water.habit(dark.copy(drinks = dark.drinks.map { it.copy(ml = 300) }), day, rome)!!.takeIf { "colore" in it })
    }

    // ---- Fra telefono e orologio, e sul disco

    @Test fun `la giornata arriva intera all'orologio e regge fino a domani`() {
        val d = man.drink(at(9), 250, rome).trained(hard, 30)
        val p = plan(d)
        assertEquals(p, Wire.decodeWater(Wire.encode(p))); assertNull(Wire.decodeWater("boh".encodeToByteArray())); assertNull(Wire.decodeWater(Wire.encode(p.copy(glass = 0))))
        assertTrue(p.goal(day) > p.goal(day.plusDays(1))); assertEquals(2000, p.goal(day.plusDays(1))); assertEquals(0, p.drunk(day.plusDays(1), rome))
        val mine = Drink(at(11), 250)
        assertEquals(500, p.plus(listOf(mine, mine, Drink(at(9), 250))).drunk(day, rome))
        assertEquals(mine, Wire.decodeDrink(Wire.path(mine), Wire.encode(mine))); assertNull(Wire.decodeDrink("/fulcro/altro/1", Wire.encode(mine))); assertNull(Wire.decodeDrink(Wire.path(mine), "9999999".encodeToByteArray()))
    }

    // Una giornata che resta sul filo finché non la si legge, come fa davvero; le due ore interne possono essere diverse.
    private inner class Duo(var phone: AppData = man) {
        var received = plan(phone)
        var mine: Glass? = null
        val wrist get() = received.plus(mine)
        fun choose(ml: Int, now: Long) { mine = wrist.choose(ml, now) ?: mine }
        /** Dal polso al telefono. */
        fun up() { mine?.let { phone = phone.receive(Wire.decodeGlass(Wire.path(it), Wire.encode(it))!!) } }
        /** Dal telefono al polso: [plan] può essere una giornata mandata prima. */
        fun down(plan: WaterPlan = plan(phone)) { received = Wire.decodeWater(Wire.encode(plan))!!; mine = received.lacks(mine) }
        fun same(ml: Int) { up(); down(); assertEquals(ml, phone.water.glass); assertEquals(ml, wrist.glass); assertNull("arrivato, non è più solo del polso", mine) }
    }

    @Test fun `il bicchiere scelto al polso vale subito, e una giornata vecchia non lo cancella`() = Duo().run {
        val old = plan(phone)
        choose(330, at(10))
        assertEquals(330, wrist.glass); assertEquals(330, wrist.call(at(11), rome).ml)
        down(old); assertEquals("mandata prima della scelta", 330, wrist.glass)
        assertEquals("anche domani, senza telefono", 330, wrist.rolled(day.plusDays(1)).glass)
        same(330)
        choose(330, at(12)); assertNull("riscegliere la stessa non è una scelta", mine)
    }

    @Test fun `vince il bicchiere scelto per ultimo`() {
        Duo().run { choose(330, at(10)); up(); phone = phone.copy(water = phone.water.choose(500, at(11))); same(500) }
        Duo().run { choose(330, at(10)); phone = phone.copy(water = phone.water.choose(500, at(11))); assertEquals(330, wrist.glass); same(500) }
        Duo().run { phone = phone.copy(water = phone.water.choose(500, at(10))); choose(330, at(11)); same(330) }
        Duo().run { choose(330, at(10)); val late = mine!!; choose(400, at(10, 1)); same(400); assertEquals("il primo arriva in ritardo", phone, phone.receive(late)) }
        Duo().run { choose(330, at(10)); choose(250, at(10, 1)); assertEquals("tornare indietro è una scelta", 250, wrist.glass); same(250) }
    }

    @Test fun `con gli orologi interni diversi chi sa dell'altro lo supera comunque`() {
        Duo().run { choose(330, at(13)); same(330); phone = phone.copy(water = phone.water.choose(500, at(10))); same(500); choose(200, at(9)); same(200) }
        Duo().run { phone = phone.copy(water = phone.water.choose(500, at(13))); down(); choose(330, at(10)); same(330) }
        // Scelte nello stesso istante, l'una all'insaputa dell'altra: tutti e due devono comunque finire sulla stessa.
        Duo().run { choose(330, at(10)); phone = phone.copy(water = phone.water.choose(500, at(10))); same(500) }
    }

    @Test fun `il bicchiere regge con una versione vecchia dall'altra parte`() {
        Duo().run {
            choose(330, at(10))
            // Un telefono vecchio non risponde, e la sua giornata non dice quando è stato scelto il bicchiere.
            val old = Wire.encode(plan(man)).decodeToString(); assertFalse("glassAt" in old)
            down(Wire.decodeWater(old.encodeToByteArray())!!); assertEquals(330, wrist.glass)
        }
        val fresh = plan(man.copy(water = man.water.choose(400, at(9))))
        assertTrue("\"glass\":400" in Wire.encode(fresh).decodeToString())
        assertEquals("i dati di prima tengono il loro bicchiere", 500, AppData.fromJson(man.copy(water = man.water.copy(glass = 500)).toJson().replace(",\"glassAt\":0", "")).water.glass)
    }

    @Test fun `un bicchiere impossibile non passa`() {
        val g = Glass(330, at(10))
        assertEquals(g, Wire.decodeGlass(Wire.path(g), Wire.encode(g)))
        for (ml in listOf("49", "1001", "-250", "", "boh")) assertNull(ml, Wire.decodeGlass(Wire.path(g), ml.encodeToByteArray()))
        for (path in listOf(null, Wire.BICCHIERE, "${Wire.BICCHIERE}/", "${Wire.BICCHIERE}/ieri", "${Wire.BICCHIERE}/-1", Wire.path(Drink(at(10), 330)))) assertNull(path, Wire.decodeGlass(path, Wire.encode(g)))
        assertNull(Wire.decodeGlass(Wire.path(g), null)); assertNull("per un telefono vecchio non è una bevuta", Wire.decodeDrink(Wire.path(g), Wire.encode(g)))
        assertEquals(man, man.receive(Glass(5000, at(10)))); assertEquals(man.water, man.water.choose(10, at(10))); assertNull(plan(man).choose(5000, at(10)))
    }

    @Test fun `le quantità proposte comprendono sempre quella attuale`() {
        assertTrue(Water.glasses(250).containsAll(listOf(150, 200, 250, 300, 330, 400, 500, 750))); assertEquals(Water.glasses(250), Water.glasses(330))
        assertEquals(Water.glasses(250).size + 1, Water.glasses(275).size); assertEquals(listOf(150, 275, 500), Water.glasses(275, listOf(150, 500)))
    }

    @Test fun `segnare due volte la stessa bevuta non la raddoppia`() {
        val d = man.drink(at(9), 250, rome).drink(at(9), 250, rome).drink(at(8), 150, rome)
        assertEquals(listOf(150, 250), d.drinks.map { it.ml }); assertEquals(listOf(150), d.undrink(at(9)).drinks.map { it.ml })
    }

    @Test fun `telefono e orologio danno per bevuto lo stesso bicchiere una volta sola`() {
        val guess = Drink(at(10), 250, auto = true)
        val d = man.drink(guess, rome)
        assertEquals("due sveglie a pochi secondi", d, d.receive(listOf(guess.copy(at = at(10) + 7_000)), rome))
        assertEquals("quello segnato a mano vince", man.drink(at(10, 5), 330, rome).drinks, man.drink(at(10, 5), 330, rome).drink(guess, rome).drinks)
        assertEquals("al polso ha risposto, e qui non si sapeva", listOf(Drink(at(10, 5), 330)), d.receive(listOf(Drink(at(10, 5), 330)), rome).drinks)
        assertEquals("un bicchiere vero segnato dopo si aggiunge", 500, Water.drunk(d.drink(at(10, 25), 250, rome), day, rome)); assertEquals(500, Water.drunk(d.receive(listOf(Drink(at(10, 25), 250)), rome), day, rome))
        assertEquals("un'ora dopo è un altro bicchiere", 500, Water.drunk(d.drink(guess.copy(at = at(11)), rome), day, rome))
        assertEquals(d.drinks, plan(d).plus(listOf(guess.copy(at = at(10) + 7_000)), rome).drinks); assertEquals(emptyList<Drink>(), plan(d).lacks(listOf(guess, guess.copy(at = at(10) + 7_000)), rome))
        // Una giornata intera lontani, senza toccare niente: ognuno segna i suoi, e quando si ritrovano il totale è quello di uno solo.
        fun alone(late: Long): AppData {
            var own = man.copy(water = man.water.copy(auto = true)); var ring = Ring(); var now = at(6)
            while (true) {
                now = plan(own).wake(now, ring, rome)!! + late
                if (Water.date(now, rome) != day) return own
                plan(own).silent(now, ring, rome)?.let { own = own.drink(it, rome) }
                if (plan(own).due(now, ring, rome)) ring = plan(own).rung(now, ring, true, rome)
                now += 1000
            }
        }
        val phone = alone(0); val watch = alone(4_000)
        assertEquals(2000 to 2000, Water.drunk(phone, day, rome) to Water.drunk(watch, day, rome)); assertEquals(2000, Water.drunk(phone.receive(watch.drinks, rome), day, rome))
    }

    @Test fun `una bevuta data per fatta si riconosce anche in viaggio, e i telefoni di prima la leggono lo stesso`() {
        val guess = Drink(at(10), 250, auto = true)
        assertEquals(guess, Wire.decodeDrink(Wire.path(guess), Wire.encode(guess))); assertEquals(guess.copy(auto = false), Wire.decodeDrink(Wire.path(guess.copy(auto = false)), Wire.encode(guess)))
        assertTrue(Wire.path(guess).startsWith(Wire.BEVUTO + "/") && Wire.path(guess).substringAfterLast('/').toLong() == guess.at)
        assertEquals(man.drink(guess, rome), AppData.fromJson(man.drink(guess, rome).toJson()))
    }

    @Test fun `un avviso già dato dall'altro non si ripete`() {
        val phone = Ring(at(12, 39), row = 2)
        val watch = Ring(at(10), later = at(10, 30), row = 1)
        val p = plan(man)
        assertTrue("prima dava lo stesso avviso un quarto d'ora dopo", p.next(at(12, 54), watch, rome)!! <= at(12, 54) && p.next(at(12, 54), watch.merge(phone), rome)!! >= at(13, 39))
        assertEquals(watch.merge(phone), phone.merge(watch)); assertEquals(phone.at to 2, watch.merge(phone).let { it.at to it.row }); assertEquals(phone, phone.merge(phone))
        assertEquals("anche il rinvio", at(13, 15), p.next(at(12, 54), watch.merge(phone.copy(later = at(13, 15))), rome))
        assertEquals(phone, Wire.decodeRing(Wire.encode(phone))); assertNull(Wire.decodeRing("boh".encodeToByteArray())); assertNull(Wire.decodeRing(Wire.encode(Ring())))
        assertEquals(p.copy(ring = phone), Wire.decodeWater(Wire.encode(p.copy(ring = phone)))); assertEquals("da un telefono non aggiornato", Ring(), Wire.decodeWater(Wire.encode(p))!!.ring)
        assertEquals("l'orologio di sistema è tornato indietro", Ring(), phone.sane(at(9))); assertEquals("pochi secondi di scarto no", phone, phone.sane(phone.at - 5_000))
    }

    @Test fun `il sudore è arrotondato come l'obiettivo`() {
        assertEquals(listOf(0, 50, 100, 100, 150), listOf(20, 30, 92, 124, 126).map(Water::about))
        val d = man.trained(hard, 30); val p = plan(d).copy(sweat = 92)
        assertTrue(p.call(at(18, 35), rome).text, "circa 100 ml" in p.call(at(18, 35), rome).text)
    }

    @Test fun `i dati si salvano, si rileggono e i valori assurdi restano fuori`() {
        val d = man.copy(hot = setOf(day), shades = mapOf(day to Shade.CHIARA), activities = listOf(Activity(1, 600_001, 12, "Corsa")), kilos = 71).drink(at(9), 250, rome)
        assertEquals(d, AppData.fromJson(d.toJson()))
        val odd = AppData.fromJson(d.copy(water = WaterSettings(kilos = 9, goal = 90_000, glass = 0, from = 5000), drinks = listOf(Drink(5, -3), Drink(at(9), 250), Drink(at(9), 250)), kilos = 900).toJson())
        assertEquals(WaterSettings(), odd.water); assertEquals(1, odd.drinks.size); assertNull(odd.kilos)
        assertEquals("i file di prima si aprono", AppData().water, AppData.fromJson("""{"version":2,"minutes":25,"history":[],"sessions":[]}""").water)
        val reading = AppData.read(d.toJson().replace("\"CHIARA\"", "\"VIOLA\"")); assertEquals(1, reading.data.drinks.size); assertTrue(reading.lost > 0)
    }

    @Test fun `il riepilogo del lunedì racconta anche l'acqua`() {
        val monday = LocalDate.of(2026, 12, 21)
        val d = (1L..5L).fold(man.trained(soft, 20, at(18, 0, monday.minusDays(3)), date = monday.minusDays(3))) { e, i -> e.drink(at(10, 0, monday.minusDays(i)), if (i < 3) 2000 else 500) }
        assertTrue(Reminders.message(d, monday, NudgeKind.RIEPILOGO)!!.text.contains("Acqua: obiettivo raggiunto 2 giorni su 5."))
    }
}
