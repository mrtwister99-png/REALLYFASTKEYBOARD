package cz.reallyfast

import android.view.MotionEvent
import kotlin.math.abs

// Prsty na klavesnici: rozdeleni dotyku (hlavni a druhy prst, pinch, nabidky).
// Presunuto z KeyboardView.kt (rozsireni tridy).

internal fun KeyboardView.handleTouch(e: MotionEvent): Boolean {
    if (rowEditMode) return rowEditTouch(e)
    // Nahled: volne misto nad prvni radou prekryva radek s popiskem, klepnuti tam patri jemu.
    if (preview && e.actionMasked == MotionEvent.ACTION_DOWN && e.y < skipTopPx) return false
    if (preview && previewTouch && e.actionMasked == MotionEvent.ACTION_DOWN) {
        stopDemos(finish = true)
        onUserTouch?.invoke()
    }
    if (preview && !previewTouch) {
        val pick = onKeyPick ?: return false
        if (e.actionMasked == MotionEvent.ACTION_UP) keyAt(e.x, e.y)?.let(pick)
        return true
    }
    if (dictating) {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                voiceTouch = true
                voicePlayTouch = voicePaused && inPlayButton(e.x, e.y)
                voiceAgainTouch2 = inVoiceAgainButton(e.x, e.y)
                voiceModeTouch = inVoiceMode(e.x, e.y)
                if (inVoiceButton(e.x, e.y, 32 * density)) {
                    // Smazani: hned jednou, pri drzeni se opakuje.
                    voiceDeleting = true
                    listener?.onVoiceDelete()
                    handler.postDelayed(voiceDeleteRepeat, 450)
                }
            }
            MotionEvent.ACTION_UP -> {
                stopVoiceDelete()
                // prst, ktery diktovani spustil dlouhym stiskem, muze byt stale dole: jen dokoncit gesto
                if (touchMode != T_NONE) cancelTouch()
                if (voiceModeTouch && inVoiceMode(e.x, e.y)) listener?.onVoiceMode()
                else if (voiceAgainTouch2 && inVoiceAgainButton(e.x, e.y)) listener?.onVoiceSend()
                else if (voiceTouch && inVoiceButton(e.x, e.y, width - 32 * density)) listener?.onVoiceStop()
                else if (voicePlayTouch && voicePaused && inPlayButton(e.x, e.y)) listener?.onVoiceResume()
                voiceTouch = false
                voicePlayTouch = false
                voiceAgainTouch2 = false
                voiceModeTouch = false
            }
            MotionEvent.ACTION_CANCEL -> {
                stopVoiceDelete()
                cancelTouch()
                voiceTouch = false
                voicePlayTouch = false
                voiceAgainTouch2 = false
                voiceModeTouch = false
            }
        }
        return true
    }
    if (menuKey != null && menuSticky) {
        // Otevrena nabidka: klepnuti na polozku ji spusti, klepnuti mimo nabidku zavre.
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                val sel = menuAt(e.x, e.y)
                if (sel != menuSel) {
                    menuSel = sel
                    invalidate()
                }
            }
            MotionEvent.ACTION_UP -> {
                val sel = menuAt(e.x, e.y)
                val kind = menuKind
                if (keepsMenuOpen(kind, sel)) {
                    menuSel = -1
                    invalidate()
                } else {
                    closeMenu()
                }
                if (sel >= 0) listener?.onMenuAction(kind, sel)
                else if (kind == MENU_KIND_MACRO && e.eventTime - menuOpenedAt <= MACRO_DOUBLE_TAP_MS &&
                    keyAt(e.x, e.y)?.kind == KIND_MACRO) listener?.onMacroDoubleTap()
            }
            MotionEvent.ACTION_CANCEL -> closeMenu()
        }
        return true
    }
    when (e.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
            cancelTouch()
            startPrimary(e.getPointerId(0), e.x, e.y, e.eventTime)
        }
        MotionEvent.ACTION_POINTER_DOWN -> {
            // Druhy prst: bud krok Zpet (drzeny Shift), rychle psani dvema palci, nebo pinch.
            if (!undoTap(e) && e.pointerCount == 2 && secondId == -1 && activeId != -1 &&
                touchMode != T_SWIPE && touchMode != T_POPUP && touchMode != T_CONSUMED && touchMode != T_MENU && touchMode != T_ERASE && touchMode != T_SELECT && touchMode != T_FAN) {
                val i = e.actionIndex
                handler.removeCallbacks(longPress)
                handler.removeCallbacks(repeat)
                secondId = e.getPointerId(i)
                secondKey = tapKeyAt(e.getX(i), e.getY(i))
                press(secondKey, true)
                secondKey?.let { startPreview(it) }
                secondKey?.let { listener?.onPressFeedback(it) }
                span0 = span(e)
                lastSpan = span0
                pinching = false
                if (e.pointerCount >= 2) sideDrag.start(e.getX(0), e.getY(0), e.getX(1), e.getY(1), width.toFloat(), unitW, RustBridge.settings.gestureOneHand && !preview)
            }
        }
        MotionEvent.ACTION_MOVE -> {
            if (secondId != -1) {
                if (e.pointerCount >= 2) {
                    lastSpan = span(e)
                    if (!pinching) {
                        val side = sideDrag.move(e.getX(0), e.getY(0), e.getX(1), e.getY(1))
                        if (side != 0) {
                            endSideDrag()
                            listener?.onOneHand(side)
                            return true
                        }
                    }
                    if (!pinching && !sideDrag.waiting && RustBridge.settings.gesturePinchResize && span0 > 0f &&
                        abs(lastSpan / span0 - 1f) > 0.10f) {
                        pinching = true
                        press(downKey, false)
                        press(secondKey, false)
                        listener?.onPinchStart()
                    }
                    // Velikost se meni zive, uz behem pohybu prstu.
                    if (pinching && span0 > 0f) listener?.onPinchScale(lastSpan / span0)
                }
            } else {
                val idx = e.findPointerIndex(activeId)
                if (idx >= 0) movePrimary(e, idx)
            }
        }
        MotionEvent.ACTION_POINTER_UP -> {
            val id = e.getPointerId(e.actionIndex)
            if (undoHeld && (id == undoId || id == activeId)) {
                // Zvednuti prstu ze smazani nechava Shift drzeny pro dalsi krok.
                if (id == undoId) {
                    press(secondKey, false)
                    secondKey = null
                    undoId = -1
                } else {
                    press(downKey, false)
                    handler.removeCallbacks(arrowRun)
                    hideUndoArrow()
                }
            } else if (secondId != -1 && (id == activeId || id == secondId)) {
                if (pinching) {
                    finishPinch()
                } else if (sideDrag.dragged) {
                    // Nedotazeny tah dvema prsty nic nenapise.
                    endSideDrag()
                } else if (id == activeId) {
                    // Prvni prst nahoru driv: potvrdit jeho klavesu, druhy prst pokracuje jako tap.
                    commitSimple(downKey)
                    press(downKey, false)
                    val idx = e.findPointerIndex(secondId)
                    activeId = secondId
                    downKey = secondKey
                    if (idx >= 0) {
                        downX = e.getX(idx)
                        downY = e.getY(idx)
                    }
                    downTime = e.eventTime
                    sampleCount = 0
                    moved = false
                    longPressFired = false
                    repeatCount = 0
                    touchMode = T_TAP
                    secondId = -1
                    secondKey = null
                } else {
                    // Druhy prst nahoru driv: zachovat poradi stisku.
                    commitSimple(downKey)
                    commitSimple(secondKey)
                    press(downKey, false)
                    press(secondKey, false)
                    touchMode = T_CONSUMED
                    secondId = -1
                    secondKey = null
                }
            }
        }
        MotionEvent.ACTION_UP -> {
            if (pinching) finishPinch() else upPrimary(e)
            cancelTouch()
        }
        MotionEvent.ACTION_CANCEL -> cancelTouch()
    }
    return true
}

/** Konec tahu dvema prsty: zbytek dotyku se uz nevyhodnocuje a nic se nenapise. */
private fun KeyboardView.endSideDrag() {
    press(downKey, false)
    press(secondKey, false)
    endPreview()
    touchMode = T_CONSUMED
    secondId = -1
    secondKey = null
}
