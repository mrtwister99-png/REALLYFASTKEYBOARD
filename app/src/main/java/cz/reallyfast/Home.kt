package cz.reallyfast

import android.content.Context
import android.content.Intent
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

// Uvodni rozcestnik nastaveni: profily, hledani, caste prepinace a ctyri oblasti.

/** Kam vede polozka hledani: rozcestnik a jeho zalozka. */
private class Found(val label: Int, val keys: String, val target: Class<*>, val hub: Int, val tab: Int, val part: Int = 0)

private val TYPING = SwipeActivity::class.java
private val LOOK = AppearanceActivity::class.java
private val TOOLS = ToolsActivity::class.java
private val PRIVACY = PrivacyActivity::class.java
private const val LOOK_KEYS = 5

/** Klicova slova jsou bez diakritiky; nazev radku se prohledava take (v jazyce aplikace). */
private val INDEX = listOf(
    Found(R.string.auto_replace, "autokorekce opravy preklepy correct", TYPING, R.string.hub_typing, 0),
    Found(R.string.auto_diacritics, "diakritika hacky carky mezernik accents", TYPING, R.string.hub_typing, 0),
    Found(R.string.predictions, "predikce navrhy slova suggestions", TYPING, R.string.hub_typing, 0),
    Found(R.string.auto_capitalize, "velka pismena caps", TYPING, R.string.hub_typing, 0),
    Found(R.string.learn_from_typing, "uceni slovnik learn", TYPING, R.string.hub_typing, 0),
    Found(R.string.tap_adapt, "klepani prizpusobeni dlouhy stisk", TYPING, R.string.hub_typing, 0),
    Found(R.string.swipe_enabled, "swipe tah citlivost pocitadlo", TYPING, R.string.hub_typing, 1),
    Found(R.string.swipe_log, "zaznam tahu log export", TYPING, R.string.hub_typing, 1),
    Found(R.string.gesture_space_cursor, "gesta kurzor mezernik mazani caps svih pinch gesture", TYPING, R.string.hub_typing, 2),
    Found(R.string.erase_axis_title, "natahovaci mazani erase", TYPING, R.string.hub_typing, 2),
    Found(R.string.sec_fan, "vejir znaku fan", TYPING, R.string.hub_typing, 2),
    Found(R.string.language, "jazyk cestina anglictina language", TYPING, R.string.hub_typing, 3),
    Found(R.string.layout, "rozlozeni qwertz qwerty cislice radek cisel oddelovac tlacitko maker", TYPING, R.string.hub_typing, 3),
    Found(R.string.styles, "styly profily motiv tmavy svetly oled nahodny sdileni galerie qr", LOOK, R.string.hub_look, 0),
    Found(R.string.key_height, "tvar vyska sirka zaobleni mezery velikost pismo font tloustka stin obrys poloha shape", LOOK, R.string.hub_look, 1),
    Found(R.string.custom_background, "barva barvy hex duha prechod gradient pozadi color", LOOK, R.string.hub_look, 2),
    Found(R.string.tap_effect_label, "efekt neon glitch plazma vybuch klepnuti effect", LOOK, R.string.hub_look, 3),
    Found(R.string.trail_style_label, "ocas stopa cara ohen tah tail trail", LOOK, R.string.hub_look, 4),
    Found(R.string.glow_style_label, "uspesne slovo animace pixelious word", LOOK, R.string.hub_look, 4, part = 2),
    Found(R.string.keys_open, "premapovani klaves znaky podrzeni makro prohozeni enter shift", LOOK, R.string.hub_look, LOOK_KEYS),
    Found(R.string.clipboard_enabled, "schranka kopirovani historie clipboard", TOOLS, R.string.hub_tools, 0),
    Found(R.string.dictionary_open, "slovnik slova export import dictionary", TOOLS, R.string.hub_tools, 1),
    Found(R.string.macros_open, "makra prikaz email emoji macro", TOOLS, R.string.hub_tools, 2),
    Found(R.string.voice_open, "diktovani mikrofon hlas offline povely voice", TOOLS, R.string.hub_tools, 3),
    Found(R.string.privacy_ghost_title, "ghost soukromi privacy hesla", PRIVACY, R.string.hub_privacy, 0),
    Found(R.string.backup_open, "zaloha obnova heslo soubor backup", PRIVACY, R.string.hub_privacy, 1),
    Found(R.string.vibration, "vibrace zvuk klaves sound", PRIVACY, R.string.hub_privacy, 2),
    Found(R.string.sec_setup, "aktivace o aplikaci licence zdrojovy kod jazyk about", PRIVACY, R.string.hub_privacy, 3),
)

/** Mala pismena bez diakritiky. */
private fun plain(s: String): String =
    java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }.lowercase()

/** Otevre rozcestnik na zalozce `tab`; u Vzhledu je to cislo obsahu (3 = efekt po klepnuti, 4 = pri tahu). */
private fun SettingsActivity.open(target: Class<*>, tab: Int, part: Int) {
    startActivity(Intent(this, target).putExtra(EXTRA_TAB, tab).putExtra(AppearanceActivity.EXTRA_PART, part))
}

