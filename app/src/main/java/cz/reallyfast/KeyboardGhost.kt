package cz.reallyfast

import android.graphics.Canvas
import android.graphics.Shader
import android.graphics.Paint
import android.os.SystemClock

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
    infoStart = 0L
    invalidate()
}

internal fun KeyboardView.showGhostBanner(on: Boolean) {
    ghostBannerText = context.getString(if (on) R.string.ghost_started else R.string.ghost_ended)
    ghostBannerStart = SystemClock.uptimeMillis()
    infoStart = 0L
    savedBannerStart = 0L
    sensitiveStart = 0L
    copiedStart = 0L
    invalidate()
}

private fun smooth(q: Float): Float {
    val t = q.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * Podil druhe barvy (0 az 1) na leve strane ghost modu v case `now`; prava strana ma vzdy doplnek do jedne, takze strany
 * pulzuji proti sobe.
 */
internal fun ghostPulse(now: Long): Float =
    0.5f - 0.5f * kotlin.math.cos((now % GHOST_PULSE_MS) / GHOST_PULSE_MS.toFloat() * 2f * Math.PI.toFloat())

/** Okraje pod klavesami, ktere se prelevaji mezi fialovou a tmave modrou; pri najezdu i zatazeni se posouvaji od / za kraj. Bez alokace. */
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
    var pulse = 0f
    if (animate) {
        pulse = ghostPulse(now)
        frameWake = minOf(frameWake, GHOST_PULSE_STEP_MS)
    }
    canvas.save()
    canvas.translate(-out, 0f)
    ghostSide(canvas, ghostLeft, ghostLeft2, pulse, 0f, edge, top)
    canvas.translate(2f * out, 0f)
    ghostSide(canvas, ghostRight, ghostRight2, if (animate) 1f - pulse else 0f, width - edge, width.toFloat(), top)
    canvas.restore()
    glowPaint.shader = null
    glowPaint.alpha = 255
}

/** Jedna strana: prvni barva a pres ni druha v podilu `mix`. */
private fun KeyboardView.ghostSide(canvas: Canvas, first: Shader?, second: Shader?, mix: Float, left: Float, right: Float, top: Float) {
    glowPaint.shader = first
    glowPaint.alpha = (255f * (1f - mix)).toInt()
    canvas.drawRect(left, top, right, height.toFloat(), glowPaint)
    if (mix <= 0f) return
    glowPaint.shader = second
    glowPaint.alpha = (255f * mix).toInt()
    canvas.drawRect(left, top, right, height.toFloat(), glowPaint)
}

/** Barva napisu ghost modu podle jasu klavesy. */
private fun KeyboardView.ghostTextColor(): Int {
    val key = theme.key
    val light = ((key shr 16 and 0xFF) * 299 + (key shr 8 and 0xFF) * 587 + (key and 0xFF) * 114) / 1000 > 140
    return if (light) GHOST_TEXT_ON_LIGHT else GHOST_TEXT_ON_DARK
}

/** Mezernik v ghost modu: vlevo "ghost mode", vpravo odpocet. Bez alokace. */
internal fun KeyboardView.drawGhostSpace(canvas: Canvas, k: KeyboardView.Key, cy: Float) {
    val left = k.vx + padX + 10f * density
    val right = k.vx + k.vw - padX - 10f * density
    textPaint.color = ghostTextColor()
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
    val space = spaceKey() ?: return true
    drawRunningText(canvas, space, ghostBannerText, ghostTextColor(), dt / GHOST_BANNER_MS.toFloat())
    return true
}
