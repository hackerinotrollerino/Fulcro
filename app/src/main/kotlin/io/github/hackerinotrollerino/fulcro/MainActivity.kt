package io.github.hackerinotrollerino.fulcro

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.core.content.ContextCompat
import io.github.hackerinotrollerino.fulcro.avvisi.Nudges
import io.github.hackerinotrollerino.fulcro.core.Catalog
import io.github.hackerinotrollerino.fulcro.core.Exercise
import io.github.hackerinotrollerino.fulcro.core.SavedSession
import io.github.hackerinotrollerino.fulcro.core.Skin
import io.github.hackerinotrollerino.fulcro.scena.Stage
import io.github.hackerinotrollerino.fulcro.ui.Choice
import io.github.hackerinotrollerino.fulcro.ui.ExerciseDetail
import io.github.hackerinotrollerino.fulcro.ui.ExerciseList
import io.github.hackerinotrollerino.fulcro.ui.FulcroTheme
import io.github.hackerinotrollerino.fulcro.ui.HealthScreen
import io.github.hackerinotrollerino.fulcro.ui.LocalStage
import io.github.hackerinotrollerino.fulcro.ui.ProfileScreen
import io.github.hackerinotrollerino.fulcro.ui.ScrollScreen
import io.github.hackerinotrollerino.fulcro.ui.Segni
import io.github.hackerinotrollerino.fulcro.ui.SelfTestScreen
import io.github.hackerinotrollerino.fulcro.ui.SessionScreen
import io.github.hackerinotrollerino.fulcro.ui.SkinScreen
import io.github.hackerinotrollerino.fulcro.ui.SkinSetupScreen
import io.github.hackerinotrollerino.fulcro.ui.TodayScreen
import io.github.hackerinotrollerino.fulcro.ui.TrendsScreen
import io.github.hackerinotrollerino.fulcro.ui.UprightOnly
import io.github.hackerinotrollerino.fulcro.ui.WaterScreen
import io.github.hackerinotrollerino.fulcro.ui.WaterSettingsScreen
import io.github.hackerinotrollerino.fulcro.ui.arrive
import io.github.hackerinotrollerino.fulcro.ui.n
import io.github.hackerinotrollerino.fulcro.updates.Updater
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private enum class Tab(val label: String, val icon: ImageVector, val full: ImageVector) {
    OGGI("Oggi", Segni.Oggi, Segni.OggiPieno), CURA("Cura", Segni.Cura, Segni.CuraPiena), ESERCIZI("Esercizi", Segni.Manubrio, Segni.ManubrioPieno),
    ANDAMENTI("Andamenti", Segni.Andamenti, Segni.AndamentiPieno), PROFILO("Profilo", Segni.Persona, Segni.PersonaPiena),
}

/** La pagina della salute, aperta come una scheda. */
private const val SALUTE = "salute"
private const val AVVISI_ACQUA = "avvisi-acqua"
private const val PROFILO_PELLE = "profilo-pelle"

/** Le parti della scheda Cura. */
private enum class Care(val label: String) { ACQUA("Acqua"), PELLE("Pelle"), INSTAGRAM("Instagram") }

class MainActivity : ComponentActivity() {
    private val stage = lazy(LazyThreadSafetyMode.NONE) { Stage(this) }
    private val model: AppModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // I dati nascono qui e non dentro la prima schermata: Compose non può leggere uno stato creato mentre la disegna.
        checkNotNull(model.data)
        if (savedInstanceState == null) startFrom(intent)
        setContent { CompositionLocalProvider(LocalStage provides stage) { FulcroTheme { Surface(color = MaterialTheme.colorScheme.surfaceContainer) { Root(model) } } } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        startFrom(intent)
    }

    /** Il tasto "Inizia" di una notifica porta con sé i minuti. Vale solo dalla porta interna: un'altra app non può avviare una sessione. */
    private fun startFrom(intent: Intent) {
        // Riaprendo l'app dalle recenti torna lo stesso intento: la sessione non deve ripartire.
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        if (intent.getBooleanExtra(ACQUA, false)) model.openWater = true
        if (intent.getBooleanExtra(PELLE, false)) model.openSkin = true
        if (intent.component?.className != Nudges.ENTRANCE) return
        if (intent.getBooleanExtra(BEVUTO, false)) { model.drink(model.data.water.glass); model.openWater = true }
        intent.getIntExtra(Nudges.MINUTES, 0).takeIf { it in 5..90 }?.let(model.workout::start)
    }

    /** Con l'app aperta a mezzanotte, o cambiando fuso, comincia un altro giorno: senza questo Oggi resterebbe a ieri. */
    private val dayChange = object : BroadcastReceiver() { override fun onReceive(context: Context, intent: Intent) = model.refresh() }

    override fun onStart() {
        super.onStart()
        Updater.visible = true
        ContextCompat.registerReceiver(this, dayChange, IntentFilter(Intent.ACTION_DATE_CHANGED).apply { addAction(Intent.ACTION_TIMEZONE_CHANGED); addAction(Intent.ACTION_TIME_CHANGED) }, ContextCompat.RECEIVER_NOT_EXPORTED)
        model.refresh()
    }

    override fun onStop() {
        super.onStop()
        Updater.visible = false
        unregisterReceiver(dayChange)
        // Fuori dall'app è il momento buono per aggiornarsi: non si interrompe niente.
        if (!isChangingConfigurations) CoroutineScope(Dispatchers.Default).launch { Updater.installIfIdle(applicationContext) }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (stage.isInitialized()) stage.value.release()
    }

