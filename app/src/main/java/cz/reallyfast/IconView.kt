package cz.reallyfast

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View

/** Jednoducha carova ikona kreslena na Canvas (zadne bitmapy, zadne zavislosti na fontu). */
@SuppressLint("ViewConstructor")
class IconView(context: Context, private val icon: Int) : View(context) {
    companion object {
        const val CLIPBOARD = 0
        const val SEARCH = 1
        const val CLOSE = 2
        const val TRASH = 3
        const val PIN = 4
        const val BACKSPACE = 5
        const val PLUS = 6
        const val MIC = 7
    }

    private var tintFilter = android.graphics.PorterDuffColorFilter(0xFFFFFFFF.toInt(), android.graphics.PorterDuff.Mode.SRC_IN)

    var color: Int = 0xFFFFFFFF.toInt()
        set(value) {
            field = value
            tintFilter = android.graphics.PorterDuffColorFilter(value, android.graphics.PorterDuff.Mode.SRC_IN)
            invalidate()
        }
    var filled = false
        set(value) {
            field = value
            invalidate()
        }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()
    private val rect = RectF()

    // Schranka a mikrofon jsou obrazky (bile carove ikony); barvi se podle motivu. Nacte se jednou, onDraw nealokuje.
    private val source: android.graphics.Bitmap? = when (icon) {
        CLIPBOARD -> decodeIcon(R.drawable.ic_bar_schranka)
        MIC -> decodeIcon(R.drawable.ic_bar_mikrofon)
        else -> null
    }
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    private fun decodeIcon(id: Int): android.graphics.Bitmap? = try {
        android.graphics.BitmapFactory.decodeResource(resources, id)
    } catch (_: Throwable) {
        null
    }

    // Obrazek se jednou zmensi presne na velikost ikony (po pulkach, aby linky nebyly zkreslene) a kresli se 1:1 na cele pixely.
    private var scaledBmp: android.graphics.Bitmap? = null

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val src = source
        scaledBmp = if (src != null && w > 0 && h > 0) scaleIcon(src, (minOf(w, h) * 0.8f).toInt().coerceAtLeast(8)) else null
    }

    private fun scaleIcon(src: android.graphics.Bitmap, target: Int): android.graphics.Bitmap {
        var b = src
        while (b.width / 2 >= target) b = android.graphics.Bitmap.createScaledBitmap(b, b.width / 2, b.height / 2, true)
        return if (b.width == target) b else android.graphics.Bitmap.createScaledBitmap(b, target, target, true)
    }

    override fun onDraw(canvas: Canvas) {
        val bmp = scaledBmp
        if (bmp != null) {
            bitmapPaint.colorFilter = tintFilter
            canvas.drawBitmap(bmp, ((width - bmp.width) / 2).toFloat(), ((height - bmp.height) / 2).toFloat(), bitmapPaint)
            return
        }
        val cx = width / 2f
        val cy = height / 2f
        val s = minOf(width, height) * 0.2f
        paint.color = color
        paint.strokeWidth = 1.7f * resources.displayMetrics.density
        paint.style = if (filled) Paint.Style.FILL_AND_STROKE else Paint.Style.STROKE
        path.reset()
        when (icon) {
            CLIPBOARD -> {
                rect.set(cx - s * 0.85f, cy - s * 0.9f, cx + s * 0.85f, cy + s * 1.1f)
                canvas.drawRoundRect(rect, s * 0.25f, s * 0.25f, paint)
                rect.set(cx - s * 0.4f, cy - s * 1.2f, cx + s * 0.4f, cy - s * 0.65f)
                canvas.drawRoundRect(rect, s * 0.15f, s * 0.15f, paint)
                canvas.drawLine(cx - s * 0.4f, cy + s * 0.05f, cx + s * 0.4f, cy + s * 0.05f, paint)
                canvas.drawLine(cx - s * 0.4f, cy + s * 0.55f, cx + s * 0.4f, cy + s * 0.55f, paint)
            }
            SEARCH -> {
                canvas.drawCircle(cx - s * 0.2f, cy - s * 0.2f, s * 0.7f, paint)
                canvas.drawLine(cx + s * 0.35f, cy + s * 0.35f, cx + s, cy + s, paint)
            }
            CLOSE -> {
                canvas.drawLine(cx - s * 0.7f, cy - s * 0.7f, cx + s * 0.7f, cy + s * 0.7f, paint)
                canvas.drawLine(cx + s * 0.7f, cy - s * 0.7f, cx - s * 0.7f, cy + s * 0.7f, paint)
            }
            PLUS -> {
                canvas.drawLine(cx - s * 0.8f, cy, cx + s * 0.8f, cy, paint)
                canvas.drawLine(cx, cy - s * 0.8f, cx, cy + s * 0.8f, paint)
            }
            TRASH -> {
                canvas.drawLine(cx - s, cy - s * 0.7f, cx + s, cy - s * 0.7f, paint)
                canvas.drawLine(cx - s * 0.35f, cy - s * 1.05f, cx + s * 0.35f, cy - s * 1.05f, paint)
                path.moveTo(cx - s * 0.75f, cy - s * 0.7f)
                path.lineTo(cx - s * 0.6f, cy + s * 1.05f)
                path.lineTo(cx + s * 0.6f, cy + s * 1.05f)
                path.lineTo(cx + s * 0.75f, cy - s * 0.7f)
                canvas.drawPath(path, paint)
            }
            PIN -> {
                path.moveTo(cx - s * 0.55f, cy - s)
                path.lineTo(cx + s * 0.55f, cy - s)
                path.lineTo(cx + s * 0.4f, cy - s * 0.1f)
                path.lineTo(cx + s * 0.85f, cy + s * 0.35f)
                path.lineTo(cx - s * 0.85f, cy + s * 0.35f)
                path.lineTo(cx - s * 0.4f, cy - s * 0.1f)
                path.close()
                canvas.drawPath(path, paint)
                canvas.drawLine(cx, cy + s * 0.35f, cx, cy + s * 1.15f, paint)
            }
            MIC -> {
                // Mikrofon: kapsle, oblouk pod ni a nozicka.
                rect.set(cx - s * 0.5f, cy - s * 1.15f, cx + s * 0.5f, cy + s * 0.35f)
                canvas.drawRoundRect(rect, s * 0.5f, s * 0.5f, paint)
                rect.set(cx - s * 0.95f, cy - s * 0.55f, cx + s * 0.95f, cy + s * 0.85f)
                canvas.drawArc(rect, 0f, 180f, false, paint)
                canvas.drawLine(cx, cy + s * 0.85f, cx, cy + s * 1.2f, paint)
                canvas.drawLine(cx - s * 0.45f, cy + s * 1.2f, cx + s * 0.45f, cy + s * 1.2f, paint)
            }
            BACKSPACE -> {
                path.moveTo(cx - s * 1.3f, cy)
                path.lineTo(cx - s * 0.5f, cy - s * 0.8f)
                path.lineTo(cx + s * 1.1f, cy - s * 0.8f)
                path.lineTo(cx + s * 1.1f, cy + s * 0.8f)
                path.lineTo(cx - s * 0.5f, cy + s * 0.8f)
                path.close()
                path.moveTo(cx - s * 0.1f, cy - s * 0.35f)
                path.lineTo(cx + s * 0.6f, cy + s * 0.35f)
                path.moveTo(cx + s * 0.6f, cy - s * 0.35f)
                path.lineTo(cx - s * 0.1f, cy + s * 0.35f)
                canvas.drawPath(path, paint)
            }
        }
    }
}
