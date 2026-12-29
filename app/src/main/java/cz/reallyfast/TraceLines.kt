package cz.reallyfast

import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import cz.reallyfast.KeyboardView.Key
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

// Stopa "Random linka": kazda dvojice pismen, ktera prst projede za sebou, se spoji kratkou carkou pres mezeru mezi
// klavesami - z okraje jedne na okraj druhe, v nahodnem miste a sklonu. Mista jsou pripravena predem, kresleni nealokuje.

/** Cista logika (test TraceLinesTest). */
internal object LineTime {
    const val GROW_MS = 150L
    const val HOLD_MS = 420L
    const val OUT_MS = 260L
    private const val STEP_MS = 60L
    private const val SPREAD_MS = 700L

    /** Kam az carka doroste (0..1) `t` ms po vzniku. */
    fun grown(t: Long): Float {
        val q = 1f - (t / GROW_MS.toFloat()).coerceIn(0f, 1f)
        return 1f - q * q
    }

    /** Kolik carky uz od zacatku zmizelo (0..1) `t` ms po zacatku mizeni. */
    fun gone(t: Long): Float {
        val q = (t / OUT_MS.toFloat()).coerceIn(0f, 1f)
        return q * q
    }

    /** Za jak dlouho po konci tahu zacne mizet `i`-ta z `n` carek: po rade, ale dlouhy tah nezdrzuje. */
    fun wait(i: Int, n: Int): Long = HOLD_MS + i * min(STEP_MS, SPREAD_MS / max(1, n))

    /** Sklon carky (-0,3 az 0,3 vysky klavesy) z nahody 0..1: vetsinou mirny, obcas strmy. */
    fun tilt(rnd: Float): Float = (2f * rnd - 1f).let { it * it * it } * 0.3f

    /**
     * Konec carky v jedne ose na klavese `lo`..`hi`, kdyz druha klavesa lezi v `otherLo`..`otherHi`. Vedle sebe = okraj
     * klavesy (o `inset` dovnitr); prekryvaji-li se, nahodne misto `place` (0..1) v prekryvu posunute o `shift`.
     */
    fun end(lo: Float, hi: Float, otherLo: Float, otherHi: Float, inset: Float, place: Float, shift: Float): Float {
        val a = max(lo, otherLo) + inset
        val b = min(hi, otherHi) - inset
        if (b > a) return (a + (b - a) * place + shift).coerceIn(a, b)
        return if (lo + hi < otherLo + otherHi) hi - inset else lo + inset
    }
}

internal class TraceLines {
    private val fromX = FloatArray(MAX)
    private val fromY = FloatArray(MAX)
    private val toX = FloatArray(MAX)
    private val toY = FloatArray(MAX)
    private val mix = FloatArray(MAX)
    private val alt = BooleanArray(MAX)
    private val one = arrayOfNulls<Key>(MAX)
    private val two = arrayOfNulls<Key>(MAX)
    /** Kdy carka vznikla (0 = volne misto), kdy zacne mizet (0 = tah jeste trva) a kolikata v tahu je. */
    private val bornAt = LongArray(MAX)
    private val outAt = LongArray(MAX)
    private val order = IntArray(MAX)
    private var count = 0
    private var last: Key? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    /** Prst je na klavese `k`: od predchozi k ni vede nova carka. */
    fun reach(v: KeyboardView, k: Key, now: Long) {
        val from = last
        if (from === k) return
        last = k
        if (from == null) return
        // Rychly prst muze klavesu preskocit: carky vedou jen mezi sousedy, preskocene klavesy se dohledaji po ceste.
        val ax = from.vx + from.vw / 2f
        val ay = from.y + from.h / 2f
        val dx = k.vx + k.vw / 2f - ax
        val dy = k.y + k.h / 2f - ay
        val steps = (4f * max(abs(dx) / max(1f, k.vw), abs(dy) / max(1f, k.h))).toInt()
        var at: Key = from
        for (i in 1 until steps) {
            val mid = v.keyAt(ax + dx * i / steps, ay + dy * i / steps) ?: continue
            if (mid === at || mid === k || !mid.isLetter) continue
            link(v, at, mid, now)
            at = mid
        }
        link(v, at, k, now)
    }

