package cz.reallyfast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SlotLightTest {
    private fun peak(i: Int, from: Int, to: Int): Long =
        (0L..SlotRun.total(from, to)).maxByOrNull { SlotRun.light(i, from, to, if (i == from) 1f else 0f, it) }!!

    @Test
    fun lightRunsThroughTheTilesInOrder() {
        for ((from, to) in listOf(0 to 4, 4 to 0)) {
            val way = if (to > from) (1..4).toList() else listOf(3, 2, 1, 0)
            val peaks = way.map { peak(it, from, to) }
            assertEquals(peaks.sorted(), peaks)
            assertEquals(4, peaks.toSet().size)
            for (i in way) assertEquals(1f, SlotRun.light(i, from, to, 0f, peak(i, from, to)), 0.01f)
        }
    }

    @Test
    fun onlyTheNewTileStaysLit() {
        for (from in 0..4) for (to in 0..4) if (from != to) for (i in 0..4) {
            val end = SlotRun.light(i, from, to, if (i == from) 1f else 0f, SlotRun.total(from, to))
            assertEquals("$from -> $to, $i", if (i == to) 1f else 0f, end, 0.001f)
        }
    }

    @Test
    fun roundedNumbersAreTheSameProfile() {
        fun json(text: String) = org.json.JSONObject(text)
        assertTrue(sameValue(json("""{"x":0.35600000619888306,"l":{"a":[0.1,2]}}"""), json("""{"l":{"a":[0.10000000149,2]},"x":0.356}""")))
        assertTrue(!sameValue(json("""{"x":0.356}"""), json("""{"x":0.357}""")))
        assertTrue(!sameValue(json("""{"x":{"a":1}}"""), json("""{"x":{"b":1}}""")))
        assertTrue(!sameValue("top", "left"))
        assertTrue(sameValue(null, null) && !sameValue(1, null))
    }

    @Test
    fun startsWhereTheLightWas() {
        for (i in 0..4) assertEquals(0.6f, SlotRun.light(i, 1, 3, 0.6f, 0L), 0.001f)
        // dlazdice mimo cestu jen dohasnou
        assertTrue((0L..600L).all { SlotRun.light(4, 1, 3, 0f, it) == 0f })
    }
}
