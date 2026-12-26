package io.github.hackerinotrollerino.fulcro

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.hackerinotrollerino.fulcro.avvisi.Nudges
import io.github.hackerinotrollerino.fulcro.avvisi.SkinNudges
import io.github.hackerinotrollerino.fulcro.avvisi.WaterNudges
import io.github.hackerinotrollerino.fulcro.core.AppData
import io.github.hackerinotrollerino.fulcro.core.BackupException
import io.github.hackerinotrollerino.fulcro.core.Feel
import io.github.hackerinotrollerino.fulcro.core.HeartSample
import io.github.hackerinotrollerino.fulcro.core.Plan
import io.github.hackerinotrollerino.fulcro.core.Reading
import io.github.hackerinotrollerino.fulcro.core.ScrollSettings
import io.github.hackerinotrollerino.fulcro.core.SessionRecord
import io.github.hackerinotrollerino.fulcro.core.SessionRunner
import io.github.hackerinotrollerino.fulcro.core.Shade
import io.github.hackerinotrollerino.fulcro.core.SkinCheck
import io.github.hackerinotrollerino.fulcro.core.SkinExtra
import io.github.hackerinotrollerino.fulcro.core.SkinMoment
import io.github.hackerinotrollerino.fulcro.core.SkinSettings
import io.github.hackerinotrollerino.fulcro.core.SkinStep
import io.github.hackerinotrollerino.fulcro.core.Symptom
import io.github.hackerinotrollerino.fulcro.core.SymptomRecord
import io.github.hackerinotrollerino.fulcro.core.Water
import io.github.hackerinotrollerino.fulcro.core.WaterSettings
import io.github.hackerinotrollerino.fulcro.core.drink
import io.github.hackerinotrollerino.fulcro.core.scrollGate
import io.github.hackerinotrollerino.fulcro.core.scrollLimit
import io.github.hackerinotrollerino.fulcro.core.skinCheck
import io.github.hackerinotrollerino.fulcro.core.skinExtra
import io.github.hackerinotrollerino.fulcro.core.skinRoutine
import io.github.hackerinotrollerino.fulcro.core.skinStep
import io.github.hackerinotrollerino.fulcro.core.skinUncheck
import io.github.hackerinotrollerino.fulcro.core.skinUnextra
import io.github.hackerinotrollerino.fulcro.core.undrink
import io.github.hackerinotrollerino.fulcro.dati.Copies
import io.github.hackerinotrollerino.fulcro.dati.Diary
import io.github.hackerinotrollerino.fulcro.dati.Health
import io.github.hackerinotrollerino.fulcro.dati.Local
import io.github.hackerinotrollerino.fulcro.orologio.Guard
import io.github.hackerinotrollerino.fulcro.schermo.Gate
import io.github.hackerinotrollerino.fulcro.schermo.Usage
import io.github.hackerinotrollerino.fulcro.updates.UpdateState
import io.github.hackerinotrollerino.fulcro.updates.Updater
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Le copie automatiche: [folder] manca se sono spente, [at] è zero se non ne è ancora riuscita una. */
data class CopyState(val folder: String? = null, val at: Long = 0, val failed: Boolean = false)

/** Quello che serve alle schermate. I dati e la sessione vivono in [FulcroApp]: qui ci si affaccia soltanto. */
class AppModel(app: Application) : AndroidViewModel(app) {
    private val fulcro = app as FulcroApp
    private val diary = fulcro.diary
    private val local = Local(app)
    val workout = fulcro.workout

    val data: AppData get() = diary.data
    val broken get() = diary.broken
    val saveFailed get() = diary.failed
    val undoable get() = diary.undoable
    var today: LocalDate by mutableStateOf(LocalDate.now())
        private set
    var healthGranted by mutableStateOf<Set<String>>(emptySet())
        private set
    val healthAvailable = fulcro.health.available
    val watchName get() = fulcro.link.name
    /** Il telefono lascia mandare le notifiche. */
    var nudged by mutableStateOf(Nudges.allowed(app))
        private set
    var copies by mutableStateOf(CopyState())
        private set
    /** Le novità di questa versione, finché non sono state lette. */
    var news by mutableStateOf<String?>(null)
        private set

