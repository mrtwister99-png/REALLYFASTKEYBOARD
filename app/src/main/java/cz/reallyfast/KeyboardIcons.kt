package cz.reallyfast

import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import cz.reallyfast.KeyboardView.Companion.BURST_MS
import cz.reallyfast.KeyboardView.Companion.ENTER_DONE
import cz.reallyfast.KeyboardView.Companion.ENTER_NEXT
import cz.reallyfast.KeyboardView.Companion.ENTER_SEARCH
import cz.reallyfast.KeyboardView.Companion.ENTER_SEND
import cz.reallyfast.KeyboardView.Companion.ICON_BOLT
import cz.reallyfast.KeyboardView.Companion.ICON_CLIPBOARD
import cz.reallyfast.KeyboardView.Companion.ICON_GEAR
import cz.reallyfast.KeyboardView.Companion.ICON_NONE
import cz.reallyfast.KeyboardView.Companion.KIND_BACKSPACE
import cz.reallyfast.KeyboardView.Companion.KIND_EMOJI
import cz.reallyfast.KeyboardView.Companion.KIND_ENTER
import cz.reallyfast.KeyboardView.Companion.KIND_MACRO
import cz.reallyfast.KeyboardView.Companion.KIND_SHIFT
import cz.reallyfast.KeyboardView.Companion.SHIFT_CAPS
import cz.reallyfast.KeyboardView.Companion.SHIFT_OFF
import cz.reallyfast.KeyboardView.Companion.SHIFT_ONCE
import cz.reallyfast.KeyboardView.Key
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

// Ikony na klavesach a v nabidce po podrzeni.

internal fun KeyboardView.drawIcon(canvas: Canvas, kind: Int, cx: Float, cy: Float, s: Float, color: Int) {
    stroke.color = color
    stroke.strokeWidth = 1.7f * density
    stroke.style = Paint.Style.STROKE
    path.reset()
    when (kind) {
        KIND_SHIFT -> {
            @Suppress("NAME_SHADOWING")
            val shiftTarget = if (shiftState != SHIFT_OFF) 1.3f else 0.75f
            shiftScale += (shiftTarget - shiftScale) * 0.25f
            if (abs(shiftTarget - shiftScale) > 0.01f) shiftNeedsFrame = true else shiftScale = shiftTarget
            val arrow = s * shiftScale
            path.moveTo(cx, cy - arrow * 1.1f)
            path.lineTo(cx + arrow * 1.1f, cy)
            path.lineTo(cx + arrow * 0.5f, cy)
            path.lineTo(cx + arrow * 0.5f, cy + arrow * 0.9f)
            path.lineTo(cx - arrow * 0.5f, cy + arrow * 0.9f)
            path.lineTo(cx - arrow * 0.5f, cy)
            path.lineTo(cx - arrow * 1.1f, cy)
            path.close()
            if (shiftState != SHIFT_OFF) {
                stroke.style = Paint.Style.FILL_AND_STROKE
                if (shiftState == SHIFT_ONCE) stroke.color = theme.accent
            }
            canvas.drawPath(path, stroke)
            if (shiftState == SHIFT_CAPS) {
                // Caps Lock: carka pod sipkou.
                stroke.style = Paint.Style.STROKE
                canvas.drawLine(cx - arrow * 0.5f, cy + arrow * 1.35f, cx + arrow * 0.5f, cy + arrow * 1.35f, stroke)
            }
        }
        KIND_BACKSPACE -> drawBackspaceIcon(canvas, cx, cy, s)
        KIND_ENTER -> drawEnterIcon(canvas, cx, cy, s)
        KIND_MACRO -> drawBolt(canvas, cx, cy, s, color)
        KIND_EMOJI -> drawDiamond(canvas, cx, cy, s, theme.accent)
    }
}

