package cz.reallyfast

import android.annotation.SuppressLint
import android.content.Context
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

// Obsah kategorii a urovni obrazovky Vzhled a rozlozeni.

/** 0. Rychle: styly, jazyk, rada cislic, oddelovac, jemny stin, obrys specialnich, tlacitko maker, pisma. */
internal fun AppearanceActivity.buildFastLevel(box: LinearLayout) {
    val s = cardBox(box)
    choiceRow(s, R.string.language, "language", listOf("cs", "en", "cs+en"), listOf(getString(R.string.lang_cs), getString(R.string.lang_en), getString(R.string.lang_both)))
    choiceRow(s, R.string.layout, "layout", listOf("qwertz", "qwerty"), listOf("QWERTZ", "QWERTY"))
    switchRow(s, R.string.number_divider, "number_divider", hintRes = R.string.number_divider_hint, dependsOn = "show_number_row")
    // Stin kopiruje klavesu, proto k zapnuti potrebuje vybranou barvu obrysu.
    switchRow(s, R.string.key_shadow, "key_shadow", hintRes = R.string.key_shadow_hint,
        blockedMessage = { if (RustBridge.settings.json.optString("outline_color").isEmpty()) R.string.key_shadow_needs_outline else 0 })
    switchRow(s, R.string.special_outline, "special_outline", hintRes = R.string.special_outline_hint)
    val places = listOf("left", "right")
    val placeLabels = listOf(getString(R.string.key_place_left), getString(R.string.key_place_right))
    choiceRow(s, R.string.macro_key_label, "macro_key", places, placeLabels)
    hintText(s, getString(R.string.bottom_row_hint))
    fontRow(s, R.string.key_font_label)
}

/** 1. I. Rozmery: vyska, sirka, zaobleni, velikost znaku a napovedy. */
internal fun AppearanceActivity.buildLayoutDims(box: LinearLayout) {
    val s = section(box, getString(R.string.sec_layout_dims))
    sliderRow(s, R.string.key_height, "key_height_dp", 40, 72, 1) { getString(R.string.unit_dp, it) }
    // Prvni poloha (23) znamena automatickou sirku: Rust ji ulozi jako 0 nebo ji sam prepocte.
    sliderRow(s, R.string.keyboard_key_width, "key_width_dp", 24, 48, 1, unset = 48) { if (it >= 48) getString(R.string.color_default) else getString(R.string.unit_dp, it) }
    sliderRow(s, R.string.key_radius, "key_radius_dp", 2, 22, 1) { getString(R.string.unit_dp, it) }
    sliderRow(s, R.string.key_text_size, "key_text_percent", 70, 200, 1) { getString(R.string.unit_percent, it) }
    sliderRow(s, R.string.hint_size, "hint_percent", 60, 180, 1) { getString(R.string.unit_percent, it) }
}

/** 1. II. Mezery a tloustka pisma. */
internal fun AppearanceActivity.buildLayoutPos(box: LinearLayout) {
    val s = section(box, getString(R.string.sec_layout_gaps))
    sliderRow(s, R.string.key_gap, "key_gap_dp", 0, 10, 1) { getString(R.string.unit_dp, it) }
    sliderRow(s, R.string.row_gap, "row_gap_dp", 0, 16, 1) { getString(R.string.unit_dp, it) }
    // Tloustka se meni u systemoveho pisma a u pisma s vice rezy; ostatni maji tloustku pevnou, proto se posuvniky zatmi.
    val weights = { val f = RustBridge.settings.json.optString("key_font", "system"); f == "system" || KeyFonts.isFamily(assets, f) }
    sliderRow(s, R.string.label_weight, "label_weight", 100, 900, 1, 100, weights) { it.toString() }
    sliderRow(s, R.string.digit_weight, "digit_weight", 100, 900, 1, 100, weights) { it.toString() }
    hintText(s, getString(R.string.weight_fonts_hint))
}

