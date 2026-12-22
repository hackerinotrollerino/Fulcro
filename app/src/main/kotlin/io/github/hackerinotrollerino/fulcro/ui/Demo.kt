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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.viewinterop.AndroidView
import io.github.hackerinotrollerino.fulcro.core.Exercise
import io.github.hackerinotrollerino.fulcro.scena.Look
import io.github.hackerinotrollerino.fulcro.scena.Muscles
import io.github.hackerinotrollerino.fulcro.scena.Stage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Il colore della stanza 3D: riempie lo spazio finché l'immagine non c'è. */
private val stanza = Color(0xFFB9AC99)
private val cache = LruCache<String, ImageBitmap>(60)

/** Miniatura letta fuori dal thread principale: l'elenco scorre senza scatti. */
@Composable
fun Thumbnail(exercise: Exercise, modifier: Modifier = Modifier) {
    val assets = LocalContext.current.assets
    val image by produceState(cache[exercise.id], exercise.id) {
        value = cache[exercise.id] ?: withContext(Dispatchers.IO) { assets.open("miniature/${exercise.id}.webp").use(BitmapFactory::decodeStream).asImageBitmap() }.also { cache.put(exercise.id, it) }
    }
    Box(modifier.background(stanza)) { image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } }
}

/** Un solo palco per tutta l'app: caricare la stanza costa, cambiare esercizio no. */
val LocalStage = staticCompositionLocalOf<Lazy<Stage>> { error("Palco non disponibile") }

/** La dimostrazione di un esercizio. Finché la scena non è pronta mostra la miniatura. */
@Composable
fun StageView(exercise: Exercise, modifier: Modifier = Modifier, playing: Boolean = true, speed: Float = 1f, covered: PaddingValues = PaddingValues(), onTurn: (() -> Unit)? = null) =
    StageView(remember(exercise.id) { Look(exercise.id, Muscles.of(exercise)) }, "Dimostrazione 3D: ${exercise.name}. Trascina per girare intorno.", modifier, playing, speed, covered, onTurn) { Thumbnail(exercise, Modifier.fillMaxSize()) }

/** [covered] è lo spazio in alto e in basso occupato dai comandi, oltre alla barra di stato. */
@Composable
fun StageView(look: Look, label: String, modifier: Modifier = Modifier, playing: Boolean = true, speed: Float = 1f, covered: PaddingValues = PaddingValues(), onTurn: (() -> Unit)? = null, waiting: @Composable () -> Unit = {}) {
    val stage = LocalStage.current.value
    val (top, bottom) = with(LocalDensity.current) { covered.calculateTopPadding().roundToPx() to covered.calculateBottomPadding().roundToPx() }
    Box(modifier.background(stanza)) {
        AndroidView(
            factory = { stage.also { (it.parent as? ViewGroup)?.removeView(it) } },
            update = { it.show(look); it.playing = playing; it.speed = speed; it.onTurn = onTurn; it.coveredTop = top; it.coveredBottom = bottom },
            modifier = Modifier.fillMaxSize().semantics { contentDescription = label },
        )
        AnimatedVisibility(!stage.ready, enter = EnterTransition.None, exit = fadeOut(tween(280))) { waiting() }
    }
}
