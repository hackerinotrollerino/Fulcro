@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package io.github.hackerinotrollerino.fulcro.ui

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.material3.LocalContentColor
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.hackerinotrollerino.fulcro.core.Water
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan
import kotlinx.coroutines.launch

/** Da che parte pende il telefono, in radianti: l'acqua resta in piano. Sdraiato non pende da nessuna parte. */
@Composable
private fun rememberTilt(on: Boolean): State<Float> {
    val tilt = remember { mutableFloatStateOf(0f) }
    val context = LocalContext.current
    LifecycleResumeEffect(on) {
        val sensors = context.getSystemService(SensorManager::class.java)
        val sensor = sensors.getDefaultSensor(Sensor.TYPE_GRAVITY).takeIf { on && Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f }
        var smooth = 0f
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val (x, y) = e.values
                val angle = (atan2(x, y) * (hypot(x, y) / SensorManager.GRAVITY_EARTH).coerceAtMost(1f)).coerceIn(-0.6f, 0.6f)
                smooth += (angle - smooth) * 0.18f
                // Sotto mezzo grado non si vede: fermo il telefono, fermo il disegno.
                if (abs(smooth - tilt.floatValue) > 0.008f) tilt.floatValue = smooth
            }
            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
        }
        if (sensor != null) sensors.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        onPauseOrDispose { sensors.unregisterListener(listener) }
    }
    return tilt
}

/** Il profilo dell'acqua: due onde che si muovono finché è agitata, poi quasi ferme. */
private fun surface(path: Path, size: Size, share: Float, phase: Float, height: Float, tilt: Float): Path = path.apply {
    reset()
    if (share <= 0f) return@apply
    val level = size.height * (1 - share)
    moveTo(0f, size.height)
    var x = 0f
    while (x <= size.width) {
        val t = x / size.width
        // Piena fino all'orlo non può pendere.
        val slope = (x - size.width / 2) * tan(tilt) * (1 - share).coerceIn(0f, 0.25f) * 4
        lineTo(x, level + slope + height * sin((t * 1.6f + phase) * 2 * PI).toFloat())
        x += size.width / 48
    }
    lineTo(size.width, size.height)
    close()
}

/**
 * Quanto hai bevuto, come acqua che riempie una forma. [lively]: si agita quando cambia e segue l'inclinazione del telefono; si ferma da sola, per non consumare.
 * [content] si disegna due volte, fuori e dentro l'acqua, così si legge sempre.
 */
@Composable
fun WaterDial(share: Float, size: Dp, label: String, modifier: Modifier = Modifier, lively: Boolean = false, content: @Composable BoxScope.() -> Unit) {
    val target = share.coerceIn(0f, 1f)
    val level = remember { Animatable(if (lively) 0f else target) }
    val phase = remember { Animatable(0f) }
    val stir = remember { Animatable(0f) }
    LaunchedEffect(target) {
        if (!lively) { level.snapTo(target); return@LaunchedEffect }
        if (level.value == target) return@LaunchedEffect
        launch { stir.snapTo(1f); stir.animateTo(0f, tween(CALM, easing = LinearOutSlowInEasing)) }
        launch { phase.animateTo(phase.value + CALM / 1400f, tween(CALM, easing = LinearEasing)) }
        level.animateTo(target, tween(1100, easing = LinearOutSlowInEasing))
    }
    val tilt = rememberTilt(lively)
    val colors = MaterialTheme.colorScheme
    val front = remember { Path() }
    val back = remember { Path() }
    val inside = remember { Path() }
    fun wave(size: Size) = size.height * (0.012f + 0.035f * stir.value)
    Box(modifier.size(size).clearAndSetSemantics { contentDescription = label }.clip(MaterialShapes.Cookie9Sided.toShape()).background(trough).drawBehind {
        drawPath(surface(back, this.size, level.value, -phase.value * 0.8f + 0.45f, wave(this.size) * 1.3f, tilt.value), colors.primary.copy(alpha = 0.35f))
        drawPath(surface(front, this.size, level.value, phase.value, wave(this.size), tilt.value), colors.primary)
    }, Alignment.Center) {
        CompositionLocalProvider(LocalContentColor provides colors.onSurface) { Box(Modifier.fillMaxSize(), Alignment.Center, content = content) }
        Box(Modifier.fillMaxSize().drawWithContent {
            clipPath(surface(inside, this.size, level.value, phase.value, wave(this.size), tilt.value)) { drawRect(colors.primary); this@drawWithContent.drawContent() }
        }, Alignment.Center) { CompositionLocalProvider(LocalContentColor provides colors.onPrimary) { content() } }
    }
}

/** L'acqua di oggi con i litri scritti dentro. Quella piccola dice solo il numero. La forma ha una misura fissa, e i numeri la seguono. */
@Composable
fun DrunkDial(drunk: Int, goal: Int, size: Dp, modifier: Modifier = Modifier, lively: Boolean = false) =
    WaterDial(drunk.toFloat() / goal, size, "Bevuti ${Water.amount(drunk)} su ${Water.amount(goal)}", modifier, lively) {
        if (size < 100.dp) Text(Water.litres(drunk), style = figures(size * 0.27f), maxLines = 1, softWrap = false)
        else Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(Water.litres(drunk), style = figures(size * 0.26f), maxLines = 1, softWrap = false)
            Text("di ${Water.amount(goal)}", style = MaterialTheme.typography.titleMediumEmphasized.copy(fontSize = figures(size * 0.07f).fontSize), maxLines = 1, softWrap = false)
        }
    }

/** Quanto ci mette l'acqua a calmarsi. */
private const val CALM = 5_000