/** 1. III. Poloha: znaku, napovedy a radku. */
internal fun AppearanceActivity.buildLayoutBottom(box: LinearLayout) {
    // Kulaty otaznik vpravo nahore: ukazka, jak nastavit polohu znaku a napovedy.
    val hit = FrameLayout(this)
    hit.contentDescription = getString(R.string.pos_help_cd)
    hit.addView(HelpDot(this), FrameLayout.LayoutParams(dp(28f), dp(28f), Gravity.CENTER))
    hit.setOnClickListener { showPositionHelp() }
    val helpRow = LinearLayout(this)
    helpRow.gravity = Gravity.END
    helpRow.addView(hit, LinearLayout.LayoutParams(dp(48f), dp(48f)))
    box.addView(helpRow, rowParams())
    val s = section(box, getString(R.string.sec_layout_pos))
    labelAdjustButton = adjustRow(s, R.string.label_pos, R.string.label_adjust, true)
    hintAdjustButton = adjustRow(s, R.string.layout_hint_pos, R.string.hint_adjust, false)
    // Uprava vysky radku: klavesnice se ztmavi a u kazde rady je sipka, kterou jde rada posunout nahoru / dolu.
    rowEditButton = buttonRow(s, getString(R.string.row_edit), accent) { if (adjusting) finishAdjust() else startRowEdit() }
}

/** 2. I. Zakladni barvy: pozadi, klavesy, znaky, obrys a akcent. */
internal fun AppearanceActivity.buildColors1(box: LinearLayout) {
    val s = section(box, getString(R.string.cat_colors_1))
    colorRow(s, R.string.custom_background, "custom_background")
    colorRow(s, R.string.custom_key, "custom_key", allowAuto = true)
    colorRow(s, R.string.custom_text, "custom_text")
    colorRow(s, R.string.outline_color, "outline_color", allowAuto = true)
    colorRow(s, R.string.accent_color, "accent_color")
}

/** 2. II. Bublina, lista variant, tloustka obrysu, napoveda a barvy cislic (klavesa, znak, obrys). */
internal fun AppearanceActivity.buildColors2(box: LinearLayout) {
    val s = section(box, getString(R.string.cat_colors_2))
    colorRow(s, R.string.popup_color, "popup_color", allowAuto = true)
    colorRow(s, R.string.alts_color, "alts_color", allowAuto = true)
    sliderRow(s, R.string.outline_width, "outline_width_dp", 1, 6, 1) { getString(R.string.unit_dp, it) }
    colorRow(s, R.string.hint_color, "hint_color", allowAuto = true)
    colorRow(s, R.string.digit_key_color, "digit_key_color", allowAuto = true)
    colorRow(s, R.string.digit_text_color, "digit_text_color", allowAuto = true)
    colorRow(s, R.string.digit_outline_color, "digit_outline_color", allowAuto = true)
}

/** 2. III. Druhe barvy: pozadi, klavesy, znaky, obrys a cisla (klavesa, znak, obrys). */
internal fun AppearanceActivity.buildColors3(box: LinearLayout) {
    val s = section(box, getString(R.string.cat_colors_3))
    colorRow(s, R.string.background_color2, "background_color2", allowAuto = true, allowRainbow = true)
    colorRow(s, R.string.key_color2, "key_color2", allowAuto = true, allowRainbow = true)
    colorRow(s, R.string.text_color2, "text_color2", allowAuto = true, allowRainbow = true)
    colorRow(s, R.string.outline_color2, "outline_color2", allowAuto = true, allowRainbow = true)
    colorRow(s, R.string.digit_key_color2, "digit_key_color2", allowAuto = true, allowRainbow = true)
    colorRow(s, R.string.digit_text_color2, "digit_text_color2", allowAuto = true, allowRainbow = true)
    colorRow(s, R.string.digit_outline_color2, "digit_outline_color2", allowAuto = true, allowRainbow = true)
}

internal fun AppearanceActivity.tapEffects(): Pair<List<String>, List<String>> = Pair(
    listOf("none", "neon", "glitch", "paint", "ghost", "orbit", "pop", "cut", "plasma"),
    listOf(getString(R.string.effect_none), getString(R.string.tap_effect_neon), getString(R.string.tap_effect_glitch), getString(R.string.tap_effect_paint), getString(R.string.tap_effect_ghost), getString(R.string.tap_effect_orbit), getString(R.string.tap_effect_pop), getString(R.string.glow_style_cut), getString(R.string.tap_effect_plasma)),
)

