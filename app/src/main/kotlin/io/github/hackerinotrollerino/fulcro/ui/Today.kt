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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.hackerinotrollerino.fulcro.AppModel
import io.github.hackerinotrollerino.fulcro.BuildConfig
import io.github.hackerinotrollerino.fulcro.core.AppData
import io.github.hackerinotrollerino.fulcro.core.Dose
import io.github.hackerinotrollerino.fulcro.core.Exercise
import io.github.hackerinotrollerino.fulcro.core.Load
import io.github.hackerinotrollerino.fulcro.core.Plan
import io.github.hackerinotrollerino.fulcro.core.PlannedExercise
import io.github.hackerinotrollerino.fulcro.core.Skin
import io.github.hackerinotrollerino.fulcro.core.SkinMoment
import io.github.hackerinotrollerino.fulcro.core.Vitality
import io.github.hackerinotrollerino.fulcro.core.Water
import io.github.hackerinotrollerino.fulcro.core.Work
import io.github.hackerinotrollerino.fulcro.core.work
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dayFormat = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ITALIAN)
private val feelings = listOf("Molto stanco", "Stanco", "Normale", "Bene", "Ottimo")
private val durations = listOf(10, 15, 25, 35, 45)
private const val SALUTE = "salute"
private const val COPERTINA = "copertina"
private const val PELLE = "pelle"
private const val AVVISI = "avvisi"
private const val INSTAGRAM = "instagram"
private const val PROVA = "test-iniziale"
private const val CASA = "casa"
/** Dopo qualche sessione gli attrezzi si sono già corretti da soli, con «Cambia». */
private const val NUOVO = 5

