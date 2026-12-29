package cz.reallyfast

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.os.SystemClock
import cz.reallyfast.KeyboardView.Key
import kotlin.math.max
import kotlin.math.min

// Pruhy a upozorneni: Enter, ulozene slovo, citliva data, obecne informace.
// Presunuto z KeyboardView.kt (rozsireni tridy), kresleni nealokuje.

/** Banner "slovo X je ulozeno!" - probehne 1x zprava doleva uvnitr mezerniku. */
fun KeyboardView.showSavedWord(word: String) {
    savedBannerText = context.getString(R.string.word_saved_banner, word)
    savedWordFrom = savedBannerText.indexOf(word).coerceAtLeast(0)
    savedWordTo = if (savedBannerText.indexOf(word) >= 0) savedWordFrom + word.length else 0
    savedBannerStart = SystemClock.uptimeMillis()
    infoStart = 0L
    savedGlowStart = savedBannerStart
    invalidate()
}

/**
 * Nove slovo: po stranach dvakrat blikne zare a zhasne, nejdriv zelena, potom modra. Stejny tvar jako u ostatnich
 * zari po stranach, shadery se pripravuji v onSizeChanged. Bez alokace.
 */
internal fun KeyboardView.drawSavedGlow(canvas: Canvas, now: Long) {
    if (savedGlowStart == 0L) return
    val dt = now - savedGlowStart
    if (dt >= 2L * SAVED_BLINK_MS) {
        savedGlowStart = 0L
        return
    }
    frameAnimating = true
    if (dt < 0L || sensitiveStart != 0L) return
    val second = dt >= SAVED_BLINK_MS
    val q = (dt % SAVED_BLINK_MS) / SAVED_BLINK_MS.toFloat()
    // Rychle rozsviceni, potom pozvolne zhasnuti.
    val a = if (q < 0.25f) q / 0.25f else 1f - (q - 0.25f) / 0.75f
    var top = height.toFloat()
    for (i in keys.indices) if (keys[i].y < top) top = keys[i].y
    glowPaint.alpha = (255f * a).toInt().coerceIn(0, 255)
    glowPaint.shader = if (second) savedBlueLeft else savedGreenLeft
    canvas.drawRect(0f, top, width * 0.15f, height.toFloat(), glowPaint)
    glowPaint.shader = if (second) savedBlueRight else savedGreenRight
    canvas.drawRect(width * 0.85f, top, width.toFloat(), height.toFloat(), glowPaint)
    glowPaint.shader = null
}

/** Enter / Mazat navzdy: znak jede za klavesu do strany, pak 2 mini pulzy nahoru + 2 dolu. */
internal fun KeyboardView.drawEnterSlide(canvas: Canvas, now: Long): Boolean {
    val k = enterSlideKey
    if (enterSlideStart == 0L || k == null) return false
    val dt = now - enterSlideStart
    if (dt >= 720L) {
        enterSlideStart = 0L
        enterSlideKey = null
        return false
    }
    val green = 0xFF22C55E.toInt() and 0x00FFFFFF
    val l = k.vx + padX
    val t = k.y + padY
    val r = k.vx + k.vw - padX
    val b = k.y + k.h - padY
    // Zelena vypln roste zleva doprava z 0 na 100 %, potom vybledne.
    val fq = (dt / 300f).coerceIn(0f, 1f)
    val fa = if (dt < 300L) 0.85f else 0.85f * (1f - (dt - 300L) / 420f)
    fill.color = green or ((255f * fa).toInt().coerceIn(0, 255) shl 24)
    canvas.save()
    canvas.clipRect(l, t, l + (r - l) * fq, b)
    rect.set(l, t, r, b)
    canvas.drawRoundRect(rect, keyRadius, keyRadius, fill)
    canvas.restore()
    // Zeleny pulz vystreli dokola celeho tlacitka.
    if (dt > 250L) {
        val pq = ((dt - 250L) / 470f).coerceIn(0f, 1f)
        val g = 12f * density * pq
        ghostPaint.color = green or ((255f * (1f - pq)).toInt().coerceIn(0, 255) shl 24)
        ghostPaint.strokeWidth = 2.5f * density * (1f - 0.5f * pq)
        rect.set(l - g, t - g, r + g, b + g)
        canvas.drawRoundRect(rect, keyRadius + g, keyRadius + g, ghostPaint)
    }
    return true
}

