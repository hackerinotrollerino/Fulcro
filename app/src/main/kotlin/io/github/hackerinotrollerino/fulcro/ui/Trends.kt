@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package io.github.hackerinotrollerino.fulcro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.hackerinotrollerino.fulcro.AppModel
import io.github.hackerinotrollerino.fulcro.core.Analysis
import io.github.hackerinotrollerino.fulcro.core.Exercise
import io.github.hackerinotrollerino.fulcro.core.HeartSample
import io.github.hackerinotrollerino.fulcro.core.Muscle
import io.github.hackerinotrollerino.fulcro.core.Planner
import io.github.hackerinotrollerino.fulcro.core.SessionRecord
import io.github.hackerinotrollerino.fulcro.core.SetRecord
import io.github.hackerinotrollerino.fulcro.core.Trend
import io.github.hackerinotrollerino.fulcro.scena.Glow
import io.github.hackerinotrollerino.fulcro.scena.Look
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.roundToInt

private class Series(val title: String, val note: String?, val points: List<Pair<LocalDate, Double>>, val smooth: Boolean = true, val format: (Double) -> String)

@Composable
fun TrendsScreen(model: AppModel, padding: PaddingValues, onOpen: (Exercise) -> Unit) {
    val d = model.data
    val today = model.today
    var opened by remember { mutableStateOf<SessionRecord?>(null) }
    /** Tutto l'archivio, e non solo le ultime sessioni. */
    var all by rememberSaveable { mutableStateOf(false) }
    val rest = remember(d) { d.restingHr(today) }
    // Solo le aree in cui il bisogno decide davvero cosa entra nella sessione.
    val needs = remember(d) { d.needs(today).filter { it.area in Planner.MAIN } }
    val stats = remember(d) { Analysis.exerciseStats(d.history, rest) }
    val load = remember(d) { Analysis.muscleLoad(d.history, today) }
    Box(Modifier.fillMaxSize()) {
        Page("Andamenti", padding) {
            item("mese") {
                val month = d.sessions.filter { it.date > today.minusDays(28) }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Ultime 4 settimane", Modifier.padding(start = 16.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Figure("${month.size}", if (month.size == 1) "sessione" else "sessioni", Tint.ONE, Modifier.weight(1f))
                        Figure("${month.sumOf { it.minutes }}", "minuti", Tint.TWO, Modifier.weight(1f))
                        Figure("${d.history.count { it.date > today.minusDays(28) }}", "serie", Tint.THREE, Modifier.weight(1f))
                    }
                }
            }
            item("corpo") { Body(load) }
            if (d.sessions.isNotEmpty()) item("settimane") {
                val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                Panel(title = "Minuti per settimana") {
                    WeekColumns((7L downTo 0L).map { w ->
                        val start = monday.minusWeeks(w)
                        start to d.sessions.filter { it.date >= start && it.date < start.plusWeeks(1) }.sumOf { it.minutes }
                    })
                }
            }
            item("bisogno") {
                Panel(title = "Su cosa lavorare") {
                    Note("Più la barra è lunga, più l'area ha bisogno di lavoro: contano il test, le ultime due settimane e la fatica. Nei giorni di forza si parte da petto, addominali, gambe e schiena; negli altri da fiato, mobilità ed equilibrio. Postura e respiro hanno sempre un posto loro.")
                    needs.forEach { ScoreBar(it.area.label, it.score.roundToInt(), it.reasons.joinToString(". ")) }
                }
            }
            item("fatica") {
                Panel(title = "Dove fai più fatica") {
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
                recovery(d.history),
                Series("Variabilità del battito", "Millisecondi. Conta come cambia nel tempo, non il numero in sé.", d.health.mapNotNull { h -> h.hrvMs?.let { h.date to it } }) { "%.0f ms".format(it) },
                Series("Sonno", null, d.health.mapNotNull { h -> h.sleepMinutes?.let { h.date to it.toDouble() } }) { "%d h %02d".format(it.toInt() / 60, it.toInt() % 60) },
            )
            for (s in series) {
                val recent = s.points.filter { it.first > today.minusDays(90) }
                if (recent.size >= 2) item(s.title) {
                    Panel(title = s.title) {
                        s.note?.let { Note(it) }
                        // Queste misure ballano da un giorno all'altro: quello che conta è la media, i valori del giorno restano sotto.
                        val shown = if (s.smooth) Analysis.rolling(recent) else recent
                        LineChart(shown.map { (day, v) -> Point(day.toEpochDay().toFloat() - recent.first().first.toEpochDay(), v, day.format(shortDay)) }, s.format, daily = if (s.smooth) recent.map { it.second } else null)
                    }
                }
            }
            val shown = d.sessions.asReversed()
            if (!all) {
                if (shown.isNotEmpty()) item("sessioni") {
                    Group("Ultime sessioni") {
                        shown.take(LAST).forEach { s -> session(s) { opened = s } }
                        if (shown.size > LAST) row("Vedi tutte", "Sono ${shown.size}, divise per mese.", Segni.Settimana, Tint.TWO, { all = true })
                    }
                }
            } else for ((month, own) in shown.groupBy { YearMonth.from(it.date) }) item("sessioni$month") {
                Group(month.format(if (month.year == today.year) monthName else monthOfYear).replaceFirstChar(Char::uppercase) + ", " + n(own.size, "sessione", "sessioni")) { own.forEach { s -> session(s) { opened = s } } }
            }
        }
        // Per qualche secondo si può ancora tornare indietro.
        AnimatedVisibility(model.erased != null, Modifier.align(Alignment.BottomCenter), enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
            Surface(Modifier.fillMaxWidth().padding(start = Margine, end = Margine, bottom = padding.calculateBottomPadding() + 12.dp), RoundedCornerShape(16.dp), MaterialTheme.colorScheme.inverseSurface) {
                Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Text("Sessione eliminata", Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyLarge)
                    TextButton(model::unerase) { Text("Annulla", color = MaterialTheme.colorScheme.inversePrimary) }
                }
            }
        }
    }
    opened?.let { s -> SessionSheet(model, s, { opened = null; model.erase(s) }) { opened = null } }
}

