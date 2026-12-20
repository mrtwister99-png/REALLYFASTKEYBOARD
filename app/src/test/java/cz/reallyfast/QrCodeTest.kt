package cz.reallyfast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** QR generator: velikosti, hledacky v rozich a ulozeni matic do build/ pro kontrolu cteckou (viz scripts). */
class QrCodeTest {
    private fun sample(n: Int): ByteArray { var s = 12345L; return ByteArray(n) { s = (s * 1103515245L + 12345L) and 0x7fffffffL; ('a'.code + ((s shr 8) % 26).toInt()).toByte() } }

    @Test
    fun sizesGrowWithData() {
        assertEquals(21, QrCode.encode(sample(10))!!.size)
        assertTrue(QrCode.encode(sample(500))!!.size > QrCode.encode(sample(100))!!.size)
        assertNotNull(QrCode.encode(sample(QrCode.MAX_BYTES)))
        assertNull(QrCode.encode(sample(QrCode.MAX_BYTES + 1)))
    }

    @Test
    fun finderPatternsInCorners() {
        val q = QrCode.encode(sample(40))!!
        for ((ox, oy) in listOf(0 to 0, q.size - 7 to 0, 0 to q.size - 7)) {
            assertTrue(q.get(ox, oy) && q.get(ox + 3, oy + 3) && !q.get(ox + 1, oy + 1) && q.get(ox + 6, oy + 6))
        }
    }

    @Test
    fun dumpForReader() {
        val dir = File("build/qr-dump")
        dir.mkdirs()
        for (n in intArrayOf(10, 150, 520, 900, 1500, 2400)) {
            val s = String(sample(n), Charsets.US_ASCII)
            val q = QrCode.encode(s.toByteArray())!!
            val rows = (0 until q.size).joinToString("\n") { y -> (0 until q.size).joinToString("") { x -> if (q.get(x, y)) "1" else "0" } }
            File(dir, "q$n.txt").writeText(s + "\n" + rows)
        }
    }
}
