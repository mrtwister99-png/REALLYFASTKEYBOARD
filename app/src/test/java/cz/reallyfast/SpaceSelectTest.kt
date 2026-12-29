package cz.reallyfast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpaceSelectTest {

    /** Zjednoduseny skok o slovo: mezery a pak slovo (v aplikaci ho pocita jadro). */
    private val jump = { t: String, forward: Boolean ->
        val s = if (forward) t else t.reversed()
        var i = 0
        while (i < s.length && s[i] == ' ') i++
        while (i < s.length && s[i] != ' ') i++
        i
    }

    private val text = "ahoj mily svete"

    @Test
    fun selectsWordByWordToTheLeftAndStopsAtStart() {
        val w = WordSelection(text, text.length, text.length, jump)
        assertTrue(w.step(false))
        assertEquals("svete", text.substring(w.focus, w.anchor))
        assertTrue(w.step(false))
        assertTrue(w.step(false))
        assertEquals(0, w.focus)
        assertFalse(w.step(false))
    }

    @Test
    fun returningStopsAtAnchorBeforeCrossingIt() {
        val w = WordSelection(text, 7, 7, jump)
        w.step(false)
        assertEquals(5, w.focus)
        w.step(true)
        assertEquals(7, w.focus)
        w.step(true)
        assertEquals(9, w.focus)
    }

    @Test
    fun deadZoneHasTwoThresholds() {
        assertEquals(0, selectDirection(0.5f, 0))
        assertEquals(1, selectDirection(0.5f, 1))
        assertEquals(-1, selectDirection(-0.7f, 0))
        assertEquals(0, selectDirection(-0.3f, -1))
        assertEquals(1, selectDirection(0.8f, -1))
        assertTrue(selectDelay(3f) < selectDelay(0.7f))
    }

    @Test
    fun vertical_movement_selects_by_lines() {
        assertEquals(AXIS_LINES, selectAxis(0.1f, 0.4f, 0))
        assertEquals(AXIS_LINES, selectAxis(0f, -0.4f, 0))
        assertEquals(AXIS_SIDE, selectAxis(1f, 0.4f, 0))
        assertEquals(0, selectAxis(0.3f, 0.2f, 0))
        // Doleva a pak nahoru: prepne na radky, i kdyz prst zustal daleko vlevo.
        assertEquals(AXIS_SIDE, selectAxis(-3f, -0.5f, AXIS_SIDE))
        assertEquals(AXIS_LINES, selectAxis(-3f, -0.8f, AXIS_SIDE))
        assertEquals(AXIS_LINES, selectAxis(-3f, -0.8f, AXIS_LINES))
        // Navrat na uroven mezerniku a vyjeti do strany vrati slova.
        assertEquals(AXIS_SIDE, selectAxis(-3f, -0.2f, AXIS_LINES))
        assertEquals(AXIS_LINES, selectAxis(0.5f, -0.2f, AXIS_LINES))
        assertEquals(1, lineDirection(0.4f, 0))
        assertEquals(-1, lineDirection(-0.4f, 0))
        assertEquals(1, lineDirection(0.25f, 1))
        assertEquals(0, lineDirection(0.25f, 0))
        assertTrue(lineDelay(1f) < lineDelay(0.35f))
    }

    /** Tah z mezerniku (y = 450) na cisla (rada 0 az 100) a zpatky; `ms` je cas mezi body. */
    private fun trip(ms: Long, vararg ys: Float): Boolean {
        val w = TripWatch()
        for ((i, y) in ys.withIndex()) w.move(y, 1000L + i * ms, 450f, 40f, 100f)
        return w.done(ys.last(), 1000L + (ys.size - 1) * ms, 400f)
    }

    @Test
    fun tripToNumbersAndBackOpensEdit() {
        assertTrue(trip(150L, 450f, 250f, 60f, 250f, 440f))
        // Nedojel na cisla, nevratil se, nebo to trvalo moc dlouho (obycejny posun po radcich).
        assertFalse(trip(150L, 450f, 250f, 150f, 250f, 440f))
        assertFalse(trip(150L, 450f, 250f, 60f, 250f))
        assertFalse(trip(600L, 450f, 250f, 60f, 250f, 440f))
        // Dlouhe drzeni na miste pred tahem se nepocita.
        val w = TripWatch()
        w.move(450f, 0L, 450f, 40f, 100f)
        w.move(60f, 5000L, 450f, 40f, 100f)
        assertTrue(w.done(440f, 5600L, 400f))
        w.reset()
        assertFalse(w.done(440f, 5600L, 400f))
    }

    @Test
    fun wordAroundCursor() {
        fun check(before: String, after: String, word: String, left: Int, right: Int, gap: Int) {
            val s = wordAround(before, after)!!
            assertEquals(word, s.word)
            assertEquals(listOf(left, right, gap), listOf(s.left, s.right, s.gap))
            assertTrue(s.matches(before, after))
        }
        check("m\u016fj To", "m\u00edk je", "Tom\u00edk", 2, 3, 0)
        check("ahoj", " svete", "ahoj", 4, 0, 0)
        check("ahoj  ", "", "ahoj", 6, 0, 2)
        check("ahoj ", "svete", "svete", 0, 5, 0)
        assertEquals(null, wordAround("", ""))
        assertEquals(null, wordAround("12. ", ""))
        assertFalse(wordAround("ahoj ", "")!!.matches("cau ", ""))
    }
}
