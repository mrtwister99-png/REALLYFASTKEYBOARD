package cz.reallyfast

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Shader
import cz.reallyfast.KeyboardView.Key
import kotlin.math.max
import kotlin.math.min

// Kresleni jedne klavesy: vypln, obrys, efekty a znak.
// Presunuto z KeyboardView.kt (rozsireni tridy), kresleni nealokuje.

internal fun KeyboardView.secondKeyFill(k: Key): Boolean = (keyCol2 != 0 || keyRainbow) && (k.kind == KIND_CHAR || k.kind == KIND_SPACE)

/** Siroka klavesa (mezernik): prechody barev se roztahnou na jeji sirku, jinak by za sirkou bezne klavesy zustala jedna barva. */
internal fun KeyboardView.fitSpaceShaders(k: Key) {
    val sx = max(1f, (k.vw / 2f - padX) / gradHalfW)
    if (sx <= 1.001f) return
    gradFit.setScale(sx, 1f)
    spaceFitted = true
    for (s in spaceShaderArr) s?.setLocalMatrix(gradFit)
}

internal fun KeyboardView.resetSpaceShaders() {
    if (!spaceFitted) return
    spaceFitted = false
    for (s in spaceShaderArr) s?.setLocalMatrix(null)
}

/** Jedna klavesa se vsemi efekty. */
internal fun KeyboardView.drawKey(canvas: Canvas, ki: Int, k: Key, now: Long, radius: Float, upper: Boolean) {
    val p = if (k.changedAt == 0L) 0f else pressAmount(k, now)
    if (animate && k.changedAt != 0L && now - k.changedAt < RELEASE_ANIM_MS) frameAnimating = true
    // Pohyb pri tahu: cela klavesa se kresli posunuta nebo zmensena, na jejim miste zustane stin.
    if (k.liftAt != 0L) updateMotion(k, now) else { k.liftNow = 0f; k.scaleNow = 1f }
    if (k.liftAt != 0L) frameAnimating = true
    val rubber = k.rubberAt != 0L && updateRubber(k, now)
    val lifted = k.liftNow != 0f || k.scaleNow != 1f
    updateShape(k, now)
    // All Stars: klavesa uspesneho slova je hvezda a trochu vetsi.
    val star = if (frameGlowActive && glowStarStyle && glowAmount(ki, now) > 0f) starShape(now) else 0f
    if (star > 0f) {
        frameShape = Shapes.STAR
        frameShapeA = star
        frameShapeWide = false
    }
    val moving = lifted || rubber || star > 0f
    if (lifted) {
        fill.color = theme.keyShadow
        rect.set(k.vx + padX, k.y + padY, k.vx + k.vw - padX, k.y + k.h - padY)
        drawBox(canvas, radius, fill)
    }
    if (moving) {
        canvas.save()
        applyMotion(canvas, k)
        if (star > 0f) (1f + StarWord.GROW * star).let { canvas.scale(it, it, k.vx + k.vw / 2f, k.y + k.h / 2f) }
    }

    applyRainbow(k.vx + k.vw / 2f)
    val hintText = if (k === hintSample) "1" else k.hint
    val dimKey = (hintFocus && !(k.kind == KIND_CHAR && hintText.isNotEmpty())) ||
        (frameSpotDims && !inSpot(k.vx + k.vw / 2f, k.y + k.h / 2f))
    val marked = k.kind == KIND_CHAR && k.src == markedSrc
    val accentKey = marked || k.kind == KIND_ENTER || (k.kind == KIND_SHIFT && shiftState == SHIFT_CAPS)
    var paintA = 0f
    var pIdx = -1
    var paintFlood = 1f
    var paintSeed = 0f
    if (framePaintLive && (k.kind == KIND_CHAR || k.kind == KIND_SPACE)) {
        var slot = -1
        for (i in 0 until PAINT_SLOTS) if (paintIdx[i] >= 0 && paintSrc[i] == k.paintId) {
            slot = i
            break
        }
        if (slot >= 0) {
            val t = now - paintAt[slot]
            val hold = paintHold[slot]
            paintSeed = (paintAt[slot] and 1023L) / 1023f
            if (t < hold) {
                paintA = 1f
                pIdx = paintIdx[slot]
                if (t < PAINT_FLOOD_MS) {
                    paintFlood = t / PAINT_FLOOD_MS.toFloat()
                    frameAnimating = true
                }
                frameWake = min(frameWake, hold - t)
            } else {
                val f = (t - hold) / (PAINT_FADE_MS * tapTime)
                if (f >= 1f) {
                    paintIdx[slot] = -1
                } else {
                    paintA = 1f - f * f * (3f - 2f * f)
                    pIdx = paintIdx[slot]
                    frameAnimating = true
                }
            }
        }
    }
    val digitOwn = k.isDigit && (digitKeyCol != 0 || digitKeyCol2 != 0)
    val base = when {
        accentKey -> keyAccent
        digitOwn -> if (restKeyNext && digitKeyCol2 != 0 && restSecond(k, C2_REST_KEY)) digitKeyCol2 else if (digitKeyCol != 0) digitKeyCol else baseKey
        k.kind == KIND_CHAR || k.kind == KIND_SPACE -> if (restKeyNext && keyCol2 != 0 && !keyRainbow && restSecond(k, C2_REST_KEY)) keyCol2 else baseKey
        else -> theme.keySpecial
    }
    val shader = if (digitOwn) digitKeyShader else keyShader
    // Druha barva klaves (i duha) vyplni pismena a mezernik i bez prvni barvy klaves.
    curFill = keyFill || digitOwn || secondKeyFill(k) || k.kind == KIND_ENTER
    gradKey = curFill && shader != null && !accentKey && (k.kind == KIND_CHAR || k.kind == KIND_SPACE)
    // Rez: klavesa se rozpuli, pulky odleti a po prodleve se klavesa narodi znovu (cutS = meritko klavesy).
    var cutT = -1L
    var cutS = 1f
    if (k.cutAt != 0L) {
        cutT = (now - k.cutAt).slowed()
        if (cutT >= CUT_TOTAL_MS) {
            k.cutAt = 0L
            cutT = -1L
        } else {
            frameAnimating = true
            if (cutT < 0L) cutT = -1L else cutS = cutScale(cutT)
        }
    }
    ovA = 0f
    ovR = 0f
    ovG = 0f
    ovB = 0f
    val scale = (1f - 0.04f * p) * cutS
    val cx = k.vx + k.vw / 2f
    val cy = k.y + k.h / 2f
    val hw = (k.vw / 2f - padX) * scale
    val hh = (k.h / 2f - padY) * scale

    if (curFill && (drawShadow || frameShadowSpot > 0f) && p < 1f) {
        // Plochy "stin" = tmavsi obrys posunuty o 1.5 dp dolu (zadny blur -> zadna cena navic).
        fill.color = if (frameShadowSpot > 0f) Theme.blend(theme.keyShadow, theme.accent, frameShadowSpot) else theme.keyShadow
        rect.set(cx - hw, cy - hh + shadowOffset * frameShadowMul * (1f - p), cx + hw, cy + hh + shadowOffset * frameShadowMul * (1f - p))
        drawBox(canvas, radius, fill)
    } else if (!curFill && (drawShadow || frameShadowSpot > 0f) && p < 1f && (outlineCol != 0 || (k.isDigit && digitOutlineCol != 0))) {
        // Klavesa bez vyplne: stin je jen spodni pulka obrysu posunuta dolu, vnitrek zustane pruhledny.
        val down = shadowOffset * frameShadowMul * (1f - p)
        stroke.style = Paint.Style.STROKE
        stroke.strokeWidth = 2f * density
        stroke.color = if (frameShadowSpot > 0f) Theme.blend(theme.keyShadow, theme.accent, frameShadowSpot) else theme.keyShadow
        rect.set(cx - hw, cy - hh + down, cx + hw, cy + hh + down)
        canvas.save()
        canvas.clipRect(cx - hw - stroke.strokeWidth, cy + down, cx + hw + stroke.strokeWidth, cy + hh + down + stroke.strokeWidth)
        drawBox(canvas, radius, stroke)
        canvas.restore()
    }
    var keyColor = base
    if (p > 0f) keyColor = tint(keyColor, if (accentKey) theme.text else theme.keyPressed, if (accentKey) 0.25f * p else p)
    // Pri "Kresleni", "Kouri" a "Random lince" se klavesa nevybarvuje, stopa se kresli zvlast.
    val drawing = traceOn && (traceDraw || traceSmoke || traceLines)
    if (drawing) {
        // nic
    } else if (k.passed) {
        val pk = passAlt(k, passedKeyCol, traceKeyCol2, traceKeyNext, C2_TRACE_KEY)
        keyColor = if (pk != 0) tint(keyColor, pk, 1f) else tint(keyColor, keyAccent, 0.55f)
    } else if (k.passedFadeAt != 0L) {
        val pk = passAlt(k, passedKeyCol, traceKeyCol2, traceKeyNext, C2_TRACE_KEY)
        val pkf = 1f - (now - k.passedFadeAt) / (PASSED_FADE_MS * traceTime)
        // Bez vlastni barvy stopy se stejne plynule ztraci vychozi zvyrazneni akcentem.
        if (pkf > 0f) keyColor = if (pk != 0) tint(keyColor, pk, pkf) else tint(keyColor, keyAccent, 0.55f * pkf)
    }
    val glow = if (frameGlowActive && !glowFill) glowAmount(ki, now) else 0f
    val fillSide = if (frameGlowActive && glowFill) pickFill(ki) else -1
    // Duha: v postupnem stylu podle poradi pismene ve slove, ve vybarveni podle vodorovne polohy klavesy.
    val gCol = swipeGlowCol(glow, fillSide, cx)
    val gText = if (glowRainbow || glowCol2 != 0) textOn(gCol) else glowText
    // Uspesne slovo: jak moc je pismeno prave v animaci po tahu (rozsviceni, nebo vybarveni).
    val succAmt = if (glow > 0f) glow else if (fillSide >= 0) (frameFillProgress * frameFillAlpha).coerceIn(0f, 1f) else 0f
    keyTraceA = if (k.passed) 1f else if (k.passedFadeAt != 0L) (1f - (now - k.passedFadeAt) / (PASSED_FADE_MS * traceTime)).coerceIn(0f, 1f) else 0f
    keyDoneA = succAmt
    if (glow > 0f) keyColor = tint(keyColor, gCol, glow)
    val neonA = if (k.neonAt != 0L) neonAmount(k, now) else 0f
    val nc = if (k.neonCol != 0) k.neonCol else neon
    if (neonA > 0f) {
        if (k.neonAt > 0L) frameAnimating = true
        keyColor = tint(keyColor, nc, neonA)
    }
    if (dimKey) keyColor = tint(keyColor, theme.background, 0.7f)
    if (!curFill) {
        // Bez vyplne: nakresli se jen vrstva efektu (stisk, stopa, zare), kdyz nejaka je.
        rect.set(cx - hw, cy - hh, cx + hw, cy + hh)
        if (ovA > 0f) {
            fill.color = Color.argb((255f * ovA).toInt().coerceIn(0, 255), ovR.toInt(), ovG.toInt(), ovB.toInt())
            drawBox(canvas, radius, fill)
        }
    } else if (gradKey) {
        // Prechod z barvy klavesy do druhe barvy: platno se posune na stred klavesy, kde je shader vystredeny.
        canvas.save()
        canvas.translate(cx, cy)
        rect.set(-hw, -hh, hw, hh)
        fill.color = WHITE
        fill.alpha = 255
        fill.shader = shader
        drawBox(canvas, radius, fill)
        fill.shader = null
        if (ovA > 0f) {
            fill.color = Color.argb((255f * ovA).toInt().coerceIn(0, 255), ovR.toInt(), ovG.toInt(), ovB.toInt())
            drawBox(canvas, radius, fill)
        }
        canvas.restore()
        rect.set(cx - hw, cy - hh, cx + hw, cy + hh)
    } else {
        fill.color = keyColor
        rect.set(cx - hw, cy - hh, cx + hw, cy + hh)
        drawBox(canvas, radius, fill)
    }
    if (paintA > 0f && !accentKey && pIdx >= 0) {
        // Barvy: vlna barvy se rozleje po klavese (shader), po case vybledne.
        paintFx?.draw(canvas, cx - hw, cy - hh, 2f * hw, 2f * hh, radius, paintFlood, paintA, paintSeed, paintColor(pIdx, paintSeed), paintColor((pIdx + 1) % paintCount, paintSeed))
    }
    if (fillSide >= 0 && frameFillAlpha > 0f) {
        // Vybarveni (shader): klavesa se zleva / zprava / zdola / shora zaplni barvou z 0 na 100 %, pak vybledne.
        val fillC2 = if (!doneKeyNext && !glowRainbow && glowCol2 != 0) glowCol2 else gCol
        if (glowPixel) {
            val x01 = cx / max(1f, width.toFloat())
            val first = if (glowRainbow) rainbow(x01) else glowColor
            val second = if (glowCol2 == 0) 0 else (if (glow2Rainbow) rainbow(x01) else glowCol2) or 0xFF000000.toInt()
            val shaded = pixelFx?.draw(canvas, cx - hw, cy - hh, 2f * hw, 2f * hh, radius, PIXEL_COLUMNS[fillSide], ki, frameFillProgress, frameFillAlpha.coerceIn(0f, 1f), frameFillTime, first or 0xFF000000.toInt(), second) == true
            if (!shaded) drawPixelFill(canvas, ki, fillSide, cx - hw, cy - hh, cx + hw, cy + hh, radius, first or 0xFF000000.toInt(), second, frameFillProgress, frameFillAlpha.coerceIn(0f, 1f))
        }
        else fillFx?.draw(canvas, cx - hw, cy - hh, 2f * hw, 2f * hh, radius, frameFillProgress, frameFillAlpha.coerceIn(0f, 1f), fillSide, (gCol and 0x00FFFFFF) or 0xFF000000.toInt(), (fillC2 and 0x00FFFFFF) or 0xFF000000.toInt(), doneKeyDir)
    }

    if (!dimKey) keyOverlay(canvas, neonShader, neonA, cx, cy, hw, hh, radius)
    if (!drawing) keyOverlay(canvas, traceKeyShader, keyTraceA, cx, cy, hw, hh, radius)
    if (fillSide < 0) keyOverlay(canvas, doneKeyShader, keyDoneA, cx, cy, hw, hh, radius)

    // Doznivani barvy po projeti tahem a po klepnuti: spolecne pro znak i obrys (bez alokace).
    var passedFade = 0f
    if (!k.passed && k.passedFadeAt != 0L) {
        val f = (now - k.passedFadeAt) / (PASSED_FADE_MS * traceTime)
        if (f >= 1f) {
            k.passedFadeAt = 0L
        } else {
            passedFade = 1f - f
            frameAnimating = true
        }
    }
    var tapF = 0f
    // Barvy klepnuti (znak, obrys, napoveda) sleduji prubeh efektu, ktery na klavese bezi: miziji spolecne s klavesou.
    val tapEnv = if (k.tapAt != 0L) tapEnvelope(k, now, paintA) else -1f
    if (k.tapAt != 0L && tapEnv >= 0f) {
        if (tapEnv <= 0f) {
            k.tapAt = 0L
        } else {
            tapF = tapEnv
            if (k.neonAt != -1L) frameAnimating = true
        }
    } else if (k.tapAt != 0L) {
        val t = now - k.tapAt
        val hold = TAP_TEXT_MS.stretch(tapTime)
        if (t < hold) {
            tapF = 1f
            frameWake = min(frameWake, hold - t)
        } else {
            val f = (t - hold) / (TAP_TEXT_FADE_MS * tapTime)
            if (f >= 1f) {
                k.tapAt = 0L
            } else {
                tapF = 1f - f
                frameAnimating = true
            }
        }
    }
    k.hintTap = tapF
    k.hintTrace = keyTraceA
    k.hintDone = succAmt
    // Obrys klavesy; vraci barvu obrysu znaku.
    val charOc = drawKeyOutline(canvas, k, cx, cy, hw, hh, radius, tapF, passedFade, succAmt, glow, cutS, dimKey)
    drawKeyEffects(canvas, k, now, cx, cy, hw, hh, radius, tapF, cutS, nc)
    val baseFg = when {
        // Bez vyplne je Enter a Caps Lock poznat podle znaku v barve akcentu.
        accentKey -> if (curFill) theme.onAccent else keyAccent
        k.isDigit && digitTextCol != 0 -> digitTextCol
        else -> baseText
    }
    var fg = baseFg
    // Kolik zakladni barvy (i prechodu) pod docasnymi stavy zbyva; 1 = zadny stav.
    var share = 1f
    if (restTextNext && !accentKey && k.kind == KIND_CHAR && restSecond(k, C2_REST_TEXT)) {
        if (k.isDigit && digitTextCol2 != 0) fg = digitTextCol2 else if (textCol2 != 0 && !textRainbow && !(k.isDigit && digitTextCol != 0)) fg = textCol2
    }
    if (paintA > 0f && !accentKey) {
        fg = Theme.blend(fg, textOn(paintColor(pIdx, paintSeed)), paintA)
        share *= 1f - paintA
    }
    if (k.passed) {
        if (!drawing) {
            fg = Theme.blend(fg, theme.onAccent, 0.55f)
            share *= 0.45f
        }
        // Znak stopy: vsechny projete klavesy, ne jen ta pod prstem.
        val ttc = passAlt(k, traceTextCol, traceTextCol2, traceTextNext, C2_TRACE_TEXT)
        if (ttc != 0) {
            fg = ttc
            share = 0f
        }
    } else if (passedFade > 0f) {
        // Doznivani znaku stopy po zvednuti prstu, stejne jako u klavesy a obrysu.
        if (!drawing) {
            fg = Theme.blend(fg, theme.onAccent, 0.55f * passedFade)
            share *= 1f - 0.55f * passedFade
        }
        val ttc = passAlt(k, traceTextCol, traceTextCol2, traceTextNext, C2_TRACE_TEXT)
        if (ttc != 0) {
            fg = Theme.blend(fg, ttc, passedFade)
            share *= 1f - passedFade
        }
    }
    if (glow > 0f) {
        fg = Theme.blend(fg, gText, glow)
        share *= 1f - glow.coerceIn(0f, 1f)
    }
    if (fillSide >= 0) {
        val q = (frameFillProgress * frameFillAlpha).coerceIn(0f, 1f)
        fg = Theme.blend(fg, gText, q)
        share *= 1f - q
    }
    // Znak uspesneho slova: az kdyz je slovo slozene (animace po tahu), ne pri pruchodu prstem.
    if (succAmt > 0f) {
        val stc = succPick(passedTextCol, passedTextCol2, doneTextNext, glow, cx, C2_DONE_TEXT)
        if (stc != 0) {
            fg = Theme.blend(fg, stc, succAmt)
            share *= 1f - succAmt.coerceIn(0f, 1f)
        }
    }
    if (neonA > 0f) {
        fg = Theme.blend(fg, if (k.neonCol != 0) textOn(k.neonCol) else neonText, neonA)
        share *= 1f - neonA.coerceIn(0f, 1f)
    }
    if (k.flipAt != 0L && now >= k.flipAt) {
        val q = flipStrength(k, now)
        fg = Theme.blend(fg, flipColor(k), q)
        share *= 1f - q
    }
    if (tapF > 0f && tapTextCol != 0) {
        val ttc = if (k.tapTxt != 0) k.tapTxt else tapTextCol
        fg = if (tapF >= 1f) ttc else Theme.blend(fg, ttc, tapF)
        share *= 1f - tapF.coerceIn(0f, 1f)
    }
    if (frameSpotOn && spotMode == SPOT_TEXT && !dimKey) {
        val q = spotAlpha(now)
        fg = Theme.blend(fg, theme.accent, q)
        share *= 1f - q.coerceIn(0f, 1f)
    }
    if (dimKey) {
        fg = Theme.blend(fg, theme.background, 0.7f)
        share *= 0.3f
    }
    // Vybuch: pismeno se zvetsi a zmizi, rozprsknou se jiskry, pak se pismeno znovu narodi (s malym presahem).
    var popTime = -1L
    var popS = 1f
    var popA = 1f
    if (k.popAt != 0L) {
        popTime = (now - k.popAt).slowed()
        if (popTime >= POP_TOTAL_MS) {
            k.popAt = 0L
            popTime = -1L
        } else {
            frameAnimating = true
            if (popTime >= POP_BURST_MS + POP_GAP_MS + POP_BORN_MS) {
                popS = 1f
                popA = 1f
            } else if (popTime < POP_BURST_MS) {
                val q = popTime / POP_BURST_MS.toFloat()
                popS = 1f + 0.45f * q
                popA = 1f - q
            } else if (popTime < POP_BURST_MS + POP_GAP_MS) {
                popS = 0f
                popA = 0f
            } else {
                val q = (popTime - POP_BURST_MS - POP_GAP_MS) / POP_BORN_MS.toFloat()
                val x = q - 1f
                popS = 1f + 2.70158f * x * x * x + 1.70158f * x * x
                popA = min(1f, q * 2f)
            }
        }
    }
    if (cutT >= 0L && cutS < 1f) {
        // Klavesa je rozrezana nebo se jeste rodi: znak se meni spolu s klavesou.
        popTime = 0L
        popS = cutS
        popA = cutS.coerceIn(0f, 1f)
    }
    if (cutT in 0L until CUT_FLY_MS) {
        drawCutHalves(canvas, k, cx, cy, k.vw / 2f - padX, k.h / 2f - padY, radius, cutT / CUT_FLY_MS.toFloat(), keyColor, fg, charOutlineColor(k, now, tapF, charOc), upper)
    }
    // "Kresleni": cara lezi na klavese, znak zustava nad ni. Klavesy uspesneho slova jsou nad carou.
    if (frameDrawnA > 0f) {
        val top = if (k.flipAt != 0L && now >= k.flipAt) max(succAmt, flipStrength(k, now)) else succAmt
        if (top < 1f) drawDrawnInKey(canvas, cx, cy, hw, hh, radius, 1f - top.coerceAtLeast(0f))
    }
    if (frameLateFaces) k.face.keep(hw, hh, dimKey, accentKey, fg, share, tapF, charOc, popTime, popS, popA, keyTraceA, keyDoneA, moving, star)
    else drawKeyFace(canvas, ki, k, now, cx, cy, hw, hh, dimKey, accentKey, fg, share, tapF, charOc, popTime, popS, popA, upper)
    if (k.popAt != 0L && popTime >= 0L) drawPopSparks(canvas, k, cx, cy, hw, hh, radius, nc, popTime)
    frameShape = -1
    if (moving) canvas.restore()
}