/** 3. I. Vyber animace + barva (rovnou 3 barvy vybarveni). */
internal fun AppearanceActivity.buildTap1(box: LinearLayout) {
    val s = section(box, getString(R.string.cat_tap_1))
    effectRow(s)
    effectNote(s, TAP_NOTES) { val j = RustBridge.settings.json; if (j.optBoolean("key_glow")) j.optString("tap_effect") else "none" }
    colorDotsRow(s, listOf(R.string.paint_color1 to "paint_color1", R.string.paint_color2 to "paint_color2", R.string.paint_color3 to "paint_color3")) {
        val j = RustBridge.settings.json
        j.optBoolean("key_glow") && j.optString("tap_effect") == "paint"
    }
    // Barva efektu: u efektu Barvy ji nahrazuji tri vzorky nad tim, proto se tam skryje.
    val neonRow = LinearLayout(this)
    neonRow.orientation = LinearLayout.VERTICAL
    s.addView(neonRow, rowParams())
    colorRow(neonRow, R.string.neon_color, "neon_color")
    // Bez efektu: klavesa se po klepnuti jen prebarvi; vychozi je bez barvy.
    val plainRow = LinearLayout(this)
    plainRow.orientation = LinearLayout.VERTICAL
    s.addView(plainRow, rowParams())
    colorRow(plainRow, R.string.tap_plain_color, "tap_key_color", allowAuto = true)
    val applyNeonRow = {
        val j = RustBridge.settings.json
        val effect = if (j.optBoolean("key_glow")) j.optString("tap_effect") else ""
        // Barvy: tri vzorky v Barvach; Rez barvu nema.
        neonRow.visibility = if (effect.isEmpty() || effect == "paint" || effect == "cut") View.GONE else View.VISIBLE
        plainRow.visibility = if (effect.isEmpty()) View.VISIBLE else View.GONE
    }
    applyNeonRow()
    fontPainters.add { applyNeonRow() }
}

/** Po klepnuti II.: barva znaku a barva obrysu. */
internal fun AppearanceActivity.buildTap2(box: LinearLayout) {
    val s = section(box, getString(R.string.cat_tap_2))
    colorRow(s, R.string.tap_text_color, "tap_text_color", allowAuto = true)
    colorRow(s, R.string.outline_tap_color, "outline_tap_color", allowAuto = true)
}

/** Po klepnuti III.: druha barva klavesy (efektu), znaku a obrysu. */
internal fun AppearanceActivity.buildTap3(box: LinearLayout) {
    val s = section(box, getString(R.string.cat_tap_3))
    // Druha barva efektu: Neon ji strida, Duch ji losuje po vlnach, Glitch losuje. Barvy (maji dalsi tri barvy) a Rez ji nemaji.
    val neon2Row = LinearLayout(this)
    neon2Row.orientation = LinearLayout.VERTICAL
    s.addView(neon2Row, rowParams())
    colorRow(neon2Row, R.string.tap_key_color2, "neon_color2", allowAuto = true, allowRainbow = true)
    val applyNeon2Row = {
        val j = RustBridge.settings.json
        val effect = j.optString("tap_effect")
        neon2Row.visibility = if (j.optBoolean("key_glow") && (effect == "cut" || effect == "paint")) View.GONE else View.VISIBLE
    }
    applyNeon2Row()
    fontPainters.add { applyNeon2Row() }
    // Efekt Barvy: prepinac, zda se strida jen tri barvy z I, nebo i dalsi tri odsud.
    val paintOn = { val j = RustBridge.settings.json; j.optBoolean("key_glow") && j.optString("tap_effect") == "paint" }
    val moreBox = LinearLayout(this)
    moreBox.orientation = LinearLayout.VERTICAL
    s.addView(moreBox, rowParams())
    switchRow(moreBox, R.string.paint_more, "paint_more", hintRes = R.string.paint_more_hint)
    val applyMore = { moreBox.visibility = if (paintOn()) View.VISIBLE else View.GONE }
    applyMore()
    fontPainters.add { applyMore() }
    colorDotsRow(s, listOf(R.string.paint_color4 to "paint_color4", R.string.paint_color5 to "paint_color5", R.string.paint_color6 to "paint_color6")) {
        paintOn() && RustBridge.settings.json.optBoolean("paint_more")
    }
    colorRow(s, R.string.tap_text_color2, "tap_text_color2", allowAuto = true)
    colorRow(s, R.string.outline_tap_color2, "outline_tap_color2", allowAuto = true)
}

