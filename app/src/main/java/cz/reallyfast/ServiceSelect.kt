package cz.reallyfast

import android.os.SystemClock
import android.view.KeyEvent
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection

// Napojeni oznacovani mezernikem (SpaceSelect.kt) na editor. Text se drzi jen v pameti po dobu gesta.
// V heslech a citlivych polich se necte vubec: vyber se rozsiruje po znacich klavesami Shift + sipka.

private const val SELECT_LIMIT = 5_000

internal class SpaceSelecting(
    val serial: Int,
    /** Slova v zachycenem textu; null = pole se necte, posouva se klavesami. */
    val words: WordSelection?,
    /** Poloha zacatku zachyceneho textu v poli. */
    val base: Int,
) {
    /** Bezici smer (AXIS_SIDE nebo AXIS_LINES) a krok v nem (-1, 0, 1). */
    var axis = 0
    var side = 0
    var line = 0
    var offsetX = 0f
    var offsetY = 0f
    /** Po radcich se hybalo: pred dalsim slovem se konec vyberu precte z editoru. */
    var lineMoved = false
}

private fun KeyboardService.captureSelection(ic: InputConnection): SpaceSelecting {
    val keysOnly = SpaceSelecting(inputSerial, null, 0)
    if (passwordField || noLearning) return keysOnly
    val before = ic.getTextBeforeCursor(SELECT_LIMIT, 0)?.toString() ?: return keysOnly
    val after = ic.getTextAfterCursor(SELECT_LIMIT, 0)?.toString() ?: return keysOnly
    val selected = ic.getSelectedText(0)?.toString() ?: ""
    val extracted = ic.getExtractedText(ExtractedTextRequest(), 0) ?: return keysOnly
    val start = extracted.startOffset + minOf(extracted.selectionStart, extracted.selectionEnd)
    val words = WordSelection(before + selected + after, before.length, before.length + selected.length) { t, forward ->
        RustBridge.wordJumpLen(t, forward)
    }
    return SpaceSelecting(inputSerial, words, start - before.length)
}

/**
 * Prst se po podrzeni mezerniku posunul: `x` = vychyleni od mista drzeni v sirkach klavesy, `y` ve vyskach rady.
 * Do stran se oznacuje po slovech, nahoru a dolu po radcich; bezi vzdy jen jeden z obou smeru.
 */
internal fun KeyboardService.moveSpaceSelect(x: Float, y: Float) {
    if (searchMode || dictating) return
    var s = selecting?.takeIf { it.serial == inputSerial }
    val axis = selectAxis(x, y, s?.axis ?: 0)
    val side = if (axis == AXIS_SIDE) selectDirection(x, s?.side ?: 0) else 0
    val line = if (axis == AXIS_LINES) lineDirection(y, s?.line ?: 0) else 0
    if (s == null) {
        if (side == 0 && line == 0) return
        val ic = currentInputConnection ?: return
        flushSwipeLearning()
        commitComposing(ic)
        lastSwipe = null
        lastFix = null
        autoSpace = false
        s = captureSelection(ic)
        selecting = s
    }
    s.axis = axis
    s.offsetX = x
    s.offsetY = y
    // Prvni krok v ose hned; druhy az po delsi chvili, aby slo oznacit jen jedno slovo nebo radek.
    if (side != s.side) {
        s.side = side
        handler.removeCallbacks(selectTick)
        if (side != 0) {
            stepSide(s)
            handler.postDelayed(selectTick, maxOf(selectDelay(x), SELECT_FIRST_MS))
        }
    }
    if (line != s.line) {
        s.line = line
        handler.removeCallbacks(selectLineTick)
        if (line != 0) {
            stepLine(s)
            handler.postDelayed(selectLineTick, maxOf(lineDelay(y), SELECT_FIRST_MS))
        }
    }
}

private const val SELECT_FIRST_MS = 420L

internal fun KeyboardService.tickSpaceSelect() {
    val s = selecting ?: return
    if (s.serial != inputSerial || s.side == 0) return
    stepSide(s)
    handler.postDelayed(selectTick, selectDelay(s.offsetX))
}

internal fun KeyboardService.tickSpaceSelectLine() {
    val s = selecting ?: return
    if (s.serial != inputSerial || s.line == 0) return
    stepLine(s)
    handler.postDelayed(selectLineTick, lineDelay(s.offsetY))
}

/** Po posunu po radcich si konec vyberu precte z editoru. */
private fun syncAfterLine(ic: InputConnection, s: SpaceSelecting) {
    val words = s.words
    if (words == null || !s.lineMoved) return
    ic.getExtractedText(ExtractedTextRequest(), 0)?.let {
        // Nektera pole vraci vyber serazeny: pohyblivy konec je ten, ktery neni kotva.
        val end = it.startOffset + it.selectionEnd - s.base
        words.moveTo(if (end == words.anchor) it.startOffset + it.selectionStart - s.base else end)
    }
    s.lineMoved = false
}

private fun KeyboardService.stepSide(s: SpaceSelecting) {
    val ic = currentInputConnection ?: return
    syncAfterLine(ic, s)
    val words = s.words
    val forward = s.side > 0
    if (words == null) {
        shiftArrow(ic, if (forward) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT)
    } else if (words.step(forward)) {
        ic.setSelection(s.base + words.anchor, s.base + words.focus)
    }
}

private fun KeyboardService.stepLine(s: SpaceSelecting) {
    val ic = currentInputConnection ?: return
    syncAfterLine(ic, s)
    val forward = s.line > 0
    // Na kraji textu se sipka neposila: pole by ji nemuselo zpracovat a presunulo by se jinam.
    if (s.words?.atLimit(forward) == true) return
    shiftArrow(ic, if (forward) KeyEvent.KEYCODE_DPAD_DOWN else KeyEvent.KEYCODE_DPAD_UP)
    s.lineMoved = true
}

private fun shiftArrow(ic: InputConnection, code: Int) {
    val now = SystemClock.uptimeMillis()
    val meta = KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON
    ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SHIFT_LEFT, 0, meta))
    ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0, meta))
    ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0, meta))
    ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_SHIFT_LEFT, 0))
}

/** Pusteni prstu (nebo preruseni): casovac stoji, vyber v poli zustava. */
internal fun KeyboardService.endSpaceSelect() {
    handler.removeCallbacks(selectTick)
    handler.removeCallbacks(selectLineTick)
    if (selecting == null) return
    selecting = null
    updateShift()
    scheduleSuggestions()
}
