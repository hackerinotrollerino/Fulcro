package io.github.hackerinotrollerino.fulcro.dati

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import io.github.hackerinotrollerino.fulcro.core.AppData
import java.io.File
import java.io.IOException

/** Un solo file nella memoria privata dell'app. La scrittura è atomica: un'interruzione non lo rovina. */
class Store(private val context: Context) {
    private val path = File(context.filesDir, "fulcro.json")
    private val file = AtomicFile(path)

    fun load(): AppData {
        if (!path.exists()) return AppData()
        val text = file.readFully().decodeToString()
        return runCatching { AppData.fromJson(text) }.getOrElse {
            // Meglio ripartire vuoti che non partire, ma senza buttare via niente.
            path.copyTo(File(context.filesDir, "fulcro-illeggibile-${System.currentTimeMillis()}.json"))
            AppData()
        }
    }

    @Synchronized fun save(data: AppData) {
        val out = file.startWrite()
        try {
            out.write(data.toJson().encodeToByteArray())
            file.finishWrite(out)
        } catch (e: IOException) {
            file.failWrite(out)
            throw e
        }
    }

    fun export(data: AppData, to: Uri) {
        val out = context.contentResolver.openOutputStream(to, "wt") ?: throw IOException("File non scrivibile")
        out.use { it.write(data.toJson().encodeToByteArray()) }
    }

    fun import(from: Uri): AppData {
        val input = context.contentResolver.openInputStream(from) ?: throw IOException("File non leggibile")
        return AppData.fromJson(input.use { it.readBytes().decodeToString() })
    }
}
