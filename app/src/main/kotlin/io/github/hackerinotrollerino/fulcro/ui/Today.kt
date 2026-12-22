package io.github.hackerinotrollerino.fulcro.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import io.github.hackerinotrollerino.fulcro.AppModel
import io.github.hackerinotrollerino.fulcro.core.Dose
import io.github.hackerinotrollerino.fulcro.core.Exercise
import io.github.hackerinotrollerino.fulcro.core.Plan
import io.github.hackerinotrollerino.fulcro.core.PlannedExercise
import java.time.format.DateTimeFormatter
import java.util.Locale
import io.github.hackerinotrollerino.fulcro.dati.Health
import kotlinx.coroutines.launch

private val dayFormat = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ITALIAN)
private val feelings = listOf(1 to "Molto stanco", 2 to "Stanco", 3 to "Normale", 4 to "Bene", 5 to "Ottimo")

fun Dose.label(target: Int, long: Boolean = false): String =
    "$target" + (if (this is Dose.Seconds) (if (long) " secondi" else " s") else if (long) " ripetizioni" else "") + if (perSide) " per lato" else ""

@Composable
fun TodayScreen(model: AppModel, padding: PaddingValues, onOpen: (Exercise) -> Unit, onDoctor: () -> Unit, onTest: () -> Unit) {
    val scope = rememberCoroutineScope()
    val askHealth = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { scope.launch { model.syncHealth() } }
    val d = model.data
    val today = model.today
    val plan = remember(d, today) { d.plan(today) }
    Column(Modifier.fillMaxSize().padding(bottom = padding.calculateBottomPadding())) {
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(20.dp, padding.calculateTopPadding() + 20.dp, 20.dp, 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Column {
                Text("Oggi", style = MaterialTheme.typography.headlineLarge)
                Note(today.format(dayFormat).replaceFirstChar(Char::uppercase))
            }
        }
        if (plan is Plan.Blocked) {
            item { Blocked(plan, model::clearSymptoms) }
            return@LazyColumn
        }
        plan as Plan.Session
        val missing = buildList {
            if (!d.limits.cleared) add(Triple("Indicazioni del medico", "Finché mancano, solo esercizi leggeri.", onDoctor))
            if (d.testDate == null) add(Triple("Test iniziale", "8 prove leggere, circa 10 minuti. Trova i punti deboli.", onTest))
            if (model.healthAvailable && model.healthGranted.isEmpty()) add(Triple("Sonno e battito a riposo", "Per adattare la sessione a come hai recuperato.") { askHealth.launch(Health.PERMISSIONS) })
        }
        if (missing.isNotEmpty()) item {
            Panel(color = MaterialTheme.colorScheme.secondaryContainer) {
                Heading("Per partire bene")
                for ((title, why, go) in missing) Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.bodyLarge)
                        Note(why)
                    }
                    OutlinedButton(go) { Text("Apri") }
                }
            }
        }
        item {
            Panel {
                Heading("Come ti senti?")
                Choices(feelings, { d.feelings[today] == it }) { v -> model.update { it.copy(feelings = it.feelings + (today to v)) } }
                Heading("Quanto tempo hai?")
                Choices(listOf(10, 15, 25, 35, 45).map { it to "$it min" }, { d.minutes == it }) { v -> model.update { it.copy(minutes = v) } }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Heading("La sessione di oggi")
                Text("${(plan.seconds + 30) / 60} minuti, ${plan.items.size} esercizi", style = MaterialTheme.typography.headlineSmall)
                plan.policy.notes.forEach { Note(it) }
            }
        }
        for ((block, list) in plan.items.groupBy { it.block }) {
            item(key = block.name) { Heading(block.label, Modifier.padding(top = 4.dp)) }
            items(list, key = { it.exercise.id }) { p -> PlannedRow(p) { onOpen(p.exercise) } }
        }
    }
    if (plan is Plan.Session) Box(Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) { BigButton("Inizia") { model.start(plan) } }
    }
}

@Composable
private fun PlannedRow(p: PlannedExercise, onClick: () -> Unit) =
    ExerciseRow(p.exercise, "${p.sets} × ${p.exercise.dose.label(p.target)}\n${p.reason}", horizontal = 0.dp, onClick = onClick)

@Composable
private fun Blocked(plan: Plan.Blocked, onCleared: () -> Unit) {
    val context = LocalContext.current
    var ask by remember { mutableStateOf(false) }
    Panel(color = MaterialTheme.colorScheme.errorContainer) {
        Text("Sessioni sospese", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onErrorContainer)
        Text("Il ${plan.symptom.date.format(dayFormat)} hai segnalato: ${plan.symptom.symptom.label.lowercase()}. Prima di riprendere parlane con il medico.",
            style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onErrorContainer)
        EmergencyText()
        BigButton("Chiama il 112", danger = true) { context.dialEmergency() }
        OutlinedButton({ ask = true }, Modifier.fillMaxWidth()) { Text("Ne ho parlato con il medico") }
    }
    if (ask) AlertDialog(
        onDismissRequest = { ask = false },
        title = { Text("Il medico ha detto che puoi riprendere?") },
        text = { Text("Se ti ha dato limiti nuovi, aggiornali nel Profilo prima di iniziare.") },
        confirmButton = { TextButton({ ask = false; onCleared() }) { Text("Sì, posso riprendere") } },
        dismissButton = { TextButton({ ask = false }) { Text("Non ancora") } },
    )
}

@Composable
fun EmergencyText() = Text(
    "Chiama subito il 112 per dolore o pressione al petto, svenimento, oppure affanno o palpitazioni che non passano stando fermo.",
    style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onErrorContainer,
)
