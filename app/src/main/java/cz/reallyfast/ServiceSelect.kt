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
    var offset = 0f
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

/** Prst se po podrzeni mezerniku posunul: `offset` = vychyleni od mista drzeni v sirkach klavesy. */
internal fun KeyboardService.moveSpaceSelect(offset: Float) {
    if (searchMode || dictating) return
    var s = selecting?.takeIf { it.serial == inputSerial }
    val direction = selectDirection(offset, s?.direction ?: 0)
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
    s.offset = offset
    if (direction == s.direction) return
    s.direction = direction
    handler.removeCallbacks(selectTick)
    if (direction == 0) return
    // Prvni slovo hned; druhe az po delsi chvili, aby slo oznacit jen jedno.
    stepSpaceSelect(s)
    handler.postDelayed(selectTick, maxOf(selectDelay(offset), SELECT_FIRST_MS))
}

private const val SELECT_FIRST_MS = 380L

internal fun KeyboardService.tickSpaceSelect() {
    val s = selecting ?: return
    if (s.serial != inputSerial || s.direction == 0) return
    stepSpaceSelect(s)
    handler.postDelayed(selectTick, selectDelay(s.offset))
}

private fun KeyboardService.stepSpaceSelect(s: SpaceSelecting) {
    val ic = currentInputConnection ?: return
    val words = s.words
    if (words == null) {
        val code = if (s.direction < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
        shiftArrow(ic, code)
    } else if (words.step(s.direction > 0)) {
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
