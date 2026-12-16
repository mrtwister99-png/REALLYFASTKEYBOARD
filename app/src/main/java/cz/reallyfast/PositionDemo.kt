package cz.reallyfast

import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

// Ukazka u polohy znaku ("?"): I. znaky dolu, zamknout, odemknout carku a tecku, ty nahoru, ulozit; II. totez s napovedou.

private const val STEP_MS = 30L

internal fun AppearanceActivity.showPositionHelp() {
    val colors = MacroTutorialColors(bg, field, 0xFF2F2F36.toInt(), text, dim, accent)
    val view = DemoStageView(
        this, colors,
        listOf(getString(R.string.pos_help_intro_1), getString(R.string.pos_help_intro_2)),
        { "" },
    ) { s, demo -> buildPosition(s, demo == 0) }
    view.outro = getString(R.string.pos_help_outro)
    showDemoDialog(
        view, listOf(R.string.pos_help_name_1, R.string.pos_help_name_2),
        listOf(R.string.pos_help_tab_1, R.string.pos_help_tab_2),
    )
}

/** Tlacitko ukazky (jen napodoba, klepa na nej bod). */
private fun AppearanceActivity.demoButton(res: Int): TextView {
    val b = label(getString(res), 13f, 0xFF111113.toInt())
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
    val lockAll = demoButton(R.string.lock_all)
    val save = demoButton(R.string.save)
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
