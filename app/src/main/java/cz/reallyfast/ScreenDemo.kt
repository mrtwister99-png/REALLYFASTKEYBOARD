package cz.reallyfast

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

// Ukazka nad kopii skutecne obrazovky: nahore popisek, pod nim obsah ze stejnych prvku jako v aplikaci, pres nej okno
// (dotaz, vyber souboru) a bod, ktery po tom klepe. Prubeh sklada `build`; po dohrani zustane stat.

private const val TICK_MS = 16L
private const val MOVE_MS = 700L
private const val TAP_MS = 450L

@SuppressLint("ViewConstructor")
internal class ScreenDemoView(
    context: Context,
    accent: Int,
    textColor: Int,
    heightDp: Int,
    private val build: (ScreenDemoView) -> Unit,
) : FrameLayout(context) {
    private class Event(val at: Long, val run: () -> Unit)

    private val d = resources.displayMetrics.density
    private val main = Handler(Looper.getMainLooper())
    val caption = TextView(context).apply {
        setTextColor(textColor)
        textSize = 14f
        maxLines = 3
        setPadding((4f * d).toInt(), 0, (4f * d).toInt(), (6f * d).toInt())
    }
    val content = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private val scroll = ScrollView(context).apply { addView(content) }
    /** Okno nad obsahem (dotaz telefonu, nabidka). */
    val overlay = FrameLayout(context).apply {
        setBackgroundColor(0xAA000000.toInt())
        visibility = View.GONE
    }
    private val dot = DemoDot(context, accent)

    private val events = ArrayList<Event>()
    private var next = 0
    private var startAt = 0L
    private var running = false
    private var target: View? = null
    private var fromX = 0f
    private var fromY = 0f
    private var moveAt = 0L
    private var tapAt = -1L
    private var announced = false
    var endAt = 0L
    var onFinished: (() -> Unit)? = null

    init {
        val column = LinearLayout(context)
        column.orientation = LinearLayout.VERTICAL
        column.addView(caption, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, (60f * d).toInt()))
        val stage = FrameLayout(context)
        stage.addView(scroll, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        stage.addView(overlay, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        column.addView(stage, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, (heightDp * d).toInt()))
        addView(column)
        addView(dot, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    /** Obsah je jen k divani. */
    override fun onInterceptTouchEvent(e: MotionEvent): Boolean = true

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            frame(SystemClock.uptimeMillis() - startAt)
            if (running) main.postDelayed(this, TICK_MS)
        }
    }

    fun restart() {
        main.removeCallbacksAndMessages(null)
        events.clear()
        next = 0
        target = null
        tapAt = -1L
        announced = false
        dot.shown = false
        dot.tap = 0f
        dot.invalidate()
        overlay.removeAllViews()
        overlay.visibility = View.GONE
        content.removeAllViews()
        scroll.scrollTo(0, 0)
        build(this)
        events.sortBy { it.at }
        startAt = SystemClock.uptimeMillis()
        running = true
        main.post(tick)
    }

    fun stop() {
        running = false
        main.removeCallbacksAndMessages(null)
    }

    override fun onDetachedFromWindow() {
        stop()
        super.onDetachedFromWindow()
    }

    fun at(t: Long, run: () -> Unit) {
        events.add(Event(t, run))
    }

    /** Bod dojede na `view` (obsah se k nemu pripadne posune) a v case `t` klepne. */
    fun tap(t: Long, view: () -> View, run: () -> Unit = {}) {
        at(t - MOVE_MS) {
            val v = view()
            var top = 0
            var cur: View? = v
            while (cur != null && cur !== content) {
                top += cur.top
                cur = cur.parent as? View
            }
            if (cur === content) scroll.smoothScrollTo(0, (top - scroll.height / 3).coerceAtLeast(0))
            if (!dot.shown) {
                dot.px = width / 2f
                dot.py = height / 2f
                dot.shown = true
            }
            fromX = dot.px
            fromY = dot.py
            target = v
            moveAt = t - MOVE_MS
        }
        at(t) {
            tapAt = t
            run()
        }
    }

    private fun frame(t: Long) {
        while (next < events.size && events[next].at <= t) events[next++].run()
        val v = target
        // Cil se sleduje kazdy snimek: obsah se muze prave posouvat.
        if (v != null && v.isAttachedToWindow) {
            var x = v.width / 2f
            var y = v.height / 2f
            var cur: View = v
            while (cur !== this) {
                val parent = cur.parent as? View ?: break
                x += cur.left - parent.scrollX
                y += cur.top - parent.scrollY
                cur = parent
            }
            val q = ((t - moveAt).toFloat() / (MOVE_MS - 100L)).coerceIn(0f, 1f)
            val e = q * q * (3f - 2f * q)
            dot.px = fromX + (x - fromX) * e
            dot.py = fromY + (y - fromY) * e
        }
        dot.tap = if (tapAt >= 0L && t - tapAt < TAP_MS) (t - tapAt).toFloat() / TAP_MS else 0f
        dot.invalidate()
        if (t >= endAt && !announced) {
            announced = true
            dot.shown = false
            dot.invalidate()
            running = false
            onFinished?.invoke()
        }
    }
}
