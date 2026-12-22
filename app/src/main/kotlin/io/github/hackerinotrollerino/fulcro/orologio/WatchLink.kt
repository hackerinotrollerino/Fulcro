package io.github.hackerinotrollerino.fulcro.orologio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.wear.remote.interactions.RemoteActivityHelper
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.Wearable
import io.github.hackerinotrollerino.fulcro.BuildConfig
import io.github.hackerinotrollerino.fulcro.core.Command
import io.github.hackerinotrollerino.fulcro.core.WatchView
import io.github.hackerinotrollerino.fulcro.core.Wire
import kotlinx.coroutines.tasks.await

/** Filo diretto con l'orologio durante la sessione. Senza orologio l'app funziona lo stesso. */
class WatchLink(private val context: Context, private val onBeat: (Int) -> Unit, private val onCommand: (Command) -> Unit) {
    private val messages = Wearable.getMessageClient(context)
    private val listener = MessageClient.OnMessageReceivedListener { m ->
        when (m.path) {
            Wire.BATTITO -> Wire.decodeBpm(m.data)?.let(onBeat)
            Wire.COMANDO -> Wire.decodeCommand(m.data)?.let(onCommand)
        }
    }
    private var node: String? = null

    /** Nome dell'orologio raggiungibile con Fulcro installato, se c'è. */
    suspend fun find(): String? = runCatching {
        val nodes = Wearable.getCapabilityClient(context).getCapability(Wire.CAPACITA_OROLOGIO, CapabilityClient.FILTER_REACHABLE).await().nodes
        val best = nodes.firstOrNull { it.isNearby } ?: nodes.firstOrNull()
        node = best?.id
        best?.displayName
    }.onFailure { Log.i(TAG, "Orologio non raggiungibile: ${it.message}") }.getOrNull()

    /** Solo nella versione di prova: battiti finti da adb, per collaudare gli allarmi senza orologio. */
    private val fake = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            intent.getIntExtra("bpm", 0).takeIf { it > 0 }?.let(onBeat)
            intent.getStringExtra("comando")?.let { Wire.decodeCommand(it.encodeToByteArray()) }?.let(onCommand)
        }
    }

    fun listen() {
        messages.addListener(listener)
        if (BuildConfig.DEBUG) ContextCompat.registerReceiver(context, fake, IntentFilter("fulcro.PROVA"), ContextCompat.RECEIVER_EXPORTED)
    }

    fun stop() {
        messages.removeListener(listener)
        if (BuildConfig.DEBUG) runCatching { context.unregisterReceiver(fake) }
    }

    /** Apre Fulcro sull'orologio: da lì parte la lettura del battito. */
    suspend fun openOnWatch() {
        val target = node ?: return
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(Wire.LINK)).addCategory(Intent.CATEGORY_BROWSABLE)
            RemoteActivityHelper(context).startRemoteActivity(intent, target)
        }.onFailure { Log.w(TAG, "Apertura sull'orologio non riuscita", it) }
    }

    suspend fun send(view: WatchView) {
        val target = node ?: return
        runCatching { messages.sendMessage(target, Wire.STATO, Wire.encode(view)).await() }.onFailure { Log.i(TAG, "Messaggio perso: ${it.message}") }
    }

    private companion object { const val TAG = "Orologio" }
}
