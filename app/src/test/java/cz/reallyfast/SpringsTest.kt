package cz.reallyfast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpringsTest {
    @Test
    fun rubberSquashesAndSpringsBackPastRest() {
        assertEquals(0f, Rubber.pressed(0L), 0.001f)
        assertEquals(1f, Rubber.pressed(500L), 0.001f)
        assertEquals(1f, Rubber.released(0L), 0.001f)
        // prekmitne na druhou stranu a na konci je presne v klidu
        assertTrue((0L..RUBBER_OUT_MS).any { Rubber.released(it) < -0.2f })
        assertTrue((0L..RUBBER_OUT_MS).all { Rubber.released(it) in -1f..1f })
        assertEquals(0f, Rubber.released(RUBBER_OUT_MS), 0.001f)
        assertTrue(kotlin.math.abs(Rubber.released(RUBBER_OUT_MS - 16L)) < 0.02f)
    }

    @Test
    fun letterMakesTwoFullTurnsAndFades() {
        assertEquals(0f, LetterTurn.angle(0L), 0.001f)
        assertEquals(360f, LetterTurn.angle(950L), 0.5f)
        assertEquals(720f, LetterTurn.angle(LetterTurn.TOTAL_MS), 0.001f)
        assertEquals(1f, LetterTurn.strength(300L), 0.001f)
        assertEquals(0f, LetterTurn.strength(LetterTurn.TOTAL_MS), 0.001f)
        assertEquals(0f, LetterTurn.strength(-5L), 0.001f)
        assertEquals(LetterTurn.TOTAL_MS, LetterTurn.total(1f))
        assertTrue(LetterTurn.strength(LetterTurn.TOTAL_MS, 3f) > 0.5f)
        assertEquals(0f, LetterTurn.strength(LetterTurn.total(3f), 3f), 0.001f)
    }
}
