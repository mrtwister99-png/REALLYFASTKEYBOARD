package cz.reallyfast

import android.graphics.Canvas
import android.os.SystemClock
import android.view.MotionEvent
import cz.reallyfast.KeyboardView.Companion.CODE_LETTERS
import cz.reallyfast.KeyboardView.Companion.CODE_SYMBOLS
import cz.reallyfast.KeyboardView.Companion.KIND_BACKSPACE
import cz.reallyfast.KeyboardView.Companion.KIND_CHAR
import cz.reallyfast.KeyboardView.Companion.KIND_ENTER
import cz.reallyfast.KeyboardView.Companion.KIND_MACRO
import cz.reallyfast.KeyboardView.Companion.KIND_MODE
import cz.reallyfast.KeyboardView.Companion.KIND_SHIFT
import cz.reallyfast.KeyboardView.Companion.KIND_SPACE
import cz.reallyfast.KeyboardView.Companion.MAX_SAMPLES
import cz.reallyfast.KeyboardView.Companion.MENU_KIND_QUICK
import cz.reallyfast.KeyboardView.Companion.MENU_KIND_UNDO
import cz.reallyfast.KeyboardView.Companion.MODE_LETTERS
import cz.reallyfast.KeyboardView.Companion.SHIFT_OFF
import cz.reallyfast.KeyboardView.Companion.TRAIL_BURST_MS
import cz.reallyfast.KeyboardView.Companion.TRAIL_BURST_N
import cz.reallyfast.KeyboardView.Companion.BURST_POINTS
import cz.reallyfast.KeyboardView.Companion.T_BACKSPACE
import cz.reallyfast.KeyboardView.Companion.T_CONSUMED
import cz.reallyfast.KeyboardView.Companion.T_ERASE
import cz.reallyfast.KeyboardView.Companion.T_FAN
import cz.reallyfast.KeyboardView.Companion.T_MENU
import cz.reallyfast.KeyboardView.Companion.T_NONE
import cz.reallyfast.KeyboardView.Companion.T_POPUP
import cz.reallyfast.KeyboardView.Companion.MACRO_ITEM
import cz.reallyfast.KeyboardView.Companion.T_SELECT
import cz.reallyfast.KeyboardView.Companion.T_SPACE
import cz.reallyfast.KeyboardView.Companion.T_SWIPE
import cz.reallyfast.KeyboardView.Companion.T_TAP
import cz.reallyfast.KeyboardView.Companion.T_VOICE
import cz.reallyfast.KeyboardView.Companion.WHITE
import cz.reallyfast.KeyboardView.Key
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

// Zpracovani dotyku (klepnuti, tah, podrzeni, stisk dvema prsty).

internal fun KeyboardView.stopVoiceDelete() {
    voiceDeleting = false
    handler.removeCallbacks(voiceDeleteRepeat)
}

internal fun KeyboardView.inVoiceButton(x: Float, y: Float, cx: Float): Boolean =
    hypot(x - cx, y - 32 * density) <= 34 * density

/** Vlna po prejeti klavesy `k` z bodu (x, y); jen s animacemi. */
internal fun KeyboardView.startRipple(k: Key, x: Float, y: Float) {
    if (!animate || ringFx == null || traceDraw) return
    k.ringAt = SystemClock.uptimeMillis()
    k.ringBad = false
    k.ringX = ((x - k.vx) / max(1f, k.vw)).coerceIn(0f, 1f)
    k.ringY = ((y - k.y) / max(1f, k.h)).coerceIn(0f, 1f)
}

