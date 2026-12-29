package cz.reallyfast

// Ukazky v Makrech ("?"): I. vytvoreni makra nad kopii okna "Nove makro", II. pouziti prikazu na klavesnici.

/** Barvy ukazek (stejne jako ostatni obrazovky nastaveni). */
internal class MacroTutorialColors(val bg: Int, val card: Int, val field: Int, val text: Int, val dim: Int, val accent: Int)

/** Vymysleny prikaz a text ukazky (nejsou to zadne skutecne udaje). */
private const val USE_COMMAND = "/email"
private const val USE_BODY = "tomovnice@klavesnice.cz"
private const val USE_LETTER_MS = 320L

/** Vyska kopie okna: stejna jako kopie obrazovek ve Slovniku. */
private const val FORM_DP = 370

internal fun MacrosActivity.showMacroHelp() {
    val colors = MacroTutorialColors(bg, field, AppColors.RAISED, text, dim, accent)
    val chat = getString(R.string.macro_help_chat).trimEnd() + " "
    val cut = chat.lastIndexOf(". ") + 2
    val start = chat.substring(0, cut)
    val line = chat.substring(cut) + USE_COMMAND
    val view = DemoStageView(
        this, colors, listOf(getString(R.string.macro_help_intro), getString(R.string.macro_help_intro2)), { if (it == 1) start else "" },
    ) { s, demo ->
        // I. hraje kopie okna, scena jen ceka.
        if (demo == 0) s.endAt = Long.MAX_VALUE / 2 else buildUse(s, start, line)
    }
    showDemoDialog(
        view, listOf(R.string.macro_name_1, R.string.macro_name_2),
        listOf(R.string.swipe_help_tab_write, R.string.swipe_help_tab_erase),
        mapOf(0 to ScreenDemoView(this, accent, text, FORM_DP) { buildForm(it) }),
    )
}

/** II.: ve zprave uz je prvni veta, bod dopise druhou s prikazem /email a mezernik ho promeni v ulozeny text. */
private fun MacrosActivity.buildUse(s: DemoStageView, start: String, line: String) {
    s.at(0L) {
        s.caption.text = getString(R.string.macro_help_use)
        s.moveDot(s.centerPos(), 0L, 1L, jump = true)
    }
    for (i in line.indices) {
        val t = 900L + i * USE_LETTER_MS
        s.at(t) { s.posOf(s.keyFor(line[i]))?.let { s.moveDot(it, t, USE_LETTER_MS * 6 / 10) } }
        s.at(t + USE_LETTER_MS * 6 / 10) {
            s.pressKey(s.keyFor(line[i]))
            s.field.text = start + line.substring(0, i + 1)
        }
    }
    val typed = 900L + line.length * USE_LETTER_MS
    s.at(typed + 300L) { s.posOf(s.keyFor(' '))?.let { s.moveDot(it, typed + 300L, 700L) } }
    val space = typed + 1100L
    s.at(space) {
        s.tapDot(space)
        s.pressKey(s.keyFor(' '))
        val done = start + line.dropLast(USE_COMMAND.length) + USE_BODY
        s.field.text = "$done "
        s.field.underStart = done.length - USE_BODY.length
        s.field.underEnd = done.length
        s.caption.text = getString(R.string.macro_help_done)
    }
    s.at(space + 2800L) { s.caption.text = getString(R.string.macro_help_cmd_hint) }
    s.endAt = space + 5600L
}
