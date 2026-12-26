@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package io.github.hackerinotrollerino.fulcro.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toPath
import androidx.compose.material3.toShape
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.hackerinotrollerino.fulcro.core.AppData
import io.github.hackerinotrollerino.fulcro.core.Goal
import io.github.hackerinotrollerino.fulcro.core.Goals
import io.github.hackerinotrollerino.fulcro.core.Steps
import io.github.hackerinotrollerino.fulcro.core.Vitality
import io.github.hackerinotrollerino.fulcro.core.Work
import io.github.hackerinotrollerino.fulcro.core.stopped
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Come va, a parole. */
private val Vitality.mood get() = when (value) { 0 -> "Si parte da qui"; in 1..24 -> "Da costruire"; in 25..49 -> "Prende forma"; in 50..74 -> "Buona"; in 75..94 -> "Ottima"; else -> "Al massimo" }

/** Cosa succede oggi: il motivo per allenarsi, in una frase. */
private fun Vitality.today(resting: Boolean) = when {
    doneToday -> if (todayChange > 0) "Oggi è salita di $todayChange. A domani." else "Anche oggi resta a 100."
    resting -> "Oggi non scende: pensa a riprenderti."
    days.isEmpty() -> "Con la prima sessione arriva a $gain."
    gain == 0 -> "Una sessione oggi la tiene qui."
    loss > 0 -> "Oggi può salire a ${value + gain}. Se salti scende a ${value - loss}."
    else -> "Oggi può salire a ${value + gain}. Se riposi non scende: te lo sei guadagnato."
}

/** L'anello della salute, da 0 a 100. Con [from] riparte dal valore di prima e sale fino a quello nuovo, una volta sola. */
@Composable
fun HealthRing(value: Int, size: Dp, modifier: Modifier = Modifier, from: Int = value, onDone: () -> Unit = {}) {
    val shown = remember { Animatable(from.toFloat()) }
    val motion = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    LaunchedEffect(value) {
        if (shown.value == value.toFloat()) return@LaunchedEffect
        shown.animateTo(value.toFloat(), if (from == value) motion else tween(1400, 350, LinearOutSlowInEasing))
        onDone()
    }
    val stroke = with(LocalDensity.current) { Stroke((size * 0.085f).toPx(), cap = StrokeCap.Round) }
    Box(modifier.size(size).clearAndSetSemantics { contentDescription = "Salute $value su 100" }, Alignment.Center) {
        CircularWavyProgressIndicator({ shown.value.coerceIn(0f, 100f) / 100f }, Modifier.size(size), MaterialTheme.colorScheme.primary, trough, stroke, stroke,
            gapSize = size * 0.05f, amplitude = { if (it <= 0.02f || it >= 0.99f) 0f else 1f }, wavelength = size * 0.24f, waveSpeed = 0.dp)
        Text("${shown.value.roundToInt()}", style = figures(size * 0.34f), maxLines = 1, softWrap = false, color = MaterialTheme.colorScheme.onSurface)
    }
}

