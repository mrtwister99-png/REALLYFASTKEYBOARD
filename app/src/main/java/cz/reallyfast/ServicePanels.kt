package cz.reallyfast

import android.content.Intent
import android.os.SystemClock
import android.os.VibrationEffect
import android.view.View

// Nabidky, panely emoji a schranky, kalkulacka a zkopirovany text.
// Presunuto z KeyboardService.kt (rozsireni tridy).

/** Nabidka nad klavesou: rychla (drzeni ?123) nebo makra. */
internal fun KeyboardService.handleMenuAction(kind: Int, index: Int) {
    if (kind == KeyboardView.MENU_KIND_MACRO) {
        // Nabidka muze byt oriznuta shora (malo mista): polozky se pocitaji od konce.
        val fromEnd = index - (keyboardMenuSize() - 1)
        val macroIndex = macroMenu.size + fromEnd
        if (fromEnd == 0) openScreen(MacrosActivity::class.java)
        else macroMenu.getOrNull(macroIndex)?.let { insertMacro(it) }
        return
    }
    if (kind == KeyboardView.MENU_KIND_UNDO) {
        performUndo()
        return
    }
    when (index) {
        KeyboardView.MENU_CLIPBOARD -> if (clipPanel?.visibility != View.VISIBLE) onClipboardClicked()
        KeyboardView.MENU_LANGUAGE -> RustBridge.cycleLanguage()
        KeyboardView.MENU_SETTINGS -> {
            openScreen(SettingsActivity::class.java)
        }
    }
}

// ------------------------------------------------------------------ panely

internal fun KeyboardService.showKeyboard() {
    val wasHidden = keyboard?.visibility != View.VISIBLE
    keyboard?.visibility = View.VISIBLE
    if (wasHidden) keyboard?.reveal()
    emojiPanel?.visibility = View.GONE
    clipPanel?.visibility = View.GONE
    cmdPanel?.visibility = View.GONE
}

internal fun KeyboardService.showEmoji() {
    val content = content ?: return
    calmShoal()
    currentInputConnection?.let {
        flushSwipeLearning()
        commitComposing(it)
    }
    val panel = emojiPanel ?: EmojiPanel(this, theme, this).also {
        emojiPanel = it
        content.addView(it, panelParams())
    }
    panel.layoutParams = panelParams()
    panel.open()
    keyboard?.visibility = View.GONE
    clipPanel?.visibility = View.GONE
    panel.visibility = View.VISIBLE
    panel.reveal()
}

internal fun KeyboardService.handleClipboardClicked() {
    val content = content ?: return
    if (clipPanel?.visibility == View.VISIBLE) {
        showKeyboard()
        return
    }
    // Je-li neco oznaceneho, tlacitko schranky to zkopiruje; panel se otevira jen bez vyberu.
    if (copySelection()) return
    calmShoal()
    currentInputConnection?.let {
        flushSwipeLearning()
        commitComposing(it)
    }
    val panel = clipPanel ?: ClipboardPanel(this, theme, this).also {
        clipPanel = it
        content.addView(it, panelParams())
    }
    captureClipboard(changed = false)
    panel.layoutParams = panelParams()
    panel.refresh()
    keyboard?.visibility = View.GONE
    emojiPanel?.visibility = View.GONE
    panel.visibility = View.VISIBLE
    panel.reveal()
}

/** Zkopiruje oznaceny text do schranky; false = nic oznaceneho (nebo pole pro heslo). */
internal fun KeyboardService.copySelection(): Boolean {
    if (passwordField) return false
    val selected = currentInputConnection?.getSelectedText(0)
    if (selected.isNullOrEmpty()) return false
    val manager = clipboard ?: return false
    manager.setPrimaryClip(android.content.ClipData.newPlainText("", selected.toString()))
    keyboard?.showCopiedNotice()
    return true
}

