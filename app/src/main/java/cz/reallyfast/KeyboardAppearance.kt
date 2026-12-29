package cz.reallyfast

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.Typeface
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

// Vzhled z nastaveni: barvy, pisma, prechody a rozmery (pripravuji se pri zmene, ne pri kresleni).
// Presunuto z KeyboardView.kt (rozsireni tridy).

internal fun KeyboardView.readRainbow(s: Settings) {
    var m = 0L
    var m2 = 0L
    val j = s.json
    fun on(key: String) = j.optString(key) == Theme.RAINBOW
    fun first(key: String, bit: Long): Boolean = on(key).also { if (it) m = m or bit }
    fun second(key: String, bit: Long): Boolean = on(key).also { if (it) m2 = m2 or bit }
    val one = Theme.RAINBOW_COLORS[0]
    val two = Theme.RAINBOW_GREEN
    if (j.optString("theme") == "custom") {
        first("custom_key", RB_KEY)
        first("custom_text", RB_TEXT)
        if (on("custom_background")) bgRainbow = true
    }
    first("accent_color", RB_ACCENT)
    if (first("outline_color", RB_OUTLINE)) outlineCol = one
    if (first("digit_key_color", RB_DIGIT_KEY)) digitKeyCol = one
    if (first("digit_text_color", RB_DIGIT_TEXT)) digitTextCol = one
    if (first("digit_outline_color", RB_DIGIT_OUTLINE)) digitOutlineCol = one
    if (first("neon_color", RB_NEON)) neon = one
    if (s.keyGlow.not() && first("tap_key_color", RB_PLAIN)) plainTap = one
    if (first("tap_text_color", RB_TAP_TEXT)) tapTextCol = one
    if (first("outline_tap_color", RB_TAP_OUTLINE)) outlineTapCol = one
    if (first("trace_key_color", RB_TRACE_KEY)) passedKeyCol = one
    if (first("trace_outline_color", RB_TRACE_OUTLINE)) traceOutCol = one
    if (first("trace_text_color", RB_TRACE_TEXT)) traceTextCol = one
    if (first("outline_passed_color", RB_DONE_OUTLINE)) outlinePassedCol = one
    if (first("passed_text_color", RB_DONE_TEXT)) passedTextCol = one
    if (first("hint_color", RB_HINT)) hintColor = one
    if (first("tap_hint_color", RB_TAP_HINT)) tapHintCol = one
    if (first("trace_hint_color", RB_TRACE_HINT)) traceHintCol = one
    if (first("passed_hint_color", RB_DONE_HINT)) doneHintCol = one
    if (first("char_outline_color", RB_CHAR_OUTLINE)) charOutlineCol = one
    if (first("digit_char_outline_color", RB_DIGIT_CHAR_OUTLINE)) digitCharOutlineCol = one
    first("popup_color", RB_POPUP)
    first("alts_color", RB_ALTS)
    first("trail_color", RB_TRAIL)
    for (i in 0 until 6) first("paint_color${i + 1}", RB_PAINT shl i)
    if (second("digit_key_color2", RB2_DIGIT_KEY)) digitKeyCol2 = two
    if (second("digit_text_color2", RB2_DIGIT_TEXT)) digitTextCol2 = two
    if (second("digit_outline_color2", RB2_DIGIT_OUTLINE)) digitOutlineCol2 = two
    if (second("tap_text_color2", RB2_TAP_TEXT)) tapTextCol2 = two
    if (second("outline_tap_color2", RB2_TAP_OUTLINE)) outlineTapCol2 = two
    if (second("trace_key_color2", RB2_TRACE_KEY)) traceKeyCol2 = two
    if (second("trace_outline_color2", RB2_TRACE_OUTLINE)) traceOutCol2 = two
    if (second("trace_text_color2", RB2_TRACE_TEXT)) traceTextCol2 = two
    if (second("passed_text_color2", RB2_DONE_TEXT)) passedTextCol2 = two
    if (second("outline_passed_color2", RB2_DONE_OUTLINE)) outlinePassedCol2 = two
    if (second("glow_color2", RB2_GLOW)) glowCol2 = two
    if (second("trail_color2", RB2_TRAIL)) trailCol2 = two and 0x00FFFFFF
    rbMask = m
    rb2Mask = m2
}

