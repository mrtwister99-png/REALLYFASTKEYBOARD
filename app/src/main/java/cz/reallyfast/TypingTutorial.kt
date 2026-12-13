package cz.reallyfast

// Ukazky v Psani ("?"): I. mezernik (posun kurzoru), II. kalkulacka, III. pridani kontaktu ze schranky, IV. lista predikci, V. krok zpet.

private const val LETTER_MS = 480L
private const val BAR_LETTER_MS = 360L

internal fun TypingActivity.showTypingHelp() {
    val colors = MacroTutorialColors(bg, field, 0xFF2F2F36.toInt(), text, dim, accent)
    val sample = getString(R.string.typing_help_sample)
    val calcText = getString(R.string.typing_help_calc_text) + " "
    val view = DemoStageView(
        this, colors,
        listOf(
            getString(R.string.typing_help_intro1), getString(R.string.typing_help_intro2), getString(R.string.typing_help_intro3),
            getString(R.string.typing_help_intro4), getString(R.string.typing_help_intro5),
        ),
        { if (it == 0) sample else if (it == 1) calcText else if (it == 3) getString(R.string.typing_help_bar_prefix) + " " else if (it == 4) getString(R.string.typing_help_undo_text) else "" },
    ) { s, demo ->
        when (demo) {
            0 -> buildSpace(s, sample)
            1 -> buildCalc(s, calcText)
            2 -> buildContact(s)
            3 -> buildBar(s)
            else -> buildUndo(s)
        }
    }
    showDemoDialog(
        view, listOf(R.string.typing_name_1, R.string.typing_name_2, R.string.typing_name_3, R.string.typing_name_4, R.string.typing_name_5),
        listOf(R.string.swipe_help_tab_write, R.string.swipe_help_tab_erase, R.string.swipe_help_tab_space, R.string.swipe_help_tab_iv, R.string.swipe_help_tab_v),
    )
}

/** Index konce slova, ve kterem nebo za kterym stoji kurzor `from` (kurzor skoci o cele slovo doprava). */
private fun nextWordEnd(text: String, from: Int): Int {
    var i = from
    while (i < text.length && !text[i].isLetterOrDigit()) i++
    while (i < text.length && text[i].isLetterOrDigit()) i++
    return i
}

/** I.: bod ze stredu pojede na mezernik, podrzi ho a tahne doleva (kurzor po znacich); pak rychly svih doprava (o cele slovo). */
private fun TypingActivity.buildSpace(s: DemoStageView, sample: String) {
    val space = { s.keyOfKind(KeyboardView.KIND_SPACE) }
    val d = resources.displayMetrics.density
    val steps = 17
    s.at(0L) {
        s.caption.text = getString(R.string.typing_help_space_hold)
        s.moveDot(s.centerPos(), 0L, 1L, jump = true)
    }
    s.at(1200L) { s.posOf(space())?.let { s.moveDot(it, 1200L, 800L) } }
    val leftAt = 2300L
    s.at(leftAt) {
        s.tapDot(leftAt)
        s.pressKey(space(), hold = true)
        s.caption.text = getString(R.string.typing_help_space_left)
        s.posOf(space())?.let { s.moveDot((it.first - 120f * d) to it.second, leftAt + 400L, 1500L) }
    }
    for (i in 1..steps) s.at(leftAt + 400L + i * 1500L / steps) { s.field.cursor = sample.length - i }
    val leftRelease = leftAt + 2200L
    s.at(leftRelease) { s.releaseKey(space()) }
    // Rychly svih doprava: kurzor skoci rovnou o cele slovo.
    val flickAt = leftRelease + 1300L
    s.at(flickAt - 700L) {
        s.caption.text = getString(R.string.typing_help_space_flick)
        s.posOf(space())?.let { s.moveDot((it.first - 40f * d) to it.second, flickAt - 700L, 500L) }
    }
    s.at(flickAt) {
        s.tapDot(flickAt)
        s.pressKey(space())
        s.posOf(space())?.let { s.moveDot((it.first + 110f * d) to it.second, flickAt, 220L) }
    }
    s.at(flickAt + 150L) { s.field.cursor = nextWordEnd(sample, sample.length - steps) }
    s.at(flickAt + 900L) { s.caption.text = getString(R.string.typing_help_space_done) }
    s.endAt = flickAt + 2600L
}

