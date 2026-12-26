@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package io.github.hackerinotrollerino.fulcro.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconToggleButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.hackerinotrollerino.fulcro.AppModel
import io.github.hackerinotrollerino.fulcro.core.AppData
import io.github.hackerinotrollerino.fulcro.core.Skin
import io.github.hackerinotrollerino.fulcro.core.SkinCheck
import io.github.hackerinotrollerino.fulcro.core.SkinCure
import io.github.hackerinotrollerino.fulcro.core.SkinDue
import io.github.hackerinotrollerino.fulcro.core.SkinExtra
import io.github.hackerinotrollerino.fulcro.core.SkinFeel
import io.github.hackerinotrollerino.fulcro.core.SkinGuide
import io.github.hackerinotrollerino.fulcro.core.SkinMoment
import io.github.hackerinotrollerino.fulcro.core.SkinStep
import io.github.hackerinotrollerino.fulcro.core.SkinTask
import io.github.hackerinotrollerino.fulcro.core.SkinTrend
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val date = DateTimeFormatter.ofPattern("d MMMM", Locale.ITALIAN)

/** L'ora di adesso, per sapere quale routine tocca. */
@Composable
private fun rememberClock(): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(rememberNow()), ZoneId.systemDefault())

private val SkinStep.icon: ImageVector get() = when (this) {
    SkinStep.LAVA_MATTINA, SkinStep.LAVA_SERA -> Segni.Sapone
    SkinStep.PROVA_MATTINA, SkinStep.PROVA_SERA, SkinStep.TRATTAMENTO -> Segni.Provetta
    SkinStep.CREMA_MATTINA, SkinStep.CREMA_SERA -> Segni.Crema
    SkinStep.SOLE -> Segni.Sole
    SkinStep.LABBRA_MATTINA, SkinStep.LABBRA_SERA -> Segni.Labbra
}
private val SkinStep.tint get() = when (this) {
    SkinStep.LAVA_MATTINA, SkinStep.LAVA_SERA -> Tint.TWO
    SkinStep.PROVA_MATTINA, SkinStep.PROVA_SERA, SkinStep.TRATTAMENTO, SkinStep.SOLE -> Tint.THREE
    else -> Tint.ONE
}
private val SkinExtra.icon: ImageVector get() = when (this) {
    SkinExtra.SHAMPOO, SkinExtra.FORFORA -> Segni.Doccia; SkinExtra.RASATURA, SkinExtra.LAMA -> Segni.Forbici; SkinExtra.NEI -> Segni.Occhio
}

/** La prima frase basta per ricordarsi cosa fare; il resto sta nella scheda del passo. */
private val SkinTask.brief get() = how.substringBefore(". ").removeSuffix(".") + "."

/** La pelle dentro Oggi: cosa tocca adesso, e un tasto per segnarla fatta. */
@Composable
fun SkinCard(model: AppModel, onOpen: () -> Unit) {
    val d = model.data
    val now = rememberClock()
    val day = Skin.day(now)
    val moment = remember(d, now) { Skin.now(d, now) }
    val tasks = remember(d, day, moment) { Skin.routine(d, day, moment) }
    val done = Skin.kept(d, day, moment)
    val haptic = LocalHapticFeedback.current
    Panel(Modifier.clip(RoundedCornerShape(28.dp)).clickable(onClickLabel = "Apri Pelle", onClick = onOpen)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            RoundIcon(Segni.Viso, if (done) Tint.ONE else Tint.THREE, 72.dp)
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Text("Pelle, ${moment.label.lowercase()}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Text(if (done) (if (moment == SkinMoment.MATTINA) "Fatta. A stasera." else "Fatta. Buona notte.") else tasks.filterNot { it.optional }.map { it.short }.sentence(), style = MaterialTheme.typography.titleMediumEmphasized)
            }
            if (!done) FilledTonalIconButton({ haptic.performHapticFeedback(HapticFeedbackType.Confirm); model.skinRoutine(day, moment) }, IconButtonDefaults.shapes(), Modifier.size(56.dp)) {
                Icon(Segni.Fatto, "Segna fatta la routine", Modifier.size(28.dp))
            }
        }
    }
}

