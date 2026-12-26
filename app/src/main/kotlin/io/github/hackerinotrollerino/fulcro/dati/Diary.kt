package io.github.hackerinotrollerino.fulcro.dati

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.hackerinotrollerino.fulcro.core.AppData
import io.github.hackerinotrollerino.fulcro.core.HeartSample
import io.github.hackerinotrollerino.fulcro.core.SavedSession
import io.github.hackerinotrollerino.fulcro.core.SessionRecord
import io.github.hackerinotrollerino.fulcro.core.SetRecord
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** I dati dell'app, uno solo per tutto il processo: schermate, sessione, promemoria e copie leggono da qui. Si cambia solo dal thread principale. */
class Diary(
    private val store: Store,
    /** I salvataggi, uno alla volta. Sopravvive alle schermate: nessuno resta a metà. */
    private val writes: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1)),
    private val onChange: (old: AppData, new: AppData) -> Unit = { _, _ -> },
) {
    var data by mutableStateOf(store.load())
        private set
    /** File che non si leggevano del tutto: l'utente può esportarli. */
    var broken by mutableStateOf(store.broken())
        private set
    /** L'ultimo salvataggio non è riuscito: finché non riesce, chiudere l'app fa perdere qualcosa. */
    var failed by mutableStateOf(false)
        private set
    /** Da quando si può tornare ai dati di prima di un ripristino. */
    var undoable by mutableStateOf(store.undoable)
        private set

    fun update(change: (AppData) -> AppData) {
        val old = data
        val next = change(old)
        data = next
        onChange(old, next)
        write { store.save(next) }
    }

    /** Aspetta che quello scritto finora sia su disco. Falso se non ci è arrivato. */
    suspend fun settled(): Boolean = writes.async { !failed }.await()

    fun retry() = data.let { d -> write { store.save(d) } }

    private fun write(job: () -> Unit) {
        writes.launch {
            runCatching(job).onFailure { Log.e(TAG, "Salvataggio non riuscito", it) }.let { failed = it.isFailure }
        }
    }

    /** Una sessione finita: [history] è il diario con dentro le sue serie. */
    fun add(record: SessionRecord, history: List<SetRecord>) {
        write { store.saveTrace(record.startedAt, record.heart) }
        update { it.copy(history = history, sessions = it.sessions + record.copy(heart = emptyList())) }
    }

    /** Una sessione tolta, con il suo battito e le sue serie: basta per rimetterla dov'era. */
    class Erased(val session: SessionRecord, val sets: List<SetRecord>)

    /** Cancella una sessione e tutto quello che le appartiene, subito: il ripensamento vive solo in memoria. */
    suspend fun erase(s: SessionRecord): Erased {
        val out = Erased(s.copy(heart = trace(s.startedAt)), data.setsOf(s))
        update { it.without(s) }
        write { store.dropTrace(s.startedAt) }
        return out
    }

    fun unerase(e: Erased) {
        write { store.saveTrace(e.session.startedAt, e.session.heart) }
        // Da Connessione Salute è già stata tolta: va riscritta.
        update { it.with(e.session.copy(heart = emptyList(), unsent = true), e.sets) }
    }

    fun keep(session: SavedSession?) = write { store.saveSession(session) }
    fun session(): SavedSession? = store.session()

    suspend fun trace(startedAt: Long): List<HeartSample> = withContext(Dispatchers.IO) { store.trace(startedAt) }
    suspend fun copy(): String = data.let { d -> withContext(Dispatchers.IO) { store.copy(d) } }

    suspend fun replace(new: AppData) = swap { store.replace(it, new) }
    suspend fun undo() = swap { store.undo() }

    private suspend fun swap(job: (AppData) -> AppData) {
        val old = data
        val next = writes.async { job(old) }.await()
        data = next
        undoable = store.undoable
        onChange(old, next)
    }

    suspend fun forget(file: File) {
        withContext(Dispatchers.IO) { file.delete() }
        broken = store.broken()
    }

    private companion object { const val TAG = "Fulcro" }
}
