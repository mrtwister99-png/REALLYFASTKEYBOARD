package cz.reallyfast

import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

// Ukazka u polohy ("?"): I. znaky dolu, zamknout, odemknout carku a tecku, ty nahoru, ulozit; II. posun a zamek rad;
// III. totez co I. s napovedou.

private const val STEP_MS = 30L

internal fun AppearanceActivity.showPositionHelp() {
    val colors = MacroTutorialColors(bg, field, 0xFF2F2F36.toInt(), text, dim, accent)
    val view = DemoStageView(
        this, colors,
        listOf(getString(R.string.pos_help_intro_1), getString(R.string.pos_help_intro_2), getString(R.string.pos_help_intro_3)),
        { "" },
    ) { s, demo -> if (demo == 1) buildRows(s) else buildPosition(s, demo == 0) }
    view.outro = getString(R.string.pos_help_outro)
    showDemoDialog(
        view, listOf(R.string.pos_help_name_1, R.string.pos_help_name_2, R.string.pos_help_name_3),
        listOf(R.string.pos_help_tab_1, R.string.pos_help_tab_2, R.string.pos_help_tab_3),
    )
}

/** Tlacitko ukazky (jen napodoba, klepa na nej bod). */
private fun AppearanceActivity.demoButton(title: String): TextView {
    val b = label(title, 13f, 0xFF111113.toInt())
    b.gravity = Gravity.CENTER
    b.setPadding(dp(8f), dp(10f), dp(8f), dp(10f))
    b.background = rounded(accent, dp(10f).toFloat())
    return b
}