@Composable
fun SkinScreen(model: AppModel, padding: PaddingValues, areas: @Composable () -> Unit, onSetup: () -> Unit) {
    val d = model.data
    val now = rememberClock()
    val day = Skin.day(now)
    val turn = remember(d.skin, day, now.hour) { Skin.now(d, now) }
    var moment by remember(turn, day) { mutableStateOf(turn) }
    var sheet by remember { mutableStateOf<(@Composable () -> Unit)?>(null) }
    val close = { sheet = null }
    if (!Skin.ready(d)) return Page("Cura", padding) {
        item("aree") { areas() }
        item("inizio") { Begin(onSetup) }
        item("guida") { Guide(d) { sheet = it }; sheet?.invoke() }
    }
    val tasks = remember(d, day, moment) { Skin.routine(d, day, moment) }
    Page("Cura", padding) {
        item("aree") { areas() }
        item("routine") { Routine(d, day, moment, tasks, { moment = it }, { step, on -> model.skinStep(day, step, on) }, { model.skinRoutine(day, moment) }) { t -> sheet = { StepSheet(d, t, close) } } }
        if (Skin.asks(d, day)) item("controllo") { Check(d, day, model::skinCheck) }
        else Skin.verdict(d, day)?.let { text -> item("esito") { Verdict(text, (if (d.skinChecks.last().date == day) ({ model.skinUncheck(day) }) else null)) } }
        if (d.skin.cure != null || Skin.suggest(d.skin) != null) item("trattamento") { Treatment(model, d, day) { sheet = { StartSheet(d, day, close) { cure -> close(); model.skin { it.copy(cure = cure) } } } } }
        val cautions = d.skin.cautions.sorted()
        if (cautions.isNotEmpty()) item("attenzioni") { Group("Da ricordare") { for (c in cautions) row(c.label, c.advice, Segni.Scudo, Tint.ALERT) } }
        item("ogni-tanto") { Sometimes(d, day, model::skinExtra) { x -> sheet = { ExtraSheet(d, x, close) } } }
        item("costanza") { Kept(d, day) }
        item("guida") { Guide(d) { sheet = it } }
        item("profilo") { Group { row("La tua pelle e gli avvisi", "Cambia le risposte o l'ora dei promemoria.", Segni.Persona, Tint.ONE, onSetup) } }
    }
    sheet?.invoke()
}

@Composable
private fun Begin(onSetup: () -> Unit) = Panel(color = MaterialTheme.colorScheme.primaryContainer) {
    Text("Una routine per la tua pelle", style = MaterialTheme.typography.headlineMediumEmphasized)
    Text("Poche domande, poi due o tre minuti la mattina e la sera. Solo quello che ha prove dietro: viso, labbra, barba e capelli.", style = MaterialTheme.typography.bodyLarge)
    BigButton("Comincia", Modifier.fillMaxWidth(), Segni.CuraPiena, 72.dp, onClick = onSetup)
}

/** La routine di adesso, da spuntare: un passo alla volta o tutta insieme. */
@Composable
private fun Routine(
    d: AppData, day: LocalDate, moment: SkinMoment, tasks: List<SkinTask>, onMoment: (SkinMoment) -> Unit, onStep: (SkinStep, Boolean) -> Unit, onAll: () -> Unit, onOpen: (SkinTask) -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    val haptic = LocalHapticFeedback.current
    val done = Skin.done(d, day)
    val morning = moment == SkinMoment.MATTINA
    // Non un altro selettore: sotto a quello delle parti della cura si confonderebbero.
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(if (morning) "La mattina" else "La sera", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineMediumEmphasized)
        SmallButton(if (morning) "Vedi la sera" else "Vedi la mattina") { onMoment(if (morning) SkinMoment.SERA else SkinMoment.MATTINA) }
    }
    Group {
        for (t in tasks) custom({ RoundIcon(t.step.icon, t.step.tint) }, t.brief, { onOpen(t) }, {
            val on = t.step in done
            OutlinedIconToggleButton(on, { now -> if (now) haptic.performHapticFeedback(HapticFeedbackType.Confirm); onStep(t.step, now) }, IconButtonDefaults.toggleableShapes(), Modifier.size(48.dp).semantics { contentDescription = "Segna: ${t.title}" },
                colors = IconButtonDefaults.outlinedIconToggleButtonColors(checkedContainerColor = MaterialTheme.colorScheme.primary, checkedContentColor = MaterialTheme.colorScheme.onPrimary),
                border = if (on) null else BorderStroke(2.dp, MaterialTheme.colorScheme.outline)) { if (on) Icon(Segni.Fatto, null) }
        }, over = if (t.optional) "Facoltativo" else null) { Text(t.title, style = MaterialTheme.typography.titleMedium) }
    }
    if (tasks.any { it.step !in done && !it.optional }) BigButton("Tutto fatto", Modifier.fillMaxWidth(), Segni.Fatto, 72.dp) { haptic.performHapticFeedback(HapticFeedbackType.Confirm); onAll() }
    else Text(if (morning) "Mattina fatta. A stasera." else "Sera fatta. Buona notte.", Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.titleLargeEmphasized, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
    if (morning && !Skin.sunny(d, day)) Note("Protezione solare: in questi mesi basta sulla neve e in montagna. Torna qui da sola quando il sole è forte.", align = TextAlign.Center)
}

