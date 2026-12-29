package cz.reallyfast

import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Shader
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

// Barvy prave kreslene klavesy: duha, druhe barvy, ocas, uspesne slovo. Vola se z onDraw, nic nealokuje (krome prepareEdgeGlow).
// Presunuto z KeyboardView.kt, kde zustava stav.

/** Nastavi barvy pro klavesu se stredem `cx` (bez alokace). */
internal fun KeyboardView.applyRainbow(cx: Float) {
    baseKey = theme.key
    baseText = theme.text
    keyAccent = theme.accent
    val m = rbMask
    if (m == 0L) return
    val c = rainbow(cx / max(1f, width.toFloat()))
    if (m and RB_KEY != 0L) baseKey = c
    if (m and RB_TEXT != 0L) baseText = c
    if (m and RB_ACCENT != 0L) keyAccent = c
    if (m and RB_OUTLINE != 0L) outlineCol = c
    if (m and RB_DIGIT_KEY != 0L) digitKeyCol = c
    if (m and RB_DIGIT_TEXT != 0L) digitTextCol = c
    if (m and RB_DIGIT_OUTLINE != 0L) digitOutlineCol = c
    if (m and RB_NEON != 0L) { neon = c; neonText = textOn(c) }
    if (m and RB_PLAIN != 0L) plainTap = c
    if (m and RB_TAP_TEXT != 0L) tapTextCol = c
    if (m and RB_TAP_OUTLINE != 0L) outlineTapCol = c
    if (m and RB_TRACE_KEY != 0L) passedKeyCol = c
    if (m and RB_TRACE_OUTLINE != 0L) traceOutCol = c
    if (m and RB_TRACE_TEXT != 0L) traceTextCol = c
    if (m and RB_DONE_OUTLINE != 0L) outlinePassedCol = c
    if (m and RB_DONE_TEXT != 0L) passedTextCol = c
    if (m and RB_HINT != 0L) hintColor = c
    if (m and RB_TAP_HINT != 0L) tapHintCol = c
    if (m and RB_TRACE_HINT != 0L) traceHintCol = c
    if (m and RB_DONE_HINT != 0L) doneHintCol = c
    if (m and RB_CHAR_OUTLINE != 0L) charOutlineCol = c
    if (m and RB_DIGIT_CHAR_OUTLINE != 0L) digitCharOutlineCol = c
}

/** Duha v bublinach: odstin podle klavesy, nad kterou se otviraji. */
internal fun KeyboardView.tintBubbles(cx: Float) {
    if (rbMask and (RB_POPUP or RB_ALTS) == 0L) return
    val c = rainbow(cx / max(1f, width.toFloat()))
    if (rbMask and RB_POPUP != 0L) { popupFill = c; popupFg = textOn(c) }
    if (rbMask and RB_ALTS != 0L) { altsFill = c; altsFg = textOn(c) }
}

/** Barva useku ocasu (bez pruhlednosti): `f` 0..1 od konce k prstu, `x` vodorovna poloha (pro duhu). */
internal fun KeyboardView.trailSeg(f: Float, x: Float): Int {
    val c1 = if (rbMask and RB_TRAIL != 0L) rainbow(x / max(1f, width.toFloat())) and 0x00FFFFFF else trailCol
    if (trailCol2 == 0) return c1
    val c2 = if (rb2Mask and RB2_TRAIL != 0L) rainbow(1f - f) and 0x00FFFFFF else trailCol2
    return Theme.blend(c2, c1, f) and 0x00FFFFFF
}

/** Barva duhy v miste `f` (0..1): prechod mezi sousednimi barvami. Bez alokace. */
internal fun rainbow(f: Float): Int {
    val colors = Theme.RAINBOW_COLORS
    val x = f.coerceIn(0f, 1f) * (colors.size - 1)
    val i = x.toInt().coerceAtMost(colors.size - 2)
    return Theme.blend(colors[i], colors[i + 1], x - i)
}

internal fun textOn(c: Int) = if (Theme.luminance(c) > 0.6f) 0xFF15151A.toInt() else WHITE

/** Dostane `i`-ta klavesa (pismeno, klepnuti) druhou barvu? Po sobe = kazda druha, nahodne = podle zrna. Bez alokace. */
internal fun KeyboardView.isSecond(bit: Int, i: Int, seed: Int = mixSeed): Boolean = SecondColor.pick(randMask and bit != 0, bit, i, seed)

/** Druha barva klavesy v klidu: po sobe v rade, nebo nahodne (stejne az do dalsiho otevreni klavesnice). */
internal fun KeyboardView.restSecond(k: KeyboardView.Key, bit: Int): Boolean = if (randMask and bit != 0) isSecond(bit, k.paintId) else k.odd

/** Nove nahodne rozdani barev (pri otevreni klavesnice). */
internal fun KeyboardView.mixColors() {
    if (randMask == 0) return
    mixSeed = 1 + random.nextInt(1 shl 20)
    invalidate()
}