private fun AppearanceActivity.buildPosition(s: DemoStageView, label: Boolean) {
    val kv = s.keyboard
    val t = s.keyFor('t') ?: return
    val column = LinearLayout(this)
    column.orientation = LinearLayout.VERTICAL
    val caption = label("", 13f, dim)
    caption.gravity = Gravity.CENTER
    caption.maxLines = 2
    column.addView(caption, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(36f)))
    val row = LinearLayout(this)
    row.gravity = Gravity.CENTER
    val lockAll = demoButton(getString(R.string.lock_all))
    val save = demoButton(getString(R.string.save))
    val pad = KeyPad(this, 92f) { _, _ -> }
    row.addView(lockAll, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
    val padLp = LinearLayout.LayoutParams(dp(104f), dp(104f))
    padLp.leftMargin = dp(8f)
    padLp.rightMargin = dp(8f)
    row.addView(pad, padLp)
    row.addView(save, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
    column.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
    s.usePanel(column)

    // Vychozi poloha bez ulozenych zamku, at je ukazka stejna pro kazdeho.
    val locks = HashMap<Int, FloatArray>()
    if (label) {
        kv.editLabelLocks = locks
        kv.lockMarks = KeyboardView.LOCKS_LABEL
    } else {
        kv.editHintLocks = locks
        kv.lockMarks = KeyboardView.LOCKS_HINT
        kv.hintFocus = true
    }
    kv.applyLocks()
    val startX = if (label) 0.5f else 1f
    val startY = if (label) 0.5f else 0f
    val lowY = if (label) 0.88f else 1f
    val highY = if (label) 0.3f else 0.1f
    pad.show(t, label, s.theme)
    fun place(y: Float) {
        pad.setPosition(startX, y)
        if (label) kv.setLabelOverride(startX, y) else kv.setHintOverride(startX, y)
    }
    place(startY)

    /** Bod tahne po zvetsene klavese, poloha se meni po malych krocich. */
    fun drag(at: Long, ms: Long, from: Float, to: Float) {
        s.at(at - 500L) { s.moveDot(s.posIn(pad), at - 500L, 400L) }
        s.at(at) {
            s.holdDot(true)
            val p = s.posIn(pad)
            s.moveDot(p.first to (p.second + (if (to > from) 1 else -1) * dp(34f)), at, ms)
        }
        val steps = (ms / STEP_MS).toInt()
        for (i in 1..steps) s.at(at + i * STEP_MS) { place(from + (to - from) * i / steps) }
        s.at(at + ms) { s.holdDot(false) }
    }

    /** Bod dojede na misto a klepne. */
    fun tap(at: Long, where: () -> Pair<Float, Float>?, run: () -> Unit) {
        s.at(at - 700L) { where()?.let { s.moveDot(it, at - 700L, 550L) } }
        s.at(at) {
            s.tapDot(at)
            run()
        }
    }

    fun say(at: Long, res: Int) = s.at(at) { caption.text = getString(res) }

    say(0L, R.string.pos_cap_default)
    say(1400L, R.string.pos_cap_down)
    drag(2000L, 1500L, startY, lowY)
    say(4000L, R.string.pos_cap_lock)
    tap(4900L, { s.posIn(lockAll) }) {
        for (k in kv.keys) {
            if (k.kind != KeyboardView.KIND_CHAR) continue
            if (!label && k.hint.isEmpty()) continue
            locks[k.src] = floatArrayOf(startX, lowY)
        }
        kv.applyLocks()
    }
    say(5900L, R.string.pos_cap_unlock)
    for ((i, c) in charArrayOf(',', '.').withIndex()) {
        tap(6800L + i * 1000L, { s.posOf(s.keyFor(c)) }) {
            s.keyFor(c)?.let { locks.remove(it.src) }
            kv.applyLocks()
        }
    }
    say(8700L, R.string.pos_cap_up)
    drag(9400L, 1400L, lowY, highY)
    say(11300L, R.string.pos_cap_save)
    tap(12200L, { s.posIn(save) }) {
        save.animate().alpha(0.4f).setDuration(150L).withEndAction { save.animate().alpha(1f).setDuration(150L) }
    }
    s.endAt = 13200L
}

/** II.: vybrat radu, posunout ji za sipku a sipkami, zamknout a ulozit. Nic se neuklada do nastaveni. */
private fun AppearanceActivity.buildRows(s: DemoStageView) {
    val kv = s.keyboard
    val column = LinearLayout(this)
    column.orientation = LinearLayout.VERTICAL
    val caption = label("", 13f, dim)
    caption.gravity = Gravity.CENTER
    caption.maxLines = 2
    column.addView(caption, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(36f)))
    val row = LinearLayout(this)
    row.gravity = Gravity.CENTER
    val arrows = LinearLayout(this)
    arrows.orientation = LinearLayout.VERTICAL
    val up = demoButton("\u25B2")
    val down = demoButton("\u25BC")
    arrows.addView(up, LinearLayout.LayoutParams(dp(88f), dp(40f)))
    arrows.addView(down, LinearLayout.LayoutParams(dp(88f), dp(40f)).also { it.topMargin = dp(8f) })
    val save = demoButton(getString(R.string.save))
    row.addView(arrows)
    row.addView(save, LinearLayout.LayoutParams(dp(100f), LinearLayout.LayoutParams.WRAP_CONTENT).also { it.leftMargin = dp(28f) })
    column.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
    s.usePanel(column)

    kv.editOffsets = FloatArray(5)
    kv.selectedRow = -1
    kv.rowTip = getString(R.string.row_tip)
    kv.rowEditMode = true
    kv.reloadLayout()

    // Rady se cisluji od spodni; na obrazovce se hledaji odshora.
    fun rowY(j: Int): Float = kv.rowTops[(kv.rowCount - 1 - j).coerceIn(0, 4)] + kv.rowH / 2f

    fun say(at: Long, res: Int) = s.at(at) { caption.text = getString(res) }

    fun tap(at: Long, where: () -> Pair<Float, Float>, run: () -> Unit) {
        s.at(at - 600L) { s.moveDot(where(), at - 600L, 450L) }
        s.at(at) {
            s.tapDot(at)
            run()
        }
    }

    /** Tah za sipku rady `j` o `by` radkovych vysek (zaporne = nahoru). */
    fun drag(at: Long, j: () -> Int, by: Float) {
        val ms = 1200L
        s.at(at - 600L) { s.moveDot(s.keyboardPos(dp(18f).toFloat(), rowY(j())), at - 600L, 450L) }
        s.at(at) {
            s.holdDot(true)
            kv.selectedRow = j()
            kv.dragRow = j()
            s.moveDot(s.keyboardPos(dp(18f).toFloat(), rowY(j()) + by * kv.rowH), at, ms)
        }
        val steps = 24
        for (i in 1..steps) s.at(at + ms * i / steps) {
            val o = kv.editOffsets ?: FloatArray(5)
            o[j()] = by * i / steps
            kv.editOffsets = o
            kv.reloadLayout()
        }
        s.at(at + ms + 50L) {
            s.holdDot(false)
            kv.dragRow = -1
            kv.invalidate()
        }
    }

    val top = { (kv.rowCount - 1).coerceAtLeast(0) }
    val bottom = { 0 }
    say(0L, R.string.pos_row_pick)
    tap(1300L, { s.keyboardPos(kv.width / 2f, rowY(top())) }) {
        kv.selectedRow = top()
        kv.invalidate()
    }
    say(2000L, R.string.pos_row_drag)
    drag(2900L, top, -0.3f)
    drag(5200L, bottom, 0.2f)
    say(6800L, R.string.pos_row_fine)
    for (i in 0 until 3) tap(7600L + i * 700L, { s.posIn(up) }) { kv.nudgeRow(-1) }
    say(9900L, R.string.pos_row_lock)
    tap(10900L, { s.keyboardPos(kv.width - kv.lockZone() / 2f, rowY(bottom())) }) {
        kv.rowLocked[bottom()] = true
        kv.invalidate()
    }
    say(11800L, R.string.pos_cap_save)
    tap(12800L, { s.posIn(save) }) {
        save.animate().alpha(0.4f).setDuration(150L).withEndAction { save.animate().alpha(1f).setDuration(150L) }
    }
    s.endAt = 13800L
}
