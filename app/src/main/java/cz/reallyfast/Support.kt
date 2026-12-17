package cz.reallyfast

import android.app.AlertDialog
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

// O aplikaci -> "?": podekovani a dobrovolna podpora. Prispevek zatim jen oznami, ze se stranka s platbou teprve
// pripravuje (aplikace nema pristup k internetu, stranku otevre prohlizec).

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

/** Podpora (tlacitko "?" v O aplikaci s DONATE) je zatim schovana: chybi platebni stranka a pravidla Google Play. */
internal const val SUPPORT_VISIBLE = false

/** Vzkaz za "?": zprava a Pokracovat, po nem prazdne okno jen s tlacitkem Hotovo. */
internal fun AboutActivity.showNote() {
    val dialog = AlertDialog.Builder(this)
        .setView(textColumn(paragraph(R.string.about_note)))
        .setPositiveButton(R.string.backup_continue) { _, _ -> showNoteEnd() }
        .show()
    frameDialog(dialog, HELP_YELLOW)
}

private fun AboutActivity.showNoteEnd() {
    val dialog = AlertDialog.Builder(this)
        .setPositiveButton(R.string.macro_help_finish, null)
        .show()
    frameDialog(dialog, HELP_YELLOW)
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

/** Druhe okno: dobrovolny prispevek. */
private fun AboutActivity.showSupportChoice() {
    val box = LinearLayout(this)
    box.orientation = LinearLayout.VERTICAL
    box.setPadding(dp(20f), dp(8f), dp(20f), dp(8f))
    box.addView(paragraph(R.string.support_donate_info), rowParams())
    buttonRow(box, getString(R.string.support_donate), accent) { showSupportWork() }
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
