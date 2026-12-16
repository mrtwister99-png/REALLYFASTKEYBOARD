@file:Suppress("SpellCheckingInspection")

@file:SuppressLint("UseRequiresApi")

package cz.reallyfast

import android.annotation.SuppressLint
import android.annotation.TargetApi
import android.graphics.Canvas
import android.graphics.Color
import android.os.Build
import kotlin.math.hypot

/**
 * Efekt Plazma: shader (AGSL, Android 13+) nakresleny jen pres jednu klavesu po dobu klepnuti.
 * Z nahodneho bodu klavesy se rozbehnou dve husta zvlnena kruhova svetla ve dvou barvach a pomalu zhasnou.
 * Shader i paint se vytvari jednou (pri zmene nastaveni); pri kresleni se jen meni cisla (uniformy), nic se nealokuje.
 */
@TargetApi(Build.VERSION_CODES.TIRAMISU)
class PlasmaFx : ShaderFx(SRC) {

    /** `t` 0..1 je pruchod animace, `sx`/`sy` (0..1) bod, odkud se vlna rozbehne. */
    fun draw(canvas: Canvas, left: Float, top: Float, w: Float, h: Float, radius: Float, t: Float, sx: Float, sy: Float, c1: Int, c2: Int) {
        if (!modern) {
            // Nahrada: dva rozbihajici se kruhy z mista klepnuti.
            clipKey(canvas, left, top, w, h, radius)
            val reach = hypot(w, h)
            ink(c1, (1f - t) * 0.8f, h * 0.22f)
            canvas.drawCircle(left + sx * w, top + sy * h, t * reach, paint)
            ink(c2, (1f - t) * 0.6f, h * 0.16f)
            canvas.drawCircle(left + sx * w, top + sy * h, t * reach * 0.7f, paint)
            ink(c1, (1f - t) * 0.5f, h * 0.14f)
            canvas.drawCircle(left + sx * w, top + sy * h, t * reach * 0.45f, paint)
            canvas.restore()
            return
        }
        shader.setFloatUniform("size", w, h)
        shader.setFloatUniform("t", t)
        shader.setFloatUniform("seed", sx, sy)
        shader.setFloatUniform("c1", Color.red(c1) / 255f, Color.green(c1) / 255f, Color.blue(c1) / 255f)
        shader.setFloatUniform("c2", Color.red(c2) / 255f, Color.green(c2) / 255f, Color.blue(c2) / 255f)
        canvas.save()
        canvas.translate(left, top)
        canvas.drawRoundRect(0f, 0f, w, h, radius, radius, paint)
        canvas.restore()
    }

    private companion object {
        const val SRC = """
            uniform float2 size;
            uniform float t;
            uniform float2 seed;
            uniform float3 c1;
            uniform float3 c2;

            half4 main(float2 p) {
                float2 q = p / size;
                float2 d = (q - seed) * float2(size.x / size.y, 1.0);
                float r = length(d);
                float edge = (r - t * 1.7) * 4.0;
                float edge2 = (r - (t - 0.22) * 1.7) * 4.0;
                float ring = max(exp(-edge * edge), exp(-edge2 * edge2) * 0.85 * step(0.22, t));
                float wob = 0.5 + 0.5 * sin(r * 34.0 - t * 22.0 + sin(q.x * 15.0 + t * 9.0) * 1.8 + sin(q.y * 13.0 - t * 7.0));
                float m = ring * (0.55 + 0.45 * wob);
                float mixv = clamp(q.x + 0.3 * sin(t * 5.0 + q.y * 6.0), 0.0, 1.0);
                float3 col = mix(c1, c2, mixv);
                float a = clamp(m * (1.0 - t * t) * 1.3, 0.0, 1.0);
                return half4(half3(col * a), half(a));
            }
        """
    }
}
