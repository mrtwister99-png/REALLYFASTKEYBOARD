package cz.reallyfast

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.os.SystemClock
import cz.reallyfast.KeyboardView.Companion.GHOST_BANNER_MS
import cz.reallyfast.KeyboardView.Companion.GHOST_IN_MS
import cz.reallyfast.KeyboardView.Companion.GHOST_OUT_MS
import cz.reallyfast.KeyboardView.Companion.KIND_SPACE
import kotlin.math.min

// Vzhled ghost modu na klavesnici: fialove okraje, napis a odpocet v mezerniku a bezici hlasky.

private const val GHOST_TEXT_ON_DARK = 0xFFC4B5FD.toInt()
private const val GHOST_TEXT_ON_LIGHT = 0xFF5B21B6.toInt()

internal fun KeyboardView.showGhost(clock: String) {
    ghostLabel = context.getString(R.string.ghost_label)
    ghostClock = clock
    ghostInAt = SystemClock.uptimeMillis()
    ghostOutAt = 0L
    showGhostBanner(true)
}

/** Novy odpocet; nove postaveny pohled tim ghost mode ukaze rovnou, bez najezdu. */
internal fun KeyboardView.setGhostClock(clock: String) {
    if (ghostClock.isEmpty()) {
        ghostLabel = context.getString(R.string.ghost_label)
        ghostInAt = 0L
        ghostOutAt = 0L
    }
    ghostClock = clock
    invalidate()
}

/** Konec: fialova zajede za okraje a mezernikem probehne hlaska. */
internal fun KeyboardView.hideGhost() {
    ghostClock = ""
    ghostInAt = 0L
    ghostOutAt = SystemClock.uptimeMillis()
    showGhostBanner(false)
}

/** Ukazky: ghost mode zmizi hned, bez zatahovani a hlasek. */
internal fun KeyboardView.clearGhost() {
    ghostClock = ""
    ghostInAt = 0L
    ghostOutAt = 0L
    ghostBannerStart = 0L
    copiedStart = 0L
    invalidate()
}

internal fun KeyboardView.showGhostBanner(on: Boolean) {
    ghostBannerText = context.getString(if (on) R.string.ghost_started else R.string.ghost_ended)
    ghostBannerStart = SystemClock.uptimeMillis()
    savedBannerStart = 0L
    sensitiveStart = 0L
    copiedStart = 0L
    invalidate()
}

private fun smooth(q: Float): Float {
    val t = q.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** Tmave fialove okraje pod klavesami; pri najezdu i zatazeni se posouvaji od / za kraj. Bez alokace. */
internal fun KeyboardView.drawGhostEdges(canvas: Canvas, now: Long) {
    var shown = 1f
    if (ghostOutAt != 0L) {
        shown = 1f - smooth((now - ghostOutAt) / GHOST_OUT_MS.toFloat())
        if (now - ghostOutAt >= GHOST_OUT_MS) {
            ghostOutAt = 0L
            return
        }
        frameAnimating = true
    } else {
        if (ghostClock.isEmpty()) return
        if (ghostInAt != 0L) {
            shown = smooth((now - ghostInAt) / GHOST_IN_MS.toFloat())
            if (now - ghostInAt >= GHOST_IN_MS) ghostInAt = 0L else frameAnimating = true
        }
    }
    var top = height.toFloat()
    for (i in keys.indices) if (keys[i].y < top) top = keys[i].y
    val edge = width * 0.15f
    val out = edge * (1f - shown)
    glowPaint.alpha = 255
    canvas.save()
    canvas.translate(-out, 0f)
    glowPaint.shader = ghostLeft
    canvas.drawRect(0f, top, edge, height.toFloat(), glowPaint)
    canvas.translate(2f * out, 0f)
    glowPaint.shader = ghostRight
    canvas.drawRect(width - edge, top, width.toFloat(), height.toFloat(), glowPaint)
    canvas.restore()
    glowPaint.shader = null
}

/** Mezernik v ghost modu: vlevo "ghost mode", vpravo odpocet. Bez alokace. */
internal fun KeyboardView.drawGhostSpace(canvas: Canvas, k: KeyboardView.Key, cy: Float) {
    val left = k.vx + padX + 10f * density
    val right = k.vx + k.vw - padX - 10f * density
    val key = theme.key
    val light = ((key shr 16 and 0xFF) * 299 + (key shr 8 and 0xFF) * 587 + (key and 0xFF) * 114) / 1000 > 140
    textPaint.color = if (light) GHOST_TEXT_ON_LIGHT else GHOST_TEXT_ON_DARK
    val need = textPaint.measureText(ghostLabel) + textPaint.measureText(ghostClock) + 8f * density
    val keepSize = textPaint.textSize
    if (need > right - left) textPaint.textSize = keepSize * (right - left) / need
    val base = cy - (textPaint.ascent() + textPaint.descent()) / 2f
    val keepAlign = textPaint.textAlign
    textPaint.textAlign = Paint.Align.LEFT
    canvas.drawText(ghostLabel, left, base, textPaint)
    textPaint.textAlign = Paint.Align.RIGHT
    canvas.drawText(ghostClock, right, base, textPaint)
    textPaint.textAlign = keepAlign
    textPaint.textSize = keepSize
}

/** Bezici "ghost mode aktivni / ukoncen" ve mezerniku, zprava doleva. Bez alokace. */
internal fun KeyboardView.drawGhostNotice(canvas: Canvas, now: Long): Boolean {
    if (ghostBannerStart == 0L) return false
    val dt = now - ghostBannerStart
    if (dt >= GHOST_BANNER_MS || sensitiveStart != 0L) {
        ghostBannerStart = 0L
        return true
    }
    var space: KeyboardView.Key? = null
    for (i in keys.indices) if (keys[i].kind == KIND_SPACE) { space = keys[i]; break }
    if (space == null) return true
    val left = space.vx + padX
    val right = space.vx + space.vw - padX
    val cy = space.y + space.h / 2f
    val key = theme.key
    val light = ((key shr 16 and 0xFF) * 299 + (key shr 8 and 0xFF) * 587 + (key and 0xFF) * 114) / 1000 > 140
    textPaint.color = if (light) GHOST_TEXT_ON_LIGHT else GHOST_TEXT_ON_DARK
    textPaint.textSize = min(rowH * 0.32f, 15f * density * fontScale)
    textPaint.typeface = labelFace
    val tw = textPaint.measureText(ghostBannerText)
    val total = (right - left) + tw + 40f * density
    val x = right + 20f * density - total * (dt / GHOST_BANNER_MS.toFloat())
    canvas.save()
    rect.set(left, space.y + padY, right, space.y + space.h - padY)
    path.reset()
    path.addRoundRect(rect, keyRadius, keyRadius, Path.Direction.CW)
    canvas.clipPath(path)
    val keepAlign = textPaint.textAlign
    textPaint.textAlign = Paint.Align.LEFT
    canvas.drawText(ghostBannerText, x, cy - (textPaint.ascent() + textPaint.descent()) / 2f, textPaint)
    textPaint.textAlign = keepAlign
    canvas.restore()
    textPaint.typeface = baseFace
    return true
}
