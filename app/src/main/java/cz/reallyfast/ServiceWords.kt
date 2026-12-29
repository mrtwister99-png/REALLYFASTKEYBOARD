package cz.reallyfast

import android.os.SystemClock
import android.util.Log
import cz.reallyfast.KeyboardService.Companion.REATTACH_MAX
import cz.reallyfast.KeyboardService.SwipeCommit

// Slova z tahu a z listy navrhu.
// Presunuto z KeyboardService.kt (rozsireni tridy).

internal fun KeyboardService.handleSwipeWords(words: List<String>) {
    if (words.isEmpty()) return
    if (searchMode) {
        // Pri oprave / pridani slova swipe nahradi napsane slovo (do vyhledavani emoji se nic nevklada).
        if (addWordMode) {
            searchQuery.setLength(0)
            searchQuery.append(words[0])
            if (shift == SHIFT_ONCE) setShift(SHIFT_OFF)
            updateSearch()
        }
        return
    }
    val ic = currentInputConnection ?: return
    flushSwipeLearning()
    ic.beginBatchEdit()
    commitComposing(ic)
    val before = ic.textBefore(64)
    val word = words[0]
    val text = (if (needsSpaceBefore(ic)) " " else "") + word + " "
    ic.commitText(text, 1)
    ic.endBatchEdit()
    // Uceni se odklada: uzivatel muze slovo jeste nahradit alternativou nebo smazat.
    lastSwipe = SwipeCommit(text, word, before)
    if (!Ghost.active) SwipeStats.add(this)
    keyboard?.glowWord(word)
    autoSpace = true
    if (shift == SHIFT_ONCE) setShift(SHIFT_OFF)
    swipeWords = words
    handler.removeCallbacks(suggestionUpdate)
    bar?.setSuggestions(words, 0)
}

/** Podrzeni navrhu v liste: dalsi dve slova ke stejnemu slovu / kontextu, ktera v liste nejsou. */
internal fun KeyboardService.handleMoreSuggestions(slot: Int): List<String> {
    val bar = bar ?: return emptyList()
    if (searchMode || dictating || voiceStatus) return emptyList()
    val swiped = lastSwipe
    if (swiped != null) {
        // Slovo po tahu se nelibi: dalsi dve podobna slova k podrzenemu navrhu, ktera v liste nejsou.
        val base = swipeWords.getOrNull(slot) ?: swiped.word
        val shownNow = bar.shownWords + swiped.word
        return RustBridge.suggestMore(base, "", false).filter { it !in shownNow }.take(2)
    }
    val ic = currentInputConnection ?: return emptyList()
    val tw = tapWord
    val all = when {
        composing.isNotEmpty() -> RustBridge.suggestMore(composing.toString(), "", false)
        tw != null -> RustBridge.suggestMore(tw.word, "", false)
        else -> RustBridge.suggestMore("", ic.textBefore(48), shift != SHIFT_OFF)
    }
    val shown = bar.shownWords
    // Sest dalsich slov (3 sloty po dvou): kazdy slot ukaze svou dvojici; je-li jich min, dvojice se opakuji.
    val pairs = all.filter { it !in shown }.take(6).chunked(2)
    return if (pairs.isEmpty()) emptyList() else pairs[slot % pairs.size]
}

/** Podrzeni slova po tahu: jeho podoby s diakritikou. Jindy prazdne (podrzeni ukaze dalsi slova). */
internal fun KeyboardService.handleSuggestionVariants(slot: Int): List<String> {
    if (searchMode || dictating || voiceStatus || lastSwipe == null) return emptyList()
    val word = swipeWords.getOrNull(slot) ?: return emptyList()
    val variants = RustBridge.variants(word)
    if (variants.isNotEmpty()) return variants
    // Bez podob s diakritikou se podrzenim ukazou dalsi dve slova vedle sebe (vejir), ne nad sebou.
    val shownNow = bar?.shownWords.orEmpty() + (lastSwipe?.word ?: "")
    return RustBridge.suggestMore(word, "", false).filter { it !in shownNow }.take(2)
}

/** Vyber z vejire: podoba nahradi v liste podrzene slovo a vlozi se misto slova z tahu. */
internal fun KeyboardService.handleVariantPicked(slot: Int, word: String) {
    val ls = lastSwipe ?: return
    if (word == ls.word || currentInputConnection?.endsWithBefore(ls.text) != true) return
    var index = swipeWords.indexOf(word)
    if (index < 0) {
        if (slot !in swipeWords.indices) return
        index = slot
        swipeWords = swipeWords.toMutableList().also { it[slot] = word }
    }
    onSuggestionPicked(index, word)
}

