package io.github.hackerinotrollerino.fulcro.scena

import android.content.Context
import android.opengl.Matrix
import com.google.android.filament.Engine
import com.google.android.filament.gltfio.FilamentAsset
import io.github.hackerinotrollerino.fulcro.core.Plate
import io.github.hackerinotrollerino.fulcro.core.Side
import kotlin.math.abs
import kotlin.math.sqrt
import org.json.JSONObject

/** Sa dove sta ogni muscolo in questo momento e se il resto del corpo lo copre. Va creato prima di muovere il robot. */
class Body(context: Context, private val asset: FilamentAsset, engine: Engine) {
    private val transforms = engine.transformManager

    /** Un osso: la posa di partenza rovesciata e, a ogni [refresh], come si è spostato da lì. */
    private inner class Bone(name: String) {
        private val entity = asset.getFirstEntityByName(name)
        val rest = read(FloatArray(16))
        private val back = FloatArray(16).also { Matrix.invertM(it, 0, rest, 0) }
        private val world = FloatArray(16)
        val moved = FloatArray(16)
        fun refresh() = Matrix.multiplyMM(moved, 0, read(world), 0, back, 0)

        /** Il numero dell'istanza può cambiare quando il motore aggiunge o toglie oggetti: va chiesto ogni volta. */
        private fun read(into: FloatArray) = into.also { transforms.getWorldTransform(transforms.getInstance(entity), it) }
    }

    private val bones = HashMap<String, Bone>()
    private fun bone(name: String) = bones.getOrPut(name) { Bone(name) }

    /** [middle]: il centro del muscolo, da preferire finché si vede. */
    private class Spot(val bones: List<Pair<Bone, Float>>, val point: FloatArray, val normal: FloatArray, val part: String, val middle: Boolean = false, val side: Side? = null) {
        val at = FloatArray(4)
        val out = FloatArray(4)
        fun refresh() { blend(point, at); blend(normal, out) }

        private val one = FloatArray(4)
        private fun blend(v: FloatArray, into: FloatArray) {
            into.fill(0f)
            for ((b, w) in bones) { Matrix.multiplyMV(one, 0, b.moved, 0, v, 0); for (i in 0..2) into[i] += one[i] * w }
        }
    }

    private val spots: Map<Plate, List<Spot>> = run {
        val json = JSONObject(context.assets.open("piastre.json").bufferedReader().use { it.readText() })
        fun floats(o: JSONObject, key: String, last: Float) = o.getJSONArray(key).let { a -> FloatArray(4) { if (it < 3) a.getDouble(it).toFloat() else last } }
        fun other(bone: String) = when { bone.endsWith("_l") -> bone.dropLast(1) + "r"; else -> bone }
        Plate.entries.associateWith { plate ->
            plate.pieces.flatMap { piece -> json.getJSONObject(piece).getJSONArray("punti").let { a -> List(a.length()) { it to a.getJSONObject(it) } } }.flatMap { (i, o) ->
                val w = o.getJSONObject("ossa").let { b -> b.keys().asSequence().map { it to b.getDouble(it).toFloat() }.toList() }
                val main = w.maxBy { it.second }.first
                val p = floats(o, "punto", 1f)
                val n = floats(o, "normale", 0f)
                listOf(
                    Spot(w.map { (b, x) -> bone(b) to x }, p, n, part(main), i == 0, Side.SINISTRA),
                    Spot(w.map { (b, x) -> bone(other(b)) to x }, p.clone().also { it[0] = -it[0] }, n.clone().also { it[0] = -it[0] }, part(other(main)), i == 0, Side.DESTRA),
                )
            }
        }
    }

    /** Un tratto del corpo come una capsula fra due punti attaccati alle ossa. */
    private class Tube(val a: Spot, val b: Spot, val radius: Float, val part: String)

    private val tubes = buildList {
        fun joint(name: String) = bone(name).rest.let { floatArrayOf(it[12], it[13], it[14], 1f) }
        fun spot(name: String, p: FloatArray) = Spot(listOf(bone(name) to 1f), p, FloatArray(4), "")
        fun tube(from: String, to: String, r: Float) = add(Tube(spot(from, joint(from)), spot(to, joint(to)), r, part(from)))
        for (s in listOf("_l", "_r")) {
            // La spalla è più grossa del braccio.
            tube("upperarm$s", "upperarm$s", 0.072f)
            tube("upperarm$s", "lowerarm$s", 0.048f); tube("lowerarm$s", "hand$s", 0.042f); tube("hand$s", "middle_02$s", 0.035f)
            tube("thigh$s", "calf$s", 0.078f)
            // In alto la coscia è più grossa.
            val hip = joint("thigh$s"); val knee = joint("calf$s")
            add(Tube(spot("thigh$s", FloatArray(4) { hip[it] + (knee[it] - hip[it]) * 0.12f }), spot("thigh$s", FloatArray(4) { hip[it] + (knee[it] - hip[it]) * 0.5f }), 0.092f, part("thigh$s")))
            tube("calf$s", "foot$s", 0.055f); tube("foot$s", "ball$s", 0.045f)
            val x = if (s == "_l") 0.065f else -0.065f
            add(Tube(spot("spine_03", floatArrayOf(x, 1.40f, 0.02f, 1f)), spot("spine_01", floatArrayOf(x, 1.10f, 0.03f, 1f)), 0.105f, TRUNK))
            add(Tube(spot("spine_01", floatArrayOf(x, 1.10f, 0.03f, 1f)), spot("pelvis", floatArrayOf(x, 0.95f, 0f, 1f)), 0.105f, TRUNK))
        }
        add(Tube(spot("neck_01", floatArrayOf(0f, 1.50f, 0.01f, 1f)), spot("head", floatArrayOf(0f, 1.60f, 0.03f, 1f)), 0.055f, TRUNK))
        add(Tube(spot("head", floatArrayOf(0f, 1.655f, 0.055f, 1f)), spot("head", floatArrayOf(0f, 1.705f, 0.045f, 1f)), 0.095f, "head"))
    }

