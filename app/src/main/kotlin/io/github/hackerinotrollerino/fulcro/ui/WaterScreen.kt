@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package io.github.hackerinotrollerino.fulcro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.hackerinotrollerino.fulcro.AppModel
import io.github.hackerinotrollerino.fulcro.avvisi.WaterNudges
import io.github.hackerinotrollerino.fulcro.core.AppData
import io.github.hackerinotrollerino.fulcro.core.Sex
import io.github.hackerinotrollerino.fulcro.core.Shade
import io.github.hackerinotrollerino.fulcro.core.Water
import io.github.hackerinotrollerino.fulcro.core.WaterSettings
import io.github.hackerinotrollerino.fulcro.dati.Health
import io.github.hackerinotrollerino.fulcro.orologio.Guard
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay

private val hour = DateTimeFormatter.ofPattern("H:mm", Locale.ITALIAN)
private val glasses = listOf(150, 200, 250, 330, 500)
private const val CHI_SEI = "acqua-chi-sei"
private fun time(at: Long): String = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).format(hour)
private fun thousands(value: Int) = "%,d".format(Locale.ITALIAN, value)

/** L'ora, aggiornata ogni mezzo minuto finché la schermata è aperta. */
@Composable
fun rememberNow(): Long {
    val now by produceState(System.currentTimeMillis()) { while (true) { delay(30_000); value = System.currentTimeMillis() } }
    return now
}

/** L'acqua dentro Oggi: come va e un tasto per segnare un bicchiere. */
@Composable
fun WaterCard(model: AppModel, onOpen: () -> Unit) {
    val d = model.data
    val plan = remember(d, model.today) { Water.plan(d, model.today) }
    val now = rememberNow()
    val haptic = LocalHapticFeedback.current
    Panel(Modifier.clip(RoundedCornerShape(28.dp)).clickable(onClickLabel = "Apri Acqua", onClick = onOpen)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            DrunkDial(plan.drunk(model.today), plan.goal, 72.dp, lively = true)
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Text("Acqua", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Text(plan.mood(maxOf(now, d.drinks.lastOrNull()?.at ?: 0)), style = MaterialTheme.typography.titleMediumEmphasized)
            }
            FilledTonalIconButton({ haptic.performHapticFeedback(HapticFeedbackType.Confirm); model.drink(d.water.glass) }, IconButtonDefaults.shapes(), Modifier.size(56.dp)) {
                Icon(Segni.Piu, "Segna ${Water.amount(d.water.glass)}", Modifier.size(28.dp))
            }
        }
    }
}

