@file:SuppressLint("UseRequiresApi")

package cz.reallyfast

import android.annotation.SuppressLint
import android.annotation.TargetApi
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RuntimeShader
import android.os.Build
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Polomer rohu pro tvar klavesy v shaderu: stejny, jaky ma `drawRoundRect` (polomer se oreze na polovinu kratsi strany).
 * Kdyz je klavesa uzka nebo nizka a polomer velky, shader tak drzi presne obrys klavesy. `pad` = o kolik je plocha vetsi nez klavesa.
 */
internal fun fitRadius(radius: Float, w: Float, h: Float, pad: Float = 0f): Float = maxOf(0f, minOf(radius, w / 2f - pad, h / 2f - pad))

/**
 * Efekty klaves jako shadery (AGSL, Android 13+). Kazdy se vytvori jednou (pri zmene nastaveni), pri kresleni se jen
 * meni cisla (uniformy) a kresli se jeden obdelnik; nic se nealokuje.
 */

/** Spolecny helper pro vsechny shadery: nastavi barvu jako tri slozky 0..1. */
@TargetApi(Build.VERSION_CODES.TIRAMISU)
internal fun RuntimeShader.setRgb(name: String, c: Int) {
    setFloatUniform(name, Color.red(c) / 255f, Color.green(c) / 255f, Color.blue(c) / 255f)
}

/**
 * Neon: mekka zare kolem klavesy (vzdalenost od zaobleneho obdelniku), uprostred bile jadro, ven barva efektu.
 * `a` (0..1) je sila zare, ktera po klepnuti dozniva.
 */
@TargetApi(Build.VERSION_CODES.TIRAMISU)
class GlowFx : ShaderFx(SRC) {

    /** Plocha `left`, `top`, `w` x `h` je klavesa zvetsena o `pad` na vsech stranach; `radius` je zaobleni klavesy. */
    fun draw(canvas: Canvas, left: Float, top: Float, w: Float, h: Float, radius: Float, pad: Float, a: Float, color: Int) {
        if (!modern) {
            // Nahrada: nekolik obrysu kolem klavesy, smerem ven slabsi.
            val rad = fitRadius(radius, w, h, pad)
            for (i in 0 until 4) {
                val out = pad * (i + 0.5f) / 4.5f
                box.set(left + pad - out, top + pad - out, left + w - pad + out, top + h - pad + out)
                ink(color, a * (0.5f - i * 0.11f), pad / 4.2f)
                canvas.drawRoundRect(box, rad + out, rad + out, paint)
            }
            return
        }
        shader.setFloatUniform("size", w, h)
        shader.setFloatUniform("pad", pad)
        shader.setFloatUniform("rad", fitRadius(radius, w, h, pad))
        shader.setFloatUniform("a", a)
        shader.setRgb("c", color)
        area(canvas, left, top, 0f, 0f, w, h)
    }

    private companion object {
        const val SRC = """
            uniform float2 size;
            uniform float pad;
            uniform float rad;
            uniform float a;
            uniform float3 c;

            half4 main(float2 p) {
                float2 hs = size * 0.5;
                float2 q = abs(p - hs) - (hs - pad) + rad;
                float dist = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - rad;
                float outside = max(dist, 0.0);
                float falloff = exp(-outside / (pad * 0.42));
                float edge = 1.0 - smoothstep(pad * 0.85, pad, outside);
                float core = exp(-outside / (pad * 0.12));
                float3 col = mix(c, float3(1.0), core * 0.55);
                float al = clamp(falloff * edge * a * 0.95, 0.0, 1.0);
                return half4(half3(col * al), half(al));
            }
        """
    }
}

/**
 * Vybuch: kolem klavesy se rozprsknou jiskry (18, kazda ma nahodny smer, rychlost, zpozdeni, dobu letu, zakriveni a velikost)
 * a vetsi kusy vyplne klavesy (7), ktere se otaceji a miznou. Polohy castic se spocitaji jednou za snimek tady, shader uz jen
 * kresli, a to jen obdelnik, ve kterem castice zrovna jsou. Bez alokace.
 */
