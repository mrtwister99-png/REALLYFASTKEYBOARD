package cz.reallyfast

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView

// Ukazky v Hlasu ("?"): I. jak zacit diktovat s offline modelem (kopie obrazovky Hlas, stazeni je jen naoko),
// II. diktovani cesky s prekladem do anglictiny primo na klavesnici.

/** I.: vybrat offline model, povolit mikrofon, "stahnout" a nacist model. */
private fun VoiceActivity.buildSetup(s: ScreenDemoView, colors: MacroTutorialColors) {
    val box = s.content
    box.background = rounded(colors.bg, dp(14f).toFloat())
    box.setPadding(dp(8f), dp(8f), dp(8f), dp(12f))
    box.addView(label(getString(R.string.voice_open), 20f).also { it.typeface = android.graphics.Typeface.DEFAULT_BOLD }, rowParams())
    val engines = section(box, getString(R.string.sec_voice_engine))
    val pills = ArrayList<TextView>()
    fun paintEngine(chosen: Int) {
        val onAccent = if (Theme.luminance(accent) > 0.55f) 0xFF111113.toInt() else 0xFFFFFFFF.toInt()
        for ((i, p) in pills.withIndex()) {
            p.background = if (i == chosen) selectedPill(accent, dp(12f).toFloat()) else rounded(field, dp(12f).toFloat())
            p.setTextColor(if (i == chosen) onAccent else text)
        }
    }
    val names = intArrayOf(R.string.voice_engine_off, R.string.voice_engine_offline, R.string.voice_engine_system)
    val hints = intArrayOf(R.string.voice_engine_off_hint, R.string.voice_engine_offline_hint, R.string.voice_engine_system_hint)
    for (i in names.indices) {
        val p = label(getString(names[i]), 15f)
        p.setPadding(dp(14f), dp(11f), dp(14f), dp(11f))
        pills.add(p)
        engines.addView(p, rowParams().also { it.topMargin = dp(8f) })
        engines.addView(label(getString(hints[i]), 12f, dim), rowParams())
    }
    paintEngine(0)
    val model = LinearLayout(this)
    model.orientation = LinearLayout.VERTICAL
    model.visibility = View.GONE
    box.addView(model, rowParams())
    val card = section(model, getString(R.string.sec_voice_model))
    val status = label(getString(R.string.voice_model_none), 15f)
    status.setPadding(0, dp(10f), 0, dp(6f))
    card.addView(status, rowParams())
    card.addView(label(getString(R.string.voice_model_steps), 12f, dim), rowParams())
    buttonRow(card, getString(R.string.voice_model_get_base), accent) {}
    val small = buttonRow(card, getString(R.string.voice_model_get_small), accent) {}
    val load = buttonRow(card, getString(R.string.voice_model_load), accent) {}

    /** Okno nad obrazovkou; vraci radky, na ktere se da klepnout. */
    fun popup(title: String, items: List<String>): List<TextView> {
        val window = LinearLayout(this)
        window.orientation = LinearLayout.VERTICAL
        window.background = rounded(colors.card, dp(18f).toFloat())
        window.setPadding(dp(18f), dp(16f), dp(18f), dp(10f))
        window.addView(label(title, 15f), rowParams())
        val rows = items.map {
            val row = label(it, 15f, accent)
            row.setPadding(0, dp(12f), 0, dp(12f))
            window.addView(row, rowParams())
            row
        }
        s.overlay.addView(window, android.widget.FrameLayout.LayoutParams(dp(260f), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        s.overlay.visibility = View.VISIBLE
        return rows
    }
    fun close() {
        s.overlay.removeAllViews()
        s.overlay.visibility = View.GONE
    }
    fun say(t: Long, res: Int) = s.at(t) { s.caption.text = getString(res) }

    say(0L, R.string.voice_help_pick)
    var rows: List<TextView> = emptyList()
    s.tap(1500L, { pills[1] }) {
        paintEngine(1)
        model.visibility = View.VISIBLE
    }
    say(1900L, R.string.voice_help_mic)
    s.at(2000L) {
        rows = popup(getString(R.string.voice_help_perm), listOf(getString(R.string.voice_help_perm_while), getString(R.string.voice_help_perm_once), getString(R.string.voice_help_perm_no)))
    }
    s.tap(3600L, { rows.firstOrNull() ?: s.overlay }) { close() }
    say(4000L, R.string.voice_help_download)
    s.tap(5400L, { small })
    for (i in 0..20) s.at(5700L + i * 130L) { small.text = "${i * 5} %" }
    s.at(8500L) { small.text = getString(R.string.voice_model_get_small) }
    say(8600L, R.string.voice_help_load)
    s.tap(10000L, { load })
    say(10200L, R.string.voice_help_file)
    s.at(10200L) {
        rows = popup(getString(R.string.voice_help_downloads), listOf("IMG_2041.jpg", "f4a8c6ba84184…", "faktura.pdf"))
    }
    s.tap(12000L, { rows.getOrNull(1) ?: s.overlay }) {
        close()
        status.text = getString(R.string.voice_model_loading)
    }
    s.at(13400L) {
        status.text = getString(R.string.voice_model_ready, "small", 190)
        status.setTextColor(accent)
        load.text = getString(R.string.voice_model_loaded)
        load.foreground = android.graphics.drawable.GradientDrawable().apply {
            cornerRadius = dp(12f).toFloat()
            setStroke(dp(2f), KeyboardView.COPIED_GREEN)
        }
    }
    say(13500L, R.string.voice_help_done)
    s.endAt = 14500L
}

/** Vety diktovane v ukazce prekladu (mluvi se cesky i v anglickem rozhrani). */
private const val SPOKEN = "M\u00e1m r\u00e1d svoji babi\u010dku. \u010casto va\u0159\u00ed a tak\u00e9 hodn\u011b kouk\u00e1 na televizi."
private const val TRANSLATED = "I like my grandma. She often cooks and also watches a lot on TV."
private const val TYPE_MS = 22L

/** Pruh prubehu s napisem uprostred (ukazka diktovani). */
@SuppressLint("ViewConstructor")
private class VoiceProgressView(context: Context, private val colors: MacroTutorialColors) : View(context) {
    private val d = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val rect = RectF()
    private var label = ""
    private var part = 0f

    fun set(text: String, value: Float) {
        label = text
        part = value.coerceIn(0f, 1f)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (label.isEmpty()) return
        val r = height / 2f
        rect.set(0f, 0f, width.toFloat(), height.toFloat())
        paint.color = colors.field
        canvas.drawRoundRect(rect, r, r, paint)
        if (part > 0f) {
            rect.right = width * part
            paint.color = (colors.accent and 0x00FFFFFF) or (0x80 shl 24)
            canvas.drawRoundRect(rect, r, r, paint)
        }
        paint.color = colors.text
        paint.textSize = 13f * d
        canvas.drawText(label, width / 2f, r - (paint.ascent() + paint.descent()) / 2f, paint)
    }
}

/** II.: podrzet Enter, prepnout na Cz\u2192En, mluvit cesky, po prepisu je text anglicky. */
private fun VoiceActivity.buildTranslate(s: DemoStageView, colors: MacroTutorialColors) {
    val kv = s.keyboard
    val column = LinearLayout(this)
    column.orientation = LinearLayout.VERTICAL
    column.setPadding(dp(8f), dp(8f), dp(8f), dp(4f))
    val result = label("", 15f)
    result.background = rounded(colors.field, dp(10f).toFloat())
    result.setPadding(dp(10f), dp(6f), dp(10f), dp(6f))
    column.addView(result, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
    val say = label("", 13f, dim)
    say.gravity = Gravity.CENTER
    say.maxLines = 3
    column.addView(say, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56f)))
    val progress = VoiceProgressView(this, colors)
    column.addView(progress, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(24f)))
    s.usePanel(column, keepBar = true)

    val enter = s.keyOfKind(KeyboardView.KIND_ENTER)
    s.at(0L) { say.text = getString(R.string.voice2_cap_enter) }
    s.at(400L) { s.posOf(enter)?.let { s.moveDot(it, 400L, 900L) } }
    s.at(1500L) { s.pressKey(enter, hold = true) }
    s.at(2300L) {
        s.releaseKey(enter)
        kv.voiceModeLabel = getString(R.string.voice_mode_cs_cs)
        kv.voiceLabel = getString(R.string.voice2_listening)
        s.bar.setStatus(getString(R.string.voice2_listening))
        kv.dictating = true
    }
    s.at(3000L) {
        say.text = getString(R.string.voice2_cap_mode)
        s.moveDot(s.keyboardPos(kv.width / 2f, 32f * resources.displayMetrics.density), 3200L, 900L)
    }
    s.at(4500L) {
        s.tapDot(4500L)
        kv.voiceModeLabel = getString(R.string.voice_mode_cs_en)
    }
    val speak = 5600L
    s.at(speak) { say.text = "\u201e$SPOKEN\u201c" }
    for (i in 0..50) s.at(speak + i * 60L) {
        progress.set(getString(R.string.voice2_speaking), i / 50f)
        kv.voiceLevel = if (i == 50) 0f else 0.25f + 0.6f * kotlin.math.abs(kotlin.math.sin(i * 0.9f))
    }
    s.at(speak + 3200L) {
        kv.voiceLabel = getString(R.string.voice_processing)
        s.bar.setStatus(getString(R.string.voice_processing))
        progress.set(getString(R.string.voice_processing), 0f)
    }
    s.at(speak + 5200L) {
        kv.dictating = false
        s.bar.setSuggestions(listOf("", "", ""))
        progress.set("", 0f)
        result.text = TRANSLATED
        say.text = getString(R.string.voice2_cap_done)
    }
    s.endAt = speak + 8200L
}

