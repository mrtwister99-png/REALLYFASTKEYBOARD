package cz.reallyfast

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup

// Uvod po spusteni z plochy: na sedem pozadi se zviditelni logo, na klavesach jeho pazby postupne probehne sest
// klepnuti (klavesy zcernaji) a cele se rozplyne do hlavni obrazovky. Klepnuti uvod preskoci.

private const val FADE_IN_MS = 700L
private const val FIRST_TAP_MS = 850L
private const val TAP_STEP_MS = 230L
private const val FADE_OUT_AT_MS = 2650L
private const val FADE_OUT_MS = 450L
private const val RING_MS = 280L
private const val BACKGROUND = 0xFFBFBFBF.toInt()
/** Sirka obrazku loga v bodech, ve kterych jsou zapsane klavesy. */
private const val ART_WIDTH = 1200f

/** Klavesy loga, na ktere se klepe, v poradi (levy, horni, pravy, dolni okraj v obrazku). */
private val KEYS = floatArrayOf(
    20.2f, 66.7f, 51.2f, 95.7f,
    78.2f, 146.3f, 109.2f, 174.6f,
    104.5f, 106.5f, 135.5f, 134.8f,
    236.0f, 66.7f, 267.6f, 95.7f,
    248.8f, 106.5f, 279.8f, 134.8f,
    258.2f, 146.3f, 289.2f, 174.6f,
)

@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
internal class SplashView(context: Context) : View(context) {
    private val d = resources.displayMetrics.density
    private val logo = BitmapFactory.decodeResource(resources, R.drawable.logo_tomovnice)
    private val picture = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private var startAt = 0L

    private val tick = object : Runnable {
        override fun run() {
            val t = SystemClock.uptimeMillis() - startAt
            if (t >= FADE_OUT_AT_MS + FADE_OUT_MS) {
                close()
                return
            }
            if (t > FADE_OUT_AT_MS) alpha = 1f - (t - FADE_OUT_AT_MS).toFloat() / FADE_OUT_MS
            invalidate()
            postOnAnimation(this)
        }
    }

    private fun close() {
        removeCallbacks(tick)
        (parent as? ViewGroup)?.removeView(this)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        startAt = SystemClock.uptimeMillis()
        postOnAnimation(tick)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(tick)
        super.onDetachedFromWindow()
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_UP) close()
        return true
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(BACKGROUND)
        if (logo == null || width == 0) return
        val t = SystemClock.uptimeMillis() - startAt
        val w = minOf(width * 0.96f, height * 0.9f * logo.width / logo.height)
        val h = w * logo.height / logo.width
        val left = (width - w) / 2f
        val top = (height - h) / 2f
        val shown = (t.toFloat() / FADE_IN_MS).coerceIn(0f, 1f)
        picture.alpha = (255f * shown * shown * (3f - 2f * shown)).toInt()
        rect.set(left, top, left + w, top + h)
        canvas.drawBitmap(logo, null, rect, picture)
        val unit = w / ART_WIDTH
        for (i in 0 until KEYS.size / 4) {
            val since = t - (FIRST_TAP_MS + i * TAP_STEP_MS)
            if (since < 0L) continue
            rect.set(left + KEYS[i * 4] * unit, top + KEYS[i * 4 + 1] * unit, left + KEYS[i * 4 + 2] * unit, top + KEYS[i * 4 + 3] * unit)
            paint.style = Paint.Style.FILL
            paint.color = 0xFF000000.toInt()
            canvas.drawRoundRect(rect, 5f * unit, 5f * unit, paint)
            if (since < RING_MS) {
                // Kratky kruh po klepnuti.
                val q = since.toFloat() / RING_MS
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 2f * d
                paint.color = (255f * (1f - q)).toInt() shl 24
                canvas.drawCircle(rect.centerX(), rect.centerY(), rect.width() * (0.6f + q), paint)
            }
        }
    }
}