/** Prechod druhe barvy pres plochu klavesy (shader je vystredeny na nulu). */
internal fun KeyboardView.keyOverlay(canvas: Canvas, shader: Shader?, a: Float, cx: Float, cy: Float, hw: Float, hh: Float, radius: Float) {
    if (shader == null || a <= 0f) return
    canvas.save()
    canvas.translate(cx, cy)
    rect.set(-hw, -hh, hw, hh)
    fill.shader = shader
    fill.color = (WHITE and 0x00FFFFFF) or ((255f * a).toInt().coerceIn(0, 255) shl 24)
    drawBox(canvas, radius, fill)
    fill.shader = null
    canvas.restore()
}

/** Prechod druhe barvy po obrysu klavesy. */
internal fun KeyboardView.outlineOverlay(canvas: Canvas, shader: Shader?, a: Float, cx: Float, cy: Float, hw: Float, hh: Float, radius: Float) {
    if (shader == null || a <= 0f) return
    val ins = outlineW / 2f
    val r = max(0f, radius - ins)
    canvas.save()
    canvas.translate(cx, cy)
    rect.set(-hw + ins, -hh + ins, hw - ins, hh - ins)
    outlinePaint.strokeWidth = outlineW
    outlinePaint.shader = shader
    outlinePaint.color = (WHITE and 0x00FFFFFF) or ((255f * a).toInt().coerceIn(0, 255) shl 24)
    drawBox(canvas, r, outlinePaint)
    outlinePaint.shader = null
    canvas.restore()
}

