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
    Found(R.string.styles, "styly profily nahodny sdileni galerie vlozit kod", LOOK, R.string.hub_look, 0),
    Found(R.string.key_height, "tvar vyska sirka zaobleni mezery velikost pismo font tloustka stin obrys poloha shape vlastni nahrat vlozit ttf otf custom", LOOK, R.string.hub_look, 1),
    Found(R.string.custom_background, "barva barvy hex duha prechod gradient pozadi color", LOOK, R.string.hub_look, 2),
    Found(R.string.tap_effect_label, "efekt neon glitch plazma vybuch guma tvary trojuhelnik kolecko klepnuti effect", LOOK, R.string.hub_look, 3),
    Found(R.string.trail_style_label, "ocas stopa kour smoke random linka lines cara ohen neonovy stuha blesk tah tail trail", LOOK, R.string.hub_look, 4),
    Found(R.string.glow_style_label, "uspesne slovo animace 3d obrat all stars hvezdy hvezdicky pixelious word", LOOK, R.string.hub_look, 4, part = 2),
    Found(R.string.keys_open, "premapovani klaves znaky podrzeni makro prohozeni enter shift", LOOK, R.string.hub_look, LOOK_KEYS),
    Found(R.string.clipboard_enabled, "schranka kopirovani historie clipboard", TOOLS, R.string.hub_tools, 0),
    Found(R.string.dictionary_open, "slovnik slova export import dictionary", TOOLS, R.string.hub_tools, 1),
    Found(R.string.macros_open, "makra prikaz email emoji macro", TOOLS, R.string.hub_tools, 2),
    Found(R.string.voice_open, "diktovani mikrofon hlas offline povely voice", TOOLS, R.string.hub_tools, 3),
    Found(R.string.privacy_ghost_title, "ghost soukromi privacy hesla cas minuty time", PRIVACY, R.string.hub_privacy, 0),
    Found(R.string.backup_open, "zaloha obnova heslo soubor backup", PRIVACY, R.string.hub_privacy, 1),
    Found(R.string.vibration, "vibrace zvuk klaves sound", PRIVACY, R.string.hub_privacy, 2),
    Found(R.string.sec_setup, "aktivace o aplikaci licence zdrojovy kod jazyk about", PRIVACY, R.string.hub_privacy, 3),
)

/** Mala pismena bez diakritiky. */
private fun plain(s: String): String =
    java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }.lowercase()

