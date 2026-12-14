package cz.reallyfast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Obrys znaku se musi ukazat v kazdem stavu klavesy. */
class CharOutlineTest {
    private val base = 0xFF112233.toInt()
    private val tap = 0xFFFF0000.toInt()
    private val trace = 0xFF00FF00.toInt()
    private val done = 0xFF0000FF.toInt()

    private fun color(base: Int, tapA: Float = 0f, traceA: Float = 0f, doneA: Float = 0f, own: Boolean = true) =
        CharOutline.color(base, if (own) tap else 0, tapA, if (own) trace else 0, traceA, if (own) done else 0, doneA)

    @Test
    fun zakladni_obrys_drzi_ve_vsech_stavech_bez_vlastnich_barev() {
        assertEquals(base, color(base, own = false))
        assertEquals(base, color(base, tapA = 1f, own = false))
        assertEquals(base, color(base, traceA = 1f, own = false))
        assertEquals(base, color(base, doneA = 1f, own = false))
    }

    @Test
    fun vlastni_barvy_stavu() {
        assertEquals(base, color(base))
        assertEquals(tap, color(base, tapA = 1f))
        assertEquals(trace, color(base, traceA = 1f))
        assertEquals(done, color(base, doneA = 1f))
        assertEquals(done, color(base, tapA = 1f, traceA = 1f, doneA = 1f))
    }

    @Test
    fun barva_stavu_se_ukaze_i_s_vypnutym_zakladnim_obrysem() {
        assertEquals(0, color(0))
        assertEquals(tap, color(0, tapA = 1f))
        assertEquals(trace, color(0, traceA = 1f))
        assertEquals(done, color(0, doneA = 1f))
    }

    @Test
    fun doznivani_je_videt_a_konci_v_zakladu() {
        val half = color(base, traceA = 0.5f)
        assertNotEquals(base, half)
        assertNotEquals(trace, half)
        assertEquals(0xFF, half ushr 24)
        // Bez zakladniho obrysu se barva stavu jen zpruhlednuje.
        assertEquals(127, color(0, traceA = 0.5f) ushr 24)
    }

    @Test
    fun tucne_pismeno_obrys_neprekryje() {
        val density = 3f
        for (extra in floatArrayOf(0f, 1f, 3.3f)) {
            // Na kazdou stranu znaku musi vycuhovat aspon EDGE_DP nad to, co prida dokresleni tucnosti.
            assertTrue(CharOutline.strokeWidth(extra, density) / 2f - extra / 2f >= CharOutline.EDGE_DP * density - 0.001f)
        }
    }
}
