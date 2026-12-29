// ObsoleteSdkInt: lint veri @TargetApi, trida ale bezi i na starsim Androidu a kontrola verze je nutna.
@file:SuppressLint("UseRequiresApi", "ObsoleteSdkInt")

package cz.reallyfast

import android.annotation.SuppressLint
import android.annotation.TargetApi
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.os.Build

/**
 * Spolecny zaklad efektu klaves: na Androidu 13 a novejsim je kresli shader, na starsim kazdy efekt sam jednoduchou nahradu
 * z obycejnych tvaru (`modern` = false). Nic nealokuje pri kresleni.
 */
@TargetApi(Build.VERSION_CODES.TIRAMISU)
abstract class ShaderFx(source: String) {
    protected val modern = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    /** Vytvori se jen na Androidu 13+; na starsim se na nej nesaha. */
    protected val shader by lazy(LazyThreadSafetyMode.NONE) { RuntimeShader(source) }
    protected val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** Pomocne objekty jednoduche nahrady. */
    protected val box = RectF()
    private val clip = Path()

    init {
        if (modern) paint.shader = shader
    }

    /** Platno se posune do (x, y) a shader se nakresli do obdelniku l, t, r, b v techto souradnicich. */
    protected fun area(canvas: Canvas, x: Float, y: Float, l: Float, t: Float, r: Float, b: Float) {
        canvas.save()
        canvas.translate(x, y)
        canvas.drawRect(l, t, r, b, paint)
        canvas.restore()
    }

    /** Barva a pruhlednost (`a` 0..1) pro vypln (`stroke` = 0) nebo obrys dane tloustky. */
    protected fun ink(color: Int, a: Float, stroke: Float = 0f) {
        paint.color = color
        paint.alpha = (a * 255f).toInt().coerceIn(0, 255)
        paint.style = if (stroke > 0f) Paint.Style.STROKE else Paint.Style.FILL
        paint.strokeWidth = stroke
    }

    /** Ulozi platno a orizne ho na zaobleny tvar klavesy; volajici pak zavola `restore`. */
    protected fun clipKey(canvas: Canvas, left: Float, top: Float, w: Float, h: Float, radius: Float) {
        val r = fitRadius(radius, w, h)
        box.set(left, top, left + w, top + h)
        clip.rewind()
        clip.addRoundRect(box, r, r, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(clip)
    }
}
