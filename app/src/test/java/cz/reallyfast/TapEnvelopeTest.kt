package cz.reallyfast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Prubeh barev klepnuti: drzeni naplno, plynule dozneni, konec v nule; neon zhasina linearne. */
class TapEnvelopeTest {
    @Test
    fun timelineHoldsThenFadesToZero() {
        val total = 1000L
        assertEquals(1f, TapEnvelope.timeline(0L, total), 0f)
        assertEquals(1f, TapEnvelope.timeline(500L, total), 0f)
        assertEquals(0f, TapEnvelope.timeline(1000L, total), 0f)
        var last = 1f
        for (t in 550L..1000L step 10L) {
            val a = TapEnvelope.timeline(t, total)
            assertTrue(a <= last + 1e-6f)
            last = a
        }
        assertTrue(TapEnvelope.timeline(800L, total) in 0.1f..0.9f)
    }

    @Test
    fun neonFadesLinearly() {
        assertEquals(1f, TapEnvelope.neon(0L, 1000f), 0f)
        assertEquals(0.5f, TapEnvelope.neon(500L, 1000f), 1e-6f)
        assertEquals(0f, TapEnvelope.neon(2000L, 1000f), 0f)
    }
}
