package io.github.hackerinotrollerino.fulcro.dati

import io.github.hackerinotrollerino.fulcro.core.AppData
import io.github.hackerinotrollerino.fulcro.core.HeartSample
import io.github.hackerinotrollerino.fulcro.core.SavedSession
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * I file dell'app, nella sua memoria privata: i dati, una traccia del battito per sessione, la sessione in corso.
 * Ce n'è uno solo per processo, così chi legge non incrocia mai chi scrive. Ogni scrittura è atomica: un'interruzione non rovina niente.
 */
class Store(private val folder: File) {
    private val main = File(folder, "fulcro.json")
    private val session = File(folder, "sessione.json")
    private val replaced = File(folder, "prima-del-ripristino.json")
    private val traces = File(folder, "tracce")

    @Synchronized fun load(): AppData {
        if (!main.exists()) return AppData()
        val text = main.readText()
        val reading = runCatching { AppData.read(text) }.getOrNull()
        val (data, beats) = (reading?.data ?: AppData()).detached()
        // Meglio partire con quello che si legge che non partire, ma il file di prima resta da parte: l'utente può esportarlo.
        val broken = reading == null || reading.lost > 0
        if (broken) File(folder, "$BROKEN${System.currentTimeMillis()}.json").writeText(text)
        beats.forEach(::saveTrace)
        if (broken || beats.isNotEmpty()) save(data)
        return data
    }

    @Synchronized fun save(data: AppData) = write(main, data.toJson())

    /** I file che non si leggevano del tutto, tenuti com'erano. */
    @Synchronized fun broken(): List<File> = folder.listFiles { f -> f.name.startsWith(BROKEN) }.orEmpty().sortedBy { it.name }

    // ---- Tracce del battito

    @Synchronized fun saveTrace(startedAt: Long, beats: List<HeartSample>) {
        if (beats.isNotEmpty()) write(File(traces, "$startedAt.json"), Json.encodeToString(samples, beats))
    }

    @Synchronized fun dropTrace(startedAt: Long) { File(traces, "$startedAt.json").delete() }

    @Synchronized fun trace(startedAt: Long): List<HeartSample> =
        runCatching { Json.decodeFromString(samples, File(traces, "$startedAt.json").readText()) }.getOrDefault(emptyList())

    // ---- Sessione in corso

    @Synchronized fun saveSession(s: SavedSession?) {
        if (s != null) write(session, s.toJson()) else session.delete()
    }

    @Synchronized fun session(): SavedSession? = if (session.exists()) SavedSession.fromJson(session.readText()) else null

    // ---- Copie

    /** Tutto in un testo solo, tracce comprese. */
    @Synchronized fun copy(data: AppData): String = data.attached(::trace).toJson()

    /** Mette [new] al posto di [old], che resta da parte finché non arriva un altro ripristino. */
    @Synchronized fun replace(old: AppData, new: AppData): AppData {
        write(replaced, copy(old))
        return install(new)
    }

    /** Da quando si può tornare ai dati di prima del ripristino, se si può. */
    val undoable: Long? get() = replaced.lastModified().takeIf { it > 0 }

    @Synchronized fun undo(): AppData = install(AppData.read(replaced.readText()).data).also { replaced.delete() }

    private fun install(new: AppData): AppData {
        val (data, beats) = new.detached()
        traces.deleteRecursively()
        beats.forEach(::saveTrace)
        save(data)
        return data
    }

    private fun write(file: File, text: String) {
        file.parentFile?.mkdirs()
        val fresh = File(file.path + ".new")
        fresh.outputStream().use { out ->
            out.write(text.encodeToByteArray())
            out.fd.sync()
        }
        Files.move(fresh.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }

    private companion object {
        const val BROKEN = "fulcro-illeggibile-"
        val samples = ListSerializer(HeartSample.serializer())
    }
}
