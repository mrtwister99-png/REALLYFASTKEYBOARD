package cz.reallyfast

import android.graphics.Canvas
import cz.reallyfast.KeyboardView.Key

// Efekt po klepnuti "Plazma": vlna pres klavesu.

/** Druha barva k `first` (barva efektu <-> druha barva); u duhy nahodny odstin. */
internal fun KeyboardView.makePlasma(): PlasmaFx? = try {
    PlasmaFx()
} catch (_: Throwable) {
    null
}

/** Kresli se jen pres tuhle klavesu; po dobehnuti se vynuluje. */
internal fun KeyboardView.drawPlasma(canvas: Canvas, k: Key, now: Long, cx: Float, cy: Float, hw: Float, hh: Float, radius: Float, nc: Int) {
    if (k.plasmaAt != 0L) {
        // Plazma: shader jen pres tuhle klavesu, pak nic.
        val pt = now - k.plasmaAt
        val fx = plasma
        if (pt >= PLASMA_MS || fx == null) {
            k.plasmaAt = 0L
        } else if (pt >= 0L) {
            frameAnimating = true
            val pc2 = if (k.fxCol2 != 0) (if (nc == k.fxCol2) neon else k.fxCol2) else Theme.blend(nc, WHITE, 0.55f)
            fx.draw(canvas, cx - hw, cy - hh, hw * 2f, hh * 2f, radius, pt / PLASMA_MS.toFloat(), k.plasmaX, k.plasmaY, nc, pc2)
        }
    }
}
