package cz.reallyfast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Animace drivejsiho tahu dobiha vedle nove. */
class RunsTest {
    private fun key() = KeyboardView.Key(0f, 0f, 10f, 10f, 0f, 10f, 'a'.code, KIND_CHAR, "A", "", "a")

    @Test
    fun runningRingMovesAside() {
        val k = key()
        startRing(k, 100L, false, 0.2f, 0.3f)
        assertEquals(0L, k.ringAt2)
        startRing(k, 200L, true, 0.5f, 0.5f)
        assertEquals(100L, k.ringAt2)
        assertEquals(0.2f, k.ringX2, 0f)
        assertFalse(k.ringBad2)
        assertEquals(200L, k.ringAt)
        assertTrue(k.ringBad)
    }

    @Test
    fun waitingTurnStartsAfterTheCurrentOne() {
        val k = key()
        k.flipAt = 100L
        k.flipNextAt = 900L
        k.flipNextIdx = 3
        k.flipNextSeed = 7
        nextFlip(k)
        assertEquals(900L, k.flipAt)
        assertEquals(3, k.flipIdx)
        assertEquals(7, k.flipSeed)
        nextFlip(k)
        assertEquals(0L, k.flipAt)
    }

    @Test
    fun smokeCountsEverySlot() {
        val k = key()
        assertFalse(k.smoking())
        k.smokeAt[SMOKE_SLOTS - 1] = 5L
        assertTrue(k.smoking())
        k.clearSmoke()
        assertFalse(k.smoking())
    }
}
