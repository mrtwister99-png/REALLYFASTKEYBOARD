package cz.reallyfast

import android.annotation.TargetApi
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RuntimeShader

@TargetApi(33)
private fun RuntimeShader.setRgb4(name: String, c: Int) {
    setFloatUniform(name, Color.red(c) / 255f, Color.green(c) / 255f, Color.blue(c) / 255f)
}

/**
 * Vypln po tahu: klavesa se od zvolene strany (`side`: 0 zleva, 1 zprava, 2 zdola, 3 shora) zaplni barvou z 0 na 100 %
 * (`p`), predni hrana je mekka a lehce zvlnena, na ni je jemny lesk; `a` je celkova pruhlednost (na konci vybledne).
 * Orezano na zaobleny tvar klavesy.
 */
@TargetApi(33)
class FillFx {
    private val shader = RuntimeShader(SRC)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    init {
        paint.shader = shader
    }

    fun draw(canvas: Canvas, left: Float, top: Float, w: Float, h: Float, radius: Float, p: Float, a: Float, side: Int, color: Int) {
        shader.setFloatUniform("size", w, h)
        shader.setFloatUniform("rad", radius)
        shader.setFloatUniform("p", p)
        shader.setFloatUniform("a", a)
        shader.setFloatUniform("side", side.toFloat())
        shader.setRgb4("c", color)
        canvas.save()
        canvas.translate(left, top)
        canvas.drawRect(0f, 0f, w, h, paint)
        canvas.restore()
    }

    private companion object {
        const val SRC = """
            uniform float2 size;
            uniform float rad;
            uniform float p;
            uniform float a;
            uniform float side;
            uniform float3 c;

            half4 main(float2 fc) {
                float2 hs = size * 0.5;
                float2 q = abs(fc - hs) - hs + rad;
                float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - rad;
                float inside = 1.0 - smoothstep(-1.0, 0.5, d);
                float2 n = fc / size;
                float u = n.x;
                float v = n.y;
                if (side > 0.5 && side < 1.5) u = 1.0 - n.x;
                if (side > 1.5 && side < 2.5) {
                    u = 1.0 - n.y;
                    v = n.x;
                }
                if (side > 2.5) {
                    u = n.y;
                    v = n.x;
                }
                float front = p * 1.12 + 0.025 * sin(v * 14.0 + p * 6.0) * (1.0 - p);
                float cover = 1.0 - smoothstep(front - 0.12, front, u);
                float k = (u - front + 0.06) / 0.05;
                float sheen = exp(-k * k) * (1.0 - p) * 0.5;
                float3 col = mix(c, float3(1.0), sheen);
                float al = inside * cover * a;
                return half4(half3(col * al), half(al));
            }
        """
    }
}
