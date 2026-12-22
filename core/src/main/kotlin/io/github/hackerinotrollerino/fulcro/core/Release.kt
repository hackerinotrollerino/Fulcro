package io.github.hackerinotrollerino.fulcro.core

import java.io.File
import java.security.MessageDigest
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class Apk(val file: String, val sha256: String)

/** Il file versione.json allegato a ogni release su GitHub. */
@Serializable
data class Release(val code: Int, val name: String, val phone: Apk, val watch: Apk? = null) {
    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        fun parse(text: String): Release? = runCatching { json.decodeFromString(serializer(), text) }.getOrNull()

        fun sha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(1 shl 16)
                while (true) { val n = input.read(buffer); if (n < 0) break; digest.update(buffer, 0, n) }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
