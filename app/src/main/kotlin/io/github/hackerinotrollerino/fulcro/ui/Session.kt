package io.github.hackerinotrollerino.fulcro.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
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
import io.github.hackerinotrollerino.fulcro.core.Step
import io.github.hackerinotrollerino.fulcro.core.Symptom

@Composable
fun SessionScreen(model: AppModel) {
    val r = model.runner ?: return
    val s = model.live ?: return
    var told by remember { mutableStateOf<Symptom?>(null) }
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    BackHandler { if (s.phase == Phase.FINE) model.close() else model.act { it.pause(model.now) } }
    when (s.phase) {
        Phase.FERMO -> Hold(model, r, s)
        Phase.FINE -> Summary(model, r, s)
        else -> {
            val working = s.phase == Phase.SERIE
            val color by animateColorAsState(if (working) MaterialTheme.colorScheme.inverseSurface else MaterialTheme.colorScheme.background, tween(220), label = "pannello")
            DarkStatusIcons()
            CompositionLocalProvider(LocalContentColor provides if (working) MaterialTheme.colorScheme.inverseOnSurface else MaterialTheme.colorScheme.onBackground) {
                StagePane(0.5f, color, stage = { Overlay(model, r, s) }, footer = {
                    when (s.phase) {
                        Phase.PRONTO -> WorkButton(if (s.set == 1) "Inizia" else "Inizia la serie ${s.set}") { model.act { it.start(model.now) } }
                        Phase.SERIE -> MainButton(if (r.item.exercise.dose is Dose.Reps) "Fatto" else "Ferma", color = MaterialTheme.colorScheme.inverseOnSurface, ink = MaterialTheme.colorScheme.inverseSurface) { model.act { it.stopSet(model.now) } }
                        else -> MainButton("Salta il recupero") { model.startSet() }
                    }
                }) {
                    // Il colore di sfondo è a metà strada durante il passaggio: quello dei testi lo decide la fase.
                    CompositionLocalProvider(LocalContentColor provides if (working) MaterialTheme.colorScheme.inverseOnSurface else MaterialTheme.colorScheme.onBackground) {
                        Column(Modifier.arrive(s.phase to s.index), Arrangement.spacedBy(14.dp)) {
                            when (s.phase) {
                                Phase.PRONTO -> Ready(r, s)
                                Phase.SERIE -> Working(model, r, s)
                                else -> Resting(model, r, s)
                            }
                        }
                    }
                }
            }
        }
    }
    if (s.pausedAt != null && !model.askSymptom && told == null) Sheet("In pausa", "Il tempo è fermo.", { model.act { it.unpause(model.now) } }) {
        WorkButton("Continua") { model.act { it.unpause(model.now) } }
        Spacer(Modifier.height(4.dp))
        SheetRow("Salta questo esercizio") { model.act { it.skipExercise(model.now) } }
        SheetRow("Non sto bene") { model.askSymptom = true }
        SheetRow("Termina la sessione") { model.act { it.end() } }
    }
    if (model.askSymptom) SymptomSheet("Cosa senti?", { model.askSymptom = false }) { x ->
        model.askSymptom = false
        told = x
        model.report(x)
    }
    told?.let { Told(it) { told = null; model.close() } }
}

/** Sopra il palco: avanzamento, battito, voce e pausa. */
@Composable
private fun BoxScope.Overlay(model: AppModel, r: SessionRunner, s: SessionState) {
    StageView(r.item.exercise, Modifier.fillMaxSize(), playing = s.pausedAt == null, covered = covered(42.dp, 34.dp))
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(12.dp), Arrangement.spacedBy(10.dp)) {
        Beam(r.plan.items, r::progress, Modifier.padding(horizontal = 4.dp), done = Color(0xFFE0561A), ink = Color(0xFF10272D), label = "Esercizio ${s.index + 1} di ${r.plan.items.size}")
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            HeartPill(model, s, r.plan.policy.maxHeartRate, r)
            Spacer(Modifier.weight(1f))
            StageButton(if (model.data.voice) Segni.Voce else Segni.Muto, if (model.data.voice) "Spegni la voce" else "Accendi la voce") { model.speak(!model.data.voice) }
            StageButton(Segni.Pausa, "Pausa") { model.act { it.pause(model.now) } }
        }
    }
}

private fun fresh(model: AppModel, s: SessionState): Int? = s.bpm?.takeIf { model.now - s.bpmAt < SessionRunner.BATTITO_VECCHIO_MS }