@Composable
fun TodayScreen(model: AppModel, padding: PaddingValues, onOpen: (Exercise) -> Unit, onHealth: () -> Unit, onWater: () -> Unit, onSkin: () -> Unit, onScroll: () -> Unit, onTest: () -> Unit) {
    val d = model.data
    val today = model.today
    val plan = remember(d, today) { d.plan(today) }
    val done = d.sessions.any { it.date == today && it.counts }
    /** Allenato oggi, con Fulcro o con un'altra app: da qui in poi vengono prima acqua e pelle. */
    val moved = done || remember(d, today) { Vitality.of(d, today).doneToday }
    val list = rememberLazyListState()
    // Il tasto grande sta nella copertina; quando non si vede ne resta uno in basso, che non copre le serie. Per la lista la copertina
    // è visibile anche dietro la barra in basso: conta dove finisce il suo tasto ([edge] sopra il fondo). A sessione fatta non insiste: torna solo scorrendo.
    val (bar, edge) = with(LocalDensity.current) { padding.calculateBottomPadding().roundToPx() to 20.dp.roundToPx() }
    val coverGone by remember(moved, bar, edge) {
        derivedStateOf {
            (!moved || list.firstVisibleItemIndex > 0) && list.layoutInfo.run {
                visibleItemsInfo.isNotEmpty() && visibleItemsInfo.none { it.key == COPERTINA && it.offset + it.size - edge in 1..viewportEndOffset - bar }
            }
        }
    }
    // Quello che in Cura è già a posto si riduce a una riga, ma non sotto il dito: solo riaprendo la schermata.
    val water = remember(d, today) { Water.plan(d, today) }
    val drunk = water.drunk(today)
    val full = drunk >= water.goal
    val watered = remember(today) { full } && full
    val clock = rememberClock()
    val moment = remember(d, clock) { Skin.now(d, clock) }
    val cared = Skin.ready(d) && Skin.kept(d, Skin.day(clock), moment)
    val skinned = remember(moment, Skin.day(clock)) { cared } && cared
    var swapping by remember { mutableStateOf<PlannedExercise?>(null) }
    Box(Modifier.fillMaxSize()) {
        Page("Oggi", padding, today.format(dayFormat).replaceFirstChar(Char::uppercase), list, bottom = 112.dp) {
            fun care() {
                if (!watered) item("acqua") { WaterCard(model, onWater) }
                if (Water.ask(d, today) && !model.mute) item(Water.ASK) { WaterAsk(model) }
                if (skinned) Unit
                else if (Skin.ready(d)) item(PELLE) { SkinCard(model, onSkin) }
                else if (PELLE !in d.hidden) item(PELLE) { Invite("Aggiungi la cura della pelle", "Poche domande e hai la tua routine: due o tre minuti, mattina e sera.", "Comincia", onSkin) { model.hide(PELLE) } }
                if (model.scrollSeen && model.scrollHere) item(INSTAGRAM) { ScrollCard(model, onScroll) }
                // Un invito alla volta.
                else if (model.scrollHere && INSTAGRAM !in d.hidden && (Skin.ready(d) || PELLE in d.hidden)) item(INSTAGRAM) { Invite("Quanto tempo se ne va su Instagram?", "Fulcro lo conta, e ti dà un respiro prima di entrare.", "Vediamo", onScroll) { model.hide(INSTAGRAM) } }
                if (watered || skinned) item("a posto") {
                    Group {
                        if (watered) custom({ RoundIcon(Segni.GocciaPiena, Tint.ONE) }, null, onWater, { FilledTonalIconButton({ model.drink(d.water.glass) }) { Icon(Segni.Piu, "Segna ${Water.amount(d.water.glass)}") } }) { Text("Acqua: ${Water.amount(drunk)}, sei a posto", style = MaterialTheme.typography.titleMedium) }
                        if (skinned) row(if (moment == SkinMoment.MATTINA) "Pelle: fatta, a stasera" else "Pelle: fatta, buona notte", null, Segni.Viso, Tint.ONE, onSkin)
                    }
                }
            }
            /** La sessione di oggi, e quello che la riguarda. */
            fun cover(plan: Plan.Session) {
                item(COPERTINA) { Cover(d, today, plan, done) { model.start(plan) } }
                model.news?.let { text -> item("novita") { News(text, model::readNews) } }
                if (CASA !in d.hidden && d.sessions.size < NUOVO) item(CASA) { AtHome(model) { model.hide(CASA) } }
                val remind = d.reminders.on && !model.nudged && AVVISI !in d.hidden
                // Un invito alla volta. Finita la prima sessione conta di più tornare domani che fare il test.
                if (d.testDate == null && PROVA !in d.hidden && !(remind && d.sessions.any { it.counts })) item(PROVA) { Invite("Prima volta? Fai il test", "8 prove, circa 10 minuti: decide da che livello parti. Senza, il livello si corregge da solo con i tuoi voti.", "Inizia il test", onTest) { model.hide(PROVA) } }
                else if (remind) item(AVVISI) { Invite("Ti ricordo io quando allenarti?", "Un avviso al giorno all'ora giusta, e mai se ti sei già allenato.", "Sì, avvisami", askToNotify(model)) { model.hide(AVVISI) } }
                else if (model.healthAvailable && model.healthGranted.isEmpty() && SALUTE !in d.hidden) item(SALUTE) { ConnectHealth(model) }
            }
            item("settimana") { HealthCard(d, today, onHealth) }
            if (model.saveFailed) item("salvataggio") { Trouble("Non riesco a salvare", "Forse lo spazio sul telefono è finito. Finché non riesce, chiudendo l'app perdi le ultime modifiche.", "Riprova", model::retrySave) }
            model.broken.lastOrNull()?.takeIf { it.name !in d.hidden }?.let { file ->
                item("illeggibile") { Trouble("Alcuni dati non si leggevano", "Quello che si leggeva è al suo posto. Il file di prima è da parte: lo trovi nel Profilo, in \"I tuoi dati\".", "Ho capito") { model.hide(file.name) } }
            }
            // Prima quello che manca: finché oggi non ti sei allenato la sessione sta in alto, poi salgono acqua e pelle.
            when (plan) {
                is Plan.Blocked -> { item("pausa") { Blocked(plan, model::clearSymptoms) }; care() }
                is Plan.Session -> {
                    if (moved) { care(); cover(plan) } else { cover(plan); care() }
                    item("adatta") {
                        Group("Adatta la sessione") {
                            block {
                                Asked("Quanto tempo hai?", "${d.minutes} minuti")
                                Choice(durations, d.minutes, { "$it minuti" }, { v -> model.update { it.copy(minutes = v) } }) { Text("$it", style = MaterialTheme.typography.titleMediumEmphasized) }
                            }
                            block {
                                val feeling = d.feelings[today]
                                Asked("Come ti senti?", feeling?.let { feelings[it - 1] })
                                Choice((1..5).toList(), feeling, { feelings[it - 1] }, { v -> model.update { it.copy(feelings = it.feelings + (today to v)) } }) { Face(it) }
                                Ends("Molto stanco", "Ottimo")
                            }
                        }
                    }
                    for ((block, items) in plan.items.groupBy { it.block }) item(block.name) {
                        Group(block.label, Modifier.animateItem()) { items.forEach { p -> planned(p, { swapping = p }) { onOpen(p.exercise) } } }
                    }
                }
            }
        }
        AnimatedVisibility(coverGone && plan is Plan.Session, Modifier.align(Alignment.BottomCenter), enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
            Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer).padding(start = Margine, end = Margine, top = 12.dp, bottom = padding.calculateBottomPadding() + 8.dp)) {
                BigButton(if (done) "Allenati ancora" else "Inizia", Modifier.fillMaxWidth(), Segni.Avvia) { if (plan is Plan.Session) model.start(plan) }
            }
        }
    }
    val item = swapping
    if (item != null && plan is Plan.Session) SwapSheet(model, plan, item) { swapping = null }
}