/** Otevre rozcestnik na zalozce `tab`; u Vzhledu je to cislo obsahu (3 = efekt po klepnuti, 4 = pri tahu). */
private fun SettingsActivity.open(target: Class<*>, tab: Int, part: Int) {
    openPage(Intent(this, target).putExtra(EXTRA_TAB, tab).putExtra(AppearanceActivity.EXTRA_PART, part))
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

/** Profil vybrany na uvodu (stejny si prevezme obrazovka Vzhled). */
private fun SettingsActivity.chosenProfile(): Int {
    val i = getSharedPreferences(AppearanceActivity.UI_PREFS, Context.MODE_PRIVATE).getInt(AppearanceActivity.KEY_CHOSEN_SLOT, 0)
    return if (i in 0 until AppearanceActivity.STYLE_SLOTS) i else 0
}

/** Profily 1-5 jako male klavesnice. Nahodny styl a sdileni jsou ve Vzhledu. */
private fun SettingsActivity.buildProfiles(container: LinearLayout) {
    val row = LinearLayout(this)
    container.addView(row, rowParams().also { it.topMargin = dp(16f) })
    val tiles = ArrayList<StyleSlotView>()
    val light = SlotLight(tiles)
    var waiting: Runnable? = null
    for (i in 0 until AppearanceActivity.STYLE_SLOTS) {
        val tile = StyleSlotView(this, (i + 1).toString())
        tile.faint = dim
        tile.dimOthers = true
        tile.contentDescription = getString(R.string.style_slot_n, i + 1)
        tile.setOnClickListener {
            val chosen = chosenProfile()
            if (tile.chosen && slotMatches(i)) return@setOnClickListener
            askProfileSwitch(chosen) {
                // Nacteni profilu na chvili zabrzdi kresleni: pocka, az svetlo dobehne. Dalsi klepnuti cekani nahradi.
                waiting?.let { row.removeCallbacks(it) }
                waiting = swapKeyboard(row, light.go(i)) {
                    rememberSlot(i)
                    if (!slotMatches(i)) loadSlot(i)
                    paintProfiles?.invoke()
                }
            }
        }
        tiles.add(tile)
        val lp = LinearLayout.LayoutParams(0, dp(67f), 1f)
        if (i > 0) lp.leftMargin = dp(6f)
        row.addView(tile, lp)
    }
    val paint = {
        val chosen = chosenProfile()
        for ((i, tile) in tiles.withIndex()) {
            tile.look = slotJson(i)?.let { Settings(it) }
            tile.ring = accent
            tile.chosen = i == chosen
        }
    }
    paintProfiles = paint
    onRefresh(paint)
}

private const val IME_DOWN_MS = 320L
private const val IME_RETRY_MS = 80L
private const val IME_TRIES = 12

/**
 * Vymena klavesnice na uvodu: otevrena nejdriv sjede dolu, pak se provede `change` a skutecna klavesnice vyjede
 * uz v novem vzhledu nad zkusebnim polem. `change` se provede nejdriv za `wait` ms; vracena uloha
 * ceka na `host` a jde z nej odebrat. Shodit jde jako vzdy. Kdyz Tomovnice neni vybrana, jen se provede `change`.
 */
private fun SettingsActivity.swapKeyboard(host: LinearLayout, wait: Long, change: () -> Unit): Runnable {
    val field = testField
    val ime = android.provider.Settings.Secure.getString(contentResolver, android.provider.Settings.Secure.DEFAULT_INPUT_METHOD) ?: ""
    val ours = ime.startsWith("$packageName/")
    val up = ours && field != null && keyboardShown(field)
    if (up) closeIme()
    val run = Runnable {
        if (!isFinishing && !isDestroyed) {
            change()
            if (ours && field != null) raiseKeyboard(field, IME_TRIES)
        }
    }
    host.postDelayed(run, maxOf(wait, if (up) IME_DOWN_MS else 0L))
    return run
}

/** Po zavreni dialogu okno chvili nema fokus a klavesnice by se neotevrela: zkusi se to znovu. */
private fun SettingsActivity.raiseKeyboard(field: EditText, tries: Int) {
    if (isFinishing || isDestroyed) return
    if (!field.hasWindowFocus()) {
        if (tries > 0) field.postDelayed({ raiseKeyboard(field, tries - 1) }, IME_RETRY_MS)
        return
    }
    field.requestFocus()
    (getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).showSoftInput(field, 0)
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
                item.setOnClickListener { leaveFor(item) { open(f.target, f.tab, f.part) } }
                results.addView(item, rowParams().also { it.topMargin = dp(6f) })
            }
        }
    })
}

/** Ctyri prepinace, ktere se meni nejcasteji. */
private fun SettingsActivity.buildQuick(container: LinearLayout) {
    heading(container, R.string.home_quick)
    val items = listOf(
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
    val cards = ArrayList<View>()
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
        val tabs = label(h.tabs.joinToString("  \u00b7  ") { getString(it) }, 11.5f, accent)
        tabs.setPadding(0, dp(6f), 0, 0)
        onRefresh { tabs.setTextColor(accent) }
        column.addView(tabs)
        card.addView(column, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val arrow = chevron(true, 24f)
        card.clipChildren = false
        card.clipToPadding = false
        card.addView(arrow, LinearLayout.LayoutParams(dp(24f), dp(24f)))
        cards.add(card)
        // Sipka se zleva doprava vyplni modrou a odleti za okraj; zbytek zatim odjede, vybrana karta posledni.
        card.setOnClickListener {
            if (!arrow.isEnabled || leaving) return@setOnClickListener
            val at = IntArray(2)
            arrow.getLocationInWindow(at)
            arrow.play(accent, false, (window.decorView.width - at[0] + dp(8f)).toFloat()) {}
            leaveFor(card, cards) {
                openPage(Intent(this, h.target))
                arrow.postDelayed({ arrow.returnHome() }, 500L)
            }
        }
        container.addView(card, rowParams().also { it.bottomMargin = dp(10f) })
    }
}
