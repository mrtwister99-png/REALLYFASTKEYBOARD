package cz.reallyfast

import android.annotation.TargetApi
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RuntimeShader

/** Spolecny zaklad efektu kreslenych shaderem: shader, stetec a nakresleni jednoho obdelniku. Nic nealokuje pri kresleni. */
@TargetApi(33)
abstract class ShaderFx(source: String) {
    protected val shader = RuntimeShader(source)
    protected val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        paint.shader = shader
    }

    /** Platno se posune do (x, y) a shader se nakresli do obdelniku l, t, r, b v techto souradnicich. */
    protected fun area(canvas: Canvas, x: Float, y: Float, l: Float, t: Float, r: Float, b: Float) {
        canvas.save()
        canvas.translate(x, y)
        canvas.drawRect(l, t, r, b, paint)
        canvas.restore()
    }
}