/** Per chi non risponde da giorni: forse beve e non lo segna, forse gli avvisi non li vuole. Si chiede una volta sola. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WaterAsk(model: AppModel) = Panel(color = MaterialTheme.colorScheme.secondaryContainer) {
    val ink = MaterialTheme.colorScheme.onSecondaryContainer
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Bevi ma non lo segni?", style = MaterialTheme.typography.titleLargeEmphasized)
        Note("Da qualche giorno gli avvisi restano senza risposta. Posso segnare io: se non rispondi, dopo 20 minuti conto un bicchiere.")
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        BigButton("Sì, segna tu", height = ButtonDefaults.MinHeight) { model.water { it.copy(auto = true) }; model.hide(Water.ASK) }
        TextButton({ model.water { it.copy(on = false) }; model.hide(Water.ASK) }) { Text("Preferisco senza avvisi", color = ink) }
        TextButton({ model.hide(Water.ASK) }) { Text("Va bene così", color = ink) }
    }
}

@Composable
fun WaterScreen(model: AppModel, padding: PaddingValues, areas: @Composable () -> Unit, onSettings: () -> Unit) {
    val d = model.data
    val today = model.today
    val context = LocalContext.current
    val plan = remember(d, today) { Water.plan(d, today) }
    val goal = remember(d, today) { Water.goal(d, today) }
    // Una bevuta appena segnata è più recente dell'ultimo giro d'orologio.
    val now = maxOf(rememberNow(), d.drinks.lastOrNull()?.at ?: 0)
    var other by remember { mutableStateOf(false) }
    var how by remember { mutableStateOf(false) }
    var beside by remember { mutableStateOf(false) }
    val ask = askToNotify(model)
    Page("Cura", padding) {
        item("aree") { areas() }
        item("oggi") {
            Panel {
                Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                    DrunkDial(plan.drunk(today), plan.goal, 232.dp, lively = true)
                    Text(plan.mood(now), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleLargeEmphasized, textAlign = TextAlign.Center)
                    val next = remember(plan, now) { WaterNudges.next(context, plan, now) }
                    val tomorrow = next != null && Instant.ofEpochMilli(next).atZone(ZoneId.systemDefault()).toLocalDate() > today
                    // Senza permesso il prossimo avviso non arriverebbe mai: invece di prometterlo si chiede.
                    if (d.water.on && !Water.paused(d) && !plan.tooFast(now) && model.mute) {
                        Note("Per avvisarti mi serve il permesso delle notifiche.", align = TextAlign.Center)
                        SmallButton("Consenti", onClick = ask)
                    } else Note(when {
                        Water.paused(d) -> "Hai segnalato gambe gonfie: gli avvisi sono in pausa. Chiedi al medico anche quanto bere."
                        !d.water.on || next == null -> "Gli avvisi sono spenti."
                        plan.tooFast(now) -> "Più di un litro in un'ora è troppo: il corpo fatica a smaltirlo."
                        // Finita la giornata non si rincorre niente.
                        tomorrow && plan.drunk(today) < plan.goal -> "Gli avvisi di oggi sono finiti: bevi solo se hai sete, e dormirai meglio."
                        else -> (if (plan.pace(now) - plan.drunk(today) > plan.glass) "Recupera con calma. " else "") + "Prossimo avviso ${if (tomorrow) "domani " else ""}alle ${time(next)}${if (model.guard == Guard.OROLOGIO || !model.nudged) ", al polso" else ""}."
                    }, align = TextAlign.Center)
                    Pour(d, model::drink, model::undrink) { other = true }
                }
            }
        }
        if (d.water.sex == null && d.water.goal == null && CHI_SEI !in d.hidden) item("chi") { WhoAreYou(model) }
        item("perche") { Why(d, today, goal.total, model::hot) }
        item("colore") { ColourCheck(d.shades[today], model::shade) }
        val drinks = plan.drinks.filter { it.at >= today.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() }
        if (drinks.isNotEmpty()) item("bevute") {
            Group("Cosa hai bevuto oggi") {
                block {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (one in drinks) InputChip(false, { model.undrink(one.at) }, { Text("${time(one.at)}, ${Water.amount(one.ml)}") }, shape = CircleShape,
                            trailingIcon = { Icon(Segni.Chiudi, "Togli", Modifier.size(18.dp)) })
                    }
                }
            }
        }
        val days = Water.days(d, today, 7)
        if (days.any { it.ml > 0 }) item("settimana") {
            Panel(title = "Ultimi 7 giorni") {
                val shown = (6L downTo 0L).map { today.minusDays(it) }.map { day -> day to days.firstOrNull { it.date == day } }
                Columns(shown.map { (day, w) -> Bar(if (day == today) "Oggi" else "LMMGVSD"[day.dayOfWeek.value - 1].toString(), if (w == null || w.ml == 0) "–" else Water.litres(w.ml), if (w == null) 0f else w.ml.toFloat() / w.goal, w?.reached == true) })
                val run = Water.run(d, today)
                Note("In evidenza i giorni in cui hai raggiunto l'obiettivo" + if (run >= 2) ": sono $run di fila." else ".")
                remember(d, today) { Water.habit(d, today) }?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
            }
        }
        item("altro") {
            Group {
                if (model.beside == false) row("Mettila accanto al quadrante", "Sull'orologio scorri verso sinistra, e l'acqua è lì.", Segni.Orologio, Tint.TWO, { beside = true })
                row("Avvisi e quantità", "Orari, bicchiere, peso.", Segni.Campana, Tint.ONE, onSettings)
                row("Come funziona", "Da dove vengono i numeri, e quando chiedere al medico.", Segni.Scudo, Tint.THREE, { how = true })
            }
        }
    }
    if (other) OtherAmount(d.water.glass, { other = false }) { ml, ago -> other = false; model.drink(ml, ago) }
    if (how) HowItWorks { how = false }
    if (beside && model.beside == false) Beside { beside = false }
}

/** Il gesto di tutti i giorni: un tasto grande per il proprio bicchiere, due piccoli per le altre misure. */
@Composable
private fun Pour(d: AppData, onDrink: (Int) -> Unit, onUndo: (Long) -> Unit, onOther: () -> Unit) {
    val glass = d.water.glass
    val haptic = LocalHapticFeedback.current
    /** Appena segnato: per qualche secondo si può tornare indietro, senza cercarlo nell'elenco. */
    var fresh by remember { mutableStateOf(false) }
    val last = d.drinks.lastOrNull()?.at
    LaunchedEffect(fresh, last) { if (fresh) { delay(8_000); fresh = false } }
    val drink = { ml: Int -> haptic.performHapticFeedback(HapticFeedbackType.Confirm); fresh = true; onDrink(ml) }
    BigButton("Ho bevuto ${Water.amount(glass)}", Modifier.fillMaxWidth(), Segni.GocciaPiena, 72.dp) { drink(glass) }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        for (ml in listOf(if (glass > 150) 150 else 100, if (glass < 500 || glass == 750) 500 else 750)) SmallButton(Water.amount(ml), Modifier.weight(1f)) { drink(ml) }
        if (fresh && last != null) SmallButton("Annulla", Modifier.weight(1f)) { fresh = false; onUndo(last) } else SmallButton("Altro", Modifier.weight(1f), onOther)
    }
}