/** Zkopirovany oznaceny text: ve mezerniku probehne "Zkopirovano" a po stranach zazari zelena. */
fun KeyboardView.showCopiedNotice() {
    copiedText = context.getString(if (ghostClock.isEmpty()) R.string.clip_copied else R.string.clip_copied_ghost)
    copiedStart = SystemClock.uptimeMillis()
    infoStart = 0L
    invalidate()
}

/** Zelena zare po stranach: stejny tvar jako u citlive informace, jen kratsi. Bez alokace. */
internal fun KeyboardView.drawCopiedGlow(canvas: Canvas, now: Long) {
    if (copiedStart == 0L || sensitiveStart != 0L) return
    val dt = now - copiedStart
    if (dt >= COPIED_MS) return
    val rise = min(1f, dt / 350f)
    val a = rise * rise * (3f - 2f * rise) * min(1f, (COPIED_MS - dt) / 600f)
    var top = height.toFloat()
    for (i in keys.indices) if (keys[i].y < top) top = keys[i].y
    glowPaint.alpha = (255f * a).toInt().coerceIn(0, 255)
    glowPaint.shader = copiedLeft
    canvas.drawRect(0f, top, width * 0.15f, height.toFloat(), glowPaint)
    glowPaint.shader = copiedRight
    canvas.drawRect(width * 0.85f, top, width.toFloat(), height.toFloat(), glowPaint)
    glowPaint.shader = null
    frameAnimating = true
}

/** Bezici "Zkopirovano" ve mezerniku, zprava doleva. Citliva informace ma prednost. Bez alokace. */
internal fun KeyboardView.drawCopiedNotice(canvas: Canvas, now: Long): Boolean {
    if (copiedStart == 0L) return false
    val dt = now - copiedStart
    if (dt >= COPIED_MS || sensitiveStart != 0L || ghostBannerStart != 0L) {
        copiedStart = 0L
        return true
    }
    var space: Key? = null
    for (i in keys.indices) if (keys[i].kind == KIND_SPACE) { space = keys[i]; break }
    if (space == null) return true
    val left = space.vx + padX
    val right = space.vx + space.vw - padX
    val cy = space.y + space.h / 2f
    textPaint.color = COPIED_GREEN
    textPaint.textSize = min(rowH * 0.32f, 15f * density * fontScale)
    textPaint.typeface = labelFace
    val tw = textPaint.measureText(copiedText)
    val total = (right - left) + tw + 40f * density
    val x = right + 20f * density - total * (dt / COPIED_MS.toFloat())
    canvas.save()
    rect.set(left, space.y + padY, right, space.y + space.h - padY)
    path.reset()
    path.addRoundRect(rect, keyRadius, keyRadius, Path.Direction.CW)
    canvas.clipPath(path)
    val keepAlign = textPaint.textAlign
    textPaint.textAlign = Paint.Align.LEFT
    canvas.drawText(copiedText, x, cy - (textPaint.ascent() + textPaint.descent()) / 2f, textPaint)
    textPaint.textAlign = keepAlign
    canvas.restore()
    textPaint.typeface = baseFace
    return true
}

/** Zkopirovana citliva informace: ve mezerniku probehne hlaska se zamkem a po stranach zazari oranzova. */
fun KeyboardView.showSensitiveNotice() {
    sensitiveText = context.getString(R.string.clip_sensitive_notice)
    sensitiveStart = SystemClock.uptimeMillis()
    infoStart = 0L
    invalidate()
}

/**
 * Zare po stranach pro hlasku o citlive informaci: z 0 na 100 % se rozsviti, lezi nad pozadim a pod klavesami a sahne
 * od spodu nejvys do horni rady (radku cisel); do 15 % sirky. Bez alokace.
 */
