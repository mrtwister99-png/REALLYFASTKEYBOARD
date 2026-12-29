package cz.reallyfast

// Druha barva "Stridani": komu pripadne prvni a komu druha barva (po sobe, nebo nahodne).

/** Stavy a casti v poradi bitu C2_* (bit = stav * 3 + cast). */
internal val COLOR2_STATES = arrayOf("rest", "tap", "swipe", "done")
internal val COLOR2_PARTS = arrayOf("key", "text", "outline")
internal const val C2_REST_KEY = 1
internal const val C2_REST_TEXT = 1 shl 1
internal const val C2_REST_OUT = 1 shl 2
internal const val C2_TAP_KEY = 1 shl 3
internal const val C2_TAP_TEXT = 1 shl 4
internal const val C2_TAP_OUT = 1 shl 5
internal const val C2_TRACE_KEY = 1 shl 6
internal const val C2_TRACE_TEXT = 1 shl 7
internal const val C2_TRACE_OUT = 1 shl 8
internal const val C2_DONE_KEY = 1 shl 9
internal const val C2_DONE_TEXT = 1 shl 10
internal const val C2_DONE_OUT = 1 shl 11

/** Cista logika (test SecondColorTest). */
internal object SecondColor {
    /** Nahodna volba je dana zrnem, casti a poradim, takze se mezi snimky nemeni. */
    fun pick(random: Boolean, bit: Int, i: Int, seed: Int): Boolean =
        if (random) sparkRand(seed, i, bit) < 0.5f else (i and 1) == 1
}
