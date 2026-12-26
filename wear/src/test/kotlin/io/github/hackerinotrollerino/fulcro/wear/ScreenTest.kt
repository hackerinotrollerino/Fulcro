package io.github.hackerinotrollerino.fulcro.wear

import android.app.Application
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import io.github.hackerinotrollerino.fulcro.core.Drink
import io.github.hackerinotrollerino.fulcro.core.Phase
import io.github.hackerinotrollerino.fulcro.core.Water
import io.github.hackerinotrollerino.fulcro.core.WaterPlan
import io.github.hackerinotrollerino.fulcro.core.WatchView
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Le schermate del polso su ogni misura d'orologio e con il testo ingrandito: quello che serve in emergenza deve esserci sempre, e per intero. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class ScreenTest(private val px: Int, private val scale: Float) {
    private val compose = createComposeRule()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() {
            RuntimeEnvironment.setQualifiers("w${px / 2}dp-h${px / 2}dp-round-watch-xhdpi")
            RuntimeEnvironment.setFontScale(scale)
        }
    }).around(compose)

    private val set = WatchView(Phase.PRONTO, "Affondi all'indietro alternati", "Serie 2 di 3, 12 ripetizioni per lato", "Inizia", limit = 150)
    private val phases = listOf(
        set, set.copy(phase = Phase.SERIE, action = "Fatto"), set.copy(phase = Phase.SERIE, title = "Plank", detail = "Tieni", action = "Fatto", remainingMs = 37_000, totalMs = 40_000),
        set.copy(phase = Phase.RECUPERO, detail = "Bevi un sorso", action = "Pronto", remainingMs = 75_000, totalMs = 90_000), set.copy(phase = Phase.FERMO, detail = "Siediti e respira", action = "Riprendi"),
    )

    private fun texts(): List<SemanticsNode> = compose.onRoot(useUnmergedTree = true).fetchSemanticsNode().let { root ->
        fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap(::all)
        all(root).filter { it.config.getOrNull(SemanticsProperties.Text) != null }
    }

    private fun layout(n: SemanticsNode) = mutableListOf<TextLayoutResult>().also { n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(it) }.single()

    /** Ogni scritta si legge fino in fondo, dentro lo schermo; [but] sono quelle che scorrono da sole, [scrolls] se scorre tutta la schermata. */
    private fun whole(but: Set<String> = emptySet(), scrolls: Boolean = false) {
        for (n in texts()) {
            val text = n.config[SemanticsProperties.Text].joinToString("")
            if (text in but) continue
            val layout = layout(n)
            assertTrue("«$text» tagliato a $px px, testo $scale", !layout.didOverflowWidth && !layout.didOverflowHeight && (0 until layout.lineCount).none { layout.isLineEllipsized(it) })
            val shown = n.boundsInRoot
            assertTrue("«$text» esce dal suo spazio a $px px, testo $scale: ${shown.height} di ${layout.size.height}", scrolls || shown.height >= layout.size.height - 1)
        }
    }

    /** Per guardarle con gli occhi: `-Pfulcro.schermate=cartella`. */
    private fun shot(name: String) {
        val dir = System.getProperty("fulcro.schermate") ?: return
        val image = compose.onRoot().captureToImage().asAndroidBitmap()
        File(dir).mkdirs()
        File(dir, "$name-$px-$scale.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private var state by mutableStateOf(WatchState(running = true, bpm = 128, bpmAt = 1_000, viewAt = 1_000))

    /** Mostra la sessione due secondi dopo l'ultimo battito e l'ultima notizia dal telefono, o a [now]. */
    private fun training(now: Long = 2_000) = compose.setContent { WatchTheme { Training(state, now, { }, { }) } }
    private fun set(new: WatchState) { state = new; compose.waitForIdle() }

    @Test fun `Non sto bene si vede e si tocca in ogni fase`() {
        training()
        for (view in phases) for (problem in listOf(null, "Chiudi l'altro allenamento")) {
            set(state.copy(view = view, problem = problem))
            shot("${view.phase}${if (view.totalMs != null) "-tempo" else ""}${if (problem != null) "-occupato" else ""}")
            val button = compose.onNode(hasText("Non sto bene") and hasClickAction()).fetchSemanticsNode()
            assertTrue("${view.phase} a $px px, testo $scale: alto ${button.size.height}", button.size.height >= 63)
            compose.onNodeWithText(view.detail).assertExists()
            whole(but = setOf(view.title))
        }
    }

    @Test fun `in emergenza il 112 si legge per intero`() {
        training()
        set(state.copy(view = phases.first(), symptom = true))
        shot("emergenza")
        compose.onNodeWithText("Chiama il 112", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("Chiudi", useUnmergedTree = true).assertExists()
        whole()
    }

    @Test fun `un battito vecchio non si mostra, e un allarme senza battito lo dice`() {
        training(now = 1_000 + WatchState.FRESH)
        set(state.copy(view = phases.first(), viewAt = 15_000, alarm = true))
        compose.onNodeWithText("--").assertExists()
        set(state.copy(lost = true))
        shot("perso")
        compose.onNodeWithText("Battito perso, fermati un momento").assertExists()
        whole()
        compose.onNodeWithText("Ho capito").assertDoesNotExist()
    }

    @Test fun `con il telefono lontano l'allarme si può far tacere`() {
        training(now = 60_000)
        set(state.copy(view = phases.last(), alarm = true, bpmAt = 59_000))
        shot("lontano")
        compose.onNodeWithText("Ho capito", useUnmergedTree = true).assertExists()
        whole()
        set(state.copy(alarm = false, heard = true))
        compose.onNodeWithText("Fermati e siediti").assertDoesNotExist()
        compose.onNodeWithText("Telefono scollegato").assertExists()
    }

    @Test fun `anche in ambiente il numero scade`() {
        val long = SystemClock.elapsedRealtime() - WatchState.FRESH
        compose.setContent { WatchTheme { Dim(state, 0) } }
        set(WatchState(running = true, bpm = 150, bpmAt = long + WatchState.FRESH, view = phases.first()))
        compose.onNodeWithText("150").assertExists()
        set(state.copy(bpmAt = long - 1))
        compose.onNodeWithText("150").assertDoesNotExist()
        compose.onNodeWithText("--").assertExists()
    }

    @Test fun `quanti bicchieri mancano si legge fino in fondo`() {
        val day = LocalDate.of(2026, 12, 1)
        val now = day.atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val plan = WaterPlan(true, day, 2000, 2000, 250, 8 * 60, 22 * 60, listOf(Drink(now - 600_000, 500)))
        assertEquals("A buon ritmo: mancano 6 bicchieri", plan.mood(now))
        compose.setContent { WatchTheme { Column(Modifier.background(Color.Black).verticalScroll(rememberScrollState())) { Today(plan, now, 500, 2000, (px / 2).dp) { }; Column(Modifier.padding(horizontal = 24.dp)) { Doses(250) { }; ChangeGlass(250) { } } } } }
        compose.waitForIdle()
        shot("acqua")
        whole(scrolls = true)
        compose.onNodeWithText("Cambia bicchiere").performScrollTo()
        shot("acqua-altro")
        assertTrue("I numeri vanno a capo", texts().filter { it.config[SemanticsProperties.Text].joinToString("") in setOf("150", "330", "500") }.also { assertEquals(3, it.size) }.all { layout(it).lineCount == 1 })
    }

    @Test fun `il bicchiere si sceglie con un tocco, e quello attuale c'è anche se è insolito`() {
        var glass by mutableStateOf(1000)
        var open by mutableStateOf(0)
        val picked = mutableListOf<Int>()
        compose.setContent { WatchTheme { if (open == 0) ChangeGlass(glass) { open++ } else key(glass) { Box(Modifier.background(Color.Black)) { Glasses(glass) { picked += it } } } } }
        whole()
        compose.onNodeWithText("Cambia bicchiere").performClick()
        val chosen = SemanticsMatcher.expectValue(SemanticsProperties.Selected, true)
        for (now in listOf(1000, 275, 250)) {
            glass = now
            compose.waitForIdle()
            shot("bicchieri-$now")
            whole(scrolls = true)
            compose.onNode(chosen).assert(hasContentDescription(Water.amount(now)))
            picked.clear()
            for (ml in Water.glasses(now)) {
                val button = compose.onNode(hasContentDescription(Water.amount(ml)) and hasClickAction()).performScrollTo()
                val size = button.fetchSemanticsNode().size
                assertTrue("$ml a $px px, testo $scale: $size", size.width >= 96 && size.height >= 96)
                button.performClick()
            }
            assertEquals(Water.glasses(now), picked)
            shot("bicchieri-$now-fondo")
        }
    }

    companion object {
        @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "{0} px, testo {1}")
        fun sizes() = listOf(384, 408, 454).flatMap { px -> listOf(1f, 1.24f).map { arrayOf<Any>(px, it) } }
    }
}