private fun SettingsActivity.openLook(key: String, value: Any) {
    val i = Intent(this, AppearanceActivity::class.java)
    if (value is Int) i.putExtra(key, value) else i.putExtra(key, value.toString())
    startActivity(i)
}

internal fun SettingsActivity.buildHome(container: LinearLayout) {
    buildProfiles(container)
    buildSearch(container)
    buildQuick(container)
    buildHubs(container)
    val box = cardBox(container).also { (it.layoutParams as LinearLayout.LayoutParams).topMargin = dp(16f) }
    galleryRow(box)
}

private fun SettingsActivity.heading(parent: LinearLayout, res: Int) {
    val t = label(getString(res).uppercase(), 12f, dim)
    t.letterSpacing = 0.08f
    val lp = rowParams()
    lp.topMargin = dp(22f)
    lp.bottomMargin = dp(8f)
    lp.leftMargin = dp(6f)
    parent.addView(t, lp)
}

/** Profily 1-5 jako male klavesnice a pod nimi Nahodny styl a Sdilet. */
private fun SettingsActivity.buildProfiles(container: LinearLayout) {
    val row = LinearLayout(this)
    container.addView(row, rowParams().also { it.topMargin = dp(16f) })
    paintProfiles = {
        row.removeAllViews()
        val prefs = getSharedPreferences(AppearanceActivity.UI_PREFS, Context.MODE_PRIVATE)
        val chosen = prefs.getInt(AppearanceActivity.KEY_CHOSEN_SLOT, 0)
        for (i in 0 until AppearanceActivity.STYLE_SLOTS) {
            val look = slotJson(i)?.let { Settings(it) } ?: continue
            val col = LinearLayout(this)
            col.orientation = LinearLayout.VERTICAL
            col.gravity = Gravity.CENTER_HORIZONTAL
            val tile = PresetTile(this, Theme.from(look), look.keyFill)
            tile.selectedStyle = i == chosen
            tile.isClickable = false
            col.addView(tile, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(50f)))
            col.addView(label((i + 1).toString(), 12f, if (i == chosen) accent else dim).also { it.gravity = Gravity.CENTER })
            col.contentDescription = getString(R.string.style_slot_n, i + 1)
            col.setOnClickListener { openLook(AppearanceActivity.EXTRA_SLOT, i) }
            val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            if (i > 0) lp.leftMargin = dp(6f)
            row.addView(col, lp)
        }
    }
    paintProfiles?.invoke()
    val actions = LinearLayout(this)
    val random = buttonView(getString(R.string.style_random), text) { openLook(AppearanceActivity.EXTRA_ACTION, AppearanceActivity.ACTION_RANDOM) }
    val share = buttonView(getString(R.string.share_design), text) { openLook(AppearanceActivity.EXTRA_ACTION, AppearanceActivity.ACTION_SHARE) }
    actions.addView(random, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    actions.addView(share, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).also { it.leftMargin = dp(8f) })
    container.addView(actions, rowParams().also { it.topMargin = dp(8f) })
}

/** Hledani nastaveni: vysledek otevre rozcestnik rovnou na spravne zalozce. */
private fun SettingsActivity.buildSearch(container: LinearLayout) {
    val field = EditText(this)
    field.hint = getString(R.string.home_search)
    field.setHintTextColor(dim)
    field.setTextColor(text)
    field.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
    field.isSingleLine = true
    field.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
    field.background = rounded(card, dp(20f).toFloat())
    field.setPadding(dp(18f), dp(14f), dp(18f), dp(14f))
    container.addView(field, rowParams().also { it.topMargin = dp(16f) })
    val results = LinearLayout(this)
    results.orientation = LinearLayout.VERTICAL
    container.addView(results, rowParams())
    field.addTextChangedListener(object : android.text.TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
        override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
        override fun afterTextChanged(e: android.text.Editable?) {
            results.removeAllViews()
            val q = plain(e?.toString()?.trim() ?: "")
            if (q.isEmpty()) return
            val found = INDEX.filter { plain(getString(it.label) + " " + it.keys).contains(q) }.take(7)
            if (found.isEmpty()) {
                results.addView(label(getString(R.string.home_search_none), 14f, dim).also { it.setPadding(dp(8f), dp(10f), 0, dp(4f)) })
                return
            }
            for (f in found) {
                val item = LinearLayout(this@buildSearch)
                item.orientation = LinearLayout.VERTICAL
                item.background = rounded(card, dp(14f).toFloat())
                item.setPadding(dp(16f), dp(10f), dp(16f), dp(10f))
                item.addView(label(getString(f.label), 15f))
                item.addView(label(getString(f.hub), 12f, dim))
                item.setOnClickListener { open(f.target, f.tab, f.part) }
                results.addView(item, rowParams().also { it.topMargin = dp(6f) })
            }
        }
    })
}

