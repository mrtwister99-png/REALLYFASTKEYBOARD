package cz.reallyfast

import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import cz.reallyfast.KeyboardView.Companion.FIRE_COLD
import cz.reallyfast.KeyboardView.Companion.FIRE_FLICKER_MS
import cz.reallyfast.KeyboardView.Companion.FIRE_HOT
import cz.reallyfast.KeyboardView.Companion.FIRE_MID
import cz.reallyfast.KeyboardView.Companion.FIRE_OUT_MS
import cz.reallyfast.KeyboardView.Companion.FIRE_POINTS
import cz.reallyfast.KeyboardView.Companion.LINE_TRAIL_LENGTH_DP
import cz.reallyfast.KeyboardView.Companion.TAIL_DELAY_MS
import cz.reallyfast.KeyboardView.Companion.TRAIL_LENGTH_DP
import cz.reallyfast.KeyboardView.Companion.TRAIL_POINTS
import cz.reallyfast.KeyboardView.Companion.T_SWIPE
import cz.reallyfast.KeyboardView.Companion.WHITE
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// Kresleni ocasu za prstem (cara, pixely, carkovana, vlnita, ohen). Konec ocasu jede za prstem se zpozdenim:
// kdyz se prst zastavi nebo zvedne, je videt, jak ocas dojizdi.

/**
 * Prvni vzorek viditelneho ocasu: od prstu zpet, dokud nejsme starsi nez zpozdeni ocasu a draha nepresahne `lengthDp`
 * (nejvys `maxPoints` vzorku). Presny konec ulozi do trailTailX / trailTailY. Bez alokace.
 */
internal fun KeyboardView.trailStart(maxPoints: Int, lengthDp: Float = LINE_TRAIL_LENGTH_DP): Int {
    val lowest = max(0, trailCount - maxPoints)
    val tailT = tailTime()
    val limit = lengthDp * trailLength * density
    var length = 0f
    var i = trailCount - 1
    while (i > lowest) {
        val j = i - 1
        val ax = samples[i * 3]
        val ay = samples[i * 3 + 1]
        val dx = samples[j * 3] - ax
        val dy = samples[j * 3 + 1] - ay
        val seg = sqrt(dx * dx + dy * dy)
        val newer = samples[i * 3 + 2]
        val older = samples[j * 3 + 2]
        // Cast useku od noveho vzorku ke starsimu, ktera je jeste videt (0..1).
        var f = 1f
        if (older < tailT) f = if (newer <= tailT) 0f else (newer - tailT) / (newer - older)
        if (length + seg * f > limit && seg > 0f) f = min(f, max(0f, (limit - length) / seg))
        if (f < 1f) {
            trailTailX = ax + dx * f
            trailTailY = ay + dy * f
            return if (f <= 0f) i else j
        }
        length += seg
        i = j
    }
    trailTailX = samples[i * 3]
    trailTailY = samples[i * 3 + 1]
    return i
}

/** Cas (od zacatku tahu), ve kterem byl prst tam, kde je ted konec ocasu. */
private fun KeyboardView.tailTime(): Float = (SystemClock.uptimeMillis() - downTime) - TAIL_DELAY_MS * trailLength

/**
 * Ocas za prstem: zuzuje se a blednne smerem ke konci. Po zvednuti prstu dojede za nim.
 * Vraci true, dokud dobiha animace.
 */
internal fun KeyboardView.drawTrail(canvas: Canvas, now: Long): Boolean {
    if (!drawTrailEnabled || trailCount < 2) return false
    val live = touchMode == T_SWIPE || trailHeld
    val caught = samples[(trailCount - 1) * 3 + 2] <= tailTime()
    if (!live && (!animate || caught)) {
        trailCount = 0
        return false
    }
    when {
        fireTrail -> return drawFire(canvas, now)
        pixelTrail -> drawPixelTrail(canvas)
        dashedTrail -> drawDashedTrail(canvas)
        wavyTrail -> drawWavyTrail(canvas)
        else -> drawLineTrail(canvas)
    }
    return !live || !caught
}