@Composable
private fun HeartPill(model: AppModel, s: SessionState, limit: Int?, r: SessionRunner) {
    val bpm = fresh(model, s)
    if (bpm == null) {
        // Detto una volta all'inizio basta: chi si allena senza orologio non deve rileggerlo per mezz'ora.
        val text = if (s.bpm != null) "Battito perso" else if (model.watchName != null) "Aspetto il battito" else if (model.now - r.startedAt < 12_000) "Senza orologio" else return
        StageLabel { Icon(Segni.Cuore, null, Modifier.size(18.dp), tint = LocalContentColor.current.copy(alpha = 0.45f)); Text(text, style = MaterialTheme.typography.labelLarge) }
        return
    }
    val status = Safety.heartStatus(bpm, limit)
    val alarm = status == HeartStatus.OLTRE
    StageLabel(Modifier.semantics(mergeDescendants = true) { contentDescription = "Battito $bpm" }, if (alarm) Color(0xFFB3261E) else Color(0xE8FFFFFF)) {
        Icon(Segni.Cuore, null, Modifier.size(20.dp), tint = if (alarm) Color.White else Color(0xFFE0561A))
        Text("$bpm", style = MaterialTheme.typography.titleLarge)
        if (status == HeartStatus.VICINO) Text("Rallenta", style = MaterialTheme.typography.labelLarge)
        if (alarm) Text("Oltre $limit", style = MaterialTheme.typography.labelLarge)
    }
}

/** Nome a sinistra, dose grande a destra: si capisce cosa fare con un'occhiata. */
@Composable
private fun Title(r: SessionRunner, s: SessionState) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
    val e = r.item.exercise
    Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
        Text(e.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
        Note(if (r.item.sets > 1) "Serie ${s.set} di ${r.item.sets}" else r.item.block.label)
    }
    Column(horizontalAlignment = Alignment.End) {
        Text("${s.target}", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
        Note((if (e.dose is Dose.Reps) "ripetizioni" else "secondi") + if (e.dose.perSide) "\nper lato" else "", align = TextAlign.End)
    }
}

@Composable
private fun Ready(r: SessionRunner, s: SessionState) {
    val e = r.item.exercise
    Title(r, s)
    // Alla prima serie serve sapere come si fa, dalla seconda cosa correggere.
    if (s.set == 1) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { e.steps.forEachIndexed { i, step -> Numbered(i + 1, step) } }
    else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Occhio a non", style = MaterialTheme.typography.titleMedium)
        e.mistakes.forEach { Text(it.replaceFirstChar(Char::lowercase), style = MaterialTheme.typography.bodyLarge) }
    }
    Note(e.breathing)
}

@Composable
private fun ColumnScope.Working(model: AppModel, r: SessionRunner, s: SessionState) {
    val e = r.item.exercise
    val timed = r.timed(model.now)
    val waiting = timed != null && timed.step != Step.TIENI
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(e.name, Modifier.weight(1f).padding(end = 12.dp), style = MaterialTheme.typography.titleLarge)
        if (r.item.sets > 1) Text("${s.set} di ${r.item.sets}", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.inversePrimary)
    }
    val big = when { timed == null -> "${s.target}"; waiting -> "${(timed.leftMs + 999) / 1000}"; else -> clock(timed.leftMs) }
    Text(big, Modifier.align(Alignment.CenterHorizontally), style = MaterialTheme.typography.displayLarge, maxLines = 1,
        color = if (waiting) MaterialTheme.colorScheme.tertiary.bright() else LocalContentColor.current)
    Text(when {
        timed == null -> if (e.dose.perSide) "ripetizioni per lato" else "ripetizioni"
        timed.step == Step.PREPARATI -> "Mettiti in posizione"
        timed.step == Step.CAMBIA -> "Cambia lato"
        e.dose.perSide -> if (timed.second) "Secondo lato" else "Primo lato"
        else -> "Avanti così"
    }, Modifier.align(Alignment.CenterHorizontally).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.headlineSmall)
    if (timed != null) Drain(timed.leftMs.toFloat() / timed.totalMs, if (waiting) MaterialTheme.colorScheme.tertiary.bright() else MaterialTheme.colorScheme.inverseOnSurface)
    Note(e.breathing, Modifier.align(Alignment.CenterHorizontally), TextAlign.Center)
}

/** L'arancio pieno del tema chiaro è troppo scuro per i testi sulla copertina petrolio. */
private fun Color.bright() = Color(red.coerceAtLeast(1f), green.coerceAtLeast(0.604f), blue.coerceAtLeast(0.384f), 1f)

