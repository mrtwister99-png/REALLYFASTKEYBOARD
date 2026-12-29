package cz.reallyfast

import android.view.View
import android.view.ViewTreeObserver
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import cz.reallyfast.AppearanceActivity.Companion.CAT_SWIPE
import cz.reallyfast.AppearanceActivity.Companion.CAT_TAP

// Prichod, odchod a prepinani zalozek obrazovky Vzhled a rozlozeni.

/** Prichod: sipka zleva, tlacitka po jednom zprava, profily se rozsviti, zalozky shora a nakonec karty ze stran. */
private const val IN_ARROW_AT = 100L
private const val IN_BUTTON_AT = 320L
private const val IN_BUTTON_STEP = 110L
private const val IN_SLOT_AT = 880L
private const val IN_SLOT_STEP = 70L
private const val IN_TABS_AT = 1240L
private const val IN_CARDS_AT = 1560L
private const val IN_MS = 460L
private const val IN_FADE_MS = 300L

/** Odchod je to same pozpatku a rychleji. */
private const val OUT_TABS_AT = 200L
private const val OUT_SLOT_AT = 340L
private const val OUT_SLOT_STEP = 30L
private const val OUT_BUTTON_AT = 440L
private const val OUT_BUTTON_STEP = 55L
private const val OUT_ARROW_AT = 640L
private const val OUT_MS = 240L

private fun moveIn(v: View, wait: Long) {
    v.animate().translationX(0f).translationY(0f).setStartDelay(wait).setDuration(IN_MS).setInterpolator(DecelerateInterpolator(2f)).start()
}

private fun moveOut(v: View, x: Float, y: Float, wait: Long) {
    v.animate().translationX(x).translationY(y).setStartDelay(wait).setDuration(OUT_MS).setInterpolator(AccelerateInterpolator(1.5f)).start()
}

internal fun AppearanceActivity.arriveLook() {
    if (!canSlide()) return
    rootView.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
        override fun onPreDraw(): Boolean {
            rootView.viewTreeObserver.removeOnPreDrawListener(this)
            val wide = rootView.width.toFloat()
            backBtn.translationX = -wide / 3f
            moveIn(backBtn, IN_ARROW_AT)
            for (i in 0 until headButtons.childCount) {
                val b = headButtons.getChildAt(i)
                b.translationX = wide - headButtons.left
                moveIn(b, IN_BUTTON_AT + i * IN_BUTTON_STEP)
            }
            for ((i, v) in slotViews.withIndex()) {
                v.alpha = 0f
                v.animate().alpha(1f).setStartDelay(IN_SLOT_AT + i * IN_SLOT_STEP).setDuration(IN_FADE_MS).start()
            }
            tabsBox.translationY = -tabsBox.bottom.toFloat()
            moveIn(tabsBox, IN_TABS_AT)
            previewHost.translationY = rootView.height / 2f
            moveIn(previewHost, IN_TABS_AT)
            return true
        }
    })
    tabScroll.isVerticalScrollBarEnabled = false
    tabScroll.postDelayed({ tabScroll.isVerticalScrollBarEnabled = true }, IN_CARDS_AT + IN_MS)
    slideIn(column, IN_CARDS_AT)
}

/** Vrati, za jak dlouho (ms) bude vsechno pryc. */
internal fun AppearanceActivity.departLook(): Long {
    currentBubble?.hide(immediate = true)
    closeIme()
    slideOut(column)
    val wide = rootView.width.toFloat()
    moveOut(previewHost, 0f, rootView.height / 2f, OUT_TABS_AT)
    moveOut(tabsBox, 0f, -tabsBox.bottom.toFloat(), OUT_TABS_AT)
    val slots = slotViews.size - 1
    for ((i, v) in slotViews.withIndex()) {
        v.animate().alpha(0f).setStartDelay(OUT_SLOT_AT + (slots - i) * OUT_SLOT_STEP).setDuration(OUT_MS).start()
    }
    val last = headButtons.childCount - 1
    for (i in 0..last) moveOut(headButtons.getChildAt(i), wide - headButtons.left, 0f, OUT_BUTTON_AT + (last - i) * OUT_BUTTON_STEP)
    moveOut(backBtn, -wide / 3f, 0f, OUT_ARROW_AT)
    return OUT_ARROW_AT + OUT_MS + 20L
}

/** Prepnuti zalozky: karty te stare odjedou do stran a nove pak prijedou. */
internal fun AppearanceActivity.switchCat(cat: Int) {
    if (cat == expandedCat || !canSlide()) {
        expandCat(cat)
        return
    }
    tabLeaving = true
    currentBubble?.hide(immediate = true)
    lightTab(cat)
    val hadParts = fxBar.visibility == View.VISIBLE
    val wide = rootView.width.toFloat()
    if (hadParts && cat != CAT_TAP && cat != CAT_SWIPE) moveOut(fxBar, wide, 0f, 0L)
    val old = cards(column)
    column.postDelayed({
        if (!isFinishing && !isDestroyed) {
            tabLeaving = false
            // Obsah zalozek se nestavi znovu: odjete karty se vrati na misto, nez se schovaji.
            for (v in old) {
                v.animate().cancel()
                v.translationX = 0f
            }
            fxBar.animate().cancel()
            fxBar.translationX = 0f
            expandCat(cat)
            slideIn(column)
            if (!hadParts && fxBar.visibility == View.VISIBLE) {
                fxBar.translationX = wide
                moveIn(fxBar, 0L)
            }
        }
    }, slideOut(column))
}

private const val BOARD_OUT_MS = 260L
private const val BOARD_IN_MS = 460L

/** Vyber profilu: soucasna klavesnice sjede dolu, dole se vymeni vzhled a vyjede nova. */
internal fun AppearanceActivity.swapBoard(i: Int) {
    if (i == chosenSlot || !canSlide() || !previewOpen || imeVisible || adjusting) {
        switchTo(i)
        return
    }
    tabLeaving = true
    currentBubble?.hide(immediate = true)
    for ((j, v) in slotViews.withIndex()) v.chosen = j == i
    val host = previewHost
    host.animate().translationY(host.height.toFloat()).setStartDelay(0L).setDuration(BOARD_OUT_MS).setInterpolator(AccelerateInterpolator(1.5f)).start()
    host.postDelayed({
        if (!isFinishing && !isDestroyed) {
            tabLeaving = false
            switchTo(i)
            host.translationY = rootView.height / 2f
            host.animate().translationY(0f).setStartDelay(40L).setDuration(BOARD_IN_MS).setInterpolator(DecelerateInterpolator(2f)).start()
        }
    }, BOARD_OUT_MS + 20L)
}
