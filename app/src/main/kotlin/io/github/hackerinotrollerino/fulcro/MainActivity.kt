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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import io.github.hackerinotrollerino.fulcro.core.Catalog
import io.github.hackerinotrollerino.fulcro.scena.Stage
import io.github.hackerinotrollerino.fulcro.ui.ExerciseDetail
import io.github.hackerinotrollerino.fulcro.ui.ExerciseList
import io.github.hackerinotrollerino.fulcro.ui.FulcroTheme
import io.github.hackerinotrollerino.fulcro.ui.LocalStage
import io.github.hackerinotrollerino.fulcro.ui.ProfileScreen
import io.github.hackerinotrollerino.fulcro.ui.SelfTestScreen
import io.github.hackerinotrollerino.fulcro.ui.SessionScreen
import io.github.hackerinotrollerino.fulcro.ui.TodayScreen
import io.github.hackerinotrollerino.fulcro.ui.TrendsScreen
import io.github.hackerinotrollerino.fulcro.updates.Updater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private enum class Tab(val label: String, val icon: ImageVector) {
    OGGI("Oggi", Icons.Filled.Home), ESERCIZI("Esercizi", Icons.AutoMirrored.Filled.List),
    ANDAMENTI("Andamenti", Icons.Filled.DateRange), PROFILO("Profilo", Icons.Filled.Person),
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
    if (model.runner != null) {
        BackHandler { }
        SessionScreen(model)
        return
    }
    var tab by rememberSaveable { mutableStateOf(Tab.OGGI) }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var testing by rememberSaveable { mutableStateOf(false) }
    val profile = rememberLazyListState()
    BackHandler(testing || open != null || tab != Tab.OGGI) { if (testing) testing = false else if (open != null) open = null else tab = Tab.OGGI }
    Scaffold(bottomBar = {
        if (!testing) NavigationBar {
            for (t in Tab.entries) NavigationBarItem(tab == t, { tab = t; open = null }, { Icon(t.icon, null) }, label = { Text(t.label) })
        }
    }) { padding ->
        val exercise = open?.let(Catalog::find)
        Box { when {
            testing -> SelfTestScreen(padding, { testing = false }) { result ->
                testing = false
                model.update { it.copy(test = result, testDate = model.today) }
            }
            exercise != null -> ExerciseDetail(exercise, padding) { open = null }
            tab == Tab.OGGI -> TodayScreen(model, padding, { open = it.id }, { tab = Tab.PROFILO }, { testing = true }, { tab = Tab.PROFILO })
            tab == Tab.ESERCIZI -> ExerciseList(padding) { open = it.id }
            tab == Tab.ANDAMENTI -> TrendsScreen(model.data, model.today, padding) { open = it.id }
            else -> ProfileScreen(model, padding, profile) { testing = true }
        }
        // Il contenuto che scorre non deve mescolarsi con l'ora e le icone di sistema.
        Spacer(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(MaterialTheme.colorScheme.background)) }
    }
}
