package cz.reallyfast

import android.os.SystemClock
import android.text.InputType
import android.util.Log
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import cz.reallyfast.KeyboardService.AutoFix
import cz.reallyfast.KeyboardService.Companion.AUTOFIX_REVERT_MS
import cz.reallyfast.KeyboardService.Companion.AUTOFIX_STOP
import cz.reallyfast.KeyboardService.Companion.FIX_DOUBLE_MS
import cz.reallyfast.KeyboardService.Companion.REATTACH_MAX
import cz.reallyfast.KeyboardService.Companion.SUGGEST_DELAY_MS

// Psani: rozepsane slovo, opravy, mezera, mazani, Enter a zkratky maker.

internal fun KeyboardService.typeText(text: String, alreadyCased: Boolean = false) {
    if (searchMode) {
        searchQuery.append(if (!alreadyCased && shift != SHIFT_OFF) text.uppercase() else text)
        if (shift == SHIFT_ONCE) setShift(SHIFT_OFF)
        updateSearch()
        return
    }
    val ic = currentInputConnection ?: return
    flushSwipeLearning()
    lastFix = null
    dropStaleComposing(ic)
    val out = if (!alreadyCased && shift != SHIFT_OFF) text.uppercase() else text
    if (useComposing && isWordChar(out)) {
        if (composing.isEmpty()) reattached = null
        composing.append(out)
        ic.setComposingText(composing, 1)
        autoSpace = false
        if (shift == SHIFT_ONCE) setShift(SHIFT_OFF)
    } else {
        val punctuation = out.length == 1 && out[0] in ".,!?:;"
        ic.beginBatchEdit()
        fixAccents(ic)
        if (punctuation) autoReplace(ic)
        commitComposing(ic)
        // Po automaticke mezere (swipe / navrh) patri interpunkce tesne za slovo.
        if (punctuation && autoSpace && ic.endsWithBefore(" ")) {
            ic.deleteSurroundingText(1, 0)
        }
        ic.commitText(out, 1)
        finishFix(out)
        ic.endBatchEdit()
        autoSpace = false
        if (shift == SHIFT_ONCE) setShift(SHIFT_OFF)
        updateShift()
    }
    scheduleSuggestions(if (composing.isNotEmpty()) SUGGEST_DELAY_MS else 0L)
}

/** Jedno klepnuti na pismeno: misto dotyku a klavesy, ktere tehdy byly na obrazovce. */
internal class Tap(val code: Int, val x: Float, val y: Float, val keys: List<KeyboardView.Key>)

/** Zapamatuje klepnuti, kdyz pismeno prave pribylo do rozepsaneho slova. */
internal fun KeyboardService.noteTap(key: KeyboardView.Key) {
    val view = keyboard ?: return
    if (composing.length <= 1) taps.clear()
    if (noLearning || searchMode || !key.isLetter || view.mode != MODE_LETTERS) return
    if (composing.length == taps.size + 1) taps.add(Tap(key.code, key.hitX, key.hitY, view.keys))
}

/** Pismeno bez diakritiky a malym. */
private fun plainLetter(c: Char): Char = java.text.Normalizer.normalize(c.lowercase(), java.text.Normalizer.Form.NFD)[0]

/**
 * Potvrzene slovo: u kazdeho klepnuti se zmeri, jak daleko bylo od stredu pismene, ktere ve slove nakonec je.
 * Zmenene pismeno (oprava) se pocita jen kdyz je jedine.
 */
internal fun KeyboardService.learnTaps(word: String) {
    if (noLearning || taps.size != word.length || !settings.tapAdapt) return
    val changed = taps.indices.count { plainLetter(word[it]) != taps[it].code.toChar() }
    val samples = StringBuilder()
    for (i in taps.indices) {
        val t = taps[i]
        val letter = plainLetter(word[i])
        if (letter.code != t.code && changed > 1) continue
        val k = t.keys.firstOrNull { it.isLetter && it.code == letter.code } ?: continue
        samples.append(letter).append(',')
            .append((t.x - (k.x + k.w / 2f)) / k.w).append(',')
            .append((t.y - (k.y + k.h / 2f)) / k.h).append(';')
    }
    if (samples.isEmpty()) return
    val offsets = RustBridge.tapLearn(word, samples.toString())
    if (offsets.isNotEmpty()) keyboard?.setTapOffsets(offsets)
}

