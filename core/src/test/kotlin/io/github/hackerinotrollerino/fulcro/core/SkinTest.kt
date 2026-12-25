package io.github.hackerinotrollerino.fulcro.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SkinTest {
    private val rome = ZoneId.of("Europe/Rome")
    private val winter = LocalDate.of(2026, 12, 16)
    private val summer = LocalDate.of(2026, 7, 16)
    private fun skin(type: SkinType = SkinType.NORMALE, since: LocalDate = winter, change: SkinSettings.() -> SkinSettings = { this }) =
        AppData(skin = SkinSettings(type = type, since = since).change())
    private fun AppData.steps(day: LocalDate, m: SkinMoment) = Skin.routine(this, day, m).map { it.step }
    private val mattina = SkinMoment.MATTINA
    private val sera = SkinMoment.SERA

    // ---- La routine

    @Test fun `senza risposte non c'è niente da fare`() {
        val d = AppData()
        assertTrue(SkinMoment.entries.all { Skin.routine(d, winter, it).isEmpty() } && Skin.extras(d, winter).isEmpty())
        assertNull(Skin.next(d, winter.atTime(6, 0), rome)); assertNull(Skin.call(d, winter, sera)); assertNull(Skin.suggest(d.skin)); assertFalse(Skin.asks(d, winter))
    }

    @Test fun `pochi passi e nell'ordine giusto`() {
        for (type in SkinType.entries) for (need in SkinNeed.entries) for (day in listOf(winter, summer)) for (m in SkinMoment.entries) {
            val d = skin(type, day.minusDays(60)) { copy(needs = setOf(need), cure = SkinCure(Active.BENZOILE, day.minusDays(50))) }
            val steps = d.steps(day, m)
            assertEquals("$type $need", steps.sorted(), steps)
            assertTrue("$type $need: $steps", steps.size in 3..5 && steps.all { it.moment == m })
            assertTrue(Skin.routine(d, day, m).all { it.title.isNotBlank() && it.how.isNotBlank() && it.why.isNotBlank() })
        }
    }

    @Test fun `la protezione solare segue l'indice UV`() {
        fun months(d: AppData) = (1..12).filter { Skin.sunny(d, LocalDate.of(2026, it, 15)) }
        assertEquals((3..10).toList(), months(skin()))
        assertEquals((2..10).toList(), months(skin { copy(south = true) }))
        assertEquals("le macchie si scuriscono anche d'inverno", (1..12).toList(), months(skin { copy(needs = setOf(SkinNeed.MACCHIE)) }))
        assertEquals("il perossido rende sensibili al sole", 12, months(skin { copy(cure = SkinCure(Active.BENZOILE, winter)) }).size)
        assertEquals(8, months(skin { copy(cure = SkinCure(Active.AZELAICO, winter)) }).size)
        assertEquals(12, months(skin { copy(cautions = setOf(SkinCaution.SOLE)) }).size)
        assertTrue(SkinStep.SOLE in skin().steps(summer, mattina) && SkinStep.SOLE !in skin().steps(winter, mattina) && SkinStep.SOLE !in skin().steps(summer, sera))
    }

    @Test fun `al mattino basta l'acqua, tranne con brufoli o pelle lucida`() {
        fun first(d: AppData) = Skin.routine(d, winter, mattina).first().title
        assertEquals("Sciacqua il viso", first(skin(SkinType.SECCA))); assertEquals("Sciacqua il viso", first(skin()))
        assertEquals("Lava il viso", first(skin(SkinType.GRASSA))); assertEquals("Lava il viso", first(skin(SkinType.SECCA) { copy(needs = setOf(SkinNeed.BRUFOLI)) }))
        assertTrue("la sera si lava sempre", SkinType.entries.all { Skin.routine(skin(it), winter, sera).first().title == "Lava il viso" })
    }

    @Test fun `la crema è facoltativa solo per la pelle grassa senza trattamento`() {
        fun optional(d: AppData, day: LocalDate = winter) = Skin.routine(d, day, sera).single { it.step == SkinStep.CREMA_SERA }.optional
        assertTrue(optional(skin(SkinType.GRASSA)))
        assertFalse(optional(skin(SkinType.GRASSA) { copy(needs = setOf(SkinNeed.SECCHEZZA)) })); assertFalse(optional(skin(SkinType.MISTA))); assertFalse(optional(skin(SkinType.SECCA)))
        assertFalse("con un trattamento serve a tutti", optional(skin(SkinType.GRASSA, winter.minusDays(40)) { copy(cure = SkinCure(Active.BENZOILE, winter.minusDays(20))) }))
    }

    // ---- Il trattamento

    @Test fun `il trattamento segue la pelle`() {
        fun of(type: SkinType, vararg needs: SkinNeed, sensitive: Boolean = false) = Skin.suggest(SkinSettings(type = type, needs = needs.toSet(), sensitive = sensitive))
        assertEquals(Active.BENZOILE, of(SkinType.GRASSA, SkinNeed.BRUFOLI)); assertEquals(Active.BENZOILE, of(SkinType.MISTA, SkinNeed.BRUFOLI))
        assertEquals("pelle che si arrossa: quello che irrita meno", Active.AZELAICO, of(SkinType.MISTA, SkinNeed.BRUFOLI, SkinNeed.SECCHEZZA))
        assertEquals(Active.AZELAICO, of(SkinType.SECCA, SkinNeed.BRUFOLI)); assertEquals(Active.AZELAICO, of(SkinType.GRASSA, SkinNeed.BRUFOLI, sensitive = true))
        assertEquals(Active.AZELAICO, of(SkinType.NORMALE, SkinNeed.MACCHIE)); assertNull(of(SkinType.SECCA, SkinNeed.SECCHEZZA)); assertNull("chi sta bene non ha bisogno di altro", of(SkinType.NORMALE))
    }

    @Test fun `chi ha una cura o una malattia della pelle non riceve trattamenti`() {
        for (c in SkinCaution.entries - SkinCaution.ALLERGIE) {
            val d = skin(SkinType.GRASSA, winter.minusDays(60)) { copy(needs = setOf(SkinNeed.BRUFOLI), cautions = setOf(c), cure = SkinCure(Active.BENZOILE, winter.minusDays(30))) }
            assertNull("$c", Skin.suggest(d.skin)); assertNull("$c: anche se era già cominciato", Skin.stage(d, winter))
            assertTrue("$c", (0L..6L).none { i -> Skin.routine(d, winter.plusDays(i), sera).any { it.title == Active.BENZOILE.label } })
        }
        assertNotNull(Skin.suggest(SkinSettings(type = SkinType.GRASSA, needs = setOf(SkinNeed.BRUFOLI), cautions = setOf(SkinCaution.ALLERGIE))))
        assertTrue("la cura del medico ha il suo posto, ma non è obbligatoria", Skin.routine(skin { copy(cautions = setOf(SkinCaution.CURA)) }, winter, sera).single { it.step == SkinStep.TRATTAMENTO }.optional)
    }

    @Test fun `si comincia piano`() {
        val d = skin(SkinType.GRASSA, winter.minusDays(20)) { copy(cure = SkinCure(Active.BENZOILE, winter)) }
        fun tonight(from: Int, to: Int) = (from until to).count { (Skin.stage(d, winter.plusDays(it.toLong())) as? Skin.Stage.Going)?.tonight == true }
        assertEquals("la prima settimana solo sul braccio", 0, tonight(0, 7))
        assertEquals(7, (Skin.stage(d, winter) as Skin.Stage.Test).left); assertEquals(1, (Skin.stage(d, winter.plusDays(6)) as Skin.Stage.Test).left)
        assertTrue(d.steps(winter, mattina).contains(SkinStep.PROVA_MATTINA) && d.steps(winter, sera).contains(SkinStep.PROVA_SERA) && SkinStep.TRATTAMENTO !in d.steps(winter, sera))
        assertEquals("poi ogni tre sere", 5, tonight(7, 21)); assertEquals("poi a sere alterne", 7, tonight(21, 35)); assertEquals("poi ogni sera", 14, tonight(35, 49))
        val allergic = d.copy(skin = d.skin.copy(cautions = setOf(SkinCaution.ALLERGIE)))
        assertEquals("con le allergie la prova dura il doppio", 14, (Skin.stage(allergic, winter) as Skin.Stage.Test).left)
    }

    @Test fun `se irrita si ferma, se secca rallenta`() {
        val start = winter.minusDays(7)
        val d = skin(SkinType.GRASSA, winter.minusDays(30)) { copy(cure = SkinCure(Active.BENZOILE, start)) }
        val day = winter.plusDays(40)
        fun stage(date: LocalDate, vararg checks: SkinCheck) = Skin.stage(d.copy(skinChecks = checks.toList()), date)
        assertEquals(1, (stage(day) as Skin.Stage.Going).every)
        val burnt = SkinCheck(day, SkinFeel.BRUCIA)
        assertEquals(day.plusDays(7), (stage(day, burnt) as Skin.Stage.Rest).until); assertTrue(stage(day.plusDays(6), burnt) is Skin.Stage.Rest)
        (stage(day.plusDays(7), burnt) as Skin.Stage.Going).let { assertTrue("si riparte dal primo gradino", it.tonight && it.every == 3) }
        val dry = SkinCheck(day, SkinFeel.TIRA)
        (stage(day, dry) as Skin.Stage.Going).let { assertTrue("da ogni sera a sere alterne, saltando stasera", it.every == 2 && !it.tonight) }
        assertEquals(3, (stage(winter.plusDays(20), SkinCheck(winter.plusDays(20), SkinFeel.TIRA)) as Skin.Stage.Going).every)
        assertFalse("ancora rossa durante la pausa: si aspetta, non è una seconda volta", (stage(day.plusDays(3), burnt, SkinCheck(day.plusDays(3), SkinFeel.BRUCIA)) as Skin.Stage.Rest).again)
        val twice = arrayOf(burnt, SkinCheck(day.plusDays(20), SkinFeel.BRUCIA))
        assertTrue("due volte: non fa per te", (stage(day.plusDays(60), *twice) as Skin.Stage.Rest).again)
        assertTrue(Skin.verdict(d.copy(skinChecks = twice.toList()), day.plusDays(20))!!.contains("Smetti"))
        assertTrue("quello che è successo prima del trattamento non conta", (stage(day, SkinCheck(start.minusDays(3), SkinFeel.BRUCIA)) as Skin.Stage.Going).every == 1)
    }

    @Test fun `il risultato si giudica a dodici settimane`() {
        val d = skin(SkinType.GRASSA, winter.minusDays(30)) { copy(cure = SkinCure(Active.BENZOILE, winter.minusDays(7))) }
        assertFalse(Skin.judges(d, winter.plusDays(55))); assertTrue(Skin.judges(d, winter.plusDays(56)))
        fun verdict(days: Long, trend: SkinTrend) = Skin.verdict(d.skinCheck(SkinCheck(winter.plusDays(days), SkinFeel.CALMA, trend)), winter.plusDays(days))!!
        assertTrue(verdict(60, SkinTrend.UGUALE).startsWith("È presto")); assertTrue(verdict(84, SkinTrend.UGUALE).contains("dermatologo")); assertTrue(verdict(60, SkinTrend.PEGGIO).contains("dermatologo"))
        assertTrue(verdict(90, SkinTrend.MEGLIO).startsWith("Funziona"))
    }

    @Test fun `prima la base, e un controllo a settimana`() {
        assertEquals(14, Skin.wait(skin(), winter)); assertEquals(4, Skin.wait(skin(), winter.plusDays(10))); assertEquals(0, Skin.wait(skin(), winter.plusDays(40)))
        val d = skin()
        assertFalse(Skin.asks(d, winter.plusDays(6))); assertTrue(Skin.asks(d, winter.plusDays(7)))
        assertFalse(Skin.asks(d.skinCheck(SkinCheck(winter.plusDays(7), SkinFeel.CALMA)), winter.plusDays(13)))
        assertEquals("un controllo al giorno: vale l'ultimo", 1, d.skinCheck(SkinCheck(winter, SkinFeel.CALMA)).skinCheck(SkinCheck(winter, SkinFeel.TIRA)).skinChecks.size)
    }

    // ---- Quello che è stato fatto

    @Test fun `segnare e togliere`() {
        val all = skin().skinRoutine(winter, sera)
        assertEquals(Skin.routine(skin(), winter, sera).map { it.step }.toSet(), Skin.done(all, winter)); assertTrue(Skin.kept(all, winter, sera) && !Skin.kept(all, winter, mattina))
        val none = Skin.done(all, winter).fold(all) { d, s -> d.skinStep(winter, s, false) }
        assertTrue("un giorno vuoto non resta scritto", none.skinDone.isEmpty())
    }

    @Test fun `un giorno saltato non azzera niente`() {
        var d = skin(since = winter.minusDays(9))
        for (i in 0L..9L) if (i != 4L) d = d.skinStep(winter.minusDays(i), SkinStep.LAVA_SERA, true)
        Skin.kept(d, winter).let { assertEquals("9 0 10", "${it.evenings} ${it.mornings} ${it.days}") }
        assertEquals("si guardano solo gli ultimi trenta giorni", 30, Skin.kept(skin(since = winter.minusDays(200)), winter).days)
    }

    @Test fun `shampoo, lama e controllo dei nei`() {
        fun due(d: AppData, day: LocalDate = winter) = Skin.extras(d, day).filter { it.late }.map { it.extra }.toSet()
        val d = skin { copy(shave = Shave.LAMA) }
        assertEquals(setOf(SkinExtra.SHAMPOO, SkinExtra.NEI), due(d))
        val done = d.skinExtra(winter, SkinExtra.SHAMPOO).skinExtra(winter, SkinExtra.NEI)
        assertTrue(due(done).isEmpty()); assertEquals(setOf(SkinExtra.SHAMPOO), due(done, winter.plusDays(3))); assertTrue(SkinExtra.NEI in due(done, winter.plusDays(30)))
        val shaved = (0L..4L).fold(d) { all, i -> all.skinExtra(winter.plusDays(i * 2), SkinExtra.RASATURA) }
        assertEquals(5, Skin.shaves(shaved)); assertTrue(SkinExtra.LAMA in due(shaved, winter.plusDays(8)))
        val fresh = shaved.skinExtra(winter.plusDays(8), SkinExtra.LAMA)
        assertEquals(0, Skin.shaves(fresh)); assertFalse(SkinExtra.LAMA in due(fresh, winter.plusDays(8)))
        assertTrue("con la barba non c'è rasatura", Skin.extras(skin { copy(shave = Shave.BARBA) }, winter).none { it.extra == SkinExtra.RASATURA })
        assertEquals("segnarla due volte conta una volta", d.skinExtra(winter, SkinExtra.RASATURA), d.skinExtra(winter, SkinExtra.RASATURA).skinExtra(winter, SkinExtra.RASATURA))
        assertEquals(d, d.skinExtra(winter, SkinExtra.RASATURA).skinUnextra(winter, SkinExtra.RASATURA))
    }

    @Test fun `la forfora si cura quattro settimane e poi si tiene a bada`() {
        val d = skin { copy(dandruff = true, hair = Hair.SECCHI) }.skinExtra(winter, SkinExtra.FORFORA)
        fun late(days: Long, from: AppData = d) = Skin.extras(from, winter.plusDays(days)).single { it.extra == SkinExtra.FORFORA }.late
        assertFalse(late(2)); assertTrue("due volte a settimana", late(3))
        val later = d.skinExtra(winter.plusDays(28), SkinExtra.FORFORA)
        assertFalse(late(32, later)); assertTrue("poi una", late(35, later))
        assertFalse("vale anche come shampoo", Skin.extras(d, winter.plusDays(1)).single { it.extra == SkinExtra.SHAMPOO }.late)
    }

    // ---- Avvisi

    @Test fun `l'ora segue il sonno, se non è scelta a mano`() {
        assertEquals(LocalTime.of(7, 45) to LocalTime.of(22, 0), Skin.time(skin(), winter, mattina, rome) to Skin.time(skin(), winter, sera, rome))
        val sleeper = skin().copy(health = (0L..6L).map { DayHealth(winter.minusDays(it), woke = 6 * 60 + 30, bed = -30) })
        assertEquals(LocalTime.of(6, 50) to LocalTime.of(22, 45), Skin.time(sleeper, winter, mattina, rome) to Skin.time(sleeper, winter, sera, rome))
        val late = skin().copy(health = (0L..6L).map { DayHealth(winter.minusDays(it), woke = 14 * 60, bed = 150) })
        assertEquals("mai a ore assurde", LocalTime.of(12, 0) to LocalTime.of(23, 30), Skin.time(late, winter, mattina, rome) to Skin.time(late, winter, sera, rome))
        assertEquals(LocalTime.of(0, 30), Skin.time(skin { copy(evening = 30) }, winter, sera, rome))
    }

    @Test fun `un avviso per mezza giornata, e non a chi ha già fatto`() {
        val d = skin()
        fun next(d: AppData, now: LocalDateTime) = Skin.next(d, now, rome)
        assertEquals(winter.atTime(7, 45) to mattina, next(d, winter.atTime(6, 0))); assertEquals(winter.atTime(22, 0) to sera, next(d, winter.atTime(7, 45)))
        assertEquals("già fatta: si passa alla sera", winter.atTime(22, 0) to sera, next(d.skinRoutine(winter, mattina), winter.atTime(6, 0)))
        assertEquals(winter.plusDays(1).atTime(7, 45) to mattina, next(d.skinRoutine(winter, sera), winter.atTime(20, 0)))
        assertNull(next(skin { copy(on = false) }, winter.atTime(6, 0)))
        assertNull(Skin.call(d.skinStep(winter, SkinStep.LAVA_SERA, true), winter, sera))
        assertEquals("Detergente, crema e labbra.", Skin.call(d, winter, sera)!!.text)
    }

    @Test fun `a chi salta si parla di meno`() {
        val d = skin(since = winter.minusDays(20)).skinRoutine(winter.minusDays(1), sera)
        fun call(days: Long) = Skin.call(d, winter.plusDays(days), sera)
        assertTrue(listOf(0L, 1L, 2L).all { call(it)?.title == "Prima di dormire, il viso" })
        assertEquals("Riparti da una cosa sola", call(3)?.title); assertNull(call(4)); assertNull(call(5)); assertNotNull(call(6))
    }

    @Test fun `il momento da mostrare cambia a metà giornata`() {
        assertEquals(listOf(sera, mattina, mattina, sera, sera), listOf(1, 7, 13, 16, 23).map { Skin.now(skin(), winter.atTime(it, 0), rome) })
        assertEquals("chi va a letto dopo mezzanotte", listOf(mattina, sera), listOf(15, 18).map { Skin.now(skin { copy(evening = 45) }, winter.atTime(it, 0), rome) })
    }

    @Test fun `dopo mezzanotte vale ancora la sera di prima`() {
        assertEquals(listOf(winter.minusDays(1), winter.minusDays(1), winter), listOf(winter.atTime(0, 20), winter.atTime(3, 59), winter.atTime(4, 0)).map(Skin::day))
        val owl = skin(since = winter.minusDays(5)) { copy(evening = 45) }
        assertEquals("l'avviso della sera arriva dopo mezzanotte", winter.plusDays(1).atTime(0, 45) to sera, Skin.next(owl, winter.atTime(9, 0), rome))
        assertEquals(winter.atTime(0, 45) to sera, Skin.next(owl, winter.atTime(0, 10), rome))
        assertEquals("già fatta alle undici: niente avviso", winter.atTime(7, 45) to mattina, Skin.next(owl.skinRoutine(winter.minusDays(1), sera), winter.atTime(0, 10), rome))
    }

    @Test fun `il riepilogo del lunedì racconta anche la pelle`() {
        val monday = LocalDate.of(2026, 12, 14)
        val start = monday.minusDays(3).atTime(18, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val trained = AppData(sessions = listOf(SessionRecord(monday.minusDays(3), start, start + 20 * 60_000L, true, worked = 600)))
        val d = trained.copy(skin = SkinSettings(type = SkinType.NORMALE, since = monday.minusDays(30))).skinRoutine(monday.minusDays(1), sera).skinRoutine(monday.minusDays(2), sera)
        assertTrue(Reminders.message(d, monday, NudgeKind.RIEPILOGO)!!.text.endsWith("Pelle: 2 sere su 7.")); assertFalse(Reminders.message(trained, monday, NudgeKind.RIEPILOGO)!!.text.contains("Pelle"))
    }

    // ---- Dati

    @Test fun `si salva e si rilegge, e un file di prima va ancora bene`() {
        val d = skin(SkinType.MISTA) { copy(needs = setOf(SkinNeed.BRUFOLI), cautions = setOf(SkinCaution.ALLERGIE), cure = SkinCure(Active.AZELAICO, winter), morning = 420) }
            .skinRoutine(winter, sera).skinCheck(SkinCheck(winter, SkinFeel.TIRA)).skinExtra(winter, SkinExtra.SHAMPOO)
        assertEquals(d, AppData.fromJson(d.toJson()))
        assertEquals(SkinSettings(), AppData.fromJson("""{"version":2,"history":[],"sessions":[]}""").skin)
        val odd = d.toJson().replace("\"LAVA_SERA\"", "\"ALTRO\"").replace("\"morning\":420", "\"morning\":9000")
        AppData.read(odd).let { assertEquals(1, it.lost); assertEquals(d.skinEvents, it.data.skinEvents); assertNull(it.data.skin.morning) }
    }

    // ---- La guida

    @Test fun `la guida segue la pelle e non promette niente sui nei`() {
        fun words(s: SkinSettings) = SkinGuide.labels(s).flatMap { it.seek + it.avoid }.joinToString()
        assertTrue(words(SkinSettings(type = SkinType.SECCA, sensitive = true)).contains("Parfum")); assertFalse(words(SkinSettings(type = SkinType.GRASSA)).contains("Parfum"))
        assertTrue(words(SkinSettings(type = SkinType.GRASSA, dandruff = true)).contains("ketoconazolo"))
        assertTrue(SkinExtra.entries.all { SkinGuide.how(it, SkinSettings(type = SkinType.MISTA)).isNotEmpty() })
        assertTrue(SkinGuide.how(SkinExtra.NEI, SkinSettings()).any { it.contains("Fulcro non può dirti") })
        assertTrue(SkinGuide.alarms.first().title.contains("112")); assertTrue(SkinGuide.sources.all { it.url.startsWith("https://") })
    }

    @Test fun `un tocco sbagliato si annulla e il trattamento riprende da dov'era`() {
        val day = winter.plusDays(60)
        val d = skin { copy(needs = setOf(SkinNeed.BRUFOLI), cure = SkinCure(Active.AZELAICO, winter)) }.skinCheck(SkinCheck(winter.plusDays(30), SkinFeel.CALMA))
        val wrong = d.skinCheck(SkinCheck(day, SkinFeel.BRUCIA))
        assertTrue(Skin.stage(wrong, day) is Skin.Stage.Rest)
        assertEquals(d, wrong.skinUncheck(day))
        assertTrue(Skin.stage(wrong.skinUncheck(day), day) is Skin.Stage.Going)
    }
}