/** Spatny tah (dost dlouhy, ale nerozpoznany): prejete klavesy dvakrat cervene zapulzuji. */
internal fun KeyboardView.badPulse(start: Key) {
    if (!animate || ringFx == null || sampleCount < 2) return
    var len = 0f
    for (i in 1 until sampleCount) len += hypot(samples[i * 3] - samples[(i - 1) * 3], samples[i * 3 + 1] - samples[(i - 1) * 3 + 1])
    if (len < 2.2f * unitW) return // kratky tah = jen sklouznuty prst pri klepnuti
    val now = SystemClock.uptimeMillis()
    val last = keyAt(samples[(sampleCount - 1) * 3], samples[(sampleCount - 1) * 3 + 1])
    for (key in keys) {
        if (key.passed || key === start || key === last) {
            key.ringAt = now
            key.ringBad = true
            key.ringX = 0.5f
            key.ringY = 0.5f
        }
    }
    invalidate()
}

/** Rozprsknuti cary: z 32 bodu podel poslednich vzorku cary se rozletí jiskry. */
internal fun KeyboardView.startBurst(now: Long) {
    if (!animate || !drawTrailEnabled || burstFx == null || trailCount < 2) return
    val first = max(0, trailCount - BURST_POINTS)
    val n = trailCount - first
    var minX = Float.MAX_VALUE
    var minY = Float.MAX_VALUE
    var maxX = -Float.MAX_VALUE
    var maxY = -Float.MAX_VALUE
    for (i in 0 until TRAIL_BURST_N) {
        val si = first + (i * (n - 1)) / (TRAIL_BURST_N - 1)
        val x = samples[si * 3]
        val y = samples[si * 3 + 1]
        burstPts[i * 2] = x
        burstPts[i * 2 + 1] = y
        if (x < minX) minX = x
        if (x > maxX) maxX = x
        if (y < minY) minY = y
        if (y > maxY) maxY = y
    }
    val m = 60f * density
    burstL = minX - m
    burstT = minY - m
    for (i in 0 until TRAIL_BURST_N) {
        burstPts[i * 2] -= burstL
        burstPts[i * 2 + 1] -= burstT
    }
    burstSeed = random.nextFloat() * 1000f
    burstAt = now
    invalidate()
}

internal fun KeyboardView.drawBurst(canvas: Canvas, now: Long): Boolean {
    if (burstAt == 0L) return false
    val t = now - burstAt
    if (t >= TRAIL_BURST_MS) {
        burstAt = 0L
        return false
    }
    if (t < 0L) return true
    val c1 = if (trailCol != 0 && !fireTrail) (trailCol and 0x00FFFFFF) or 0xFF000000.toInt() else theme.accent
    val c2 = if (trailCol2 != 0) (trailCol2 and 0x00FFFFFF) or 0xFF000000.toInt() else Theme.blend(c1, WHITE, 0.6f)
    burstFx?.draw(canvas, burstL, burstT, t.toFloat(), burstSeed, density, burstPts, c1, c2)
    return true
}

internal fun KeyboardView.cancelTouch() {
    if (touchMode == T_ERASE) {
        listener?.onEraseCancel()
        eraseKey = null
        invalidate()
    }
    if (touchMode == T_SELECT) listener?.onSelectEnd()
    closeFan()
    // Nabidka drzena prstem po preruseni dotyku nesmi zustat viset.
    if (!menuSticky) closeMenu()
    handler.removeCallbacks(longPress)
    handler.removeCallbacks(repeat)
    handler.removeCallbacks(arrowRun)
    stopCursorLines()
    hideUndoArrow()
    stopVoiceDelete()
    endPreview()
    val endAt = SystemClock.uptimeMillis()
    for (k in keys) {
        // Projete klavesy po konci tahu doznivaji (casova znacka je predalokovana v klavese).
        if (k.passed && touchMode == T_SWIPE) k.passedFadeAt = endAt
        k.passed = false
    }
    if (touchMode == T_SWIPE) {
        trailEndedAt = endAt
        invalidate()
    }
    press(downKey, false)
    press(secondKey, false)
    touchMode = T_NONE
    activeId = -1
    secondId = -1
    undoId = -1
    undoHeld = false
    downKey = null
    secondKey = null
    if (pinching) listener?.onPinchEnd()
    pinching = false
    // Svisla nabidka po pusteni prstu plynule zajede zpet; ostatni nabidky mizi hned.
    if (popupVertical && popupKey != null && animate && popupEndAt == 0L) {
        popupEndAt = SystemClock.uptimeMillis()
        invalidate()
    } else {
        popupKey = null
        popupVertical = false
        popupEndAt = 0L
    }
    sampleCount = 0
}

