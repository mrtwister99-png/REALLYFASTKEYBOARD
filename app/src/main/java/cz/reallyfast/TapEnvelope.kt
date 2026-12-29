package cz.reallyfast

import cz.reallyfast.KeyboardView.Key

// Prubeh efektu po klepnuti pro barvu znaku, obrysu a napovedy: stejny jako u samotneho efektu,
// aby klavesa, znak i obrys mizely spolecne (bez vlastnich casu 2,5 s + 0,4 s).

/** Cista logika (test TapEnvelopeTest): drzeni a plynule dozneni v case `t` od zacatku efektu o delce `total`. */
internal object TapEnvelope {
    /** Podil delky efektu, po ktery barvy drzi naplno; potom vyhasinaji do konce efektu. */
    const val HOLD_PART = 0.55f

    fun timeline(t: Long, total: Long): Float {
        if (t < 0L || total <= 0L) return 1f
        if (t >= total) return 0f
        val start = total * HOLD_PART
        if (t <= start) return 1f
        val f = ((t - start) / (total - start)).coerceIn(0f, 1f)
        return 1f - f * f * (3f - 2f * f)
    }

    /** Neon: po pusteni klavesy linearne zhasina za `fadeMs`. */
    fun neon(t: Long, fadeMs: Float): Float = (1f - t / fadeMs).coerceIn(0f, 1f)
}

/** Doba prodlouzena nebo zkracena nastavenim (1 = beze zmeny). */
internal fun Long.stretch(by: Float): Long = if (by == 1f) this else (this * by).toLong()

/** Vybuch, Rez a Glitch bezi 1,8krat pomaleji, nez rikaji jejich casy (i castice v shaderu). */
internal fun Long.slowed(): Long = this * 5L / 9L

/**
 * Cas efektu, ktery sam barvi klavesu (Duch, Obvod, Plazma): s delsi dobou barev bezi cely pomaleji, aby klavesa, znak
 * i obrys zmizely spolecne. Vybuch, Rez a Glitch bezi porad stejne rychle, dele u nich drzi jen barvy.
 */
internal fun KeyboardView.tapClock(t: Long): Long = if (tapTime == 1f) t else (t / tapTime).toLong()

/**
 * Sila barev klepnuti (0..1) podle efektu, ktery na klavese bezi; -1 = efekt nema vlastni prubeh (platí obecne drzeni 2,5 s a dozneni).
 * `paintA` je pruhlednost efektu Barvy v tomto snimku.
 */
internal fun KeyboardView.tapEnvelope(k: Key, now: Long, paintA: Float): Float {
    // Bez efektu (a bez barvy klavesy) plati obecne drzeni a dozneni.
    if (!neonEnabled) return if (plainTap != 0) neonLike(k, now) else -1f
    return when {
        paintEffect -> paintA
        glitchEffect -> TapEnvelope.timeline((now - k.tapAt).slowed(), ((GLITCH_MAX_FLASHES - 1) * GLITCH_PERIOD_MS + GLITCH_ON_MS).stretch(tapTime))
        ghostEffect -> if (k.ghostAt == 0L) 0f else TapEnvelope.timeline(tapClock(now - k.ghostAt), GHOST_SECOND_MS + GHOST_MS)
        orbitEffect -> if (k.orbitAt == 0L) 0f else {
            val t = tapClock(now - k.orbitAt)
            // Barvy drzi, dokud se cara vraci kolem klavesy; pri zajezdu do stredu vyhasinaji spolecne s ni.
            val out = ((t - ORBIT_IN_MS - ORBIT_RUN_MS - ORBIT_HOLD_MS - ORBIT_BACK_MS) / ORBIT_OUT_MS.toFloat()).coerceIn(0f, 1f)
            1f - out * out * (3f - 2f * out)
        }
        popEffect -> TapEnvelope.timeline((now - k.tapAt).slowed(), POP_TOTAL_MS.stretch(tapTime))
        cutEffect -> TapEnvelope.timeline((now - k.tapAt).slowed(), CUT_TOTAL_MS.stretch(tapTime))
        plasmaEffect -> if (k.plasmaAt == 0L) 0f else TapEnvelope.timeline(tapClock(now - k.plasmaAt), PLASMA_MS)
        else -> neonLike(k, now)
    }
}

/**
 * Neon a barva bez efektu: svici, dokud je klavesa drzena, pak zhasinaji spolecne s klavesou. Kdyz klavesa uz nesviti
 * (neonAt = 0, neon zhasl), je sila 0: barvy klepnuti nesmi po zhasnuti znovu naskocit.
 */
private fun KeyboardView.neonLike(k: Key, now: Long): Float = when {
    k.neonAt == -1L -> 1f
    k.neonAt > 0L -> TapEnvelope.neon(now - k.neonAt, NEON_FADE_MS * tapTime)
    else -> 0f
}