@TargetApi(Build.VERSION_CODES.TIRAMISU)
class PopFx : ShaderFx(SRC) {

    /** Jiskry: x, y (od stredu klavesy), polomer, pruhlednost. */
    private val sparks = FloatArray(SPARKS * 4)

    /** Kusy: x, y, kosinus a sinus natoceni. */
    private val chunks = FloatArray(CHUNKS * 4)

    /** Kusy: pulrozmery a ctverec dosahu od stredu kusu. */
    private val chunkSize = FloatArray(CHUNKS * 4)

    private var seed = 0f
    private var minX = 0f
    private var minY = 0f
    private var maxX = 0f
    private var maxY = 0f

    private fun h(n: Float): Float {
        val v = sin(n * 12.9898 + seed * 0.731) * 43758.5453
        return (v - floor(v)).toFloat()
    }

    private fun cover(x: Float, y: Float, r: Float) {
        if (x - r < minX) minX = x - r
        if (y - r < minY) minY = y - r
        if (x + r > maxX) maxX = x + r
        if (y + r > maxY) maxY = y + r
    }

    /**
     * `cx`, `cy` je stred klavesy, `ms` cas od zacatku vybuchu, `seed` zrno nahody, `hw`/`hh` pulrozmery klavesy,
     * `dens` hustota displeje, `sparkColor` barva jisker a `chunkColor` barva kusu (barva klavesy).
     */
    fun draw(canvas: Canvas, cx: Float, cy: Float, ms: Float, seed: Float, hw: Float, hh: Float, dens: Float, radius: Float, sparkColor: Int, chunkColor: Int) {
        this.seed = seed
        minX = Float.MAX_VALUE
        minY = Float.MAX_VALUE
        maxX = -Float.MAX_VALUE
        maxY = -Float.MAX_VALUE
        for (i in 0 until SPARKS) {
            val o = i * 4
            val delay = h(i * 1.7f + 0.1f) * 90f
            val life = 260f + h(i * 2.3f + 1f) * 480f
            val q = (ms - delay) / life
            if (q <= 0f || q >= 1f) {
                sparks[o + 3] = 0f
                continue
            }
            val ang = h(i * 3.1f + 2f) * TURN + (h(i * 5.3f + 4f) - 0.5f) * 1.6f * q
            val reach = hh * (0.9f + 2.4f * h(i * 7.9f + 3f))
            val e = 1f - (1f - q) * (1f - q)
            val x = cos(ang) * reach * e
            val y = sin(ang) * reach * e + hh * 0.9f * q * q
            val r = (1f + 3.2f * h(i * 9.7f + 5f)) * dens * (1f - 0.7f * q)
            sparks[o] = x
            sparks[o + 1] = y
            sparks[o + 2] = r
            sparks[o + 3] = 1f - q * q
            cover(x, y, r)
        }
        val cq = ms / 460f
        val chunkAlpha = if (cq < 1f) 1f - cq else 0f
        if (chunkAlpha > 0f) {
            val ce = 1f - (1f - cq) * (1f - cq)
            for (i in 0 until CHUNKS) {
                val o = i * 4
                val ang = (i + h(i * 2.9f + 6f)) * (TURN / CHUNKS)
                val reach = hh * (1.4f + 1.6f * h(i * 4.1f + 7f))
                val x = cos(ang) * reach * ce
                val y = sin(ang) * reach * ce + hh * 0.8f * cq * cq
                val rot = 2f * TURN * (h(i * 6.7f + 9f) - 0.5f) * cq
                val bw = hw * (0.22f + 0.2f * h(i * 8.3f + 8f))
                val bh = hh * (0.3f + 0.25f * h(i * 3.3f + 10f))
                val out = sqrt(bw * bw + bh * bh) + dens
                chunks[o] = x
                chunks[o + 1] = y
                chunks[o + 2] = cos(rot)
                chunks[o + 3] = sin(rot)
                chunkSize[o] = bw
                chunkSize[o + 1] = bh
                chunkSize[o + 2] = out * out
                cover(x, y, out)
            }
        }
        // Vse zustava ve ctverci kolem klavesy; mimo nej se nekresli.
        val side = hh * 4.3f
        val left = maxOf(minX, -side)
        val top = maxOf(minY, -side)
        val right = minOf(maxX, side)
        val bottom = minOf(maxY, side)
        if (left >= right || top >= bottom) return
        if (!modern) {
            drawPlain(canvas, cx, cy, chunkAlpha, dens, sparkColor, chunkColor)
            return
        }
        shader.setFloatUniform("sp", sparks)
        shader.setFloatUniform("ch", chunks)
        shader.setFloatUniform("cb", chunkSize)
        shader.setFloatUniform("ca", chunkAlpha)
        shader.setFloatUniform("dens", dens)
        shader.setFloatUniform("rad", maxOf(0f, minOf(radius, hw, hh)))
        shader.setRgb("c1", sparkColor)
        shader.setRgb("c2", chunkColor)
        area(canvas, cx, cy, left, top, right, bottom)
    }