/** Barra che si svuota con il tempo che resta. */
@Composable
private fun Drain(left: Float, color: Color) {
    val shown by animateFloatAsState(left, tween(200, easing = LinearEasing), label = "tempo")
    Canvas(Modifier.fillMaxWidth().height(10.dp)) {
        val round = CornerRadius(size.height / 2)
        drawRoundRect(color.copy(alpha = 0.22f), cornerRadius = round)
        if (shown > 0.001f) drawRoundRect(color, size = Size((size.width * shown).coerceAtLeast(size.height), size.height), cornerRadius = round)
    }
}

@Composable
private fun Resting(model: AppModel, r: SessionRunner, s: SessionState) {
    val left = r.remaining(model.now) ?: 0
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
            Text("Recupero", style = MaterialTheme.typography.headlineSmall)
            Note(if (s.set > 1) "Poi la serie ${s.set} di ${r.item.sets}" else "Poi ${r.item.exercise.name}, ${r.item.exercise.dose.label(s.target, true)}")
        }
        Text(clock(left), style = MaterialTheme.typography.displayMedium)
    }
    Drain(if (s.restMs == 0L) 0f else left.toFloat() / s.restMs, MaterialTheme.colorScheme.primary)
    Rating(model, r, s)
}

/** Fatica percepita e ripetizioni vere dell'ultima serie: sono i due dati con cui l'app sceglie la prossima volta. */
@Composable
private fun Rating(model: AppModel, r: SessionRunner, s: SessionState) {
    val done = s.toRate?.let { r.records.getOrNull(it) } ?: return
    val felt = Feel.entries.firstOrNull { it.rpe == done.rpe }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Asked("Quanto è stata dura?", felt?.label)
        Scale(Feel.entries, felt, { it.label }, model::rate, chosen = MaterialTheme.colorScheme.tertiary, chosenInk = MaterialTheme.colorScheme.onTertiary) { v, ink -> Notches(v.ordinal + 1, 5, ink) }
        if (felt == null) Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { Note(Feel.entries.first().label); Note(Feel.entries.last().label) }
        else if (felt.rpe > r.plan.policy.maxRpe) Note("Oltre il previsto di oggi: più recupero e serie più corte.")
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        val seconds = Catalog.get(done.exerciseId).dose is Dose.Seconds
        Text(if (seconds) "Secondi fatti" else "Ripetizioni fatte", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        RoundButton(Segni.Meno, "Una in meno") { model.correct(done.done - 1) }
        Text("${done.done}", Modifier.padding(horizontal = 6.dp), style = MaterialTheme.typography.headlineSmall)
        RoundButton(Segni.Piu, "Una in più") { model.correct(done.done + 1) }
    }
}

@Composable
private fun RoundButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) =
    androidx.compose.material3.FilledIconButton(onClick, Modifier.size(48.dp), colors = androidx.compose.material3.IconButtonDefaults.filledIconButtonColors(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)) {
        Icon(icon, label)
    }

@Composable
private fun Hold(model: AppModel, r: SessionRunner, s: SessionState) {
    val bpm = fresh(model, s)
    val limit = r.plan.policy.maxHeartRate
    val ready = r.canResume(model.now)
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onErrorContainer) {
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer).statusBarsPadding().navigationBarsPadding().padding(24.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                Text("Fermati e siediti", Modifier.semantics { liveRegion = LiveRegionMode.Assertive; heading() }, style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
                Text(bpm?.toString() ?: "–", style = MaterialTheme.typography.displayLarge)
                Text("Hai superato il limite di $limit battiti. Respira lento, senza trattenere il fiato.", textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
                Text(when {
                    ready && s.holds >= SessionRunner.FERMATE_MASSIME -> "Seconda fermata: per oggi resta solo il defaticamento."
                    ready -> "Il battito è sceso. Riprendi solo se ti senti bene."
                    bpm == null -> "Senza battito dall'orologio aspetta almeno 3 minuti."
                    else -> "Si riparte sotto ${limit?.minus(SessionRunner.DISCESA)}, dopo almeno un minuto."
                }, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
                if (model.now - s.since > 300_000 && !ready) EmergencyText()
            }
            MainButton("Riprendi", enabled = ready, color = MaterialTheme.colorScheme.onErrorContainer, ink = MaterialTheme.colorScheme.errorContainer) { model.act { it.resume(model.now) } }
            Row {
                val ink = LocalContentColor.current
                TextButton({ model.askSymptom = true }) { Text("Non sto bene", color = ink, style = MaterialTheme.typography.titleMedium) }
                TextButton({ model.act { it.end() } }) { Text("Basta per oggi", color = ink, style = MaterialTheme.typography.titleMedium) }
            }
        }
    }
}

