package cz.reallyfast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Stopa Random linka: carka doroste, chvili zustane a zmizi; vede jen z okraje klavesy na okraj sousedni. */
class TraceLinesTest {
    @Test
    fun lineGrowsAndLeaves() {
        assertEquals(0f, LineTime.grown(0L), 0f)
        assertEquals(1f, LineTime.grown(LineTime.GROW_MS), 0f)
        assertEquals(0f, LineTime.gone(0L), 0f)
        assertEquals(1f, LineTime.gone(LineTime.OUT_MS), 0f)
    }

    @Test
    fun linesLeaveInOrderWithoutLongWait() {
        for (n in intArrayOf(1, 5, 60)) for (i in 1 until n) assertTrue(LineTime.wait(i, n) > LineTime.wait(i - 1, n))
        assertTrue(LineTime.wait(59, 60) <= LineTime.HOLD_MS + 700L)
    }

    @Test
    fun neighboursAreJoinedEdgeToEdge() {
        // Dve klavesy vedle sebe (0..100 a 100..200): carka jde jen pres mezeru, obema smery stejne.
        assertEquals(90f, LineTime.end(0f, 100f, 100f, 200f, 10f, 0.5f, 5f), 0f)
        assertEquals(110f, LineTime.end(100f, 200f, 0f, 100f, 10f, 0.5f, 5f), 0f)
    }

    @Test
    fun otherAxisStaysInTheOverlap() {
        for (r in floatArrayOf(0f, 0.3f, 1f)) for (t in floatArrayOf(0f, 0.5f, 1f)) {
            val shift = LineTime.tilt(t) * 100f
            assertTrue(LineTime.end(0f, 100f, 50f, 150f, 10f, r, shift) in 60f..90f)
        }
    }
}