    /** Nahrada: jiskry jako kolecka a kusy jako natocene obdelniky. */
    private fun drawPlain(canvas: Canvas, cx: Float, cy: Float, chunkAlpha: Float, dens: Float, sparkColor: Int, chunkColor: Int) {
        canvas.save()
        canvas.translate(cx, cy)
        if (chunkAlpha > 0f) {
            for (i in 0 until CHUNKS) {
                val o = i * 4
                canvas.save()
                canvas.translate(chunks[o], chunks[o + 1])
                canvas.rotate(atan2(chunks[o + 3], chunks[o + 2]) * 360f / TURN)
                box.set(-chunkSize[o], -chunkSize[o + 1], chunkSize[o], chunkSize[o + 1])
                ink(chunkColor, chunkAlpha)
                canvas.drawRoundRect(box, 2f * dens, 2f * dens, paint)
                ink(sparkColor, chunkAlpha, dens)
                canvas.drawRoundRect(box, 2f * dens, 2f * dens, paint)
                canvas.restore()
            }
        }
        for (i in 0 until SPARKS) {
            val o = i * 4
            if (sparks[o + 3] <= 0f) continue
            ink(sparkColor, sparks[o + 3])
            canvas.drawCircle(sparks[o], sparks[o + 1], sparks[o + 2], paint)
        }
        canvas.restore()
    }

    private companion object {
        const val SPARKS = 18
        const val CHUNKS = 7
        const val TURN = 6.2831855f
        const val SRC = """
            uniform float4 sp[18];
            uniform float4 ch[7];
            uniform float4 cb[7];
            uniform float ca;
            uniform float dens;
            uniform float rad;
            uniform float3 c1;
            uniform float3 c2;

            float sdBox(float2 p, float2 b, float r) {
                float2 q = abs(p) - b + r;
                return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
            }

            half4 main(float2 p) {
                float3 col = float3(0.0);
                float acc = 0.0;
                for (int i = 0; i < 18; i++) {
                    float2 v = p - sp[i].xy;
                    float r = sp[i].z;
                    float d2 = dot(v, v);
                    if (sp[i].w > 0.0 && d2 < r * r) {
                        float al = (1.0 - smoothstep(r * 0.55, r, sqrt(d2))) * sp[i].w;
                        float3 sc = c1;
                        if (mod(float(i), 3.0) < 0.5) sc = mix(c1, float3(1.0), 0.6);
                        col += sc * al;
                        acc += al;
                    }
                }
                if (ca > 0.0) {
                    for (int i = 0; i < 7; i++) {
                        float2 lp = p - ch[i].xy;
                        if (dot(lp, lp) < cb[i].z) {
                            float cs = ch[i].z;
                            float sn = ch[i].w;
                            lp = float2(cs * lp.x + sn * lp.y, -sn * lp.x + cs * lp.y);
                            float dist = sdBox(lp, cb[i].xy, rad * 0.4);
                            float al = (1.0 - smoothstep(-0.5 * dens, 0.5 * dens, dist)) * ca;
                            col += c2 * al;
                            acc += al;
                        }
                    }
                }
                float aa = clamp(acc, 0.0, 1.0);
                float3 cc = min(col, float3(aa));
                return half4(half3(cc), half(aa));
            }
        """
    }
}