/** Radky, ktere nemaji smysl, kdyz je cast vypnuta: zatmavi se a nereaguji (posouvat obrazovku pres ne jde). */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
private class DimBox(context: Context) : LinearLayout(context) {
    var off = false
        set(value) {
            field = value
            alpha = if (value) 0.35f else 1f
        }

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean = off

    override fun onTouchEvent(e: MotionEvent): Boolean = off
}

private fun AppearanceActivity.dimmed(parent: LinearLayout, on: () -> Boolean): LinearLayout {
    val box = DimBox(this)
    box.orientation = LinearLayout.VERTICAL
    parent.addView(box, rowParams())
    val apply = { box.off = !on() }
    apply()
    fontPainters.add { apply() }
    return box
}

private fun tailOn() = RustBridge.settings.json.optBoolean("swipe_trail")
private fun traceOn() = RustBridge.settings.json.optString("trail_extra", "none") != "off"
private fun wordOn() = RustBridge.settings.json.optBoolean("swipe_glow")

/** Radky, ktere ohen nepouziva (ma vlastni barvy plamene): u nej se skryji. */
private fun AppearanceActivity.noFire(box: LinearLayout, build: (LinearLayout) -> Unit) {
    val rows = LinearLayout(this)
    rows.orientation = LinearLayout.VERTICAL
    box.addView(rows, rowParams())
    build(rows)
    val apply = { rows.visibility = if (RustBridge.settings.json.optString("trail_style") == "fire") View.GONE else View.VISIBLE }
    apply()
    fontPainters.add { apply() }
}

/** Swipe, ocas I: vzhled (i bez ocasu), sirka a barva. */
internal fun AppearanceActivity.buildTail1(box: LinearLayout) {
    val s = section(box, getString(R.string.swipe_tail_1))
    val values = listOf("none", "line", "dashed", "wavy", "pixel", "fire")
    val labels = listOf(getString(R.string.trail_style_none), getString(R.string.trail_style_line), getString(R.string.trail_style_dashed), getString(R.string.trail_style_wavy), getString(R.string.trail_style_pixel), getString(R.string.trail_style_fire))
    pickerRow(s, R.string.trail_style_label, values, labels, ONLY_TAIL,
        { if (tailOn()) RustBridge.settings.json.optString("trail_style") else "none" },
        { v -> if (v == "none") update("swipe_trail", false) else updateAll("swipe_trail" to true, "trail_style" to v) })
    val rest = dimmed(s, ::tailOn)
    sliderRow(rest, R.string.trail_width, "trail_width_dp", 1, 12, 1) { getString(R.string.unit_dp, it) }
    noFire(rest) { colorRow(it, R.string.trail_color, "trail_color", allowAuto = true) }
}

/** Swipe, ocas II: druha barva. */
internal fun AppearanceActivity.buildTail2(box: LinearLayout) {
    val s = section(box, getString(R.string.swipe_tail_2))
    noFire(dimmed(s, ::tailOn)) { colorRow(it, R.string.trail_color2, "trail_color2", allowAuto = true) }
}

/** Swipe, ocas III: delka. */
internal fun AppearanceActivity.buildTail3(box: LinearLayout) {
    val s = section(box, getString(R.string.swipe_tail_3))
    sliderRow(dimmed(s, ::tailOn), R.string.trail_length, "trail_length_percent", 30, 200, 1, 10) { getString(R.string.unit_percent, it) }
}

/** Swipe, stopa I: co delaji projete klavesy a jejich barva. */
internal fun AppearanceActivity.buildTrace1(box: LinearLayout) {
    val s = section(box, getString(R.string.swipe_trace_1))
    // Zdvih drzi trail_lift, ostatni vcetne vypnuti trail_extra.
    traceKindRow = pickerRow(s, R.string.trail_kind, listOf("off", "classic", "lift", "press", "wave", "domino", "draw"),
        listOf(getString(R.string.trail_kind_off), getString(R.string.trail_kind_classic), getString(R.string.trail_kind_lift), getString(R.string.trail_kind_press), getString(R.string.trail_kind_wave), getString(R.string.trail_kind_domino), getString(R.string.trail_kind_draw)),
        ONLY_TRACE,
        { val j = RustBridge.settings.json; val extra = j.optString("trail_extra", "none"); if (extra != "none") extra else if (j.optBoolean("trail_lift")) "lift" else "classic" },
        { if (it == "classic" || it == "lift") updateAll("trail_extra" to "none", "trail_lift" to (it == "lift")) else updateAll("trail_extra" to it, "trail_lift" to false) })
    effectNote(s, TRACE_NOTES) { val j = RustBridge.settings.json; val extra = j.optString("trail_extra", "none"); if (extra != "none") extra else if (j.optBoolean("trail_lift")) "lift" else "classic" }
    colorRow(dimmed(s, ::traceOn), R.string.trace_key_color, "trace_key_color", allowAuto = true)
}

