package cz.reallyfast

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.Paint
import android.os.SystemClock
import cz.reallyfast.KeyboardView.Companion.FLY_FADE_MS
import cz.reallyfast.KeyboardView.Companion.FLY_FLASH
import cz.reallyfast.KeyboardView.Companion.FLY_FLASH_ALT
import cz.reallyfast.KeyboardView.Companion.FLY_HOLD_MS
import cz.reallyfast.KeyboardView.Companion.FLY_MS
import cz.reallyfast.KeyboardView.Companion.FLY_POP_MS
import cz.reallyfast.KeyboardView.Companion.FLY_POP_SCALE
import cz.reallyfast.KeyboardView.Companion.FLY_SETTLE_MS
import cz.reallyfast.KeyboardView.Companion.GHOST_ECHOES
import cz.reallyfast.KeyboardView.Companion.GHOST_MS
import cz.reallyfast.KeyboardView.Companion.GHOST_SECOND_MS
import cz.reallyfast.KeyboardView.Companion.GHOST_STEP_MS
import cz.reallyfast.KeyboardView.Companion.GLITCH_MAX_FLASHES
import cz.reallyfast.KeyboardView.Companion.GLITCH_ON_MS
import cz.reallyfast.KeyboardView.Companion.GLITCH_PERIOD_MS
import cz.reallyfast.KeyboardView.Companion.GLITCH_SLOTS
import cz.reallyfast.KeyboardView.Companion.GLOW_MAX_LETTERS
import cz.reallyfast.KeyboardView.Companion.baseCode
import kotlin.math.max
import kotlin.math.min

// Efekty pres klavesnici: slovo po tahu, duchove a glitch.
// Presunuto z KeyboardView.kt (rozsireni tridy), kresleni nealokuje.

/** Dozvuky Ducha pres uz nakreslene klavesy. */
internal fun KeyboardView.drawGhosts(canvas: Canvas, now: Long, radius: Float) {
    // Duch: dozvuky se kresli az po vsech klavesach, aby prosly pres sousedni klavesy na obe strany (doleva i doprava).
    val gfx2 = ghostFx
    if (gfx2 != null) {
        val gpad = 18f * density
        for (gi in keys.indices) {
            val k = keys[gi]
            if (k.ghostAt == 0L) continue
            val gt = now - k.ghostAt
            if (gt >= GHOST_SECOND_MS + GHOST_MS + (GHOST_ECHOES - 1) * GHOST_STEP_MS) {
                k.ghostAt = 0L
                continue
            }
            frameAnimating = true
            if (gt < 0L) continue
            val gcx = k.vx + k.vw / 2f
            applyRainbow(gcx)
            val gcy = k.y + k.h / 2f
            val ghw = k.vw / 2f - padX
            val ghh = k.h / 2f - padY
            val gn = if (k.neonCol != 0) k.neonCol else neon
            val gc2 = if (k.ghostCol2 != 0) k.ghostCol2 else gn
            gfx2.draw(canvas, gcx - ghw - gpad, gcy - ghh - gpad, 2f * (ghw + gpad), 2f * (ghh + gpad), radius, gpad, gt.toFloat(), GHOST_MS.toFloat(), GHOST_STEP_MS.toFloat(), gn, gc2, density, k.ghostMask.toFloat())
            // Druha, stejne velka vlna.
            if (gt > GHOST_SECOND_MS) gfx2.draw(canvas, gcx - ghw - gpad, gcy - ghh - gpad, 2f * (ghw + gpad), 2f * (ghh + gpad), radius, gpad, (gt - GHOST_SECOND_MS).toFloat(), GHOST_MS.toFloat(), GHOST_STEP_MS.toFloat(), gn, gc2, density, k.ghostMask.toFloat())
        }
    }
}

internal fun KeyboardView.isFlying(keyIndex: Int): Boolean {
    for (j in 0 until flyCount) if (flyKey[j] == keyIndex) return true
    return false
}

/**
 * Styl "slovo": pismena leti najednou z klaves (ease-out, rostou) na vodorovny stred, do urovne nad
 * horni radou (listy navrhu / radku nahledu; bez presahu nad pohled na horni okraj), kde ve spravnem
 * poradi sklada slovo. To vyskoci na 1.5x a problikne vyraznou barvou, pomalu se vrati a vybledne. Bez alokace.
 */