/** Sila barvy otaceneho pismene: pri otaceni zpet plynule mizi do vychozi barvy. */
internal fun KeyboardView.flipStrength(k: KeyboardView.Key, now: Long): Float {
    if (glowTurnStyle) return LetterTurn.strength(now - k.flipAt, doneTime)
    val up = abs(k.flipTarget) / 10f * FLIP_STEP_MS
    val back = now - k.flipAt - up - FLIP_HOLD_MS * doneTime
    return if (back <= 0f) 1f else (1f - back / (up * doneTime)).coerceIn(0f, 1f)
}

/** Rotace pismenka po uspesnem tahu (styl "otoceni"): cil 90-180 stupnu na jednu stranu, krok 10 stupnu, vydrz 0,25 s, zpet. */
internal fun KeyboardView.flipRotation(k: KeyboardView.Key, now: Long): Float {
    if (k.flipAt == 0L) return 0f
    val dt = now - k.flipAt
    if (dt < 0L) return 0f
    if (glowTurnStyle) {
        // 3D obrat kresli drawKeyFace pres kameru, v rovine se znak netoci.
        if (dt >= LetterTurn.total(doneTime)) nextFlip(k)
        return 0f
    }
    val target = k.flipTarget
    val up = abs(target) / 10f * FLIP_STEP_MS
    val hold = FLIP_HOLD_MS * doneTime
    val down = up * doneTime
    return when {
        dt < up -> target * (dt / up)
        dt < up + hold -> target
        dt < up + hold + down -> target * (1f - (dt - up - hold) / down)
        else -> {
            nextFlip(k)
            0f
        }
    }
}

/** Barva pismene pri otoceni po uspesnem tahu: barva pismen po tahu (a druha barva se s ni strida po pismenech). */
internal fun KeyboardView.flipColor(k: KeyboardView.Key): Int = when {
    glowRainbow -> rainbow(k.flipMix)
    glowCol2 != 0 && !doneKeyNext -> if (glow2Rainbow) rainbow(k.flipMix) else mixArgb(glowColor, glowCol2, k.flipMix)
    glowCol2 != 0 -> if (isSecond(C2_DONE_KEY, k.flipIdx, k.flipSeed)) glowCol2 else glowColor
    else -> glowColor
}

internal fun KeyboardView.tint(cur: Int, x: Int, t: Float): Int {
    // Prechod i klavesa bez vyplne: barvy efektu se skladaji do samostatne pruhledne vrstvy.
    if ((gradKey || !curFill) && t > 0f) {
        val keep = 1f - t
        val na = 1f - (1f - ovA) * keep
        if (na > 0f) {
            ovR = (ovR * ovA * keep + Color.red(x) * t) / na
            ovG = (ovG * ovA * keep + Color.green(x) * t) / na
            ovB = (ovB * ovA * keep + Color.blue(x) * t) / na
        }
        ovA = na
    }
    return Theme.blend(cur, x, t)
}

/** Barva pismene uspesneho slova: sude pismeno prvni barva, liche druha (ve vybarveni podle sloupce klavesy). */
internal fun KeyboardView.succPick(c1: Int, c2: Int, next: Boolean, glow: Float, cx: Float, bit: Int): Int {
    if (c2 == 0 || !next) return c1
    val odd = doneSecond(bit, glow, cx)
    return if (odd) c2 else c1
}

/** Druha barva klavesy uspesneho slova: podle poradi pismene, ve vybarveni podle sloupce; nahodne podle zrna slova. */
private fun KeyboardView.doneSecond(bit: Int, glow: Float, cx: Float): Boolean = when {
    glow > 0f -> isSecond(bit, glowHit, glowPicked.seed)
    randMask and bit != 0 -> isSecond(bit, cx.toInt(), glowPicked.seed)
    else -> (cx / max(1f, width / 10f)).toInt() % 2 == 1
}

/** Barva klavesy `k` pri tahu: sude klavesy prvni barva, liche druha (kdyz je zadana). */
internal fun KeyboardView.passAlt(k: KeyboardView.Key, c1: Int, c2: Int, next: Boolean, bit: Int): Int = if (next && c2 != 0 && isSecond(bit, k.passSeq)) c2 else c1

/** Barva klavesy po tahu: duha, nebo dve barvy (v postupnem stylu podle poradi pismene, ve vybarveni podle sloupce klavesy). */
internal fun KeyboardView.swipeGlowCol(glow: Float, fillSide: Int, cx: Float): Int = when {
    glowRainbow && glow > 0f -> rainbow(if (glowPicked.count > 1) glowHit / (glowPicked.count - 1f) else 0f)
    glowRainbow && fillSide >= 0 -> rainbow(cx / max(1f, width.toFloat()))
    glowRainbow -> glowColor
    glowCol2 != 0 && doneKeyNext && (glow > 0f || fillSide >= 0) -> if (doneSecond(C2_DONE_KEY, glow, cx)) glowCol2 else glowColor
    else -> glowColor
}

/**
 * Intenzita rozsviceni klavesy 0..1 ve stylu "postupne": rozsviti se na prvni pozici pismene ve slove
 * (plynule, zpomalene) a zustane svitit; po prodleve zhasnou vsechna pismena spolecne. Kdyz sviti vic slov, plati
 * to, ktere je na klavese nejsilnejsi (pri shode novejsi).
 */