/** Una quantità diversa, o bevuta prima. */
@Composable
private fun OtherAmount(glass: Int, onDismiss: () -> Unit, onSave: (Int, Int) -> Unit) = Sheet("Quanto hai bevuto?", null, onDismiss) {
    var ml by remember { mutableIntStateOf(glass) }
    var ago by remember { mutableIntStateOf(0) }
    Panel {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            FilledTonalIconButton({ ml = (ml - 50).coerceAtLeast(50) }, IconButtonDefaults.shapes(), Modifier.size(56.dp)) { Icon(Segni.Meno, "50 ml in meno") }
            Text(Water.amount(ml), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.displaySmallEmphasized)
            FilledTonalIconButton({ ml = (ml + 50).coerceAtMost(1500) }, IconButtonDefaults.shapes(), Modifier.size(56.dp)) { Icon(Segni.Piu, "50 ml in più") }
        }
    }
    Panel {
        Asked("Quando?", if (ago == 0) null else "Alle ${time(System.currentTimeMillis() - ago * 3_600_000L)}")
        Choice(listOf(0, 1, 2, 3), ago, { if (it == 0) "Adesso" else if (it == 1) "1 ora fa" else "$it ore fa" }, { ago = it })
    }
    BigButton("Segna", Modifier.fillMaxWidth(), Segni.Fatto) { onSave(ml, ago) }
}

/** Due domande, una volta sola: bastano per passare da un valore medio a quello giusto. */
@Composable
private fun WhoAreYou(model: AppModel) = Panel(color = MaterialTheme.colorScheme.secondaryContainer) {
    val d = model.data
    var weighing by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Rendilo tuo", style = MaterialTheme.typography.titleLargeEmphasized)
        Note("Adesso l'obiettivo è una media. Con sesso e peso diventa il tuo: basta dirlo una volta.")
    }
    Choice(Sex.entries, d.water.sex, { it.label }, { s -> if (Water.kilos(d) == null) weighing = true; model.water { it.copy(sex = s) } })
    TextButton({ model.hide(CHI_SEI) }) { Text("Va bene la media", color = MaterialTheme.colorScheme.onSecondaryContainer) }
    if (weighing) Weight(d.water.kilos, { weighing = false }) { v -> weighing = false; model.water { it.copy(kilos = v) } }
}

@Composable
private fun Weight(current: Int?, onDismiss: () -> Unit, onSave: (Int?) -> Unit) =
    NumberDialog("Quanto pesi?", "Chi pesa di più ha bisogno di più acqua, e suda di più.", "chili", WaterSettings.KILOS, current, "Vuoto: lo leggo da Connessione Salute, se c'è", onDismiss, onSave)

