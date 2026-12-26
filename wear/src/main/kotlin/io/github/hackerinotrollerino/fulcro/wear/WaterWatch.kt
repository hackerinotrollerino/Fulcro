package io.github.hackerinotrollerino.fulcro.wear

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.util.Log
import android.widget.Toast
import androidx.concurrent.futures.await
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.PutDataRequest
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import io.github.hackerinotrollerino.fulcro.core.Drink
import io.github.hackerinotrollerino.fulcro.core.Glass
import io.github.hackerinotrollerino.fulcro.core.Ring
import io.github.hackerinotrollerino.fulcro.core.Water
import io.github.hackerinotrollerino.fulcro.core.WaterCall
import io.github.hackerinotrollerino.fulcro.core.WaterPlan
import io.github.hackerinotrollerino.fulcro.core.Wire
import io.github.hackerinotrollerino.fulcro.updates.Updater
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * L'acqua al polso. Il telefono manda la giornata ([WaterPlan]) e da lì l'orologio fa da solo: suona, segna e aggiorna riquadro e quadrante
 * anche se il telefono è lontano. Quello che si segna qui resta in [mine] finché il telefono non lo rimanda dentro la sua giornata.
 */
@SuppressLint("StaticFieldLeak") // È l'applicazione, che vive quanto il processo.
object WaterWatch {
    private const val TAG = "Acqua"
    private const val CHANNEL = "acqua"
    private const val ID = 9
    internal const val RING = "fulcro.ACQUA"
    internal const val LATER = "fulcro.ACQUA_DOPO"
    private const val MINUTE = 60_000L
    /** Quando non è il momento si riprova dopo: durante una sessione, nel sonno, con l'orologio in carica. */
    private const val BUSY = 10 * MINUTE
    private const val ASLEEP = 30 * MINUTE
    private const val CHARGING = 15 * MINUTE

    private lateinit var app: Context
    private lateinit var prefs: SharedPreferences
    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val current = MutableStateFlow<WaterPlan?>(null)
    /** La giornata come la vede il polso; null finché dal telefono non è arrivato niente. */
    val plan: StateFlow<WaterPlan?> = current

    /** L'ultima giornata ricevuta, senza quello segnato qui. */
    private var received: WaterPlan? = null
    private var mine: List<Drink> = emptyList()
    /** Il bicchiere scelto qui e non ancora tornato dal telefono. Con un telefono non aggiornato resta qui, e continua a valere. */
    private var chosen: Glass? = null
    /** Le capacità già dichiarate al telefono, vere o false. */
    private val announced = mutableMapOf<String, Boolean>()
    private val beside = MutableStateFlow<Boolean?>(null)
    /** Vero se il riquadro è accanto al quadrante; null finché non si sa. Android non permette a un'app di aggiungerlo da sola: si può solo spiegare come si fa. */
    val placed: StateFlow<Boolean?> = beside
    /** Quante giornate sono arrivate: una rilettura partita prima dell'ultima non deve rimettere quella vecchia. */
    private var arrivals = 0
    /** Prima di quest'ora non è il momento: si dorme, ci si allena o l'orologio è in carica. Una notizia nuova lo azzera. */
    private var hold = 0L
    /** L'ultimo avviso è caduto con l'orologio in carica: sul comodino non se ne accorge nessuno, e tocca al telefono. Resta scritto: il telefono ci conta anche se intanto l'app si chiude. */
    private var docked: Boolean
        get() = prefs.getBoolean("carica", false)
        set(value) = prefs.edit { putBoolean("carica", value) }

    /** L'ultimo avviso di cui si sa, dato da qui o dal telefono. */
    private var ring: Ring
        get() = Ring(prefs.getLong("avviso", 0), prefs.getLong("dopo", 0), prefs.getInt("fila", 0), prefs.getBoolean("visto", true)).sane(now())
        set(value) = prefs.edit { putLong("avviso", value.at); putLong("dopo", value.later); putInt("fila", value.row); putBoolean("visto", value.seen) }
    /** Vero se l'ultimo avviso è comparso qui: solo allora tocca all'orologio segnare chi non risponde. */
    private var shown: Boolean
        get() = prefs.getBoolean("mostrato", false)
        set(value) = prefs.edit { putBoolean("mostrato", value) }

    private fun now() = System.currentTimeMillis()