/** Jedno pocitani: bod napise vyraz po klavesach a v liste ukaze vysledek (pocita skutecne jadro klavesnice). */
private fun TypingActivity.typeExpression(s: DemoStageView, startAt: Long, base: String, expr: String): Long {
    for (i in expr.indices) {
        val t = startAt + i * LETTER_MS
        s.at(t) { s.posOf(s.keyFor(expr[i]))?.let { s.moveDot(it, t, LETTER_MS * 6 / 10) } }
        s.at(t + LETTER_MS * 6 / 10) {
            s.pressKey(s.keyFor(expr[i]))
            s.field.text = base + expr.substring(0, i + 1)
            val hit = RustBridge.calc(s.field.text, UiLang.get(this) == UiLang.CS)
            s.bar.setCalc(hit?.result)
            s.bar.setSuggestions(listOf("", "", ""))
        }
    }
    return startAt + expr.length * LETTER_MS
}

/** Klepnuti na vysledek v liste: vlozi se za priklad. */
private fun TypingActivity.pickResult(s: DemoStageView, pickAt: Long) {
    s.at(pickAt - 1300L) {
        s.caption.text = getString(R.string.typing_help_calc_pick)
        s.moveDot(s.barPos(3), pickAt - 1300L, 1100L)
    }
    s.at(pickAt) {
        s.tapDot(pickAt)
        val hit = RustBridge.calc(s.field.text, UiLang.get(this) == UiLang.CS)
        if (hit != null) s.field.text = s.field.text + hit.insert
        s.bar.setSuggestions(listOf("", "", ""))
    }
}

/** II.: nasobeni 66,6x10 a pod nim procenta 33%650; po kazdem se klepne na vysledek. */
private fun TypingActivity.buildCalc(s: DemoStageView, start: String) {
    val percentText = "\n" + getString(R.string.typing_help_percent_text) + " "
    s.at(0L) {
        s.caption.text = getString(R.string.typing_help_calc_write)
        s.moveDot(s.centerPos(), 0L, 1L, jump = true)
    }
    val firstEnd = typeExpression(s, 1200L, start, "66,6x10")
    val firstPick = firstEnd + 1500L
    pickResult(s, firstPick)
    // Pod prvni priklad se pripravi druhy radek a pise se dal.
    val secondAt = firstPick + 1200L
    s.at(secondAt - 100L) {
        s.field.text = s.field.text + percentText
        s.caption.text = getString(R.string.typing_help_percent_write)
    }
    val base2 = start + "66,6x10 = 666" + percentText
    val secondEnd = typeExpression(s, secondAt + 300L, base2, "33%650")
    val secondPick = secondEnd + 1500L
    pickResult(s, secondPick)
    s.at(secondPick + 300L) { s.caption.text = getString(R.string.typing_help_calc_done) }
    s.endAt = secondPick + 3000L
}

/** III.: napsane cislo se podrzi a zkopiruje, lista nabidne Do kontaktu, objevi se formular. */
private fun TypingActivity.buildContact(s: DemoStageView) {
    val number = getString(R.string.demo_contact_number)
    s.at(0L) {
        s.caption.text = getString(R.string.typing_help_contact_write)
        s.moveDot(s.centerPos(), 0L, 1L, jump = true)
    }
    val typeFrom = 1000L
    for (i in number.indices) {
        val t = typeFrom + i * 300L
        s.at(t) { s.posOf(s.keyFor(number[i]))?.let { s.moveDot(it, t, 180L) } }
        s.at(t + 190L) {
            s.pressKey(s.keyFor(number[i]))
            s.field.text = number.substring(0, i + 1)
        }
    }
    val holdAt = typeFrom + number.length * 300L + 900L
    s.at(holdAt - 800L) {
        s.caption.text = getString(R.string.typing_help_contact_hold)
        s.moveDot(s.fieldPos(s.field.spanCenterX(0, number.length)), holdAt - 800L, 700L)
    }
    s.at(holdAt) { s.holdDot(true) }
    s.at(holdAt + 700L) {
        s.holdDot(false)
        s.field.selStart = 0
        s.field.selEnd = number.length
        s.field.bubble = getString(R.string.typing_help_copy)
        s.field.invalidate()
    }
    val copyAt = holdAt + 1900L
    s.at(copyAt - 900L) { s.moveDot(s.fieldPos(s.field.bubbleCenterX()), copyAt - 900L, 800L) }
    s.at(copyAt) {
        s.tapDot(copyAt)
        s.field.bubble = null
        s.field.selStart = 0
        s.field.selEnd = 0
        s.bar.setOffer(number)
        s.bar.setSuggestions(listOf("", "", ""))
        s.caption.text = getString(R.string.typing_help_contact_offer)
    }
    val actAt = copyAt + 2300L
    s.at(actAt - 1000L) { s.moveDot(s.barPos(3), actAt - 1000L, 900L) }
    s.at(actAt) {
        s.tapDot(actAt)
        s.showForm(true)
        s.caption.text = getString(R.string.typing_help_contact_form)
    }
    val saveAt = actAt + 2400L
    s.at(saveAt - 1100L) { s.moveDot(s.formSavePos(), saveAt - 1100L, 1000L) }
    s.at(saveAt) {
        s.tapDot(saveAt)
        s.form.saveDown = true
    }
    s.endAt = saveAt + 1800L
}

