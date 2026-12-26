package io.github.hackerinotrollerino.fulcro.updates

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.system.ErrnoException
import android.system.OsConstants
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.hackerinotrollerino.fulcro.core.Release
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface UpdateState {
    data object Unknown : UpdateState
    data object Checking : UpdateState
    data object Latest : UpdateState
    /** C'è, ma la rete si paga a consumo: aspetta il Wi-Fi o un tocco. */
    data class Available(val name: String) : UpdateState
    data class Downloading(val name: String) : UpdateState
    data class Ready(val name: String) : UpdateState
    data class Installing(val name: String) : UpdateState
    /** Android chiede una conferma: succede se manca il permesso di installare o la prima volta. */
    data class NeedsUser(val confirm: Intent) : UpdateState
    data class Failed(val why: String) : UpdateState
}

/**
 * Tiene l'app aggiornata dalle release pubbliche su GitHub, sia sul telefono sia sull'orologio.
 * Scarica da solo e installa in silenzio quando l'app non è in uso, mai durante una sessione.
 */
object Updater {
    private const val BASE = "https://github.com/hackerinotrollerino/Fulcro/releases/latest/download/"
    private const val TAG = "Aggiornamenti"
    internal const val FULL = "spazio non disponibile"
    private val lock = Mutex()
    private val current = MutableStateFlow<UpdateState>(UpdateState.Unknown)
    val state: StateFlow<UpdateState> = current

    /** Vero durante una sessione. */
    @Volatile var busy = false
    /** Vero mentre si sceglie un file o si concede un permesso: l'app non è visibile, ma l'utente sta per tornarci. */
    @Volatile var waiting = false
    /** Vero quando una schermata dell'app è visibile. */
    @Volatile var visible = false
    private var ready: File? = null

    /** L'APK dell'orologio pesa poco e la sua rete passa quasi sempre dal telefono: lì non si aspetta il Wi-Fi. */
    private fun watch(context: Context) = context.packageManager.hasSystemFeature(PackageManager.FEATURE_WATCH)

    fun schedule(context: Context) {
        val network = if (watch(context)) NetworkType.CONNECTED else NetworkType.UNMETERED
        val work = PeriodicWorkRequestBuilder<UpdateWorker>(6, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(network).build()).build()
        // UPDATE e non KEEP: chi aveva già l'app si tiene altrimenti la regola vecchia.
        WorkManager.getInstance(context).enqueueUniquePeriodicWork("aggiornamenti", ExistingPeriodicWorkPolicy.UPDATE, work)
    }

    /** Controlla e, se c'è una versione nuova, la scarica e la verifica. Con una rete a consumo scarica solo se [now]. */
    suspend fun prepare(context: Context, now: Boolean = false) = lock.withLock {
        if (current.value is UpdateState.Installing) return@withLock
        withContext(Dispatchers.IO) {
            runCatching {
                current.value = UpdateState.Checking
                val mine = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                val release = Release.parse(open(BASE + "versione.json") { it.inputStream.bufferedReader().readText() })
                    ?: throw Reason("versione.json non leggibile")
                val apk = if (watch(context)) release.watch else release.phone
                if (apk == null || release.code <= mine.longVersionCode) {
                    context.cacheDir.listFiles { f -> f.name.endsWith(".apk") }?.forEach(File::delete)
                    ready = null
                    current.value = UpdateState.Latest
                    return@runCatching
                }
                val file = File(context.cacheDir, "fulcro-${release.code}.apk")
                if (!file.exists() || Release.sha256(file) != apk.sha256) {
                    if (!now && !watch(context) && context.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered) {
                        current.value = UpdateState.Available(release.name)
                        return@runCatching
                    }
                    current.value = UpdateState.Downloading(release.name)
                    val partial = File(context.cacheDir, "scarico.tmp")
                    open(BASE + apk.file) { c -> c.inputStream.use { i -> partial.outputStream().use { o -> i.copyTo(o, 1 shl 16) } } }
                    if (Release.sha256(partial) != apk.sha256) { partial.delete(); throw Reason("file scaricato non integro") }
                    if (!partial.renameTo(file)) throw Reason(FULL)
                }
                val theirs = context.packageManager.getPackageArchiveInfo(file.path, PackageManager.GET_SIGNING_CERTIFICATES)
                val same = theirs?.packageName == context.packageName && theirs.longVersionCode == release.code.toLong() &&
                    theirs.signingInfo?.apkContentsSigners?.toSet() == mine.signingInfo?.apkContentsSigners?.toSet()
                if (!same) { file.delete(); throw Reason("firma diversa da quella dell'app") }
                ready = file
                current.value = UpdateState.Ready(release.name)
            }.onFailure {
                Log.w(TAG, "Controllo non riuscito", it)
                current.value = UpdateState.Failed(why(it, "controllo interrotto"))
            }
        }
        Unit
    }

    /** Installa se è pronto un aggiornamento e l'app non serve in questo momento. */
    suspend fun installIfIdle(context: Context) {
        if (!busy && !visible && !waiting) install(context)
    }

    suspend fun install(context: Context) = lock.withLock {
        val file = ready ?: return@withLock
        val name = (current.value as? UpdateState.Ready)?.name ?: return@withLock
        withContext(Dispatchers.IO) {
            runCatching {
                val installer = context.packageManager.packageInstaller
                installer.mySessions.forEach { runCatching { installer.abandonSession(it.sessionId) } }
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                    setAppPackageName(context.packageName)
                    setSize(file.length())
                    setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                }
                current.value = UpdateState.Installing(name)
                val id = installer.createSession(params)
                installer.openSession(id).use { session ->
                    session.openWrite("fulcro", 0, file.length()).use { out ->
                        file.inputStream().use { it.copyTo(out, 1 shl 16) }
                        session.fsync(out)
                    }
                    val result = PendingIntent.getBroadcast(
                        context, id, Intent(context, InstallReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
                    )
                    session.commit(result.intentSender)
                }
            }.onFailure {
                Log.w(TAG, "Installazione non riuscita", it)
                current.value = UpdateState.Failed(why(it, "installazione non riuscita"))
            }
        }
        Unit
    }

    internal fun report(state: UpdateState) {
        Log.i(TAG, "Esito: $state")
        current.value = state
    }

    /** Un motivo già scritto per chi legge. */
    private class Reason(message: String) : IOException(message)

    /** Gli errori di Android sono in inglese e parlano di indirizzi: qui si dice solo cosa manca. */
    private fun why(e: Throwable, other: String): String = when {
        e is Reason -> e.message!!
        generateSequence(e) { it.cause }.any { it is ErrnoException && it.errno == OsConstants.ENOSPC } -> FULL
        e is IOException -> "rete non disponibile"
        else -> other
    }

    private fun <T> open(url: String, read: (HttpURLConnection) -> T): T {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 60_000
        try {
            if (c.responseCode != HttpURLConnection.HTTP_OK) throw Reason("il server ha risposto ${c.responseCode}")
            return read(c)
        } finally {
            c.disconnect()
        }
    }
}

class UpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        Updater.prepare(applicationContext)
        if (Updater.state.value is UpdateState.Failed) return if (runAttemptCount < 3) Result.retry() else Result.failure()
        Updater.installIfIdle(applicationContext)
        return Result.success()
    }
}
