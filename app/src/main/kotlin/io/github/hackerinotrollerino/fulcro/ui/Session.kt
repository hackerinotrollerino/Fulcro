package io.github.hackerinotrollerino.fulcro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.hackerinotrollerino.fulcro.AppModel
import io.github.hackerinotrollerino.fulcro.core.Catalog
import io.github.hackerinotrollerino.fulcro.core.Dose
import io.github.hackerinotrollerino.fulcro.core.Feel
import io.github.hackerinotrollerino.fulcro.core.HeartStatus
import io.github.hackerinotrollerino.fulcro.core.Phase
import io.github.hackerinotrollerino.fulcro.core.Safety
import io.github.hackerinotrollerino.fulcro.core.SessionRunner
import io.github.hackerinotrollerino.fulcro.core.SessionState
import io.github.hackerinotrollerino.fulcro.core.Symptom

@Composable
fun SessionScreen(model: AppModel) {
    val runner = model.runner ?: return
    val s = model.live ?: return
    var leaving by remember { mutableStateOf(false) }
    var told by remember { mutableStateOf<Symptom?>(null) }
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 4.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (s.phase == Phase.FINE) "Fatto" else runner.item.exercise.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
                if (s.phase != Phase.FINE) Note("${runner.item.block.label}, esercizio ${s.index + 1} di ${runner.plan.items.size}")
            }
            IconButton({ if (s.phase == Phase.FINE) model.close() else leaving = true }) { Icon(Icons.Filled.Close, "Chiudi la sessione") }
        }
        when (s.phase) {
            Phase.FERMO -> Hold(model, runner, s, Modifier.weight(1f))
            Phase.FINE -> Summary(model, runner, s, Modifier.weight(1f))
            else -> {
                Box(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp)) {
                    StageView(runner.item.exercise, Modifier.fillMaxSize())
                    HeartPill(model, s, runner.plan.policy.maxHeartRate, Modifier.align(Alignment.TopStart).padding(12.dp))
                }
                Column(Modifier.fillMaxWidth().padding(20.dp, 14.dp, 20.dp, 4.dp), Arrangement.spacedBy(10.dp)) {
                    when (s.phase) {
                        Phase.PRONTO -> Ready(model, runner, s)
                        Phase.SERIE -> Working(model, runner, s)
                        else -> Resting(model, runner, s)
                    }
                }
            }
        }
        if (s.phase != Phase.FINE) TextButton({ model.act { it.stopSet(model.now) }; model.askSymptom = true }, Modifier.align(Alignment.CenterHorizontally)) {
            Text("Ho un sintomo", color = MaterialTheme.colorScheme.error)
        }
    }
    if (leaving) AlertDialog(
        onDismissRequest = { leaving = false },
        title = { Text("Chiudere la sessione?") },
        text = { Text("Le serie già fatte restano salvate.") },
        confirmButton = { TextButton({ leaving = false; model.close() }) { Text("Chiudi") } },
        dismissButton = { TextButton({ leaving = false }) { Text("Continua") } },
    )
    if (model.askSymptom) AlertDialog(
        onDismissRequest = { model.askSymptom = false },
        title = { Text("Cosa senti?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Symptom.entries.forEach { x ->
                    TextButton({ model.askSymptom = false; told = x; model.report(x) }, Modifier.fillMaxWidth()) { Text(x.label, Modifier.fillMaxWidth()) }
                }
            }
        },
        confirmButton = { TextButton({ model.askSymptom = false }) { Text("Annulla") } },
    )
    told?.let {
        val context = LocalContext.current
        AlertDialog(
            onDismissRequest = {},
            containerColor = MaterialTheme.colorScheme.errorContainer,
            title = { Text("Fermati e siediti") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    EmergencyText()
                    Text("Le sessioni restano sospese finché non ne parli con il medico.", color = MaterialTheme.colorScheme.onErrorContainer)
                    BigButton("Chiama il 112", danger = true) { context.dialEmergency() }
                }
            },
            confirmButton = { TextButton({ told = null; model.close() }) { Text("Ho capito, chiudi", color = MaterialTheme.colorScheme.onErrorContainer) } },
        )
    }
}

private fun fresh(model: AppModel, s: SessionState): Int? = s.bpm?.takeIf { model.now - s.bpmAt < SessionRunner.BATTITO_VECCHIO_MS }

