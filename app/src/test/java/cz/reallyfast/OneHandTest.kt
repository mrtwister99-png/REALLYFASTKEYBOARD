package cz.reallyfast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OneHandTest {
    /** Klavesnice 1000 px siroka, klavesa 100 px; prsty z (x0, x1) o (d0, d1) ve 20 krocich, svisle o `dy`. */
    private fun drag(x0: Float, x1: Float, d0: Float, d1: Float, dy: Float = 0f, on: Boolean = true, w: SideDrag = SideDrag()): Int {
        w.start(x0, 200f, x1, 300f, 1000f, 100f, on)
        for (i in 1..20) {
            val q = i / 20f
            val side = w.move(x0 + d0 * q, 200f + dy * q, x1 + d1 * q, 300f + dy * q)
            if (side != 0) return side
        }
        return 0
    }

    @Test
    fun twoFingersFromEdgeStickKeyboardToOtherSide() {
        assertEquals(1, drag(50f, 250f, 400f, 380f))
        assertEquals(1, drag(250f, 50f, 300f, 500f))
        assertEquals(-1, drag(950f, 750f, -400f, -420f))
    }

    @Test
    fun otherMovesAreNotSideDrag() {
        assertEquals(0, drag(50f, 250f, 400f, 380f, on = false))
        assertEquals(0, drag(50f, 250f, 150f, 150f))
        assertEquals(0, drag(400f, 600f, 400f, 380f))
        assertEquals(0, drag(50f, 900f, 400f, 380f))
        assertEquals(0, drag(50f, 250f, 300f, 300f, dy = 500f))
        // Od leveho kraje jeste vic doleva nic neznamena.
        assertEquals(0, drag(200f, 300f, -190f, -200f))
    }

    @Test
    fun pinchNearEdgeIsReleased() {
        for ((a, b) in listOf(100f to -100f, -100f to 100f, 0f to 250f)) {
            val w = SideDrag()
            assertEquals(0, drag(150f, 400f, a, b, w = w))
            assertFalse(w.waiting)
            assertFalse(w.dragged)
        }
        // Nedotazeny tah: pinch ceka a pusteni nic nenapise.
        val w = SideDrag()
        drag(50f, 250f, 150f, 150f, w = w)
        assertTrue(w.waiting && w.dragged)
    }

    @Test
    fun sizes() {
        assertEquals(780, oneHandWidth(1000, 1000))
        // Na sirku: nejvys jako klavesnice na vysku.
        assertEquals(1080, oneHandWidth(2200, 1080))
        assertEquals(1f, fitScale(500f, 400f, 1000f, 1000f), 0f)
        assertEquals(0.7f, fitScale(280f, 400f, 1000f, 1000f), 1e-4f)
        assertEquals(0.78f, fitScale(360f, 400f, 780f, 1000f), 1e-4f)
    }
}
