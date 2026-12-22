package io.github.hackerinotrollerino.fulcro

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import io.github.hackerinotrollerino.fulcro.core.Catalog
import io.github.hackerinotrollerino.fulcro.scena.Stage
import io.github.hackerinotrollerino.fulcro.ui.ExerciseDetail
import io.github.hackerinotrollerino.fulcro.ui.ExerciseList
import io.github.hackerinotrollerino.fulcro.ui.FulcroTheme
import io.github.hackerinotrollerino.fulcro.ui.LocalStage

class MainActivity : ComponentActivity() {
    private val stage = lazy(LazyThreadSafetyMode.NONE) { Stage(this) }

    override fun onDestroy() {
        super.onDestroy()
        if (stage.isInitialized()) stage.value.release()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            CompositionLocalProvider(LocalStage provides stage) { FulcroTheme {
                var open by rememberSaveable { mutableStateOf<String?>(null) }
                BackHandler(open != null) { open = null }
                Scaffold { padding ->
                    val exercise = open?.let(Catalog::find)
                    if (exercise == null) ExerciseList(padding) { open = it.id } else ExerciseDetail(exercise, padding) { open = null }
                }
            } }
        }
    }
}
