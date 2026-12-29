package cz.reallyfast

import cz.reallyfast.KeyboardView.Key

// Efekt Neon a barvy, ktere si efekty po klepnuti berou.

/** Barva dalsiho klepnuti: duha = nahodny odstin, dve barvy = stridani, jinak barva efektu. */
internal fun KeyboardView.nextNeon(): Int {
    val has2 = neon2 != 0 || neon2Rainbow
    // Obvod: druha barva tvori prechod po obrysu (shader), barva efektu je jedna.
    if (!has2 || orbitEffect || neonShader != null) return mainNeon()
    // Glitch losuje barvu pri kazdem zablesku, ostatni efekty se po klepnuti stridaji.
    val second = if (glitchEffect || randMask and C2_TAP_KEY != 0) random.nextBoolean() else { neonToggle = !neonToggle; neonToggle }
    if (!second) return mainNeon()
    return if (neon2Rainbow) rainbow(random.nextFloat()) else neon2
}

/** Barva efektu pro jedno klepnuti (u duhy nahodny odstin). */
internal fun KeyboardView.mainNeon(): Int = if (rbMask and RB_NEON != 0L) rainbow(random.nextFloat()) else neon

/** Bez efektu: barva dalsiho klepnuti (s druhou barvou "dalsi klavesa" se stridaji). */
internal fun KeyboardView.nextPlain(): Int {
    val main = if (rbMask and RB_PLAIN != 0L) rainbow(random.nextFloat()) else plainTap
    if ((neon2 == 0 && !neon2Rainbow) || neonShader != null) return main
    neonToggle = if (randMask and C2_TAP_KEY != 0) random.nextBoolean() else !neonToggle
    if (!neonToggle) return main
    return if (neon2Rainbow) rainbow(random.nextFloat()) else neon2
}

/** Druha barva efektu pro jedno klepnuti; u duhy nahodny odstin, bez druhe barvy 0. */
internal fun KeyboardView.secondNeon(): Int = if (neon2Rainbow) rainbow(random.nextFloat()) else neon2

internal fun KeyboardView.otherNeon(first: Int): Int {
    if (neon2 == 0 && !neon2Rainbow) return first
    return if (first == neon) (if (neon2Rainbow) rainbow(random.nextFloat()) else neon2) else neon
}

/** Intenzita neonu po klepnuti 0..1 (a vynulovani po dobehnuti). */
internal fun KeyboardView.neonAmount(k: Key, now: Long): Float {
    val at = k.neonAt
    if (at == 0L) return 0f
    if (at == -1L) return 1f
    val a = 1f - (now - at) / (NEON_FADE_MS * tapTime)
    if (a <= 0f) {
        k.neonAt = 0L
        return 0f
    }
    return a
}