    init {
        // A chi installa Fulcro per la prima volta non c'è niente di nuovo da raccontare.
        val fresh = local.seen == 0 && data.sessions.isEmpty() && data.testDate == null
        if (fresh) local.seen = BuildConfig.VERSION_CODE
        else if (local.seen < BuildConfig.VERSION_CODE) news = runCatching { app.assets.open("novita.txt").bufferedReader().use { it.readText().trim() } }.getOrNull()?.ifEmpty { null }
    }

    fun update(change: (AppData) -> AppData) = diary.update(change)
    fun retrySave() { diary.retry() }

    /** A ogni ritorno in primo piano: giorno, salute, orologio e aggiornamenti. */
    fun refresh() {
        today = LocalDate.now()
        nudged = Nudges.allowed(getApplication())
        lookScroll()
        Nudges.clear(getApplication())
        Nudges.schedule(getApplication(), data)
        // Una sessione di ieri non si riprende: si chiude con quello che c'è.
        if (workout.pending?.let { it.date < today } == true) workout.closePending()
        fulcro.sendSessions()
        viewModelScope.launch { syncHealth() }
        viewModelScope.launch { fulcro.link.find() }
        viewModelScope.launch { fulcro.water.collect(); fulcro.water.look(); fulcro.water.lookBeside() }
        // A mezzanotte la giornata cambia anche se non cambia nessun dato.
        WaterNudges.changed(getApplication(), data)
        SkinNudges.changed(getApplication(), data)
        viewModelScope.launch { copies = withContext(Dispatchers.IO) { copyState() } }
        viewModelScope.launch { if (Updater.state.value !is UpdateState.Ready) Updater.prepare(getApplication()) }
    }

    suspend fun syncHealth() {
        if (!healthAvailable) return
        runCatching {
            healthGranted = withContext(Dispatchers.IO) { fulcro.health.granted() }
            if (healthGranted.isEmpty()) return
            val fresh = withContext(Dispatchers.IO) { fulcro.health.read(today) }
            val days = (data.health.associateBy { it.date } + fresh.associateBy { it.date }).values.sortedBy { it.date }
            if (days != data.health) update { it.copy(health = days) }
            val (kilos, activities, move) = withContext(Dispatchers.IO) { Triple(fulcro.health.weight(), fulcro.health.activities(today), fulcro.health.move(today)) }
            val old = data
            val moved = move?.let { m -> old.moves[m.date]?.merge(m) ?: m }
            // Gli allenamenti più vecchi della settimana appena letta restano com'erano.
            val first = today.minusDays(6).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val all = if (Health.READ_EXERCISE in healthGranted) old.activities.filter { it.start < first } + activities else old.activities
            val new = old.copy(kilos = kilos ?: old.kilos, activities = all, moves = if (moved == null) old.moves else old.moves + (moved.date to moved))
            if (new != old) update { new }
            fulcro.sendWater()
        }.onFailure { Log.w(TAG, "Lettura salute non riuscita", it) }
    }

    // ---- Acqua
    /** Chi avvisa quando è ora di bere. */
    val guard get() = fulcro.water.guard
    /** Gli avvisi per bere toccherebbero al telefono, ma non ha il permesso di darli. */
    val mute get() = guard == Guard.TELEFONO && !nudged
    /** Falso se l'orologio c'è ma il widget dell'acqua non è ancora accanto al quadrante. */
    val beside get() = fulcro.water.beside
    /** La scheda da aprire, chiesta da una notifica o dal widget. */
    var openWater by mutableStateOf(false)
    /** [hoursAgo]: per quello che ci si era dimenticati di segnare. */
    fun drink(ml: Int, hoursAgo: Int = 0) {
        update { it.drink(System.currentTimeMillis() - hoursAgo * 3_600_000L, ml) }
        fulcro.sendWater()
    }
    fun undrink(at: Long) {
        update { it.undrink(at) }
        fulcro.eraseWater(at)
    }
    fun water(change: (WaterSettings) -> WaterSettings) = update { d ->
        val new = change(d.water)
        // Riaccesi, gli avvisi ricominciano da capo: i giorni in cui erano spenti non contano come silenzio.
        d.copy(water = if (new.on && (!d.water.on || new.since == null)) new.copy(since = today) else new)
    }
    fun shade(shade: Shade) = update { it.copy(shades = it.shades + (today to shade)) }
    fun hot(on: Boolean) = update { it.copy(hot = if (on) it.hot + today else it.hot - today) }

