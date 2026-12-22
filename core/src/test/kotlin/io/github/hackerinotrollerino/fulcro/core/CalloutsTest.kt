package io.github.hackerinotrollerino.fulcro.core

import kotlin.random.Random
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CalloutsTest {
    private val area = Box(8f, 8f, 403f, 380f)

    private fun check(labels: List<Callouts.Label>, limbs: List<Limb>, taken: List<Box>) {
        val boxes = Callouts.place(labels, limbs, taken, area, 8f)
        for ((i, a) in boxes.withIndex()) {
            assertTrue("fuori: $a", a.left >= area.left - 0.1f && a.right <= area.right + 0.1f && a.top >= area.top - 0.1f && a.bottom <= area.bottom + 0.1f)
            assertFalse("sul corpo: $a", limbs.any { it.covers(a, 0f) })
            assertFalse("sui comandi: $a", taken.any { it.meets(a) })
            for (b in boxes.drop(i + 1)) assertFalse("sovrapposte: $a $b", a.meets(b))
        }
        val lines = boxes.zip(labels) { b, l -> b.attach(l.x, l.y).let { (x, y) -> listOf(l.x, l.y, x, y) } }
        for ((i, p) in lines.withIndex()) for (q in lines.drop(i + 1)) assertFalse("linee incrociate", Callouts.crosses(p[0], p[1], p[2], p[3], q[0], q[1], q[2], q[3]))
    }

    @Test
    fun `corpo in piedi, etichette ai lati`() {
        val body = listOf(Limb(205f, 90f, 205f, 200f, 42f), Limb(190f, 200f, 185f, 330f, 18f), Limb(220f, 200f, 226f, 330f, 18f), Limb(205f, 50f, 205f, 60f, 20f))
        val points = listOf(205f to 110f, 175f to 105f, 235f to 105f, 205f to 160f, 188f to 230f, 222f to 230f, 186f to 300f, 226f to 300f)
        check(points.map { (x, y) -> Callouts.Label(x, y, 110f, 30f) }, body, listOf(Box(8f, 20f, 56f, 68f)))
    }

    @Test
    fun `punti in fila, nessuna linea passa sopra il punto di un altro`() {
        // Il rematore visto da dietro: tre muscoli della spalla alla stessa altezza.
        val body = listOf(Limb(170f, 130f, 175f, 200f, 38f), Limb(215f, 130f, 210f, 180f, 18f), Limb(210f, 180f, 250f, 175f, 16f), Limb(190f, 215f, 340f, 190f, 24f), Limb(175f, 70f, 175f, 80f, 22f))
        val points = listOf(145f to 143f, 157f to 143f, 169f to 143f, 160f to 171f, 144f to 198f, 180f to 176f, 190f to 179f)
        val labels = points.map { (x, y) -> Callouts.Label(x, y, 105f, 26f) }
        val boxes = Callouts.place(labels, body, listOf(Box(8f, 20f, 56f, 68f), Box(130f, 330f, 280f, 380f)), area, 8f)
        for ((i, a) in labels.withIndex()) {
            val (x, y) = boxes[i].attach(a.x, a.y)
            for (b in labels - a) assertTrue("la linea $i passa su un altro punto", Callouts.near(b.x, b.y, a.x, a.y, x, y) >= 7.9f)
        }
    }

    @Test
    fun `corpo sdraiato, etichette sopra e sotto`() {
        val body = listOf(Limb(60f, 210f, 200f, 200f, 26f), Limb(200f, 200f, 360f, 205f, 18f), Limb(100f, 215f, 110f, 270f, 12f))
        val r = Random(4)
        repeat(20) {
            val points = List(7) { 70f + r.nextFloat() * 280f to 190f + r.nextFloat() * 25f }.distinctBy { (it.first / 12).toInt() }
            check(points.map { (x, y) -> Callouts.Label(x, y, 90f + r.nextFloat() * 40f, 30f) }, body, listOf(Box(8f, 20f, 56f, 68f), Box(130f, 330f, 280f, 380f)))
        }
    }
}