/** Chytra akce k zkopirovanemu textu: telefon do kontaktu, odkaz ke sdileni, e-mail k napsani. */
internal fun KeyboardService.handleClipAction(text: String) {
    val t = ClipOffer.clean(text)
    val intent = when (ClipOffer.kind(text)) {
        ClipOffer.Kind.PHONE -> Intent(android.provider.ContactsContract.Intents.Insert.ACTION).apply {
            type = android.provider.ContactsContract.RawContacts.CONTENT_TYPE
            putExtra(android.provider.ContactsContract.Intents.Insert.PHONE, t)
        }
        ClipOffer.Kind.LINK -> Intent.createChooser(
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, t)
            },
            getString(R.string.clip_share_title),
        )
        ClipOffer.Kind.EMAIL -> Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:$t"))
        else -> return
    }
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    clipOffer = null
    bar?.setOffer(null)
    scheduleSuggestions()
    try {
        startActivity(intent)
    } catch (_: Throwable) {
        // aplikace pro tuto akci v telefonu neni
    }
}

internal fun KeyboardService.handleClipPaste(text: String) {
    clipOffer = null
    bar?.setOffer(null)
    val ic = currentInputConnection ?: return
    flushSwipeLearning()
    commitComposing(ic)
    ic.commitText(text, 1)
    autoSpace = false
    showKeyboard()
    updateShift()
    scheduleSuggestions()
}

/** Text ze schranky pro pretazeni do textu; rozepsane slovo se pred tim potvrdi, aby se vlozeni nepletlo s psanim. */
internal fun KeyboardService.clipDragText(): String? {
    val text = try {
        clipboard?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.let { item ->
            item.text?.toString() ?: item.uri?.takeIf { it.scheme == "http" || it.scheme == "https" }?.toString()
        }
    } catch (_: Throwable) {
        null
    }
    if (text.isNullOrEmpty()) return null
    currentInputConnection?.let {
        flushSwipeLearning()
        commitComposing(it)
    }
    clipOffer = null
    bar?.setOffer(null)
    onPressFeedback(keyboardSpaceKey)
    return text
}

internal fun KeyboardService.handlePanelBackspace() {
    onPressFeedback(keyboardSpaceKey)
    backspace()
}

internal fun KeyboardService.handleEmojiPicked(emoji: String) {
    onPressFeedback(keyboardSpaceKey)
    currentInputConnection?.commitText(emoji, 1)
    RustBridge.emojiUsed(emoji)
}

// ------------------------------------------------------------------ hledani emoji

internal fun KeyboardService.handleEmojiSearch() {
    beginSearch(add = false, edit = false, target = null, initial = "")
    setShift(KeyboardView.SHIFT_OFF)
}

/** Tlacitko "+" v liste: prida slovo u kurzoru (nebo rozepsane) do osobniho slovniku, jinak necha slovo napsat. */
internal fun KeyboardService.handleAddWordClicked() {
    // V polich pro hesla a bez uceni se z textu nic nebere.
    if (noLearning) return
    onPressFeedback(keyboardSpaceKey)
    // V ghost modu se do slovniku nic nepridava; hlaska rekne proc.
    if (Ghost.active) {
        keyboard?.showGhostBanner(true)
        return
    }
    bar?.spinPlus()
    val beforeText = currentInputConnection?.getTextBeforeCursor(48, 0)?.toString() ?: ""
    var word = if (composing.isNotEmpty()) composing.toString() else RustBridge.lastWord(beforeText)
    // Kurzor uprostred slova: pridava se cele slovo (i cast za kurzorem).
    if (composing.isEmpty() && word.isNotBlank() && beforeText.isNotEmpty() && beforeText.last().let { it.isLetter() || it == '\'' }) {
        val after = currentInputConnection?.getTextAfterCursor(48, 0)?.toString() ?: ""
        word += after.takeWhile { it.isLetter() || it == '\'' }
    }
    if (word.isNotBlank()) {
        showAddWordResult(RustBridge.addUserWord(word), word)
    } else {
        beginSearch(add = true, edit = false, target = null, initial = "")
    }
}

/**
 * Zaznamena zkopirovany text do historie. Bezi jen na udalost systemu (zadny polling).
 * Citlive polozky (EXTRA_IS_SENSITIVE) a text, ktery vypada jako heslo, se neukladaji
 * (kontrolu hesla dela Rust). Nic se nikam neodesila.
 */
