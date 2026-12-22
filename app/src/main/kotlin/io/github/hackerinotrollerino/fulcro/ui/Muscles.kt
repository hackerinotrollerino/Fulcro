package io.github.hackerinotrollerino.fulcro.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.hackerinotrollerino.fulcro.core.Box as Area2D
import io.github.hackerinotrollerino.fulcro.core.Callouts
import io.github.hackerinotrollerino.fulcro.core.Focus
import io.github.hackerinotrollerino.fulcro.core.Guide
import io.github.hackerinotrollerino.fulcro.core.Part
import io.github.hackerinotrollerino.fulcro.core.Role
import io.github.hackerinotrollerino.fulcro.scena.Glow
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val Part.color: Color get() = Color(Glow.of(this))

fun Focus.part(role: Role): Part = part(role.plates.first())

/** Quanto conta ogni muscolo quando si cerca la vista migliore: prima chi lavora o si allunga. */
fun Focus.weights(roles: List<Role>): Map<Set<io.github.hackerinotrollerino.fulcro.core.Plate>, Float> = roles.associate { it.plates to if (part(it) == Part.AIUTA) 1f else 3f }

/**
 * I nomi dei muscoli sul palco, ognuno con la sua linea fino al punto giusto del corpo. Le linee seguono il movimento;
 * le etichette si sistemano quando corpo e vista si fermano. [taken]: le zone con i comandi, in dp dal bordo del palco.
 */
@Composable
fun MuscleNames(roles: List<Role>, focus: Focus, picked: Role?, modifier: Modifier = Modifier, taken: List<Area2D>, bottom: Float, onPick: (Role) -> Unit) = BoxWithConstraints(modifier.fillMaxSize()) {
    val stage = LocalStage.current.value
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelMedium
    val sizes = remember(roles, density, style) {
        with(density) {
            roles.map { r ->
                val text = measurer.measure(r.label, style, constraints = Constraints(maxWidth = 104.dp.roundToPx()))
                val line = (0 until text.lineCount).maxOf { text.getLineRight(it) - text.getLineLeft(it) }
                (ceil(line).toInt() + 18.dp.roundToPx()) to (text.size.height + 8.dp.roundToPx())
            }
        }
    }
    var places by remember(roles) { mutableStateOf<List<Area2D>?>(null) }
    var shown by remember(roles) { mutableStateOf(emptySet<Int>()) }
    DisposableEffect(roles) {
        stage.marked = roles.map { it.plates }
        onDispose { stage.marked = emptyList() }
    }
    val wide = constraints.maxWidth.toFloat()
    val tall = constraints.maxHeight.toFloat()
    LaunchedEffect(stage.settled, sizes) {
        if (stage.settled == 0 || stage.marks.size != roles.size) return@LaunchedEffect
        val marks = stage.marks
        val seen = marks.indices.filter { marks[it].seen }
        val limbs = stage.limbs()
        val d = density.density
        val boxes = withContext(Dispatchers.Default) {
            Callouts.place(seen.map { i -> Callouts.Label(marks[i].x, marks[i].y, sizes[i].first.toFloat(), sizes[i].second.toFloat()) }, limbs,
                taken.map { Area2D(it.left * d, it.top * d, it.right * d, it.bottom * d) }, Area2D(8 * d, stage.coveredTop - 44 * d, wide - 8 * d, tall - bottom * d), 8 * d)
        }
        val old = places
        places = roles.indices.map { i -> seen.indexOf(i).let { k -> if (k >= 0) boxes[k] else old?.get(i) ?: Area2D(marks[i].x, marks[i].y, marks[i].x, marks[i].y) } }
        shown = seen.toSet()
    }
    val now = places ?: return@BoxWithConstraints
    val visible by remember(roles) { derivedStateOf { stage.marks.let { m -> shown.filterTo(HashSet()) { it < m.size && m[it].seen } } } }
    val spots = now.map { b -> moving(Offset(b.left, b.top)) }
    val ink = MaterialTheme.colorScheme.onSurface
    val paper = MaterialTheme.colorScheme.surfaceBright
    val alphas = roles.indices.map { i -> animateFloatAsState(if (i !in visible) 0f else if (picked != null && roles[i] !== picked) 0.35f else 1f, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "etichetta") }
    Canvas(Modifier.fillMaxSize().clearAndSetSemantics { }) {
        val marks = stage.marks
        for (i in roles.indices) {
            val m = marks.getOrNull(i) ?: continue
            val a = alphas[i].value
            if (a < 0.01f) continue
            val at = spots[i].value
            val box = Area2D(at.x, at.y, at.x + sizes[i].first, at.y + sizes[i].second)
            val (x, y) = box.attach(m.x, m.y)
            drawLine(paper, Offset(x, y), Offset(m.x, m.y), 4.dp.toPx(), StrokeCap.Round, alpha = a * 0.55f)
            drawLine(ink, Offset(x, y), Offset(m.x, m.y), 1.5.dp.toPx(), StrokeCap.Round, alpha = a)
            drawCircle(paper, 5.5.dp.toPx(), Offset(m.x, m.y), a)
            drawCircle(ink, 3.5.dp.toPx(), Offset(m.x, m.y), a)
        }
    }
    // Senza lo spazio di tocco che Material aggiunge attorno: sposterebbe le etichette. Il dito trova comunque la più vicina.
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) { for ((i, role) in roles.withIndex()) {
        val on = role === picked
        Surface(
            { onPick(role) }, Modifier.offset { spots[i].value.let { IntOffset(it.x.roundToInt(), it.y.roundToInt()) } }.graphicsLayer { alpha = alphas[i].value }.clearAndSetSemantics { },
            enabled = i in visible, shape = RoundedCornerShape(10.dp), color = if (on) MaterialTheme.colorScheme.primary else paper, contentColor = if (on) MaterialTheme.colorScheme.onPrimary else ink, shadowElevation = 1.dp,
        ) {
            val (w, h) = with(density) { sizes[i].first.toDp() to sizes[i].second.toDp() }
            Box(Modifier.size(w, h), Alignment.Center) { Text(role.label, Modifier.padding(horizontal = 8.dp), style = style, textAlign = TextAlign.Center) }
        }
    } }
}

