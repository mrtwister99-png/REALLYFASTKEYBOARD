package cz.reallyfast

import android.text.InputType
import android.view.inputmethod.InputConnection
import cz.reallyfast.KeyboardService.Companion.REATTACH_MAX
import cz.reallyfast.KeyboardService.TapWord

// Navrhy v liste a velka pismena.

/** Naplanuje prepocet navrhu; s `delayMs` se pri rychlem psani spoji do jednoho vypoctu po poslednim pismenu. */
internal fun KeyboardService.scheduleSuggestions(delayMs: Long = 0L) {
    handler.removeCallbacks(suggestionUpdate)
    if (delayMs > 0L) handler.postDelayed(suggestionUpdate, delayMs) else handler.post(suggestionUpdate)
}

internal fun KeyboardService.refreshSuggestions() {
    val bar = bar ?: return
    if (searchMode) {
        syncBarToMode() // invariant: v rezimu hledani / opravy je v liste vzdy pole, nikdy navrhy
        return
    }
    if (dictating) return
    checkReceipt()
    if (lastSwipe != null) {
        // Po docasne hlasce (napr. "pridano do slovniku") vratit alternativy posledniho swipe.
        if (voiceStatus) {
            voiceStatus = false
            bar.setSuggestions(swipeWords, 0)
        }
        return
    }
    voiceStatus = false
    // Nabidka zkopirovaneho textu: jen kdyz nic nepisu, neni heslo a zkopirovano bylo nedavno.
    // Citlivou nabidku (heslo, kod) lze vlozit i do pole hesla; ostatni ne.
    val sens = clipOfferSensitive
    if (composing.isNotEmpty() || (!sens && (passwordField || !useComposing)) || android.os.SystemClock.uptimeMillis() - clipOfferAt > CLIP_OFFER_MS) clipOffer = null
    if (clipOffer == null) clipOfferSensitive = false
    bar.setOffer(clipOffer, clipOfferSensitive)
    // Nabidka vypoctu plati jen pro prave zobrazeny stav.
    calcOffer = null
    if (!settings.showSuggestions || passwordField || !useComposing) {
        bar.setSuggestions(emptyList())
        return
    }
    if (composing.isNotEmpty()) {
        bar.setSuggestions(RustBridge.suggest(composing.toString(), "", false))
    } else {
        val ic = currentInputConnection
        tapWord = ic?.let { midWordAt(it) }
        val tw = tapWord
        if (tw != null) {
            // Kurzor uprostred slova (klepnuti do textu): navrhy jsou podobna slova k cemu slovu, ne dalsi slovo.
            bar.setSuggestions(RustBridge.suggest(tw.word, "", false))
            return
        }
        // 64 znaku staci pro navrhy i pro vyraz u kurzoru.
        val window = ic?.getTextBeforeCursor(CALC_WINDOW, 0)?.toString() ?: ""
        calcOffer = calcAt(window)
        bar.setCalc(calcOffer?.result)
        bar.setSuggestions(RustBridge.suggest("", window.takeLast(48), shift != KeyboardView.SHIFT_OFF))
    }
}

/** Jak dlouho se zkopirovany text nabizi v liste. */
private const val CLIP_OFFER_MS = 120_000L

/** Kolik znaku pred kurzorem se cte pro vypocet. */
internal const val CALC_WINDOW = 65

/** Vysledek vyrazu na konci `before`; v heslech se nic nevyhodnocuje. */
internal fun KeyboardService.calcAt(before: String): RustBridge.CalcHit? {
    if (passwordField) return null
    // Rychla zkratka: vyraz konci cislici nebo rovnitkem (pripadne s mezerami).
    val last = before.trimEnd().lastOrNull() ?: return null
    if (!last.isDigit() && last != '=') return null
    return RustBridge.calc(before, UiLang.get(this) == UiLang.CS)
}

internal fun midWordAt(ic: InputConnection): TapWord? {
    val b = ic.getTextBeforeCursor(REATTACH_MAX + 1, 0)?.toString() ?: return null
    val a = ic.getTextAfterCursor(REATTACH_MAX + 1, 0)?.toString() ?: return null
    val wb = b.takeLastWhile { it.isLetter() || it == '\'' }
    val wa = a.takeWhile { it.isLetter() || it == '\'' }
    if (wb.isEmpty() || wa.isEmpty() || wb.length + wa.length > REATTACH_MAX) return null
    return TapWord(wb.length, wa.length, wb + wa)
}

internal fun KeyboardService.updateShift() {
    if (shift == KeyboardView.SHIFT_CAPS) return
    var want = KeyboardView.SHIFT_OFF
    val info = currentInputEditorInfo
    if (settings.autoCapitalize && useComposing && info != null && composing.isEmpty()) {
        val type = info.inputType
        val variation = type and InputType.TYPE_MASK_VARIATION
        val excluded = variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS ||
            variation == InputType.TYPE_TEXT_VARIATION_URI
        if (!excluded) {
            val before = currentInputConnection?.getTextBeforeCursor(32, 0)?.toString() ?: ""
            want = when {
                type and InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS != 0 -> KeyboardView.SHIFT_ONCE
                type and InputType.TYPE_TEXT_FLAG_CAP_WORDS != 0 &&
                    (before.isEmpty() || before.last().isWhitespace()) -> KeyboardView.SHIFT_ONCE
                type and InputType.TYPE_TEXT_FLAG_CAP_SENTENCES != 0 &&
                    RustBridge.shouldCapitalize(before) -> KeyboardView.SHIFT_ONCE
                else -> KeyboardView.SHIFT_OFF
            }
        }
    }
    setShift(want)
}

// ------------------------------------------------------------------ gesta
