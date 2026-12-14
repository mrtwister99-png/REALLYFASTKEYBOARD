package cz.reallyfast

import android.annotation.TargetApi
import android.graphics.Canvas
import android.os.Build

/**
 * Pixelious po tahu (Android 13+): klavesa se sklada ze ctverecku, ktere naskakuji v nahodnem poradi a pri zrodu zablesknou,
 * maji jemnou hranu, pres slozenou klavesu prejede lesk a na konci se ctverecky jeden po druhem zmensi a zmizi.
 * Na starsim systemu `draw` vrati false a volajici nakresli obycejne ctverecky.
 */
@TargetApi(Build.VERSION_CODES.TIRAMISU)
class PixelFx : ShaderFx(SRC) {

    /** `columns` ctverecku na sirku, `p` = postup skladani, `a` = pruhlednost na konci, `t` = postup celeho efektu (vse 0..1). */
    fun draw(
        canvas: Canvas, left: Float, top: Float, w: Float, h: Float, radius: Float, columns: Int, seed: Int,
        p: Float, a: Float, t: Float, color: Int, color2: Int,
    ): Boolean {
        if (!modern || w <= 0f || h <= 0f) return false
        shader.setFloatUniform("size", w, h)
        shader.setFloatUniform("rad", fitRadius(radius, w, h))
        shader.setFloatUniform("cell", w / columns)
        shader.setFloatUniform("seed", seed.toFloat())
        shader.setFloatUniform("p", p)
        shader.setFloatUniform("a", a)
        shader.setFloatUniform("t", t)
        shader.setRgb("c", color)
        shader.setRgb("c2", if (color2 == 0) color else color2)
        area(canvas, left, top, 0f, 0f, w, h)
        return true
    }

    private companion object {
        const val SRC = """
            uniform float2 size;
            uniform float rad;
            uniform float cell;
            uniform float seed;
            uniform float p;
            uniform float a;
            uniform float t;
            uniform float3 c;
            uniform float3 c2;

            float rnd(float2 v, float salt) {
                float3 q = fract(float3(v.xyx) * 0.1031 + (seed * 0.137 + salt) * 0.1137);
                q += dot(q, q.yzx + 33.33);
                return fract((q.x + q.y) * q.z);
            }

            half4 main(float2 fc) {
                float2 hs = size * 0.5;
                float2 q = abs(fc - hs) - hs + rad;
                float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - rad;
                float inside = 1.0 - smoothstep(-1.0, 0.5, d);

                float2 id = floor(fc / cell);
                float2 f = fract(fc / cell) - 0.5;

                // Zrod: kazdy ctverecek ma svuj cas, vyskoci s malym presahem.
                float born = clamp((p - rnd(id, 1.0) * 0.78) / 0.22, 0.0, 1.0);
                float x = born - 1.0;
                float s = born <= 0.0 ? 0.0 : 1.0 + 2.7 * x * x * x + 1.7 * x * x;
                // Konec: ctverecky se jeden po druhem zmensi.
                s *= clamp((a - rnd(id, 2.0) * 0.7) / 0.3, 0.0, 1.0);
                if (s <= 0.0) return half4(0.0);

                float edge = (max(abs(f.x), abs(f.y)) - 0.5 * s) * cell - 0.7 * min(s, 1.0);
                float mask = 1.0 - smoothstep(-0.5, 0.5, edge);

                // Dve barvy presne pul na pul: z kazde sousedni dvojice jeden prvni a jeden druhou.
                float2 pair = float2(floor(id.x * 0.5), id.y);
                float flip = step(0.5, rnd(pair, 3.0));
                float second = abs(mod(id.x, 2.0) - flip);
                float3 col = mix(c, c2, step(0.5, second));

                float tone = rnd(id, 4.0) - 0.5;
                tone += 0.12 * sin(t * 18.0 + rnd(id, 5.0) * 6.2832);
                col = tone < 0.0 ? mix(col, float3(0.0), -tone * 0.5) : mix(col, float3(1.0), tone * 0.5);

                // Hrana: nahore a vlevo svetlejsi, dole a vpravo tmavsi.
                float2 g = f / max(s, 0.001);
                float lit = smoothstep(0.28, 0.46, max(-g.x, -g.y));
                float dark = smoothstep(0.28, 0.46, max(g.x, g.y));
                col = mix(col, float3(1.0), lit * 0.28);
                col = mix(col, float3(0.0), dark * 0.25);

                // Zablesk pri zrodu a lesk sikmo pres celou klavesu.
                col = mix(col, float3(1.0), (1.0 - born) * 0.85);
                float k = ((fc.x + fc.y) / (size.x + size.y) - (t * 2.2 - 0.6)) / 0.09;
                col = mix(col, float3(1.0), exp(-k * k) * 0.55);

                float al = inside * mask * (0.4 + 0.6 * a);
                return half4(half3(col * al), half(al));
            }
        """
    }
}
