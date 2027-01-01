package io.github.nolte.kamerplanter.feature.plants.calendar

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarCategoryTest {

    @Test
    fun `every category the instance has carries a name and a colour of its own`() {
        // `CalendarEventCategory` in the instance's schema.
        val known = setOf(
            "training", "pruning", "transplanting", "feeding", "ipm", "harvest", "maintenance",
            "phase_transition", "tank_maintenance", "watering_forecast", "custom",
        )
        assertEquals(known, CATEGORIES.keys)
        assertEquals(known.size, CATEGORIES.values.map { it.label }.toSet().size)
        assertEquals(known.size, CATEGORIES.values.map { it.onLight }.toSet().size)
        assertEquals(known.size, CATEGORIES.values.map { it.onDark }.toSet().size)
        assertNull(CATEGORIES["moon_phase"])
    }

    @Test
    fun `every colour stands out from the surfaces of its theme`() {
        CATEGORIES.forEach { (name, category) ->
            LIGHT.forEach { assertTrue("$name on light", contrast(category.onLight, it) >= MINIMUM) }
            DARK.forEach { assertTrue("$name on dark", contrast(category.onDark, it) >= MINIMUM) }
        }
    }

    private fun contrast(a: Color, b: Color): Float {
        val (high, low) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (high + OFFSET) / (low + OFFSET)
    }

    private companion object {
        /** WCAG 2.2, 1.4.11: what a graphic needs against its background. */
        const val MINIMUM = 3f
        const val OFFSET = 0.05f

        /** From the plain surface to the tint of a selected chip, whatever colours the phone picks. */
        val LIGHT = listOf(Color.White, Color(0xFFE0E2EC))
        val DARK = listOf(Color.Black, Color(0xFF3F4759))
    }
}