    /** Mezi dvema klavesami je v jednom tahu nejvys jedna carka, i kdyz se prst vrati. */
    private fun link(v: KeyboardView, from: Key, k: Key, now: Long) {
        for (i in 0 until MAX) {
            if (bornAt[i] == 0L || outAt[i] != 0L) continue
            if ((one[i] === from && two[i] === k) || (one[i] === k && two[i] === from)) return
        }
        var slot = 0
        for (i in 0 until MAX) if (bornAt[i] < bornAt[slot]) slot = i
        val r = v.random
        val px = r.nextFloat()
        val py = r.nextFloat()
        val tilt = LineTime.tilt(r.nextFloat()) * k.h
        // Konec lezi kousek za hranou klavesy, aby bylo videt, ze carka klavesy spojuje.
        val ix = v.padX + k.vw * REACH
        val iy = v.padY + k.h * REACH
        fromX[slot] = LineTime.end(from.vx, from.vx + from.vw, k.vx, k.vx + k.vw, ix, px, -tilt)
        fromY[slot] = LineTime.end(from.y, from.y + from.h, k.y, k.y + k.h, iy, py, -tilt)
        toX[slot] = LineTime.end(k.vx, k.vx + k.vw, from.vx, from.vx + from.vw, ix, px, tilt)
        toY[slot] = LineTime.end(k.y, k.y + k.h, from.y, from.y + from.h, iy, py, tilt)
        one[slot] = from
        two[slot] = k
        mix[slot] = r.nextFloat()
        alt[slot] = v.isSecond(C2_TRACE_KEY, count)
        bornAt[slot] = now
        outAt[slot] = 0L
        order[slot] = count++
    }

    /** Konec tahu: jeho carky chvili zustanou a pak po rade zmizi, i kdyz uz jede dalsi tah. */
    fun end(now: Long, by: Float) {
        for (i in 0 until MAX) if (bornAt[i] != 0L && outAt[i] == 0L) outAt[i] = now + LineTime.wait(order[i], count).stretch(by)
        count = 0
        last = null
    }

    fun clear() {
        bornAt.fill(0L)
        count = 0
        last = null
    }

    fun busy(): Boolean {
        for (at in bornAt) if (at != 0L) return true
        return false
    }

    /** Vraci true, dokud se neco hybe. */
    fun draw(v: KeyboardView, canvas: Canvas, now: Long): Boolean {
        var moving = false
        val wide = (1.4f + v.trailWidthDp * 0.55f) * v.density
        for (i in 0 until MAX) {
            if (bornAt[i] == 0L) continue
            val out = if (outAt[i] == 0L) -1L else now - outAt[i]
            if (out >= LineTime.OUT_MS.stretch(v.traceTime) || (out >= 0L && !v.animate)) {
                bornAt[i] = 0L
                continue
            }
            val a = LineTime.gone((max(0L, out) / v.traceTime).toLong())
            val b = if (v.animate) LineTime.grown(now - bornAt[i]) else 1f
            if (outAt[i] != 0L || b < 1f) moving = true
            val dx = toX[i] - fromX[i]
            val dy = toY[i] - fromY[i]
            v.applyRainbow(fromX[i] + dx / 2f)
            val first = if (v.passedKeyCol != 0) v.passedKeyCol else v.keyAccent
            val c = when {
                v.traceKeyCol2 == 0 -> first
                v.traceKeyNext -> if (alt[i]) v.traceKeyCol2 else first
                else -> Theme.blend(first, v.traceKeyCol2, mix[i])
            } and 0x00FFFFFF
            val x0 = fromX[i] + dx * a
            val y0 = fromY[i] + dy * a
            val x1 = fromX[i] + dx * b
            val y1 = fromY[i] + dy * b
            // Mekky okraj, aby carka vynikla i na klavese podobne barvy.
            paint.color = c or (70 shl 24)
            paint.strokeWidth = wide * 1.6f
            canvas.drawLine(x0, y0, x1, y1, paint)
            paint.color = c or (0xFF shl 24)
            paint.strokeWidth = wide
            canvas.drawLine(x0, y0, x1, y1, paint)
        }
        return moving
    }

    private companion object {
        const val MAX = 64
        /** Jak daleko za hranu klavesy carka zasahuje (dil jeji sirky a vysky). */
        const val REACH = 0.05f
    }
}

/** Konec tahu pro stopu "Random linka". */
internal fun KeyboardView.endLines(now: Long = SystemClock.uptimeMillis()) {
    lineFx.end(now, traceTime)
}
