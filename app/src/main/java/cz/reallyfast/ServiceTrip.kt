package cz.reallyfast

import android.view.inputmethod.InputConnection
import cz.reallyfast.KeyboardService.SwipeCommit

// Tah z mezerniku na cisla a zpatky: uprava slova u kurzoru. Cestou nahoru se kurzor uz posouva po radcich (nebo se
// oznacuje), proto se stav pred tahem uchova a po navratu na mezernik obnovi.

/** Stav pred tahem po mezerniku: kurzor (-1 = nezna se) a slovo z posledniho tahu, ktere se jeste nenaucilo. */
internal class SpaceTripStart(val serial: Int, val swipe: SwipeCommit?, val from: Int, val to: Int, val autoSpace: Boolean)

/** Prvni posun kurzoru pri tahu po mezerniku. Uceni posledniho slova z tahu pocka, az se vi, jestli se nebude opravovat. */
internal fun KeyboardService.beginSpaceTrip(ic: InputConnection) {
    if (spaceTrip == null) {
        val et = if (passwordField || noLearning) null else ic.getExtractedText(reattachRequest, 0)
        spaceTrip = SpaceTripStart(
            inputSerial, lastSwipe,
            if (et == null || et.selectionStart < 0) -1 else et.startOffset + et.selectionStart,
            if (et == null || et.selectionEnd < 0) -1 else et.startOffset + et.selectionEnd,
            autoSpace,
        )
        lastSwipe = null
    }
    commitComposing(ic)
}

/** Konec tahu: `edit` = prst byl na cislech a vratil se na mezernik, jinak zustane, co tah udelal. */
internal fun KeyboardService.endSpaceTrip(edit: Boolean) {
    val t = spaceTrip ?: return
    spaceTrip = null
    if (edit && t.serial == inputSerial && !searchMode && !dictating && !noLearning && openTripEdit(t)) return
    learnTripWord(t)
}

private fun KeyboardService.learnTripWord(t: SpaceTripStart) {
    if (t.swipe != null && !noLearning) RustBridge.learn(t.swipe.word, t.swipe.before, true)
}

/** Vrati kurzor, kde byl, a otevre slovo u nej v liste; bez slova u kurzoru prazdne pole pro nove. */
private fun KeyboardService.openTripEdit(t: SpaceTripStart): Boolean {
    val ic = currentInputConnection ?: return false
    if (t.from < 0 || t.to < 0) return false
    commitComposing(ic)
    ic.setSelection(t.from, t.to)
    // Oznaceny text neni jedno slovo u kurzoru: jen se obnovi.
    if (t.from != t.to) return false
    autoSpace = t.autoSpace
    val swipe = t.swipe
    if (swipe != null && ic.endsWithBefore(swipe.text)) {
        lastSwipe = swipe
        startEditWord(swipe)
        return true
    }
    learnTripWord(t)
    val before = ic.textBefore(64)
    val span = wordAround(before, ic.getTextAfterCursor(64, 0)?.toString() ?: "")
    if (span != null) {
        startEditSpan(span, before.dropLast(span.left))
    } else {
        onPressFeedback(keyboardSpaceKey)
        beginSearch(add = true, edit = false, target = null, initial = "")
    }
    return true
}
