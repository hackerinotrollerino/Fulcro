@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package io.github.hackerinotrollerino.fulcro.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.hackerinotrollerino.fulcro.AppModel
import io.github.hackerinotrollerino.fulcro.core.Catalog
import io.github.hackerinotrollerino.fulcro.core.Dose
import io.github.hackerinotrollerino.fulcro.core.Feel
import io.github.hackerinotrollerino.fulcro.core.HeartSample
import io.github.hackerinotrollerino.fulcro.core.HeartStatus
import io.github.hackerinotrollerino.fulcro.core.Phase
import io.github.hackerinotrollerino.fulcro.core.Safety
import io.github.hackerinotrollerino.fulcro.core.SessionRunner
import io.github.hackerinotrollerino.fulcro.core.SessionState
import io.github.hackerinotrollerino.fulcro.core.SetRecord
import io.github.hackerinotrollerino.fulcro.core.Step
import io.github.hackerinotrollerino.fulcro.core.Symptom

private const val NOTIFICA = "notifica"

@Composable
fun SessionScreen(model: AppModel) {
    val r = model.runner ?: return
    val s = model.live ?: return
    var told by remember { mutableStateOf<Symptom?>(null) }
    KeepAwake()
    // Fuori dall'app la sessione si segue dalla notifica: il permesso si chiede una volta sola, la prima volta che serve.
    val ask = rememberAsk(ActivityResultContracts.RequestPermission()) { model.refresh() }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 && !model.nudged && NOTIFICA !in model.data.hidden) { model.hide(NOTIFICA); ask(Manifest.permission.POST_NOTIFICATIONS) }
    }
    BackHandler { if (s.phase == Phase.FINE) model.close() else model.act { it.pause(model.now) } }
    when (s.phase) {
        Phase.FERMO -> Hold(model, r, s)
        Phase.FINE -> Summary(model, r, s)
        else -> {
            // Il colore del pannello dice da lontano a che punto sei: lavoro, preparazione o riposo.
            val step = r.timed(model.now)?.step
            val tint = if (s.phase != Phase.SERIE) null else if (step == null || step == Step.TIENI) Tint.ONE else Tint.THREE
            val color by animateColorAsState(tint?.container ?: MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.motionScheme.defaultEffectsSpec(), label = "pannello")
            StagePane(0.46f, color, tint?.ink ?: MaterialTheme.colorScheme.onSurface, stage = { Overlay(model, r, s) }, footer = {
                when (s.phase) {
                    Phase.PRONTO -> Controls(model, if (s.set == 1) "Inizia" else "Serie ${s.set}", Segni.Avvia) { model.forward { it.start(model.now) } }
                    Phase.SERIE -> if (r.item.exercise.dose is Dose.Reps) Controls(model, "Fatto", Segni.Fatto) { model.forward { it.stopSet(model.now) } }
                    else Controls(model, "Ferma", Segni.Ferma) { model.forward { it.stopSet(model.now) } }
                    else -> Controls(model, "Vai subito", Segni.Salta) { model.startSet() }
                }
            }, low = 120.dp) {
                Column(Modifier.arrive(s.phase to s.index), Arrangement.spacedBy(16.dp)) {
                    when (s.phase) {
                        Phase.PRONTO -> Ready(model, r, s)
                        Phase.SERIE -> Working(model, r, s)
                        else -> Resting(model, r, s)
                    }
                }
            }
        }
    }
    if (s.pausedAt != null && !model.askSymptom && told == null) Sheet("In pausa", "Il tempo è fermo.", { model.act { it.unpause(model.now) } }) {
        BigButton("Continua", Modifier.fillMaxWidth(), Segni.Avvia) { model.act { it.unpause(model.now) } }
        Group {
            row("Salta questo esercizio", icon = Segni.Salta, tint = Tint.ONE, onClick = { model.act { it.skipExercise(model.now) } })
            row("Non sto bene", icon = Segni.Malessere, tint = Tint.ALERT, onClick = { model.askSymptom = true })
            row("Termina la sessione", icon = Segni.Chiudi, onClick = { model.act { it.end(model.now) } })
        }
    }
    if (model.askSymptom) SymptomSheet("Cosa senti?", { model.askSymptom = false }) { x ->
        model.askSymptom = false
        told = x
        model.report(x)
    }
    told?.let { Told(it) { told = null; model.close() } }
}

