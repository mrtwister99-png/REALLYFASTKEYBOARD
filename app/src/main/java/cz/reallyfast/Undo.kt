package cz.reallyfast

import android.view.inputmethod.InputConnection

// Zpet po smazani: klavesnice si v pameti drzi naposledy smazany text (jen tento jeden usek, nikam se neuklada a v heslech
// se nezaznamenava). Tah z klavesy smazani nahoru nabidne "Zpet", ktere ho vrati na misto.

/** Zapamatuje smazany text pred kurzorem; navazujici mazani doleva se pripoji pred drive smazane. */
internal fun KeyboardService.noteDeletedBefore(ic: InputConnection, deleted: String) {
    if (deleted.isEmpty() || passwordField || noLearning) return
    val pre = ic.textBefore(64)
    val chained = undoPre.isNotEmpty() && undoAfter.isEmpty() && pre == undoPre.dropLast(undoLast.length)
    undoBefore = if (chained) deleted + undoBefore else deleted
    if (!chained) undoAfter = ""
    undoPre = pre
    undoLast = deleted
}

/** Zapamatuje, co smazalo natahovaci mazani (text pred a za kurzorem); nahrazuje drive zapamatovane. */
internal fun KeyboardService.noteErased(before: String, after: String) {
    if ((before.isEmpty() && after.isEmpty()) || passwordField || noLearning) return
    undoBefore = before
    undoAfter = after
    undoPre = ""
    undoLast = ""
}

internal fun KeyboardService.clearUndo() {
    undoBefore = ""
    undoAfter = ""
    undoPre = ""
    undoLast = ""
}

internal fun KeyboardService.undoAvailable(): Boolean =
    (undoBefore.isNotEmpty() || undoAfter.isNotEmpty()) && !searchMode && !dictating && !passwordField && currentInputConnection != null

/** Vrati naposledy smazany text na misto (kurzor zustane tam, kde byl pri mazani). */
internal fun KeyboardService.performUndo() {
    if (!undoAvailable()) return
    val ic = currentInputConnection ?: return
    flushSwipeLearning()
    commitComposing(ic)
    val before = undoBefore
    val after = undoAfter
    clearUndo()
    ic.beginBatchEdit()
    if (after.isNotEmpty()) ic.commitText(after, 0)
    if (before.isNotEmpty()) ic.commitText(before, 1)
    ic.endBatchEdit()
    lastSwipe = null
    autoSpace = false
    updateShift()
    scheduleSuggestions()
}

/** Pred stiskem DEL: vybrany text, nebo posledni znak pred kurzorem (cely kod, i s povrchem). */
internal fun KeyboardService.noteSingleDeleted(ic: InputConnection) {
    if (passwordField || noLearning) return
    val sel = ic.getSelectedText(0)?.toString()
    if (!sel.isNullOrEmpty()) {
        noteErased(sel, "")
        return
    }
    val t = ic.textBefore(2)
    if (t.isEmpty()) return
    val cut = t.offsetByCodePoints(t.length, -1)
    noteDeletedBefore(ic, t.substring(cut))
}
