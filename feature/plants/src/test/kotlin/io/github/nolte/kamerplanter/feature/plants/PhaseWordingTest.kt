package io.github.nolte.kamerplanter.feature.plants

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PhaseWordingTest {

    @Test
    fun `a phase of the catalogue has a name, one of the garden's own has none`() {
        assertNotNull(phaseNameRes("vegetative"))
        assertNull(phaseNameRes("my_own_phase"))
    }

    /** Pairs pasted from a list are easy to cross; each name has to lead to its own text. */
    @Test
    fun `each phase leads to the text of its own name`() {
        val names = R.string::class.java.fields.map { it.name }.filter { it.startsWith("phase_name_") }
        val resources = names.map { phaseNameRes(it.removePrefix("phase_name_")) }

        assertEquals(names.map { R.string::class.java.getField(it).getInt(null) }, resources)
    }
}
