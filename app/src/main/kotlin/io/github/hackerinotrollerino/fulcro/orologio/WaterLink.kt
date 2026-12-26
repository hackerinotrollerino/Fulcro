package io.github.hackerinotrollerino.fulcro.orologio

import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.CapabilityInfo
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.PutDataRequest
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import io.github.hackerinotrollerino.fulcro.FulcroApp
import io.github.hackerinotrollerino.fulcro.avvisi.WaterNudges
import io.github.hackerinotrollerino.fulcro.core.Drink
import io.github.hackerinotrollerino.fulcro.core.Glass
import io.github.hackerinotrollerino.fulcro.core.Move
import io.github.hackerinotrollerino.fulcro.core.Ring
import io.github.hackerinotrollerino.fulcro.core.WaterPlan
import io.github.hackerinotrollerino.fulcro.core.Wire
import io.github.hackerinotrollerino.fulcro.core.receive
import io.github.hackerinotrollerino.fulcro.fulcro
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Chi avvisa quando è ora di bere: l'orologio, l'orologio ma adesso è lontano, oppure il telefono. */
enum class Guard { OROLOGIO, LONTANO, TELEFONO }

/**
 * L'acqua fra telefono e orologio. Viaggia con elementi che restano scritti finché l'altro non li legge:
 * un orologio spento o lontano si rimette in pari da solo, e niente va perso.
 */
class WaterLink(private val app: FulcroApp) {
    private val data by lazy { Wearable.getDataClient(app) }
    private var sent: WaterPlan? = null

    var guard by mutableStateOf(Guard.TELEFONO)
        private set

    /** Vero se sull'orologio l'acqua è accanto al quadrante; null se non si sa. */
    var beside by mutableStateOf<Boolean?>(null)
        private set

    /** Manda all'orologio la giornata, se è cambiata. */
    @Synchronized fun publish(plan: WaterPlan) {
        if (plan == sent) return
        sent = plan
        data.putDataItem(PutDataRequest.create(Wire.ACQUA).setData(Wire.encode(plan)).setUrgent()).addOnFailureListener {
            sent = null
            Log.i(TAG, "Giornata non mandata: ${it.message}")
        }
    }

    /** Guarda se l'orologio può avvisare da solo. Se non risponde in fretta ci pensa il telefono. */
    suspend fun look(): Guard {
        val found = runCatching {
            withTimeoutOrNull(4_000) {
                val client = Wearable.getCapabilityClient(app)
                when {
                    client.getCapability(Wire.CAPACITA_ACQUA, CapabilityClient.FILTER_REACHABLE).await().nodes.any { it.isNearby } -> Guard.OROLOGIO
                    client.getCapability(Wire.CAPACITA_ACQUA, CapabilityClient.FILTER_ALL).await().nodes.isNotEmpty() -> Guard.LONTANO
                    else -> null
                }
            }
        }.onFailure { Log.i(TAG, "Orologio non raggiungibile: ${it.message}") }.getOrNull() ?: Guard.TELEFONO
        withContext(Dispatchers.Main.immediate) { guard = found }
        return found
    }

    /** Guarda se il widget è al suo posto. Ha senso solo se l'orologio conosce già l'acqua. */
    suspend fun lookBeside() {
        val found = if (guard == Guard.TELEFONO) null else runCatching {
            withTimeoutOrNull(4_000) { Wearable.getCapabilityClient(app).getCapability(Wire.CAPACITA_RIQUADRO, CapabilityClient.FILTER_ALL).await().nodes.isNotEmpty() }
        }.getOrNull()
        withContext(Dispatchers.Main.immediate) { beside = found }
    }

