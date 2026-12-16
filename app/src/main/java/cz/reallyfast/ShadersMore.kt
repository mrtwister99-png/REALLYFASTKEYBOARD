@file:Suppress("SpellCheckingInspection")

@file:SuppressLint("UseRequiresApi")

package cz.reallyfast

import android.annotation.SuppressLint
import android.graphics.Path
import android.graphics.PathMeasure
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin
import android.annotation.TargetApi
import android.graphics.Canvas
import android.os.Build

/** Dalsi efekty klaves jako shadery (AGSL, Android 13+); stejna pravidla jako v Shaders.kt: vse se vytvori jednou, v onDraw se nealokuje. */


/**
 * Obvod: zarici obrys, ktery z nahodneho bodu (`start`, 0..1 kolem klavesy) nabehne do `prog` (0..1 dokola) a pak zhasne (`a`).
 * Barva se po obrysu plynule meni z `c1` do `c2`, hlava (konec) obrysu je bila; kolem je mekka zare.
 */
@TargetApi(Build.VERSION_CODES.TIRAMISU)
class OrbitFx : ShaderFx(SRC) {

    /** Plocha je klavesa zvetsena o `pad`; `sw` je tloustka obrysu v px. */
    fun draw(canvas: Canvas, left: Float, top: Float, w: Float, h: Float, radius: Float, pad: Float, sw: Float, a: Float, start: Float, prog: Float, c1: Int, c2: Int) {
        if (!modern) {
            drawPlain(canvas, left + pad, top + pad, w - 2f * pad, h - 2f * pad, radius, sw, a, start, prog, c1, c2)
            return
        }
        shader.setFloatUniform("size", w, h)
        shader.setFloatUniform("pad", pad)
        shader.setFloatUniform("rad", fitRadius(radius, w, h, pad))
        shader.setFloatUniform("sw", sw)
        shader.setFloatUniform("a", a)
        shader.setFloatUniform("start", start)
        shader.setFloatUniform("prog", prog)
        shader.setRgb("c1", c1)
        shader.setRgb("c2", c2)
        area(canvas, left, top, 0f, 0f, w, h)
    }

    private val outline = Path()
    private val part = Path()
    private val measure = PathMeasure()

    /** Nahrada: cast obrysu od `start` o delce `prog`, bez zare. */
    private fun drawPlain(canvas: Canvas, left: Float, top: Float, w: Float, h: Float, radius: Float, sw: Float, a: Float, start: Float, prog: Float, c1: Int, c2: Int) {
        val r = fitRadius(radius, w, h)
        box.set(left + sw / 2f, top + sw / 2f, left + w - sw / 2f, top + h - sw / 2f)
        outline.rewind()
        outline.addRoundRect(box, r, r, Path.Direction.CW)
        measure.setPath(outline, false)
        val len = measure.length
        val from = (start - floor(start)) * len
        val to = from + prog.coerceIn(0f, 1f) * len
        part.rewind()
        measure.getSegment(from, minOf(to, len), part, true)
        if (to > len) measure.getSegment(0f, to - len, part, true)
        ink(Theme.blend(c1, c2, 0.5f), a, sw)
        canvas.drawPath(part, paint)
    }

    private companion object {
        const val SRC = """
            uniform float2 size;
            uniform float pad;
            uniform float rad;
            uniform float sw;
            uniform float a;
            uniform float start;
            uniform float prog;
            uniform float3 c1;
            uniform float3 c2;

            half4 main(float2 fc) {
                float2 hs = size * 0.5;
                float2 q0 = fc - hs;
                float2 q = abs(q0) - (hs - pad) + rad;
                float dd = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - rad;
                float dl = abs(dd + sw * 0.5) - sw * 0.5;
                float line = (1.0 - smoothstep(-0.5, 0.8, dl)) * (1.0 - smoothstep(-0.5, 0.5, dd + 0.0));
                float inside = 1.0 - smoothstep(-0.5, 0.5, dd);
                float glow = exp(-max(dl, 0.0) / (sw * 2.2)) * 0.5 * inside;
                float u = atan(q0.y, q0.x) / 6.2831853 + 0.5;
                float s = fract(u - start);
                float inArc = 1.0;
                if (prog < 0.999) inArc = smoothstep(prog + 0.004, prog - 0.004, s);
                float t = clamp(s / max(prog, 0.001), 0.0, 1.0);
                float3 col = mix(c1, c2, t);
                col = mix(col, float3(1.0), smoothstep(0.82, 1.0, t) * 0.6);
                float al = clamp((line + glow) * inArc * a, 0.0, 1.0);
                return half4(half3(col * al), half(al));
            }
        """
    }
}

