package io.github.hackerinotrollerino.fulcro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import io.github.hackerinotrollerino.fulcro.AppModel
import io.github.hackerinotrollerino.fulcro.core.Area
import io.github.hackerinotrollerino.fulcro.core.Catalog
import io.github.hackerinotrollerino.fulcro.core.Dose
import io.github.hackerinotrollerino.fulcro.core.Effort
import io.github.hackerinotrollerino.fulcro.core.Exercise
import io.github.hackerinotrollerino.fulcro.core.Feel

// ---- Catalogo

@Composable
fun ExerciseList(padding: PaddingValues, onOpen: (Exercise) -> Unit) {
    var only by rememberSaveable { mutableStateOf<Area?>(null) }
    val grid = rememberLazyGridState()
    var shown by rememberSaveable { mutableStateOf<Area?>(null) }
    LaunchedEffect(only) { if (only != shown) { shown = only; grid.scrollToItem(0) } }
    Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
        ScreenTitle("Esercizi", Modifier.padding(start = Margine, end = Margine, top = 16.dp, bottom = 8.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Margine, vertical = 4.dp), Arrangement.spacedBy(8.dp)) {
            Pill("Tutti", only == null) { only = null }
            Area.entries.forEach { a -> Pill(a.label, only == a) { only = if (only == a) null else a } }
        }
        LazyVerticalGrid(GridCells.Adaptive(156.dp), Modifier.fillMaxSize(), grid, PaddingValues(Margine, 4.dp, Margine, padding.calculateBottomPadding() + 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            for (area in Area.entries) {
                if (only != null && only != area) continue
                if (only == null) item(area.name, { GridItemSpan(maxLineSpan) }) { Heading(area.label, Modifier.padding(top = 8.dp)) }
                items(Catalog.all.filter { it.area == area }, { it.id }) { e -> ExerciseCard(e, Modifier.animateItem()) { onOpen(e) } }
            }
        }
    }
}

@Composable
private fun Pill(text: String, on: Boolean, onClick: () -> Unit) = Box(
    Modifier.heightIn(min = 44.dp).clip(CircleShape).background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerLow)
        .selectable(on, role = Role.Tab, onClick = onClick).padding(horizontal = 16.dp), Alignment.Center,
) { Text(text, style = MaterialTheme.typography.labelLarge, color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface) }

@Composable
private fun ExerciseCard(e: Exercise, modifier: Modifier, onClick: () -> Unit) =
    Column(modifier.clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button, onClick = onClick), Arrangement.spacedBy(8.dp)) {
        Thumbnail(e, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(20.dp)))
        Row(Modifier.padding(start = 4.dp, end = 4.dp, bottom = 4.dp), Arrangement.spacedBy(8.dp)) {
            Text(e.name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Level(e.effort)
        }
    }

@Composable
fun Level(effort: Effort, modifier: Modifier = Modifier) =
    Notches(effort.ordinal + 1, Effort.entries.size, MaterialTheme.colorScheme.onTertiaryContainer, modifier.semantics { contentDescription = "Sforzo: ${effort.label.lowercase()}" })

// ---- Scheda

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExerciseDetail(e: Exercise, model: AppModel, onOpen: (Exercise) -> Unit, onBack: () -> Unit) {
    var paused by remember(e.id) { mutableStateOf(false) }
    var slow by remember(e.id) { mutableStateOf(false) }
    val stage = LocalStage.current.value
    DarkStatusIcons()
    StagePane(0.46f, MaterialTheme.colorScheme.background, stage = {
        StageView(e, Modifier.fillMaxSize(), !paused, if (slow) 0.4f else 1f, covered(0.dp, 88.dp)) { model.hide(GIRA) }
        StageButton(Segni.Indietro, "Indietro", Modifier.statusBarsPadding().padding(12.dp), onClick = onBack)
        if (GIRA !in model.data.hidden) StageLabel(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 40.dp)) {
            Icon(Segni.Gira, null, Modifier.size(18.dp)); Text("Trascina per girare", style = MaterialTheme.typography.labelMedium)
        }
        Row(Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 40.dp), Arrangement.spacedBy(8.dp)) {
            StageButton(Segni.Vista, "Vista iniziale", onClick = stage::resetView)
            Box(Modifier.size(48.dp).clip(CircleShape).background(if (slow) Color(0xFF10272D) else Color(0xE8FFFFFF)).clickable(role = Role.Button) { slow = !slow }
                .semantics { contentDescription = if (slow) "Velocità normale" else "Rallenta" }, Alignment.Center) {
                Text("½×", style = MaterialTheme.typography.titleSmall, color = if (slow) Color.White else Color(0xFF10272D))
            }
            StageButton(if (paused) Segni.Avvia else Segni.Pausa, if (paused) "Riprendi" else "Ferma l'animazione", on = paused) { paused = !paused }
        }
    }) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ScreenTitle(e.name)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Level(e.effort)
                Note("${e.effort.label}. ${e.dose.range()}.")
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                e.primary.forEach { MuscleKey(it.label, Color(0xFFE85C17)) }
                e.secondary.forEach { MuscleKey(it.label, Color(0xFFF0A857)) }
            }
        }
        Panel {
            Heading("Come si fa")
            e.steps.forEachIndexed { i, step -> Numbered(i + 1, step) }
            Divider()
            Labelled("Respiro", e.breathing)
        }
        Panel {
            Heading("Da evitare")
            e.mistakes.forEach { m ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Segni.Chiudi, null, Modifier.padding(top = 3.dp).size(18.dp), tint = MaterialTheme.colorScheme.error)
                    Text(m, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        val last = model.data.lastTime(e.id)
        if (last.isNotEmpty()) Panel {
            Heading("L'ultima volta")
            Text(last.joinToString(", ") { "${it.done}" } + if (e.dose is Dose.Seconds) " secondi" else if (last.size == 1) " ripetizioni" else " ripetizioni nelle ${last.size} serie", style = MaterialTheme.typography.bodyLarge)
            Note(listOfNotNull(last.last().date.format(shortDay), last.mapNotNull { it.rpe }.maxOrNull()?.let { rpe -> Feel.entries.firstOrNull { it.rpe == rpe }?.label?.lowercase() }).joinToString(", "))
        }
        if (e.gear.isNotEmpty()) Panel { Labelled("Ti serve", e.gear.map { it.label.lowercase() }.sentence()) }
        val easier = e.easier?.let(Catalog::find)
        val harder = Catalog.all.filter { it.easier == e.id }
        if (easier != null || harder.isNotEmpty()) Panel {
            Heading("Varianti")
            easier?.let { SettingRow(it.name, "Più facile", onClick = { onOpen(it) }) }
            harder.forEach { SettingRow(it.name, "Più difficile", onClick = { onOpen(it) }) }
        }
    }
}

private const val GIRA = "gira"

private fun Dose.range() = "Da $min a ${label(max, true)}"

@Composable
fun Numbered(number: Int, text: String) = Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Text("$number", Modifier.width(18.dp).alignByBaseline(), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onTertiaryContainer)
    Text(text, Modifier.alignByBaseline(), style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun Labelled(label: String, text: String) = Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text(label, style = MaterialTheme.typography.titleMedium)
    Text(text, style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun MuscleKey(label: String, color: Color) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Box(Modifier.size(10.dp).clip(CircleShape).background(color))
    Text(label, style = MaterialTheme.typography.labelLarge)
}