internal fun KeyboardView.addSample(x: Float, y: Float, t: Long) {
    if (sampleCount >= MAX_SAMPLES) return
    val i = sampleCount * 3
    samples[i] = x
    samples[i + 1] = y
    samples[i + 2] = (t - downTime).toFloat()
    sampleCount++
}

internal fun span(e: MotionEvent): Float =
    if (e.pointerCount < 2) 0f else hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1))

internal fun KeyboardView.finishPinch() {
    if (span0 > 0f && lastSpan > 0f) listener?.onPinchScale(lastSpan / span0)
    listener?.onPinchEnd()
    pinching = false
    secondId = -1
    press(downKey, false)
    press(secondKey, false)
    touchMode = T_CONSUMED
}

/**
 * Shift drzeny prvnim prstem + klepnuti na smazani dalsim = jeden krok Zpet; Shift se drzi dal a kazde dalsi klepnuti
 * vrati dalsi krok. Vraci, zda dotyk patril kroku Zpet.
 */
internal fun KeyboardView.undoTap(e: MotionEvent): Boolean {
    val first = downKey ?: return false
    if (first.kind != KIND_SHIFT || e.findPointerIndex(activeId) < 0) return false
    if (!undoHeld && (touchMode != T_TAP || secondId != -1)) return false
    val i = e.actionIndex
    val k = keyAt(e.getX(i), e.getY(i)) ?: return false
    if (k.kind != KIND_BACKSPACE) return false
    val l = listener ?: return false
    // Prvni klepnuti bez ceho vracet se chova jako obycejne psani dvema prsty.
    if (!undoHeld && !l.onUndoAvailable()) return false
    handler.removeCallbacks(longPress)
    undoHeld = true
    touchMode = T_CONSUMED
    undoId = e.getPointerId(i)
    press(secondKey, false)
    secondKey = k
    press(k, true)
    l.onPressFeedback(k)
    val had = l.onUndoAvailable()
    l.onMenuAction(MENU_KIND_UNDO, 0)
    if (had) flyUndoArrow(l.onUndoAvailable())
    return true
}

/** Obycejne potvrzeni klavesy (pri psani dvema prsty). */
internal fun KeyboardView.commitSimple(k: Key?) {
    if (k == null || touchMode == T_CONSUMED) return
    if (touchMode == T_BACKSPACE && repeatCount > 0 || touchMode == T_ERASE) return
    listener?.onKeyTap(k)
}