    /** All'avvio del processo, prima di tutto il resto. */
    fun open(context: Context) {
        app = context.applicationContext
        prefs = app.getSharedPreferences("acqua", Context.MODE_PRIVATE)
        received = prefs.getString("giornata", null)?.let { Wire.decodeWater(it.encodeToByteArray()) }
        mine = prefs.getString("bevute", null).orEmpty().split(';').mapNotNull { one ->
            val part = one.split(',').takeIf { it.size in 2..3 } ?: return@mapNotNull null
            Drink(part[0].toLongOrNull() ?: return@mapNotNull null, part[1].toIntOrNull() ?: return@mapNotNull null, auto = part.size == 3)
        }
        chosen = prefs.getString("bicchiere", null)?.split(',')?.let { Glass(it.getOrNull(1)?.toIntOrNull() ?: return@let null, it[0].toLongOrNull() ?: return@let null) }
        Body.open(app)
        merge()
    }

    private fun merge() { current.value = received?.rolled(LocalDate.now())?.plus(mine)?.plus(chosen)?.seen(Body.move.value) }

    /** Una giornata nuova dal telefono. Quello che ha già dentro smette di essere solo nostro: se di là si toglie, sparisce anche qui. */
    @Synchronized fun receive(bytes: ByteArray) {
        val fresh = Wire.decodeWater(bytes)
        if (fresh == null) { Log.w(TAG, "Giornata non leggibile"); return }
        arrivals++
        hold = 0
        val known = ring
        val last = known.merge(fresh.ring).sane(now())
        // Il telefono ha avvisato dopo di noi: qui non si ripete, e chi non risponde lo segna lui.
        if (last.at != known.at) shown = false
        if (last != known) ring = last
        received = fresh
        chosen = fresh.lacks(chosen)
        keep(fresh.lacks(mine))
    }

    /** Segna una bevuta: vale subito qui, e parte per il telefono appena si può. */
    @Synchronized fun drink(ml: Int, at: Long = now()) = add(Drink(at, ml))

    /** Cambia la quantità del tasto principale: come una bevuta, vale subito qui e parte per il telefono appena si può. */
    @Synchronized fun choose(ml: Int) {
        val new = current.value?.choose(ml, now()) ?: return
        chosen = new
        keep(mine)
        scope.launch { send(new) }
    }

    private fun add(drink: Drink) {
        keep(mine + drink)
        scope.launch { send(drink) }
    }

    private fun keep(drinks: List<Drink>) {
        val midnight = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        mine = drinks.filter { it.at >= midnight }.distinctBy { it.at }
        prefs.edit {
            putString("giornata", received?.let { Wire.encode(it).decodeToString() })
            putString("bevute", mine.joinToString(";") { "${it.at},${it.ml}${if (it.auto) ",a" else ""}" })
            putString("bicchiere", chosen?.let { "${it.at},${it.ml}" })
        }
        settle()
    }

    /** Il corpo ha detto qualcosa che sposta gli avvisi: il risveglio, il sonno, la fine di un allenamento. */
    @Synchronized internal fun moved(changed: Boolean = false) {
        if (changed) hold = 0
        settle()
    }

    /** Rimette in pari tutto quello che dipende dalla giornata: sveglia, notifica, riquadro e quadrante. */
    private fun settle() {
        undock()
        merge()
        val p = current.value
        val today = LocalDate.now()
        val ring = ring
        // Se intanto si è bevuto, si è risposto dal telefono o l'obiettivo è raggiunto, l'avviso non serve più.
        if (p == null || !p.on || !shown || p.drunk(today) >= p.goal(today) || (p.drinks.lastOrNull()?.at ?: 0) >= ring.at || ring.later > ring.at) clear()
        schedule()
        announce()
        TileService.getUpdater(app).requestUpdate(WaterTile::class.java)
        ComplicationDataSourceUpdateRequester.create(app, ComponentName(app, WaterComplication::class.java)).requestUpdateAll()
    }

    // ---- Fra orologio e telefono

    private val data: DataClient get() = Wearable.getDataClient(app)

    private suspend fun send(drink: Drink) = put(Wire.path(drink), Wire.encode(drink), true)
    private suspend fun send(glass: Glass) = put(Wire.path(glass), Wire.encode(glass), true)

    internal suspend fun put(path: String, bytes: ByteArray, urgent: Boolean): Boolean = runCatching {
        data.putDataItem(PutDataRequest.create(path).setData(bytes).apply { if (urgent) setUrgent() }).await()
    }.onFailure { Log.i(TAG, "Da rimandare: ${it.message}") }.isSuccess

    /** Rilegge la giornata lasciata dal telefono: può essere arrivata ad app spenta, o prima che sapesse leggerla. Poi rimanda quello che di là manca. */
    suspend fun refresh() {
        runCatching {
            val before = arrivals
            val items = data.dataItems.await()
            val found = try { items.filter { it.uri.path == Wire.ACQUA }.mapNotNull { it.data } } finally { items.release() }
            synchronized(this) { if (arrivals == before) found.forEach(::receive) }
        }.onFailure { Log.i(TAG, "Giornata non raggiungibile: ${it.message}") }
        mine.forEach { send(it) }
        chosen?.let { send(it) }
        look()
        Body.register()
        moved()
    }