/** Obrys klavesy; vraci barvu obrysu znaku. */
internal fun KeyboardView.drawKeyOutline(canvas: Canvas, k: Key, cx: Float, cy: Float, hw: Float, hh: Float, radius: Float, tapF: Float, passedFade: Float, succAmt: Float, glow: Float, cutS: Float, dimKey: Boolean): Int {
    // Barva obrysu znaku (Waiting): stejna jako aktualni obrys klavesy, bez nej barva akcentu.
    var charOc = if (charOutlineCol != 0) charOutlineCol else if (outlineCol != 0) outlineCol else keyAccent
    if (outlineOn) {
        // Obrys: zakladni barva (pripadne prechod), po projeti, po klepnuti, pod prstem (posledni vyhrava).
        val specialKind = k.kind == KIND_SHIFT || k.kind == KIND_MODE || k.kind == KIND_BACKSPACE || k.kind == KIND_EMOJI || k.kind == KIND_MACRO || k.kind == KIND_ENTER
        val special = specialOutline && specialKind
        val noOutline = !specialOutline && specialKind // vypnuty obrys specialnich klaves = zadny obrys (ani obecny)
        val digitOutOwn = k.isDigit && (digitOutlineCol != 0 || digitOutlineCol2 != 0)
        var baseOc = if (k.isDigit && digitOutlineCol != 0) digitOutlineCol else outlineCol
        if (restOutNext && baseOc != 0 && restSecond(k, C2_REST_OUT)) {
            if (k.isDigit && digitOutlineCol2 != 0) baseOc = digitOutlineCol2 else if (outlineCol2 != 0 && !outlineRainbow) baseOc = outlineCol2
        }
        var oc = if (special) keyAccent else baseOc
        // Kolik zakladu pod docasnymi stavy jeste zbyva (1 = zadny stav), pro plynuly navrat prechodu a obrysu znaku.
        var share = 1f
        // Obrys stopy: klavesy oznacene pri pruchodu prstem (po tahu doznivaji).
        val toc = passAlt(k, traceOutCol, traceOutCol2, traceOutNext, C2_TRACE_OUT)
        if (k.passed && toc != 0) {
            oc = toc
            share = 0f
        } else if (passedFade > 0f && toc != 0) {
            oc = mixArgb(oc, toc, passedFade)
            share *= 1f - passedFade
        }
        if (tapF > 0f && outlineTapCol != 0 && tapOutShader == null) {
            oc = mixArgb(oc, if (k.tapOut != 0) k.tapOut else outlineTapCol, tapF)
            share *= 1f - tapF
        }
        // Obrys uspesneho slova: az kdyz je slovo slozene (animace po tahu).
        if (succAmt > 0f) {
            val soc = succPick(outlinePassedCol, outlinePassedCol2, doneOutNext, glow, cx, C2_DONE_OUT)
            if (soc != 0) {
                oc = mixArgb(oc, soc, succAmt)
                share *= 1f - succAmt.coerceIn(0f, 1f)
            }
        }
        // Obrys specialnich klaves je pevne v barve akcentu (zadny efekt ho neprebarvuje).
        if (special) oc = keyAccent
        if (noOutline) oc = 0
        if (oc != 0 && charOutlineCol == 0) {
            // Bez staleho obrysu klavesy se barva stavu jen prolina se zakladni, at po doznivani neblikne.
            charOc = if (baseOc == 0 && !special) Theme.blend(charOc, oc or 0xFF000000.toInt(), 1f - share) else oc
        }
        if (oc != 0 && cutS > 0f) {
            val ins = outlineW / 2f
            val r = max(0f, radius - ins)
            outlinePaint.strokeWidth = outlineW
            val os = if (digitOutOwn) digitOutlineShader else outlineShader
            if (os != null && baseOc != 0 && !special && !dimKey) {
                // Prechod obrysu: shader je vystredeny na nulu, platno se posune na stred klavesy.
                canvas.save()
                canvas.translate(cx, cy)
                rect.set(-hw + ins, -hh + ins, hw - ins, hh - ins)
                outlinePaint.color = WHITE
                outlinePaint.shader = os
                drawBox(canvas, r, outlinePaint)
                outlinePaint.shader = null
                if (share < 1f) {
                    // Barva stavu pres prechod: pri doznivani se prechod vraci plynule, ne skokem.
                    outlinePaint.color = oc
                    outlinePaint.alpha = (Color.alpha(oc) * (1f - share)).toInt().coerceIn(0, 255)
                    drawBox(canvas, r, outlinePaint)
                }
                canvas.restore()
            } else {
                outlinePaint.color = if (dimKey) mixArgb(oc, theme.background, 0.7f) else oc
                rect.set(cx - hw + ins, cy - hh + ins, cx + hw - ins, cy + hh - ins)
                drawBox(canvas, r, outlinePaint)
            }
        }
        if (!special && !noOutline && cutS > 0f) {
            outlineOverlay(canvas, traceOutShader, keyTraceA, cx, cy, hw, hh, radius)
            outlineOverlay(canvas, doneOutShader, succAmt, cx, cy, hw, hh, radius)
        }
    }
    return charOc
}

