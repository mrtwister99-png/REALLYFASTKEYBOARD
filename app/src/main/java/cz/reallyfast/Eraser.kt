package cz.reallyfast

import java.text.BreakIterator
import kotlin.math.max
import kotlin.math.min

// Natahovaci mazani: cista logika bez Androidu (testuje se v EraserTest). Zony nejsou prikazy "smaz": poloha prstu
// urcuje, kolik z PUVODNIHO textu ma prave chybet. Vsechen text se drzi jen v pameti po dobu gesta.

/** Co guma potrebuje od editoru. Delky jsou v jednotkach UTF-16, stejne jako u InputConnection. */
internal interface EraserEditor {
    fun begin()
    fun end()
    fun deleteBefore(units: Int)
    fun deleteAfter(units: Int)
    /** Vlozi text na kurzor; `cursorBefore` = kurzor zustane pred vlozenym textem. */
    fun insert(text: String, cursorBefore: Boolean)
    fun deleteSelection()
    fun restoreSelection(text: String)
}

/** Bezici gesto (s textem pred kurzorem, nebo s vyberem). */
internal interface EraserGesture {
    /** Prst je `u` px od vnitrni hrany klavesy smazani dovnitr klavesnice. Vraci za kolik ms zavolat `tick` (-1 = netreba). */
    fun move(u: Float, now: Long): Long
    fun tick(now: Long): Long
    /** Prst pusten: zustane presne to, co je videt; zadny dalsi krok. */
    fun release()
    /** Vrati vychozi stav (preruseni gesta). */
    fun restoreAll()
    /** Co ma byt prave ted pred a za kurzorem; podle toho se pozna, zda text nezmenil nekdo jiny. */
    val expectedBefore: String
    val expectedAfter: String
}

/** Hranice slov, vet a znaku vnimanych uzivatelem (emoji ani znak s diakritikou se nerozrizne). */
internal class EraserText(private val s: String) {
    private val characters = BreakIterator.getCharacterInstance().also { it.setText(s) }

    /** Nejblizsi hranice znaku na pozici `pos` nebo za ni. */
    fun ceil(pos: Int): Int {
        if (pos <= 0) return 0
        if (pos >= s.length) return s.length
        return if (characters.isBoundary(pos)) pos else characters.following(pos).let { if (it == BreakIterator.DONE) s.length else it }
    }

    /** Hranice o jeden znak pred `pos`. */
    fun previous(pos: Int): Int {
        if (pos <= 0) return 0
        val p = characters.preceding(min(pos, s.length))
        return if (p == BreakIterator.DONE) 0 else p
    }

    private fun floor(pos: Int): Int = if (pos <= 0 || characters.isBoundary(pos)) max(0, pos) else previous(pos)

    private fun isWord(c: Char) = c.isLetterOrDigit() || c == '\'' || c == '’' || c == '_' || Character.getType(c) == Character.NON_SPACING_MARK.toInt()

    /** Kam az se zkrati text konciciho na `end`, kdyz se smaze jedno slovo (i s mezerou za nim). */
    fun wordCut(end: Int): Int {
        var i = end
        while (i > 0 && s[i - 1].isWhitespace()) i--
        if (i == 0) return 0
        // Interpunkce na konci patri ke slovu, na kterem visi ("pozdeji." se smaze cele).
        while (i > 0 && !s[i - 1].isWhitespace() && !isWord(s[i - 1])) i--
        while (i > 0 && isWord(s[i - 1])) i--
        return floor(i)
    }

    /**
     * Zacatek vety, ktera konci (nebo je rozepsana) na `end`. Prave dopsana tecka a mezera patri k dokoncene vete,
     * predchozi veta zustava.
     */
    fun sentenceCut(end: Int): Int {
        var i = end
        while (i > 0 && s[i - 1].isWhitespace()) i--
        var j = i
        var terminated = false
        while (j > 0 && (s[j - 1] in TERMINATORS || s[j - 1] in CLOSERS)) {
            if (s[j - 1] in TERMINATORS) terminated = true
            j--
        }
        var at = if (terminated) j else i
        while (at > 0 && !startsSentence(at)) at--
        return floor(at)
    }

    private fun startsSentence(at: Int): Boolean {
        if (s[at - 1] == '\n') return true
        if (!s[at - 1].isWhitespace() || (at < s.length && s[at].isWhitespace())) return false
        var k = at - 1
        while (k > 0 && s[k - 1].isWhitespace()) {
            if (s[k - 1] == '\n') return true
            k--
        }
        while (k > 0 && s[k - 1] in CLOSERS) k--
        return k > 0 && s[k - 1] in TERMINATORS
    }

    private companion object {
        const val TERMINATORS = ".!?…"
        const val CLOSERS = "\"')]»“”’"
    }
}

/**
 * Guma nad textem pred kurzorem (a v krajni zone nad celym polem).
 *
 * `geo` = [pocatecni poloha prstu (zaporna, na klavese smazani), konec 1. zony, konec 2., konec 3., konec 4., konec 5.]
 * v px od vnitrni hrany klavesy dovnitr klavesnice. `startCut` = kolik znaku z `before` je ted v editoru
 * (mene nez cele, kdyz uz drzeni pred tahem neco smazalo).
 */