    /** Dice al telefono se può contare su questo polso: se sì, lui sta zitto. */
    fun announce() = declare(Wire.CAPACITA_ACQUA, allowed() && current.value?.on == true && !docked)

    /** Tolto dalla carica, ci pensa di nuovo l'orologio: il telefono deve saperlo subito, non al prossimo avviso. */
    private fun undock() {
        if (!docked || charging()) return
        docked = false
        hold = 0
        announce()
    }

    /** Tiene a mente l'avviso e lo racconta al telefono, così non lo ripete. Senza permesso qui non suona niente: deve pensarci lui. */
    private fun tell(new: Ring) {
        ring = new
        if (allowed()) scope.launch { put(Wire.AVVISO, Wire.encode(new), true) }
    }

    @Synchronized private fun declare(what: String, able: Boolean) {
        if (announced.put(what, able) == able) return
        scope.launch {
            // Dichiararla due volte dà errore: vuol dire che c'era già.
            runCatching { Wearable.getCapabilityClient(app).run { if (able) addLocalCapability(what) else removeLocalCapability(what) }.await() }
                .onFailure { Log.i(TAG, "$what invariata: ${it.message}") }
        }
    }

    /** Vero se gli avvisi arrivano davvero. */
    fun allowed(): Boolean {
        val manager = NotificationManagerCompat.from(app)
        return manager.areNotificationsEnabled() && manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    /** Vero una volta sola: i permessi si chiedono senza insistere. */
    fun firstAsk(): Boolean = !prefs.getBoolean("chiesto", false).also { prefs.edit { putBoolean("chiesto", true) } }

    private fun charging() = app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0

    // ---- Avvisi

    /** Quando arriva il prossimo avviso; null se oggi non ce ne sono più. */
    fun upcoming(): Long? = current.value?.next(now(), ring)?.takeIf { it < LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() }

    /** Prepara la prossima sveglia, al posto di quella di prima. */
    @Synchronized fun schedule() {
        // L'ora può essere stata portata indietro: un'attesa troppo lunga non è di adesso.
        if (hold > now() + ASLEEP) hold = 0
        // In carica si guarda spesso se è finita: lì la batteria non costa niente, e il telefono intanto crede di essere solo.
        val at = listOfNotNull(current.value?.wake(now(), ring, here = shown)?.coerceAtLeast(hold), Body.confirmAt, (now() + CHARGING).takeIf { docked }).minOrNull()
        app.getSystemService(AlarmManager::class.java).run {
            if (at == null) cancel(alarm())
            else if (canScheduleExactAlarms()) setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm()) else setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, alarm())
        }
    }

    private fun alarm() = PendingIntent.getBroadcast(app, 0, Intent(app, WaterReceiver::class.java).setAction(RING), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** È suonata la sveglia: se avvisare davvero si decide adesso, con i dati di adesso. [force]: solo nelle prove. */
    @Synchronized internal fun fire(force: Boolean = false) {
        Body.confirm()
        undock()
        merge()
        // Con "Segna da solo" il silenzio è una risposta: si segna all'ora dell'avviso. Ma solo se l'avviso è comparso qui.
        if (shown) current.value?.silent(now(), ring)?.let(::add)
        val p = current.value ?: return
        val now = now()
        val last = ring
        if (force || p.due(now, last)) {
            docked = charging() && !force
            announce()
            val wait = if (force) 0 else if (Updater.busy) BUSY else if (Body.asleep) ASLEEP else if (docked) CHARGING else 0
            if (wait > 0) {
                Log.i(TAG, "Rimandato di ${wait / MINUTE} minuti")
                hold = now + wait
                return schedule()
            }
            val missed = last.at.takeIf { shown && last.seen && !p.auto && p.missed(now, last) }
            val new = p.rung(now, last, true)
            val seen = show(p, p.call(now), missed, p.next(now, new))
            shown = true
            tell(new.copy(seen = seen))
        }
        schedule()
    }

    /** "Più tardi": fra mezz'ora. */
    @Synchronized internal fun postpone() {
        clear()
        tell(ring.copy(later = now() + WaterPlan.LATER))
        schedule()
        Toast.makeText(app, "Te lo ricordo fra mezz'ora", Toast.LENGTH_SHORT).show()
    }

    fun clear() = NotificationManagerCompat.from(app).cancel(ID)

    /**
     * Dà l'avviso, e dice se è comparso davvero: senza permesso o con "Non disturbare" il silenzio di chi non l'ha visto non vuol dire che ha bevuto.
     * [missed]: l'ora dell'avviso di prima, se è rimasto senza risposta.
     */
    @SuppressLint("MissingPermission")
    private fun show(p: WaterPlan, call: WaterCall, missed: Long?, next: Long?): Boolean {
        channel()
        if (app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        fun sip(code: Int, before: Long) = PendingIntent.getActivity(app, code, SipActivity.intent(app, call.ml, before), flags)
        val dopo = PendingIntent.getBroadcast(app, 2, Intent(app, WaterReceiver::class.java).setAction(LATER), flags)
        val open = PendingIntent.getActivity(app, 3, Intent(app, WatchActivity::class.java), flags)
        val text = if (p.auto) "${call.text} Se bevi non serve toccare niente." else call.text
        val b = NotificationCompat.Builder(app, CHANNEL).setSmallIcon(R.drawable.ic_acqua).setColor(app.getColor(android.R.color.system_accent1_300))
            .setContentTitle(call.title).setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_REMINDER).setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true).setContentIntent(open)
            .addAction(R.drawable.ic_acqua, "Bevuto, ${Water.amount(call.ml)}", sip(1, 0))
            // Quando arriva il prossimo, questo non deve essere ancora lì.
            .setTimeoutAfter(((next ?: (now() + 180 * MINUTE)) - now()).coerceAtLeast(MINUTE))
        if (missed != null) b.addAction(R.drawable.ic_acqua, "Bevuti 2", sip(5, missed))
        val manager = NotificationManagerCompat.from(app)
        manager.notify(ID, b.addAction(R.drawable.ic_dopo, "Più tardi", dopo).build())
        val seen = allowed() && manager.currentInterruptionFilter.let { it == NotificationManagerCompat.INTERRUPTION_FILTER_ALL || it == NotificationManagerCompat.INTERRUPTION_FILTER_UNKNOWN }
        Log.i(TAG, "Avviso ${call.moment}${if (seen) "" else ", non visto"}")
        return seen
    }

    /** Il canale nasce subito, così si trova nelle impostazioni anche prima del primo avviso. */
    fun channel() = NotificationManagerCompat.from(app).createNotificationChannel(NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_HIGH)
        .setName("Quando bere").setDescription("Un tocco al polso quando è ora di bere").setVibrationEnabled(true).setVibrationPattern(longArrayOf(0, 160, 110, 160, 110, 260)).build())

    // ---- Riquadro

    /** Guarda se il riquadro è stato aggiunto o tolto. */
    internal suspend fun look() {
        val found = runCatching { TileService.getActiveTilesAsync(app, app.mainExecutor).await().any { it.componentName.className == WaterTile::class.java.name } }
            .onFailure { Log.i(TAG, "Riquadri non leggibili: ${it.message}") }.getOrNull() ?: return
        beside.value = found
        declare(Wire.CAPACITA_RIQUADRO, found)
    }

    /** Il tasto del riquadro. Ogni disegno ha il suo nome: se Android rimanda due volte lo stesso tocco, si beve una volta sola. */
    @Synchronized internal fun tapped(id: String, ml: Int) {
        if (prefs.getString("tocco", null) == id) return
        prefs.edit { putString("tocco", id) }
        drink(ml)
    }

    /** Solo nella versione di prova: una giornata finta, da adb, che passa dalla stessa strada di quella vera. */
    internal fun simulate(json: String?, force: Boolean) = scope.launch {
        json?.encodeToByteArray()?.let { if (!put(Wire.ACQUA, it, true)) receive(it) }
        // Il tempo di tornare al quadrante, dove arrivano gli avvisi veri.
        if (force) { delay(5_000); fire(true) }
    }

    internal fun launch(done: () -> Unit) = scope.launch { try { refresh() } finally { done() } }
}

/** Suona all'ora giusta. Riceve anche riavvio, aggiornamento e cambio d'ora, che cancellano o spostano la sveglia. */
class WaterReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            WaterWatch.RING -> WaterWatch.fire()
            WaterWatch.LATER -> WaterWatch.postpone()
            else -> {
                WaterWatch.schedule()
                WaterWatch.launch(goAsync()::finish)
            }
        }
    }
}

/** Android la sveglia quando dal telefono arriva una giornata nuova, anche ad app chiusa. */
class WaterLink : WearableListenerService() {
    override fun onDataChanged(events: DataEventBuffer) {
        events.filter { it.type == DataEvent.TYPE_CHANGED && it.dataItem.uri.path == Wire.ACQUA }.mapNotNull { it.dataItem.data }.forEach(WaterWatch::receive)
    }
}
