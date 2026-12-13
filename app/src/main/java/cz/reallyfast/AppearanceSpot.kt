package cz.reallyfast

import android.os.SystemClock
import android.view.View
import cz.reallyfast.AppearanceActivity.Companion.DEMO_ALTS
import cz.reallyfast.AppearanceActivity.Companion.DEMO_FONT
import cz.reallyfast.AppearanceActivity.Companion.DEMO_GLOW
import cz.reallyfast.AppearanceActivity.Companion.DEMO_NONE
import cz.reallyfast.AppearanceActivity.Companion.DEMO_PAINT
import cz.reallyfast.AppearanceActivity.Companion.DEMO_POPUP
import cz.reallyfast.AppearanceActivity.Companion.DEMO_PRESS
import cz.reallyfast.AppearanceActivity.Companion.DEMO_SWIPE
import cz.reallyfast.AppearanceActivity.Companion.DEMO_TAP
import cz.reallyfast.AppearanceActivity.Companion.TIPS
import cz.reallyfast.AppearanceActivity.Companion.USER_IDLE_MS
import kotlin.random.Random

// Zive ukazky a zablikani v nahledu k upravovanemu radku, napoveda k radkum.
// Presunuto z Appearance.kt (rozsireni obrazovky Vzhled a rozlozeni).

/** Slovo do ukazek: TOM nebo pozdrav (ahoj / hello), jednou za cas (2 %) NEČUM. */
internal fun AppearanceActivity.demoWord(): String {
    val r = Random.nextInt(100)
    return if (r < 2) "NE\u010cUM" else if (r % 2 == 0) "TOM" else getString(R.string.preview_word)
}

/** Zakladni pismena slova (bez diakritiky, malymi). */
internal fun AppearanceActivity.baseLetters(word: String): String {
    val n = java.text.Normalizer.normalize(word, java.text.Normalizer.Form.NFD)
    val sb = StringBuilder()
    for (c in n) if (c in 'a'..'z' || c in 'A'..'Z') sb.append(c.lowercaseChar())
    return sb.toString()
}

/** Zablikne klavesami slova, ostatni ztlumi. */
internal fun AppearanceActivity.spotWord(word: String) {
    val letters = baseLetters(word)
    preview.spotKeys(1400L) { it.isLetter && letters.indexOf(it.code.toChar()) >= 0 }
}

/** Druh zive ukazky k nastaveni: co se na klavesach zahraje (slovo, bublina...). */
internal fun AppearanceActivity.demoKind(key: String): Int = when (key) {
    "neon_color", "neon_color2", "tap_key_color", "tap_effect", "tap_text_color", "tap_text_color2", "outline_tap_color", "outline_tap_color2", "tap_hint_color" -> DEMO_TAP
    "paint_color1", "paint_color2", "paint_color3", "paint_color4", "paint_color5", "paint_color6" -> DEMO_PAINT
    "key_popup", "popup_color" -> DEMO_POPUP
    "alts_color" -> DEMO_ALTS
    "animations" -> DEMO_PRESS
    "swipe_trail", "trail_lift", "trail_extra", "trail_style", "trail_color", "trail_color2", "trail_width_dp", "trail_length_percent", "trace_text_color", "trace_text_color2", "trace_hint_color",
    "passed_text_color", "outline_passed_color",
    "trace_key_color", "trace_key_color2", "trace_outline_color", "trace_outline_color2", "passed_text_color2", "outline_passed_color2" -> DEMO_SWIPE
    "glow_style", "glow_color", "glow_color2", "swipe_glow", "word_x", "word_y", "passed_hint_color" -> DEMO_GLOW
    else -> DEMO_NONE
}

internal fun AppearanceActivity.demoFor(key: String) {
    if (explicitTest() || adjusting || !previewOpen) return
    // Pri vyberu barvy bubliny bublina zustava videt (po zmene se jen obnovi).
    if (pickerKey == "popup_color" && demoKind(key) == DEMO_POPUP) {
        preview.holdPopup(true)
        return
    }
    if (pickerKey == "alts_color" && demoKind(key) == DEMO_ALTS) {
        preview.holdAlts(true)
        return
    }
    // V kategoriich animaci bezi opakovana ukazka: po zmene se jen rozbehne hned.
    if (loopWanted() && demoKind(key) != DEMO_NONE) {
        restartLoop(250L)
        return
    }
    if (SystemClock.uptimeMillis() - lastTouchAt < USER_IDLE_MS) return
    val kind = demoKind(key)
    if (kind == DEMO_NONE) return
    val w = demoWord()
    when (kind) {
        DEMO_TAP -> { spotWord(w); preview.demoNeon(w) }
        DEMO_PAINT -> { spotWord(w); preview.demoPaint(w) }
        DEMO_FONT -> preview.demoFont()
        DEMO_POPUP -> preview.demoPopup()
        DEMO_ALTS -> preview.demoAlts()
        DEMO_PRESS -> { spotWord(w); preview.demoPress(w) }
        DEMO_SWIPE -> preview.demoSwipe(swipeWord())
        DEMO_GLOW -> { spotWord(w); preview.glowWord(w) }
    }
}

