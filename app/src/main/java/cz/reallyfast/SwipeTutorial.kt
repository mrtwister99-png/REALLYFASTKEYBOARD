package cz.reallyfast

import java.text.Normalizer

// Ukazky ve Swipe ("?"): I. psani tahem, II. tah s diakritikou a zdvojenymi pismeny, III. mazani tahem,
// IV. posun kurzoru, V. oznacovani, VI. vejir znaku, VII. velikost, VIII. uprava slova; skutecna klavesnice a bod, ktery tahne.

internal fun SwipeActivity.showSwipeHelp() {
    val colors = MacroTutorialColors(bg, field, AppColors.RAISED, text, dim, accent)
    val erase = getString(R.string.swipe_help_sample)
    val move = getString(R.string.swipe_help_cursor_sample)
    val select = getString(R.string.swipe_help_space_sample)
    val view = DemoStageView(
        this, colors,
        listOf(
            getString(R.string.swipe_help_classic_intro), getString(R.string.swipe_help_intro), getString(R.string.swipe_help_erase_intro),
            getString(R.string.swipe_help_cursor_intro), getString(R.string.swipe_help_space_intro),
            getString(R.string.swipe_help_fan_intro), getString(R.string.swipe_help_pinch_intro),
            getString(R.string.swipe_help_edit_intro),
        ),
        { if (it == 2) erase else if (it == 3) move else if (it == 4) select else "" },
    ) { s, demo ->
        when (demo) {
            0 -> buildClassic(s)
            1 -> buildWords(s)
            2 -> buildErase(s, erase)
            3 -> buildCursor(s, move)
            4 -> buildSelect(s, select)
            5 -> buildFan(s)
            6 -> buildPinch(s)
            else -> buildEdit(s)
        }
    }
    // Za vejirem jeste stranka s poznamkou o vlastnich znacich.
    view.outro = getString(R.string.swipe_help_fan_outro)
    view.outroDemo = 5
    showDemoDialog(
        view,
        listOf(
            R.string.swipe_name_1, R.string.swipe_name_2, R.string.swipe_name_3, R.string.swipe_name_4, R.string.swipe_name_5,
            R.string.swipe_name_6, R.string.swipe_name_7, R.string.swipe_name_8,
        ),
        listOf(
            R.string.swipe_help_tab_write, R.string.swipe_help_tab_erase, R.string.swipe_help_tab_space, R.string.swipe_help_tab_iv,
            R.string.swipe_help_tab_v, R.string.swipe_help_tab_vi, R.string.swipe_help_tab_vii,
            R.string.swipe_help_tab_viii,
        ),
    )
}

/** Doba tahu mezi dvema pismeny, cekani na pismenu s diakritikou a kdy se behem nej pismeno zmeni. */
private const val SEGMENT_MS = 650L
private const val WAIT_MS = 1600L
private const val CHANGE_MS = 900L
private const val STEP_MS = 16L
/** Doba jednoho useku u klasickeho tahu (bez zastavovani). */
private const val CLASSIC_SEGMENT_MS = 330L
/** Prodleva mezi radky pri chozeni kurzoru nahoru a dolu. */
private const val LINE_STEP_MS = 600L

/** Stred klavesy pismene `c` v souradnicich klavesnice; null, kdyz na rozlozeni neni. */
private fun center(s: DemoStageView, c: Char): Pair<Float, Float>? =
    s.keyFor(c)?.let { (it.vx + it.vw / 2f) to (it.y + it.h / 2f) }

