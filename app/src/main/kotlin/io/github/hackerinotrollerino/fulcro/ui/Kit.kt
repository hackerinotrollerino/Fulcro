@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package io.github.hackerinotrollerino.fulcro.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.hackerinotrollerino.fulcro.updates.Updater
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

val Margine = 16.dp
private val Grande = RoundedCornerShape(28.dp)

/** Fondo di tasti spenti, giorni e binari dentro un riquadro: più scuro del riquadro in entrambi i temi. */
val trough: Color @Composable get() = if (isSystemInDarkTheme()) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surfaceContainerHighest

// ---- Pagina

/** Schermata con il titolo grande che si riduce scorrendo. */
@Composable
fun Page(
    title: String, padding: PaddingValues, subtitle: String? = null, state: LazyListState = rememberLazyListState(), bottom: Dp = 24.dp, onBack: (() -> Unit)? = null, content: LazyListScope.() -> Unit,
) {
    val bar = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer).nestedScroll(bar.nestedScrollConnection)) {
        PageBar(title, subtitle, bar, onBack)
        LazyColumn(Modifier.fillMaxSize(), state, PaddingValues(Margine, 8.dp, Margine, padding.calculateBottomPadding() + bottom), verticalArrangement = Arrangement.spacedBy(20.dp), content = content)
    }
}

@Composable
fun PageBar(title: String, subtitle: String?, scroll: androidx.compose.material3.TopAppBarScrollBehavior, onBack: (() -> Unit)? = null) = LargeFlexibleTopAppBar(
    { Text(title) }, navigationIcon = { if (onBack != null) FilledTonalIconButton(onBack, IconButtonDefaults.shapes(), Modifier.padding(start = 8.dp)) { Icon(Segni.Indietro, "Indietro") } }, subtitle = subtitle?.let { { Text(it) } }, scrollBehavior = scroll,
    colors = TopAppBarDefaults.topAppBarColors(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.colorScheme.surfaceContainer),
)

/** Riquadro libero, con lo stesso aspetto dei gruppi. */
@Composable
fun Panel(modifier: Modifier = Modifier, title: String? = null, color: Color = MaterialTheme.colorScheme.surfaceBright, content: @Composable ColumnScope.() -> Unit) =
    Surface(modifier.fillMaxWidth(), Grande, color, contentColorFor(color).takeIf { it != Color.Unspecified } ?: MaterialTheme.colorScheme.onSurface) {
        Column(Modifier.padding(20.dp), Arrangement.spacedBy(12.dp)) {
            if (title != null) Heading(title)
            content()
        }
    }

@Composable
fun Heading(text: String, modifier: Modifier = Modifier) = Text(text, modifier.semantics { heading() }, style = MaterialTheme.typography.titleLargeEmphasized)

/** Testo di spiegazione. */
@Composable
fun Note(text: String, modifier: Modifier = Modifier, align: TextAlign? = null) =
    Text(text, modifier, style = MaterialTheme.typography.bodyMedium, color = LocalContentColor.current.copy(alpha = 0.86f), textAlign = align)

fun n(count: Int, one: String, many: String) = "$count ${if (count == 1) one else many}"

fun List<String>.sentence(): String =
    (if (size < 2) joinToString() else dropLast(1).joinToString() + " e " + last()).replaceFirstChar(Char::uppercase)

/** Entrata breve, con la molla del tema: sale di poco e compare. */
fun Modifier.arrive(key: Any?): Modifier = composed {
    val shown = remember(key) { Animatable(0f) }
    val motion = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    LaunchedEffect(key) { shown.animateTo(1f, motion) }
    graphicsLayer { alpha = shown.value.coerceIn(0f, 1f); translationY = (1 - shown.value) * 24.dp.toPx() }
}

// ---- Gruppi di righe, come nelle Impostazioni

enum class Tint {
    ONE, TWO, THREE, ALERT;

    val container @Composable get() = with(MaterialTheme.colorScheme) { when (this@Tint) { ONE -> primaryContainer; TWO -> secondaryContainer; THREE -> tertiaryContainer; ALERT -> errorContainer } }
    val ink @Composable get() = with(MaterialTheme.colorScheme) { when (this@Tint) { ONE -> onPrimaryContainer; TWO -> onSecondaryContainer; THREE -> onTertiaryContainer; ALERT -> onErrorContainer } }
}

@Composable
fun RoundIcon(icon: ImageVector, tint: Tint, size: Dp = 40.dp) =
    Box(Modifier.size(size).clip(CircleShape).background(tint.container), Alignment.Center) { Icon(icon, null, Modifier.size(size * 0.58f), tint = tint.ink) }

class GroupScope {
    internal val rows = mutableListOf<@Composable (ListItemShapes) -> Unit>()

