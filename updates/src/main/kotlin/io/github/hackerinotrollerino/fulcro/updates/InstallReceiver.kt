package io.github.hackerinotrollerino.fulcro.updates

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.util.Log
import androidx.core.content.IntentCompat

/** Riceve l'esito dell'installazione. Se va a buon fine Android chiude l'app: qui arrivano solo gli altri casi. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_SUCCESS -> Updater.report(UpdateState.Latest)
            PackageInstaller.STATUS_PENDING_USER_ACTION ->
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)?.let { Updater.report(UpdateState.NeedsUser(it)) }
            else -> {
                Log.w("Aggiornamenti", "Installazione non riuscita: ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
                Updater.report(UpdateState.Failed(if (status == PackageInstaller.STATUS_FAILURE_STORAGE) Updater.FULL else "installazione non riuscita (errore $status)"))
            }
        }
    }
}