internal fun KeyboardView.drawSensitiveGlow(canvas: Canvas, now: Long) {
    if (sensitiveStart == 0L) return
    val dt = now - sensitiveStart
    if (dt >= SENSITIVE_MS) return
    val rise = min(1f, dt / 700f)
    val a = rise * rise * (3f - 2f * rise) * min(1f, (SENSITIVE_MS - dt) / 900f)
    var top = height.toFloat()
    for (i in keys.indices) if (keys[i].y < top) top = keys[i].y
    glowPaint.alpha = (255f * a).toInt().coerceIn(0, 255)
    glowPaint.shader = glowLeft
    canvas.drawRect(0f, top, width * 0.15f, height.toFloat(), glowPaint)
    glowPaint.shader = glowRight
    canvas.drawRect(width * 0.85f, top, width.toFloat(), height.toFloat(), glowPaint)
    glowPaint.shader = null
    frameAnimating = true
}

/** Hlaska o citlive informaci: zprava doleva bezici text se zamkem ve mezerniku. Bez alokace. */
internal fun KeyboardView.drawSensitiveNotice(canvas: Canvas, now: Long): Boolean {
    if (sensitiveStart == 0L) return false
    val dt = now - sensitiveStart
    if (dt >= SENSITIVE_MS) {
        sensitiveStart = 0L
        sensitiveText = ""
        return true
    }
    var space: Key? = null
    for (i in keys.indices) if (keys[i].kind == KIND_SPACE) { space = keys[i]; break }
    if (space == null) return true
    val left = space.vx + padX
    val right = space.vx + space.vw - padX
    val cy = space.y + space.h / 2f
    textPaint.color = LOCK_ON
    textPaint.textSize = min(rowH * 0.32f, 15f * density * fontScale)
    textPaint.typeface = labelFace
    val iconW = rowH * 0.42f
    val tw = textPaint.measureText(sensitiveText) + iconW + 8f * density
    val total = (right - left) + tw + 40f * density
    val x = right + 20f * density - total * (dt / SENSITIVE_MS.toFloat())
    canvas.save()
    rect.set(left, space.y + padY, right, space.y + space.h - padY)
    path.reset()
    path.addRoundRect(rect, keyRadius, keyRadius, Path.Direction.CW)
    canvas.clipPath(path)
    // Stejny zamek jako pri uprave radku (zavreny, oranzovy), vedle nej bezici text.
    drawRowLock(canvas, x + iconW / 2f, cy - iconW * 0.1f, iconW, true)
    val keepAlign = textPaint.textAlign
    textPaint.textAlign = Paint.Align.LEFT
    canvas.drawText(sensitiveText, x + iconW + 8f * density, cy - (textPaint.ascent() + textPaint.descent()) / 2f, textPaint)
    textPaint.textAlign = keepAlign
    canvas.restore()
    textPaint.typeface = baseFace
    return true
}