/** Da cosa è fatto l'obiettivo di oggi: ogni voce dice cosa l'ha cambiato. */
@Composable
private fun Why(d: AppData, today: LocalDate, total: Int, onHot: (Boolean) -> Unit) {
    val goal = remember(d, today) { Water.goal(d, today) }
    val sweat = remember(d, today) { Water.sweat(d, today) }
    val move = d.moves[today]
    Group("Perché oggi ${Water.amount(total)}") {
        fun part(ml: Int): @Composable () -> Unit = { if (ml > 0) Text("+${Water.amount(ml)}", style = MaterialTheme.typography.titleMediumEmphasized, color = MaterialTheme.colorScheme.primary) }
        row("Ogni giorno", when {
            d.water.goal != null -> "L'obiettivo che hai scelto."
            d.water.sex == null && Water.kilos(d) == null -> "Un valore medio."
            else -> "Per ${listOfNotNull(d.water.sex?.label?.lowercase(), Water.kilos(d)?.let { "$it chili" }).joinToString(", ")}."
        }, Segni.Bicchiere, Tint.TWO, trailing = { Text(Water.amount(goal.base), style = MaterialTheme.typography.titleMediumEmphasized, color = MaterialTheme.colorScheme.onSurface) })
        row("Allenamento", if (sweat.isEmpty()) "Dopo una sessione sale da solo." else sweat.joinToString(". ", postfix = ".") { s -> "${s.name ?: "Fulcro"}, ${n(s.minutes, "minuto", "minuti")}: circa ${Water.about(s.ml)} ml di sudore" },
            Segni.Manubrio, Tint.ONE, trailing = part(goal.effort))
        val seen = listOfNotNull(move?.steps?.let { "${thousands(it)} passi" }, move?.kcal?.let { "${thousands(it)} calorie" }).joinToString(" e ")
        row("Movimento", if (seen.isEmpty()) "Passi e calorie arrivano dall'orologio." else if (goal.move > 0) "$seen: più del solito." else "$seen finora: è già compreso.", Segni.Tendenza, Tint.THREE, trailing = part(goal.move))
        if (goal.shade > 0) row("Colore", "Il controllo di oggi dice che ti manca acqua.", Segni.Goccia, Tint.ALERT, trailing = part(goal.shade))
        toggle("Fa caldo", if (goal.heat > 0) "Mezzo litro in più, solo per oggi." else "Accendilo se sudi più del solito: vale solo per oggi.", Segni.Sole, Tint.THREE, goal.heat > 0, onHot)
    }
}

private val Shade.paint get() = when (this) { Shade.TRASPARENTE -> Color(0xFFF6F8F4); Shade.CHIARA -> Color(0xFFF7EB9A); Shade.GIALLA -> Color(0xFFF0CB45); Shade.SCURA -> Color(0xFFC98A1E) }

/** Il controllo più semplice che ci sia, e dice più di qualunque conto. */
@Composable
private fun ColourCheck(chosen: Shade?, onPick: (Shade) -> Unit) = Group("Controllo veloce") {
    block {
        Asked("Di che colore è la pipì?", chosen?.label)
        Choice(Shade.entries, chosen, { it.label }, onPick) { s ->
            Box(Modifier.size(28.dp).clip(CircleShape).background(s.paint).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape))
        }
        Ends("Trasparente", "Scura")
        Note(when (chosen) {
            null -> "Facoltativo. Al risveglio è sempre più scura: guardala più tardi."
            Shade.SCURA -> "${chosen.advice} Se resta scura anche bevendo, o è marrone o rossa, senti il medico."
            else -> chosen.advice
        })
    }
}

private const val PIXEL_WATCH = "com.google.android.apps.wear.companion"

/** Il widget dell'orologio lo può aggiungere solo la persona: qui i due modi, e il più comodo si apre con un tasto. */
@Composable
private fun Beside(onDismiss: () -> Unit) = Sheet("Acqua accanto al quadrante", "Un widget con quanto hai bevuto e un tasto per segnare un bicchiere. Si aggiunge una volta sola.", onDismiss) {
    val context = LocalContext.current
    val companion = remember { context.packageManager.getLaunchIntentForPackage(PIXEL_WATCH) }
    Group {
        row("Dall'orologio", "Dal quadrante scorri verso sinistra e tieni premuto. Tocca + e scegli Acqua. Se il + non si vede, è in fondo.", Segni.Orologio, Tint.ONE)
        row("Dal telefono", "Nell'app dell'orologio apri Widget o Schede, tocca Aggiungi e scegli Acqua.", Segni.Telefono, Tint.TWO)
        row("Mettila per prima", "Trascinala in cima all'elenco: basterà una scorsa sola.", Segni.Goccia, Tint.THREE)
    }
    if (companion != null) BigButton("Apri Pixel Watch", Modifier.fillMaxWidth(), Segni.Orologio) { runCatching { context.startActivity(companion) }; onDismiss() }
}

