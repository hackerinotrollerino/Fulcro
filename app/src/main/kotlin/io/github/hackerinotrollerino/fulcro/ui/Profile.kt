package io.github.hackerinotrollerino.fulcro.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import io.github.hackerinotrollerino.fulcro.AppModel
import io.github.hackerinotrollerino.fulcro.BuildConfig
import io.github.hackerinotrollerino.fulcro.core.Gear
import io.github.hackerinotrollerino.fulcro.core.MedicalLimits
import io.github.hackerinotrollerino.fulcro.core.Symptom
import io.github.hackerinotrollerino.fulcro.dati.Health
import io.github.hackerinotrollerino.fulcro.updates.UpdateState
import io.github.hackerinotrollerino.fulcro.updates.Updater
import kotlinx.coroutines.launch

@Composable
fun ProfileScreen(model: AppModel, padding: PaddingValues, list: LazyListState, onTest: () -> Unit) {
    val d = model.data
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    val askHealth = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { scope.launch { model.syncHealth() } }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> uri?.let { model.export(it) { m -> message = m } } }
    var pending by remember { mutableStateOf<Uri?>(null) }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { pending = it }
    var reporting by remember { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(20.dp, padding.calculateTopPadding() + 20.dp, 20.dp, padding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item { Text("Profilo", style = MaterialTheme.typography.headlineLarge) }
        item { Doctor(d.limits) { l -> model.update { it.copy(limits = l) } } }
        item {
            Panel {
                Heading("Salute")
                Note(when {
                    !model.healthAvailable -> "Connessione Salute non è disponibile su questo telefono."
                    model.healthGranted.containsAll(Health.PERMISSIONS) -> "Collegata. Fulcro legge sonno, battito a riposo e variabilità, e scrive le sessioni. I dati restano sul telefono."
                    else -> "Fulcro legge sonno, battito a riposo e variabilità per dosare la sessione, e scrive gli allenamenti fatti. I dati restano sul telefono."
                })
                if (model.healthAvailable && !model.healthGranted.containsAll(Health.PERMISSIONS))
                    OutlinedButton({ askHealth.launch(Health.PERMISSIONS) }) { Text("Collega Connessione Salute") }
                OutlinedButton({ reporting = true }) { Text("Segnala un sintomo") }
            }
        }
        item {
            Panel {
                Heading("Orologio")
                Note(model.watchName?.let { "$it collegato. Il battito arriva durante la sessione." } ?: "Nessun orologio con Fulcro raggiungibile.")
                OutlinedButton(model::refresh) { Text("Cerca di nuovo") }
            }
        }
        item {
            Panel {
                Heading("Cosa hai in casa")
                Choices(Gear.entries.map { it to it.label }, { it in d.gear }) { g -> model.update { it.copy(gear = if (g in it.gear) it.gear - g else it.gear + g) } }
            }
        }
        item {
            Panel {
                Heading("Test dei punti deboli")
                Note(d.testDate?.let { "Fatto il ${it.format(shortDay)}. Rifallo ogni 4-6 settimane per vedere cosa è cambiato." } ?: "Non ancora fatto.")
                OutlinedButton(onTest) { Text(if (d.testDate == null) "Inizia il test" else "Rifai il test") }
            }
        }
        item { Updates() }
        item {
            Panel {
                Heading("Copia dei dati")
                Note("I dati vivono solo su questo telefono. Salva ogni tanto una copia: contiene informazioni sulla tua salute, scegli un posto privato.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ export.launch("fulcro-${model.today}.json") }) { Text("Salva copia") }
                    OutlinedButton({ import.launch(arrayOf("application/json")) }) { Text("Ripristina") }
                }
            }
        }
        item { Note("Fulcro non è un dispositivo medico. Il battito dal polso può sbagliare: se ti senti male fermati, anche se il numero sembra normale.") }
    }
    pending?.let { uri ->
        AlertDialog({ pending = null }, title = { Text("Sostituire i dati attuali?") }, text = { Text("I dati di adesso vengono rimpiazzati da quelli della copia.") },
            confirmButton = { TextButton({ pending = null; model.import(uri) { m -> message = m } }) { Text("Sostituisci") } },
            dismissButton = { TextButton({ pending = null }) { Text("Annulla") } })
    }
    message?.let { AlertDialog({ message = null }, text = { Text(it) }, confirmButton = { TextButton({ message = null }) { Text("Ok") } }) }
    if (reporting) AlertDialog({ reporting = false }, title = { Text("Cosa hai sentito?") },
        text = {
            androidx.compose.foundation.layout.Column {
                Note("Le sessioni si sospendono finché non ne parli con il medico. Per dolore al petto o svenimento chiama il 112.")
                Symptom.entries.forEach { s -> TextButton({ reporting = false; model.report(s) }, Modifier.fillMaxWidth()) { Text(s.label, Modifier.fillMaxWidth()) } }
            }
        }, confirmButton = { TextButton({ reporting = false }) { Text("Annulla") } })
}

