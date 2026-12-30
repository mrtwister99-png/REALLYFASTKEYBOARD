package cz.reallyfast

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView

// Uvitani po prvni aktivaci klavesnice: nekolik stranek textu prijezd hlavni obrazovky a pak ztmaveni, ve kterem sviti jen
// otaznik s novinkami. Kam az uzivatel dosel, se pamatuje jen v telefonu.

internal object Intro {
    const val PAGES = 0
    const val NEWS = 1
    const val DONE = 2

    private const val STORE = "intro"
    private const val KEY = "stage"

    fun stage(c: Context): Int = c.getSharedPreferences(STORE, Context.MODE_PRIVATE).getInt(KEY, PAGES)

    fun reach(c: Context, stage: Int) {
        c.getSharedPreferences(STORE, Context.MODE_PRIVATE).edit().putInt(KEY, stage).apply()
    }
}

private const val INTRO_TEXT = 0xFFF2F2F5.toInt()
private const val INTRO_DIM = 0xFF9A9AA2.toInt()

/** Stranky uvitani; `onDone` po poslednim OK. Zavrit jinak nez tlacitky nejde. */
internal fun BaseScreen.showIntroPages(onDone: () -> Unit): AlertDialog {
    val pages = listOf(R.string.intro_page1, R.string.intro_page2, R.string.intro_page3, R.string.intro_page4)
    var page = 0
    val body = label("", 16f, INTRO_TEXT).apply { setLineSpacing(0f, 1.2f) }
    // Jen na strance s otaznikem: ukazka tlacitka a zbytek vety pod nim.
    val dot = HelpDot(this)
    val after = label(getString(R.string.intro_page3_after), 16f, INTRO_TEXT).apply { setLineSpacing(0f, 1.2f) }
    val number = label("", 12f, INTRO_DIM).apply { gravity = Gravity.CENTER }
    val column = LinearLayout(this)
    column.orientation = LinearLayout.VERTICAL
    column.setPadding(dp(22f), dp(22f), dp(22f), dp(8f))
    column.addView(body)
    column.addView(dot, LinearLayout.LayoutParams(dp(48f), dp(48f)).apply {
        gravity = Gravity.CENTER_HORIZONTAL
        topMargin = dp(12f)
        bottomMargin = dp(12f)
    })
    column.addView(after)
    column.addView(number, rowParams().apply { topMargin = dp(18f) })
    val scroll = ScrollView(this)
    scroll.addView(column)

    val dialog = AlertDialog.Builder(this)
        .setView(scroll)
        .setPositiveButton(R.string.intro_next, null)
        .setNegativeButton(R.string.intro_back, null)
        .setCancelable(false)
        .create()
    dialog.show()
    frameDialog(dialog, HELP_YELLOW)
    dialog.window?.setDimAmount(0.85f)
    val next = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
    val back = dialog.getButton(AlertDialog.BUTTON_NEGATIVE)
    fun show() {
        body.setText(pages[page])
        val withDot = pages[page] == R.string.intro_page3
        dot.visibility = if (withDot) View.VISIBLE else View.GONE
        after.visibility = if (withDot) View.VISIBLE else View.GONE
        number.text = getString(R.string.intro_page_of, page + 1, pages.size)
        back.visibility = if (page == 0) View.INVISIBLE else View.VISIBLE
        next.setText(if (page == pages.lastIndex) R.string.notice_ok else R.string.intro_next)
        scroll.scrollTo(0, 0)
    }
    next.setOnClickListener {
        if (page < pages.lastIndex) {
            page++
            show()
        } else {
            dialog.dismiss()
            onDone()
        }
    }
    back.setOnClickListener {
        if (page > 0) {
            page--
            show()
        }
    }
    show()
    return dialog
}

/** O kolik se nejvic zvetsi pulzujici otaznik. */
internal const val PULSE_SCALE = 1.35f

/** Barva ztmaveni: obsah pod ni je videt stejne slabe jako pri aktivaci. */
private const val COVER = 0xC01F1617.toInt()

/** Ztmavi celou obrazovku, naplno zustane jen kulaty otvor nad `target`; reaguje jen klepnuti do otvoru. */
@SuppressLint("ViewConstructor")
internal class Spotlight(context: Context, private val target: View, private val onTap: () -> Unit) : View(context) {
    private val hole = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
    private val here = IntArray(2)
    private val there = IntArray(2)
    private val slack = resources.displayMetrics.density * 10f
    private var cx = 0f
    private var cy = 0f
    private var radius = 0f

    init {
        setLayerType(LAYER_TYPE_HARDWARE, null)
        contentDescription = target.contentDescription
        isClickable = true
        isFocusable = true
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(COVER)
        getLocationInWindow(here)
        target.getLocationInWindow(there)
        // Cil se muze zvetsovat a zmensovat (scale): vyrez se pocita pro nejvetsi velikost, at ho tma neprekryje.
        cx = there[0] - here[0] + target.width * target.scaleX / 2f
        cy = there[1] - here[1] + target.height * target.scaleY / 2f
        radius = target.width * PULSE_SCALE / 2f
        canvas.drawCircle(cx, cy, radius, hole)
        // Poloha cile se muze jeste pohnout (schovani klavesnice, systemove listy).
        postInvalidateDelayed(50L)
    }

    @SuppressLint("ClickableViewAccessibility") // klepnuti z cteciho programu jde pres performClick
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_UP) {
            val dx = event.x - cx
            val dy = event.y - cy
            val reach = radius + slack
            if (dx * dx + dy * dy <= reach * reach) performClick()
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        onTap()
        return true
    }
}
