package io.github.hackerinotrollerino.fulcro

import io.github.hackerinotrollerino.fulcro.core.AppData
import io.github.hackerinotrollerino.fulcro.core.HeartSample
import io.github.hackerinotrollerino.fulcro.core.SessionRecord
import io.github.hackerinotrollerino.fulcro.core.SetRecord
import io.github.hackerinotrollerino.fulcro.dati.Copies
import io.github.hackerinotrollerino.fulcro.dati.Store
import java.io.File
import java.time.LocalDate
import kotlin.concurrent.thread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class StoreTest {
    @get:Rule val folder = TemporaryFolder()
    private val store by lazy { Store(folder.root) }
    private val main get() = File(folder.root, "fulcro.json")
    private val day = LocalDate.of(2026, 12, 1)
    private val beats = List(300) { HeartSample(it * 5_000L, 100 + it % 40) }
    private val data = AppData(minutes = 35, history = listOf(SetRecord("squat", day, 10, 10)), sessions = listOf(SessionRecord(day, 7, 1_500_007, true)))

    @Test fun `quello che si salva si rilegge`() {
        assertEquals(AppData(), store.load())
        store.save(data); assertEquals(data, Store(folder.root).load())
        assertTrue(store.broken().isEmpty())
    }

    @Test fun `i file della 0_6 si aprono e le tracce del battito escono dal file principale`() {
        main.writeText(data.copy(version = 1, sessions = data.sessions.map { it.copy(heart = beats) }).toJson())
        val heavy = main.length()
        val read = store.load()
        assertTrue(read.sessions.single().heart.isEmpty()); assertEquals(beats.map { it.bpm }.average().toInt(), read.sessions.single().hrAvg)
        assertEquals(beats, store.trace(7)); assertTrue(store.trace(8).isEmpty())
        assertTrue("$heavy -> ${main.length()}", main.length() * 4 < heavy)
        assertEquals("una copia contiene tutto", beats, AppData.fromBackup(store.copy(read)).data.sessions.single().heart)
    }

    @Test fun `un file rovinato resta da parte e l'app lo sa`() {
        main.writeText("{\"version\":1,\"minu")
        assertEquals(AppData(), store.load()); assertEquals("{\"version\":1,\"minu", store.broken().single().readText())
        store.load(); assertEquals("una volta basta", 1, store.broken().size)
    }

    @Test fun `un valore sconosciuto non azzera lo storico`() {
        main.writeText(data.toJson().replace("\"symptoms\":[]", "\"symptoms\":[{\"date\":\"2026-12-01\",\"symptom\":\"SINGHIOZZO\"}]"))
        assertEquals(data, store.load()); assertEquals(1, store.broken().size)
    }

    @Test fun `un ripristino si può annullare`() {
        store.save(data); store.saveTrace(7, beats)
        assertNull(store.undoable)
        val other = AppData(minutes = 10, sessions = listOf(SessionRecord(day, 99, 900_099, true, heart = beats.take(9))))
        assertEquals(10, store.replace(data, other).minutes)
        assertTrue(store.trace(7).isEmpty()); assertEquals(9, store.trace(99).size); assertTrue(store.undoable != null)
        val back = store.undo()
        assertEquals(data.history, back.history); assertEquals(35, back.minutes); assertEquals(beats, store.trace(7)); assertTrue(store.trace(99).isEmpty())
        assertNull(store.undoable); assertEquals(back, Store(folder.root).load())
    }

    @Test fun `chi legge non incrocia chi scrive`() {
        store.save(data)
        val writer = thread { repeat(150) { store.save(data.copy(minutes = 10 + it % 40)) } }
        repeat(150) { assertEquals(data.history, store.load().history) }
        writer.join()
        assertTrue(store.broken().isEmpty()); assertTrue(folder.root.listFiles()!!.none { it.name.endsWith(".new") })
    }

    @Test fun `le copie vecchie se ne vanno, i file degli altri restano`() {
        val own = (1..6).map { "fulcro-copia-2026-12-0$it.json" }
        assertEquals(own.take(2), Copies.old((own + listOf("foto.json", "fulcro-2026-01-01.json", "fulcro-copia-a.txt")).shuffled()))
        assertTrue(Copies.old(own.take(4)).isEmpty())
    }
}
