@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package io.github.hackerinotrollerino.fulcro.ui

import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.hackerinotrollerino.fulcro.core.AppData
import io.github.hackerinotrollerino.fulcro.core.Instead
import io.github.hackerinotrollerino.fulcro.core.InsteadKind
import io.github.hackerinotrollerino.fulcro.core.Scroll
import io.github.hackerinotrollerino.fulcro.core.ScrollReason
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos

private val InsteadKind.icon: ImageVector get() = when (this) {
    InsteadKind.DORMI -> Segni.Sonno; InsteadKind.ALLENATI -> Segni.Manubrio; InsteadKind.BEVI -> Segni.Goccia; InsteadKind.PELLE -> Segni.Viso; InsteadKind.ALTRO -> Segni.Lampadina
}
internal val ScrollReason.icon: ImageVector get() = when (this) {
    ScrollReason.MESSAGGIO -> Segni.Parla; ScrollReason.CERCO -> Segni.Occhio; ScrollReason.PAUSA -> Segni.Pausa; ScrollReason.NIENTE -> Segni.Cambia
}

/** Mezzo respiro: tre secondi dentro, tre fuori. */
private const val HALF = 3f

/**
 * Un respiro davanti a Instagram. "Lascia stare" c'è da subito ed è il tasto più grande; per entrare si aspetta la fine del respiro e si dice perché.
 * [wait]: i secondi da aspettare, quando si sanno.
 */
@Composable
fun PauseScreen(
    d: AppData, today: LocalDate, again: Boolean, wait: Int?, instead: Instead, onLeave: () -> Unit, onInstead: () -> Unit, onEnter: (ScrollReason) -> Unit,
) = Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
    var past by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(wait) {
        if (wait == null) return@LaunchedEffect
        val from = withFrameNanos { it }
        while (past < wait) past = withFrameNanos { (it - from) / 1e9f }
    }
    val left = if (wait == null) null else ceil(wait - past).toInt().coerceAtLeast(0)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).safeDrawingPadding().padding(horizontal = Margine, vertical = 24.dp), Arrangement.spacedBy(20.dp), Alignment.CenterHorizontally) {
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
            Text(if (again) "Il tempo che avevi scelto è finito" else "Un respiro prima di Instagram", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMediumEmphasized, textAlign = TextAlign.Center)
            Note(if (wait == null) " " else Scroll.facts(d, today), align = TextAlign.Center)
        }
        Breath(past, wait ?: 1)
        BigButton(if (again) "Basta così" else "Lascia stare", Modifier.fillMaxWidth(), Segni.Fatto, 72.dp, onClick = onLeave)
        Group { row(instead.title, instead.text, instead.kind.icon, Tint.THREE, onInstead) }
        if (left != 0) Note(if (left == null) " " else "Fra ${n(left, "secondo", "secondi")} puoi entrare.", Modifier.padding(top = 8.dp), TextAlign.Center)
        else Group(if (again) "Resto ancora perché" else "Entro perché", Modifier.arrive(true).semantics { liveRegion = LiveRegionMode.Polite }) {
            for (r in ScrollReason.entries) row(r.label, null, r.icon, Tint.TWO, { onEnter(r) }) { Text("${Scroll.minutes(d, today, r)} min", style = MaterialTheme.typography.titleMediumEmphasized, color = MaterialTheme.colorScheme.primary) }
        }
    }
}

/** Una forma che si allarga e si stringe al ritmo del respiro, con intorno il tempo che manca. */
@Composable
private fun Breath(past: Float, total: Int) {
    val context = LocalContext.current
    val still = remember { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    val done = past >= total
    val wave = if (still || done) 1f else (1 - cos(past / HALF * PI).toFloat()) / 2
    val colors = MaterialTheme.colorScheme
    val track = trough
    Box(Modifier.size(216.dp).clearAndSetSemantics { }, Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 10.dp.toPx()
            val box = Size(size.width - w, size.height - w)
            drawArc(track, 0f, 360f, false, Offset(w / 2, w / 2), box, style = Stroke(w))
            drawArc(colors.primary, -90f, 360f * (past / total).coerceIn(0f, 1f), false, Offset(w / 2, w / 2), box, style = Stroke(w, cap = StrokeCap.Round))
        }
        Box(Modifier.size(168.dp).graphicsLayer { scaleX = 0.62f + 0.38f * wave; scaleY = scaleX; rotationZ = if (still) 0f else past * 8 }.clip(MaterialShapes.Cookie9Sided.toShape()).background(colors.primaryContainer))
        Text(if (done) "Ecco" else if ((past / HALF).toInt() % 2 == 0) "Inspira" else "Espira", style = MaterialTheme.typography.titleLargeEmphasized, color = colors.onPrimaryContainer)
    }
}