/** Swipe, stopa II: obrys, znak a druha barva. */
internal fun AppearanceActivity.buildTrace2(box: LinearLayout) {
    val s = dimmed(section(box, getString(R.string.swipe_trace_2)), ::traceOn)
    colorRow(s, R.string.trace_outline_color, "trace_outline_color", allowAuto = true)
    colorRow(s, R.string.trace_text_color, "trace_text_color", allowAuto = true)
    // Kresleni ma jen jednu barvu stopy.
    val second = LinearLayout(this)
    second.orientation = LinearLayout.VERTICAL
    s.addView(second, rowParams())
    colorRow(second, R.string.trace_key_color2, "trace_key_color2", allowAuto = true)
    val applySecond = { second.visibility = if (RustBridge.settings.json.optString("trail_extra") == "draw") View.GONE else View.VISIBLE }
    applySecond()
    fontPainters.add { applySecond() }
}

/** Swipe, stopa III: druhe barvy obrysu a znaku. */
internal fun AppearanceActivity.buildTrace3(box: LinearLayout) {
    val s = dimmed(section(box, getString(R.string.swipe_trace_3)), ::traceOn)
    colorRow(s, R.string.trace_outline_color2, "trace_outline_color2", allowAuto = true)
    colorRow(s, R.string.trace_text_color2, "trace_text_color2", allowAuto = true)
}

/** Swipe, uspesne slovo I: animace a barva klavesy. */
internal fun AppearanceActivity.buildWord1(box: LinearLayout) {
    val s = section(box, getString(R.string.swipe_word_1))
    val values = listOf("none", "neon", "paint", "ghost", "flip", "pixel")
    val labels = listOf(getString(R.string.anim_none), getString(R.string.tap_effect_neon), getString(R.string.glow_style_paint), getString(R.string.glow_style_ghost), getString(R.string.glow_style_flip), getString(R.string.glow_style_pixel))
    wordKindRow = pickerRow(s, R.string.glow_style_label, values, labels, ONLY_WORD,
        { val j = RustBridge.settings.json; if (j.optBoolean("swipe_glow")) j.optString("glow_style") else "none" },
        { v -> if (v == "none") update("swipe_glow", false) else updateAll("swipe_glow" to true, "glow_style" to v) })
    effectNote(s, WORD_NOTES) { val j = RustBridge.settings.json; if (j.optBoolean("swipe_glow")) j.optString("glow_style") else "none" }
    val rest = dimmed(s, ::wordOn)
    colorRow(rest, R.string.glow_color, "glow_color", allowRainbow = extraOpen)
    hintText(rest, getString(R.string.glow_color_hint))
}

/** Swipe, uspesne slovo II: obrys, znak a druha barva. */
internal fun AppearanceActivity.buildWord2(box: LinearLayout) {
    val s = dimmed(section(box, getString(R.string.swipe_word_2)), ::wordOn)
    // Styl Text leti nad klavesnici: barvy znaku a obrysu klaves se ho netykaji.
    notWordText(s) {
        colorRow(it, R.string.outline_passed_color, "outline_passed_color", allowAuto = true)
        colorRow(it, R.string.passed_text_color, "passed_text_color", allowAuto = true)
    }
    colorRow(s, R.string.glow_color2, "glow_color2", allowAuto = true)
}