/** I.: klasicky tah, dve slova jednim plynulym tahem bez zastaveni; slovo se napise po zvednuti prstu. */
private fun SwipeActivity.buildClassic(s: DemoStageView) {
    val words = listOf(getString(R.string.swipe_help_classic_word1), getString(R.string.swipe_help_classic_word2))
    s.at(0L) {
        s.caption.text = getString(R.string.swipe_help_swiping)
        s.moveDot(s.centerPos(), 0L, 1L, jump = true)
    }
    var t = 1400L
    var written = ""
    for (word in words) {
        val approach = t - 800L
        s.at(approach) {
            s.caption.text = getString(R.string.swipe_help_swiping)
            s.posOf(s.keyFor(word[0]))?.let { s.moveDot(it, approach, 700L) }
        }
        val down = t
        s.at(down) {
            s.tapDot(down)
            center(s, word[0])?.let { s.keyboard.demoStrokeStart(it.first, it.second) }
        }
        val total = CLASSIC_SEGMENT_MS * (word.length - 1)
        var step = STEP_MS
        while (step < total + STEP_MS) {
            val e = minOf(step, total)
            val at = down + step
            val i = minOf((e / CLASSIC_SEGMENT_MS).toInt(), word.length - 2)
            val f = (e - i * CLASSIC_SEGMENT_MS) / CLASSIC_SEGMENT_MS.toFloat()
            s.at(at) {
                val from = s.posOf(s.keyFor(word[i]))
                val to = s.posOf(s.keyFor(word[i + 1]))
                if (from != null && to != null) {
                    s.moveDot((from.first + (to.first - from.first) * f) to (from.second + (to.second - from.second) * f), at, 1L, jump = true)
                }
                val a = center(s, word[i])
                val b = center(s, word[i + 1])
                if (a != null && b != null) s.keyboard.demoStrokeTo(a.first + (b.first - a.first) * f, a.second + (b.second - a.second) * f)
            }
            step += STEP_MS
        }
        written = if (written.isEmpty()) word else "$written $word"
        val done = written
        t += total + 200L
        s.at(t) {
            s.keyboard.demoStrokeEnd()
            s.field.text = done
            s.caption.text = getString(R.string.swipe_help_classic_written)
        }
        t += 2400L
    }
    s.endAt = t
}

/**
 * II.: dve slova tahem po skutecne klavesnici. Tah je pomaly a v poli pribyvaji pismena; na pismenu s diakritikou
 * se bod prepne do drzeni, pocka a pismeno se pred ocima zmeni (y na y s carkou).
 */
private fun SwipeActivity.buildWords(s: DemoStageView) {
    val words = listOf(getString(R.string.swipe_help_word1), getString(R.string.swipe_help_word2))
    s.at(0L) {
        s.caption.text = getString(R.string.swipe_help_swiping)
        s.moveDot(s.centerPos(), 0L, 1L, jump = true)
    }
    var t = 1400L
    var written = ""
    for (word in words) {
        // Pismena tahu: zaklad bez diakritiky a skutecny znak; zdvojena za sebou se slevaji.
        val letters = ArrayList<Pair<Char, Char>>()
        for (c in word.lowercase()) {
            val base = Normalizer.normalize(c.toString(), Normalizer.Form.NFD)[0]
            if (base !in 'a'..'z' || letters.lastOrNull()?.first == base) continue
            letters.add(base to c)
        }
        val before = if (written.isEmpty()) "" else "$written "
        val typed = StringBuilder()
        fun show(mark: Boolean) {
            s.field.text = before + typed
            s.field.underStart = if (mark) s.field.text.length - 1 else 0
            s.field.underEnd = if (mark) s.field.text.length else 0
        }
        val approach = t - 800L
        s.at(approach) {
            s.caption.text = getString(R.string.swipe_help_swiping)
            s.posOf(s.keyFor(letters[0].first))?.let { s.moveDot(it, approach, 700L) }
        }
        val down = t
        s.at(down) {
            s.tapDot(down)
            center(s, letters[0].first)?.let { s.keyboard.demoStrokeStart(it.first, it.second) }
        }
        for ((i, letter) in letters.withIndex()) {
            val (base, real) = letter
            if (i > 0) {
                val from = letters[i - 1].first
                val start = t
                s.at(start) { s.posOf(s.keyFor(base))?.let { s.moveDot(it, start, SEGMENT_MS) } }
                var step = STEP_MS
                while (step <= SEGMENT_MS) {
                    val q = step / SEGMENT_MS.toFloat()
                    val e = q * q * (3f - 2f * q)
                    s.at(start + step) {
                        val a = center(s, from)
                        val b = center(s, base)
                        if (a != null && b != null) s.keyboard.demoStrokeTo(a.first + (b.first - a.first) * e, a.second + (b.second - a.second) * e)
                    }
                    step += STEP_MS
                }
                t += SEGMENT_MS
            }
            s.at(t) {
                typed.append(base)
                show(false)
            }
            if (real != base) {
                s.at(t) {
                    s.holdDot(true)
                    s.caption.text = getString(R.string.swipe_help_held, base.toString(), real.toString())
                }
                s.at(t + CHANGE_MS) {
                    typed.setCharAt(typed.length - 1, real)
                    show(true)
                    s.caption.text = getString(R.string.swipe_help_got, base.toString(), real.toString())
                }
                s.at(t + WAIT_MS) {
                    s.holdDot(false)
                    s.caption.text = getString(R.string.swipe_help_swiping)
                }
                t += WAIT_MS
            }
        }
        written = before + word
        val done = written
        s.at(t + 200L) {
            s.keyboard.demoStrokeEnd()
            s.field.text = done
            s.field.underStart = 0
            s.field.underEnd = 0
            s.caption.text = getString(R.string.swipe_help_written)
        }
        t += 2600L
    }
    s.endAt = t
}