/** Banner ulozeni slova uvnitr mezerniku: 1x zprava doleva, od praveho okraje za levy kraj. */
internal fun KeyboardView.drawSavedBanner(canvas: Canvas, now: Long): Boolean {
    if (savedBannerStart == 0L || savedBannerText.isEmpty()) return false
    val dur = SAVED_BANNER_MS; val dt = now - savedBannerStart
    if (dt >= dur) { savedBannerStart = 0L; savedBannerText = ""; savedBannerEndedAt = now; return true }
    var space: Key? = null
    for (i in keys.indices) if (keys[i].kind == KIND_SPACE) { space = keys[i]; break }
    if (space == null) return false
    // Jen uvnitr vykreslene klavesy (bez mezer mezi klavesami), s jejimi zaoblenymi rohy.
    val left = space.vx + padX; val right = space.vx + space.vw - padX; val cy = space.y + space.h / 2f
    textPaint.color = (0xFFFFFF - (theme.key and 0xFFFFFF)) or 0xFF000000.toInt(); textPaint.textSize = min(rowH * 0.32f, 15f * density * fontScale); textPaint.typeface = labelFace
    val tw = textPaint.measureText(savedBannerText)
    val total = (right - left) + tw + 40f * density
    val x = right + 20f * density - total * (dt / dur.toFloat())
    canvas.save()
    rect.set(left, space.y + padY, right, space.y + space.h - padY)
    path.reset()
    path.addRoundRect(rect, keyRadius, keyRadius, Path.Direction.CW)
    canvas.clipPath(path)
    val baseY = cy - (textPaint.ascent() + textPaint.descent()) / 2f
    val keepAlign = textPaint.textAlign
    textPaint.textAlign = Paint.Align.LEFT
    val from = savedWordFrom.coerceIn(0, savedBannerText.length)
    val to = savedWordTo.coerceIn(from, savedBannerText.length)
    val w1 = textPaint.measureText(savedBannerText, 0, from)
    val w2 = textPaint.measureText(savedBannerText, from, to)
    canvas.drawText(savedBannerText, 0, from, x, baseY, textPaint)
    val keepColor = textPaint.color
    textPaint.color = theme.accent or 0xFF000000.toInt()
    canvas.drawText(savedBannerText, from, to, x + w1, baseY, textPaint)
    textPaint.color = keepColor
    canvas.drawText(savedBannerText, to, savedBannerText.length, x + w1 + w2, baseY, textPaint)
    textPaint.textAlign = keepAlign
    canvas.restore(); textPaint.typeface = baseFace
    return true
}

/**
 * Obecna informacni hlaska pres mezernik. Prekryje beznejsi hlasky (zkopirovano, ulozene slovo); citliva informace a ghost
 * mode maji prednost. Vraci false, kdyz ji mezernik ukazat nemuze.
 */
fun KeyboardView.showInfoNotice(text: String): Boolean {
    if (dictating || rowEditMode || sensitiveStart != 0L || ghostBannerStart != 0L) return false
    var hasSpace = false
    for (i in keys.indices) if (keys[i].kind == KIND_SPACE) { hasSpace = true; break }
    if (!hasSpace) return false
    infoText = text.replace('\n', ' ')
    infoStart = SystemClock.uptimeMillis()
    infoDur = 0L
    savedBannerStart = 0L
    copiedStart = 0L
    invalidate()
    return true
}

/** Informacni text bezi mezernikem zprava doleva; delsi text bezi dele, stejnou rychlosti. Bez alokace. */
internal fun KeyboardView.drawInfoNotice(canvas: Canvas, now: Long): Boolean {
    if (infoStart == 0L) return false
    var space: Key? = null
    for (i in keys.indices) if (keys[i].kind == KIND_SPACE) { space = keys[i]; break }
    if (space == null) {
        infoStart = 0L
        return true
    }
    val left = space.vx + padX
    val right = space.vx + space.vw - padX
    val cy = space.y + space.h / 2f
    textPaint.color = theme.text
    textPaint.textSize = min(rowH * 0.32f, 15f * density * fontScale)
    textPaint.typeface = labelFace
    val tw = textPaint.measureText(infoText)
    val total = (right - left) + tw + 40f * density
    if (infoDur == 0L) infoDur = max(INFO_MIN_MS, (total / (INFO_DP_PER_MS * density)).toLong())
    val dt = now - infoStart
    if (dt >= infoDur) {
        infoStart = 0L
        infoText = ""
        textPaint.typeface = baseFace
        return true
    }
    val x = right + 20f * density - total * (dt / infoDur.toFloat())
    canvas.save()
    rect.set(left, space.y + padY, right, space.y + space.h - padY)
    path.reset()
    path.addRoundRect(rect, keyRadius, keyRadius, Path.Direction.CW)
    canvas.clipPath(path)
    val keepAlign = textPaint.textAlign
    textPaint.textAlign = Paint.Align.LEFT
    canvas.drawText(infoText, x, cy - (textPaint.ascent() + textPaint.descent()) / 2f, textPaint)
    textPaint.textAlign = keepAlign
    canvas.restore()
    textPaint.typeface = baseFace
    return true
}