/** Znak smazani se rozctvrti a ctvrtiny odletí na 2., 5., 8. a 11. hodinu; potom se znak vrati. */
internal fun KeyboardView.drawBackspaceBurst(canvas: Canvas, cx: Float, cy: Float, s: Float, color: Int, dt: Long) {
    if (dt >= BURST_MS) {
        val a = ((dt - BURST_MS) / 250f).coerceIn(0f, 1f)
        drawIcon(canvas, KIND_BACKSPACE, cx, cy, s, (color and 0x00FFFFFF) or ((255f * a).toInt() shl 24))
        return
    }
    val q = dt / BURST_MS.toFloat()
    val c = (color and 0x00FFFFFF) or ((255f * (1f - q)).toInt().coerceIn(0, 255) shl 24)
    val reach = s * 2.4f * q
    val big = s * 4f
    for (i in 0..3) {
        canvas.save()
        canvas.translate(burstDx[i] * reach, burstDy[i] * reach)
        val right = i == 0 || i == 1
        val top = i == 0 || i == 3
        canvas.clipRect(if (right) cx else cx - big, if (top) cy - big else cy, if (right) cx + big else cx, if (top) cy else cy + big)
        drawIcon(canvas, KIND_BACKSPACE, cx, cy, s, c)
        canvas.restore()
    }
}

/** Ikona smazani (sipka s krizkem); pouziva ji klavesa i tlacitko na obrazovce diktovani. */
internal fun KeyboardView.drawBackspaceIcon(canvas: Canvas, cx: Float, cy: Float, s: Float) {
    path.reset()
    path.moveTo(cx - s * 1.3f, cy)
    path.lineTo(cx - s * 0.5f, cy - s * 0.8f)
    path.lineTo(cx + s * 1.1f, cy - s * 0.8f)
    path.lineTo(cx + s * 1.1f, cy + s * 0.8f)
    path.lineTo(cx - s * 0.5f, cy + s * 0.8f)
    path.close()
    path.moveTo(cx - s * 0.1f, cy - s * 0.35f)
    path.lineTo(cx + s * 0.6f, cy + s * 0.35f)
    path.moveTo(cx + s * 0.6f, cy - s * 0.35f)
    path.lineTo(cx - s * 0.1f, cy + s * 0.35f)
    canvas.drawPath(path, stroke)
}

/** Ikona Enteru podle akce pole: hledat, odeslat, dalsi, hotovo, jinak novy radek. */
internal fun KeyboardView.drawEnterIcon(canvas: Canvas, cx: Float, cy: Float, s: Float) {
    when (enterAction) {
        ENTER_SEARCH -> {
            canvas.drawCircle(cx - s * 0.2f, cy - s * 0.2f, s * 0.7f, stroke)
            canvas.drawLine(cx + s * 0.35f, cy + s * 0.35f, cx + s, cy + s, stroke)
        }
        ENTER_SEND -> {
            path.moveTo(cx - s, cy - s * 0.85f)
            path.lineTo(cx + s * 1.1f, cy)
            path.lineTo(cx - s, cy + s * 0.85f)
            path.lineTo(cx - s * 0.55f, cy)
            path.close()
            path.moveTo(cx - s * 0.55f, cy)
            path.lineTo(cx + s * 0.3f, cy)
            canvas.drawPath(path, stroke)
        }
        ENTER_NEXT -> {
            path.moveTo(cx - s, cy)
            path.lineTo(cx + s, cy)
            path.moveTo(cx + s * 0.35f, cy - s * 0.65f)
            path.lineTo(cx + s, cy)
            path.lineTo(cx + s * 0.35f, cy + s * 0.65f)
            canvas.drawPath(path, stroke)
        }
        ENTER_DONE -> {
            path.moveTo(cx - s * 0.9f, cy + s * 0.05f)
            path.lineTo(cx - s * 0.25f, cy + s * 0.7f)
            path.lineTo(cx + s * 0.95f, cy - s * 0.6f)
            canvas.drawPath(path, stroke)
        }
        else -> {
            path.moveTo(cx + s * 0.9f, cy - s * 0.7f)
            path.lineTo(cx + s * 0.9f, cy + s * 0.25f)
            path.lineTo(cx - s * 0.8f, cy + s * 0.25f)
            path.moveTo(cx - s * 0.3f, cy - s * 0.25f)
            path.lineTo(cx - s * 0.8f, cy + s * 0.25f)
            path.lineTo(cx - s * 0.3f, cy + s * 0.75f)
            canvas.drawPath(path, stroke)
        }
    }
}

internal fun KeyboardView.drawMic(canvas: Canvas, cx: Float, cy: Float, s: Float) {
    rect.set(cx - s * 0.42f, cy - s * 1.15f, cx + s * 0.42f, cy + s * 0.25f)
    stroke.style = Paint.Style.FILL_AND_STROKE
    canvas.drawRoundRect(rect, s * 0.42f, s * 0.42f, stroke)
    stroke.style = Paint.Style.STROKE
    rect.set(cx - s * 0.85f, cy - s * 0.75f, cx + s * 0.85f, cy + s * 0.7f)
    canvas.drawArc(rect, 0f, 180f, false, stroke)
    canvas.drawLine(cx, cy + s * 0.7f, cx, cy + s * 1.15f, stroke)
}

