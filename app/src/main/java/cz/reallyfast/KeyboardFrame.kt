package cz.reallyfast

import android.graphics.Canvas
import android.graphics.Path
import android.graphics.Paint
import android.os.SystemClock
import cz.reallyfast.KeyboardView.Companion.BLINK_FADE_MS
import cz.reallyfast.KeyboardView.Companion.BLINK_HOLD_MS
import cz.reallyfast.KeyboardView.Companion.BLINK_RISE_MS
import cz.reallyfast.KeyboardView.Companion.BLINK_STEP_MS
import cz.reallyfast.KeyboardView.Companion.DRAWN_HOLD_MS
import kotlin.random.Random
import cz.reallyfast.KeyboardView.Key
import cz.reallyfast.KeyboardView.Companion.DRAWN_RIDE_MIN_MS
import cz.reallyfast.KeyboardView.Companion.DRAWN_RIDE_MAX_MS
import cz.reallyfast.KeyboardView.Companion.ERASE_BLUE
import cz.reallyfast.KeyboardView.Companion.ERASE_HOLD
import cz.reallyfast.KeyboardView.Companion.ERASE_IN
import cz.reallyfast.KeyboardView.Companion.ERASE_ORANGE
import cz.reallyfast.KeyboardView.Companion.ERASE_RED
import cz.reallyfast.KeyboardView.Companion.FILL_HOLD_MS
import cz.reallyfast.KeyboardView.Companion.FILL_IN_MS
import cz.reallyfast.KeyboardView.Companion.FILL_OUT_MS
import cz.reallyfast.KeyboardView.Companion.PIXEL_HOLD_EXTRA_MS
import cz.reallyfast.KeyboardView.Companion.PIXEL_IN_EXTRA_MS
import cz.reallyfast.KeyboardView.Companion.FLY_FADE_MS
import cz.reallyfast.KeyboardView.Companion.FLY_HOLD_MS
import cz.reallyfast.KeyboardView.Companion.FLY_MS
import cz.reallyfast.KeyboardView.Companion.KIND_BACKSPACE
import cz.reallyfast.KeyboardView.Companion.KIND_CHAR
import cz.reallyfast.KeyboardView.Companion.KIND_SPACE
import cz.reallyfast.KeyboardView.Companion.MODE_LETTERS
import cz.reallyfast.KeyboardView.Companion.PAINT_SLOTS
import cz.reallyfast.KeyboardView.Companion.RB_TRACE_KEY
import cz.reallyfast.KeyboardView.Companion.SHIFT_OFF
import cz.reallyfast.KeyboardView.Companion.SPOT_BG
import cz.reallyfast.KeyboardView.Companion.SPOT_CORNERS
import cz.reallyfast.KeyboardView.Companion.SPOT_FILL
import cz.reallyfast.KeyboardView.Companion.SPOT_GAPS
import cz.reallyfast.KeyboardView.Companion.SPOT_LINE
import cz.reallyfast.KeyboardView.Companion.SPOT_OUTLINE
import cz.reallyfast.KeyboardView.Companion.SPOT_ROWGAPS
import cz.reallyfast.KeyboardView.Companion.SPOT_SHADOW
import cz.reallyfast.KeyboardView.Companion.SPOT_SIDES
import cz.reallyfast.KeyboardView.Companion.SPOT_SIDES_X
import cz.reallyfast.KeyboardView.Companion.SPOT_TEXT
import cz.reallyfast.KeyboardView.Companion.T_SWIPE
import cz.reallyfast.KeyboardView.Companion.WHITE
import kotlin.math.max
import kotlin.math.min

// Kresleni jednoho snimku: pozadi, klavesy, guma, kreslena cara a vrstvy nad klavesami. Kresleni nealokuje.
// Presunuto z KeyboardView.kt (rozsireni tridy).

/** Pripravi shader gumy na zacatku gesta (ne pri kresleni). */
internal fun KeyboardView.prepareErase() {
    if (eraseFx == null) eraseFx = try { FillFx() } catch (_: Throwable) { null }
    erasePhase = 0f
    eraseFrameAt = SystemClock.uptimeMillis()
}