/** Con cosa cambiare un esercizio di oggi, oppure non vederlo più. */
@Composable
private fun SwapSheet(model: AppModel, plan: Plan.Session, item: PlannedExercise, onClose: () -> Unit) {
    val others = remember(item) { model.data.alternatives(plan, item, model.today) }
    Sheet("Al posto di ${item.exercise.name}", if (others.isEmpty()) "Con quello che hai in casa non c'è altro per quest'area." else "Vale solo per la sessione di oggi.", onClose) {
        if (others.isNotEmpty()) Group {
            for (e in others) custom({ Thumbnail(e, Modifier.size(64.dp).clip(RoundedCornerShape(16.dp))) }, if (e.id == item.instead) "Quello che c'era prima" else e.effort.label, {
                model.update { it.swap(model.today, item, e) }
                onClose()
            }, null) { Text(e.name, style = MaterialTheme.typography.titleMedium) }
        }
        Group {
            for (g in item.exercise.gear.filter { it in model.data.gear }) row(g.missing, "Tolgo tutti gli esercizi che lo richiedono. Si rimette dal Profilo.", Segni.Casa, Tint.TWO, {
                model.update { it.copy(gear = it.gear - g) }
                onClose()
            }, trailing = {})
            row("Non propormelo più", "Lo ritrovi nel Profilo, se cambi idea.", Segni.Vietato, Tint.ALERT, {
                model.update { it.copy(avoided = it.avoided + item.exercise.id) }
                onClose()
            }, trailing = {})
        }
    }
}

/** Che attrezzi ci sono: chiesto una volta, vale per tutte le sessioni. */
@Composable
private fun AtHome(model: AppModel, onDone: () -> Unit) = Panel {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Che cosa hai in casa?", style = MaterialTheme.typography.titleLargeEmphasized)
        Note("Accendi quello che c'è: le sessioni useranno solo quello. Si cambia anche dal Profilo.")
    }
    GearChips(model)
    BigButton("Fatto", height = ButtonDefaults.MinHeight, onClick = onDone)
}

/** Qualcosa che non ha funzionato e che l'utente deve sapere. */
@Composable
private fun Trouble(title: String, why: String, go: String, onGo: () -> Unit) = Panel(color = MaterialTheme.colorScheme.errorContainer) {
    Text(title, style = MaterialTheme.typography.titleLargeEmphasized)
    Text(why, style = MaterialTheme.typography.bodyLarge)
    BigButton(go, height = ButtonDefaults.MinHeight, colors = ButtonDefaults.buttonColors(MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.onError), onClick = onGo)
}