/** Okno ukazek: I. jak zacit diktovat (uvod, nastaveni, popis modelu), II. mluvim cesky a pise se anglicky. */
internal fun VoiceActivity.showVoiceHelp() {
    val colors = MacroTutorialColors(bg, field, 0xFF2F2F36.toInt(), text, dim, accent)
    val column = LinearLayout(this)
    column.orientation = LinearLayout.VERTICAL
    val words = label("", 17f)
    words.setLineSpacing(0f, 1.15f)
    words.setPadding(dp(14f), dp(14f), dp(14f), dp(14f))
    words.background = rounded(colors.bg, dp(14f).toFloat())
    column.addView(words, rowParams())
    val demo = ScreenDemoView(this, accent, text, 340) { buildSetup(it, colors) }
    column.addView(demo, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    val translate = DemoStageView(this, colors, listOf(getString(R.string.voice2_intro)), { "" }) { s, _ -> buildTranslate(s, colors) }
    translate.outro = getString(R.string.voice2_done)
    column.addView(translate, rowParams())
    val titles = intArrayOf(R.string.voice_help_title, R.string.voice2_title)
    val window = DemoWindow(this, titles[0], listOf(R.string.swipe_help_tab_write, R.string.swipe_help_tab_erase), column)
    var tab = 0
    var page = 0

    // Text se dopisuje po znacich; nedopsany zbytek je pruhledny, aby se okno pod textem nehybalo.
    var full = ""
    var typedFrom = 0L
    val typing = object : Runnable {
        override fun run() {
            val n = ((android.os.SystemClock.uptimeMillis() - typedFrom) / TYPE_MS).toInt().coerceAtMost(full.length)
            val shown = android.text.SpannableString(full)
            shown.setSpan(android.text.style.ForegroundColorSpan(0), n, full.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            words.text = shown
            if (n < full.length) words.postDelayed(this, TYPE_MS) else window.finished()
        }
    }

    fun show() {
        words.removeCallbacks(typing)
        val animated = tab == 0 && page == 1
        words.visibility = if (tab == 0 && !animated) View.VISIBLE else View.GONE
        demo.visibility = if (animated) View.VISIBLE else View.GONE
        translate.visibility = if (tab == 1) View.VISIBLE else View.GONE
        window.show(titles[tab], tab, finish = page == 2, replay = animated || (tab == 1 && page == 1))
        if (tab == 1) {
            translate.page = page
        } else if (animated) {
            demo.restart()
        } else {
            full = getString(if (page == 0) R.string.voice_help_intro else R.string.voice_help_notes)
            typedFrom = android.os.SystemClock.uptimeMillis()
            typing.run()
        }
    }
    translate.onFinished = { if (tab == 1) window.finished() }
    window.onTab = {
        tab = it
        page = 0
        show()
    }
    window.onNext = {
        if (page == 2) {
            window.dismiss()
        } else {
            page++
            show()
        }
    }
    window.onReplay = { if (tab == 1) translate.restart() else demo.restart() }
    demo.onFinished = { if (tab == 0 && page == 1) window.finished() }
    window.onClose = {
        words.removeCallbacks(typing)
        demo.stop()
    }
    show()
}