/** Natazena klavesa smazani nad pismeny: vnejsi okraj zustava, vnitrni vede prst o 5 dp. Kresli se jen behem gesta. */
internal fun KeyboardView.drawErase(canvas: Canvas) {
    val k = eraseKey ?: return
    val lead = 5f * density
    val l = k.vx + padX
    val r = k.vx + k.vw - padX
    eraseRect.set(
        if (eraseInwardLeft) max(0f, min(l, eraseX - lead)) else l,
        k.y + padY,
        if (eraseInwardLeft) r else min(width.toFloat(), max(r, eraseX + lead)),
        k.y + k.h - padY,
    )
    erasePaint.style = Paint.Style.FILL
    erasePaint.color = theme.keySpecial or 0xFF000000.toInt()
    canvas.drawRoundRect(eraseRect, keyRadius, keyRadius, erasePaint)
    // Vlny vyplne jako po uspesnem slovu: tempo i barva sleduji rychlost mazani, pri navratu opacny smer.
    val q = eraseStrength.coerceIn(0f, 1f)
    // Barva sleduje rychlost: akcent, oranzova, cervena; turbo cervena, navrat modra.
    val color = when (eraseLook) {
        LOOK_SLOW -> if (q < 0.5f) Theme.blend(theme.accent, ERASE_ORANGE, q * 2f) else Theme.blend(ERASE_ORANGE, ERASE_RED, q * 2f - 1f)
        LOOK_FAST -> ERASE_RED
        LOOK_BACK -> Theme.blend(theme.accent, ERASE_BLUE, 0.45f + 0.55f * q)
        else -> theme.accent or 0xFF000000.toInt()
    }
    val strength = when (eraseLook) {
        LOOK_NONE -> 0.35f
        LOOK_FAST -> 1f
        else -> 0.45f + 0.55f * q
    }
    var progress = 1f
    var fade = 1f
    if (animate) {
        val now = SystemClock.uptimeMillis()
        val period = when (eraseLook) {
            LOOK_SLOW -> 1200f - 350f * q
            LOOK_FAST -> 750f
            LOOK_BACK -> 700f - 200f * q
            else -> 1200f
        }
        // Faze v poctu vln, aby zmena rychlosti neposkocila.
        erasePhase = (erasePhase + (now - eraseFrameAt).coerceIn(0L, 50L) / period) % 1f
        eraseFrameAt = now
        val f = min(1f, erasePhase / ERASE_IN)
        progress = 1f - (1f - f) * (1f - f)
        fade = if (erasePhase < ERASE_HOLD) 1f else 1f - (erasePhase - ERASE_HOLD) / (1f - ERASE_HOLD)
        // Bezi po celou dobu gesta, i kdyz prst stoji.
        postInvalidateOnAnimation()
    }
    // Pri mazani vlna nabiha od klavesy smazani dovnitr, pri navratu opacne.
    val fromRight = eraseInwardLeft != (eraseLook == LOOK_BACK)
    eraseFx?.draw(canvas, eraseRect.left, eraseRect.top, eraseRect.width(), eraseRect.height(), keyRadius, progress,
        (fade * strength).coerceIn(0f, 1f), if (fromRight) 1 else 0, color, Theme.blend(color, WHITE, 0.3f), 2)
    erasePaint.style = Paint.Style.STROKE
    erasePaint.strokeWidth = max(outlineW, 1.5f * density)
    erasePaint.color = color
    canvas.drawRoundRect(eraseRect, keyRadius, keyRadius, erasePaint)
    drawIcon(canvas, KIND_BACKSPACE, k.vx + k.vw / 2f, k.y + k.h / 2f, min(k.vw, k.h) * 0.2f, theme.text)
}

/** Svisla poloha delici cary mezi radou cislic a pismeny (stejna pro kresleni i pro blikani ukazky). */
internal fun KeyboardView.dividerY(): Float {
    val shift = (labelY - 0.5f) * 2f * max(0f, (rowH - 2f * padY) / 2f - labelSize * 0.36f - 2f * density)
    return (rowTops[0] + rowTops[1] + rowH) / 2f + shift
}

