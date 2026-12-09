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
import android.view.inputmethod.InputConnection
import android.widget.FrameLayout
import android.widget.PopupWindow
import android.widget.TextView

// Uctenky samocinnych oprav: stitek "opravene <- puvodni" vyjede vpravo zpoza horniho okraje klavesnice a drzi
// par vterin. Je videt vzdy jen jeden: kdyz prijde dalsi, ten predchozi odjede doprava pryc a novy vyjede zespodu.
// Klepnuti vrati tu jednu opravu, i kdyz uz je za slovem dalsi text.

/** Samocinna oprava. `lead` je kus textu pred slovem, `start` jeho zacatek v poli (-1 = nezname). */
internal class Receipt(val original: String, val fixed: String, var lead: String, var start: Int)

private const val RECEIPT_MS = 3_000L
/** Kolik z vysky stitku vyjede nad hranu klavesnice. */
private const val RECEIPT_RISE = 0.75f
private const val RECEIPT_GREEN = 0xFF22C55E.toInt()
private const val RECEIPT_RED = 0xFFEF4444.toInt()
private const val RECEIPT_SLIDE_MS = 220L
/** Jak daleko pred kurzorem se opravene slovo jeste hleda. */
private const val RECEIPT_WINDOW = 1000
private const val RECEIPT_LEAD = 24

/** Misto pro stitek vpravo nad klavesnici. Okno je siroke jen jako stitek, aby jinde neblokovalo dotyk. */
internal class ReceiptStrip(private val service: KeyboardService) {
    private class Chip(val receipt: Receipt, val view: TextView, val expire: Runnable)

    private var chip: Chip? = null
    private var popup: PopupWindow? = null
    private var row: FrameLayout? = null
    private var slot = 0
    private var margin = 0
    private var chipHeight = 0
    private var height = 0
    private val settle = Runnable { if (chip == null) close() }

    val shown: List<Receipt> get() = listOfNotNull(chip?.receipt)

    fun add(r: Receipt) {
        if (popup == null && !open()) return
        val box = row ?: return
        // Predchozi stitek odjede doprava za okraj.
        chip?.let { leave(it, toSide = true) }
        service.handler.removeCallbacks(settle)
        val view = chipView(r)
        view.translationY = height.toFloat() // zacina schovany pod hranou klavesnice
        box.addView(view, FrameLayout.LayoutParams(slot, chipHeight))
        val next = Chip(r, view, Runnable { remove(r) })
        chip = next
        service.handler.postDelayed(next.expire, RECEIPT_MS)
        box.post { view.animate().translationY(chipHeight * (1f - RECEIPT_RISE)).setDuration(slideMs).start() }
    }

    /** Stitek odjede doprava (stejne jako kdyz prijde dalsi) a okno se pak zavre. */
    fun remove(r: Receipt) {
        val c = chip?.takeIf { it.receipt === r } ?: return
        chip = null
        leave(c, toSide = true)
        service.handler.removeCallbacks(settle)
        service.handler.postDelayed(settle, slideMs + 40L)
    }

    /** Vsechno hned pryc (jine pole, schovana klavesnice). */
    fun close() {
        chip?.let { service.handler.removeCallbacks(it.expire) }
        chip = null
        service.handler.removeCallbacks(settle)
        try {
            popup?.dismiss()
        } catch (_: Throwable) {
            // okno uz nemusi existovat
        }
        popup = null
        row = null
    }

    private val slideMs: Long get() = if (service.settings.animations) RECEIPT_SLIDE_MS else 0L

    private fun dp(v: Float): Int = (v * service.resources.displayMetrics.density + 0.5f).toInt()

    private fun open(): Boolean {
        val anchor: View = service.bar?.takeIf { it.visibility == View.VISIBLE } ?: service.keyboard ?: return false
        if (!anchor.isAttachedToWindow || anchor.width <= 0) return false
        margin = dp(8f)
        slot = minOf(dp(220f), anchor.width - 2 * margin)
        chipHeight = dp(36f)
        height = chipHeight + dp(4f)
        val box = FrameLayout(service)
        // Okno saha az k pravemu okraji, aby stitek mel kam odjet.
        val pw = PopupWindow(box, slot + margin, height, false)
        pw.animationStyle = 0
        try {
            // Spodni hrana okna lezi na horni hrane klavesnice: co je pod ni, neni videt.
            pw.showAsDropDown(anchor, anchor.width - slot - margin, -(anchor.height + height))
        } catch (_: Throwable) {
            return false // okno nejde zobrazit (napr. klavesnice se zrovna zavira)
        }
        popup = pw
        row = box
        return true
    }

