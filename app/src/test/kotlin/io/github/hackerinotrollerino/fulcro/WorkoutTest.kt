package io.github.hackerinotrollerino.fulcro

import io.github.hackerinotrollerino.fulcro.core.Block
import io.github.hackerinotrollerino.fulcro.core.Catalog
import io.github.hackerinotrollerino.fulcro.core.Command
import io.github.hackerinotrollerino.fulcro.core.Effort
import io.github.hackerinotrollerino.fulcro.core.Feel
import io.github.hackerinotrollerino.fulcro.core.Phase
import io.github.hackerinotrollerino.fulcro.core.Plan
import io.github.hackerinotrollerino.fulcro.core.PlannedExercise
import io.github.hackerinotrollerino.fulcro.core.Policy
import io.github.hackerinotrollerino.fulcro.core.WatchView
import io.github.hackerinotrollerino.fulcro.dati.Diary
import io.github.hackerinotrollerino.fulcro.dati.Store
import io.github.hackerinotrollerino.fulcro.sessione.Clock
import io.github.hackerinotrollerino.fulcro.sessione.Outside
import io.github.hackerinotrollerino.fulcro.sessione.Workout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WorkoutTest {
    @get:Rule val folder = TemporaryFolder()

    private class Hand : Clock {
        var at = 1_700_000_000_000L
        override fun align() = Unit
        override fun now() = at
    }
    private class Ear : Outside {
        val said = mutableListOf<String>()
        val shown = mutableListOf<WatchView>()
        val sent = mutableListOf<WatchView>()
        var alarms = 0
        var ticks = 0
        var ended = 0
        var closed = 0
        var awake = false
        override fun open(voice: Boolean) = Unit
        override fun voice(on: Boolean) = Unit
        override fun say(text: String) { said += text }
        override fun beep() = Unit
        override fun tick() { ticks++ }
        override fun quiet() = Unit
        override fun buzz(times: Int, alarm: Boolean) { if (alarm) alarms++ }
        override fun show(view: WatchView, counting: Boolean) { shown += view; awake = counting }
        override fun send(view: WatchView) { sent += view }
        override fun finished() { ended++ }
        override fun close() { closed++ }
    }

    private val clock = Hand()
    private val ear = Ear()
    private fun diary() = Diary(Store(folder.root), CoroutineScope(Dispatchers.Unconfined))
    private fun workout(diary: Diary) = Workout(diary, ear, clock, CoroutineScope(Job().apply { cancel() }))
    private fun item(id: String, sets: Int, target: Int) = PlannedExercise(Catalog.get(id), Block.PRINCIPALE, sets, target, 60, "")
    private val plan = Plan.Session(listOf(item("squat", 2, 8), item("marcia", 1, 40)), Policy(Effort.MODERATO, 13, 130))

    private val diary by lazy { diary() }
    private val w by lazy { workout(diary) }
    /** Il tasto grande, premuto con calma: un secondo dopo l'ultima cosa successa. */
    private fun Workout.next() { clock.at += 1_000; command(Command.AVANTI) }
    private fun Workout.go(seconds: Int) = repeat(seconds) { clock.at += 1_000; tick() }

    @Test fun `un doppio tocco su Fatto non salta il recupero`() {
        w.start(plan); w.next(); w.go(20); w.next()
        assertEquals(Phase.RECUPERO, w.live!!.phase)
        clock.at += 200; w.command(Command.AVANTI)
        assertEquals("il secondo tocco non conta", Phase.RECUPERO, w.live!!.phase);
        clock.at += 200; w.command(Command.SINTOMO)
        assertTrue("«Non sto bene» vale sempre", w.askSymptom)
    }

    @Test fun `non sto bene dal polso dopo tre secondi non segna la serie fatta`() {
        w.start(plan); w.next(); w.go(3); w.command(Command.SINTOMO)
        assertTrue(w.askSymptom); assertNotNull("il tempo si ferma mentre si sceglie", w.live!!.pausedAt)
        val set = diary.data.history.single()
        assertEquals(0, set.done); assertTrue(set.stopped)
        ear.said.clear(); w.close()
        assertFalse(diary.data.sessions.single().completed); assertTrue("niente complimenti a chi sta male", ear.said.isEmpty())
    }

    @Test fun `chiusa in anticipo non risulta completata, finita sì`() {
        w.start(plan)
        repeat(2) { w.next(); w.go(20); w.next(); w.next() }
        w.act { it.end(clock.at) }
        assertFalse(diary.data.sessions.single().completed); assertEquals(2, diary.data.history.size)
        w.close(); assertNull(w.runner)
        w.start(plan)
        repeat(2) { w.next(); w.go(20); w.next(); w.next() }
        w.next(); w.go(45)
        assertEquals(Phase.FINE, w.live!!.phase); assertTrue(diary.data.sessions.last().completed); assertEquals(2, ear.ended)
        w.rate(Feel.MEDIO); assertEquals("l'ultima serie si vota a sessione finita", 13, diary.data.history.last().rpe)
        assertEquals(1, diary.data.setsOf(diary.data.sessions.last()).count { it.exerciseId == "marcia" })
        w.close(); assertEquals(2, diary.data.sessions.size); assertNull(diary.session())
    }

    @Test fun `se Android chiude l'app la sessione si riprende da dov'era`() {
        w.start(plan); w.next(); w.go(20); w.next(); w.rate(Feel.LEGGERO); w.go(5)
        // Il processo muore qui: resta solo quello che è sul disco.
        val later = diary()
        val back = workout(later)
        assertEquals(1, back.pending!!.records.size); assertNull(back.runner)
        back.start(plan); assertNull("prima si decide cosa fare di quella in sospeso", back.runner)
        clock.at += 600_000; back.resume()
        assertNull(back.pending); assertEquals(Phase.PRONTO, back.live!!.phase); assertEquals(2, back.live!!.set)
        back.next(); back.go(20); back.next()
        assertEquals(listOf(8, 8), later.data.history.map { it.done }); assertEquals(11, later.data.history.first().rpe)
        back.act { it.end(clock.at) }
        assertEquals(1, later.data.sessions.size); assertTrue("il tempo fuori non conta", later.data.sessions.single().minutes < 5)
        assertNull(diary().session())
    }

    @Test fun `quella in sospeso si può anche chiudere, e resta quello che è stato fatto`() {
        w.start(plan); w.next(); w.go(20); w.next(); w.go(5)
        val later = diary()
        val back = workout(later)
        clock.at += 3_600_000; back.closePending()
        assertNull(back.pending); assertEquals(1, later.data.history.size); assertFalse(later.data.sessions.single().completed); assertEquals(0, later.data.sessions.single().minutes)
        assertNull(workout(diary()).pending)
    }

    @Test fun `se si interrompe proprio mentre finisce non la si ritrova due volte`() {
        w.start(plan); w.next(); w.go(20); w.next()
        val left = diary.session()
        w.act { it.end(clock.at) }
        diary.keep(left)
        assertNull(workout(diary()).pending)
    }

    @Test fun `il telefono resta sveglio solo quando c'è da contare`() {
        w.start(plan); assertFalse(ear.awake)
        w.next(); assertTrue(ear.awake)
        w.pause(); assertFalse(ear.awake); w.pause(); assertTrue(ear.awake)
        w.next(); assertTrue("anche nel recupero", ear.awake); w.go(61); assertFalse(ear.awake)
    }

    @Test fun `senza nessuna serie non resta niente in sospeso`() {
        w.start(plan); w.next(); w.go(5)
        assertNull(workout(diary()).pending)
        w.putAside(); assertNull(w.pending); assertNull(w.runner); assertTrue(diary.data.sessions.isEmpty())
    }

    @Test fun `una sessione dimenticata si mette da parte da sola`() {
        w.start(plan); w.next(); w.go(20); w.next(); w.go(61)
        assertEquals(Phase.PRONTO, w.live!!.phase)
        w.go(44 * 60); assertNotNull(w.runner)
        w.go(2 * 60); assertNull(w.runner); assertEquals(1, w.pending!!.records.size); assertEquals(1, ear.closed)
        assertEquals("l'orologio smette di leggere il battito", Phase.FINE, ear.sent.last().phase)
        w.closePending(); assertTrue(diary.data.sessions.single().minutes < 5)
    }

    @Test fun `i battiti arrivati a gruppi fermano lo stesso la sessione`() {
        w.start(plan); w.next(); w.go(20)
        w.beats(listOf(140 to 4_000L, 141 to 3_000L, 142 to 2_000L, 143 to 1_000L, 120 to 0L))
        assertEquals("il picco c'è stato, anche se l'ultimo valore è già sceso", Phase.FERMO, w.live!!.phase); assertEquals(1, ear.alarms)
        assertNull(ear.shown.last().action)
        w.go(62); w.beats(listOf(100 to 0L)); w.go(1); assertEquals("Riprendi", ear.shown.last().action)
    }

    @Test fun `il ritmo conta, e si può spegnere`() {
        w.start(plan); w.next(); w.go(5 + 8 * 4 + 3)
        assertEquals(8, ear.ticks); assertEquals(listOf("5", "Ultima.", "Finite."), ear.said.takeLast(3)); assertEquals(Phase.SERIE, w.live!!.phase)
        diary.update { it.copy(pace = false) }
        w.next(); w.next(); w.next(); w.go(20); assertEquals(8, ear.ticks)
    }

    @Test fun `notifica solo quando cambia qualcosa, orologio ogni cinque secondi`() {
        w.start(plan); val first = ear.shown.size to ear.sent.size
        w.go(20); assertEquals(first.first, ear.shown.size); assertTrue(ear.sent.size - first.second in 3..5)
        w.pause(); assertEquals("Continua", ear.shown.last().action); assertNull(ear.shown.last().remainingMs)
        w.pause(); assertEquals("Inizia", ear.shown.last().action)
    }

    @Test fun `le calorie dell'orologio finiscono nella sessione, anche se lui ricomincia da capo`() {
        w.start(plan); assertNull(w.kcal)
        w.burnt(20); w.burnt(45); assertEquals(45, w.kcal)
        // L'orologio si è riavviato: riparte da zero, ma quello di prima resta.
        w.burnt(3); assertEquals(48, w.kcal); w.burnt(10); assertEquals(55, w.kcal)
        w.next(); w.go(20); w.next()
        val later = diary(); val back = workout(later); back.resume()
        assertEquals("anche dopo un'interruzione", 55, back.kcal)
        back.burnt(60); assertEquals("l'orologio non si era mai fermato", 60, back.kcal)
        back.act { it.end(clock.at) }
        assertEquals(60, later.data.sessions.single().kcal)
        back.burnt(90); assertEquals("a sessione finita non si aggiunge altro", 60, back.kcal)
        back.close(); back.start(plan); assertNull(back.kcal)
    }

    @Test fun `nei recuperi si beve un sorso ogni tanto, e solo se lo si vuole`() {
        val long = Plan.Session(listOf(item("squat", 9, 8)), Policy(Effort.MODERATO, 13, 130))
        fun set(rest: Int) { w.next(); w.go(20); w.next(); w.go(rest) }
        w.start(long); set(1); assertFalse("all'inizio non serve", w.sip)
        clock.at += 12 * 60_000L; w.tick()
        set(1)
        assertTrue(w.sip); assertTrue(ear.said.last().endsWith("Bevi un sorso.")); assertEquals("Bevi un sorso", ear.sent.last().detail)
        w.sipped(); assertFalse(w.sip)
        w.next(); set(1); assertFalse("non a ogni recupero", w.sip)
        w.close()
        diary.update { it.copy(water = it.water.copy(sips = false)) }
        w.start(long); clock.at += 13 * 60_000L; w.tick(); set(1); assertFalse(w.sip)
    }
}