internal fun KeyboardView.loadKeyFont(name: String, weight: Int): Typeface {
    if (name == "system" || name.isBlank()) return weightFace(weight)
    if (KeyFonts.isUser(name)) {
        // Klic nese cas a delku souboru: smazane a znovu vlozene pismo stejneho jmena se nacte znovu.
        val source = KeyFonts.userFile(context, name)
        val key = "$name|${source.lastModified()}|${source.length()}"
        fontCache[key]?.let { return it }
        if (!source.isFile) return weightFace(weight)
        return try { KeyFonts.loadUser(context, name).also { fontCache[key] = it } } catch (_: Throwable) { weightFace(weight) }
    }
    val file = KeyFonts.file(context.assets, name, weight)
    fontCache[file]?.let { return it }
    return try { KeyFonts.load(context.assets, file).also { fontCache[file] = it } } catch (_: Throwable) { weightFace(weight) }
}

/** Kod smeru prechodu: 0 shora, 1 zdola, 2 zleva, 3 zprava. */
internal fun gradDirCode(v: String): Int = when (v) {
    "bottom" -> 1
    "left" -> 2
    "right" -> 3
    else -> 0
}

/**
 * Prechod vystredeny na nulu (platno se pri kresleni posune na stred klavesy / znaku): prvni barva je tam, odkud
 * prechod zacina (`dir`: 0 shora, 1 zdola, 2 zleva, 3 zprava), `hw` / `hh` jsou pulrozmery.
 */
private fun gradShader(c1: Int, c2: Int, rainbow: Boolean, dir: Int, hw: Float, hh: Float): LinearGradient {
    val x0 = when (dir) { 2 -> -hw; 3 -> hw; else -> 0f }
    val x1 = when (dir) { 2 -> hw; 3 -> -hw; else -> 0f }
    val y0 = when (dir) { 0 -> -hh; 1 -> hh; else -> 0f }
    val y1 = when (dir) { 0 -> hh; 1 -> -hh; else -> 0f }
    return if (rainbow) LinearGradient(x0, y0, x1, y1, Theme.rainbowFrom(c1), null, Shader.TileMode.CLAMP)
    else LinearGradient(x0, y0, x1, y1, c1, c2, Shader.TileMode.CLAMP)
}

/**
 * Systemove pismo dane tloustky (100-900): pojmenovane rodiny (thin, light, regular, medium, bold, black); mezi nimi
 * se tlustsi pismo dokresluje tahem (`weightExtra`), takze se meni i na pristrojich s malo tloustkami.
 */
private fun weightFace(weight: Int): Typeface {
    val family = when {
        weight <= 150 -> "sans-serif-thin"
        weight <= 350 -> "sans-serif-light"
        weight <= 450 -> "sans-serif"
        weight <= 550 -> "sans-serif-medium"
        weight <= 750 -> "sans-serif"
        else -> "sans-serif-black"
    }
    return Typeface.create(family, if (weight in 551..750) Typeface.BOLD else Typeface.NORMAL)
}

/** Dokresleni tahem (podil velikosti znaku) pro tloustky nad 500. */
private fun weightExtra(weight: Int): Float = if (weight <= 500) 0f else (weight - 500) / 400f * 0.05f

