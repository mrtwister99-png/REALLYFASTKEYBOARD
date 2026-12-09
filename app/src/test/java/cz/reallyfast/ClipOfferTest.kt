package cz.reallyfast

import org.junit.Assert.assertEquals
import org.junit.Test

class ClipOfferTest {
    private fun kind(text: String) = ClipOffer.kind(text)

    @Test
    fun recognizesLinksInAllCommonForms() {
        for (text in listOf(
            "https://www.neco.org", "http://neco.cz/cesta?x=1", "www.neco.com", "neco.com", "youtu.be/abc",
            "[www.neco.com](https://www.neco.com)", "<https://www.neco.org>", "\"https://www.neco.org\"", "https://www.neco.org.",
            "(https://www.neco.org)",
        )) assertEquals(text, ClipOffer.Kind.LINK, kind(text))
    }

    @Test
    fun recognizesEmailsAndPhones() {
        for (text in listOf("tomovnice@klavesnice.cz", "mailto:tomovnice@klavesnice.cz", "<tomovnice@klavesnice.cz>", "tomovnice@klavesnice.cz."))
            assertEquals(text, ClipOffer.Kind.EMAIL, kind(text))
        for (text in listOf("777 000 111", "777000111", "+420 777 000 111"))
            assertEquals(text, ClipOffer.Kind.PHONE, kind(text))
    }

    @Test
    fun otherTextStaysText() {
        assertEquals(ClipOffer.Kind.TEXT, kind("Ahoj, jak se mas?"))
        assertEquals(ClipOffer.Kind.TEXT, kind("napis mi na www.neco.com prosim"))
    }

    @Test
    fun cleanStripsWrappers() {
        assertEquals("https://www.neco.com", ClipOffer.clean("[www.neco.com](https://www.neco.com)"))
        assertEquals("a@b.cz", ClipOffer.clean("mailto:a@b.cz"))
    }
}