private fun KeyboardView.drawLineTrail(canvas: Canvas) {
    val first = trailStart(TRAIL_POINTS)
    val span = max(1f, (trailCount - first - 1).toFloat())
    val rgb = trailCol
    stroke.style = Paint.Style.STROKE
    var px = trailTailX
    var py = trailTailY
    for (i in first + 1 until trailCount) {
        val f = (i - first) / span
        val x = samples[i * 3]
        val y = samples[i * 3 + 1]
        val segRgb = if (trailCol2 != 0) Theme.blend(trailCol2, rgb, f) and 0x00FFFFFF else rgb
        stroke.color = segRgb or ((200f * f).toInt().coerceIn(0, 255) shl 24)
        stroke.strokeWidth = (1.5f + 5f * f) * density * (trailWidthDp / 4f)
        canvas.drawLine(px, py, x, y, stroke)
        px = x
        py = y
    }
    fill.color = rgb or (255 shl 24)
    canvas.drawCircle(samples[(trailCount - 1) * 3], samples[(trailCount - 1) * 3 + 1], 4.5f * density * (trailWidthDp / 4f), fill)
}

/** Pixelova linka: ctverecky podel tahu. Sirka z trail_width_dp. */
private fun KeyboardView.drawPixelTrail(canvas: Canvas) {
    val s = (3f + trailWidthDp * 0.9f) * density
    val first = trailStart(TRAIL_POINTS)
    for (i in first until trailCount) {
        val f = (i - first + 1) / max(1f, (trailCount - first).toFloat())
        val x = if (i == first) trailTailX else samples[i * 3]
        val y = if (i == first) trailTailY else samples[i * 3 + 1]
        val c = if (trailCol2 != 0) Theme.blend(trailCol2, trailCol, f) and 0x00FFFFFF else trailCol
        fill.color = c or ((230f * f).toInt().coerceIn(0, 255) shl 24)
        canvas.drawRect(x - s / 2f, y - s / 2f, x + s / 2f, y + s / 2f, fill)
    }
}

/** Carkovana linka: kratsi useky s mezerami. */
private fun KeyboardView.drawDashedTrail(canvas: Canvas) {
    val first = trailStart(TRAIL_POINTS)
    val span = max(1f, (trailCount - first - 1).toFloat())
    stroke.style = Paint.Style.STROKE
    stroke.strokeCap = Paint.Cap.ROUND
    var px = trailTailX
    var py = trailTailY
    for (i in first + 1 until trailCount) {
        val f = (i - first) / span
        val x = samples[i * 3]
        val y = samples[i * 3 + 1]
        if (i % 3 != 0) {
            px = x
            py = y
            continue
        }
        val c = if (trailCol2 != 0) Theme.blend(trailCol2, trailCol, f) and 0x00FFFFFF else trailCol
        stroke.color = c or ((200f * f).toInt().coerceIn(0, 255) shl 24)
        stroke.strokeWidth = (1.5f + trailWidthDp * 0.8f) * density
        canvas.drawLine(px, py, x, y, stroke)
        px = x
        py = y
    }
}

/**
 * Vlnita linka: obloucky kolem drahy prstu. Draha se projde po stejne dlouhych krocich a kazdy bod se vychyli kolmo
 * ke smeru; faze se pocita od zacatku tahu, takze vlny stoji na miste. U prstu a na konci se vlna zplosti.
 */