/** Cosa è cambiato con l'ultimo aggiornamento: l'app si aggiorna da sola, ma lo dice. */
@Composable
private fun News(text: String, onRead: () -> Unit) = Panel(color = MaterialTheme.colorScheme.tertiaryContainer) {
    Text("Novità della ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleLargeEmphasized)
    Text(text, style = MaterialTheme.typography.bodyLarge)
    BigButton("Ho visto", height = ButtonDefaults.MinHeight, onClick = onRead)
}

/** Cosa si allena oggi e quanto dura. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Cover(d: AppData, today: LocalDate, plan: Plan.Session, done: Boolean, onStart: () -> Unit) = Panel(color = if (done) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer) {
    val chip = MaterialTheme.colorScheme.surfaceBright.copy(alpha = 0.6f)
    // Dopo una giornata dura non si propone di guadagnare ancora: il resto lo fa il riposo.
    val gain = remember(d, today) { if (done && d.work(today).load == Load.DURA) 0 else Vitality.of(d, today).gain(plan) }
    if (done) {
        val minutes = d.sessions.filter { it.date == today }.sumOf { it.minutes }.coerceAtLeast(1)
        Text("Fatto per oggi", style = MaterialTheme.typography.headlineMediumEmphasized)
        Text("${n(minutes, "minuto", "minuti")} e ${d.history.count { it.date == today }} serie. Se ne hai ancora, c'è un'altra sessione pronta.", style = MaterialTheme.typography.bodyLarge)
    } else Text(plan.focus.take(3).map { it.short }.sentence(), style = MaterialTheme.typography.headlineLargeEmphasized)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Tag("${(plan.seconds + 30) / 60} minuti", Segni.Cronometro, chip)
        Tag(n(plan.items.size, "esercizio", "esercizi"), Segni.Manubrio, chip)
        Tag(remember(plan) { Work.of(plan).load.label }, Segni.Sforzo, chip)
        if (gain > 0) Tag("Salute +$gain", Segni.Tendenza, chip)
    }
    plan.policy.notes.forEach { Note(it) }
    BigButton(if (done) "Allenati ancora" else "Inizia", Modifier.fillMaxWidth(), Segni.Avvia, 72.dp, onClick = onStart)
}

@Composable
private fun Invite(title: String, why: String, go: String, onGo: () -> Unit, onDismiss: (() -> Unit)? = null) = Panel(color = MaterialTheme.colorScheme.secondaryContainer) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleLargeEmphasized)
        Note(why)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        BigButton(go, height = ButtonDefaults.MinHeight, onClick = onGo)
        if (onDismiss != null) TextButton(onDismiss) { Text("Non ora", color = MaterialTheme.colorScheme.onSecondaryContainer) }
    }
}

@Composable
private fun ConnectHealth(model: AppModel) =
    Invite("Collega sonno e battito a riposo", "Così la sessione tiene conto di come hai recuperato.", "Collega", askForHealth(model)) { model.hide(SALUTE) }

private fun GroupScope.planned(p: PlannedExercise, onSwap: () -> Unit, onClick: () -> Unit) {
    val dose = p.exercise.dose
    custom({ Thumbnail(p.exercise, Modifier.size(64.dp).clip(RoundedCornerShape(16.dp))) }, p.reason, onClick, {
        Column(horizontalAlignment = Alignment.End) {
            Text(if (p.sets == 1 && dose is Dose.Reps) "${p.target} volte" else (if (p.sets > 1) "${p.sets} × " else "") + dose.label(p.target).removeSuffix(" per lato"),
                style = MaterialTheme.typography.titleMediumEmphasized, color = MaterialTheme.colorScheme.onSurface)
            if (dose.perSide) Text("per lato", style = MaterialTheme.typography.labelMedium)
            Box(Modifier.clip(CircleShape).clickable(onClickLabel = "Cambia ${p.exercise.name}", role = Role.Button, onClick = onSwap).heightIn(min = 40.dp).padding(start = 12.dp), Alignment.CenterEnd) {
                Text("Cambia", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
        }
    }) { Text(p.exercise.name, style = MaterialTheme.typography.titleMedium) }
}

@Composable
private fun Blocked(plan: Plan.Blocked, onCleared: () -> Unit) {
    val context = LocalContext.current
    var ask by remember { mutableStateOf(false) }
    Panel(color = MaterialTheme.colorScheme.errorContainer) {
        Text("Allenamenti in pausa", style = MaterialTheme.typography.headlineMediumEmphasized)
        Text("${plan.symptom.date.format(dayFormat).replaceFirstChar(Char::uppercase)} hai segnalato: ${plan.symptom.symptom.label.lowercase()}. Sentiti con il medico prima di riprendere.", style = MaterialTheme.typography.bodyLarge)
        EmergencyText()
        CallButton { context.dialEmergency() }
        TextButton({ ask = true }, Modifier.align(Alignment.CenterHorizontally)) { Text("Ho chiarito, riprendo", color = MaterialTheme.colorScheme.onErrorContainer) }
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
fun CallButton(onClick: () -> Unit) =
    BigButton("Chiama il 112", Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.onError), onClick = onClick)

@Composable
fun EmergencyText(color: Color = MaterialTheme.colorScheme.onErrorContainer) = Text(
    "Chiama subito il 112 per dolore o pressione al petto, svenimento, oppure affanno o palpitazioni che non passano stando fermo.",
    style = MaterialTheme.typography.bodyLarge, color = color,
)
