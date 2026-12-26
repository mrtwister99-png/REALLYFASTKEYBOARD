@file:SuppressLint("UseRequiresApi")

package cz.reallyfast

import android.annotation.SuppressLint
import android.annotation.TargetApi
import android.graphics.Canvas
import android.os.Build

/**
 * Cerna dira v dilu listy: kolem tmaveho stredu (na nem je popisek) krouzi zarici disk. Pri vyberu se z bodu rozvine,
 * pri odchodu se zatoci a vcucne do stredu. Na Androidu 12 a starsim jen tmava elipsa se svetlym prstencem.
 */
@TargetApi(Build.VERSION_CODES.TIRAMISU)
class HoleFx : ShaderFx(SRC) {

    /** `v` = jak je dira rozvinuta (0..1), `leaving` = prave mizi, `time` = cas otaceni v sekundach. */
    fun draw(canvas: Canvas, left: Float, top: Float, w: Float, h: Float, radius: Float, density: Float, v: Float, leaving: Boolean, time: Float, color: Int) {
        if (w <= 0f || h <= 0f || v <= 0f) return
        if (!modern) {
            clipKey(canvas, left, top, w, h, radius)
            for (i in 0 until 4) {
                val k = v * (1.45f - 0.22f * i)
                box.set(left + w / 2f * (1f - k), top + h / 2f * (1f - k), left + w / 2f * (1f + k), top + h / 2f * (1f + k))
                ink(if (i == 3) 0xFF000000.toInt() else Theme.blend(0xFF000000.toInt(), color, 0.35f + 0.3f * i), 1f)
                canvas.drawOval(box, paint)
            }
            canvas.restore()
            return
        }
        shader.setFloatUniform("size", w, h)
        shader.setFloatUniform("rad", fitRadius(radius, w, h))
        shader.setFloatUniform("dp", density)
        shader.setFloatUniform("v", v)
        shader.setFloatUniform("t", time)
        shader.setFloatUniform("pull", if (leaving) 1f else 0f)
        shader.setRgb("c", color)
        area(canvas, left, top, 0f, 0f, w, h)
    }

    private companion object {
        const val SRC = """
            uniform float2 size;
            uniform float rad;
            uniform float dp;
            uniform float v;
            uniform float t;
            uniform float pull;
            uniform float3 c;

            half4 main(float2 fc) {
                float2 hs = size * 0.5;
                float2 q = abs(fc - hs) - hs + rad;
                float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - rad;
                float inside = 1.0 - smoothstep(-1.0, 0.5, d);

                // Elipticka vzdalenost od stredu v meritku diry; pri vcucnuti se cely obraz jeste zatoci.
                float grow = max(v, 0.001);
                float2 p = (fc - hs) / hs;
                // Presne na vodorovne ose by uhel vlevo skocil a nechal tam tenkou caru.
                p.y += 0.002;
                float round = mix(size.y / size.x, 1.0, smoothstep(0.0, 0.7, v));
                p.x /= round;
                float r = length(p) / grow;
                float open = 1.0 - v;
                float ang = atan(p.y, p.x) + open * (2.5 + 5.0 * pull) / (r + 0.35);

                // Spiralove proudy disku ve trech velikostech.
                float l = log(r + 0.08);
                float flow = 0.5 + 0.5 * sin(ang * 2.0 + l * 5.0 - t * 4.0);
                flow = flow * 0.55 + 0.28 * (0.5 + 0.5 * sin(ang * 5.0 + l * 11.0 - t * 6.5)) + 0.17 * (0.5 + 0.5 * sin(ang * 11.0 + l * 23.0 - t * 9.0));

                // Disk zacina u horizontu (0.62) a k okraji slabne; po rozvinuti presahuje az do rohu dilu.
                float disk = smoothstep(0.58, 0.74, r) * (1.0 - smoothstep(0.95, 1.6, r) * 0.75);
                float edge = 1.0 - smoothstep(1.35, 1.6, r);
                float hot = exp(-pow((r - 0.7) * 9.0, 2.0));
                float3 col = mix(c * 0.55, mix(c, float3(1.0), 0.25), flow) * disk * (0.35 + 0.85 * flow);
                // Tenky svetelny prstenec tesne nad horizontem, na jedne strane jasnejsi.
                col += mix(c, float3(1.0), 0.65) * hot * (0.45 + 0.35 * sin(ang + t * 1.5)) * (1.0 + 1.2 * open);
                // Zablesk pri zrodu a zaniku.
                col += float3(1.0) * open * open * exp(-r * 2.2) * 0.7;
                col = clamp(col, 0.0, 1.0);

                float al = inside * edge * min(v * 12.0, 1.0);
                return half4(half3(col * al), half(al));
            }
        """
    }
}
