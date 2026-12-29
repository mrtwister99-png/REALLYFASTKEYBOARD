package cz.reallyfast

import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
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
    val lowest = max(0, tailCount - maxPoints)
    val tailT = tailTime()
    val limit = lengthDp * trailLength * density
    var length = 0f
    var i = tailCount - 1
    while (i > lowest) {
        val j = i - 1
        val ax = tailPts[i * 3]
        val ay = tailPts[i * 3 + 1]
        val dx = tailPts[j * 3] - ax
        val dy = tailPts[j * 3 + 1] - ay
        val seg = sqrt(dx * dx + dy * dy)
        val newer = tailPts[i * 3 + 2]
        val older = tailPts[j * 3 + 2]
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
    trailTailX = tailPts[i * 3]
    trailTailY = tailPts[i * 3 + 1]
    return i
}

/** Cas (od zacatku tahu), ve kterem byl prst tam, kde je ted konec ocasu. */
private fun KeyboardView.tailTime(): Float = (SystemClock.uptimeMillis() - tailDown) - TAIL_DELAY_MS * trailLength

/**
 * Ocasy: nejdriv ty, ktere po drivejsich tazich jeste dojizdeji, navrch ocas za prstem.
 * Vraci true, dokud dobiha animace.
 */
internal fun KeyboardView.drawTrail(canvas: Canvas, now: Long): Boolean {
    if (!drawTrailEnabled) return false
    var moving = false
    for (run in tailRuns) {
        if (run.count == 0) continue
        useTail(run.pts, run.count, run.downTime, run.endedAt, false, run)
        if (tailOver(now)) run.count = 0 else if (drawTail(canvas, now)) moving = true
    }
    val join = tailJoin
    val joined = join.count > 0
    if (trailCount < (if (joined) 1 else 2)) return moving
    if (joined) System.arraycopy(samples, 0, join.pts, join.count * 3, trailCount * 3)
    useTail(if (joined) join.pts else samples, join.count + trailCount, downTime, trailEndedAt, touchMode == T_SWIPE || trailHeld, if (joined) join else null)
    if (tailOver(now)) dropTrail() else if (drawTail(canvas, now)) moving = true
    return moving
}

/** Ktery ocas se bude kreslit. */
private fun KeyboardView.useTail(pts: FloatArray, count: Int, down: Long, ended: Long, live: Boolean, chase: TailRun?) {
    tailPts = pts
    tailCount = count
    tailDown = down
    tailEnded = ended
    tailLive = live
    val now = SystemClock.uptimeMillis()
    tailLag = chase?.lagNow(now) ?: 0f
    tailBurn = if (chase != null && live && chase.lag > 0f) chase.burn * tailLag / chase.lag else 0f
}

/** Dojel konec ocasu az tam, kde prst skoncil? */
private fun KeyboardView.tailCaught(): Boolean = tailPts[(tailCount - 1) * 3 + 2] <= tailTime()

private fun KeyboardView.tailOver(now: Long): Boolean =
    !tailLive && tailLag <= 0f && (!animate || tailCaught() || (fireTrail && meshTrail == MESH_OFF && now - tailEnded >= FIRE_OUT_MS))

/** Ocas se zuzuje a bledne smerem ke konci; po zvednuti prstu dojede za nim. */
private fun KeyboardView.drawTail(canvas: Canvas, now: Long): Boolean {
    if (tailLag <= 0f) return drawTailBody(canvas, now)
    // Hlava teprve dohani prst: draha na chvili konci tam, kde hlava je.
    val count = tailCount
    val at = TailChase.head(tailPts, count, tailLag, tailHead)
    val x = tailPts[at * 3]
    val y = tailPts[at * 3 + 1]
    val t = tailPts[at * 3 + 2]
    System.arraycopy(tailHead, 0, tailPts, at * 3, 3)
    tailCount = at + 1
    drawTailBody(canvas, now)
    tailPts[at * 3] = x
    tailPts[at * 3 + 1] = y
    tailPts[at * 3 + 2] = t
    tailCount = count
    return true
}

private fun KeyboardView.drawTailBody(canvas: Canvas, now: Long): Boolean {
    when {
        meshTrail != MESH_OFF -> trailMesh?.draw(this, canvas, now)
        fireTrail -> { drawFire(canvas, now); return true }
        pixelTrail -> drawPixelTrail(canvas)
        dashedTrail -> drawDashedTrail(canvas)
        wavyTrail -> drawWavyTrail(canvas)
        else -> drawLineTrail(canvas)
    }
    return !tailLive || !tailCaught()
}