/** Draha prstu pro "Kresleni"; po zvednuti prstu zustava posledni a doznivaji s ni klavesy. */
internal fun KeyboardView.buildDrawnPath() {
    val n = if (touchMode == T_SWIPE) sampleCount else if (trailHeld) trailCount else 0
    if (n < 2) {
        if (drawnLive) {
            drawnLive = false
            drawnEndAt = SystemClock.uptimeMillis()
        }
        return
    }
    drawnLive = true
    drawnRideMs = 0L
    drawnPath.rewind()
    // Cara smi nanejvys do listy navrhu, nad ni uz ne.
    val top = drawnPaint.strokeWidth / 2f - overflowTop
    drawnPath.moveTo(samples[0], max(top, samples[1]))
    for (i in 1 until n) drawnPath.lineTo(samples[i * 3], max(top, samples[i * 3 + 1]))
}

/**
 * Cara "Kresleni": po zvednuti prstu drzi DRAWN_HOLD_MS a pak cela odjede po sve draze do klavesy Smazat a dal za
 * okraj. Pripravi caru pro tento snimek: po klavesach (frameDrawnA > 0) se kresli stojici cara i ta cast jedouci, ktera
 * je jeste na puvodni draze; navrch (frameDrawnRide) jde jen cast, ktera uz ji opustila, takze nic nevyskoci naraz.
 */
internal fun KeyboardView.prepareDrawn(now: Long) {
    frameDrawnA = 0f
    frameDrawnRide = false
    if (!(traceOn && traceDraw)) return
    if (!drawnLive) {
        if (drawnEndAt == 0L) return
        val t = now - drawnEndAt
        if (t < DRAWN_HOLD_MS) frameWake = min(frameWake, DRAWN_HOLD_MS - t)
        else if (frameGlowActive && drawnRideMs == 0L) {
            // Dokud sviti uspesne slovo, cara stoji (jedouci by ho prekryla).
            drawnEndAt = now - DRAWN_HOLD_MS
        } else {
            if (rideDrawn(t - DRAWN_HOLD_MS)) {
                frameDrawnRide = true
                frameDrawnA = 1f
            } else {
                drawnEndAt = 0L
                drawnRideMs = 0L
            }
            return
        }
    }
    frameDrawnA = 1f
}

/** Jeden snimek odjezdu `t` ms po jeho zacatku; false = cara uz je pryc (nebo neni kam jet). */
private fun KeyboardView.rideDrawn(t: Long): Boolean {
    if (!animate) return false
    if (drawnRideMs == 0L && !startRide()) return false
    if (t >= drawnRideMs) return false
    val q = t / drawnRideMs.toFloat()
    // Rozjezd: zacina pomalu a zrychluje.
    val from = drawnMeasure.length * q * q
    // Drazka trasy do delky drawnLength je puvodni nakreslena cara (zustava pod), dal uz je cesta pryc (nad).
    drawnPath.rewind()
    if (from < drawnLength) drawnMeasure.getSegment(from, drawnLength, drawnPath, true)
    drawnOverPath.rewind()
    if (from > 0f) drawnMeasure.getSegment(max(from, drawnLength), from + drawnLength, drawnOverPath, true)
    frameAnimating = true
    return true
}

/** Slozi trasu: nakreslena cara, stred klavesy Smazat a misto za blizsim okrajem. Doba podle drahy a nahody. */
private fun KeyboardView.startRide(): Boolean {
    var back: Key? = null
    for (i in keys.indices) if (keys[i].kind == KIND_BACKSPACE) { back = keys[i]; break }
    val key = back ?: return false
    drawnMeasure.setPath(drawnPath, false)
    drawnLength = drawnMeasure.length
    val x = key.vx + key.vw / 2f
    val y = key.y + key.h / 2f
    drawnRoute.set(drawnPath)
    drawnRoute.lineTo(x, y)
    val beyond = drawnPaint.strokeWidth + 8f * density
    drawnRoute.lineTo(if (x > width / 2f) width + beyond else -beyond, y)
    drawnMeasure.setPath(drawnRoute, false)
    val far = (drawnMeasure.length / (2f * width)).coerceIn(0f, 1f)
    val mix = 0.5f * far + 0.5f * Random.nextFloat()
    drawnRideMs = DRAWN_RIDE_MIN_MS + ((DRAWN_RIDE_MAX_MS - DRAWN_RIDE_MIN_MS) * mix).toLong()
    return true
}