    /** Quello che l'orologio ha scritto mentre l'app non c'era. */
    suspend fun collect() = runCatching {
        val drinks = mutableListOf<Pair<Uri, Drink>>()
        data.getDataItems("wear://*${Wire.BEVUTO}".toUri(), DataClient.FILTER_PREFIX).await().let { items ->
            for (i in items) Wire.decodeDrink(i.uri.path, i.data)?.let { drinks += i.uri to it }
            items.release()
        }
        val glasses = mutableListOf<Pair<Uri, Glass>>()
        data.getDataItems("wear://*${Wire.BICCHIERE}".toUri(), DataClient.FILTER_PREFIX).await().let { items ->
            for (i in items) Wire.decodeGlass(i.uri.path, i.data)?.let { glasses += i.uri to it }
            items.release()
        }
        var move: Move? = null
        data.getDataItems("wear://*${Wire.GIORNATA}".toUri()).await().let { items ->
            for (i in items) i.data?.let(Wire::decodeMove)?.let { move = it }
            items.release()
        }
        var ring: Ring? = null
        data.getDataItems("wear://*${Wire.AVVISO}".toUri()).await().let { items ->
            for (i in items) i.data?.let(Wire::decodeRing)?.let { ring = ring?.merge(it) ?: it }
            items.release()
        }
        take(drinks, move, ring, glasses)
    }.onFailure { Log.i(TAG, "Niente dall'orologio: ${it.message}") }

    /** Segna quello che è arrivato. Dall'orologio si toglie solo dopo averlo salvato: se qualcosa va storto si riprova, e contarlo due volte non si può. */
    internal suspend fun take(drinks: List<Pair<Uri, Drink>>, move: Move?, ring: Ring?, glasses: List<Pair<Uri, Glass>>) {
        if (drinks.isEmpty() && move == null && ring == null && glasses.isEmpty()) return
        // Prima l'avviso: i conti che seguono una bevuta devono già conoscerlo.
        if (ring != null) WaterNudges.learn(app, ring)
        withContext(Dispatchers.Main.immediate) {
            val old = app.diary.data
            var new = old.receive(drinks.map { it.second })
            // Bevute che il telefono aveva solo supposto, e che la risposta data al polso ha sostituito.
            for (wrong in old.drinks - new.drinks.toSet()) app.eraseWater(wrong.at)
            move?.let { m -> (new.moves[m.date]?.merge(m) ?: m).let { if (it != new.moves[m.date]) new = new.copy(moves = new.moves + (m.date to it)) } }
            new = glasses.fold(new) { d, (_, glass) -> d.receive(glass) }
            if (new != old) app.diary.update { new } else if (ring != null) WaterNudges.changed(app, new)
        }
        val read = drinks.map { it.first } + glasses.map { it.first }
        if (read.isNotEmpty() && app.diary.settled()) for (uri in read) runCatching { data.deleteDataItems(uri).await() }
        if (drinks.isNotEmpty()) withContext(Dispatchers.Main.immediate) { app.sendWater() }
    }

    private companion object { const val TAG = "Acqua" }
}

/** Android la sveglia quando dall'orologio arriva una bevuta, il bicchiere scelto, un avviso dato o il movimento della giornata, anche ad app chiusa. */
class WatchDataService : WearableListenerService() {
    override fun onDataChanged(events: DataEventBuffer) {
        val items = events.filter { it.type == DataEvent.TYPE_CHANGED }.map { it.dataItem.uri to it.dataItem.data }
        val drinks = items.mapNotNull { (uri, bytes) -> Wire.decodeDrink(uri.path, bytes)?.let { uri to it } }
        val glasses = items.mapNotNull { (uri, bytes) -> Wire.decodeGlass(uri.path, bytes)?.let { uri to it } }
        val move = items.lastOrNull { it.first.path == Wire.GIORNATA }?.second?.let(Wire::decodeMove)
        val ring = items.lastOrNull { it.first.path == Wire.AVVISO }?.second?.let(Wire::decodeRing)
        runCatching { runBlocking { applicationContext.fulcro.water.take(drinks, move, ring, glasses) } }.onFailure { Log.e("Acqua", "Dati dall'orologio non salvati", it) }
    }

    override fun onCapabilityChanged(info: CapabilityInfo) {
        runCatching { runBlocking { WaterNudges.takeOver(applicationContext) } }.onFailure { Log.e("Acqua", "Avviso non passato al telefono", it) }
    }
}
