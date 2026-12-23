@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package io.github.hackerinotrollerino.fulcro.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import io.github.hackerinotrollerino.fulcro.AppModel
import io.github.hackerinotrollerino.fulcro.BuildConfig
import io.github.hackerinotrollerino.fulcro.DataUseActivity
import io.github.hackerinotrollerino.fulcro.core.Catalog
import io.github.hackerinotrollerino.fulcro.core.Drive
import io.github.hackerinotrollerino.fulcro.core.Gear
import io.github.hackerinotrollerino.fulcro.core.Limits
import io.github.hackerinotrollerino.fulcro.core.Reading
import io.github.hackerinotrollerino.fulcro.core.Symptom
import io.github.hackerinotrollerino.fulcro.dati.Health
import io.github.hackerinotrollerino.fulcro.updates.UpdateState
import io.github.hackerinotrollerino.fulcro.updates.Updater
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.launch

private val heartRange = Limits.HEART

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(model: AppModel, padding: PaddingValues, onTest: () -> Unit) {
    val d = model.data
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    val askHealth = rememberAsk(PermissionController.createRequestPermissionResultContract()) { scope.launch { model.syncHealth() } }
    val export = rememberAsk(ActivityResultContracts.CreateDocument("application/json")) { uri -> uri?.let { model.export(it) { m -> message = m } } }
    /** La copia scelta, letta ma non ancora messa al posto dei dati. */
    var pending by remember { mutableStateOf<Reading?>(null) }
    var restored by remember { mutableStateOf<String?>(null) }
    val import = rememberAsk(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { model.open(it, { r -> pending = r }) { m -> message = m } } }
    val exportBroken = rememberAsk(ActivityResultContracts.CreateDocument("application/json")) { uri -> uri?.let { to -> model.broken.lastOrNull()?.let { model.exportBroken(it, to) { m -> message = m } } } }
    val folder = rememberAsk(ActivityResultContracts.OpenDocumentTree()) { uri -> uri?.let(model::copyTo) }
    var reporting by remember { mutableStateOf(false) }
    var told by remember { mutableStateOf<Symptom?>(null) }
    var heart by remember { mutableStateOf(false) }

    Page("Profilo", padding) {
        item {
            Group("Allenamento") {
                block {
                    Asked("Quanto vuoi spingere", null)
                    Choice(Drive.entries, d.limits.drive, { it.label }, { v -> model.update { it.copy(limits = it.limits.copy(drive = v)) } })
                    Note(d.limits.drive.note)
                }
                row("Battito massimo", "Se lo superi l'orologio vibra e la sessione si ferma.", Segni.Battito, Tint.ALERT, { heart = true }) {
                    Text(d.limits.maxHeartRate?.toString() ?: "Nessuno", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                toggle("Voce guida", "Dice l'esercizio, il cambio lato e gli ultimi secondi. Abbassa la musica solo mentre parla.", Segni.Parla, Tint.ONE, d.voice, model::speak)
                if (d.voice) toggle("Ritmo delle ripetizioni", "Un tocco a ogni ripetizione, e la voce conta ogni cinque.", Segni.Cronometro, Tint.TWO, d.pace) { on -> model.update { it.copy(pace = on) } }
                row("Test iniziale", d.testDate?.let { "Fatto il ${it.format(shortDay)}. Rifallo ogni 4-6 settimane." } ?: "8 prove per capire da dove parti.", Segni.Test, Tint.THREE, onTest)
            }
        }
        item { ReminderGroup(model) }
        item {
            Group("Cosa hai in casa") {
                block {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (g in Gear.entries) {
                            val on = g in d.gear
                            FilterChip(on, { model.update { it.copy(gear = if (on) it.gear - g else it.gear + g) } }, { Text(g.label) }, shape = CircleShape,
                                leadingIcon = if (on) ({ Icon(Segni.Fatto, null, Modifier.size(18.dp)) }) else null)
                        }
                    }
                }
            }
        }
        if (d.avoided.isNotEmpty()) item {
            Group("Esercizi che non vuoi") {
                for (e in d.avoided.mapNotNull(Catalog::find).sortedBy { it.name }) custom({ Thumbnail(e, Modifier.size(56.dp).clip(RoundedCornerShape(16.dp))) }, null, null,
                    { SmallButton("Rimetti") { model.update { it.copy(avoided = it.avoided - e.id) } } }) { Text(e.name, style = MaterialTheme.typography.titleMedium) }
            }
        }
        item {
            val linked = model.healthGranted.containsAll(Health.PERMISSIONS)
            Group("Salute e orologio") {
                row("Connessione Salute", when {
                    !model.healthAvailable -> "Non disponibile su questo telefono."
                    linked -> "Collegata. Legge sonno e battito a riposo, scrive le sessioni."
                    else -> "Legge sonno e battito a riposo per dosare la sessione, e scrive gli allenamenti fatti."
                }, Segni.Sonno, Tint.THREE) { if (model.healthAvailable) { if (linked) Icon(Segni.Fatto, "Collegata", tint = MaterialTheme.colorScheme.primary) else SmallButton("Collega") { askHealth(Health.PERMISSIONS) } } }
                row("Orologio", model.watchName?.let { "$it, collegato" } ?: "Nessun orologio con Fulcro raggiungibile.", Segni.Orologio, Tint.ONE) {
                    if (model.watchName == null) SmallButton("Cerca", onClick = model::refresh) else Icon(Segni.Fatto, "Collegato", tint = MaterialTheme.colorScheme.primary)
                }
                row("Segnala un malessere", "La sessione si adatta.", Segni.Malessere, Tint.ALERT, { reporting = true })
            }
        }
        item {
            Group("I tuoi dati") {
                if (model.broken.isNotEmpty()) row("Alcuni dati non si leggevano", "Il file di prima è qui, com'era. Salvalo prima di eliminarlo.", Segni.Attenzione, Tint.ALERT, { exportBroken("fulcro-illeggibile.json") }) {
                    Row { SmallButton("Salva") { exportBroken("fulcro-illeggibile.json") }; TextButton({ model.forgetBroken() }) { Text("Elimina") } }
                }
                val copies = model.copies
                row("Copia automatica", when {
                    copies.folder == null -> "Una alla settimana in una cartella che scegli tu. Dentro ci sono i tuoi dati: scegline una privata."
                    copies.failed -> "In \"${copies.folder}\". L'ultima non è riuscita: controlla che la cartella esista ancora."
                    copies.at > 0 -> "In \"${copies.folder}\", ogni settimana. L'ultima il ${Instant.ofEpochMilli(copies.at).atZone(ZoneId.systemDefault()).format(shortDay)}."
                    else -> "In \"${copies.folder}\", ogni settimana."
                }, Segni.Cartella, if (copies.failed) Tint.ALERT else Tint.TWO, { folder(null) }) {
                    if (copies.folder == null) Icon(Segni.Avanti, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) else TextButton({ model.copyTo(null) }) { Text("Smetti") }
                }
                row("Salva una copia", "I dati vivono solo su questo telefono: tienine una copia in un posto privato.", Segni.Copia, Tint.TWO, { export("fulcro-${model.today}.json") })
                row("Ripristina da una copia", "Prima di sostituire i dati vedi cosa c'è nel file.", Segni.Ripristina, Tint.TWO, { import(arrayOf("application/json", "application/octet-stream", "text/plain")) })
                model.undoable?.let { at -> row("Torna ai dati di prima", "Quelli sostituiti il ${Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).format(shortDay)}.", Segni.Annulla, Tint.TWO, { model.undoRestore { m -> message = m } }) }
                row("Come Fulcro usa i tuoi dati", null, Segni.Scudo, Tint.THREE, { context.startActivity(Intent(context, DataUseActivity::class.java)) })
            }
        }
        item { Updates() }
    }
    if (heart) HeartDialog(d.limits.maxHeartRate, { heart = false }) { v -> heart = false; model.update { it.copy(limits = it.limits.copy(maxHeartRate = v)) } }
    pending?.let { copy ->
        AlertDialog({ pending = null }, title = { Text("Sostituire i dati attuali?") }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Nel file: ${copy.data.contents(model.today).replaceFirstChar(Char::lowercase)}.")
                Text("Adesso: ${d.contents(model.today).replaceFirstChar(Char::lowercase)}.")
                if (copy.lost > 0) Text("${n(copy.lost, "elemento del file non si legge e resta", "elementi del file non si leggono e restano")} fuori.")
            }
        },
            confirmButton = { TextButton({ pending = null; model.restore(copy) { m -> restored = m } }) { Text("Sostituisci") } },
            dismissButton = { TextButton({ pending = null }) { Text("Annulla") } })
    }
    restored?.let { text ->
        AlertDialog({ restored = null }, text = { Text(text) }, confirmButton = { TextButton({ restored = null }) { Text("Ok") } },
            dismissButton = { if (model.undoable != null) TextButton({ restored = null; model.undoRestore { m -> message = m } }) { Text("Annulla il ripristino") } })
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
private fun Updates() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by Updater.state.collectAsState()
    var allowed by remember { mutableStateOf(context.packageManager.canRequestPackageInstalls()) }
    val settings = rememberAsk(ActivityResultContracts.StartActivityForResult()) { allowed = context.packageManager.canRequestPackageInstalls() }
    Group("Aggiornamenti") {
        row("Versione ${BuildConfig.VERSION_NAME}", when (val s = state) {
            UpdateState.Unknown -> "Si aggiorna da sola."
            UpdateState.Checking -> "Controllo in corso."
            UpdateState.Latest -> "È la più recente. Si aggiorna da sola."
            is UpdateState.Available -> "C'è la ${s.name}: si scarica da sola appena c'è il Wi-Fi."
            is UpdateState.Downloading -> "Scarico la ${s.name}."
            is UpdateState.Ready -> "La ${s.name} è pronta: si installa da sola quando esci dall'app."
            is UpdateState.Installing -> "Installo la ${s.name}."
            is UpdateState.NeedsUser -> "Android chiede una conferma per installare."
            is UpdateState.Failed -> "Ultimo controllo non riuscito: ${s.why}."
        }, Segni.Aggiorna, Tint.ONE) {
            when (val s = state) {
                is UpdateState.Available -> SmallButton("Scarica ora") { scope.launch { Updater.prepare(context.applicationContext, now = true) } }
                is UpdateState.Ready -> SmallButton("Installa") { scope.launch { Updater.install(context.applicationContext) } }
                is UpdateState.NeedsUser -> SmallButton("Conferma") { context.startActivity(s.confirm) }
                is UpdateState.Downloading, is UpdateState.Installing, UpdateState.Checking -> LoadingIndicator()
                else -> SmallButton("Controlla") { scope.launch { Updater.prepare(context.applicationContext) } }
            }
        }
        if (!allowed) row("Serve un permesso", "Una volta sola: lascia che Fulcro installi i suoi aggiornamenti.", Segni.Fatto, Tint.THREE) {
            SmallButton("Permetti") { settings(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))) }
        }
    }
}
