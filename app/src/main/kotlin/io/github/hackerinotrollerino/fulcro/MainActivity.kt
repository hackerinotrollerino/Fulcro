package io.github.hackerinotrollerino.fulcro

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import io.github.hackerinotrollerino.fulcro.core.Catalog
import io.github.hackerinotrollerino.fulcro.core.Exercise
import io.github.hackerinotrollerino.fulcro.scena.Stage
import io.github.hackerinotrollerino.fulcro.ui.DarkStatusIcons
import io.github.hackerinotrollerino.fulcro.ui.ExerciseDetail
import io.github.hackerinotrollerino.fulcro.ui.ExerciseList
import io.github.hackerinotrollerino.fulcro.ui.FulcroTheme
import io.github.hackerinotrollerino.fulcro.ui.LocalStage
import io.github.hackerinotrollerino.fulcro.ui.ProfileScreen
import io.github.hackerinotrollerino.fulcro.ui.Segni
import io.github.hackerinotrollerino.fulcro.ui.SelfTestScreen
import io.github.hackerinotrollerino.fulcro.ui.SessionScreen
import io.github.hackerinotrollerino.fulcro.ui.TodayScreen
import io.github.hackerinotrollerino.fulcro.ui.TrendsScreen
import io.github.hackerinotrollerino.fulcro.ui.UprightOnly
import io.github.hackerinotrollerino.fulcro.ui.arrive
import io.github.hackerinotrollerino.fulcro.updates.Updater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private enum class Tab(val label: String, val icon: ImageVector) {
    OGGI("Oggi", Segni.Leva), ESERCIZI("Esercizi", Segni.Manubrio), ANDAMENTI("Andamenti", Segni.Colonne), PROFILO("Profilo", Segni.Persona),
}

class MainActivity : ComponentActivity() {
    private val stage = lazy(LazyThreadSafetyMode.NONE) { Stage(this) }
    private val model: AppModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { CompositionLocalProvider(LocalStage provides stage) { FulcroTheme { Surface(color = MaterialTheme.colorScheme.background) { Root(model) } } } }
    }

    override fun onStart() {
        super.onStart()
        Updater.visible = true
        model.refresh()
    }

    override fun onStop() {
        super.onStop()
        Updater.visible = false
        // Fuori dall'app è il momento buono per aggiornarsi: non si interrompe niente.
        if (!isChangingConfigurations) CoroutineScope(Dispatchers.Default).launch { Updater.installIfIdle(applicationContext) }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (stage.isInitialized()) stage.value.release()
    }
}

@Composable
private fun Root(model: AppModel) {
    if (model.runner != null) return SessionScreen(model)
    var tab by rememberSaveable { mutableStateOf(Tab.OGGI) }
    /** Schede aperte una dall'altra: indietro torna alla precedente. */
    var open by rememberSaveable { mutableStateOf(listOf<String>()) }
    var testing by rememberSaveable { mutableStateOf(false) }
    // Ogni schermata ritrova la posizione in cui era, anche dopo aver aperto una scheda.
    val places = rememberSaveableStateHolder()
    if (testing) return SelfTestScreen({ testing = false }) { result ->
        testing = false
        tab = Tab.OGGI
        places.removeState(Tab.OGGI)
        if (result.isNotEmpty()) model.update { it.copy(test = result, testDate = model.today) }
    }
    BackHandler(open.isNotEmpty() || tab != Tab.OGGI) { if (open.isNotEmpty()) open = open.dropLast(1) else tab = Tab.OGGI }
    open.lastOrNull()?.let(Catalog::find)?.let { e -> return places.SaveableStateProvider("scheda${open.size}${e.id}") { ExerciseDetail(e, model, { open = open + it.id }) { open = open.dropLast(1) } } }
    DarkStatusIcons(false)
    UprightOnly()
    Scaffold(bottomBar = {
        // Quattro etichette in fila: oltre un certo ingrandimento andrebbero a capo.
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.15f))) {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                for (t in Tab.entries) NavigationBarItem(tab == t, { tab = t }, { Icon(t.icon, null) }, label = { Text(t.label, style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                    colors = NavigationBarItemDefaults.colors(selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer, indicatorColor = MaterialTheme.colorScheme.primaryContainer, selectedTextColor = MaterialTheme.colorScheme.onSurface))
            }
        }
    }) { padding ->
        val start: (Exercise) -> Unit = { open = listOf(it.id) }
        Box {
            places.SaveableStateProvider(tab) {
                Box(Modifier.arrive(tab)) {
                    when (tab) {
                        Tab.OGGI -> TodayScreen(model, padding, start) { testing = true }
                        Tab.ESERCIZI -> ExerciseList(padding, start)
                        Tab.ANDAMENTI -> TrendsScreen(model.data, model.today, padding, start)
                        Tab.PROFILO -> ProfileScreen(model, padding) { testing = true }
                    }
                }
            }
            // Il contenuto che scorre non deve mescolarsi con l'ora e le icone di sistema.
            Spacer(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(MaterialTheme.colorScheme.background))
        }
    }
}
