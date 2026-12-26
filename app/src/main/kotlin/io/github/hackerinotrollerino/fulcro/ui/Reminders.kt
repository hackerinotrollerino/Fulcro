@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package io.github.hackerinotrollerino.fulcro.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import io.github.hackerinotrollerino.fulcro.AppModel
import io.github.hackerinotrollerino.fulcro.core.ReminderSettings
import io.github.hackerinotrollerino.fulcro.core.Reminders
import io.github.hackerinotrollerino.fulcro.dati.Health
import java.time.LocalTime
import kotlinx.coroutines.launch

/** Chiede di poter mandare notifiche. Se Android non lo chiede più, apre la pagina giusta delle impostazioni. */
@Composable
fun askToNotify(model: AppModel): () -> Unit {
    val context = LocalContext.current
    val settings = { context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }
    val ask = rememberAsk(ActivityResultContracts.RequestPermission()) { given ->
        model.refresh()
        if (!given && !(context as Activity).shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) settings()
    }
    return { if (Build.VERSION.SDK_INT >= 33) ask(Manifest.permission.POST_NOTIFICATIONS) else settings() }
}

/** Chiede i permessi di Connessione Salute. Dopo due rifiuti Android non mostra più la sua finestra: allora la apre, nella pagina da cui si possono ancora dare. */
@Composable
fun askForHealth(model: AppModel): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var before by remember { mutableStateOf(emptySet<String>()) }
    var asked by remember { mutableLongStateOf(0L) }
    var refusable by remember { mutableStateOf(false) }
    // Vero dopo un solo rifiuto: Android mostrerà la finestra ancora una volta. Prima di Android 14 questi permessi non sono suoi e risponde sempre di no.
    fun again() = Health.PERMISSIONS.any { (context as Activity).shouldShowRequestPermissionRationale(it) }
    val ask = rememberAsk(PermissionController.createRequestPermissionResultContract()) { given ->
        // Un no detto a voce, con la finestra davanti, si rispetta. Una risposta immediata vuol dire che la finestra non è comparsa.
        val silent = !refusable && !again() && SystemClock.elapsedRealtime() - asked < 1500
        if (before.containsAll(given) && silent) {
            Toast.makeText(context, "Tocca Autorizzazioni app, poi Fulcro", Toast.LENGTH_LONG).show()
            runCatching { context.startActivity(Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)) }.onFailure { Log.w("Fulcro", "Connessione Salute non si apre", it) }
        }
        scope.launch { model.syncHealth() }
    }
    return { before = model.healthGranted; refusable = again(); asked = SystemClock.elapsedRealtime(); ask(Health.PERMISSIONS) }
}

/** I promemoria nel Profilo. */
@Composable
fun ReminderGroup(model: AppModel) {
    val r = model.data.reminders
    val time = remember(model.data) { Reminders.time(model.data) }
    var picking by remember { mutableStateOf(false) }
    val ask = askToNotify(model)
    fun set(change: (ReminderSettings) -> ReminderSettings) = model.update { it.copy(reminders = change(it.reminders)) }
    Group("Promemoria") {
        toggle("Ricordamelo", "Un avviso al giorno, solo se non ti sei ancora allenato.", Segni.Campana, Tint.ONE, r.on) { on -> set { it.copy(on = on) }; if (on && !model.nudged) ask() }
        if (r.on) {
            if (!model.nudged) row("Serve un permesso", "Le notifiche di Fulcro sono spente.", Segni.Campana, Tint.ALERT) { SmallButton("Permetti", onClick = ask) }
            row("A che ora", if (r.minute == null) "La imparo da quando ti alleni." else "Scelta da te.", Segni.Cronometro, Tint.TWO, { picking = true }) {
                Text("%d:%02d".format(time.hour, time.minute), style = MaterialTheme.typography.titleMediumEmphasized, color = MaterialTheme.colorScheme.primary)
            }
            toggle("Secondo avviso", "Più tardi, se la giornata sta per saltare: bastano ${Reminders.SHORT_MINUTES} minuti.", Segni.Fiamma, Tint.THREE, r.again) { on -> set { it.copy(again = on) } }
            toggle("Riepilogo del lunedì", "Com'è andata la settimana.", Segni.Andamenti, Tint.TWO, r.recap) { on -> set { it.copy(recap = on) } }
        }
    }
    if (picking) PickTime("A che ora ti avviso?", time, r.minute != null, { picking = false }, { set { it.copy(minute = null) } }) { t -> set { it.copy(minute = t.hour * 60 + t.minute) } }
}

@Composable
fun PickTime(title: String, now: LocalTime, chosen: Boolean, onDismiss: () -> Unit, onAuto: () -> Unit, onPick: (LocalTime) -> Unit) {
    val state = rememberTimePickerState(now.hour, now.minute, true)
    TimePickerDialog(onDismiss, title = { Text(title, Modifier.padding(bottom = 20.dp), style = MaterialTheme.typography.labelLarge) },
        confirmButton = { TextButton({ onDismiss(); onPick(LocalTime.of(state.hour, state.minute)) }) { Text("Salva") } },
        dismissButton = {
            Row {
                if (chosen) TextButton({ onDismiss(); onAuto() }) { Text("Automatica") }
                TextButton(onDismiss) { Text("Annulla") }
            }
        }) { TimePicker(state) }
}