internal fun KeyboardView.startPrimary(id: Int, x: Float, y: Float, time: Long) {
    val k = keyAt(x, y) ?: return
    activeId = id
    downKey = k
    downX = x
    downY = y
    downTime = time
    moved = false
    longPressFired = false
    cursorMoved = false
    consumedDx = 0f
    spaceAxis = 0
    stopCursorLines()
    lastX = x
    lastY = y
    repeatCount = 0
    sampleCount = 0
    addSample(x, y, time)
    trailCount = 0
    press(k, true)
    startPreview(k)
    listener?.onPressFeedback(k)
    touchMode = when (k.kind) {
        KIND_BACKSPACE -> T_BACKSPACE
        KIND_SPACE -> T_SPACE
        else -> T_TAP
    }
    eraseKey = null
    eraseRefused = false
    if (k.kind == KIND_BACKSPACE) {
        listener?.onEraseDisarm()
        handler.postDelayed(repeat, 350)
    }
    val delay = RustBridge.settings.longPressDelayMs.toLong()
    if (k.kind == KIND_SHIFT) handler.postDelayed(arrowRun, maxOf(delay, 250L))
    if (k.kind == KIND_CHAR && (k.holdMacro != null || k.alts.isNotEmpty())) {
        handler.postDelayed(longPress, delay)
    } else if (k.kind == KIND_MODE && (k.code == CODE_SYMBOLS || k.code == CODE_LETTERS)) {
        handler.postDelayed(longPress, maxOf(delay, 300L))
    } else if (k.kind == KIND_ENTER && voiceAllowed && RustBridge.settings.voiceByEnter) {
        handler.postDelayed(longPress, maxOf(delay, 350L))
    } else if (k.kind == KIND_MACRO) {
        // Podrzeni tlacitka maker otevre emoji.
        handler.postDelayed(longPress, maxOf(delay, 300L))
    } else if (k.kind == KIND_SPACE) {
        // Mezernik: delsi prodleva, aby pomalejsi tap neprepnul jazyk omylem.
        handler.postDelayed(longPress, maxOf(2 * delay, 500L))
    }
}

/**
 * Geometrie gumy: [poloha prstu na zacatku, hranice plne rychlosti] v px od vnitrni hrany klavesy smazani dovnitr
 * klavesnice. Hranice z nastaveni je v sirkach sousedni klavesy ze skutecne rady.
 */
internal fun KeyboardView.eraseGeometry(k: Key, inwardLeft: Boolean, x: Float): FloatArray {
    val edge = if (inwardLeft) k.x else k.x + k.w
    val next = keys.filter { it !== k && abs(it.y - k.y) < 1f && if (inwardLeft) it.x + it.w <= edge + 1f else it.x >= edge - 1f }
        .minByOrNull { abs(it.x + it.w / 2f - edge) }
    val unit = next?.w ?: unitW
    return floatArrayOf(if (inwardLeft) edge - x else x - edge, RustBridge.settings.eraseFullAt * unit)
}

private fun KeyboardView.startErase(k: Key, inwardLeft: Boolean): Boolean {
    // Plati na pismenech i na obou strankach symbolu (pri psani cisel a prikladu).
    if (eraseRefused) return false
    val geo = eraseGeometry(k, inwardLeft, downX)
    if (listener?.onEraseStart(geo) != true) {
        eraseRefused = true
        return false
    }
    // Opakovane mazani ani puvodni tah na slovo uz nebezi.
    handler.removeCallbacks(repeat)
    handler.removeCallbacks(longPress)
    touchMode = T_ERASE
    moved = true
    eraseKey = k
    eraseInwardLeft = inwardLeft
    eraseMax = geo[1]
    eraseLook = LOOK_NONE
    prepareErase()
    endPreview()
    return true
}

private fun KeyboardView.moveErase(x: Float) {
    val k = eraseKey ?: return
    // Na konci osy se klavesa zastavi: dalsi tah uz nic nemeni a navrat zacne hned, jak se prst vrati k nemu.
    val u = min(eraseMax, if (eraseInwardLeft) k.x - x else x - (k.x + k.w))
    eraseX = if (eraseInwardLeft) k.x - u else k.x + k.w + u
    listener?.onEraseMove(u)
    invalidate()
}