internal fun KeyboardView.drawFly(canvas: Canvas, now: Long) {
    if (flyCount == 0) return
    val t = now - flyStart
    val hold = FLY_HOLD_MS
    val fadeMs = FLY_FADE_MS
    if (t >= FLY_MS + hold + fadeMs) return
    val f = min(1f, t / FLY_MS.toFloat())
    val e = 1f - (1f - f) * (1f - f)
    val fade = if (t < FLY_MS + hold) 1f else 1f - (t - FLY_MS - hold) / fadeMs.toFloat()
    val alpha = (255f * fade).toInt().coerceIn(0, 255)
    // Faze po dopadu: rychle zvetseni + probliknuti, pak pomaly navrat na 100 %.
    var pop = 0f
    if (t > FLY_MS) {
        val pt = t - FLY_MS
        pop = if (pt < FLY_POP_MS) {
            pt / FLY_POP_MS.toFloat()
        } else {
            val r = min(1f, (pt - FLY_POP_MS) / FLY_SETTLE_MS.toFloat())
            (1f - r) * (1f - r)
        }
    }
    val scale = 1f + (flyPopScale - 1f) * pop
    val size = (flyStartSize + (flyEndSize - flyStartSize) * e) * scale
    flyFill.textSize = size
    flyOutline.textSize = size
    flyOutline.strokeWidth = size * 0.14f
    val body = if (pop > 0f) Theme.blend(glowColor, flyFlash, pop) else glowColor
    flyFill.color = (body and 0x00FFFFFF) or (alpha shl 24)
    // Obrys leticiho slova: barva obrysu u uspesneho slova, jinak obrys znaku, jinak tmavy.
    val ownCol = if (doneCharOutlineCol != 0) doneCharOutlineCol else if (charOutlineOn) (if (charOutlineCol != 0) charOutlineCol else keyAccent) else 0
    val ownRainbow = doneCharOutlineCol == 0 && charOutlineOn && rbMask and KeyboardView.RB_CHAR_OUTLINE != 0L
    flyOutline.color = if (ownCol != 0) (ownCol and 0x00FFFFFF) or (alpha shl 24) else ((alpha * 0.6f).toInt().coerceIn(0, 255) shl 24)
    val landY = if (flyLandY >= 0f) flyLandY else flyTargetY
    val dy = -(flyFill.ascent() + flyFill.descent()) / 2f
    for (j in 0 until flyCount) {
        val tx = flyCenterX + (flyToX[j] - flyCenterX) * scale
        val x = flyFromX[j] + (tx - flyFromX[j]) * e
        val y = flyFromY[j] + (landY - flyFromY[j]) * e + dy
        if (glowRainbow) {
            // Duha: kazde pismeno slova jinym odstinem.
            val c = rainbow(if (flyCount > 1) j / (flyCount - 1f) else 0f)
            val b = if (pop > 0f) Theme.blend(c, flyFlash, pop) else c
            flyFill.color = (b and 0x00FFFFFF) or (alpha shl 24)
        } else if (glowCol2 != 0 && !doneGrad) {
            val c = if (j % 2 == 0) glowColor else glowCol2
            val b = if (pop > 0f) Theme.blend(c, flyFlash, pop) else c
            flyFill.color = (b and 0x00FFFFFF) or (alpha shl 24)
        }
        // Druha barva jako prechod pres cele slovo (pri probliknuti plati barva probliknuti).
        flyFill.shader = if (pop <= 0f && !glowRainbow) flyShader else null
        if (flyFill.shader != null) flyFill.alpha = alpha
        if (ownRainbow) flyOutline.color = (rainbow(if (flyCount > 1) j / (flyCount - 1f) else 0f) and 0x00FFFFFF) or (alpha shl 24)
        canvas.drawText(flyChars, j, 1, x, y, flyOutline)
        canvas.drawText(flyChars, j, 1, x, y, flyFill)
        flyFill.shader = null
    }
}

/** Pseudonahodne cislo 0..1 z (zrno, index, sul); bez alokace a bez stavu (stejne zrno = stejne hodnoty). */
internal fun sparkRand(seed: Int, i: Int, salt: Int): Float {
    var h = seed * 374761393 + i * 668265263 + salt * 2147483647
    h = (h xor (h ushr 13)) * 1274126177
    h = h xor (h ushr 16)
    return (h and 0xFFFFFF) / 16777216f
}

