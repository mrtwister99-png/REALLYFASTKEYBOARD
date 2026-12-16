package cz.reallyfast

import android.graphics.Canvas
import android.graphics.Paint
import android.view.MotionEvent
import android.os.SystemClock
import cz.reallyfast.KeyboardView.Companion.LOCK_ON
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

// Uprava vysky radku v nastaveni.
// Presunuto z KeyboardView.kt (rozsireni tridy), kresleni nealokuje.

/** Sirka ovladaci zony se sipkami u leveho okraje. */
internal fun KeyboardView.handleZone() = 40f * density

/**
 * Uprava radku: klavesnice se ztmavi, pismena zmizi (zustanou jen siluety klaves) a u leveho okraje kazde rady je
 * plna sipka doprava; tahem za ni jde cela rada nahoru / dolu.
 */
internal fun KeyboardView.drawRowEdit(canvas: Canvas) {
    dimPaint.style = Paint.Style.FILL
    // Volne misto nad prvni radou je ve stejne barve jako pruh lisly navrhu nad nim (lista pak lezi primo nad klavesami).
    val topGap = if (rowCount > 0) max(0f, rowTops[0]) else 0f
    dimPaint.color = 0xFF101012.toInt()
    if (topGap > skipTopPx) canvas.drawRect(0f, skipTopPx.toFloat(), width.toFloat(), topGap, dimPaint)
    dimPaint.color = 0xE6101012.toInt()
    canvas.drawRect(0f, max(topGap, skipTopPx.toFloat()), width.toFloat(), height.toFloat(), dimPaint)
    dimPaint.color = 0xFF3A3A40.toInt()
    for (k in keys) {
        rect.set(k.vx + padX, k.y + padY, k.vx + k.vw - padX, k.y + k.h - padY)
        canvas.drawRoundRect(rect, keyRadius, keyRadius, dimPaint)
    }
    // Zamcene rady: obrys kolem cele rady v barve zamceneho zamku.
    lockPaint.style = Paint.Style.STROKE
    lockPaint.strokeWidth = 2f * density
    lockPaint.color = LOCK_ON
    for (i in 0 until rowCount) {
        if (!rowLocked.getOrElse(rowCount - 1 - i) { false }) continue
        val half = lockPaint.strokeWidth / 2f
        // Pri stlacenych radach obrys konci tam, kde zacina dalsi rada.
        val bottom = if (i + 1 < rowCount) min(rowTops[i] + rowH, rowTops[i + 1]) else rowTops[i] + rowH
        lockRect.set(half, rowTops[i] + half, width - half, bottom - half)
        canvas.drawRoundRect(lockRect, keyRadius, keyRadius, lockPaint)
    }
    handlePaint.style = Paint.Style.FILL
    for (i in 0 until rowCount) {
        val j = rowCount - 1 - i
        val cy = rowTops[i] + rowH / 2f
        val h = min(rowH * 0.62f, 30f * density)
        val w = h * 1.1f
        val x0 = 6f * density
        val y0 = cy - h / 2f
        // Plna sipka doprava: telo (obdelnik) a hlava (trojuhelnik).
        handlePath.reset()
        handlePath.moveTo(x0, y0 + h * 0.30f)
        handlePath.lineTo(x0 + w * 0.60f, y0 + h * 0.30f)
        handlePath.lineTo(x0 + w * 0.60f, y0)
        handlePath.lineTo(x0 + w, y0 + h * 0.50f)
        handlePath.lineTo(x0 + w * 0.60f, y0 + h)
        handlePath.lineTo(x0 + w * 0.60f, y0 + h * 0.70f)
        handlePath.lineTo(x0, y0 + h * 0.70f)
        handlePath.close()
        handlePaint.color = if (dragRow == j || selectedRow == j) theme.accent or 0xFF000000.toInt() else if (rowLocked.getOrElse(j) { false }) 0xFF77777E.toInt() else 0xFFF4F4F5.toInt()
        canvas.drawPath(handlePath, handlePaint)
        drawRowLock(canvas, width - lockZone() / 2f, cy, h * 0.62f, rowLocked.getOrElse(j) { false })
        if (selectedRow == j) {
            // Vybrana rada: obrys v barve akcentu (posouva se sipkami nad klavesnici).
            lockPaint.style = Paint.Style.STROKE
            lockPaint.strokeWidth = 2.5f * density
            lockPaint.color = theme.accent or 0xFF000000.toInt()
            lockRect.set(2f * density, rowTops[i] + 2f * density, width - 2f * density, rowTops[i] + rowH - 2f * density)
            canvas.drawRoundRect(lockRect, keyRadius, keyRadius, lockPaint)
            lockPaint.style = Paint.Style.FILL
        }
    }
    drawRowTip(canvas)
}

/** Tip bezici mezernikem zprava doleva, porad dokola. Bez alokace. */
private fun KeyboardView.drawRowTip(canvas: Canvas) {
    if (rowTip.isEmpty()) return
    var space: KeyboardView.Key? = null
    for (i in keys.indices) if (keys[i].kind == KeyboardView.KIND_SPACE) { space = keys[i]; break }
    val k = space ?: return
    val left = k.vx + padX
    val right = k.vx + k.vw - padX
    textPaint.color = 0xFFF4F4F5.toInt()
    textPaint.textSize = min(rowH * 0.32f, 15f * density * fontScale)
    val total = (right - left) + textPaint.measureText(rowTip)
    val period = (total / (55f * density) * 1000f).toLong().coerceAtLeast(1L)
    val x = right - total * ((SystemClock.uptimeMillis() % period) / period.toFloat())
    val keepAlign = textPaint.textAlign
    textPaint.textAlign = Paint.Align.LEFT
    canvas.save()
    canvas.clipRect(left, k.y + padY, right, k.y + k.h - padY)
    canvas.drawText(rowTip, x, k.y + k.h / 2f - (textPaint.ascent() + textPaint.descent()) / 2f, textPaint)
    canvas.restore()
    textPaint.textAlign = keepAlign
    postInvalidateOnAnimation()
}