internal fun KeyboardView.applyAppearance() {
    prepareMenuMasks()
    val s = look ?: RustBridge.settings
    animate = s.animations
    drawShadow = s.keyShadow
    drawHints = s.keyHints
    drawTrailEnabled = s.swipeTrail
    trailCol = trailRgb(s.trailColor)
    if (trailCol == 0) trailCol = theme.accent and 0x00FFFFFF
    textCol2 = Theme.parse(s.textColor2, 0)
    textRainbow = s.textColor2 == Theme.RAINBOW
    glowEnabled = s.swipeGlow
    neonEnabled = s.keyGlow
    showPreview = s.keyPopup
    keyRadius = s.keyRadiusDp * density * fit
    gapDp = s.keyGapDp
    rowGapDp = s.rowGapDp
    showDivider = s.numberDivider
    textPercent = s.keyTextPercent
    glowFillStyle = s.glowStyle == "paint"
    glowPixelStyle = s.glowStyle == "pixel"
    glowFlyStyle = s.glowStyle == "ghost"
    flyPosX = s.wordX
    flyPosY = s.wordY
    glitchEffect = s.tapEffect == "glitch"
    ghostEffect = s.tapEffect == "ghost"
    cutEffect = s.tapEffect == "cut"
    orbitEffect = s.tapEffect == "orbit"
    // Plazma je shader (Android 13+); na starsim systemu nebo kdyz se shader nepodari prelozit se chova jako Neon.
    plasmaEffect = s.tapEffect == "plasma"
    if (plasmaEffect && plasma == null) plasma = makePlasma()
    if (plasma == null) plasmaEffect = false
    if (glowFx == null) glowFx = try { GlowFx() } catch (_: Throwable) { null }
    if (popFx == null) popFx = try { PopFx() } catch (_: Throwable) { null }
    if (orbitFx == null) orbitFx = try { OrbitFx() } catch (_: Throwable) { null }
    if (ghostFx == null) ghostFx = try { GhostFx() } catch (_: Throwable) { null }
    if (paintFx == null) paintFx = try { PaintFx() } catch (_: Throwable) { null }
    if (ringFx == null) ringFx = try { RingFx() } catch (_: Throwable) { null }
    if (pixelFx == null) pixelFx = try { PixelFx() } catch (_: Throwable) { null }
    if (burstFx == null) burstFx = try { BurstFx() } catch (_: Throwable) { null }
    if (fillFx == null) fillFx = try { FillFx() } catch (_: Throwable) { null }
    popEffect = s.tapEffect == "pop"
    glowTurnStyle = s.glowStyle == "turn"
    glowStarStyle = s.glowStyle == "stars"
    glowFlipStyle = s.glowStyle == "flip" || glowTurnStyle
    rubberEffect = s.tapEffect == "rubber"
    shapeEffect = s.tapEffect == "shape"
    bgDir = gradDirCode(s.bgGradDir)
    keyDir = gradDirCode(s.keyGradDir)
    digitKeyDir = gradDirCode(s.digitKeyGradDir)
    textDir = gradDirCode(s.textGradDir)
    digitTextDir = gradDirCode(s.digitTextGradDir)
    outlineDir = gradDirCode(s.outlineGradDir)
    charOutlineOn = s.charOutline
    digitCharOutlineOn = s.digitCharOutline
    digitCharOutlineCol = Theme.parse(s.digitCharOutlineColor, 0)
    restKeyNext = s.color2Next("rest", "key")
    restTextNext = s.color2Next("rest", "text")
    restOutNext = s.color2Next("rest", "outline")
    tapKeyNext = s.color2Next("tap", "key")
    tapTextNext = s.color2Next("tap", "text")
    tapOutNext = s.color2Next("tap", "outline")
    traceKeyNext = s.color2Next("swipe", "key")
    traceTextNext = s.color2Next("swipe", "text")
    traceOutNext = s.color2Next("swipe", "outline")
    doneKeyNext = s.color2Next("done", "key")
    doneTextNext = s.color2Next("done", "text")
    doneOutNext = s.color2Next("done", "outline")
    var mask = 0
    for ((i, state) in COLOR2_STATES.withIndex()) for ((j, part) in COLOR2_PARTS.withIndex()) if (s.color2Mode(state, part) == "rand") mask = mask or (1 shl (i * 3 + j))
    randMask = mask
    applyTrailMotion(s.trailExtra, s.trailLift)
    charOutlineCol = Theme.parse(s.charOutlineColor, 0)
    tapCharOutlineCol = Theme.parse(s.tapCharOutlineColor, 0)
    traceCharOutlineCol = Theme.parse(s.traceCharOutlineColor, 0)
    doneCharOutlineCol = Theme.parse(s.passedCharOutlineColor, 0)
    tapDigitCharOutlineCol = Theme.parse(s.tapDigitCharOutlineColor, 0)
    tapKeyDir = gradDirCode(s.tapKeyGradDir)
    tapTextDir = gradDirCode(s.tapTextGradDir)
    tapOutlineDir = gradDirCode(s.tapOutlineGradDir)
    traceKeyDir = gradDirCode(s.traceKeyGradDir)
    traceTextDir = gradDirCode(s.traceTextGradDir)
    traceOutlineDir = gradDirCode(s.traceOutlineGradDir)
    doneKeyDir = gradDirCode(s.doneKeyGradDir)
    doneTextDir = gradDirCode(s.doneTextGradDir)
    doneOutlineDir = gradDirCode(s.doneOutlineGradDir)
    keyWidthDp = s.keyWidthDp
    dashedTrail = s.trailStyle == "dashed"
    pixelTrail = s.trailStyle == "pixel"
    trailWidthDp = s.trailWidthDp
    // Neonovy, Stuha a Blesk kresli sit s barvou v kazdem bode; ta jde na graficke karte az od Androidu 10, jinak Cara.
    meshTrail = if (android.os.Build.VERSION.SDK_INT < 29) MESH_OFF else when (s.trailStyle) {
        "neon" -> MESH_NEON
        "ribbon" -> MESH_RIBBON
        "bolt" -> MESH_BOLT
        else -> MESH_OFF
    }
    if (meshTrail != MESH_OFF && trailMesh == null) trailMesh = TrailMesh()
    wavyTrail = s.trailStyle == "wavy"
    trailLength = s.trailLengthPercent / 100f
    tapTime = s.tapTimePercent / 100f
    traceTime = s.traceTimePercent / 100f
    doneTime = s.doneTimePercent / 100f
    traceOn = s.trailExtra != "off"
    traceDraw = s.trailExtra == "draw"
    // Bez animaci se klavesy jen obarvi jako u klasicke stopy.
    traceSmoke = s.trailExtra == "smoke" && s.animations
    if (!traceSmoke) for (k in keys) k.clearSmoke()
    traceLines = s.trailExtra == "lines"
    if (!traceLines) lineFx.clear()
    if (traceSmoke && smokeFx == null) {
        TraceSmoke.warm()
        smokeFx = TraceSmoke()
    }
    // Napul cesty mezi znakem a pozadim: znak nad kourem zustane citelny.
    smokeGray = Theme.blend(theme.text, theme.background, 0.58f)
    if (!traceDraw) for (line in drawnLines) line.clear()
    drawnPaint.color = Theme.parse(s.traceKeyColor, 0).let { if (it == 0) theme.accent else it }
    drawnPaint.strokeWidth = (1.5f + s.trailWidthDp * 1.1f) * density
    if (sampleOnly != 0) applySampleOnly()
    fireTrail = s.trailStyle == "fire"
    paintEffect = s.tapEffect == "paint" && s.keyGlow
    val sig = s.tapEffect + s.keyGlow
    if (sig != effectSig) {
        effectSig = sig
        java.util.Arrays.fill(paintIdx, -1)
        paintNext = 0
        paintUndoSlot = -1
    }
    // passedTextCol = znak uspesneho slova, ne znak pri pruchodu (ten je traceTextCol).
    passedTextCol = Theme.parse(s.passedTextColor, 0)
    val cf = loadKeyFont(s.keyFont, s.labelWeight)
    labelFace = cf
    // Vysledne slovo stylu Text je stejnym pismem jako klavesy.
    flyFill.typeface = labelFace
    flyOutline.typeface = labelFace
    digitFace = loadKeyFont(s.keyFont, s.digitWeight)
    // Rodina pisem ma pro tloustku vlastni rezy, nic se nedokresluje.
    val realWeights = KeyFonts.isFamily(context.assets, s.keyFont)
    labelExtra = if (realWeights) 0f else weightExtra(s.labelWeight)
    digitExtra = if (realWeights) 0f else weightExtra(s.digitWeight)
    // Barva stopy je samostatna (barva cary klavesy neobarvuje); prazdna = akcent.
     passedKeyCol = Theme.parse(s.traceKeyColor, 0)
    traceOutCol = Theme.parse(s.traceOutlineColor, 0)
    traceOutCol2 = Theme.parse(s.traceOutlineColor2, 0)
    traceKeyCol2 = Theme.parse(s.traceKeyColor2, 0)
    traceTextCol = Theme.parse(s.traceTextColor, 0)
    traceTextCol2 = Theme.parse(s.traceTextColor2, 0)
    passedTextCol2 = Theme.parse(s.passedTextColor2, 0)
    outlinePassedCol2 = Theme.parse(s.outlinePassedColor2, 0)
    hintFace = cf // napoveda ma stejne pismo jako znaky
    tapTextCol = Theme.parse(s.tapTextColor, 0)
    paintCols[0] = Theme.parse(s.paintColor1, 0xFF0080FF.toInt())
    paintCols[1] = Theme.parse(s.paintColor2, 0xFFFF5100.toInt())
    paintCols[2] = Theme.parse(s.paintColor3, 0xFF6A02E8.toInt())
    paintCols[3] = Theme.parse(s.paintColor4, 0xFF22C55E.toInt())
    paintCols[4] = Theme.parse(s.paintColor5, 0xFFFFD60A.toInt())
    paintCols[5] = Theme.parse(s.paintColor6, 0xFFEC4899.toInt())
    paintCount = if (s.paintMore) 6 else 3
    digitTextCol = Theme.parse(s.digitTextColor, 0)
    digitKeyCol = Theme.parse(s.digitKeyColor, 0)
    digitKeyCol2 = Theme.parse(s.digitKeyColor2, 0)
    digitTextCol2 = Theme.parse(s.digitTextColor2, 0)
    keyCol2 = Theme.parse(s.keyColor2, 0)
    bgCol2 = Theme.parse(s.backgroundColor2, 0)
    keyRainbow = s.keyColor2 == Theme.RAINBOW
    bgRainbow = s.backgroundColor2 == Theme.RAINBOW
    hintScale = s.hintPercent / 100f
    val hc = Theme.parse(s.hintColor, 0)
    hintColor = if (s.hintColor.isEmpty() || hc == 0) theme.hint else hc
    tapHintCol = Theme.parse(s.tapHintColor, 0)
    traceHintCol = Theme.parse(s.traceHintColor, 0)
    doneHintCol = Theme.parse(s.passedHintColor, 0)
    fontScale = resources.configuration.fontScale
    if (!hintOverride) {
        hintX = s.keyHintX
        hintY = s.keyHintY
    }
    if (!labelOverride) {
        labelX = s.keyLabelX
        labelY = s.keyLabelY
    }
    neon = Theme.parse(s.neonColor, 0xFF0080FF.toInt())
    neonText = textOn(neon)
    neon2 = Theme.parse(s.neonColor2, 0)
    neon2Rainbow = s.neonColor2 == Theme.RAINBOW
    // Bez efektu plati vlastni barva klavesy; druha barva funguje i bez ni (nenapadny zaklad).
    plainTap = if (s.keyGlow) 0 else Theme.parse(s.tapKeyColor, 0)
    if (!s.keyGlow && plainTap == 0 && (neon2 != 0 || neon2Rainbow)) plainTap = Theme.blend(theme.background, theme.text, 0.2f)
    outlineCol = Theme.parse(s.outlineColor, 0)
    outlineCol2 = Theme.parse(s.outlineColor2, 0)
    outlineRainbow = s.outlineColor2 == Theme.RAINBOW
    digitOutlineCol = Theme.parse(s.digitOutlineColor, 0)
    digitOutlineCol2 = Theme.parse(s.digitOutlineColor2, 0)
    digitOutlineRainbow = s.digitOutlineColor2 == Theme.RAINBOW
    outlineTapCol = Theme.parse(s.outlineTapColor, 0)
    outlineTapCol2 = Theme.parse(s.outlineTapColor2, 0)
    tapTextCol2 = Theme.parse(s.tapTextColor2, 0)
    specialOutline = s.specialOutline
    keyFill = s.keyFill
    glowCol2 = Theme.parse(s.glowColor2, 0)
    trailCol2 = trailRgb(s.trailColor2)
    outlinePassedCol = Theme.parse(s.outlinePassedColor, 0)
    outlineW = s.outlineWidthDp * density
    readRainbow(s)
    fillMissingFirstColors()
     outlineOn = outlineCol != 0 || digitOutlineCol != 0 || outlineTapCol != 0 || outlinePassedCol != 0 || outlinePassedCol2 != 0 || traceOutCol != 0 || traceOutCol2 != 0 || specialOutline
    glowRainbow = s.glowColor == Theme.RAINBOW
    glowColor = if (glowRainbow) Theme.RAINBOW_COLORS[0] else Theme.parse(s.glowColor, 0xFF0080FF.toInt())
    glowText = textOn(glowColor)
    // Prazdna barva = automaticka (podle motivu), jinak vlastni barva s automatickym kontrastem textu.
    val pc = Theme.parse(s.popupColor, 0)
    if (s.popupColor.isEmpty() || pc == 0) {
        popupFill = Theme.autoPopup(theme.key)
        popupFg = textOn(popupFill)
    } else {
        popupFill = pc
        popupFg = textOn(pc)
    }
    val ac = Theme.parse(s.altsColor, 0)
    if (s.altsColor.isEmpty() || ac == 0) {
        altsFill = Theme.autoPopup(theme.key)
        altsFg = textOn(altsFill)
    } else {
        altsFill = ac
        altsFg = textOn(ac)
    }
    // Zvyrazneni vybrane polozky: accent; kdyz je moc blizko barve listy, kontrastni (barva textu listy).
    if (colorDistance(altsFill, theme.accent) < 90f) {
        altsSelFill = altsFg
        altsSelFg = altsFill
    } else {
        altsSelFill = theme.accent
        altsSelFg = theme.onAccent
    }
    baseKey = theme.key
    baseText = theme.text
    keyAccent = theme.accent
    updateMetrics()
}