/** Quante sessioni si vedono prima di chiedere tutto l'archivio. */
private const val LAST = 10
private val monthName = DateTimeFormatter.ofPattern("LLLL", Locale.ITALIAN)
private val monthOfYear = DateTimeFormatter.ofPattern("LLLL yyyy", Locale.ITALIAN)

private fun GroupScope.session(s: SessionRecord, onOpen: () -> Unit) = row(s.date.format(shortDay), listOfNotNull(s.hrAvg?.let { "battito medio $it" },
    if (s.holds > 0) n(s.holds, "fermata", "fermate") else null, if (s.completed) null else "non completata").joinToString(", ").replaceFirstChar(Char::uppercase).ifEmpty { null },
    Segni.Manubrio, if (s.completed) Tint.ONE else Tint.TWO, onOpen, trailing = { Text(n(s.minutes.coerceAtLeast(1), "minuto", "minuti"), style = MaterialTheme.typography.labelLarge) })

/** Il recupero si misura a mezzo minuto; finché le misure nuove sono poche si mostrano quelle di prima, prese a un minuto. */
private fun recovery(history: List<SetRecord>): Series {
    fun by(value: (SetRecord) -> Int?) = history.filter { value(it) != null }.groupBy { it.date }.map { (day, l) -> day to l.mapNotNull(value).average() }.sortedBy { it.first }
    val new = by { it.recovery30 }
    val old = by { it.recovery60 }
    val short = new.size >= 2 || old.size < 2
    return Series("Recupero dopo le serie", "Battiti in meno dopo ${if (short) "mezzo minuto" else "un minuto"} di riposo. Più è alto, meglio recuperi.", if (short) new else old, smooth = false) { "−%.0f".format(it) }
}

/** Una sessione passata: cosa è stato fatto, quanto è costato e com'è andato il battito. */
@Composable
private fun SessionSheet(model: AppModel, s: SessionRecord, onErase: () -> Unit, onClose: () -> Unit) {
    val sets = remember(s) { model.data.setsOf(s) }
    val heart by produceState(emptyList<HeartSample>(), s) { value = model.trace(s) }
    Sheet(s.date.format(shortDay).replaceFirstChar(Char::uppercase), listOfNotNull(
        "Dalle ${hour.format(Instant.ofEpochMilli(s.startedAt).atZone(ZoneId.systemDefault()))}", if (s.completed) "programma completo" else "programma non completato",
        if (s.holds > 0) n(s.holds, "fermata per il battito", "fermate per il battito") else null).joinToString(", ") + ".", onClose) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Figure("${s.minutes.coerceAtLeast(1)}", if (s.minutes <= 1) "minuto" else "minuti", Tint.ONE, Modifier.weight(1f))
            if (sets.isNotEmpty()) Figure("${sets.size}", "serie", Tint.TWO, Modifier.weight(1f))
            s.hrAvg?.let { Figure("$it", "battito medio", Tint.THREE, Modifier.weight(1.2f)) }
            s.kcal?.let { Figure("$it", "calorie", Tint.TWO, Modifier.weight(1f)) }
        }
        HeartTrace(heart, s.startedAt)
        if (sets.isNotEmpty()) DoneSets("Cosa hai fatto", sets, felt = true)
        else Panel { Note("Quel giorno c'è stata più di una sessione, e le serie di allora non dicono di quale fossero.") }
        Group { row("Elimina questa sessione", "Era una prova, o non eri tu? Salute e progressi si ricalcolano senza.", Segni.Chiudi, Tint.ALERT, onErase, trailing = {}) }
    }
}

private val hour = DateTimeFormatter.ofPattern("H:mm", Locale.ITALIAN)

/** Il corpo in 3D con i muscoli colorati secondo quanto hanno lavorato in settimana. */
@Composable
private fun Body(load: Map<Muscle, Double>) = Panel(title = "Muscoli allenati in 7 giorni") {
    val stage = LocalStage.current.value
    val look = remember(load) { Look("squat", Glow.of(load), still = true) }
    Box(Modifier.fillMaxWidth().height(380.dp).clip(RoundedCornerShape(24.dp))) {
        StageView(look, "Corpo in 3D con i muscoli allenati. Trascina in orizzontale per girarlo.", Modifier.fillMaxSize())
        StageButton(Segni.Gira, "Davanti o dietro", Modifier.align(Alignment.BottomEnd).padding(12.dp), onClick = stage::flip)
    }
    if (load.isEmpty()) Note("Dopo la prima sessione i muscoli che hai usato si colorano qui.")
    else {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Note("Poco")
            Box(Modifier.weight(1f).height(12.dp).clip(CircleShape).background(Brush.horizontalGradient(listOf(Color(0xFFF7DDAE), Color(0xFFF0A857), Color(0xFFE8540F)))))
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