/** Pausa a sinistra e azione della fase a destra: premuto un tasto, l'altro gli fa spazio. */
@Composable
private fun Controls(model: AppModel, text: String, icon: ImageVector, onClick: () -> Unit) {
    val pause = remember { MutableInteractionSource() }
    val main = remember { MutableInteractionSource() }
    val tall = 88.dp
    ButtonGroup({}, Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        customItem({
            FilledTonalIconButton({ model.act { it.pause(model.now) } }, IconButtonDefaults.shapes(), Modifier.weight(0.42f).height(tall).animateWidth(pause),
                colors = IconButtonDefaults.filledTonalIconButtonColors(MaterialTheme.colorScheme.surfaceBright, MaterialTheme.colorScheme.onSurface), interactionSource = pause) { Icon(Segni.Pausa, "Pausa", Modifier.size(32.dp)) }
        }, {})
        customItem({ BigButton(text, Modifier.weight(1f).animateWidth(main), icon, tall, source = main, onClick = onClick) }, {})
    }
}

/** Sopra il palco: avanzamento, battito e voce. */
@Composable
private fun BoxScope.Overlay(model: AppModel, r: SessionRunner, s: SessionState) {
    // Nella finestra bassa di uno schermo diviso il posto serve al conto alla rovescia: restano i comandi, senza il robot.
    BoxWithConstraints(Modifier.fillMaxSize()) { if (maxHeight > 200.dp) StageView(r.item.exercise, Modifier.fillMaxSize(), playing = s.pausedAt == null, covered = covered(56.dp, 40.dp), thrifty = true) }
    val items = r.plan.items
    val total = items.sumOf { it.seconds }
    val progress by animateFloatAsState(items.indices.sumOf { (items[it].seconds * r.progress(it)).toDouble() }.toFloat() / total, MaterialTheme.motionScheme.slowSpatialSpec(), label = "avanzamento")
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 6.dp), Arrangement.spacedBy(8.dp)) {
        Surface(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "Esercizio ${s.index + 1} di ${items.size}" }, CircleShape, MaterialTheme.colorScheme.surfaceBright.copy(alpha = 0.92f)) {
            Row(Modifier.height(44.dp).padding(horizontal = 18.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                LinearWavyProgressIndicator({ progress }, Modifier.weight(1f))
                Text("${s.index + 1} di ${items.size}", style = MaterialTheme.typography.labelLargeEmphasized)
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            HeartPill(model, s, r)
            StageButton(if (model.data.voice) Segni.Voce else Segni.Muto, if (model.data.voice) "Spegni la voce" else "Accendi la voce") { model.speak(!model.data.voice) }
        }
    }
}

private fun fresh(model: AppModel, s: SessionState): Int? = s.bpm?.takeIf { model.now - s.bpmAt < SessionRunner.BATTITO_VECCHIO_MS }