/** Una volta a settimana, mai di più. */
@Composable
private fun Check(d: AppData, day: LocalDate, onCheck: (SkinCheck) -> Unit) = Panel(color = MaterialTheme.colorScheme.secondaryContainer) {
    val judges = remember(d, day) { Skin.judges(d, day) }
    var feel by remember { mutableStateOf<SkinFeel?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Come sta la pelle?", style = MaterialTheme.typography.titleLargeEmphasized)
        Note("Te lo chiedo una volta a settimana.")
    }
    Choice(SkinFeel.entries, feel, { it.label }, { f -> if (judges) feel = f else onCheck(SkinCheck(day, f)) })
    feel?.let { f ->
        Text("E i brufoli o i segni, rispetto a quando hai iniziato?", style = MaterialTheme.typography.titleMedium)
        Choice(SkinTrend.entries, null, { it.label }, { t -> onCheck(SkinCheck(day, f, t)) })
    }
}

/** Cosa fare dopo l'ultimo controllo. [onUndo]: solo per quello di oggi. */
@Composable
private fun Verdict(text: String, onUndo: (() -> Unit)?) = Panel(color = MaterialTheme.colorScheme.tertiaryContainer) {
    Text(text, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleMedium)
    if (onUndo != null) TextButton(onUndo, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onTertiaryContainer)) { Text("Ho sbagliato risposta") }
}

