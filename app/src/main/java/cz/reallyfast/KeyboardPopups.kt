package cz.reallyfast

import android.graphics.Canvas
import cz.reallyfast.KeyboardView.Companion.MACRO_ITEM
import android.os.SystemClock
import cz.reallyfast.KeyboardView.Companion.MODE_LETTERS
import cz.reallyfast.KeyboardView.Companion.PREVIEW_IN_MS
import cz.reallyfast.KeyboardView.Companion.PREVIEW_OUT_MS
import cz.reallyfast.KeyboardView.Companion.SHIFT_OFF
import cz.reallyfast.KeyboardView.Companion.STACK_MS
import kotlin.math.max
import kotlin.math.min

// Bublina nad klavesou a nabidky znaku.
// Presunuto z KeyboardView.kt (rozsireni tridy), kresleni nealokuje.

/** Bublina s pismenem nad stisknutou klavesou. Vraci true, dokud bezi animace. */
internal fun KeyboardView.drawPreview(canvas: Canvas, now: Long): Boolean {
    val k = previewKey ?: return false
    var a = 1f
    var running = false
    if (animate) {
        if (previewEndedAt == 0L) {
            a = min(1f, (now - previewStartedAt) / PREVIEW_IN_MS)
            running = a < 1f
        } else {
            a = 1f - (now - previewEndedAt) / PREVIEW_OUT_MS
            running = true
        }
    } else if (previewEndedAt != 0L) {
        a = 0f
    }
    if (a <= 0f) {
        previewKey = null
        return false
    }
    tintBubbles(k.vx + k.vw / 2f)
    val w = max(k.vw * 1.25f, 44f * density)
    val h = rowH * 1.02f
    val cx = (k.vx + k.vw / 2f).coerceIn(w / 2f + density, width - w / 2f - density)
    val bottom = k.y + 2f * density
    val top = max(-overflowTop.toFloat() + 2f * density, bottom - h)
    val grow = 0.85f + 0.15f * a
    val hw = w / 2f * grow
    val mid = (top + bottom) / 2f
    val hh = (bottom - top) / 2f * grow
    val alpha = (255f * a).toInt().coerceIn(0, 255)
    if (drawShadow) {
        fill.color = (theme.keyShadow and 0x00FFFFFF) or (alpha shl 24)
        rect.set(cx - hw, mid - hh + shadowOffset, cx + hw, mid + hh + shadowOffset)
        canvas.drawRoundRect(rect, keyRadius * 1.3f, keyRadius * 1.3f, fill)
    }
    fill.color = (popupFill and 0x00FFFFFF) or (alpha shl 24)
    rect.set(cx - hw, mid - hh, cx + hw, mid + hh)
    canvas.drawRoundRect(rect, keyRadius * 1.3f, keyRadius * 1.3f, fill)
    textPaint.color = (popupFg and 0x00FFFFFF) or (alpha shl 24)
    textPaint.textSize = min(rowH * 0.56f, unitW * 0.72f)
    val n = labelChars(k.label, shiftState != SHIFT_OFF && mode == MODE_LETTERS)
    textPaint.typeface = if (k.isDigit) digitFace else labelFace
    // Obrys znaku ma i bublina po klepnuti: barva po klepnuti, jinak vychozi.
    val digitOwn = k.isDigit && digitCharOutlineOn
    var outline = if (digitOwn && digitCharOutlineCol != 0) digitCharOutlineCol
        else if (charOutlineOn || digitOwn) (if (charOutlineCol != 0) charOutlineCol else if (outlineCol != 0) outlineCol else keyAccent)
        else 0
    // Duha: odstin podle klavesy (bez prepsani ostatnich barev snimku).
    if (outline != 0 && !(digitOwn && digitCharOutlineCol != 0) && rbMask and KeyboardView.RB_CHAR_OUTLINE != 0L) {
        outline = rainbow((k.vx + k.vw / 2f) / max(1f, width.toFloat()))
    }
    if (tapCharOutlineCol != 0) outline = tapCharOutlineCol
    val baseline = mid - (textPaint.ascent() + textPaint.descent()) / 2f
    if (outline != 0) drawCharOutline(canvas, cx, baseline, n, outline)
    canvas.drawText(charBuf, 0, n, cx, baseline, textPaint)
    textPaint.typeface = baseFace
    return running
}

