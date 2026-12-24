package cz.reallyfast

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Outline
import android.graphics.Rect
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import org.json.JSONObject

// Mala ukazka jednoho efektu na rade klaves (vysoka jako dve klavesy): bud klepani na vsechny klavesy (efekt po
// klepnuti), nebo tah pres celou radu, pri kterem je videt jen jedna cast (ocas, stopa, nebo uspesne slovo).
// Kresli ji skutecna klavesnice s aktualnim vzhledem, jen s efektem prave teto dlazdice.

private const val CHECK_MS = 150L

/** Ukazka klepani (jinak ONLY_TAIL, ONLY_TRACE, ONLY_WORD). */
internal const val SAMPLE_TAP = 0

@SuppressLint("ViewConstructor")
internal class RowSampleView(
    context: Context,
    private val part: Int,
    private val word: String,
    private val heightDp: Int,
    private val override: (JSONObject) -> Unit,
) : FrameLayout(context) {
    private val d = resources.displayMetrics.density
    private val keyboard = KeyboardView(context).apply {
        preview = true
        swipeAllowed = false
        voiceAllowed = false
        sampleRow = word
        sampleOnly = part
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }

    private val visibleArea = Rect()

    private val tick = object : Runnable {
        override fun run() {
            // Ukazky mimo obrazovku nebezi, at se zbytecne nekresli.
            if (isShown && windowVisibility == VISIBLE && getGlobalVisibleRect(visibleArea)) {
                if (!keyboard.fingerRunning && keyboard.width > 0) {
                    if (part == SAMPLE_TAP) keyboard.demoFingerPeck(word.length) {} else keyboard.demoFingerSwipe(word.lowercase()) {}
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

    // Ukazka na dotyk nereaguje: klepnuti propadne na dlazdici pod ni.
    override fun onInterceptTouchEvent(e: MotionEvent): Boolean = true

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean = false

    /** Znovu nacte nastaveni; prubeh pokracuje. */
    fun refresh() {
        val json = JSONObject(RustBridge.settings.json.toString())
        // Mala klavesnice: vlastni vyska, automaticka sirka a zakladni velikost znaku.
        json.put("key_height_dp", heightDp / 2)
        json.put("key_width_dp", 0)
        json.put("key_text_percent", 100)
        override(json)
        val s = Settings(json)
        val theme = Theme.from(s)
        setBackgroundColor(theme.background)
        keyboard.look = s
        keyboard.theme = theme
        keyboard.desiredHeight = (heightDp * d).toInt()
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
