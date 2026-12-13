package cz.reallyfast

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView

// Ukazka v Hlasu ("?"): jak zacit diktovat s offline modelem. Napodobena obrazovka (volba, povoleni mikrofonu,
// stazeni, nacteni ze souboru) a bod, ktery po ni klepe. Uvod, animace a poznamky. Kresleni nealokuje.

private const val T_PICK = 1500L
private const val T_ASK = 1900L
private const val T_ALLOW = 3400L
private const val T_MODEL = 3700L
private const val T_DOWNLOAD = 5000L
private const val T_PROGRESS_FROM = 5300L
private const val T_PROGRESS_TO = 7900L
private const val T_LOAD = 9400L
private const val T_FILES = 9700L
private const val T_FILE = 11400L
private const val T_DONE = 11700L
private const val T_END = 15000L
private const val MOVE_MS = 800L
private const val PULSE_MS = 450L

@SuppressLint("ViewConstructor")
internal class VoiceDemoView(context: Context, private val colors: MacroTutorialColors, private val onCaption: (Int) -> Unit) : View(context) {
    private val d = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private var startAt = 0L
    private var caption = 0

    private val title = context.getString(R.string.voice_open)
    private val engineTitle = context.getString(R.string.sec_voice_engine)
    private val off = context.getString(R.string.voice_engine_off)
    private val offline = context.getString(R.string.voice_engine_offline)
    private val system = context.getString(R.string.voice_engine_system)
    private val noModel = context.getString(R.string.voice_model_none)
    private val ready = context.getString(R.string.voice_model_ready, "small", 190)
    private val download = context.getString(R.string.voice_model_get_small)
    private val load = context.getString(R.string.voice_model_load)
    private val loaded = context.getString(R.string.voice_model_loaded)
    private val question = context.getString(R.string.voice_help_perm)
    private val allow = context.getString(R.string.voice_help_perm_while)
    private val once = context.getString(R.string.voice_help_perm_once)
    private val deny = context.getString(R.string.voice_help_perm_no)
    private val folder = context.getString(R.string.voice_help_downloads)
    private val percents = Array(101) { "$it %" }

    /** Klicove body, kudy bod postupne jede (cas klepnuti, svisly stred cile v dp). */
    private val tapTimes = longArrayOf(T_PICK, T_ALLOW, T_DOWNLOAD, T_LOAD, T_FILE)
    private val tapY = floatArrayOf(100f, 207f, 216f, 296f, 168f)

