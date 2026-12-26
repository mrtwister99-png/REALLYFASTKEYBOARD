package cz.reallyfast

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Zalozky ve vice radach pod sebou, vsechny zatopene vodou; jen vybrana je vypustena. Pri prepnuti se nova vypusti
 * a stara zase napusti, ostatni se jen zavlni. Popisky jsou potomci, kresli se nad vodou. onDraw nealokuje.
 */
@SuppressLint("ViewConstructor")
class FloodTabs(context: Context, count: Int) : LinearLayout(context) {
    private val d = resources.displayMetrics.density
    private val tabs = ArrayList<TextView>()
    private val water = WaterFx()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    /** Kolik je v zalozce vody (0 vypustena .. 1 plna) a odkud bezici prepnuti vyslo. */
    private val level = FloatArray(count) { 1f }
    private val from = FloatArray(count)
    private var chosen = -1
    private var last = -1
    private var time = 0f
    private var timeFrom = 0f
    private var swing = 0f
    private var empty = 0
    private var waterColor = 0
    private var onEmpty = 0
    private var onWater = 0

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = BarFill.WATER.ms
        interpolator = LinearInterpolator()
        addUpdateListener {
            val run = it.animatedFraction
            val x = (run / 0.6f).coerceAtMost(1f)
            val t = x * x * (3f - 2f * x)
            for (i in level.indices) level[i] = from[i] + ((if (i == chosen) 0f else 1f) - from[i]) * t
            time = timeFrom + (1f - (1f - run) * (1f - run)) * BarFill.WATER.ms / 1000f
            swing = (run / 0.12f).coerceAtMost(1f) * (1f - run) * (1f - run * 0.4f)
            apply()
        }
    }

    init {
        orientation = VERTICAL
        setWillNotDraw(false)
    }

    /** Zaregistruje popisek; pridat do rady (potomka tohoto pohledu) ho musi volajici. */
    fun register(p: TextView) {
        tabs.add(p)
    }

    /** Dno prazdne zalozky, voda a popisek na prazdne a na vode. */
    fun colors(empty: Int, water: Int, onEmpty: Int, onWater: Int) {
        this.empty = empty
        waterColor = water
        this.onEmpty = onEmpty
        this.onWater = onWater
        apply()
    }

    fun select(i: Int) {
        if (i == chosen) return
        animator.cancel()
        last = chosen
        chosen = i
        for ((j, p) in tabs.withIndex()) p.isSelected = j == i
        if (last >= 0 && width > 0 && isShown && RustBridge.settings.animations) {
            level.copyInto(from)
            timeFrom = time
            animator.start()
        } else {
            for (j in level.indices) level[j] = if (j == i) 0f else 1f
            swing = 0f
            apply()
        }
    }

    private fun apply() {
        for ((i, p) in tabs.withIndex()) p.setTextColor(Theme.blend(onEmpty, onWater, ((level[i] - 0.3f) / 0.3f).coerceIn(0f, 1f)))
        invalidate()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        if (animator.isRunning) animator.end()
    }

    override fun onDraw(canvas: Canvas) {
        val sw = 1.5f * d
        for (i in tabs.indices) {
            val p = tabs[i]
            val row = p.parent as View
            rect.set((row.left + p.left).toFloat(), (row.top + p.top).toFloat(), (row.left + p.right).toFloat(), (row.top + p.bottom).toFloat())
            val r = rect.height() / 2f
            paint.style = Paint.Style.FILL
            paint.color = empty
            canvas.drawRoundRect(rect, r, r, paint)
            val v = level[i]
            // Prelevaji se jen zalozky, kterych se prepnuti tyka; na ostatnich se hladina jen lehce zavlni.
            val rock = if (i == chosen || i == last) swing else swing * 0.25f
            if (v > 0f) water.draw(canvas, rect.left, rect.top, rect.width(), rect.height(), r, d, v, time + i * 1.7f, rock, waterColor)
            if (v < 1f) {
                // Vypustena zalozka zustane jako sklenice: svetly obrys.
                rect.inset(sw / 2f, sw / 2f)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = sw
                paint.color = (onEmpty and 0x00FFFFFF) or ((255f * (1f - v)).toInt().coerceIn(0, 255) shl 24)
                canvas.drawRoundRect(rect, r, r, paint)
            }
        }
    }
}