internal class EraserSession(
    private val editor: EraserEditor,
    private val before: String,
    private val after: String,
    startCut: Int,
    private val geo: FloatArray,
    private val allowAll: Boolean,
    private val threshold: Float,
) : EraserGesture {
    private val text = EraserText(before)
    private val wordEnd = text.wordCut(startCut)
    private val sentenceEnd = min(text.sentenceCut(startCut), wordEnd)

    /** Kolik znaku z `before` je ted v editoru a zda je schovany i text za kurzorem. */
    var cut = startCut
        private set
    var afterGone = false
        private set

    private var returning = false
    private var extreme = geo[0]
    private var zone = 0
    private var autoCut = wordEnd
    private var autoStart = -1L
    private var autoNext = -1L
    private var allAt = -1L

    override val expectedBefore: String get() = before.substring(0, cut)
    override val expectedAfter: String get() = if (afterGone) "" else after

    private fun zoneOf(u: Float): Int = when {
        u < 0f -> 0
        u < geo[1] -> 1
        u < geo[2] -> 2
        u < geo[3] -> 3
        u < geo[4] -> 4
        else -> 5
    }

    /** Kolik textu ma byt videt pri navratu prstu do polohy `u` (plynule mezi zonami). */
    private fun returnCut(u: Float): Int {
        fun between(u0: Float, c0: Int, u1: Float, c1: Int): Int =
            if (u1 <= u0) c1 else (c0 + (c1 - c0) * ((u - u0) / (u1 - u0)).coerceIn(0f, 1f)).toInt()
        val start = min(geo[0], -1f)
        return when {
            u <= start -> before.length
            u < 0f -> between(start, before.length, 0f, wordEnd)
            u < geo[1] -> wordEnd
            u < geo[2] -> between(geo[1], wordEnd, geo[2], sentenceEnd)
            u < geo[4] -> sentenceEnd
            else -> if (allowAll) between(geo[4], sentenceEnd, geo[5], 0) else sentenceEnd
        }
    }

    private fun show(newCut: Int, newAfterGone: Boolean) {
        if (newCut == cut && newAfterGone == afterGone) return
        editor.begin()
        if (newAfterGone != afterGone && after.isNotEmpty()) {
            if (newAfterGone) editor.deleteAfter(after.length) else editor.insert(after, true)
        }
        if (newCut < cut) editor.deleteBefore(cut - newCut)
        else if (newCut > cut) editor.insert(before.substring(cut, newCut), false)
        cut = newCut
        afterGone = newAfterGone
        editor.end()
    }

    private fun stopTimers() {
        autoStart = -1L
        autoNext = -1L
        allAt = -1L
    }

    override fun move(u: Float, now: Long): Long {
        var turned = false
        if (!returning) {
            if (u > extreme) {
                extreme = u
            } else if (extreme - u > threshold) {
                returning = true
                extreme = u
            }
        } else if (u < extreme) {
            extreme = u
        } else if (u - extreme > threshold) {
            returning = false
            extreme = u
            turned = true
        }
        val z = zoneOf(u)
        if (returning) {
            // Zpatecka: automaticke mazani hned stoji a text se jen vraci.
            stopTimers()
            zone = z
            val back = max(cut, text.ceil(returnCut(u)))
            show(back, afterGone && back == 0 && z == 5)
        } else {
            val entered = z != zone || turned
            zone = z
            if (entered) {
                stopTimers()
                // Po obratce zpet dopredu se nic nevraci, jen pripadne domaze; pri prostem postupu plati presne rozsah zony.
                fun target(c: Int) = if (turned) min(cut, c) else c
                when (z) {
                    1 -> show(target(wordEnd), false)
                    2 -> {
                        show(target(wordEnd), false)
                        autoCut = cut
                        autoStart = now + AUTO_DELAY_MS
                        autoNext = autoStart
                    }
                    3, 4 -> show(target(sentenceEnd), false)
                    5 -> {
                        show(target(sentenceEnd), false)
                        if (allowAll) allAt = now + ALL_DELAY_MS
                    }
                }
            }
        }
        return delay(now)
    }

    override fun tick(now: Long): Long {
        if (!returning && zone == 2 && autoNext >= 0 && now >= autoNext) {
            autoCut = text.previous(autoCut)
            show(autoCut, false)
            // Zacina pomalu a plynule zrychluje.
            val q = ((now - autoStart) / AUTO_RAMP_MS.toFloat()).coerceIn(0f, 1f)
            autoNext = if (autoCut > 0) now + (AUTO_SLOW_MS - (AUTO_SLOW_MS - AUTO_FAST_MS) * q).toLong() else -1L
        }
        if (!returning && zone == 5 && allAt >= 0 && now >= allAt) {
            allAt = -1L
            show(0, true)
        }
        return delay(now)
    }

    private fun delay(now: Long): Long {
        val next = if (autoNext >= 0) autoNext else allAt
        return if (next < 0) -1L else max(1L, next - now)
    }

    override fun release() = stopTimers()

    override fun restoreAll() {
        stopTimers()
        show(before.length, false)
    }

    companion object {
        const val AUTO_DELAY_MS = 350L
        const val AUTO_SLOW_MS = 160L
        const val AUTO_FAST_MS = 28L
        const val AUTO_RAMP_MS = 3000L
        const val ALL_DELAY_MS = 250L
    }
}

/** Guma s oznacenym textem: tah smaze vyber, navrat na klavesu smazani ho vrati i s oznacenim. */
internal class EraserSelectionSession(
    private val editor: EraserEditor,
    private val before: String,
    private val selected: String,
    private val after: String,
) : EraserGesture {
    var gone = false
        private set

    override val expectedBefore: String get() = before
    override val expectedAfter: String get() = after

    private fun show(newGone: Boolean) {
        if (newGone == gone) return
        editor.begin()
        if (newGone) editor.deleteSelection() else editor.restoreSelection(selected)
        gone = newGone
        editor.end()
    }

    override fun move(u: Float, now: Long): Long {
        show(u >= 0f)
        return -1L
    }

    override fun tick(now: Long): Long = -1L

    override fun release() {}

    override fun restoreAll() = show(false)
}
