package io.github.hackerinotrollerino.fulcro.wear

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.SystemClock
import android.util.Log
import androidx.concurrent.futures.await
import androidx.core.content.edit
import androidx.health.services.client.HealthServices
import androidx.health.services.client.PassiveListenerService
import androidx.health.services.client.data.DataPointContainer
import androidx.health.services.client.data.DataType
import androidx.health.services.client.data.ExerciseTrackedStatus
import androidx.health.services.client.data.PassiveListenerConfig
import androidx.health.services.client.data.UserActivityInfo
import androidx.health.services.client.data.UserActivityState
import io.github.hackerinotrollerino.fulcro.core.Move
import io.github.hackerinotrollerino.fulcro.core.Wire
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Quello che l'orologio sa della giornata senza chiedere niente: passi, calorie, sonno e allenamenti fatti con altre app.
 * Lo misura Health Services comunque, e lo consegna a gruppi: qui si ascolta soltanto, senza consumare batteria.
 */
@SuppressLint("StaticFieldLeak") // È l'applicazione, che vive quanto il processo.
object Body {
    private const val TAG = "Corpo"
    private const val MINUTE = 60_000L
    /** Prima di dire "sveglio" si aspetta un po': di notte ci si alza anche solo un momento. */
    private const val SURE = 10 * MINUTE
    /** Prima di quest'ora un risveglio non è l'inizio della giornata. */
    private const val DAWN = 4
    /** Un sonno più lungo di così vuol dire che la notizia del risveglio si è persa. */
    private const val STALE = 14 * 60 * MINUTE
    /** Meno di così non è un allenamento. */
    private const val EFFORT = 10 * MINUTE
    /** Passi e calorie vanno al telefono ogni tanto, o prima se sono cambiati parecchio. */
    private const val OFTEN = 15 * MINUTE
    private const val MORE_STEPS = 500
    private const val MORE_KCAL = 50

    private lateinit var app: Context
    private lateinit var prefs: SharedPreferences
    private val current = MutableStateFlow<Move?>(null)
    /** La giornata di oggi, per quanto se ne sa. */
    val move: StateFlow<Move?> = current
    private var sent: Move? = null
    private var sentAt = 0L

    /** L'ultimo stato e da quando dura. */
    private var state: String
        get() = prefs.getString("stato", null).orEmpty()
        set(value) = prefs.edit { putString("stato", value) }
    private var since: Long
        get() = prefs.getLong("da", 0)
        set(value) = prefs.edit { putLong("da", value) }
    /** Quando ti sei svegliato, finché non si è sicuri che non ti riaddormenti; zero se non c'è niente in sospeso. */
    private var maybe: Long
        get() = prefs.getLong("forse", 0)
        set(value) = prefs.edit { putLong("forse", value) }

    /** Vero solo se si sa: senza notizie, o con notizie troppo vecchie, si è svegli. */
    val asleep get() = state == SLEEP && System.currentTimeMillis() - since in 0 until STALE
    /** Quando ricontrollare un risveglio in sospeso. */
    val confirmAt get() = maybe.takeIf { it > 0 }?.let { it + SURE }

    fun open(context: Context) {
        app = context
        prefs = app.getSharedPreferences("corpo", Context.MODE_PRIVATE)
        current.value = prefs.getString("oggi", null)?.let { Wire.decodeMove(it.encodeToByteArray()) }?.takeIf { it.date == LocalDate.now() }
    }

    /** Chiede a Health Services di tenerci al corrente. Va rifatto dopo ogni riavvio. */
    suspend fun register() {
        if (app.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED) return
        runCatching {
            val client = HealthServices.getClient(app).passiveMonitoringClient
            val can = client.getCapabilitiesAsync().await()
            val types = setOf(DataType.STEPS_DAILY, DataType.CALORIES_DAILY).filter { it in can.supportedDataTypesPassiveMonitoring }.toSet()
            val states = UserActivityState.USER_ACTIVITY_ASLEEP in can.supportedUserActivityStates || UserActivityState.USER_ACTIVITY_EXERCISE in can.supportedUserActivityStates
            if (types.isEmpty() && !states) return
            client.setPassiveListenerServiceAsync(BodyService::class.java, PassiveListenerConfig.builder().setDataTypes(types).setShouldUserActivityInfoBeRequested(states).build()).await()
            Log.i(TAG, "In ascolto: ${types.size} misure, stati $states")
            // Quello che ha già da parte, senza aspettare il prossimo gruppo: chi apre l'app vuole vedere la giornata di adesso.
            client.flushAsync().await()
        }.onFailure { Log.w(TAG, "Misure passive non disponibili", it) }
    }