/** `changed` = vola system pri zkopirovani; jinak dobirani pri zobrazeni, jen kdyz je ve schrance neco noveho. */
/** Dvojite silne zabrneni: citliva informace ve schrance (plati i pri vypnute vibraci klaves). */
internal fun KeyboardService.vibrateTwice() {
    try {
        val v = vibrator ?: deviceVibrator(this) ?: return
        v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 90, 110, 90), intArrayOf(0, 255, 0, 255), -1))
    } catch (_: Throwable) {
        // bez vibrace
    }
}

/** Citlivy text se nikam neuklada; jen se na chvili (jen v pameti) nabidne k vlozeni v liste, zakryty teckami. */
internal fun KeyboardService.offerSensitive(text: String?) {
    if (text == null || !ClipOffer.usable(text)) return
    clipOffer = text
    clipOfferSensitive = true
    clipOfferAt = SystemClock.uptimeMillis()
    scheduleSuggestions()
}

/** Po zkopirovani: zare po stranach; kdyz klavesnice zrovna neni videt, ukaze se pri pristim zobrazeni. */
internal fun KeyboardService.noticeCopied() {
    if (isInputViewShown) keyboard?.showCopiedNotice() else copiedPendingAt = SystemClock.uptimeMillis()
}

internal fun KeyboardService.captureClipboard(changed: Boolean = true) {
    if (!settings.clipboardEnabled) {
        // Historie je vypnuta: obsah se necte, jen se ukaze, ze se neco zkopirovalo.
        val sensitive = clipboard?.primaryClipDescription?.extras?.getBoolean("android.content.extra.IS_SENSITIVE", false) == true
        if (changed && !sensitive) handler.post { noticeCopied() }
        return
    }
    try {
        val clip = clipboard?.primaryClip ?: return
        if (clip.itemCount == 0) return
        val extras = clip.description?.extras
        val stamp = clip.description?.timestamp ?: 0L
        if (extras != null && extras.getBoolean("android.content.extra.IS_SENSITIVE", false)) {
            // Citliva polozka se nikam neuklada; uzivatel se to dozvi z hlasky na klavesnici.
            if (changed || (stamp != 0L && stamp != lastSensitiveStamp && System.currentTimeMillis() - stamp < 120_000L)) {
                lastSensitiveStamp = stamp
                val secret = clip.getItemAt(0)?.text?.toString()
                handler.post {
                    keyboard?.showSensitiveNotice()
                    vibrateTwice()
                    offerSensitive(secret)
                }
            }
            return
        }
        if (!changed && stamp != 0L && (stamp == lastClipStamp || stamp == Ghost.seenStamp)) return
        lastClipStamp = stamp
        // Nektere aplikace davaji odkaz do schranky jako adresu, ne jako text.
        val item = clip.getItemAt(0) ?: return
        val text = item.text?.toString()
            ?: item.uri?.takeIf { it.scheme == "http" || it.scheme == "https" }?.toString() ?: return
        // Bez casoveho razitka se zdrojem noveho textu stava jiny text nez posledne zachyceny.
        if (!changed && stamp == 0L && (text == lastClipText || text == Ghost.seenText)) return
        if (Ghost.active) {
            Ghost.seenStamp = stamp
            Ghost.seenText = text
        }
        lastClipText = text
        // Co jadro nevzalo (heslo, kod), se nenabizi; jinak se text nabidne k vlozeni primo v liste.
        val fresh = changed || stamp == 0L || System.currentTimeMillis() - stamp < 120_000L
        val stored = RustBridge.clipAdd(text)
        if (stored && changed) handler.post { noticeCopied() }
        if (stored && ClipOffer.usable(text) && fresh) {
            clipOffer = text
            clipOfferSensitive = false
            clipOfferAt = SystemClock.uptimeMillis()
            handler.post { scheduleSuggestions() }
        } else if (!stored && fresh && text.isNotBlank()) {
            // Text vypada jako heslo nebo kod: jadro ho nevzalo, klavesnice to rekne.
            handler.post {
                keyboard?.showSensitiveNotice()
                vibrateTwice()
                offerSensitive(text)
            }
        }
    } catch (_: Throwable) {
        // Schranka nemusi byt dostupna (klavesnice neni aktivni) - ignorovat.
    }
}
