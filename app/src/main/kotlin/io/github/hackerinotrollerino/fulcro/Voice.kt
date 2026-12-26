package io.github.hackerinotrollerino.fulcro

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.ToneGenerator
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.util.Locale

/** Voce guida: parla in italiano sopra la musica, abbassandola solo per il tempo della frase. */
class Voice(context: Context) {
    private val manager = context.getSystemService(AudioManager::class.java)
    private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(attributes).build()
    private val tone = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 70) }.getOrNull()
    /** Più discreto dei segnali: scandisce le ripetizioni sotto la musica. */
    private val soft = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 40) }.getOrNull()
    private var ready = false
    private var closed = false
    /** Frase arrivata prima che la voce fosse pronta: la partenza non va persa. */
    private var waiting: String? = null
    private val speech: TextToSpeech = TextToSpeech(context.applicationContext) { started(it) }

    private fun started(status: Int) {
        if (closed) return
        ready = status == TextToSpeech.SUCCESS && speech.setLanguage(Locale.ITALY) >= TextToSpeech.LANG_AVAILABLE
        if (!ready) {
            Log.w("Fulcro", "Voce italiana non disponibile")
            return
        }
        speech.setAudioAttributes(attributes)
        speech.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) = Unit
            override fun onDone(id: String?) = release()
            @Deprecated("Richiesto dalla classe base") override fun onError(id: String?) = release()
        })
        waiting?.let(::say)
        waiting = null
    }

    fun say(text: String) {
        if (!ready) {
            waiting = text
            return
        }
        manager.requestAudioFocus(focus)
        speech.speak(text, TextToSpeech.QUEUE_FLUSH, null, "fulcro")
    }

    /** Ultimi tre secondi di un conto alla rovescia. */
    fun beep() { tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 110) }

    /** Il ritmo delle ripetizioni. */
    fun tick() { soft?.startTone(ToneGenerator.TONE_PROP_BEEP, 40) }

    fun quiet() {
        waiting = null
        speech.stop()
        release()
    }

    fun close() {
        closed = true
        quiet()
        speech.shutdown()
        tone?.release()
        soft?.release()
    }

    private fun release() { manager.abandonAudioFocusRequest(focus) }
}