    /** I totali del giorno. */
    @Synchronized internal fun points(data: DataPointContainer) {
        val boot = Instant.ofEpochMilli(System.currentTimeMillis() - SystemClock.elapsedRealtime())
        val steps = data.getData(DataType.STEPS_DAILY).maxByOrNull { it.endDurationFromBoot }
        val kcal = data.getData(DataType.CALORIES_DAILY).maxByOrNull { it.endDurationFromBoot }
        val at = (kcal ?: steps ?: return).getEndInstant(boot).toEpochMilli()
        if (BuildConfig.DEBUG) Log.d(TAG, "Lettura: ${steps?.value} passi, ${kcal?.value} kcal, ${Instant.ofEpochMilli(at)}")
        learn(Move(day(at), at, steps?.value?.toInt(), kcal?.value?.toInt()))
    }

    /** Il cambio di stato: è da qui che si capiscono il risveglio e la fine di un allenamento. La costante è pubblica nella documentazione e riservata nella libreria, come in [HeartService]. */
    @SuppressLint("RestrictedApi")
    @Synchronized internal fun activity(info: UserActivityInfo) {
        val now = info.stateChangeTime.toEpochMilli().coerceAtMost(System.currentTimeMillis())
        val new = when (info.userActivityState) {
            UserActivityState.USER_ACTIVITY_ASLEEP -> SLEEP
            // La sessione di Fulcro la racconta il telefono, e "Leggi il battito" non è un allenamento.
            UserActivityState.USER_ACTIVITY_EXERCISE -> if (info.exerciseInfo?.exerciseTrackedStatus == ExerciseTrackedStatus.OTHER_APP_IN_PROGRESS) EXERCISE else AWAKE
            UserActivityState.USER_ACTIVITY_PASSIVE -> AWAKE
            else -> ""
        }
        change(new, now)
    }

    @Synchronized internal fun change(new: String, at: Long) {
        val old = state
        if (new == old) return
        val from = since
        state = new
        since = at
        Log.i(TAG, "Stato: $old -> $new")
        if (new == SLEEP) maybe = 0
        else if (old == SLEEP && new.isNotEmpty() && hour(at) >= DAWN && current.value?.takeIf { it.date == day(at) }?.woke == null) maybe = at
        if (old == EXERCISE && at - from >= EFFORT) learn(Move(day(at), at, sweatAt = at))
        WaterWatch.scope.launch { WaterWatch.moved(changed = true) }
    }

    /** Passato un po' di tempo senza riaddormentarsi, il risveglio è vero. */
    @Synchronized internal fun confirm() {
        val at = maybe
        if (at == 0L || System.currentTimeMillis() < at + SURE - 5_000) return
        maybe = 0
        if (!asleep) learn(Move(day(at), at, woke = at))
    }

    private fun learn(fresh: Move) {
        if (fresh.date != LocalDate.now()) return
        val old = current.value?.takeIf { it.date == fresh.date }
        val new = old?.merge(fresh) ?: fresh
        if (new == old) return
        current.value = new
        prefs.edit { putString("oggi", Wire.encode(new).decodeToString()) }
        val last = sent?.takeIf { it.date == new.date }
        val now = System.currentTimeMillis()
        val big = new.woke != old?.woke || new.sweatAt != old?.sweatAt
        if (!big && last != null && now - sentAt < OFTEN && (new.steps ?: 0) - (last.steps ?: 0) < MORE_STEPS && (new.kcal ?: 0) - (last.kcal ?: 0) < MORE_KCAL) return
        sent = new
        sentAt = now
        WaterWatch.scope.launch { WaterWatch.put(Wire.GIORNATA, Wire.encode(new), big) }
    }

    private fun day(at: Long): LocalDate = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate()
    private fun hour(at: Long) = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).hour

    internal const val SLEEP = "dorme"
    internal const val AWAKE = "sveglio"
    internal const val EXERCISE = "allenamento"
}

/** Health Services la sveglia quando ha qualcosa da consegnare. */
class BodyService : PassiveListenerService() {
    override fun onNewDataPointsReceived(dataPoints: DataPointContainer) = Body.points(dataPoints)
    override fun onUserActivityInfoReceived(info: UserActivityInfo) = Body.activity(info)
}
