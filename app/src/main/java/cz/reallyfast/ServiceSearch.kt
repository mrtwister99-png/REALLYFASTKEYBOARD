package cz.reallyfast

import cz.reallyfast.KeyboardService.SwipeCommit

// Hledani emoji a uprava slova v liste.

/** Vstup do hledani / pridani / opravy: zrusi cekajici obnovu navrhu a vzdy ukaze pole v liste. */
internal fun KeyboardService.beginSearch(add: Boolean, edit: Boolean, target: SwipeCommit?, initial: String) {
    handler.removeCallbacks(suggestionUpdate)
    if (!dictating) {
        voiceStatus = false
        keyboard?.voiceLabel = ""
    }
    searchMode = true
    addWordMode = add
    editWordMode = edit
    editTarget = target
    lastWordTapAt = 0L
    searchQuery.setLength(0)
    searchQuery.append(initial)
    showKeyboard()
    keyboard?.setMode(KeyboardView.MODE_LETTERS)
    syncBarToMode()
}

/**
 * Invariant: searchMode == v liste je videt pole (s krizkem). Vola se po zmene rezimu, z obnovy navrhu
 * a po vytvoreni noveho pohledu; kdyz se rozejdou, pole se ukaze (rezim trva) nebo schova (rezim skoncil).
 */
internal fun KeyboardService.syncBarToMode() {
    val b = bar ?: return
    updateBarVisibility()
    if (searchMode) {
        updateSearch()
    } else if (b.searchShown) {
        b.hideSearch()
    }
}

internal fun KeyboardService.updateSearch() {
    val q = searchQuery.toString()
    if (editWordMode) bar?.showSearch(q, emptyList(), getString(R.string.fix_word_hint))
    else if (addWordMode) bar?.showSearch(q, emptyList(), getString(R.string.add_word_hint))
    else bar?.showSearch(q, RustBridge.emojiSearch(q))
}

internal fun KeyboardService.showAddWordResult(ok: Boolean, word: String) {
    bar?.spinPlus()
    if (ok) { vibrateSaved(); keyboard?.showSavedWord(word); keyboard?.glowWord(word) }
    showVoiceStatus(if (ok) getString(R.string.word_added, word) else getString(R.string.dictionary_add_failed), 1800)
}

/** Otevre v liste pole pro opravu slova vlozeneho swipem (predvyplnene tim slovem). */
internal fun KeyboardService.startEditWord(ls: SwipeCommit) {
    onPressFeedback(keyboardSpaceKey)
    beginSearch(add = true, edit = true, target = ls, initial = ls.word)
}

/** Enter v rezimu opravy: zmenene slovo prepise to ze swipe, nezmenene se jen prida do slovniku, prazdne nic nedela. */
internal fun KeyboardService.finishEditWord(target: SwipeCommit, query: String) {
    if (query.isEmpty()) {
        closeSearch(true)
        return
    }
    if (query == target.word) {
        // Nezmenene slovo: dvojklep + ulozit ho prida do osobniho slovniku (neopravuje se) a zavibruje.
        bar?.markConfirmed()
        closeSearch(true)
        if (!Ghost.active) showAddWordResult(RustBridge.addUserWord(query), query)
        return
    }
    val ic = currentInputConnection ?: return closeSearch(true)
    val replace = ic.endsWithBefore(target.text)
    bar?.markConfirmed()
    closeSearch(false)
    if (replace) {
        val newText = (if (target.text.startsWith(" ")) " " else "") + query + " "
        ic.beginBatchEdit()
        ic.deleteSurroundingText(target.text.length, 0)
        ic.commitText(newText, 1)
        ic.endBatchEdit()
        if (!noLearning) RustBridge.correction(target.word, query)
        val ok = !Ghost.active && RustBridge.addUserWord(query)
        lastSwipe = null
        autoSpace = true
        updateShift()
        scheduleSuggestions()
        if (ok) {
            vibrateSaved()
            keyboard?.showSavedWord(query)
            showVoiceStatus(getString(R.string.word_corrected, query), 1800)
        } else if (!Ghost.active) {
            showVoiceStatus(getString(R.string.dictionary_add_failed), 1800)
        }
    } else {
        updateShift()
        scheduleSuggestions()
        if (!Ghost.active) showAddWordResult(RustBridge.addUserWord(query), query)
    }
}

internal fun KeyboardService.closeSearch(refresh: Boolean) {
    if (!searchMode) {
        syncBarToMode() // pojistka: pole nesmi zustat videt bez rezimu
        return
    }
    searchMode = false
    addWordMode = false
    editWordMode = false
    editTarget = null
    lastWordTapAt = 0L
    searchQuery.setLength(0)
    syncBarToMode()
    // Alternativy posledniho swipe se vraci hned (zvyrazni se vlozene slovo), ostatni dopocita obnova navrhu.
    val ls = lastSwipe
    if (ls != null && swipeWords.isNotEmpty()) bar?.setSuggestions(swipeWords, swipeWords.indexOf(ls.word))
    if (refresh) {
        updateShift()
        scheduleSuggestions()
    }
}

// ------------------------------------------------------------------ schranka
