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
        assertEquals(AXIS_LINES, selectAxes(0.1f, 0.4f, 0))
        assertEquals(AXIS_LINES, selectAxes(0f, -0.4f, 0))
        assertEquals(AXIS_SIDE, selectAxes(1f, 0.4f, 0))
        assertEquals(0, selectAxes(0.3f, 0.2f, 0))
        // Druha osa se prida az pri zretelnem vyjeti a pak uz zustane.
        assertEquals(AXIS_SIDE, selectAxes(2f, -0.5f, AXIS_SIDE))
        assertEquals(AXIS_SIDE or AXIS_LINES, selectAxes(2f, -0.8f, AXIS_SIDE))
        assertEquals(AXIS_SIDE or AXIS_LINES, selectAxes(1.3f, -1f, AXIS_LINES))
        assertEquals(AXIS_SIDE or AXIS_LINES, selectAxes(0f, 0f, AXIS_SIDE or AXIS_LINES))
        assertEquals(1, lineDirection(0.4f, 0))
        assertEquals(-1, lineDirection(-0.4f, 0))
        assertEquals(1, lineDirection(0.25f, 1))
        assertEquals(0, lineDirection(0.25f, 0))
        assertTrue(lineDelay(1f) < lineDelay(0.35f))
    }
}
