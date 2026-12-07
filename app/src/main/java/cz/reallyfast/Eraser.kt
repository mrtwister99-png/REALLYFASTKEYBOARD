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

/** Stav pro barvu linky na natazene klavese. */
internal const val LOOK_NONE = 0
internal const val LOOK_SLOW = 1
internal const val LOOK_FAST = 2
internal const val LOOK_BACK = 3

/** Bezici gesto (s textem pred kurzorem, nebo s vyberem). */
internal interface EraserGesture {
    /** Prst je `u` px od vnitrni hrany klavesy smazani dovnitr klavesnice. Vraci za kolik ms zavolat `tick` (-1 = netreba). */
    fun move(u: Float, now: Long): Long
    fun tick(now: Long): Long
    /** Prst pusten: zustane presne to, co je videt; zadny dalsi krok. */
    fun release()
    /** Vrati vychozi stav (preruseni gesta). */
    fun restoreAll()
    /** Co prave ukazat na klavese (LOOK_*) a jak vyrazne (0..1). */
    val look: Int
    fun strength(now: Long): Float
    /** Co ma byt prave ted pred a za kurzorem; podle toho se pozna, zda text nezmenil nekdo jiny. */
    val expectedBefore: String
    val expectedAfter: String
}

/** Hranice znaku vnimanych uzivatelem (emoji ani znak s diakritikou se nerozrizne). */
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
}

/**
 * Guma se dvema stupni: za prvnim bodem se mazou znaky po jednom pomalu, za druhym rychle (porad po jednom).
 * Tah zpet text plynule vraci.
 *
 * `geo` = [pocatecni poloha prstu (zaporna, na klavese smazani), zacatek 1. stupne, zacatek 2. stupne, konec osy]
 * v px od vnitrni hrany klavesy dovnitr klavesnice. `startCut` = kolik znaku z `before` je ted v editoru
 * (mene nez cele, kdyz uz drzeni pred tahem neco smazalo).
 */
internal class EraserSession(
    private val editor: EraserEditor,
    private val before: String,
    private val after: String,
    startCut: Int,
    private val geo: FloatArray,
    private val threshold: Float,
) : EraserGesture {
    private val text = EraserText(before)

    /** Kolik znaku z `before` je ted v editoru. */
    var cut = startCut
        private set

    private var returning = false
    private var extreme = geo[0]
    private var finger = geo[0]
    private var stage = LOOK_NONE
    private var stageSince = 0L
    private var next = -1L
    /** Poloha prstu a rozsah textu v okamziku obratky zpet. */
    private var turnAt = 0f
    private var turnCut = startCut

    override val expectedBefore: String get() = before.substring(0, cut)
    override val expectedAfter: String get() = after
    override val look: Int get() = if (returning) LOOK_BACK else stage

    override fun strength(now: Long): Float {
        fun part(v: Float, from: Float, to: Float) = if (to <= from) 1f else ((v - from) / (to - from)).coerceIn(0f, 1f)
        if (returning) return part(turnAt - finger, 0f, turnAt - geo[0])
        // Linka sili s drahou prstu i s dobou, po kterou ve stupni zustava.
        return when (stage) {
            LOOK_SLOW -> max(part(finger, geo[1], geo[2]), part((now - stageSince).toFloat(), 0f, GROW_MS))
            LOOK_FAST -> max(part(finger, geo[2], geo[3]), part((now - stageSince).toFloat(), 0f, GROW_MS))
            else -> 0f
        }
    }

    private fun show(newCut: Int) {
        if (newCut == cut) return
        editor.begin()
        if (newCut < cut) editor.deleteBefore(cut - newCut) else editor.insert(before.substring(cut, newCut), false)
        cut = newCut
        editor.end()
    }

    private fun stop() {
        next = -1L
        stage = LOOK_NONE
    }

    override fun move(u: Float, now: Long): Long {
        finger = u
        if (!returning) {
            if (u > extreme) {
                extreme = u
            } else if (extreme - u > threshold) {
                // Obratka: mazani hned stoji a od tohoto mista se text vraci.
                returning = true
                turnAt = extreme
                turnCut = cut
                extreme = u
                stop()
            }
        } else if (u < extreme) {
            extreme = u
        } else if (u - extreme > threshold) {
            returning = false
            extreme = u
        }
        if (returning) {
            val span = turnAt - geo[0]
            val back = if (span <= 1f) 1f else ((turnAt - u) / span).coerceIn(0f, 1f)
            show(max(cut, text.ceil(turnCut + ((before.length - turnCut) * back + 0.5f).toInt())))
        } else {
            val now2 = when {
                u >= geo[2] -> LOOK_FAST
                u >= geo[1] -> LOOK_SLOW
                else -> LOOK_NONE
            }
            if (now2 != stage) {
                stage = now2
                stageSince = now
                next = when (now2) {
                    LOOK_SLOW -> now + SLOW_FIRST_MS
                    LOOK_FAST -> now + FAST_EVERY_MS
                    else -> -1L
                }
            }
        }
        return delay(now)
    }

    override fun tick(now: Long): Long {
        if (!returning && next >= 0 && now >= next) {
            show(text.previous(cut))
            next = if (cut <= 0) -1L else now + if (stage == LOOK_FAST) FAST_EVERY_MS else SLOW_EVERY_MS
        }
        return delay(now)
    }

    private fun delay(now: Long): Long = if (next < 0) -1L else max(1L, next - now)

    override fun release() {
        next = -1L
    }

    override fun restoreAll() {
        stop()
        show(before.length)
    }

    companion object {
        const val SLOW_FIRST_MS = 160L
        const val SLOW_EVERY_MS = 220L
        const val FAST_EVERY_MS = 45L
        private const val GROW_MS = 1500f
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
    override val look: Int get() = if (gone) LOOK_FAST else LOOK_NONE
    override fun strength(now: Long): Float = 1f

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
