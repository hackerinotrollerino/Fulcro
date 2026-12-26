package io.github.hackerinotrollerino.fulcro.schermo

import android.content.Intent
import android.os.Bundle
import android.os.PowerManager
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import io.github.hackerinotrollerino.fulcro.MainActivity
import io.github.hackerinotrollerino.fulcro.avvisi.Nudges
import io.github.hackerinotrollerino.fulcro.core.InsteadKind
import io.github.hackerinotrollerino.fulcro.core.Reminders
import io.github.hackerinotrollerino.fulcro.core.Scroll
import io.github.hackerinotrollerino.fulcro.core.ScrollReason
import io.github.hackerinotrollerino.fulcro.core.scrollIn
import io.github.hackerinotrollerino.fulcro.core.scrollLeft
import io.github.hackerinotrollerino.fulcro.fulcro
import io.github.hackerinotrollerino.fulcro.ui.FulcroTheme
import io.github.hackerinotrollerino.fulcro.ui.PauseScreen
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** La pausa davanti a Instagram. Sta in un'attività a parte: Instagram sotto si ferma, e il suo tempo non corre. */
class PauseActivity : ComponentActivity() {
    private var decided = false
    /** La pausa torna perché i minuti scelti sono finiti: uscire adesso non è un'apertura evitata. */
    private val again get() = intent.getBooleanExtra(AGAIN, false)
    /** Quanto dura il respiro; manca finché non si sa quanto è stato usato oggi. */
    private var wait by mutableStateOf<Int?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val diary = fulcro.diary
        checkNotNull(diary.data)
        val instead = Scroll.instead(diary.data, LocalDateTime.now())
        onBackPressedDispatcher.addCallback(this) { leave() }
        lifecycleScope.launch {
            // La lettura va avanti per conto suo: se è lenta, il respiro parte con quello che si sa già.
            val reading = fulcro.scope.launch { fulcro.collectScroll() }
            withTimeoutOrNull(READING) { reading.join() }
            wait = Scroll.wait(diary.data, LocalDateTime.now())
        }
        setContent { FulcroTheme { PauseScreen(diary.data, LocalDate.now(), again, wait, instead, ::leave, { turn(instead.kind) }, ::enter) } }
    }

    /** Instagram è passato davanti alla pausa, per esempio da una sua notifica: il respiro ricomincia. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (!again) setIntent(intent)
        recreate()
    }

    override fun onResume() {
        super.onResume()
        shown = true
    }

    // Non in onStop: arriva tardi, e intanto Instagram sarebbe già davanti senza che nessuno se ne accorga.
    override fun onPause() {
        super.onPause()
        shown = false
    }

    override fun onStop() {
        super.onStop()
        if (decided || isChangingConfigurations) return
        // Chi se ne va da solo ha lasciato stare; se si è spento lo schermo non si sa, e alla riaccensione si richiede.
        if (getSystemService(PowerManager::class.java).isInteractive) left()
        decided = true
        finishAndRemoveTask()
    }

    private fun left() { if (!again) fulcro.diary.update { it.scrollLeft(LocalDate.now()) } }

    private fun leave() = go(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    /** Quello che si fa al posto di scorrere, se Fulcro lo può aprire. */
    private fun turn(kind: InsteadKind) {
        val inside = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        when (kind) {
            InsteadKind.ALLENATI -> go(Intent().setClassName(this, Nudges.ENTRANCE).addFlags(inside).putExtra(Nudges.MINUTES, Reminders.SHORT_MINUTES))
            InsteadKind.BEVI -> go(Intent(this, MainActivity::class.java).addFlags(inside).putExtra(MainActivity.ACQUA, true))
            InsteadKind.PELLE -> go(Intent(this, MainActivity::class.java).addFlags(inside).putExtra(MainActivity.PELLE, true))
            InsteadKind.DORMI, InsteadKind.ALTRO -> leave()
        }
    }

    private fun go(to: Intent) {
        if (decided) return
        decided = true
        left()
        Gate.leaving()
        // Prima si apre l'altra schermata e poi si chiude questa: al contrario ricomparirebbe Instagram.
        startActivity(to)
        finishAndRemoveTask()
    }

    private fun enter(reason: ScrollReason) {
        if (decided) return
        decided = true
        val today = LocalDate.now()
        Gate.open(this, Scroll.minutes(fulcro.diary.data, today, reason))
        if (!again) fulcro.diary.update { it.scrollIn(today, reason) }
        ScrollGuard.armed()
        finishAndRemoveTask()
    }

    companion object {
        const val AGAIN = "ancora"
        private const val READING = 800L
        /** Vero mentre la pausa è in primo piano. */
        @Volatile var shown = false
            private set
    }
}