    /** Riga con icona, testo e valore o comando a destra. */
    fun row(title: String, detail: String? = null, icon: ImageVector? = null, tint: Tint = Tint.TWO, onClick: (() -> Unit)? = null, trailing: @Composable (() -> Unit)? = null) {
        val end: @Composable (() -> Unit)? = trailing ?: if (onClick != null) ({ Icon(Segni.Avanti, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }) else null
        val start: @Composable (() -> Unit)? = icon?.let { { RoundIcon(it, tint) } }
        custom(start, detail, onClick, end) { Text(title, style = MaterialTheme.typography.titleMedium) }
    }

    fun toggle(title: String, detail: String?, icon: ImageVector, tint: Tint, on: Boolean, onChange: (Boolean) -> Unit) {
        rows += { shapes ->
            SegmentedListItem(checked = on, onCheckedChange = onChange, shapes = shapes.copy(selectedShape = shapes.shape), leadingContent = { RoundIcon(icon, tint) },
                supportingContent = detail?.let { { Text(it) } }, trailingContent = { Switch(on, null) }, verticalAlignment = Alignment.CenterVertically,
                colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceBright, selectedContainerColor = MaterialTheme.colorScheme.surfaceBright)) { Text(title, style = MaterialTheme.typography.titleMedium) }
        }
    }

    /** [over]: una riga piccola sopra il titolo. [on]: la riga scelta, evidenziata. */
    fun custom(leading: @Composable (() -> Unit)?, detail: String?, onClick: (() -> Unit)?, trailing: @Composable (() -> Unit)?, over: String? = null, on: Boolean = false, content: @Composable () -> Unit) {
        rows += { shapes ->
            val colors = ListItemDefaults.segmentedColors(containerColor = if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceBright)
            val support: @Composable (() -> Unit)? = detail?.let { { Text(it) } }
            val above: @Composable (() -> Unit)? = over?.let { { Text(it) } }
            if (onClick != null) SegmentedListItem(onClick = onClick, shapes = shapes, leadingContent = leading, trailingContent = trailing, overlineContent = above, supportingContent = support, verticalAlignment = Alignment.CenterVertically, colors = colors, content = content)
            else SegmentedListItem(shapes, leadingContent = leading, trailingContent = trailing, overlineContent = above, supportingContent = support, verticalAlignment = Alignment.CenterVertically, colors = colors, content = content)
        }
    }

    /** Riga con contenuto libero. */
    fun block(content: @Composable ColumnScope.() -> Unit) {
        rows += { shapes -> Surface(Modifier.fillMaxWidth(), shapes.shape, MaterialTheme.colorScheme.surfaceBright) { Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp), content = content) } }
    }
}

@Composable
fun Group(title: String? = null, modifier: Modifier = Modifier, content: GroupScope.() -> Unit) = Column(modifier) {
    if (title != null) Text(title, Modifier.padding(start = 16.dp, bottom = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
    val rows = GroupScope().apply(content).rows
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) { rows.forEachIndexed { i, row -> row(ListItemDefaults.segmentedShapes(i, rows.size)) } }
}

// ---- Tasti

/** Tasto con testo e icona. [height] sceglie fra le misure di Material: 56 medio, 96 grande. Premuto cambia forma. */
@Composable
fun BigButton(
    text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, height: Dp = ButtonDefaults.MediumContainerHeight, enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.buttonColors(), source: androidx.compose.foundation.interaction.MutableInteractionSource? = null, onClick: () -> Unit,
) = Button(onClick, ButtonDefaults.shapesFor(height), modifier.heightIn(min = height), enabled, colors, contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp), interactionSource = source) {
    if (icon != null) {
        Icon(icon, null, Modifier.size(ButtonDefaults.iconSizeFor(height)))
        Spacer(Modifier.width(8.dp))
    }
    Text(text, style = when { height >= 72.dp -> MaterialTheme.typography.titleLargeEmphasized; height >= 56.dp -> MaterialTheme.typography.titleMediumEmphasized; else -> MaterialTheme.typography.labelLargeEmphasized }, textAlign = TextAlign.Center)
}

@Composable
fun SmallButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) = Button(onClick, ButtonDefaults.shapes(), modifier, colors = ButtonDefaults.filledTonalButtonColors()) { Text(text) }

