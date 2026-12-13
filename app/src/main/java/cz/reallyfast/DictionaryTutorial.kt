package cz.reallyfast

// Ukazky pridani slova do slovniku (Slovnik -> "?"): skutecna klavesnice a lista, bod, ktery klepe.

private const val LETTER_MS = 520L

/** Ukazky I (nove slovo) a II (napsane slovo) pro dialog ve Slovniku. */
internal fun DictionaryActivity.showDictionaryHelp() {
    val word = getString(R.string.dict_help_word)
    val prefix = getString(R.string.dict_help_prefix) + " "
    val typed = getString(R.string.dict_help_typed)
    val hint = getString(R.string.add_word_hint)
    val colors = MacroTutorialColors(bg, field, 0xFF2F2F36.toInt(), text, dim, accent)
    val view = DemoStageView(
        this, colors,
        listOf(getString(R.string.dict_help_intro1), getString(R.string.dict_help_intro2), getString(R.string.dict_help_intro3)),
        { if (it == 1) prefix else if (it == 2) getString(R.string.dict_help_prev_text) else "" },
    ) { s, demo ->
        when (demo) {
            0 -> buildNewWord(s, word, hint)
            1 -> buildWrittenWord(s, prefix, typed)
            else -> buildPrevWord(s)
        }
    }
    showDemoDialog(
        view, listOf(R.string.dict_name_1, R.string.dict_name_2, R.string.dict_name_3),
        listOf(R.string.swipe_help_tab_write, R.string.swipe_help_tab_erase, R.string.swipe_help_tab_space),
    )
}

/** I.: prazdne pole; bod ze stredu pojede na plus, slovo se pise do listy, Enter. */
private fun DictionaryActivity.buildNewWord(s: DemoStageView, word: String, hint: String) {
    s.at(0L) {
        s.caption.text = getString(R.string.dict_help_empty)
        s.moveDot(s.centerPos(), 0L, 1L, jump = true)
    }
    s.at(1300L) {
        s.caption.text = getString(R.string.dict_help_tap_plus)
        s.moveDot(s.barPos(0), 1300L, 900L)
    }
    val plusAt = 2400L
    s.at(plusAt) {
        s.tapDot(plusAt)
        s.bar.spinPlus()
        s.bar.showSearch("", emptyList(), hint)
    }
    val typeFrom = 3300L
    s.at(typeFrom - 100L) { s.caption.text = getString(R.string.dict_help_type_word) }
    for (i in word.indices) {
        val t = typeFrom + i * LETTER_MS
        s.at(t) { s.posOf(s.keyFor(word[i]))?.let { s.moveDot(it, t, LETTER_MS * 6 / 10) } }
        s.at(t + LETTER_MS * 6 / 10) {
            s.pressKey(s.keyFor(word[i]))
            s.bar.showSearch(word.substring(0, i + 1), emptyList(), hint)
        }
    }
    val enterAt = typeFrom + word.length * LETTER_MS + 500L
    s.at(enterAt - 700L) {
        s.caption.text = getString(R.string.dict_help_press_enter)
        s.posOf(s.keyOfKind(KeyboardView.KIND_ENTER))?.let { s.moveDot(it, enterAt - 700L, 600L) }
    }
    s.at(enterAt) {
        s.tapDot(enterAt)
        s.pressKey(s.keyOfKind(KeyboardView.KIND_ENTER))
        s.bar.markConfirmed()
        s.bar.hideSearch()
    }
    s.at(enterAt + 1700L) {
        s.caption.text = getString(R.string.dict_help_done)
        s.bar.setStatus(getString(R.string.word_added, word))
        s.keyboard.showSavedWord(word)
    }
    s.endAt = enterAt + 7200L
}

