package cz.reallyfast

import android.graphics.Canvas
import android.os.SystemClock
import cz.reallyfast.KeyboardView.Companion.DOMINO_MAX
import cz.reallyfast.KeyboardView.Companion.DOMINO_PART
import cz.reallyfast.KeyboardView.Companion.DOMINO_STEP_MS
import cz.reallyfast.KeyboardView.Companion.LIFT_PART
import cz.reallyfast.KeyboardView.Companion.MOTION_DOMINO
import cz.reallyfast.KeyboardView.Companion.MOTION_LIFT
import cz.reallyfast.KeyboardView.Companion.MOTION_NONE
import cz.reallyfast.KeyboardView.Companion.MOTION_PRESS
import cz.reallyfast.KeyboardView.Companion.MOTION_WAVE
import cz.reallyfast.KeyboardView.Companion.PRESS_PART
import cz.reallyfast.KeyboardView.Companion.PRESS_SHRINK
import cz.reallyfast.KeyboardView.Companion.WAVE_PART
import cz.reallyfast.KeyboardView.Companion.WAVE_REACH
import cz.reallyfast.KeyboardView.Key
import kotlin.math.hypot

// Pohyb klaves pri tahu (zdvih, zamacknuti, vlna, domino).
// Presunuto z KeyboardView.kt (rozsireni tridy), kresleni nealokuje.

internal fun KeyboardView.applyTrailMotion(extra: String, lift: Boolean) {
    trailMotion = when {
        extra == "press" -> MOTION_PRESS
        extra == "wave" -> MOTION_WAVE
        extra == "domino" -> MOTION_DOMINO
        lift -> MOTION_LIFT
        else -> MOTION_NONE
    }
    motionUp = when (trailMotion) { MOTION_PRESS -> 90L; MOTION_WAVE -> 0L; MOTION_DOMINO -> 150L; else -> 120L }
    motionStay = when (trailMotion) { MOTION_PRESS -> 500L; MOTION_WAVE -> 200L; MOTION_DOMINO -> 90L; else -> 700L }
    motionDown = when (trailMotion) { MOTION_PRESS -> 350L; MOTION_WAVE -> 280L; MOTION_DOMINO -> 330L; else -> 450L }
    dominoCount = 0
    for (k in keys) k.liftAt = 0L
}

/** Zacatek tahu. */
internal fun KeyboardView.motionStart() {
    dominoCount = 0
}

/** Prst (nebo hlava ukazkove cary) je v bode x, y. */
internal fun KeyboardView.motionAt(x: Float, y: Float) {
    when (trailMotion) {
        MOTION_LIFT, MOTION_PRESS -> keyAt(x, y)?.let { if (it.isLetter) move(it) }
        MOTION_WAVE -> wave(x, y)
        MOTION_DOMINO -> keyAt(x, y)?.let { if (it.isLetter) remember(it) }
    }
}

/** Konec uspesneho tahu: domino poskoci v poradi, v jakem slo. */
internal fun KeyboardView.motionEnd() {
    if (trailMotion != MOTION_DOMINO || dominoCount == 0) return
    val now = SystemClock.uptimeMillis()
    for (i in 0 until dominoCount) {
        val k = dominoKeys[i] ?: continue
        k.liftAt = now + i * DOMINO_STEP_MS
        k.liftPow = 1f
    }
    dominoCount = 0
    invalidate()
}

internal fun KeyboardView.remember(k: Key) {
    if (dominoCount >= DOMINO_MAX) return
    for (i in 0 until dominoCount) if (dominoKeys[i] === k) return
    dominoKeys[dominoCount++] = k
}

/** Zdvih a zamacknuti: kdyz je prst porad na klavese, zustane v krajni poloze. */
internal fun KeyboardView.move(k: Key) {
    val now = SystemClock.uptimeMillis()
    val t = now - k.liftAt
    k.liftPow = 1f
    if (k.liftAt == 0L || t >= motionUp + motionStay + motionDown) k.liftAt = now
    else if (t >= motionUp) k.liftAt = now - motionUp
    invalidate()
}

/** Vlna: klavesa pod prstem nejvys, sousedni podle vzdalenosti mene. */
internal fun KeyboardView.wave(x: Float, y: Float) {
    val now = SystemClock.uptimeMillis()
    val reach = WAVE_REACH * unitW
    for (k in keys) {
        if (!k.isLetter) continue
        val near = 1f - hypot(k.vx + k.vw / 2f - x, k.y + k.h / 2f - y) / reach
        if (near <= 0f) continue
        val pow = near * near * (3f - 2f * near)
        val current = if (k.liftAt == 0L) 0f else k.liftPow * envelope(now - k.liftAt)
        if (pow >= current) {
            k.liftPow = pow
            k.liftAt = now
        }
    }
    invalidate()
}

/** Prubeh pohybu 0..1 po `t` ms od zacatku. */
internal fun KeyboardView.envelope(t: Long): Float {
    if (t < 0L) return 0f
    if (t < motionUp) {
        val q = t / motionUp.toFloat()
        return 1f - (1f - q) * (1f - q)
    }
    if (t < motionUp + motionStay) return 1f
    val q = (t - motionUp - motionStay) / motionDown.toFloat()
    if (q >= 1f) return 0f
    return 1f - q * q * (3f - 2f * q)
}

internal fun KeyboardView.updateMotion(k: Key, now: Long) {
    val t = now - k.liftAt
    if (t >= motionUp + motionStay + motionDown) k.liftAt = 0L
    val e = if (k.liftAt == 0L) 0f else envelope(t) * k.liftPow
    k.liftNow = k.h * e * when (trailMotion) {
        MOTION_PRESS -> -PRESS_PART
        MOTION_WAVE -> WAVE_PART
        MOTION_DOMINO -> DOMINO_PART
        else -> LIFT_PART
    }
    k.scaleNow = if (trailMotion == MOTION_PRESS) 1f - PRESS_SHRINK * e else 1f
}

/** Posun (a pri zamacknuti zmenseni) platna pro klavesu `k`. */
internal fun KeyboardView.applyMotion(canvas: Canvas, k: Key) {
    canvas.translate(0f, -k.liftNow)
    if (k.scaleNow != 1f) canvas.scale(k.scaleNow, k.scaleNow, k.vx + k.vw / 2f, k.y + k.h / 2f)
}
