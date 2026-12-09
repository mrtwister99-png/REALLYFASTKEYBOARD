package cz.reallyfast

import android.graphics.Canvas
import android.graphics.Paint
import cz.reallyfast.KeyboardView.Companion.FIRE_COLD
import cz.reallyfast.KeyboardView.Companion.FIRE_FLICKER_MS
import cz.reallyfast.KeyboardView.Companion.FIRE_HOT
import cz.reallyfast.KeyboardView.Companion.FIRE_MID
import cz.reallyfast.KeyboardView.Companion.FIRE_OUT_MS
import cz.reallyfast.KeyboardView.Companion.FIRE_POINTS
import cz.reallyfast.KeyboardView.Companion.LINE_TRAIL_LENGTH_DP
import cz.reallyfast.KeyboardView.Companion.TRAIL_FADE_MS
import cz.reallyfast.KeyboardView.Companion.TRAIL_LENGTH_DP
import cz.reallyfast.KeyboardView.Companion.TRAIL_POINTS
import cz.reallyfast.KeyboardView.Companion.T_SWIPE
import cz.reallyfast.KeyboardView.Companion.WHITE
import kotlin.math.max
import kotlin.math.sqrt

// Kresleni stopy za prstem (cara, pixely, carkovana, ohen).

/**
 * Prvni vzorek viditelne stopy: od prstu zpet, dokud draha nedosahne `lengthDp` (nejvys `maxPoints` vzorku).
 * Delka se meri po draze, ne poctem vzorku: dotyk hlasi stovky vzorku za sekundu a stopa z par desitek vzorku by
 * zustala schovana pod prstem. Ukazka v nastaveni (trailHeld) se kresli cela. Bez alokace.
 */
internal fun KeyboardView.trailStart(maxPoints: Int, lengthDp: Float = LINE_TRAIL_LENGTH_DP): Int {
    val lowest = max(0, trailCount - maxPoints)
    if (trailHeld) return lowest
    val limit = lengthDp * density
    var length = 0f
    var i = trailCount - 1
    while (i > lowest && length < limit) {
        val dx = samples[i * 3] - samples[(i - 1) * 3]
        val dy = samples[i * 3 + 1] - samples[(i - 1) * 3 + 1]
        length += sqrt(dx * dx + dy * dy)
        i--
    }
    return i
}

/**
 * Stopa za prstem: zuzuje se a blednne smerem k ocasu. Po zvednuti prstu jeste kratce
 * dozniva. Vraci true, dokud dobiha animace.
 */
internal fun KeyboardView.drawTrail(canvas: Canvas, now: Long): Boolean {
    if (!drawTrailEnabled || trailCount < 2) return false
    if (fireTrail) return drawFire(canvas, now)
    if (pixelTrail) return drawPixelTrail(canvas, now)
    if (dashedTrail) return drawDashedTrail(canvas, now)
    val fade = if (touchMode == T_SWIPE || trailHeld) 1f else {
        if (!animate) return false
        1f - (now - trailEndedAt) / TRAIL_FADE_MS
    }
    if (fade <= 0f) {
        trailCount = 0
        return false
    }
    val first = trailStart(TRAIL_POINTS)
    val span = (trailCount - first).toFloat()
    val rgb = trailCol
    stroke.style = Paint.Style.STROKE
    var px = samples[first * 3]
    var py = samples[first * 3 + 1]
    for (i in first + 1 until trailCount) {
        val f = (i - first) / span
        val x = samples[i * 3]
        val y = samples[i * 3 + 1]
        val segRgb = if (trailCol2 != 0) Theme.blend(trailCol2, rgb, f) and 0x00FFFFFF else rgb
        stroke.color = segRgb or ((200f * f * fade).toInt().coerceIn(0, 255) shl 24)
        stroke.strokeWidth = (1.5f + 5f * f) * density * (trailWidthDp / 4f)
        canvas.drawLine(px, py, x, y, stroke)
        px = x
        py = y
    }
    fill.color = rgb or ((255f * fade).toInt().coerceIn(0, 255) shl 24)
    canvas.drawCircle(px, py, 4.5f * density * (trailWidthDp / 4f), fill)
    return touchMode != T_SWIPE
}

/**
 * Horici cara: za prstem hori plamen, jehoz hlava je nejhorejsi; zpet po draze tahu zustavaji zhavici stopy,
 * ktere hori mene a mene (zlute, oranzove, cervene), a po zvednuti prstu cela cara postupne dohori.
 * Plamen se chveje (nahoda se meni po FIRE_FLICKER_MS). Bez alokace; vraci true, dokud neco hori.
 */
/** Pixelova linka: ctverecky podel tahu. Sirka z trail_width_dp. */
internal fun KeyboardView.drawPixelTrail(canvas: Canvas, now: Long): Boolean {
    val fade = if (touchMode == T_SWIPE || trailHeld) 1f else { if (!animate) return false; 1f - (now - trailEndedAt) / TRAIL_FADE_MS }
    if (fade <= 0f) { trailCount = 0; return false }
    val s = (3f + trailWidthDp * 0.9f) * density
    val first = trailStart(TRAIL_POINTS)
    for (i in first until trailCount) {
        val f = (i - first) / max(1f, (trailCount - first).toFloat())
        val x = samples[i * 3]; val y = samples[i * 3 + 1]
        val c = if (trailCol2 != 0) Theme.blend(trailCol2, trailCol, f) and 0x00FFFFFF else trailCol
        fill.color = c or ((230f * f * fade).toInt().coerceIn(0, 255) shl 24)
        canvas.drawRect(x - s / 2f, y - s / 2f, x + s / 2f, y + s / 2f, fill)
    }
    return touchMode != T_SWIPE
}

