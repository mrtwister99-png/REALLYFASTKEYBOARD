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
 * Obvod: zarici obrys, ktery ze stredu horni hrany (`start`, 0..1 kolem klavesy; vyuziva se 0,25) vyrazi na obe strany zaroven
 * az do `prog` (0..1 = az se obe hlavy potkaji dole) a pak se stejne vrati zpet do stredu horni hrany; nakonec zhasne (`a`).
 * Barva se po obrysu plynule meni z `c1` do `c2`, hlavy obrysu jsou bile; kolem je mekka zare.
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
        // Obe pulky obrysu rostou ze stredu horni hrany; cesta zacina vlevo nahore za zaoblenim, proto posun o pulku hrany.
        val mid = (w / 2f - r) / len
        val half = prog.coerceIn(0f, 1f) * 0.5f
        part.rewind()
        var a = (mid - half) * len
        var b = (mid + half) * len
        if (a < 0f) {
            measure.getSegment(len + a, len, part, true)
            a = 0f
        }
        if (b > len) {
            measure.getSegment(0f, b - len, part, true)
            b = len
        }
        if (b > a) measure.getSegment(a, b, part, true)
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
                float d = min(s, 1.0 - s) * 2.0;
                float inArc = 1.0;
                if (prog < 0.999) inArc = smoothstep(prog + 0.004, prog - 0.004, d);
                float t = clamp(d / max(prog, 0.001), 0.0, 1.0);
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

    /** Jeden pulz: `q` 0..1 je jeho postup (vyrazi od klavesy, dojede a zmizi); plocha = klavesa zvetsena o `pad`. */
    fun draw(canvas: Canvas, left: Float, top: Float, w: Float, h: Float, radius: Float, pad: Float, q: Float, color: Int, dens: Float) {
        if (!modern) {
            // Nahrada: jeden rostouci a miznouci obrys.
            val rad = fitRadius(radius, w, h, pad)
            val grow = 16f * dens * (1f - (1f - q) * (1f - q))
            box.set(left + pad - grow, top + pad - grow, left + w - pad + grow, top + h - pad + grow)
            ink(color, (1f - q) * 0.85f, 2f * dens)
            canvas.drawRoundRect(box, rad + grow, rad + grow, paint)
            return
        }
        shader.setFloatUniform("size", w, h)
        shader.setFloatUniform("pad", pad)
        shader.setFloatUniform("rad", fitRadius(radius, w, h, pad))
        shader.setFloatUniform("q", q)
        shader.setFloatUniform("dens", dens)
        shader.setRgb("c", color)
        area(canvas, left, top, 0f, 0f, w, h)
    }

    private companion object {
        const val SRC = """
            uniform float2 size;
            uniform float pad;
            uniform float rad;
            uniform float q;
            uniform float dens;
            uniform float3 c;

            half4 main(float2 fc) {
                float2 hs = size * 0.5;
                float2 q0 = fc - hs;
                float grow = 16.0 * dens * (1.0 - (1.0 - q) * (1.0 - q));
                float r = rad + grow;
                float2 b = abs(q0) - (hs - pad + grow) + r;
                float d = length(max(b, 0.0)) + min(max(b.x, b.y), 0.0) - r;
                float line = 1.0 - smoothstep(dens - 0.7, dens + 0.7, abs(d));
                float glow = exp(-abs(d) / (3.0 * dens)) * 0.3;
                float al = clamp((line + glow) * (1.0 - q) * 0.85 * smoothstep(0.0, 0.15, q), 0.0, 1.0);
                return half4(half3(c * al), half(al));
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
