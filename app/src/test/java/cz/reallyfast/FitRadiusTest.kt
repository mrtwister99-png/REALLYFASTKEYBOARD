package cz.reallyfast

import org.junit.Assert.assertEquals
import org.junit.Test

/** Polomer rohu v shaderech drzi tvar klavesy stejne jako drawRoundRect (oreze se na polovinu kratsi strany). */
class FitRadiusTest {
    @Test
    fun radiusIsClampedToHalfOfTheShorterSide() {
        assertEquals(10f, fitRadius(10f, 100f, 60f), 0f) // staci misto: beze zmeny
        assertEquals(20f, fitRadius(40f, 100f, 40f), 0f) // nizka klavesa: polovina vysky
        assertEquals(15f, fitRadius(40f, 30f, 80f), 0f) // uzka klavesa: polovina sirky
        assertEquals(0f, fitRadius(40f, 0f, 0f), 0f) // nikdy zaporny
    }

    @Test
    fun padIsSubtractedBecauseTheAreaIsBiggerThanTheKey() {
        // plocha 100 x 44 s pad 2 = klavesa 96 x 40, polovina vysky 20
        assertEquals(20f, fitRadius(40f, 100f, 44f, 2f), 0f)
    }
}
