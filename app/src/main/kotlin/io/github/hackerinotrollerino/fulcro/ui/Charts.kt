package io.github.hackerinotrollerino.fulcro.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import java.time.temporal.ChronoUnit
import java.util.Locale

val shortDay: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ITALIAN)

/** Barra orizzontale da 0 a 100 con nome e valore scritti: un solo colore, la lunghezza dice tutto. */
@Composable
fun ScoreBar(label: String, value: Int, detail: String?) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Text("$value", style = MaterialTheme.typography.bodyLarge)
    }
    Box(Modifier.fillMaxWidth().height(8.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(4.dp))) {
        Box(Modifier.fillMaxWidth(value.coerceIn(1, 100) / 100f).fillMaxHeight().background(MaterialTheme.colorScheme.primary, RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)))
    }
    if (!detail.isNullOrEmpty()) Note(detail)
}

/** Una misura nel tempo. Toccando si legge il giorno più vicino; senza tocco è scritto l'ultimo. */
@Composable
fun LineChart(points: List<Pair<LocalDate, Double>>, unit: String) {
    var picked by remember(points) { mutableStateOf(points.lastIndex) }
    val lo = points.minOf { it.second }
    val hi = points.maxOf { it.second }
    val pad = ((hi - lo) * 0.15).coerceAtLeast(1.0)
    val first = points.first().first
    val span = ChronoUnit.DAYS.between(first, points.last().first).coerceAtLeast(1)
    fun x(d: LocalDate) = ChronoUnit.DAYS.between(first, d).toFloat() / span
    fun y(v: Double) = (1 - (v - lo + pad) / (hi - lo + 2 * pad)).toFloat()
    val (day, value) = points[picked]
    Text("${"%.0f".format(value)} $unit, ${day.format(shortDay)}", style = MaterialTheme.typography.titleMedium)
    val line = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val paper = MaterialTheme.colorScheme.surfaceContainerLow
    Canvas(Modifier.fillMaxWidth().height(120.dp).padding(horizontal = 6.dp)
        .semantics { contentDescription = "Da ${"%.0f".format(lo)} a ${"%.0f".format(hi)} $unit in ${points.size} giorni" }
        .pointerInput(points) { detectTapGestures { p -> picked = points.indices.minBy { kotlin.math.abs(x(points[it].first) * size.width - p.x) } } }) {
        for (f in listOf(0f, 0.5f, 1f)) drawLine(grid, Offset(0f, size.height * f), Offset(size.width, size.height * f), 1.dp.toPx())
        val path = Path()
        points.forEachIndexed { i, (d, v) -> val o = Offset(x(d) * size.width, y(v) * size.height); if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y) }
        drawPath(path, line, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        val o = Offset(x(day) * size.width, y(value) * size.height)
        drawLine(line.copy(alpha = 0.4f), Offset(o.x, 0f), Offset(o.x, size.height), 1.dp.toPx())
        drawCircle(paper, 7.dp.toPx(), o)
        drawCircle(line, 5.dp.toPx(), o)
    }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Note(points.first().first.format(shortDay))
        Note(points.last().first.format(shortDay))
    }
}

/** Colonne per settimana, con il valore sopra ciascuna. */
@Composable
fun WeekColumns(weeks: List<Pair<LocalDate, Int>>) {
    val top = weeks.maxOf { it.second }.coerceAtLeast(1)
    Row(Modifier.fillMaxWidth().height(150.dp), Arrangement.spacedBy(8.dp), Alignment.Bottom) {
        for ((monday, minutes) in weeks) Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (minutes > 0) "$minutes" else "", style = MaterialTheme.typography.labelMedium)
            Box(Modifier.fillMaxWidth(0.7f).height((100f * minutes / top).coerceAtLeast(2f).dp)
                .background(if (minutes > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)))
            Text("${monday.dayOfMonth}/${monday.monthValue}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
