package io.github.hackerinotrollerino.fulcro.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

val shortDay: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ITALIAN)

/** Barra orizzontale da 0 a 100 con nome e valore scritti: un solo colore, la lunghezza dice tutto. */
@Composable
fun ScoreBar(label: String, value: Int, detail: String?, color: Color = MaterialTheme.colorScheme.primary, modifier: Modifier = Modifier, shown: String = "$value") = Column(modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        Text(shown, style = MaterialTheme.typography.titleSmall)
    }
    Box(Modifier.fillMaxWidth().height(8.dp).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp))) {
        Box(Modifier.fillMaxWidth(value.coerceIn(2, 100) / 100f).fillMaxHeight().background(color, RoundedCornerShape(4.dp)))
    }
    if (!detail.isNullOrEmpty()) Note(detail)
}

/** Un punto del grafico: [x] in una scala qualunque, [label] è il giorno o il minuto a parole. */
data class Point(val x: Float, val y: Double, val label: String)

/** Una misura nel tempo. Toccando o trascinando si legge il punto più vicino; all'inizio è scelto [start]. */
@Composable
fun LineChart(points: List<Point>, format: (Double) -> String, start: Int = points.lastIndex) {
    var picked by remember(points.size, points.last()) { mutableStateOf(start) }
    val lo = points.minOf { it.y }
    val hi = points.maxOf { it.y }
    val pad = ((hi - lo) * 0.15).coerceAtLeast(1.0)
    val first = points.first().x
    val span = (points.last().x - first).coerceAtLeast(0.001f)
    fun x(p: Point) = (p.x - first) / span
    fun y(v: Double) = (1 - (v - lo + pad) / (hi - lo + 2 * pad)).toFloat()
    fun near(at: Float) = points.indices.minBy { abs(x(points[it]) - at) }
    val now = points[picked.coerceIn(points.indices)]
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.Bottom) {
        Text(format(now.y), Modifier.alignByBaseline(), style = MaterialTheme.typography.headlineMedium)
        Note(now.label, Modifier.alignByBaseline())
    }
    val line = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val paper = MaterialTheme.colorScheme.surfaceContainerLow
    Canvas(Modifier.fillMaxWidth().height(130.dp).padding(horizontal = 7.dp)
        .semantics { contentDescription = "Da ${format(lo)} a ${format(hi)}, ${points.size} misure" }
        .pointerInput(points) { detectTapGestures { picked = near(it.x / size.width) } }
        .pointerInput(points) { detectHorizontalDragGestures { change, _ -> change.consume(); picked = near(change.position.x / size.width) } }) {
        for (f in listOf(0f, 0.5f, 1f)) drawLine(grid, Offset(0f, size.height * f), Offset(size.width, size.height * f), 1.dp.toPx())
        val path = Path()
        points.forEachIndexed { i, p -> val o = Offset(x(p) * size.width, y(p.y) * size.height); if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y) }
        drawPath(path, line, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        val o = Offset(x(now) * size.width, y(now.y) * size.height)
        drawLine(line.copy(alpha = 0.4f), Offset(o.x, 0f), Offset(o.x, size.height), 1.dp.toPx())
        drawCircle(paper, 7.dp.toPx(), o)
        drawCircle(line, 5.dp.toPx(), o)
    }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Note(points.first().label)
        Note(points.last().label)
    }
}

/** Colonne per settimana, con il valore sopra ciascuna; quella in corso è arancio. */
@Composable
fun WeekColumns(weeks: List<Pair<LocalDate, Int>>) {
    val top = weeks.maxOf { it.second }.coerceAtLeast(1)
    Row(Modifier.fillMaxWidth().height(164.dp), Arrangement.spacedBy(8.dp), Alignment.Bottom) {
        weeks.forEachIndexed { i, (monday, minutes) ->
            val current = i == weeks.lastIndex
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) { }, Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                Text(if (minutes > 0) "$minutes" else "", style = MaterialTheme.typography.labelMedium)
                Box(Modifier.fillMaxWidth(0.72f).height((100f * minutes / top).coerceAtLeast(3f).dp).background(when {
                    minutes == 0 -> MaterialTheme.colorScheme.outlineVariant
                    current -> MaterialTheme.colorScheme.tertiary
                    else -> MaterialTheme.colorScheme.primary
                }, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)))
                Text(if (current) "ora" else "${monday.dayOfMonth}/${monday.monthValue}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}
