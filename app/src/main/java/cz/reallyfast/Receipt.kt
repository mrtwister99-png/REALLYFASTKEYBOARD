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

// Uctenky samocinnych oprav: stitky "opravene <- puvodni" vyjizdeji zpoza horniho okraje klavesnice, nejvyse
// dva vedle sebe (starsi vlevo). Kazdy drzi par vterin; treti vytlaci nejstarsi dolu a druhy se posune na jeho
// misto. Klepnuti vrati jen tu jednu opravu, i kdyz uz je za slovem dalsi text.

/** Samocinna oprava. `lead` je kus textu pred slovem, `start` jeho zacatek v poli (-1 = nezname). */
internal class Receipt(val original: String, val fixed: String, var lead: String, var start: Int)

private const val RECEIPT_MS = 5_000L
private const val RECEIPT_SLIDE_MS = 220L
private const val RECEIPT_MAX = 2
/** Jak daleko pred kurzorem se opravene slovo jeste hleda. */
private const val RECEIPT_WINDOW = 1000
private const val RECEIPT_LEAD = 24

/** Pruh nad klavesnici se stitky. Okno je siroke jen jako obsazena mista, aby jinde neblokovalo dotyk. */
internal class ReceiptStrip(private val service: KeyboardService) {
    private class Chip(val receipt: Receipt, val view: TextView, val expire: Runnable)

    /** Zleva doprava, nejstarsi prvni. */
    private val chips = ArrayList<Chip>(RECEIPT_MAX)
    private var popup: PopupWindow? = null
    private var row: FrameLayout? = null
    private var slot = 0
    private var gap = 0
    private var chipHeight = 0
    private var height = 0
    private val settle = Runnable { settleNow() }

    val shown: List<Receipt> get() = chips.map { it.receipt }

    fun add(r: Receipt) {
        if (popup == null && !open()) return
        val row = row ?: return
        if (chips.size == RECEIPT_MAX) leave(chips.removeAt(0))
        val view = chipView(r)
        view.translationX = (chips.size * (slot + gap)).toFloat()
        view.translationY = height.toFloat() // zacina schovany pod hranou klavesnice
        row.addView(view, FrameLayout.LayoutParams(slot, chipHeight))
        val chip = Chip(r, view, Runnable { remove(r) })
        chips.add(chip)
        service.handler.postDelayed(chip.expire, RECEIPT_MS)
        arrange()
    }

    /** Stitek zajede dolu, zbyvajici se posune doleva. */
    fun remove(r: Receipt) {
        val i = chips.indexOfFirst { it.receipt === r }
        if (i < 0) return
        leave(chips.removeAt(i))
        arrange()
    }

    /** Vsechno hned pryc (jine pole, schovana klavesnice). */
    fun close() {
        for (c in chips) service.handler.removeCallbacks(c.expire)
        chips.clear()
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

    private fun widthFor(count: Int): Int = if (count > 1) count * slot + (count - 1) * gap else slot

    private fun open(): Boolean {
        val anchor: View = service.bar?.takeIf { it.visibility == View.VISIBLE } ?: service.keyboard ?: return false
        if (!anchor.isAttachedToWindow || anchor.width <= 0) return false
        val margin = dp(8f)
        gap = dp(6f)
        slot = minOf(dp(200f), (anchor.width - 2 * margin - gap) / RECEIPT_MAX)
        chipHeight = dp(36f)
        height = chipHeight + dp(4f)
        val box = FrameLayout(service)
        val pw = PopupWindow(box, widthFor(1), height, false)
        pw.animationStyle = 0
        try {
            // Spodni hrana okna lezi na horni hrane klavesnice: co je pod ni, neni videt.
            pw.showAsDropDown(anchor, margin, -(anchor.height + height))
        } catch (_: Throwable) {
            return false // okno nejde zobrazit (napr. klavesnice se zrovna zavira)
        }
        popup = pw
        row = box
        return true
    }

    private fun leave(c: Chip) {
        service.handler.removeCallbacks(c.expire)
        c.view.setOnClickListener(null)
        c.view.isClickable = false
        val box = row ?: return
        c.view.animate().translationY(height.toFloat()).setDuration(slideMs).withEndAction { box.removeView(c.view) }.start()
    }

    private fun arrange() {
        val box = row ?: return
        // Rozsirit hned, zuzit az po dojeti animace.
        val width = widthFor(chips.size)
        popup?.let { if (width > it.width) it.update(width, height) }
        service.handler.removeCallbacks(settle)
        service.handler.postDelayed(settle, slideMs + 40L)
        box.post {
            for ((i, c) in chips.withIndex()) {
                c.view.animate().translationX((i * (slot + gap)).toFloat()).translationY(0f).setDuration(slideMs).start()
            }
        }
    }

    private fun settleNow() {
        if (chips.isEmpty()) return close()
        val width = widthFor(chips.size)
        popup?.let { if (width != it.width) it.update(width, height) }
    }

    private fun chipView(r: Receipt): TextView {
        val theme = service.theme
        val label = SpannableString("${r.fixed} \u2190 ${r.original}")
        label.setSpan(ForegroundColorSpan(theme.barDim), r.fixed.length, label.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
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
            setColor(theme.background)
            setStroke(dp(1f), theme.divider)
        }
        chip.setOnClickListener { service.revertReceipt(r) }
        return chip
    }
}

/** Po vlozeni `tail` za slovo: kdyz se slovo `original` samo zmenilo na `fixed`, ukaze uctenku. */
internal fun KeyboardService.offerReceipt(ic: InputConnection, original: String, fixed: String, tail: String) {
    if (original.isEmpty() || original == fixed) return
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