private fun KeyboardView.drawWavyTrail(canvas: Canvas) {
    val first = trailStart(TRAIL_POINTS)
    var before = 0f
    for (i in 1..first) before += hypot(samples[i * 3] - samples[(i - 1) * 3], samples[i * 3 + 1] - samples[(i - 1) * 3 + 1])
    before -= hypot(samples[first * 3] - trailTailX, samples[first * 3 + 1] - trailTailY)
    var total = 0f
    var px = trailTailX
    var py = trailTailY
    for (i in first + 1 until trailCount) {
        total += hypot(samples[i * 3] - px, samples[i * 3 + 1] - py)
        px = samples[i * 3]
        py = samples[i * 3 + 1]
    }
    val step = 3f * density
    val wave = (24f + trailWidthDp * 1.5f) * density
    val amp = (3f + trailWidthDp * 0.7f) * density
    stroke.style = Paint.Style.STROKE
    stroke.strokeCap = Paint.Cap.ROUND
    stroke.strokeWidth = (1.5f + trailWidthDp * 0.7f) * density
    px = trailTailX
    py = trailTailY
    var baseX = px
    var baseY = py
    var outX = px
    var outY = py
    var done = 0f
    var next = step
    for (i in first + 1 until trailCount) {
        val x = samples[i * 3]
        val y = samples[i * 3 + 1]
        val seg = hypot(x - px, y - py)
        while (seg > 0f && next <= done + seg) {
            val t = (next - done) / seg
            val bx = px + (x - px) * t
            val by = py + (y - py) * t
            val dx = bx - baseX
            val dy = by - baseY
            val len = hypot(dx, dy)
            if (len > 0f) {
                val flat = min(1f, min((total - next) / wave, 2f * next / wave)).coerceAtLeast(0f)
                val off = amp * flat * sin((before + next) / wave * 2f * PI.toFloat())
                val ox = bx - dy / len * off
                val oy = by + dx / len * off
                val f = (next / max(1f, total)).coerceIn(0f, 1f)
                val c = if (trailCol2 != 0) Theme.blend(trailCol2, trailCol, f) and 0x00FFFFFF else trailCol
                stroke.color = c or ((70f + 160f * f).toInt().coerceIn(0, 255) shl 24)
                canvas.drawLine(outX, outY, ox, oy, stroke)
                outX = ox
                outY = oy
            }
            baseX = bx
            baseY = by
            next += step
        }
        done += seg
        px = x
        py = y
    }
    stroke.color = trailCol or (230 shl 24)
    canvas.drawLine(outX, outY, px, py, stroke)
    // Hlavicka vlnite stopy: bile kolecko s tenkym obrysem a teckou v barve ocasu.
    val head = (7f + trailWidthDp * 0.8f) * density
    fill.color = WHITE or (255 shl 24)
    canvas.drawCircle(px, py, head, fill)
    stroke.color = 0xFF000000.toInt()
    stroke.strokeWidth = 1.2f * density
    canvas.drawCircle(px, py, head, stroke)
    fill.color = trailCol or (255 shl 24)
    canvas.drawCircle(px, py, head * 0.45f, fill)
}

/**
 * Horici cara: za prstem hori plamen, jehoz hlava je nejhorejsi; zpet po draze tahu zustavaji zhavici stopy,
 * ktere hori mene a mene (zlute, oranzove, cervene), a po zvednuti prstu cela cara postupne dohori.
 * Plamen se chveje (nahoda se meni po FIRE_FLICKER_MS). Bez alokace; vraci true, dokud neco hori.
 */
internal fun KeyboardView.drawFire(canvas: Canvas, now: Long): Boolean {
    // Sirka stopy (trail_width_dp, vychozi 4) meni velikost cele ohnive stopy: tloustku, plamen i zari hlavy.
    val dn = density * (trailWidthDp / 4f)
    var burn = 0f
    if (touchMode != T_SWIPE && !trailHeld) {
        burn = (now - trailEndedAt) / FIRE_OUT_MS
        if (burn >= 1f) {
            trailCount = 0
            return false
        }
    }
    val first = trailStart(FIRE_POINTS, TRAIL_LENGTH_DP)
    val span = max(1f, (trailCount - first - 1).toFloat())
    val bucket = (now / FIRE_FLICKER_MS).toInt()
    val life = 1f - burn
    stroke.style = Paint.Style.STROKE
    var px = trailTailX
    var py = trailTailY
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
