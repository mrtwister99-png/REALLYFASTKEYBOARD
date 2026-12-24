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

/** Styly: hotove styly, motiv, automaticke ukladani, sdileni a galerie. */
internal fun AppearanceActivity.buildStyles(box: LinearLayout) {
    presetRow(cardBox(box))
    val s = cardBox(box).also { (it.layoutParams as LinearLayout.LayoutParams).topMargin = dp(16f) }
    choiceRow(s, R.string.theme_label, "theme", listOf("dark", "light", "oled_black", "custom"),
        listOf(getString(R.string.theme_dark), getString(R.string.theme_light), getString(R.string.theme_oled), getString(R.string.theme_custom)))
    switchRow(s, R.string.autosave_style, "autosave_style", hintRes = R.string.autosave_style_hint)
    val share = section(box, getString(R.string.share_menu_title))
    buttonRow(share, getString(R.string.share_design), accent) { shareDesign() }
    buttonRow(share, getString(R.string.gallery_open), accent) { openGallery() }
}

/** Tvar: rozmery, mezery a tloustka, poloha znaku a radku, stin, obrys a pismo. */
internal fun AppearanceActivity.buildShape(box: LinearLayout) {
    buildLayoutDims(box)
    buildLayoutPos(box)
    val s = cardBox(box).also { (it.layoutParams as LinearLayout.LayoutParams).topMargin = dp(16f) }
    fontRow(s, R.string.key_font_label)
    // Stin kopiruje klavesu, proto k zapnuti potrebuje vybranou barvu obrysu.
    switchRow(s, R.string.key_shadow, "key_shadow", hintRes = R.string.key_shadow_hint,
        blockedMessage = { if (RustBridge.settings.json.optString("outline_color").isEmpty()) R.string.key_shadow_needs_outline else 0 })
    switchRow(s, R.string.special_outline, "special_outline", hintRes = R.string.special_outline_hint)
    buildLayoutBottom(box)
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

/** Barvy podle stavu: nahore se vybere stav, pod nim jsou jen barvy, ktere jsou v nem videt. */
internal fun AppearanceActivity.buildColorStates(box: LinearLayout) {
    hintText(box, getString(R.string.colors_intro))
    val names = intArrayOf(R.string.waiting_state_rest, R.string.waiting_state_tap, R.string.waiting_state_trace, R.string.waiting_state_done)
    val row = LinearLayout(this)
    val pills = ArrayList<TextView>()
    val pages = ArrayList<LinearLayout>()
    var chosen = 0
    fun paint() {
        for ((i, p) in pills.withIndex()) paintTabPill(p, i == chosen)
        for ((i, page) in pages.withIndex()) page.visibility = if (i == chosen) View.VISIBLE else View.GONE
    }
    for ((i, res) in names.withIndex()) {
        val p = tabPill(getString(res))
        p.textSize = 13f
        p.maxLines = 2
        p.setPadding(dp(4f), 0, dp(4f), 0)
        p.setOnClickListener {
            chosen = i
            paint()
        }
        pills.add(p)
        val lp = LinearLayout.LayoutParams(0, dp(46f), 1f)
        if (i > 0) lp.leftMargin = dp(6f)
        row.addView(p, lp)
    }
    box.addView(row, rowParams())
    for (i in names.indices) {
        val page = LinearLayout(this)
        page.orientation = LinearLayout.VERTICAL
        when (i) {
            0 -> buildRestColors(page)
            1 -> buildTapColors(page)
            2 -> buildTraceColors(page)
            else -> buildDoneColors(page)
        }
        pages.add(page)
        box.addView(page, rowParams())
    }
    fontPainters.add { paint() }
    paint()
}

private fun AppearanceActivity.buildRestColors(box: LinearLayout) {
    var s = section(box, getString(R.string.colors_main))
    colorRow(s, R.string.custom_background, "custom_background")
    colorRow(s, R.string.custom_key, "custom_key", allowAuto = true)
    colorRow(s, R.string.custom_text, "custom_text")
    colorRow(s, R.string.accent_color, "accent_color")
    colorRow(s, R.string.outline_color, "outline_color", allowAuto = true)
    sliderRow(s, R.string.outline_width, "outline_width_dp", 1, 6, 1) { getString(R.string.unit_dp, it) }
    colorRow(s, R.string.hint_color, "hint_color", allowAuto = true)
    colorRow(s, R.string.popup_color, "popup_color", allowAuto = true)
    colorRow(s, R.string.alts_color, "alts_color", allowAuto = true)
    s = section(box, getString(R.string.colors_digits))
    colorRow(s, R.string.digit_text_color, "digit_text_color", allowAuto = true)
    colorRow(s, R.string.digit_key_color, "digit_key_color", allowAuto = true)
    colorRow(s, R.string.digit_outline_color, "digit_outline_color", allowAuto = true)
    s = section(box, getString(R.string.colors_second))
    colorRow(s, R.string.background_color2, "background_color2", allowAuto = true, allowRainbow = true)
    colorRow(s, R.string.key_color2, "key_color2", allowAuto = true, allowRainbow = true)
    colorRow(s, R.string.text_color2, "text_color2", allowAuto = true, allowRainbow = true)
    colorRow(s, R.string.outline_color2, "outline_color2", allowAuto = true, allowRainbow = true)
    colorRow(s, R.string.digit_text_color2, "digit_text_color2", allowAuto = true, allowRainbow = true)
    colorRow(s, R.string.digit_key_color2, "digit_key_color2", allowAuto = true, allowRainbow = true)
    colorRow(s, R.string.digit_outline_color2, "digit_outline_color2", allowAuto = true, allowRainbow = true)
}

/** Obal pro radek, ktery se ukazuje jen nekdy. */
private fun AppearanceActivity.shownWhen(parent: LinearLayout, on: () -> Boolean, build: (LinearLayout) -> Unit) {
    val rows = LinearLayout(this)
    rows.orientation = LinearLayout.VERTICAL
    parent.addView(rows, rowParams())
    build(rows)
    val apply = { rows.visibility = if (on()) View.VISIBLE else View.GONE }
    apply()
    fontPainters.add { apply() }
}

/** Zapnuty efekt po klepnuti, nebo "" kdyz je vypnuty. */
private fun tapEffect(): String = RustBridge.settings.json.let { if (it.optBoolean("key_glow")) it.optString("tap_effect") else "" }

private fun AppearanceActivity.buildTapColors(box: LinearLayout) {
    var s = section(box, getString(R.string.colors_main))
    // Barvu efektu nema efekt Barvy (ma vlastni vzorky v Efektech) ani Rez.
    shownWhen(s, { tapEffect().let { it.isNotEmpty() && it != "paint" && it != "cut" } }) { colorRow(it, R.string.neon_color, "neon_color") }
    shownWhen(s, { tapEffect().isEmpty() }) { colorRow(it, R.string.tap_plain_color, "tap_key_color", allowAuto = true) }
    colorRow(s, R.string.tap_text_color, "tap_text_color", allowAuto = true)
    colorRow(s, R.string.outline_tap_color, "outline_tap_color", allowAuto = true)
    s = section(box, getString(R.string.colors_second))
    shownWhen(s, { tapEffect().let { it != "cut" && it != "paint" } }) { colorRow(it, R.string.tap_key_color2, "neon_color2", allowAuto = true, allowRainbow = true) }
    colorRow(s, R.string.tap_text_color2, "tap_text_color2", allowAuto = true)
    colorRow(s, R.string.outline_tap_color2, "outline_tap_color2", allowAuto = true)
}

private fun AppearanceActivity.buildTraceColors(box: LinearLayout) {
    var s = section(box, getString(R.string.swipe_part_trace))
    val trace = dimmed(s, ::traceOn)
    colorRow(trace, R.string.trace_key_color, "trace_key_color", allowAuto = true)
    colorRow(trace, R.string.trace_outline_color, "trace_outline_color", allowAuto = true)
    colorRow(trace, R.string.trace_text_color, "trace_text_color", allowAuto = true)
    // Kresleni ma jen jednu barvu stopy.
    shownWhen(trace, { RustBridge.settings.json.optString("trail_extra") != "draw" }) { colorRow(it, R.string.trace_key_color2, "trace_key_color2", allowAuto = true) }
    colorRow(trace, R.string.trace_outline_color2, "trace_outline_color2", allowAuto = true)
    colorRow(trace, R.string.trace_text_color2, "trace_text_color2", allowAuto = true)
    s = section(box, getString(R.string.swipe_part_tail))
    noFire(dimmed(s, ::tailOn)) {
        colorRow(it, R.string.trail_color, "trail_color", allowAuto = true)
        colorRow(it, R.string.trail_color2, "trail_color2", allowAuto = true)
    }
}

private fun AppearanceActivity.buildDoneColors(box: LinearLayout) {
    val s = dimmed(section(box, getString(R.string.swipe_part_word)), ::wordOn)
    colorRow(s, R.string.glow_color, "glow_color", allowRainbow = extraOpen)
    hintText(s, getString(R.string.glow_color_hint))
    colorRow(s, R.string.glow_color2, "glow_color2", allowAuto = true)
    // Styl Text leti nad klavesnici: barvy znaku a obrysu klaves se ho netykaji.
    notWordText(s) {
        colorRow(it, R.string.outline_passed_color, "outline_passed_color", allowAuto = true)
        colorRow(it, R.string.passed_text_color, "passed_text_color", allowAuto = true)
        colorRow(it, R.string.outline_passed_color2, "outline_passed_color2", allowAuto = true)
        colorRow(it, R.string.passed_text_color2, "passed_text_color2", allowAuto = true)
    }
}

internal fun AppearanceActivity.tapEffects(): Pair<List<String>, List<String>> = Pair(
    listOf("none", "neon", "glitch", "paint", "ghost", "orbit", "pop", "cut", "plasma"),
    listOf(getString(R.string.effect_none), getString(R.string.tap_effect_neon), getString(R.string.tap_effect_glitch), getString(R.string.tap_effect_paint), getString(R.string.tap_effect_ghost), getString(R.string.tap_effect_orbit), getString(R.string.tap_effect_pop), getString(R.string.glow_style_cut), getString(R.string.tap_effect_plasma)),
)

/** Mrizka dlazdic (tri vedle sebe): ukazkovy znak nebo slovo a pod nim nazev; vybrana ma obrys v barve akcentu. */
private fun AppearanceActivity.tileGrid(
    box: LinearLayout, values: List<String>, labels: List<String>, sample: String,
    sampleColor: () -> Int, current: () -> String, onPick: (String) -> Unit,
) {
    val tiles = ArrayList<LinearLayout>()
    val samples = ArrayList<TextView>()
    var row = LinearLayout(this)
    for (i in values.indices) {
        if (i % 3 == 0) {
            row = LinearLayout(this)
            box.addView(row, rowParams().also { it.topMargin = dp(8f) })
        }
        val tile = LinearLayout(this)
        tile.orientation = LinearLayout.VERTICAL
        tile.gravity = Gravity.CENTER_HORIZONTAL
        tile.setPadding(dp(4f), dp(10f), dp(4f), dp(10f))
        val big = label(sample, 19f)
        big.gravity = Gravity.CENTER
        big.typeface = android.graphics.Typeface.DEFAULT_BOLD
        tile.addView(big)
        val name = label(labels[i], 12f, dim)
        name.gravity = Gravity.CENTER
        name.minLines = 2
        tile.addView(name)
        tile.contentDescription = labels[i]
        tile.setOnClickListener { onPick(values[i]) }
        tiles.add(tile)
        samples.add(big)
        val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        if (i % 3 > 0) lp.leftMargin = dp(8f)
        row.addView(tile, lp)
    }
    // Neuplny posledni radek: prazdna mista, at maji dlazdice stejnou sirku.
    for (i in values.size % 3 until 3) {
        if (values.size % 3 == 0) break
        row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f).also { it.leftMargin = dp(8f) })
    }
    val paint = {
        val cur = current()
        for ((i, t) in tiles.withIndex()) {
            val on = values[i] == cur
            t.background = rounded(card, dp(16f).toFloat()).apply { if (on) setStroke(dp(2f), accent) }
            t.isSelected = on
            samples[i].setTextColor(if (i == 0) dim else sampleColor())
        }
    }
    paint()
    fontPainters.add { paint() }
}

