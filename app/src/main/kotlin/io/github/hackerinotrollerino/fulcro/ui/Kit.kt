package io.github.hackerinotrollerino.fulcro.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.hackerinotrollerino.fulcro.core.PlannedExercise
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

val Margine = 20.dp
private val Angolo = RoundedCornerShape(24.dp)
private val Tasto = RoundedCornerShape(18.dp)

// ---- Testi e superfici

@Composable
fun Panel(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.surfaceContainerLow, content: @Composable ColumnScope.() -> Unit) {
    val ink = contentColorFor(color)
    CompositionLocalProvider(LocalContentColor provides ink) {
        Column(modifier.fillMaxWidth().clip(Angolo).background(color).padding(Margine), Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge)

@Composable
fun Heading(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)

/** Testo di spiegazione: più piccolo e più tenue, in qualunque superficie si trovi. */
@Composable
fun Note(text: String, modifier: Modifier = Modifier, align: TextAlign? = null) =
    Text(text, modifier, style = MaterialTheme.typography.bodyMedium, color = LocalContentColor.current.copy(alpha = 0.74f), textAlign = align)

@Composable
fun Divider() = HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

fun n(count: Int, one: String, many: String) = "$count ${if (count == 1) one else many}"

fun List<String>.sentence(): String =
    (if (size < 2) joinToString() else dropLast(1).joinToString() + " e " + last()).replaceFirstChar(Char::uppercase)

/** Entrata breve di una schermata o di un pannello: sale di poco e compare. */
fun Modifier.arrive(key: Any?): Modifier = composed {
    val shown = remember(key) { Animatable(0f) }
    LaunchedEffect(key) { shown.animateTo(1f, tween(260, easing = FastOutSlowInEasing)) }
    graphicsLayer { alpha = shown.value; translationY = (1 - shown.value) * 14.dp.toPx() }
}

// ---- Tasti

/** Fa partire il lavoro: l'unico tasto arancio. */
@Composable
fun WorkButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    Big(text, modifier, true, MaterialTheme.colorScheme.tertiary, MaterialTheme.colorScheme.onTertiary, onClick)

@Composable
fun MainButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, color: Color = MaterialTheme.colorScheme.primary, ink: Color = MaterialTheme.colorScheme.onPrimary, onClick: () -> Unit) =
    Big(text, modifier, enabled, color, ink, onClick)

@Composable
private fun Big(text: String, modifier: Modifier, enabled: Boolean, color: Color, ink: Color, onClick: () -> Unit) =
    Button(onClick, modifier.fillMaxWidth().heightIn(min = 64.dp), enabled, Tasto, ButtonDefaults.buttonColors(color, ink)) {
        Text(text, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
    }

/** Tasto di una riga o di un riquadro; [strong] quando è l'azione principale del riquadro. */
@Composable
fun SoftButton(text: String, modifier: Modifier = Modifier, strong: Boolean = false, onClick: () -> Unit) = Button(
    onClick, modifier.heightIn(min = 48.dp), shape = RoundedCornerShape(14.dp),
    colors = if (strong) ButtonDefaults.buttonColors() else ButtonDefaults.buttonColors(MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer),
) { Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center) }

private val vetro = Color(0xE8FFFFFF)
private val inchiostro = Color(0xFF10272D)

/** Tasto tondo sopra il palco 3D. La stanza è sempre chiara, quindi i colori non seguono il tema. */
@Composable
fun StageButton(icon: ImageVector, label: String, modifier: Modifier = Modifier, on: Boolean = false, onClick: () -> Unit) =
    Box(modifier.size(48.dp).clip(CircleShape).background(if (on) inchiostro else vetro).clickable(role = Role.Button, onClickLabel = label, onClick = onClick), Alignment.Center) {
        Icon(icon, label, tint = if (on) Color.White else inchiostro)
    }

@Composable
fun StageLabel(modifier: Modifier = Modifier, color: Color = vetro, content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalContentColor provides if (color == vetro) inchiostro else Color.White) {
        Row(modifier.heightIn(min = 48.dp).clip(CircleShape).background(color).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { content() }
    }

// ---- Scelte

/** Scelta unica in una fila di caselle uguali. [mark] disegna il contenuto, [label] è ciò che legge lo screen reader. */
@Composable
fun <T> Scale(
    options: List<T>, selected: T?, label: (T) -> String, onPick: (T) -> Unit, modifier: Modifier = Modifier,
    chosen: Color = MaterialTheme.colorScheme.primary, chosenInk: Color = MaterialTheme.colorScheme.onPrimary,
    mark: @Composable (T, Color) -> Unit = { v, _ -> Text(label(v), style = MaterialTheme.typography.labelLarge, maxLines = 1) },
) = Row(modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(6.dp)) {
    val idle = LocalContentColor.current
    for (option in options) {
        val on = option == selected
        val back by animateColorAsState(if (on) chosen else idle.copy(alpha = 0.09f), tween(160), label = "casella")
        val ink = if (on) chosenInk else idle
        Box(Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(14.dp)).background(back)
            .selectable(on, role = Role.RadioButton) { onPick(option) }
            .semantics { contentDescription = label(option) }, Alignment.Center) {
            CompositionLocalProvider(LocalContentColor provides ink) { mark(option, ink) }
        }
    }
}

/** Livello a tacche crescenti: [level] piene su [of]. */
@Composable
fun Notches(level: Int, of: Int, ink: Color, modifier: Modifier = Modifier) = Canvas(modifier.size((of * 6).dp, 20.dp)) {
    val w = 4.dp.toPx()
    val step = (size.width - w) / (of - 1)
    for (i in 0 until of) {
        val h = size.height * (0.3f + 0.7f * (i + 1) / of)
        drawRoundRect(ink.copy(alpha = if (i < level) 1f else 0.25f), Offset(i * step, size.height - h), Size(w, h), CornerRadius(w / 2))
    }
}

/** Faccia da 1 (giù) a 5 (su): la bocca segue il valore. */
@Composable
fun Face(value: Int, ink: Color) = Canvas(Modifier.size(28.dp)) {
    val line = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
    drawCircle(ink, size.width / 2 - 1.dp.toPx(), style = line)
    for (x in listOf(0.36f, 0.64f)) drawCircle(ink, 1.6.dp.toPx(), Offset(size.width * x, size.height * 0.41f))
    val bend = (value - 3) * 0.085f
    val y = 0.66f - bend / 2
    drawPath(Path().apply {
        moveTo(size.width * 0.32f, size.height * y)
        quadraticTo(size.width * 0.5f, size.height * (y + 2 * bend), size.width * 0.68f, size.height * y)
    }, ink, style = line)
}

// ---- Righe

/** Riga di impostazione: a sinistra cosa è, a destra il valore o un comando. */
@Composable
fun SettingRow(title: String, detail: String? = null, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, trailing: @Composable () -> Unit = { if (onClick != null) Icon(Segni.Avanti, null, tint = LocalContentColor.current.copy(alpha = 0.5f)) }) =
    Row((if (onClick != null) modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick) else modifier).fillMaxWidth().heightIn(min = 52.dp).padding(vertical = 4.dp),
        Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (detail != null) Note(detail)
        }
        trailing()
    }

