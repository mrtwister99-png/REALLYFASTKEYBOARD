package cz.reallyfast

import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

// Ukazky v zalozce Klavesy ("?"): I. uprava klavesy (znak, podrzeni, prohozeni, makro, puvodni), II. emoji.
// Meni se jen klavesy ukazky, do nastaveni se nic nezapisuje.

private const val TYPE_CHAR_MS = 450L

/** Emoji panel ukazky: zalozka se zviraty, ta se smajliky a policko, na ktere se klepne. */
private const val EMOJI_FACES = 1
private const val EMOJI_ANIMALS = 2
private const val EMOJI_CELL = 2

internal fun AppearanceActivity.showKeysHelp() {
    val colors = MacroTutorialColors(bg, field, AppColors.RAISED, text, dim, accent)
    val view = DemoStageView(
        this, colors,
        listOf(getString(R.string.key_help_intro), getString(R.string.emoji_help_intro)),
        { if (it == 1) getString(R.string.emoji_help_text) + " " else "" },
    ) { s, demo ->
        // Klavesy zmenene v predchozim pruchodu se vrati do ulozeneho rozlozeni.
        s.keyboard.markedSrc = Int.MIN_VALUE
        s.keyboard.layoutShape = null
        s.keyboard.reloadLayout()
        if (demo == 0) buildKeyEdit(s) else buildEmoji(s)
    }
    showDemoDialog(
        view, listOf(R.string.key_help_name_1, R.string.key_help_name_2),
        listOf(R.string.swipe_help_tab_write, R.string.swipe_help_tab_erase),
    )
}

/** Klavesa podle puvodni pozice (znak na ni se v ukazce meni). */
private fun DemoStageView.keyAtSrc(src: Char): KeyboardView.Key? =
    keyboard.keys.firstOrNull { it.kind == KIND_CHAR && it.src == src.code }

/** Prepise v ukazce znak klavesy a znaky pri podrzeni. */
private fun DemoStageView.relabel(src: Char, label: String, alts: String) {
    val kv = keyboard
    kv.keys = kv.keys.map { k ->
        if (k.kind != KIND_CHAR || k.src != src.code) k
        else KeyboardView.Key(k.x, k.y, k.w, k.h, k.vx, k.vw, label.codePointAt(0), KIND_CHAR, label, alts, label, k.src).also { it.odd = k.odd }
    }
    kv.applyLocks()
    kv.updateMetrics()
    kv.updateHintInfo()
    kv.invalidate()
}

/** Bod dojede na `where` a v case `t` klepne; cil se hleda az pri vyjezdu, kdy je rozmereny. */
private fun DemoStageView.tapAt(t: Long, where: () -> Pair<Float, Float>?, run: () -> Unit) {
    at(t - 900L) { where()?.let { moveDot(it, t - 900L, 750L) } }
    at(t) {
        tapDot(t)
        run()
    }
}