/** Uno spostamento morbido che parte già al posto giusto la prima volta. */
@Composable
private fun moving(target: Offset): androidx.compose.runtime.State<Offset> {
    val at = remember { Animatable(target, Offset.VectorConverter) }
    val spec = MaterialTheme.motionScheme.fastSpatialSpec<Offset>()
    LaunchedEffect(target) { launch { at.animateTo(target, spec) } }
    return at.asState()
}

/** Come lavora il corpo: dove si sente, i muscoli uno per uno, le articolazioni. Toccare un muscolo lo isola sul robot. */
@Composable
fun MuscleGuide(guide: Guide, focus: Focus, picked: Role?, onPick: (Role) -> Unit) {
    Panel(color = MaterialTheme.colorScheme.tertiaryContainer) {
        Text("Dove lo senti", style = MaterialTheme.typography.titleMedium)
        Text(guide.feel, style = MaterialTheme.typography.bodyLarge)
    }
    Group("Muscoli") {
        for (role in guide.roles) {
            val part = focus.part(role)
            custom({ Dot(part.color) }, role.text, { onPick(role) }, null, over = part.label, on = role === picked) { Text(role.label, style = MaterialTheme.typography.titleMedium) }
        }
        guide.deep?.let { d -> custom({ Dot(null) }, d.text, null, null, over = "In profondità, da fuori non si vede") { Text(d.what, style = MaterialTheme.typography.titleMedium) } }
    }
    Group("Articolazioni") {
        for (j in guide.joints) custom(null, j.text, null, null) { Text(j.what, style = MaterialTheme.typography.titleMedium) }
    }
}

@Composable
private fun Dot(color: Color?) = Row(Modifier.size(40.dp).clip(CircleShape).background(color?.copy(alpha = 0.22f) ?: MaterialTheme.colorScheme.surfaceContainerHighest), Arrangement.Center, Alignment.CenterVertically) {
    Box(Modifier.size(18.dp).clip(CircleShape).background(color ?: MaterialTheme.colorScheme.outline))
}
