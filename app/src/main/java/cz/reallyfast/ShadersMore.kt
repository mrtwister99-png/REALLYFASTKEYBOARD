@file:Suppress("SpellCheckingInspection")

@file:SuppressLint("UseRequiresApi")

package cz.reallyfast

import android.annotation.SuppressLint
import android.graphics.Path
import android.graphics.PathMeasure
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin
import android.annotation.TargetApi
import android.graphics.Canvas
import android.os.Build

/** Dalsi efekty klaves jako shadery (AGSL, Android 13+); stejna pravidla jako v Shaders.kt: vse se vytvori jednou, v onDraw se nealokuje. */


/**
 * Obvod: nenapadna stredova carka dojede ze stredu klavesy na hranu (`radial` 0..1, bod na hrane v nahodnem uhlu `start`, 0..1 kolem dokola), odtud
 * obehne klavesu (`prog` 0..1 dokola), pak se kolem klavesy vrati a nakonec zajede zpet do stredu (`radial` zpet na 0).
 * Barva se po obrysu plynule meni z `c1` do `c2`, hlava obrysu je bila; kolem je mekka zare.
 */
@TargetApi(Build.VERSION_CODES.TIRAMISU)
class OrbitFx : ShaderFx(SRC) {

    /** Plocha je klavesa zvetsena o `pad`; `sw` je tloustka obrysu v px. */
    fun draw(canvas: Canvas, left: Float, top: Float, w: Float, h: Float, radius: Float, pad: Float, sw: Float, a: Float, start: Float, prog: Float, radial: Float, c1: Int, c2: Int) {
        if (!modern) {
            drawPlain(canvas, left + pad, top + pad, w - 2f * pad, h - 2f * pad, radius, sw, a, start, prog, radial, c1, c2)
            return
        }
        shader.setFloatUniform("size", w, h)
        shader.setFloatUniform("pad", pad)
        shader.setFloatUniform("rad", fitRadius(radius, w, h, pad))
        shader.setFloatUniform("sw", sw)
        shader.setFloatUniform("a", a)
        shader.setFloatUniform("start", start)
        shader.setFloatUniform("prog", prog)
        shader.setFloatUniform("radial", radial)
        shader.setRgb("c1", c1)
        shader.setRgb("c2", c2)
        area(canvas, left, top, 0f, 0f, w, h)
    }

    private val outline = Path()
    private val part = Path()
    private val measure = PathMeasure()

    /** Nahrada: cara od stredu k hrane a cast obrysu od `start` o delce `prog`, bez zare. */
    private fun drawPlain(canvas: Canvas, left: Float, top: Float, w: Float, h: Float, radius: Float, sw: Float, a: Float, start: Float, prog: Float, radial: Float, c1: Int, c2: Int) {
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
        if (radial > 0.005f) {
            // Nenapadna stredova carka (slaba bila) k bodu na hrane v uhlu `start`.
            val ang = (start - 0.5f) * 2f * Math.PI.toFloat()
            val dx = cos(ang)
            val dy = sin(ang)
            val hx = w / 2f
            val hy = h / 2f
            val edge = minOf(hx / maxOf(abs(dx), 0.0001f), hy / maxOf(abs(dy), 0.0001f))
            val mx = left + hx
            val my = top + hy
            ink(0xFFFFFFFF.toInt(), a * 0.245f, maxOf(1f, sw * 0.6f))
            canvas.drawLine(mx, my, mx + dx * edge * radial.coerceIn(0f, 1f), my + dy * edge * radial.coerceIn(0f, 1f), paint)
        }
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
            uniform float radial;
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
                if (prog < 0.002) inArc = 0.0;
                float t = clamp(s / max(prog, 0.001), 0.0, 1.0);
                float3 col = mix(c1, c2, t);
                col = mix(col, float3(1.0), smoothstep(0.82, 1.0, t) * 0.6);
                float alArc = clamp((line + glow) * inArc * a, 0.0, 1.0);
                // Cara od stredu k hrane v uhlu start (strana klavesy, kam dojede).
                float ang = (start - 0.5) * 6.2831853;
                float2 dir = float2(cos(ang), sin(ang));
                float edgeT = min((hs.x - pad) / max(abs(dir.x), 0.0001), (hs.y - pad) / max(abs(dir.y), 0.0001));
                float lenR = clamp(radial, 0.0, 1.0) * edgeT;
                float proj = clamp(dot(q0, dir), 0.0, lenR);
                float dr = length(q0 - dir * proj);
                // Stredova carka je nenapadna: tenka, bez zare a bez barvy efektu (jen slaba bila).
                float lineR = (1.0 - smoothstep(0.5, 1.3, dr - 0.35 * sw)) * step(0.001, radial);
                float alRad = clamp(lineR * 0.245 * a, 0.0, 1.0);
                if (alRad > alArc) {
                    col = float3(1.0);
                    alArc = alRad;
                }
                return half4(half3(col * alArc), half(alArc));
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
