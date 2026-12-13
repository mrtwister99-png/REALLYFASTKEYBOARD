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
    var direction = 0
    var offsetX = 0f
    var offsetY = 0f
    /** Oznacuje se po radcich (nahoru / dolu), ne po slovech. */
    var vertical = false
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
 * Do stran se oznacuje po slovech, nahoru a dolu po radcich.
 */
internal fun KeyboardService.moveSpaceSelect(x: Float, y: Float) {
    if (searchMode || dictating) return
    var s = selecting?.takeIf { it.serial == inputSerial }
    val vertical = selectVertical(x, y, s?.vertical ?: false)
    val current = if (s != null && s.vertical == vertical) s.direction else 0
    val direction = if (vertical) lineDirection(y, current) else selectDirection(x, current)
    if (s == null) {
        if (direction == 0) return
        val ic = currentInputConnection ?: return
        flushSwipeLearning()
        commitComposing(ic)
        lastSwipe = null
        lastFix = null
        autoSpace = false
        s = captureSelection(ic)
        selecting = s
    }
    s.offsetX = x
    s.offsetY = y
    if (direction == s.direction && vertical == s.vertical) return
    s.direction = direction
    s.vertical = vertical
    handler.removeCallbacks(selectTick)
    if (direction == 0) return
    // Prvni krok hned; druhy az po delsi chvili, aby slo oznacit jen jedno slovo nebo radek.
    stepSpaceSelect(s)
    handler.postDelayed(selectTick, maxOf(stepDelay(s), SELECT_FIRST_MS))
}

private const val SELECT_FIRST_MS = 420L

private fun stepDelay(s: SpaceSelecting): Long = if (s.vertical) lineDelay(s.offsetY) else selectDelay(s.offsetX)

internal fun KeyboardService.tickSpaceSelect() {
    val s = selecting ?: return
    if (s.serial != inputSerial || s.direction == 0) return
    stepSpaceSelect(s)
    handler.postDelayed(selectTick, stepDelay(s))
}

private fun KeyboardService.stepSpaceSelect(s: SpaceSelecting) {
    val ic = currentInputConnection ?: return
    val words = s.words
    val forward = s.direction > 0
    if (words != null && s.lineMoved) {
        ic.getExtractedText(ExtractedTextRequest(), 0)?.let { words.moveTo(it.startOffset + it.selectionEnd - s.base) }
        s.lineMoved = false
    }
    if (s.vertical) {
        // Na kraji textu se sipka neposila: pole by ji nemuselo zpracovat a presunulo by se jinam.
        if (words != null && words.atLimit(forward)) return
        shiftArrow(ic, if (forward) KeyEvent.KEYCODE_DPAD_DOWN else KeyEvent.KEYCODE_DPAD_UP)
        s.lineMoved = true
    } else if (words == null) {
        shiftArrow(ic, if (forward) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT)
    } else if (words.step(forward)) {
        ic.setSelection(s.base + words.anchor, s.base + words.focus)
    }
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
    if (selecting == null) return
    selecting = null
    updateShift()
    scheduleSuggestions()
}