/** Cast jedouci cary za koncem nakreslene drahy: pres klavesnici, bez orezu na klavesy. */
private fun KeyboardView.drawDrawnRide(canvas: Canvas) {
    if (rbMask and RB_TRACE_KEY != 0L) drawnPaint.shader = drawnRainbow
    canvas.drawPath(drawnOverPath, drawnPaint)
    drawnPaint.shader = null
}

/** Cast cary, ktera lezi na klavese; znak se kresli az potom, takze zustava navrchu. */
internal fun KeyboardView.drawDrawnInKey(canvas: Canvas, cx: Float, cy: Float, hw: Float, hh: Float, radius: Float, under: Float) {
    drawnClip.rewind()
    rect.set(cx - hw, cy - hh, cx + hw, cy + hh)
    drawnClip.addRoundRect(rect, radius, radius, Path.Direction.CW)
    val full = drawnPaint.alpha
    drawnPaint.alpha = (full * frameDrawnA * under).toInt().coerceIn(0, 255)
    if (rbMask and RB_TRACE_KEY != 0L) drawnPaint.shader = drawnRainbow
    canvas.save()
    canvas.clipPath(drawnClip)
    canvas.drawPath(drawnPath, drawnPaint)
    canvas.restore()
    drawnPaint.shader = null
    drawnPaint.alpha = full
}

private fun KeyboardView.fillInMs(): Long = if (glowPixel) FILL_IN_MS + PIXEL_IN_EXTRA_MS else FILL_IN_MS

private fun KeyboardView.fillHoldMs(): Long = if (glowPixel) FILL_HOLD_MS + PIXEL_HOLD_EXTRA_MS else FILL_HOLD_MS

internal fun KeyboardView.drawKeys(canvas: Canvas) {
    if (traceOn && traceDraw) buildDrawnPath()
    drawBackdrop(canvas)
    val now = SystemClock.uptimeMillis()
    frameAnimating = false
    frameWake = Long.MAX_VALUE
    // Az po vynulovani frameAnimating, at se zare a bliknuti po pridani slova prekresluji samy. Vse lezi pod klavesami.
    drawSensitiveGlow(canvas, now)
    drawGhostEdges(canvas, now)
    // Zelena po zkopirovani se v ghost modu prolne pres fialovou.
    drawCopiedGlow(canvas, now)
    drawSavedGlow(canvas, SystemClock.uptimeMillis())
    framePaintLive = false
    if (paintEffect) for (i in 0 until PAINT_SLOTS) if (paintIdx[i] >= 0) framePaintLive = true
    val radius = keyRadius
    val upper = shiftState != SHIFT_OFF && mode == MODE_LETTERS

    if (numberRow && showDivider && rowCount > 1) {
        // Delici cara mezi znaky cislic a prvni rady pismen: podle skutecne polohy radku i znaku na klavese.
        val line = dividerY()
        fill.color = theme.divider
        canvas.drawRect(0f, line - 0.5f * density, width.toFloat(), line + 0.5f * density, fill)
    }

    prepareSpot(canvas, now)
    frameGlowActive = false
    if (glowCount > 0) {
        val total = if (glowFill) fillInMs() + fillHoldMs() + FILL_OUT_MS
        else (glowCount - 1) * BLINK_STEP_MS + BLINK_RISE_MS + BLINK_HOLD_MS + BLINK_FADE_MS
        if (now - glowStart >= total) glowCount = 0 else frameGlowActive = true
    }
    if (frameGlowActive) frameAnimating = true
    // Styl "vybarveni": postup a pruhlednost jsou pro vsechny klavesy stejne (zacinaji naraz).
    frameFillProgress = 0f
    frameFillAlpha = 0f
    if (frameGlowActive && glowFill) {
        val t = now - glowStart
        val fillIn = fillInMs()
        val fillHold = fillHoldMs()
        val f = min(1f, t / fillIn.toFloat())
        frameFillTime = (t / (fillIn + fillHold + FILL_OUT_MS).toFloat()).coerceIn(0f, 1f)
        frameFillProgress = 1f - (1f - f) * (1f - f) // zpomalovani
        frameFillAlpha = if (t < fillIn + fillHold) 1f else 1f - (t - fillIn - fillHold) / FILL_OUT_MS.toFloat()
    }

    // Styl "slovo": pismena slova mizi z klaves, po dolozeni slova se vraci.
    frameFlyLabel = 1f
    if (flyCount > 0) {
        val ft = now - flyStart
        val hold = FLY_HOLD_MS
        val fadeMs = FLY_FADE_MS
        if (ft >= FLY_MS + hold + fadeMs) {
            flyCount = 0
        } else {
            frameAnimating = true
            frameFlyLabel = if (ft < FLY_MS + hold) 0f else (ft - FLY_MS - hold) / fadeMs.toFloat()
        }
    }

    prepareDrawn(now)
    drawHalos(canvas, now, radius)

    for (ki in keys.indices) drawKey(canvas, ki, keys[ki], now, radius, upper)

    if (frameDrawnRide) drawDrawnRide(canvas)
    drawGhosts(canvas, now, radius)
    drawHintPass(canvas, now, radius)
    drawPositionLocks(canvas)
    drawOverlays(canvas, now, radius)
    if (frameAnimating) {
        postInvalidateOnAnimation()
    } else if (frameWake != Long.MAX_VALUE) {
        // Barva drzi bez animace: staci jeden zpozdeny prekres na zacatek vybledani.
        handler.removeCallbacks(wake)
        handler.postDelayed(wake, frameWake + 1L)
    }
}