    /** Il centro del piano del tavolo. */
    private val table = Spot(listOf(bone("tavolo") to 1f), floatArrayOf(0f, 0.722f, 0f, 1f), FloatArray(4), "")

    /** Legge dove sono finiti il corpo e questi muscoli dopo aver mosso il robot. */
    fun refresh(plates: Set<Plate>) {
        for (b in bones.values) b.refresh()
        for (p in plates) for (s in spots.getValue(p)) s.refresh()
        for (t in tubes) { t.a.refresh(); t.b.refresh() }
        table.refresh()
    }

    /** I tratti del corpo: due estremi e il raggio, in metri. */
    fun tubes(): List<Triple<FloatArray, FloatArray, Float>> = tubes.map { Triple(it.a.at, it.b.at, it.radius) }

    /** Quanto si vede un punto da quella direzione: da 1, di fronte, a 0; negativo se è girato via o coperto. */
    private fun sight(s: Spot, d: FloatArray): Float {
        val facing = s.out[0] * d[0] + s.out[1] * d[1] + s.out[2] * d[2]
        if (facing < if (s.middle) 0.15f else 0.35f) return facing - 1.5f
        if (behindTop(s.at, d)) return facing - 3f
        return if (tubes.any { it.part != s.part && hides(it, s.at, d) }) facing - 3f else if (s.middle) (facing + 0.35f).coerceAtMost(1f) else facing * 0.6f
    }

    /** Il punto che si vede meglio fra quelli di [plates], con quanto si vede. [toward]: verso chi guarda. [sides]: i muscoli che contano da un lato solo. */
    fun best(plates: Set<Plate>, toward: FloatArray, sides: Map<Plate, Side>): Pair<FloatArray, Float> {
        var spot = spots.getValue(plates.first()).first()
        var top = -9f
        for (p in plates) for (s in spots.getValue(p)) if (sides[p] == null || sides[p] == s.side) sight(s, toward).let { if (it > top) { top = it; spot = s } }
        return spot.at to top
    }

    /** Sotto il piano del tavolo rispetto a chi guarda. Negli altri esercizi il tavolo è lontano e non copre niente. */
    private fun behindTop(p: FloatArray, d: FloatArray): Boolean {
        val top = table.at
        if (p[1] >= top[1] || d[1] <= 1e-3f) return false
        val k = (top[1] - p[1]) / d[1]
        return abs(p[0] + d[0] * k - top[0]) < TABLE_WIDE / 2 && abs(p[2] + d[2] * k - top[2]) < TABLE_DEEP / 2
    }

    private fun hides(t: Tube, p: FloatArray, d: FloatArray): Boolean {
        // Distanza minima fra la semiretta che parte dal muscolo e l'asse della capsula.
        val ux = t.b.at[0] - t.a.at[0]; val uy = t.b.at[1] - t.a.at[1]; val uz = t.b.at[2] - t.a.at[2]
        val wx = p[0] - t.a.at[0]; val wy = p[1] - t.a.at[1]; val wz = p[2] - t.a.at[2]
        val uu = ux * ux + uy * uy + uz * uz + 1e-9f
        val ud = ux * d[0] + uy * d[1] + uz * d[2]
        val uw = ux * wx + uy * wy + uz * wz
        val dw = d[0] * wx + d[1] * wy + d[2] * wz
        fun gap(k: Float, along: Float): Float {
            val x = wx + d[0] * along - ux * k; val y = wy + d[1] * along - uy * k; val z = wz + d[2] * along - uz * k
            return sqrt(x * x + y * y + z * z)
        }
        // Dove il punto tocca il tratto conta da che parte sta: davanti lo copre, di fianco o dietro è solo la sua articolazione.
        val near = (uw / uu).coerceIn(0f, 1f)
        if (gap(near, 0f) < t.radius + 0.012f) return ud * near - dw > t.radius * 0.45f
        val under = uu - ud * ud
        var k = if (under > 1e-6f) ((uw - ud * dw) / under).coerceIn(0f, 1f) else 0f
        val along = (ud * k - dw).coerceAtLeast(0f)
        k = ((uw + ud * along) / uu).coerceIn(0f, 1f)
        return gap(k, along) < t.radius
    }

    private companion object {
        const val TRUNK = "trunk"
        const val TABLE_WIDE = 1.35f
        const val TABLE_DEEP = 0.72f
        fun part(bone: String) = if (listOf("pelvis", "spine", "clavicle", "neck", "respiro").any(bone::startsWith)) TRUNK else bone
    }
}
