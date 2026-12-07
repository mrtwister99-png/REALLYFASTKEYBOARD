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

    // Klavesa smazani: prst zacina 40 px uvnitr ni; kazda zona je siroka 100 px (M, N, B, V, C).
    private val geo = floatArrayOf(-40f, 100f, 200f, 300f, 400f, 500f)
    private val m = 50f
    private val n = 150f
    private val b = 250f
    private val v = 350f
    private val c = 450f

    private fun session(editor: Editor, before: String, after: String = "", allowAll: Boolean = true) =
        EraserSession(editor, before, after, before.length, geo, allowAll, 5f)

    private val sentences = "Jsem doma. Přijdu trochu později."

    @Test
    fun wordAndSentenceBoundaries() {
        assertEquals("Ahoj ".length, EraserText("Ahoj světe ").wordCut("Ahoj světe ".length))
        assertEquals("Jsem doma. ".length, EraserText(sentences).sentenceCut(sentences.length))
        // prave dopsana tecka a mezera: smaze se dokoncena veta
        val done = "Prvni. Druha veta. "
        assertEquals("Prvni. ".length, EraserText(done).sentenceCut(done.length))
        // desetinna tecka neni konec vety
        val price = "Hotovo. Stoji to 3.5 koruny"
        assertEquals("Hotovo. ".length, EraserText(price).sentenceCut(price.length))
        assertEquals(0, EraserText("bez tecky").sentenceCut(9))
    }

    @Test
    fun fromMtoNDoesNotDeleteSecondWord() {
        val e = Editor(sentences)
        val s = session(e, sentences)
        s.move(m, 0)
        assertEquals("Jsem doma. Přijdu trochu ", e.text)
        s.move(n, 10)
        assertEquals("Jsem doma. Přijdu trochu ", e.text)
        // na M se nic dalsiho nemaze, na N az po prodleve po znacich
        s.tick(10 + EraserSession.AUTO_DELAY_MS - 1)
        assertEquals("Jsem doma. Přijdu trochu ", e.text)
        s.tick(10 + EraserSession.AUTO_DELAY_MS)
        assertEquals("Jsem doma. Přijdu trochu", e.text)
        s.tick(10 + EraserSession.AUTO_DELAY_MS + 200)
        assertEquals("Jsem doma. Přijdu troch", e.text)
        assertEquals(0, e.depth)
    }

    @Test
    fun sentenceZoneIsTheSameByAnyPath() {
        val direct = Editor(sentences)
        session(direct, sentences).move(b, 0)
        val slow = Editor(sentences)
        val s = session(slow, sentences)
        s.move(m, 0)
        s.move(n, 10)
        var now = 10 + EraserSession.AUTO_DELAY_MS
        repeat(25) { s.tick(now); now += 200 }
        s.move(b, now)
        assertEquals("Jsem doma. ", direct.text)
        assertEquals(direct.text, slow.text)
        s.move(v, now + 10)
        assertEquals(direct.text, slow.text)
    }

    @Test
    fun returningRestoresGraduallyAndStopsAutoDelete() {
        val e = Editor(sentences)
        val s = session(e, sentences)
        s.move(b, 0)
        var last = e.text.length
        val seen = HashSet<Int>()
        var u = b
        while (u >= -40f) {
            s.move(u, 100)
            assertTrue(e.text.length >= last)
            assertTrue(sentences.startsWith(e.text))
            last = e.text.length
            seen.add(last)
            u -= 4f
        }
        s.move(-40f, 100)
        // vraci se po castech, ne cela veta naraz
        assertTrue(seen.size > 8)
        assertEquals(sentences, e.text)
        assertEquals(sentences.length, e.start)
        // navrat na M necha smazane prave jedno slovo
        val f = Editor(sentences)
        val t = session(f, sentences)
        t.move(b, 0)
        t.move(m, 10)
        assertEquals("Jsem doma. Přijdu trochu ", f.text)
        assertEquals(-1L, t.move(m - 1, 20))
    }

    @Test
    fun releaseDuringReturnKeepsWhatIsVisible() {
        val e = Editor(sentences)
        val s = session(e, sentences)
        s.move(b, 0)
        s.move(n, 10)
        val visible = e.text
        s.release()
        s.tick(10_000)
        assertEquals(visible, e.text)
    }

    @Test
    fun allZoneNeedsDwellAndReturnsWithCursorInTheMiddle() {
        val before = "Prvni veta. Druha "
        val after = "cast za kurzorem."
        val e = Editor(before, after = after)
        val s = session(e, before, after)
        s.move(c, 0)
        assertEquals("Prvni veta. $after", e.text)
        s.tick(EraserSession.ALL_DELAY_MS - 1)
        assertEquals("Prvni veta. $after", e.text)
        s.tick(EraserSession.ALL_DELAY_MS)
        assertEquals("", e.text)
        var u = c
        while (u >= -40f) {
            s.move(u, 1000)
            u -= 10f
        }
        assertEquals(before + after, e.text)
        assertEquals(before.length, e.start)
    }

    @Test
    fun allZoneStaysOffWhenTheFieldCannotBeRestored() {
        val e = Editor(sentences)
        val s = session(e, sentences, allowAll = false)
        s.move(c, 0)
        s.tick(5000)
        assertEquals("Jsem doma. ", e.text)
    }

    @Test
    fun interruptionRestoresTheStart() {
        val e = Editor("abc def", after = " ghi")
        val s = session(e, "abc def", " ghi")
        s.move(c, 0)
        s.tick(1000)
        s.restoreAll()
        assertEquals("abc def ghi", e.text)
        assertEquals(7, e.start)
    }

    @Test
    fun charactersAreNeverSplit() {
        val before = "ahoj é 😀"
        val t = EraserText(before)
        assertEquals(before.length - 2, t.previous(before.length))
        assertEquals("ahoj ".length, t.previous("ahoj é".length))
        assertEquals(before.length, t.ceil(before.length - 1))
        val e = Editor(before)
        val s = session(e, before)
        s.move(m, 0)
        var u = m
        while (u >= -40f) {
            s.move(u, 10)
            assertTrue(e.text.isEmpty() || !Character.isHighSurrogate(e.text.last()))
            u -= 3f
        }
        assertEquals(before, e.text)
    }

    @Test
    fun textDeletedByHoldingComesBackOnFullReturn() {
        val full = "jedna dva tri"
        // drzeni uz smazalo "tri" jeste pred tahem
        val e = Editor("jedna dva ")
        val s = EraserSession(e, full, "", "jedna dva ".length, geo, true, 5f)
        s.move(m, 0)
        assertEquals("jedna ", e.text)
        s.move(-40f, 10)
        assertEquals(full, e.text)
    }

    @Test
    fun selectionIsDeletedAndRestored() {
        val e = Editor("a ", "vyber", " b")
        val s = EraserSelectionSession(e, "a ", "vyber", " b")
        s.move(b, 0)
        assertEquals("a  b", e.text)
        s.move(-10f, 10)
        assertEquals("a vyber b", e.text)
        assertEquals(2, e.start)
        assertEquals(7, e.end)
    }
}
