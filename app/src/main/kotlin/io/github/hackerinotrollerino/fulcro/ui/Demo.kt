package io.github.hackerinotrollerino.fulcro.ui

import android.graphics.BitmapFactory
import android.util.LruCache
import android.view.ViewGroup
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.viewinterop.AndroidView
import io.github.hackerinotrollerino.fulcro.core.Anatomy
import io.github.hackerinotrollerino.fulcro.core.Exercise
import io.github.hackerinotrollerino.fulcro.core.Plate
import io.github.hackerinotrollerino.fulcro.scena.Framing
import io.github.hackerinotrollerino.fulcro.scena.Glow
import io.github.hackerinotrollerino.fulcro.scena.Look
import io.github.hackerinotrollerino.fulcro.scena.Paint
import io.github.hackerinotrollerino.fulcro.scena.Stage
import io.github.hackerinotrollerino.fulcro.scena.Views
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Lo sfondo del robot: un tono medio del tema, dove staccano sia i gusci chiari sia le parti nere. */
val backdrop: Color @Composable get() = MaterialTheme.colorScheme.run { if (isSystemInDarkTheme()) lerp(secondaryContainer, surfaceContainerHighest, 0.35f) else lerp(secondaryFixedDim, surfaceContainerHighest, 0.30f) }

@Composable
private fun paint(): Paint = MaterialTheme.colorScheme.run {
    val dark = isSystemInDarkTheme()
    Paint(floor = lerp(backdrop, Color.White, if (dark) 0.04f else 0.10f).toArgb(), wall = lerp(backdrop, Color.White, if (dark) 0.10f else 0.35f).toArgb(),
        mat = (if (dark) primaryContainer else lerp(primary, primaryContainer, 0.35f)).toArgb(), band = (if (dark) primary else tertiary).toArgb())
}

private val cache = LruCache<String, ImageBitmap>(60)

/** Miniatura letta fuori dal thread principale: l'elenco scorre senza scatti. */
@Composable
fun Thumbnail(exercise: Exercise, modifier: Modifier = Modifier) {
    val assets = LocalContext.current.assets
    val image by produceState(cache[exercise.id], exercise.id) {
        value = cache[exercise.id] ?: withContext(Dispatchers.IO) { assets.open("miniature/${exercise.id}.webp").use(BitmapFactory::decodeStream).asImageBitmap() }.also { cache.put(exercise.id, it) }
    }
    Box(modifier.background(backdrop)) { image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } }
}

/** La miniatura al posto del robot finché non è pronto: stessa distanza e stesso centro, così quando arriva quello vero non si nota lo stacco. */
@Composable
private fun StandIn(exercise: Exercise, covered: PaddingValues) = BoxWithConstraints(Modifier.fillMaxSize().clipToBounds().background(backdrop)) {
    val framing = Views.of(LocalContext.current, exercise.id)
    val top = covered.calculateTopPadding()
    val bottom = covered.calculateBottomPadding()
    val free = (maxHeight - top - bottom).coerceAtLeast(maxHeight / 3) / maxHeight
    // La miniatura è quadrata e scattata senza comandi attorno: quanto è grande il corpo dipende solo dalla distanza.
    val side = maxHeight * (framing.reach(1f, 1f) * Framing.THUMB_ZOOM / framing.reach(maxWidth / maxHeight, free))
    Thumbnail(exercise, Modifier.requiredSize(side).align(Alignment.Center).offset(y = (top - bottom) / 2))
}

/** Un solo palco per tutta l'app: caricare il modello costa, cambiare esercizio no. */
val LocalStage = staticCompositionLocalOf<Lazy<Stage>> { error("Palco non disponibile") }

/** La dimostrazione di un esercizio. Finché la scena non è pronta mostra la miniatura. */
@Composable
fun StageView(
    exercise: Exercise, modifier: Modifier = Modifier, playing: Boolean = true, speed: Float = 1f, covered: PaddingValues = PaddingValues(), hold: Boolean = false, only: Set<Plate>? = null, thrifty: Boolean = false, onTurn: (() -> Unit)? = null,
) = StageView(remember(exercise.id, only, hold) { Look(exercise.id, Glow.of(exercise, only), Anatomy.sides(exercise.id, hold)) }, "Dimostrazione 3D: ${exercise.name}. Trascina per girare intorno.", modifier, playing, speed, covered, hold, thrifty, onTurn) { StandIn(exercise, covered) }

/** [hold] ferma il movimento nella posa più riconoscibile. [covered] è lo spazio in alto e in basso occupato dai comandi, oltre alla barra di stato. */
@Composable
fun StageView(look: Look, label: String, modifier: Modifier = Modifier, playing: Boolean = true, speed: Float = 1f, covered: PaddingValues = PaddingValues(), hold: Boolean = false, thrifty: Boolean = false, onTurn: (() -> Unit)? = null, waiting: @Composable () -> Unit = {}) {
    val stage = LocalStage.current.value
    val (top, bottom) = with(LocalDensity.current) { covered.calculateTopPadding().roundToPx() to covered.calculateBottomPadding().roundToPx() }
    val paint = paint()
    Box(modifier.background(backdrop)) {
        AndroidView(
            factory = { stage.also { (it.parent as? ViewGroup)?.removeView(it) } },
            update = { it.dress(paint); it.show(look); it.playing = playing; it.hold = hold; it.speed = speed; it.thrifty = thrifty; it.onTurn = onTurn; it.coveredTop = top; it.coveredBottom = bottom },
            modifier = Modifier.fillMaxSize().semantics { contentDescription = label },
        )
        AnimatedVisibility(!stage.ready, enter = EnterTransition.None, exit = fadeOut(tween(280))) { waiting() }
    }
}