internal fun KeyboardView.movePrimary(e: MotionEvent, idx: Int) {
    val k = downKey ?: return
    // Historicke vzorky: displej 120 Hz + touch 240 Hz -> vyrazne pres 60 vzorku za sekundu.
    for (h in 0 until e.historySize) addSample(e.getHistoricalX(idx, h), e.getHistoricalY(idx, h), e.getHistoricalEventTime(h))
    val x = e.getX(idx)
    val y = e.getY(idx)
    addSample(x, y, e.eventTime)
    lastX = x
    lastY = y
    val dx = x - downX
    val dy = y - downY
    val slop = 0.4f * unitW
    when (touchMode) {
        T_MENU -> {
            val sel = menuAt(x, y)
            if (sel != menuSel) {
                menuSel = sel
                invalidate()
            }
        }
        T_POPUP -> {
            val stack = popupKey
            val sel = if (popupVertical && stack != null) (((stack.y + rowH) - y) / popupCell).toInt().coerceIn(0, popupAlts.size - 1)
            else altAt(x, y)
            if (sel != popupSel) {
                popupSel = sel
                invalidate()
            }
        }
        T_FAN -> moveFan(x, y)
        T_TAP -> if (hypot(dx, dy) > slop) {
            moved = true
            handler.removeCallbacks(longPress)
            if (tryStartFan(k, dx, dy)) {
                touchMode = T_FAN
                k.neonAt = 0L
                endPreview()
                moveFan(x, y)
            } else if (swipeAllowed && k.isLetter && mode == MODE_LETTERS && RustBridge.settings.swipeEnabled) {
                touchMode = T_SWIPE
                k.neonAt = 0L // pri tahu se klavesa nerozsveti
                motionStart()
                motionAt(downX, downY)
                motionAt(x, y)
                clearGlitch(k)
                k.tapAt = 0L
                undoPaint(k)
                endPreview()
                if (traceOn) {
                    startRipple(k, downX, downY)
                    markPassed(k)
                    keyAt(x, y)?.let { if (it.isLetter) { if (!it.passed) startRipple(it, x, y); markPassed(it) } }
                }
                trailCount = sampleCount
                invalidate()
            }
        }
        T_SWIPE -> {
            motionAt(x, y)
            if (traceOn) keyAt(x, y)?.let { if (it.isLetter) { if (!it.passed) startRipple(it, x, y); markPassed(it) } }
            trailCount = sampleCount
            invalidate()
        }
        // Podrzeni plati jen na miste: prst musi zustat v kruhu kolem zacatku.
        T_SPACE -> if (hypot(dx, dy) > slop || spaceAxis != 0) {
            moved = true
            handler.removeCallbacks(longPress)
            // Prvni smer se urci pri vyjeti z kruhu; druhy se prida, jakmile do nej prst zretelne vyjede.
            if (spaceAxis == 0) spaceAxis = if (abs(dy) > abs(dx) * 1.2f) AXIS_LINES else AXIS_SIDE
            val joined = joinAxes(dx / unitW, dy / rowH, spaceAxis)
            // Do stran se pocita az od mista, kde se osa pridala, aby kurzor neposkocil.
            if (joined and AXIS_SIDE != 0 && spaceAxis and AXIS_SIDE == 0) consumedDx = dx
            spaceAxis = joined
            if (spaceAxis and AXIS_LINES != 0) moveCursorLines(dy / rowH)
            if (spaceAxis and AXIS_SIDE == 0) return
            // Pomaly tah = posun po znacich; rychly svih (do 220 ms) se vyhodnoti az po zvednuti.
            val step = 0.4f * unitW
            if (RustBridge.settings.gestureSpaceCursor && e.eventTime - downTime > 220 && abs(dx - consumedDx) >= step) {
                val steps = RustBridge.cursorSteps(dx - consumedDx, unitW)
                if (steps != 0) {
                    consumedDx += steps * step
                    cursorMoved = true
                    listener?.onCursorSteps(steps)
                }
            }
        }
        T_BACKSPACE -> {
            // Tah z klavesy smazani dovnitr klavesnice: natahovaci mazani (smazani vlevo se zrcadli).
            val inwardLeft = k.x + k.w / 2f > width / 2f
            if ((if (inwardLeft) -dx else dx) > slop && startErase(k, inwardLeft)) {
                moveErase(x)
            } else if (dx < -slop) {
                moved = true
                handler.removeCallbacks(repeat)
            }
        }
        T_ERASE -> moveErase(x)
        T_SELECT -> {
            val sx = (x - holdX) / unitW
            val sy = (y - holdY) / rowH
            if (abs(sx) >= SELECT_START || abs(sy) >= LINE_START) cursorMoved = true
            listener?.onSelectMove(sx, sy)
        }
    }
}

