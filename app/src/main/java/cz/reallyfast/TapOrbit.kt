package cz.reallyfast

import android.graphics.Canvas
import cz.reallyfast.KeyboardView.Key
import kotlin.math.max
import kotlin.math.min

// Efekt po klepnuti "Obvod": zarici obrys obehne klavesu a vrati se.

/** Kresli se uvnitr klavesy; po dobehnuti se vynuluje. */
internal fun KeyboardView.drawOrbit(canvas: Canvas, k: Key, now: Long, cx: Float, cy: Float, hw: Float, hh: Float, radius: Float, nc: Int) {
    if (k.orbitAt != 0L) {
        // Obvod: zarici obrys (shader) probehne po cele klavese od nahodneho bodu (0 az 100 %), pak zhasne.
        val ot = now - k.orbitAt
        if (ot >= ORBIT_TOTAL_MS) {
            k.orbitAt = 0L
        } else {
            frameAnimating = true
            val run = min(1f, ot / ORBIT_RUN_MS.toFloat())
            // Po dojeti chvili pocka a pak se obrys vrati zpatky, az klavesa zustane jako predtim.
            val back = ((ot - ORBIT_RUN_MS - ORBIT_HOLD_MS) / ORBIT_BACK_MS.toFloat()).coerceIn(0f, 1f)
            val prog = (1f - (1f - run) * (1f - run)) * (1f - back * back * (3f - 2f * back))
            val sw = max(outlineW, density) + 2f * density
            val ofx = orbitFx
            if (ofx != null && ot >= 0L) {
                val oc2 = if (k.fxCol2 != 0) k.fxCol2 else Theme.blend(nc, WHITE, 0.5f)
                // Svit zustava uvnitr klavesy.
                if (prog > 0.005f) ofx.draw(canvas, cx - hw, cy - hh, 2f * hw, 2f * hh, radius, 0f, sw, 1f, k.orbitStart, prog, nc, oc2)
            }
        }
    }
}
