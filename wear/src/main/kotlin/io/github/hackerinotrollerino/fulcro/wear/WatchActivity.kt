package io.github.hackerinotrollerino.fulcro.wear

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.CompactButton
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ProgressIndicatorDefaults
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import androidx.wear.compose.material3.dynamicColorScheme
import io.github.hackerinotrollerino.fulcro.core.Command
import io.github.hackerinotrollerino.fulcro.core.Phase
import io.github.hackerinotrollerino.fulcro.updates.UpdateState
import io.github.hackerinotrollerino.fulcro.updates.Updater
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
        setContent {
            // I colori del quadrante scelto, come nelle app dei Pixel Watch.
            MaterialTheme(dynamicColorScheme(this) ?: ColorScheme()) {
                val s by HeartService.state.collectAsStateWithLifecycle()
                AppScaffold(timeText = { if (s.view?.totalMs == null && s.view?.score == null) TimeText() }) { Watch(denied) { request() } }
            }
        }
        if (savedInstanceState == null) open(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        open(intent)
    }

    /** Aperta dal telefono: la lettura parte subito, se i permessi ci sono gia'. */
    private fun open(intent: Intent) {
        if (intent.action == Intent.ACTION_VIEW) request()
        if (BuildConfig.DEBUG) HeartService.simulate(intent.getIntExtra("bpm", 0), intent.getStringExtra("vista"))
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
    val stop = s.alarm || s.symptom || view?.phase == Phase.FERMO
    if (!stop) view?.score?.let { return Reward(view.title, it, view.detail) }
    val alone = view != null && now - s.viewAt > 15_000
    val left = view?.remainingMs?.let { (it - (now - s.viewAt)).coerceAtLeast(0) }
    val detail = when {
        s.symptom -> "Dolore al petto o svenimento: chiama il 112"
        s.problem != null -> s.problem.orEmpty()
        s.alarm && view?.phase != Phase.FERMO -> "Respira lento, senza trattenere il fiato"
        alone -> "Telefono scollegato"
        view == null -> "Avvia la sessione dal telefono"
        else -> view.detail
    }
    // Con l'allarme acceso l'unico tasto possibile e' quello per ripartire, deciso dal telefono.
    val action = if (s.symptom) "Chiudi" else view?.action?.takeIf { !alone && (!stop || view.phase == Phase.FERMO) }
    val colors = MaterialTheme.colorScheme
    val color = if (view?.phase == Phase.RECUPERO) colors.secondary else colors.primary
    val ink = if (stop) colors.onErrorContainer else colors.onBackground
    Box(Modifier.fillMaxSize().background(if (stop) colors.errorContainer else colors.background)) {
        val total = view?.totalMs
        // Il tempo che resta segue il bordo e si legge con la coda dell'occhio; in basso lascia posto al tasto.
        if (left != null && total != null && !stop && !alone) CircularProgressIndicator({ left.toFloat() / total }, Modifier.fillMaxSize().padding(3.dp), startAngle = 145f, endAngle = 35f,
            colors = ProgressIndicatorDefaults.colors(indicatorColor = color, trackColor = color.copy(alpha = 0.25f)), strokeWidth = 8.dp)
        Column(Modifier.fillMaxSize().padding(start = 22.dp, end = 22.dp, top = 26.dp, bottom = if (action != null) 60.dp else 22.dp), Arrangement.SpaceEvenly, Alignment.CenterHorizontally) {
            Text(if (stop) "Fermati e siediti" else view?.title ?: "Fulcro", Modifier.padding(horizontal = 20.dp).basicMarquee(), color = ink, maxLines = 1, style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.Favorite, null, Modifier.size(20.dp), tint = if (stop) ink else colors.error)
                Text(bpm?.toString() ?: "--", color = ink, fontSize = 44.sp, lineHeight = 44.sp, fontWeight = FontWeight.Bold)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(detail, Modifier.weight(1f, fill = false), color = ink, textAlign = TextAlign.Center, maxLines = 2, style = MaterialTheme.typography.bodyMedium)
                if (left != null && !stop && !alone) Text("%d:%02d".format((left + 999) / 60_000, (left + 999) / 1000 % 60), color = color, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            if (view != null && view.phase != Phase.FINE && !s.symptom) CompactButton({ HeartService.send(Command.SINTOMO) }, colors = ButtonDefaults.childButtonColors(contentColor = ink)) { Text("Non sto bene") }
        }
        if (action != null) EdgeButton({ if (s.symptom) HeartService.closeSymptom() else HeartService.send(Command.AVANTI) }, Modifier.align(Alignment.BottomCenter), buttonSize = EdgeButtonSize.Small,
            colors = if (stop) ButtonDefaults.buttonColors(colors.error, colors.onError) else if (view?.phase == Phase.SERIE) ButtonDefaults.filledTonalButtonColors() else ButtonDefaults.buttonColors()) {
            Text(action, style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** Fine sessione: la salute sale davanti agli occhi, poi l'orologio torna al quadrante. */
@Composable
private fun Reward(title: String, score: Int, detail: String) {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(score) { shown.animateTo(score.toFloat(), tween(1400)) }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).semantics(mergeDescendants = true) { }, Alignment.Center) {
        CircularProgressIndicator({ shown.value / 100f }, Modifier.fillMaxSize().padding(3.dp), startAngle = 270f, endAngle = 270f, strokeWidth = 12.dp)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text("${shown.value.roundToInt()}", fontSize = 64.sp, lineHeight = 66.sp, fontWeight = FontWeight.Bold)
            Text(detail, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun Idle(denied: Boolean, onStart: () -> Unit) {
    val update by Updater.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(context.packageManager.canRequestPackageInstalls()) }
    val settings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { allowed = context.packageManager.canRequestPackageInstalls() }
    Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.spacedBy(10.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Text("Fulcro", style = MaterialTheme.typography.titleLarge)
        Text(if (denied) "Senza il permesso del battito non posso avvisarti." else "Avvia la sessione dal telefono: qui parte da sola.", textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
        Button(onStart) { Text("Leggi il battito") }
        if (allowed) Text(if (update is UpdateState.Ready) "Aggiornamento pronto" else "Versione ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelSmall)
        // Serve una volta sola: senza, Android non lascia che l'app si aggiorni.
        else CompactButton({ settings.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))) }, colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onBackground)) { Text("Permetti aggiornamenti") }
    }
}