/** Efekty pres plochu klavesy (obrys po klepnuti, Obvod, Plazma, vlna, mazani). */
internal fun KeyboardView.drawKeyEffects(canvas: Canvas, k: Key, now: Long, cx: Float, cy: Float, hw: Float, hh: Float, radius: Float, tapF: Float, cutS: Float, nc: Int) {
    if (tapF > 0f && tapOutShader != null && cutS > 0f) {
        // Druha barva obrysu po klepnuti: prechod uvnitr jedne klavesy (shora dolu).
        val tIns = outlineW / 2f
        val tr = max(0f, radius - tIns)
        canvas.save()
        canvas.translate(cx, cy)
        rect.set(-hw + tIns, -hh + tIns, hw - tIns, hh - tIns)
        outlinePaint.strokeWidth = outlineW
        outlinePaint.shader = tapOutShader
        outlinePaint.color = (WHITE and 0x00FFFFFF) or ((255f * tapF).toInt().coerceIn(0, 255) shl 24)
        drawBox(canvas, tr, outlinePaint)
        outlinePaint.shader = null
        canvas.restore()
    }

    drawOrbit(canvas, k, now, cx, cy, hw, hh, radius, nc)

    drawPlasma(canvas, k, now, cx, cy, hw, hh, radius, nc)
    if (k.ringAt != 0L) {
        // Vlna pri prejeti klavesy / pulz pri spatnem tahu (shader), orezano na klavesu.
        if (!drawRing(canvas, now - k.ringAt, k.ringBad, k.ringX, k.ringY, cx, cy, hw, hh, radius)) k.ringAt = 0L
    }
    if (k.ringAt2 != 0L && !drawRing(canvas, now - k.ringAt2, k.ringBad2, k.ringX2, k.ringY2, cx, cy, hw, hh, radius)) k.ringAt2 = 0L
    if (badRowAt != 0L && k.isDigit) {
        val bt = now - badRowAt
        if (bt >= BAD_ROW_MS) {
            badRowAt = 0L
        } else {
            frameAnimating = true
            fill.color = BAD_ROW_RGB or ((200f * (1f - bt / BAD_ROW_MS.toFloat())).toInt().coerceIn(0, 255) shl 24)
            canvas.drawRoundRect(cx - hw, cy - hh, cx + hw, cy + hh, radius, radius, fill)
        }
    }
    if (deleteFillStart != 0L && deleteKey === k) {
        val dt = now - deleteFillStart
        if (dt >= 700L) { deleteFillStart = 0L; deleteKey = null } else { frameAnimating = true; val fillQ = (dt / 300f).coerceIn(0f, 1f); val h = hh * 2f; fill.color = (0xFFFF3B30.toInt() and 0x00FFFFFF) or ((255f * 0.85f * ((700L - dt) / 300f).coerceIn(0f, 1f)).toInt() shl 24); canvas.save(); canvas.clipRect(cx - hw, cy + hh - h * fillQ, cx + hw, cy + hh); canvas.drawRoundRect(cx - hw, cy - hh, cx + hw, cy + hh,radius, radius, fill); canvas.restore() }
    }
}

