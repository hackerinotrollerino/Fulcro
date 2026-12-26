@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package io.github.hackerinotrollerino.fulcro.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import io.github.hackerinotrollerino.fulcro.AppModel
import io.github.hackerinotrollerino.fulcro.core.AppData
import io.github.hackerinotrollerino.fulcro.core.Scroll
import io.github.hackerinotrollerino.fulcro.core.ScrollGuide
import io.github.hackerinotrollerino.fulcro.core.ScrollSettings
import io.github.hackerinotrollerino.fulcro.core.ScrollSource
import java.time.LocalDate

private val breaths = listOf(6, 10, 15)

/** Apre una pagina delle impostazioni di Android; se manca quella precisa, quella generale. In un compito a parte: altrimenti riaprendo Fulcro si ritroverebbe lei. */
private fun Context.settings(vararg pages: Intent) {
    for (page in pages) if (runCatching { startActivity(page.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure { Log.w("Instagram", "Pagina non disponibile", it) }.isSuccess) return
}
private fun Context.askUsage() = settings(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, "package:$packageName".toUri()), Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))

/** Una frase sola su come va oggi. */
private fun mood(d: AppData, today: LocalDate): String {
    val seconds = d.scrolls[today]?.seconds ?: 0
    return when (val left = Scroll.left(d, today)) {
        null -> if (seconds == 0) "Oggi ancora niente" else "Finora oggi"
        0 -> "Per oggi basta così"
        1 -> "Ti resta un minuto"
        else -> if (seconds == 0) "Hai $left minuti per oggi" else "Ti restano $left minuti"
    }
}

