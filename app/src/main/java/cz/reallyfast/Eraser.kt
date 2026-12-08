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
/** Maze; sila = podil plne rychlosti. */
internal const val LOOK_SLOW = 1
/** Turbo po dlouhem drzeni na maximu. */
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
 * Guma s plynulou rychlosti: cim dal od klavesy smazani, tim rychleji se mazou znaky po jednom (od nuly do 100 %
 * na hranici). Kdyz prst zustane na maximu dlouho, zrychli se jeste mnohonasobne. Tah zpet text plynule vraci.
 *
 * `geo` = [pocatecni poloha prstu (zaporna, na klavese smazani), hranice 100 %] v px od vnitrni hrany klavesy
 * dovnitr klavesnice. `startCut` = kolik znaku z `before` je ted v editoru (mene nez cele, kdyz uz drzeni pred
 * tahem neco smazalo).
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
    /** Kdy se naposled mazalo (nebo mazani zacalo) a odkdy je prst na maximu (-1 = neni). */
    private var last = -1L
    private var maxSince = -1L
    /** Poloha prstu a rozsah textu v okamziku obratky zpet. */
    private var turnAt = 0f
    private var turnCut = startCut
    private var turbo = false

    override val expectedBefore: String get() = before.substring(0, cut)
    override val expectedAfter: String get() = after
    override val look: Int
        get() = when {
            returning -> LOOK_BACK
            speed() <= 0f -> LOOK_NONE
            turbo -> LOOK_FAST
            else -> LOOK_SLOW
        }

    /** Podil plne rychlosti podle polohy prstu, 0..1. */
    private fun speed(): Float = if (geo[1] <= 0f) 0f else (finger / geo[1]).coerceIn(0f, 1f)

    override fun strength(now: Long): Float {
        if (!returning) return speed()
        val span = turnAt - geo[0]
        return if (span <= 1f) 1f else ((turnAt - finger) / span).coerceIn(0f, 1f)
    }

    private fun show(newCut: Int) {
        if (newCut == cut) return
        editor.begin()
        if (newCut < cut) editor.deleteBefore(cut - newCut) else editor.insert(before.substring(cut, newCut), false)
        cut = newCut
        editor.end()
    }

    private fun stop() {
        last = -1L
        maxSince = -1L
        turbo = false
    }

    /** Za jak dlouho po predchozim smazani prijde dalsi (ms). */
    private fun interval(): Long =
        if (turbo) TURBO_EVERY_MS else (1000f / (FULL_PER_SECOND * speed())).toLong().coerceIn(1000L / FULL_PER_SECOND.toLong(), SLOWEST_MS)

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
        } else if (speed() > 0f) {
            if (last < 0) last = now
            if (speed() >= 1f) {
                if (maxSince < 0) maxSince = now
            } else {
                maxSince = -1L
                turbo = false
            }
        } else {
            stop()
        }
        return delay(now)
    }

    override fun tick(now: Long): Long {
        if (!returning && last >= 0 && cut > 0) {
            if (maxSince >= 0 && now - maxSince >= TURBO_AFTER_MS) turbo = true
            if (now - last >= interval()) {
                var next = text.previous(cut)
                // Turbo maze po vice znacich najednou (porad po celych znacich).
                if (turbo) repeat(TURBO_CHARS - 1) { next = text.previous(next) }
                show(next)
                last = now
            }
        }
        return delay(now)
    }

    private fun delay(now: Long): Long = if (returning || last < 0 || cut <= 0) -1L else max(1L, last + interval() - now)

    override fun release() = stop()

    override fun restoreAll() {
        stop()
        show(before.length)
    }

    companion object {
        /** Plna rychlost (znaku za sekundu), nejdelsi pauza u zacatku a turbo po dlouhem drzeni na maximu. */
        const val FULL_PER_SECOND = 20f
        const val SLOWEST_MS = 700L
        const val TURBO_AFTER_MS = 3000L
        const val TURBO_EVERY_MS = 25L
        const val TURBO_CHARS = 4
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
    override val look: Int get() = if (gone) LOOK_SLOW else LOOK_NONE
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