/** Posune vybranou radu o 1 dp (`dir` -1 = nahoru, 1 = dolu); false = neni vybrana zadna volna rada. */
internal fun KeyboardView.nudgeRow(dir: Int): Boolean {
    val j = selectedRow
    if (j !in 0 until rowCount || rowH <= 0f || rowLocked.getOrElse(j) { false }) return false
    val o = effOffsets.copyOf()
    o[j] += dir * density / rowH
    editOffsets = o
    reloadLayout()
    onRowEdited?.invoke(effOffsets.copyOf())
    return true
}

/** Sirka zony se zamky u praveho okraje. */
internal fun KeyboardView.lockZone() = 52f * density

/** Zamek: seda = rada se da posouvat, oranzova = zamcena (zavrena petlice). Bez alokace. */
internal fun KeyboardView.drawRowLock(canvas: Canvas, cx: Float, cy: Float, size: Float, locked: Boolean) {
    val color = if (locked) LOCK_ON else 0xFF8A8A92.toInt()
    val bw = size * 0.78f
    val bh = size * 0.56f
    val top = cy - size * 0.02f
    lockPaint.style = Paint.Style.FILL
    lockPaint.color = color
    lockRect.set(cx - bw / 2f, top, cx + bw / 2f, top + bh)
    canvas.drawRoundRect(lockRect, 3f * density, 3f * density, lockPaint)
    lockPaint.style = Paint.Style.STROKE
    lockPaint.strokeWidth = 2f * density
    lockPaint.strokeCap = Paint.Cap.ROUND
    val sw = bw * 0.62f
    // Petlice: zavrena (zamceno) nebo pootevrena na jedne strane (odemceno).
    lockRect.set(cx - sw / 2f, top - size * 0.42f, cx + sw / 2f, top + size * 0.30f)
    if (locked) canvas.drawArc(lockRect, 180f, 180f, false, lockPaint)
    else canvas.drawArc(lockRect, 180f, 150f, false, lockPaint)
    if (locked) {
        canvas.drawLine(cx - sw / 2f, top - size * 0.06f, cx - sw / 2f, top, lockPaint)
        canvas.drawLine(cx + sw / 2f, top - size * 0.06f, cx + sw / 2f, top, lockPaint)
    } else {
        canvas.drawLine(cx - sw / 2f, top - size * 0.06f, cx - sw / 2f, top, lockPaint)
    }
    lockPaint.style = Paint.Style.FILL
}

/** Dotyk v rezimu upravy radku: tah za sipku posouva celou radu; posun omezuje Rust (kazda rada ma sve meze). */
internal fun KeyboardView.rowEditTouch(e: MotionEvent): Boolean {
    when (e.actionMasked) {
        MotionEvent.ACTION_DOWN -> {
            // Prekryvajici se cast nahore patri liste (pruhu nad klavesami), dotyk se ji preda.
            if (e.y < skipTopPx) return false
            var best = -1
            // Klepnuti na zamek u praveho okraje: zamkne / odemkne radu.
            val onLock = e.x > width - lockZone()
            var bestD = Float.MAX_VALUE
            for (i in 0 until rowCount) {
                val d = abs(e.y - (rowTops[i] + rowH / 2f))
                if (d < bestD && d <= rowH * 0.6f) {
                    bestD = d
                    best = rowCount - 1 - i
                }
            }
            if (best < 0) return true
            // Klepnuti kamkoli do rady ji vybere; tahnout se da jen za sipku.
            selectedRow = best
            if (!onLock && e.x > handleZone() + 20f * density) {
                invalidate()
                return true
            }
            if (onLock) {
                // Zamyka se poloha, ktera je videt (ne ta, o kterou se predtim tahlo).
                editOffsets = effOffsets.copyOf()
                onRowEdited?.invoke(effOffsets.copyOf())
                val on = !rowLocked[best]
                rowLocked[best] = on
                onRowLock?.invoke(best, on)
                invalidate()
            } else if (rowLocked[best]) {
                // Zamcena rada se tahem nehybe.
                invalidate()
            } else {
                // Kazdy tah zacina od poloh, ktere jsou videt.
                editOffsets = effOffsets.copyOf()
                dragRow = best
                dragStartY = e.y
                dragStartOffset = effOffsets[best]
                parent?.requestDisallowInterceptTouchEvent(true)
                invalidate()
            }
        }
        MotionEvent.ACTION_MOVE -> if (dragRow >= 0 && rowH > 0f) {
            val o = editOffsets ?: effOffsets.copyOf()
            val want = dragStartOffset + (e.y - dragStartY) / rowH
           if (abs(want - o[dragRow]) > 0.002f) {
                o[dragRow] = want
                editOffsets = o
                reloadLayout()
                onRowEdited?.invoke(effOffsets.copyOf())
            }
        }
        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
            dragRow = -1
            invalidate()
        }
    }
    return true
}