/** III.: dot drzi smazani a tahne doleva (text mizi zrychlene), pak zpet (text se vraci). */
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

/** Index konce slova, ve kterem nebo za kterym stoji kurzor `from` (kurzor skoci o cele slovo doprava). */
private fun nextWordEnd(text: String, from: Int): Int {
    var i = from
    while (i < text.length && !text[i].isLetterOrDigit()) i++
    while (i < text.length && text[i].isLetterOrDigit()) i++
    return i
}

/**
 * IV.: tah po mezerniku doleva (kurzor po znacich), rychly svih doprava (o cele slovo) a nakonec tah od mezerniku
 * nahoru a zpatky dolu pod vychozi bod (kurzor po radcich).
 */
private fun SwipeActivity.buildCursor(s: DemoStageView, sample: String) {
    val space = { s.keyOfKind(KIND_SPACE) }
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
    // Po radcich: prst se polozi na mezernik a hned tahne (bez cekani, jinak by se oznacovalo).
    val touchAt = flickAt + 1600L
    s.at(touchAt - 900L) {
        s.caption.text = getString(R.string.swipe_help_cursor_touch)
        s.posOf(space())?.let { s.moveDot(it, touchAt - 900L, 700L) }
    }
    s.at(touchAt) {
        s.tapDot(touchAt)
        s.pressKey(space(), hold = true)
        s.posOf(space())?.let { s.showAnchor(it) }
    }
    val upAt = touchAt + 900L
    s.at(upAt) {
        s.caption.text = getString(R.string.swipe_help_cursor_up)
        s.posOf(space())?.let { s.moveDot(it.first to (it.second - 90f * d), upAt, 800L) }
    }
    // Sloupec, ve kterem kurzor stoji po svihu; pri chozeni po radcich se drzi.
    val starts = listOf(0) + sample.indices.filter { sample[it] == '\n' }.map { it + 1 }
    val after = nextWordEnd(sample, sample.length - steps)
    val row = starts.indexOfLast { it <= after }
    val column = after - starts[row]
    fun place(line: Int): Int {
        val end = if (line + 1 < starts.size) starts[line + 1] - 1 else sample.length
        return minOf(starts[line] + column, end)
    }
    var t = upAt + 600L
    for (line in row - 1 downTo 0) {
        s.at(t) { s.field.cursor = place(line) }
        t += LINE_STEP_MS
    }
    val downAt = t + 1000L
    s.at(downAt) {
        s.caption.text = getString(R.string.swipe_help_cursor_down)
        s.posOf(space())?.let { s.moveDot(it.first to (it.second + 22f * d), downAt, 1100L) }
    }
    var back = downAt + 1100L
    for (line in 1 until starts.size) {
        s.at(back) { s.field.cursor = place(line) }
        back += LINE_STEP_MS
    }
    val liftAt = back + 800L
    s.at(liftAt) {
        s.releaseKey(space())
        s.hideAnchor()
        s.caption.text = getString(R.string.typing_help_space_done)
    }
    s.endAt = liftAt + 2200L
}