@Composable
private fun HeartPill(model: AppModel, s: SessionState, limit: Int?, modifier: Modifier) {
    val bpm = fresh(model, s)
    val status = Safety.heartStatus(bpm, limit)
    val alarm = status == HeartStatus.OLTRE
    val back = if (alarm) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.surfaceContainerLow
    val ink = if (alarm) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onSurface
    Row(modifier.clip(RoundedCornerShape(50)).background(back).padding(14.dp, 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        if (bpm == null) Text(if (model.watchName == null) "Orologio non collegato" else "In attesa del battito", color = ink, style = MaterialTheme.typography.labelLarge)
        else {
            Icon(Icons.Filled.Favorite, null, tint = if (alarm) ink else MaterialTheme.colorScheme.primary)
            Text("$bpm", color = ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(when (status) {
                HeartStatus.SCONOSCIUTO -> "nessun limite inserito"
                HeartStatus.VICINO -> "vicino al limite $limit, rallenta"
                HeartStatus.OLTRE -> "oltre il limite $limit"
                HeartStatus.OK -> "limite $limit"
            }, color = ink, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun Ready(model: AppModel, r: SessionRunner, s: SessionState) {
    val e = r.item.exercise
    Text("Serie ${s.set} di ${r.item.sets}: ${e.dose.label(s.target, true)}", style = MaterialTheme.typography.headlineSmall)
    Text(e.steps.joinToString(" "), style = MaterialTheme.typography.bodyMedium, maxLines = 5)
    Note(e.breathing)
    BigButton("Inizia la serie") { model.act { it.start(model.now) } }
    TextButton({ model.act { it.skipExercise(model.now) } }) { Text("Salta questo esercizio") }
}

@Composable
private fun Working(model: AppModel, r: SessionRunner, s: SessionState) {
    val e = r.item.exercise
    val left = r.remaining(model.now)
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) {
        Text(if (left != null) clock(left) else "${s.target}", style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.SemiBold)
        Text(when {
            left == null && e.dose.perSide -> "ripetizioni per lato"
            left == null -> "ripetizioni"
            r.secondSide(model.now) -> "Cambia lato"
            else -> "resta così"
        }, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 10.dp))
    }
    Note(e.breathing)
    BigButton(if (e.dose is Dose.Reps) "Fatto" else "Ferma prima") { model.act { it.stopSet(model.now) } }
}

@Composable
private fun Resting(model: AppModel, r: SessionRunner, s: SessionState) {
    val left = r.remaining(model.now) ?: 0
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Column {
            Text("Recupero", style = MaterialTheme.typography.titleMedium)
            Note("Poi: ${r.item.exercise.name}, serie ${s.set} di ${r.item.sets}")
        }
        Text(clock(left), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.SemiBold)
    }
    LinearProgressIndicator({ if (s.restMs == 0L) 0f else left.toFloat() / s.restMs }, Modifier.fillMaxWidth())
    Rating(model, r, s)
    OutlinedButton({ model.act { it.skipRest(model.now) } }, Modifier.fillMaxWidth()) { Text("Sono pronto") }
}

@Composable
private fun Rating(model: AppModel, r: SessionRunner, s: SessionState) {
    val done = s.toRate?.let { r.records.getOrNull(it) } ?: return
    Heading("Quanto è stata faticosa?")
    Choices(Feel.entries.map { it to it.label }, { done.rpe == it.rpe }, model::rate)
    if ((done.rpe ?: 0) > r.plan.policy.maxRpe) Note("Più del previsto per oggi: recupero più lungo e serie più corte.")
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(if (Catalog.get(done.exerciseId).dose is Dose.Seconds) "Secondi tenuti davvero" else "Fatte davvero", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        OutlinedButton({ model.correct(done.done - 1) }) { Text("−") }
        Text("${done.done}", style = MaterialTheme.typography.titleLarge)
        OutlinedButton({ model.correct(done.done + 1) }) { Text("+") }
    }
}

@Composable
private fun Hold(model: AppModel, r: SessionRunner, s: SessionState, modifier: Modifier) {
    val bpm = fresh(model, s)
    val ink = MaterialTheme.colorScheme.onErrorContainer
    val limit = r.plan.policy.maxHeartRate
    Column(modifier.fillMaxWidth().padding(20.dp).clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.errorContainer).padding(24.dp),
        Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Text("Fermati e siediti", style = MaterialTheme.typography.headlineMedium, color = ink, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
        Text(bpm?.toString() ?: "–", style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.SemiBold, color = ink)
        Text("Il battito ha superato il limite di $limit. Respira lento, senza trattenere il fiato.", color = ink, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
        val ready = r.canResume(model.now)
        Text(when {
            ready && s.holds >= SessionRunner.FERMATE_MASSIME -> "Seconda fermata: per oggi resta solo il defaticamento."
            ready -> "Il battito è sceso. Riprendi solo se ti senti bene."
            bpm == null -> "Senza battito dall'orologio aspetta almeno 3 minuti."
            else -> "Si riparte sotto ${limit?.minus(SessionRunner.DISCESA)} battiti, dopo almeno un minuto."
        }, color = ink, textAlign = TextAlign.Center)
        if (model.now - s.since > 300_000 && !ready) EmergencyText()
        BigButton("Riprendi", enabled = ready) { model.act { it.resume(model.now) } }
        OutlinedButton({ model.close() }, Modifier.fillMaxWidth()) { Text("Basta per oggi", color = ink) }
    }
}

@Composable
private fun Summary(model: AppModel, r: SessionRunner, s: SessionState, modifier: Modifier) {
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp), Arrangement.spacedBy(16.dp)) {
        val beats = r.records.mapNotNull { it.hrAvg }
        val start = remember { model.now }
        val minutes = ((start - r.startedAt) / 60_000).coerceAtLeast(1)
        Text("${if (minutes == 1L) "1 minuto" else "$minutes minuti"}, ${r.records.size} serie", style = MaterialTheme.typography.headlineMedium)
        if (beats.isNotEmpty()) Text("Battito medio ${beats.average().toInt()}, massimo ${r.records.mapNotNull { it.hrPeak }.max()}.", style = MaterialTheme.typography.bodyLarge)
        if (s.holds > 0) Panel(color = MaterialTheme.colorScheme.errorContainer) {
            Text("Il battito ha superato il limite ${s.holds} ${if (s.holds == 1) "volta" else "volte"}. Resta seduto finché scende, e parlane con il medico se succede spesso.", color = MaterialTheme.colorScheme.onErrorContainer)
        }
        Rating(model, r, s)
        Note("Alzati con calma e bevi. Domani rispondi a Â«Come ti senti?Â»: la sessione si adatta.")
        BigButton("Chiudi") { model.close() }
    }
}