/**
 * Aplikace (napr. po odeslani zpravy) mohla pole vyprazdnit bez hlaseni zmeny vyberu.
 * Kdyz rozepsane slovo neni pred kurzorem, zahodime ho, aby se nevratilo zpet do pole.
 */
internal fun KeyboardService.dropStaleComposing(ic: InputConnection) {
    if (composing.isEmpty()) return
    // Kdyz editor text neprecte (null), nic se nezahazuje.
    val before = ic.getTextBeforeCursor(composing.length, 0)?.toString() ?: return
    if (before == composing.toString()) return
    Log.w("tomovnice", "rozepsane slovo v poli chybi, zahazuji: ${composing.length} znaku")
    composing.setLength(0)
    reattached = null
    retypedFrom = null
    ic.finishComposingText()
}

/**
 * Mezernik / interpunkce: neznamemu rozepsanemu slovu bez diakritiky se diakritika doplni
 * (kdyz -> když), je-li to zapnute. Znama slova a osobni slova se nemeni.
 */
internal fun KeyboardService.fixAccents(ic: InputConnection) {
    accentFix = null
    if (composing.isEmpty() || !settings.autoDiacritics) return
    val typed = composing.toString()
    if (typed == rejectedFix) return
    val fixed = RustBridge.autoAccent(typed)
    if (fixed.isEmpty() || fixed == typed) return
    composing.setLength(0)
    composing.append(fixed)
    ic.setComposingText(composing, 1)
    accentFix = typed to fixed
}

/**
 * Mezernik / interpunkce: neznamemu slovu s jednoznacnou opravou (preklep) se oprava provede sama (Rust rozhoduje).
 * Ne v polich bez oprav, ne uprostred adresy (@ # / . _ - :), ne u slova, jehoz opravu uzivatel prave vratil.
 * Backspace hned po oprave vrati puvodni slovo.
 */
internal fun KeyboardService.autoReplace(ic: InputConnection) {
    pendingFix = null
    if (composing.isEmpty() || noAutoFix || editWordMode || !settings.autoReplace) return
    val typed = composing.toString()
    if (typed == rejectedFix) return
    val before = ic.getTextBeforeCursor(typed.length + 1, 0)?.toString() ?: ""
    if (before.length > typed.length && AUTOFIX_STOP.indexOf(before[before.length - typed.length - 1]) >= 0) return
    val fixed = RustBridge.autoReplace(typed)
    if (fixed.isEmpty() || fixed == typed) return
    composing.setLength(0)
    composing.append(fixed)
    ic.setComposingText(composing, 1)
    pendingFix = typed to fixed
}

/** Za opravenym slovem se vlozil `tail`: zapamatuje si opravu pro vraceni a ukaze ji v mezerniku. */
internal fun KeyboardService.finishFix(tail: String) {
    val p = pendingFix
    val a = accentFix
    pendingFix = null
    accentFix = null
    fixTapAt = 0L
    lastFix = null
    val original = a?.first ?: p?.first ?: return
    val fixed = p?.second ?: a?.second ?: return
    if (original == fixed) return
    lastFix = AutoFix(original, fixed, tail, SystemClock.uptimeMillis(), p != null)
    keyboard?.showFix(original, fixed)
}

/** Kolik znaku je za slovem `fixed` na konci textu: jen mezery a interpunkce po oprave, jinak -1. */
internal fun fixRest(before: String, fixed: String): Int {
    val at = before.lastIndexOf(fixed)
    if (at < 0) return -1
    val rest = before.length - at - fixed.length
    if (rest !in 1..FIX_REST_MAX) return -1
    for (i in before.length - rest until before.length) if (" .,!?:;".indexOf(before[i]) < 0) return -1
    return rest
}

