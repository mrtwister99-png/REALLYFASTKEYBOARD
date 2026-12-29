package cz.reallyfast

import org.junit.Assert.assertEquals
import org.junit.Test

class GhostTest {
    @Test
    fun clock_rounds_up_to_whole_seconds() {
        assertEquals("5:00", Ghost.clock(Ghost.durationMs(5)))
        assertEquals("5:00", Ghost.clock(299_001L))
        assertEquals("4:59", Ghost.clock(299_000L))
        assertEquals("0:01", Ghost.clock(1L))
        assertEquals("0:00", Ghost.clock(0L))
        assertEquals("0:00", Ghost.clock(-5L))
    }

    @Test
    fun edges_pulse_between_both_colors_and_loop() {
        assertEquals(0f, ghostPulse(0L), 0.001f)
        assertEquals(0.5f, ghostPulse(GHOST_PULSE_MS / 4), 0.001f)
        assertEquals(1f, ghostPulse(GHOST_PULSE_MS / 2), 0.001f)
        assertEquals(ghostPulse(700L), ghostPulse(700L + 5 * GHOST_PULSE_MS), 0.001f)
    }

    @Test
    fun clock_starts_at_the_chosen_length() {
        assertEquals("5:00", Ghost.clock(Ghost.durationMs(5)))
        assertEquals("10:00", Ghost.clock(Ghost.durationMs(10)))
        assertEquals("15:00", Ghost.clock(Ghost.durationMs(15)))
    }
}
