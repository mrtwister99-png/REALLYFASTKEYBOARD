@file:SuppressLint("UseRequiresApi")

package cz.reallyfast

import android.annotation.SuppressLint
import android.annotation.TargetApi
import android.graphics.Canvas
import android.os.Build

/**
 * Vypln po tahu: klavesa se od zvolene strany (`side`: 0 zleva, 1 zprava, 2 zdola, 3 shora) zaplni barvou z 0 na 100 %
 * (`p`), predni hrana je mekka a lehce zvlnena, na ni je jemny lesk; `a` je celkova pruhlednost (na konci vybledne).
 * Orezano na zaobleny tvar klavesy.
 */
@TargetApi(Build.VERSION_CODES.TIRAMISU)
class FillFx : ShaderFx(SRC) {

    fun draw(canvas: Canvas, left: Float, top: Float, w: Float, h: Float, radius: Float, p: Float, a: Float, side: Int, color: Int, color2: Int = color, dir: Int = 0) {
        if (!modern) {
            // Nahrada: klavesa se od zvolene strany zaplni jednou barvou.
            clipKey(canvas, left, top, w, h, radius)
            val q = p.coerceIn(0f, 1f)
            when (side) {
                0 -> box.set(left, top, left + w * q, top + h)
                1 -> box.set(left + w * (1f - q), top, left + w, top + h)
                2 -> box.set(left, top + h * (1f - q), left + w, top + h)
                else -> box.set(left, top, left + w, top + h * q)
            }
            ink(Theme.blend(color, color2, 0.5f), a)
            canvas.drawRect(box, paint)
            canvas.restore()
            return
        }
        shader.setFloatUniform("size", w, h)
        shader.setFloatUniform("rad", fitRadius(radius, w, h))
        shader.setFloatUniform("p", p)
        shader.setFloatUniform("a", a)
        shader.setFloatUniform("side", side.toFloat())
        shader.setRgb("c", color)
        shader.setRgb("c2", color2)
        shader.setFloatUniform("dir", dir.toFloat())
        area(canvas, left, top, 0f, 0f, w, h)
    }

    private companion object {
        const val SRC = """
            uniform float2 size;
            uniform float rad;
            uniform float p;
            uniform float a;
            uniform float side;
            uniform float3 c;
            uniform float3 c2;
            uniform float dir;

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
                float gt = n.y;
                if (dir > 0.5 && dir < 1.5) gt = 1.0 - n.y;
                if (dir > 1.5 && dir < 2.5) gt = n.x;
                if (dir > 2.5) gt = 1.0 - n.x;
                float3 col = mix(mix(c, c2, clamp(gt, 0.0, 1.0)), float3(1.0), sheen);
                float al = inside * cover * a;
                return half4(half3(col * al), half(al));
            }
        """
    }
}
