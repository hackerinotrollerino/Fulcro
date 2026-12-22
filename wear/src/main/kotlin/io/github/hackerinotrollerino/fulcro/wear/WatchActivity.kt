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
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Gli stessi due inchiostri del telefono: petrolio per il recupero, arancio per il lavoro.
private val colors = ColorScheme(primary = Color(0xFF8FD0D8), onPrimary = Color(0xFF06262D), tertiary = Color(0xFFFF9A62), onTertiary = Color(0xFF10272D), error = Color(0xFFB3261E), onError = Color.White)

@OptIn(ExperimentalTextApi::class)
private fun face(weight: Int, width: Float) = Font(R.font.archivo, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.width(width)))
private val Archivo = FontFamily(face(400, 100f), face(600, 100f), face(700, 110f))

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
    val resting = view?.phase == Phase.RECUPERO
    val color = if (resting) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
    Box(Modifier.fillMaxSize().background(if (stop) MaterialTheme.colorScheme.error else Color.Black)) {
        val total = view?.totalMs
        if (left != null && total != null && !stop && !alone) Ring(left.toFloat() / total, color)
        Column(Modifier.fillMaxSize().padding(start = 22.dp, end = 22.dp, top = 24.dp, bottom = 10.dp), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
            Text(if (stop) "Fermati e siediti" else view?.title ?: "Fulcro", Modifier.padding(horizontal = 18.dp).basicMarquee(), maxLines = 1, fontFamily = Archivo, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.Favorite, null, Modifier.size(20.dp), tint = if (stop) Color.White else MaterialTheme.colorScheme.tertiary)
                Text(bpm?.toString() ?: "--", fontFamily = Archivo, fontSize = 46.sp, lineHeight = 46.sp, fontWeight = FontWeight.Bold)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(detail, Modifier.weight(1f, fill = false), textAlign = TextAlign.Center, maxLines = 2, fontFamily = Archivo, fontSize = 14.sp, lineHeight = 17.sp)
                if (left != null && !stop && !alone) Text("%d:%02d".format((left + 999) / 60_000, (left + 999) / 1000 % 60), color = color, fontFamily = Archivo, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            if (action != null) Button({ if (s.symptom) HeartService.closeSymptom() else HeartService.send(Command.AVANTI) }, Modifier.fillMaxWidth().height(44.dp),
                colors = if (stop) ButtonDefaults.buttonColors(Color.White, Color(0xFF8E1B12)) else if (view?.phase == Phase.PRONTO) ButtonDefaults.buttonColors(MaterialTheme.colorScheme.tertiary, MaterialTheme.colorScheme.onTertiary) else ButtonDefaults.buttonColors()) {
                Text(action, Modifier.fillMaxWidth(), textAlign = TextAlign.Center, fontFamily = Archivo, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            if (view != null && view.phase != Phase.FINE && !s.symptom) CompactButton({ HeartService.send(Command.SINTOMO) }, colors = ButtonDefaults.childButtonColors(contentColor = Color.White)) { Text("Non sto bene", fontFamily = Archivo, fontSize = 13.sp) }
            else Spacer(Modifier.height(20.dp))
        }
    }
}

/** Il tempo che resta, lungo il bordo: si legge con la coda dell'occhio. */
@Composable
private fun Ring(left: Float, color: Color) {
    val shown by animateFloatAsState(left.coerceIn(0f, 1f), tween(250, easing = LinearEasing), label = "tempo")
    Canvas(Modifier.fillMaxSize().padding(4.dp)) {
        val line = Stroke(7.dp.toPx(), cap = StrokeCap.Round)
        val inset = line.width / 2
        val area = Size(size.width - line.width, size.height - line.width)
        drawArc(color.copy(alpha = 0.22f), -90f, 360f, false, Offset(inset, inset), area, style = line)
        drawArc(color, -90f, 360f * shown, false, Offset(inset, inset), area, style = line)
    }
}

@Composable
private fun Idle(denied: Boolean, onStart: () -> Unit) {
    val update by Updater.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(context.packageManager.canRequestPackageInstalls()) }
    val settings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { allowed = context.packageManager.canRequestPackageInstalls() }
    Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.spacedBy(10.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Text("Fulcro", fontFamily = Archivo, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text(if (denied) "Senza il permesso del battito non posso avvisarti." else "Avvia la sessione dal telefono: qui parte da sola.", textAlign = TextAlign.Center, fontFamily = Archivo, fontSize = 14.sp, lineHeight = 18.sp)
        Button(onStart) { Text("Leggi il battito", fontFamily = Archivo, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
        if (allowed) Text(if (update is UpdateState.Ready) "Aggiornamento pronto" else "Versione ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelSmall)
        // Serve una volta sola: senza, Android non lascia che l'app si aggiorni.
        else CompactButton({ settings.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))) }, colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)) { Text("Permetti aggiornamenti") }
    }
}