internal fun KeyboardView.drawPopup(canvas: Canvas) {
    val source = popupKey ?: return
    if (popupAlts.isEmpty()) return
    tintBubbles(source.vx + source.vw / 2f)
    if (popupVertical) {
        drawStackPopup(canvas)
        return
    }
    val n = min(popupAlts.size, popupCellX.size)
    val radius = keyRadius
    val inset = 2f * density
    textPaint.textSize = min(rowH * 0.42f, unitW * 0.55f)
    textPaint.typeface = labelFace
    for (i in 0 until n) {
        val left = popupCellX[i] + inset
        val top = popupCellY[i] + inset
        val right = popupCellX[i] + popupCell - inset
        val bottom = popupCellY[i] + rowH - inset
        if (drawShadow) {
            fill.color = theme.keyShadow
            rect.set(left, top + shadowOffset, right, bottom + shadowOffset)
            canvas.drawRoundRect(rect, radius, radius, fill)
        }
        rect.set(left, top, right, bottom)
        fill.color = altsFill
        canvas.drawRoundRect(rect, radius, radius, fill)
        if (i == popupSel) {
            fill.color = altsSelFill
            canvas.drawRoundRect(rect, radius, radius, fill)
            textPaint.color = altsSelFg
        } else {
            textPaint.color = altsFg
        }
        if (popupAlts[i] == MACRO_ITEM) {
            val face = faceBitmaps[popupMacroFace]
            if (face != null) drawMacroImage(canvas, face, (left + right) / 2f, (top + bottom) / 2f, (right - left) / 2f, (bottom - top) / 2f, false)
        } else {
            canvas.drawText(popupAlts[i], (left + right) / 2f, (top + bottom) / 2f - (textPaint.ascent() + textPaint.descent()) / 2f, textPaint)
        }
    }
    textPaint.typeface = baseFace
}

/** Svisla nabidka: klavesa se z dolni hrany natahne nahoru a ukaze znaky nad sebou, bunky jsou oddelene jemnou carou. */
internal fun KeyboardView.drawStackPopup(canvas: Canvas) {
    val k = popupKey ?: return
    val n = popupAlts.size
    val radius = keyRadius * 1.3f
    val bottom = k.y + rowH - padY
    val nowMs = SystemClock.uptimeMillis()
    val closing = popupEndAt != 0L
    val q = if (closing) (1f - (nowMs - popupEndAt) / STACK_MS).coerceIn(0f, 1f)
    else if (animate) ((nowMs - popupStart) / STACK_MS).coerceIn(0f, 1f) else 1f
    if (closing && q <= 0f) {
        // Natazena klavesa je zpet na vychozi poloze: nabidka zmizi.
        popupKey = null
        popupVertical = false
        popupEndAt = 0L
        return
    }
    val e = 1f - (1f - q) * (1f - q)
    val full = popupCell * n - padY
    val top = bottom - full * e
    val left = k.vx + padX
    val right = k.vx + k.vw - padX
    if (q < 1f || closing) postInvalidateOnAnimation()
    if (drawShadow) {
        fill.color = theme.keyShadow
        rect.set(left, top + shadowOffset, right, bottom + shadowOffset)
        canvas.drawRoundRect(rect, radius, radius, fill)
    }
    rect.set(left, top, right, bottom)
    fill.color = altsFill
    canvas.drawRoundRect(rect, radius, radius, fill)
    textPaint.textSize = min(rowH * 0.42f, unitW * 0.55f)
    textPaint.typeface = labelFace
    for (i in 0 until n) {
        val cellBottom = bottom - popupCell * i + (if (i == 0) 0f else padY)
        val cellTop = cellBottom - popupCell + (if (i == 0) padY else 0f)
        if (cellTop < top - 1f) continue
        val cy = (cellTop + cellBottom) / 2f
        if (i == popupSel) {
            rect.set(left + 3 * density, cellTop + 3 * density, right - 3 * density, cellBottom - 3 * density)
            fill.color = altsSelFill
            canvas.drawRoundRect(rect, radius * 0.75f, radius * 0.75f, fill)
            textPaint.color = altsSelFg
        } else {
            textPaint.color = altsFg
        }
        val face = if (popupAlts[i] == MACRO_ITEM) faceBitmaps[popupMacroFace] else null
        if (face != null) drawMacroImage(canvas, face, (left + right) / 2f, cy, (right - left) / 2f, popupCell / 2f, false)
        else canvas.drawText(popupAlts[i], (left + right) / 2f, cy - (textPaint.ascent() + textPaint.descent()) / 2f, textPaint)
        if (i < n - 1 && i != popupSel && i + 1 != popupSel) {
            // Jemna cara mezi znaky.
            fill.color = (altsFg and 0x00FFFFFF) or 0x44000000
            canvas.drawRect(left + 10 * density, cellTop - density * 0.5f, right - 10 * density, cellTop + density * 0.5f, fill)
        }
    }
    textPaint.typeface = baseFace
}
