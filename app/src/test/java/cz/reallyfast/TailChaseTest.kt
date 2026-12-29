package cz.reallyfast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/** Ocas predchoziho tahu navaze na novy: draha je souvisla, cas neklesa a hlava dojede k prstu. */
class TailChaseTest {
    private fun path(): FloatArray {
        val p = FloatArray(3 * 200)
        for (i in 0 until 10) { p[i * 3] = i * 10f; p[i * 3 + 1] = 0f; p[i * 3 + 2] = -500f + i * 10f }
        return p
    }

    @Test
    fun bridgeIsContinuousAndTimeGrows() {
        val p = path()
        val n = TailChase.bridge(p, 10, 90f, 200f, 0f, 9f, 48)
        assertTrue(n > 10)
        p[n * 3] = 90f; p[n * 3 + 1] = 200f; p[n * 3 + 2] = 0f
        for (i in 1..n) {
            assertTrue(p[i * 3 + 2] >= p[i * 3 - 1])
            assertTrue(hypot(p[i * 3] - p[i * 3 - 3], p[i * 3 + 1] - p[i * 3 - 2]) < 30f)
        }
    }

    @Test
    fun bridgeRespectsRoomAndShortDistance() {
        assertEquals(15, TailChase.bridge(path(), 10, 900f, 900f, 0f, 9f, 5))
        assertEquals(10, TailChase.bridge(path(), 10, 92f, 0f, 0f, 9f, 48))
    }

    @Test
    fun headTravelsFromOldEndToFinger() {
        val p = path()
        val out = FloatArray(3)
        assertEquals(9, TailChase.head(p, 10, 0f, out))
        assertEquals(90f, out[0], 0.001f)
        assertEquals(7, TailChase.head(p, 10, 25f, out))
        assertEquals(65f, out[0], 0.001f)
        assertEquals(-435f, out[2], 0.001f)
        // vic nez cela draha: hlava zustane na zacatku
        assertEquals(1, TailChase.head(p, 10, 999f, out))
        assertEquals(0f, out[0], 0.001f)
        assertEquals(90f, TailChase.length(p, 0, 9), 0.001f)
    }

    @Test
    fun lagShrinksToZero() {
        assertEquals(1f, TailChase.left(0L), 0f)
        assertEquals(0f, TailChase.left(TailChase.MS), 0f)
        assertTrue(TailChase.left(60L) > TailChase.left(120L))
    }
}
