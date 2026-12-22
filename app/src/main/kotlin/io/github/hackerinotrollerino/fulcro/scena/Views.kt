package io.github.hackerinotrollerino.fulcro.scena

import android.content.Context
import org.json.JSONObject

/** Inquadratura calcolata in Blender per ogni esercizio: gradi attorno al corpo, centro, raggio in pianta e mezza altezza in metri, rotazione della stanza, istante più riconoscibile. */
class Framing(val yaw: Float, val center: FloatArray, val wide: Float, val tall: Float, val room: Float, val pose: Float)

object Views {
    @Volatile private var cache: Map<String, Framing>? = null

    fun of(context: Context, id: String): Framing = (cache ?: load(context).also { cache = it }).getValue(id)

    private fun load(context: Context): Map<String, Framing> {
        val json = JSONObject(context.assets.open("viste.json").bufferedReader().use { it.readText() })
        return json.keys().asSequence().associateWith { id ->
            val o = json.getJSONObject(id)
            val c = o.getJSONArray("centro")
            Framing(o.getDouble("giro").toFloat(), FloatArray(3) { c.getDouble(it).toFloat() }, o.getDouble("largo").toFloat(), o.getDouble("alto").toFloat(), o.getDouble("stanza").toFloat(), o.getDouble("posa").toFloat())
        }
    }
}
