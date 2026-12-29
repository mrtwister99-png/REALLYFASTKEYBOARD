package cz.reallyfast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ShapesTest {
    @Test
    fun nextShapeIsAlwaysDifferentAndValid() {
        for (last in 0 until Shapes.KINDS) for (roll in 0 until Shapes.KINDS - 1) {
            val n = Shapes.next(last, roll)
            assertNotEquals(last, n)
            assertTrue(n in 0 until Shapes.KINDS)
        }
        assertTrue(Shapes.next(-1, 3) in 0 until Shapes.KINDS)
    }

    @Test
    fun morphStartsAndEndsAsPlainKey() {
        assertEquals(0f, Shapes.amount(0L, -1L), 0.001f)
        assertEquals(1f, Shapes.amount(Shapes.IN_MS, -1L), 0.001f)
        assertEquals(1f, Shapes.amount(5000L, -1L), 0.001f)
        assertEquals(1f, Shapes.amount(Shapes.HOLD_MS, Shapes.HOLD_MS), 0.001f)
        assertEquals(0f, Shapes.amount(Shapes.HOLD_MS + Shapes.OUT_MS, Shapes.HOLD_MS), 0.001f)
    }

    @Test
    fun shapesStayCloseToTheKey() {
        for (s in Shapes.unit) for (v in s) assertTrue(v.isFinite() && abs(v) <= 1.26f)
        // vrchol trojuhelniku je nahore uprostred
        val tip = Shapes.POINTS * 3 / 4
        assertEquals(0f, Shapes.unit[0][tip * 2], 0.01f)
        assertEquals(-1.05f, Shapes.unit[0][tip * 2 + 1], 0.01f)
        // kosoctverec a kapka maji spicku nahore, srdicko zarez nahore a spicku dole
        val bottom = Shapes.POINTS / 4
        assertEquals(-1.2f, Shapes.unit[5][tip * 2 + 1], 0.01f)
        assertEquals(-1.15f, Shapes.unit[6][tip * 2 + 1], 0.01f)
        assertTrue((0 until Shapes.POINTS).all { Shapes.unit[6][it * 2 + 1] >= -1.151f })
        val heart = Shapes.unit[7]
        assertEquals(0f, heart[tip * 2], 0.01f)
        assertTrue((0 until Shapes.POINTS).minOf { heart[it * 2 + 1] } < heart[tip * 2 + 1] - 0.3f)
        assertEquals((0 until Shapes.POINTS).maxOf { heart[it * 2 + 1] }, heart[bottom * 2 + 1], 0.001f)
        val p = FloatArray(2)
        for (i in 0 until Shapes.POINTS) {
            Shapes.keyPoint(i, 15f, 22f, 6f, p)
            assertTrue(abs(p[0]) <= 15.01f && abs(p[1]) <= 22.01f)
        }
    }

    @Test
    fun smokeAppearsThenVanishesBeforeTheEnd() {
        assertEquals(0f, SmokePuff.alpha(0f), 0.001f)
        assertEquals(1f, SmokePuff.alpha(0.14f), 0.01f)
        assertTrue(SmokePuff.alpha(0.97f) < 0.01f)
        assertEquals(0f, SmokePuff.alpha(1f), 0.001f)
        for (i in 0 until SmokePuff.COUNT) assertTrue(SmokePuff.birth(i) + SmokePuff.life(0f) <= SmokePuff.TOTAL_MS)
    }
}
