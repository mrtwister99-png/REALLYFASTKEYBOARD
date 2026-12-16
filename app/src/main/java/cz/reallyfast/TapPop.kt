package cz.reallyfast

import android.graphics.Canvas
import cz.reallyfast.KeyboardView.Key

// Efekt po klepnuti "Vybuch": jiskry a kusy vyplne klavesy.

/** Jeden pruchod shaderu pres plochu s casticemi. */
internal fun KeyboardView.drawPopSparks(canvas: Canvas, k: Key, cx: Float, cy: Float, hw: Float, hh: Float, radius: Float, nc: Int, popTime: Long) {
    // Vybuch: jiskry a vetsi kusy vyplne klavesy, jeden pruchod shaderu pres plochu s casticemi.
    val pfx = popFx
    if (pfx != null) {
        val baseCol = if (k.isDigit && digitKeyCol != 0) digitKeyCol else baseKey
        pfx.draw(canvas, cx, cy, popTime.toFloat(), k.popSeed * 1000f, hw, hh, density, radius, nc, baseCol)
    }
}