/**
 * Duch: ctyri dozvuky (obrysy) za klavesou, kazdy o `step` ms pozdeji, rostou a miznou; barvu `c1` nebo `c2` urcuje bit v `mask`.
 * Vse jednim pruchodem shaderu pres plochu kolem klavesy.
 */
@TargetApi(Build.VERSION_CODES.TIRAMISU)
class GhostFx : ShaderFx(SRC) {

    /** `gt` je cas od klepnuti v ms, `ms` doba jednoho dozvuku, `step` zpozdeni dalsiho; plocha = klavesa zvetsena o `pad`. */
    fun draw(canvas: Canvas, left: Float, top: Float, w: Float, h: Float, radius: Float, pad: Float, gt: Float, ms: Float, step: Float, c1: Int, c2: Int, dens: Float, mask: Float) {
        if (!modern) {
            // Nahrada: ctyri rostouci a miznouci obrysy.
            val rad = fitRadius(radius, w, h, pad)
            for (i in 0 until 4) {
                val q = (gt - i * step) / ms
                if (q <= 0f || q >= 1f) continue
                val grow = (2.5f + 3.5f * (i + 1)) * dens * q
                box.set(left + pad - grow, top + pad - grow, left + w - pad + grow, top + h - pad + grow)
                ink(if ((mask.toInt() shr i) and 1 == 1) c2 else c1, (1f - q) * (1f - q) * 0.75f, 2f * dens)
                canvas.drawRoundRect(box, rad + grow, rad + grow, paint)
            }
            return
        }
        shader.setFloatUniform("mask", mask)
        shader.setFloatUniform("size", w, h)
        shader.setFloatUniform("pad", pad)
        shader.setFloatUniform("rad", fitRadius(radius, w, h, pad))
        shader.setFloatUniform("gt", gt)
        shader.setFloatUniform("ms", ms)
        shader.setFloatUniform("stp", step)
        shader.setFloatUniform("dens", dens)
        shader.setRgb("c1", c1)
        shader.setRgb("c2", c2)
        area(canvas, left, top, 0f, 0f, w, h)
    }

    private companion object {
        const val SRC = """
            uniform float2 size;
            uniform float pad;
            uniform float rad;
            uniform float gt;
            uniform float ms;
            uniform float stp;
            uniform float dens;
            uniform float mask;
            uniform float3 c1;
            uniform float3 c2;

            half4 main(float2 fc) {
                float2 hs = size * 0.5;
                float2 q0 = fc - hs;
                float3 col = float3(0.0);
                float acc = 0.0;
                for (int i = 0; i < 4; i++) {
                    float e = float(i);
                    float q = (gt - e * stp) / ms;
                    if (q > 0.0 && q < 1.0) {
                        // Prvni puls roste plynuleji (zpomalene) a plynule se objevi; dalsi se objevuji rychleji.
                        float qg = q;
                        float fin = smoothstep(0.0, 0.12, q);
                        if (i == 0) {
                            qg = 1.0 - (1.0 - q) * (1.0 - q);
                            fin = smoothstep(0.0, 0.3, q);
                        }
                        float grow = (2.5 + 3.5 * (e + 1.0)) * dens * qg;
                        float2 kh = hs - pad + grow;
                        float r = rad + grow;
                        float2 b = abs(q0) - kh + r;
                        float d = length(max(b, 0.0)) + min(max(b.x, b.y), 0.0) - r;
                        float hw = dens;
                        float line = 1.0 - smoothstep(hw - 0.7, hw + 0.7, abs(d));
                        float glow = exp(-abs(d) / (3.0 * dens)) * 0.3;
                        float fade = (1.0 - q) * (1.0 - q) * 0.75 * fin;
                        float al = clamp((line + glow) * fade, 0.0, 1.0);
                        float3 ec = c1;
                        // Kazda vlna ma svou nahodne vybranou barvu z obou (bit `e` v masce).
                        if (mod(floor(mask / exp2(e)), 2.0) > 0.5) ec = c2;
                        col += ec * al;
                        acc += al;
                    }
                }
                float aa = clamp(acc, 0.0, 1.0);
                float3 cc = min(col, float3(aa));
                return half4(half3(cc), half(aa));
            }
        """
    }
}

