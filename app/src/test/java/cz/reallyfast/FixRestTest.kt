package cz.reallyfast

import org.junit.Assert.assertEquals
import org.junit.Test

class FixRestTest {
    @Test
    fun only_spaces_and_punctuation_may_follow_the_fixed_word() {
        assertEquals(1, fixRest("dobry večer ", "večer"))
        assertEquals(2, fixRest("dobry večer  ", "večer"))
        assertEquals(2, fixRest("večer. ", "večer")) // tecka z dvojite mezery
        assertEquals(3, fixRest("večer,  ", "večer"))
        assertEquals(1, fixRest("večer večer ", "večer")) // plati posledni vyskyt
        assertEquals(-1, fixRest("večer", "večer"))
        assertEquals(-1, fixRest("večer uz ", "večer"))
        assertEquals(-1, fixRest("rano ", "večer"))
        assertEquals(-1, fixRest("večer        ", "večer"))
    }
}
