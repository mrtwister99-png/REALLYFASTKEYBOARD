package cz.reallyfast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SecondColorTest {
    @Test
    fun inTurnGivesSecondColorToEveryOther() {
        assertEquals(listOf(false, true, false, true), (0..3).map { SecondColor.pick(false, C2_TAP_TEXT, it, 7) })
    }

    @Test
    fun randomIsStableAndRoughlyHalf() {
        for (bit in 0 until 12) for (seed in listOf(1, 5, 1000, 777_777)) {
            val picks = (0 until 400).map { SecondColor.pick(true, 1 shl bit, it, seed) }
            assertEquals(picks, (0 until 400).map { SecondColor.pick(true, 1 shl bit, it, seed) })
            assertTrue("bit $bit seed $seed: ${picks.count { it }}", picks.count { it } in 140..260)
        }
    }

    @Test
    fun randomDiffersFromTurnsAndBetweenPartsAndSeeds() {
        fun row(bit: Int, seed: Int) = (0 until 40).map { SecondColor.pick(true, bit, it, seed) }
        assertTrue(row(C2_REST_KEY, 3) != (0 until 40).map { it % 2 == 1 })
        assertTrue(row(C2_REST_KEY, 3) != row(C2_REST_TEXT, 3))
        assertTrue(row(C2_REST_KEY, 3) != row(C2_REST_KEY, 4))
    }
}
