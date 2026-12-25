package cz.reallyfast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

class FontFileTest {
    // Gradle spousti testy z adresare modulu `app`; pro jistotu zkusi i koren repozitare.
    private val dir = listOf(File("src/main/assets/fonts"), File("app/src/main/assets/fonts")).first { it.isDirectory }

    private fun font(name: String) = File(dir, name).readBytes()

    @Test
    fun bundledFontsAreAccepted() {
        val files = dir.listFiles()!!.filter { it.extension.lowercase() in setOf("ttf", "otf") }
        assertTrue(files.size > 5)
        for (f in files) {
            val info = FontFile.inspect(f.readBytes())
            assertNotNull(f.name, info)
            assertEquals(f.name, FontFile.Status.OK, info!!.status)
        }
        val oxanium = FontFile.inspect(font("Oxanium-Regular.ttf"))!!
        assertEquals("", oxanium.missing)
        assertTrue(oxanium.latin)
        // Aspon jedno pribalene pismo nema hacky a carky.
        assertTrue(files.any { FontFile.inspect(it.readBytes())!!.missing.contains('\u011B') })
    }

    @Test
    fun otherFormatsAndGarbageAreRefused() {
        assertNull(FontFile.inspect(ByteArray(0)))
        assertNull(FontFile.inspect(ByteArray(5000)))
        assertNull(FontFile.inspect(Random(7).nextBytes(5000)))
        val good = font("Oxanium-Regular.ttf")
        for (magic in listOf("wOFF", "wOF2", "ttcf", "PK\u0003\u0004")) {
            val bad = good.copyOf()
            magic.toByteArray(Charsets.ISO_8859_1).copyInto(bad)
            assertNull(magic, FontFile.inspect(bad))
        }
    }

    @Test
    fun truncatedCopiesNeverThrow() {
        val good = font("Oxanium-Regular.ttf")
        var len = 0
        while (len < good.size) {
            FontFile.inspect(good.copyOf(len))
            len += if (len < 600) 1 else 97
        }
        assertNull(FontFile.inspect(good.copyOf(good.size / 2)))
    }

    @Test
    fun corruptedCopiesNeverThrow() {
        val random = Random(1234)
        for (name in listOf("Oxanium-Regular.ttf", "Bungee.ttf")) {
            val good = font(name)
            // Adresar tabulek a cmap: tam poskozeni nadela nejvic skody.
            val count = ((good[4].toInt() and 0xFF) shl 8) or (good[5].toInt() and 0xFF)
            var cmap = 0
            for (i in 0 until count) {
                val rec = 12 + 16 * i
                if (String(good, rec, 4, Charsets.ISO_8859_1) == "cmap") {
                    for (k in 8..11) cmap = (cmap shl 8) or (good[rec + k].toInt() and 0xFF)
                }
            }
            repeat(3000) { round ->
                val bad = good.copyOf()
                repeat(1 + random.nextInt(8)) {
                    val at = when (round % 3) {
                        0 -> random.nextInt(12 + 16 * count)
                        1 -> cmap + random.nextInt(600)
                        else -> random.nextInt(bad.size)
                    }
                    bad[at.coerceAtMost(bad.size - 1)] = if (random.nextBoolean()) 0xFF.toByte() else random.nextInt().toByte()
                }
                FontFile.inspect(bad)
            }
        }
    }

    @Test
    fun safeNames() {
        fun name(s: String?, otf: Boolean = false, taken: Set<String> = emptySet()) = FontFile.safeName(s, otf, taken)
        assertEquals("Moje pismo.ttf", name("Moje pismo.ttf"))
        assertEquals("Moje pismo.otf", name("Moje pismo.ttf", otf = true))
        assertEquals("x.ttf", name("../../a\\b/x.ttf"))
        assertEquals("a b c.ttf", name("  ..a..b:::c  "))
        assertEquals("Font.ttf", name(null))
        assertEquals("Font.ttf", name("...ttf"))
        assertEquals("Abc 2.ttf", name("Abc.ttf", taken = setOf("abc.otf")))
        assertEquals("Abc 3.ttf", name("Abc", taken = setOf("Abc.ttf", "ABC 2.ttf")))
        for (long in listOf("a".repeat(200), "\u011B".repeat(100), "\uD835\uDC00".repeat(60))) {
            val first = name(long)
            val second = name(long, taken = setOf(first))
            for (n in listOf(first, second)) {
                val full = "user:$n"
                assertTrue(full, full.toByteArray(Charsets.UTF_8).size <= 64)
                assertEquals(full, String(full.toByteArray(Charsets.UTF_8), Charsets.UTF_8))
            }
            assertTrue(second, second.endsWith(" 2.ttf"))
        }
    }
}
