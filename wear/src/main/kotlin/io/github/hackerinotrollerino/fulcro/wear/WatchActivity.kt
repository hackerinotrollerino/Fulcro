package io.github.hackerinotrollerino.fulcro.wear

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.wear.ambient.AmbientLifecycleObserver
import androidx.wear.compose.foundation.rememberActiveFocusRequester
import androidx.wear.compose.foundation.rotary.RotaryScrollableDefaults
import androidx.wear.compose.foundation.rotary.rotaryScrollable
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.CompactButton
import androidx.wear.compose.material3.EdgeButton
import androidx.wear.compose.material3.EdgeButtonSize
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ProgressIndicatorDefaults
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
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
    /** I permessi che Android non chiede più, dopo due rifiuti: per quelli resta solo la strada delle impostazioni. */
    private var closed by mutableStateOf(emptySet<String>())
    /** Aperta per leggere il battito: le domande dell'acqua aspettano un'occasione più tranquilla. */
    private var calm by mutableStateOf(true)
    /** Il battito va letto appena si può: dopo la risposta a un permesso, o tornando dalle impostazioni. */
    private var wanted = false
    /** Android accetta una domanda alla volta: una seconda tornerebbe subito come rifiutata, e coprirebbe la prima. */
    private var asking = false
    /** Schermo in modalità ambiente: poca luce, niente colori e niente che si muove. */
    private var ambient by mutableStateOf(false)
    private val dimmer = AmbientLifecycleObserver(this, object : AmbientLifecycleObserver.AmbientLifecycleCallback {
        override fun onEnterAmbient(ambientDetails: AmbientLifecycleObserver.AmbientDetails) { ambient = true }
        override fun onExitAmbient() { ambient = false }
        // Una volta al minuto: anche a schermo abbassato un battito vecchio deve sparire.
        override fun onUpdateAmbient() { minute++ }
    })
    private var minute by mutableIntStateOf(0)
    private val needed = buildList {
        add(if (Build.VERSION.SDK_INT >= 36) "android.permission.health.READ_HEART_RATE" else Manifest.permission.BODY_SENSORS)
        add(Manifest.permission.ACTIVITY_RECOGNITION)
        add(Manifest.permission.POST_NOTIFICATIONS)
    }
    /** La notifica è facoltativa, gli altri due no. */
    private val vital = needed.take(2)
    private val ask = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { answered(it); begin() }
    private val askWater = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        answered(it)
        WaterWatch.launch { }
        // Intanto dal telefono è partita una sessione.
        if (wanted) request()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        closed = getPreferences(MODE_PRIVATE).getStringSet(CHIUSI, null).orEmpty()
        check()
        setContent {
            WatchTheme {
                val s by HeartService.state.collectAsStateWithLifecycle()
                // Acceso solo mentre ci si allena. Leggendo il battito da soli lo schermo si abbassa e il numero resta visibile; a riposo si spegne come sempre.
                val training = s.running && s.view != null && s.view?.phase != Phase.FINE
                val window = LocalView.current
                DisposableEffect(training) { window.keepScreenOn = training; onDispose { window.keepScreenOn = false } }
                DisposableEffect(s.running) { if (s.running) lifecycle.addObserver(dimmer); onDispose { lifecycle.removeObserver(dimmer); ambient = false } }
                if (ambient && s.running) Dim(s, minute)
                else AppScaffold(timeText = { if (s.view?.totalMs == null && s.view?.score == null) TimeText() }) {
                    Watch(denied, vital.any { it in closed }, { if (vital.any { it in closed }) { wanted = true; settings(false) } else request() }) { WaterMore(calm, closed, ::water, ::settings) }
                }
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
        if (intent.action == Intent.ACTION_VIEW) {
            check()
            // Dove non si può più chiedere lo dice la schermata: aprire da soli le impostazioni sarebbe insistere.
            if (vital.any { it in closed }) { wanted = true; calm = false } else request()
        }
        if (BuildConfig.DEBUG) {
            HeartService.simulate(intent.getIntExtra("bpm", 0), intent.getStringExtra("vista"))
            WaterWatch.simulate(intent.getStringExtra("acqua"), intent.getBooleanExtra("suona", false))
        }
    }

    private fun missing(permission: String) = checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED

    private fun request() {
        wanted = true
        calm = false
        if (needed.none(::missing)) return begin()
        if (asking) return
        asking = true
        ask.launch(needed.toTypedArray())
    }

    /** I permessi dell'acqua: gli avvisi, e i passi che spostano l'obiettivo. */
    private fun water() {
        if (asking) return
        asking = true
        askWater.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS, Manifest.permission.ACTIVITY_RECOGNITION))
    }

    /** Rifiutato, e Android non propone più di spiegare perché serve: la prossima domanda non comparirebbe. */
    private fun answered(answers: Map<String, Boolean>) {
        asking = false
        closed = closed - answers.keys + answers.keys.filter { missing(it) && !shouldShowRequestPermissionRationale(it) }
        check()
    }

    private fun check() {
        denied = vital.any(::missing)
        closed = closed.filter(::missing).toSet()
        getPreferences(MODE_PRIVATE).edit { putStringSet(CHIUSI, closed) }
    }

    private fun settings(notifications: Boolean) {
        val page = if (notifications) Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
        runCatching { startActivity(page) }.onFailure { Log.w("Permessi", "Impostazioni non disponibili", it) }
    }

    override fun onResume() {
        super.onResume()
        check()
        // Di ritorno dalle impostazioni, con il permesso appena dato.
        if (wanted && !denied && !asking) begin()
    }

    private fun begin() {
        check()
        if (!denied) { wanted = false; HeartService.start(this) }
        // Gli stessi permessi servono all'acqua.
        lifecycleScope.launch { WaterWatch.refresh() }
    }

    override fun onStart() {
        super.onStart()
        Updater.visible = true
        lifecycleScope.launch { if (Updater.state.value !is UpdateState.Ready) Updater.prepare(applicationContext) }
        lifecycleScope.launch { WaterWatch.refresh() }
    }

    override fun onStop() {
        super.onStop()
        Updater.visible = false
        CoroutineScope(Dispatchers.Default).launch { Updater.installIfIdle(applicationContext) }
    }

    private companion object { const val CHIUSI = "chiusi" }
}

