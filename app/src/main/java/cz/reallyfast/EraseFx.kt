package cz.reallyfast

import android.graphics.Canvas

/**
 * Proudici energie v natazene klavese smazani: v nekolika drahach leti komety s ocasem (ke klavese smazani,
 * pri navratu od ni) a okraj zevnitr pulzuje. Barvu, silu a smer urcuje stupen gumy; `phase` posouva cas.
 */
class EraseFx : ShaderFx(SRC) {

    fun draw(canvas: Canvas, left: Float, top: Float, w: Float, h: Float, radius: Float, phase: Float, strength: Float, dir: Float, color: Int) {
        shader.setFloatUniform("size", w, h)
        shader.setFloatUniform("rad", radius.coerceIn(0f, minOf(w, h) / 2f))
        shader.setFloatUniform("phase", phase)
        shader.setFloatUniform("str", strength)
        shader.setFloatUniform("dir", dir)
        shader.setRgb("c", color)
        area(canvas, left, top, 0f, 0f, w, h)
    }

    private companion object {
        const val SRC = """
            uniform float2 size;
            uniform float rad;
            uniform float phase;
            uniform float str;
            uniform float dir;
            uniform float3 c;

            float hash(float n) {
                return fract(sin(n * 91.7 + 3.1) * 43758.5453);
            }

            half4 main(float2 fc) {
                float2 hs = size * 0.5;
                float2 q = abs(fc - hs) - (hs - rad);
                float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - rad;
                float inside = 1.0 - smoothstep(-1.0, 0.5, d);

                float x = (dir > 0.0 ? fc.x : size.x - fc.x) / size.y;
                float y = fc.y / size.y;

                // Dve vrstvy komet: pomalejsi siroke a rychlejsi tenke.
                float light = 0.0;
                float core = 0.0;
                for (int i = 0; i < 2; i++) {
                    float layer = float(i);
                    float lanes = 4.0 + layer * 5.0;
                    float ly = y * lanes + sin(x * 2.3 - phase * 1.7 + layer * 2.0) * 0.18;
                    float id = floor(ly) + layer * 17.0;
                    float r = hash(id);
                    float f = fract((x - phase * (0.7 + r + layer * 0.8)) * (0.35 + 0.25 * r) + r * 7.0);
                    float tail = smoothstep(0.35, 0.96, f) * (1.0 - smoothstep(0.96, 1.0, f));
                    float thin = 1.0 - smoothstep(0.08, 0.5, abs(fract(ly) - 0.5));
                    light += tail * tail * thin * (0.85 - layer * 0.25);
                    core += pow(tail, 7.0) * thin;
                }

                float rim = exp(d / (size.y * 0.11));
                float pulse = 0.7 + 0.3 * sin(phase * 5.0 - x * 2.6);
                float power = 0.35 + 0.65 * str;
                float a = clamp((light * 1.15 + rim * pulse * 0.8 + 0.12) * power, 0.0, 1.0) * inside;
                float3 col = mix(c, float3(1.0), clamp(core * 0.9, 0.0, 0.85));
                return half4(half3(col * a), half(a));
            }
        """
    }
}