/** La salute in cima a Oggi, con la settimana. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HealthCard(d: AppData, today: LocalDate, onOpen: () -> Unit) {
    val v = remember(d, today) { Vitality.of(d, today) }
    val resting = remember(d, today) { d.stopped(today) }
    Panel(Modifier.clip(RoundedCornerShape(28.dp)).clickable(onClickLabel = "Vedi andamento e traguardi", onClick = onOpen)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
            HealthRing(v.value, 104.dp)
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Text("Salute", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Text(v.mood, style = MaterialTheme.typography.headlineSmallEmphasized)
                Note(v.today(resting))
            }
            Icon(Segni.Avanti, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        WeekStrip(today, remember(v) { v.days.filter { it.kind == Vitality.Kind.ALLENATO }.map { it.date }.toSet() })
        if (v.run >= 2 || v.weeks >= 2) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (v.run >= 2) Tag("${v.run} giorni di fila", Segni.Fiamma, MaterialTheme.colorScheme.tertiaryContainer)
            if (v.weeks >= 2) Tag("${v.weeks} settimane di fila", Segni.Settimana)
        }
    }
}

/** Tutto sulla salute: andamento, traguardi e come funziona. */
@Composable
fun HealthScreen(d: AppData, today: LocalDate, onBack: () -> Unit) {
    UprightOnly()
    val v = remember(d, today) { Vitality.of(d, today) }
    val goals = remember(d, today) { Goals.of(d, today) }
    val resting = remember(d, today) { d.stopped(today) }
    Page("Salute", WindowInsets.navigationBars.asPaddingValues(), onBack = onBack) {
        item("anello") {
            Panel {
                Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                    HealthRing(v.value, 208.dp, from = 0)
                    Text(v.mood, style = MaterialTheme.typography.headlineMediumEmphasized)
                    Text(v.today(resting), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                }
            }
        }
        item("numeri") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Figure("${v.run}", if (v.run == 1) "giorno di fila" else "giorni di fila", Tint.THREE, Modifier.weight(1f))
                Figure("${v.weeks}", if (v.weeks == 1) "settimana" else "settimane", Tint.ONE, Modifier.weight(1f))
                Figure("${v.best}", "il massimo", Tint.TWO, Modifier.weight(1f))
            }
        }
        val recent = v.days.takeLast(90)
        if (recent.size >= 3) item("andamento") {
            Panel(title = "Come è cambiata") {
                LineChart(recent.map { Point((it.date.toEpochDay() - recent.first().date.toEpochDay()).toFloat(), it.value.toDouble(), it.date.format(shortDay)) }, { "%.0f".format(it) }, range = 0.0..100.0)
            }
        }
        item("prossimi") {
            Group("Prossimi traguardi") {
                for (g in Goals.next(goals)) custom({ Badge(g, 52.dp) }, null, null, { Text("${g.have.coerceAtMost(g.need)} di ${g.need}", style = MaterialTheme.typography.labelLarge) }) {
                    Column(Modifier.semantics(mergeDescendants = true) { }, Arrangement.spacedBy(8.dp)) {
                        Text(g.title, style = MaterialTheme.typography.titleMedium)
                        LinearProgressIndicator({ (g.have.toFloat() / g.need).coerceIn(0.03f, 1f) }, Modifier.fillMaxWidth().height(8.dp), MaterialTheme.colorScheme.primary, trough, StrokeCap.Round, gapSize = 4.dp, drawStopIndicator = {})
                    }
                }
            }
        }
        val done = goals.filter { it.done }.sortedByDescending { it.on }
        if (done.isNotEmpty()) item("raggiunti") {
            Panel(title = "Raggiunti") {
                Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    for (row in done.chunked(3)) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                        for (g in row) Column(Modifier.weight(1f).semantics(mergeDescendants = true) { }, Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                            Badge(g, 80.dp)
                            Text(g.title, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
                            Note(g.on!!.format(shortDay))
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        item("regole") {
            Group("Come funziona") {
                row("Sale quando ti alleni", "Ogni giorno, fino a 100. Più lavori, più sale: una sessione dura vale anche il triplo di una leggera.", Segni.Tendenza, Tint.ONE)
                row("Conta il lavoro fatto", "I minuti di esercizio, quanto è duro e quanto ti è costato. Oltre quello che chiede il programma non sale di più.", Segni.Sforzo, Tint.THREE)
                row("Vale anche quello che fai altrove", "Una corsa o una pedalata di almeno 20 minuti, se Connessione Salute la racconta a Fulcro.", Segni.Battito, Tint.TWO)
                row("Scende se salti", "Di 2 il primo giorno, di 4 il secondo, poi di 6 al giorno.", Segni.Settimana, Tint.TWO)
                row("Il riposo si guadagna", "Con ${Vitality.REST_EARNED} allenamenti negli ultimi 6 giorni, un giorno senza non toglie niente.", Segni.Sonno, Tint.THREE)
                row("Se non stai bene si ferma", "Quando segnali un malessere o hai recuperato poco non scende.", Segni.Malessere, Tint.ALERT)
                row("Misura l'allenamento", "Racconta quanto e con che regolarità ti alleni. Non è un valore medico.", Segni.Fatto, Tint.TWO)
            }
        }
    }
}

/**
 * Il premio di fine sessione: l'anello che sale, i traguardi appena raggiunti e gli esercizi in cui sei andato più avanti.
 * [startedAt] e [records] dicono quale sessione è appena finita, per confrontare il prima e il dopo.
 */
@Composable
fun Reward(d: AppData, today: LocalDate, startedAt: Long, records: Int) {
    val before = remember { d.copy(sessions = d.sessions.filter { it.startedAt != startedAt }, history = d.history.dropLast(records)) }
    // L'ultima serie si può ancora valutare da qui sotto: il risultato segue i dati, il confronto con prima no.
    val v = remember(d) { Vitality.of(d, today) }
    val load = remember(d) { Work.of(d.history.takeLast(records), felt = !d.stopped(today)).load }
    val was = remember { Vitality.of(before, today).value }
    val fresh = remember { Goals.of(before, today).filter { it.done }.map { it.id }.let { old -> Goals.of(d, today).filter { it.done && it.id !in old } } }
    val steps = remember { Steps.of(before.history, d.history.takeLast(records)) }
    val counts = remember { d.sessions.any { it.startedAt == startedAt && it.counts } }
    val haptic = LocalHapticFeedback.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
        Box {
            HealthRing(v.value, 136.dp, from = was) { haptic.performHapticFeedback(HapticFeedbackType.Confirm) }
            if (v.value > was || fresh.isNotEmpty()) Burst(Modifier.matchParentSize())
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Fatto!", Modifier.semantics { heading() }, style = MaterialTheme.typography.displaySmallEmphasized)
            Text(when {
                !counts -> "Con meno di 5 minuti, o quasi senza esercizio, la salute non sale. Quando vuoi c'è un'altra sessione."
                v.value > was -> "Salute +${v.value - was}"
                v.value == 100 -> "La salute resta a 100."
                else -> "Per oggi la salute era già salita: questa è in più."
            }, style = if (v.value > was) MaterialTheme.typography.titleLargeEmphasized else MaterialTheme.typography.bodyLarge, color = if (v.value > was) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
            if (counts) Note(listOfNotNull("Sessione ${load.label.lowercase()}", "${v.run} giorni di fila".takeIf { v.run >= 2 }).joinToString())
        }
    }
    if (fresh.isNotEmpty()) Panel(color = MaterialTheme.colorScheme.tertiaryContainer, title = if (fresh.size == 1) "Nuovo traguardo" else "Nuovi traguardi") {
        for (g in fresh) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Badge(g, 64.dp, on = MaterialTheme.colorScheme.surfaceBright)
            Text(g.title, style = MaterialTheme.typography.titleMediumEmphasized)
        }
    }
    if (steps.isNotEmpty()) Group("Più avanti di sempre") {
        for (s in steps.take(4)) row(s.exercise.name, "Prima arrivavi a ${s.exercise.dose.label(s.from, true)}.", Segni.Tendenza, Tint.ONE, trailing = {
            Text(s.exercise.dose.label(s.to).removeSuffix(" per lato"), style = MaterialTheme.typography.titleLargeEmphasized, color = MaterialTheme.colorScheme.primary)
        })
    }
}

private val Goal.Family.look @Composable get() = when (this) {
    Goal.Family.SALUTE -> MaterialShapes.Flower to Tint.ONE
    Goal.Family.SESSIONI -> MaterialShapes.Cookie9Sided to Tint.THREE
    Goal.Family.SETTIMANE -> MaterialShapes.Sunny to Tint.TWO
    Goal.Family.ORE -> MaterialShapes.Clover8Leaf to Tint.ONE
    Goal.Family.ESERCIZI -> MaterialShapes.Gem to Tint.THREE
}

/** La medaglia di un traguardo: ogni famiglia ha la sua forma, dentro c'è il numero. Quelle da raggiungere sono spente. */
@Composable
fun Badge(g: Goal, size: Dp, modifier: Modifier = Modifier, on: Color? = null) {
    val (shape, tint) = g.family.look
    Box(modifier.size(size).clip(shape.toShape()).background(on ?: if (g.done) tint.container else trough).clearAndSetSemantics { }, Alignment.Center) {
        Text("${g.need}", style = figures(size * 0.32f), maxLines = 1, softWrap = false, color = if (g.done) tint.ink else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Una pioggia di forme che parte dal centro, una volta sola: per i momenti che lo meritano. */
@Composable
fun Burst(modifier: Modifier = Modifier) {
    var played by rememberSaveable { mutableStateOf(false) }
    val go = remember { Animatable(if (played) 1f else 0f) }
    LaunchedEffect(Unit) { if (!played) { go.animateTo(1f, tween(2200, 500, LinearOutSlowInEasing)); played = true } }
    val colors = MaterialTheme.colorScheme.run { listOf(primary, tertiaryContainer, tertiary, primaryContainer, primary) }
    val shapes = listOf(MaterialShapes.Cookie9Sided, MaterialShapes.Sunny, MaterialShapes.Clover4Leaf, MaterialShapes.Gem, MaterialShapes.Heart).map { it.toPath() }
    Canvas(modifier) {
        val t = go.value
        if (t <= 0f || t >= 1f) return@Canvas
        for (i in 0 until PIECES) {
            val angle = i * 2.39996f
            val far = size.minDimension * (0.7f + 0.9f * ((i * 7 % PIECES) / PIECES.toFloat())) * t
            // Nascono dal centro, restano pieni per quasi tutto il volo e spariscono rimpicciolendo.
            val side = (14 + i * 5 % 15).dp.toPx() * (t * 6).coerceAtMost(1f) * ((1 - t) * 3.5f).coerceAtMost(1f)
            val fall = 70.dp.toPx() * t * t
            withTransform({
                translate(center.x + cos(angle) * far - side / 2, center.y + sin(angle) * far - side / 2 + fall)
                rotate(t * 240f * (if (i % 2 == 0) 1 else -1) + i * 40f, Offset(side / 2, side / 2))
                scale(side, side, Offset.Zero)
            }) { drawPath(shapes[i % shapes.size], colors[i % colors.size]) }
        }
    }
}

private const val PIECES = 30
