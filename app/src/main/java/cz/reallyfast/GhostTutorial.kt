package cz.reallyfast

// Ukazka v Soukromi ("?"): ghost mode.

internal fun PrivacyActivity.showGhostHelp() {
    val colors = MacroTutorialColors(bg, field, AppColors.RAISED, text, dim, accent)
    val view = DemoStageView(
        this, colors, listOf(getString(R.string.typing_help_intro_ghost, RustBridge.settings.ghostMinutes)), { "" },
    ) { s, _ -> buildGhost(s) }
    showDemoDialog(view, listOf(R.string.typing_name_6), emptyList())
}

/** Dvojklep na makra zapne ghost mode, chvili se pise a zkopirovane slovo se nikam neulozi. */
private fun SettingsScreen.buildGhost(s: DemoStageView) {
    val text = getString(R.string.typing_help_ghost_text)
    val space = { s.keyOfKind(KIND_SPACE) }
    val macro = { s.keyOfKind(KIND_MACRO) }
    val d = resources.displayMetrics.density
    s.at(0L) {
        s.caption.text = getString(R.string.typing_help_ghost_tap)
        s.moveDot(s.centerPos(), 0L, 1L, jump = true)
    }
    s.at(700L) { s.moveDot(s.posOf(macro()) ?: s.centerPos(), 700L, 900L) }
    s.at(1800L) {
        s.tapDot(1800L)
        s.pressKey(macro())
    }
    val onAt = 2150L
    val duration = Ghost.durationMs(RustBridge.settings.ghostMinutes)
    s.at(onAt) {
        s.tapDot(onAt)
        s.pressKey(macro())
        s.keyboard.showGhost(Ghost.clock(duration))
        s.caption.text = getString(R.string.typing_help_ghost_on)
    }
    // Psani zacne, az probehne hlaska v mezerniku.
    val typeFrom = onAt + 3200L
    for (i in text.indices) {
        val t = typeFrom + i * BAR_LETTER_MS
        s.at(t) { s.posOf(s.keyFor(text[i]))?.let { s.moveDot(it, t, BAR_LETTER_MS * 6 / 10) } }
        s.at(t + BAR_LETTER_MS * 6 / 10) {
            s.pressKey(s.keyFor(text[i]))
            s.field.text = text.substring(0, i + 1)
        }
    }
    val typed = typeFrom + text.length * BAR_LETTER_MS
    // Posledni slovo se oznaci mezernikem a zkopiruje.
    val word = text.lastIndexOf(' ') + 1
    val toSpace = typed + 600L
    s.at(toSpace) {
        s.caption.text = getString(R.string.typing_help_ghost_copy)
        s.posOf(space())?.let { s.moveDot(it, toSpace, 700L) }
    }
    val holdAt = toSpace + 900L
    s.at(holdAt) { s.pressKey(space(), hold = true) }
    s.at(holdAt + 600L) { s.posOf(space())?.let { s.moveDot((it.first - 60f * d) to it.second, holdAt + 600L, 600L) } }
    s.at(holdAt + 1200L) {
        s.field.selStart = word
        s.field.selEnd = text.length
    }
    s.at(holdAt + 1700L) { s.releaseKey(space()) }
    val toClip = holdAt + 2100L
    s.at(toClip) { s.moveDot(s.clipPos(), toClip, 900L) }
    val copyAt = toClip + 1100L
    s.at(copyAt) {
        s.tapDot(copyAt)
        s.keyboard.showCopiedNotice()
        s.field.selStart = 0
        s.field.selEnd = 0
    }
    s.at(copyAt + 2800L) { s.caption.text = getString(R.string.typing_help_ghost_done) }
    // Odpocet bezi po sekundach po celou dobu ukazky.
    val end = copyAt + 4800L
    var sec = 1L
    while (onAt + sec * 1000L < end) {
        val left = duration - sec * 1000L
        s.at(onAt + sec * 1000L) { s.keyboard.setGhostClock(Ghost.clock(left)) }
        sec++
    }
    s.endAt = end
}