/** Swipe, uspesne slovo III: druhe barvy obrysu a znaku; u stylu Text misto nich pozice, kam slovo doleti. */
internal fun AppearanceActivity.buildWord3(box: LinearLayout) {
    val colors = LinearLayout(this)
    colors.orientation = LinearLayout.VERTICAL
    box.addView(colors, rowParams())
    val s = dimmed(section(colors, getString(R.string.swipe_word_3)), ::wordOn)
    colorRow(s, R.string.outline_passed_color2, "outline_passed_color2", allowAuto = true)
    colorRow(s, R.string.passed_text_color2, "passed_text_color2", allowAuto = true)
    val place = LinearLayout(this)
    place.orientation = LinearLayout.VERTICAL
    box.addView(place, rowParams())
    val p = dimmed(section(place, getString(R.string.swipe_word_place)), ::wordOn)
    hintText(p, getString(R.string.word_adjust_hint))
    buttonRow(p, getString(R.string.word_adjust), accent) { adjustWordPlace() }
    val apply = {
        colors.visibility = if (wordText()) View.GONE else View.VISIBLE
        place.visibility = if (wordText()) View.VISIBLE else View.GONE
    }
    apply()
    fontPainters.add { apply() }
}

private fun wordText() = RustBridge.settings.json.optString("glow_style") == "ghost"

/** Radky, ktere styl Text nepouziva: u nej se skryji. */
private fun AppearanceActivity.notWordText(box: LinearLayout, build: (LinearLayout) -> Unit) {
    val rows = LinearLayout(this)
    rows.orientation = LinearLayout.VERTICAL
    box.addView(rows, rowParams())
    build(rows)
    val apply = { rows.visibility = if (wordText()) View.GONE else View.VISIBLE }
    apply()
    fontPainters.add { apply() }
}

/** Konfigurace klavesnice: klik + podrzeni = uprava pismenka / makra. */
internal fun AppearanceActivity.buildCatKeys(box: LinearLayout) {
    val modes = listOf(MODE_LETTERS to R.string.layout_mode_letters, MODE_SYMBOLS to R.string.layout_mode_symbols, MODE_SYMBOLS2 to R.string.layout_mode_symbols2)
    hintText(box, getString(R.string.cat_keys_intro))
    val row = LinearLayout(this)
    for ((i, m) in modes.withIndex()) {
        val p = label(getString(m.second), 14f); p.gravity = Gravity.CENTER; p.setPadding(dp(4f), dp(10f), dp(4f), dp(10f))
        p.setOnClickListener { if (adjusting) return@setOnClickListener; currentBubble?.hide(immediate = true); shownMode = m.first; preview.setMode(m.first); paintPills() }
        pills.add(p); val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f); if (i > 0) lp.leftMargin = dp(6f); row.addView(p, lp)
    }
    val rlp = rowParams(); rlp.topMargin = dp(10f); rlp.bottomMargin = dp(6f); box.addView(row, rlp)
    buttonRow(box, getString(R.string.layout_reset), danger) { confirmDanger(getString(R.string.layout_reset_confirm), getString(R.string.layout_reset_do)) { cancelSwap(); writeMaps(LinkedHashMap(), LinkedHashMap(), resetSwaps = true, clearMacros = true) } }
    // Radek se stavem se ukazuje jen behem prohazovani.
    statusView = label("", 14f, dim).also { it.setPadding(0, dp(10f), 0, dp(6f)); box.addView(it, rowParams()) }
    cancelSwapView = buttonRow(box, getString(R.string.layout_swap_cancel), accent) { cancelSwap() }
    updateStatus()
}

