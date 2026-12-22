package io.github.hackerinotrollerino.fulcro.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import io.github.hackerinotrollerino.fulcro.AppModel
import io.github.hackerinotrollerino.fulcro.core.AppData
import io.github.hackerinotrollerino.fulcro.core.Dose
import io.github.hackerinotrollerino.fulcro.core.Exercise
import io.github.hackerinotrollerino.fulcro.core.Plan
import io.github.hackerinotrollerino.fulcro.core.PlannedExercise
import io.github.hackerinotrollerino.fulcro.dati.Health
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch

private val dayFormat = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ITALIAN)
private val feelings = listOf("Molto stanco", "Stanco", "Normale", "Bene", "Ottimo")
private val durations = listOf(10, 15, 25, 35, 45)
private const val SALUTE = "salute"

@Composable
fun TodayScreen(model: AppModel, padding: PaddingValues, onOpen: (Exercise) -> Unit, onTest: () -> Unit) {
    val d = model.data
    val today = model.today
    val plan = remember(d, today) { d.plan(today) }
    val doneToday = d.sessions.filter { it.date == today && it.counts }
    Box(Modifier.fillMaxSize().padding(bottom = padding.calculateBottomPadding())) {
        LazyColumn(Modifier.fillMaxSize(), rememberLazyListState(), PaddingValues(Margine, padding.calculateTopPadding() + 16.dp, Margine, 120.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item("giorno") {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ScreenTitle("Oggi")
                        Note(today.format(dayFormat).replaceFirstChar(Char::uppercase))
                    }
                    WeekStrip(today, remember(d.sessions) { d.sessions.filter { it.counts }.map { it.date }.toSet() })
                }
            }
            when (plan) {
                is Plan.Blocked -> item("pausa") { Blocked(plan, model::clearSymptoms) }
                is Plan.Session -> {
                    item("copertina") { Cover(model, d, today, plan, doneToday.isNotEmpty()) }
                    if (d.testDate == null) item("test") {
                        Invite("Prima volta? Fai il test", "8 prove, circa 10 minuti: decide da che livello parti.", "Inizia il test", onTest)
                    } else if (model.healthAvailable && model.healthGranted.isEmpty() && SALUTE !in d.hidden) item("salute") { ConnectHealth(model) }
                    for ((block, list) in plan.items.groupBy { it.block }) {
                        item(block.name) { Heading(block.label, Modifier.padding(top = 8.dp)) }
                        items(list, { it.exercise.id }) { p -> PlannedRow(p, Modifier.animateItem()) { onOpen(p.exercise) } }
                    }
                }
            }
        }
        if (plan is Plan.Session) {
            val ground = MaterialTheme.colorScheme.background
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(ground.copy(alpha = 0f), ground, ground))).padding(Margine, 28.dp, Margine, 14.dp)) {
                WorkButton(if (doneToday.isEmpty()) "Inizia" else "Allenati ancora") { model.start(plan) }
            }
        }
    }
}

/** La copertina della sessione: cosa si allena, quanto dura, e i due comandi che la cambiano. */
@Composable
private fun Cover(model: AppModel, d: AppData, today: LocalDate, plan: Plan.Session, done: Boolean) = Panel(color = MaterialTheme.colorScheme.inverseSurface) {
    val ink = MaterialTheme.colorScheme.inverseOnSurface
    val soft = MaterialTheme.colorScheme.inversePrimary
    if (done) {
        val minutes = d.sessions.filter { it.date == today }.sumOf { it.minutes }.coerceAtLeast(1)
        Text("Fatto per oggi", style = MaterialTheme.typography.headlineMedium)
        Text("${n(minutes, "minuto", "minuti")}, ${n(d.history.count { it.date == today }, "serie", "serie")}. Se ne hai ancora, qui sotto c'è un'altra sessione.", style = MaterialTheme.typography.bodyMedium, color = soft)
    } else Text(plan.focus.take(3).map { it.short }.sentence(), style = MaterialTheme.typography.headlineMedium)
    Column(Modifier.padding(top = 4.dp), Arrangement.spacedBy(8.dp)) {
        Beam(plan.items, { 0f })
        Text("${n(plan.items.size, "esercizio", "esercizi")}, circa ${(plan.seconds + 30) / 60} minuti", style = MaterialTheme.typography.labelLarge)
        plan.policy.notes.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = soft) }
    }
    Asked("Quanto tempo hai?", "${d.minutes} minuti")
    Scale(durations, d.minutes, { "$it minuti" }, { v -> model.update { it.copy(minutes = v) } }, chosen = ink, chosenInk = MaterialTheme.colorScheme.inverseSurface) { v, _ ->
        Text("$v", style = MaterialTheme.typography.titleLarge)
    }
    val feeling = d.feelings[today]
    Asked("Come ti senti?", feeling?.let { feelings[it - 1] })
    Scale((1..5).toList(), feeling, { feelings[it - 1] }, { v -> model.update { it.copy(feelings = it.feelings + (today to v)) } }, chosen = ink, chosenInk = MaterialTheme.colorScheme.inverseSurface) { v, c -> Face(v, c) }
}

