package io.github.hackerinotrollerino.fulcro.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

val shortDay: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ITALIAN)

/** Barra orizzontale da 0 a 100 con nome e valore scritti: un solo colore, la lunghezza dice tutto. */
@Composable
fun ScoreBar(label: String, value: Int, detail: String?, color: Color = MaterialTheme.colorScheme.primary, modifier: Modifier = Modifier, shown: String = "$value") = Column(modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        Text(shown, style = MaterialTheme.typography.titleSmall)
    }
    LinearProgressIndicator({ value.coerceIn(2, 100) / 100f }, Modifier.fillMaxWidth().height(12.dp), color, trough, StrokeCap.Round, gapSize = 4.dp, drawStopIndicator = {})
    if (!detail.isNullOrEmpty()) Note(detail)
}

/** Un punto del grafico: [x] in una scala qualunque, [label] è il giorno o il minuto a parole. */
data class Point(val x: Float, val y: Double, val label: String)

/**
 * Una misura nel tempo. Toccando o trascinando si legge il punto più vicino; all'inizio è scelto [start].
 * Con [daily] la linea è una media e i valori di ogni giorno restano sotto, attenuati. [range]: la scala intera, per una misura che ne ha una sua; altrimenti la decidono i dati.
 */
@Composable
fun LineChart(points: List<Point>, format: (Double) -> String, start: Int = points.lastIndex, daily: List<Double>? = null, range: ClosedFloatingPointRange<Double>? = null) {
    var picked by remember(points.size, points.last()) { mutableStateOf(start) }
    val lo = minOf(points.minOf { it.y }, daily?.min() ?: Double.MAX_VALUE)
    val hi = maxOf(points.maxOf { it.y }, daily?.max() ?: -Double.MAX_VALUE)
    val pad = ((hi - lo) * 0.15).coerceAtLeast(1.0)
    // Anche con la scala fissa resta un filo di margine: la linea a 100 non deve finire tagliata sul bordo.
    val floor = range?.let { it.start - (it.endInclusive - it.start) * 0.04 } ?: (lo - pad)
    val roof = range?.let { it.endInclusive + (it.endInclusive - it.start) * 0.04 } ?: (hi + pad)
    val first = points.first().x
    val span = (points.last().x - first).coerceAtLeast(0.001f)
    fun x(p: Point) = (p.x - first) / span
    fun y(v: Double) = (1 - (v - floor) / (roof - floor)).toFloat()
    fun near(at: Float) = points.indices.minBy { abs(x(points[it]) - at) }
    val now = points[picked.coerceIn(points.indices)]
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        Text(format(now.y), Modifier.alignByBaseline(), style = MaterialTheme.typography.headlineMediumEmphasized)
        Note(if (daily == null) now.label else "media di 7 giorni, ${now.label}: ${format(daily[picked.coerceIn(points.indices)])}", Modifier.alignByBaseline())
    }
    val line = MaterialTheme.colorScheme.primary
    val paper = MaterialTheme.colorScheme.surfaceBright
    Canvas(Modifier.fillMaxWidth().height(140.dp).padding(horizontal = 8.dp)
        .semantics { contentDescription = "Da ${format(lo)} a ${format(hi)}, ${points.size} misure" }
        .pointerInput(points) { detectTapGestures { picked = near(it.x / size.width) } }
        .pointerInput(points) { detectHorizontalDragGestures { change, _ -> change.consume(); picked = near(change.position.x / size.width) } }) {
        val path = Path()
        points.forEachIndexed { i, p -> val o = Offset(x(p) * size.width, y(p.y) * size.height); if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y) }
        val area = Path().apply { addPath(path); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
        drawPath(area, Brush.verticalGradient(listOf(line.copy(alpha = 0.28f), line.copy(alpha = 0.02f))))
        daily?.forEachIndexed { i, v -> drawCircle(line.copy(alpha = 0.32f), 2.5.dp.toPx(), Offset(x(points[i]) * size.width, y(v) * size.height)) }
        drawPath(path, line, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        val o = Offset(x(now) * size.width, y(now.y) * size.height)
        drawLine(line.copy(alpha = 0.4f), Offset(o.x, 0f), Offset(o.x, size.height), 1.5.dp.toPx())
        drawCircle(paper, 9.dp.toPx(), o)
        drawCircle(line, 6.dp.toPx(), o)
    }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Note(points.first().label)
        Note(points.last().label)
    }
}

/** Una colonna: [share] è l'altezza da 0 a 1, [strong] la mette in evidenza. */
class Bar(val label: String, val shown: String, val share: Float, val strong: Boolean)

/** Colonne a pillola, con il valore sopra ciascuna. */
@Composable
fun Columns(bars: List<Bar>) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val colors = MaterialTheme.colorScheme
    // Il contenitore del tema e il binario hanno la stessa luminosità: senza la differenza di colore le colonne sparirebbero.
    val plain = colors.primary.copy(alpha = 0.65f).compositeOver(colors.surfaceBright)
    val track = trough.copy(alpha = 0.5f)
    val small = MaterialTheme.typography.labelSmall
    val measurer = rememberTextMeasurer()
    val wide = (maxWidth - 6.dp * (bars.size - 1)) / bars.size
    // Con il testo ingrandito le date non ci stanno tutte: se ne scrive una sì e una no, contando dall'ultima, e ognuna prende il posto di due.
    val tight = with(LocalDensity.current) { bars.maxOf { measurer.measure(it.label, small, maxLines = 1, softWrap = false).size.width }.toDp() } > wide
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.Bottom) {
        bars.forEachIndexed { i, b ->
            Column(Modifier.weight(1f).clearAndSetSemantics { contentDescription = "${b.label}: ${b.shown}" }, Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                Fitted(b.shown, MaterialTheme.typography.labelMedium)
                // La forma la dà il binario: la colonna lo riempie dal basso, e anche quelle piccole restano in proporzione.
                Box(Modifier.fillMaxWidth(0.8f).height(116.dp).clip(CircleShape).background(track), Alignment.BottomCenter) {
                    if (b.share > 0) Box(Modifier.fillMaxWidth().fillMaxHeight(b.share.coerceIn(0.04f, 1f)).background(if (b.strong) colors.primary else plain))
                }
                if (!tight) Fitted(b.label, small, color = colors.onSurfaceVariant)
                else Fitted(if ((bars.lastIndex - i) % 2 == 0) b.label else "", small, Modifier.requiredWidth(wide * 2), colors.onSurfaceVariant, TextAlign.Center)
            }
        }
    }
}

/** I minuti di ogni settimana; quella in corso è piena. */
@Composable
fun WeekColumns(weeks: List<Pair<LocalDate, Int>>) {
    val top = weeks.maxOf { it.second }.coerceAtLeast(1)
    Columns(weeks.mapIndexed { i, (monday, minutes) ->
        val current = i == weeks.lastIndex
        Bar(if (current) "Ora" else "${monday.dayOfMonth}/${monday.monthValue}", "$minutes", minutes.toFloat() / top, current)
    })
}