/** Efekt po klepnuti: dlazdice efektu a u efektu Barvy jeho vzorky. */
internal fun AppearanceActivity.buildTapFx(box: LinearLayout) {
    val (values, labels) = tapEffects()
    val current = { tapEffect().ifEmpty { "none" } }
    tileGrid(box, values, labels, "a", { Theme.parse(RustBridge.settings.json.optString("neon_color"), accent) }, current) { v ->
        if (v == "none") update("key_glow", false) else updateAll("key_glow" to true, "tap_effect" to v)
    }
    effectNote(box, TAP_NOTES, current)
    val paintOn = { tapEffect() == "paint" }
    shownWhen(box, paintOn) { rows ->
        val s = cardBox(rows)
        colorDotsRow(s, listOf(R.string.paint_color1 to "paint_color1", R.string.paint_color2 to "paint_color2", R.string.paint_color3 to "paint_color3")) { true }
        switchRow(s, R.string.paint_more, "paint_more", hintRes = R.string.paint_more_hint)
        colorDotsRow(s, listOf(R.string.paint_color4 to "paint_color4", R.string.paint_color5 to "paint_color5", R.string.paint_color6 to "paint_color6")) {
            RustBridge.settings.json.optBoolean("paint_more")
        }
    }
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

/** Ocas za prstem: vzhled (i bez ocasu), sirka a delka. */
internal fun AppearanceActivity.buildTail(box: LinearLayout) {
    val s = section(box, getString(R.string.swipe_tail_1))
    val values = listOf("none", "line", "dashed", "wavy", "pixel", "fire")
    val labels = listOf(getString(R.string.trail_style_none), getString(R.string.trail_style_line), getString(R.string.trail_style_dashed), getString(R.string.trail_style_wavy), getString(R.string.trail_style_pixel), getString(R.string.trail_style_fire))
    pickerRow(s, R.string.trail_style_label, values, labels, ONLY_TAIL,
        { if (tailOn()) RustBridge.settings.json.optString("trail_style") else "none" },
        { v -> if (v == "none") update("swipe_trail", false) else updateAll("swipe_trail" to true, "trail_style" to v) })
    val rest = dimmed(s, ::tailOn)
    sliderRow(rest, R.string.trail_width, "trail_width_dp", 1, 12, 1) { getString(R.string.unit_dp, it) }
    sliderRow(rest, R.string.trail_length, "trail_length_percent", 30, 200, 1, 10) { getString(R.string.unit_percent, it) }
}

/** Stopa: co delaji projete klavesy. */
internal fun AppearanceActivity.buildTrace(box: LinearLayout) {
    val s = section(box, getString(R.string.swipe_trace_1))
    // Zdvih drzi trail_lift, ostatni vcetne vypnuti trail_extra.
    val current = { val j = RustBridge.settings.json; val extra = j.optString("trail_extra", "none"); if (extra != "none") extra else if (j.optBoolean("trail_lift")) "lift" else "classic" }
    pickerRow(s, R.string.trail_kind, listOf("off", "classic", "lift", "press", "wave", "domino", "draw"),
        listOf(getString(R.string.trail_kind_off), getString(R.string.trail_kind_classic), getString(R.string.trail_kind_lift), getString(R.string.trail_kind_press), getString(R.string.trail_kind_wave), getString(R.string.trail_kind_domino), getString(R.string.trail_kind_draw)),
        ONLY_TRACE, current,
        { if (it == "classic" || it == "lift") updateAll("trail_extra" to "none", "trail_lift" to (it == "lift")) else updateAll("trail_extra" to it, "trail_lift" to false) })
    effectNote(s, TRACE_NOTES, current)
}

/** Uspesne slovo: dlazdice nasich animaci (ukazka bezi v nahledu) a u stylu Text misto, kam slovo doleti. */
internal fun AppearanceActivity.buildWord(box: LinearLayout) {
    val values = listOf("none", "neon", "paint", "ghost", "flip", "pixel")
    val labels = listOf(getString(R.string.anim_none), getString(R.string.tap_effect_neon), getString(R.string.glow_style_paint), getString(R.string.glow_style_ghost), getString(R.string.glow_style_flip), getString(R.string.glow_style_pixel))
    val current = { val j = RustBridge.settings.json; if (j.optBoolean("swipe_glow")) j.optString("glow_style") else "none" }
    tileGrid(box, values, labels, getString(R.string.preview_word), { Theme.parse(RustBridge.settings.json.optString("glow_color"), accent) }, current) { v ->
        if (v == "none") update("swipe_glow", false) else updateAll("swipe_glow" to true, "glow_style" to v)
    }
    effectNote(box, WORD_NOTES, current)
    shownWhen(box, { wordText() && wordOn() }) { rows ->
        val p = section(rows, getString(R.string.swipe_word_place))
        hintText(p, getString(R.string.word_adjust_hint))
        buttonRow(p, getString(R.string.word_adjust), accent) { adjustWordPlace() }
    }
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
