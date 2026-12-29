package cz.reallyfast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Stopa Random linka: carka doroste, chvili zustane a zmizi; konce lezi uvnitr klavesy. */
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
    fun endsStayInsideTheKey() {
        for (r in floatArrayOf(0f, 0.5f, 1f)) assertTrue(LineTime.place(r) in 0.1f..0.9f)
    }
}