@Composable
private fun Summary(model: AppModel, r: SessionRunner, s: SessionState) {
    val end = remember { model.now }
    val minutes = ((end - r.startedAt) / 60_000).toInt().coerceAtLeast(1)
    val beats = r.records.mapNotNull { it.hrAvg }
    val heart = model.data.sessions.lastOrNull()?.takeIf { it.startedAt == r.startedAt }?.heart.orEmpty()
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(Margine).arrive(Unit), Arrangement.spacedBy(16.dp)) {
            Panel(color = MaterialTheme.colorScheme.inverseSurface) {
                Text(if (r.records.isEmpty()) "Sessione chiusa" else "Fatto", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge)
                Beam(r.plan.items, { i -> if (r.plan.items[i].exercise.id in r.records.map { it.exerciseId }) 1f else 0f })
                Row(Modifier.fillMaxWidth()) {
                    Figure("$minutes", if (minutes == 1) "minuto" else "minuti", Modifier.weight(1f))
                    Figure("${r.records.size}", "serie", Modifier.weight(1f))
                    if (beats.isNotEmpty()) Figure("${beats.average().toInt()}", "battito medio", Modifier.weight(1f))
                }
            }
            if (s.holds > 0) Panel(color = MaterialTheme.colorScheme.errorContainer) {
                Text("Hai superato il limite ${n(s.holds, "volta", "volte")}. Resta seduto finché il battito scende.", style = MaterialTheme.typography.bodyLarge)
            }
            if (s.toRate != null) Panel { Heading("L'ultima serie"); Rating(model, r, s) }
            if (heart.size >= 6) Panel {
                Heading("Battito durante la sessione")
                LineChart(heart.map { Point(((it.at - r.startedAt) / 60_000f), it.bpm.toDouble(), "minuto ${(it.at - r.startedAt) / 60_000 + 1}") }, { "%.0f".format(it) }, heart.indices.maxBy { heart[it].bpm })
            }
            if (r.records.isNotEmpty()) Panel {
                Heading("Cosa hai fatto")
                for ((id, sets) in r.records.groupBy { it.exerciseId }) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
                    Text(Catalog.get(id).name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Text(sets.joinToString(", ") { "${it.done}" } + if (Catalog.get(id).dose is Dose.Seconds) " s" else "", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        MainButton("Chiudi", Modifier.padding(Margine, 8.dp, Margine, 16.dp)) { model.close() }
    }
}

@Composable
fun Figure(value: String, label: String, modifier: Modifier = Modifier) = Column(modifier.semantics(mergeDescendants = true) { }) {
    Text(value, style = MaterialTheme.typography.displaySmall)
    Note(label)
}

@Composable
fun SymptomSheet(title: String, onDismiss: () -> Unit, onPick: (Symptom) -> Unit) =
    Sheet(title, "Con dolore al petto o svenimento chiama subito il 112.", onDismiss) { Symptom.entries.forEach { x -> SheetRow(x.label) { onPick(x) } } }

/** Cosa fare dopo aver segnalato un sintomo. */
@Composable
fun Told(symptom: Symptom, onClose: () -> Unit) {
    val context = LocalContext.current
    if (symptom.serious) AlertDialog(
        onDismissRequest = {},
        containerColor = MaterialTheme.colorScheme.errorContainer,
        titleContentColor = MaterialTheme.colorScheme.onErrorContainer,
        title = { Text("Fermati e siediti") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                EmergencyText()
                Text("Gli allenamenti restano in pausa finché non hai chiarito con il medico.", color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
                MainButton("Chiama il 112", color = MaterialTheme.colorScheme.error, ink = MaterialTheme.colorScheme.onError) { context.dialEmergency() }
            }
        },
        confirmButton = { TextButton(onClose) { Text("Ho capito, chiudi", color = MaterialTheme.colorScheme.onErrorContainer) } },
    ) else AlertDialog(
        onDismissRequest = {},
        title = { Text("Per oggi basta così") },
        text = { Text("Bevi e riposa. Domani la sessione sarà più leggera.") },
        confirmButton = { TextButton(onClose) { Text("Chiudi") } },
    )
}
