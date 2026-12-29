package cz.reallyfast

import android.os.SystemClock
import kotlin.math.max
import kotlin.math.min

// Stisk klavesy, bublina nad ni, projeti tahem a natazene mazani.
// Presunuto z KeyboardView.kt, kde zustava stav.

internal fun KeyboardView.pressAmount(k: KeyboardView.Key, now: Long): Float {
    if (!animate) return if (k.pressed) 1f else 0f
    // Stisk je rychly (80 ms), uvolneni doznniva pomaleji a mekceji.
    return if (k.pressed) {
        min(1f, (now - k.changedAt) / PRESS_ANIM_MS)
    } else {
        val t = 1f - min(1f, (now - k.changedAt) / RELEASE_ANIM_MS)
        t * t
    }
}

internal fun KeyboardView.press(k: KeyboardView.Key?, down: Boolean) {
    if (k == null || k.pressed == down) return
    k.pressed = down
    val now = SystemClock.uptimeMillis()
    k.changedAt = now
    if (down) {
        // Neon svici po dobu stisku i bez animaci; doznivani po pusteni jen s animacemi.
        if (k.kind == KIND_BACKSPACE) { deleteFillStart = now; deleteKey = k }
        if (k.kind == KIND_ENTER) { enterSlideStart = now; enterSlideKey = k }
        if (neonEnabled && (k.kind == KIND_CHAR || k.kind == KIND_SPACE)) {
            startTapEffect(k, now)
        } else if (plainTap != 0 && (k.kind == KIND_CHAR || k.kind == KIND_SPACE)) {
            k.neonCol = nextPlain()
            k.neonAt = -1L
        }
        if ((tapTextCol != 0 || outlineTapCol != 0 || tapTextCol2 != 0 || outlineTapCol2 != 0 || tapHintCol != 0 || tapCharOutlineCol != 0) && (k.kind == KIND_CHAR || k.kind == KIND_SPACE)) {
            // Druha barva jako "dalsi klavesa": kazde druhe klepnuti dostane druhou barvu.
            val n = tapCount++
            k.tapTxt = if (tapTextNext && tapTextCol2 != 0 && isSecond(C2_TAP_TEXT, n)) tapTextCol2 else tapTextCol
            k.tapOut = if (tapOutNext && outlineTapCol2 != 0 && isSecond(C2_TAP_OUT, n)) outlineTapCol2 else outlineTapCol
            k.tapAt = now
        }
    } else {
        if (k.neonAt == -1L) k.neonAt = if (animate) now else 0L
        if (k.rubberAt != 0L && k.rubberUp == 0L) k.rubberUp = now
        if (k.shapeAt != 0L && k.shapeUp == 0L) k.shapeUp = now
    }
    invalidate()
}

internal fun KeyboardView.startPreview(k: KeyboardView.Key) {
    if (!showPreview || !popupAllowed || k.kind != KIND_CHAR) return
    previewKey = k
    previewStartedAt = SystemClock.uptimeMillis()
    previewEndedAt = 0L
}

internal fun KeyboardView.endPreview() {
    if (previewKey != null && previewEndedAt == 0L) {
        previewEndedAt = SystemClock.uptimeMillis()
        invalidate()
    }
}

internal fun KeyboardView.markPassed(k: KeyboardView.Key) {
    if (traceLines) lineFx.reach(this, k, SystemClock.uptimeMillis())
    if (!k.passed) {
        k.passSeq = passCounter++
        startSmoke(k)
    }
    k.passed = true
}

/** Ukazka: natahne klavesu `k` (mazani vpravo) az k prstu `x`. */
internal fun KeyboardView.demoStretch(k: KeyboardView.Key, x: Float, look: Int, strength: Float) {
    if (!demoErase) {
        prepareErase()
        demoErase = true
    }
    eraseKey = k
    eraseInwardLeft = k.vx + k.vw / 2f > width / 2f
    eraseX = if (eraseInwardLeft) min(x, k.x) else max(x, k.x + k.w)
    eraseLook = look
    eraseStrength = strength
    invalidate()
}

internal fun KeyboardView.demoStretchEnd() {
    if (!demoErase) return
    demoErase = false
    eraseKey = null
    invalidate()
}

internal fun KeyboardView.showEraseState(look: Int, strength: Float) {
    eraseLook = look
    eraseStrength = strength
    if (touchMode == T_ERASE) invalidate()
}

internal fun KeyboardView.quickLabels(): List<String> = listOf(
    context.getString(R.string.clipboard),
    context.getString(R.string.menu_language, context.getString(when (RustBridge.settings.language) {
        "cs" -> R.string.menu_lang_cs
        "en" -> R.string.menu_lang_en
        else -> R.string.menu_lang_auto
    })),
    context.getString(R.string.menu_settings),
)