/** Pripravi let pismen slova (pozice klaves, sirky pismen, cilove x); vola glowWord. */
internal fun KeyboardView.startFly(word: String) {
    var n = 0
    for (ch in word) {
        if (n >= GLOW_MAX_LETTERS) break
        if (!ch.isWhitespace()) flyChars[n++] = ch
    }
    if (n == 0) return
    flyStartSize = labelSize
    var endSize = labelSize * 1.6f
    flyFill.textSize = endSize
    flyFill.getTextWidths(flyChars, 0, n, flyWidths)
    var total = 0f
    for (j in 0 until n) total += flyWidths[j]
    val maxTotal = width * 0.92f
    if (total > maxTotal && total > 0f) {
        val sc = maxTotal / total
        endSize *= sc
        for (j in 0 until n) flyWidths[j] *= sc
        total = maxTotal
    }
    flyEndSize = endSize
    // Zvetsene slovo se musi vejit na sirku; barva probliknuti musi byt jina nez barva slova.
    flyPopScale = if (total > 0f) min(FLY_POP_SCALE, max(1f, width * 0.98f / total)) else FLY_POP_SCALE
    flyFlash = if (Theme.luminance(glowColor) > 0.6f) FLY_FLASH_ALT else FLY_FLASH
    // Stred slova podle nastaveni, ale cele slovo zustane na obrazovce.
    val half = total * flyPopScale / 2f
    flyCenterX = if (half * 2f >= width) width / 2f else (width * flyPosX).coerceIn(half, width - half)
    var x = flyCenterX - total / 2f
    flyShader = if (doneGrad && !glowRainbow && glowCol2 != 0 && total > 0f) {
        if (glow2Rainbow) LinearGradient(x, 0f, x + total, 0f, Theme.rainbowFrom(glowColor), null, Shader.TileMode.CLAMP)
        else LinearGradient(x, 0f, x + total, 0f, glowColor, glowCol2, Shader.TileMode.CLAMP)
    } else null
    for (j in 0 until n) {
        flyToX[j] = x + flyWidths[j] / 2f
        x += flyWidths[j]
        val base = baseCode(flyChars[j])
        val ki = wordKeyIndex(base, j)
        flyKey[j] = ki
        if (ki >= 0) {
            flyFromX[j] = keys[ki].vx + keys[ki].vw / 2f
            flyFromY[j] = keys[ki].y + keys[ki].h / 2f
        } else {
            flyFromX[j] = width / 2f
            flyFromY[j] = height / 2f
        }
    }
    flyCount = n
    flyStart = SystemClock.uptimeMillis()
    glowCount = 0
    if (flyLandY < 0f) placeFly()
    invalidate()
}

/**
 * Svisly cil slova nad klavesnici (nastaveni word_y) a vrstva, do ktere se tam da kreslit. Kdyz vrstvu nejde
 * otevrit, zustane slovo v mezich klavesnice jako drive.
 */
private fun KeyboardView.placeFly() {
    val at = IntArray(2)
    getLocationOnScreen(at)
    val y = skipTopPx + wordLandY(at[1] + skipTopPx, resources.displayMetrics.heightPixels, wordBarPx(density), flyEndSize, flyPosY)
    val reach = max(0f, -y + flyEndSize * 1.5f).toInt()
    flyTargetY = if (showWordOverlay(reach)) y else if (overflowTop > 0) -overflowTop / 2f else flyEndSize * 0.75f
}

/**
 * Efekt "glitch": pro kazdy zablesk obrys klavesy v invertovane barve (otoceny o nahodny uhel kolem
 * stredu klavesy) a obrys v barve efektu bez otoceni, nahodne posunuty. Vraci true, dokud nektery bezi.
 */
internal fun KeyboardView.drawGlitch(canvas: Canvas, now: Long): Boolean {
    var active = false
    stroke.style = Paint.Style.STROKE
    // Tloustka i tvar jako obrys klavesy: cara zustava uvnitr klavesy a roh se oreze podle kratsi strany.
    stroke.strokeWidth = outlineW
    val ins = outlineW / 2f
    for (i in 0 until GLITCH_SLOTS) {
        val k = glitchKeys[i] ?: continue
        val count = glitchCount[i]
        val rel = now - glitchAt[i]
        if (rel >= (count - 1) * GLITCH_PERIOD_MS + GLITCH_ON_MS) {
            glitchKeys[i] = null
            continue
        }
        active = true
        if (rel < 0L) continue
        val flash = (rel / GLITCH_PERIOD_MS).toInt()
        if (flash >= count || rel - flash * GLITCH_PERIOD_MS >= GLITCH_ON_MS) continue
        val j = i * GLITCH_MAX_FLASHES + flash
        val cx = k.vx + k.vw / 2f
        val cy = k.y + k.h / 2f
        val hw = max(1f, k.vw / 2f - padX)
        val hh = max(1f, k.h / 2f - padY)
        val r = max(0f, fitRadius(keyRadius, 2f * hw, 2f * hh) - ins)
        val iw = max(0f, hw - ins)
        val ih = max(0f, hh - ins)
        stroke.color = glitchInv[i]
        canvas.save()
        canvas.rotate(glitchAngle[j], cx, cy)
        rect.set(cx - iw, cy - ih, cx + iw, cy + ih)
        canvas.drawRoundRect(rect, r, r, stroke)
        canvas.restore()
        val ox = cx + glitchDx[j] * hw * 2f
        val oy = cy + glitchDy[j] * hh * 2f
        stroke.color = glitchCol[j]
        rect.set(ox - iw, oy - ih, ox + iw, oy + ih)
        canvas.drawRoundRect(rect, r, r, stroke)
    }
    return active
}