/** Kosoctverec (diamant) - jen obrys v accent barve. Tlacitko emoji. */
internal fun KeyboardView.drawDiamond(canvas: Canvas, cx: Float, cy: Float, s: Float, color: Int) {
    path.reset()
    path.moveTo(cx, cy - s * 1.15f)
    path.lineTo(cx + s * 0.9f, cy)
    path.lineTo(cx, cy + s * 1.15f)
    path.lineTo(cx - s * 0.9f, cy)
    path.close()
    stroke.color = color
    stroke.style = Paint.Style.STROKE
    stroke.strokeWidth = 2f * density
    canvas.drawPath(path, stroke)
}

/** Blesk - tlacitko maker. */
internal fun KeyboardView.drawBolt(canvas: Canvas, cx: Float, cy: Float, s: Float, color: Int) {
    path.reset()
    path.moveTo(cx + s * 0.25f, cy - s * 1.2f)
    path.lineTo(cx - s * 0.7f, cy + s * 0.15f)
    path.lineTo(cx - s * 0.05f, cy + s * 0.15f)
    path.lineTo(cx - s * 0.25f, cy + s * 1.2f)
    path.lineTo(cx + s * 0.7f, cy - s * 0.15f)
    path.lineTo(cx + s * 0.05f, cy - s * 0.15f)
    path.close()
    stroke.color = color
    stroke.style = Paint.Style.STROKE
    stroke.strokeWidth = 1.7f * density
    canvas.drawPath(path, stroke)
}

internal fun KeyboardView.drawMenuIcon(canvas: Canvas, icon: Int, cx: Float, cy: Float, s: Float, color: Int) {
    val mask = if (icon == ICON_CLIPBOARD) clipMask else if (icon == ICON_GEAR) gearMask else null
    if (mask != null) {
        val h = s * 1.4f
        rect.set(cx - h, cy - h, cx + h, cy + h)
        maskPaint.color = color
        canvas.drawBitmap(mask, null, rect, maskPaint)
        return
    }
    stroke.color = color
    stroke.style = Paint.Style.STROKE
    stroke.strokeWidth = 1.7f * density
    when (icon) {
        KeyboardView.ICON_LANGUAGE -> {
            // Zemekoule: kruh, polednik a rovnik.
            canvas.drawCircle(cx, cy, s * 1.05f, stroke)
            rect.set(cx - s * 0.45f, cy - s * 1.05f, cx + s * 0.45f, cy + s * 1.05f)
            canvas.drawOval(rect, stroke)
            canvas.drawLine(cx - s * 1.05f, cy, cx + s * 1.05f, cy, stroke)
        }
        ICON_CLIPBOARD -> {
            rect.set(cx - s * 0.85f, cy - s * 0.9f, cx + s * 0.85f, cy + s * 1.1f)
            canvas.drawRoundRect(rect, s * 0.25f, s * 0.25f, stroke)
            rect.set(cx - s * 0.4f, cy - s * 1.2f, cx + s * 0.4f, cy - s * 0.65f)
            canvas.drawRoundRect(rect, s * 0.15f, s * 0.15f, stroke)
            canvas.drawLine(cx - s * 0.4f, cy + s * 0.05f, cx + s * 0.4f, cy + s * 0.05f, stroke)
            canvas.drawLine(cx - s * 0.4f, cy + s * 0.55f, cx + s * 0.4f, cy + s * 0.55f, stroke)
        }
        ICON_GEAR -> {
            canvas.drawCircle(cx, cy, s * 0.78f, stroke)
            canvas.drawCircle(cx, cy, s * 0.28f, stroke)
            canvas.save()
            repeat(8) {
                canvas.drawLine(cx, cy - s * 0.78f, cx, cy - s * 1.12f, stroke)
                canvas.rotate(45f, cx, cy)
            }
            canvas.restore()
        }
        ICON_BOLT -> drawBolt(canvas, cx, cy, s, color)
    }
}

