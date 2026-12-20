package cz.reallyfast

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Outline
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout

// Ukazka na jedne rade klaves se slovem TOMOVNICE (pres celou sirku, vysoka jako dve klavesy): bud klepani na prvni
// tri klavesy (efekt po klepnuti), nebo tah pres celou radu, pri kterem je videt jen jedna cast (ocas, stopa,
// nebo uspesne slovo). Kresli ji skutecna klavesnice podle aktualniho nastaveni.

private const val SAMPLE_WORD = "TOMOVNICE"
private const val PECKS = 3
private const val CHECK_MS = 150L

/** Ukazka klepani (jinak ONLY_TAIL, ONLY_TRACE, ONLY_WORD). */
internal const val SAMPLE_TAP = 0

@SuppressLint("ViewConstructor")
internal class RowSampleView(context: Context, part: Int) : FrameLayout(context) {
    private val d = resources.displayMetrics.density
    private val keyboard = KeyboardView(context).apply {
        preview = true
        swipeAllowed = false
        voiceAllowed = false
        sampleRow = SAMPLE_WORD
        sampleOnly = part
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }

    var part: Int
        get() = keyboard.sampleOnly
        set(value) {
            if (value == keyboard.sampleOnly) return
            keyboard.sampleOnly = value
            // Rada se pri zmene casti vzdy postavi znovu (nezustane po predchozi casti ani rozehrana ukazka).
            keyboard.layoutShape = null
            restart()
        }

    private val tick = object : Runnable {
        override fun run() {
            if (isShown && windowVisibility == VISIBLE) {
                if (!keyboard.fingerRunning && keyboard.width > 0) {
                    if (part == SAMPLE_TAP) keyboard.demoFingerPeck(PECKS) {} else keyboard.demoFingerSwipe(SAMPLE_WORD.lowercase()) {}
                }
            } else {
                keyboard.stopFinger()
            }
            postDelayed(this, CHECK_MS)
        }
    }

    init {
        clipToOutline = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, 14f * d)
            }
        }
        addView(keyboard, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        refresh()
    }

    // Ukazka na dotyk nereaguje.
    override fun onInterceptTouchEvent(e: MotionEvent): Boolean = true

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean = true

    /** Znovu nacte nastaveni; prubeh pokracuje. */
    fun refresh() {
        val s = RustBridge.settings
        val theme = Theme.from(s)
        setBackgroundColor(theme.background)
        keyboard.theme = theme
        keyboard.desiredHeight = (2f * s.keyHeightDp * d).toInt()
        // Slovo stylu Text pristane v prouzku nad radou klaves.
        keyboard.flyLandY = keyboard.desiredHeight * 0.14f
        keyboard.reloadLayout()
    }

    /** Zacne ukazku od zacatku (po vyberu jine volby). */
    fun restart() {
        keyboard.stopDemos()
        refresh()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        restart()
        post(tick)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(tick)
        keyboard.stopDemos()
        super.onDetachedFromWindow()
    }
}
