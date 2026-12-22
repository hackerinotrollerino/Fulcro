package io.github.hackerinotrollerino.fulcro.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import io.github.hackerinotrollerino.fulcro.AppModel
import io.github.hackerinotrollerino.fulcro.BuildConfig
import io.github.hackerinotrollerino.fulcro.core.Drive
import io.github.hackerinotrollerino.fulcro.core.Gear
import io.github.hackerinotrollerino.fulcro.core.Symptom
import io.github.hackerinotrollerino.fulcro.dati.Health
import io.github.hackerinotrollerino.fulcro.updates.UpdateState
import io.github.hackerinotrollerino.fulcro.updates.Updater
import kotlinx.coroutines.launch

private val heartRange = 60..220

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(model: AppModel, padding: PaddingValues, onTest: () -> Unit) {
    val d = model.data
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    val askHealth = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { scope.launch { model.syncHealth() } }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> uri?.let { model.export(it) { m -> message = m } } }
    var pending by remember { mutableStateOf<Uri?>(null) }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { pending = it }
    var reporting by remember { mutableStateOf(false) }
    var told by remember { mutableStateOf<Symptom?>(null) }
    var heart by remember { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize(), rememberLazyListState(), PaddingValues(Margine, padding.calculateTopPadding() + 16.dp, Margine, padding.calculateBottomPadding() + 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item { ScreenTitle("Profilo") }
        item {
            Panel {
                Heading("Allenamento")
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Asked("Quanto vuoi spingere", null)
                    Scale(Drive.entries, d.limits.drive, { it.label }, { v -> model.update { it.copy(limits = it.limits.copy(drive = v)) } })
                    Note(d.limits.drive.note)
                }
                Divider()
                SettingRow("Battito massimo", "Se lo superi l'orologio vibra e la sessione si ferma.", onClick = { heart = true }) {
                    Text(d.limits.maxHeartRate?.toString() ?: "Nessuno", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                }
                Divider()
                Toggle("Voce guida", "Dice l'esercizio, il cambio lato e gli ultimi secondi. Abbassa la musica solo mentre parla.", d.voice, model::speak)
                Divider()
                SettingRow("Test iniziale", d.testDate?.let { "Fatto il ${it.format(shortDay)}. Rifallo ogni 4-6 settimane." } ?: "8 prove per capire da dove parti.", onClick = onTest)
            }
        }
        item {
            Panel {
                Heading("Cosa hai in casa")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (g in Gear.entries) {
                        val on = g in d.gear
                        FilterChip(on, { model.update { it.copy(gear = if (on) it.gear - g else it.gear + g) } }, { Text(g.label, style = MaterialTheme.typography.labelLarge) },
                            Modifier.height(44.dp), shape = CircleShape, leadingIcon = if (on) ({ Icon(Segni.Fatto, null, Modifier.size(18.dp)) }) else null,
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primaryContainer, selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer, selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer))
                    }
                }
            }
        }
        item {
            Panel {
                Heading("Salute e orologio")
                val linked = model.healthGranted.containsAll(Health.PERMISSIONS)
                SettingRow("Connessione Salute", when {
                    !model.healthAvailable -> "Non disponibile su questo telefono."
                    linked -> "Collegata. Legge sonno e battito a riposo, scrive le sessioni."
                    else -> "Legge sonno e battito a riposo per dosare la sessione, e scrive gli allenamenti fatti."
                }) { if (model.healthAvailable) { if (linked) Icon(Segni.Fatto, "Collegata", tint = MaterialTheme.colorScheme.primary) else SoftButton("Collega") { askHealth.launch(Health.PERMISSIONS) } } }
                Divider()
                SettingRow("Orologio", model.watchName?.let { "$it, collegato" } ?: "Nessun orologio con Fulcro raggiungibile.") {
                    if (model.watchName == null) SoftButton("Cerca", onClick = model::refresh) else Icon(Segni.Fatto, "Collegato", tint = MaterialTheme.colorScheme.primary)
                }
                Divider()
                SettingRow("Segnala un malessere", "La sessione si adatta.", onClick = { reporting = true })
            }
        }
        item {
            Panel {
                Heading("I tuoi dati")
                Note("Vivono solo su questo telefono. Salva ogni tanto una copia, in un posto privato.")
                SettingRow("Salva una copia", onClick = { export.launch("fulcro-${model.today}.json") })
                Divider()
                SettingRow("Ripristina da una copia", onClick = { import.launch(arrayOf("application/json")) })
            }
        }
        item { Updates() }
    }
    if (heart) HeartDialog(d.limits.maxHeartRate, { heart = false }) { v -> heart = false; model.update { it.copy(limits = it.limits.copy(maxHeartRate = v)) } }
    pending?.let { uri ->
        AlertDialog({ pending = null }, title = { Text("Sostituire i dati attuali?") }, text = { Text("I dati di adesso vengono rimpiazzati da quelli della copia.") },
            confirmButton = { TextButton({ pending = null; model.import(uri) { m -> message = m } }) { Text("Sostituisci") } },
            dismissButton = { TextButton({ pending = null }) { Text("Annulla") } })
    }
    message?.let { AlertDialog({ message = null }, text = { Text(it) }, confirmButton = { TextButton({ message = null }) { Text("Ok") } }) }
    if (reporting) SymptomSheet("Cosa hai sentito?", { reporting = false }) { s -> reporting = false; told = s; model.report(s) }
    told?.let { Told(it) { told = null } }
}

