package cz.reallyfast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Logika natahovaciho mazani nad napodobenym editorem. */
class EraserTest {

    private class Editor(before: String, selected: String = "", after: String = "") : EraserEditor {
        var text = before + selected + after
        var start = before.length
        var end = before.length + selected.length
        var depth = 0

        override fun begin() {
            depth++
        }

        override fun end() {
            depth--
        }

        override fun deleteBefore(units: Int) {
            text = text.removeRange(start - units, start)
            start -= units
            end -= units
        }

        override fun deleteAfter(units: Int) {
            text = text.removeRange(end, end + units)
        }

        override fun insert(text: String, cursorBefore: Boolean) {
            this.text = this.text.substring(0, start) + text + this.text.substring(start)
            if (!cursorBefore) {
                start += text.length
                end += text.length
            }
        }

        override fun deleteSelection() {
            text = text.removeRange(start, end)
            end = start
        }

        override fun restoreSelection(text: String) {
            this.text = this.text.substring(0, start) + text + this.text.substring(start)
            end = start + text.length
        }

        val beforeCursor get() = text.substring(0, start)
    }

    // Prst zacina 40 px uvnitr klavesy smazani; plna rychlost je 400 px od jeji hrany.
    private val geo = floatArrayOf(-40f, 400f)

    private fun session(editor: Editor, before: String, after: String = "") = EraserSession(editor, before, after, before.length, geo, 5f)

    private val sentence = "Jsem doma. P\u0159ijdu trochu pozd\u011bji."
    private val long = "slovo ".repeat(200)

    private fun run(s: EraserSession, from: Long, forMs: Long) {
        var now = from
        while (now <= from + forMs) {
            s.tick(now)
            now += 5
        }
    }

    private fun deletedAt(u: Float, forMs: Long): Int {
        val e = Editor(long)
        val s = session(e, long)
        s.move(u, 0)
        run(s, 0, forMs)
        return long.length - e.text.length
    }

    @Test
    fun nothingIsDeletedOnTheKeyItself() {
        val e = Editor(sentence)
        val s = session(e, sentence)
        assertEquals(-1L, s.move(-5f, 0))
        run(s, 0, 2000)
        assertEquals(sentence, e.text)
        assertEquals(LOOK_NONE, s.look)
    }

    @Test
    fun speedGrowsWithDistanceUpToTheLimit() {
        val low = deletedAt(40f, 2000)
        val half = deletedAt(200f, 2000)
        val full = deletedAt(400f, 2000)
        assertTrue("$low $half $full", low in 1..5 && half in 15..22 && full in 34..42)
        assertEquals(full, deletedAt(900f, 2000))
    }

    @Test
    fun longHoldAtTheLimitSpeedsUpALot() {
        val e = Editor(long)
        val s = session(e, long)
        s.move(400f, 0)
        run(s, 0, EraserSession.TURBO_AFTER_MS - 100)
        val before = e.text.length
        assertEquals(LOOK_SLOW, s.look)
        run(s, EraserSession.TURBO_AFTER_MS, 1000)
        assertEquals(LOOK_FAST, s.look)
        assertTrue(before - e.text.length > 100)
        assertTrue(long.startsWith(e.text))
        assertEquals(0, e.depth)
    }

    @Test
    fun returningStopsDeletingAndRestoresGradually() {
        val e = Editor(sentence)
        val s = session(e, sentence)
        s.move(400f, 0)
        run(s, 0, 900)
        val deleted = e.text.length
        assertEquals(-1L, s.move(380f, 1000))
        assertEquals(LOOK_BACK, s.look)
        val seen = HashSet<Int>()
        var last = e.text.length
        var u = 380f
        while (u >= -40f) {
            s.move(u, 1100)
            s.tick(5000)
            assertTrue(e.text.length >= last)
            assertTrue(sentence.startsWith(e.text))
            last = e.text.length
            seen.add(last)
            u -= 4f
        }
        s.move(-40f, 1200)
        assertTrue(deleted < sentence.length)
        assertTrue(seen.size > 6)
        assertEquals(sentence, e.text)
        assertEquals(sentence.length, e.start)
    }

    @Test
    fun releaseKeepsWhatIsVisible() {
        val e = Editor(sentence)
        val s = session(e, sentence)
        s.move(400f, 0)
        run(s, 0, 900)
        val visible = e.text
        s.release()
        run(s, 2000, 1000)
        assertEquals(visible, e.text)
    }

    @Test
    fun interruptionRestoresTheStartWithTextAfterCursor() {
        val e = Editor("abc def", after = " ghi")
        val s = session(e, "abc def", " ghi")
        s.move(400f, 0)
        run(s, 0, 200)
        assertTrue(e.text.endsWith(" ghi") && e.text.length < 11)
        s.restoreAll()
        assertEquals("abc def ghi", e.text)
        assertEquals(7, e.start)
    }

    @Test
    fun charactersAreNeverSplit() {
        val before = "ahoj e\u0301 \uD83D\uDE00"
        val t = EraserText(before)
        assertEquals(before.length - 2, t.previous(before.length))
        assertEquals("ahoj ".length, t.previous("ahoj e\u0301".length))
        assertEquals(before.length, t.ceil(before.length - 1))
        val e = Editor(before)
        val s = session(e, before)
        s.move(400f, 0)
        run(s, 0, 60)
        assertEquals("ahoj e\u0301 ", e.text)
        s.move(-40f, 100)
        assertEquals(before, e.text)
    }

    @Test
    fun textDeletedByHoldingComesBackOnFullReturn() {
        val full = "jedna dva tri"
        val e = Editor("jedna dva ")
        val s = EraserSession(e, full, "", "jedna dva ".length, geo, 5f)
        s.move(100f, 0)
        s.move(-40f, 10)
        assertEquals(full, e.text)
    }

    @Test
    fun selectionIsDeletedAndRestored() {
        val e = Editor("a ", "vyber", " b")
        val s = EraserSelectionSession(e, "a ", "vyber", " b")
        s.move(100f, 0)
        assertEquals("a  b", e.text)
        s.move(-10f, 10)
        assertEquals("a vyber b", e.text)
        assertEquals(2, e.start)
        assertEquals(7, e.end)
    }
}
