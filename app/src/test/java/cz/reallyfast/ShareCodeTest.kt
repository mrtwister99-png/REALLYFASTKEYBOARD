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
        assertTrue(code.startsWith("FAZT1-"))
        assertEquals(json, ShareCode.decode(code))
        assertEquals(json, ShareCode.decode("Ahoj, tady je muj styl:\n$code\nsuper, ne?"))
    }

    @Test
    fun garbageGivesNull() {
        assertNull(ShareCode.decode(""))
        assertNull(ShareCode.decode("nic tu neni"))
        assertNull(ShareCode.decode("FAZT1-%%%"))
        assertNull(ShareCode.decode("FAZT1-abcdef"))
        assertEquals("", ShareCode.encode(""))
    }
}
