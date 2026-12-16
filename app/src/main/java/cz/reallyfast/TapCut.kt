package cz.reallyfast

import android.graphics.Canvas
import cz.reallyfast.KeyboardView.Key
import kotlin.math.cos
import kotlin.math.sin

// Efekt po klepnuti "Rez": klavesa se rozpuli, pulky odpadnou a narodi se nova.

/**
 * Styl "rez" po dopadu slova: kazde pismeno se rozrizne ve 30-70 % vysky (nahodny sklon rezu) a obe poloviny
 * odpadnou od rezu (nahoru/dolu kolmo na rez, k tomu tiaz a nahodne natoceni). `q` = 0..1 postup padani. Bez alokace.
 */
/** Meritko klavesy po rezu: 0 behem letu pulek a prodlevy, pak se klavesa narodi (s malym presahem). */
internal fun cutScale(t: Long): Float {
    if (t < CUT_FLY_MS + CUT_GAP_MS) return 0f
    val q = ((t - CUT_FLY_MS - CUT_GAP_MS) / CUT_BORN_MS.toFloat()).coerceIn(0f, 1f)
    val x = q - 1f
    return 1f + 2.70158f * x * x * x + 1.70158f * x * x
}

/** Dve pulky klavesy (se znakem) se rozletí do stran, padaji a miznou. Bez alokace. */
internal fun KeyboardView.drawCutHalves(canvas: Canvas, k: Key, cx: Float, cy: Float, hw: Float, hh: Float, radius: Float, q: Float, color: Int, fg: Int, outline: Int, upper: Boolean) {
    val ease = q * q
    val reach = hw * 0.9f * q
    val fall = hh * 2.2f * ease
    val a = (255f * (1f - ease)).toInt().coerceIn(0, 255)
    val rad = Math.toRadians(k.cutTilt.toDouble())
    val nx = cos(rad).toFloat()
    val ny = sin(rad).toFloat()
    val big = (hw + hh) * 2f
    for (half in 0..1) {
        val dir = if (half == 0) -1f else 1f
        canvas.save()
        canvas.translate(nx * reach * dir, ny * reach * dir + fall)
        canvas.rotate(dir * 18f * q, cx, cy)
        canvas.rotate(k.cutTilt, cx, cy)
        if (half == 0) canvas.clipRect(cx - big, cy - big, cx, cy + big) else canvas.clipRect(cx, cy - big, cx + big, cy + big)
        canvas.rotate(-k.cutTilt, cx, cy)
        // Klavesa bez vyplne: rozpuli se jen znak.
        if (keyFill || secondKeyFill(k) || (k.isDigit && (digitKeyCol != 0 || digitKeyCol2 != 0))) {
            fill.color = (color and 0x00FFFFFF) or (a shl 24)
            rect.set(cx - hw, cy - hh, cx + hw, cy + hh)
            canvas.drawRoundRect(rect, radius, radius, fill)
        }
        if (k.kind == KIND_CHAR) {
            textPaint.color = (fg and 0x00FFFFFF) or (a shl 24)
            textPaint.typeface = labelFace
            textPaint.textSize = labelSize
            val n = labelChars(k.label, upper)
            if (outline != 0) drawCharOutline(canvas, cx, cy - (textPaint.ascent() + textPaint.descent()) / 2f, n, outline)
            canvas.drawText(charBuf, 0, n, cx, cy - (textPaint.ascent() + textPaint.descent()) / 2f, textPaint)
            textPaint.typeface = baseFace
        }
        canvas.restore()
    }
}
