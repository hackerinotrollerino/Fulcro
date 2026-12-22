package io.github.hackerinotrollerino.fulcro.scena

import android.content.Context
import org.json.JSONObject

/** Inquadratura calcolata in Blender per ogni esercizio: gradi attorno al corpo, centro e raggio in metri, rotazione della stanza. */
data class Framing(val yaw: Float, val center: FloatArray, val radius: Float, val room: Float)

object Views {
    @Volatile private var cache: Map<String, Framing>? = null

    fun of(context: Context, id: String): Framing = (cache ?: load(context).also { cache = it }).getValue(id)

    private fun load(context: Context): Map<String, Framing> {
        val json = JSONObject(context.assets.open("viste.json").bufferedReader().use { it.readText() })
        return json.keys().asSequence().associateWith { id ->
            val o = json.getJSONObject(id)
            val c = o.getJSONArray("centro")
            Framing(o.getDouble("giro").toFloat(), FloatArray(3) { c.getDouble(it).toFloat() }, o.getDouble("raggio").toFloat(), o.getDouble("stanza").toFloat())
        }
    }
}
