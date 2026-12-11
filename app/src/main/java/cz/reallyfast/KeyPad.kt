package cz.reallyfast

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Outline
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import kotlin.math.max
import kotlin.math.min

// Nastavovani polohy znaku nebo napovedy: zvetsena skutecna klavesa (stejny tvar, zaobleni, barvy a pismo jako na
// klavesnici). Znak se posouva tahem po ni, o tolik, o kolik se pohne prst.

@SuppressLint("ViewConstructor")
internal class KeyPad(context: Context, private val onChange: (Float, Float) -> Unit) : FrameLayout(context) {
    private val d = resources.displayMetrics.density
    private val key = KeyboardView(context).apply {
        preview = true
        swipeAllowed = false
        voiceAllowed = false
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }
    private var label = false
    private var x01 = 0.5f
    private var y01 = 0.5f
    private var zoom = 1f
    private var lastX = 0f
    private var lastY = 0f
    private val span = FloatArray(2)
    private val range = FloatArray(4)

    init {
        clipChildren = false
        addView(key, LayoutParams(1, 1, android.view.Gravity.CENTER))
        key.clipToOutline = true
        key.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, 8f * d)
            }
        }
    }

    /** Ukaze klavesu `template` zvetsenou; `forLabel` = posouva se hlavni znak, jinak napoveda. */
    fun show(template: KeyboardView.Key, forLabel: Boolean, theme: Theme) {
        label = forLabel
        // Kolem klavesy zustane kousek pozadi, aby byla videt i napoveda za jejim okrajem.
        val margin = (6f * d).toInt()
        val w = template.w.toInt() + 2 * margin
        val h = template.h.toInt() + 2 * margin
        zoom = min(PAD_DP * d / w, PAD_DP * d / h)
        key.theme = theme
        key.sampleKey = template
        key.sampleMargin = margin
        key.hintFocus = !forLabel
        key.desiredHeight = h
        key.layoutParams = (key.layoutParams as LayoutParams).also {
            it.width = w
            it.height = h
        }
        key.scaleX = zoom
        key.scaleY = zoom
        key.reloadLayout()
    }

    fun setPosition(x: Float, y: Float) {
        x01 = x
        y01 = y
        if (label) key.setLabelOverride(x, y) else key.setHintOverride(x, y)
    }

    /** Konec nastavovani: zrusi docasnou polohu. */
    fun clear() {
        key.clearLabelOverride()
        key.clearHintOverride()
        key.hintFocus = false
    }

    override fun onInterceptTouchEvent(e: MotionEvent): Boolean = true

    @SuppressLint("ClickableViewAccessibility") // ovladani prstem, pro TalkBack je tlacitko Ulozit
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> parent?.requestDisallowInterceptTouchEvent(true)
            MotionEvent.ACTION_MOVE -> if (key.positionSpan(label, span, range)) {
                x01 = (x01 + (e.x - lastX) / max(1f, span[0] * zoom)).coerceIn(range[0], range[1])
                y01 = (y01 + (e.y - lastY) / max(1f, span[1] * zoom)).coerceIn(range[2], range[3])
                setPosition(x01, y01)
                onChange(x01, y01)
            }
            else -> parent?.requestDisallowInterceptTouchEvent(false)
        }
        lastX = e.x
        lastY = e.y
        return true
    }

    private companion object {
        const val PAD_DP = 150f
    }
}