private const val DOLORE = "se senti dolore al petto o svieni"
private const val PERSO = "Battito perso, fermati un momento"

/** La modalità ambiente: solo il battito e cosa sta succedendo. [minute] cambia ogni minuto, e fa riguardare l'ora. */
@Composable
internal fun Dim(s: WatchState, minute: Int) {
    var now by remember(s, minute) { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    // Il numero sparisce appena scade, senza aspettare che si alzi il polso.
    LaunchedEffect(s.bpmAt, minute) { delay((s.bpmAt + WatchState.FRESH - SystemClock.elapsedRealtime()).coerceAtLeast(0) + 50); now = SystemClock.elapsedRealtime() }
    val bpm = s.fresh(now)
    Column(Modifier.fillMaxSize().background(Color.Black).padding(24.dp), Arrangement.spacedBy(6.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Text(if (s.stop) "Fermati e siediti" else s.view?.title ?: "Fulcro", color = Color.LightGray, maxLines = 1, style = MaterialTheme.typography.titleMedium)
        if (s.symptom) Text("Chiama il 112", color = Color.White, maxLines = 1, style = MaterialTheme.typography.titleLarge)
        else Text(bpm?.toString() ?: "--", color = Color.White, fontSize = 44.sp, lineHeight = 44.sp, fontWeight = FontWeight.Light)
        Text(if (s.symptom) DOLORE else if (s.lost) PERSO else s.problem?.takeIf { bpm == null } ?: s.view?.detail ?: "battiti", color = Color.LightGray, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Watch(denied: Boolean, blocked: Boolean, onStart: () -> Unit, more: @Composable () -> Unit) {
    val s by HeartService.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    if (!s.running) return Idle(denied, blocked, onStart, more)
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(Unit) { while (true) { now = SystemClock.elapsedRealtime(); delay(250) } }
    Training(s, now, { HeartService.send(Command.SINTOMO) }) {
        val stop = s.stop
        if (s.symptom) HeartService.closeSymptom() else if (s.view == null) HeartService.stop(context) else if (stop && s.alone(now)) HeartService.calm() else HeartService.send(Command.AVANTI)
    }
}

/** La sessione al polso, vista a [now]. Non legge niente da sé: così si prova con schermi e caratteri di ogni misura. */
@Composable
internal fun Training(s: WatchState, now: Long, onUnwell: () -> Unit, onAction: () -> Unit) {
    if (s.symptom) return Emergency(onAction)
    val bpm = s.fresh(now)
    val view = s.view
    val stop = s.stop
    if (!stop) view?.score?.let { return Reward(view.title, it, view.detail) }
    val alone = s.alone(now)
    val left = view?.remainingMs?.let { (it - (now - s.viewAt)).coerceAtLeast(0) }
    val detail = when {
        stop && s.lost -> PERSO
        stop && view?.phase != Phase.FERMO -> "Respira lento, senza trattenere il fiato"
        alone -> "Telefono scollegato"
        view == null -> "Avvia la sessione dal telefono"
        else -> view.detail
    }
    // Con l'allarme acceso l'unico tasto possibile e' quello per ripartire, deciso dal telefono; se il telefono è lontano si può almeno far tacere l'orologio.
    // Senza sessione si può solo smettere di leggere.
    val action = if (view == null) "Ferma" else if (stop && alone) "Ho capito" else view.action?.takeIf { !alone && (!stop || view.phase == Phase.FERMO) }
    val colors = MaterialTheme.colorScheme
    val color = if (view?.phase == Phase.RECUPERO) colors.secondary else colors.primary
    val ink = if (stop) colors.onErrorContainer else colors.onBackground
    // Quando lo spazio è poco si stringe il battito, non «Non sto bene».
    val tight = tight()
    val big = if (tight) 24.sp else 44.sp
    Box(Modifier.fillMaxSize().background(if (stop) colors.errorContainer else colors.background)) {
        val total = view?.totalMs
        // Il tempo che resta segue il bordo e si legge con la coda dell'occhio; in basso lascia posto al tasto.
        if (left != null && total != null && !stop && !alone) CircularProgressIndicator({ left.toFloat() / total }, Modifier.fillMaxSize().padding(3.dp), startAngle = 145f, endAngle = 35f,
            colors = ProgressIndicatorDefaults.colors(indicatorColor = color, trackColor = color.copy(alpha = 0.25f)), strokeWidth = 8.dp)
        Capped(if (s.problem != null) 1f else 1.1f) { Column(Modifier.fillMaxSize().padding(start = 22.dp, end = 22.dp, top = if (tight) 20.dp else 26.dp, bottom = if (action == null) 22.dp else if (tight) 50.dp else 60.dp), Arrangement.SpaceEvenly, Alignment.CenterHorizontally) {
            if (stop) Capped(1f) { Text("Fermati e siediti", color = ink, maxLines = 1, style = MaterialTheme.typography.titleMedium) }
            else Text(view?.title ?: "Fulcro", Modifier.padding(horizontal = if (tight && left == null) 12.dp else 20.dp).basicMarquee(), color = ink, maxLines = 1, style = MaterialTheme.typography.titleMedium)
            // Se si è perso lo dice già la frase sotto.
            if (!stop || !s.lost) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Filled.Favorite, null, Modifier.size(20.dp), tint = if (stop) ink else colors.error)
                // Il motivo sta dove manca il numero, e la serie da fare resta scritta sotto.
                if (s.problem != null) Text(s.problem, Modifier.weight(1f, fill = false), color = ink, maxLines = 2, style = if (tight) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium)
                else Text(bpm?.toString() ?: "--", color = ink, fontSize = big, lineHeight = big, fontWeight = FontWeight.Bold)
            }
            // È il solo che cede spazio: così «Non sto bene», che viene dopo, c'è sempre.
            Row(Modifier.weight(1f, fill = false), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(detail, Modifier.weight(1f, fill = false), color = ink, textAlign = TextAlign.Center, maxLines = if (stop) 3 else 2, style = MaterialTheme.typography.bodyMedium)
                if (left != null && !stop && !alone) Text("%d:%02d".format((left + 999) / 60_000, (left + 999) / 1000 % 60), color = color, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            if (view != null && view.phase != Phase.FINE) Button(onUnwell, Modifier.height(if (tight) 32.dp else 36.dp), colors = ButtonDefaults.childButtonColors(contentColor = ink), contentPadding = PaddingValues(horizontal = 16.dp)) { Text("Non sto bene", maxLines = 1, style = MaterialTheme.typography.labelMedium) }
        } }
        if (action != null) EdgeButton(onAction, Modifier.align(Alignment.BottomCenter), buttonSize = if (tight) EdgeButtonSize.ExtraSmall else EdgeButtonSize.Small,
            colors = if (stop) ButtonDefaults.buttonColors(colors.error, colors.onError) else if (view?.phase == Phase.SERIE) ButtonDefaults.filledTonalButtonColors() else ButtonDefaults.buttonColors()) {
            EdgeText(action, tight)
        }
    }
}

/** Il tasto in basso si restringe lungo il bordo: una parola più grande di così verrebbe tagliata. */
@Composable
private fun EdgeText(text: String, tight: Boolean) = Capped(if (tight) 1f else 1.1f) { Text(text, maxLines = 1, softWrap = false, style = if (tight) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleMedium) }

/** Un orologio piccolo, oppure il testo ingrandito: lo spazio non basta per tutto. */
@Composable
internal fun tight() = LocalConfiguration.current.screenHeightDp < 215 || LocalDensity.current.fontScale > 1.1f

/** Dopo «Non sto bene»: una cosa sola da leggere. Niente battito, che qui non aiuta, e il numero da chiamare è la scritta più grande. */
@Composable
private fun Emergency(onClose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val ink = colors.onErrorContainer
    Box(Modifier.fillMaxSize().background(colors.errorContainer)) {
        Column(Modifier.fillMaxSize().padding(start = 22.dp, end = 22.dp, top = 24.dp, bottom = 50.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Assertive }, Arrangement.SpaceEvenly, Alignment.CenterHorizontally) {
            Capped(1f) {
                Text("Fermati e siediti", color = ink, maxLines = 1, style = MaterialTheme.typography.titleMedium)
                Text("Chiama il 112", color = ink, maxLines = 1, fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold)
            }
            Text(DOLORE, color = ink, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
        }
        EdgeButton(onClose, Modifier.align(Alignment.BottomCenter), buttonSize = EdgeButtonSize.ExtraSmall, colors = ButtonDefaults.buttonColors(colors.error, colors.onError)) {
            EdgeText("Chiudi", tight())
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

/** [blocked]: il permesso del battito manca, e Android non lo chiede più. [more]: il resto dell'acqua. */
@Composable
private fun Idle(denied: Boolean, blocked: Boolean, onStart: () -> Unit, more: @Composable () -> Unit) {
    val update by Updater.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(context.packageManager.canRequestPackageInstalls()) }
    val settings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { allowed = context.packageManager.canRequestPackageInstalls() }
    val scroll = rememberScrollState()
    // Scorre, anche con la corona: l'acqua si usa tutto il giorno e riempie il primo schermo, il resto è appena sotto.
    ScreenScaffold(scroll) { BoxWithConstraints(Modifier.fillMaxSize()) {
        val tall = maxHeight
        Column(Modifier.fillMaxSize().rotaryScrollable(RotaryScrollableDefaults.behavior(scroll), rememberActiveFocusRequester()).verticalScroll(scroll), horizontalAlignment = Alignment.CenterHorizontally) {
            WaterToday(tall)
            Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 48.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
                more()
                Text("Allenamento", Modifier.padding(top = 14.dp), style = MaterialTheme.typography.titleMedium)
                Text(if (denied) "Senza il permesso del battito non posso avvisarti." else "Avvia la sessione dal telefono: qui parte da sola.", textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
                Button(onStart, colors = ButtonDefaults.filledTonalButtonColors()) { Text(if (blocked) "Apri le impostazioni" else if (denied) "Permetti il battito" else "Leggi il battito") }
                if (allowed) Text(if (update is UpdateState.Ready) "Aggiornamento pronto" else "Versione ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelSmall)
                // Serve una volta sola: senza, Android non lascia che l'app si aggiorni.
                else CompactButton({ settings.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))) }, colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onBackground)) { Text("Permetti aggiornamenti") }
            }
        }
    } }
}
