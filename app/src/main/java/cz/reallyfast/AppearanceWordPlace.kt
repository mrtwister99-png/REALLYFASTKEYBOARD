package cz.reallyfast

import android.annotation.SuppressLint
import android.app.Dialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import kotlin.math.roundToInt

// Pozice textu po uspesnem slove: ramecek siroky jako ukazkove slovo, ktery se pretahne nad nahledem.

/**
 * Plocha s rameckem. Stejny vypocet polohy jako pri letu slova (`wordLandY`), takze slovo doleti presne tam,
 * kde ramecek stoji. `x01` a `y01` jsou hodnoty nastaveni word_x a word_y.
 */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
private class WordPlaceView(
    context: Context,
    private val keyboard: KeyboardView,
    private val word: String,
    private val accent: Int,
) : View(context) {
    private val d = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dash = DashPathEffect(floatArrayOf(8f * d, 6f * d), 0f)
    private val rect = RectF()
    private val own = IntArray(2)
    private val under = IntArray(2)
    private val textSize = keyboard.labelSize * 1.6f
    private val textColor = RustBridge.settings.let { Theme.parse(it.glowColor, keyboard.theme.accent) }
    private val boxWidth: Float
    private val screenHeight = resources.displayMetrics.heightPixels
    private val barPx = wordBarPx(d)

    var x01 = RustBridge.settings.wordX
        private set
    var y01 = RustBridge.settings.wordY
        private set
    private var grabX = 0f
    private var grabY = 0f

    init {
        paint.typeface = keyboard.flyFill.typeface
        paint.textSize = textSize
        boxWidth = paint.measureText(word) + 16f * d
    }

    /** Horni okraj klaves na obrazovce (nahled se s listou muze prekryvat). */
    private fun keyboardTop(): Int {
        keyboard.getLocationOnScreen(under)
        return under[1] + keyboard.skipTopPx
    }

    private fun landY(top: Int, y: Float): Float = top + wordLandY(top, screenHeight, barPx, textSize, y)

    /** Stred ramecku vodorovne v souradnicich teto plochy. */
    private fun centerX(): Float {
        val w = keyboard.width.toFloat()
        val half = boxWidth / 2f
        return under[0] - own[0] + if (boxWidth >= w) w / 2f else (w * x01).coerceIn(half, w - half)
    }

    override fun onDraw(canvas: Canvas) {
        getLocationOnScreen(own)
        val top = keyboardTop()
        val barTop = top - barPx - own[1]
        val low = landY(top, 0f) - own[1]
        val high = landY(top, 1f) - own[1]
        val halfH = textSize * 0.6f
        paint.pathEffect = null
        paint.style = Paint.Style.FILL
        paint.color = 0x99000000.toInt()
        canvas.drawRect(0f, 0f, width.toFloat(), barTop, paint)
        // Hranice, kam az ramecek smi: polovina obrazovky a lista navrhu.
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f * d
        paint.pathEffect = dash
        paint.color = 0x88FFFFFF.toInt()
        canvas.drawLine(0f, high - halfH, width.toFloat(), high - halfH, paint)
        canvas.drawLine(0f, barTop, width.toFloat(), barTop, paint)
        paint.pathEffect = null

        val cx = centerX()
        val cy = low + (high - low) * y01
        rect.set(cx - boxWidth / 2f, cy - halfH, cx + boxWidth / 2f, cy + halfH)
        paint.style = Paint.Style.FILL
        paint.color = (accent and 0x00FFFFFF) or 0x33000000
        canvas.drawRoundRect(rect, 10f * d, 10f * d, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f * d
        paint.color = accent
        canvas.drawRoundRect(rect, 10f * d, 10f * d, paint)
        paint.style = Paint.Style.FILL
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = textSize
        paint.color = textColor
        canvas.drawText(word, cx, cy - (paint.ascent() + paint.descent()) / 2f, paint)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        getLocationOnScreen(own)
        val top = keyboardTop()
        val low = landY(top, 0f) - own[1]
        val high = landY(top, 1f) - own[1]
        val cx = centerX()
        val cy = low + (high - low) * y01
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                // Chyceny ramecek se nehne pod prstem; klepnuti jinam ho tam prenese.
                val on = kotlin.math.abs(e.x - cx) <= boxWidth / 2f && kotlin.math.abs(e.y - cy) <= textSize
                grabX = if (on) e.x - cx else 0f
                grabY = if (on) e.y - cy else 0f
                if (!on) move(e.x, e.y, low, high)
            }
            MotionEvent.ACTION_MOVE -> move(e.x - grabX, e.y - grabY, low, high)
        }
        return true
    }

    private fun move(x: Float, y: Float, low: Float, high: Float) {
        val w = keyboard.width.toFloat()
        if (w > 0f) {
            val half = minOf(boxWidth / 2f, w / 2f)
            x01 = ((x - (under[0] - own[0])).coerceIn(half, w - half) / w).coerceIn(0f, 1f)
        }
        y01 = if (low - high > 1f) ((low - y) / (low - high)).coerceIn(0f, 1f) else 0f
        invalidate()
    }
}

/** Otevre nastaveni pozice pres celou obrazovku; Zpet nebo Zrusit nic nezmeni. */
internal fun AppearanceActivity.adjustWordPlace() {
    if (adjusting) finishAdjust()
    if (testMode) stopTest()
    currentBubble?.hide(immediate = true)
    val word = getString(R.string.preview_word)
    val dialog = Dialog(this, android.R.style.Theme_Translucent_NoTitleBar)
    val root = FrameLayout(this)
    val place = WordPlaceView(this, preview, word, accent)
    root.addView(place, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

    // Napoveda a tlacitka nahore: tam ramecek nesmi, takze mu neprekazeji.
    val head = LinearLayout(this)
    head.orientation = LinearLayout.VERTICAL
    head.setPadding(dp(16f), dp(40f), dp(16f), 0)
    val hint = label(getString(R.string.word_adjust_hint), 15f, 0xFFFFFFFF.toInt())
    hint.gravity = Gravity.CENTER
    head.addView(hint, rowParams())
    val buttons = LinearLayout(this)
    val cancel = buttonView(getString(R.string.cancel)) { dialog.dismiss() }
    val save = buttonView(getString(R.string.save), accent) {
        updateAll("word_x" to (place.x01 * 1000f).roundToInt() / 1000.0, "word_y" to (place.y01 * 1000f).roundToInt() / 1000.0)
        SaveSound.play(this)
        dialog.dismiss()
        preview.glowWord(word)
    }
    buttons.addView(cancel, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    buttons.addView(save, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).also { it.leftMargin = dp(10f) })
    head.addView(buttons, rowParams().also { it.topMargin = dp(12f) })
    root.addView(head, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP))

    dialog.setContentView(root)
    dialog.show()
}
