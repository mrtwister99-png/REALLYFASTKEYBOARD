package cz.reallyfast

import cz.reallyfast.KeyboardView.Key

// Efekt po klepnuti "Barvy": klavesa se vybarvi vlnou a po case vybledne.

/** Barva efektu Barvy: u duhy nahodny odstin (`seed` 0..1). */
internal fun KeyboardView.paintColor(i: Int, seed: Float): Int =
    if (rbMask and (RB_PAINT shl i) != 0L) rainbow((seed + i * 0.17f) % 1f) else paintCols[i]

/**
 * Obarveni klavesy dalsi barvou v poradi na nahodnou dobu 3,0-7,5 s (potom vybledne); klavesa se hleda podle `src`,
 * stejna klavesa se prebarvi. Bez alokace: pevna tabulka, pri zaplneni se prepise nejstarsi polozka.
 */
internal fun KeyboardView.paintKey(k: Key, now: Long) {
    var slot = -1
    var free = -1
    var oldest = -1
    for (i in 0 until PAINT_SLOTS) {
        if (paintIdx[i] < 0) {
            if (free < 0) free = i
        } else if (paintSrc[i] == k.paintId) {
            slot = i
            break
        } else if (oldest < 0 || paintAt[i] < paintAt[oldest]) {
            oldest = i
        }
    }
    if (slot < 0) slot = if (free >= 0) free else oldest
    paintUndoSlot = slot
    paintUndoSrc = paintSrc[slot]
    paintUndoIdx = paintIdx[slot]
    paintUndoAt = paintAt[slot]
    paintUndoHold = paintHold[slot]
    paintUndoNext = paintNext
    paintSrc[slot] = k.paintId
    paintIdx[slot] = paintNext
    paintAt[slot] = now
    paintHold[slot] = ((PAINT_MIN_MS + random.nextInt(PAINT_SPAN_MS + 1)) * tapTime).toInt()
    paintNext = (paintNext + 1) % paintCount
}

/** Tah misto klepnuti: vrati posledni obarveni. */
internal fun KeyboardView.undoPaint(k: Key) {
    val slot = paintUndoSlot
    if (slot < 0 || paintSrc[slot] != k.paintId || paintIdx[slot] < 0) return
    paintSrc[slot] = paintUndoSrc
    paintIdx[slot] = paintUndoIdx
    paintAt[slot] = paintUndoAt
    paintHold[slot] = paintUndoHold
    paintNext = paintUndoNext
    paintUndoSlot = -1
}