@Composable
fun Toggle(title: String, detail: String?, on: Boolean, onChange: (Boolean) -> Unit) =
    SettingRow(title, detail, Modifier.clip(RoundedCornerShape(12.dp)).toggleable(on, role = Role.Switch, onValueChange = onChange)) { Switch(on, null) }

/** Foglio che sale dal basso con un elenco di azioni. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(title: String, detail: String? = null, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = Margine, end = Margine, bottom = 20.dp).navigationBarsPadding(), Arrangement.spacedBy(4.dp)) {
            Heading(title)
            if (detail != null) Note(detail)
            Spacer(Modifier.height(8.dp))
            content()
        }
    }

@Composable
fun SheetRow(text: String, color: Color = MaterialTheme.colorScheme.onSurface, onClick: () -> Unit) =
    Box(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick), Alignment.CenterStart) {
        Text(text, style = MaterialTheme.typography.titleMedium, color = color)
    }

// ---- Il segno di Fulcro

/** La sessione come un'asta: un tratto per esercizio, lungo quanto dura, e il fulcro sotto il punto raggiunto. */
@Composable
fun Beam(items: List<PlannedExercise>, progress: (Int) -> Float, modifier: Modifier = Modifier, done: Color = MaterialTheme.colorScheme.tertiary, ink: Color = LocalContentColor.current, label: String? = null) {
    val total = items.sumOf { it.seconds }.toFloat()
    val reached = items.indices.sumOf { (items[it].seconds * progress(it)).toDouble() }.toFloat() / total
    val at by animateFloatAsState(reached, tween(600, easing = FastOutSlowInEasing), label = "fulcro")
    Canvas(modifier.fillMaxWidth().height(24.dp).then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier.clearAndSetSemantics { })) {
        val gap = 3.dp.toPx()
        val bar = 8.dp.toPx()
        val room = size.width - gap * (items.size - 1)
        var x = 0f
        var before = 0f
        var tip = 0f
        items.forEachIndexed { i, item ->
            val w = room * item.seconds / total
            val part = ((at * total - before) / item.seconds).coerceIn(0f, 1f)
            drawRoundRect(ink.copy(alpha = 0.26f), Offset(x, 0f), Size(w, bar), CornerRadius(bar / 2))
            if (part > 0f) drawRoundRect(done, Offset(x, 0f), Size((w * part).coerceAtLeast(bar), bar), CornerRadius(bar / 2))
            if (part > 0f || i == 0) tip = x + w * part
            before += item.seconds
            x += w + gap
        }
        val half = 7.dp.toPx()
        val c = tip.coerceIn(half, size.width - half)
        drawPath(Path().apply { moveTo(c, bar + 3.dp.toPx()); lineTo(c + half, size.height); lineTo(c - half, size.height); close() }, ink)
    }
}

