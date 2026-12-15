package cz.reallyfast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DictationModeTest {
    @Test
    fun defaultFollowsKeyboardLanguage() {
        assertEquals(DictationMode.CS_CS, DictationMode.default("cs"))
        assertEquals(DictationMode.CS_CS, DictationMode.default("cs-CZ"))
        assertEquals(DictationMode.EN_EN, DictationMode.default("en"))
    }

    @Test
    fun invalidSavedValueFallsBackToDefault() {
        assertEquals(DictationMode.EN_EN, DictationMode.resolve(-1, "en"))
        assertEquals(DictationMode.CS_CS, DictationMode.resolve(99, "cs"))
        assertEquals(DictationMode.CS_EN, DictationMode.resolve(DictationMode.CS_EN, "en"))
    }

    @Test
    fun nextCyclesThroughAllModes() {
        var m = DictationMode.CS_CS
        val seen = HashSet<Int>()
        repeat(DictationMode.COUNT) { seen.add(m); m = DictationMode.next(m) }
        assertEquals(DictationMode.COUNT, seen.size)
        assertEquals(DictationMode.CS_CS, m)
    }

    @Test
    fun languageAndTranslation() {
        assertEquals("cs", DictationMode.spoken(DictationMode.CS_CS))
        assertEquals("en", DictationMode.spoken(DictationMode.EN_EN))
        assertEquals("cs", DictationMode.spoken(DictationMode.CS_EN))
        assertTrue(DictationMode.translate(DictationMode.CS_EN))
        assertFalse(DictationMode.translate(DictationMode.CS_CS))
        assertFalse(DictationMode.translate(DictationMode.EN_EN))
    }
}