@Composable
private fun Doctor(l: MedicalLimits, onChange: (MedicalLimits) -> Unit) = Panel {
    Heading("Indicazioni del medico")
    Note("Scrivi solo quello che ti ha detto lui. Fulcro non calcola limiti da solo: le formule in base all'età non valgono per tutti.")
    Toggle("Il medico ha dato il via libera", "Senza, solo esercizi leggeri.", l.cleared) { onChange(l.copy(cleared = it)) }
    var text by remember { mutableStateOf(l.maxHeartRate?.toString().orEmpty()) }
    val typed = text.toIntOrNull()
    val wrong = text.isNotEmpty() && (typed == null || typed !in 60..220)
    OutlinedTextField(text, { t ->
        text = t.filter(Char::isDigit).take(3)
        val v = text.toIntOrNull()
        if (text.isEmpty()) onChange(l.copy(maxHeartRate = null, vigorousAllowed = false)) else if (v != null && v in 60..220) onChange(l.copy(maxHeartRate = v))
    }, Modifier.fillMaxWidth(), label = { Text("Battito massimo in allenamento") }, isError = wrong, singleLine = true,
        supportingText = { Text(if (wrong) "Un numero tra 60 e 220" else if (text.isEmpty()) "Senza questo numero l'allarme sul battito è spento" else "Oltre questo valore la sessione si ferma") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
    Text("Sforzo massimo consentito", style = MaterialTheme.typography.bodyLarge)
    Choices(listOf(11 to "Leggero", 13 to "Un po' duro", 15 to "Duro"), { (l.maxRpe ?: 13) == it }) { onChange(l.copy(maxRpe = it)) }
    Toggle("Esercizi di forza", "Squat, piegamenti al tavolo e simili.", l.strengthAllowed, l.cleared) { onChange(l.copy(strengthAllowed = it)) }
    Toggle("Posizioni mantenute", "Come il plank: alzano la pressione più del movimento.", l.staticAllowed, l.cleared) { onChange(l.copy(staticAllowed = it)) }
    Toggle("Lavoro intenso", "Serve anche il battito massimo.", l.vigorousAllowed, l.cleared && l.maxHeartRate != null) { onChange(l.copy(vigorousAllowed = it)) }
    val now = java.time.LocalDate.now()
    Text("Da rivedere entro", style = MaterialTheme.typography.bodyLarge)
    Choices(listOf(3L to "3 mesi", 6L to "6 mesi", 12L to "1 anno"), { l.reviewBy == now.plusMonths(it) }) { onChange(l.copy(reviewBy = now.plusMonths(it))) }
    Note(l.reviewBy?.let { "Scadenza: ${it.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy", java.util.Locale.ITALIAN))}. Poi torna solo lavoro leggero." } ?: "Nessuna scadenza: chiedi al medico ogni quanto rivederle.")
}

@Composable
private fun Updates() = Panel {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by Updater.state.collectAsState()
    var allowed by remember { mutableStateOf(context.packageManager.canRequestPackageInstalls()) }
    val settings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { allowed = context.packageManager.canRequestPackageInstalls() }
    Heading("Aggiornamenti")
    Note("Versione ${BuildConfig.VERSION_NAME}. " + when (val s = state) {
        UpdateState.Unknown -> "Controllo automatico attivo."
        UpdateState.Checking -> "Controllo in corso."
        UpdateState.Latest -> "È la più recente."
        is UpdateState.Downloading -> "Scarico la ${s.name}."
        is UpdateState.Ready -> "La ${s.name} è pronta: si installa da sola quando esci dall'app."
        is UpdateState.Installing -> "Installo la ${s.name}."
        is UpdateState.NeedsUser -> "Android chiede una conferma per installare."
        is UpdateState.Failed -> "Ultimo controllo non riuscito: ${s.why}."
    })
    if (!allowed) {
        Note("Per aggiornarsi da sola, Fulcro ha bisogno una volta sola del permesso di installare app.")
        OutlinedButton({ settings.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))) }) { Text("Dai il permesso") }
    }
    when (val s = state) {
        is UpdateState.Ready -> OutlinedButton({ scope.launch { Updater.install(context.applicationContext) } }) { Text("Installa adesso") }
        is UpdateState.NeedsUser -> OutlinedButton({ context.startActivity(s.confirm) }) { Text("Conferma") }
        else -> OutlinedButton({ scope.launch { Updater.prepare(context.applicationContext) } }) { Text("Controlla ora") }
    }
}
