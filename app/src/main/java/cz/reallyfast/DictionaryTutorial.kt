package cz.reallyfast

import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

// Ukazky ve Slovniku ("?"): I. az III. pridani slova na skutecne klavesnici, IV. uceni z textu a V. procisteni nad kopii obrazovky.

private const val LETTER_MS = 520L

/** Vyska kopie obrazovky: okno je pak skoro stejne vysoke jako u ukazek s klavesnici. */
private const val SCREEN_DP = 370

internal fun DictionaryActivity.showDictionaryHelp() {
    val word = getString(R.string.dict_help_word)
    val prefix = getString(R.string.dict_help_prefix) + " "
    val typed = getString(R.string.dict_help_typed)
    val hint = getString(R.string.add_word_hint)
    val colors = MacroTutorialColors(bg, field, AppColors.RAISED, text, dim, accent)
    val view = DemoStageView(
        this, colors,
        listOf(getString(R.string.dict_help_intro1), getString(R.string.dict_help_intro2), getString(R.string.dict_help_intro3),
            getString(R.string.dict_help_intro4), getString(R.string.dict_help_intro5)),
        { if (it == 1) prefix else if (it == 2) getString(R.string.dict_help_prev_text) else "" },
    ) { s, demo ->
        when (demo) {
            0 -> buildNewWord(s, word, hint)
            1 -> buildWrittenWord(s, prefix, typed)
            2 -> buildPrevWord(s)
            // IV. a V. hraje kopie obrazovky, scena jen ceka.
            else -> s.endAt = Long.MAX_VALUE / 2
        }
    }
    showDemoDialog(
        view, listOf(R.string.dict_name_1, R.string.dict_name_2, R.string.dict_name_3, R.string.dict_name_4, R.string.dict_name_5),
        listOf(R.string.swipe_help_tab_write, R.string.swipe_help_tab_erase, R.string.swipe_help_tab_space, R.string.swipe_help_tab_iv, R.string.swipe_help_tab_v),
        mapOf(
            3 to ScreenDemoView(this, accent, text, SCREEN_DP) { buildLearn(it) },
            4 to ScreenDemoView(this, accent, text, SCREEN_DP) { buildCleanup(it) },
        ),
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
        s.posOf(s.keyOfKind(KIND_ENTER))?.let { s.moveDot(it, enterAt - 700L, 600L) }
    }
    s.at(enterAt) {
        s.tapDot(enterAt)
        s.pressKey(s.keyOfKind(KIND_ENTER))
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

/** Kopie zacatku obrazovky Slovnik: dve tlacitka a seznam slov. */
private class DictScreen(val learn: TextView, val cleanup: TextView, val list: LinearLayout)

private fun DictionaryActivity.dictScreen(s: ScreenDemoView): DictScreen {
    val box = s.content
    box.background = rounded(bg, dp(14f).toFloat())
    box.setPadding(dp(8f), dp(12f), dp(8f), dp(12f))
    val card = cardBox(box)
    val learn = buttonRow(card, getString(R.string.dictionary_learn_text), accent) {}
    val cleanup = buttonRow(card, getString(R.string.dictionary_cleanup), accent) {}
    return DictScreen(learn, cleanup, section(box, getString(R.string.sec_dictionary)))
}

private fun DictionaryActivity.paintWords(list: LinearLayout, words: List<Pair<String, Int>>) {
    list.removeAllViews()
    for ((word, count) in words) {
        val row = LinearLayout(this)
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(0, dp(8f), 0, dp(8f))
        row.addView(label(word, 16f), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(label("$count\u00d7", 13f, dim))
        list.addView(row, rowParams())
    }
}

/** Okno nad kopii obrazovky; obsah a tlacitka prida volajici. */
private fun DictionaryActivity.overlayCard(s: ScreenDemoView, title: Int): LinearLayout {
    val card = LinearLayout(this)
    card.orientation = LinearLayout.VERTICAL
    card.background = rounded(AppColors.RAISED, dp(18f).toFloat())
    card.setPadding(dp(18f), dp(16f), dp(18f), dp(10f))
    card.addView(label(getString(title), 17f), rowParams())
    s.overlay.addView(card, FrameLayout.LayoutParams(dp(270f), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
    s.overlay.visibility = View.VISIBLE
    return card
}

private fun closeOverlay(s: ScreenDemoView) {
    s.overlay.removeAllViews()
    s.overlay.visibility = View.GONE
}

private fun DictionaryActivity.overlayButton(card: LinearLayout, caption: String): TextView {
    val b = label(caption, 15f, accent)
    b.gravity = Gravity.END
    b.setPadding(0, dp(14f), 0, dp(10f))
    card.addView(b, rowParams())
    return b
}

/** IV.: vlozit text, Naucit; slova pribudou v seznamu a hlaska rekne kolik. */
private fun DictionaryActivity.buildLearn(s: ScreenDemoView) {
    val screen = dictScreen(s)
    val before = listOf(getString(R.string.dict_help_word) to 3)
    paintWords(screen.list, before)
    var input: TextView? = null
    var go: TextView? = null
    s.at(0L) { s.caption.text = getString(R.string.dict_learn_open) }
    s.tap(1600L, { screen.learn }) {
        val card = overlayCard(s, R.string.dictionary_learn_text)
        val field = label("", 15f)
        field.hint = getString(R.string.learn_text_hint)
        field.setHintTextColor(dim)
        field.minLines = 3
        field.background = rounded(this.field, dp(12f).toFloat())
        field.setPadding(dp(12f), dp(10f), dp(12f), dp(10f))
        card.addView(field, rowParams().also { it.topMargin = dp(12f) })
        input = field
        go = overlayButton(card, getString(R.string.learn_text_go))
    }
    s.at(2200L) { s.caption.text = getString(R.string.dict_learn_paste) }
    s.tap(3700L, { input ?: s.overlay }) { input?.text = getString(R.string.dict_learn_sample) }
    s.tap(6600L, { go ?: s.overlay }) {
        closeOverlay(s)
        // Slova z dict_learn_sample: jmeno je v textu dvakrat.
        val learned = getString(R.string.dict_learn_words).split(',')
        paintWords(screen.list, listOf(learned[0] to 2) + learned.drop(1).map { it to 1 } + before)
        s.caption.text = getString(R.string.learn_text_done, learned.size + 1, learned.size)
    }
    s.at(9400L) { s.caption.text = getString(R.string.dict_learn_done, getString(R.string.dict_learn_words).substringBefore(',')) }
    s.endAt = 12000L
}

/** V.: navrzene preklepy se zaskrtnou a odeberou, jmeno, ktere je v poradku, zustane. */
private fun DictionaryActivity.buildCleanup(s: ScreenDemoView) {
    val screen = dictScreen(s)
    // Dvojice "slovo=podobne"; posledni je v poradku a necha se.
    val pairs = getString(R.string.dict_clean_pairs).split(',').map { it.substringBefore('=') to it.substringAfter('=') }
    val kept = listOf(pairs.last().first to 2, getString(R.string.dict_help_word) to 3)
    paintWords(screen.list, pairs.dropLast(1).map { it.first to 1 } + kept)
    val rows = ArrayList<TextView>()
    var remove: TextView? = null
    fun paint(checked: Int) {
        for ((i, row) in rows.withIndex()) {
            row.text = (if (i < checked) "\u2611  " else "\u2610  ") + getString(R.string.cleanup_item, pairs[i].first, pairs[i].second)
            row.setTextColor(if (i < checked) accent else text)
        }
        remove?.text = getString(R.string.cleanup_remove, checked)
        remove?.setTextColor(if (checked > 0) accent else dim)
    }
    s.at(0L) { s.caption.text = getString(R.string.dict_clean_open) }
    s.tap(1600L, { screen.cleanup }) {
        val card = overlayCard(s, R.string.dictionary_cleanup)
        for (i in pairs.indices) {
            val row = label("", 14f)
            row.setPadding(0, dp(12f), 0, dp(12f))
            card.addView(row, rowParams())
            rows.add(row)
        }
        remove = overlayButton(card, "")
        paint(0)
    }
    s.at(2200L) { s.caption.text = getString(R.string.dict_clean_check) }
    for (i in 0 until pairs.size - 1) s.tap(4200L + i * 1300L, { rows.getOrNull(i) ?: s.overlay }) { paint(i + 1) }
    val leaveAt = 4200L + pairs.size * 1300L
    s.at(leaveAt - 600L) { s.caption.text = getString(R.string.dict_clean_keep, pairs.last().first) }
    s.tap(leaveAt + 2200L, { remove ?: s.overlay }) {
        closeOverlay(s)
        paintWords(screen.list, kept)
        s.caption.text = getString(R.string.dict_clean_done)
    }
    s.endAt = leaveAt + 5000L
}