/** Pozadi pod klavesami. */
internal fun KeyboardView.drawBackdrop(canvas: Canvas) {
    // Pozadi jen v ramci teto plochy: rodic neorezava (kvuli bublinam), takze drawColor
    // by prekreslil i listu navrhu nad klavesami.
    val bs = bgShader
    if (bs != null) {
        fill.color = WHITE
        fill.shader = bs
        canvas.drawRect(0f, skipTopPx.toFloat(), width.toFloat(), height.toFloat(), fill)
        fill.shader = null
    } else {
        fill.color = theme.background
        canvas.drawRect(0f, skipTopPx.toFloat(), width.toFloat(), height.toFloat(), fill)
    }
}

/** Ukazka v nastaveni: priprava ztlumeni, stinu a pozadi. */
internal fun KeyboardView.prepareSpot(canvas: Canvas, now: Long) {
    // Ukazka v nastaveni: klavesy mimo vybranou skupinu jsou ztlumene, vybrane blikaji v barve akcentu.
    frameSpotOn = now < spotUntil
    if (!frameSpotOn && spotCount > 0) spotCount = 0
    if (frameSpotOn) frameAnimating = true
    if (frameSpotOn && spotMode == SPOT_GAPS) spotCount = fillGapRects()
    if (frameSpotOn && spotMode == SPOT_ROWGAPS) spotCount = fillRowGapRects()
    if (frameSpotOn && (spotMode == SPOT_FILL || spotMode == SPOT_OUTLINE || spotMode == SPOT_SIDES || spotMode == SPOT_TEXT ||
            spotMode == SPOT_SIDES_X || spotMode == SPOT_CORNERS)) {
        // Pri zmene rozmeru klaves se blikajici obdelniky prepocitaji z aktualnich klaves (zmizela-li klavesa, zustane stara poloha).
        val pk = spotPick
        if (pk != null) {
            val sn = fillSpotRects(pk)
            if (sn > 0) spotCount = sn
        }
    }
    if (frameSpotOn && spotMode == SPOT_LINE) {
        val line = dividerY()
        spotRects[1] = line - 1.5f * density
        spotRects[3] = line + 1.5f * density
    }
    frameSpotDims = frameSpotOn && spotCount > 0 && spotMode != SPOT_SHADOW && spotMode != SPOT_BG &&
        spotMode != SPOT_GAPS && spotMode != SPOT_ROWGAPS
    // Stin: pri ukazce se na chvili zvetsi az na 200 % a zabarvi se akcentem.
    frameShadowMul = 1f
    frameShadowSpot = 0f
    if (frameSpotOn && spotMode == SPOT_SHADOW) {
        frameShadowSpot = spotAlpha(now)
        // Pri ukazce se stin odsune az na 4x dal, aby byl dobre videt.
        frameShadowMul = 1f + 3f * frameShadowSpot
    }
    if (frameSpotOn && spotMode == SPOT_BG) {
        val a = spotAlpha(now)
        fill.color = (theme.accent and 0x00FFFFFF) or ((150f * a).toInt().coerceIn(0, 255) shl 24)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fill)
    }
}

