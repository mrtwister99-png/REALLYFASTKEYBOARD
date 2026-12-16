package cz.reallyfast

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.hypot
import kotlin.math.min

// Obrazovka diktovani nad klavesnici.

/** Svisla poloha mikrofonu na obrazovce diktovani (pri pauze vys, aby se pod nej vesel Play). */
internal fun KeyboardView.voiceCy(): Float = height * (if (voicePaused) 0.34f else 0.44f)

internal fun KeyboardView.voiceBase(): Float = min(width, height) * 0.13f

internal fun KeyboardView.playCy(): Float = voiceCy() + voiceBase() * 0.9f * 1.35f + 30f * density

internal fun KeyboardView.inPlayButton(x: Float, y: Float): Boolean =
    hypot(x - width / 2f, y - playCy()) <= 30f * density

internal fun KeyboardView.voiceAgainRect(): RectF {
    val w = 64f * density; val h = 64f * density; val right = width - 6f * density; val cy = height * 0.5f
    voiceAgainBox.set(right - w, cy - h / 2f, right, cy + h / 2f)
    return voiceAgainBox
}

internal fun KeyboardView.inVoiceAgainButton(x: Float, y: Float): Boolean {
    val r = voiceAgainRect()
    return x >= r.left - 8f * density && x <= r.right + 8f * density && y >= r.top - 8f * density && y <= r.bottom + 8f * density
}

/** Popisek rezimu diktovani: nahore uprostred, ve vysce tlacitek smazani a zavreni. */
internal fun KeyboardView.voiceModeRect(): RectF {
    val w = 96f * density; val h = 32f * density; val cx = width / 2f; val cy = 32f * density
    voiceModeBox.set(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f)
    return voiceModeBox
}

internal fun KeyboardView.inVoiceMode(x: Float, y: Float): Boolean {
    if (voiceModeLabel.isEmpty()) return false
    val r = voiceModeRect()
    return x >= r.left - 6f * density && x <= r.right + 6f * density && y >= r.top - 6f * density && y <= r.bottom + 6f * density
}

/** Nastavi tah pro obrys tlacitek diktovani: barva textu, at jsou videt na svetlem i tmavem vzhledu. */
private fun KeyboardView.voiceOutline() {
    stroke.style = Paint.Style.STROKE
    stroke.color = theme.text
    stroke.strokeWidth = 1.5f * density
}

/** Prekryti behem diktovani: mikrofon v kruhu, ktery roste a zmensuje se s hlasem. */
internal fun KeyboardView.drawVoice(canvas: Canvas): Boolean {
    if (!dictating) {
        shownLevel = 0f
        return false
    }
    shownLevel += (voiceLevel.coerceIn(0f, 1f) - shownLevel) * 0.28f
    fill.color = (theme.background and 0x00FFFFFF) or (0xD8 shl 24)
    canvas.drawRect(0f, skipTopPx.toFloat(), width.toFloat(), height.toFloat(), fill)
    val cx = width / 2f
    val cy = voiceCy()
    val base = voiceBase()
    val labelY: Float
    if (voicePaused) {
        // Pauza: mikrofon bez pulzovani a ztlumeny, pod nim kulate tlacitko Play.
        val r = base * 0.9f
        fill.color = Theme.blend(theme.accent, theme.background, 0.6f)
        canvas.drawCircle(cx, cy, r, fill)
        stroke.color = Theme.blend(theme.onAccent, theme.background, 0.35f)
        stroke.strokeWidth = 2.2f * density
        drawMic(canvas, cx, cy, r * 0.42f)
        voiceOutline()
        canvas.drawCircle(cx, cy, r, stroke)
        val py = playCy()
        val pr = 26f * density
        fill.color = theme.accent
        canvas.drawCircle(cx, py, pr, fill)
        voiceOutline()
        canvas.drawCircle(cx, py, pr, stroke)
        val s = 13f * density
        path.reset()
        path.moveTo(cx - s * 0.45f, py - s * 0.8f)
        path.lineTo(cx - s * 0.45f, py + s * 0.8f)
        path.lineTo(cx + s * 0.85f, py)
        path.close()
        fill.color = theme.onAccent
        canvas.drawPath(path, fill)
        labelY = py + pr + 24f * density
    } else {
        val r = base * (1f + 0.75f * shownLevel)
        fill.color = (theme.accent and 0x00FFFFFF) or (0x38 shl 24)
        canvas.drawCircle(cx, cy, r * 1.45f, fill)
        fill.color = theme.accent
        canvas.drawCircle(cx, cy, r, fill)
        stroke.color = theme.onAccent
        stroke.strokeWidth = 2.2f * density
        drawMic(canvas, cx, cy, r * 0.42f)
        labelY = cy + base * 2.75f
    }
    if (voiceLabel.isNotEmpty()) {
        textPaint.color = theme.text
        textPaint.textSize = min(rowH * 0.3f, 16f * density * fontScale)
        canvas.drawText(voiceLabel, cx, labelY, textPaint)
    }
    if (voiceModeLabel.isNotEmpty()) {
        val mr = voiceModeRect()
        fill.color = theme.key
        canvas.drawRoundRect(mr, mr.height() / 2f, mr.height() / 2f, fill)
        voiceOutline()
        canvas.drawRoundRect(mr, mr.height() / 2f, mr.height() / 2f, stroke)
        textPaint.color = theme.text
        val ts = min(rowH * 0.3f, 14f * density * fontScale)
        textPaint.textSize = ts
        canvas.drawText(voiceModeLabel, mr.centerX(), mr.centerY() + ts * 0.35f, textPaint)
    }
    // Tlacitko smazani vlevo nahore.
    val by = 32f * density
    val dx = 32f * density
    fill.color = theme.key
    canvas.drawCircle(dx, by, 20f * density, fill)
    voiceOutline()
    canvas.drawCircle(dx, by, 20f * density, stroke)
    stroke.color = theme.text
    stroke.strokeWidth = 1.7f * density
    stroke.style = Paint.Style.STROKE
    drawBackspaceIcon(canvas, dx + 0.1f * 6f * density, by, 6f * density)
    // Tlacitko zavreni (X) vpravo nahore.
    val bx = width - 32f * density
    fill.color = theme.key
    canvas.drawCircle(bx, by, 20f * density, fill)
    voiceOutline()
    canvas.drawCircle(bx, by, 20f * density, stroke)
    stroke.color = theme.text
    stroke.strokeWidth = 2f * density
    val d = 7f * density
    canvas.drawLine(bx - d, by - d, bx + d, by + d, stroke)
    canvas.drawLine(bx + d, by - d, bx - d, by + d, stroke)
    val ar = voiceAgainRect()
    fill.color = theme.key
    canvas.drawCircle(ar.centerX(), ar.centerY(), ar.width() / 2f, fill)
    voiceOutline()
    canvas.drawCircle(ar.centerX(), ar.centerY(), ar.width() / 2f, stroke)
    // Odeslat: jen zelena sipka doprava (vyplneny trojuhelnik s vykrojem).
    val iconS = 15f * density
    val iconCx = ar.centerX()
    val iconCy = ar.centerY()
    path.reset()
    path.moveTo(iconCx - iconS * 0.8f, iconCy - iconS * 0.8f)
    path.lineTo(iconCx + iconS * 0.9f, iconCy)
    path.lineTo(iconCx - iconS * 0.8f, iconCy + iconS * 0.8f)
    path.lineTo(iconCx - iconS * 0.35f, iconCy)
    path.close()
    fill.color = 0xFF22C55E.toInt()
    canvas.drawPath(path, fill)
    return true
}