/** Jedna vlna na klavese `t` ms po zacatku; false = uz dobehla. */
private fun KeyboardView.drawRing(
    canvas: Canvas, t: Long, bad: Boolean, x: Float, y: Float, cx: Float, cy: Float, hw: Float, hh: Float, radius: Float,
): Boolean {
    val length = if (bad) RING_BAD_MS else RING_MS
    if (t >= length) return false
    if (t < 0L) return true
    frameAnimating = true
    val color = if (bad) 0xFFFF3B30.toInt() else if (trailCol != 0 && !fireTrail) (trailCol and 0x00FFFFFF) or 0xFF000000.toInt() else theme.accent
    ringFx?.draw(canvas, cx - hw, cy - hh, 2f * hw, 2f * hh, radius, t / length.toFloat(), x * 2f * hw, y * 2f * hh, if (bad) 2f else 1f, color)
    return true
}

/** Prechod druhe barvy pres znak v `charBuf` (pres zakladni vykresleni). */
internal fun KeyboardView.textOverlay(canvas: Canvas, shader: Shader?, a: Float, x: Float, y: Float, rot: Float, n: Int) {
    if (shader == null || a <= 0f) return
    val dy = -(textPaint.ascent() + textPaint.descent()) / 2f
    canvas.save()
    canvas.translate(x, y)
    if (rot != 0f) canvas.rotate(rot, 0f, dy)
    textPaint.shader = shader
    textPaint.color = (WHITE and 0x00FFFFFF) or ((255f * a).toInt().coerceIn(0, 255) shl 24)
    canvas.drawText(charBuf, 0, n, 0f, dy, textPaint)
    textPaint.shader = null
    canvas.restore()
}

