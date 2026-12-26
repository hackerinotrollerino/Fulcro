@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package io.github.hackerinotrollerino.fulcro.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import io.github.hackerinotrollerino.fulcro.AppModel
import io.github.hackerinotrollerino.fulcro.core.Anatomy
import io.github.hackerinotrollerino.fulcro.core.Area
import io.github.hackerinotrollerino.fulcro.core.Box as Zone
import io.github.hackerinotrollerino.fulcro.core.Catalog
import io.github.hackerinotrollerino.fulcro.core.Dose
import io.github.hackerinotrollerino.fulcro.core.Drive
import io.github.hackerinotrollerino.fulcro.core.Exercise
import io.github.hackerinotrollerino.fulcro.core.Feel
import io.github.hackerinotrollerino.fulcro.core.Guides
import io.github.hackerinotrollerino.fulcro.core.Plan
import io.github.hackerinotrollerino.fulcro.core.Role

// ---- Catalogo

@Composable
fun ExerciseList(padding: PaddingValues, onOpen: (Exercise) -> Unit) {
    var only by rememberSaveable { mutableStateOf<Area?>(null) }
    var shown by rememberSaveable { mutableStateOf<Area?>(null) }
    val grid = rememberLazyGridState()
    LaunchedEffect(only) { if (only != shown) { shown = only; grid.scrollToItem(0) } }
    val bar = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer).nestedScroll(bar.nestedScrollConnection)) {
        PageBar("Esercizi", null, bar)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Margine), Arrangement.spacedBy(8.dp)) {
            Filter("Tutti", only == null) { only = null }
            Area.entries.forEach { a -> Filter(a.label, only == a) { only = if (only == a) null else a } }
        }
        LazyVerticalGrid(GridCells.Adaptive(156.dp), Modifier.fillMaxSize(), grid, PaddingValues(Margine, 8.dp, Margine, padding.calculateBottomPadding() + 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for (area in Area.entries) {
                if (only != null && only != area) continue
                if (only == null) item(area.name, { GridItemSpan(maxLineSpan) }) {
                    Text(area.label, Modifier.padding(start = 8.dp, top = 12.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                }
                items(Catalog.all.filter { it.area == area }, { it.id }) { e -> ExerciseCard(e, Modifier.animateItem()) { onOpen(e) } }
            }
        }
    }
}

@Composable
private fun Filter(text: String, on: Boolean, onClick: () -> Unit) =
    FilterChip(on, onClick, { Text(text) }, leadingIcon = if (on) ({ Icon(Segni.Fatto, null, Modifier.size(18.dp)) }) else null, shape = CircleShape)

@Composable
private fun ExerciseCard(e: Exercise, modifier: Modifier, onClick: () -> Unit) = Surface(onClick, modifier, shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceBright) {
    Column {
        Thumbnail(e, Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(28.dp)))
        Column(Modifier.padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 14.dp)) {
            Text(e.name, style = MaterialTheme.typography.titleMedium, minLines = 1)
            Note(e.effort.label)
        }
    }
}

