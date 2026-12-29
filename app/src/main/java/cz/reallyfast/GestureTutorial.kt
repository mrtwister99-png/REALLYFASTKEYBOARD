package cz.reallyfast

// Ukazky v Gestech ("?"): I. mazani tahem, II. svih nahoru (Caps Lock) a dolu (schovani), III. velikost, IV. vejir znaku.

internal fun SwipeActivity.showGestureHelp() {
    val colors = MacroTutorialColors(bg, field, AppColors.RAISED, text, dim, accent)
    val erase = getString(R.string.swipe_help_sample)
    val view = DemoStageView(
        this, colors,
        listOf(
            getString(R.string.swipe_help_erase_intro), getString(R.string.gesture_help_flick_intro),
            getString(R.string.swipe_help_pinch_intro), getString(R.string.swipe_help_fan_intro),
        ),
        { if (it == 0) erase else "" },
    ) { s, demo ->
        when (demo) {
            0 -> buildErase(s, erase)
            1 -> buildFlick(s)
            2 -> buildPinch(s)
            else -> buildFan(s)
        }
    }
    // Za vejirem jeste stranka s poznamkou o vlastnich znacich.
    view.outro = getString(R.string.swipe_help_fan_outro)
    view.outroDemo = 3
    showDemoDialog(
        view,
        listOf(R.string.swipe_name_3, R.string.gesture_name_flick, R.string.swipe_name_7, R.string.swipe_name_6),
        listOf(R.string.swipe_help_tab_write, R.string.swipe_help_tab_erase, R.string.swipe_help_tab_space, R.string.swipe_help_tab_iv),
    )
}

/** I.: bod drzi smazani a tahne doleva (text mizi zrychlene), pak zpet (text se vraci). */
private fun SwipeActivity.buildErase(s: DemoStageView, sample: String) {
    val back = { s.keyOfKind(KIND_BACKSPACE) }
    val d = resources.displayMetrics.density
    val n = sample.length
    s.at(0L) {
        s.caption.text = getString(R.string.swipe_help_erase_intro_short)
        s.moveDot(s.centerPos(), 0L, 1L, jump = true)
    }
    s.at(1200L) { s.posOf(back())?.let { s.moveDot(it, 1200L, 800L) } }
    val pressAt = 2100L
    val outAt = 2500L
    val outMs = 2800L
    val backAt = outAt + outMs + 700L
    val backMs = 1800L
    s.at(pressAt) {
        s.tapDot(pressAt)
        s.pressKey(back(), hold = true)
    }
    s.at(outAt) {
        s.caption.text = getString(R.string.swipe_help_erasing)
        s.posOf(back())?.let { s.moveDot((it.first - 170f * d) to it.second, outAt, outMs) }
    }
    // Text mizi tim rychleji, cim dal je prst (kvadraticky), a po tahu zpet se vraci.
    var at = outAt
    while (at <= backAt + backMs) {
        val t = at
        s.at(t) {
            val out = ((t - outAt).toFloat() / outMs).coerceIn(0f, 1f)
            val bk = ((t - backAt).toFloat() / backMs).coerceIn(0f, 1f)
            val deleted = (n * 0.75f * out * out * (1f - bk) + 0.5f).toInt()
            s.field.text = sample.substring(0, n - deleted)
        }
        at += 70L
    }
    // Klavesa se natahuje za prstem (kratke kroky, at je pohyb plynuly).
    var frameAt = outAt + 30L
    while (frameAt <= backAt + backMs) {
        val t = frameAt
        s.at(t) {
            val out = ((t - outAt).toFloat() / outMs).coerceIn(0f, 1f)
            val look = if (t >= backAt) LOOK_BACK else if (out < 1f) LOOK_SLOW else LOOK_NONE
            s.stretchDelete(back(), look, out)
        }
        frameAt += 16L
    }
    s.at(backAt - 400L) { s.caption.text = getString(R.string.swipe_help_restoring) }
    s.at(backAt) { s.posOf(back())?.let { s.moveDot(it, backAt, backMs) } }
    val doneAt = backAt + backMs + 200L
    s.at(doneAt) {
        s.keyboard.demoStretchEnd()
        s.releaseKey(back())
        s.caption.text = getString(R.string.swipe_help_erase_done)
    }
    s.endAt = doneAt + 2400L
}