/** I minuti di oggi in un anello: si riempie fino al limite, e oltre cambia colore. */
@Composable
private fun ScrollDial(d: AppData, today: LocalDate, size: Dp) {
    val seconds = d.scrolls[today]?.seconds ?: 0
    val limit = Scroll.limit(d, today)
    val over = Scroll.left(d, today) == 0
    val color = if (over) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
    val track = trough
    val small = size < 120.dp
    Box(Modifier.size(size).semantics(mergeDescendants = true) { contentDescription = "Instagram oggi: ${Scroll.time(seconds)}" + if (limit != null) " su $limit minuti" else "" }, Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = this.size.width * 0.085f
            val box = Size(this.size.width - w, this.size.height - w)
            drawArc(track, 0f, 360f, false, Offset(w / 2, w / 2), box, style = Stroke(w))
            if (limit != null && seconds > 0) drawArc(color, -90f, 360f * (seconds / 60f / limit).coerceIn(0.01f, 1f), false, Offset(w / 2, w / 2), box, style = Stroke(w, cap = StrokeCap.Round))
        }
        if (small) Text("${seconds / 60}", style = MaterialTheme.typography.titleLargeEmphasized)
        else Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(Scroll.time(seconds), style = MaterialTheme.typography.displaySmallEmphasized)
            Text(if (limit == null) "senza limite" else "di $limit min", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Instagram dentro Oggi. */
@Composable
fun ScrollCard(model: AppModel, onOpen: () -> Unit) {
    val d = model.data
    val today = model.today
    Panel(Modifier.clip(RoundedCornerShape(28.dp)).clickable(onClickLabel = "Apri Instagram in Cura", onClick = onOpen)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            ScrollDial(d, today, 72.dp)
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Text("Instagram", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Text(if (d.scroll.gate && !model.scrollReady) "La pausa non ha più il permesso" else mood(d, today), style = MaterialTheme.typography.titleMediumEmphasized)
            }
        }
    }
}

@Composable
fun ScrollScreen(model: AppModel, padding: PaddingValues, areas: @Composable () -> Unit) {
    val d = model.data
    val today = model.today
    var sheet by remember { mutableStateOf<(@Composable () -> Unit)?>(null) }
    val close = { sheet = null }
    val measured = model.scrollSeen || d.scrolls.values.any { it.seconds > 0 }
    Page("Cura", padding) {
        item("aree") { areas() }
        if (!model.scrollHere) item("manca") { Panel { Text("Instagram non c'è su questo telefono", style = MaterialTheme.typography.titleLargeEmphasized); Note("Se lo installi, qui trovi quanto tempo ci passi e come passarcene meno.") } }
        else if (!model.scrollSeen) item("inizio") { Begin { sheet = { Limited(close) } } }
        if (measured) item("oggi") { Now(d, today) { sheet = { LimitSheet(d, today, close) { m -> close(); model.scrollLimit(m) } } } }
        if (model.scrollHere) item("pausa") { Pause(model) { sheet = { AccessSheet(close) { sheet = { Limited(close) } } } } }
        if (measured) {
            if (d.scrolls.any { it.key < today && it.value.seconds > 0 }) item("settimana") { Week(d, today) }
            if (d.scrolls.values.any { it.left > 0 } || Scroll.saved(d, today) != null) item("ripreso") { Gained(d, today) }
            if (Scroll.bands(d, today).sum() > 0) item("quando") { When(d, today) }
        }
        if (Scroll.reasons(d, today).isNotEmpty()) item("perche") { Why(d, today) }
        item("altro") {
            Group("Per saperne di più") {
                row("Come funziona", "Cosa vede Fulcro, cosa no, e quando non basta.", Segni.Scudo, Tint.TWO, { sheet = { HowSheet(close) } })
                row("Le prove", "Gli studi, con i loro limiti.", Segni.Libro, Tint.THREE, { sheet = { LinkSheet("Le prove", "Letti a dicembre 2026. Il minuto in meno conta più del metodo: scegli quello che riesci a tenere.", ScrollGuide.sources, close) } })
                row("Da dove vengono le idee", "Le app che lo fanno già, e cosa ho preso da ognuna.", Segni.Lampadina, Tint.ONE, { sheet = { LinkSheet("Da dove vengono le idee", "Fulcro non è collegato a queste app, e non lo è nemmeno a Instagram.", ScrollGuide.ideas, close) } })
            }
        }
    }
    sheet?.invoke()
}

@Composable
private fun Begin(onLimited: () -> Unit) = Panel(color = MaterialTheme.colorScheme.primaryContainer) {
    val context = LocalContext.current
    Text("Quanto tempo se ne va?", style = MaterialTheme.typography.headlineMediumEmphasized)
    Text("Android lo sa già: minuti, aperture e orari degli ultimi giorni. Se gli dai il permesso Fulcro li legge, solo per Instagram, e li tiene su questo telefono.", style = MaterialTheme.typography.bodyLarge)
    BigButton("Fammi vedere", Modifier.fillMaxWidth(), Segni.Cronometro, 72.dp) { context.askUsage() }
    Note("Si apre una pagina di Android: accendi l'interruttore di Fulcro e torna qui.")
    TextButton(onLimited) { Text("L'interruttore non si accende", color = MaterialTheme.colorScheme.onPrimaryContainer) }
}

/** Oggi, e il limite. */
@Composable
private fun Now(d: AppData, today: LocalDate, onLimit: () -> Unit) = Panel {
    val limit = Scroll.limit(d, today)
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
        ScrollDial(d, today, 216.dp)
        Text(mood(d, today), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleLargeEmphasized, textAlign = TextAlign.Center)
        val t = d.scrolls[today]
        if (t != null && t.tries > 0) Note(listOfNotNull(n(t.opens, "apertura", "aperture").takeIf { t.opens > 0 }, "${n(t.left, "volta", "volte")} hai lasciato stare".takeIf { t.left > 0 }).joinToString(", ") + ".", align = TextAlign.Center)
        BigButton(if (limit == null) "Scegli un limite" else "Cambia il limite", Modifier.fillMaxWidth(), Segni.Cronometro, onClick = onLimit)
        d.scroll.next?.takeIf { it.from > today }?.let { Note(if (it.minutes == null) "Da domani nessun limite." else "Da domani ${it.minutes} minuti.", align = TextAlign.Center) }
    }
}