@Composable
private fun HowItWorks(onDismiss: () -> Unit) = Sheet("Come funziona", "Una stima per persone adulte in salute, non una prescrizione.", onDismiss) {
    Group {
        row("Se hai una malattia di cuore o reni", "Oppure prendi diuretici, o ti hanno detto quanto bere: vale quello che dice il medico. Scrivilo in Avvisi e quantità. In gravidanza e allattamento serve più acqua: chiedi a chi ti segue.", Segni.Malessere, Tint.ALERT)
        row("Il punto di partenza", "I valori europei dell'EFSA: in media 2 litri al giorno da bere per gli uomini e 1,6 per le donne, adattati al peso. Il resto arriva dal cibo.", Segni.Bicchiere, Tint.TWO)
        row("Il sudore si reintegra", "Con le calorie misurate dall'orologio, o con durata e fatica della sessione. Un po' più di quanto perdi, come indica l'American College of Sports Medicine.", Segni.Manubrio, Tint.ONE)
        row("Poco alla volta", "I bicchieri sono distribuiti dal risveglio a due ore prima di dormire. Mai più di un litro in un'ora: berne troppa in fretta è pericoloso.", Segni.Cronometro, Tint.THREE)
        row("Vale quasi tutto", "Acqua, tè, caffè, latte, tisane. Non gli alcolici.", Segni.Goccia, Tint.TWO)
        row("Se hai sete, bevi", "Anche senza avviso. E se non ne hai e l'obiettivo è raggiunto, non serve altro.", Segni.Fatto, Tint.ONE)
    }
}

/** Tutto quello che si regola una volta e poi si dimentica. */
@Composable
fun WaterSettingsScreen(model: AppModel, onBack: () -> Unit) {
    UprightOnly()
    val d = model.data
    val w = d.water
    val today = model.today
    val ask = askToNotify(model)
    val link = askForHealth(model)
    var weighing by remember { mutableStateOf(false) }
    var aiming by remember { mutableStateOf(false) }
    /** Quale ora si sta scegliendo: vero la prima, falso l'ultima. */
    var picking by remember { mutableStateOf<Boolean?>(null) }
    val from = Water.from(d, today)
    val to = Water.to(d, today)
    fun clock(minute: Int) = LocalTime.of(minute / 60, minute % 60)
    val value: @Composable (String) -> Unit = { Text(it, style = MaterialTheme.typography.titleMediumEmphasized, color = MaterialTheme.colorScheme.primary) }
    Page("Avvisi e quantità", WindowInsets.navigationBars.asPaddingValues(), onBack = onBack) {
        item {
            Group("Avvisi") {
                toggle("Avvisami quando bere", "Distribuiti sulla giornata. Se bevi prima, il prossimo si sposta.", Segni.Campana, Tint.ONE, w.on) { on -> model.water { it.copy(on = on) }; if (on && !model.nudged) ask() }
                if (w.on) {
                    row("Chi ti avvisa", when (model.guard) {
                        Guard.OROLOGIO -> "L'orologio, anche con il telefono lontano."
                        Guard.LONTANO -> "L'orologio, per conto suo. Adesso è lontano, quindi anche il telefono."
                        Guard.TELEFONO -> if (model.watchName != null) "Il telefono. Per averli al polso apri Fulcro sull'orologio e permetti gli avvisi." else "Il telefono, finché non trovo un orologio con Fulcro."
                    }, Segni.Orologio, Tint.TWO)
                    if (!model.nudged) row("Serve un permesso", "Le notifiche di Fulcro sul telefono sono spente.", Segni.Campana, Tint.ALERT) { SmallButton("Permetti", onClick = ask) }
                    row("Il primo", if (w.from != null) "Scelto da te." else if (d.moves[today]?.woke != null) "L'ora del tuo risveglio di oggi." else "Quando ti svegli di solito.", Segni.Sole, Tint.THREE, { picking = true }) { value(clock(from).format(hour)) }
                    row("L'ultimo", if (w.to != null) "Scelto da te." else "Due ore prima di dormire, per non alzarti di notte.", Segni.Sonno, Tint.THREE, { picking = false }) { value(clock(to).format(hour)) }
                    if (model.mute) toggle("Segna da solo", "Spento finché mancano le notifiche: se un avviso non si vede, non posso dire che hai bevuto.", Segni.Fatto, Tint.TWO, false) { ask() }
                    else toggle("Segna da solo", "Se non rispondi a un avviso, dopo 20 minuti lo conto come bevuto. Comodo, ma ricordati di bere davvero.", Segni.Fatto, Tint.TWO, w.auto) { on -> model.water { it.copy(auto = on) } }
                    toggle("Sorsi durante la sessione", "Nei recuperi, ogni 12 minuti circa.", Segni.Manubrio, Tint.ONE, w.sips) { on -> model.water { it.copy(sips = on) } }
                }
            }
        }
        item {
            Group("Quantità") {
                block {
                    Asked("Il tuo bicchiere", Water.amount(w.glass))
                    // Dall'orologio può arrivare una quantità che qui non c'è.
                    Choice(Water.glasses(w.glass, glasses), w.glass, { Water.amount(it) }, { v -> model.water { it.choose(v, System.currentTimeMillis()) } }) { Text("$it", style = MaterialTheme.typography.titleMediumEmphasized) }
                }
                block {
                    Asked("Sesso", null)
                    Choice(Sex.entries, w.sex, { it.label }, { s -> model.water { it.copy(sex = s) } })
                }
                row("Peso", if (w.kilos != null) "Scritto da te." else if (d.kilos != null) "Da Connessione Salute." else "Serve per calcolare quanto bere.", Segni.Persona, Tint.TWO, { weighing = true }) { Water.kilos(d)?.let { value("$it kg") } }
                row("Obiettivo di base", if (w.goal != null) "Scelto da te. Allenamento e caldo si aggiungono." else "Calcolato. Cambialo se il medico te ne ha dato uno.", Segni.Goccia, Tint.ONE, { aiming = true }) { value(Water.amount(Water.base(d))) }
            }
        }
        if (model.healthAvailable) item {
            val linked = model.healthGranted.containsAll(Health.WATER)
            Group("Connessione Salute") {
                row(if (linked) "Collegata" else "Collega peso e movimento", if (linked) "Legge peso, passi, calorie e allenamenti delle altre app. Scrive quello che bevi." else "Peso, passi, calorie e allenamenti fatti con altre app entrano nel conto da soli.", Segni.Battito, Tint.THREE) {
                    if (linked) Icon(Segni.Fatto, "Collegata", tint = MaterialTheme.colorScheme.primary) else SmallButton("Collega", onClick = link)
                }
            }
        }
    }
    if (weighing) Weight(w.kilos, { weighing = false }) { v -> weighing = false; model.water { it.copy(kilos = v) } }
    if (aiming) NumberDialog("Obiettivo di base", "Quanto bere in un giorno senza allenamento.", "ml", WaterSettings.GOAL, w.goal, "Vuoto: lo calcolo io", { aiming = false }) { v -> aiming = false; model.water { it.copy(goal = v) } }
    picking?.let { first ->
        PickTime(if (first) "Da che ora?" else "Fino a che ora?", clock(if (first) from else to), (if (first) w.from else w.to) != null, { picking = null }, { model.water { if (first) it.copy(from = null) else it.copy(to = null) } }) { t ->
            val minute = t.hour * 60 + t.minute
            model.water { if (first) it.copy(from = minute) else it.copy(to = minute) }
        }
    }
}