/**
 * Postupne rozsviceni pismen slova: prvni pismeno, pak druhe... az posledni, jako by se slovo
 * skladalo po pismenech; pak zhasne cele naraz. Diakritika se prevede na zakladni pismeno (s blika na klavese s).
 */
fun KeyboardView.glowWord(word: String) {
    if (!glowEnabled || word.isEmpty()) return
    if (glowFlipStyle) {
        val now = SystemClock.uptimeMillis()
        var n = 0
        var total = 0
        for (ch in word) if (baseCode(ch) in 'a'.code..'z'.code) total++
        for ((position, ch) in word.withIndex()) {
            val code = baseCode(ch)
            if (code !in 'a'.code..'z'.code) continue
            val k = keys.getOrNull(wordKeyIndex(code, position)) ?: continue
            k.flipMix = if (total > 1) n / (total - 1f) else 0f
            k.flipIdx = n
            k.flipAt = now + n * 110L
            k.flipTarget = (if (random.nextBoolean()) 1f else -1f) * (90f + random.nextFloat() * 90f)
            n++
        }
        if (n > 0) invalidate()
        return
    }
    if (glowFlyStyle) {
        startFly(word)
        return
    }
    var n = 0
    for ((position, ch) in word.withIndex()) {
        val code = baseCode(ch)
        if (code !in 'a'.code..'z'.code || n >= glowSeq.size) continue
        val i = wordKeyIndex(code, position)
        if (i >= 0) glowSeq[n++] = i
    }
    if (n == 0) return
    glowPixel = glowPixelStyle
    glowFill = glowFillStyle || glowPixel
    if (glowPixel) {
        // Kazde pismeno slova dostane jinou velikost ctverecku (strana vyplne tu znamena velikost).
        java.util.Arrays.fill(glowSide, -1)
        val start = random.nextInt(PIXEL_COLUMNS.size)
        for (j in 0 until n) glowSide[glowSeq[j]] = (start + j) % PIXEL_COLUMNS.size
    } else if (glowFill) {
        // Vybarveni: kazde klavese slova se nahodne urci strana, ze ktere se zaplni.
        java.util.Arrays.fill(glowSide, -1)
        for (j in 0 until n) glowSide[glowSeq[j]] = random.nextInt(4)
    }
    glowCount = n
    glowStart = SystemClock.uptimeMillis()
    invalidate()
}

/** Kolik ctverecku je na sirku klavesy. */
internal val PIXEL_COLUMNS = intArrayOf(3, 4, 6, 8)

/**
 * Klavesa se zaplni ctverecky v nahodnem poradi (`progress` 0..1) a kazdy ma trochu jiny odstin. Poradi i odstin
 * jsou z cisla klavesy, takze se mezi snimky nemeni. Bez alokace.
 */
internal fun KeyboardView.drawPixelFill(
    canvas: Canvas, key: Int, size: Int, left: Float, top: Float, right: Float, bottom: Float, radius: Float,
    color: Int, color2: Int, progress: Float, alpha: Float,
) {
    val columns = PIXEL_COLUMNS[size]
    val cell = (right - left) / columns
    if (cell <= 0f) return
    val a = (255f * alpha).toInt().coerceIn(0, 255)
    canvas.save()
    rect.set(left, top, right, bottom)
    path.reset()
    path.addRoundRect(rect, radius, radius, android.graphics.Path.Direction.CW)
    canvas.clipPath(path)
    var row = 0
    var y = top
    while (y < bottom) {
        for (col in 0 until columns) {
            val cellIndex = row * columns + col
            if (sparkRand(key, cellIndex, 21) > progress) continue
            val tone = sparkRand(key, cellIndex, 22)
            // S druhou barvou presne pul na pul: z kazde dvojice sousednich ctverecku dostane jeden prvni a jeden druhou.
            val base = if (color2 == 0 || (sparkRand(key, cellIndex / 2, 23) < 0.5f) == (cellIndex % 2 == 0)) color else color2
            val shade = if (tone < 0.5f) Theme.blend(base, 0xFF000000.toInt(), (0.5f - tone) * 0.5f)
            else Theme.blend(base, 0xFFFFFFFF.toInt(), (tone - 0.5f) * 0.5f)
            fill.color = (shade and 0x00FFFFFF) or (a shl 24)
            val x = left + col * cell
            // O vlas vetsi, at mezi ctverecky neprosvita pozadi.
            canvas.drawRect(x, y, x + cell + 0.5f, y + cell + 0.5f, fill)
        }
        row++
        y += cell
    }
    canvas.restore()
}
