package cz.reallyfast

import android.app.AlertDialog
import android.app.Dialog
import android.graphics.Typeface
import android.os.CountDownTimer
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView

// O aplikaci -> "?": podekovani a dobrovolna podpora. Prispevek i reklama jsou zatim jen nanecisto
// (aplikace nema pristup k internetu).

private const val AD_SECONDS = 15

private fun AboutActivity.textColumn(vararg views: View): ScrollView {
    val column = LinearLayout(this)
    column.orientation = LinearLayout.VERTICAL
    column.setPadding(dp(20f), dp(8f), dp(20f), dp(8f))
    for (v in views) column.addView(v, rowParams())
    return ScrollView(this).also { it.addView(column) }
}

private fun AboutActivity.paragraph(text: Int): TextView = label(getString(text), 16f).also {
    it.setLineSpacing(0f, 1.2f)
    it.setPadding(0, dp(10f), 0, dp(4f))
}

/** Prvni okno: zprava a Pokracovat. */
internal fun AboutActivity.showSupport() {
    val dialog = AlertDialog.Builder(this)
        .setView(textColumn(paragraph(R.string.support_hello), paragraph(R.string.support_free), paragraph(R.string.support_thanks)))
        .setPositiveButton(R.string.backup_continue) { _, _ -> showSupportChoice() }
        .setNegativeButton(R.string.macro_help_close, null)
        .show()
    frameDialog(dialog, HELP_YELLOW)
}

/** Druhe okno: prispevek, nebo zhlednuti reklamy. */
private fun AboutActivity.showSupportChoice() {
    val box = LinearLayout(this)
    box.orientation = LinearLayout.VERTICAL
    box.setPadding(dp(20f), dp(8f), dp(20f), dp(8f))
    box.addView(paragraph(R.string.support_donate_info), rowParams())
    buttonRow(box, getString(R.string.support_donate), accent) { showSupportWork() }
    box.addView(paragraph(R.string.support_ad_info), rowParams())
    buttonRow(box, getString(R.string.support_ad), accent) { showTrialAd() }
    val dialog = AlertDialog.Builder(this)
        .setView(box)
        .setNegativeButton(R.string.macro_help_close, null)
        .show()
    frameDialog(dialog, HELP_YELLOW)
}

private fun AboutActivity.showSupportWork() {
    val text = paragraph(R.string.support_work)
    text.gravity = Gravity.CENTER
    text.textSize = 22f
    text.typeface = Typeface.DEFAULT_BOLD
    val dialog = AlertDialog.Builder(this)
        .setView(textColumn(text))
        .setPositiveButton(R.string.notice_ok, null)
        .show()
    frameDialog(dialog, HELP_YELLOW)
}

/** Zkusebni "reklama": pres celou obrazovku odpocita cas a teprve pak jde zavrit. */
private fun AboutActivity.showTrialAd() {
    val dialog = Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
    val column = LinearLayout(this)
    column.orientation = LinearLayout.VERTICAL
    column.gravity = Gravity.CENTER
    column.setBackgroundColor(0xFF000000.toInt())
    column.setPadding(dp(32f), dp(32f), dp(32f), dp(32f))
    fun centered(text: CharSequence, size: Float, color: Int): TextView {
        val v = label(text, size, color)
        v.gravity = Gravity.CENTER
        v.setPadding(0, dp(10f), 0, dp(10f))
        column.addView(v, rowParams())
        return v
    }
    centered(getString(R.string.support_ad_title), 16f, 0xFF9A9AA2.toInt())
    val count = centered(AD_SECONDS.toString(), 72f, 0xFFFFFFFF.toInt())
    count.typeface = Typeface.DEFAULT_BOLD
    val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
    bar.max = AD_SECONDS * 1000
    bar.progressTintList = android.content.res.ColorStateList.valueOf(accent)
    column.addView(bar, rowParams())
    val note = centered(getString(R.string.support_ad_note), 14f, 0xFF9A9AA2.toInt())
    val close = label(getString(R.string.macro_help_close), 16f, 0xFF111113.toInt())
    close.gravity = Gravity.CENTER
    close.setPadding(dp(24f), dp(12f), dp(24f), dp(12f))
    close.background = rounded(0xFFFFFFFF.toInt(), dp(24f).toFloat())
    close.visibility = View.INVISIBLE
    close.setOnClickListener { dialog.dismiss() }
    column.addView(close, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))

    val timer = object : CountDownTimer(AD_SECONDS * 1000L, 100L) {
        override fun onTick(left: Long) {
            count.text = ((left + 999L) / 1000L).toString()
            bar.progress = (AD_SECONDS * 1000L - left).toInt()
        }

        override fun onFinish() {
            count.text = "\u2713"
            bar.progress = bar.max
            note.setText(R.string.support_ad_done)
            close.visibility = View.VISIBLE
            dialog.setCancelable(true)
        }
    }
    dialog.setContentView(column)
    dialog.setCancelable(false)
    dialog.setOnDismissListener {
        timer.cancel()
        trialAd = null
    }
    trialAd = dialog
    dialog.show()
    timer.start()
}
