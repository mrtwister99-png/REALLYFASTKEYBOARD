package cz.reallyfast

import android.graphics.Canvas
import cz.reallyfast.KeyboardView.Key
import kotlin.math.max
import kotlin.math.min

// Efekt po klepnuti "Obvod": zarici cara vyjede ze stredu klavesy na hranu, obehne klavesu, vrati se kolem klavesy a zajede zpet do stredu.

/** Kresli se uvnitr klavesy; po dobehnuti se vynuluje. */
internal fun KeyboardView.drawOrbit(canvas: Canvas, k: Key, now: Long, cx: Float, cy: Float, hw: Float, hh: Float, radius: Float, nc: Int) {
    if (k.orbitAt != 0L) {
        // Obvod: zarici obrys (shader) probehne po cele klavese od nahodneho bodu (0 az 100 %), pak zhasne.
        val ot = now - k.orbitAt
        if (ot >= ORBIT_TOTAL_MS) {
            k.orbitAt = 0L
        } else {
            frameAnimating = true
            // Casy: vyjeti ze stredu na hranu, okruh, klid, zpetny okruh, navrat do stredu.
            val ease = { x: Float -> val c = x.coerceIn(0f, 1f); c * c * (3f - 2f * c) }
            val runStart = ORBIT_IN_MS
            val holdStart = runStart + ORBIT_RUN_MS
            val backStart = holdStart + ORBIT_HOLD_MS
            val outStart = backStart + ORBIT_BACK_MS
            val radial = if (ot < outStart) ease(ot / ORBIT_IN_MS.toFloat()) else 1f - ease((ot - outStart) / ORBIT_OUT_MS.toFloat())
            val prog = when {
                ot < runStart -> 0f
                ot < holdStart -> ease((ot - runStart) / ORBIT_RUN_MS.toFloat())
                ot < backStart -> 1f
                ot < outStart -> 1f - ease((ot - backStart) / ORBIT_BACK_MS.toFloat())
                else -> 0f
            }
            val sw = max(outlineW, density) + 2f * density
            val ofx = orbitFx
            if (ofx != null && ot >= 0L) {
                val oc2 = if (k.fxCol2 != 0) k.fxCol2 else Theme.blend(nc, WHITE, 0.5f)
                // Svit zustava uvnitr klavesy.
                if (prog > 0.005f || radial > 0.005f) ofx.draw(canvas, cx - hw, cy - hh, 2f * hw, 2f * hh, radius, 0f, sw, 1f, k.orbitStart, prog, radial, nc, oc2)
            }
        }
    }
}