@Composable
private fun LimitSheet(d: AppData, today: LocalDate, onDismiss: () -> Unit, onSave: (Int?) -> Unit) {
    val now = Scroll.limit(d, today)
    val average = Scroll.average(d, today)
    val suggested = Scroll.suggest(d, today)
    Sheet("Quanto Instagram vuoi al giorno?", if (average == null) "Parti da un numero che riesci a tenere: si abbassa sempre in tempo." else "Adesso sono ${Scroll.time(average)} al giorno: in un anno fanno ${n(Scroll.yearly(average), "giorno intero", "giorni interi")}.", onDismiss) {
        var minutes by remember { mutableIntStateOf(now ?: suggested ?: 30) }
        val range = ScrollSettings.LIMITS
        Panel {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                FilledTonalIconButton({ minutes = (minutes - 5).coerceIn(range) }, IconButtonDefaults.shapes(), Modifier.size(56.dp)) { Icon(Segni.Meno, "5 minuti in meno") }
                Text("$minutes min", Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.displaySmallEmphasized)
                FilledTonalIconButton({ minutes = (minutes + 5).coerceIn(range) }, IconButtonDefaults.shapes(), Modifier.size(56.dp)) { Icon(Segni.Piu, "5 minuti in più") }
            }
            if (suggested != null) Note("Per cominciare basta un quarto in meno di adesso: $suggested minuti.")
        }
        Note(if (now == null || d.scroll.limited == today) "Per oggi lo puoi correggere quanto vuoi. Da domani, abbassarlo vale subito e alzarlo dal giorno dopo."
        else "Abbassarlo vale subito. Alzarlo o toglierlo vale da domani: quando hai voglia di scorrere sarebbe troppo facile.")
        BigButton("Salva", Modifier.fillMaxWidth(), Segni.Fatto) { onSave(minutes) }
        if (now != null) TextButton({ onSave(null) }, Modifier.fillMaxWidth()) { Text("Togli il limite") }
    }
}

/** La pausa: accenderla, il permesso che le serve, quanto dura. */
@Composable
private fun Pause(model: AppModel, onAccess: () -> Unit) {
    val s = model.data.scroll
    if (!s.gate) return Panel(color = MaterialTheme.colorScheme.secondaryContainer) {
        Text("Un respiro prima di entrare", style = MaterialTheme.typography.titleLargeEmphasized)
        Text("Quando apri Instagram compare una pausa di pochi secondi. Puoi lasciare stare, o dire perché entri. In uno studio con 280 persone, più di una volta su tre chi la vedeva lasciava stare.", style = MaterialTheme.typography.bodyLarge)
        BigButton("Accendi la pausa", Modifier.fillMaxWidth(), Segni.Respiro) { model.scrollGate(true); if (!model.scrollReady) onAccess() }
    }
    Group("La pausa") {
        toggle("Un respiro prima di entrare", if (model.scrollReady) "Compare quando apri Instagram, e torna quando finiscono i minuti." else "Accesa, ma le manca un permesso.", Segni.Respiro, Tint.ONE, true) { model.scrollGate(false) }
        if (!model.scrollReady) row("Serve un permesso", "Senza, Fulcro non si accorge che apri Instagram.", Segni.Attenzione, Tint.ALERT) { SmallButton("Permetti", onClick = onAccess) }
        block {
            Asked("Quanto dura", "${s.breath} secondi")
            Choice(breaths, s.breath, { "$it secondi" }, { v -> model.scroll { it.copy(breath = v) } }) { Text("$it", style = MaterialTheme.typography.titleMediumEmphasized) }
            Note("Dalla quarta volta in un giorno si allunga di 2 secondi ogni volta, fino a ${Scroll.LONGEST}. Oltre il limite parte dal triplo.")
        }
        toggle("Più lunga la sera", "Da un'ora prima di quando ti addormenti di solito.", Segni.Sonno, Tint.THREE, s.evening) { on -> model.scroll { it.copy(evening = on) } }
    }
}