/** Tasto tondo sopra il palco 3D. */
@Composable
fun StageButton(icon: ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    FilledTonalIconButton(onClick, IconButtonDefaults.shapes(), modifier.size(48.dp)) { Icon(icon, label) }

/** Etichetta a pillola, per dati brevi. */
@Composable
fun Tag(text: String, icon: ImageVector? = null, color: Color = MaterialTheme.colorScheme.secondaryContainer, dot: Color? = null) = Surface(shape = CircleShape, color = color) {
    Row(Modifier.heightIn(min = 32.dp).padding(horizontal = 12.dp, vertical = 6.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        if (icon != null) Icon(icon, null, Modifier.size(18.dp))
        if (dot != null) Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

/** Scelta unica fra tasti connessi: quello scelto diventa una pillola. */
@Composable
fun <T> Choice(options: List<T>, selected: T?, label: (T) -> String, onPick: (T) -> Unit, modifier: Modifier = Modifier, content: @Composable (T) -> Unit = { Fitted(label(it), MaterialTheme.typography.labelLarge) }) =
    Row(modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        options.forEachIndexed { i, option ->
            ToggleButton(option == selected, { onPick(option) }, Modifier.weight(1f).height(56.dp).semantics { role = Role.RadioButton; contentDescription = label(option) },
                shapes = when (i) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                colors = ToggleButtonDefaults.colors(containerColor = trough), contentPadding = PaddingValues(4.dp)) {
                // Il tasto dice già la sua risposta per intero: il testo dentro, per chi ascolta, sarebbe una ripetizione.
                Box(Modifier.clearAndSetSemantics { }, Alignment.Center) { content(option) }
            }
        }
    }

private val facce by lazy(LazyThreadSafetyMode.NONE) { listOf(Segni.Faccia1, Segni.Faccia2, Segni.Faccia3, Segni.Faccia4, Segni.Faccia5) }

/** Faccia da 1 (giù) a 5 (su). */
@Composable
fun Face(value: Int) = Icon(facce[value - 1], null, Modifier.size(28.dp))

/** Cosa vogliono dire i due estremi di una fila di facce: si va sempre da male a bene, da sinistra a destra. */
@Composable
fun Ends(low: String, high: String) = Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp).clearAndSetSemantics { }, Arrangement.SpaceBetween) {
    for (text in listOf(low, high)) Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Domanda a sinistra, risposta scelta a destra. */
@Composable
fun Asked(question: String, answer: String?) = Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
    Text(question, Modifier.weight(1f, fill = false).padding(end = 12.dp), style = MaterialTheme.typography.titleMedium)
    if (answer != null) Text(answer, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.End)
}

/**
 * Apre una schermata di Android e aspetta la risposta. Intanto l'app non si aggiorna: chi sta scegliendo un file
 * o concedendo un permesso la ritroverebbe chiusa.
 */
@Composable
fun <I, O> rememberAsk(contract: ActivityResultContract<I, O>, onResult: (O) -> Unit): (I) -> Unit {
    val launcher = rememberLauncherForActivityResult(contract) { Updater.waiting = false; onResult(it) }
    return { input ->
        Updater.waiting = true
        runCatching { launcher.launch(input) }.onFailure { Updater.waiting = false; Log.w("Fulcro", "Schermata non disponibile", it) }
    }
}

// ---- Numeri e settimana

/** Dato grande in un riquadro colorato. */
@Composable
fun Figure(value: String, label: String, tint: Tint, modifier: Modifier = Modifier) = Surface(modifier.semantics(mergeDescendants = true) { }, Grande, tint.container, tint.ink) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 18.dp)) {
        // Con il testo ingrandito si riducono quanto basta per restare interi.
        Fitted(value, MaterialTheme.typography.headlineLargeEmphasized)
        Fitted(label, MaterialTheme.typography.labelLarge)
    }
}

/** Un testo su una riga che si riduce quanto basta per restare intero: un numero tagliato sembra un altro numero. Il minimo non segue il testo ingrandito, altrimenti non ci starebbe lo stesso. */
@Composable
fun Fitted(text: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = Color.Unspecified, align: TextAlign? = null) {
    val least = with(LocalDensity.current) { 8.dp.toSp() }
    Text(text, modifier, color, style = style, maxLines = 1, softWrap = false, textAlign = align, autoSize = TextAutoSize.StepBased(if (least < style.fontSize) least else style.fontSize, style.fontSize, 0.5.sp))
}

/** La settimana da lunedì a domenica: i giorni allenati diventano un biscotto pieno. */
@Composable
fun WeekStrip(today: LocalDate, trained: Set<LocalDate>, modifier: Modifier = Modifier) {
    val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val days = (0L..6L).map(monday::plusDays)
    Row(modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "Questa settimana: ${n(days.count { it in trained }, "giorno", "giorni")} di allenamento" }, Arrangement.SpaceBetween) {
        for ((i, day) in days.withIndex()) Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val now = day == today
            val on = day in trained
            val colors = MaterialTheme.colorScheme
            Text("LMMGVSD"[i].toString(), style = if (now) MaterialTheme.typography.labelLargeEmphasized else MaterialTheme.typography.labelLarge, color = if (now) colors.primary else colors.onSurfaceVariant)
            Box(Modifier.size(40.dp).clip(if (on) MaterialShapes.Cookie9Sided.toShape() else CircleShape)
                .background(if (on) colors.primary else if (now) colors.primaryContainer else trough), Alignment.Center) {
                if (on) Icon(Segni.Fatto, null, Modifier.size(22.dp), tint = colors.onPrimary)
                else Text("${day.dayOfMonth}", style = MaterialTheme.typography.labelLarge, color = if (now) colors.onPrimaryContainer else colors.onSurfaceVariant)
            }
        }
    }
}