internal fun KeyboardView.glowAmount(index: Int, now: Long): Float {
    glowHit = -1
    var best = 0f
    for (run in glowRuns) {
        if (run.count == 0) continue
        val hit = letterOf(run, index)
        if (hit < 0) continue
        val a = runAmount(run, hit, now)
        if (a > best || (a == best && a > 0f && run.start > glowPicked.start)) {
            best = a
            glowHit = hit
            glowPicked = run
        }
    }
    return best
}

/** Prvni pozice klavesy `index` ve slove, -1 = neni v nem. */
private fun letterOf(run: GlowRun, index: Int): Int {
    for (j in 0 until run.count) if (run.seq[j] == index) return j
    return -1
}

/**
 * Vybarveni klavesy `index`: vybere slovo, ktere je na ni nejsilnejsi, a nastavi jeho postup do frameFill*.
 * Vraci stranu vyplne, -1 = klavesa v zadnem slove neni.
 */
internal fun KeyboardView.pickFill(index: Int): Int {
    var best = -1f
    var side = -1
    for (run in glowRuns) {
        if (run.count == 0 || index >= run.side.size || run.side[index] < 0) continue
        val a = run.progress * run.alpha
        if (a < best || (a == best && run.start < glowPicked.start)) continue
        best = a
        side = run.side[index]
        glowPicked = run
        frameFillProgress = run.progress
        frameFillAlpha = run.alpha
        frameFillTime = run.time
    }
    return side
}

private fun KeyboardView.runAmount(run: GlowRun, hit: Int, now: Long): Float {
    val elapsed = now - run.start
    if (glowStarStyle) return StarWord.shape(elapsed - hit * StarWord.STEP_MS, doneTime).coerceIn(0f, 1f)
    val fadeT = elapsed - ((run.count - 1) * BLINK_STEP_MS + BLINK_RISE_MS + BLINK_HOLD_MS.stretch(doneTime))
    val out = (fadeT / (BLINK_FADE_MS * doneTime)).coerceIn(0f, 1f)
    val fade = 1f - out * out * (3f - 2f * out)
    val t = elapsed - hit * BLINK_STEP_MS
    if (fade <= 0f || t <= 0L) return 0f
    val x = min(1f, t / BLINK_RISE_MS.toFloat())
    return (1f - (1f - x) * (1f - x)) * fade
}

/** Zare po stranach pro hlasky: shadery se pripravi pri zmene velikosti, ne pri kresleni. */
internal fun KeyboardView.prepareEdgeGlow(w: Int) {
    // Zare po stranach pro hlasku o citlive informaci: oranzova do 15 % sirky (shadery se pripravi tady, ne pri kresleni).
    val edge = w * 0.15f
    glowLeft = LinearGradient(0f, 0f, edge, 0f, LOCK_ON, LOCK_ON and 0x00FFFFFF, Shader.TileMode.CLAMP)
    glowRight = LinearGradient(w.toFloat(), 0f, w - edge, 0f, LOCK_ON, LOCK_ON and 0x00FFFFFF, Shader.TileMode.CLAMP)
    copiedLeft = LinearGradient(0f, 0f, edge, 0f, COPIED_GREEN, COPIED_GREEN and 0x00FFFFFF, Shader.TileMode.CLAMP)
    copiedRight = LinearGradient(w.toFloat(), 0f, w - edge, 0f, COPIED_GREEN, COPIED_GREEN and 0x00FFFFFF, Shader.TileMode.CLAMP)
    ghostLeft = LinearGradient(0f, 0f, edge, 0f, GHOST_EDGE, GHOST_EDGE and 0x00FFFFFF, Shader.TileMode.CLAMP)
    ghostRight = LinearGradient(w.toFloat(), 0f, w - edge, 0f, GHOST_EDGE, GHOST_EDGE and 0x00FFFFFF, Shader.TileMode.CLAMP)
    ghostLeft2 = LinearGradient(0f, 0f, edge, 0f, GHOST_EDGE2, GHOST_EDGE2 and 0x00FFFFFF, Shader.TileMode.CLAMP)
    ghostRight2 = LinearGradient(w.toFloat(), 0f, w - edge, 0f, GHOST_EDGE2, GHOST_EDGE2 and 0x00FFFFFF, Shader.TileMode.CLAMP)
    savedGreenLeft = LinearGradient(0f, 0f, edge, 0f, SAVED_GREEN, SAVED_GREEN and 0x00FFFFFF, Shader.TileMode.CLAMP)
    savedGreenRight = LinearGradient(w.toFloat(), 0f, w - edge, 0f, SAVED_GREEN, SAVED_GREEN and 0x00FFFFFF, Shader.TileMode.CLAMP)
    savedBlueLeft = LinearGradient(0f, 0f, edge, 0f, SAVED_BLUE, SAVED_BLUE and 0x00FFFFFF, Shader.TileMode.CLAMP)
    savedBlueRight = LinearGradient(w.toFloat(), 0f, w - edge, 0f, SAVED_BLUE, SAVED_BLUE and 0x00FFFFFF, Shader.TileMode.CLAMP)
}
