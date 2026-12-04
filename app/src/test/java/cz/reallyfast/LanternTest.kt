package cz.reallyfast

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Test postupu (cisty automat bez Androidu). */
class LanternTest {
    private class Mem : Lantern.Store {
        override var rank = 0
        override var lit = false
        override var ash = ""
    }

    private var finishedCount = 0
    private val store = Mem()
    private val walk = Lantern.Walk(store) { finishedCount++ }

    private fun base() = JSONObject()
        .put("key_map", JSONObject()).put("trail_width_dp", 4).put("tap_text_color2", "").put("digit_text_color", "")

    private var cur = base()

    private fun change(key: String, value: Any) {
        val to = JSONObject(cur.toString()).put(key, value)
        walk.moved(cur, to)
        cur = to
    }

    private fun steps(n: Int) {
        val all = listOf<() -> Unit>(
            { change("key_map", JSONObject().put("%", "?").put("?", "%")) },
            { change("trail_width_dp", 10) },
            { walk.face() },
            { change("tap_text_color2", "#0E009A") },
            { change("digit_text_color", "#010000") },
            { walk.jotted("Downgrade", "Jopryne", "/ok") },
            { walk.echoed("jopryne jopryne ") },
        )
        for (i in 0 until n) all[i]()
    }

    @Test
    fun fullWalkFinishesOnce() {
        steps(6)
        assertEquals(6, store.rank)
        assertFalse(store.lit)
        assertTrue(walk.echoed("jopryne jopryne "))
        assertTrue(store.lit)
        assertEquals(1, finishedCount)
        assertFalse(walk.echoed("jopryne jopryne "))
    }

    @Test
    fun eventsOutOfOrderAreIgnored() {
        walk.face()
        walk.jotted("downgrade", "jopryne", "/ok")
        assertFalse(walk.echoed("jopryne jopryne"))
        assertEquals(0, store.rank)
        change("trail_width_dp", 10)
        assertEquals(0, store.rank)
    }

    @Test
    fun changingAnEarlierValueRestarts() {
        steps(4)
        assertEquals(4, store.rank)
        change("trail_width_dp", 4)
        assertEquals(0, store.rank)
    }

    @Test
    fun wrongValuesDoNotAdvance() {
        steps(3)
        change("tap_text_color2", "#0E009B")
        walk.jotted("downgrade", "jine", "/ok")
        assertEquals(3, store.rank)
        steps(0)
        change("tap_text_color2", "#0E009A")
        assertEquals(4, store.rank)
    }

    @Test
    fun oneEchoIsNotEnough() {
        steps(6)
        assertFalse(walk.echoed("ahoj jopryne "))
        assertEquals(6, store.rank)
    }

    @Test
    fun restoreReturnsPreviousValues() {
        steps(7)
        Lantern.Walk.restore(cur, store.ash)
        assertEquals(4, cur.getInt("trail_width_dp"))
        assertEquals("", cur.getString("tap_text_color2"))
        assertEquals("", cur.getString("digit_text_color"))
        assertEquals(0, cur.getJSONObject("key_map").length())
    }
}