/** Samocinna oprava: puvodni slovo cervene a nove zelene uvnitr mezerniku. Dulezitejsi bezici hlasku neprerusi. */
internal fun KeyboardView.showFix(old: String, new: String) {
    if (dictating || rowEditMode || sensitiveStart != 0L || ghostBannerStart != 0L || infoStart != 0L) return
    fixOld = old
    fixNew = new
    fixStart = SystemClock.uptimeMillis()
    savedBannerStart = 0L
    copiedStart = 0L
    invalidate()
}

/** Oprava uz neplati (vracena nebo jine pole): z mezerniku zmizi hned. */
internal fun KeyboardView.hideFix() {
    if (fixStart == 0L) return
    fixStart = 0L
    savedBannerEndedAt = SystemClock.uptimeMillis()
    invalidate()
}

/**
 * Oprava pres cely mezernik: tmavy podklad (barvy jsou citelne na kazdem stylu), puvodni slovo, sipka, nove slovo.
 * Dlouha slova se zmensi, aby se vesla. Bez alokace.
 */
internal fun KeyboardView.drawFix(canvas: Canvas, now: Long): Boolean {
    if (fixStart == 0L) return false
    val dt = now - fixStart
    var space: Key? = null
    for (i in keys.indices) if (keys[i].kind == KIND_SPACE) { space = keys[i]; break }
    if (space == null || dt >= FIX_SHOW_MS || sensitiveStart != 0L || ghostBannerStart != 0L || infoStart != 0L ||
        savedBannerStart != 0L || copiedStart != 0L) {
        fixStart = 0L
        savedBannerEndedAt = now
        return true
    }
    val show = min(dt / FIX_IN_MS.toFloat(), (FIX_SHOW_MS - dt) / FIX_OUT_MS.toFloat()).coerceIn(0f, 1f)
    val alpha = (255f * show).toInt()
    val left = space.vx + padX
    val right = space.vx + space.vw - padX
    val cy = space.y + space.h / 2f
    rect.set(left, space.y + padY, right, space.y + space.h - padY)
    glowPaint.shader = null
    glowPaint.color = FIX_BACK
    glowPaint.alpha = alpha
    canvas.drawRoundRect(rect, keyRadius, keyRadius, glowPaint)
    glowPaint.alpha = 255
    textPaint.typeface = labelFace
    textPaint.textSize = min(rowH * 0.34f, 16f * density * fontScale)
    val gap = 7f * density
    val room = right - left - 16f * density
    val arrow = textPaint.textSize * 0.8f
    val need = textPaint.measureText(fixOld) + textPaint.measureText(fixNew) + arrow + 2f * gap
    val scale = min(1f, room / need)
    val wOld = textPaint.measureText(fixOld)
    canvas.save()
    canvas.scale(scale, scale, (left + right) / 2f, cy)
    val base = cy - (textPaint.ascent() + textPaint.descent()) / 2f
    val x = (left + right - need) / 2f
    val keepAlign = textPaint.textAlign
    textPaint.textAlign = Paint.Align.LEFT
    textPaint.color = FIX_OLD
    textPaint.alpha = alpha
    canvas.drawText(fixOld, x, base, textPaint)
    textPaint.color = FIX_NEW
    textPaint.alpha = alpha
    canvas.drawText(fixNew, x + wOld + 2f * gap + arrow, base, textPaint)
    // Sipka z car: vlastni pismo ji mit nemusi.
    glowPaint.color = FIX_ARROW
    glowPaint.alpha = alpha
    val keepWidth = glowPaint.strokeWidth
    glowPaint.strokeWidth = 1.6f * density
    val ax = x + wOld + gap + arrow
    val head = arrow * 0.32f
    canvas.drawLine(ax - arrow, cy, ax, cy, glowPaint)
    canvas.drawLine(ax - head, cy - head, ax, cy, glowPaint)
    canvas.drawLine(ax - head, cy + head, ax, cy, glowPaint)
    glowPaint.strokeWidth = keepWidth
    glowPaint.alpha = 255
    textPaint.textAlign = keepAlign
    canvas.restore()
    textPaint.typeface = baseFace
    return true
}