/** IV.: pise se slovo, zadny ze tri navrhu nesedi, podrzenim jednoho se ukazou dalsi dva a vybere se z nich. */
private fun TypingActivity.buildBar(s: DemoStageView) {
    val prefix = getString(R.string.typing_help_bar_prefix) + " "
    val wrong = getString(R.string.typing_help_bar_partial)
    val right = getString(R.string.typing_help_bar_fallback1)
    val rest = getString(R.string.typing_help_bar_rest)
    // Lista s napsanym slovem uprostred; po podrzeni nabidne jine tvary.
    val offered = listOf(getString(R.string.typing_help_bar_side1), wrong, getString(R.string.typing_help_bar_side2))
    s.moreWords = listOf(right, getString(R.string.typing_help_bar_fallback2))
    s.at(0L) {
        s.caption.text = getString(R.string.typing_help_bar_write)
        s.moveDot(s.centerPos(), 0L, 1L, jump = true)
    }
    val typeFrom = 1000L
    for (i in wrong.indices) {
        val t = typeFrom + i * BAR_LETTER_MS
        s.at(t) { s.posOf(s.keyFor(wrong[i]))?.let { s.moveDot(it, t, BAR_LETTER_MS * 6 / 10) } }
        s.at(t + BAR_LETTER_MS * 6 / 10) {
            s.pressKey(s.keyFor(wrong[i]))
            val so = wrong.substring(0, i + 1)
            s.field.text = prefix + so
            s.bar.setSuggestions(if (i == wrong.lastIndex) offered else RustBridge.suggest(so, "", false))
        }
    }
    val holdAt = typeFrom + wrong.length * BAR_LETTER_MS + 1500L
    s.at(holdAt - 1300L) {
        s.caption.text = getString(R.string.typing_help_bar_none)
        s.moveDot(s.barPos(2), holdAt - 1300L, 1000L)
    }
    s.at(holdAt) {
        s.holdDot(true)
        s.caption.text = getString(R.string.typing_help_bar_more)
        s.showDemoMore(2)
    }
    s.at(holdAt + 900L) { s.holdDot(false) }
    val pickAt = holdAt + 2300L
    s.at(pickAt - 1000L) { s.moveDot(s.morePos(2, 0), pickAt - 1000L, 800L) }
    s.at(pickAt) {
        s.tapDot(pickAt)
        s.pickDemoMore(0)
    }
    s.at(pickAt + 300L) {
        s.hideDemoMore()
        s.field.text = prefix + right + " "
        s.bar.setSuggestions(listOf("", "", ""))
        s.caption.text = getString(R.string.typing_help_bar_done)
    }
    // Dopsani vety.
    val restFrom = pickAt + 1400L
    s.at(restFrom - 100L) { s.caption.text = getString(R.string.typing_help_bar_finish) }
    for (i in rest.indices) {
        val t = restFrom + i * BAR_LETTER_MS
        s.at(t) { s.posOf(s.keyFor(rest[i]))?.let { s.moveDot(it, t, BAR_LETTER_MS * 6 / 10) } }
        s.at(t + BAR_LETTER_MS * 6 / 10) {
            s.pressKey(s.keyFor(rest[i]))
            val so = rest.substring(0, i + 1)
            s.field.text = prefix + right + " " + so
            s.bar.setSuggestions(RustBridge.suggest(so.trimEnd('.'), right, false))
        }
    }
    s.endAt = restFrom + rest.length * BAR_LETTER_MS + 2800L
}

