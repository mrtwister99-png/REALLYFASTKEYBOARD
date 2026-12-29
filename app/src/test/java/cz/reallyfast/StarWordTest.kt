package cz.reallyfast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/** Uspesne slovo All Stars. */
class StarWordTest {
    @Test
    fun keyBecomesStarAndReturns() {
        assertEquals(0f, StarWord.shape(0L), 0f)
        assertEquals(1f, StarWord.shape(600L), 0.001f)
        assertEquals(0f, StarWord.shape(StarWord.KEY_MS), 0f)
        assertTrue((1L..StarWord.KEY_MS).all { StarWord.shape(it) in 0f..1.15f })
        assertEquals(StarWord.KEY_MS + 3 * StarWord.STEP_MS, StarWord.total(4))
    }

    @Test
    fun sparksEndBeforeTheStar() {
        for (i in 0 until StarWord.SPARKS) {
            assertEquals(-1f, StarWord.spark(0L, i), 0f)
            assertEquals(-1f, StarWord.spark(StarWord.KEY_MS, i), 0f)
            assertTrue(StarWord.spark(500L, i) in 0f..1f)
        }
    }

    @Test
    fun starHasFiveTipsAndIsNotDrawnByLot() {
        val s = Shapes.unit[Shapes.STAR]
        val far = (0 until Shapes.POINTS).count { hypot(s[it * 2], s[it * 2 + 1]) > 1.24f }
        assertEquals(5, far)
        val top = Shapes.POINTS * 3 / 4
        assertEquals(0f, s[top * 2], 0.001f)
        assertEquals(-1.25f, s[top * 2 + 1], 0.001f)
        assertTrue((0 until Shapes.KINDS - 1).none { Shapes.next(-1, it) == Shapes.STAR })
    }
}