    companion object {
        /** Apre la scheda dell'acqua. */
        const val ACQUA = "acqua"
        /** Apre la cura della pelle. */
        const val PELLE = "pelle"
        /** Per Android due tocchi che cambiano solo negli extra sono lo stesso tocco, e l'ultimo scritto vince: l'azione li tiene distinti. */
        const val APRI_ACQUA = "fulcro.APRI_ACQUA"
        const val APRI_PELLE = "fulcro.APRI_PELLE"
        /** Dalla scorciatoia sull'icona: segna un bicchiere. */
        private const val BEVUTO = "bevuto"
    }
}

@Composable
private fun Root(model: AppModel) {
    if (model.runner != null) return SessionScreen(model)
    model.pending?.let { Unfinished(it, model.workout::resume, model.workout::closePending) }
    var tab by rememberSaveable { mutableStateOf(Tab.OGGI) }
    var care by rememberSaveable { mutableStateOf(Care.ACQUA) }
    val show = { part: Care -> care = part; tab = Tab.CURA }
    /** Schede aperte una dall'altra: indietro torna alla precedente. */
    var open by rememberSaveable { mutableStateOf(listOf<String>()) }
    var testing by rememberSaveable { mutableStateOf(false) }
    // Ogni schermata ritrova la posizione in cui era, anche dopo aver aperto una scheda.
    val places = rememberSaveableStateHolder()
    if (testing) return SelfTestScreen({ testing = false }) { result ->
        testing = false
        tab = Tab.OGGI
        places.removeState(Tab.OGGI)
        // Rifacendolo, una prova saltata tiene il risultato di prima.
        if (result.isNotEmpty()) model.update { it.copy(test = it.test + result, testDate = model.today) }
    }
    LaunchedEffect(model.openWater) { if (model.openWater) { open = emptyList(); show(Care.ACQUA); model.openWater = false } }
    LaunchedEffect(model.openSkin) { if (model.openSkin) { open = emptyList(); show(Care.PELLE); model.openSkin = false } }
    if (open.lastOrNull() == PROFILO_PELLE) { BackHandler { open = open.dropLast(1) }; return SkinSetupScreen(model, Skin.day(LocalDateTime.now()), { open = emptyList(); show(Care.PELLE) }) { open = open.dropLast(1) } }
    if (open.lastOrNull() == AVVISI_ACQUA) { BackHandler { open = open.dropLast(1) }; return WaterSettingsScreen(model) { open = open.dropLast(1) } }
    if (open.lastOrNull() == SALUTE) { BackHandler { open = open.dropLast(1) }; return HealthScreen(model.data, model.today) { open = open.dropLast(1) } }
    BackHandler(open.isNotEmpty() || tab != Tab.OGGI) { if (open.isNotEmpty()) open = open.dropLast(1) else tab = Tab.OGGI }
    open.lastOrNull()?.let(Catalog::find)?.let { e -> return places.SaveableStateProvider("scheda${open.size}${e.id}") { ExerciseDetail(e, model, { open = open + it.id }) { open = open.dropLast(1) } } }
    UprightOnly()
    Scaffold(bottomBar = {
        // Cinque etichette in fila: oltre un certo ingrandimento andrebbero a capo.
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.15f))) {
            ShortNavigationBar { for (t in Tab.entries) ShortNavigationBarItem(tab == t, { tab = t }, { Icon(if (tab == t) t.full else t.icon, null) }, { Text(t.label, maxLines = 1) }) }
        }
    }) { padding ->
        val start: (Exercise) -> Unit = { open = listOf(it.id) }
        Box {
            places.SaveableStateProvider(tab) {
                Box(Modifier.arrive(tab)) {
                    when (tab) {
                        Tab.OGGI -> TodayScreen(model, padding, start, { open = listOf(SALUTE) }, { show(Care.ACQUA) }, { if (Skin.ready(model.data)) show(Care.PELLE) else open = listOf(PROFILO_PELLE) }, { show(Care.INSTAGRAM) }) { testing = true }
                        Tab.CURA -> places.SaveableStateProvider(care) {
                            val areas = @Composable { Choice(Care.entries, care, { it.label }, { care = it }) }
                            when (care) {
                                Care.PELLE -> SkinScreen(model, padding, areas) { open = listOf(PROFILO_PELLE) }
                                Care.ACQUA -> WaterScreen(model, padding, areas) { open = listOf(AVVISI_ACQUA) }
                                Care.INSTAGRAM -> ScrollScreen(model, padding, areas)
                            }
                        }
                        Tab.ESERCIZI -> ExerciseList(padding, start)
                        Tab.ANDAMENTI -> TrendsScreen(model, padding, start)
                        Tab.PROFILO -> ProfileScreen(model, padding) { testing = true }
                    }
                }
            }
        }
    }
}

/** Una sessione lasciata a metà: Android ha chiuso l'app, oppure è passato troppo tempo. */
@Composable
private fun Unfinished(s: SavedSession, onResume: () -> Unit, onClose: () -> Unit) {
    val time = Instant.ofEpochMilli(s.startedAt).atZone(ZoneId.systemDefault())
    AlertDialog({}, title = { Text("Riprendi la sessione?") },
        text = { Text("L'hai iniziata alle %d:%02d e ti sei fermato dopo %s.".format(time.hour, time.minute, n(s.records.size, "serie", "serie"))) },
        confirmButton = { TextButton(onResume) { Text("Riprendi") } }, dismissButton = { TextButton(onClose) { Text("Chiudi e salva") } })
}
