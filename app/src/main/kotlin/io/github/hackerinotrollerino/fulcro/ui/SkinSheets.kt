package io.github.hackerinotrollerino.fulcro.ui

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import io.github.hackerinotrollerino.fulcro.core.Active
import io.github.hackerinotrollerino.fulcro.core.AppData
import io.github.hackerinotrollerino.fulcro.core.Skin
import io.github.hackerinotrollerino.fulcro.core.SkinCaution
import io.github.hackerinotrollerino.fulcro.core.SkinCure
import io.github.hackerinotrollerino.fulcro.core.SkinExtra
import io.github.hackerinotrollerino.fulcro.core.SkinGuide
import io.github.hackerinotrollerino.fulcro.core.SkinLabel
import io.github.hackerinotrollerino.fulcro.core.SkinNeed
import io.github.hackerinotrollerino.fulcro.core.SkinStep
import io.github.hackerinotrollerino.fulcro.core.SkinTask
import java.time.LocalDate

/** Una riga di elenco con il suo segno. */
@Composable
private fun Point(text: String, icon: ImageVector, color: Color) = Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Icon(icon, null, Modifier.padding(top = 2.dp).size(20.dp), tint = color)
    Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun Label(l: SkinLabel, title: String = l.title) = Panel(title = title) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { l.seek.forEach { Point(it, Segni.Fatto, colors.primary) } }
    if (l.avoid.isNotEmpty()) {
        Text("Lascia perdere", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { l.avoid.forEach { Point(it, Segni.Chiudi, colors.error) } }
    }
}

/** Quale etichetta riguarda questo passo: nell'ordine in cui le elenca la guida. */
private val SkinStep.label get() = when (this) {
    SkinStep.LAVA_MATTINA, SkinStep.LAVA_SERA -> 0
    SkinStep.CREMA_MATTINA, SkinStep.CREMA_SERA -> 1
    SkinStep.SOLE -> 2
    SkinStep.LABBRA_MATTINA, SkinStep.LABBRA_SERA -> 3
    else -> null
}

@Composable
fun StepSheet(d: AppData, t: SkinTask, onDismiss: () -> Unit) = Sheet(t.title, null, onDismiss) {
    Panel {
        Text(t.how, style = MaterialTheme.typography.bodyLarge)
        Note(t.why)
    }
    t.step.label?.let { Label(SkinGuide.labels(d.skin)[it], "Cosa cercare in etichetta") }
    d.skin.cure?.active?.takeIf { t.step.label == null && SkinCaution.CURA !in d.skin.cautions }?.let { a -> Panel(title = "Da sapere") { Text("${a.find} ${a.know}", style = MaterialTheme.typography.bodyLarge) } }
}

/** Come si comincia un trattamento: le tappe, prima di comprare qualcosa. */
@Composable
fun StartSheet(d: AppData, today: LocalDate, onDismiss: () -> Unit, onStart: (SkinCure) -> Unit) = Sheet("Come si comincia", "Piano: è nelle prime settimane che un trattamento può irritare.", onDismiss) {
    val best = remember { Skin.suggest(d.skin) ?: Active.AZELAICO }
    var active by remember { mutableStateOf(best) }
    // Sulle macchie il perossido non fa niente: la scelta c'è solo per i brufoli.
    if (SkinNeed.BRUFOLI in d.skin.needs) Choice(Active.entries.sortedBy { it != best }, active, { it.label }, { active = it })
    Panel(title = active.label) {
        Text(active.find, style = MaterialTheme.typography.bodyLarge)
        Note(if (active == Active.AZELAICO) "Irrita meno e aiuta anche con i segni. Sui brufoli è un po' meno forte." else "Il più efficace senza ricetta contro i brufoli, ma secca e irrita di più.")
        Note(active.know)
    }
    Group {
        val long = SkinCaution.ALLERGIE in d.skin.cautions
        row(if (long) "2 settimane sul braccio" else "Una settimana sul braccio", "All'interno del gomito, mattina e sera. Se prude, si gonfia o fa bolle, non fa per te.", Segni.Provetta, Tint.THREE)
        row("Poi sul viso, ogni tre sere", "Per 2 settimane. Poi a sere alterne per altre 2, poi ogni sera. Le sere giuste te le dico io.", Segni.Sonno, Tint.TWO)
        row("Se tira, rallento. Se brucia, mi fermo", "Te lo chiedo ogni settimana, e puoi dirmelo quando vuoi.", Segni.Pausa, Tint.ALERT)
        row("Il bilancio a 12 settimane", "Se non è servito, il dermatologo può prescrivere cure più efficaci.", Segni.Settimana, Tint.ONE)
    }
    BigButton("Ce l'ho, comincio la prova", Modifier.fillMaxWidth(), Segni.Avvia) { onStart(SkinCure(active, today)) }
}

