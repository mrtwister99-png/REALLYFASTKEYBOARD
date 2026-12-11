package cz.reallyfast

import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import cz.reallyfast.KeyboardView.Companion.KIND_CHAR
import cz.reallyfast.KeyboardView.Companion.MODE_LETTERS
import cz.reallyfast.KeyboardView.Companion.T_FAN
import cz.reallyfast.KeyboardView.Key
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

// Vejir znaku: tah z klavesy na levem (pravem) okraji horni rady po klavesach dovnitr rozvine kolem okraje vejir znaku;
// pusteni nad znakem ho napise. Jen na vychozich pismenech (v symbolech se nerozvinuje). Kresleni nealokuje.

private const val FAN_OPEN_MS = 170f
/** O kolik je vetsi kolecko vybraneho znaku (i se znakem). */
private const val FAN_SELECTED = 1.5f
private const val FAN_A0 = -6f
private const val FAN_A1 = 78f
private const val FAN_DEG = 0.017453292f

/** +1 = klavesa na levem okraji horni rady, -1 = na pravem, 0 = jina. */
internal fun KeyboardView.fanSide(k: Key): Int {
    if (mode != MODE_LETTERS || k.kind != KIND_CHAR) return 0
    var topY = Float.MAX_VALUE
    for (o in keys) if (o.kind == KIND_CHAR && o.y < topY) topY = o.y
    if (abs(k.y - topY) > 1f) return 0
    var minX = Float.MAX_VALUE
    var maxX = -Float.MAX_VALUE
    for (o in keys) if (o.kind == KIND_CHAR && abs(o.y - topY) <= 1f) {
        if (o.x < minX) minX = o.x
        if (o.x > maxX) maxX = o.x
    }
    return if (k.x <= minX + 1f) 1 else if (k.x >= maxX - 1f) -1 else 0
}

private fun KeyboardView.fanCharsFor(left: Boolean): String {
    val s = if (left) RustBridge.settings.fanLeft else RustBridge.settings.fanRight
    return s
}

/** Tah z okraje horni rady dovnitr (skoro vodorovne po rade) otevre vejir; vraci, zda se otevrel. */
internal fun KeyboardView.tryStartFan(k: Key, dx: Float, dy: Float): Boolean {
    val side = fanSide(k)
    if (side == 0) return false
    val chars = fanCharsFor(side > 0)
    if (chars.isEmpty()) return false
    val inward = if (side > 0) dx else -dx
    if (inward < 1.2f * unitW || abs(dy) > 0.6f * rowH) return false
    openFan(k, side > 0, chars)
    return true
}

internal fun KeyboardView.openFan(k: Key, left: Boolean, chars: String) {
    fanKey = k
    fanLeft = left
    fanChars = chars
    fanSel = -1
    fanStart = SystemClock.uptimeMillis()
    invalidate()
}

internal fun KeyboardView.closeFan() {
    if (fanKey != null) {
        fanKey = null
        fanSel = -1
        invalidate()
    }
}

private fun KeyboardView.fanCount(): Int = fanChars.codePointCount(0, fanChars.length)

private fun KeyboardView.fanChar(i: Int): String {
    val from = fanChars.offsetByCodePoints(0, i)
    return fanChars.substring(from, fanChars.offsetByCodePoints(from, 1))
}

private fun KeyboardView.fanRadius() = 2.7f * unitW

/** Vybere znak podle uhlu prstu od stredu okrajove klavesy (blizko stredu = nic). */
internal fun KeyboardView.moveFan(x: Float, y: Float) {
    val k = fanKey ?: return
    val n = fanCount()
    if (n == 0) return
    val px = k.vx + k.vw / 2f
    val py = k.y + k.h / 2f
    val dx = if (fanLeft) x - px else px - x
    val dy = y - py
    var sel = -1
    if (hypot(dx, dy) >= 0.9f * unitW) {
        val a = atan2(dy, dx) / FAN_DEG
        if (a >= FAN_A0 - 25f && a <= FAN_A1 + 25f) {
            sel = if (n == 1) 0 else Math.round((a - FAN_A0) / (FAN_A1 - FAN_A0) * (n - 1)).coerceIn(0, n - 1)
        }
    }
    if (sel != fanSel) {
        fanSel = sel
        invalidate()
    }
}