/** Barva obrysu znaku klavesy v jejim prave stavu (0 = bez obrysu). */
internal fun KeyboardView.charOutlineColor(k: Key, now: Long, tapF: Float, charOc: Int): Int {
    // Cislice mohou mit vlastni obrys (i bez obrysu pismen) a vlastni barvu.
    val digitOwn = k.isDigit && digitCharOutlineOn
    val base = if (digitOwn && digitCharOutlineCol != 0) digitCharOutlineCol else if (charOutlineOn || digitOwn) charOc else 0
    val doneA = if (k.flipAt != 0L && now >= k.flipAt) max(keyDoneA, flipStrength(k, now)) else keyDoneA
    // Cislice mohou mit v kazdem stavu vlastni barvu obrysu; bez ni plati barva ostatnich znaku.
    val tapC = if (k.isDigit && tapDigitCharOutlineCol != 0) tapDigitCharOutlineCol else tapCharOutlineCol
    return CharOutline.color(base, tapC, tapF, traceCharOutlineCol, keyTraceA, doneCharOutlineCol, doneA)
}

/** Co drawKey spocital o znaku, ktery se nakresli az nad kourem. */
internal class LateFace {
    var hw = 0f
    var hh = 0f
    var dim = false
    var accent = false
    var fg = 0
    var share = 1f
    var tap = 0f
    var outline = 0
    var popTime = -1L
    var popS = 1f
    var popA = 1f
    var trace = 0f
    var done = 0f
    var moving = false
    var star = 0f

    fun keep(hw: Float, hh: Float, dim: Boolean, accent: Boolean, fg: Int, share: Float, tap: Float, outline: Int, popTime: Long, popS: Float, popA: Float, trace: Float, done: Float, moving: Boolean, star: Float) {
        this.hw = hw
        this.hh = hh
        this.dim = dim
        this.accent = accent
        this.fg = fg
        this.share = share
        this.tap = tap
        this.outline = outline
        this.popTime = popTime
        this.popS = popS
        this.popA = popA
        this.trace = trace
        this.done = done
        this.moving = moving
        this.star = star
    }
}

/** Druhy pruchod pri stope Kour: znaky vsech klaves nad kourem, se stejnym posunem jako klavesa. Bez alokace. */
internal fun KeyboardView.drawLateFaces(canvas: Canvas, now: Long, upper: Boolean) {
    for (ki in keys.indices) {
        val k = keys[ki]
        val f = k.face
        val cx = k.vx + k.vw / 2f
        val cy = k.y + k.h / 2f
        applyRainbow(cx)
        keyTraceA = f.trace
        keyDoneA = f.done
        if (f.moving) {
            canvas.save()
            applyMotion(canvas, k)
            if (f.star > 0f) (1f + StarWord.GROW * f.star).let { canvas.scale(it, it, cx, cy) }
        }
        drawKeyFace(canvas, ki, k, now, cx, cy, f.hw, f.hh, f.dim, f.accent, f.fg, f.share, f.tap, f.outline, f.popTime, f.popS, f.popA, upper)
        if (f.moving) canvas.restore()
    }
}