@Composable
private fun HeartPill(model: AppModel, s: SessionState, r: SessionRunner) {
    val bpm = fresh(model, s)
    val limit = r.plan.policy.maxHeartRate
    val status = Safety.heartStatus(bpm, limit)
    val colors = MaterialTheme.colorScheme
    val (back, ink) = when (status) { HeartStatus.OLTRE -> colors.error to colors.onError; HeartStatus.VICINO -> colors.errorContainer to colors.onErrorContainer; else -> colors.surfaceBright.copy(alpha = 0.92f) to colors.onSurface }
    // Detto una volta all'inizio basta: chi si allena senza orologio non deve rileggerlo per mezz'ora.
    val missing = if (bpm != null) null else if (s.bpm != null) "Battito perso" else if (model.watchName != null) "Aspetto il battito" else if (model.now - r.startedAt < 12_000) "Senza orologio" else { Spacer(Modifier); return }
    Surface(Modifier.semantics(mergeDescendants = true) { if (bpm != null) contentDescription = "Battito $bpm" }, CircleShape, back, ink) {
        Row(Modifier.height(48.dp).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Icon(Segni.Cuore, null, Modifier.size(22.dp), tint = if (status == HeartStatus.OLTRE || status == HeartStatus.VICINO) ink else colors.error)
            if (missing != null) Text(missing, style = MaterialTheme.typography.labelLarge)
            else {
                Text("$bpm", style = MaterialTheme.typography.titleLargeEmphasized)
                if (status == HeartStatus.VICINO) Text("Rallenta", style = MaterialTheme.typography.labelLarge)
                if (status == HeartStatus.OLTRE) Text("Oltre $limit", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun Ready(model: AppModel, r: SessionRunner, s: SessionState) {
    val e = r.item.exercise
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
            // Senza la voce dell'app è l'unico segno, per chi non vede, che il recupero è finito.
            Text(e.name, Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.headlineMediumEmphasized)
            Note(if (r.item.sets > 1) "Serie ${s.set} di ${r.item.sets}" else r.item.block.label)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text("${s.target}", style = figures(52), color = MaterialTheme.colorScheme.primary)
            Note((if (e.dose is Dose.Reps) "ripetizioni" else "secondi") + if (e.dose.perSide) "\nper lato" else "", align = TextAlign.End)
        }
    }
    // Il recupero dura poco e la domanda si perde: resta qui finché non si riparte.
    Rating(model, r, s, short = true)
    // Alla prima serie serve sapere come si fa, dalla seconda cosa correggere.
    if (s.set == 1) Group { e.steps.forEachIndexed { i, step -> custom({ Number(i + 1) }, null, null, null) { Text(step, style = MaterialTheme.typography.bodyLarge) } } }
    else Group("Da evitare") { e.mistakes.forEach { m -> custom({ RoundIcon(Segni.Chiudi, Tint.ALERT) }, null, null, null) { Text(m, style = MaterialTheme.typography.bodyLarge) } } }
}

@Composable
private fun ColumnScope.Working(model: AppModel, r: SessionRunner, s: SessionState) {
    val e = r.item.exercise
    val timed = r.timed(model.now)
    // Quanto prendono nome e istruzione: con il testo ingrandito vanno a capo, e il numero deve starci lo stesso.
    val density = LocalDensity.current
    var name by remember { mutableIntStateOf(with(density) { 28.dp.roundToPx() }) }
    var hint by remember { mutableIntStateOf(with(density) { 32.dp.roundToPx() }) }
    Row(Modifier.fillMaxWidth().onSizeChanged { name = it.height }.padding(horizontal = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(e.name, Modifier.weight(1f).padding(end = 12.dp), style = MaterialTheme.typography.titleLargeEmphasized)
        if (r.item.sets > 1) Text("${s.set} di ${r.item.sets}", style = MaterialTheme.typography.titleLarge)
    }
    val rep = if (model.data.pace && model.data.voice) r.paced(model.now) else null
    // Sta sopra il numero perché è un'istruzione: sotto sarebbe la prima a uscire da un pannello basso.
    Text(when {
        rep == r.total -> "Finite: premi Fatto"
        timed == null -> if (e.dose.perSide) "ripetizioni per lato" else "ripetizioni"
        timed.step == Step.PREPARATI -> "Mettiti in posizione"
        timed.step == Step.CAMBIA -> "Cambia lato"
        e.dose.perSide -> if (timed.second) "Secondo lato" else "Primo lato"
        else -> "Avanti così"
    }, Modifier.align(Alignment.CenterHorizontally).onSizeChanged { hint = it.height }.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.headlineSmallEmphasized, textAlign = TextAlign.Center)
    // Il numero prende l'altezza che resta sotto nome e istruzione, e in larghezza si riduce se non ci sta.
    val room = LocalRoom.current
    val tall = with(density) { minOf(140.sp.toDp(), ((room - 68.dp - (name + hint).toDp()) / 1.17f).coerceAtLeast(56.dp)) }
    Fitted(when { timed == null -> "${s.target}"; timed.step != Step.TIENI -> "${(timed.leftMs + 999) / 1000}"; else -> clock(timed.leftMs) }, figures(tall), Modifier.align(Alignment.CenterHorizontally))
    if (timed != null) Wave(timed.leftMs.toFloat() / timed.totalMs)
    // Con la voce accesa le ripetizioni hanno un ritmo: l'onda si accorcia di una alla volta.
    if (rep != null) Wave(1 - rep.toFloat() / r.total, beat = (e.dose as Dose.Reps).secondsPerRep * 1000)
    Note(e.breathing, Modifier.align(Alignment.CenterHorizontally), TextAlign.Center)
}

/** Onda che si accorcia con quello che resta. [beat]: ogni quanti millisecondi cambia [left], per arrivarci senza scatti. */
@Composable
private fun Wave(left: Float, thick: Dp = 8.dp, beat: Int = 200) {
    val shown by animateFloatAsState(left, tween(beat, easing = LinearEasing), label = "tempo")
    val stroke = with(LocalDensity.current) { Stroke(thick.toPx(), cap = StrokeCap.Round) }
    val ink = LocalContentColor.current
    // Cambia a ogni fotogramma: dichiarato a TalkBack lo terrebbe occupato, e Pausa e Ferma non si raggiungerebbero più. Il numero dice già la stessa cosa.
    LinearWavyProgressIndicator({ shown }, Modifier.fillMaxWidth().height(thick * 2.4f).clearAndSetSemantics { }, ink, ink.copy(alpha = 0.2f), stroke, stroke, gapSize = thick)
}

@Composable
private fun Resting(model: AppModel, r: SessionRunner, s: SessionState) {
    val left = r.remaining(model.now) ?: 0
    val turn by rememberInfiniteTransition(label = "biscotto").animateFloat(0f, 360f, infiniteRepeatable(tween(24_000, easing = LinearEasing)), label = "giro")
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
        Box(Modifier.size(104.dp), Alignment.Center) {
            Box(Modifier.fillMaxSize().rotate(turn).clip(MaterialShapes.Cookie12Sided.toShape()).background(MaterialTheme.colorScheme.secondaryContainer))
            Text(clock(left), style = figures(32.dp), maxLines = 1, softWrap = false, color = MaterialTheme.colorScheme.onSecondaryContainer)
        }
        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
            Text("Recupero", Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.headlineSmallEmphasized)
            Note(if (s.set > 1) "Poi la serie ${s.set} di ${r.item.sets}" else "Poi ${r.item.exercise.name}, ${r.item.exercise.dose.label(s.target, true)}")
        }
    }
    if (model.sip) SipRow(model::sipped)
    Rating(model, r, s)
}

/** Fatica percepita e ripetizioni vere dell'ultima serie: sono i due dati con cui l'app sceglie la prossima volta. [short]: solo la fatica. */
@Composable
private fun Rating(model: AppModel, r: SessionRunner, s: SessionState, short: Boolean = false) {
    val done = s.toRate?.let { r.records.getOrNull(it) } ?: return
    val felt = Feel.entries.firstOrNull { it.rpe == done.rpe }
    val exercise = Catalog.get(done.exerciseId)
    val seconds = exercise.dose is Dose.Seconds
    // Se intanto si è passati a un altro esercizio, dire di quale si parla.
    val other = s.phase != Phase.FINE && exercise.id != r.item.exercise.id
    Group {
        block {
            Asked(if (other) "${exercise.name}: quanto è stata dura?" else "Quanto è stata dura?", felt?.label)
            Choice(Feel.entries.reversed(), felt, { it.label }, model::rate) { Face(5 - it.ordinal) }
            Ends("Durissima", "Leggera")
            if (felt != null && felt.rpe > r.plan.policy.maxRpe) Note("Oltre il previsto di oggi: più recupero e serie più corte.")
        }
        if (!short) custom(null, null, null, {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilledTonalIconButton({ model.correct(done.done - 1) }, IconButtonDefaults.shapes(), Modifier.size(48.dp)) { Icon(Segni.Meno, "Una in meno") }
                Text("${done.done}", Modifier.padding(horizontal = 14.dp), style = MaterialTheme.typography.headlineSmallEmphasized, color = MaterialTheme.colorScheme.onSurface)
                FilledTonalIconButton({ model.correct(done.done + 1) }, IconButtonDefaults.shapes(), Modifier.size(48.dp)) { Icon(Segni.Piu, "Una in più") }
            }
        }) { Text(if (seconds) "Secondi fatti" else "Ripetizioni fatte", style = MaterialTheme.typography.titleMedium) }
    }
}

@Composable
private fun Hold(model: AppModel, r: SessionRunner, s: SessionState) {
    val bpm = fresh(model, s)
    val limit = r.plan.policy.maxHeartRate
    val ready = r.canResume(model.now)
    val colors = MaterialTheme.colorScheme
    CompositionLocalProvider(LocalContentColor provides colors.onErrorContainer) {
        Column(Modifier.fillMaxSize().background(colors.errorContainer).statusBarsPadding().navigationBarsPadding().padding(24.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(20.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                Text("Fermati e siediti", Modifier.semantics { liveRegion = LiveRegionMode.Assertive; heading() }, style = MaterialTheme.typography.headlineLargeEmphasized, textAlign = TextAlign.Center)
                Box(Modifier.size(232.dp).clip(MaterialShapes.Heart.toShape()).background(colors.error), Alignment.Center) { Text(bpm?.toString() ?: "–", style = figures(72.dp), maxLines = 1, color = colors.onError) }
                Text("Hai superato il limite di $limit battiti. Respira lento, senza trattenere il fiato.", textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
                Text(when {
                    s.last -> if (ready) "Il battito è sceso. Era l'ultima serie." else "Era l'ultima serie: resta seduto finché il battito scende."
                    ready && s.holds >= SessionRunner.FERMATE_MASSIME -> "Seconda fermata: per oggi resta solo il defaticamento."
                    ready -> "Il battito è sceso. Riprendi solo se ti senti bene."
                    bpm == null -> "Senza battito dall'orologio aspetta almeno 3 minuti."
                    else -> "Si riparte sotto ${limit?.minus(SessionRunner.DISCESA)}, dopo almeno un minuto."
                }, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
                if (model.now - s.since > 300_000 && !ready) EmergencyText()
            }
            BigButton(if (s.last) "Vedi il riepilogo" else "Riprendi", Modifier.fillMaxWidth(), Segni.Avvia, 72.dp, ready, ButtonDefaults.buttonColors(colors.error, colors.onError)) { model.act { it.resume(model.now) } }
            Row {
                TextButton({ model.askSymptom = true }) { Text("Non sto bene", color = colors.onErrorContainer) }
                if (!s.last) TextButton({ model.act { it.end(model.now) } }) { Text("Basta per oggi", color = colors.onErrorContainer) }
            }
        }
    }
}

@Composable
private fun Summary(model: AppModel, r: SessionRunner, s: SessionState) {
    val minutes = remember { r.summary(model.now).minutes.coerceAtLeast(1) }
    val beats = r.records.mapNotNull { it.hrAvg }
    val heart = r.beats
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer).statusBarsPadding().navigationBarsPadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(Margine).arrive(Unit), Arrangement.spacedBy(20.dp)) {
            if (r.records.isEmpty()) Row(Modifier.padding(horizontal = 8.dp, vertical = 12.dp), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
                Box(Modifier.size(96.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(MaterialTheme.colorScheme.surfaceContainerHighest), Alignment.Center) {
                    Icon(Segni.Chiudi, null, Modifier.size(52.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("Sessione chiusa", Modifier.semantics { heading() }, style = MaterialTheme.typography.displaySmallEmphasized)
            } else Reward(model.data, model.today, r.startedAt, r.records.size)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Figure("$minutes", if (minutes == 1) "minuto" else "minuti", Tint.ONE, Modifier.weight(1f))
                Figure("${r.records.size}", "serie", Tint.TWO, Modifier.weight(1f))
                if (beats.isNotEmpty()) Figure("${beats.average().toInt()}", "battito medio", Tint.THREE, Modifier.weight(1.2f))
                model.kcal?.let { Figure("$it", "calorie", Tint.TWO, Modifier.weight(1f)) }
            }
            if (r.records.isNotEmpty()) { Refill(model, r.startedAt); AfterSweat(model) }
            if (s.holds > 0) Panel(color = MaterialTheme.colorScheme.errorContainer) {
                Text("Hai superato il limite ${n(s.holds, "volta", "volte")}. Resta seduto finché il battito scende.", style = MaterialTheme.typography.bodyLarge)
            }
            if (s.toRate != null) Rating(model, r, s)
            HeartTrace(heart, r.startedAt)
            if (r.records.isNotEmpty()) DoneSets("Cosa hai fatto", r.records)
        }
        BigButton("Chiudi", Modifier.fillMaxWidth().padding(Margine, 8.dp, Margine, 12.dp)) { model.close() }
    }
}

/** Il battito minuto per minuto; all'inizio è scelto il punto più alto. */
@Composable
fun HeartTrace(heart: List<HeartSample>, startedAt: Long) {
    if (heart.size < 6) return
    Panel(title = "Battito durante la sessione") {
        LineChart(heart.map { Point(((it.at - startedAt) / 60_000f), it.bpm.toDouble(), "minuto ${(it.at - startedAt) / 60_000 + 1}") }, { "%.0f".format(it) }, heart.indices.maxBy { heart[it].bpm })
    }
}

/** Le serie di una sessione, un esercizio per riga. [felt]: con lo sforzo dichiarato. */
@Composable
fun DoneSets(title: String, sets: List<SetRecord>, felt: Boolean = false) = Group(title) {
    for ((id, own) in sets.groupBy { it.exerciseId }) {
        val e = Catalog.find(id) ?: continue
        val notes = listOfNotNull(
            own.mapNotNull { it.rpe }.maxOrNull()?.takeIf { felt }?.let { rpe -> Feel.entries.firstOrNull { it.rpe == rpe }?.label },
            own.mapNotNull { it.hrPeak }.maxOrNull()?.takeIf { felt }?.let { "fino a $it battiti" }, "oltre il limite".takeIf { own.any { it.overLimit } },
        )
        row(e.name, notes.joinToString(", ").replaceFirstChar(Char::uppercase).ifEmpty { null }, trailing = {
            Text(own.joinToString(", ") { "${it.done}" } + if (e.dose is Dose.Seconds) " s" else "", style = MaterialTheme.typography.titleMediumEmphasized, color = MaterialTheme.colorScheme.onSurface)
        })
    }
}

@Composable
fun SymptomSheet(title: String, onDismiss: () -> Unit, onPick: (Symptom) -> Unit) =
    Sheet(title, "Con dolore al petto o svenimento chiama subito il 112.", onDismiss) { Group { Symptom.entries.forEach { x -> row(x.label, onClick = { onPick(x) }) } } }

/** Cosa fare dopo aver segnalato un sintomo. */
@Composable
fun Told(symptom: Symptom, onClose: () -> Unit) {
    val context = LocalContext.current
    val ink = MaterialTheme.colorScheme.onErrorContainer
    if (symptom.serious) AlertDialog(
        onDismissRequest = {},
        containerColor = MaterialTheme.colorScheme.errorContainer, titleContentColor = ink,
        title = { Text("Fermati e siediti") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                EmergencyText()
                Text("Gli allenamenti restano in pausa finché non hai chiarito con il medico.", color = ink, style = MaterialTheme.typography.bodyMedium)
                CallButton { context.dialEmergency() }
            }
        },
        confirmButton = { TextButton(onClose) { Text("Ho capito, chiudi", color = ink) } },
    ) else AlertDialog(
        onDismissRequest = {},
        title = { Text("Per oggi basta così") },
        text = { Text("Bevi e riposa. Domani la sessione sarà più leggera.") },
        confirmButton = { TextButton(onClose) { Text("Chiudi") } },
    )
}