/** I.: X dostane jiny znak a znaky pri podrzeni, Y a Z se prohodi, makro se da na M a X se vrati do puvodniho stavu. */
private fun AppearanceActivity.buildKeyEdit(s: DemoStageView) {
    val kv = s.keyboard
    val changed = getString(R.string.key_help_char)
    val hold = "\u20AC@#"
    val macroName = getString(R.string.key_help_macro)

    // Panel misto textoveho pole: popisek, pole Klik a Podrz a tlacitka editoru, stejna jako nad nahledem.
    val column = LinearLayout(this)
    column.orientation = LinearLayout.VERTICAL
    val caption = label("", 13f, dim)
    caption.gravity = Gravity.CENTER
    caption.maxLines = 2
    column.addView(caption, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(36f)))
    val form = LinearLayout(this)
    form.visibility = View.INVISIBLE
    fun box(title: String, background: Int, color: Int): TextView {
        val side = LinearLayout(this)
        side.orientation = LinearLayout.VERTICAL
        side.addView(label(title, 12f, dim))
        val value = label("", 18f, color)
        value.gravity = Gravity.CENTER
        value.background = rounded(background, dp(10f).toFloat())
        side.addView(value, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(38f)))
        form.addView(side, LinearLayout.LayoutParams(dp(46f), LinearLayout.LayoutParams.WRAP_CONTENT).also { it.rightMargin = dp(if (title == getString(R.string.key_editor_click)) 16f else 6f) })
        return value
    }
    val click = box(getString(R.string.key_editor_click), s.theme.key, s.theme.text)
    // Pri podrzeni ma kazdy znak sve policko.
    val alts = List(3) { box(if (it == 0) getString(R.string.key_editor_hold) else "", field, text) }
    fun fillAlts(chars: String) {
        for ((i, v) in alts.withIndex()) v.text = chars.getOrNull(i)?.toString() ?: ""
    }
    form.gravity = Gravity.CENTER
    column.addView(form, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
    val buttons = LinearLayout(this)
    fun button(title: Int, color: Int): TextView {
        val b = filledButton(title, color) {}
        val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        lp.leftMargin = dp(3f)
        lp.rightMargin = dp(3f)
        lp.bottomMargin = dp(4f)
        buttons.addView(b, lp)
        return b
    }
    val swap = button(R.string.swap_short, AppearanceActivity.BLUE)
    val original = button(R.string.original_short, AppearanceActivity.ORANGE)
    val macro = button(R.string.macro_short, AppearanceActivity.PURPLE)
    column.addView(buttons, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    s.usePanel(column)

    fun say(t: Long, res: Int) = s.at(t) { caption.text = getString(res) }
    /** Otevre editor klavesy: pole se vyplni a kolem klavesy se ukazou znaky pri podrzeni. */
    fun open(src: Char) {
        val key = s.keyAtSrc(src) ?: return
        click.text = key.label
        fillAlts(key.alts)
        form.visibility = View.VISIBLE
        kv.showAltsDemo(key, key.alts.take(3))
    }
    fun close() {
        form.visibility = View.INVISIBLE
        kv.hideAltsDemo()
    }

    // Jiny znak a znaky pri podrzeni.
    var before: KeyboardView.Key? = null
    s.at(0L) {
        before = s.keyAtSrc('x')
        s.moveDot(s.centerPos(), 0L, 1L, jump = true)
    }
    say(0L, R.string.key_help_pick)
    s.tapAt(1500L, { s.posOf(s.keyAtSrc('x')) }) { open('x') }
    say(2500L, R.string.key_help_click)
    s.tapAt(3700L, { s.posIn(click) }) { click.text = "" }
    s.at(4300L) { click.text = changed }
    say(5200L, R.string.key_help_hold)
    s.tapAt(6400L, { s.posIn(alts[0]) }) {
        fillAlts("")
        kv.hideAltsDemo()
    }
    for (i in hold.indices) s.at(7000L + i * TYPE_CHAR_MS) {
        val part = hold.substring(0, i + 1)
        fillAlts(part)
        s.keyAtSrc('x')?.let { kv.showAltsDemo(it, part) }
    }
    say(9200L, R.string.key_help_save)
    s.tapAt(10400L, { s.posIn(caption) }) {
        close()
        s.relabel('x', changed, hold)
    }

    // Prohozeni dvou klaves.
    say(11800L, R.string.key_help_swap)
    s.tapAt(13100L, { s.posOf(s.keyAtSrc('y')) }) { open('y') }
    s.tapAt(14500L, { s.posIn(swap) }) {
        close()
        kv.markedSrc = 'y'.code
    }
    say(14900L, R.string.key_help_swap_other)
    s.tapAt(16100L, { s.posOf(s.keyAtSrc('z')) }) {
        kv.markedSrc = Int.MIN_VALUE
        val a = s.keyAtSrc('y')
        val b = s.keyAtSrc('z')
        if (a != null && b != null) {
            s.relabel('y', b.label, a.alts)
            s.relabel('z', a.label, b.alts)
        }
    }

    // Makro na podrzeni.
    var row: View? = null
    say(17500L, R.string.key_help_macro_pick)
    s.tapAt(18900L, { s.posIn(macro) }) {
        val list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        list.background = rounded(AppColors.RAISED, dp(16f).toFloat())
        list.setPadding(dp(18f), dp(14f), dp(18f), dp(10f))
        list.addView(label(getString(R.string.key_macro_title), 17f), rowParams())
        val item = label("$macroName  (/mail)", 15f)
        item.setPadding(0, dp(12f), 0, dp(12f))
        list.addView(item, rowParams())
        row = item
        val holder = FrameLayout(this)
        holder.setBackgroundColor(0xAA000000.toInt())
        holder.addView(list, FrameLayout.LayoutParams(dp(250f), FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        s.showOver(holder)
    }
    s.tapAt(20500L, { row?.let { s.posIn(it) } }) {
        s.showOver(null)
        caption.text = getString(R.string.key_help_macro_key)
    }
    s.tapAt(22000L, { s.posOf(s.keyAtSrc('m')) }) {
        s.keyAtSrc('m')?.let {
            it.holdMacros = listOf(HoldMacro(it.alts.length, RustBridge.Macro(0L, macroName, "", "/mail"), 0))
            kv.showAltsDemo(it, it.alts)
        }
        kv.updateHintInfo()
        kv.invalidate()
        caption.text = getString(R.string.key_help_macro_done)
    }

    // Zpatky na puvodni klavesu.
    s.at(24900L) { kv.hideAltsDemo() }
    say(24900L, R.string.key_help_original)
    s.tapAt(26100L, { s.posOf(s.keyAtSrc('x')) }) { open('x') }
    s.tapAt(27500L, { s.posIn(original) }) {
        close()
        before?.let { s.relabel('x', it.label, it.alts) }
    }
    say(28500L, R.string.key_help_special)
    s.endAt = 31700L
}

/** II.: podrzet tlacitko maker, zalozky a vyber v panelu, potom hledani podle nazvu. Nedavna emoji se nemeni. */
private fun AppearanceActivity.buildEmoji(s: DemoStageView) {
    val macroKey = { s.keyOfKind(KIND_MACRO) }
    val panel = EmojiPanel(this, s.theme, object : EmojiPanel.Callbacks {
        override fun onEmojiPicked(emoji: String) {}
        override fun onEmojiSearch() {}
        override fun onPanelBack() {}
        override fun onPanelBackspace() {}
    })
    s.at(0L) {
        s.caption.text = getString(R.string.emoji_help_open)
        s.moveDot(s.centerPos(), 0L, 1L, jump = true)
    }
    s.at(500L) { s.posOf(macroKey())?.let { s.moveDot(it, 500L, 850L) } }
    s.at(1500L) { s.pressKey(macroKey(), hold = true) }
    s.at(2300L) {
        s.releaseKey(macroKey())
        panel.openTab(EMOJI_FACES)
        s.showOver(panel)
    }
    s.at(2800L) { s.caption.text = getString(R.string.emoji_help_tabs) }
    s.tapAt(4300L, { s.posIn(panel.tabView(EMOJI_ANIMALS)) }) { panel.openTab(EMOJI_ANIMALS) }
    s.at(5200L) { s.caption.text = getString(R.string.emoji_help_pick) }
    s.tapAt(6600L, { panel.grid.cellCenter(EMOJI_CELL).let { s.posIn(panel.grid, it.first, it.second) } }) {
        s.field.text += panel.grid.items.getOrNull(EMOJI_CELL).orEmpty()
    }

    // Hledani: pismena jdou do listy, vysledky jsou vedle nich.
    val query = getString(R.string.emoji_help_query)
    var found: List<String> = emptyList()
    s.at(8000L) { s.caption.text = getString(R.string.emoji_help_search) }
    s.tapAt(9400L, { s.posIn(panel.searchView) }) {
        s.showOver(null)
        s.bar.showSearch("", emptyList())
    }
    val typeFrom = 10400L
    for ((i, c) in query.withIndex()) {
        val t = typeFrom + i * TYPE_CHAR_MS
        s.at(t) { s.posOf(s.keyFor(c))?.let { s.moveDot(it, t, TYPE_CHAR_MS * 6 / 10) } }
        s.at(t + TYPE_CHAR_MS * 6 / 10) {
            s.pressKey(s.keyFor(c))
            found = EmojiFont.only(RustBridge.emojiSearch(query.substring(0, i + 1)))
            s.bar.showSearch(query.substring(0, i + 1), found)
        }
    }
    val pickAt = typeFrom + query.length * TYPE_CHAR_MS + 1700L
    s.at(pickAt - 1300L) { s.caption.text = getString(R.string.emoji_help_result) }
    s.tapAt(pickAt, { s.bar.resultView(0)?.let { s.posIn(it) } }) {
        s.field.text += found.firstOrNull().orEmpty()
        s.bar.hideSearch()
    }
    s.at(pickAt + 900L) { s.caption.text = getString(R.string.emoji_help_done) }
    s.endAt = pickAt + 4200L
}