// ---- Foglio dal basso

@Composable
fun Sheet(title: String, detail: String? = null, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    ModalBottomSheet(onDismiss, sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)), containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = Margine, end = Margine, bottom = 16.dp).navigationBarsPadding(), Arrangement.spacedBy(16.dp)) {
            Column(Modifier.padding(horizontal = 8.dp), Arrangement.spacedBy(4.dp)) {
                Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmallEmphasized)
                if (detail != null) Note(detail)
            }
            content()
        }
    }

/** Chiede un numero intero; vuoto vuol dire nessuno, e [empty] spiega cosa succede allora. */
@Composable
fun NumberDialog(title: String, note: String, unit: String, range: IntRange, current: Int?, empty: String, onDismiss: () -> Unit, onSave: (Int?) -> Unit) {
    var text by remember { mutableStateOf(current?.toString().orEmpty()) }
    val value = text.toIntOrNull()
    val wrong = text.isNotEmpty() && (value == null || value !in range)
    val told = wrong && text.length >= range.first.toString().length
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(onDismiss, title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Note(note)
                OutlinedTextField(text, { t -> text = t.filter(Char::isDigit).take(range.last.toString().length) }, Modifier.fillMaxWidth().focusRequester(focus), suffix = { Text(unit) }, isError = told, singleLine = true,
                    supportingText = { Text(if (told) "Scrivi un numero tra ${range.first} e ${range.last}" else empty) },
                    textStyle = MaterialTheme.typography.headlineSmall,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done), keyboardActions = KeyboardActions { if (!wrong) onSave(value) })
            }
        },
        confirmButton = { TextButton({ onSave(value) }, enabled = !wrong) { Text("Salva") } },
        dismissButton = { TextButton(onDismiss) { Text("Annulla") } })
}

// ---- Palco e pannello

/** Spazio del palco coperto dalla barra di stato, dai comandi e dal bordo del pannello. */
@Composable
fun covered(top: Dp, bottom: Dp): PaddingValues = PaddingValues(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + top, bottom = bottom)

/** Quanto è alta la parte del pannello che si vede senza scorrere: chi ha una cosa sola da dire a due metri di distanza ci si adatta. */
val LocalRoom = compositionLocalOf { Dp.Infinity }

/**
 * Palco 3D sopra e pannello sotto; con il telefono in orizzontale, fianco a fianco.
 * Le altezze sono fisse, così il palco non cambia misura quando cambia il contenuto. [low]: quanto lasciare al palco quando la finestra è bassa, per esempio a schermo diviso.
 */
@Composable
fun StagePane(
    share: Float, color: Color, ink: Color, stage: @Composable BoxScope.() -> Unit, footer: (@Composable ColumnScope.() -> Unit)? = null, low: Dp? = null, body: @Composable ColumnScope.() -> Unit,
) = BoxWithConstraints(Modifier.fillMaxSize().background(color)) {
    val panel: @Composable (Modifier) -> Unit = { m ->
        CompositionLocalProvider(LocalContentColor provides ink) {
            Column(m) {
                BoxWithConstraints(Modifier.weight(1f)) {
                    val room = maxHeight - 40.dp
                    CompositionLocalProvider(LocalRoom provides room) { Column(Modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(horizontal = Margine, vertical = 20.dp), Arrangement.spacedBy(16.dp), content = body) }
                }
                if (footer != null) Column(Modifier.padding(start = Margine, end = Margine, bottom = 12.dp), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally, footer)
            }
        }
    }
    if (maxWidth > maxHeight) Row(Modifier.fillMaxSize()) {
        NoStatusBar()
        Box(Modifier.weight(1f).fillMaxHeight()) { stage() }
        panel(Modifier.weight(1f).fillMaxHeight().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.End)))
    } else {
        val top = if (low != null && maxHeight < 520.dp) low else maxHeight * share
        Box(Modifier.fillMaxWidth().height(top + 32.dp)) { stage() }
        panel(Modifier.padding(top = top).fillMaxSize().clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)).background(color).navigationBarsPadding())
    }
}

/** Apre il telefono con il 112 già scritto: a chiamare è sempre la persona. */
fun Context.dialEmergency() = startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:112")))

fun clock(ms: Long): String = ((ms + 999) / 1000).let { "%d:%02d".format(it / 60, it % 60) }