/** Zare kolem klaves pod vsemi klavesami. */
internal fun KeyboardView.drawHalos(canvas: Canvas, now: Long, radius: Float) {
    // Neon: zare kolem klaves (shader) se kresli pod vsemi klavesami, aby sousedni klavesy nebyly kryty nerovnomerne.
    val gfx = glowFx
    if (gfx != null) {
        val gpad = 10f * density
        for (gi in keys.indices) {
            val gk = keys[gi]
            // Bez efektu se klavesa jen prebarvi, zadna zare kolem.
            if (!neonEnabled || gk.neonAt == 0L || (gk.kind != KIND_CHAR && gk.kind != KIND_SPACE)) continue
            val ga = neonAmount(gk, now)
            if (ga <= 0f) continue
            val gcx = gk.vx + gk.vw / 2f
            applyRainbow(gcx)
            val gcy = gk.y + gk.h / 2f
            val ghw = gk.vw / 2f - padX
            val ghh = gk.h / 2f - padY
            gfx.draw(canvas, gcx - ghw - gpad, gcy - ghh - gpad, 2f * (ghw + gpad), 2f * (ghh + gpad), radius, gpad, ga, if (gk.neonCol != 0) gk.neonCol else neon)
        }
        if (frameGlowActive && !glowFill) {
            // Neon po tahu: zare kolem klaves slova (stejny shader), barvy jako u rozsviceni klaves.
            for (ki in keys.indices) {
                val gk = keys[ki]
                if (gk.kind != KIND_CHAR && gk.kind != KIND_SPACE) continue
                val ga = glowAmount(ki, now)
                if (ga <= 0f) continue
                val gcx = gk.vx + gk.vw / 2f
            applyRainbow(gcx)
                val gcy = gk.y + gk.h / 2f
                val ghw = gk.vw / 2f - padX
                val ghh = gk.h / 2f - padY
                val gc = (swipeGlowCol(ga, -1, gcx) and 0x00FFFFFF) or 0xFF000000.toInt()
                gfx.draw(canvas, gcx - ghw - gpad, gcy - ghh - gpad, 2f * (ghw + gpad), 2f * (ghh + gpad), radius, gpad, ga, gc)
            }
        }
    }
}

/** Vrstvy nad klavesami: stopa, bublina, nabidka, diktovani. */
internal fun KeyboardView.drawOverlays(canvas: Canvas, now: Long, radius: Float) {
    if (frameSpotOn) drawSpot(canvas, now, radius)
    if (drawGlitch(canvas, now)) frameAnimating = true
    if (drawTrail(canvas, now)) frameAnimating = true
    if (drawBurst(canvas, now)) frameAnimating = true
    if (drawPreview(canvas, now)) frameAnimating = true
    drawArrowFlight(canvas, now, theme.text)
    drawPopup(canvas)
    drawMenu(canvas)
    drawFan(canvas)
    if (shiftNeedsFrame) {
        frameAnimating = true
        shiftNeedsFrame = false
    }
    if (drawEnterSlide(canvas, now)) frameAnimating = true
    if (drawSavedBanner(canvas, now)) frameAnimating = true
    if (drawSensitiveNotice(canvas, now)) frameAnimating = true
    if (drawCopiedNotice(canvas, now)) frameAnimating = true
    if (drawGhostNotice(canvas, now)) frameAnimating = true
    if (fingerShown) drawFinger(canvas, fingerPaint, fingerX, fingerY, density * fingerScale, theme.accent, fingerHeld, fingerTap)
    // S otevrenou vrstvou nad klavesnici kresli slovo ona.
    if (wordPopup == null) drawFly(canvas, now)
    if (drawVoice(canvas)) frameAnimating = true
}
