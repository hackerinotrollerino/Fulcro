package io.github.hackerinotrollerino.fulcro.schermo

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import androidx.core.content.edit
import io.github.hackerinotrollerino.fulcro.fulcro

/** Fino a quando si può stare dentro senza un'altra pausa. */
object Gate {
    private const val LONGEST = 15 * 60_000L
    /** Tornando alla schermata iniziale Instagram può ricomparire per un istante: non è una nuova apertura. */
    private const val LEAVING = 1_500L
    private var mute = 0L

    private fun prefs(context: Context) = context.getSharedPreferences("instagram", Context.MODE_PRIVATE)

    /** Un'ora troppo lontana vuol dire che l'orologio di sistema è tornato indietro: non deve aprire la porta fino ad allora. */
    fun until(context: Context, now: Long = System.currentTimeMillis()): Long = prefs(context).getLong("fino", 0).takeIf { it <= now + LONGEST } ?: 0
    fun open(context: Context, minutes: Int) = prefs(context).edit(commit = true) { putLong("fino", System.currentTimeMillis() + minutes * 60_000L) }

    internal fun leaving() { mute = System.currentTimeMillis() + LEAVING }
    internal val quiet get() = System.currentTimeMillis().let { it < mute && mute - it <= LEAVING }

    /** L'utente ha acceso il servizio nelle impostazioni di accessibilità. */
    fun ready(context: Context): Boolean = context.getSystemService(AccessibilityManager::class.java).getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        .any { it.resolveInfo.serviceInfo.run { packageName == context.packageName && name == ScrollGuard::class.java.name } }
}

/**
 * Si accorge che si apre Instagram e mostra la pausa. Android gli passa solo i cambi di schermata di Instagram,
 * e non gli lascia leggere cosa c'è scritto: vedi res/xml/guardia.xml.
 */
class ScrollGuard : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private val back = Runnable(::expired)
    private var asked = 0L

    override fun onServiceConnected() { on = this; arm() }
    override fun onInterrupt() = Unit
    override fun onDestroy() {
        handler.removeCallbacks(back)
        if (on === this) on = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || event.packageName?.toString() !in Usage.APPS) return
        val now = System.currentTimeMillis()
        // Un evento arrivato mentre la pausa sta comparendo non ne apre un'altra.
        if (!watching() || PauseActivity.shown || Gate.quiet || now - asked in 0..COMING || calling()) return
        if (now < Gate.until(this, now)) arm() else ask(false)
    }

    private fun watching() = fulcro.diary.data.scroll.gate

    /** Una videochiamata non si interrompe. */
    private fun calling() = getSystemService(AudioManager::class.java).mode != AudioManager.MODE_NORMAL

    /** Prepara il ritorno della pausa, per quando finiscono i minuti scelti. */
    private fun arm() {
        handler.removeCallbacks(back)
        val now = System.currentTimeMillis()
        val until = Gate.until(this, now)
        if (until > now) handler.postDelayed(back, until - now + 200)
    }

    private fun expired() {
        if (!watching() || PauseActivity.shown || System.currentTimeMillis() < Gate.until(this)) return
        if (calling()) handler.postDelayed(back, 60_000) else if (Usage.inside(this)) ask(true)
    }

    private fun ask(again: Boolean) {
        asked = System.currentTimeMillis()
        runCatching { startActivity(Intent(this, PauseActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION).putExtra(PauseActivity.AGAIN, again)) }
            .onFailure { Log.e("Instagram", "Pausa non mostrata", it) }
    }

    companion object {
        private const val COMING = 1_500L
        private var on: ScrollGuard? = null

        /** I minuti sono cambiati: si rimette il conto alla rovescia. */
        internal fun armed() { on?.arm() }
    }
}
