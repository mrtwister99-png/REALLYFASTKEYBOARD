package cz.reallyfast

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** Nabidka pri podrzeni klavesy: poradi znaku a maker, zapis do nastaveni a policko na jeden znak. */
class HoldItemsTest {
    private fun macro(slot: Int, id: Long) = HoldMacro(slot, RustBridge.Macro(id, "m$id", "", ""), 0)

    private fun show(items: List<HoldItem>) = items.joinToString(" ") { it.macro?.name ?: it.text }

    @Test
    fun macrosKeepTheirPlaceAmongCharacters() {
        assertEquals("ú ů", show(mergeHold("úů", emptyList())))
        // starsi nastaveni: makro bez poradi je prvni
        assertEquals("m1 ú ů", show(mergeHold("úů", listOf(macro(0, 1)))))
        assertEquals("ú m1 ů", show(mergeHold("úů", listOf(macro(1, 1)))))
        assertEquals("ú ů m1", show(mergeHold("úů", listOf(macro(4, 1)))))
        assertEquals("m1 m2 m3", show(mergeHold("", listOf(macro(0, 1), macro(1, 2), macro(2, 3)))))
        assertEquals("", show(mergeHold("", emptyList())))
    }

    @Test
    fun writingAKeyRoundTrips() {
        val j = JSONObject("""{"key_alts":{"a":"á"},"key_macros_hold":{"u":9,"u2":8,"a":7}}""")
        val items = mergeHold("ú", listOf(macro(1, 1), macro(2, 2)))
        putHold(j, "u", "úů", items)
        assertEquals("ú", j.getJSONObject("key_alts").getString("u"))
        val o = j.getJSONObject("key_macros_hold")
        assertEquals(setOf("u1", "u2", "a"), o.keys().asSequence().toSet())
        assertEquals(1L, o.getLong("u1"))
        assertEquals(2L, o.getLong("u2"))
        dropHold(j) { src, _ -> src == "u" }
        assertEquals(setOf("a"), o.keys().asSequence().toSet())
    }

    @Test
    fun unchangedCharactersAreNotWritten() {
        val j = JSONObject("{}")
        putHold(j, "u", "úů", mergeHold("úů", emptyList()))
        assertEquals(false, j.has("key_alts"))
    }

    @Test
    fun keysOfTheMap() {
        assertEquals("q", holdKey("q", 0))
        assertEquals("q2", holdKey("q", 2))
        assertEquals("1", holdSrc("12"))
        assertEquals(3, holdLimit("q"))
        assertEquals(5, holdLimit(","))
    }

    @Test
    fun cellKeepsTheNewCharacter() {
        assertEquals("b", oneChar("a", "ab"))
        assertEquals("b", oneChar("a", "ba"))
        assertEquals("a", oneChar("a", "aa"))
        assertEquals("", oneChar("a", " "))
        assertEquals("\uD83D\uDE00", oneChar("a", "a\uD83D\uDE00"))
    }
}