/** Carkovana linka: kratsi useky s mezerami. */
internal fun KeyboardView.drawDashedTrail(canvas: Canvas, now: Long): Boolean {
    val fade = if (touchMode == T_SWIPE || trailHeld) 1f else { if (!animate) return false; 1f - (now - trailEndedAt) / TRAIL_FADE_MS }
    if (fade <= 0f) { trailCount = 0; return false }
    val first = trailStart(TRAIL_POINTS)
    val span = (trailCount - first).toFloat()
    stroke.style = Paint.Style.STROKE
    stroke.strokeCap = Paint.Cap.ROUND
    var px = samples[first * 3]; var py = samples[first * 3 + 1]
    for (i in first + 1 until trailCount) {
        val f = (i - first) / span
        val x = samples[i * 3]; val y = samples[i * 3 + 1]
        if (i % 3 != 0) { px = x; py = y; continue }
        val c = if (trailCol2 != 0) Theme.blend(trailCol2, trailCol, f) and 0x00FFFFFF else trailCol
        stroke.color = c or ((200f * f * fade).toInt().coerceIn(0, 255) shl 24)
        stroke.strokeWidth = (1.5f + trailWidthDp * 0.8f) * density
        canvas.drawLine(px, py, x, y, stroke)
        px = x; py = y
    }
    return touchMode != T_SWIPE
}

internal fun KeyboardView.drawFire(canvas: Canvas, now: Long): Boolean {
    // Sirka stopy (trail_width_dp, vychozi 4) meni velikost cele ohnive stopy: tloustku, plamen i zari hlavy.
    val dn = density * (trailWidthDp / 4f)
    var burn = 0f
    if (touchMode != T_SWIPE && !trailHeld) {
        if (!animate) return false
        burn = (now - trailEndedAt) / FIRE_OUT_MS
        if (burn >= 1f) {
            trailCount = 0
            return false
        }
    }
    val first = trailStart(FIRE_POINTS, TRAIL_LENGTH_DP)
    val span = (trailCount - first).toFloat()
    val bucket = (now / FIRE_FLICKER_MS).toInt()
    val life = 1f - burn
    stroke.style = Paint.Style.STROKE
    var px = samples[first * 3]
    var py = samples[first * 3 + 1]
    for (i in first + 1 until trailCount) {
        val f = (i - first) / span
        // Zhavost: hlava (f = 1) hori naplno, ocas rychle uhasina; po zvednuti prstu klesa vse.
        val heat = f * f * life
        val x = samples[i * 3]
        val y = samples[i * 3 + 1]
        val flick = 0.75f + 0.5f * sparkRand(bucket, i, 7)
        val col = if (heat > 0.5f) Theme.blend(FIRE_MID, FIRE_HOT, (heat - 0.5f) * 2f) else Theme.blend(FIRE_COLD, FIRE_MID, heat * 2f)
        stroke.color = (col and 0x00FFFFFF) or ((230f * heat).toInt().coerceIn(0, 255) shl 24)
        stroke.strokeWidth = (1.2f + 4.5f * heat) * dn * flick
        canvas.drawLine(px, py, x, y, stroke)
        // Jazyk plamene: kulicka stoupa nad drahou, tim vys a vetsi, cim je bod zhavejsi.
        if (heat > 0.12f && i % 2 == 0) {
            val rise = heat * (3f + 11f * sparkRand(bucket, i, 8)) * dn
            val sway = (sparkRand(bucket, i, 9) - 0.5f) * 6f * dn * heat
            fill.color = (col and 0x00FFFFFF) or ((200f * heat).toInt().coerceIn(0, 255) shl 24)
            canvas.drawCircle(x + sway, y - rise, (1f + 3f * heat) * dn * flick, fill)
        }
        px = x
        py = y
    }
    // Hlava plamene: oranzova zare, uvnitr zluta a bily stred, nahore tri zachvevajici se jazyky.
    val hot = life
    fill.color = (FIRE_MID and 0x00FFFFFF) or ((150f * hot).toInt().coerceIn(0, 255) shl 24)
    canvas.drawCircle(px, py, (8f + 2f * sparkRand(bucket, 0, 10)) * dn * (0.5f + 0.5f * hot), fill)
    fill.color = (FIRE_HOT and 0x00FFFFFF) or ((230f * hot).toInt().coerceIn(0, 255) shl 24)
    canvas.drawCircle(px, py, 5f * dn * (0.5f + 0.5f * hot), fill)
    fill.color = (WHITE and 0x00FFFFFF) or ((255f * hot).toInt().coerceIn(0, 255) shl 24)
    canvas.drawCircle(px, py, 2.4f * dn * (0.5f + 0.5f * hot), fill)
    fill.color = (FIRE_MID and 0x00FFFFFF) or ((220f * hot).toInt().coerceIn(0, 255) shl 24)
    for (t in 0 until 3) {
        val h = (7f + 10f * sparkRand(bucket, t, 11)) * dn * hot
        val sx = (sparkRand(bucket, t, 12) - 0.5f) * 10f * dn
        canvas.drawCircle(px + sx, py - h, (1.6f + 1.6f * sparkRand(bucket, t, 13)) * dn * hot, fill)
    }
    return true
}
