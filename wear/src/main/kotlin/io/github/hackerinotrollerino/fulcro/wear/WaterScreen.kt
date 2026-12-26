package io.github.hackerinotrollerino.fulcro.wear

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.rememberActiveFocusRequester
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.foundation.rotary.rotaryScrollable
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.CompactButton
import androidx.wear.compose.material3.Dialog
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.dynamicColorScheme
import io.github.hackerinotrollerino.fulcro.core.Water
import io.github.hackerinotrollerino.fulcro.core.WaterPlan
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlinx.coroutines.delay

/** I colori del quadrante scelto, come nelle app dei Pixel Watch. */
@Composable
fun WatchTheme(content: @Composable () -> Unit) = MaterialTheme(dynamicColorScheme(LocalContext.current) ?: ColorScheme(), content = content)

/** L'anello dell'acqua lungo il bordo. In alto resta aperto: lì c'è l'ora. */
@Composable
private fun WaterRing(progress: () -> Float, modifier: Modifier = Modifier) =
    CircularProgressIndicator(progress, modifier.padding(3.dp), startAngle = 308f, endAngle = 232f, strokeWidth = 8.dp)

/** Dentro uno spazio di misura fissa il testo non può crescere quanto vuole: oltre [max] volte finirebbe tagliato. */
@Composable
internal fun Capped(max: Float, content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalDensity provides LocalDensity.current.let { Density(it.density, minOf(it.fontScale, max)) }, content = content)