/** II.: svih nahoru zapne Caps Lock, slovo se napise velkymi, Shift ho vypne; svih dolu klavesnici schova a klepnuti do textu ji vrati. */
private fun SwipeActivity.buildFlick(s: DemoStageView) {
    val word = getString(R.string.gesture_help_flick_word)
    val shift = { s.keyOfKind(KIND_SHIFT) }
    val top = 0.12f
    val low = 0.7f

    /** Rychly svih od `from` k `to` (vyska klaves) v case `t`. */
    fun flick(t: Long, from: Float, to: Float) {
        s.at(t - 800L) { s.moveDot(s.stagePos(0.5f, from), t - 800L, 600L) }
        s.at(t) {
            s.holdDot(true)
            s.moveDot(s.stagePos(0.5f, to), t, FLICK_MS)
        }
        s.at(t + FLICK_MS) { s.holdDot(false) }
    }

    s.at(0L) {
        s.caption.text = getString(R.string.gesture_help_flick_up)
        s.moveDot(s.centerPos(), 0L, 1L, jump = true)
    }
    val up = 1900L
    flick(up, low, top)
    s.at(up + FLICK_MS) {
        s.keyboard.shiftState = SHIFT_CAPS
        s.caption.text = getString(R.string.gesture_help_flick_caps)
    }
    val type = up + 1500L
    for (i in word.indices) {
        val t = type + i * BAR_LETTER_MS
        s.at(t) { s.posOf(s.keyFor(word[i]))?.let { s.moveDot(it, t, BAR_LETTER_MS * 6 / 10) } }
        s.at(t + BAR_LETTER_MS * 6 / 10) {
            s.pressKey(s.keyFor(word[i]))
            s.field.text = word.substring(0, i + 1).uppercase()
        }
    }
    val off = type + word.length * BAR_LETTER_MS + 1800L
    s.at(off - 1000L) {
        s.caption.text = getString(R.string.gesture_help_flick_off)
        s.posOf(shift())?.let { s.moveDot(it, off - 1000L, 800L) }
    }
    s.at(off) {
        s.tapDot(off)
        s.pressKey(shift())
        s.keyboard.shiftState = SHIFT_OFF
    }
    val down = off + 2600L
    s.at(down - 1200L) { s.caption.text = getString(R.string.gesture_help_flick_down) }
    flick(down, top, low)
    s.at(down + FLICK_MS) { s.setKeyboardHidden(true) }
    s.at(down + 900L) { s.caption.text = getString(R.string.gesture_help_flick_hidden) }
    val back = down + 3000L
    s.at(back - 1000L) { s.moveDot(s.fieldPosAt(word.length), back - 1000L, 800L) }
    s.at(back) {
        s.tapDot(back)
        s.setKeyboardHidden(false)
    }
    s.endAt = back + 2200L
}

/** Doba svihu (klavesnice ho pozna do 260 ms). */
private const val FLICK_MS = 200L

/** III.: dva prsty dal od sebe se pritahnou a klavesnice se zmensi; pak naopak roztahnou a klavesnice naroste (zive). */
private fun SwipeActivity.buildPinch(s: DemoStageView) {
    val steps = 48
    val stepMs = 50L
    val smallScale = 0.72f
    val shrinkAt = 1100L
    s.at(0L) {
        s.caption.text = getString(R.string.swipe_help_pinch_shrink)
        s.pinchStep(1f, 1f, 0L)
    }
    for (k in 0..steps) {
        val u = k.toFloat() / steps
        val e = u * u * (3f - 2f * u)
        s.at(shrinkAt + k * stepMs) { s.pinchStep(1f - 0.65f * e, 1f - (1f - smallScale) * e, shrinkAt + k * stepMs) }
    }
    val holdAt = shrinkAt + steps * stepMs + 200L
    val growAt = holdAt + 1500L
    s.at(holdAt + 200L) { s.caption.text = getString(R.string.swipe_help_pinch_grow) }
    for (k in 0..steps) {
        val u = k.toFloat() / steps
        val e = u * u * (3f - 2f * u)
        s.at(growAt + k * stepMs) { s.pinchStep(0.35f + 0.65f * e, smallScale + (1f - smallScale) * e, growAt + k * stepMs) }
    }
    val endMoveAt = growAt + steps * stepMs
    s.at(endMoveAt + 300L) {
        s.pinchEnd()
        s.caption.text = getString(R.string.swipe_help_pinch_done)
    }
    s.endAt = endMoveAt + 2800L
}

/** Jeden vejir: tah z okraje horni rady dovnitr, vejir se rozvine, prst dojede ke znaku `pick` a po pusteni se znak napise. */
private fun SwipeActivity.fanRound(s: DemoStageView, t0: Long, left: Boolean, pick: Int): Long {
    val d = resources.displayMetrics.density
    val chosen = arrayOf("")
    s.at(t0) {
        s.caption.text = getString(if (left) R.string.swipe_help_fan_left else R.string.swipe_help_fan_right)
        s.posOf(s.edgeKey(left))?.let { s.moveDot(it, t0, 800L) }
    }
    val down = t0 + 1100L
    s.at(down) {
        val k = s.edgeKey(left)
        s.tapDot(down)
        s.pressKey(k, hold = true)
        s.posOf(k)?.let { s.moveDot((it.first + (if (left) 80f else -80f) * d) to it.second, down, 550L) }
    }
    s.at(down + 650L) {
        s.keyboard.demoFanOpen(left)
        s.caption.text = getString(R.string.swipe_help_fan_open)
    }
    val steps = pick + 1
    for (i in 0 until steps) {
        val t = down + 900L + i * 260L
        s.at(t) {
            chosen[0] = s.keyboard.demoFanSelect(i)
            s.fanItemPos(i)?.let { s.moveDot(it, t, 240L) }
        }
    }
    val releaseAt = down + 900L + steps * 260L + 700L
    s.at(releaseAt - 500L) { s.caption.text = getString(R.string.swipe_help_fan_release) }
    s.at(releaseAt) {
        s.releaseKey(s.edgeKey(left))
        s.field.text += chosen[0]
        s.keyboard.demoFanClose()
    }
    return releaseAt
}

/** IV.: vejir z leveho okraje (znak se vybere a napise), pak z praveho; dokola. */
private fun SwipeActivity.buildFan(s: DemoStageView) {
    s.at(0L) { s.moveDot(s.centerPos(), 0L, 1L, jump = true) }
    val leftEnd = fanRound(s, 300L, true, 2)
    val rightStart = leftEnd + 1500L
    s.at(rightStart - 100L) { s.field.text += " " }
    val rightEnd = fanRound(s, rightStart, false, 1)
    s.at(rightEnd + 600L) { s.caption.text = getString(R.string.swipe_help_fan_done) }
    s.endAt = rightEnd + 3600L
}