/** Znak nebo ikona na klavese. */
internal fun KeyboardView.drawKeyFace(canvas: Canvas, ki: Int, k: Key, now: Long, cx: Float, cy: Float, hw: Float, hh: Float, dimKey: Boolean, accentKey: Boolean, fg: Int, share: Float, tapF: Float, charOc: Int, popTime: Long, popS: Float, popA: Float, upper: Boolean) {
    val tapGradA = if (tapF > 0f && tapTextShader != null) tapF else 0f
    when (k.kind) {
        KIND_CHAR -> {
            textPaint.color = fg
            textPaint.typeface = if (k.isDigit) digitFace else labelFace
            val wExtra = (if (k.isDigit) digitExtra else labelExtra) * labelSize
            if (wExtra > 0f) {
                textPaint.style = Paint.Style.FILL_AND_STROKE
                textPaint.strokeWidth = wExtra
            }
            val flyA = if (frameFlying) flyLabel(ki, now) else 1f
            if (flyA < 1f) {
                textPaint.color = (fg and 0x00FFFFFF) or ((255f * flyA).toInt().coerceIn(0, 255) shl 24)
            }
            textPaint.textSize = labelSize
            // Prechod barvy znaku zustava pod docasnou barvou efektu a vraci se plynule.
            val dts = k.isDigit && digitTextShader != null
            val gShader: Shader? = if (dts) digitTextShader else textShader
            val grad = gShader != null && !accentKey && (dts || !(k.isDigit && digitTextCol != 0)) &&
                flyA >= 1f
            val n = labelChars(k.label, upper)
            val outlineColor = charOutlineColor(k, now, tapF, charOc)
            val outlined = outlineColor != 0
            // Poloha znaku: 0,5 / 0,5 = uprostred; jinak se stred pohybuje tam, kde se znak jeste vejde do klavesy.
            val atX = if (k.labelLockX.isNaN()) labelX else k.labelLockX
            val atY = if (k.labelLockY.isNaN()) labelY else k.labelLockY
            val offX = if (atX == 0.5f) 0f else (atX - 0.5f) * 2f * max(0f, hw - labelSize * 0.3f - 2f * density)
            val offY = if (atY == 0.5f) 0f else (atY - 0.5f) * 2f * max(0f, hh - labelSize * 0.36f - 2f * density)
            var deleteDx = 0f
            if (deleteFillStart != 0L && deleteKey === k) { val dt = now - deleteFillStart; if (dt > 300L) { val q = ((dt - 300L) / 400f).coerceIn(0f, 1f); val dir = if (cx < width / 2f) 1f else -1f; deleteDx = dir * q * (hw * 2f + 20f * density); textPaint.alpha = ((255f * (1f - q)).toInt()).coerceIn(0, 255) } }
            val passRot = flipRotation(k, now)
            if (k.flipAt != 0L) frameAnimating = true
            val turned = glowTurnStyle && k.flipAt != 0L && now >= k.flipAt
            if (turned) {
                canvas.save()
                applyTurn(canvas, LetterTurn.angle(now - k.flipAt) * (if (k.flipTarget < 0f) -1f else 1f), cx + offX, cy + offY)
            }
            if (popTime >= 0L) {
                canvas.save()
                canvas.scale(popS, popS, cx + offX, cy + offY)
                textPaint.alpha = (textPaint.alpha * popA).toInt().coerceIn(0, 255)
            }
            if (grad) {
                // Shader je vystredeny na nulu: platno se posune na stred znaku.
                canvas.save()
                canvas.translate(cx + offX + deleteDx, cy + offY)
                textPaint.shader = gShader
                if (passRot != 0f) canvas.rotate(passRot, 0f, -(textPaint.ascent() + textPaint.descent()) / 2f)
                if (outlined) drawCharOutline(canvas, 0f, -(textPaint.ascent() + textPaint.descent()) / 2f, n, outlineColor)
                canvas.drawText(charBuf, 0, n, 0f, -(textPaint.ascent() + textPaint.descent()) / 2f, textPaint)
                textPaint.shader = null
                if (share < 1f) {
                    // Barva efektu pres prechod, silou podle toho, jak moc efekt prave plati.
                    val keepAlpha = textPaint.alpha
                    textPaint.alpha = (keepAlpha * (1f - share)).toInt().coerceIn(0, 255)
                    canvas.drawText(charBuf, 0, n, 0f, -(textPaint.ascent() + textPaint.descent()) / 2f, textPaint)
                    textPaint.alpha = keepAlpha
                }
                if (passRot != 0f) canvas.rotate(-passRot, 0f, -(textPaint.ascent() + textPaint.descent()) / 2f)
                canvas.restore()
            } else {
                if (passRot != 0f) canvas.save().also { canvas.rotate(passRot, cx + offX + deleteDx, cy + offY - (textPaint.ascent() + textPaint.descent()) / 2f) }
                if (outlined) drawCharOutline(canvas, cx + offX + deleteDx, cy + offY - (textPaint.ascent() + textPaint.descent()) / 2f, n, outlineColor)
                canvas.drawText(charBuf, 0, n, cx + offX + deleteDx, cy + offY - (textPaint.ascent() + textPaint.descent()) / 2f, textPaint)
                if (passRot != 0f) canvas.restore()
            }
            if (tapGradA > 0f) {
                // Barva znaku po klepnuti s druhou barvou: prechod uvnitr znaku (shora dolu), pres zakladni vykresleni.
                canvas.save()
                canvas.translate(cx + offX + deleteDx, cy + offY)
                if (passRot != 0f) canvas.rotate(passRot, 0f, -(textPaint.ascent() + textPaint.descent()) / 2f)
                textPaint.shader = tapTextShader
                textPaint.color = WHITE
                textPaint.alpha = (255f * tapGradA * popA).toInt().coerceIn(0, 255)
                canvas.drawText(charBuf, 0, n, 0f, -(textPaint.ascent() + textPaint.descent()) / 2f, textPaint)
                textPaint.shader = null
                canvas.restore()
            }
            val ox = cx + offX + deleteDx
            textOverlay(canvas, traceTextShader, keyTraceA * popA, ox, cy + offY, passRot, n)
            textOverlay(canvas, doneTextShader, keyDoneA * popA, ox, cy + offY, passRot, n)
            if (popTime >= 0L) canvas.restore()
            if (turned) canvas.restore()
            textPaint.typeface = baseFace
            textPaint.style = Paint.Style.FILL
        }
        KIND_SPACE -> {
            textPaint.color = theme.textDim
            textPaint.textSize = min(rowH * 0.24f, 13f * fontScale * density)
            if (popTime >= 0L) {
                canvas.save()
                canvas.scale(popS, popS, cx, cy)
                textPaint.alpha = (textPaint.alpha * popA).toInt().coerceIn(0, 255)
            }
            // Behem probihajiciho textu (ulozene slovo) je zakladni popisek mezerniku schovany, potom se kratce objevi.
            val bannerOn = savedBannerStart != 0L || sensitiveStart != 0L || copiedStart != 0L || ghostBannerStart != 0L || infoStart != 0L || fixStart != 0L
            var reveal = 1f
            if (savedBannerEndedAt != 0L) {
                reveal = ((now - savedBannerEndedAt) / 350f).coerceIn(0f, 1f)
                if (reveal >= 1f) savedBannerEndedAt = 0L else frameAnimating = true
            }
            if (!bannerOn) {
                canvas.save()
                canvas.scale(0.8f + 0.2f * reveal, 0.8f + 0.2f * reveal, cx, cy)
                textPaint.alpha = (textPaint.alpha * reveal).toInt().coerceIn(0, 255)
                if (ghostClock.isEmpty()) canvas.drawText(k.label, cx, cy - (textPaint.ascent() + textPaint.descent()) / 2f, textPaint)
                else drawGhostSpace(canvas, k, cy)
                canvas.restore()
            }
            if (popTime >= 0L) canvas.restore()
        }
        KIND_MODE -> {
            textPaint.color = fg
            textPaint.textSize = min(rowH * 0.27f, unitW * 0.36f)
            canvas.drawText(k.label, cx, cy - (textPaint.ascent() + textPaint.descent()) / 2f, textPaint)
            // Miniaturni kolecko nastaveni v rohu: napoveda, ze po podrzeni klavesy se otevre rychla nabidka.
            if (k.code == CODE_SYMBOLS || k.code == CODE_LETTERS) {
                val gh = min(hw, hh) * 0.27f
                drawMenuIcon(canvas, ICON_GEAR, cx + hw - gh - hw * 0.07f, cy - hh + gh + hh * 0.09f, gh / 1.4f, (fg and 0x00FFFFFF) or (0x99 shl 24))
            }
        }
        KIND_MACRO -> if (macroBitmap != null) {
            drawMacroImage(canvas, macroBitmap, cx, cy, hw, hh, dimKey)
        } else {
            drawIcon(canvas, k.kind, cx, cy, min(k.vw, k.h) * 0.2f, fg)
        }
        else -> if (k.kind == KIND_BACKSPACE && drawArrowFace(canvas, cx, cy, min(k.vw, k.h) * 0.2f, fg, now)) {
            // znak kresli sipka Zpet
        } else if (k.kind == KIND_BACKSPACE && deleteFillStart != 0L && deleteKey === k) {
            drawBackspaceBurst(canvas, cx, cy, min(k.vw, k.h) * 0.2f, fg, now - deleteFillStart)
        } else if (k.kind == KIND_ENTER && enterSlideKey === k && enterSlideStart != 0L && now - enterSlideStart < ENTER_SPIN_MS) {
            val sq = (now - enterSlideStart) / ENTER_SPIN_MS.toFloat()
            val ease = sq * sq * (3f - 2f * sq)
            canvas.save()
            canvas.rotate(360f * ease, cx, cy)
            drawIcon(canvas, k.kind, cx, cy, min(k.vw, k.h) * 0.2f, fg)
            canvas.restore()
        } else {
            drawIcon(canvas, k.kind, cx, cy, min(k.vw, k.h) * 0.2f, fg)
        }
    }
}

