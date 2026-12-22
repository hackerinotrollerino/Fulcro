package io.github.hackerinotrollerino.fulcro

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.CompactButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import io.github.hackerinotrollerino.fulcro.core.Command
import io.github.hackerinotrollerino.fulcro.core.Phase
import io.github.hackerinotrollerino.fulcro.updates.UpdateState
import io.github.hackerinotrollerino.fulcro.updates.Updater
import io.github.hackerinotrollerino.fulcro.wear.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val colors = ColorScheme(primary = Color(0xFF8FC7CE), onPrimary = Color(0xFF07333B), error = Color(0xFFD33A2F), onError = Color.White)

class WatchActivity : ComponentActivity() {
    private var denied by mutableStateOf(false)
    private val needed = buildList {
        add(if (Build.VERSION.SDK_INT >= 36) "android.permission.health.READ_HEART_RATE" else Manifest.permission.BODY_SENSORS)
        add(Manifest.permission.ACTIVITY_RECOGNITION)
        add(Manifest.permission.POST_NOTIFICATIONS)
    }.toTypedArray()
    private val ask = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { begin() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent { MaterialTheme(colors) { AppScaffold { Watch(denied) { request() } } } }
        if (savedInstanceState == null) open(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        open(intent)
    }

    /** Aperta dal telefono: la lettura parte subito, se i permessi ci sono gia'. */
    private fun open(intent: Intent) {
        if (intent.action == Intent.ACTION_VIEW) request()
    }

    private fun request() = if (needed.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }) begin() else ask.launch(needed)

    private fun begin() {
        // La notifica e' facoltativa, gli altri due no.
        denied = needed.take(2).any { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (!denied) HeartService.start(this)
    }

    override fun onStart() {
        super.onStart()
        Updater.visible = true
        lifecycleScope.launch { if (Updater.state.value !is UpdateState.Ready) Updater.prepare(applicationContext) }
    }

    override fun onStop() {
        super.onStop()
        Updater.visible = false
        CoroutineScope(Dispatchers.Default).launch { Updater.installIfIdle(applicationContext) }
    }
}

@Composable
private fun Watch(denied: Boolean, onStart: () -> Unit) {
    val s by HeartService.state.collectAsStateWithLifecycle()
    if (!s.running) return Idle(denied, onStart)
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(Unit) { while (true) { now = SystemClock.elapsedRealtime(); delay(250) } }
    val bpm = s.bpm?.takeIf { now - s.bpmAt < 15_000 }
    val view = s.view
    val stop = s.alarm || view?.phase == Phase.FERMO
    Box(Modifier.fillMaxSize().background(if (stop) MaterialTheme.colorScheme.error else Color.Black), Alignment.Center) {
        Column(Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 20.dp), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
            Text(if (stop) "Fermati e siediti" else view?.title ?: "Fulcro", textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 6.dp, start = 18.dp, end = 18.dp), style = MaterialTheme.typography.titleSmall)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.Favorite, null, Modifier.size(22.dp), tint = if (stop) Color.White else MaterialTheme.colorScheme.primary)
                Text(bpm?.toString() ?: "--", fontSize = 50.sp, fontWeight = FontWeight.SemiBold)
            }
            val left = view?.remainingMs?.let { (it - (now - s.viewAt)).coerceAtLeast(0) }
            Text(s.problem ?: listOfNotNull(view?.detail ?: "Avvia la sessione dal telefono", left?.let { "%d:%02d".format((it + 999) / 60_000, (it + 999) / 1000 % 60) }).joinToString("  "),
                textAlign = TextAlign.Center, maxLines = 2, style = MaterialTheme.typography.bodyMedium)
            val action = view?.action
            if (action != null) Button({ HeartService.send(Command.AVANTI) }, Modifier.fillMaxWidth().height(46.dp),
                colors = if (stop) ButtonDefaults.filledTonalButtonColors() else ButtonDefaults.buttonColors()) {
                Text(action, Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            }
            if (view != null && view.phase != Phase.FINE) CompactButton({ HeartService.send(Command.SINTOMO) }, colors = ButtonDefaults.childButtonColors()) { Text("Ho un sintomo") }
        }
    }
}

@Composable
private fun Idle(denied: Boolean, onStart: () -> Unit) {
    val update by Updater.state.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.spacedBy(10.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Text("Fulcro", style = MaterialTheme.typography.titleLarge)
        Text(if (denied) "Senza il permesso del battito non posso avvisarti." else "Avvia la sessione dal telefono: qui parte da sola.", textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
        Button(onStart) { Text("Leggi il battito") }
        Text(if (update is UpdateState.Ready) "Aggiornamento pronto" else "Versione ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelSmall)
    }
}
