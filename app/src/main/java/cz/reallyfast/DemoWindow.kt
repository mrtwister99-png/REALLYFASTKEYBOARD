package cz.reallyfast

import android.app.AlertDialog
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView

private const val TABS_IN_ROW = 5

/**
 * Spolecne okno vsech ukazek ("?"): titulek, prepinac ukazek (kdyz je jich vic), obsah v rolovani a tlacitka
 * Zavrit, Znovu a Pokracovat / Hotovo. Co ktera stranka ukazuje, ridi volajici.
 */
internal class DemoWindow(
    private val screen: BaseScreen,
    title: Int,
    tabNames: List<Int>,
    content: View,
) {
    private val tabs: List<android.widget.TextView>
    private val scroll = ScrollView(screen)
    private val dialog: AlertDialog
    private val blink: TutorialBlink

    /** Klepnuti na prepinac, tlacitko Pokracovat / Hotovo, tlacitko Znovu a zavreni okna. */
    var onTab: (Int) -> Unit = {}
    var onNext: () -> Unit = {}
    var onReplay: () -> Unit = {}
    var onClose: () -> Unit = {}

    init {
        val column = LinearLayout(screen)
        column.orientation = LinearLayout.VERTICAL
        column.setPadding(screen.dp(8f), screen.dp(8f), screen.dp(8f), 0)
        // Na jeden radek nejvys TABS_IN_ROW prepinacu; neuplny radek se doplni mezerami, aby byly vsechny stejne siroke.
        val rows = ArrayList<LinearLayout>()
        tabs = tabNames.mapIndexed { i, res ->
            if (i % TABS_IN_ROW == 0) rows.add(LinearLayout(screen))
            val tab = screen.label(screen.getString(res), 12f)
            tab.gravity = Gravity.CENTER
            tab.setPadding(screen.dp(2f), screen.dp(8f), screen.dp(2f), screen.dp(8f))
            tab.minHeight = screen.dp(48f)
            val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
            if (i % TABS_IN_ROW > 0) lp.leftMargin = screen.dp(6f)
            rows.last().addView(tab, lp)
            tab
        }
        if (rows.size > 1) while (rows.last().childCount < TABS_IN_ROW) {
            // Vyska mezery musi byt MATCH_PARENT: s pevnou nulou by cely radek vysel s vyskou 0.
            rows.last().addView(View(screen), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).also { it.leftMargin = screen.dp(6f) })
        }
        for (row in rows) column.addView(row, screen.rowParams().also { it.bottomMargin = screen.dp(8f) })
        column.addView(content, screen.rowParams())
        scroll.addView(column)
        dialog = AlertDialog.Builder(screen)
            .setTitle(title)
            .setView(scroll)
            .setPositiveButton(R.string.macro_help_next, null)
            .setNeutralButton(R.string.macro_help_replay, null)
            .setNegativeButton(R.string.macro_help_close, null)
            .show()
        // Zluty obrys okna s ukazkami (stejny jako u kulatych otazniku).
        screen.frameDialog(dialog, HELP_YELLOW)
        blink = TutorialBlink(dialog.getButton(AlertDialog.BUTTON_POSITIVE), screen.accent)
        dialog.setOnDismissListener {
            onClose()
            blink.stop()
        }
        // Vlastni posluchace: tlacitka okno samo nezaviraji.
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { onNext() }
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
            blink.stop()
            onReplay()
        }
        for ((i, tab) in tabs.withIndex()) tab.setOnClickListener { onTab(i) }
    }

    /**
     * Nova stranka: titulek, zvyrazneny prepinac `tab`, `finish` = tlacitko dal rika Hotovo, `replay` = je videt Znovu.
     */
    fun show(title: Int, tab: Int, finish: Boolean, replay: Boolean) {
        blink.stop()
        dialog.setTitle(title)
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).visibility = if (replay) View.VISIBLE else View.GONE
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setText(if (finish) R.string.macro_help_finish else R.string.macro_help_next)
        val accent = screen.accent
        val onAccent = if (Theme.luminance(accent) > 0.55f) 0xFF111113.toInt() else 0xFFFFFFFF.toInt()
        for ((i, view) in tabs.withIndex()) {
            val on = i == tab
            view.background = if (on) screen.selectedPill(accent, screen.dp(12f).toFloat()) else screen.rounded(screen.field, screen.dp(12f).toFloat())
            view.setTextColor(if (on) onAccent else screen.text)
            view.isSelected = on
        }
        scroll.scrollTo(0, 0)
    }

    /** Stranka dohrala: tlacitko dal se rozblika. */
    fun finished() = blink.start()

    fun dismiss() = dialog.dismiss()
}
