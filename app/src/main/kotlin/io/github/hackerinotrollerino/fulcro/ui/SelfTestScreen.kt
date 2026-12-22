package io.github.hackerinotrollerino.fulcro.ui

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.hackerinotrollerino.fulcro.core.Area
import io.github.hackerinotrollerino.fulcro.core.Catalog
import io.github.hackerinotrollerino.fulcro.core.SelfTest
import io.github.hackerinotrollerino.fulcro.core.TestAnswer
import kotlinx.coroutines.delay

@Composable
fun SelfTestScreen(onClose: () -> Unit, onDone: (Map<Area, Int>) -> Unit) {
    var answers by remember { mutableStateOf(emptyMap<Area, Int>()) }
    var index by remember { mutableIntStateOf(0) }
    val step = SelfTest.steps.getOrNull(index)
    BackHandler { if (index > 0) index-- else onClose() }
    if (step == null) return Result(answers) { onDone(answers) }
    fun go(result: Map<Area, Int>) { answers = result; index++ }
    var seconds by remember(index) { mutableStateOf<Int?>(null) }
    val suggested = seconds?.let(step::suggested)
    DarkStatusIcons()
    StagePane(0.4f, MaterialTheme.colorScheme.background, stage = {
        StageView(Catalog.get(step.exerciseId), Modifier.fillMaxSize(), covered = covered(24.dp, 34.dp))
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(12.dp), Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp).semantics { contentDescription = "Prova ${index + 1} di ${SelfTest.steps.size}" }, Arrangement.spacedBy(3.dp)) {
                for (i in SelfTest.steps.indices) Box(Modifier.weight(1f).height(8.dp).clip(CircleShape).background(if (i <= index) Color(0xFFE0561A) else Color(0x4010272D)))
            }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                StageButton(Segni.Indietro, if (index > 0) "Prova precedente" else "Esci dal test") { if (index > 0) index-- else onClose() }
                StageButton(Segni.Chiudi, "Chiudi il test", onClick = onClose)
            }
        }
    }) {
        Column(Modifier.arrive(index), Arrangement.spacedBy(12.dp)) {
            ScreenTitle(step.title)
            Text(step.how, style = MaterialTheme.typography.bodyLarge)
            if (step.timed) key(index) { Stopwatch { seconds = it } }
            step.answers.forEach { a -> Answer(a, a == suggested || (suggested == null && answers[step.area] == a.score)) { go(answers + (step.area to a.score)) } }
            TextButton({ go(answers - step.area) }, Modifier.align(Alignment.CenterHorizontally)) { Text("Salta questa prova") }
        }
    }
}

@Composable
private fun Answer(a: TestAnswer, on: Boolean, onClick: () -> Unit) = Box(
    Modifier.fillMaxWidth().heightIn(min = 58.dp).clip(RoundedCornerShape(16.dp))
        .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLow)
        .border(1.dp, if (on) Color.Transparent else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
        .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 18.dp, vertical = 12.dp), Alignment.CenterStart,
) { Text(a.label, style = MaterialTheme.typography.titleMedium, color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface) }

/** Cronometro: quando si ferma dice i secondi, e la risposta giusta si accende da sola. */
@Composable
private fun Stopwatch(onStop: (Int?) -> Unit) {
    var from by remember { mutableStateOf<Long?>(null) }
    var seconds by remember { mutableIntStateOf(0) }
    LaunchedEffect(from) { from?.let { while (true) { seconds = ((SystemClock.elapsedRealtime() - it) / 1000).toInt(); delay(100) } } }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Text("%d:%02d".format(seconds / 60, seconds % 60), Modifier.weight(1f), style = MaterialTheme.typography.displaySmall)
        SoftButton(if (from != null) "Ferma" else if (seconds > 0) "Riparti da zero" else "Avvia il cronometro") {
            if (from == null) { from = SystemClock.elapsedRealtime(); onStop(null) } else { from = null; onStop(seconds) }
        }
    }
}

@Composable
private fun Result(answers: Map<Area, Int>, onDone: () -> Unit) {
    DarkStatusIcons(false)
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(Margine).arrive(Unit), Arrangement.spacedBy(16.dp)) {
            ScreenTitle("Il tuo punto di partenza")
            Note(answers.minByOrNull { it.value }?.takeIf { it.value < 90 }?.let { "La precedenza va all'area più debole: ${it.key.label.lowercase()}. Le sessioni partono dalla variante giusta per ogni area e salgono quando diventa facile." }
                ?: "Le sessioni partono dalla variante giusta per ogni area e salgono quando diventa facile.")
            Panel {
                for (s in SelfTest.steps) {
                    val v = answers[s.area]
                    ScoreBar(s.area.label, v ?: 0, null, shown = when { v == null -> "Saltata"; v >= 75 -> "Forte"; v >= 40 -> "A metà strada"; else -> "Da costruire" })
                }
            }
            Spacer(Modifier.height(4.dp))
        }
        MainButton("Vedi la sessione di oggi", Modifier.padding(Margine, 8.dp, Margine, 16.dp), onClick = onDone)
    }
}