internal fun KeyboardService.handleSuggestionPicked(index: Int, word: String) {
    if (searchMode) return // v liste je pole hledani / opravy, ne navrhy
    if (dictating || voiceStatus) return // v liste je stav diktovani, ne navrh
    val ic = currentInputConnection ?: return
    // Dvojklep na navrh (normalni psani): slovo se neprepise dalsim navrhem, ale otevre se k uprave a pridani do slovniku.
    val pick = lastPick
    if (pick != null && lastSwipe == null && index == lastPickIndex && index != SuggestionBar.MORE_INDEX &&
        SystemClock.uptimeMillis() - lastPickAt <= 350L && composing.isEmpty() && ic.endsWithBefore(pick.text)
    ) {
        lastPick = null
        startEditWord(pick)
        return
    }
    lastPick = null
    onPressFeedback(keyboardSpaceKey)
    // Slovo z podrzene nabidky: lehke zabrneni i kdyz jsou vibrace klaves vypnute.
    if (index == SuggestionBar.MORE_INDEX && settings.vibrationMs <= 0) vibrate(30)
    val ls = lastSwipe
    if (ls != null) {
        if (word == ls.word) {
            // Dvojklep na vlozene slovo = oprava slova.
            val now = SystemClock.uptimeMillis()
            if (lastWordTapIndex == index && now - lastWordTapAt <= 350) {
                lastWordTapAt = 0L
                startEditWord(ls)
                return
            }
            lastWordTapAt = now
            lastWordTapIndex = index
        } else {
            lastWordTapAt = 0L
        }
        // Nahrada slova ze swipe jinou alternativou.
        if (word != ls.word && ic.endsWithBefore(ls.text)) {
            val newText = (if (ls.text.startsWith(" ")) " " else "") + word + " "
            ic.beginBatchEdit()
            ic.deleteSurroundingText(ls.text.length, 0)
            ic.commitText(newText, 1)
            ic.endBatchEdit()
            // Uceni z oprav: prvni navrh byl spatne, uzivatel vybral jiny.
            if (!noLearning) RustBridge.correction(ls.word, word)
            ls.text = newText
            ls.word = word
        }
        bar?.setSuggestions(swipeWords, index)
        return
    }
    dropStaleComposing(ic)
    ic.beginBatchEdit()
    // Navrh muze byt text makra: doplni se datum a cas (u slov se nic nemeni).
    val insert = fillPlaceholders(word)
    val before: String
    var midWordPicked = false
    var insertedText = "$insert "
    // Vybrany presne napsany tvar = uzivatel slovo potvrzuje.
    val keptTyped = composing.isNotEmpty() && word == composing.toString()
    retypedFrom = null
    if (composing.isNotEmpty()) {
        val typed = composing.toString()
        before = ic.getTextBeforeCursor(64, 0)?.toString()?.removeSuffix(typed) ?: ""
        composing.setLength(0)
        ic.commitText("$insert ", 1) // nahradi rozepsane slovo
        // Opravu (vybrane slovo neni jen doplneni napsaneho) si klavesnice pamatuje: priste ji nabidne drive.
        if (!noLearning && !word.startsWith(typed, ignoreCase = true)) RustBridge.correction(typed, word)
        if (word == reattached) {
            if (keptTyped) learn(word, before, true)
            reattached = null
            ic.endBatchEdit()
            autoSpace = true
            if (shift == SHIFT_ONCE) setShift(SHIFT_OFF)
            updateShift()
            scheduleSuggestions()
            return
        }
        reattached = null
    } else {
        val raw = ic.textBefore(64)
        val tw = tapWord?.takeIf { ic.endsWithBefore(it.word.substring(0, it.before)) }
        // Editor (typicky po zalomeni radku) muze rozepsane slovo uz "ztratit": kurzor je stale tesne za
        // jeho zacatkem. Navrh pak nahradi tento zacatek, aby se slovo nezdvojilo.
        val tail = raw.takeLastWhile { it.isLetter() || it == '\'' }
        if (tw != null) {
            // Klepnuti doprostred slova: navrh nahradi cele slovo (kus pred i za kurzorem), mezera se nepridava.
            before = raw.dropLast(tw.before)
            ic.deleteSurroundingText(tw.before, tw.after)
            ic.commitText(insert, 1)
            midWordPicked = true
            if (!noLearning && !word.equals(tw.word, ignoreCase = true)) RustBridge.correction(tw.word, word)
        } else if (tail.isNotEmpty() && tail.length <= REATTACH_MAX && word.startsWith(tail, ignoreCase = true)) {
            Log.w("tomovnice", "navrh nahradil ztracene slovo: ${tail.length} -> ${word.length} znaku")
            before = raw.dropLast(tail.length)
            ic.deleteSurroundingText(tail.length, 0)
            ic.commitText("$insert ", 1)
        } else {
            before = raw
            insertedText = (if (needsSpaceBefore(ic)) " " else "") + insert + " "
            ic.commitText(insertedText, 1)
        }
    }
    ic.endBatchEdit()
    if (!midWordPicked && index != SuggestionBar.MORE_INDEX) {
        lastPick = SwipeCommit(insertedText, word, before)
        lastPickAt = SystemClock.uptimeMillis()
        lastPickIndex = index
    }
    learn(word, before, keptTyped)
    autoSpace = !midWordPicked
    tapWord = null
    if (shift == SHIFT_ONCE) setShift(SHIFT_OFF)
    updateShift()
    scheduleSuggestions()
}
