package io.github.hackerinotrollerino.fulcro

import android.app.Application
import android.content.Context
import android.util.Log
import io.github.hackerinotrollerino.fulcro.avvisi.Nudges
import io.github.hackerinotrollerino.fulcro.avvisi.SkinNudges
import io.github.hackerinotrollerino.fulcro.avvisi.WaterNudges
import io.github.hackerinotrollerino.fulcro.core.Vitality
import io.github.hackerinotrollerino.fulcro.core.scrolled
import io.github.hackerinotrollerino.fulcro.dati.Diary
import io.github.hackerinotrollerino.fulcro.dati.Health
import io.github.hackerinotrollerino.fulcro.dati.Store
import io.github.hackerinotrollerino.fulcro.orologio.WatchLink
import io.github.hackerinotrollerino.fulcro.orologio.WaterLink
import io.github.hackerinotrollerino.fulcro.schermo.Usage
import io.github.hackerinotrollerino.fulcro.sessione.PhoneClock
import io.github.hackerinotrollerino.fulcro.sessione.PhoneSide
import io.github.hackerinotrollerino.fulcro.sessione.Workout
import io.github.hackerinotrollerino.fulcro.updates.Updater
import java.time.LocalDate
import kotlin.concurrent.thread
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Quello che vive quanto il processo, e non quanto una schermata: i dati e la sessione in corso. */
class FulcroApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val diary by lazy {
        Diary(Store(filesDir)) { old, new ->
            if (new.reminders != old.reminders || new.sessions !== old.sessions) Nudges.schedule(this, new)
            WaterNudges.changed(this, new)
            // Risveglio e sonno spostano l'ora della routine.
            if (new.skin !== old.skin || new.skinDone !== old.skinDone || new.health !== old.health || new.moves !== old.moves) SkinNudges.changed(this, new)
        }
    }
    val health by lazy { Health(this) }
    val link: WatchLink by lazy { WatchLink(this, { workout.beats(it) }, { workout.command(it) }, { workout.burnt(it) }, { workout.greet() }) }
    val water by lazy { WaterLink(this) }
    val workout: Workout by lazy { Workout(diary, PhoneSide(this), PhoneClock(), scope) }

    override fun onCreate() {
        super.onCreate()
        Updater.schedule(this)
        // Il file si legge e la salute si calcola mentre la schermata si prepara: quando serve, il risultato c'è già.
        thread(name = "diario") {
            runCatching { Vitality.of(diary.data, LocalDate.now()).gain }.onFailure { Log.e("Fulcro", "Lettura dei dati non riuscita", it) }
            // Dopo un aggiornamento o un riavvio l'orologio aspetta la giornata di oggi.
            runCatching { WaterNudges.changed(this, diary.data) }.onFailure { Log.e("Fulcro", "Acqua non aggiornata", it) }
            runCatching { SkinNudges.changed(this, diary.data) }.onFailure { Log.e("Fulcro", "Avvisi della pelle non aggiornati", it) }
            // Da quando gli avvisi dell'acqua sono accesi: serve a capire se nessuno risponde da giorni.
            scope.launch { if (diary.data.water.on && diary.data.water.since == null) diary.update { it.copy(water = it.water.copy(since = LocalDate.now())) } }
            // Android dimentica gli eventi dopo qualche giorno: si copiano ogni volta che si può.
            scope.launch { collectScroll() }
        }
    }

    /** Mette nel diario quanto è stato aperto Instagram. */
    suspend fun collectScroll() {
        val fresh = withContext(Dispatchers.IO) { runCatching { Usage.read(this@FulcroApp) }.onFailure { Log.w("Fulcro", "Uso di Instagram non letto", it) }.getOrDefault(emptyMap()) }
        if (diary.data.scrolled(fresh) !== diary.data) diary.update { it.scrolled(fresh) }
    }

    private var sending: Job? = null

    /** Scrive in Connessione Salute quello che hai bevuto oggi e ieri: riscriverlo non fa doppioni. */
    fun sendWater() {
        if (!health.available) return
        val since = System.currentTimeMillis() - 48 * 3_600_000L
        val drinks = diary.data.drinks.takeLastWhile { it.at > since }
        scope.launch { runCatching { withContext(Dispatchers.IO) { health.writeWater(drinks) } }.onFailure { Log.w("Fulcro", "Acqua non scritta in Connessione Salute", it) } }
    }

    /** Toglie da Connessione Salute una bevuta cancellata, o che era solo supposta. */
    fun eraseWater(at: Long) {
        if (health.available) scope.launch { runCatching { withContext(Dispatchers.IO) { health.eraseWater(at) } }.onFailure { Log.w("Fulcro", "Bevuta non tolta da Connessione Salute", it) } }
    }

    /** Toglie da Connessione Salute una sessione cancellata. */
    fun eraseSession(startedAt: Long) {
        if (health.available) scope.launch { runCatching { withContext(Dispatchers.IO) { health.erase(startedAt) } }.onFailure { Log.w("Fulcro", "Sessione non tolta da Connessione Salute", it) } }
    }

    /** Scrive in Connessione Salute le sessioni che ancora mancano. Se non riesce ci riprova alla prossima apertura. */
    fun sendSessions() {
        if (sending?.isActive == true || !health.available) return
        sending = scope.launch {
            for (s in diary.data.sessions.filter { it.unsent }) {
                val done = runCatching { withContext(Dispatchers.IO) { health.write(s.copy(heart = diary.trace(s.startedAt))) } }
                    .onFailure { Log.w("Fulcro", "Scrittura salute non riuscita", it) }.getOrDefault(false)
                if (!done) break
                diary.update { d -> d.copy(sessions = d.sessions.map { if (it.startedAt == s.startedAt) it.copy(unsent = false) else it }) }
            }
        }
    }
}

val Context.fulcro get() = applicationContext as FulcroApp
