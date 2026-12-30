package cz.reallyfast

import android.animation.ObjectAnimator
import android.animation.TimeInterpolator
import android.animation.ValueAnimator
import android.graphics.Rect
import android.util.Property
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.min
import kotlin.random.Random

// Pohyb hlavni obrazovky: odjezd polozek pred otevrenim dalsi stranky, jejich navrat a prvni prijezd po uvitani.

/** Odjezd: kazda polozka vyrazi jindy a jede jinak rychle, vybrana az po vsech ostatnich. */
private const val GO_WAIT_MS = 170
private const val GO_MIN_MS = 280
private const val GO_MAX_MS = 520
private const val CHOSEN_MS = 340L

/** Navrat z dalsi stranky. */
private const val BACK_WAIT_MS = 160
private const val BACK_MS = 460L
/** Kdyz se dalsi stranka neotevrela, polozky se vrati samy. */
private const val STUCK_MS = 1200L

/** Prvni prijezd: chvili jsou videt jen ozubena kola, potom zespoda jedna karta za druhou a nakonec nazev. */
private const val GEARS_ONLY_MS = 900L
private const val RISE_MS = 900L
private const val RISE_STEP_MS = 190L
private const val RISE_MAX = 6
/** Chvile klidu, nez se po prijezdu obrazovka ztmavi. */
private const val SETTLE_MS = 500L