/** Pusteni prstu: vybrany znak se napise. */
internal fun KeyboardView.finishFan() {
    val sel = fanSel
    val k = fanKey
    if (k != null && sel >= 0 && sel < fanCount()) {
        listener?.onPressFeedback(k)
        listener?.onAltText(fanChar(sel))
    }
    closeFan()
}

internal fun KeyboardView.drawFan(canvas: Canvas) {
    val k = fanKey ?: return
    val n = fanCount()
    if (n == 0) return
    val t = ((SystemClock.uptimeMillis() - fanStart) / FAN_OPEN_MS).coerceIn(0f, 1f)
    val e = t * t * (3f - 2f * t)
    val px = k.vx + k.vw / 2f
    val py = k.y + k.h / 2f
    val r = fanRadius() * e
    val ir = min(0.504f * unitW, 31.2f * density)
    val textSize = min(ir * 1.1f, 26f * density * fontScale)
    stroke.style = Paint.Style.STROKE
    stroke.strokeWidth = 2f * density
    stroke.color = theme.accent
    // Vybrany znak se kresli az nakonec, aby jeho zvetsene kolecko lezelo nad sousedy.
    val sel = if (fanSel in 0 until n) fanSel else -1
    for (j in 0..n) {
        val i = if (j < n) j else sel
        if (i < 0 || (j < n && i == sel)) continue
        val a = (if (n == 1) (FAN_A0 + FAN_A1) / 2f else FAN_A0 + (FAN_A1 - FAN_A0) * i / (n - 1)) * FAN_DEG
        val cx = if (fanLeft) px + r * cos(a) else px - r * cos(a)
        val cy = py + r * sin(a)
        val selected = i == sel
        val grow = if (selected) FAN_SELECTED else 1f
        val rr = ir * grow
        if (drawShadow) {
            fill.color = theme.keyShadow
            canvas.drawCircle(cx, cy + shadowOffset, rr, fill)
        }
        fill.color = if (selected) theme.accent else theme.popup
        canvas.drawCircle(cx, cy, rr, fill)
        if (!selected) canvas.drawCircle(cx, cy, rr, stroke)
        textPaint.textSize = textSize * grow
        textPaint.color = if (selected) theme.onAccent else theme.text
        canvas.drawText(fanChar(i), cx, cy - (textPaint.ascent() + textPaint.descent()) / 2f, textPaint)
    }
    if (t < 1f) postInvalidateOnAnimation()
}

// ------------------------------------------------------------------ ukazky (Swipe -> ?)

/** Ukazka: otevre vejir z okraje horni rady (`left`); znaky jsou z nastaveni, prazdne se nahradi vychozimi. */
fun KeyboardView.demoFanOpen(left: Boolean) {
    val topY = keys.filter { it.kind == KIND_CHAR }.minOfOrNull { it.y } ?: return
    val row = keys.filter { it.kind == KIND_CHAR && abs(it.y - topY) <= 1f }
    val k = (if (left) row.minByOrNull { it.x } else row.maxByOrNull { it.x }) ?: return
    val own = fanCharsFor(left)
    openFan(k, left, if (own.isEmpty()) (if (left) "+×÷=%" else "()[]&") else own)
}

/** Ukazka: zvyrazni znak `i` (prst nad nim); vraci ho, nebo prazdny retezec. */
fun KeyboardView.demoFanSelect(i: Int): String {
    if (fanKey == null || fanCount() == 0) return ""
    fanSel = i.coerceIn(0, fanCount() - 1)
    invalidate()
    return fanChar(fanSel)
}

/** Ukazka: stred znaku `i` ve vejiri v souradnicich klavesnice (kam ma prst ukazky dojet). */
fun KeyboardView.demoFanPos(i: Int): Pair<Float, Float>? {
    val k = fanKey ?: return null
    val n = fanCount()
    if (n == 0) return null
    val a = (if (n == 1) (FAN_A0 + FAN_A1) / 2f else FAN_A0 + (FAN_A1 - FAN_A0) * i.coerceIn(0, n - 1) / (n - 1)) * FAN_DEG
    val px = k.vx + k.vw / 2f
    val py = k.y + k.h / 2f
    val r = fanRadius()
    return (if (fanLeft) px + r * cos(a) else px - r * cos(a)) to (py + r * sin(a))
}

fun KeyboardView.demoFanClose() = closeFan()