/** V nahledu zablikne to, k cemu nastaveni patri (v barve akcentu), ostatni klavesy se ztlumi. */
internal fun AppearanceActivity.spotFor(key: String) {
    if (explicitTest() || adjusting || !previewOpen || loopWanted()) return
    val kv = preview
    when (key) {
        "number_divider" -> kv.spotDivider()
        "outline_width_dp", "outline_color", "outline_color2" -> kv.spotKeys(mode = KeyboardView.SPOT_OUTLINE) { true }
        "custom_text", "text_color2" -> kv.spotKeys(mode = KeyboardView.SPOT_TEXT) { it.kind == KeyboardView.KIND_CHAR }
        "digit_text_color", "digit_text_color2" -> kv.spotKeys(mode = KeyboardView.SPOT_TEXT) { it.isDigit }
        "digit_outline_color", "digit_outline_color2" -> kv.spotKeys(mode = KeyboardView.SPOT_OUTLINE) { it.isDigit }
        "key_shadow" -> kv.spotShadow()
        "custom_background", "background_color2" -> kv.spotBackground()
        // Vyska klaves: blikaji jen svisle strany klaves.
        "key_height_dp" -> kv.spotKeys(mode = KeyboardView.SPOT_SIDES) { true }
        // Sirka kláves: blikaji vodorovne strany; zaobleni: jen rohy; mezery: prazdna mista.
        "key_width_dp" -> kv.spotKeys(mode = KeyboardView.SPOT_SIDES_X) { true }
        "key_radius_dp" -> kv.spotKeys(mode = KeyboardView.SPOT_CORNERS) { true }
        "key_gap_dp" -> kv.spotGaps()
        "row_gap_dp" -> kv.spotRowGaps()
        "hint_percent" -> kv.spotHints { it.hint.isNotEmpty() }
        "digit_weight" -> kv.spotKeys(mode = KeyboardView.SPOT_TEXT) { it.isDigit }
        // Bez rady cislic jsou cislice videt jako napoveda u pismen: blikne tam.
        "show_number_row" -> if (RustBridge.settings.showNumberRow) kv.spotKeys { it.isDigit }
            else kv.spotHints { it.hint.isNotEmpty() && it.hint[0].isDigit() }
        "digit_key_color", "digit_key_color2" -> kv.spotKeys { it.isDigit }
        "key_text_percent" -> kv.spotKeys(mode = KeyboardView.SPOT_TEXT) { it.kind == KeyboardView.KIND_CHAR }
        "layout" -> kv.spotKeys { it.isLetter && (it.code == 'y'.code || it.code == 'z'.code) }
        "language" -> kv.spotKeys { it.kind == KeyboardView.KIND_SPACE }
        "macro_key" -> kv.spotKeys { it.kind == KeyboardView.KIND_MACRO }
        "special_outline" -> kv.spotKeys(mode = KeyboardView.SPOT_OUTLINE) { it.kind == KeyboardView.KIND_SHIFT || it.kind == KeyboardView.KIND_MODE || it.kind == KeyboardView.KIND_BACKSPACE || it.kind == KeyboardView.KIND_EMOJI || it.kind == KeyboardView.KIND_MACRO || it.kind == KeyboardView.KIND_ENTER }
        // Akcent: Enter a (kdyz je ma uzivatel zapnute) obrysy specialnich klaves v barve akcentu.
        "accent_color" -> {
            val special = RustBridge.settings.specialOutline
            kv.spotKeys {
                it.kind == KeyboardView.KIND_ENTER || (special && (it.kind == KeyboardView.KIND_SHIFT || it.kind == KeyboardView.KIND_MODE ||
                    it.kind == KeyboardView.KIND_BACKSPACE || it.kind == KeyboardView.KIND_EMOJI || it.kind == KeyboardView.KIND_MACRO))
            }
        }
        "hint_color" -> kv.spotHints { it.hint.isNotEmpty() }
        "key_hints" -> kv.spotKeys { it.hint.isNotEmpty() }
        "label_weight" -> kv.spotKeys(mode = KeyboardView.SPOT_TEXT) { it.kind == KeyboardView.KIND_CHAR && it.isLetter }
        // Pismo neblika.
        "key_font" -> return
        else -> kv.spotKeys { true }
    }
}

/** Napoveda k radku: bublina s popiskem nad radkem, po chvilce se sama zasune. */
internal fun AppearanceActivity.showTip(key: String, anchor: View) {
    if (editor != null || adjusting) return
    val res = TIPS[key] ?: return
    val tv = label(getString(res), 13.5f)
    tv.setPadding(dp(12f), dp(12f), dp(12f), dp(12f))
    val bubble = Bubble(this, tv, passThrough = true, autoHideMs = 3500L)
    bubble.show(bubble.anchorOf(anchor))
}