// ---- Scheda

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExerciseDetail(e: Exercise, model: AppModel, onOpen: (Exercise) -> Unit, onBack: () -> Unit) {
    var slow by remember(e.id) { mutableStateOf(false) }
    var tab by rememberSaveable(e.id) { mutableStateOf(Tab.COME) }
    val muscles = tab == Tab.MUSCOLI
    // Fra i muscoli il robot si ferma in posa finché non si preme Avvia.
    var moving by remember(e.id, tab) { mutableStateOf(!muscles) }
    var picked by remember(e.id, tab) { mutableStateOf<Role?>(null) }
    val stage = LocalStage.current.value
    val guide = Guides.of(e.id)
    val focus = Anatomy.of(e.id)
    fun pick(role: Role) { picked = if (picked === role) null else role }
    LaunchedEffect(tab, picked) { if (muscles) stage.face(picked?.let { mapOf(it.plates to 1f) } ?: focus.weights(guide.roles)) }
    StagePane(0.52f, MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.colorScheme.onSurface, stage = {
        StageView(e, Modifier.fillMaxSize(), muscles || moving, if (slow) 0.4f else 1f, covered(44.dp, 104.dp), muscles && !moving, picked?.plates) { model.hide(GIRA) }
        if (muscles) MuscleNames(guide.roles, focus, picked, taken = listOf(Zone(0f, 0f, 68f, 104f)), bottom = 112f, onPick = ::pick)
        StageButton(Segni.Indietro, "Indietro", Modifier.statusBarsPadding().padding(12.dp), onBack)
        HorizontalFloatingToolbar(true, Modifier.align(Alignment.BottomCenter).padding(bottom = 44.dp)) {
            FilledIconToggleButton(moving, { moving = it }) { Icon(if (moving) Segni.Pausa else Segni.Avvia, if (moving) "Ferma l'animazione" else "Avvia l'animazione") }
            FilledIconToggleButton(slow, { slow = it }) { Icon(Segni.Lento, "Rallenta") }
            IconButton({ if (muscles) { picked = null; stage.face(focus.weights(guide.roles)) } else stage.resetView() }) { Icon(Segni.Vista, "Vista iniziale") }
        }
        if (GIRA !in model.data.hidden && !muscles) Box(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(12.dp)) { Tag("Trascina per girare", Segni.Gira) }
    }) {
        Text(e.name, Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.headlineLargeEmphasized)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Tag(e.effort.label, Segni.Sforzo, MaterialTheme.colorScheme.primaryContainer)
            Tag("Da ${e.dose.min} a ${e.dose.label(e.dose.max, true)}", Segni.Manubrio, MaterialTheme.colorScheme.primaryContainer)
        }
        Text(guide.purpose, Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.bodyLarge)
        Choice(Tab.entries, tab, { it.label }, { if (it != tab) { tab = it; if (it == Tab.COME) stage.resetView() } })
        if (muscles) return@StagePane MuscleGuide(guide, focus, picked, ::pick)
        // Il motivo per cui oggi non si può, se non si può: lo sforzo del giorno ha un tetto.
        val plan = remember(e.id, model.data, model.today) { model.data.single(e, model.today) }
        if (plan is Plan.Session) BigButton("Allenati con questo", Modifier.fillMaxWidth(), Segni.Avvia) { model.start(plan) }
        else Note(when {
            plan is Plan.Blocked -> "Allenamenti in pausa: trovi il perché in Oggi."
            e.effort > model.data.limits.drive.effort -> "Per allenarti con questo scegli \"${Drive.entries.first { it.effort >= e.effort }.label}\" nel Profilo."
            else -> "Oggi è meglio qualcosa di più leggero: hai bisogno di recuperare."
        }, Modifier.padding(horizontal = 8.dp))
        Group {
            e.steps.forEachIndexed { i, step -> custom({ Number(i + 1) }, null, null, null) { Text(step, style = MaterialTheme.typography.bodyLarge) } }
            custom({ RoundIcon(Segni.Respiro, Tint.THREE) }, null, null, null) { Text(e.breathing, style = MaterialTheme.typography.bodyLarge) }
        }
        Group("Da evitare") { e.mistakes.forEach { m -> custom({ RoundIcon(Segni.Chiudi, Tint.ALERT) }, null, null, null) { Text(m, style = MaterialTheme.typography.bodyLarge) } } }
        val last = model.data.lastTime(e.id)
        val easier = e.easier?.let(Catalog::find)
        val harder = Catalog.all.filter { it.easier == e.id }
        if (last.isNotEmpty() || e.gear.isNotEmpty()) Group("Per te") {
            if (last.isNotEmpty()) row(last.joinToString(", ") { "${it.done}" } + if (e.dose is Dose.Seconds) " secondi" else " ripetizioni",
                listOfNotNull("L'ultima volta, ${last.last().date.format(shortDay)}", last.mapNotNull { it.rpe }.maxOrNull()?.let { rpe -> Feel.entries.firstOrNull { it.rpe == rpe }?.label?.lowercase() }).joinToString(", "), Segni.Tendenza, Tint.ONE)
            if (e.gear.isNotEmpty()) row(e.gear.map { it.label.lowercase() }.sentence(), "Ti serve", Segni.Casa)
        }
        if (easier != null || harder.isNotEmpty()) Group("Varianti") {
            easier?.let { variant(it, "Più facile") { onOpen(it) } }
            harder.forEach { variant(it, "Più difficile") { onOpen(it) } }
        }
        val out = e.id in model.data.avoided
        Group { toggle("Proponimelo", if (out) "Non compare nelle sessioni." else "Può entrare nelle tue sessioni.", Segni.Vietato, Tint.TWO, !out) { on -> model.update { it.copy(avoided = if (on) it.avoided - e.id else it.avoided + e.id) } } }
    }
}

private const val GIRA = "gira"

private enum class Tab(val label: String) { COME("Come si fa"), MUSCOLI("Muscoli") }

private fun GroupScope.variant(e: Exercise, detail: String, onClick: () -> Unit) =
    custom({ Thumbnail(e, Modifier.size(56.dp).clip(RoundedCornerShape(16.dp))) }, detail, onClick, { Icon(Segni.Avanti, null) }) { Text(e.name, style = MaterialTheme.typography.titleMedium) }

@Composable
fun Number(value: Int) = Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), Alignment.Center) {
    Text("$value", style = MaterialTheme.typography.titleMediumEmphasized, color = MaterialTheme.colorScheme.onPrimaryContainer)
}
