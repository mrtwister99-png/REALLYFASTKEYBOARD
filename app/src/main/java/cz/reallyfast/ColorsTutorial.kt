package cz.reallyfast

import org.json.JSONObject

// Ukazka v Barvach ("?" v Zakladu): klid, klepani slova TOMOVNICE a ctyri tahy: jen ocas, jen stopa, jen uspesne slovo a
// nakonec vsechno. Klavesnice ma barvy uzivatele.

private const val COLOR_WORD = "tomovnice"
private const val COLOR_TAP_MS = 480L
private const val COLOR_SEGMENT_MS = 300L
private const val COLOR_STEP_MS = 16L

internal fun AppearanceActivity.showColorsHelp() {
    val colors = MacroTutorialColors(bg, field, AppColors.RAISED, text, dim, accent)
    val view = DemoStageView(this, colors, listOf(getString(R.string.colors_help_intro)), { "" }) { s, _ -> buildColors(s) }
    // Vypnuta cast tahu by v ukazce nebyla videt: tady jsou zapnute vsechny, vzhled zustava uzivatelsky.
    val json = JSONObject(RustBridge.settings.json.toString())
    json.put("swipe_trail", true)
    json.put("swipe_glow", true)
    if (json.optString("trail_extra") == "off") json.put("trail_extra", "none")
    view.keyboard.look = Settings(json)
    showDemoDialog(view, listOf(R.string.colors_help_name), emptyList())
}

/** Na klavesnici je videt jen cast tahu `part` (ONLY_*; 0 = vsechno) a zmizi obarveni z klepani. */
private fun showPart(kv: KeyboardView, part: Int) {
    kv.sampleOnly = part
    kv.paintIdx.fill(-1)
    kv.applyAppearance()
    kv.invalidate()
}

private fun AppearanceActivity.buildColors(s: DemoStageView) {
    val kv = s.keyboard
    // Slovo stylu Text pristane nad klavesami, ne ve vlastnim okne mimo ukazku.
    kv.flyLandY = kv.desiredHeight * 0.14f
    s.at(0L) {
        showPart(kv, 0)
        s.caption.text = getString(R.string.colors_help_rest)
        s.moveDot(s.centerPos(), 0L, 1L, jump = true)
    }
    val typeFrom = 2200L
    s.at(typeFrom - 200L) { s.caption.text = getString(R.string.colors_help_tap) }
    for ((i, c) in COLOR_WORD.withIndex()) {
        val t = typeFrom + i * COLOR_TAP_MS
        val down = t + COLOR_TAP_MS * 6 / 10
        s.at(t) { s.posOf(s.keyFor(c))?.let { s.moveDot(it, t, COLOR_TAP_MS * 6 / 10) } }
        s.at(down) {
            s.tapDot(down)
            s.pressKey(s.keyFor(c))
            s.field.text = COLOR_WORD.substring(0, i + 1).uppercase()
        }
    }
    var t = typeFrom + COLOR_WORD.length * COLOR_TAP_MS + 2000L
    t = colorSwipe(s, t, ONLY_TAIL, R.string.colors_help_tail, 1500L)
    t = colorSwipe(s, t, ONLY_TRACE, R.string.colors_help_trace, 1500L)
    t = colorSwipe(s, t, ONLY_WORD, R.string.colors_help_word, 3400L)
    t = colorSwipe(s, t, 0, R.string.colors_help_all, 3400L)
    s.endAt = t
}

/** Jeden tah pres cele slovo, ktery ukazuje jen `part`; vraci cas, kdy (po `after` ms dozniti) muze zacit dalsi. */
private fun AppearanceActivity.colorSwipe(s: DemoStageView, from: Long, part: Int, caption: Int, after: Long): Long {
    val kv = s.keyboard
    s.at(from) {
        showPart(kv, part)
        s.field.text = ""
        s.caption.text = getString(caption)
        s.posOf(s.keyFor(COLOR_WORD[0]))?.let { s.moveDot(it, from, 900L) }
    }
    val down = from + 1100L
    /** Prst v casti `f` mezi pismeny `i` a `i + 1` (souradnice sceny). */
    fun point(i: Int, f: Float): Pair<Float, Float>? {
        val a = s.posOf(s.keyFor(COLOR_WORD[i])) ?: return null
        val b = s.posOf(s.keyFor(COLOR_WORD[i + 1])) ?: return null
        return (a.first + (b.first - a.first) * f) to (a.second + (b.second - a.second) * f)
    }
    // Pocatek klavesnice ve scene, aby tah sel presne pod bodem.
    fun local(p: Pair<Float, Float>): Pair<Float, Float> = s.keyboardPos(0f, 0f).let { (p.first - it.first) to (p.second - it.second) }
    s.at(down) {
        s.holdDot(true)
        point(0, 0f)?.let { local(it) }?.let { kv.demoStrokeStart(it.first, it.second) }
    }
    val total = COLOR_SEGMENT_MS * (COLOR_WORD.length - 1)
    var step = COLOR_STEP_MS
    while (step < total + COLOR_STEP_MS) {
        val e = minOf(step, total)
        val at = down + e
        val i = minOf((e / COLOR_SEGMENT_MS).toInt(), COLOR_WORD.length - 2)
        val f = (e - i * COLOR_SEGMENT_MS) / COLOR_SEGMENT_MS.toFloat()
        s.at(at) {
            point(i, f)?.let {
                s.moveDot(it, at, 1L, jump = true)
                val p = local(it)
                kv.demoStrokeTo(p.first, p.second)
            }
        }
        step += COLOR_STEP_MS
    }
    val up = down + total + 60L
    s.at(up) {
        s.holdDot(false)
        kv.demoStrokeEnd()
        kv.glowWord(COLOR_WORD)
        s.field.text = COLOR_WORD.uppercase()
    }
    return up + after
}