private const val FIX_REST_MAX = 6

/**
 * Mezernik po samocinne oprave: prvni klepnuti (dokud je oprava videt) pise jako vzdy, druhe hned po nem vrati puvodni slovo
 * i se znakem, ktery za nim byl; mezery nebo tecka z dvojiteho klepnuti zmizi. Vraci true, kdyz se slovo vratilo.
 */
private fun KeyboardService.undoFixBySpace(ic: InputConnection): Boolean {
    val fx = lastFix ?: return false
    val now = SystemClock.uptimeMillis()
    val second = fixTapAt != 0L && now - fixTapAt <= FIX_DOUBLE_MS
    fixTapAt = if (composing.isEmpty() && now - fx.at <= FIX_SHOW_MS) now else 0L
    if (!second || composing.isNotEmpty()) {
        if (fixTapAt == 0L) lastFix = null
        return false
    }
    lastFix = null
    fixTapAt = 0L
    val before = ic.getTextBeforeCursor(fx.fixed.length + FIX_REST_MAX, 0)?.toString() ?: return false
    val rest = fixRest(before, fx.fixed)
    if (rest < 0) return false
    ic.beginBatchEdit()
    ic.deleteSurroundingText(fx.fixed.length + rest, 0)
    composing.setLength(0)
    composing.append(fx.original)
    ic.setComposingText(composing, 1)
    rejectedFix = fx.original
    if (!noLearning) RustBridge.correction(fx.original, "")
    commitComposing(ic)
    ic.commitText(fx.tail, 1)
    ic.endBatchEdit()
    keyboard?.hideFix()
    return true
}

/** Backspace hned po samocinne oprave: vrati puvodni slovo (jako rozepsane) a zapamatuje si, ze oprava nepatri. */
internal fun KeyboardService.revertFix(ic: InputConnection): Boolean {
    val fx = lastFix
    lastFix = null
    if (fx == null || !fx.byBackspace || composing.isNotEmpty() || SystemClock.uptimeMillis() - fx.at > AUTOFIX_REVERT_MS) return false
    val done = fx.fixed + fx.tail
    if (!ic.endsWithBefore(done)) return false
    ic.beginBatchEdit()
    ic.deleteSurroundingText(done.length, 0)
    composing.setLength(0)
    composing.append(fx.original)
    ic.setComposingText(composing, 1)
    ic.endBatchEdit()
    rejectedFix = fx.original
    if (!noLearning) RustBridge.correction(fx.original, "")
    keyboard?.hideFix()
    return true
}

/** Potvrdi rozepsane slovo (a nauci se ho). */
internal fun KeyboardService.commitComposing(ic: InputConnection) {
    if (composing.isEmpty()) return
    val word = composing.toString()
    composing.setLength(0)
    val unchanged = word == reattached
    reattached = null
    val from = retypedFrom
    retypedFrom = null
    val before = ic.getTextBeforeCursor(64, 0)?.toString()?.removeSuffix(word) ?: ""
    ic.finishComposingText()
    // Po vraceni samocinne opravy uzivatel slovo potvrzuje tak, jak je.
    if (!unchanged) learn(word, before, word == rejectedFix)
    if (from != null && from != word && !noLearning) RustBridge.retyped(from, word)
    learnTaps(word)
    taps.clear()
}

internal fun KeyboardService.learn(word: String, textBefore: String, confirmed: Boolean = false) {
    if (noLearning) return
    RustBridge.learn(word, textBefore, false, confirmed)
}

internal fun KeyboardService.flushSwipeLearning() {
    if (editWordMode) return // slovo se prave opravuje, nebylo to potvrzene
    val ls = lastSwipe ?: return
    lastSwipe = null
    if (!noLearning) RustBridge.learn(ls.word, ls.before, true)
}

