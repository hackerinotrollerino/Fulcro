package io.github.hackerinotrollerino.fulcro.dati

import android.content.Context
import android.net.Uri
import androidx.core.content.edit
import androidx.core.net.toUri

/** Quello che riguarda questo telefono e non deve finire nelle copie: la cartella delle copie e l'ultima versione vista. */
class Local(context: Context) {
    private val prefs = context.getSharedPreferences("telefono", Context.MODE_PRIVATE)

    var folder: Uri?
        get() = prefs.getString("cartella", null)?.toUri()
        set(value) = prefs.edit { putString("cartella", value?.toString()) }

    /** Quando è riuscita l'ultima copia automatica; zero se nessuna. */
    var copiedAt: Long
        get() = prefs.getLong("copia", 0)
        set(value) = prefs.edit { putLong("copia", value) }

    var copyFailed: Boolean
        get() = prefs.getBoolean("copia_fallita", false)
        set(value) = prefs.edit { putBoolean("copia_fallita", value) }

    /** Il numero dell'ultima versione di cui sono state lette le novità; zero se mai. */
    var seen: Int
        get() = prefs.getInt("vista", 0)
        set(value) = prefs.edit { putInt("vista", value) }
}
