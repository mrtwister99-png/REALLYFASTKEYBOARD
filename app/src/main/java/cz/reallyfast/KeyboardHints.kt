package cz.reallyfast

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import cz.reallyfast.KeyboardView.Companion.CUT_FLY_MS
import cz.reallyfast.KeyboardView.Companion.CUT_GAP_MS
import cz.reallyfast.KeyboardView.Companion.HINT_BASE_DP
import cz.reallyfast.KeyboardView.Companion.KIND_CHAR
import cz.reallyfast.KeyboardView.Companion.LABEL_BASE_DP
import cz.reallyfast.KeyboardView.Companion.SPOT_HINT
import cz.reallyfast.KeyboardView.Key
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// Male napovedy na klavesach.
// Presunuto z KeyboardView.kt (rozsireni tridy), kresleni nealokuje.

/** Napovedy a obrazky maker ve druhem pruchodu. */
internal fun KeyboardView.drawHintPass(canvas: Canvas, now: Long, radius: Float) {
    // Napovedy ve druhem pruchodu: napoveda za okrajem klavesy nesmi zakryt sousedni klavesa kreslena pozdeji.
    if (drawHints || hintFocus) {
        for (ki in keys.indices) {
            val k = keys[ki]
            if (k.kind != KIND_CHAR || k.macro != null || k.holdMacro != null) continue
            val hintText = if (k === hintSample) "1" else k.hint
            if (hintText.isEmpty()) continue
            if (drawCutHint(canvas, k, hintText, now, radius)) continue
            canvas.save()
            applyMotion(canvas, k)
            drawHint(canvas, k, hintText, if (k.changedAt == 0L) 0f else pressAmount(k, now), radius)
            canvas.restore()
        }
    }
    // Makro na podrzeni: obrazek makra na pozici napovedy. Skryje se s napovedami.
    if (drawHints || hintFocus) for (hi in keys.indices) {
        val k = keys[hi]
        if (k.kind != KIND_CHAR || k.macro != null || k.holdMacro == null) continue
        drawHint(canvas, k, "", if (k.changedAt == 0L) 0f else pressAmount(k, now), radius, faceBitmaps[k.macroFace])
    }
}

/**
 * Rez: napoveda se rozpuli stejne jako klavesa, pulky spadnou a pak je napoveda skryta, dokud se klavesa nenarodi.
 * Vraci true, kdyz napovedu kreslila (nebo ji skryla); false = nakreslit normalne.
 */
internal fun KeyboardView.drawCutHint(canvas: Canvas, k: Key, text: String, now: Long, radius: Float): Boolean {
    if (k.cutAt == 0L) return false
    val t = now - k.cutAt
    if (t < 0L || t >= CUT_FLY_MS + CUT_GAP_MS) return false
    if (t >= CUT_FLY_MS) return true
    val q = t / CUT_FLY_MS.toFloat()
    val ease = q * q
    val cx = k.vx + k.vw / 2f
    val cy = k.y + k.h / 2f
    val hw = k.vw / 2f - padX
    val hh = k.h / 2f - padY
    val rad = Math.toRadians(k.cutTilt.toDouble())
    val nx = cos(rad).toFloat()
    val ny = sin(rad).toFloat()
    val reach = hw * 0.9f * q
    val fall = hh * 2.2f * ease
    val big = (hw + hh) * 2f
    for (half in 0..1) {
        val dir = if (half == 0) -1f else 1f
        canvas.save()
        canvas.translate(nx * reach * dir, ny * reach * dir + fall)
        canvas.rotate(dir * 18f * q, cx, cy)
        canvas.rotate(k.cutTilt, cx, cy)
        if (half == 0) canvas.clipRect(cx - big, cy - big, cx, cy + big) else canvas.clipRect(cx, cy - big, cx + big, cy + big)
        canvas.rotate(-k.cutTilt, cx, cy)
        drawHint(canvas, k, text, 0f, radius)
        canvas.restore()
    }
    return true
}

internal fun KeyboardView.drawHint(canvas: Canvas, k: Key, text: String, p: Float, radius: Float, bitmap: Bitmap? = null) {
    val scale = 1f - 0.04f * p
    val cx = k.vx + k.vw / 2f
    val cy = k.y + k.h / 2f
    val hw = (k.vw / 2f - padX) * scale
    val hh = (k.h / 2f - padY) * scale
    val blink = if (frameSpotOn && spotMode == SPOT_HINT && spotPick?.invoke(k) == true) spotAlpha(SystemClock.uptimeMillis()) else 0f
    // Napoveda muze mit vlastni barvu na stope, u uspesneho slova a po klepnuti (v tomto poradi se prekryvaji).
    var color = hintColor
    if (traceHintCol != 0 && k.hintTrace > 0f) color = mixArgb(color, traceHintCol, k.hintTrace)
    if (doneHintCol != 0 && k.hintDone > 0f) color = mixArgb(color, doneHintCol, k.hintDone)
    if (tapHintCol != 0 && k.hintTap > 0f) color = mixArgb(color, tapHintCol, k.hintTap)
    textPaint.color = if (blink > 0f) Theme.blend(color, theme.accent, blink) else color
    textPaint.textSize = HINT_BASE_DP * density * hintScale
    // Zaobleny roh ukroji d = r * (1 - 1/sqrt2); posun dovnitr jen blizko rohu.
    val atX = if (k.hintLockX.isNaN()) hintX else k.hintLockX
    val atY = if (k.hintLockY.isNaN()) hintY else k.hintLockY
    val fx = min(1f, abs(2f * atX - 1f))
    val fy = min(1f, abs(2f * atY - 1f))
    val d = min(radius, min(hw, hh)) * 0.2929f * fx * fy
    // Poloha napovedy se nemeni s velikosti znaku (pevny zaklad), znak se zase nehybe podle napovedy.
    val pb = LABEL_BASE_DP * density
    val xL = cx - (hw - pb * 0.34f - d)
    val xR = cx + (hw - pb * 0.34f - d)
    val yT = cy - hh + pb * 0.52f + d
    val yB = cy + hh - pb * 0.22f - d
    val x = (xL + (xR - xL) * atX).coerceIn(k.vx - padX, k.vx + k.vw + padX)
    val y = (yT + (yB - yT) * atY).coerceIn(k.y - padY, k.y + k.h + padY)
    if (text.isEmpty() && bitmap != null) {
        // Makro na podrzeni: maly obrazek makra na miste napovedy (hybe se spolu s ni).
        val bh = HINT_BASE_DP * 1.09f * density * hintScale // stejne velke jako znak napovedy
        val bw = bh * bitmap.width / bitmap.height
        val by = y - bh * 0.35f
        rect.set(x - bw / 2f, by - bh / 2f, x + bw / 2f, by + bh / 2f)
        bitmapPaint.alpha = 255
        canvas.drawBitmap(bitmap, null, rect, bitmapPaint)
        return
    }
    textPaint.typeface = hintFace
    canvas.drawText(text, x, y, textPaint)
    textPaint.typeface = labelFace
}