internal fun KeyboardService.space() {
    if (searchMode) {
        searchQuery.append(' ')
        updateSearch()
        return
    }
    val ic = currentInputConnection ?: return
    flushSwipeLearning()
    dropStaleComposing(ic)
    if (undoFixBySpace(ic)) {
        autoSpace = false
        updateShift()
        scheduleSuggestions()
        return
    }
    if (expandShortcut(ic)) {
        lastFix = null
        autoSpace = true
        updateShift()
        scheduleSuggestions()
        return
    }
    ic.beginBatchEdit()
    if (composing.isNotEmpty()) {
        fixAccents(ic)
        autoReplace(ic)
        commitComposing(ic)
        ic.commitText(" ", 1)
        finishFix(" ")
    } else if (autoSpace) {
        // Mezera uz byla vlozena automaticky za slovem ze swipe / navrhu.
    } else {
        val before = ic.textBefore(2)
        if (settings.doubleSpaceToPeriod && useComposing && ic.getSelectedText(0).isNullOrEmpty() && RustBridge.doubleSpacePeriod(before)) {
            ic.deleteSurroundingText(1, 0)
            ic.commitText(". ", 1)
        } else {
            ic.commitText(" ", 1)
        }
    }
    ic.endBatchEdit()
    autoSpace = false
    if (keyboard?.mode != MODE_LETTERS && useComposing) keyboard?.setMode(MODE_LETTERS)
    updateShift()
    scheduleSuggestions()
}

/**
 * Zkratka makra: kdyz posledni "slovo" pred kurzorem (i rozepsane) odpovida zkratce,
 * nahradi se textem makra. Vraci true, kdyz doslo k nahrade.
 */
internal fun KeyboardService.expandShortcut(ic: InputConnection): Boolean {
    if (passwordField || autoSpace) return false
    val before = ic.getTextBeforeCursor(24, 0)?.toString() ?: return false
    val token = before.takeLastWhile { !it.isWhitespace() }
    if (token.isEmpty() || token.length == before.length && before.length == 24) return false
    val text = RustBridge.expandShortcut(token)
    if (text.isEmpty()) return false
    ic.beginBatchEdit()
    composing.setLength(0)
    ic.finishComposingText()
    ic.deleteSurroundingText(token.length, 0)
    ic.commitText(fillPlaceholders(text) + " ", 1)
    ic.endBatchEdit()
    return true
}

/** {datum} / {date} a {cas} / {time} v textu makra se nahradi aktualnim datem a casem. */
internal fun fillPlaceholders(text: String): String {
    if (text.indexOf('{') < 0) return text
    val now = java.util.Date()
    val date = java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(now)
    val time = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(now)
    return text.replace("{datum}", date).replace("{date}", date).replace("{cas}", time).replace("{time}", time)
}

// ------------------------------------------------------------------ makra

internal fun KeyboardService.backspace() {
    if (searchMode) {
        if (searchQuery.isNotEmpty()) searchQuery.setLength(searchQuery.offsetByCodePoints(searchQuery.length, -1))
        updateSearch()
        return
    }
    val ic = currentInputConnection ?: return
    var wholeWord = false
    dropStaleComposing(ic)
    if (revertFix(ic)) {
        autoSpace = false
        updateShift()
        scheduleSuggestions(SUGGEST_DELAY_MS)
        return
    }
    if (composing.isNotEmpty()) {
        if (retypedFrom == null) retypedFrom = composing.toString()
        val cut = composing.offsetByCodePoints(composing.length, -1)
        noteDeletedBefore(ic, composing.substring(cut))
        composing.setLength(cut)
        while (taps.size > cut) taps.removeAt(taps.size - 1)
        ic.setComposingText(composing, 1)
    } else {
        retypedFrom = null
        val ls = lastSwipe
        lastSwipe = null
        if (ls != null && ic.endsWithBefore(ls.text)) {
            wholeWord = true
            noteDeletedBefore(ic, ls.text)
            // Backspace hned po swipe smaze cele vlozene slovo; klavesnice si zapamatuje,
            // ze tohle slovo nebylo to prave, a priste ho nabidne niz.
            ic.deleteSurroundingText(ls.text.length, 0)
            if (!noLearning) RustBridge.correction(ls.word, "")
        } else {
            if (ls != null && !noLearning) RustBridge.learn(ls.word, ls.before, true)
            noteSingleDeleted(ic)
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
        }
    }
    autoSpace = false
    if (!wholeWord) reattachWord(ic)
    updateShift()
    scheduleSuggestions(if (composing.isNotEmpty()) SUGGEST_DELAY_MS else 0L)
}

