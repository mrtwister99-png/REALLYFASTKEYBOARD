package cz.reallyfast

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator

// Svetlo mezi dlazdicemi profilu: stara zhasne, profily po ceste po sobe bliknou a nova se rozsviti.

/** Casovani behu svetla bez Androidu (test SlotLightTest). Casy jsou v ms od klepnuti. */
internal object SlotRun {
    /** Za jak dlouho po predchozi dlazdici se rozsveci dalsi. */
    const val STEP_MS = 120L
    const val OUT_MS = 200L
    private const val BLINK_IN = 80L
    private const val BLINK_OUT = 210L
    private const val ARRIVE_MS = 260L

    fun total(from: Int, to: Int): Long = maxOf(OUT_MS, STEP_MS * kotlin.math.abs(to - from) + ARRIVE_MS)

    /** Svetlo dlazdice `i` (0..1); `start` je jeji svetlo v okamziku klepnuti. */
    fun light(i: Int, from: Int, to: Int, start: Float, t: Long): Float {
        val fading = start * (1f - (t.toFloat() / OUT_MS).coerceIn(0f, 1f))
        val between = if (to > from) i in (from + 1)..to else i in to until from
        if (!between) return fading
        val age = t - STEP_MS * kotlin.math.abs(i - from)
        val run = when {
            age <= 0L -> 0f
            i == to -> smooth(age.toFloat() / ARRIVE_MS)
            age < BLINK_IN -> age.toFloat() / BLINK_IN
            else -> 1f - smooth((age - BLINK_IN).toFloat() / BLINK_OUT)
        }
        return maxOf(run, fading)
    }

    private fun smooth(x: Float): Float {
        val q = x.coerceIn(0f, 1f)
        return q * q * (3f - 2f * q)
    }
}

/** Prebehnuti svetla po dlazdicich `tiles`. Dalsi klepnuti behem behu navaze tam, kde svetlo zrovna je. */
internal class SlotLight(private val tiles: List<StyleSlotView>) {
    private var run: ValueAnimator? = null

    /** Svetlo prejde z vybrane dlazdice na `to`; vrati, za jak dlouho (ms) dobehne. */
    fun go(to: Int): Long {
        val from = tiles.indexOfFirst { it.chosen }
        if (from == to || from < 0 || to !in tiles.indices) return 0L
        if (!canSlide()) {
            settle()
            return 0L
        }
        val old = run
        run = null
        old?.cancel()
        val start = FloatArray(tiles.size) { tiles[it].light }
        val total = SlotRun.total(from, to)
        for ((i, v) in tiles.withIndex()) {
            v.animate().cancel()
            v.running = true
            v.chosen = i == to
        }
        val a = ValueAnimator.ofFloat(0f, 1f).setDuration(total)
        a.interpolator = null
        a.addUpdateListener {
            for (i in tiles.indices) tiles[i].light = SlotRun.light(i, from, to, start[i], (a.animatedFraction * total).toLong())
        }
        a.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                if (run === a) settle()
            }
        })
        run = a
        a.start()
        return total
    }

    /** Hned ukaze vybrany profil (konec behu, odchod z obrazovky). */
    fun settle() {
        val a = run
        run = null
        a?.cancel()
        for (v in tiles) v.running = false
    }
}
