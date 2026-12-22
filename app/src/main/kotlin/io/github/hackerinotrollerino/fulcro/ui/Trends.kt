package io.github.hackerinotrollerino.fulcro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.hackerinotrollerino.fulcro.core.Analysis
import io.github.hackerinotrollerino.fulcro.core.AppData
import io.github.hackerinotrollerino.fulcro.core.Exercise
import io.github.hackerinotrollerino.fulcro.core.Muscle
import io.github.hackerinotrollerino.fulcro.core.Trend
import io.github.hackerinotrollerino.fulcro.scena.Look
import io.github.hackerinotrollerino.fulcro.scena.Muscles
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt

private class Series(val title: String, val note: String?, val points: List<Pair<LocalDate, Double>>, val format: (Double) -> String)

@Composable
fun TrendsScreen(d: AppData, today: LocalDate, padding: PaddingValues, onOpen: (Exercise) -> Unit) {
    val rest = remember(d) { d.restingHr(today) }
    val needs = remember(d) { d.needs(today) }
    val stats = remember(d) { Analysis.exerciseStats(d.history, rest) }
    val load = remember(d) { Analysis.muscleLoad(d.history, today) }
    LazyColumn(Modifier.fillMaxSize(), rememberLazyListState(), PaddingValues(Margine, padding.calculateTopPadding() + 16.dp, Margine, padding.calculateBottomPadding() + 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item("titolo") { ScreenTitle("Andamenti") }
        item("corpo") { Body(load) }
        item("mese") {
            val month = d.sessions.filter { it.date > today.minusDays(28) }
            Panel {
                Heading("Ultime 4 settimane")
                Row(Modifier.fillMaxWidth()) {
                    Figure("${month.size}", if (month.size == 1) "sessione" else "sessioni", Modifier.weight(1f))
                    Figure("${month.sumOf { it.minutes }}", "minuti", Modifier.weight(1f))
                    Figure("${d.history.count { it.date > today.minusDays(28) }}", "serie", Modifier.weight(1f))
                }
                if (d.sessions.isNotEmpty()) {
                    val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                    Note("Minuti per settimana")
                    WeekColumns((7L downTo 0L).map { w ->
                        val start = monday.minusWeeks(w)
                        start to d.sessions.filter { it.date >= start && it.date < start.plusWeeks(1) }.sumOf { it.minutes }
                    })
                }
            }
        }
        item("bisogno") {
            Panel {
                Heading("Su cosa lavorare")
                Note("Più la barra è lunga, più l'area ha la precedenza nella prossima sessione. Conta il test, il lavoro delle ultime due settimane e la fatica.")
                needs.forEach { ScoreBar(it.area.label, it.score.roundToInt(), it.reasons.joinToString(". ")) }
            }
        }
        item("fatica") {
            Panel {
                Heading("Dove fai più fatica")
                if (stats.isEmpty()) Note("Qui vedrai gli esercizi più duri per te, dopo la prima sessione in cui dici quanto è stata dura ogni serie.")
                else {
                    Note("Da 0 a 100: sforzo che hai indicato, ripetizioni mancate, battito e recupero.")
                    stats.take(8).forEach { s ->
                        ScoreBar(s.exercise.name, (s.fatigue * 100).roundToInt(), s.trend.label.takeIf { s.trend != Trend.POCHI_DATI }, MaterialTheme.colorScheme.tertiary,
                            Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "Apri la scheda") { onOpen(s.exercise) }.padding(vertical = 4.dp))
                    }
                }
            }
        }
        val series = listOf(
            Series("Battito a riposo", "Con l'allenamento tende a scendere.", d.health.mapNotNull { h -> h.restingHr?.let { h.date to it.toDouble() } }) { "%.0f".format(it) },
            Series("Recupero dopo le serie", "Battiti in meno dopo un minuto di riposo. Più è alto, meglio recuperi.",
                d.history.filter { it.recovery60 != null }.groupBy { it.date }.map { (day, l) -> day to l.map { it.recovery60!! }.average() }.sortedBy { it.first }) { "−%.0f".format(it) },
            Series("Variabilità del battito", "Millisecondi. Conta come cambia nel tempo, non il numero in sé.", d.health.mapNotNull { h -> h.hrvMs?.let { h.date to it } }) { "%.0f ms".format(it) },
            Series("Sonno", null, d.health.mapNotNull { h -> h.sleepMinutes?.let { h.date to it.toDouble() } }) { "%d h %02d".format(it.toInt() / 60, it.toInt() % 60) },
        )
        for (s in series) {
            val recent = s.points.filter { it.first > today.minusDays(90) }
            if (recent.size >= 2) item(s.title) {
                Panel {
                    Heading(s.title)
                    s.note?.let { Note(it) }
                    LineChart(recent.map { (day, v) -> Point(day.toEpochDay().toFloat() - recent.first().first.toEpochDay(), v, day.format(shortDay)) }, s.format)
                }
            }
        }
        if (d.sessions.isNotEmpty()) item("sessioni") {
            Panel {
                Heading("Ultime sessioni")
                d.sessions.takeLast(10).reversed().forEach { s ->
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
                        Text(s.date.format(shortDay), Modifier.width(64.dp), style = MaterialTheme.typography.titleSmall)
                        Note(listOfNotNull(n(s.minutes.coerceAtLeast(1), "minuto", "minuti"), s.heart.takeIf { it.isNotEmpty() }?.let { h -> "battito medio ${h.map { it.bpm }.average().roundToInt()}" },
                            if (s.holds > 0) n(s.holds, "fermata", "fermate") else null, if (s.completed) null else "interrotta").joinToString(", "), Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/** Il corpo in 3D con i muscoli colorati secondo quanto hanno lavorato in settimana. */
@Composable
private fun Body(load: Map<Muscle, Double>) = Panel {
    val stage = LocalStage.current.value
    Heading("Muscoli allenati in 7 giorni")
    val look = remember(load) { Look("squat", Muscles.of(load), still = true) }
    Box(Modifier.fillMaxWidth().height(380.dp).clip(RoundedCornerShape(18.dp))) {
        StageView(look, "Corpo in 3D con i muscoli allenati. Trascina in orizzontale per girarlo.", Modifier.fillMaxSize())
        StageButton(Segni.Gira, "Davanti o dietro", Modifier.align(Alignment.BottomEnd).padding(12.dp), onClick = stage::flip)
    }
    if (load.isEmpty()) Note("Dopo la prima sessione i muscoli che hai usato si colorano qui.")
    else {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Note("Poco")
            Box(Modifier.weight(1f).height(8.dp).clip(CircleShape).background(Brush.horizontalGradient(listOf(Color(0xFFF7DDAE), Color(0xFFF0A857), Color(0xFFE8540F)))))
            Note("Molto")
        }
        val sorted = load.entries.sortedByDescending { it.value }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Di più: " + sorted.take(3).joinToString { it.key.label.lowercase() }, style = MaterialTheme.typography.titleSmall)
            val idle = Muscle.entries.filter { it !in load }
            Note(if (idle.isEmpty()) "Li hai usati tutti." else "Ancora fermi: " + idle.joinToString { it.label.lowercase() })
        }
    }
}