    fun restart() {
        startAt = SystemClock.uptimeMillis()
        caption = 0
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), (330f * d).toInt())
    }

    private fun box(canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float, color: Int, radius: Float = 10f) {
        rect.set(left, top * d, right, bottom * d)
        paint.style = Paint.Style.FILL
        paint.color = color
        canvas.drawRoundRect(rect, radius * d, radius * d, paint)
    }

    private fun line(canvas: Canvas, s: String, x: Float, y: Float, size: Float, color: Int, center: Boolean = false) {
        paint.style = Paint.Style.FILL
        paint.textSize = size * d
        paint.color = color
        paint.textAlign = if (center) Paint.Align.CENTER else Paint.Align.LEFT
        canvas.drawText(s, x, y * d, paint)
        paint.textAlign = Paint.Align.LEFT
    }

    private fun button(canvas: Canvas, s: String, top: Float, on: Boolean) {
        val w = width.toFloat()
        val onAccent = if (Theme.luminance(colors.accent) > 0.55f) 0xFF111113.toInt() else 0xFFFFFFFF.toInt()
        box(canvas, 14f * d, top, w - 14f * d, top + 34f, if (on) colors.accent else colors.field)
        line(canvas, s, w / 2f, top + 22f, 13f, if (on) onAccent else colors.text, center = true)
    }

    override fun onDraw(canvas: Canvas) {
        val t = (SystemClock.uptimeMillis() - startAt).coerceAtMost(T_END)
        val w = width.toFloat()
        box(canvas, 0f, 0f, w, 330f, colors.bg, 14f)
        line(canvas, title, 14f * d, 26f, 17f, colors.text)
        line(canvas, engineTitle, 14f * d, 46f, 12f, colors.dim)
        button(canvas, off, 48f, t < T_PICK)
        button(canvas, offline, 83f, t >= T_PICK)
        button(canvas, system, 118f, false)
        if (t >= T_MODEL) {
            line(canvas, if (t >= T_DONE) ready else noModel, 14f * d, 182f, 13f, if (t >= T_DONE) colors.accent else colors.dim)
            button(canvas, download, 199f, t in T_DOWNLOAD..(T_DOWNLOAD + PULSE_MS))
            if (t >= T_PROGRESS_FROM) {
                val p = ((t - T_PROGRESS_FROM).toFloat() / (T_PROGRESS_TO - T_PROGRESS_FROM)).coerceIn(0f, 1f)
                box(canvas, 14f * d, 241f, w - 62f * d, 249f, colors.field, 4f)
                box(canvas, 14f * d, 241f, 14f * d + (w - 76f * d) * p, 249f, colors.accent, 4f)
                line(canvas, percents[(p * 100f).toInt()], w - 54f * d, 250f, 12f, colors.text)
            }
            button(canvas, if (t >= T_DONE) loaded else load, 279f, t in T_LOAD..(T_LOAD + PULSE_MS))
            if (t >= T_DONE) {
                rect.set(14f * d, 279f * d, w - 14f * d, 313f * d)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 2f * d
                paint.color = KeyboardView.COPIED_GREEN
                canvas.drawRoundRect(rect, 10f * d, 10f * d, paint)
                paint.style = Paint.Style.FILL
            }
        }
        if (t >= T_ASK && t < T_ALLOW + 300L) {
            box(canvas, 0f, 0f, w, 330f, 0xAA000000.toInt(), 14f)
            box(canvas, 22f * d, 120f, w - 22f * d, 300f, colors.card, 18f)
            paint.textSize = 14f * d
            // Dlouha otazka se na uzkem displeji zmensi, aby se vesla na radek.
            val fit = minOf(14f, 14f * (w - 64f * d) / maxOf(1f, paint.measureText(question)))
            line(canvas, question, w / 2f, 156f, fit, colors.text, center = true)
            line(canvas, allow, w / 2f, 212f, 14f, colors.accent, center = true)
            line(canvas, once, w / 2f, 246f, 14f, colors.accent, center = true)
            line(canvas, deny, w / 2f, 280f, 14f, colors.dim, center = true)
        }
        if (t >= T_FILES && t < T_FILE + 300L) {
            box(canvas, 0f, 0f, w, 330f, 0xAA000000.toInt(), 14f)
            box(canvas, 14f * d, 60f, w - 14f * d, 280f, colors.card, 18f)
            line(canvas, folder, 30f * d, 92f, 15f, colors.text)
            line(canvas, "IMG_2041.jpg", 30f * d, 132f, 14f, colors.dim)
            box(canvas, 24f * d, 150f, w - 24f * d, 186f, colors.field)
            line(canvas, "f4a8c6ba84184…", 34f * d, 173f, 14f, colors.text)
            line(canvas, "faktura.pdf", 30f * d, 218f, 14f, colors.dim)
        }

        // Bod: ze stredu jede postupne na dalsi cile; pred kazdym klepnutim ma MOVE_MS na cestu.
        var x = w / 2f
        var y = 165f
        var next = 0
        while (next < tapTimes.size && t >= tapTimes[next]) next++
        if (next > 0) y = tapY[next - 1]
        if (next < tapTimes.size) {
            val q = ((t - (tapTimes[next] - MOVE_MS)).toFloat() / MOVE_MS).coerceIn(0f, 1f)
            y += (tapY[next] - y) * q * q * (3f - 2f * q)
        }
        x += w * 0.18f
        val since = if (next > 0) t - tapTimes[next - 1] else PULSE_MS
        if (t < T_DONE + 400L) {
            drawFinger(canvas, paint, x, y * d, d, colors.accent, false, if (since < PULSE_MS) since.toFloat() / PULSE_MS else 0f)
        }

        val say = when {
            t < T_ASK -> R.string.voice_help_pick
            t < T_MODEL -> R.string.voice_help_mic
            t < T_PROGRESS_TO + 300L -> R.string.voice_help_download
            t < T_FILES -> R.string.voice_help_load
            t < T_DONE -> R.string.voice_help_file
            else -> R.string.voice_help_done
        }
        if (say != caption) {
            caption = say
            post { onCaption(say) }
        }
        if (t < T_END) postInvalidateOnAnimation()
    }
}

/** Okno ukazky: uvod, animace, poznamky. */
internal fun VoiceActivity.showVoiceHelp() {
    val colors = MacroTutorialColors(bg, field, 0xFF2F2F36.toInt(), text, dim, accent)
    val column = LinearLayout(this)
    column.orientation = LinearLayout.VERTICAL
    column.setPadding(dp(14f), dp(6f), dp(14f), 0)
    val words = label("", 16f)
    words.setLineSpacing(0f, 1.15f)
    column.addView(words, rowParams())
    val say = label("", 14f, dim)
    say.setPadding(dp(4f), dp(8f), dp(4f), dp(4f))
    say.minLines = 3
    val demo = VoiceDemoView(this, colors) { say.setText(it) }
    column.addView(demo, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    column.addView(say, rowParams())
    val scroll = ScrollView(this)
    scroll.addView(column)
    val dialog = AlertDialog.Builder(this)
        .setTitle(R.string.voice_help_title)
        .setView(scroll)
        .setPositiveButton(R.string.macro_help_next, null)
        .setNeutralButton(R.string.macro_help_replay, null)
        .setNegativeButton(R.string.macro_help_close, null)
        .show()
    frameDialog(dialog, HELP_YELLOW)
    var page = 0
    fun show() {
        val animated = page == 1
        words.visibility = if (animated) View.GONE else View.VISIBLE
        demo.visibility = if (animated) View.VISIBLE else View.GONE
        say.visibility = demo.visibility
        words.setText(if (page == 0) R.string.voice_help_intro else R.string.voice_help_notes)
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).visibility = if (animated) View.VISIBLE else View.GONE
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setText(if (page == 2) R.string.macro_help_finish else R.string.macro_help_next)
        if (animated) demo.restart()
    }
    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
        if (page == 2) {
            dialog.dismiss()
        } else {
            page++
            show()
        }
    }
    dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener { demo.restart() }
    show()
}