/**
 * Tenky obrys znaku v `charBuf` (Waiting): barva obrysu, pruhlednost znaku (mizeni pri animacich) se zachova
 * a gradient znaku obrys neprebarvi. Po kresleni se pismo vrati do puvodniho stavu.
 */
internal fun KeyboardView.drawCharOutline(canvas: Canvas, x: Float, y: Float, n: Int, color: Int) {
    val keepAlpha = textPaint.alpha
    val keepColor = textPaint.color
    val keepShader = textPaint.shader
    val keepStyle = textPaint.style
    val keepWidth = textPaint.strokeWidth
    textPaint.shader = null
    textPaint.style = Paint.Style.STROKE
    textPaint.strokeWidth = CharOutline.strokeWidth(if (keepStyle == Paint.Style.FILL_AND_STROKE) keepWidth else 0f, density)
    textPaint.color = color
    textPaint.alpha = (Color.alpha(color) * keepAlpha / 255).coerceIn(0, 255)
    canvas.drawText(charBuf, 0, n, x, y, textPaint)
    textPaint.style = keepStyle
    textPaint.strokeWidth = keepWidth
    textPaint.shader = keepShader
    textPaint.color = keepColor
    textPaint.alpha = keepAlpha
}

/** Naplni charBuf popiskem (pripadne velkymi pismeny) bez alokace; vraci pocet znaku. */
internal fun KeyboardView.labelChars(label: String, upper: Boolean): Int {
    val n = min(label.length, charBuf.size)
    for (i in 0 until n) {
        val c = label[i]
        charBuf[i] = if (upper) Character.toUpperCase(c) else c
    }
    return n
}

/** Obrazek na klavese: stred klavesy, pomer stran bitmapy, ~78 % vnitrni vysky (max `maxWidth` vnitrni sirky). */
internal fun KeyboardView.drawMacroImage(
    canvas: Canvas, bmp: Bitmap, cx: Float, cy: Float, hw: Float, hh: Float, dimmed: Boolean, maxWidth: Float = 0.8f,
) {
    val ratio = bmp.width.toFloat() / bmp.height
    var h = hh * 2f * 0.78f
    var w = h * ratio
    val maxW = hw * 2f * maxWidth
    if (w > maxW) {
        w = maxW
        h = w / ratio
    }
    rect.set(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f)
    bitmapPaint.alpha = if (dimmed) 77 else 255
    canvas.drawBitmap(bmp, null, rect, bitmapPaint)
}
