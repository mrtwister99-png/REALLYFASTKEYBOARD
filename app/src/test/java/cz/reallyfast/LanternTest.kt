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
        override var note = ""
    }

    private var finishedCount = 0
    private val store = Mem()
    private val walk = Lantern.Walk(store) { finishedCount++ }

    private fun base() = JSONObject()
        .put("accent_color", "#006CFF").put("passed_text_color2", "").put("gesture_swipe_up_caps", true)
        .put("voice_input", false).put("style_slots", "puvodni")

    private var cur = base()

    private fun change(key: String, value: Any) {
        val to = JSONObject(cur.toString()).put(key, value)
        walk.moved(cur, to)
        cur = to
    }

    private fun preset(name: String) {
        val to = JSONObject(cur.toString()).put("accent_color", "#F59E0B")
        walk.moved(cur, to)
        walk.chose(name, cur, to)
        cur = to
    }

    private fun steps(n: Int) {
        val all = listOf<() -> Unit>(
            { preset("Amber") },
            { change("passed_text_color2", "#000000") },
            { walk.face() },
            { change("gesture_swipe_up_caps", false) },
            { walk.jotted("Krucinálečníčeček") },
            { walk.face() },
            { change("voice_input", true) },
            { walk.face() },
        )
        for (i in 0 until n) all[i]()
    }

    @Test
    fun fullWalkFinishesOnce() {
        steps(7)
        assertEquals(7, store.rank)
        assertFalse(store.lit)
        assertTrue(walk.face())
        assertTrue(store.lit)
        assertEquals(1, finishedCount)
        assertFalse(walk.face())
    }

    @Test
    fun eventsOutOfOrderAreIgnored() {
        assertFalse(walk.face())
        walk.jotted("krucinálečníčeček")
        change("voice_input", true)
        change("passed_text_color2", "#000000")
        preset("Paper")
        assertEquals(0, store.rank)
    }

    @Test
    fun wrongValuesDoNotAdvance() {
        steps(1)
        change("passed_text_color2", "#000001")
        assertFalse(walk.face())
        assertEquals(1, store.rank)
        change("passed_text_color2", "#000000")
        assertEquals(2, store.rank)
        steps(0)
        walk.face()
        change("voice_input", true)
        walk.jotted("jine")
        assertEquals(3, store.rank)
    }

    @Test
    fun firstStepStartsOver() {
        steps(4)
        assertEquals(4, store.rank)
        preset("Amber")
        assertEquals(1, store.rank)
    }

    @Test
    fun restoreReturnsPreviousValues() {
        steps(8)
        assertEquals("Krucinálečníčeček", store.note)
        Lantern.Walk.restore(cur, store.ash)
        val was = base()
        for (k in was.keys()) assertEquals(k, was.get(k).toString(), cur.get(k).toString())
    }
}
