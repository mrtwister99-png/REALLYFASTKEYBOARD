@file:SuppressLint("UseRequiresApi")

package cz.reallyfast

import android.annotation.SuppressLint
import android.annotation.TargetApi
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Build
import kotlin.math.hypot
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/** Shadery pro swipe (AGSL, Android 13+): vlna pri prejeti klavesy / pulz pri spatnem tahu a rozprsknuti cary na konci tahu. */

/**
 * Prstenec pres jednu klavesu: z bodu `cen` (px v klavese) se rozbehne vlna (`pulses` = 1) nebo dve vlny a cervene zablesknuti
 * (`pulses` = 2, spatny tah). `t` 0..1 je pruchod animace. Orezano na zaobleny tvar klavesy.
 */
@TargetApi(Build.VERSION_CODES.TIRAMISU)
class RingFx : ShaderFx(SRC) {

    fun draw(canvas: Canvas, left: Float, top: Float, w: Float, h: Float, radius: Float, t: Float, cx: Float, cy: Float, pulses: Float, color: Int) {
        if (!modern) {
            // Nahrada: jedna nebo dve vlny jako kruhy, u spatneho tahu i zablesknuti.
            clipKey(canvas, left, top, w, h, radius)
            val reach = hypot(w, h) * 0.8f
            if (pulses > 1.5f) {
                ink(color, (1f - t) * 0.3f)
                canvas.drawRect(box, paint)
            }
            for (i in 0 until 2) {
                val tl = (t - i * 0.4f) / 0.6f
                if (i >= pulses || tl <= 0f || tl >= 1f) continue
                ink(color, (1f - tl) * (1f - tl), reach * 0.18f)
                canvas.drawCircle(left + cx, top + cy, tl * reach, paint)
            }
            canvas.restore()
            return
        }
        shader.setFloatUniform("size", w, h)
        shader.setFloatUniform("rad", fitRadius(radius, w, h))
        shader.setFloatUniform("t", t)
        shader.setFloatUniform("cen", cx, cy)
        shader.setFloatUniform("pulses", pulses)
        shader.setRgb("c", color)
        area(canvas, left, top, 0f, 0f, w, h)
    }

    private companion object {
        const val SRC = """
            uniform float2 size;
            uniform float rad;
            uniform float t;
            uniform float2 cen;
            uniform float pulses;
            uniform float3 c;

            half4 main(float2 fc) {
                float2 hs = size * 0.5;
                float2 q = abs(fc - hs) - hs + rad;
                float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - rad;
                float inside = 1.0 - smoothstep(-1.0, 0.5, d);
                float dist = length(fc - cen);
                float maxR = length(size) * 0.8;
                float acc = 0.0;
                for (int i = 0; i < 2; i++) {
                    if (float(i) < pulses) {
                        float tl = (t - float(i) * 0.4) / 0.6;
                        if (tl > 0.0 && tl < 1.0) {
                            float k = (dist - tl * maxR) / (0.12 * maxR);
                            acc += exp(-k * k) * (1.0 - tl) * (1.0 - tl) * 1.6;
                        }
                    }
                }
                float flash = 0.0;
                if (pulses > 1.5) flash = (1.0 - t) * 0.3;
                float al = clamp((acc * 0.9 + flash) * inside, 0.0, 1.0);
                return half4(half3(c * al), half(al));
            }
        """
    }
}

/**
 * Rozprsknuti cary: po konci tahu se z 32 bodu podel cary rozleti jiskry (kazda ma nahodny smer, rychlost, zpozdeni a velikost).
 * Body `pts` jsou v souradnicich plochy (32 dvojic x, y). Jiskry se kresli jako obycejne kruhy: shader pres celou plochu tahu
 * stal 32 pruchodu na kazdy pixel a byl nejdrazsi cast swipu. Bez alokace.
 */
class BurstFx {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var seed = 0f

    private fun h(n: Float): Float {
        val v = sin(n * 12.9898 + seed * 0.731) * 43758.5453
        return (v - floor(v)).toFloat()
    }

    fun draw(canvas: Canvas, left: Float, top: Float, ms: Float, seed: Float, dens: Float, pts: FloatArray, c1: Int, c2: Int) {
        this.seed = seed
        for (i in 0 until pts.size / 2) {
            val delay = h(i * 1.7f + 0.1f) * 70f
            val life = 320f + h(i * 2.3f + 1f) * 420f
            val q = (ms - delay) / life
            if (q <= 0f || q >= 1f) continue
            val ang = h(i * 3.1f + 2f) * 6.2831855f
            val reach = (14f + 40f * h(i * 7.9f + 3f)) * dens
            val e = 1f - (1f - q) * (1f - q)
            val x = left + pts[i * 2] + cos(ang) * reach * e
            val y = top + pts[i * 2 + 1] + sin(ang) * reach * e + 26f * dens * q * q
            val r = (1f + 2.4f * h(i * 9.7f + 5f)) * dens * (1f - 0.7f * q)
            var color = Theme.blend(c1, c2, (i * 0.37f) % 1f)
            if (i % 4 == 0) color = Theme.blend(color, -1, 0.6f)
            val alpha = (255f * (1f - q * q)).toInt().coerceIn(0, 255)
            // Mekky okraj: slabsi vetsi kruh a pres nej plne jadro.
            paint.color = (color and 0x00FFFFFF) or ((alpha / 2) shl 24)
            canvas.drawCircle(x, y, r, paint)
            paint.color = (color and 0x00FFFFFF) or (alpha shl 24)
            canvas.drawCircle(x, y, r * 0.72f, paint)
        }
    }
}
