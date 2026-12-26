@file:SuppressLint("UseRequiresApi")

package cz.reallyfast

import android.annotation.SuppressLint
import android.annotation.TargetApi
import android.graphics.Canvas
import android.os.Build
import kotlin.math.cos
import kotlin.math.sin

/**
 * Kour v dilu listy: pri vyberu se dil zahali mlhou, ktera se v nem dal pomalu prevaluje, pri odchodu ji vitr
 * odfoukne smerem k novemu dilu. Na Androidu 12 a starsim jen nekolik pruhlednych oblacku.
 */
@TargetApi(Build.VERSION_CODES.TIRAMISU)
class SmokeFx : ShaderFx(SRC) {

    /** `v` = hustota (0..1), `blow` = kam prave odfukuje (-1 vlevo, 1 vpravo, 0 = nemizi), `time` = cas v sekundach. */
    fun draw(canvas: Canvas, left: Float, top: Float, w: Float, h: Float, radius: Float, density: Float, v: Float, blow: Float, time: Float, color: Int) {
        if (w <= 0f || h <= 0f || v <= 0f) return
        if (!modern) {
            clipKey(canvas, left, top, w, h, radius)
            val slide = blow * (1f - v) * w
            for (i in 0 until PUFFS) {
                val x = left + w * (i + 0.5f) / PUFFS + slide + sin(time * 0.7f + i * 1.9f) * 5f * density
                val y = top + h * (0.5f + 0.22f * cos(time * 0.6f + i * 2.4f))
                ink(Theme.blend(0xFF000000.toInt(), color, 0.3f + 0.12f * (i % 3)), 0.55f * v)
                canvas.drawCircle(x, y, h * (0.45f + 0.12f * (i % 2)), paint)
            }
            canvas.restore()
            return
        }
        shader.setFloatUniform("size", w, h)
        shader.setFloatUniform("rad", fitRadius(radius, w, h))
        shader.setFloatUniform("v", v)
        shader.setFloatUniform("t", time)
        shader.setFloatUniform("blow", blow)
        shader.setRgb("c", color)
        area(canvas, left, top, 0f, 0f, w, h)
    }

    private companion object {
        const val PUFFS = 7
        const val SRC = """
            uniform float2 size;
            uniform float rad;
            uniform float v;
            uniform float t;
            uniform float blow;
            uniform float3 c;

            float rnd(float2 p) {
                float3 q = fract(float3(p.xyx) * 0.1031);
                q += dot(q, q.yzx + 33.33);
                return fract((q.x + q.y) * q.z);
            }

            float noise(float2 p) {
                float2 i = floor(p);
                float2 f = fract(p);
                f = f * f * (3.0 - 2.0 * f);
                return mix(mix(rnd(i), rnd(i + float2(1.0, 0.0)), f.x), mix(rnd(i + float2(0.0, 1.0)), rnd(i + float2(1.0, 1.0)), f.x), f.y);
            }

            float cloud(float2 p) {
                float s = 0.5 * noise(p);
                p = float2(0.8 * p.x - 0.6 * p.y, 0.6 * p.x + 0.8 * p.y) * 2.03 + 7.1;
                s += 0.27 * noise(p);
                p = float2(0.8 * p.x - 0.6 * p.y, 0.6 * p.x + 0.8 * p.y) * 2.01 + 3.7;
                s += 0.15 * noise(p);
                p = p * 2.02 + 1.3;
                return s + 0.08 * noise(p);
            }

            half4 main(float2 fc) {
                float2 hs = size * 0.5;
                float2 q = abs(fc - hs) - hs + rad;
                float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - rad;
                float inside = 1.0 - smoothstep(-1.0, 0.5, d);

                float open = 1.0 - v;
                float gust = abs(blow);
                float2 p = fc / size.y;
                // Odfouknuti: kour ujizdi do strany a protahuje se.
                p.x = p.x * (1.0 - 0.45 * gust * open) - blow * open * 2.6;
                p *= 1.7;

                // Kour se prevaluje: zkresleni druhym sumem, vse pomalu stoupa.
                float2 rise = float2(t * 0.1, t * 0.34);
                float2 warp = float2(cloud(p + rise * 0.7), cloud(p + 5.2 - float2(t * 0.16, -t * 0.12)));
                float n = cloud(p + 1.9 * warp + rise);
                float n2 = cloud(p * 1.6 + 2.4 * warp.yx - rise * 0.6 + 11.0);

                // Houstnuti: ridka mista se zaplni posledni.
                float cut = 1.0 - 1.3 * v;
                float al = smoothstep(cut, cut + 0.42, n);
                // Pri odfouknuti mizi dil od navetrne strany.
                float along = blow < 0.0 ? 1.0 - fc.x / size.x : fc.x / size.x;
                al *= mix(1.0, smoothstep(open * 1.5 - 0.5, open * 1.5, along), gust);

                float light = smoothstep(0.2, 0.8, n * 0.62 + n2 * 0.38);
                float3 col = mix(c * 0.24, mix(c, float3(1.0), 0.12) * 0.86, light);
                // Svetlejsi hreben oblaku a tmavsi spodek.
                col = mix(col, float3(1.0), smoothstep(0.62, 0.85, n) * 0.35);
                col *= 1.06 - 0.26 * fc.y / size.y;
                al = clamp(al, 0.0, 1.0) * inside * min(v * 8.0, 1.0);
                return half4(half3(clamp(col, 0.0, 1.0) * al), half(al));
            }
        """
    }
}