private fun KeyboardView.drawLineTrail(canvas: Canvas) {
    val first = trailStart(TRAIL_POINTS)
    val span = max(1f, (tailCount - first - 1).toFloat())
    stroke.style = Paint.Style.STROKE
    var px = trailTailX
    var py = trailTailY
    for (i in first + 1 until tailCount) {
        val f = (i - first) / span
        val x = tailPts[i * 3]
        val y = tailPts[i * 3 + 1]
        val segRgb = trailSeg(f, x)
        stroke.color = segRgb or ((200f * f).toInt().coerceIn(0, 255) shl 24)
        stroke.strokeWidth = (1.5f + 5f * f) * density * (trailWidthDp / 4f)
        canvas.drawLine(px, py, x, y, stroke)
        px = x
        py = y
    }
    fill.color = trailSeg(1f, px) or (255 shl 24)
    canvas.drawCircle(tailPts[(tailCount - 1) * 3], tailPts[(tailCount - 1) * 3 + 1], 4.5f * density * (trailWidthDp / 4f), fill)
}

/** Pixelova linka: ctverecky podel tahu. Sirka z trail_width_dp. */
private fun KeyboardView.drawPixelTrail(canvas: Canvas) {
    val s = (3f + trailWidthDp * 0.9f) * density
    val first = trailStart(TRAIL_POINTS)
    for (i in first until tailCount) {
        val f = (i - first + 1) / max(1f, (tailCount - first).toFloat())
        val x = if (i == first) trailTailX else tailPts[i * 3]
        val y = if (i == first) trailTailY else tailPts[i * 3 + 1]
        val c = trailSeg(f, x)
        fill.color = c or ((230f * f).toInt().coerceIn(0, 255) shl 24)
        canvas.drawRect(x - s / 2f, y - s / 2f, x + s / 2f, y + s / 2f, fill)
    }
}

/** Carkovana linka: kratsi useky s mezerami. */
private fun KeyboardView.drawDashedTrail(canvas: Canvas) {
    val first = trailStart(TRAIL_POINTS)
    val span = max(1f, (tailCount - first - 1).toFloat())
    stroke.style = Paint.Style.STROKE
    stroke.strokeCap = Paint.Cap.ROUND
    var px = trailTailX
    var py = trailTailY
    for (i in first + 1 until tailCount) {
        val f = (i - first) / span
        val x = tailPts[i * 3]
        val y = tailPts[i * 3 + 1]
        if (i % 3 != 0) {
            px = x
            py = y
            continue
        }
        val c = trailSeg(f, x)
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
    for (i in 1..first) before += hypot(tailPts[i * 3] - tailPts[(i - 1) * 3], tailPts[i * 3 + 1] - tailPts[(i - 1) * 3 + 1])
    before -= hypot(tailPts[first * 3] - trailTailX, tailPts[first * 3 + 1] - trailTailY)
    var total = 0f
    var px = trailTailX
    var py = trailTailY
    for (i in first + 1 until tailCount) {
        total += hypot(tailPts[i * 3] - px, tailPts[i * 3 + 1] - py)
        px = tailPts[i * 3]
        py = tailPts[i * 3 + 1]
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
    for (i in first + 1 until tailCount) {
        val x = tailPts[i * 3]
        val y = tailPts[i * 3 + 1]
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
                val c = trailSeg(f, ox)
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
    stroke.color = trailSeg(1f, px) or (230 shl 24)
    canvas.drawLine(outX, outY, px, py, stroke)
    // Hlavicka vlnite stopy: stejny bod jako v ukazkach (drzeny prst) v barve ocasu.
    val head = (7f + trailWidthDp * 0.8f) * (2f / 3f) / 11.3f
    drawFinger(canvas, fingerPaint, px, py, density * head, trailSeg(1f, px) or (0xFF shl 24), true, 0f)
}

/**
 * Horici cara: za prstem hori plamen, jehoz hlava je nejhorejsi; zpet po draze tahu zustavaji zhavici stopy,
 * ktere hori mene a mene (zlute, oranzove, cervene), a po zvednuti prstu cela cara postupne dohori.
 * Plamen se chveje (nahoda se meni po FIRE_FLICKER_MS). Bez alokace.
 */
private fun KeyboardView.drawFire(canvas: Canvas, now: Long) {
    // Sirka stopy (trail_width_dp, vychozi 4) meni velikost cele ohnive stopy: tloustku, plamen i zari hlavy.
    val dn = density * (trailWidthDp / 4f)
    val burn = if (tailLive) tailBurn else ((now - tailEnded) / FIRE_OUT_MS).coerceIn(0f, 1f)
    val first = trailStart(FIRE_POINTS, TRAIL_LENGTH_DP)
    val span = max(1f, (tailCount - first - 1).toFloat())
    val bucket = (now / FIRE_FLICKER_MS).toInt()
    val life = 1f - burn
    stroke.style = Paint.Style.STROKE
    var px = trailTailX
    var py = trailTailY
    for (i in first + 1 until tailCount) {
        val f = (i - first) / span
        // Zhavost: hlava (f = 1) hori naplno, ocas rychle uhasina; po zvednuti prstu klesa vse.
        val heat = f * f * life
        val x = tailPts[i * 3]
        val y = tailPts[i * 3 + 1]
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
}
