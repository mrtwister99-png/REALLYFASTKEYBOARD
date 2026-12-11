package cz.reallyfast

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import android.view.View

// Ikona kopirovani (dva ctverecky). Po klepnuti ctverecky odjedou od sebe, vrati se, zezelenaji a zvetsi se,
// chvili tak drzi a vrati se do puvodni podoby.

private const val APART_MS = 220L
private const val BACK_MS = 420L
private const val GREEN_MS = 600L
private const val HOLD_MS = 1300L
private const val END_MS = 1600L
private const val GREEN = 0xFF22C55E.toInt()

@SuppressLint("ViewConstructor")
internal class CopyIconView(context: Context, private val color: Int, private val behind: Int) : View(context) {
    private val d = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var startAt = 0L

    fun play() {
        startAt = SystemClock.uptimeMillis()
        invalidate()
    }

    private fun ease(q: Float): Float {
        val t = q.coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    override fun onDraw(canvas: Canvas) {
        val t = if (startAt == 0L) END_MS else SystemClock.uptimeMillis() - startAt
        var apart = 0f
        var done = 0f
        if (t < APART_MS) {
            apart = ease(t.toFloat() / APART_MS)
        } else if (t < BACK_MS) {
            apart = 1f - ease((t - APART_MS).toFloat() / (BACK_MS - APART_MS))
        } else if (t < HOLD_MS) {
            done = ease((t - BACK_MS).toFloat() / (GREEN_MS - BACK_MS))
        } else if (t < END_MS) {
            done = 1f - ease((t - HOLD_MS).toFloat() / (END_MS - HOLD_MS))
        }
        // Jednotka ikony: dvacetictvrtina z 24 dp, uprostred pohledu.
        val u = d * (1f + 0.35f * done)
        val cx = width / 2f
        val cy = height / 2f
        val shift = 4f * u * apart
        val line = if (done > 0f) Theme.blend(color, GREEN, done) else color
        // Zadni ctverecek (vlevo nahore), pres nej predni (vpravo dole) s vyplni, aby ho prekryval.
        square(canvas, cx - 9f * u - shift, cy - 9f * u - shift, 12f * u, line, u)
        square(canvas, cx - 4f * u + shift, cy - 4f * u + shift, 12f * u, line, u)
        if (startAt != 0L) {
            if (t < END_MS) postInvalidateOnAnimation() else startAt = 0L
        }
    }

    private fun square(canvas: Canvas, left: Float, top: Float, size: Float, line: Int, u: Float) {
        paint.style = Paint.Style.FILL
        paint.color = behind
        canvas.drawRoundRect(left, top, left + size, top + size, 2f * u, 2f * u, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.7f * u
        paint.color = line
        canvas.drawRoundRect(left, top, left + size, top + size, 2f * u, 2f * u, paint)
    }
}
