package cz.reallyfast

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Test postupu odemykani (cisty automat bez Androidu). */
class LanternTest {
    private class Mem : Lantern.Store {
        override var rank = 0
        override var lit = false
    }

    private var finishedCount = 0
    private val store = Mem()
    private val walk = Lantern.Walk(store) { finishedCount++ }

    private fun base() = JSONObject()
        .put("swap_shift_delete", false).put("key_map", JSONObject()).put("trail_style", "line")
        .put("swipe_glow", true).put("glow_style", "neon").put("key_glow", true).put("tap_effect", "neon")
        .put("neon_color", "#0080FF").put("outline_width_dp", 2).put("digit_text_color", "")
        .put("hint_percent", 100).put("macro_key", "right").put("trail_width_dp", 4)

    private var cur = base()

    /** Provede jednu zmenu nastaveni. */
    private fun change(key: String, value: Any) {
        val to = JSONObject(cur.toString()).put(key, value)
        walk.moved(cur, to)
        cur = to
    }

    /** Prida do mapy klaves dalsi dvojici a puvodni necha (stejne jako obrazovka rozlozeni). */
    private fun trade(a: String, b: String) {
        val m = JSONObject(cur.optJSONObject("key_map")?.toString() ?: "{}")
        change("key_map", m.put(a, b).put(b, a))
    }

    /** Provede kroky 1 az n. */
    private fun steps(n: Int) {
        val all = listOf(
            { trade("k", "l") },
            { change("swap_shift_delete", true) },
            { trade("<", ">") },
            { change("trail_style", "fire") },
            { change("trail_width_dp", 11) },
            { change("tap_effect", "cut") },
            { change("neon_color", "#000000") },
            { change("outline_width_dp", 5) },
            { change("digit_text_color", "#FFFFFF") },
            { change("hint_percent", 60) },
            { change("macro_key", "hidden") },
        )
        for (i in 0 until n) all[i]()
    }

    @Test
    fun fullWalkUnlocks() {
        steps(10)
        assertEquals(10, store.rank)
        assertFalse(store.lit)
        steps(11)
        assertTrue(store.lit)
        assertEquals(1, finishedCount)
    }

    @Test
    fun outOfOrderChangesAreIgnored() {
        change("macro_key", "hidden")
        change("hint_percent", 60)
        assertEquals(0, store.rank)
        steps(3)
        assertEquals(3, store.rank)
        change("hint_percent", 60)
        assertEquals(3, store.rank)
    }

    @Test
    fun changingAnEarlierValueRestartsTheWalk() {
        steps(6)
        assertEquals(6, store.rank)
        change("trail_style", "line")
        assertEquals(0, store.rank)
    }

    @Test
    fun wrongValuesDoNotAdvance() {
        steps(6)
        change("neon_color", "#111111")
        assertEquals(6, store.rank)
        change("neon_color", "#000000")
        assertEquals(7, store.rank)
    }

    @Test
    fun theOldFirstStepAloneDoesNothing() {
        change("swap_shift_delete", true)
        assertEquals(0, store.rank)
    }

    @Test
    fun restoreReturnsEverything() {
        steps(11)
        Lantern.Walk.restore(cur)
        assertEquals("line", cur.getString("trail_style"))
        assertEquals(100, cur.getInt("hint_percent"))
        assertEquals("right", cur.getString("macro_key"))
        assertEquals(4, cur.getInt("trail_width_dp"))
        assertFalse(cur.getJSONObject("key_map").has("<"))
        assertFalse(cur.getJSONObject("key_map").has("k"))
        assertFalse(cur.getBoolean("swap_shift_delete"))
    }
}