internal fun KeyboardView.upPrimary(e: MotionEvent) {
    val k = downKey ?: return
    handler.removeCallbacks(longPress)
    handler.removeCallbacks(repeat)
    stopCursorLines()
    val idx = max(0, e.findPointerIndex(activeId))
    val dx = e.getX(idx) - downX
    val dy = e.getY(idx) - downY
    val dt = (e.eventTime - downTime).toFloat()
    val l = listener ?: return
    when (touchMode) {
        T_POPUP -> popupAlts.getOrNull(popupSel)?.let {
            if (it == MACRO_ITEM) popupKey?.let { key -> l.onKeyHold(key) } else l.onAltText(it)
        }
        T_MENU -> if (menuSel >= 0) {
            val sel = menuSel
            val kind = menuKind
            if (keepsMenuOpen(kind, sel)) {
                // Jazyk: nabidka zustava otevrena, po zmene rozlozeni se postavi znovu.
                menuSticky = true
                menuSel = -1
            } else {
                closeMenu()
            }
            l.onMenuAction(kind, sel)
        } else {
            menuSticky = true // prst zvednut bez vyberu: nabidka ceka na klepnuti
        }
        T_BACKSPACE -> {
            val g = if (moved) RustBridge.gesture(k.kind, dx, dy, dt, unitW, rowH) else RustBridge.ACTION_NONE
            if (g != RustBridge.ACTION_NONE) l.onGestureAction(g) else if (repeatCount == 0) l.onKeyTap(k)
            l.onEraseDisarm()
        }
        // Pusteni gumy: zustane to, co je videt; zadne dalsi mazani ani obycejny Backspace.
        T_ERASE -> {
            l.onEraseEnd()
            eraseKey = null
            invalidate()
        }
        // Po oznacovani zustane vyber; podrzeni bez tahu nedela nic.
        T_SELECT -> if (cursorMoved) l.onSelectEnd()
        T_FAN -> finishFan()
        T_SPACE -> if (!cursorMoved && !longPressFired) {
            val g = if (moved) RustBridge.gesture(k.kind, dx, dy, dt, unitW, rowH) else RustBridge.ACTION_NONE
            if (g != RustBridge.ACTION_NONE) l.onGestureAction(g) else l.onKeyTap(k)
        }
        T_TAP, T_SWIPE -> {
            val g = if (moved) RustBridge.gesture(k.kind, dx, dy, dt, unitW, rowH) else RustBridge.ACTION_NONE
            if (g != RustBridge.ACTION_NONE) {
                l.onGestureAction(g)
            } else if (touchMode == T_SWIPE) {
                l.onBeforeSwipe()
                // Stojici prst neposila pohyb: cekani na poslednim pismenu je videt az z casu zvednuti.
                addSample(e.getX(idx), e.getY(idx), e.eventTime)
                val words = RustBridge.swipe(samples, sampleCount * 3, shiftState != SHIFT_OFF, preview)
                // Prazdny vysledek = prilis kratky / pomaly tah -> bereme jako tap.
                if (words.isEmpty()) {
                    badPulse(k)
                    l.onKeyTap(k)
                } else {
                    startBurst(SystemClock.uptimeMillis())
                    motionEnd()
                    l.onSwipeWords(words)
                }
            } else if (!longPressFired) {
                l.onKeyTap(k)
            }
        }
    }
}