/** Waiting jako posledni kategorie (IV), porad zamcena: obrys znaku (ano / ne, barva) a zacatek prechodu druhych barev. */
internal fun AppearanceActivity.buildCatWaiting(box: LinearLayout) {
    val modeValues = listOf("grad", "next")
    val modeLabels = listOf(getString(R.string.color2_grad), getString(R.string.color2_next))
    val dirValues = listOf("top", "bottom", "left", "right")
    val dirLabels = listOf(getString(R.string.grad_top), getString(R.string.grad_bottom), getString(R.string.grad_left), getString(R.string.grad_right))
    // Prechod: nahore se rozbalenim vybere stav (zaklad, po klepnuti, na stope, uspesne slovo), pod nim jsou jeho volby.
    var s = section(box, getString(R.string.sec_waiting_gradient))
    stateDropdown(s, R.string.waiting_state_label) { state, col ->
        val mode = listOf("color2_rest", "color2_tap", "color2_swipe", "color2_done")[state]
        choiceRow(col, R.string.sec_waiting_color2, mode, modeValues, modeLabels)
        col.addView(label(getString(R.string.sec_waiting_second), 14f, dim).also { it.setPadding(0, dp(8f), 0, dp(2f)) }, rowParams())
        val rows = when (state) {
            0 -> listOf(R.string.grad_part_bg to "bg_grad_dir", R.string.grad_part_key to "key_grad_dir", R.string.grad_part_text to "text_grad_dir", R.string.grad_part_outline to "outline_grad_dir")
            1 -> listOf(R.string.grad_part_key to "tap_key_grad_dir", R.string.grad_part_text to "tap_text_grad_dir", R.string.grad_part_outline to "tap_outline_grad_dir")
            2 -> listOf(R.string.grad_part_key to "trace_key_grad_dir", R.string.grad_part_text to "trace_text_grad_dir", R.string.grad_part_outline to "trace_outline_grad_dir")
            else -> listOf(R.string.grad_part_key to "done_key_grad_dir", R.string.grad_part_text to "done_text_grad_dir", R.string.grad_part_outline to "done_outline_grad_dir")
        }
        for ((label, key) in rows) choiceRow(col, label, key, dirValues, dirLabels)
    }
    // Obrys: barva obrysu znaku a cisel v kazdem stavu.
    s = section(box, getString(R.string.sec_waiting_outline))
    stateDropdown(s, R.string.waiting_state_label) { state, col ->
        when (state) {
            0 -> {
                switchRow(col, R.string.waiting_char_outline, "char_outline", hintRes = R.string.waiting_char_outline_hint)
                colorRow(col, R.string.waiting_char_outline_color, "char_outline_color", allowAuto = true)
                switchRow(col, R.string.waiting_digit_outline, "digit_char_outline", hintRes = R.string.waiting_digit_outline_hint)
                colorRow(col, R.string.waiting_digit_outline_color, "digit_char_outline_color", allowAuto = true)
            }
            else -> {
                val keys = listOf("", "tap", "trace", "passed")[state]
                colorRow(col, R.string.waiting_char_outline_color, "${keys}_char_outline_color", allowAuto = true, allowRainbow = false)
                // Cisla maji vlastni barvu jen po klepnuti: na stope a u uspesneho slova se nepouzivaji.
                if (state == 1) colorRow(col, R.string.waiting_digit_outline_color, "tap_digit_char_outline_color", allowAuto = true, allowRainbow = false)
            }
        }
    }
    // Barva napovedy ve stejnych ctyrech stavech.
    s = section(box, getString(R.string.sec_waiting_hint))
    stateDropdown(s, R.string.waiting_state_label) { state, col ->
        val key = listOf("hint_color", "tap_hint_color", "trace_hint_color", "passed_hint_color")[state]
        colorRow(col, R.string.hint_color, key, allowAuto = true)
    }
}

/**
 * Vyber stavu (zaklad, po klepnuti, na stope, uspesne slovo): radek ukazuje vybrany stav, klepnutim se rozvine seznam;
 * pod nim je obsah vybraneho stavu (`build` ho sklada pro vsechny ctyri stavy hned, prepina se jen viditelnost).
 */