    // ---- Pelle
    /** La scheda da aprire, chiesta da una notifica. */
    var openSkin by mutableStateOf(false)
    fun skin(change: (SkinSettings) -> SkinSettings) = update { it.copy(skin = change(it.skin)) }
    fun skinStep(day: LocalDate, step: SkinStep, on: Boolean) = update { it.skinStep(day, step, on) }
    fun skinRoutine(day: LocalDate, moment: SkinMoment) = update { it.skinRoutine(day, moment) }
    fun skinCheck(check: SkinCheck) = update { it.skinCheck(check) }
    fun skinUncheck(day: LocalDate) = update { it.skinUncheck(day) }
    fun skinExtra(day: LocalDate, extra: SkinExtra, on: Boolean) = update { if (on) it.skinExtra(day, extra) else it.skinUnextra(day, extra) }

    // ---- Instagram
    /** Instagram è installato. */
    var scrollHere by mutableStateOf(false)
        private set
    /** Android lascia leggere quanto si usa. */
    var scrollSeen by mutableStateOf(false)
        private set
    /** Il servizio che mostra la pausa è acceso. */
    var scrollReady by mutableStateOf(false)
        private set
    private fun lookScroll() {
        val app = getApplication<FulcroApp>()
        scrollHere = Usage.installed(app)
        scrollSeen = Usage.granted(app)
        scrollReady = Gate.ready(app)
        if (scrollSeen) viewModelScope.launch { fulcro.collectScroll() }
    }
    fun scroll(change: (ScrollSettings) -> ScrollSettings) = update { it.copy(scroll = change(it.scroll)) }
    fun scrollGate(on: Boolean) = update { it.scrollGate(today, on) }
    fun scrollLimit(minutes: Int?) = update { it.scrollLimit(today, minutes) }

    // ---- Sessione
    val runner get() = workout.runner
    val live get() = workout.live
    val now get() = workout.now
    val pending get() = workout.pending
    var askSymptom by workout::askSymptom
    val sip get() = workout.sip
    fun sipped() { workout.sipped(); drink(Water.SIP) }
    val kcal get() = workout.kcal
    fun start(plan: Plan.Session) = workout.start(plan)
    fun close() = workout.close()
    fun rate(feel: Feel) = workout.rate(feel)
    fun correct(count: Int) = workout.correct(count)
    fun act(action: (SessionRunner) -> Unit) = workout.act(action)
    /** Il tasto grande: un doppio tocco vale una volta sola. */
    fun forward(action: (SessionRunner) -> Unit) = workout.forward(action)
    /** Dal recupero si passa direttamente alla serie, con un tocco solo. */
    fun startSet() = forward { it.skipRest(now); it.start(now) }

    fun speak(on: Boolean) {
        update { it.copy(voice = on) }
        workout.speak(on)
    }

    fun hide(hint: String) { if (hint !in data.hidden) update { it.copy(hidden = it.hidden + hint) } }
    fun report(symptom: Symptom) {
        // Se c'è una serie in corso si ferma qui: vale quello che è stato fatto finora.
        act { it.abortSet(now); it.pause(now) }
        update { it.copy(symptoms = it.symptoms + SymptomRecord(today, symptom)) }
    }
    fun clearSymptoms() = update { d -> d.copy(symptoms = d.symptoms.map { if (it.cleared) it else it.copy(cleared = true, clearedOn = today) }) }