@Composable
fun ExtraSheet(d: AppData, extra: SkinExtra, onDismiss: () -> Unit) = Sheet(
    when (extra) { SkinExtra.SHAMPOO -> "Lavare i capelli"; SkinExtra.FORFORA -> "Shampoo antiforfora"; SkinExtra.NEI -> "Guardare la pelle"; else -> "Radersi senza irritare" }, null, onDismiss,
) {
    val color = MaterialTheme.colorScheme.primary
    Panel { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { SkinGuide.how(extra, d.skin).forEach { Point(it, Segni.Fatto, color) } } }
    if (extra == SkinExtra.NEI) Alarm(SkinGuide.alarms[2].title, SkinGuide.alarms[2].signs.take(2), false)
}

@Composable
fun LabelSheet(d: AppData, onDismiss: () -> Unit) = Sheet("Cosa cercare in etichetta", "Le marche cambiano, gli ingredienti no.", onDismiss) {
    SkinGuide.labels(d.skin).forEach { Label(it) }
    Panel(title = "Quanto dura") { Text("Il disegno del vasetto aperto, con scritto 6M o 12M, dice per quanti mesi il prodotto è buono da quando lo apri.", style = MaterialTheme.typography.bodyLarge) }
}

@Composable
fun HabitSheet(d: AppData, onDismiss: () -> Unit) = Sheet("Le abitudini che contano", "Dalla più utile alla meno utile. L'ordine è una sintesi mia: nessuno studio le ha messe a confronto.", onDismiss) {
    Group { SkinGuide.habits(d.skin).forEach { h -> custom(null, h.text, null, null, over = h.proof.label) { Text(h.title, style = MaterialTheme.typography.titleMedium) } } }
}

@Composable
fun MythSheet(onDismiss: () -> Unit) = Sheet("Miti da lasciar perdere", null, onDismiss) {
    Group { SkinGuide.myths.forEach { m -> custom(null, m.truth, null, null) { Text("«${m.claim}»", style = MaterialTheme.typography.titleMedium) } } }
}

@Composable
private fun Alarm(title: String, signs: List<String>, urgent: Boolean) = Panel(title = title, color = if (urgent) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceBright) {
    val color = if (urgent) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.error
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { signs.forEach { Point(it, Segni.Attenzione, color) } }
}

@Composable
fun DoctorSheet(onDismiss: () -> Unit) = Sheet("Quando serve il medico", "Fulcro non fa diagnosi: nel dubbio, chiedi.", onDismiss) {
    val context = LocalContext.current
    SkinGuide.alarms.forEachIndexed { i, a ->
        Alarm(a.title, a.signs, i == 0)
        if (i == 0) CallButton { context.dialEmergency() }
    }
}

@Composable
fun SourceSheet(onDismiss: () -> Unit) = Sheet("Da dove vengono i consigli", "Linee guida, studi e enti sanitari letti a dicembre 2026. Vale per persone adulte in salute.", onDismiss) {
    val context = LocalContext.current
    Group { SkinGuide.sources.forEach { s -> row(s.name, s.about, onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, s.url.toUri())) } }) } }
    Panel(title = "Scelte di Fulcro") {
        Text("Le due settimane di sola base, le tappe del trattamento sera per sera e la settimana di pausa quando brucia mettono insieme più fonti: nessuna le prescrive così. I mesi del sole forte sono calcolati su vent'anni di dati, senza nuvole.", style = MaterialTheme.typography.bodyLarge)
    }
}