    private fun leave(c: Chip, toSide: Boolean) {
        service.handler.removeCallbacks(c.expire)
        c.view.setOnClickListener(null)
        c.view.isClickable = false
        val box = row ?: return
        val a = c.view.animate().setDuration(slideMs)
        if (toSide) a.translationX((slot + margin).toFloat()) else a.translationY(height.toFloat())
        a.withEndAction { box.removeView(c.view) }.start()
    }

    private fun chipView(r: Receipt): TextView {
        val theme = service.theme
        // Nove slovo zelene, puvodni cervene; pozadi je z poloviny pruhledne, text je vzdy plne videt.
        val label = SpannableString("${r.fixed} ← ${r.original}")
        label.setSpan(ForegroundColorSpan(RECEIPT_GREEN), 0, r.fixed.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        label.setSpan(ForegroundColorSpan(theme.barDim), r.fixed.length, r.fixed.length + 3, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        label.setSpan(ForegroundColorSpan(RECEIPT_RED), r.fixed.length + 3, label.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        val chip = TextView(service)
        chip.text = label
        chip.contentDescription = service.getString(R.string.receipt_undo, r.fixed, r.original)
        chip.setTextColor(theme.barText)
        chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        chip.isSingleLine = true
        chip.ellipsize = TextUtils.TruncateAt.MIDDLE
        chip.gravity = Gravity.CENTER
        chip.setPadding(dp(10f), 0, dp(10f), 0)
        chip.background = GradientDrawable().apply {
            cornerRadius = chipHeight / 2f
            setColor((theme.background and 0x00FFFFFF) or 0x80000000.toInt())
            setStroke(dp(1f), (theme.divider and 0x00FFFFFF) or 0x80000000.toInt())
        }
        chip.setOnClickListener { service.revertReceipt(r) }
        return chip
    }
}

/** Po vlozeni `tail` za slovo: kdyz se slovo `original` samo zmenilo na `fixed`, ukaze uctenku. */
internal fun KeyboardService.offerReceipt(ic: InputConnection, original: String, fixed: String, tail: String) {
    if (!settings.correctionReceipts || original.isEmpty() || original == fixed) return
    val before = ic.textBefore(RECEIPT_WINDOW)
    if (!before.endsWith(fixed + tail)) return
    val r = Receipt(original, fixed, "", -1)
    r.anchor(before, before.length - tail.length - fixed.length)
    receipts.add(r)
}

/** Zapamatuje si okoli slova, ktere v `before` zacina na `at`. */
private fun Receipt.anchor(before: String, at: Int) {
    lead = before.substring(maxOf(0, at - RECEIPT_LEAD), at)
    start = if (before.length < RECEIPT_WINDOW) at else -1
}

internal fun KeyboardService.dropReceipt() = receipts.close()

/** Opravene slovo uz v textu neni (smazano, zprava odeslana, kurzor pred nim): uctenka zajede. */
internal fun KeyboardService.checkReceipt() {
    val shown = receipts.shown
    if (shown.isEmpty()) return
    val ic = currentInputConnection ?: return dropReceipt()
    for (r in shown) if (charsAfter(ic, r) < 0) receipts.remove(r)
}

private fun KeyboardService.charsAfter(ic: InputConnection, r: Receipt): Int {
    val text = ic.textBefore(RECEIPT_WINDOW)
    return RustBridge.locateWord(text, r.lead, r.fixed, if (text.length < RECEIPT_WINDOW) r.start else -1)
}

/** Klepnuti na uctenku: v textu se vrati puvodni slovo, kurzor i rozepsane slovo zustanou, kde byly. */
internal fun KeyboardService.revertReceipt(r: Receipt) {
    receipts.remove(r)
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
    // Opravy za timhle slovem ho maji v okoli: po zmene si ho musi zapamatovat znovu.
    val later = receipts.shown.map { it to charsAfter(ic, it) }.filter { it.second in 0 until after }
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
    val text = ic.textBefore(RECEIPT_WINDOW)
    for ((other, behind) in later) {
        val at = text.length - behind - other.fixed.length
        if (at >= 0) other.anchor(text, at)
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
