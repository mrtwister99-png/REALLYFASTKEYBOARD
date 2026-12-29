package cz.reallyfast

import android.annotation.SuppressLint
import android.graphics.Canvas
import android.os.SystemClock
import android.view.View
import android.widget.PopupWindow
import kotlin.math.min

// Slovo stylu Text doleti nad klavesnici: kresli se do pruhledne vrstvy nad ni, ktera na dotyk nereaguje.

/**
 * Stred slova vuci hornimu okraji klaves (zaporne = nad nim). `y01` = 0 je tesne nad listou navrhu, 1 nejvys, tedy
 * v polovine obrazovky; na listu ani pod ni se slovo nedostane. `keyboardTop` je poloha klaves na obrazovce.
 */
internal fun wordLandY(keyboardTop: Int, screenHeight: Int, barPx: Float, textSize: Float, y01: Float): Float {
    val half = textSize * WORD_HALF
    val low = -barPx - half
    val high = min(low, screenHeight * 0.5f - keyboardTop + half)
    return low + (high - low) * y01.coerceIn(0f, 1f)
}

/** Polovina vysky zvetseneho slova v nasobcich velikosti pisma. */
private const val WORD_HALF = 0.8f

/** Vyska listy navrhu v px (0, kdyz je skryta). */
internal fun wordBarPx(density: Float): Float {
    val s = RustBridge.settings
    return if (s.json.optBoolean("show_suggestions", true)) s.barHeightDp * density else 0f
}

@SuppressLint("ViewConstructor")
internal class WordOverlay(private val keyboard: KeyboardView) : View(keyboard.context) {
    private val own = IntArray(2)
    private val under = IntArray(2)

    override fun onDraw(canvas: Canvas) {
        if (!keyboard.flying()) return
        getLocationOnScreen(own)
        keyboard.getLocationOnScreen(under)
        canvas.save()
        canvas.translate((under[0] - own[0]).toFloat(), (under[1] - own[1]).toFloat())
        keyboard.drawFly(canvas, SystemClock.uptimeMillis())
        canvas.restore()
        postInvalidateOnAnimation()
    }
}

/** Ukaze vrstvu od `reach` px nad klavesnici po jeji spodek; false, kdyz okno nejde otevrit. */
internal fun KeyboardView.showWordOverlay(reach: Int): Boolean {
    val open = wordPopup
    if (open != null && open.isShowing && open.width == width && open.height >= height + reach) {
        // Predchozi slovo jeste dobiha: vrstva zustane, jen se prodlouzi.
        removeCallbacks(wordClose)
        postDelayed(wordClose, FLY_MS + (FLY_HOLD_MS + FLY_FADE_MS).stretch(doneTime) + 80L)
        open.contentView?.invalidate()
        return true
    }
    hideWordOverlay()
    if (!isAttachedToWindow || windowToken == null || width <= 0 || height <= 0) return false
    val popup = PopupWindow(WordOverlay(this), width, height + reach, false)
    popup.isTouchable = false
    popup.isClippingEnabled = false
    popup.inputMethodMode = PopupWindow.INPUT_METHOD_NOT_NEEDED
    popup.animationStyle = 0
    return try {
        popup.showAsDropDown(this, 0, -(height + reach))
        wordPopup = popup
        postDelayed(wordClose, FLY_MS + (FLY_HOLD_MS + FLY_FADE_MS).stretch(doneTime) + 80L)
        true
    } catch (_: Throwable) {
        false
    }
}

internal fun KeyboardView.hideWordOverlay() {
    removeCallbacks(wordClose)
    val popup = wordPopup ?: return
    wordPopup = null
    try {
        popup.dismiss()
    } catch (_: Throwable) {
        // okno uz neni
    }
}
