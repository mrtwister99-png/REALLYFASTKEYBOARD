package cz.reallyfast

import org.junit.Assert.assertEquals
import org.junit.Test

class TabScrollTest {
    @Test
    fun only_a_clearly_sideways_drag_moves_to_the_next_tab() {
        assertEquals(1, sideStep(-120f, 10f, 40f))
        assertEquals(-1, sideStep(120f, -30f, 40f))
        assertEquals(0, sideStep(-30f, 0f, 40f)) // kratky tah
        assertEquals(0, sideStep(100f, 90f, 40f)) // sikmo: roluje se
        assertEquals(0, sideStep(0f, 300f, 40f))
    }
}
