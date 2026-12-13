package cz.reallyfast

import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import cz.reallyfast.KeyboardView.Companion.KIND_BACKSPACE
import kotlin.math.atan2
import kotlin.math.min

// Sipka Zpet na klavese smazani: pri drzenem Shiftu se znak smazani posklada v sipku; po klepnuti se vyplni
// cervene, obloukem odleti doleva a spadne pod klavesnici. Kresleni nealokuje.

private const val MORPH_MS = 240L
private const val FILL_MS = 150L
private const val ARC_MS = 620L
private const val FLY_MS = FILL_MS + ARC_MS
private const val BORN_MS = 220L
private const val RED = 0xFFFF3B30.toInt()

/** Cary znaku smazani (x1, y1, x2, y2 v nasobcich velikosti ikony): obrys zleva nahoru a dokola, pak krizek. */
private val FROM = floatArrayOf(
    -1.3f, 0f, -0.5f, -0.8f,
    -0.5f, -0.8f, 1.1f, -0.8f,
    1.1f, -0.8f, 1.1f, 0.8f,
    1.1f, 0.8f, -0.5f, 0.8f,
    -0.5f, 0.8f, -1.3f, 0f,
    -0.1f, -0.35f, 0.6f, 0.35f,
    -0.1f, 0.35f, 0.6f, -0.35f,
)

/** Tytez cary po slozeni: kazda cara krizku dokonci jednu stranu hlavy sipky, telo se zuzi a zkrati. */
private val TO = floatArrayOf(
    -1.3f, 0f, -0.25f, -0.95f,
    -0.25f, -0.38f, 1.1f, -0.38f,
    1.1f, -0.38f, 1.1f, 0.38f,
    1.1f, 0.38f, -0.25f, 0.38f,
    -0.25f, 0.95f, -1.3f, 0f,
    -0.25f, -0.95f, -0.25f, -0.38f,
    -0.25f, 0.95f, -0.25f, 0.38f,
)

/** Obrys hotove sipky pro vypln (x, y). */
private val SHAPE = floatArrayOf(
    -1.3f, 0f, -0.25f, -0.95f, -0.25f, -0.38f, 1.1f, -0.38f, 1.1f, 0.38f, -0.25f, 0.38f, -0.25f, 0.95f,
)

/** Znak smazani se zacne skladat v sipku. */
internal fun KeyboardView.showUndoArrow() {
    if (arrowOn && arrowBackAt == 0L) {
        arrowMore = true
        return
    }
    arrowOn = true
    arrowMore = true
    arrowBackAt = 0L
    arrowMorphAt = SystemClock.uptimeMillis()
    invalidate()
}

/** Shift pusten: sipka se slozi zpatky ve znak smazani (odlet uz bezici se dokonci). */
internal fun KeyboardView.hideUndoArrow() {
    if (!arrowOn) return
    arrowMore = false
    if (arrowFlyAt == 0L && arrowBackAt == 0L) arrowBackAt = SystemClock.uptimeMillis()
    invalidate()
}

/** Klepnuti na sipku: odlet; `more` = je jeste co vracet, takze se sipka narodi znovu. */
internal fun KeyboardView.flyUndoArrow(more: Boolean) {
    val k = keys.firstOrNull { it.kind == KIND_BACKSPACE } ?: return
    // Cervenou vypln a rozpad bezneho mazani tu nahrazuje sipka.
    deleteFillStart = 0L
    deleteKey = null
    arrowOn = true
    arrowMore = more
    arrowBackAt = 0L
    arrowMorphAt = 0L
    if (!animate) {
        arrowOn = more
        invalidate()
        return
    }
    arrowX = k.vx + k.vw / 2f
    arrowY = k.y + k.h / 2f
    arrowSize = min(k.vw, k.h) * 0.2f
    arrowFlyAt = SystemClock.uptimeMillis()
    invalidate()
}

/** Cary mezi znakem smazani (m = 0) a sipkou (m = 1) se stredem v pocatku. */
private fun KeyboardView.arrowLines(canvas: Canvas, s: Float, m: Float) {
    var i = 0
    while (i < FROM.size) {
        canvas.drawLine(
            (FROM[i] + (TO[i] - FROM[i]) * m) * s, (FROM[i + 1] + (TO[i + 1] - FROM[i + 1]) * m) * s,
            (FROM[i + 2] + (TO[i + 2] - FROM[i + 2]) * m) * s, (FROM[i + 3] + (TO[i + 3] - FROM[i + 3]) * m) * s, stroke,
        )
        i += 4
    }
}