internal class HomeMotion(
    private val column: LinearLayout,
    private val title: TitleView,
    private val subtitle: View,
    /** Prvni karta pod nadpisem; od ni dolu vse prijizdi zespoda. */
    private val first: View,
) {
    private val seen = Rect()
    private val moved = ArrayList<View>()
    private val running = ArrayList<ValueAnimator>()
    private var waiting: Runnable? = null

    /** Polozky prave odjizdeji, nebo uz jsou pryc. */
    var away = false
        private set

    /** Obsah je schovany a ceka na `arrive`. */
    var hidden = false
        private set

    /** Prvni prijezd prave bezi. */
    var arriving = false
        private set

    init {
        // Polozky jedou az za okraj displeje: vnitrni okraj stranky je nesmi oriznout.
        column.clipChildren = false
        column.clipToPadding = false
        (column.parent as? ViewGroup)?.clipChildren = false
    }

    private val wide get() = column.resources.displayMetrics.widthPixels.toFloat()
    private val tall get() = column.resources.displayMetrics.heightPixels.toFloat()

    /** Co jede samostatne; radek bez pozadi (dlazdice, vysledky hledani) se rozdeli na jednotlive dlazdice. */
    private fun pieces(): List<View> {
        val out = ArrayList<View>()
        for (i in 0 until column.childCount) {
            val v = column.getChildAt(i)
            if (v.visibility != View.VISIBLE) continue
            if (v is LinearLayout && v.background == null) {
                // Dlazdice pri jizde presahne svuj radek; ten ji nesmi oriznout.
                v.clipChildren = false
                v.clipToPadding = false
                for (k in 0 until v.childCount) out.add(v.getChildAt(k))
            } else {
                out.add(v)
            }
        }
        return out
    }

    private fun run(v: View, axis: Property<View, Float>, to: Float, wait: Long, ms: Long, curve: TimeInterpolator) {
        running.add(ObjectAnimator.ofFloat(v, axis, to).apply {
            startDelay = wait
            duration = ms
            interpolator = curve
            start()
        })
    }

    private fun later(ms: Long, what: () -> Unit) {
        waiting?.let { column.removeCallbacks(it) }
        waiting = Runnable { what() }.also { column.postDelayed(it, ms) }
    }

    /** Zastavi vse rozjete; polozky zustanou, kde jsou. */
    fun stop() {
        waiting?.let { column.removeCallbacks(it) }
        waiting = null
        for (a in running) a.cancel()
        running.clear()
    }

    /**
     * Vse krome `chosen` odjede kazde jinak (`left` vzdy doleva), pak `chosen` doprava a zavola se `open`.
     * `canOpen` = obrazovka je porad v popredi; jinak se jen ceka na navrat.
     */
    fun leave(chosen: View, left: List<View>, canOpen: () -> Boolean, open: () -> Unit) {
        if (away || hidden || arriving) return
        if (!canSlide()) {
            open()
            return
        }
        stop()
        away = true
        moved.clear()
        var longest = 0L
        for (v in pieces()) {
            moved.add(v)
            if (v === chosen) continue
            val wait = Random.nextInt(GO_WAIT_MS).toLong()
            val ms = Random.nextInt(GO_MIN_MS, GO_MAX_MS).toLong()
            val curve = AccelerateInterpolator(1.4f)
            // Odrolovana polozka jede jen do strany, svisle by proletela obrazovkou.
            when (if (v in left) 0 else Random.nextInt(if (v.getGlobalVisibleRect(seen)) 4 else 2)) {
                0 -> run(v, View.TRANSLATION_X, -wide, wait, ms, curve)
                1 -> run(v, View.TRANSLATION_X, wide, wait, ms, curve)
                2 -> run(v, View.TRANSLATION_Y, -tall, wait, ms, curve)
                else -> run(v, View.TRANSLATION_Y, tall, wait, ms, curve)
            }
            longest = maxOf(longest, wait + ms)
        }
        run(chosen, View.TRANSLATION_X, wide, longest, CHOSEN_MS, AccelerateInterpolator(1.4f))
        later(longest + CHOSEN_MS) {
            if (canOpen()) {
                open()
                later(STUCK_MS) { if (canOpen()) comeBack() }
            }
        }
    }

    /** Po navratu na hlavni obrazovku polozky prijedou zpatky odtud, kam odjely. */
    fun comeBack() {
        if (!away) return
        stop()
        away = false
        for (v in moved) {
            if (!canSlide()) {
                v.translationX = 0f
                v.translationY = 0f
                continue
            }
            val wait = Random.nextInt(BACK_WAIT_MS).toLong()
            val axis = if (v.translationX != 0f) View.TRANSLATION_X else View.TRANSLATION_Y
            run(v, axis, 0f, wait, BACK_MS, DecelerateInterpolator(2f))
        }
        moved.clear()
    }

    /** Pred prvnim prijezdem: karty jsou pryc z obrazovky, zustane nazev, ozubena kola a `keep` (aktivace). */
    fun hide(keep: View?) {
        if (hidden || away || arriving) return
        stop()
        hidden = true
        for (i in column.indexOfChild(first) until column.childCount) {
            val v = column.getChildAt(i)
            if (v !== keep) v.translationY = tall
        }
    }

    /** Po aktivaci zmizi i nazev: prijede az jako posledni. */
    fun hideTitle() {
        if (!hidden) return
        title.progress = 0f
        subtitle.translationX = -wide
    }

    /** Karty vyjedou zespoda jedna po druhe (nadpis se svou kartou) a jako posledni prijede nazev; pak se zavola `done`. */
    fun arrive(done: () -> Unit) {
        if (!hidden) return done()
        stop()
        hidden = false
        if (!canSlide()) {
            for (i in column.indexOfChild(first) until column.childCount) column.getChildAt(i).translationY = 0f
            title.progress = 1f
            subtitle.translationX = 0f
            return done()
        }
        arriving = true
        var order = 0
        for (i in column.indexOfChild(first) until column.childCount) {
            val v = column.getChildAt(i)
            run(v, View.TRANSLATION_Y, 0f, GEARS_ONLY_MS + min(order, RISE_MAX) * RISE_STEP_MS, RISE_MS, DecelerateInterpolator(2f))
            if (v.visibility != View.VISIBLE || (v is ViewGroup && v.childCount == 0)) continue
            // Nadpis casti jede zaroven se svou kartou.
            if (v !is TextView || v is EditText) order++
        }
        val end = GEARS_ONLY_MS + min(order, RISE_MAX) * RISE_STEP_MS + RISE_MS / 2
        running.add(ValueAnimator.ofFloat(0f, 1f).apply {
            startDelay = end
            duration = TITLE_TOTAL_MS
            addUpdateListener { title.progress = it.animatedValue as Float }
            start()
        })
        run(subtitle, View.TRANSLATION_X, 0f, end + TITLE_TOTAL_MS / 2, RISE_MS, DecelerateInterpolator(2f))
        later(end + TITLE_TOTAL_MS + SETTLE_MS) {
            arriving = false
            done()
        }
    }
}
