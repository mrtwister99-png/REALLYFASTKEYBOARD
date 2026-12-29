package cz.reallyfast

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Shader
import android.os.SystemClock
import kotlin.math.max
import kotlin.math.min

// Efekty pres klavesnici: slovo po tahu, duchove a glitch.
// Presunuto z KeyboardView.kt (rozsireni tridy), kresleni nealokuje.

/**
 * Styl "slovo": pismena leti najednou z klaves (ease-out, rostou) na vodorovny stred, do urovne nad
 * horni radou (listy navrhu / radku nahledu; bez presahu nad pohled na horni okraj), kde ve spravnem
 * poradi sklada slovo. To vyskoci na 1.5x a problikne vyraznou barvou, pomalu se vrati a vybledne. Bez alokace.
 */
internal fun KeyboardView.drawFly(canvas: Canvas, now: Long) {
    for (run in flyRuns) if (run.count > 0) drawFlyRun(canvas, now, run)
}

private fun KeyboardView.drawFlyRun(canvas: Canvas, now: Long, run: FlyRun) {
    if (now >= run.fadeAt + FLY_FADE_MS.stretch(doneTime)) return
    val t = now - run.start
    val f = min(1f, t / FLY_MS.toFloat())
    val e = 1f - (1f - f) * (1f - f)
    val fade = if (now < run.fadeAt) 1f else 1f - (now - run.fadeAt) / (FLY_FADE_MS * doneTime)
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
    val scale = 1f + (run.popScale - 1f) * pop
    val size = (run.startSize + (run.endSize - run.startSize) * e) * scale
    flyFill.textSize = size
    flyOutline.textSize = size
    flyOutline.strokeWidth = size * 0.14f
    val body = if (pop > 0f) Theme.blend(glowColor, run.flash, pop) else glowColor
    flyFill.color = (body and 0x00FFFFFF) or (alpha shl 24)
    // Obrys leticiho slova: barva obrysu u uspesneho slova, jinak obrys znaku, jinak tmavy.
    val ownCol = if (doneCharOutlineCol != 0) doneCharOutlineCol else if (charOutlineOn) (if (charOutlineCol != 0) charOutlineCol else keyAccent) else 0
    val ownRainbow = doneCharOutlineCol == 0 && charOutlineOn && rbMask and RB_CHAR_OUTLINE != 0L
    flyOutline.color = if (ownCol != 0) (ownCol and 0x00FFFFFF) or (alpha shl 24) else ((alpha * 0.6f).toInt().coerceIn(0, 255) shl 24)
    val landY = if (flyLandY >= 0f) flyLandY else run.targetY
    val dy = -(flyFill.ascent() + flyFill.descent()) / 2f
    for (j in 0 until run.count) {
        val tx = run.centerX + (run.toX[j] - run.centerX) * scale
        val x = run.fromX[j] + (tx - run.fromX[j]) * e
        val y = run.fromY[j] + (landY - run.fromY[j]) * e + dy
        if (glowRainbow) {
            // Duha: kazde pismeno slova jinym odstinem.
            val c = rainbow(if (run.count > 1) j / (run.count - 1f) else 0f)
            val b = if (pop > 0f) Theme.blend(c, run.flash, pop) else c
            flyFill.color = (b and 0x00FFFFFF) or (alpha shl 24)
        } else if (glowCol2 != 0 && doneKeyNext) {
            val c = if (isSecond(C2_DONE_KEY, j, run.seed)) glowCol2 else glowColor
            val b = if (pop > 0f) Theme.blend(c, run.flash, pop) else c
            flyFill.color = (b and 0x00FFFFFF) or (alpha shl 24)
        }
        // Druha barva jako prechod pres cele slovo (pri probliknuti plati barva probliknuti).
        flyFill.shader = if (pop <= 0f && !glowRainbow) run.shader else null
        if (flyFill.shader != null) flyFill.alpha = alpha
        if (ownRainbow) flyOutline.color = (rainbow(if (run.count > 1) j / (run.count - 1f) else 0f) and 0x00FFFFFF) or (alpha shl 24)
        canvas.drawText(run.chars, j, 1, x, y, flyOutline)
        canvas.drawText(run.chars, j, 1, x, y, flyFill)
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
    val now = SystemClock.uptimeMillis()
    val run = nextFly(now)
    var n = 0
    for (ch in word) {
        if (n >= GLOW_MAX_LETTERS) break
        if (!ch.isWhitespace()) run.chars[n++] = ch
    }
    if (n == 0) return
    run.startSize = labelSize
    var endSize = labelSize * 1.6f
    flyFill.textSize = endSize
    flyFill.getTextWidths(run.chars, 0, n, flyWidths)
    var total = 0f
    for (j in 0 until n) total += flyWidths[j]
    val maxTotal = width * 0.92f
    if (total > maxTotal && total > 0f) {
        val sc = maxTotal / total
        endSize *= sc
        for (j in 0 until n) flyWidths[j] *= sc
        total = maxTotal
    }
    run.endSize = endSize
    // Zvetsene slovo se musi vejit na sirku; barva probliknuti musi byt jina nez barva slova.
    run.popScale = if (total > 0f) min(FLY_POP_SCALE, max(1f, width * 0.98f / total)) else FLY_POP_SCALE
    run.flash = if (Theme.luminance(glowColor) > 0.6f) FLY_FLASH_ALT else FLY_FLASH
    // Stred slova podle nastaveni, ale cele slovo zustane na obrazovce.
    val half = total * run.popScale / 2f
    run.centerX = if (half * 2f >= width) width / 2f else (width * flyPosX).coerceIn(half, width - half)
    var x = run.centerX - total / 2f
    run.shader = if (!doneKeyNext && !glowRainbow && glowCol2 != 0 && total > 0f) {
        if (glow2Rainbow) LinearGradient(x, 0f, x + total, 0f, Theme.rainbowFrom(glowColor), null, Shader.TileMode.CLAMP)
        else LinearGradient(x, 0f, x + total, 0f, glowColor, glowCol2, Shader.TileMode.CLAMP)
    } else null
    for (j in 0 until n) {
        run.toX[j] = x + flyWidths[j] / 2f
        x += flyWidths[j]
        val base = baseCode(run.chars[j])
        val ki = wordKeyIndex(base, j)
        run.key[j] = ki
        if (ki >= 0) {
            run.fromX[j] = keys[ki].vx + keys[ki].vw / 2f
            run.fromY[j] = keys[ki].y + keys[ki].h / 2f
        } else {
            run.fromX[j] = width / 2f
            run.fromY[j] = height / 2f
        }
    }
    run.count = n
    run.start = now
    run.fadeAt = now + FLY_MS + FLY_HOLD_MS.stretch(doneTime)
    run.seed = doneSeed
    if (flyLandY < 0f) placeFly(run)
    invalidate()
}

/**
 * Svisly cil slova nad klavesnici (nastaveni word_y) a vrstva, do ktere se tam da kreslit. Kdyz vrstvu nejde
 * otevrit, zustane slovo v mezich klavesnice jako drive.
 */
private fun KeyboardView.placeFly(run: FlyRun) {
    val at = IntArray(2)
    getLocationOnScreen(at)
    val y = skipTopPx + wordLandY(at[1] + skipTopPx, resources.displayMetrics.heightPixels, wordBarPx(density), run.endSize, flyPosY)
    val reach = max(0f, -y + run.endSize * 1.5f).toInt()
    run.targetY = if (showWordOverlay(reach)) y else if (overflowTop > 0) -overflowTop / 2f else run.endSize * 0.75f
}

/**
 * Postupne rozsviceni pismen slova: prvni pismeno, pak druhe... az posledni, jako by se slovo
 * skladalo po pismenech; pak zhasne cele naraz. Predchozi slovo pritom v klidu dobehne. Diakritika se prevede na zakladni pismeno (s blika na klavese s).
 */
fun KeyboardView.glowWord(word: String) {
    if (!glowEnabled || word.isEmpty()) return
    doneSeed = 1 + random.nextInt(1 shl 20)
    if (glowFlipStyle) {
        val now = SystemClock.uptimeMillis()
        var n = 0
        var total = 0
        for (ch in word) if (baseCode(ch) in 'a'.code..'z'.code) total++
        for ((position, ch) in word.withIndex()) {
            val code = baseCode(ch)
            if (code !in 'a'.code..'z'.code) continue
            val k = keys.getOrNull(wordKeyIndex(code, position)) ?: continue
            val target = (if (random.nextBoolean()) 1f else -1f) * (90f + random.nextFloat() * 90f)
            startFlip(k, now + n * (if (glowTurnStyle) LetterTurn.STEP_MS else 110L), target, if (total > 1) n / (total - 1f) else 0f, n, now)
            n++
        }
        if (n > 0) invalidate()
        return
    }
    if (glowFlyStyle) {
        startFly(word)
        return
    }
    val run = nextGlow()
    var n = 0
    for ((position, ch) in word.withIndex()) {
        val code = baseCode(ch)
        if (code !in 'a'.code..'z'.code || n >= run.seq.size) continue
        val i = wordKeyIndex(code, position)
        if (i >= 0) run.seq[n++] = i
    }
    run.count = n
    if (n == 0) return
    glowPixel = glowPixelStyle
    glowFill = glowFillStyle || glowPixel
    if (glowPixel) {
        // Kazde pismeno slova dostane jinou velikost ctverecku (strana vyplne tu znamena velikost).
        java.util.Arrays.fill(run.side, -1)
        val start = random.nextInt(PIXEL_COLUMNS.size)
        for (j in 0 until n) run.side[run.seq[j]] = (start + j) % PIXEL_COLUMNS.size
    } else if (glowFill) {
        // Vybarveni: kazde klavese slova se nahodne urci strana, ze ktere se zaplni.
        java.util.Arrays.fill(run.side, -1)
        for (j in 0 until n) run.side[run.seq[j]] = random.nextInt(4)
    }
    run.seed = doneSeed
    run.start = SystemClock.uptimeMillis()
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