/** La settimana da lunedì a domenica, con i giorni allenati pieni. */
@Composable
fun WeekStrip(today: LocalDate, trained: Set<LocalDate>, modifier: Modifier = Modifier) {
    val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val days = (0L..6L).map(monday::plusDays)
    Row(modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "Questa settimana: ${n(days.count { it in trained }, "giorno", "giorni")} di allenamento" }, Arrangement.SpaceBetween) {
        for ((i, day) in days.withIndex()) Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val now = day == today
            Text("LMMGVSD"[i].toString(), style = MaterialTheme.typography.labelMedium, color = if (now) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
            val on = day in trained
            Box(Modifier.size(34.dp).clip(CircleShape)
                .background(if (on) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.surfaceVariant)
                .then(if (now && !on) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier), Alignment.Center) {
                if (on) Icon(Segni.Fatto, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onTertiary)
                else Text("${day.dayOfMonth}", style = MaterialTheme.typography.labelMedium, color = if (day > today) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

// ---- Palco e pannello

/** Spazio del palco coperto dalla barra di stato, dai comandi e dal bordo del pannello. */
@Composable
fun covered(top: Dp, bottom: Dp): PaddingValues = PaddingValues(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + top, bottom = bottom)

/**
 * Palco 3D sopra e pannello sotto; con il telefono in orizzontale, fianco a fianco.
 * Le altezze sono fisse, così il palco non cambia misura quando cambia il contenuto.
 */
@Composable
fun StagePane(
    share: Float, color: Color, stage: @Composable BoxScope.() -> Unit, footer: (@Composable ColumnScope.() -> Unit)? = null,
    body: @Composable ColumnScope.() -> Unit,
) = BoxWithConstraints(Modifier.fillMaxSize().background(color)) {
    val panel: @Composable (Modifier) -> Unit = { m ->
        CompositionLocalProvider(LocalContentColor provides contentColorFor(color)) {
            Column(m) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(Margine), Arrangement.spacedBy(14.dp), content = body)
                if (footer != null) Column(Modifier.padding(start = Margine, end = Margine, bottom = 16.dp), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally, footer)
            }
        }
    }
    if (maxWidth > maxHeight) Row(Modifier.fillMaxSize()) {
        NoStatusBar()
        Box(Modifier.weight(1f).fillMaxHeight()) { stage() }
        panel(Modifier.weight(1f).fillMaxHeight().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.End)))
    } else {
        val top = maxHeight * share
        Box(Modifier.fillMaxWidth().height(top + 28.dp)) { stage() }
        panel(Modifier.padding(top = top).fillMaxSize().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(color).navigationBarsPadding())
    }
}

/** Apre il telefono con il 112 già scritto: a chiamare è sempre la persona. */
fun Context.dialEmergency() = startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:112")))

fun clock(ms: Long): String = ((ms + 999) / 1000).let { "%d:%02d".format(it / 60, it % 60) }
