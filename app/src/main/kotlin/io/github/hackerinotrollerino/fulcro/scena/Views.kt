package io.github.hackerinotrollerino.fulcro.scena

import android.content.Context
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan
import org.json.JSONObject

/** Inquadratura calcolata in Blender per ogni esercizio: gradi attorno al corpo, centro, raggio in pianta e mezza altezza in metri, istante più riconoscibile. */
class Framing(val yaw: Float, val center: FloatArray, val wide: Float, val tall: Float, val pose: Float) {
    /**
     * A che distanza sta la camera perché ci stia tutto il movimento. [aspect]: larghezza su altezza. [free]: la parte di altezza non coperta dai comandi.
     * Misurata sulla vista iniziale: inclinando la camera il corpo non si allontana.
     */
    fun reach(aspect: Float, free: Float, pitch: Float = PITCH): Float {
        val p = Math.toRadians(pitch.toDouble())
        // Chi si alza di solito non è anche disteso: della larghezza conta solo una parte.
        val high = tall * cos(p).toFloat() + wide * sin(p).toFloat() * 0.5f
        return maxOf(wide / (HALF * aspect), high * 1.08f / (HALF * free)) + wide * 0.4f
    }

    companion object {
        /** Angolo di vista verticale, in gradi. */
        const val FOV = 32f
        val HALF = tan(Math.toRadians(FOV / 2.0)).toFloat()
        /** Da quanto in alto si guarda all'inizio. */
        const val PITCH = 14f
        /** Le miniature sono scattate un filo più da vicino. */
        const val THUMB_ZOOM = 0.97f
    }
}

object Views {
    @Volatile private var cache: Map<String, Framing>? = null

    fun of(context: Context, id: String): Framing = (cache ?: load(context).also { cache = it }).getValue(id)

    private fun load(context: Context): Map<String, Framing> {
        val json = JSONObject(context.assets.open("viste.json").bufferedReader().use { it.readText() })
        return json.keys().asSequence().associateWith { id ->
            val o = json.getJSONObject(id)
            val c = o.getJSONArray("centro")
            Framing(o.getDouble("giro").toFloat(), FloatArray(3) { c.getDouble(it).toFloat() }, o.getDouble("largo").toFloat(), o.getDouble("alto").toFloat(), o.getDouble("posa").toFloat())
        }
    }
}