/**
 * Barvy: klavesa se "vybarvi" vlnou, ktera se rozleje od nahodneho mista na okraji (`p` 0..1), barva plynule prechazi z `c1`
 * do `c2` a na fronte vlny je jemny lesk; `a` je celkova pruhlednost (vybarveni po case zase bledne).
 * Kresli se pres klavesu, orezano na jeji zaobleny tvar.
 */
@TargetApi(Build.VERSION_CODES.TIRAMISU)
class PaintFx : ShaderFx(SRC) {

    fun draw(canvas: Canvas, left: Float, top: Float, w: Float, h: Float, radius: Float, p: Float, a: Float, seed: Float, c1: Int, c2: Int) {
        if (!modern) {
            // Nahrada: od mista na okraji se rozleje kruh barvy.
            clipKey(canvas, left, top, w, h, radius)
            val ang = seed * 6.2831855f
            ink(Theme.blend(c1, c2, p.coerceIn(0f, 1f)), a)
            canvas.drawCircle(left + w * (0.5f + 0.45f * cos(ang)), top + h * (0.5f + 0.45f * sin(ang)), p * hypot(w, h) * 1.05f, paint)
            canvas.restore()
            return
        }
        shader.setFloatUniform("size", w, h)
        shader.setFloatUniform("rad", fitRadius(radius, w, h))
        shader.setFloatUniform("p", p)
        shader.setFloatUniform("a", a)
        shader.setFloatUniform("seed", seed)
        shader.setRgb("c1", c1)
        shader.setRgb("c2", c2)
        area(canvas, left, top, 0f, 0f, w, h)
    }

    private companion object {
        const val SRC = """
            uniform float2 size;
            uniform float rad;
            uniform float p;
            uniform float a;
            uniform float seed;
            uniform float3 c1;
            uniform float3 c2;

            half4 main(float2 fc) {
                float2 hs = size * 0.5;
                float2 q = abs(fc - hs) - hs + rad;
                float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - rad;
                float inside = 1.0 - smoothstep(-1.0, 0.5, d);
                float ang = seed * 6.2831853;
                float2 o = hs + float2(cos(ang), sin(ang)) * hs * 0.9;
                float reach = length(size) * 1.05;
                float2 v = fc - o;
                float dist = length(v);
                float wob = sin(atan(v.y, v.x) * 5.0 + seed * 20.0) * 0.04 * reach;
                float e = p * p * (3.0 - 2.0 * p);
                float front = e * reach * 1.15;
                float cover = 1.0 - smoothstep(front - 0.1 * reach + wob, front + wob, dist);
                float3 col = mix(c1, c2, clamp(dist / reach, 0.0, 1.0) * 0.45);
                float k = (dist - front + wob) / (0.07 * reach);
                float sheen = exp(-k * k) * (1.0 - p);
                col = mix(col, float3(1.0), sheen * 0.5);
                float al = inside * cover * a;
                return half4(half3(col * al), half(al));
            }
        """
    }
}
