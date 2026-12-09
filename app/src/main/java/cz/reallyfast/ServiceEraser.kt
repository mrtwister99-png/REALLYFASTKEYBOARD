package cz.reallyfast

import android.os.SystemClock
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection

// Napojeni natahovaciho mazani (Eraser.kt) na editor. Obsah pole se drzi jen v pameti po dobu gesta:
// nikam se neuklada, neuci se z nej a nejde do schranky ani do zaznamu.

/** Kolik znaku pred a za kurzorem se nejvys bere (dal guma nedosahne). */
private const val ERASE_LIMIT = 20_000

/** Stav pole zachyceny na zacatku gesta (nebo tesne pred opakovanym mazanim pri drzeni). */
internal class EraseSnapshot(
    val serial: Int,
    val before: String,
    val selected: String,
    val after: String,
    val selStart: Int,
)

private class ConnectionEditor(private val ic: InputConnection, private val selStart: Int) : EraserEditor {
    override fun begin() {
        ic.beginBatchEdit()
    }

    override fun end() {
        ic.endBatchEdit()
    }

    override fun deleteBefore(units: Int) {
        ic.deleteSurroundingText(units, 0)
    }

    override fun deleteAfter(units: Int) {
        ic.deleteSurroundingText(0, units)
    }

    override fun insert(text: String, cursorBefore: Boolean) {
        ic.commitText(text, if (cursorBefore) 0 else 1)
    }

    override fun deleteSelection() {
        ic.commitText("", 1)
    }

    override fun restoreSelection(text: String) {
        ic.commitText(text, 1)
        ic.setSelection(selStart, selStart + text.length)
    }
}

/** Smi bezet natahovaci mazani? V heslech a citlivych polich zustava obycejne mazani bez cteni obsahu. */
internal fun KeyboardService.eraserAllowed(): Boolean =
    settings.gestureDeleteWord && !passwordField && !noLearning && !searchMode && !dictating && currentInputConnection != null

private fun KeyboardService.captureEraseSnapshot(ic: InputConnection): EraseSnapshot? {
    val before = ic.getTextBeforeCursor(ERASE_LIMIT, 0)?.toString() ?: return null
    val after = ic.getTextAfterCursor(ERASE_LIMIT, 0)?.toString() ?: return null
    val selected = ic.getSelectedText(0)?.toString() ?: ""
    var selStart = 0
    if (selected.isNotEmpty()) {
        // Bez polohy vyberu by nesel po navratu znovu oznacit.
        val extracted = ic.getExtractedText(ExtractedTextRequest(), 0) ?: return null
        selStart = extracted.startOffset + minOf(extracted.selectionStart, extracted.selectionEnd)
    }
    return EraseSnapshot(inputSerial, before, selected, after, selStart)
}

/** Drzeni smazani zacina opakovane mazat: zapamatovat si stav, aby ho pripadny tah umel cely vratit. */
internal fun KeyboardService.armEraser() {
    eraseSnapshot = null
    if (!eraserAllowed()) return
    val ic = currentInputConnection ?: return
    commitComposing(ic)
    eraseSnapshot = captureEraseSnapshot(ic)
}

internal fun KeyboardService.startEraser(geo: FloatArray): Boolean {
    if (!eraserAllowed()) return false
    val ic = currentInputConnection ?: return false
    flushSwipeLearning()
    commitComposing(ic)
    lastFix = null
    var snapshot = eraseSnapshot?.takeIf { it.serial == inputSerial }
    var startCut = 0
    if (snapshot != null) {
        // Drzeni uz neco smazalo: v editoru musi byt zacatek zachyceneho textu a stejny text za kurzorem.
        val now = ic.getTextBeforeCursor(ERASE_LIMIT, 0)?.toString()
        val rest = ic.getTextAfterCursor(ERASE_LIMIT, 0)?.toString()
        if (now != null && snapshot.before.startsWith(now) && rest == snapshot.after && snapshot.selected.isEmpty()) startCut = now.length
        else snapshot = null
    }
    if (snapshot == null) {
        snapshot = captureEraseSnapshot(ic) ?: return false
        startCut = snapshot.before.length
    }
    if (snapshot.before.isEmpty() && snapshot.selected.isEmpty() && snapshot.after.isEmpty()) return false
    val editor = ConnectionEditor(ic, snapshot.selStart)
    eraseSnapshot = snapshot
    eraser = if (snapshot.selected.isNotEmpty()) {
        EraserSelectionSession(editor, snapshot.before, snapshot.selected, snapshot.after)
    } else {
        EraserSession(editor, snapshot.before, snapshot.after, startCut, geo, 3f * resources.displayMetrics.density)
    }
    lastSwipe = null
    autoSpace = false
    return true
}

private fun KeyboardService.scheduleEraserTick(delay: Long) {
    handler.removeCallbacks(eraserTick)
    if (delay >= 0) handler.postDelayed(eraserTick, delay)
}

internal fun KeyboardService.moveEraser(u: Float) {
    val gesture = eraser ?: return
    if (eraseSnapshot?.serial != inputSerial) return
    val now = SystemClock.uptimeMillis()
    scheduleEraserTick(gesture.move(u, now))
    keyboard?.showEraseState(gesture.look, gesture.strength(now))
}

internal fun KeyboardService.tickEraser() {
    val gesture = eraser ?: return
    if (eraseSnapshot?.serial != inputSerial) return
    val now = SystemClock.uptimeMillis()
    scheduleEraserTick(gesture.tick(now))
    keyboard?.showEraseState(gesture.look, gesture.strength(now))
}

/** Uklid po gestu (pusteni i preruseni): casovac stoji, zachyceny text se zahodi. */
private fun KeyboardService.closeEraser() {
    handler.removeCallbacks(eraserTick)
    eraser = null
    eraseSnapshot = null
    updateShift()
    scheduleSuggestions()
}

internal fun KeyboardService.endEraser() {
    val gesture = eraser ?: return
    val snap = eraseSnapshot
    if (snap != null && snap.selected.isEmpty()) {
        // Co guma smazala (pred a za kurzorem), si klavesnice pamatuje pro Zpet.
        val delBefore = if (snap.before.startsWith(gesture.expectedBefore)) snap.before.substring(gesture.expectedBefore.length) else ""
        val delAfter = if (snap.after.endsWith(gesture.expectedAfter)) snap.after.substring(0, snap.after.length - gesture.expectedAfter.length) else ""
        currentInputConnection?.let { noteErased(delBefore, delAfter) }
    }
    gesture.release()
    closeEraser()
}

/** Preruseni gesta: vychozi stav se vrati jen do stejneho pole, jehoz obsah odpovida nasim zmenam. */
internal fun KeyboardService.cancelEraser() {
    val gesture = eraser ?: return
    gesture.release()
    val ic = currentInputConnection
    if (ic != null && eraseSnapshot?.serial == inputSerial && matches(ic, gesture)) gesture.restoreAll()
    closeEraser()
}

private fun matches(ic: InputConnection, gesture: EraserGesture): Boolean {
    val before = ic.getTextBeforeCursor(ERASE_LIMIT, 0)?.toString() ?: return false
    val after = ic.getTextAfterCursor(ERASE_LIMIT, 0)?.toString() ?: return false
    return before == gesture.expectedBefore && after == gesture.expectedAfter
}
