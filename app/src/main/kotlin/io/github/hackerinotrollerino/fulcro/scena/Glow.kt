package io.github.hackerinotrollerino.fulcro.scena

import android.content.Context
import android.graphics.Color
import androidx.core.graphics.ColorUtils
import com.google.android.filament.MaterialInstance
import io.github.hackerinotrollerino.fulcro.core.Anatomy
import io.github.hackerinotrollerino.fulcro.core.Exercise
import io.github.hackerinotrollerino.fulcro.core.Muscle
import io.github.hackerinotrollerino.fulcro.core.Part
import io.github.hackerinotrollerino.fulcro.core.Plate
import io.github.hackerinotrollerino.fulcro.core.Side
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import org.json.JSONObject

/** Accende le piastre del robot sopra i muscoli che lavorano. Da accese mostrano anche la direzione delle fibre. */
class Glow(context: Context, materials: Array<MaterialInstance>) {
    /** Rosso, verde, blu, ruvidità, luce propria, rilievo delle fibre. */
    private class Piece(val skin: MaterialInstance, val rest: FloatArray, val now: FloatArray = rest.copyOf(), var goal: FloatArray = rest)

    private val pieces: Map<String, Piece> = run {
        val json = JSONObject(context.assets.open("piastre.json").bufferedReader().use { it.readText() })
        materials.filter { json.has(it.name.removeSuffix(RIGHT)) }.associate { skin ->
            val c = json.getJSONObject(skin.name.removeSuffix(RIGHT)).getJSONArray("colore")
            skin.name to Piece(skin, FloatArray(6) { if (it < 4) c.getDouble(it).toFloat() else 0f })
        }
    }

    /** [now]: senza dissolvenza, quando si cambia esercizio. */
    fun aim(tints: Map<Plate, Int>, sides: Map<Plate, Side>, now: Boolean) {
        val colors = buildMap {
            for ((plate, tint) in tints) for (piece in plate.pieces) {
                if (sides[plate] != Side.DESTRA) put(piece, tint)
                if (sides[plate] != Side.SINISTRA) put(piece + RIGHT, tint)
            }
        }
        for ((name, p) in pieces) {
            p.goal = colors[name]?.let { c ->
                val a = Color.alpha(c) / 255f
                val (r, g, b) = listOf(Color.red(c), Color.green(c), Color.blue(c)).map(::linear)
                floatArrayOf(p.rest[0] + (r - p.rest[0]) * a, p.rest[1] + (g - p.rest[1]) * a, p.rest[2] + (b - p.rest[2]) * a, 0.42f, GLOW * a, 1f)
            } ?: p.rest
            if (now) p.goal.copyInto(p.now)
            paint(p)
        }
    }

    /** Un passo della dissolvenza. Vero finché non è finita. */
    fun step(seconds: Float): Boolean {
        val k = 1 - exp(-6f * seconds)
        var busy = false
        for (p in pieces.values) {
            if (p.now.indices.all { abs(p.now[it] - p.goal[it]) < 0.002f }) continue
            for (i in p.now.indices) p.now[i] += (p.goal[i] - p.now[i]) * k
            paint(p)
            busy = true
        }
        return busy
    }

    private fun paint(p: Piece) = with(p.skin) {
        val v = p.now
        setParameter("baseColorFactor", v[0], v[1], v[2], 1f)
        setParameter("roughnessFactor", v[3])
        setParameter("emissiveFactor", v[0] * v[4], v[1] * v[4], v[2] * v[4])
        setParameter("normalScale", v[5])
    }

    companion object {
        private const val GLOW = 0.32f
        private const val RIGHT = "_R"

        val WORKS = Color.rgb(255, 92, 20)
        val HELPS = Color.rgb(255, 176, 64)
        val STRETCHES = Color.rgb(38, 198, 190)

        fun of(part: Part): Int = when (part) { Part.LAVORA -> WORKS; Part.AIUTA -> HELPS; Part.ALLUNGA -> STRETCHES }

        /** [only]: accende solo questi muscoli. */
        fun of(exercise: Exercise, only: Set<Plate>? = null): Map<Plate, Int> =
            Anatomy.of(exercise.id).run { all.filter { only == null || it in only }.associateWith { of(part(it)) } }

        /** Dal giallo tenue all'arancio pieno, secondo quanto ha lavorato ogni distretto. */
        fun of(load: Map<Muscle, Double>): Map<Plate, Int> = Plate.entries.mapNotNull { p ->
            load[p.group]?.let { p to ColorUtils.blendARGB(Color.argb(150, 255, 206, 120), WORKS, it.toFloat()) }
        }.toMap()

        fun linear(channel: Int): Float = (channel / 255f).let { if (it <= 0.04045f) it / 12.92f else ((it + 0.055f) / 1.055f).pow(2.4f) }
    }
}
