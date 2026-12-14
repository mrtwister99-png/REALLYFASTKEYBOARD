package cz.reallyfast

import org.junit.Assert.assertEquals
import org.junit.Test

class GhostTest {
    @Test
    fun clock_rounds_up_to_whole_seconds() {
        assertEquals("5:00", Ghost.clock(Ghost.DURATION_MS))
        assertEquals("5:00", Ghost.clock(299_001L))
        assertEquals("4:59", Ghost.clock(299_000L))
        assertEquals("0:01", Ghost.clock(1L))
        assertEquals("0:00", Ghost.clock(0L))
        assertEquals("0:00", Ghost.clock(-5L))
    }
}