/** Quanto hai bevuto, grande, e di quanto. È già grande per tutti: ingrandita ancora coprirebbe il resto. */
@Composable
private fun Amount(drunk: Int, goal: Int) = Capped(1f) {
    Column(Modifier.semantics(mergeDescendants = true) { contentDescription = "Hai bevuto ${Water.litres(drunk)} di ${Water.amount(goal)}" }, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(Water.litres(drunk), fontSize = 44.sp, lineHeight = 46.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text("di ${Water.litres(goal)} L", color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, style = MaterialTheme.typography.titleMedium)
    }
}

/** L'acqua, prima cosa della schermata: a che punto sei e un tasto solo. [tall]: l'altezza dello schermo. */
@Composable
fun WaterToday(tall: Dp) {
    val plan by WaterWatch.plan.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(plan) { while (true) { now = System.currentTimeMillis(); delay(20_000) } }
    val p = plan ?: return Column(Modifier.fillMaxWidth().heightIn(min = tall).padding(horizontal = 24.dp, vertical = 36.dp), Arrangement.spacedBy(8.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Icon(painterResource(R.drawable.ic_acqua), null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
        Text("Acqua", style = MaterialTheme.typography.titleLarge)
        Text("Apri Fulcro sul telefono: la giornata arriva qui da sola.", textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
    }
    val today = remember(now) { LocalDate.now() }
    val drunk = p.drunk(today)
    val goal = p.goal(today)
    Today(p, now, drunk, goal, tall) { WaterWatch.drink(p.glass) }
}

@Composable
internal fun Today(p: WaterPlan, now: Long, drunk: Int, goal: Int, tall: Dp, onDrink: () -> Unit) {
    val shown by animateFloatAsState((drunk.toFloat() / goal).coerceIn(0f, 1f), tween(900), label = "acqua")
    val tight = tight()
    Box(Modifier.fillMaxWidth()) {
        WaterRing({ shown }, Modifier.fillMaxWidth().aspectRatio(1f))
        Column(Modifier.fillMaxWidth().heightIn(min = tall).padding(horizontal = if (tight) 22.dp else 26.dp, vertical = if (tight) 22.dp else 28.dp), Arrangement.spacedBy(if (tight) 3.dp else 6.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Amount(drunk, goal)
            // Su uno schermo piccolo o con il testo ingrandito servono tre righe: la frase finisce con quanto manca.
            Capped(1.1f) { Text(p.mood(now), color = if (p.tooFast(now)) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onBackground, textAlign = TextAlign.Center, maxLines = 3, style = MaterialTheme.typography.bodyMedium) }
            Drank(p.glass, onDrink)
        }
    }
}

@Composable
private fun Drank(ml: Int, onDrink: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val log = { onDrink(); haptic.performHapticFeedback(HapticFeedbackType.Confirm) }
    // Con i caratteri ingranditi, o su uno schermo piccolo, due righe finirebbero sopra l'anello.
    if (tight()) return Button(log, Modifier.height(38.dp).semantics { contentDescription = "Ho bevuto ${Water.amount(ml)}" }) { Text("+$ml ml", maxLines = 1) }
    Button(log, icon = { Icon(painterResource(R.drawable.ic_acqua), null, Modifier.size(ButtonDefaults.IconSize)) }, secondaryLabel = { Text(Water.amount(ml), maxLines = 1) }) { Text("Ho bevuto", maxLines = 1) }
}

/**
 * Il resto dell'acqua, scorrendo: permessi mancanti, altre quantità, prossimo avviso e quello che l'orologio ha visto oggi.
 * [calm]: si può chiedere da soli; [closed]: i permessi che Android non chiede più, per cui si va nelle impostazioni ([onSettings], vero per quelle delle notifiche).
 */
@Composable
fun WaterMore(calm: Boolean, closed: Set<String>, onAsk: () -> Unit, onSettings: (Boolean) -> Unit) {
    val plan by WaterWatch.plan.collectAsStateWithLifecycle()
    val move by Body.move.collectAsStateWithLifecycle()
    val context = LocalContext.current
    fun has(permission: String) = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    fun counted() = has(Manifest.permission.ACTIVITY_RECOGNITION)
    var allowed by remember { mutableStateOf(WaterWatch.allowed()) }
    var counts by remember { mutableStateOf(counted()) }
    LifecycleResumeEffect(Unit) { allowed = WaterWatch.allowed(); counts = counted(); onPauseOrDispose { } }
    // La prima volta che c'è una giornata si chiede da soli: il tasto qui sotto resta per chi ci ripensa.
    LaunchedEffect(plan != null, calm) { if (plan != null && calm && (!allowed || !counts) && WaterWatch.firstAsk()) onAsk() }
    if (!allowed || !counts) {
        Text(if (!allowed) "Per ricordarti di bere serve il permesso delle notifiche." else "Con passi e calorie l'obiettivo segue la tua giornata.", textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
        // Se Android non lo chiede più, o le notifiche sono state spente a mano, la strada è quella delle impostazioni.
        val stuck = if (!allowed) has(Manifest.permission.POST_NOTIFICATIONS) || Manifest.permission.POST_NOTIFICATIONS in closed else Manifest.permission.ACTIVITY_RECOGNITION in closed
        Button({ if (stuck) onSettings(!allowed) else onAsk() }) { Text(if (stuck) "Apri le impostazioni" else if (!allowed) "Permetti avvisi" else "Conta i passi") }
    }
    val p = plan ?: return
    val haptic = LocalHapticFeedback.current
    Text("Un'altra quantità, in ml", textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Doses(p.glass) { WaterWatch.drink(it); haptic.performHapticFeedback(HapticFeedbackType.Confirm) }
    var choosing by remember { mutableStateOf(false) }
    ChangeGlass(p.glass) { choosing = true }
    // Una schermata a parte: qui sopra gli stessi numeri segnano una bevuta.
    Dialog(choosing, { choosing = false }) {
        Glasses(p.glass) { ml ->
            WaterWatch.choose(ml)
            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            choosing = false
            Toast.makeText(context.applicationContext, "Il tasto ora segna ${Water.amount(ml)}", Toast.LENGTH_SHORT).show()
        }
    }
    // Dopo le quantità, che servono ogni giorno: questo si fa una volta sola.
    val placed by WaterWatch.placed.collectAsStateWithLifecycle()
    if (placed == false) Beside()
    val quiet = listOfNotNull(
        if (!p.on) "Avvisi spenti dal telefono" else WaterWatch.upcoming()?.let { "Prossimo avviso alle ${hour(it)}" },
        move?.takeIf { it.date == LocalDate.now() }?.let { m -> listOfNotNull(m.steps?.let { "${number(it)} passi" }, m.kcal?.let { "${number(it)} kcal" }).joinToString(", ").ifEmpty { null } },
    )
    if (quiet.isNotEmpty()) Text(quiet.joinToString("\n"), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Le altre quantità, una accanto all'altra: si dividono lo spazio, e il numero resta su una riga anche sullo schermo più piccolo. */
@Composable
internal fun Doses(glass: Int, onDrink: (Int) -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    for (ml in listOf(150, 330, 500, 250).filter { it != glass }.take(3).sorted()) CompactButton({ onDrink(ml) }, Modifier.weight(1f).semantics { contentDescription = "Segna ${Water.amount(ml)}" },
        colors = ButtonDefaults.filledTonalButtonColors(), contentPadding = PaddingValues(horizontal = 4.dp)) { Text("$ml", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, maxLines = 1, softWrap = false) }
}

/** Porta alla scelta del bicchiere, e dice quanto segna adesso il tasto principale. */
@Composable
internal fun ChangeGlass(glass: Int, onOpen: () -> Unit) =
    FilledTonalButton(onOpen, secondaryLabel = { Text("Ora ${Water.amount(glass)}", maxLines = 1) }) { Text("Cambia bicchiere", maxLines = 2) }

/** Quanto segna il tasto principale, ovunque compaia. Basta un tocco: niente da confermare. */
@Composable
internal fun Glasses(glass: Int, onPick: (Int) -> Unit) {
    val scroll = rememberScrollState()
    ScreenScaffold(scroll) {
        Column(Modifier.fillMaxSize().rotaryScrollable(RotaryScrollableDefaults.behavior(scroll), rememberActiveFocusRequester()).verticalScroll(scroll).padding(start = 14.dp, end = 14.dp, top = 32.dp, bottom = 44.dp),
            Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
            Text("Il tuo bicchiere", textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
            Text("I ml del tasto principale. Qui non segni una bevuta.", Modifier.padding(start = 10.dp, end = 10.dp, bottom = 4.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            for (row in Water.glasses(glass).chunked(3)) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                val side = (3 - row.size) / 2f
                if (side > 0) Spacer(Modifier.weight(side))
                for (ml in row) Button({ onPick(ml) }, Modifier.weight(1f).height(48.dp).semantics { role = Role.RadioButton; selected = ml == glass; contentDescription = Water.amount(ml) },
                    colors = if (ml == glass) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors(), contentPadding = PaddingValues(0.dp)) { Text("$ml", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, maxLines = 1, softWrap = false) }
                if (side > 0) Spacer(Modifier.weight(side))
            }
        }
    }
}

/** Come mettere il riquadro accanto al quadrante. Sparisce da sé appena c'è. */
@Composable
private fun Beside() {
    val context = LocalContext.current
    Text("Acqua accanto al quadrante", textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
    Text("Dal quadrante scorri verso sinistra e tieni premuto. Tocca + e scegli Acqua. Se il + non si vede, è in fondo.", textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
    FilledTonalButton({
        context.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
        Toast.makeText(context.applicationContext, "Scorri verso sinistra e tieni premuto", Toast.LENGTH_LONG).show()
    }) { Text("Vai al quadrante") }
}

private fun number(n: Int) = "%,d".format(Locale.ITALIAN, n)
private fun hour(at: Long) = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).let { "%d:%02d".format(it.hour, it.minute) }

/** Il tasto "Bevuto" della notifica: segna, fa vedere l'anello che sale e torna al quadrante da sola. */
class SipActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val p = WaterWatch.plan.value
        val ml = intent.getIntExtra(ML, 0)
        if (p == null || ml <= 0) return finish()
        val before = intent.getLongExtra(BEFORE, 0)
        val today = LocalDate.now()
        val was = p.drunk(today)
        if (savedInstanceState == null) {
            WaterWatch.clear()
            if (before > 0) WaterWatch.drink(ml, before)
            WaterWatch.drink(ml)
        }
        val added = if (before > 0) ml * 2 else ml
        setContent { WatchTheme { if (savedInstanceState == null) Sipped(p, was, was + added, p.goal(today), added, ml, ::finish) else LaunchedEffect(Unit) { finish() } } }
    }

    companion object {
        private const val ML = "ml"
        private const val BEFORE = "prima"

        /** [before]: l'ora dell'avviso precedente, se si è bevuto anche allora; zero altrimenti. */
        fun intent(context: Context, ml: Int, before: Long): Intent = Intent(context, SipActivity::class.java).putExtra(ML, ml).putExtra(BEFORE, before)
    }
}

@Composable
private fun Sipped(p: WaterPlan, was: Int, drunk: Int, goal: Int, added: Int, now: Int, onDone: () -> Unit) {
    val ring = remember { Animatable((was.toFloat() / goal).coerceIn(0f, 1f)) }
    val haptic = LocalHapticFeedback.current
    val reached = drunk >= goal && was < goal
    LaunchedEffect(Unit) {
        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
        ring.animateTo((drunk.toFloat() / goal).coerceIn(0f, 1f), tween(1100, 150))
        if (reached) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        delay(if (reached) 1800 else 1100)
        onDone()
    }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).clickable(onClick = onDone), Alignment.Center) {
        WaterRing({ ring.value }, Modifier.fillMaxSize())
        Column(Modifier.padding(horizontal = 26.dp), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
            Text("+$added ml", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
            Amount(drunk, goal)
            Text(if (reached) "Obiettivo raggiunto!" else if (p.lately(System.currentTimeMillis()) + now > Water.HOURLY) "Adesso fai una pausa" else "Segnato", textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