@Composable
private fun Week(d: AppData, today: LocalDate) = Panel(title = "Ultimi 7 giorni") {
    val limit = Scroll.limit(d, today)
    val days = (6L downTo 0L).map { today.minusDays(it) }.map { it to d.scrolls[it] }
    val top = maxOf(days.maxOf { it.second?.seconds ?: 0 }, (limit ?: 0) * 60, 60)
    Columns(days.map { (day, one) ->
        Bar(if (day == today) "Oggi" else "LMMGVSD"[day.dayOfWeek.value - 1].toString(), if (one == null) "–" else "${one.seconds / 60}", if (one == null) 0f else one.seconds.toFloat() / top, if (limit == null) day == today else one != null && one.seconds <= limit * 60)
    })
    val average = Scroll.average(d, today)
    val before = Scroll.average(d, today.minusDays(7))
    if (average != null) {
        val change = if (before == null) 0 else average / 60 - before / 60
        Text("In media ${Scroll.time(average)} al giorno" + if (change < 0) ", ${-change} in meno della settimana prima." else if (change > 0) ", $change in più della settimana prima." else ".", style = MaterialTheme.typography.titleMedium)
    }
    if (limit != null) Note("In minuti. In evidenza i giorni entro i $limit: uno sforato non cancella gli altri.") else Note("In minuti.")
}

/** Quello che ne viene in cambio. */
@Composable
private fun Gained(d: AppData, today: LocalDate) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val left = (0L..6L).sumOf { d.scrolls[today.minusDays(it)]?.left ?: 0 }
    val saved = remember(d, today) { Scroll.saved(d, today) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Figure("$left", if (left == 1) "volta lasciato stare" else "volte lasciato stare", Tint.TWO, Modifier.weight(1f))
        if (saved != null && saved > 0) Figure("$saved min", "al giorno ripresi", Tint.ONE, Modifier.weight(1f))
    }
    Note(when {
        saved == null -> "Negli ultimi 7 giorni. Fra qualche giorno ti dico quanto tempo hai ripreso da quando c'è la pausa."
        saved >= 10 -> "Rispetto a prima della pausa. In $saved minuti ci sta una sessione di allenamento."
        saved > 0 -> "Rispetto a prima della pausa."
        else -> "Rispetto a prima della pausa il tempo non è sceso. Prova un respiro più lungo, o un limite più basso."
    })
}

@Composable
private fun When(d: AppData, today: LocalDate) = Panel(title = "In che ore") {
    val bands = remember(d, today) { Scroll.bands(d, today) }
    val top = bands.max().coerceAtLeast(1)
    val all = bands.sum().coerceAtLeast(1)
    Columns(bands.mapIndexed { i, s -> Bar("${i * 3}-${i * 3 + 3}", "${s * 100 / all}%", s.toFloat() / top, s == top) })
    remember(d, today) { Scroll.habit(d, today) }?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
    Note("Come si divide il tempo nella giornata, negli ultimi 14 giorni.")
}

@Composable
private fun Why(d: AppData, today: LocalDate) = Panel(title = "Perché sei qui") {
    val why = remember(d, today) { Scroll.reasons(d, today) }
    val all = why.sumOf { it.second }
    for ((reason, count) in why) ScoreBar(reason.short, count * 100 / all, null, shown = n(count, "volta", "volte"))
    Note("Quello che hai risposto entrando, negli ultimi 7 giorni.")
}