internal fun AppearanceActivity.stateDropdown(box: LinearLayout, labelRes: Int, build: (Int, LinearLayout) -> Unit) {
    val names = intArrayOf(R.string.waiting_state_rest, R.string.waiting_state_tap, R.string.waiting_state_trace, R.string.waiting_state_done)
    var chosen = 0
    val col = LinearLayout(this)
    col.orientation = LinearLayout.VERTICAL
    val head = LinearLayout(this)
    head.gravity = Gravity.CENTER_VERTICAL
    head.minimumHeight = dp(52f)
    head.addView(label(getString(labelRes)), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    val shown = label("", 16f, accent)
    head.addView(shown)
    val arrow = label("\u203A", 24f, dim)
    arrow.setPadding(dp(10f), 0, dp(4f), 0)
    head.addView(arrow)
    col.addView(head, rowParams())
    val list = LinearLayout(this)
    list.orientation = LinearLayout.VERTICAL
    list.visibility = View.GONE
    col.addView(list, rowParams())
    val contents = ArrayList<LinearLayout>()
    for (i in names.indices) {
        val c = LinearLayout(this)
        c.orientation = LinearLayout.VERTICAL
        build(i, c)
        contents.add(c)
        col.addView(c, rowParams())
    }
    val items = ArrayList<TextView>()
    fun paint() {
        shown.text = getString(names[chosen])
        shown.setTextColor(accent)
        val onA = if (Theme.luminance(accent) > 0.55f) 0xFF111113.toInt() else 0xFFFFFFFF.toInt()
        for ((i, it) in items.withIndex()) {
            it.background = if (i == chosen) selectedPill(accent, dp(12f).toFloat()) else rounded(field, dp(12f).toFloat())
            it.setTextColor(if (i == chosen) onA else text)
        }
        for ((i, c) in contents.withIndex()) c.visibility = if (i == chosen) View.VISIBLE else View.GONE
    }
    for (i in names.indices) {
        val item = label(getString(names[i]), 15f)
        item.gravity = Gravity.CENTER_VERTICAL
        item.minHeight = dp(46f)
        item.setPadding(dp(14f), dp(6f), dp(10f), dp(6f))
        item.setOnClickListener {
            keepInPlace(head) {
                chosen = i
                list.visibility = View.GONE
                arrow.text = "\u203A"
                paint()
            }
        }
        items.add(item)
        val lp = rowParams()
        lp.topMargin = dp(6f)
        list.addView(item, lp)
    }
    head.setOnClickListener {
        val open = list.visibility != View.VISIBLE
        keepInPlace(head) {
            list.visibility = if (open) View.VISIBLE else View.GONE
            arrow.text = if (open) "\u2304" else "\u203A"
        }
    }
    box.addView(col, rowParams())
    paint()
    fontPainters.add { paint() }
}

/** Tlacitko s popiskem, ktere zapne nastavovani polohy (znaku nebo napovedy) nad klavesnici. */
internal fun AppearanceActivity.adjustRow(box: LinearLayout, labelRes: Int, buttonRes: Int, forLabel: Boolean): TextView {
    val col = LinearLayout(this)
    col.orientation = LinearLayout.VERTICAL
    col.addView(label(getString(labelRes), 14f, dim).also { it.setPadding(0, dp(10f), 0, dp(2f)) }, rowParams())
    val button = buttonView(getString(buttonRes), accent) { if (adjusting) finishAdjust() else startAdjust(forLabel) }
    val lp = rowParams()
    lp.topMargin = dp(5f)
    lp.bottomMargin = dp(5f)
    col.addView(button, lp)
    box.addView(col, rowParams())
    return button
}

/** Popisy voleb: pod vyberem je vzdy jen popis te, ktera je prave zvolena. */
private val TRACE_NOTES = mapOf("off" to R.string.fx_trace_off, "classic" to R.string.fx_trace_classic, "lift" to R.string.fx_trace_lift, "press" to R.string.fx_trace_press, "wave" to R.string.fx_trace_wave, "domino" to R.string.fx_trace_domino, "draw" to R.string.fx_trace_draw)
private val WORD_NOTES = mapOf("none" to R.string.fx_word_none, "neon" to R.string.fx_word_neon, "paint" to R.string.fx_word_paint, "ghost" to R.string.fx_word_ghost, "flip" to R.string.fx_word_flip, "pixel" to R.string.fx_word_pixel)
private val TAP_NOTES = mapOf("none" to R.string.fx_tap_none, "neon" to R.string.fx_tap_neon, "glitch" to R.string.fx_tap_glitch, "paint" to R.string.fx_tap_paint, "ghost" to R.string.fx_tap_ghost, "orbit" to R.string.fx_tap_orbit, "pop" to R.string.fx_tap_pop, "cut" to R.string.fx_tap_cut, "plasma" to R.string.fx_tap_plasma)

private fun AppearanceActivity.effectNote(box: LinearLayout, notes: Map<String, Int>, current: () -> String) {
    val note = label("", 13f, dim)
    note.setLineSpacing(0f, 1.15f)
    note.setPadding(0, dp(4f), 0, dp(8f))
    box.addView(note, rowParams())
    val apply = {
        val res = notes[current()]
        note.visibility = if (res == null) View.GONE else View.VISIBLE
        if (res != null) note.setText(res)
    }
    apply()
    fontPainters.add { apply() }
}
