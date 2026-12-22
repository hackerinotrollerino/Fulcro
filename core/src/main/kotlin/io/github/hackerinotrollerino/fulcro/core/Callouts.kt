package io.github.hackerinotrollerino.fulcro.core

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** Rettangolo sullo schermo. */
data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    fun meets(o: Box, gap: Float = 0f) = left < o.right + gap && right > o.left - gap && top < o.bottom + gap && bottom > o.top - gap

    /** Dove la linea che viene da ([x], [y]) tocca il bordo: a metà di un lato, oppure sopra o sotto. */
    fun attach(x: Float, y: Float): Pair<Float, Float> {
        val inset = min(12f, (right - left) / 4)
        return if (x < left) left to (top + bottom) / 2 else if (x > right) right to (top + bottom) / 2
        else x.coerceIn(left + inset, right - inset) to if (y < top) top else bottom
    }
}

/** Un tratto del corpo sullo schermo: un segmento con il suo spessore. */
class Limb(val x0: Float, val y0: Float, val x1: Float, val y1: Float, val radius: Float) {
    fun covers(b: Box, gap: Float): Boolean {
        // Il punto del segmento più vicino al centro del riquadro, poi la distanza vera dal riquadro.
        val cx = (b.left + b.right) / 2
        val cy = (b.top + b.bottom) / 2
        val dx = x1 - x0
        val dy = y1 - y0
        val length = dx * dx + dy * dy
        val steps = 1 + (hypot(dx, dy) / max(8f, b.bottom - b.top)).toInt()
        for (i in -1..steps) {
            val t = if (i < 0) (if (length > 0f) (((cx - x0) * dx + (cy - y0) * dy) / length).coerceIn(0f, 1f) else 0f) else i.toFloat() / steps
            val px = x0 + dx * t
            val py = y0 + dy * t
            if (hypot(px - px.coerceIn(b.left, b.right), py - py.coerceIn(b.top, b.bottom)) < radius + gap) return true
        }
        return false
    }
}

/** Sistema i nomi dei muscoli attorno al corpo: vicini al loro punto, senza coprirlo, senza toccarsi e senza incrociare le linee. */
object Callouts {
    /** [x], [y]: il punto da indicare. */
    class Label(val x: Float, val y: Float, val width: Float, val height: Float)

    private class Option(val box: Box, val cost: Float, val x: Float, val y: Float)

    fun place(labels: List<Label>, limbs: List<Limb>, taken: List<Box>, area: Box, gap: Float): List<Box> {
        val options = labels.map { l -> options(l, limbs, taken, area, gap) }
        val chosen = arrayOfNulls<Option>(labels.size)
        // Il primo giro mette le etichette una alla volta, gli altri le spostano se adesso c'è di meglio.
        repeat(4) {
            for (i in labels.indices) chosen[i] = options[i].minBy { o -> o.cost + labels.indices.sumOf { j -> chosen[j].takeIf { j != i }?.let { clash(labels[i], o, labels[j], it, gap) } ?: 0.0 }.toFloat() }
        }
        return chosen.map { it!!.box }
    }

    private fun options(l: Label, limbs: List<Limb>, taken: List<Box>, area: Box, gap: Float): List<Option> {
        val spanX = max(0f, area.right - area.left - l.width)
        val spanY = max(0f, area.bottom - area.top - l.height)
        val nx = (spanX / gap).toInt()
        val ny = (spanY / gap).toInt()
        return buildList {
            for (i in 0..nx) for (j in 0..ny) {
                val left = area.left + if (nx > 0) spanX * i / nx else 0f
                val top = area.top + if (ny > 0) spanY * j / ny else 0f
                val box = Box(left, top, left + l.width, top + l.height)
                val (x, y) = box.attach(l.x, l.y)
                var cost = hypot(x - l.x, y - l.y)
                if (i != 0 && i != nx) cost += gap  // a parità, contro il margine: le etichette restano incolonnate
                if (limbs.any { it.covers(box, gap / 2) }) cost += BODY * gap
                if (taken.any { it.meets(box, gap / 2) }) cost += TAKEN * gap
                add(Option(box, cost, x, y))
            }
        }.sortedBy { it.cost }.take(KEPT)
    }

    private fun clash(a: Label, o: Option, b: Label, p: Option, gap: Float): Double {
        var cost = 0f
        if (o.box.meets(p.box, gap / 2)) cost += TAKEN
        if (crosses(a.x, a.y, o.x, o.y, b.x, b.y, p.x, p.y)) cost += CROSS
        if (passes(a.x, a.y, o.x, o.y, p.box)) cost += CROSS
        if (passes(b.x, b.y, p.x, p.y, o.box)) cost += CROSS
        // Una linea sopra il punto di un altro muscolo fa leggere il nome sbagliato.
        if (near(b.x, b.y, a.x, a.y, o.x, o.y) < gap) cost += CROSS
        if (near(a.x, a.y, b.x, b.y, p.x, p.y) < gap) cost += CROSS
        return (cost * gap).toDouble()
    }

    /** Distanza di un punto da una linea. Il primo tratto non conta: due punti vicini si toccano comunque. */
    internal fun near(x: Float, y: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
        val dx = bx - ax
        val dy = by - ay
        val along = ((x - ax) * dx + (y - ay) * dy) / (dx * dx + dy * dy + 1e-6f)
        return if (along <= 0f) Float.MAX_VALUE else along.coerceAtMost(1f).let { hypot(x - ax - dx * it, y - ay - dy * it) }
    }

    private fun side(ax: Float, ay: Float, bx: Float, by: Float, cx: Float, cy: Float) = (bx - ax) * (cy - ay) - (by - ay) * (cx - ax)

    internal fun crosses(ax: Float, ay: Float, bx: Float, by: Float, cx: Float, cy: Float, dx: Float, dy: Float) =
        side(ax, ay, bx, by, cx, cy) * side(ax, ay, bx, by, dx, dy) < 0 && side(cx, cy, dx, dy, ax, ay) * side(cx, cy, dx, dy, bx, by) < 0

    internal fun passes(ax: Float, ay: Float, bx: Float, by: Float, b: Box) =
        (1..19).any { i -> val t = i / 20f; (ax + (bx - ax) * t) in b.left..b.right && (ay + (by - ay) * t) in b.top..b.bottom }

    private const val BODY = 60f
    private const val TAKEN = 400f
    private const val CROSS = 40f
    private const val KEPT = 900
}