/** Il trattamento: quale, quando si può cominciare e a che punto è. */
@Composable
private fun Treatment(model: AppModel, d: AppData, day: LocalDate, onStart: () -> Unit) {
    var stopping by remember { mutableStateOf(false) }
    val cure = d.skin.cure
    if (cure == null) {
        val active = Skin.suggest(d.skin) ?: return
        val wait = Skin.wait(d, day)
        return Panel(color = if (wait > 0) MaterialTheme.colorScheme.surfaceBright else MaterialTheme.colorScheme.secondaryContainer) {
            Text(if (wait > 0) "Il prossimo passo, fra ${n(wait, "giorno", "giorni")}" else "Aggiungi un trattamento", style = MaterialTheme.typography.titleLargeEmphasized)
            Text(if (wait > 0) "Prima due settimane di sola base, così la pelle è pronta. Poi: ${active.label.lowercase()}." else "Per te: ${active.label.lowercase()}. ${active.find}", style = MaterialTheme.typography.bodyLarge)
            if (wait > 0) SmallButton("Ho già una base: come si comincia", onClick = onStart) else BigButton("Come si comincia", onClick = onStart)
        }
    }
    val stage = remember(d, day) { Skin.stage(d, day) }
    Panel {
        Text(cure.active.label, style = MaterialTheme.typography.titleLargeEmphasized)
        when (stage) {
            null -> Text("In pausa: con quello che hai segnalato ne parli prima con il medico.", style = MaterialTheme.typography.bodyLarge)
            is Skin.Stage.Test -> Text("Prova sul braccio, ${if (stage.left == 1) "ultimo giorno" else "ancora ${stage.left} giorni"}. Se non succede niente passa al viso da solo.", style = MaterialTheme.typography.bodyLarge)
            is Skin.Stage.Rest -> Text(if (stage.again) "Ha irritato due volte: meglio smettere e chiedere al farmacista o al dermatologo." else "In pausa fino al ${stage.until.format(date)}: solo la base, poi si riparte piano.", style = MaterialTheme.typography.bodyLarge)
            is Skin.Stage.Going -> {
                ScoreBar("Settimana ${stage.week}", stage.day * 100 / Skin.VERDICT, null, shown = if (stage.day < Skin.VERDICT) "di 12" else "oltre le 12")
                Text((if (stage.tonight) "Stasera sì. " else "Stasera no. ") + when (stage.every) { 3 -> "Per ora ogni tre sere."; 2 -> "Adesso a sere alterne."; else -> "Ormai ogni sera." }, style = MaterialTheme.typography.titleMedium)
                Note(if (stage.day < Skin.FIRST_LOOK) "I primi effetti si vedono dopo 6-8 settimane. Fino ad allora non cambiare prodotto." else if (stage.day < Skin.VERDICT) "Il risultato si giudica a 12 settimane." else "Se funziona continua pure. Se non è cambiato niente, senti il dermatologo.")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (stage is Skin.Stage.Going) SmallButton("Mi irrita") { model.skinCheck(SkinCheck(day, SkinFeel.BRUCIA)) }
            SmallButton(if (stage is Skin.Stage.Test) "Ha reagito, smetto" else "Smetti") { stopping = true }
        }
    }
    if (stopping) AlertDialog({ stopping = false }, title = { Text("Smettere?") }, text = { Text("${cure.active.label} esce dalla routine. Se lo riprendi si riparte dalla prova sul braccio.") },
        confirmButton = { TextButton({ stopping = false; model.skin { it.copy(cure = null) } }) { Text("Smetti") } }, dismissButton = { TextButton({ stopping = false }) { Text("Annulla") } })
}

/** Shampoo, rasatura, lama e controllo della pelle. */
@Composable
private fun Sometimes(d: AppData, day: LocalDate, onDone: (LocalDate, SkinExtra, Boolean) -> Unit, onOpen: (SkinExtra) -> Unit) = Group("Ogni tanto") {
    for (x in Skin.extras(d, day)) extra(d, day, x, onDone, onOpen)
}

private fun GroupScope.extra(d: AppData, day: LocalDate, x: SkinDue, onDone: (LocalDate, SkinExtra, Boolean) -> Unit, onOpen: (SkinExtra) -> Unit) {
    val today = d.skinEvents.any { it.date == day && it.extra == x.extra }
    row(x.title, x.text, x.extra.icon, if (x.late) Tint.THREE else Tint.TWO, { onOpen(x.extra) }) {
        if (today) TextButton({ onDone(day, x.extra, false) }) { Text("Annulla") } else SmallButton(x.done) { onDone(day, x.extra, true) }
    }
}

/** Quante volte, e non quante di fila: un giorno saltato non deve sembrare una sconfitta. */
@Composable
private fun Kept(d: AppData, day: LocalDate) {
    val k = remember(d, day) { Skin.kept(d, day) }
    if (k.days < 3) return Note("Di solito ci vogliono circa due mesi perché venga da sé. Il trucco è agganciarla a qualcosa che fai già: dopo i denti.", Modifier.fillMaxWidth())
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Figure("${k.mornings}", if (k.mornings == 1) "mattina" else "mattine", Tint.TWO, Modifier.weight(1f))
            Figure("${k.evenings}", if (k.evenings == 1) "sera" else "sere", Tint.ONE, Modifier.weight(1f))
        }
        Note("Negli ultimi ${k.days} giorni. Un giorno saltato non cancella niente: si riprende e basta.")
    }
}

@Composable
private fun Guide(d: AppData, show: ((@Composable () -> Unit)?) -> Unit) = Group("Per saperne di più") {
    val close = { show(null) }
    row("Cosa cercare in etichetta", "Per scegliere bene con qualunque marca.", Segni.Info, Tint.TWO, { show { LabelSheet(d, close) } })
    row("Le abitudini che contano", "Dalla più utile alla meno utile.", Segni.Lampadina, Tint.THREE, { show { HabitSheet(d, close) } })
    row("Miti da lasciar perdere", "Scrub, 3 minuti, retinolo a vent'anni.", Segni.Vietato, Tint.ONE, { show { MythSheet(close) } })
    row("Quando serve il medico", "I segnali da non ignorare.", Segni.Malessere, Tint.ALERT, { show { DoctorSheet(close) } })
    row("Da dove vengono i consigli", "Le fonti, da aprire e leggere.", Segni.Libro, Tint.TWO, { show { SourceSheet(close) } })
}

/** A fine sessione: togliere il sudore, senza promettere più di quello che si sa. */
@Composable
fun AfterSweat(model: AppModel) {
    val d = model.data
    if (!Skin.ready(d)) return
    val now = rememberClock()
    Panel {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            RoundIcon(Segni.Viso, Tint.THREE, 48.dp)
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Text("Togli il sudore dal viso", style = MaterialTheme.typography.titleMediumEmphasized)
                Note(SkinGuide.sweat(now.hour >= 18 && !Skin.kept(d, Skin.day(now), SkinMoment.SERA)))
            }
        }
    }
}