private fun KeyboardView.arrowStroke(color: Int) {
    stroke.color = color
    stroke.strokeWidth = 1.7f * density
    stroke.style = Paint.Style.STROKE
    stroke.strokeCap = Paint.Cap.ROUND
}

private fun KeyboardView.arrowAt(canvas: Canvas, cx: Float, cy: Float, s: Float, m: Float, color: Int) {
    val cap = stroke.strokeCap
    arrowStroke(color)
    canvas.save()
    canvas.translate(cx, cy)
    arrowLines(canvas, s, m)
    canvas.restore()
    stroke.strokeCap = cap
}

/** Znak na klavese smazani, dokud je ve hre sipka; false = kreslit obycejny znak. */
internal fun KeyboardView.drawArrowFace(canvas: Canvas, cx: Float, cy: Float, s: Float, color: Int, now: Long): Boolean {
    if (!arrowOn) return false
    if (arrowFlyAt != 0L) {
        val born = now - arrowFlyAt - FLY_MS
        frameAnimating = true
        if (born < 0L) return true // sipka je pryc z klavesy, kresli ji odlet
        val q = (born / BORN_MS.toFloat()).coerceIn(0f, 1f)
        arrowAt(canvas, cx, cy, s * q, if (arrowMore) 1f else 0f, color)
        if (q >= 1f) {
            arrowFlyAt = 0L
            if (!arrowMore) arrowOn = false
        }
        return true
    }
    var m = if (!animate) 1f else ((now - arrowMorphAt) / MORPH_MS.toFloat()).coerceIn(0f, 1f)
    if (arrowBackAt != 0L) {
        m = if (!animate) 0f else 1f - ((now - arrowBackAt) / MORPH_MS.toFloat()).coerceIn(0f, 1f)
        if (m <= 0f) {
            arrowOn = false
            arrowBackAt = 0L
            return false
        }
    }
    if (m < 1f || arrowBackAt != 0L) frameAnimating = true
    arrowAt(canvas, cx, cy, s, m * m * (3f - 2f * m), color)
    return true
}

/** Odlet sipky pres klavesy: cervena vypln zdola, oblouk doleva a pad pod klavesnici. */
internal fun KeyboardView.drawArrowFlight(canvas: Canvas, now: Long, color: Int) {
    if (arrowFlyAt == 0L) return
    val t = now - arrowFlyAt
    if (t >= FLY_MS) return
    frameAnimating = true
    val s = arrowSize
    val fillQ = (t / FILL_MS.toFloat()).coerceIn(0f, 1f)
    val q = ((t - FILL_MS) / ARC_MS.toFloat()).coerceIn(0f, 1f)
    val p = 0.55f * q + 0.45f * q * q
    // Klavesa smazani na leve strane (prohozene klavesy): cely let je zrcadlove.
    val mirror = arrowX < width / 2f
    canvas.save()
    if (mirror) canvas.scale(-1f, 1f, arrowX, arrowY)
    val ax = -2.3f * unitW
    val ay = -1.5f * rowH
    val bx = -3.8f * unitW
    val by = height - arrowY + rowH
    val x = 2f * (1f - p) * p * ax + p * p * bx
    val y = 2f * (1f - p) * p * ay + p * p * by
    // Spicka miri po smeru letu; na startu se natoci plynule.
    val dx = 2f * (1f - p) * ax + 2f * p * (bx - ax)
    val dy = 2f * (1f - p) * ay + 2f * p * (by - ay)
    var turn = Math.toDegrees(atan2(dy, dx).toDouble()).toFloat() - 180f
    while (turn < -180f) turn += 360f
    canvas.translate(arrowX + x, arrowY + y)
    canvas.rotate(turn * min(1f, q * 4f))
    val grow = 1f + 0.6f * min(1f, q * 3f)
    canvas.scale(grow, grow)
    path.reset()
    path.moveTo(SHAPE[0] * s, SHAPE[1] * s)
    var i = 2
    while (i < SHAPE.size) {
        path.lineTo(SHAPE[i] * s, SHAPE[i + 1] * s)
        i += 2
    }
    path.close()
    canvas.save()
    canvas.clipRect(-2f * s, 0.95f * s - 1.9f * s * fillQ, 2f * s, 2f * s)
    fill.color = RED
    canvas.drawPath(path, fill)
    canvas.restore()
    val cap = stroke.strokeCap
    arrowStroke(if (fillQ >= 1f) RED else color)
    arrowLines(canvas, s, 1f)
    stroke.strokeCap = cap
    canvas.restore()
}