@Composable
private fun HeartDialog(current: Int?, onDismiss: () -> Unit, onSave: (Int?) -> Unit) {
    var text by remember { mutableStateOf(current?.toString().orEmpty()) }
    val value = text.toIntOrNull()
    val wrong = text.isNotEmpty() && (value == null || value !in heartRange)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(onDismiss, title = { Text("Battito massimo") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Note("Facoltativo. Se ne hai uno consigliato, scrivilo qui.")
                OutlinedTextField(text, { t -> text = t.filter(Char::isDigit).take(3) }, Modifier.fillMaxWidth().focusRequester(focus), suffix = { Text("battiti") }, isError = wrong && text.length > 1, singleLine = true,
                    supportingText = { Text(if (wrong && text.length > 1) "Scrivi un numero tra ${heartRange.first} e ${heartRange.last}" else "Vuoto: nessun limite") },
                    textStyle = MaterialTheme.typography.headlineSmall,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done), keyboardActions = KeyboardActions { if (!wrong) onSave(value) })
            }
        },
        confirmButton = { TextButton({ onSave(value) }, enabled = !wrong) { Text("Salva") } },
        dismissButton = { TextButton(onDismiss) { Text("Annulla") } })
}

@Composable
private fun Updates() = Panel {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by Updater.state.collectAsState()
    var allowed by remember { mutableStateOf(context.packageManager.canRequestPackageInstalls()) }
    val settings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { allowed = context.packageManager.canRequestPackageInstalls() }
    Heading("Aggiornamenti")
    SettingRow("Versione ${BuildConfig.VERSION_NAME}", when (val s = state) {
        UpdateState.Unknown -> "Si aggiorna da sola."
        UpdateState.Checking -> "Controllo in corso."
        UpdateState.Latest -> "È la più recente. Si aggiorna da sola."
        is UpdateState.Downloading -> "Scarico la ${s.name}."
        is UpdateState.Ready -> "La ${s.name} è pronta: si installa da sola quando esci dall'app."
        is UpdateState.Installing -> "Installo la ${s.name}."
        is UpdateState.NeedsUser -> "Android chiede una conferma per installare."
        is UpdateState.Failed -> "Ultimo controllo non riuscito: ${s.why}."
    }) {
        when (val s = state) {
            is UpdateState.Ready -> SoftButton("Installa") { scope.launch { Updater.install(context.applicationContext) } }
            is UpdateState.NeedsUser -> SoftButton("Conferma") { context.startActivity(s.confirm) }
            is UpdateState.Downloading, is UpdateState.Installing, UpdateState.Checking -> Unit
            else -> SoftButton("Controlla") { scope.launch { Updater.prepare(context.applicationContext) } }
        }
    }
    if (!allowed) {
        Divider()
        SettingRow("Serve un permesso", "Una volta sola: lascia che Fulcro installi i suoi aggiornamenti.") {
            SoftButton("Permetti") { settings.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))) }
        }
    }
}
