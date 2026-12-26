package io.github.hackerinotrollerino.fulcro.dati

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.hackerinotrollerino.fulcro.fulcro
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Una copia alla settimana in una cartella scelta dall'utente: i dati vivono solo sul telefono, e un telefono si perde. */
object Copies {
    private const val WORK = "copie"
    private const val PREFIX = "fulcro-copia-"
    private const val KEEP = 4
    private const val ACCESS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

    /** Le copie da buttare: si tengono le ultime [KEEP], e i file di altri non si toccano. */
    fun old(names: List<String>): List<String> = names.filter { it.startsWith(PREFIX) && it.endsWith(".json") }.sorted().dropLast(KEEP)

    /** Cambia cartella, o smette se [folder] è null. */
    fun choose(context: Context, folder: Uri?) {
        val local = Local(context)
        val resolver = context.contentResolver
        val before = local.folder
        if (folder != null) resolver.takePersistableUriPermission(folder, ACCESS)
        if (before != null && before != folder) runCatching { resolver.releasePersistableUriPermission(before, ACCESS) }
        local.folder = folder
        local.copiedAt = 0
        local.copyFailed = false
        val works = WorkManager.getInstance(context)
        if (folder == null) works.cancelUniqueWork(WORK)
        else works.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, PeriodicWorkRequestBuilder<CopyWorker>(7, TimeUnit.DAYS).build())
    }

    /** Scrive la copia adesso. Vero se è riuscita, o se non c'è una cartella in cui scriverla. */
    suspend fun run(context: Context): Boolean {
        val local = Local(context)
        val folder = local.folder ?: return true
        val text = context.fulcro.diary.copy()
        val done = withContext(Dispatchers.IO) { runCatching { write(context, folder, text) } }.onFailure { Log.w("Fulcro", "Copia non riuscita", it) }.isSuccess
        local.copyFailed = !done
        if (done) local.copiedAt = System.currentTimeMillis()
        return done
    }

    private fun write(context: Context, folder: Uri, text: String) {
        val resolver = context.contentResolver
        val parent = DocumentsContract.buildDocumentUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
        val name = "$PREFIX${LocalDate.now()}.json"
        val files = files(context, folder)
        val target = files[name] ?: DocumentsContract.createDocument(resolver, parent, "application/json", name) ?: throw IOException("Cartella non scrivibile")
        (resolver.openOutputStream(target, "wt") ?: throw IOException("File non scrivibile")).use { it.write(text.encodeToByteArray()) }
        for (one in old(files.keys + name)) files[one]?.let { runCatching { DocumentsContract.deleteDocument(resolver, it) } }
    }

    private fun files(context: Context, folder: Uri): Map<String, Uri> = buildMap {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
        context.contentResolver.query(children, arrayOf(Document.COLUMN_DISPLAY_NAME, Document.COLUMN_DOCUMENT_ID), null, null, null)?.use { c ->
            while (c.moveToNext()) put(c.getString(0), DocumentsContract.buildDocumentUriUsingTree(folder, c.getString(1)))
        }
    }

    private fun old(names: Set<String>) = old(names.toList())

    /** Il nome della cartella come lo vede l'utente. */
    fun name(context: Context): String? = Local(context).folder?.let { folder ->
        runCatching {
            val uri = DocumentsContract.buildDocumentUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
            context.contentResolver.query(uri, arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull() ?: "Cartella scelta"
    }
}

class CopyWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = if (Copies.run(applicationContext)) Result.success() else if (runAttemptCount < 3) Result.retry() else Result.failure()
}