/** Nejmensi sirka klavesy s mezerou, do ktere se jeste vejde siroky znak pri nastavenem pismu a velikosti. */
internal fun KeyboardView.minKeyUnit(): Float {
    val p = android.graphics.Paint()
    p.typeface = labelFace
    p.textSize = LABEL_BASE_DP * density * fit * textPercent / 100f
    return max(p.measureText("W"), p.measureText("M")) + gapDp * density * fit + 4f * density
}

/** Sirka obycejne klavesy z nastaveni v px; na sirku a v jednorucnim rezimu ve stejnem pomeru k rade jako na vysku. */
internal fun KeyboardView.fixedKeyWidth(unit: Float): Float {
    val wanted = if (squeezed()) keyWidthDp * density * unit * 10f / max(1f, shortSide()) else keyWidthDp * density
    return min(max(wanted, minKeyUnit()), unit)
}

private fun KeyboardView.shortSide(): Float = resources.displayMetrics.let { min(it.widthPixels, it.heightPixels) }.toFloat()

/** Jsou klavesy jinak velke, nez jak je popisuje nastaveni (telefon na sirku, jednorucni rezim)? */
private fun KeyboardView.squeezed(): Boolean = sampleKey == null && sampleRow.isEmpty() &&
    (compact || resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE)