/** Nabidka nad klavesou: rychla nabidka (drzeni ?123) nebo seznam maker. */
internal fun KeyboardView.drawMenu(canvas: Canvas) {
    if (menuKey == null) return
    val n = menuItems.size
    val radius = keyRadius * 1.3f
    val bottom = menuTop + menuCell * n
    if (drawShadow) {
        fill.color = theme.keyShadow
        rect.set(menuLeft, menuTop + shadowOffset, menuLeft + menuW, bottom + shadowOffset)
        canvas.drawRoundRect(rect, radius, radius, fill)
    }
    fill.color = theme.popup
    rect.set(menuLeft, menuTop, menuLeft + menuW, bottom)
    canvas.drawRoundRect(rect, radius, radius, fill)
    textPaint.textSize = min(menuCell * 0.34f, 15f * density * fontScale)
    textPaint.textAlign = Paint.Align.LEFT
    for (i in 0 until n) {
        val top = menuTop + menuCell * i
        val cy = top + menuCell / 2f
        val selected = i == menuSel
        val fg = if (selected) theme.onAccent else theme.text
        if (selected) {
            fill.color = theme.accent
            rect.set(menuLeft + 3 * density, top + 3 * density, menuLeft + menuW - 3 * density, top + menuCell - 3 * density)
            canvas.drawRoundRect(rect, radius * 0.75f, radius * 0.75f, fill)
        }
        val icon = if (i < menuIcons.size) menuIcons[i] else ICON_NONE
        var textX = menuLeft + 18f * density
        if (icon != ICON_NONE) {
            drawMenuIcon(canvas, icon, menuLeft + 28f * density, cy, min(menuCell, 48f * density) * 0.2f, fg)
            textX = menuLeft + 54f * density
        }
        textPaint.color = fg
        val label = menuItems[i]
        val maxW = menuLeft + menuW - textX - 12f * density
        val count = textPaint.breakText(label, 0, label.length, true, maxW, null)
        canvas.drawText(label, 0, count, textX, cy - (textPaint.ascent() + textPaint.descent()) / 2f, textPaint)
    }
    textPaint.textAlign = Paint.Align.CENTER
}

internal fun KeyboardView.menuAt(x: Float, y: Float): Int {
    val n = menuItems.size
    if (n == 0 || x < menuLeft || x > menuLeft + menuW || y < menuTop || y >= menuTop + menuCell * n) return -1
    return ((y - menuTop) / menuCell).toInt().coerceIn(0, n - 1)
}

/** Polozka, po ktere nabidka nezmizi (prepinani jazyka). */
internal fun KeyboardView.keepsMenuOpen(kind: Int, index: Int): Boolean =
    kind == KeyboardView.MENU_KIND_QUICK && index == KeyboardView.MENU_LANGUAGE

internal fun KeyboardView.closeMenu() {
    if (menuKey != null) {
        menuKey = null
        menuSticky = false
        menuSel = -1
        invalidate()
    }
}

internal fun KeyboardView.openMenu(k: Key, items: List<String>, icons: IntArray, kind: Int, sticky: Boolean) {
    if (items.isEmpty()) return
    // Vyska polozky se prizpusobi mistu nad klavesou (vcetne presahu nad listu navrhu),
    // aby se delsi seznam maker vesel; pod 38 dp uz by se spatne trefovalo.
    val available = k.y + overflowTop - 6f * density
    menuCell = (available / items.size).coerceIn(38f * density, max(rowH * 0.9f, 46f * density))
    val fit = max(1, (available / menuCell).toInt())
    menuItems = if (items.size > fit) items.subList(items.size - fit, items.size) else items
    menuIcons = if (items.size > fit) icons.copyOfRange(minOf(icons.size, items.size - fit), icons.size) else icons
    menuKind = kind
    lastMenuSize = menuItems.size
    menuKey = k
    menuSel = -1
    menuSticky = sticky
    menuOpenedAt = SystemClock.uptimeMillis()
    menuW = min(max(unitW * 3.8f, 184f * density), width - 8f * density)
    menuLeft = (k.vx + k.vw / 2f - menuW / 2f).coerceIn(4f * density, max(4f * density, width - menuW - 4f * density))
    menuTop = max(-overflowTop + 2f * density, k.y - menuItems.size * menuCell - 4f * density)
    invalidate()
}

/** Otevre nabidku nad klavesou (polozka se vybere klepnutim). Pouziva sluzba pro makra. */
fun KeyboardView.showMenu(anchor: Key, items: List<String>, icons: IntArray, kind: Int) {
    openMenu(anchor, items, icons, kind, sticky = true)
}

// ------------------------------------------------------------------ rozsviceni klaves