internal fun KeyboardView.onLongPress() {
    val k = downKey ?: return
    if (touchMode == T_TAP && !moved && k.kind == KIND_ENTER) {
        // Podrzeny Enter = diktovani; poslech trva, dokud je klavesa drzena.
        longPressFired = true
        touchMode = T_VOICE
        listener?.onPressFeedback(k)
        listener?.onVoiceStart()
        return
    }
    if (touchMode == T_SPACE && !moved && RustBridge.settings.gestureSpaceCursor) {
        // Podrzeny mezernik: od ted tah do stran, nahoru i dolu oznacuje text. Vibrace ohlasi, ze je pripraveno.
        holdX = lastX
        holdY = lastY
        longPressFired = true
        touchMode = T_SELECT
        listener?.onPressFeedback(k)
        return
    }
    if (touchMode == T_TAP && !moved && k.kind == KIND_MODE && (k.code == CODE_SYMBOLS || k.code == CODE_LETTERS)) {
        openMenu(k, quickLabels(), quickIcons, MENU_KIND_QUICK, sticky = false)
        longPressFired = true
        touchMode = T_MENU
        previewKey = null
        listener?.onPressFeedback(k)
        invalidate()
        return
    }
    if (touchMode == T_TAP && !moved && k.kind == KIND_MACRO) {
        longPressFired = true
        touchMode = T_CONSUMED
        press(k, false)
        listener?.onPressFeedback(k)
        listener?.onKeyHold(k)
        return
    }
    // Makro se vlozi rovnou jen u klavesy bez dalsich znaku; jinak je jednou z polozek nabidky.
    if (touchMode == T_TAP && !moved && k.kind == KIND_CHAR && k.holdMacro != null && k.alts.isEmpty()) {
        // Makro na podrzeni: misto nabidky variant se vlozi makro.
        longPressFired = true
        touchMode = T_CONSUMED
        press(k, false)
        listener?.onPressFeedback(k)
        listener?.onKeyHold(k)
        return
    }
    if (touchMode != T_TAP || k.alts.isEmpty()) return
    val stack = stackAlts(k)
    if (stack != null) openStackPopup(k, stack) else openPopup(k, k.alts)
    popupSel = 0
    previewKey = null
    longPressFired = true
    touchMode = T_POPUP
    listener?.onPressFeedback(k)
    invalidate()
}

/**
 * Znaky svisle nabidky pro klavesy , a . ve spodni rade pismen (zdola nahoru) presne podle nastaveni uzivatele.
 * Jine klavesy: null (vodorovna nabidka).
 */
internal fun KeyboardView.stackAlts(k: Key): String? {
    // Podle pozice (src), ne podle znaku: plati i po premapovani klaves a na obou strankach symbolu.
    if (k.kind != KIND_CHAR || k.alts.isEmpty()) return null
    if (k.src != ','.code && k.src != '.'.code) return null
    val lowest = keys.maxOfOrNull { it.y } ?: return null
    if (k.y < lowest - 1f) return null
    // Znaky a jejich poradi (zdola nahoru) urcuje uzivatel v Konfiguraci klavesnice; vychozi jsou primo v rozlozeni.
    return k.alts
}

/** Svisla nabidka nad klavesou: bunky od klavesy nahoru, nejvyse do radku cisel (a pet znaku). */
internal fun KeyboardView.openStackPopup(k: Key, altsText: String) {
    openPopup(k, altsText)
    val first = keys.minOfOrNull { it.y } ?: k.y
    var n = minOf(popupAlts.size, 6)
    // Nahoru jen tolik bunek, kolik je radku nad klavesou (a kolik se vejde nad horni okraj).
    val above = ((k.y - first) / rowH + 0.5f).toInt()
    n = minOf(n, above + 1)
    while (n > 1 && k.y - (n - 1) * rowH < -overflowTop.toFloat()) n--
    popupAlts = popupAlts.take(n)
    popupVertical = true
    popupCell = rowH
    popupTop = k.y + rowH - popupAlts.size * popupCell // horni hrana (nad ni se stavi editor klavesy)
    popupStart = SystemClock.uptimeMillis()
}