/** Meritko znaku, napoved, mezer a zaobleni podle skutecne velikosti klaves (1 = presne podle nastaveni). */
internal fun KeyboardView.updateFit() {
    fit = 1f
    if (!squeezed() || width <= 0 || height <= 0) return
    val s = look ?: RustBridge.settings
    val natural = (if (s.showNumberRow) 5 else 4) * (s.keyHeightDp + s.rowGapDp - 8) * density
    fit = fitScale(height.toFloat(), natural, if (compact) width.toFloat() else shortSide(), shortSide())
}

/** Vypne casti tahu, ktere ukazka zrovna nepredvadi. */
internal fun KeyboardView.applySampleOnly() {
    if (sampleOnly != ONLY_TAIL) drawTrailEnabled = false
    if (sampleOnly != ONLY_TRACE) {
        traceOn = false
        traceSmoke = false
        traceLines = false
        trailMotion = MOTION_NONE
    }
    if (sampleOnly != ONLY_WORD) glowEnabled = false
}

/**
 * Druha barva funguje i bez prvni: misto chybejici prvni se doplni nenapadny zaklad (stejne jako u barvy
 * klaves cislic), takze vysledek je jen o neco slabsi.
 */
internal fun KeyboardView.fillMissingFirstColors() {
    val soft = Theme.blend(theme.background, theme.text, 0.2f)
    // Obrys cislic drive nez obecny obrys: bez vlastniho si ho bere z obecneho, jen kdyz ten je zadany.
    if (digitOutlineCol == 0 && outlineCol == 0 && (digitOutlineCol2 != 0 || digitOutlineRainbow)) digitOutlineCol = soft
    if (outlineCol == 0 && (outlineCol2 != 0 || outlineRainbow)) outlineCol = soft
    if (outlineTapCol == 0 && outlineTapCol2 != 0) outlineTapCol = soft
    if (traceOutCol == 0 && traceOutCol2 != 0) traceOutCol = soft
    if (outlinePassedCol == 0 && outlinePassedCol2 != 0) outlinePassedCol = soft
    if (tapTextCol == 0 && tapTextCol2 != 0) tapTextCol = theme.text
    if (traceTextCol == 0 && traceTextCol2 != 0) traceTextCol = theme.text
    if (passedTextCol == 0 && passedTextCol2 != 0) passedTextCol = theme.text
    if (passedKeyCol == 0 && traceKeyCol2 != 0) passedKeyCol = Theme.blend(theme.key, theme.accent, 0.55f)
}

