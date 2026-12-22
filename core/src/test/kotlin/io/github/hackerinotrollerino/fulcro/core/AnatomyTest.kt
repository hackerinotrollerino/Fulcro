package io.github.hackerinotrollerino.fulcro.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnatomyTest {
    @Test fun `ogni esercizio ha i suoi muscoli, coerenti con il catalogo`() {
        for (e in Catalog.all) {
            val f = Anatomy.of(e.id)
            val leading = (f.works + f.stretches).mapNotNull { it.group }.toSet()
            assertTrue("${e.id}: mancano ${e.primary - leading}", leading.containsAll(e.primary))
            val all = f.all.mapNotNull { it.group }.toSet()
            assertTrue("${e.id}: mancano ${e.secondary - all}", all.containsAll(e.secondary))
            assertTrue("${e.id}: un muscolo con due ruoli", f.works.size + f.helps.size + f.stretches.size == f.all.size)
        }
    }

    @Test fun `ogni pezzo del robot appartiene a un muscolo solo`() {
        val pieces = Plate.entries.flatMap { it.pieces }
        assertEquals(pieces.size, pieces.toSet().size)
        assertTrue(Muscle.entries.all { m -> Plate.entries.any { it.group == m } })
    }

    @Test fun `il lato che lavora riguarda muscoli accesi e gli esercizi per lato ce l'hanno`() {
        for (e in Catalog.all) {
            val sides = Anatomy.sides(e.id, posed = true)
            assertTrue("${e.id}: ${sides.keys - Anatomy.of(e.id).all}", Anatomy.of(e.id).all.containsAll(sides.keys))
            if (e.dose.perSide) assertTrue("${e.id}: quale lato lavora?", sides.isNotEmpty())
        }
    }
}