/** Pripravi nabidku variant (`alts` = znaky, kazdy jedna varianta) nad klavesou `k`. */
internal fun KeyboardView.openPopup(k: Key, altsText: String) {
    popupVertical = false
    popupEndAt = 0L
    val alts = ArrayList<String>(8)
    var i = 0
    val upper = shiftState != SHIFT_OFF && mode == MODE_LETTERS
    while (i < altsText.length) {
        val cp = altsText.codePointAt(i)
        val s = String(Character.toChars(cp))
        alts.add(if (upper) s.uppercase() else s)
        i += Character.charCount(cp)
    }
    if (k.holdMacro != null && altsText.isNotEmpty()) {
        alts.add(0, MACRO_ITEM)
        popupMacroFace = k.macroFace
    }
    popupKey = k
    popupAlts = alts
    popupCell = max(unitW, 44f * density)
    placeAlts(k)
}

/**
 * Az tri znaky kolem klavesy: prvni nahore, druhy sikmo vlevo, treti sikmo vpravo. U krajnich klaves, kde by
 * bunka vylezla z obrazovky, miri druhy sikmo dovnitr a treti primo do strany (dovnitr klavesnice).
 */
private fun KeyboardView.placeAlts(k: Key) {
    val cell = popupCell
    val mid = k.vx + k.vw / 2f
    val cx = mid.coerceIn(cell / 2f, max(cell / 2f, width - cell / 2f))
    val above = max(-overflowTop.toFloat(), k.y - rowH)
    val edge = if (mid - 1.5f * cell < 0f) 1 else if (mid + 1.5f * cell > width) -1 else 0
    popupCellX[0] = cx - cell / 2f
    popupCellY[0] = above
    popupCellX[1] = popupCellX[0] + if (edge == 0) -cell else edge * cell
    popupCellY[1] = above
    popupCellX[2] = popupCellX[0] + if (edge == 0) cell else edge * cell
    popupCellY[2] = if (edge == 0) above else k.y
    // Ctvrta polozka (makro a tri znaky): u krajni klavesy o dva sloupce dovnitr, jinak vedle klavesy smerem ke stredu.
    popupCellX[3] = popupCellX[0] + if (edge == 0) (if (mid < width / 2f) cell else -cell) else 2 * edge * cell
    popupCellY[3] = if (edge == 0) k.y else above
    popupLeft = popupCellX[0]
    popupTop = above
}

/** Ktery znak je pod prstem: bez posunu prvni, jinak ten s nejblizsi bunkou. */
internal fun KeyboardView.altAt(x: Float, y: Float): Int {
    val k = popupKey ?: return 0
    val count = min(popupAlts.size, popupCellX.size)
    if (hypot(x - (k.vx + k.vw / 2f), y - (k.y + k.h / 2f)) < 0.45f * min(popupCell, rowH)) return 0
    var best = 0
    var distance = Float.MAX_VALUE
    for (i in 0 until count) {
        val d = hypot(x - (popupCellX[i] + popupCell / 2f), y - (popupCellY[i] + rowH / 2f))
        if (d < distance) {
            distance = d
            best = i
        }
    }
    return best
}

// ------------------------------------------------------------------ S Pen / hover / TalkBack

/** Posun po radcich: `y` je vychyleni od zacatku tahu ve vyskach rady; drzeni opakuje, dal od klavesy rychleji. */
private fun KeyboardView.moveCursorLines(y: Float) {
    if (!RustBridge.settings.gestureSpaceCursor) return
    lineY = y
    val direction = lineDirection(y, lineDir)
    if (direction == lineDir) return
    handler.removeCallbacks(lineRepeat)
    lineDir = direction
    if (direction == 0) return
    cursorMoved = true
    listener?.onCursorLine(direction)
    handler.postDelayed(lineRepeat, maxOf(lineDelay(y), 420L))
}

internal fun KeyboardView.stopCursorLines() {
    lineDir = 0
    handler.removeCallbacks(lineRepeat)
}
