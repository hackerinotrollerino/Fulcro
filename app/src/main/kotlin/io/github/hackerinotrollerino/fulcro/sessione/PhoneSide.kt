package io.github.hackerinotrollerino.fulcro.sessione

import android.os.Build
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibratorManager
import io.github.hackerinotrollerino.fulcro.FulcroApp
import io.github.hackerinotrollerino.fulcro.Voice
import io.github.hackerinotrollerino.fulcro.core.WatchView
import io.github.hackerinotrollerino.fulcro.updates.Updater
import kotlinx.coroutines.launch

/** L'ora vera quando si parte, poi il contatore del telefono, che nessuno può spostare. */
class PhoneClock : Clock {
    private var base = 0L
    init { align() }
    override fun align() { base = System.currentTimeMillis() - SystemClock.elapsedRealtime() }
    override fun now() = base + SystemClock.elapsedRealtime()
}

/** Voce, vibrazione, orologio e notifica veri. */
class PhoneSide(private val app: FulcroApp) : Outside {
    private val vibrator = app.getSystemService(VibratorManager::class.java).defaultVibrator
    private var voice: Voice? = null

    override fun open(voice: Boolean) {
        Updater.busy = true
        voice(voice)
        app.link.listen()
        app.scope.launch {
            app.link.find()
            app.workout.greet()
            app.link.openOnWatch()
        }
    }

    override fun voice(on: Boolean) {
        if (on && voice == null) voice = Voice(app)
        else if (!on) { voice?.close(); voice = null }
    }

    override fun say(text: String) { voice?.say(text) }
    override fun beep() { voice?.beep() }
    override fun tick() { voice?.tick() }
    override fun quiet() { voice?.quiet() }

    override fun buzz(times: Int, alarm: Boolean) {
        val pattern = LongArray(times * 2) { if (it % 2 == 0) 120 else 180 }
        val effect = VibrationEffect.createWaveform(pattern, -1)
        // Marcata come allarme passa anche con "Non disturbare".
        if (Build.VERSION.SDK_INT >= 33) vibrator.vibrate(effect, VibrationAttributes.createForUsage(if (alarm) VibrationAttributes.USAGE_ALARM else VibrationAttributes.USAGE_MEDIA))
        else vibrator.vibrate(effect)
    }

    override fun show(view: WatchView, counting: Boolean) = SessionService.show(app, view, counting)
    override fun send(view: WatchView) { app.scope.launch { app.link.send(view) } }

    override fun finished() {
        SessionService.stop()
        Updater.busy = false
        app.sendSessions()
    }

    override fun close() {
        SessionService.stop()
        app.link.stop()
        voice(false)
        Updater.busy = false
    }
}