/**
 * Po smazani zpet do slova (kurzor tesne za slovem, za kurzorem uz neni pismeno) se slovo znovu stane
 * rozepsanym: ukazou se k nemu navrhy a psani / mazani v nem pokracuje. Slova jsou posloupnosti pismen
 * s apostrofem uvnitr, nejvyse REATTACH_MAX znaku (delsi se nepripojuji, aby se nerezala v pulce).
 */
internal fun KeyboardService.reattachWord(ic: InputConnection) {
    if (!useComposing || passwordField || composing.isNotEmpty()) return
    val before = ic.getTextBeforeCursor(REATTACH_MAX + 1, 0)?.toString() ?: return
    val after = ic.getTextAfterCursor(1, 0)?.toString() ?: return
    if (before.isEmpty() || !Character.isLetter(before.codePointBefore(before.length))) return
    if (after.isNotEmpty() && isWordCodePoint(after.codePointAt(0))) return
    var i = before.length
    while (i > 0) {
        val cp = before.codePointBefore(i)
        if (!isWordCodePoint(cp)) break
        i -= Character.charCount(cp)
    }
    while (i < before.length && before[i] == '\'') i++ // apostrof na zacatku slova k nemu nepatri
    val word = before.substring(i)
    if (word.isEmpty() || word.length > REATTACH_MAX) return
    val et = ic.getExtractedText(reattachRequest, 0) ?: return
    if (et.selectionStart != et.selectionEnd) return // vyber textu
    val end = et.startOffset + et.selectionEnd
    val start = end - word.length
    if (start < 0) return
    ic.beginBatchEdit()
    ic.setComposingRegion(start, end)
    ic.endBatchEdit()
    composing.append(word)
    reattached = word
    reattachAt = SystemClock.uptimeMillis()
    reattachEnd = end
}

internal fun isWordCodePoint(cp: Int) = Character.isLetter(cp) || cp == '\''.code

internal fun KeyboardService.enter() {
    if (searchMode) {
        val query = searchQuery.toString().trim()
        val target = editTarget
        if (editWordMode && target != null) {
            finishEditWord(target, query)
        } else if (addWordMode && query.isNotEmpty() && !Ghost.active) {
            val ok = RustBridge.addUserWord(query)
            if (ok) bar?.markConfirmed()
            closeSearch(true)
            showAddWordResult(ok, query)
        } else {
            closeSearch(true)
        }
        return
    }
    val ic = currentInputConnection ?: return
    flushSwipeLearning()
    dropStaleComposing(ic)
    commitComposing(ic)
    val info = currentInputEditorInfo
    val options = info?.imeOptions ?: 0
    val action = options and EditorInfo.IME_MASK_ACTION
    val multiLine = ((info?.inputType ?: 0) and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0
    val hasAction = (options and EditorInfo.IME_FLAG_NO_ENTER_ACTION) == 0 &&
        action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED
    when {
        hasAction -> ic.performEditorAction(action)
        multiLine -> ic.commitText("\n", 1)
        else -> sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
    }
    autoSpace = false
    updateShift()
    scheduleSuggestions()
}

internal fun KeyboardService.needsSpaceBefore(ic: InputConnection): Boolean {
    val before = ic.textBefore(1)
    if (before.isEmpty()) return false
    val c = before[0]
    return !c.isWhitespace() && c !in "([{\"'/-@#_"
}

// ------------------------------------------------------------------ swipe
