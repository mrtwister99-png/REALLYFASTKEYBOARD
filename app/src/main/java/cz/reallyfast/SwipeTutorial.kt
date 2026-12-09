package cz.reallyfast

import java.text.Normalizer

// Ukazky ve Swipe ("?"): I. psani tahem, II. mazani tahem, III. mezernik a oznacovani; skutecna klavesnice a bod, ktery tahne.

/** Klavesy slova pro tah: jen pismena, zdvojena pismena za sebou se slevaji (u tahu se na nich ceka). */
private fun wordKeys(s: DemoStageView, word: String): List<KeyboardView.Key> {
    val keys = ArrayList<KeyboardView.Key>()
    var last = ' '
    for (c in word) {
        val base = Normalizer.normalize(c.lowercase(), Normalizer.Form.NFD)[0]
        if (base !in 'a'..'z' || base == last) continue
        last = base
        s.keyFor(base)?.let { keys.add(it) }
    }
    return keys
}

internal fun SwipeActivity.showSwipeHelp() {
    val colors = MacroTutorialColors(bg, field, 0xFF2F2F36.toInt(), text, dim, accent)
    val erase = getString(R.string.swipe_help_sample)
    val select = getString(R.string.swipe_help_space_sample)
    val view = DemoStageView(
        this, colors,
        listOf(
            getString(R.string.swipe_help_intro), getString(R.string.swipe_help_erase_intro), getString(R.string.swipe_help_space_intro),
            getString(R.string.swipe_help_pinch_intro), getString(R.string.swipe_help_fan_intro),
        ),
        { if (it == 1) erase else if (it == 2) select else "" },
    ) { s, demo ->
        when (demo) {
            0 -> buildWords(s)
            1 -> buildErase(s, erase)
            2 -> buildSelect(s, select)
            3 -> buildPinch(s)
            else -> buildFan(s)
        }
    }
    showDemoDialog(
        view, listOf(R.string.swipe_name_1, R.string.swipe_name_2, R.string.swipe_name_3, R.string.swipe_name_4, R.string.swipe_name_5),
        listOf(R.string.swipe_help_tab_write, R.string.swipe_help_tab_erase, R.string.swipe_help_tab_space, R.string.swipe_help_tab_iv, R.string.swipe_help_tab_v),
    )
}

/** I.: dve slova tahem po skutecne klavesnici (skutecna stopa); na pismenech s diakritikou se ceka. */
private fun SwipeActivity.buildWords(s: DemoStageView) {
    val words = listOf(getString(R.string.swipe_help_word1), getString(R.string.swipe_help_word2))
    val total = KeyboardView.DEMO_SWIPE_MS
    var t0 = 1300L
    s.at(0L) {
        s.caption.text = getString(R.string.swipe_help_swiping)
        s.moveDot(s.centerPos(), 0L, 1L, jump = true)
    }
    for ((n, word) in words.withIndex()) {
        val start = t0
        val letters = ArrayList<Pair<Char, Boolean>>()
        var last = ' '
        for (c in word) {
            val base = Normalizer.normalize(c.lowercase(), Normalizer.Form.NFD)[0]
            if (base !in 'a'..'z' || base == last) continue
            last = base
            letters.add(base to (c.lowercaseChar() != base))
        }
        val segs = letters.size - 1
        val segMs = total / segs
        s.at(start - 800L) {
            s.caption.text = getString(R.string.swipe_help_swiping)
            s.posOf(wordKeys(s, word).firstOrNull())?.let { s.moveDot(it, start - 800L, 700L) }
        }
        s.at(start) {
            val pts = wordKeys(s, word)
            s.keyboard.runDemoPath(pts)
        }
        for (i in 1..segs) {
            val at = start + (i - 1) * segMs
            s.at(at) { s.posOf(wordKeys(s, word).getOrNull(i))?.let { s.moveDot(it, at, segMs) } }
            if (letters[i].second) s.at(at + segMs) {
                s.tapDot(at + segMs)
                s.caption.text = getString(R.string.swipe_help_held)
            }
        }
        s.at(start + total + 400L) {
            s.field.text = if (n == 0) word else s.field.text + " " + word
            s.caption.text = getString(R.string.swipe_help_written)
        }
        t0 = start + total + 2400L
    }
    s.endAt = t0
}

/** II.: dot drzi smazani a tahne doleva (text mizi zrychlene), pak zpet (text se vraci). */
private fun SwipeActivity.buildErase(s: DemoStageView, sample: String) {
    val back = { s.keyOfKind(KeyboardView.KIND_BACKSPACE) }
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
    s.at(backAt - 400L) { s.caption.text = getString(R.string.swipe_help_restoring) }
    s.at(backAt) { s.posOf(back())?.let { s.moveDot(it, backAt, backMs) } }
    val doneAt = backAt + backMs + 200L
    s.at(doneAt) {
        s.releaseKey(back())
        s.caption.text = getString(R.string.swipe_help_erase_done)
    }
    s.endAt = doneAt + 2400L
}

/** III.: drzeny mezernik a tah doleva oznacuje po slovech (veta, pak cely odstavec rychleji). */
private fun SwipeActivity.buildSelect(s: DemoStageView, sample: String) {
    val space = { s.keyOfKind(KeyboardView.KIND_SPACE) }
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

/** IV.: dva prsty dal od sebe se pritahnou a klavesnice se zmensi; pak naopak roztahnou a klavesnice naroste (zive). */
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
    s.at(endMoveAt + 300L) { s.caption.text = getString(R.string.swipe_help_pinch_done) }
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
        s.field.text = s.field.text + chosen[0]
        s.keyboard.demoFanClose()
    }
    return releaseAt
}

/** V.: vejir z leveho okraje (znak se vybere a napise), pak z praveho; nakonec poznamka, ze znaky jdou zvolit. */
private fun SwipeActivity.buildFan(s: DemoStageView) {
    s.at(0L) { s.moveDot(s.centerPos(), 0L, 1L, jump = true) }
    val leftEnd = fanRound(s, 300L, true, 2)
    val rightStart = leftEnd + 1500L
    s.at(rightStart - 100L) { s.field.text = s.field.text + " " }
    val rightEnd = fanRound(s, rightStart, false, 1)
    s.at(rightEnd + 600L) { s.caption.text = getString(R.string.swipe_help_fan_done) }
    s.endAt = rightEnd + 3600L
}
