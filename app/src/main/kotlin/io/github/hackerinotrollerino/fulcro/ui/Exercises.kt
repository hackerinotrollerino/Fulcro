package io.github.hackerinotrollerino.fulcro.ui

import android.graphics.BitmapFactory
import android.view.ViewGroup
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.hackerinotrollerino.fulcro.core.Area
import io.github.hackerinotrollerino.fulcro.core.Catalog
import io.github.hackerinotrollerino.fulcro.core.Exercise
import io.github.hackerinotrollerino.fulcro.scena.Stage

@Composable
fun ExerciseList(padding: PaddingValues, onOpen: (Exercise) -> Unit) {
    LazyColumn(contentPadding = padding, modifier = Modifier.fillMaxSize()) {
        item { Title("Esercizi", "Tocca un esercizio per vederlo in 3D da ogni lato.") }
        for (area in Area.entries) {
            item(key = area.name) {
                Text(area.label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 20.dp, top = 20.dp, bottom = 4.dp))
            }
            items(Catalog.all.filter { it.area == area }, key = { it.id }) { e -> ExerciseRow(e) { onOpen(e) } }
        }
    }
}

@Composable
fun Title(text: String, subtitle: String? = null) {
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp)) {
        Text(text, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.SemiBold)
        if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun ExerciseRow(exercise: Exercise, detail: String = exercise.primary.joinToString { it.label }, horizontal: Dp = 20.dp, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = horizontal, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Thumbnail(exercise, Modifier.size(76.dp).clip(RoundedCornerShape(16.dp)))
        Column(Modifier.weight(1f)) {
            Text(exercise.name, style = MaterialTheme.typography.titleMedium)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun Thumbnail(exercise: Exercise, modifier: Modifier = Modifier, scale: ContentScale = ContentScale.Fit) {
    val context = LocalContext.current
    val image = remember(exercise.id) { context.assets.open("miniature/${exercise.id}.webp").use(BitmapFactory::decodeStream).asImageBitmap() }
    Image(image, null, modifier, contentScale = scale)
}

/** Un solo palco per tutta l'app: caricare la stanza costa, cambiare esercizio no. */
val LocalStage = staticCompositionLocalOf<Lazy<Stage>> { error("Palco non disponibile") }

/** Il palco 3D. Finche' la scena non e' pronta mostra la miniatura. */
@Composable
fun StageView(exercise: Exercise, modifier: Modifier = Modifier, playing: Boolean = true, speed: Float = 1f) {
    val stage = LocalStage.current.value
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainer)) {
        AndroidView(
            factory = { stage.also { (it.parent as? ViewGroup)?.removeView(it) } },
            update = { it.show(exercise); it.playing = playing; it.speed = speed },
            modifier = Modifier.fillMaxSize().semantics { contentDescription = "Dimostrazione 3D: ${exercise.name}. Trascina per ruotare." },
        )
        if (!stage.ready) Thumbnail(exercise, Modifier.fillMaxSize(), ContentScale.Crop)
    }
}

@Composable
private fun StageControls(paused: Boolean, slow: Boolean, onPause: () -> Unit, onSlow: () -> Unit) {
    val stage = LocalStage.current.value
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(paused, onPause, { Text(if (paused) "Riprendi" else "Pausa") })
        FilterChip(slow, onSlow, { Text("Rallenta") })
        FilterChip(false, stage::resetView, { Text("Vista iniziale") })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExerciseDetail(exercise: Exercise, padding: PaddingValues, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(padding)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Indietro") }
            Text(exercise.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        }
        var paused by remember(exercise.id) { mutableStateOf(false) }
        var slow by remember(exercise.id) { mutableStateOf(false) }
        StageView(exercise, Modifier.fillMaxWidth().height(400.dp), !paused, if (slow) 0.4f else 1f)
        StageControls(paused, slow, { paused = !paused }, { slow = !slow })
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                exercise.primary.forEach { MuscleKey(it.label, Arancio) }
                exercise.secondary.forEach { MuscleKey(it.label, Color(0xFFF0A857)) }
            }
            Section("Come si fa") {
                exercise.steps.forEachIndexed { i, s -> Text("${i + 1}. $s", style = MaterialTheme.typography.bodyLarge) }
            }
            Section("Respiro") { Text(exercise.breathing, style = MaterialTheme.typography.bodyLarge) }
            Section("Da evitare") { exercise.mistakes.forEach { Text("• $it", style = MaterialTheme.typography.bodyLarge) } }
            if (exercise.gear.isNotEmpty()) Section("Ti serve") {
                Text(exercise.gear.joinToString { it.label }, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Composable
private fun MuscleKey(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        content()
    }
}
