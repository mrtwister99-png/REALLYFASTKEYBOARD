package cz.reallyfast

import android.graphics.Canvas
import android.graphics.Paint
import cz.reallyfast.KeyboardView.Key
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

// Efekt po klepnuti "Glitch": posunute a natocene obrysy, ktere zablikaji.

internal fun KeyboardView.startGlitch(k: Key, at: Long) {
    var slot = -1
    var oldest = 0
    for (i in 0 until GLITCH_SLOTS) {
        if (glitchKeys[i] == null) {
            slot = i
            break
        }
        if (glitchAt[i] < glitchAt[oldest]) oldest = i
    }
    if (slot < 0) slot = oldest
    glitchKeys[slot] = k
    glitchAt[slot] = at
    glitchCount[slot] = 2 + random.nextInt(3)
    // Invertovana barva vyplne klavesy (RGB opacne).
    val fillCol = if (k.isDigit && digitKeyCol != 0) digitKeyCol else theme.key
    glitchInv[slot] = 0xFF000000.toInt() or (fillCol.inv() and 0x00FFFFFF)
    for (j in 0 until GLITCH_MAX_FLASHES) {
        val i = slot * GLITCH_MAX_FLASHES + j
        glitchAngle[i] = (GLITCH_MIN_ANGLE + random.nextFloat() * GLITCH_ANGLE_SPAN) * (if (random.nextBoolean()) 1f else -1f)
        // Nahodna velikost posunu (procento rozmeru klavesy) a nahodny smer; losuje se jednou pri klepnuti.
        val m = GLITCH_MIN_SHIFT + random.nextFloat() * (GLITCH_MAX_SHIFT - GLITCH_MIN_SHIFT)
        val dir = random.nextFloat() * 2f * PI.toFloat()
        glitchDx[i] = cos(dir) * m
        glitchDy[i] = sin(dir) * m
        glitchCol[i] = nextNeon()
    }
}

internal fun KeyboardView.clearGlitch(k: Key? = null) {
    for (i in 0 until GLITCH_SLOTS) if (k == null || glitchKeys[i] === k) glitchKeys[i] = null
}

/**
 * Efekt "glitch": pro kazdy zablesk obrys klavesy v invertovane barve (otoceny o nahodny uhel kolem
 * stredu klavesy) a obrys v barve efektu bez otoceni, nahodne posunuty. Vraci true, dokud nektery bezi.
 */
internal fun KeyboardView.drawGlitch(canvas: Canvas, now: Long): Boolean {
    var active = false
    stroke.style = Paint.Style.STROKE
    // Tloustka i tvar jako obrys klavesy: cara zustava uvnitr klavesy a roh se oreze podle kratsi strany.
    stroke.strokeWidth = outlineW
    val ins = outlineW / 2f
    for (i in 0 until GLITCH_SLOTS) {
        val k = glitchKeys[i] ?: continue
        val count = glitchCount[i]
        val rel = (now - glitchAt[i]).slowed()
        if (rel >= (count - 1) * GLITCH_PERIOD_MS + GLITCH_ON_MS) {
            glitchKeys[i] = null
            continue
        }
        active = true
        if (rel < 0L) continue
        val flash = (rel / GLITCH_PERIOD_MS).toInt()
        if (flash >= count || rel - flash * GLITCH_PERIOD_MS >= GLITCH_ON_MS) continue
        val j = i * GLITCH_MAX_FLASHES + flash
        val cx = k.vx + k.vw / 2f
        val cy = k.y + k.h / 2f
        val hw = max(1f, k.vw / 2f - padX)
        val hh = max(1f, k.h / 2f - padY)
        val r = max(0f, fitRadius(keyRadius, 2f * hw, 2f * hh) - ins)
        val iw = max(0f, hw - ins)
        val ih = max(0f, hh - ins)
        stroke.color = glitchInv[i]
        canvas.save()
        canvas.rotate(glitchAngle[j], cx, cy)
        rect.set(cx - iw, cy - ih, cx + iw, cy + ih)
        canvas.drawRoundRect(rect, r, r, stroke)
        canvas.restore()
        val ox = cx + glitchDx[j] * hw * 2f
        val oy = cy + glitchDy[j] * hh * 2f
        stroke.color = glitchCol[j]
        rect.set(ox - iw, oy - ih, ox + iw, oy + ih)
        canvas.drawRoundRect(rect, r, r, stroke)
    }
    return active
}
