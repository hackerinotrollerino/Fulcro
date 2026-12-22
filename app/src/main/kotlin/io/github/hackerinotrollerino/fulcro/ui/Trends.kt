package io.github.hackerinotrollerino.fulcro.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.hackerinotrollerino.fulcro.core.Analysis
import io.github.hackerinotrollerino.fulcro.core.AppData
import io.github.hackerinotrollerino.fulcro.core.Exercise
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt

@Composable
fun TrendsScreen(d: AppData, today: LocalDate, padding: PaddingValues, onOpen: (Exercise) -> Unit) {
    val rest = remember(d) { d.restingHr(today) }
    val needs = remember(d) { d.needs(today) }
    val stats = remember(d) { Analysis.exerciseStats(d.history, rest) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp, padding.calculateTopPadding() + 20.dp, 20.dp, padding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item { Text("Andamenti", style = MaterialTheme.typography.headlineLarge) }
        item {
            val month = d.sessions.filter { it.date > today.minusDays(28) }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                Stat("${month.size}", "sessioni in 4 settimane", Modifier.weight(1f))
                Stat("${month.sumOf { it.minutes }}", "minuti in 4 settimane", Modifier.weight(1f))
                Stat("${d.history.count { it.date > today.minusDays(7) }}", "serie in 7 giorni", Modifier.weight(1f))
            }
        }
        item {
            Panel {
                Heading("Dove hai più bisogno")
                Note("Da 0 a 100. Unisce test iniziale, lavoro delle ultime due settimane e fatica. La sessione parte da qui.")
                needs.forEach { ScoreBar(it.area.label, it.score.roundToInt(), it.reasons.joinToString(". ")) }
            }
        }
        item {
            Panel {
                Heading("Esercizi più faticosi")
                if (stats.isEmpty()) Note("Compare dopo la prima sessione, quando dici quanto è stata faticosa ogni serie.")
                else {
                    Note("Fatica da 0 a 100: sforzo percepito, ripetizioni mancate, battito e recupero.")
                    stats.take(8).forEach { s ->
                        Box(Modifier.clickable { onOpen(s.exercise) }) { ScoreBar(s.exercise.name, (s.fatigue * 100).roundToInt(), s.trend.label) }
                    }
                }
            }
        }
        if (d.sessions.isNotEmpty()) item {
            val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            val weeks = (7L downTo 0L).map { w ->
                val start = monday.minusWeeks(w)
                start to d.sessions.filter { it.date >= start && it.date < start.plusWeeks(1) }.sumOf { it.minutes }
            }
            Panel { Heading("Minuti per settimana"); WeekColumns(weeks) }
        }
        val series = listOf(
            Triple("Battito a riposo", "bpm", d.health.mapNotNull { h -> h.restingHr?.let { h.date to it.toDouble() } }),
            Triple("Recupero del battito dopo le serie", "battiti in meno dopo un minuto",
                d.history.filter { it.recovery60 != null }.groupBy { it.date }.map { (day, l) -> day to l.map { it.recovery60!! }.average() }.sortedBy { it.first }),
            Triple("Variabilità del battito", "ms", d.health.mapNotNull { h -> h.hrvMs?.let { h.date to it } }),
            Triple("Sonno", "minuti", d.health.mapNotNull { h -> h.sleepMinutes?.let { h.date to it.toDouble() } }),
        )
        for ((title, unit, points) in series) {
            val recent = points.filter { it.first > today.minusDays(90) }
            if (recent.size >= 2) item(key = title) { Panel { Heading(title); LineChart(recent, unit) } }
        }
        if (d.sessions.isNotEmpty()) item {
            Panel {
                Heading("Ultime sessioni")
                d.sessions.takeLast(10).reversed().forEach { s ->
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
                        Text(s.date.format(shortDay), style = MaterialTheme.typography.bodyLarge)
                        Note(listOfNotNull("${s.minutes} min", s.heart.takeIf { it.isNotEmpty() }?.let { h -> "battito medio ${h.map { it.bpm }.average().roundToInt()}" },
                            if (s.holds == 1) "1 fermata" else if (s.holds > 1) "${s.holds} fermate" else null, if (s.completed) null else "interrotta").joinToString(", "))
                    }
                }
            }
        }
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) = Panel(modifier) {
    Column {
        Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
