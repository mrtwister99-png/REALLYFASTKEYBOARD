package cz.reallyfast

import android.view.inputmethod.InputConnection

// Zpet po smazani: klavesnice si v pameti drzi kroky smazaneho textu (nikam se neukladaji a v heslech se nezaznamenavaji).
// Drzeny Shift + klepnuti na smazani vrati posledni krok, dalsi klepnuti ten pred nim.

private const val MAX_UNDO_STEPS = 50

/** Jeden krok mazani; `pre` a `last` slouzi k navazani dalsiho mazani po znacich do stejneho kroku. */
internal class UndoStep(var before: String, val after: String, var pre: String, var last: String)

/**
 * Zapamatuje smazany text pred kurzorem (vola se pred smazanim). Mazani po znacich se sklada do jednoho kroku po slovech;
 * smazani celeho useku najednou je vlastni krok.
 */
internal fun KeyboardService.noteDeletedBefore(ic: InputConnection, deleted: String) {
    if (deleted.isEmpty() || passwordField || noLearning) return
    val pre = ic.textBefore(64)
    val single = deleted.codePointCount(0, deleted.length) == 1
    val top = undoSteps.lastOrNull()
    val chained = single && top != null && top.last.isNotEmpty() && pre.endsWith(top.pre.dropLast(top.last.length)) &&
        // Po smazane mezere zacina dalsim znakem novy krok (predchozi slovo).
        !(top.before.first().isWhitespace() && !deleted.last().isWhitespace())
    if (chained && top != null) {
        top.before = deleted + top.before
        top.pre = pre
        top.last = deleted
    } else {
        pushUndo(UndoStep(deleted, "", pre, if (single) deleted else ""))
    }
}

/** Zapamatuje, co smazalo natahovaci mazani nebo smazani vyberu (text pred a za kurzorem) jako samostatny krok. */
internal fun KeyboardService.noteErased(before: String, after: String) {
    if ((before.isEmpty() && after.isEmpty()) || passwordField || noLearning) return
    pushUndo(UndoStep(before, after, "", ""))
}

private fun KeyboardService.pushUndo(step: UndoStep) {
    if (undoSteps.size >= MAX_UNDO_STEPS) undoSteps.removeAt(0)
    undoSteps.add(step)
}

internal fun KeyboardService.clearUndo() {
    undoSteps.clear()
}

internal fun KeyboardService.undoAvailable(): Boolean =
    undoSteps.isNotEmpty() && !searchMode && !dictating && !passwordField && currentInputConnection != null

/** Vrati posledni krok mazani na misto (kurzor zustane tam, kde byl pri mazani). */
internal fun KeyboardService.performUndo() {
    if (!undoAvailable()) return
    val ic = currentInputConnection ?: return
    flushSwipeLearning()
    commitComposing(ic)
    val step = undoSteps.removeAt(undoSteps.lastIndex)
    // Na vraceny text se uz dalsi mazani nenavazuje do starsiho kroku.
    undoSteps.lastOrNull()?.last = ""
    ic.beginBatchEdit()
    if (step.after.isNotEmpty()) ic.commitText(step.after, 0)
    if (step.before.isNotEmpty()) ic.commitText(step.before, 1)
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