/** Durante un recupero: un sorso, se serve. */
@Composable
fun SipRow(onSip: () -> Unit) = Panel(color = MaterialTheme.colorScheme.secondaryContainer) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Icon(Segni.GocciaPiena, null, Modifier.size(28.dp))
        Text("Bevi un sorso", Modifier.weight(1f), style = MaterialTheme.typography.titleMediumEmphasized)
        BigButton("Fatto", height = ButtonDefaults.MinHeight, onClick = onSip)
    }
}

/** A fine sessione: quanto è costata in acqua, e il primo bicchiere per rimediare. */
@Composable
fun Refill(model: AppModel, startedAt: Long) {
    val d = model.data
    if (!d.water.on || Water.paused(d)) return
    val sweat = remember(d) { Water.sweat(d, model.today).firstOrNull { it.start == startedAt && it.name == null } }?.takeIf { it.ml >= 50 } ?: return
    var done by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val drunk = remember(d) { Water.drunk(d, model.today) }
    val goal = remember(d) { Water.goal(d, model.today).total }
    Panel {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            DrunkDial(drunk, goal, 72.dp, lively = true)
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Text("Hai sudato circa ${Water.about(sweat.ml)} ml", style = MaterialTheme.typography.titleMediumEmphasized)
                Note(if (drunk >= goal) "L'obiettivo di oggi è già raggiunto: bevi se hai sete." else if (done) "Bene così. Il resto con calma, ti avviso io." else "Oggi l'obiettivo sale a ${Water.amount(goal)}. Comincia con un bicchiere.")
            }
        }
        if (!done && drunk < goal) BigButton("Ho bevuto ${Water.amount(d.water.glass)}", Modifier.fillMaxWidth(), Segni.GocciaPiena) { haptic.performHapticFeedback(HapticFeedbackType.Confirm); done = true; model.drink(d.water.glass) }
    }
}
