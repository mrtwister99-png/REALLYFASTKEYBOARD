package cz.reallyfast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Kod ke sdileni vzhledu: kulata cesta, kod uprostred textu, nesmysly. */
class ShareCodeTest {
    @Test
    fun roundTripAndEmbedded() {
        val json = """{"key_radius_dp":9,"language":"cs","accent_color":"#0080FF"}""" + " ".repeat(50)
        val code = ShareCode.encode(json)
        assertTrue(code.startsWith("NICE1-"))
        assertEquals(json, ShareCode.decode(code))
        // Stare kody se zacatkem FAZT1- se porad prijimaji.
        assertEquals(json, ShareCode.decode("FAZT1-" + code.removePrefix("NICE1-")))
        assertEquals(json, ShareCode.decode("TOMO1-" + code.removePrefix("NICE1-")))
        assertEquals(json, ShareCode.decode(ShareCode.link(code)))
        assertEquals(json, ShareCode.decode("Ahoj, tady je muj styl:\n$code\nsuper, ne?"))
    }

    @Test
    fun addLinkKeepsCodeAfterHash() {
        val code = ShareCode.encode("""{"key_radius_dp":9}""")
        assertEquals("${ShareCode.GALLERY_URL}/pridat#$code", ShareCode.addLink(code))
    }

    @Test
    fun codeFromAddress() {
        val code = ShareCode.encode("""{"key_radius_dp":9}""")
        // Fragment (odkaz z webu) ma prednost, jinak posledni dil cesty (tlacitko Pouzit).
        assertEquals(code, ShareCode.fromAddress(ShareCode.link(code)))
        assertEquals(code, ShareCode.fromAddress("tomovnice://k/$code"))
        assertEquals(code, ShareCode.fromAddress("tomovnice://k/$code/"))
        assertEquals(code, ShareCode.fromAddress("tomovnice://k/#$code"))
        assertNull(ShareCode.fromAddress("tomovnice://k"))
        assertNull(ShareCode.fromAddress("tomovnice://k/"))
        assertNull(ShareCode.fromAddress("${ShareCode.GALLERY_URL}/k"))
        // Nesmysl se vrati, ale neprojde dekodovanim (ukaze se hlaska o spatnem kodu).
        assertNull(ShareCode.decode(ShareCode.fromAddress("tomovnice://k/nesmysl")!!))
    }

    @Test
    fun garbageGivesNull() {
        assertNull(ShareCode.decode(""))
        assertNull(ShareCode.decode("nic tu neni"))
        assertNull(ShareCode.decode("NICE1-%%%"))
        assertNull(ShareCode.decode("TOMO1-%%%"))
        assertNull(ShareCode.decode("FAZT1-%%%"))
        assertNull(ShareCode.decode("FAZT1-abcdef"))
        assertEquals("", ShareCode.encode(""))
    }
}