/** II.: v poli je rozepsana veta, dopise se posledni slovo a bod pojede z posledniho pismene na plus. */
private fun DictionaryActivity.buildWrittenWord(s: DemoStageView, prefix: String, word: String) {
    s.at(0L) { s.caption.text = getString(R.string.dict_help_writing) }
    val typeFrom = 900L
    for (i in word.indices) {
        val t = typeFrom + i * LETTER_MS
        s.at(t) { s.posOf(s.keyFor(word[i]))?.let { s.moveDot(it, t, if (i == 0) 1L else LETTER_MS * 6 / 10, jump = i == 0) } }
        s.at(t + LETTER_MS * 6 / 10) {
            s.pressKey(s.keyFor(word[i]))
            val so = word.substring(0, i + 1)
            s.field.text = prefix + so
            s.bar.setSuggestions(listOf("", so, ""))
        }
    }
    val plusAt = typeFrom + word.length * LETTER_MS + 1400L
    s.at(plusAt - 1200L) {
        s.caption.text = getString(R.string.dict_help_tap_plus_written)
        s.moveDot(s.barPos(0), plusAt - 1200L, 1000L)
    }
    s.at(plusAt) {
        s.tapDot(plusAt)
        s.bar.spinPlus()
        s.bar.setStatus(getString(R.string.word_added, word))
        s.keyboard.showSavedWord(word)
        s.caption.text = getString(R.string.dict_help_done_written)
    }
    // Druha cast: stejna veta, bod ze stredu pojede na slovo, klepne do nej a plusem se prida cele slovo.
    val picked = getString(R.string.dict_help_pick_word)
    val sentence = prefix + word
    val at = sentence.indexOf(picked).coerceAtLeast(0)
    val second = plusAt + 5600L
    s.at(second) {
        s.bar.setSuggestions(listOf("", "", ""))
        s.field.cursor = -1
        s.caption.text = getString(R.string.dict_help_pick)
        s.moveDot(s.centerPos(), second, 1L, jump = true)
    }
    val wordAt = second + 1300L
    s.at(second + 200L) { s.moveDot(s.fieldPos(s.field.spanCenterX(at, at + picked.length)), second + 200L, 1000L) }
    s.at(wordAt) {
        s.tapDot(wordAt)
        s.field.cursor = at + picked.length * 5 / 7
    }
    val plus2 = wordAt + 2300L
    s.at(plus2 - 1100L) {
        s.caption.text = getString(R.string.dict_help_tap_plus_written)
        s.moveDot(s.barPos(0), plus2 - 1100L, 1000L)
    }
    s.at(plus2) {
        s.tapDot(plus2)
        s.bar.spinPlus()
        s.bar.setStatus(getString(R.string.word_added, picked))
        s.keyboard.showSavedWord(picked)
        s.caption.text = getString(R.string.dict_help_done_pick)
    }
    s.endAt = plus2 + 5600L
}

/** III.: veta je napsana, kurzor stoji na jejim konci; klepnuti do drive napsaneho slova ho podtrhne a plus ho prida. */
private fun DictionaryActivity.buildPrevWord(s: DemoStageView) {
    val sentence = getString(R.string.dict_help_prev_text)
    val picked = getString(R.string.dict_help_prev_word)
    val at = sentence.indexOf(picked).coerceAtLeast(0)
    val end = at + picked.length
    s.at(0L) {
        s.caption.text = getString(R.string.dict_help_prev_tap)
        s.moveDot(s.centerPos(), 0L, 1L, jump = true)
    }
    s.at(300L) { s.moveDot(s.fieldPos(s.field.spanCenterX(at, end)), 300L, 1100L) }
    val tapAt = 1700L
    s.at(tapAt) {
        s.tapDot(tapAt)
        s.field.cursor = end
        s.field.underStart = at
        s.field.underEnd = end
        s.caption.text = getString(R.string.dict_help_prev_under)
    }
    val plusAt = tapAt + 2400L
    s.at(plusAt - 1100L) {
        s.caption.text = getString(R.string.dict_help_tap_plus_written)
        s.moveDot(s.barPos(0), plusAt - 1100L, 1000L)
    }
    s.at(plusAt) {
        s.tapDot(plusAt)
        s.bar.spinPlus()
        s.bar.setStatus(getString(R.string.word_added, picked))
        s.keyboard.showSavedWord(picked)
        s.field.underStart = 0
        s.field.underEnd = 0
        s.caption.text = getString(R.string.dict_help_prev_done)
    }
    s.endAt = plusAt + 5600L
}
