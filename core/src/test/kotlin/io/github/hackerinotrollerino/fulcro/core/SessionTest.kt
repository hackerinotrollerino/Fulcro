package io.github.hackerinotrollerino.fulcro.core

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionTest {
    private val today = LocalDate.of(2026, 1, 10)
    private val policy = Policy(Effort.MODERATO, 13, 130)
    private fun item(id: String, block: Block, sets: Int = 2, target: Int = 14, rest: Int = 60) =
        PlannedExercise(Catalog.get(id), block, sets, target, rest, "")
    private fun runner(p: Policy = policy) = SessionRunner(
        Plan.Session(listOf(item("squat", Block.PRINCIPALE), item("marcia", Block.PRINCIPALE, 1, 60), item("apertura_petto", Block.DEFATICAMENTO, 1, 20)), p), today, 0,
    )

    @Test fun `svolgimento completo fino alla fine`() {
        val r = runner()
        var now = 0L
        repeat(2) { r.start(now); now += 40_000; r.finishSet(now); now += 60_000; r.tick(now) }
        assertEquals("marcia", r.item.exercise.id)
        r.start(now); now += 64_000; r.tick(now)
        assertEquals("5 secondi per mettersi in posizione non contano", Phase.SERIE, r.state.phase)
        now += 1_000; r.tick(now)
        assertEquals(Phase.RECUPERO, r.state.phase)
        r.skipRest(now); r.start(now)
        assertEquals(Timed(Step.PREPARATI, 5_000, 5_000), r.timed(now))
        now += 24_000; assertEquals(Timed(Step.TIENI, 1_000, 20_000), r.timed(now))
        now += 2_000; assertEquals(Timed(Step.CAMBIA, 4_000, 5_000, true), r.timed(now))
        now += 5_000; assertEquals(Timed(Step.TIENI, 19_000, 20_000, true), r.timed(now))
        now += 19_000; r.tick(now)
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

    @Test fun `senza un limite scelto il battito si registra ma non ferma`() {
        val r = runner(policy.copy(maxHeartRate = null)); r.start(0)
        r.heart(0, 180); r.heart(9_000, 180)
        assertEquals(Phase.SERIE, r.state.phase)
        r.finishSet(10_000); assertEquals(180, r.records.single().hrPeak)
    }

    @Test fun `sforzo oltre il tetto riduce le ripetizioni e allunga il recupero`() {
        val r = runner(); r.start(0); r.finishSet(40_000)
        val before = r.state; r.rate(11); assertTrue("il voto cambia lo stato, altrimenti lo schermo non si aggiorna", before != r.state)
        r.rate(15)
        assertEquals(12, r.state.target); assertEquals(90_000L, r.state.restMs)
        r.rate(17)
        assertEquals("ripetere il voto non riduce due volte", 12, r.state.target)
        r.correct(7); assertEquals(7, r.records.single().done); assertEquals(17, r.records.single().rpe)
    }

    @Test fun `il recupero del battito si misura a mezzo minuto di riposo`() {
        val r = runner(); r.start(0); r.heart(39_000, 120); r.finishSet(40_000)
        r.heart(60_000, 110); assertNull(r.records.single().recovery30)
        r.heart(71_000, 95); assertEquals(25, r.records.single().recovery30)
        r.heart(80_000, 90); assertEquals("vale la prima misura", 25, r.records.single().recovery30)
    }

    @Test fun `non sto bene registra una stima prudente, non la serie intera`() {
        val r = runner(); r.start(0); r.abortSet(3_000)
        assertEquals(0, r.records.single().done); assertTrue(r.records.single().stopped); assertEquals(Phase.RECUPERO, r.state.phase)
        r.skipRest(4_000); r.start(4_000); r.abortSet(24_000)
        assertEquals("quattro secondi a ripetizione", 5, r.records.last().done)
        r.skipRest(25_000); r.start(25_000); r.abortSet(28_000)
        assertEquals("mentre ci si mette in posizione non si registra niente", 2, r.records.size); assertEquals(Phase.PRONTO, r.state.phase)
        r.start(30_000); r.abortSet(55_000); assertEquals(20, r.records.last().done)
        val long = runner(); long.start(0); long.abortSet(500_000); assertEquals("mai oltre l'obiettivo", 14, long.records.single().done)
        val paused = runner(); paused.start(0); paused.pause(8_000); paused.abortSet(90_000); assertEquals("la pausa non conta", 2, paused.records.single().done)
    }

    @Test fun `completata vuol dire tutte le serie previste`() {
        fun play(act: (SessionRunner, Int, Long) -> Unit): SessionRunner {
            val r = runner(); var now = 0L; var i = 0
            while (r.state.phase != Phase.FINE && i < 20) { r.start(now); now += 70_000; act(r, i++, now); if (r.state.phase == Phase.RECUPERO) r.skipRest(now) }
            return r
        }
        assertTrue(play { r, _, now -> r.finishSet(now) }.summary(300_000).completed)
        assertFalse("chiusa dopo due serie", play { r, i, now -> r.finishSet(now); if (i == 1) r.end(now) }.summary(300_000).completed)
        assertFalse("un esercizio saltato", play { r, i, now -> if (i == 2) r.skipExercise(now) else r.finishSet(now) }.summary(300_000).completed)
        assertFalse("una serie interrotta", play { r, i, now -> if (i == 0) r.abortSet(now) else r.finishSet(now) }.summary(300_000).completed)
        assertEquals(2 * 14 * 4 + 60 + 40, play { r, _, now -> r.finishSet(now) }.summary(300_000).worked)
    }

    @Test fun `il limite superato nell'ultima serie passa comunque dalla fermata`() {
        val r = runner(); repeat(2) { r.skipExercise(0) }
        r.start(0); r.heart(10_000, 140); r.heart(13_000, 140)
        assertEquals(Phase.FERMO, r.state.phase); assertTrue(r.state.last); assertTrue(r.records.single().overLimit)
        r.resume(20_000); assertEquals("prima il battito deve scendere", Phase.FERMO, r.state.phase)
        r.heart(80_000, 100); r.resume(80_000); assertEquals(Phase.FINE, r.state.phase)
    }

    @Test fun `una sessione messa da parte riprende dalla serie che mancava`() {
        val r = runner(); r.start(0); r.heart(1_000, 100); r.finishSet(60_000); r.rate(11); r.skipRest(90_000); r.start(90_000)
        val saved = SavedSession.fromJson(r.save(7).toJson())!!
        assertEquals(7, saved.before); assertEquals(90_000L, saved.savedAt); assertEquals("squat", saved.items.first().id)
        val back = SessionRunner.restore(saved, 690_000)!!
        assertEquals(r.records, back.records); assertEquals(Phase.PRONTO, back.state.phase); assertEquals(2, back.state.set); assertNull(back.state.bpm)
        back.start(700_000); back.finishSet(760_000); back.end(760_000)
        val sum = back.summary(760_000)
        assertEquals(0L, sum.startedAt); assertEquals("i dieci minuti fuori non contano", 600_000L, sum.away); assertEquals(2, sum.minutes)
        assertEquals(1, saved.closed().heart.size); assertEquals(90_000L, saved.closed().endedAt); assertFalse(saved.closed().completed)
        assertNull("un esercizio che non c'è più", SessionRunner.restore(saved.copy(items = saved.items.map { it.copy(id = "boh") }), 0))
        assertNull(SavedSession.fromJson("{}")); assertNull(SavedSession.fromJson("boh"))
    }

    @Test fun `una sessione messa da parte durante la fermata resta ferma`() {
        val r = runner(); r.start(0); r.heart(0, 140); r.heart(3_000, 140)
        val back = SessionRunner.restore(r.save(0), 30_000)!!
        assertEquals(Phase.FERMO, back.state.phase); assertFalse(back.canResume(30_000)); assertTrue(back.canResume(190_000))
    }

    @Test fun `il tempo in pausa non è allenamento`() {
        val r = runner(); r.start(0); r.finishSet(60_000)
        r.pause(70_000); r.unpause(70_000 + 20 * 60_000L)
        r.skipRest(1_290_000); r.start(1_290_000); r.finishSet(1_350_000)
        // Chi mette in pausa e poi chiude non passa mai da "Riprendi".
        r.pause(1_360_000); r.end(2_560_000)
        val sum = r.summary(2_560_000)
        assertEquals(40 * 60_000L, sum.away); assertEquals(2, sum.minutes); assertFalse(sum.counts)
        val quick = runner(); quick.start(0); quick.pause(30_000); quick.unpause(90_000); quick.finishSet(120_000); quick.end(120_000)
        assertEquals("una pausa sola si conta una volta sola", 60_000L, quick.summary(120_000).away)
        for (out in listOf<(SessionRunner, Long) -> Unit>({ x, t -> x.skipRest(t) }, { x, t -> x.skipExercise(t) }, { x, t -> x.end(t) })) {
            val x = runner(); x.start(0); x.finishSet(10_000); x.pause(20_000); out(x, 620_000)
            assertEquals("qualunque sia il modo di uscirne", 600_000L, x.also { it.end(620_000) }.summary(620_000).away)
        }
    }

    @Test fun `aspettare a lungo prima di una serie non allunga la sessione`() {
        val r = runner(); r.start(100_000); r.finishSet(160_000); r.skipRest(200_000)
        r.start(200_000 + 40 * 60_000L); r.finishSet(2_660_000); r.end(2_660_000)
        assertEquals("due minuti si possono aspettare, il resto è una pausa", 38 * 60_000L, r.summary(2_660_000).away)
        val both = runner(); both.pause(60_000); both.unpause(660_000); both.start(700_000); both.end(700_000)
        assertEquals("la pausa durante l'attesa non si conta due volte", 600_000L, both.summary(700_000).away)
        val left = runner(); left.end(600_000); assertEquals("anche chi chiude senza cominciare", 480_000L, left.summary(600_000).away)
    }

    @Test fun `il tempo in pausa resta anche se Android chiude l'app`() {
        val r = runner(); r.start(0); r.finishSet(60_000); r.pause(70_000); r.unpause(670_000)
        val saved = r.save(0); assertEquals(670_000L, saved.savedAt); assertEquals("un minuto e dieci di allenamento", 1, saved.closed().minutes)
        val back = SessionRunner.restore(saved, 1_670_000)!!; back.end(1_690_000)
        assertEquals("dieci minuti di pausa e mille secondi fuori", 1_600_000L, back.summary(1_690_000).away)
        val paused = runner(); paused.start(0); paused.finishSet(60_000); paused.pause(70_000)
        val again = SessionRunner.restore(paused.save(0), 670_000)!!; again.end(670_000)
        assertEquals("messa da parte in pausa", 600_000L, again.summary(670_000).away)
    }

    @Test fun `correggere la faccina rimette recupero e ripetizioni com'erano`() {
        val r = runner(); r.start(0); r.finishSet(40_000)
        r.rate(17); assertEquals(12 to 90_000L, r.state.target to r.state.restMs)
        r.rate(9); assertEquals(14 to 60_000L, r.state.target to r.state.restMs)
        repeat(3) { r.rate(17); r.rate(11) }; r.rate(17)
        assertEquals("avanti e indietro non si accumula", 12 to 90_000L, r.state.target to r.state.restMs)
        r.tick(130_000); assertEquals(Phase.PRONTO, r.state.phase); r.rate(11); assertEquals("anche a recupero finito", 14, r.state.target)
        r.rate(17); r.start(130_000); r.finishSet(170_000); r.rate(9)
        assertEquals("il voto di prima non torna sulla serie dopo", listOf(17, 9) to 60, r.records.map { it.rpe } to r.state.target)
        val skipped = runner(); skipped.start(0); skipped.finishSet(40_000); skipped.rate(17); skipped.skipExercise(50_000); skipped.rate(9)
        assertEquals("un altro esercizio tiene il suo obiettivo", 60, skipped.state.target)
    }

    @Test fun `un secondo tocco subito dopo un cambio di fase non vale`() {
        val r = runner(); assertFalse("appena aperta", r.ready(300)); assertTrue(r.ready(700))
        r.start(1_000); assertFalse(r.ready(1_250)); assertTrue(r.ready(1_700))
        r.finishSet(40_000); assertFalse(r.ready(40_100)); r.tick(100_000); assertFalse("anche quando il recupero finisce da solo", r.ready(100_200))
        r.start(101_000); r.pause(110_000); r.unpause(120_000); assertFalse("ripresa la serie, il secondo tocco la chiuderebbe", r.ready(120_300)); assertTrue(r.ready(121_000))
        val timed = runner(); timed.skipExercise(0); timed.start(1_000); assertTrue("mettersi in posizione non blocca il tasto", timed.ready(2_000))
    }

    @Test fun `una sessione tolta sparisce con le sue serie, e si può rimettere`() {
        fun set(at: Long, day: LocalDate = today) = SetRecord("squat", day, 10, 10, session = at)
        fun session(at: Long, day: LocalDate = today) = SessionRecord(day, at, at + 600_000, true)
        val d = AppData(sessions = listOf(session(1), session(5), session(9, today.plusDays(1))), history = listOf(set(1), set(5), set(5), set(9, today.plusDays(1))))
        val less = d.without(d.sessions[1])
        assertEquals(listOf(1L, 9L) to listOf(1L, 9L), less.sessions.map { it.startedAt } to less.history.map { it.session })
        assertEquals(d, less.with(d.sessions[1], d.setsOf(d.sessions[1]))); assertEquals("due volte no", d, d.with(d.sessions[1], d.history))
        val old = AppData(sessions = listOf(session(1)), history = listOf(SetRecord("squat", today, 10, 10), SetRecord("squat", today.minusDays(1), 10, 10)))
        assertEquals("le serie di una volta sanno solo il giorno", listOf(today.minusDays(1)), old.without(old.sessions.single()).history.map { it.date })
        assertEquals(old, old.without(old.sessions.single()).with(old.sessions.single(), old.setsOf(old.sessions.single())).let { it.copy(history = it.history.sortedByDescending { r -> r.date }) })
        val ill = SymptomRecord(today, Symptom.CAPOGIRO); assertTrue(d.copy(symptoms = listOf(ill)).without(ill).symptoms.isEmpty())
    }

    @Test fun `si accorge di essere stata dimenticata`() {
        val r = runner(); assertEquals(5_000L, r.idle(5_000)); r.start(10_000); r.pause(40_000)
        assertEquals(20_000L, r.idle(60_000)); r.unpause(60_000); assertEquals(30_000L, r.idle(60_000))
    }

    @Test fun `il ritmo conta le ripetizioni dopo essersi messi in posizione`() {
        val r = runner(); assertNull(r.paced(0)); r.start(0)
        assertEquals(listOf(0, 0, 1, 5, 14, 14), listOf(4_000L, 8_999L, 9_000L, 25_000L, 61_000L, 500_000L).map(r::paced))
        assertEquals(listOf(null, null, "5", "10", "Ultima.", "Finite."), listOf(0, 4, 5, 10, 13, 14).map { Coach.count(r, it) })
        r.pause(9_000); assertEquals(1, r.paced(90_000))
        r.skipExercise(90_000); r.start(90_000); assertNull("nelle serie a tempo c'è già il cronometro", r.paced(100_000))
    }

    @Test fun `si può votare anche quando il recupero è già finito`() {
        val r = runner(); r.start(0); r.finishSet(40_000); r.tick(100_000)
        assertEquals(Phase.PRONTO, r.state.phase); assertEquals(0, r.state.toRate)
        r.rate(17); assertEquals(17, r.records.single().rpe); assertEquals("la prossima serie si accorcia lo stesso", 12, r.state.target)
    }

    @Test fun `una serie a tempo interrotta conta solo i secondi fatti`() {
        val r = runner(); r.skipExercise(0); r.start(0); r.stopSet(35_000)
        assertEquals(30, r.records.single().done); assertEquals(60, r.records.single().target)
        val sides = runner(); repeat(2) { sides.skipExercise(0) }; sides.start(0); sides.stopSet(5_000 + 20_000 + 5_000 + 10_000)
        assertEquals("un lato intero e mezzo dell'altro", 15, sides.records.single().done)
    }

    @Test fun `chi rinuncia mentre si mette in posizione non registra niente`() {
        val r = runner(); r.skipExercise(0); r.start(0); r.stopSet(3_000)
        assertEquals(Phase.PRONTO, r.state.phase); assertTrue(r.records.isEmpty())
    }

    @Test fun `la pausa congela i conti alla rovescia`() {
        val r = runner(); r.skipExercise(0); r.start(0)
        r.pause(25_000); r.tick(500_000); assertEquals(40_000L, r.remaining(500_000)); assertEquals(Phase.SERIE, r.state.phase)
        r.unpause(500_000); r.tick(539_000); assertEquals(Phase.SERIE, r.state.phase); r.tick(540_000); assertEquals(Phase.RECUPERO, r.state.phase)
        r.pause(541_000); r.tick(900_000); assertEquals(Phase.RECUPERO, r.state.phase)
        r.skipRest(900_000); assertNull(r.state.pausedAt)
        r.start(900_000); r.pause(901_000); r.heart(901_000, 140); r.heart(905_000, 140)
        assertEquals("il battito si controlla anche in pausa", Phase.FERMO, r.state.phase)
    }

    @Test fun `la voce dice esercizio, dose e cambio lato`() {
        val r = runner(); assertEquals("Squat, 14 ripetizioni. Quando vuoi.", Coach.phase(r))
        r.start(0); assertEquals("Via!", Coach.phase(r)); r.finishSet(1_000); assertEquals("Recupero.", Coach.phase(r))
        r.skipRest(1_000); r.start(1_000); r.finishSet(2_000)
        assertEquals("Recupero. Poi Marcia sul posto, 60 secondi.", Coach.phase(r))
        assertEquals("Cambia lato.", Coach.step(Step.CAMBIA)); assertNull(Coach.step(Step.PREPARATI))
    }

    @Test fun `il cronometro del test propone la risposta giusta`() {
        val plank = SelfTest.steps.first { it.exerciseId == "plank" }
        assertEquals(listOf(90, 50, 50, 15), listOf(40, 39, 15, 14).map { plank.suggested(it)?.score })
        assertNull(SelfTest.steps.first { it.exerciseId == "squat" }.suggested(30))
    }

    @Test fun `muscoli allenati negli ultimi sette giorni`() {
        val sets = List(5) { SetRecord("piegamenti", today, 10, 10) } + SetRecord("squat", today.minusDays(7), 10, 10) + SetRecord("squat", today, 10, 0)
        val load = Analysis.muscleLoad(sets, today)
        assertEquals(0.5, load.getValue(Muscle.PETTO), 0.001); assertNull(load[Muscle.QUADRICIPITI])
    }

    @Test fun `i dati salvati si rileggono identici`() {
        val r = runner(); r.start(0); r.heart(1_000, 100); r.finishSet(2_000)
        val d = AppData(
            limits = Limits(Drive.INTENSO, 130), test = mapOf(Area.POSTURA to 15), testDate = today, feelings = mapOf(today to 3),
            history = r.records, sessions = listOf(r.summary(5_000)), symptoms = listOf(SymptomRecord(today, Symptom.AFFANNO)),
            health = listOf(DayHealth(today, 400, 60, 45.5)), voice = false, hidden = setOf("salute"),
        )
        assertEquals(d, AppData.fromJson(d.toJson()))
        assertEquals(AppData(), AppData.fromJson("{\"version\":1,\"campo_futuro\":5}"))
        val old = AppData.fromJson("{\"limits\":{\"cleared\":true,\"maxHeartRate\":140,\"maxRpe\":13,\"strengthAllowed\":true,\"reviewBy\":null},\"minutes\":35}")
        assertEquals("i dati della versione 0.1 si leggono ancora", Limits(Drive.NORMALE, 140), old.limits); assertEquals(35, old.minutes)
    }

    @Test fun `chi inizia non fa mai tre serie`() {
        val d = AppData(minutes = 45)
        assertTrue((d.plan(today) as Plan.Session).items.all { it.sets <= 2 })
        assertTrue((d.copy(minutes = 25).plan(today) as Plan.Session).items.count { it.block == Block.PRINCIPALE } <= 7)
        val done = (1L..3L).map { SetRecord("ponte", today.minusDays(it * 3), 8, 8, 11) }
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
        val beats = listOf(90 to 4_000L, 141 to 0L)
        assertEquals(beats, Wire.decodeBeats(Wire.encode(beats))); assertEquals(listOf(70 to 0L), Wire.decodeBeats("9999,0;70,0;70,-5;boh;1,2,3".encodeToByteArray()))
    }

    @Test fun `test iniziale copre esercizi esistenti e senza salti intensi`() {
        SelfTest.steps.forEach { assertTrue(Catalog.get(it.exerciseId).effort < Effort.INTENSO) }
        assertEquals(SelfTest.steps.size, SelfTest.steps.map { it.area }.distinct().size)
    }

    @Test fun `release letta e file rovinato rifiutato`() {
        val r = Release.parse("""{"code":2,"name":"0.2.0","phone":{"file":"a.apk","sha256":"aa"},"extra":1}""")
        assertEquals(2, r?.code); assertNull(r?.watch); assertNull(Release.parse("<html>404</html>"))
    }
}
