package cz.reallyfast

import android.annotation.SuppressLint
import android.content.Context
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.ScrollView
import kotlin.math.abs

/** Je tah z (0, 0) do (dx, dy) vodorovny, aspon `min` dlouhy? 1 = dalsi zalozka (prst vlevo), -1 = predchozi, 0 = nic. */
internal fun sideStep(dx: Float, dy: Float, min: Float): Int =
    if (abs(dx) < min || abs(dx) < 1.7f * abs(dy)) 0 else if (dx < 0f) 1 else -1

/**
 * Rolovaci obsah zalozky: vodorovny tah prepne na sousedni zalozku. Prvky, ktere se samy tahaji do stran
 * (posuvniky, vodorovne seznamy), si tah vezmou drive.
 */
internal class TabScroll(context: Context) : ScrollView(context) {
    var onSide: ((Int) -> Unit)? = null
    private val slop = ViewConfiguration.get(context).scaledTouchSlop * 2f
    private val far = 56f * resources.displayMetrics.density
    private var downX = 0f
    private var downY = 0f
    private var side = false
    /** Tah uz roluje svisle, nebo uz zalozku prepnul: do zvednuti prstu se nic dalsiho neprepina. */
    private var done = false

    private fun track(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.x
                downY = e.y
                side = false
                done = onSide == null
            }
            MotionEvent.ACTION_POINTER_DOWN -> done = true
            MotionEvent.ACTION_MOVE -> if (!done) {
                val dx = e.x - downX
                val dy = e.y - downY
                if (!side) {
                    if (sideStep(dx, dy, slop) != 0) side = true else if (abs(dy) > slop) done = true
                }
                if (side && abs(dx) >= far) {
                    done = true
                    onSide?.invoke(if (dx < 0f) 1 else -1)
                }
            }
        }
        return side
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = track(ev) || super.onInterceptTouchEvent(ev)

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: MotionEvent): Boolean = track(ev) || super.onTouchEvent(ev)
}