/** V.: drzeny mezernik a tah doleva oznacuje po slovech (veta, pak cely odstavec rychleji). */
private fun SwipeActivity.buildSelect(s: DemoStageView, sample: String) {
    val space = { s.keyOfKind(KIND_SPACE) }
    val d = resources.displayMetrics.density
    val starts = sample.indices.filter { it == 0 || sample[it - 1] == ' ' }
    val sentenceFrom = sample.lastIndexOf(". ", sample.length - 2) + 2
    val sentenceWords = starts.count { it >= sentenceFrom }.coerceAtLeast(1)
    s.at(0L) {
        s.caption.text = getString(R.string.swipe_help_space_hold)
        s.moveDot(s.centerPos(), 0L, 1L, jump = true)
    }
    s.at(1200L) { s.posOf(space())?.let { s.moveDot(it, 1200L, 800L) } }
    val pressAt = 2200L
    s.at(pressAt) {
        s.tapDot(pressAt)
        s.pressKey(space(), hold = true)
    }
    val dragAt = pressAt + 900L
    val sentenceMs = 340L
    val paragraphMs = 190L
    val sentenceEnd = dragAt + sentenceWords * sentenceMs
    val paragraphEnd = sentenceEnd + 700L + (starts.size - sentenceWords) * paragraphMs
    s.at(dragAt) {
        s.caption.text = getString(R.string.swipe_help_space_select)
        s.posOf(space())?.let { s.moveDot((it.first - 90f * d) to it.second, dragAt, sentenceEnd - dragAt) }
    }
    for (i in 1..sentenceWords) s.at(dragAt + i * sentenceMs) {
        s.field.selStart = starts[starts.size - i]
        s.field.selEnd = sample.length
    }
    s.at(sentenceEnd + 300L) {
        s.caption.text = getString(R.string.swipe_help_space_paragraph)
        s.posOf(space())?.let { s.moveDot((it.first - 150f * d) to it.second, sentenceEnd + 300L, paragraphEnd - sentenceEnd - 300L) }
    }
    for (i in sentenceWords + 1..starts.size) s.at(sentenceEnd + 700L + (i - sentenceWords) * paragraphMs) {
        s.field.selStart = starts[starts.size - i]
        s.field.selEnd = sample.length
    }
    s.at(paragraphEnd + 500L) {
        s.releaseKey(space())
        s.caption.text = getString(R.string.swipe_help_space_done)
    }
    s.endAt = paragraphEnd + 2800L
}

/**
 * VIII.: slovo po tahu a potom starsi slovo ve vete: z mezerniku na cisla a zpatky, prepsat v liste, Enter ulozi.
 */