@Composable
fun Asked(question: String, answer: String?) = Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
    Text(question, style = MaterialTheme.typography.titleSmall)
    if (answer != null) Text(answer, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.End)
}

@Composable
private fun Invite(title: String, why: String, go: String, onGo: () -> Unit, onDismiss: (() -> Unit)? = null) = Panel(color = MaterialTheme.colorScheme.primaryContainer) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Note(why)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SoftButton(go, strong = true, onClick = onGo)
        if (onDismiss != null) TextButton(onDismiss, Modifier.align(Alignment.CenterVertically)) { Text("Non ora", color = MaterialTheme.colorScheme.onPrimaryContainer) }
    }
}

@Composable
private fun ConnectHealth(model: AppModel) {
    val scope = rememberCoroutineScope()
    val ask = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { scope.launch { model.syncHealth() } }
    Invite("Collega sonno e battito a riposo", "Così la sessione tiene conto di come hai recuperato.", "Collega", { ask.launch(Health.PERMISSIONS) }) { model.hide(SALUTE) }
}

@Composable
private fun PlannedRow(p: PlannedExercise, modifier: Modifier, onClick: () -> Unit) = Row(
    modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button, onClick = onClick),
    Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    Thumbnail(p.exercise, Modifier.size(80.dp).clip(RoundedCornerShape(20.dp)))
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
        Text(p.exercise.name, style = MaterialTheme.typography.titleMedium)
        Note(p.reason)
    }
    Column(Modifier.padding(end = 4.dp), horizontalAlignment = Alignment.End) {
        val dose = p.exercise.dose
        Text(if (p.sets == 1 && dose is Dose.Reps) "${p.target} volte" else (if (p.sets > 1) "${p.sets} × " else "") + dose.label(p.target).removeSuffix(" per lato"), style = MaterialTheme.typography.titleLarge)
        if (dose.perSide) Text("per lato", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Blocked(plan: Plan.Blocked, onCleared: () -> Unit) {
    val context = LocalContext.current
    var ask by remember { mutableStateOf(false) }
    val ink = MaterialTheme.colorScheme.onErrorContainer
    Panel(color = MaterialTheme.colorScheme.errorContainer) {
        Text("Allenamenti in pausa", style = MaterialTheme.typography.headlineMedium)
        Text("${plan.symptom.date.format(dayFormat).replaceFirstChar(Char::uppercase)} hai segnalato: ${plan.symptom.symptom.label.lowercase()}. Sentiti con il medico prima di riprendere.", style = MaterialTheme.typography.bodyLarge)
        EmergencyText()
        MainButton("Chiama il 112", color = MaterialTheme.colorScheme.error, ink = MaterialTheme.colorScheme.onError) { context.dialEmergency() }
        TextButton({ ask = true }, Modifier.align(Alignment.CenterHorizontally)) { Text("Ho chiarito, riprendo", color = ink, style = MaterialTheme.typography.titleMedium) }
    }
    if (ask) AlertDialog(
        onDismissRequest = { ask = false },
        title = { Text("Tutto chiarito?") },
        text = { Text("Si riparte da dove eri rimasto.") },
        confirmButton = { TextButton({ ask = false; onCleared() }) { Text("Sì, riprendo") } },
        dismissButton = { TextButton({ ask = false }) { Text("Non ancora") } },
    )
}

@Composable
fun EmergencyText(color: Color = MaterialTheme.colorScheme.onErrorContainer) = Text(
    "Chiama subito il 112 per dolore o pressione al petto, svenimento, oppure affanno o palpitazioni che non passano stando fermo.",
    style = MaterialTheme.typography.bodyLarge, color = color,
)