/** V.: text se dvojitym klepnutim a tahem uchytu oznaci a smaze; Shift drzeny jednim prstem + Smazat druhym ho vrati. */
private fun TypingActivity.buildUndo(s: DemoStageView) {
    val text = getString(R.string.typing_help_undo_text)
    val shift = { s.keyOfKind(KeyboardView.KIND_SHIFT) }
    val del = { s.keyOfKind(KeyboardView.KIND_BACKSPACE) }
    val word = text.indexOf(' ') + 1
    val wordEnd = text.indexOf(' ', word).let { if (it < 0) text.length else it }
    s.at(0L) {
        s.keyboard.hideUndoArrow()
        s.caption.text = getString(R.string.typing_help_undo_select)
        s.moveDot(s.fieldPos(s.field.spanCenterX(word, wordEnd)), 0L, 1L, jump = true)
    }
    // Dvojite klepnuti oznaci slovo.
    s.at(900L) { s.tapDot(900L) }
    s.at(1300L) {
        s.tapDot(1300L)
        s.field.selStart = word
        s.field.selEnd = wordEnd
    }
    // Tah uchytu: oznaceni se rozsiri doprava na konec a doleva na zacatek.
    val dragAt = 2200L
    s.at(dragAt) { s.moveDot(s.fieldPos(s.field.spanCenterX(wordEnd, wordEnd)), dragAt, 300L) }
    val steps = 8
    s.at(dragAt + 350L) { s.holdDot(true) }
    s.at(dragAt + 1350L) { s.holdDot(false) }
    s.at(dragAt + 400L) { s.moveDot(s.fieldPos(s.field.spanCenterX(text.length, text.length)), dragAt + 400L, 900L) }
    for (i in 1..steps) s.at(dragAt + 400L + i * 900L / steps) { s.field.selEnd = wordEnd + (text.length - wordEnd) * i / steps }
    val leftAt = dragAt + 1700L
    s.at(leftAt) { s.moveDot(s.fieldPos(s.field.spanCenterX(word, word)), leftAt, 300L) }
    s.at(leftAt + 350L) { s.holdDot(true) }
    s.at(leftAt + 1350L) { s.holdDot(false) }
    s.at(leftAt + 400L) { s.moveDot(s.fieldPos(s.field.spanCenterX(0, 0)), leftAt + 400L, 900L) }
    for (i in 1..steps) s.at(leftAt + 400L + i * 900L / steps) { s.field.selStart = word - word * i / steps }
    // Smazani oznaceneho textu.
    val delAt = leftAt + 2700L
    s.at(delAt - 1000L) {
        s.caption.text = getString(R.string.typing_help_undo_delete)
        s.posOf(del())?.let { s.moveDot(it, delAt - 1000L, 900L) }
    }
    s.at(delAt) {
        s.tapDot(delAt)
        s.pressKey(del())
        s.field.selStart = 0
        s.field.selEnd = 0
        s.field.text = ""
    }
    // Shift drzeny + Smazat druhym prstem = krok zpet.
    val holdAt = delAt + 2200L
    s.at(holdAt - 1000L) {
        s.caption.text = getString(R.string.typing_help_undo_combo)
        s.posOf(shift())?.let { s.moveDot(it, holdAt - 1000L, 900L) }
    }
    s.at(holdAt) {
        s.tapDot(holdAt)
        s.pressKey(shift(), hold = true)
    }
    // Druhy prst se objevi uprostred klavesnice a dojede na smazani.
    val secondAt = holdAt + 500L
    s.at(secondAt) { s.posOf(del())?.let { s.moveDot2(s.centerPos(), it, secondAt, 900L) } }
    val undoAt = secondAt + 1300L
    s.at(holdAt + 350L) { s.keyboard.showUndoArrow() }
    s.at(undoAt) {
        s.tapDot2(undoAt)
        s.keyboard.flyUndoArrow(false)
        s.field.text = text
        s.caption.text = getString(R.string.typing_help_undo_done)
    }
    s.at(undoAt + 900L) {
        s.releaseKey(shift())
        s.keyboard.hideUndoArrow()
        s.hideDot2()
    }
    s.endAt = undoAt + 3000L
}