private fun SwipeActivity.buildEdit(s: DemoStageView) {
    val space = { s.keyOfKind(KIND_SPACE) }
    val enter = { s.keyOfKind(KIND_ENTER) }
    val hint = getString(R.string.fix_word_hint)

    /** Gesto od casu `from`, dopsani `add` za `word` a ulozeni; `done` upravi text v poli. Vraci cas konce. */
    fun edit(from: Long, word: String, add: String, done: (String) -> Unit): Long {
        s.at(from) { s.posOf(space())?.let { s.moveDot(it, from, 800L) } }
        val down = from + 1000L
        s.at(down) {
            s.tapDot(down)
            s.pressKey(space(), hold = true)
            s.caption.text = getString(R.string.swipe_help_edit_up)
        }
        s.at(down + 300L) {
            val x = s.posOf(space())?.first
            val top = s.posOf(s.keyboard.keys.minByOrNull { it.y })?.second
            if (x != null && top != null) s.moveDot(x to top, down + 300L, 650L)
        }
        val back = down + 1050L
        s.at(back) {
            s.caption.text = getString(R.string.swipe_help_edit_back)
            s.posOf(space())?.let { s.moveDot(it, back, 650L) }
        }
        val open = back + 800L
        s.at(open) {
            s.releaseKey(space())
            s.bar.showSearch(word, emptyList(), hint)
            s.caption.text = getString(R.string.swipe_help_edit_type)
        }
        val type = open + 1300L
        for ((i, c) in add.withIndex()) {
            val t = type + i * SEGMENT_MS
            s.at(t) { s.posOf(s.keyFor(c))?.let { s.moveDot(it, t, 450L) } }
            s.at(t + 500L) {
                s.pressKey(s.keyFor(c))
                s.bar.showSearch(word + add.substring(0, i + 1), emptyList(), hint)
            }
        }
        val save = type + add.length * SEGMENT_MS + 1100L
        s.at(save - 800L) {
            s.caption.text = getString(R.string.swipe_help_edit_enter)
            s.posOf(enter())?.let { s.moveDot(it, save - 800L, 650L) }
        }
        s.at(save) {
            s.tapDot(save)
            s.pressKey(enter())
            s.bar.markConfirmed()
            s.bar.hideSearch()
            done(word + add)
        }
        s.at(save + 900L) {
            s.caption.text = getString(R.string.swipe_help_edit_saved)
            s.bar.setStatus(getString(R.string.word_corrected, word + add))
            s.keyboard.showSavedWord(word + add)
        }
        return save + 4600L
    }

    // Slovo napsane tahem.
    val word = getString(R.string.swipe_help_edit_word)
    s.at(0L) {
        s.caption.text = getString(R.string.swipe_help_swiping)
        s.moveDot(s.centerPos(), 0L, 1L, jump = true)
    }
    s.at(300L) { s.posOf(s.keyFor(word[0]))?.let { s.moveDot(it, 300L, 700L) } }
    val down = 1100L
    s.at(down) {
        s.holdDot(true)
        center(s, word[0])?.let { s.keyboard.demoStrokeStart(it.first, it.second) }
    }
    val total = CLASSIC_SEGMENT_MS * (word.length - 1)
    var step = STEP_MS
    while (step < total + STEP_MS) {
        val e = minOf(step, total)
        val i = minOf((e / CLASSIC_SEGMENT_MS).toInt(), word.length - 2)
        val f = (e - i * CLASSIC_SEGMENT_MS) / CLASSIC_SEGMENT_MS.toFloat()
        val at = down + e
        s.at(at) {
            val a = center(s, word[i])
            val b = center(s, word[i + 1])
            if (a != null && b != null) {
                val x = a.first + (b.first - a.first) * f
                val y = a.second + (b.second - a.second) * f
                s.moveDot(s.keyboardPos(x, y), at, 1L, jump = true)
                s.keyboard.demoStrokeTo(x, y)
            }
        }
        step += STEP_MS
    }
    val up = down + total + 60L
    s.at(up) {
        s.holdDot(false)
        s.keyboard.demoStrokeEnd()
        s.field.text = "$word "
        s.bar.setSuggestions(listOf(word, "", ""), 0)
    }
    val second = edit(up + 1500L, word, getString(R.string.swipe_help_edit_add)) { s.field.text = "$it " }

    // Starsi slovo uprostred vety.
    val sentence = getString(R.string.swipe_help_edit_text)
    val picked = getString(R.string.swipe_help_edit_pick)
    val start = sentence.indexOf(picked).coerceAtLeast(0)
    val end = start + picked.length
    s.at(second) {
        s.bar.setSuggestions(listOf("", "", ""))
        s.field.text = sentence
        s.field.cursor = sentence.length
        s.caption.text = getString(R.string.swipe_help_edit_tap)
        s.moveDot(s.fieldPos(s.field.spanCenterX(start, end)), second, 900L)
    }
    s.at(second + 1100L) {
        s.tapDot(second + 1100L)
        s.field.cursor = end
        s.field.underStart = start
        s.field.underEnd = end
    }
    s.endAt = edit(second + 2300L, picked, getString(R.string.swipe_help_edit_pick_add)) {
        s.field.text = sentence.replaceRange(start, end, it)
        s.field.cursor = start + it.length
        s.field.underEnd = start + it.length
    } - 1000L
}

/** VII.: dva prsty dal od sebe se pritahnou a klavesnice se zmensi; pak naopak roztahnou a klavesnice naroste (zive). */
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

/** VI.: vejir z leveho okraje (znak se vybere a napise), pak z praveho; dokola. */
private fun SwipeActivity.buildFan(s: DemoStageView) {
    s.at(0L) { s.moveDot(s.centerPos(), 0L, 1L, jump = true) }
    val leftEnd = fanRound(s, 300L, true, 2)
    val rightStart = leftEnd + 1500L
    s.at(rightStart - 100L) { s.field.text += " " }
    val rightEnd = fanRound(s, rightStart, false, 1)
    s.at(rightEnd + 600L) { s.caption.text = getString(R.string.swipe_help_fan_done) }
    s.endAt = rightEnd + 3600L
}
