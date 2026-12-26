@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package io.github.hackerinotrollerino.fulcro.ui

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.clearAndSetSemantics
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
import androidx.compose.runtime.saveable.rememberSaveable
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
    KeepAwake()
    var answers by rememberSaveable { mutableStateOf(emptyMap<Area, Int>()) }
    var index by rememberSaveable { mutableIntStateOf(0) }
    var leaving by remember { mutableStateOf(false) }
    val step = SelfTest.steps.getOrNull(index)
    BackHandler { if (index > 0) index-- else onClose() }
    if (step == null) return Result(answers) { onDone(answers) }
    fun go(result: Map<Area, Int>) { answers = result; index++ }
    var seconds by remember(index) { mutableStateOf<Int?>(null) }
    /** Quando è partito il cronometro; manca se è fermo. */
    var from by remember(index) { mutableStateOf<Long?>(null) }
    val suggested = seconds?.let(step::suggested)
    val progress by animateFloatAsState((index + 1f) / SelfTest.steps.size, MaterialTheme.motionScheme.slowSpatialSpec(), label = "avanzamento")
    StagePane(0.4f, MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.colorScheme.onSurface, stage = {
        StageView(Catalog.get(step.exerciseId), Modifier.fillMaxSize(), covered = covered(56.dp, 40.dp))
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            StageButton(Segni.Indietro, if (index > 0) "Prova precedente" else "Esci dal test") { if (index > 0) index-- else onClose() }
            Surface(Modifier.weight(1f).clearAndSetSemantics { contentDescription = "Prova ${index + 1} di ${SelfTest.steps.size}" }, CircleShape, MaterialTheme.colorScheme.surfaceBright.copy(alpha = 0.92f)) {
                Row(Modifier.height(44.dp).padding(horizontal = 18.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    LinearWavyProgressIndicator({ progress }, Modifier.weight(1f))
                    Text("${index + 1} di ${SelfTest.steps.size}", style = MaterialTheme.typography.labelLargeEmphasized)
                }
            }
            StageButton(Segni.Chiudi, "Chiudi il test") { if (answers.isEmpty()) onClose() else leaving = true }
        }
    }) {
        Column(Modifier.arrive(index), Arrangement.spacedBy(16.dp)) {
            Column(Modifier.padding(horizontal = 8.dp), Arrangement.spacedBy(8.dp)) {
                Text(step.title, style = MaterialTheme.typography.headlineLargeEmphasized)
                Text(step.how, style = MaterialTheme.typography.bodyLarge)
            }
            if (step.timed) key(index) { Stopwatch(from, seconds, { from = SystemClock.elapsedRealtime(); seconds = null }) { from = null; seconds = it } }
            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                step.answers.forEachIndexed { i, a ->
                    val on = a == suggested || (suggested == null && answers[step.area] == a.score)
                    SegmentedListItem(selected = on, onClick = { go(answers + (step.area to a.score)) }, shapes = ListItemDefaults.segmentedShapes(i, step.answers.size), trailingContent = { if (on) Icon(Segni.Fatto, null) },
                        colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceBright, selectedContainerColor = MaterialTheme.colorScheme.primaryContainer)) {
                        Text(a.label, Modifier.padding(vertical = 6.dp), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            TextButton({ go(answers - step.area) }, Modifier.align(Alignment.CenterHorizontally)) { Text("Salta questa prova") }
        }
    }
    // In plank un tasto piccolo si prende male: mentre il tempo corre, qualunque punto dello schermo lo ferma.
    from?.let { start ->
        Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Ferma") {
            // Un doppio tocco su «Avvia» non deve fermarlo subito.
            val ms = SystemClock.elapsedRealtime() - start
            if (ms > 700) { from = null; seconds = (ms / 1000).toInt() }
        }.semantics { contentDescription = "Cronometro avviato. Tocca per fermarlo." })
    }
    if (leaving) AlertDialog({ leaving = false }, title = { Text("Lasci il test?") }, text = { Text("Le risposte date finora vanno perse. Lo ritrovi nel Profilo.") },
        confirmButton = { TextButton({ leaving = false; onClose() }) { Text("Lascia") } }, dismissButton = { TextButton({ leaving = false }) { Text("Continua il test") } })
}

/** Cronometro: quando si ferma dice i secondi, e la risposta giusta si accende da sola. */
@Composable
private fun Stopwatch(from: Long?, last: Int?, onStart: () -> Unit, onStop: (Int) -> Unit) {
    var running by remember { mutableIntStateOf(0) }
    LaunchedEffect(from) { from?.let { while (true) { running = ((SystemClock.elapsedRealtime() - it) / 1000).toInt(); delay(100) } } }
    val seconds = if (from != null) running else last ?: 0
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Text("%d:%02d".format(seconds / 60, seconds % 60), Modifier.weight(1f), style = figures(56), maxLines = 1)
        BigButton(if (from != null) "Ferma" else if (seconds > 0) "Riparti" else "Avvia", icon = if (from != null) Segni.Fatto else Segni.Cronometro) {
            if (from == null) { running = 0; onStart() } else onStop(((SystemClock.elapsedRealtime() - from) / 1000).toInt())
        }
    }
}

@Composable
private fun Result(answers: Map<Area, Int>, onDone: () -> Unit) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer).statusBarsPadding().navigationBarsPadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(Margine).arrive(Unit), Arrangement.spacedBy(16.dp)) {
            Text("Il tuo punto di partenza", Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.headlineLargeEmphasized)
            Text(answers.minByOrNull { it.value }?.takeIf { it.value < 90 }?.let { "La precedenza va all'area più debole: ${it.key.label.lowercase()}. Le sessioni partono dalla variante giusta per ogni area e salgono quando diventa facile." }
                ?: "Le sessioni partono dalla variante giusta per ogni area e salgono quando diventa facile.", Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.bodyLarge)
            Panel {
                for (s in SelfTest.steps) {
                    val v = answers[s.area]
                    ScoreBar(s.area.label, v ?: 0, null, shown = when { v == null -> "Saltata"; v >= 75 -> "Forte"; v >= 40 -> "A metà strada"; else -> "Da costruire" })
                }
            }
            Spacer(Modifier.height(4.dp))
        }
        BigButton("Vedi la sessione di oggi", Modifier.fillMaxWidth().padding(Margine, 8.dp, Margine, 16.dp), onClick = onDone)
    }
}
