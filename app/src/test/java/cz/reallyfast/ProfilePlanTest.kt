package cz.reallyfast

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProfilePlanTest {
    private val m = ProfilePlan.MINE

    @Test
    fun nothingKeptTakesEverythingFromBackup() {
        assertArrayEquals(intArrayOf(0, 1, 2, 3, 4), ProfilePlan.plan(5, emptySet(), emptySet()))
    }

    @Test
    fun skippingTheSameNumberLeavesOthersInPlace() {
        assertArrayEquals(intArrayOf(0, 1, 2, m, 4), ProfilePlan.plan(5, setOf(3), setOf(3)))
    }

    @Test
    fun displacedProfileTakesThePlaceOfTheSkippedOne() {
        assertArrayEquals(intArrayOf(0, 3, 2, m, 4), ProfilePlan.plan(5, setOf(3), setOf(1)))
    }

    @Test
    fun everyKeptNeedsOneSkipped() {
        assertNull(ProfilePlan.plan(5, setOf(3), emptySet()))
        assertNull(ProfilePlan.plan(5, setOf(7), setOf(1)))
    }

    @Test
    fun allKeptTakesNothing() {
        val all = (0 until 5).toSet()
        assertArrayEquals(IntArray(5) { m }, ProfilePlan.plan(5, all, all))
    }
}
