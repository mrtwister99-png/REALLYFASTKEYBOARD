package cz.reallyfast

import android.graphics.Canvas
import cz.reallyfast.KeyboardView.Key
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp

// Efekt po klepnuti Guma a animace uspesneho slova 3D obrat.

/** Jak dlouho drzi klavesu "prst" v ukazce efektu Guma. */
internal const val RUBBER_DEMO_MS = 130L
private const val RUBBER_IN_MS = 70L
internal const val RUBBER_OUT_MS = 1300L
private const val RUBBER_FLAT = 0.3f
private const val RUBBER_WIDE = 0.13f

/** Cista logika (test SpringsTest). */
internal object Rubber {
    /** Zmacknuti 0..1 po `t` ms od stisku, kdyz prst jeste drzi. */
    fun pressed(t: Long): Float {
        val q = (t / RUBBER_IN_MS.toFloat()).coerceIn(0f, 1f)
        return 1f - (1f - q) * (1f - q)
    }

    /** Zmacknuti po `t` ms od pusteni: tlumeny kmit kolem nuly (zaporne = klavesa je vyssi a uzsi). */
    fun released(t: Long): Float {
        if (t <= 0L) return 1f
        if (t >= RUBBER_OUT_MS) return 0f
        return exp(-t / 260f) * cos(2f * PI.toFloat() * t / 380f) * (1f - t / RUBBER_OUT_MS.toFloat())
    }
}

/** Spocita roztazeni klavesy pro tento snimek; false = klavesa je v klidu. */
internal fun KeyboardView.updateRubber(k: Key, now: Long): Boolean {
    val t = now - k.rubberAt
    k.stretchX = 1f
    k.stretchY = 1f
    if (t < 0L) {
        frameAnimating = true
        return false
    }
    // Z klepnuti se stal tah: klavesu uz nikdo nedrzi, i kdyz ji nikdo nepustil.
    if (k.rubberUp == 0L && (!k.pressed || touchMode == T_SWIPE)) k.rubberUp = now
    // Rychle klepnuti: klavesa se nejdriv domackne, az pak pruzi.
    val up = if (k.rubberUp == 0L) 0L else maxOf(k.rubberUp, k.rubberAt + RUBBER_IN_MS)
    val s = if (up == 0L || now < up) {
        if (t < RUBBER_IN_MS || up != 0L) frameAnimating = true
        Rubber.pressed(t)
    } else {
        if (now - up >= RUBBER_OUT_MS || !animate) {
            k.rubberAt = 0L
            return false
        }
        frameAnimating = true
        Rubber.released(now - up)
    }
    k.stretchX = 1f + RUBBER_WIDE * s
    k.stretchY = 1f - RUBBER_FLAT * s
    return true
}

/** 3D obrat pismene kolem svisle osy; cista logika (test SpringsTest). */
internal object LetterTurn {
    const val STEP_MS = 130L
    private const val SPIN_MS = 1900L
    private const val FADE_MS = 750L
    /** Dve cele otacky. */
    const val DEGREES = 720f
    const val TOTAL_MS = SPIN_MS + FADE_MS

    /** Cela delka, kdyz barva mizi `by`krat dele. */
    fun total(by: Float): Long = SPIN_MS + (FADE_MS * by).toLong()

    /** Uhel ve stupnich: rozjede se, dojede a skonci presne po dvou celych otackach. */
    fun angle(t: Long): Float {
        val q = (t / SPIN_MS.toFloat()).coerceIn(0f, 1f)
        return DEGREES * q * q * (3f - 2f * q)
    }

    /** Sila barvy uspesneho slova: po dobu obratu naplno, pak plynule mizi. */
    fun strength(t: Long, by: Float = 1f): Float = when {
        t < 0L -> 0f
        t <= SPIN_MS -> 1f
        else -> (1f - (t - SPIN_MS) / (FADE_MS * by)).coerceIn(0f, 1f)
    }
}

/** Otoci platno kolem svisle osy jdouci bodem (x, y), s perspektivou podle velikosti znaku. Bez alokace. */
internal fun KeyboardView.applyTurn(canvas: Canvas, degrees: Float, x: Float, y: Float) {
    turnCamera.save()
    // Vzdalenost kamery je v palcich po 72 bodech; blizka kamera = vyraznejsi prostor.
    turnCamera.setLocation(0f, 0f, -(labelSize * 2.4f / 72f).coerceAtLeast(0.5f))
    turnCamera.rotateY(degrees)
    turnCamera.getMatrix(turnMatrix)
    turnCamera.restore()
    turnMatrix.preTranslate(-x, -y)
    turnMatrix.postTranslate(x, y)
    canvas.concat(turnMatrix)
}
