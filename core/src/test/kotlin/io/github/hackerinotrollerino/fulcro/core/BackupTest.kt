package io.github.hackerinotrollerino.fulcro.core

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupTest {
    private val day = LocalDate.of(2026, 11, 13)
    private fun session(date: LocalDate, at: Long = date.toEpochDay() * 86_400_000, heart: List<HeartSample> = emptyList()) =
        SessionRecord(date, at, at + 25 * 60_000, true, heart = heart)

    private val full = AppData(
        history = listOf(SetRecord("squat", day, 10, 10, 11)),
        sessions = listOf(session(day), session(day.plusDays(39))),
        gear = setOf(Gear.SEDIA), symptoms = listOf(SymptomRecord(day, Symptom.NAUSEA)),
    )

    @Test fun `un file qualsiasi non diventa un archivio vuoto`() {
        for (text in listOf(
            """{"nome":"lista della spesa","voci":["pane"]}""", "{}", "[]", "ciao", "",
            """{"version":1}""", """{"version":1,"history":"x","sessions":{}}""", """{"version":"uno","history":[],"sessions":[]}""",
            """{"version":2,"history":[{"pane":1}],"sessions":[{"latte":2}]}""",
        )) assertThrows(text, BackupException::class.java) { AppData.fromBackup(text) }
    }

    @Test fun `una copia vera si rilegge, anche quelle già salvate`() {
        assertEquals(full, AppData.fromBackup(full.toJson()).data)
        val old = AppData.fromBackup(full.toJson().replace("\"version\":2", "\"version\":1"))
        assertEquals(full, old.data); assertEquals(0, old.lost)
    }

    @Test fun `una copia di una versione più recente si rifiuta e dice perché`() {
        val e = assertThrows(BackupException::class.java) { AppData.fromBackup(full.toJson().replace("\"version\":2", "\"version\":99")) }
        assertTrue(e.message!!, "più recente" in e.message!!)
    }

    @Test fun `i valori impossibili non passano`() {
        val d = AppData.fromBackup("""{"version":2,"minutes":-5,"reminders":{"minute":-30},"limits":{"maxHeartRate":9000},"test":{"GAMBE":900},
            "feelings":{"2026-11-13":9},"history":[{"exerciseId":"squat","date":"2026-11-13","target":10,"done":-4}],
            "sessions":[{"date":"0001-01-01","startedAt":0,"endedAt":1,"completed":true},{"date":"2026-11-13","startedAt":9,"endedAt":1,"completed":true},{"date":"2026-11-13","startedAt":1,"endedAt":900000,"completed":true}]}""").data
        assertEquals(5, d.minutes); assertNull(d.reminders.minute); assertNull(d.limits.maxHeartRate)
        assertEquals(100, d.test[Area.GAMBE]); assertTrue(d.feelings.isEmpty()); assertTrue(d.history.isEmpty()); assertEquals(1, d.sessions.size)
        Reminders.time(d)
    }

    @Test fun `un valore sconosciuto fa perdere solo quell'elemento`() {
        val text = full.toJson().replace("[\"SEDIA\"]", "[\"SEDIA\",\"TRAPEZIO\"]").replace("\"symptoms\":[", "\"symptoms\":[{\"date\":\"2026-11-14\",\"symptom\":\"SINGHIOZZO\"},")
        val r = AppData.read(text)
        assertEquals(2, r.lost); assertEquals(full, r.data)
        assertThrows(Exception::class.java) { AppData.read(text.dropLast(40)) }
    }

    @Test fun `la conferma dice cosa c'è nel file`() {
        val today = LocalDate.of(2026, 12, 23)
        assertEquals("2 sessioni, dal 13 novembre al 22 dicembre", full.contents(today))
        assertEquals("2 sessioni, dal 13 novembre 2026 al 22 dicembre 2026", full.contents(today.plusYears(1)))
        assertEquals("1 sessione, il 13 novembre", full.copy(sessions = full.sessions.take(1)).contents(today))
        assertEquals("Nessun allenamento", AppData().contents(today))
    }

    @Test fun `le tracce del battito si staccano e si riattaccano`() {
        val beats = listOf(HeartSample(1, 90), HeartSample(2, 110))
        val d = full.copy(sessions = listOf(session(day, 5, beats), session(day.plusDays(1), 9)))
        val (light, traces) = d.detached()
        assertTrue(light.sessions.all { it.heart.isEmpty() }); assertEquals(listOf(100, null), light.sessions.map { it.hrAvg })
        assertEquals(mapOf(5L to beats), traces)
        assertEquals(beats, light.attached { traces[it].orEmpty() }.sessions.first().heart)
    }

    @Test fun `senza lavoro cinque minuti non bastano`() {
        assertTrue(session(day).counts)
        assertFalse(session(day).copy(worked = 0).counts); assertTrue(session(day).copy(worked = 60).counts)
        assertFalse("il tempo passato fuori non è allenamento", session(day).copy(away = 21 * 60_000).counts)
    }

    @Test fun `le serie di una sessione`() {
        val two = session(day, 77)
        val d = full.copy(sessions = listOf(session(day), two), history = full.history + SetRecord("ponte", day, 10, 9, session = 77))
        assertEquals(listOf("ponte"), d.setsOf(two).map { it.exerciseId })
        assertTrue("con due sessioni lo stesso giorno non si può sapere di chi sono", d.setsOf(d.sessions.first()).isEmpty())
        assertEquals(listOf("squat"), full.setsOf(full.sessions.first()).map { it.exerciseId })
    }
}
