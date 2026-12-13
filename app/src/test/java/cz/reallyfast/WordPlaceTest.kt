package cz.reallyfast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WordPlaceTest {
    @Test
    fun word_stays_between_the_bar_and_half_of_the_screen() {
        val low = wordLandY(1600, 2400, 100f, 50f, 0f)
        val high = wordLandY(1600, 2400, 100f, 50f, 1f)
        // Nejniz tesne nad listou, nejvys horni okraj slova v polovine obrazovky.
        assertEquals(-140f, low, 0.01f)
        assertEquals(1200f, 1600 + high - 40f, 0.01f)
        assertTrue(wordLandY(1600, 2400, 100f, 50f, 0.5f) in high..low)
        assertEquals(high, wordLandY(1600, 2400, 100f, 50f, 7f), 0.01f)
        // Klavesnice uz nad polovinou obrazovky: neni kam, slovo zustane nad listou.
        assertEquals(wordLandY(900, 2400, 100f, 50f, 0f), wordLandY(900, 2400, 100f, 50f, 1f), 0.01f)
    }
}
