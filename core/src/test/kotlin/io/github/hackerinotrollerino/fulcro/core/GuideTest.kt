package io.github.hackerinotrollerino.fulcro.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GuideTest {
    @Test
    fun `ogni muscolo acceso sul robot ha la sua spiegazione, una volta sola`() {
        for (e in Catalog.all) {
            val told = Guides.of(e.id).roles.flatMap { it.plates }
            assertEquals("${e.id}: un muscolo compare due volte", told.size, told.toSet().size)
            assertEquals(e.id, Anatomy.of(e.id).all, told.toSet())
        }
    }

    @Test
    fun `i muscoli di una riga fanno la stessa parte e vengono prima quelli che lavorano`() {
        for (e in Catalog.all) {
            val focus = Anatomy.of(e.id)
            val parts = Guides.of(e.id).roles.map { r -> r.plates.map(focus::part).distinct().also { assertEquals("${e.id}: ${r.label}", 1, it.size) }.single() }
            assertTrue("${e.id}: prima chi lavora", parts.lastIndexOf(Part.LAVORA) < (parts.indexOfFirst { it != Part.LAVORA }.takeIf { it >= 0 } ?: parts.size))
        }
    }

    @Test
    fun `testi completi e in forma`() {
        for (e in Catalog.all) {
            val g = Guides.of(e.id)
            assertTrue("${e.id}: articolazioni", g.joints.size >= 3)
            val texts = listOf(g.purpose, g.feel) + g.joints.map { it.text } + g.roles.map { it.text } + listOfNotNull(g.deep?.text)
            for (t in texts) assertTrue("${e.id}: $t", t.first().isUpperCase() && t.endsWith(".") && "  " !in t && t.length in 12..200)
        }
    }
}
