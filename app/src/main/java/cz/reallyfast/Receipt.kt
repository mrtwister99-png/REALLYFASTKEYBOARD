package cz.reallyfast

import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.text.SpannableString
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputConnection
import android.widget.PopupWindow
import android.widget.TextView

// Uctenka samocinne opravy: stitek "opravene <- puvodni" nad klavesnici. Klepnuti vrati jen tuhle opravu,
// i kdyz uz je za slovem dalsi text.

/** Posledni samocinna oprava. `lead` je kus textu pred slovem, `start` jeho zacatek v poli (-1 = nezname). */
internal class Receipt(val original: String, val fixed: String, val lead: String, val start: Int)

private const val RECEIPT_MS = 12_000L
/** Jak daleko pred kurzorem se opravene slovo jeste hleda. */
private const val RECEIPT_WINDOW = 1000
private const val RECEIPT_LEAD = 24

/** Po vlozeni `tail` za slovo: kdyz se slovo `original` samo zmenilo na `fixed`, ukaze uctenku. */
internal fun KeyboardService.offerReceipt(ic: InputConnection, original: String, fixed: String, tail: String) {
    if (original.isEmpty() || original == fixed) return
    val before = ic.textBefore(RECEIPT_WINDOW)
    if (!before.endsWith(fixed + tail)) return
    val start = before.length - tail.length - fixed.length
    val lead = before.substring(maxOf(0, start - RECEIPT_LEAD), start)
    dropReceipt()
    val r = Receipt(original, fixed, lead, if (before.length < RECEIPT_WINDOW) start else -1)
    receipt = r
    showReceipt(r)
}

internal fun KeyboardService.dropReceipt() {
    handler.removeCallbacks(receiptExpire)
    receipt = null
    try {
        receiptPopup?.dismiss()
    } catch (_: Throwable) {
        // okno uz nemusi existovat
    }
    receiptPopup = null
}

/** Opravene slovo uz v textu neni (smazano, zprava odeslana, kurzor pred nim): uctenka zmizi. */
internal fun KeyboardService.checkReceipt() {
    val r = receipt ?: return
    val ic = currentInputConnection ?: return dropReceipt()
    if (charsAfter(ic, r) < 0) dropReceipt()
}

private fun KeyboardService.charsAfter(ic: InputConnection, r: Receipt): Int {
    val text = ic.textBefore(RECEIPT_WINDOW)
    return RustBridge.locateWord(text, r.lead, r.fixed, if (text.length < RECEIPT_WINDOW) r.start else -1)
}

private fun KeyboardService.showReceipt(r: Receipt) {
    val anchor: View = bar?.takeIf { it.visibility == View.VISIBLE } ?: keyboard ?: return
    if (!anchor.isAttachedToWindow) return
    val d = resources.displayMetrics.density
    fun dp(v: Float) = (v * d + 0.5f).toInt()
    val label = SpannableString("${r.fixed}  ←  ${r.original}")
    label.setSpan(ForegroundColorSpan(theme.barDim), r.fixed.length, label.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    val chip = TextView(this)
    chip.text = label
    chip.contentDescription = getString(R.string.receipt_undo, r.fixed, r.original)
    chip.setTextColor(theme.barText)
    chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
    chip.isSingleLine = true
    chip.ellipsize = TextUtils.TruncateAt.MIDDLE
    chip.maxWidth = (anchor.width * 0.8f).toInt()
    chip.gravity = Gravity.CENTER
    chip.setPadding(dp(14f), 0, dp(14f), 0)
    chip.setOnClickListener { revertReceipt() }
    val h = dp(36f)
    val pw = PopupWindow(chip, ViewGroup.LayoutParams.WRAP_CONTENT, h, false)
    pw.elevation = dp(6f).toFloat()
    pw.setBackgroundDrawable(GradientDrawable().apply {
        cornerRadius = h / 2f
        setColor(theme.background)
        setStroke(dp(1f), theme.divider)
    })
    try {
        pw.showAsDropDown(anchor, dp(8f), -(anchor.height + h + dp(4f)))
    } catch (_: Throwable) {
        return // okno nejde zobrazit (napr. klavesnice se zrovna zavira)
    }
    receiptPopup = pw
    handler.postDelayed(receiptExpire, RECEIPT_MS)
}

/** Klepnuti na uctenku: v textu se vrati puvodni slovo, kurzor i rozepsane slovo zustanou, kde byly. */
internal fun KeyboardService.revertReceipt() {
    val r = receipt ?: return
    dropReceipt()
    if (searchMode || dictating) return
    val ic = currentInputConnection ?: return
    flushSwipeLearning()
    val after = charsAfter(ic, r)
    if (after < 0) return
    val et = ic.getExtractedText(reattachRequest, 0) ?: return
    if (et.selectionStart != et.selectionEnd) return // vyber textu
    val cursor = et.startOffset + et.selectionEnd
    val end = cursor - after
    val start = end - r.fixed.length
    if (start < 0) return
    val typing = composing.length
    if (typing > 0 && cursor - typing < end) {
        // Opravene slovo je prave znovu rozepsane (smazalo se zpet az k nemu).
        if (after != 0 || composing.toString() != r.fixed) return
        composing.setLength(0)
        composing.append(r.original)
        reattached = null
        ic.setComposingText(composing, 1)
    } else {
        val moved = cursor + r.original.length - r.fixed.length
        // Opozdena zprava o zmene vyberu nesmi zrusit prave obnovene rozepsane slovo.
        reattachEnd = moved
        reattachAt = SystemClock.uptimeMillis()
        ic.beginBatchEdit()
        if (typing > 0) ic.finishComposingText()
        ic.setSelection(start, end)
        ic.commitText(r.original, 1)
        ic.setSelection(moved, moved)
        if (typing > 0) ic.setComposingRegion(moved - typing, moved)
        ic.endBatchEdit()
    }
    lastFix = null
    rejectedFix = r.original
    if (!noLearning) {
        RustBridge.correction(r.original, "")
        // Puvodni slovo bylo spravne: nauci se, aby se priste neopravovalo.
        learn(r.original, r.lead)
    }
    onPressFeedback(keyboardSpaceKey)
    updateShift()
    scheduleSuggestions()
}