/** Cosa vuol dire il permesso di accessibilità, prima di darlo: è il più delicato che Fulcro chiede. */
@Composable
private fun AccessSheet(onDismiss: () -> Unit, onLimited: () -> Unit) = Sheet("Serve un permesso", "Android lo chiama accessibilità. È un permesso delicato, quindi ecco cosa ne fa Fulcro.", onDismiss) {
    val context = LocalContext.current
    Group {
        row("Si accorge che apri Instagram", "Solo Instagram: delle altre app non riceve niente.", Segni.Occhio, Tint.ONE)
        row("Non legge lo schermo", "Non ha chiesto di poterlo fare, e non tocca niente al posto tuo: Android non glielo permette.", Segni.Vietato, Tint.TWO)
        row("Non manda niente in rete", "Quante volte e perché resta su questo telefono.", Segni.Scudo, Tint.THREE)
    }
    Note("Android mostra lo stesso avviso per tutte le app, e parla di controllo totale: qui non è così. Nella pagina che si apre cerca Fulcro fra le app scaricate e accendi l'interruttore.")
    BigButton("Apri le impostazioni", Modifier.fillMaxWidth(), Segni.Telefono) { onDismiss(); context.settings(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
    TextButton(onLimited, Modifier.fillMaxWidth()) { Text("L'interruttore non si accende") }
}

/** Le app che non arrivano da un negozio partono con questi permessi bloccati: si sblocca una volta sola. */
@Composable
private fun Limited(onDismiss: () -> Unit) = Sheet("Se Android lo blocca", "Succede alle app installate da un file. Si sblocca una volta sola.", onDismiss) {
    val context = LocalContext.current
    Group {
        row("1. Prova ad accenderlo", "Android ti avvisa che l'impostazione è bloccata: chiudi l'avviso. Senza questo passaggio il prossimo non compare.", Segni.Telefono, Tint.TWO)
        row("2. Apri la scheda di Fulcro", "Tocca i tre puntini in alto a destra, poi \"Consenti impostazioni con limitazioni\".", Segni.Info, Tint.ONE)
        row("3. Torna qui e riprova", "Adesso l'interruttore si accende.", Segni.Fatto, Tint.THREE)
    }
    BigButton("Apri la scheda di Fulcro", Modifier.fillMaxWidth(), Segni.Info) { onDismiss(); context.settings(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) }
}

@Composable
private fun HowSheet(onDismiss: () -> Unit) = Sheet("Come funziona", "Non blocca Instagram: ti lascia il tempo di decidere.", onDismiss) {
    Group {
        row("Il tempo lo misura Android", "Quello con Instagram davanti, a schermo acceso. Vale solo per l'app: se lo apri dal browser non si vede.", Segni.Cronometro, Tint.TWO)
        row("Lascia stare viene prima", "Il tasto c'è subito, per entrare invece si aspetta. Negli studi è poter rinunciare che conta di più.", Segni.Fatto, Tint.ONE)
        row("Il motivo decide i minuti", "3 per un messaggio, 5 per cercare qualcosa, 10 per una pausa. Poi il respiro torna. Finché durano puoi uscire e rientrare.", Segni.Parla, Tint.THREE)
        row("Le videochiamate passano", "Durante una chiamata la pausa non compare.", Segni.Voce, Tint.TWO)
        row("Serve finché c'è", "Se la spegni l'abitudine torna in fretta. Qualche giorno di stacco però non rovina niente.", Segni.Ripristina, Tint.ONE)
        row("Meno tempo, non più felicità", "Chi si è dato un limite ha usato meno i social e si è sentito più in controllo. Sull'umore non si è visto un cambiamento chiaro.", Segni.Faccia3, Tint.TWO)
        row("Quando non basta", "Se non riesci a smettere anche se ci rimetti sonno, studio, lavoro o rapporti, parlane con il medico o con uno psicologo.", Segni.Malessere, Tint.ALERT)
    }
    Panel(title = "Scelte di Fulcro") { Text("I secondi del respiro, i minuti per ogni motivo e il quarto in meno del limite proposto: nessuno studio li prescrive così.", style = MaterialTheme.typography.bodyLarge) }
}

@Composable
private fun LinkSheet(title: String, detail: String, links: List<ScrollSource>, onDismiss: () -> Unit) = Sheet(title, detail, onDismiss) {
    val context = LocalContext.current
    Group { links.forEach { s -> row(s.name, s.about, onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, s.url.toUri())) } }) } }
}