/** Ctyri prepinace, ktere se meni nejcasteji. */
private fun SettingsActivity.buildQuick(container: LinearLayout) {
    heading(container, R.string.home_quick)
    val items = listOf<Pair<Int, Pair<() -> Boolean, (Boolean) -> Unit>>>(
        R.string.tab_swipe to ({ RustBridge.settings.json.optBoolean("swipe_enabled") } to { v: Boolean -> update("swipe_enabled", v) }),
        R.string.auto_replace to ({ RustBridge.settings.json.optBoolean("auto_replace") } to { v: Boolean -> update("auto_replace", v) }),
        R.string.quick_vibration to ({ RustBridge.settings.json.optInt("vibration_ms") > 0 } to { v: Boolean -> update("vibration_ms", if (v) 10 else 0) }),
        R.string.quick_suggestions to ({ RustBridge.settings.json.optBoolean("show_suggestions") } to { v: Boolean -> update("show_suggestions", v) }),
    )
    var row = LinearLayout(this)
    for ((i, item) in items.withIndex()) {
        if (i % 2 == 0) {
            row = LinearLayout(this)
            container.addView(row, rowParams().also { it.topMargin = dp(8f) })
        }
        val (value, write) = item.second
        val tile = LinearLayout(this)
        tile.orientation = LinearLayout.VERTICAL
        tile.setPadding(dp(14f), dp(10f), dp(14f), dp(12f))
        val sw = ToggleView(this)
        sw.accent = accent
        sw.contentDescription = getString(item.first)
        sw.setChecked(value(), false)
        sw.onChange = { if (value() != it) write(it) }
        val top = LinearLayout(this)
        top.gravity = Gravity.END
        top.addView(sw)
        tile.addView(top, rowParams())
        tile.addView(label(getString(item.first), 14f).also { it.minLines = 2 })
        val state = label("", 12f, dim)
        tile.addView(state)
        tile.setOnClickListener { sw.toggle() }
        onRefresh {
            sw.accent = accent
            sw.setChecked(value(), false)
            state.setText(if (value()) R.string.state_on else R.string.state_off)
            tile.background = rounded(card, dp(18f).toFloat()).apply { if (value()) setStroke(dp(1.5f), accent) }
        }
        val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
        if (i % 2 > 0) lp.leftMargin = dp(8f)
        row.addView(tile, lp)
    }
}

/** Ctyri velke karty: kazda vede na svuj rozcestnik. */
private fun SettingsActivity.buildHubs(container: LinearLayout) {
    heading(container, R.string.home_more)
    class Hub(val title: Int, val desc: Int, val icon: Int, val target: Class<*>, val tabs: List<Int>)
    val hubs = listOf(
        Hub(R.string.hub_typing, R.string.hub_typing_desc, R.drawable.ic_nav_psani, TYPING, listOf(R.string.tab_tap, R.string.tab_swipe, R.string.tab_gestures, R.string.tab_language)),
        Hub(R.string.hub_look, R.string.hub_look_desc, R.drawable.ic_nav_vzhled, LOOK, listOf(R.string.tab_styles, R.string.tab_shape, R.string.tab_colors, R.string.tab_effects, R.string.tab_keys, R.string.cat_waiting)),
        Hub(R.string.hub_tools, R.string.hub_tools_desc, R.drawable.ic_nav_slovnik, TOOLS, listOf(R.string.clipboard, R.string.sec_dictionary, R.string.macros, R.string.voice_open)),
        Hub(R.string.hub_privacy, R.string.hub_privacy_desc, R.drawable.ic_nav_zaloha, PRIVACY, listOf(R.string.tab_privacy, R.string.tab_backup, R.string.tab_sound, R.string.tab_app)),
    )
    for (h in hubs) {
        val card = LinearLayout(this)
        card.gravity = Gravity.CENTER_VERTICAL
        card.setPadding(dp(14f), dp(14f), dp(14f), dp(14f))
        card.background = rounded(this.card, dp(22f).toFloat())
        val box = FrameLayout(this)
        box.background = rounded(field, dp(16f).toFloat())
        val icon = ImageView(this)
        icon.setImageResource(h.icon)
        icon.setColorFilter(text, android.graphics.PorterDuff.Mode.SRC_IN)
        box.addView(icon, FrameLayout.LayoutParams(dp(40f), dp(40f), Gravity.CENTER))
        card.addView(box, LinearLayout.LayoutParams(dp(54f), dp(54f)))
        val column = LinearLayout(this)
        column.orientation = LinearLayout.VERTICAL
        column.setPadding(dp(14f), 0, dp(8f), 0)
        val title: TextView = label(getString(h.title), 18f)
        title.typeface = android.graphics.Typeface.DEFAULT_BOLD
        column.addView(title)
        column.addView(label(getString(h.desc), 13f, dim))
        column.addView(label(h.tabs.joinToString("  \u00b7  ") { getString(it) }, 11.5f, accent).also { it.setPadding(0, dp(6f), 0, 0) })
        card.addView(column, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        card.addView(chevron(true, 24f), LinearLayout.LayoutParams(dp(24f), dp(24f)))
        card.setOnClickListener { startActivity(Intent(this, h.target)) }
        container.addView(card, rowParams().also { it.bottomMargin = dp(10f) })
    }
}