/** Barva cary jako RGB; 0 = nenastavena. Cista cerna se proto vraci jako 1 (okem stejna). */
private fun trailRgb(hex: String): Int {
    val color = Theme.parse(hex, 0)
    if (color == 0) return 0
    return max(1, color and 0x00FFFFFF)
}

/** Vzdalenost dvou barev v RGB (0..441). */
private fun colorDistance(a: Int, b: Int): Float {
    val dr = (Color.red(a) - Color.red(b)).toFloat()
    val dg = (Color.green(a) - Color.green(b)).toFloat()
    val db = (Color.blue(a) - Color.blue(b)).toFloat()
    return sqrt(dr * dr + dg * dg + db * db)
}

/**
 * Mezery mezi klavesami a velikost znaku. Vodorovna mezera = key_gap_dp, svisla = row_gap_dp.
 * Velikost znaku (key_text_percent) a napovedy (hint_percent) nezavisi na rozmerech klaves: meni se jen tim jednim nastavenim.
 */
internal fun KeyboardView.updateMetrics() {
    padX = gapDp * 0.5f * density * fit
    padY = rowGapDp * 0.5f * density * fit
    if (rowH > 1f) padY = min(padY, rowH * 0.3f)
    labelSize = LABEL_BASE_DP * density * fit * textPercent / 100f
    val effUnitW = if (keyWidthDp > 0) fixedKeyWidth(unitW) else unitW
    // Prechod klavesy je vystredeny na stred klavesy (onDraw posune platno), pozadi pokryva cely pohled.
    // Prechody jsou vystredene na nulu; kresleni posune platno na stred klavesy (zadna matice, zadny novy shader pri kresleni).
    val kw = max(1f, effUnitW - 2f * padX) / 2f
    val kh = max(1f, rowH - 2f * padY) / 2f
    gradHalfW = kw
    val tw = max(1f, labelSize * 0.45f)
    val th = max(1f, labelSize * 0.4f)
    keyShader = when {
        keyRainbow -> gradShader(theme.key, 0, true, keyDir, kw, kh)
        keyCol2 != 0 && !restKeyNext -> gradShader(theme.key, keyCol2, false, keyDir, kw, kh)
        else -> null
    }
    outlineShader = when {
        outlineCol == 0 -> null
        outlineRainbow -> gradShader(outlineCol, 0, true, outlineDir, kw, kh)
        outlineCol2 != 0 && !restOutNext -> gradShader(outlineCol, outlineCol2, false, outlineDir, kw, kh)
        else -> null
    }
    val digitOutBase = if (digitOutlineCol != 0) digitOutlineCol else outlineCol
    digitOutlineShader = when {
        digitOutBase == 0 -> null
        digitOutlineRainbow -> gradShader(digitOutBase, 0, true, outlineDir, kw, kh)
        digitOutlineCol2 != 0 && !restOutNext -> gradShader(digitOutBase, digitOutlineCol2, false, outlineDir, kw, kh)
        else -> null
    }
    textShader = when {
        labelSize <= 0f -> null
        textRainbow -> gradShader(theme.text, 0, true, textDir, tw, th)
        textCol2 != 0 && !restTextNext -> gradShader(theme.text, textCol2, false, textDir, tw, th)
        else -> null
    }
    digitKeyShader = if (digitKeyCol2 != 0 && !restKeyNext) gradShader(if (digitKeyCol != 0) digitKeyCol else theme.key, digitKeyCol2, rb2Mask and RB2_DIGIT_KEY != 0L, digitKeyDir, kw, kh) else null
    digitTextShader = if (digitTextCol2 != 0 && !restTextNext && labelSize > 0f) gradShader(if (digitTextCol != 0) digitTextCol else theme.text, digitTextCol2, rb2Mask and RB2_DIGIT_TEXT != 0L, digitTextDir, tw, th) else null
    // Druhe barvy po klepnuti a neonu: prechod uvnitr jedne klavesy (shora dolu).
    tapTextShader = if (tapTextCol2 != 0 && !tapTextNext && labelSize > 0f) gradShader(if (tapTextCol != 0) tapTextCol else theme.text, tapTextCol2, rb2Mask and RB2_TAP_TEXT != 0L, tapTextDir, tw, th) else null
    tapOutShader = if (outlineTapCol2 != 0 && !tapOutNext) gradShader(if (outlineTapCol != 0) outlineTapCol else theme.accent, outlineTapCol2, rb2Mask and RB2_TAP_OUTLINE != 0L, tapOutlineDir, kw, kh) else null
    val plainNeon = !(paintEffect || glitchEffect || ghostEffect || orbitEffect || popEffect || plasmaEffect || cutEffect)
    neonShader = when {
        neon2 == 0 || neon2Rainbow || tapKeyNext -> null
        !neonEnabled -> if (plainTap != 0) gradShader(plainTap, neon2, false, tapKeyDir, kw, kh) else null
        plainNeon -> gradShader(neon, neon2, false, tapKeyDir, kw, kh)
        else -> null
    }
    // Prechod pri tahu a po uspesnem tahu: jen kdyz jsou zadane obe barvy daneho prvku.
    traceKeyShader = if (!traceKeyNext && passedKeyCol != 0 && traceKeyCol2 != 0) gradShader(passedKeyCol, traceKeyCol2, rb2Mask and RB2_TRACE_KEY != 0L, traceKeyDir, kw, kh) else null
    traceOutShader = if (!traceOutNext && traceOutCol != 0 && traceOutCol2 != 0) gradShader(traceOutCol, traceOutCol2, rb2Mask and RB2_TRACE_OUTLINE != 0L, traceOutlineDir, kw, kh) else null
    traceTextShader = if (!traceTextNext && traceTextCol != 0 && traceTextCol2 != 0 && labelSize > 0f) gradShader(traceTextCol, traceTextCol2, rb2Mask and RB2_TRACE_TEXT != 0L, traceTextDir, tw, th) else null
    doneKeyShader = if (!doneKeyNext && !glowRainbow && glowCol2 != 0) gradShader(glowColor, glowCol2, rb2Mask and RB2_GLOW != 0L, doneKeyDir, kw, kh) else null
    doneOutShader = if (!doneOutNext && outlinePassedCol != 0 && outlinePassedCol2 != 0) gradShader(outlinePassedCol, outlinePassedCol2, rb2Mask and RB2_DONE_OUTLINE != 0L, doneOutlineDir, kw, kh) else null
    doneTextShader = if (!doneTextNext && passedTextCol != 0 && passedTextCol2 != 0 && labelSize > 0f) gradShader(passedTextCol, passedTextCol2, rb2Mask and RB2_DONE_TEXT != 0L, doneTextDir, tw, th) else null
    // Prechod uvnitr klavesy jen u obvodu; ostatni efekty druhou barvu strida / losuje (nextNeon).
    drawnRainbow = if (rbMask and RB_TRACE_KEY != 0L) LinearGradient(0f, 0f, max(1f, width.toFloat()), 0f, Theme.RAINBOW_COLORS, null, Shader.TileMode.CLAMP) else null
    val bw = width.toFloat()
    val bh = height.toFloat()
    val bx0 = if (bgDir == 3) bw else 0f
    val bx1 = if (bgDir == 2) bw else if (bgDir == 3) 0f else 0f
    val by0 = if (bgDir == 1) bh else 0f
    val by1 = if (bgDir == 0) bh else if (bgDir == 1) 0f else 0f
    bgShader = when {
        width <= 0 || height <= 0 -> null
        bgRainbow -> LinearGradient(bx0, by0, bx1, by1, Theme.rainbowFrom(theme.background), null, Shader.TileMode.CLAMP)
        bgCol2 != 0 -> LinearGradient(bx0, by0, bx1, by1, theme.background, bgCol2, Shader.TileMode.CLAMP)
        else -> null
    }
    resetSpaceShaders()
    spaceShaderArr = arrayOf(keyShader, outlineShader, neonShader, traceKeyShader, doneKeyShader, traceOutShader, doneOutShader, tapOutShader)
}

internal fun KeyboardView.prepareMenuMasks() {
    if (clipMask != null && gearMask != null) return
    val size = (48f * density * 0.2f * 2.8f * 1.2f).toInt().coerceAtLeast(16)
    clipMask = clipMask ?: maskOf(R.drawable.ic_bar_schranka, size)
    gearMask = gearMask ?: maskOf(R.drawable.ic_menu_nastaveni, size)
}

internal fun KeyboardView.maskOf(id: Int, size: Int): Bitmap? = try {
    var b = BitmapFactory.decodeResource(resources, id) ?: Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also {
        // Vektor: nakresli se rovnou v cilove velikosti.
        val d = context.getDrawable(id)!!
        d.setBounds(0, 0, size, size)
        d.draw(android.graphics.Canvas(it))
    }
    while (b.width / 2 >= size) b = Bitmap.createScaledBitmap(b, b.width / 2, b.height / 2, true)
    if (b.width != size) b = Bitmap.createScaledBitmap(b, size, size, true)
    b.extractAlpha()
} catch (_: Throwable) {
    null
}