    fun readNews() {
        local.seen = BuildConfig.VERSION_CODE
        news = null
    }

    fun forgive(symptom: SymptomRecord) = update { it.without(symptom) }

    suspend fun trace(s: SessionRecord): List<HeartSample> = diary.trace(s.startedAt)

    /** La sessione appena eliminata, finché si può ancora ripensarci. */
    var erased by mutableStateOf<Diary.Erased?>(null)
        private set
    private var forgetting: Job? = null
    fun erase(s: SessionRecord) {
        forgetting?.cancel()
        forgetting = viewModelScope.launch {
            erased = diary.erase(s)
            fulcro.eraseSession(s.startedAt)
            delay(RIPENSAMENTO_MS)
            erased = null
        }
    }
    fun unerase() {
        forgetting?.cancel()
        erased?.let(diary::unerase)
        erased = null
        fulcro.sendSessions()
    }

    // ---- Copie
    fun export(to: Uri, done: (String) -> Unit) = viewModelScope.launch {
        done(runCatching { write(to, diary.copy()) }.fold({ "Copia salvata." }, { "Copia non riuscita: ${it.message}" }))
    }

    /** Un file illeggibile, così com'è: magari un'altra versione lo capisce. */
    fun exportBroken(file: File, to: Uri, done: (String) -> Unit) = viewModelScope.launch {
        done(runCatching { write(to, withContext(Dispatchers.IO) { file.readText() }) }.fold({ "File salvato." }, { "File non salvato: ${it.message}" }))
    }
    fun forgetBroken() = viewModelScope.launch { broken.forEach { diary.forget(it) } }

    private suspend fun write(to: Uri, text: String) = withContext(Dispatchers.IO) {
        val out = getApplication<Application>().contentResolver.openOutputStream(to, "wt") ?: throw IOException("file non scrivibile")
        out.use { it.write(text.encodeToByteArray()) }
    }

    /** Legge una copia senza toccare niente: prima di sostituire i dati si vede cosa c'è dentro. */
    fun open(from: Uri, done: (Reading) -> Unit, refused: (String) -> Unit) = viewModelScope.launch {
        withContext(Dispatchers.IO) {
            runCatching {
                val input = getApplication<Application>().contentResolver.openInputStream(from) ?: throw IOException()
                AppData.fromBackup(input.use { it.readBytes().decodeToString() })
            }
        }.onSuccess(done).onFailure { refused(if (it is BackupException) it.message!! else "Non riesco a leggere questo file.") }
    }

    fun restore(copy: Reading, done: (String) -> Unit) = replace("Dati ripristinati.", done) { diary.replace(copy.data) }
    fun undoRestore(done: (String) -> Unit) = replace("Sono tornati i dati di prima.", done) { diary.undo() }

    private fun replace(good: String, done: (String) -> Unit, job: suspend () -> Unit) = viewModelScope.launch {
        workout.forget()
        done(runCatching { job() }.onFailure { Log.e(TAG, "Sostituzione non riuscita", it) }.fold({ good }, { "Non riuscito: i dati sono rimasti quelli di prima." }))
    }

    /** Sceglie la cartella delle copie automatiche e ne fa subito una; null per smettere. */
    fun copyTo(folder: Uri?) = viewModelScope.launch {
        runCatching { Copies.choose(getApplication(), folder) }.onFailure { Log.w(TAG, "Cartella non utilizzabile", it) }
        if (folder != null) Copies.run(getApplication())
        copies = withContext(Dispatchers.IO) { copyState() }
    }

    private fun copyState() = CopyState(Copies.name(getApplication()), local.copiedAt, local.copyFailed)

    private companion object {
        const val TAG = "Fulcro"
        /** Per quanto resta «Annulla» dopo aver eliminato una sessione. */
        const val RIPENSAMENTO_MS = 8_000L
    }
}
