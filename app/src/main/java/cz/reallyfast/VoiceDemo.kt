package cz.reallyfast

import android.annotation.SuppressLint
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView

// Ukazky v Hlasu ("?"): I. jak zacit diktovat s offline modelem (kopie obrazovky Hlas, stazeni je jen naoko),
// II. diktovani cesky s prekladem do anglictiny primo na klavesnici, III. vlastni hlasovy povel a jeho pouziti.

/** I.: vybrat offline model, povolit mikrofon, "stahnout" a nacist model. */
@SuppressLint("SetTextI18n")
private fun VoiceActivity.buildSetup(s: ScreenDemoView, colors: MacroTutorialColors) {
    val box = s.content
    box.background = rounded(colors.bg, dp(14f).toFloat())
    box.setPadding(dp(8f), dp(8f), dp(8f), dp(12f))
    box.addView(label(getString(R.string.voice_open), 20f).also { it.typeface = android.graphics.Typeface.DEFAULT_BOLD }, rowParams())
    val engines = section(box, getString(R.string.sec_voice_engine))
    val pills = ArrayList<TextView>()
    val hints = intArrayOf(R.string.voice_engine_off_hint, R.string.voice_engine_offline_hint, R.string.voice_engine_system_hint)
    val hint = label("", 12f, dim)
    fun paintEngine(chosen: Int) {
        hint.setText(hints[chosen])
        val onAccent = if (Theme.luminance(accent) > 0.55f) 0xFF111113.toInt() else 0xFFFFFFFF.toInt()
        for ((i, p) in pills.withIndex()) {
            p.background = if (i == chosen) selectedPill(accent, dp(12f).toFloat()) else rounded(field, dp(12f).toFloat())
            p.setTextColor(if (i == chosen) onAccent else text)
        }
    }
    val names = intArrayOf(R.string.voice_engine_off, R.string.voice_engine_offline, R.string.voice_engine_system)
    for (i in names.indices) {
        val p = label(getString(names[i]), 15f)
        p.setPadding(dp(14f), dp(11f), dp(14f), dp(11f))
        pills.add(p)
        engines.addView(p, rowParams().also { it.topMargin = dp(8f) })
    }
    engines.addView(hint, rowParams().also { it.topMargin = dp(8f) })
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
            setStroke(dp(2f), COPIED_GREEN)
        }
    }
    say(13500L, R.string.voice_help_done)
    s.endAt = 14500L
}

/** Vety diktovane v ukazce prekladu (mluvi se cesky i v anglickem rozhrani). */
private const val SPOKEN = "M\u00e1m r\u00e1d svoji babi\u010dku. \u010casto va\u0159\u00ed a tak\u00e9 hodn\u011b kouk\u00e1 na televizi."
private const val TRANSLATED = "I like my grandma. She often cooks and also watches a lot on TV."
private const val TYPE_MS = 22L

/** II.: podrzet Enter, prepnout na Cz\u2192En, mluvit cesky, po prepisu je text anglicky. */
@SuppressLint("SetTextI18n")
private fun VoiceActivity.buildTranslate(s: DemoStageView) {
    val kv = s.keyboard
    val enter = s.keyOfKind(KIND_ENTER)
    s.at(0L) { s.caption.text = getString(R.string.voice2_cap_enter) }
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
        s.caption.text = getString(R.string.voice2_cap_mode)
        s.moveDot(s.keyboardPos(kv.width / 2f, 32f * resources.displayMetrics.density), 3200L, 900L)
    }
    s.at(4500L) {
        s.tapDot(4500L)
        kv.voiceModeLabel = getString(R.string.voice_mode_cs_en)
    }
    val speak = 5600L
    s.at(speak) { s.caption.text = "\u201e$SPOKEN\u201c" }
    for (i in 0..50) s.at(speak + i * 60L) {
        kv.voiceLevel = if (i == 50) 0f else 0.25f + 0.6f * kotlin.math.abs(kotlin.math.sin(i * 0.9f))
    }
    s.at(speak + 3200L) {
        kv.voiceLabel = getString(R.string.voice_processing)
        s.bar.setStatus(getString(R.string.voice_processing))
    }
    s.at(speak + 5200L) {
        kv.dictating = false
        s.bar.setSuggestions(listOf("", "", ""))
        s.field.text = TRANSLATED
        s.caption.text = getString(R.string.voice2_cap_done)
    }
    s.endAt = speak + 8200L
}

/** Text, ktery vlozi povel z ukazky. */
private const val COMMAND_TEXT = "tomovnice@klavesnice.cz"

/** III. (nastaveni): novy povel s frazi a akci Vlozit text; nic se neuklada. */
@SuppressLint("SetTextI18n")
private fun VoiceActivity.buildCommand(s: ScreenDemoView, colors: MacroTutorialColors) {
    val phraseText = getString(R.string.voice3_phrase)
    val box = s.content
    box.background = rounded(colors.bg, dp(14f).toFloat())
    box.setPadding(dp(8f), dp(8f), dp(8f), dp(12f))
    val card = section(box, getString(R.string.sec_voice_commands))
    hintText(card, getString(R.string.voice_commands_hint))
    val add = buttonRow(card, "+  " + getString(R.string.voice_command_new), accent) {}
    val empty = label(getString(R.string.voice_commands_empty), 14f, dim)
    empty.setPadding(dp(6f), dp(14f), 0, 0)
    box.addView(empty, rowParams())

    // Editor povelu, stejne prvky jako ve skutecnem okne.
    val names = listOf(
        R.string.voice_action_delete_word, R.string.voice_action_delete_last, R.string.voice_action_newline,
        R.string.voice_action_enter, R.string.voice_action_stop, R.string.voice_action_text,
    )
    val window = LinearLayout(this)
    window.orientation = LinearLayout.VERTICAL
    window.background = rounded(colors.card, dp(18f).toFloat())
    window.setPadding(dp(16f), dp(12f), dp(16f), dp(8f))
    window.addView(label(getString(R.string.voice_command_new), 16f), rowParams())
    fun input(hint: Int): TextView {
        val v = label("", 14f)
        v.hint = getString(hint)
        v.setHintTextColor(dim)
        v.maxLines = 1
        v.background = rounded(field, dp(10f).toFloat())
        v.setPadding(dp(10f), dp(8f), dp(10f), dp(8f))
        window.addView(v, rowParams().also { it.topMargin = dp(6f) })
        return v
    }
    val phrase = input(R.string.voice_command_phrase)
    val pills = names.map {
        val p = label(getString(it), 13f)
        p.setPadding(dp(10f), dp(5f), dp(10f), dp(5f))
        window.addView(p, rowParams().also { lp -> lp.topMargin = dp(3f) })
        p
    }
    val body = input(R.string.voice_command_text)
    body.visibility = View.GONE
    fun paint(chosen: Int) {
        val onAccent = if (Theme.luminance(accent) > 0.55f) 0xFF111113.toInt() else 0xFFFFFFFF.toInt()
        for ((i, p) in pills.withIndex()) {
            p.background = if (i == chosen) selectedPill(accent, dp(10f).toFloat()) else rounded(field, dp(10f).toFloat())
            p.setTextColor(if (i == chosen) onAccent else text)
        }
    }
    paint(0)
    val save = label(getString(R.string.save), 15f, accent)
    save.gravity = Gravity.END
    save.setPadding(0, dp(10f), 0, dp(8f))
    window.addView(save, rowParams())
    val scroll = android.widget.ScrollView(this)
    scroll.addView(window)

    fun say(t: Long, res: Int) = s.at(t) { s.caption.text = getString(res) }
    fun type(from: Long, view: TextView, value: String) {
        for (i in value.indices) s.at(from + i * 70L) { view.text = value.substring(0, i + 1) }
    }
    say(0L, R.string.voice3_new)
    s.tap(1800L, { add }) {
        s.overlay.addView(scroll, android.widget.FrameLayout.LayoutParams(dp(270f), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        s.overlay.visibility = View.VISIBLE
    }
    say(2300L, R.string.voice3_say)
    s.tap(3700L, { phrase })
    type(4000L, phrase, phraseText)
    say(5600L, R.string.voice3_action)
    s.tap(7400L, { pills.last() }) {
        paint(pills.size - 1)
        body.visibility = View.VISIBLE
        scroll.post { scroll.smoothScrollTo(0, window.height) }
    }
    say(8200L, R.string.voice3_text)
    s.tap(9400L, { body })
    type(9700L, body, COMMAND_TEXT)
    s.tap(12600L, { save }) {
        s.overlay.removeAllViews()
        s.overlay.visibility = View.GONE
        empty.visibility = View.GONE
        val item = LinearLayout(this)
        item.orientation = LinearLayout.VERTICAL
        item.background = rounded(this.card, dp(16f).toFloat())
        item.setPadding(dp(16f), dp(12f), dp(16f), dp(12f))
        item.addView(label(phraseText, 16f), rowParams())
        item.addView(label(getString(R.string.voice_action_text) + ": " + COMMAND_TEXT, 14f, dim), rowParams())
        box.addView(item, rowParams().also { it.topMargin = dp(10f) })
    }
    say(13000L, R.string.voice3_saved)
    s.endAt = 15500L
}

/** III. (pouziti): pri diktovani se misto rekneneho povelu vlozi jeho text. */
private fun VoiceActivity.buildCommandUse(s: DemoStageView) {
    val kv = s.keyboard
    val enter = s.keyOfKind(KIND_ENTER)
    s.at(0L) { s.caption.text = getString(R.string.voice3_cap_enter) }
    s.at(400L) { s.posOf(enter)?.let { s.moveDot(it, 400L, 900L) } }
    s.at(1500L) { s.pressKey(enter, hold = true) }
    s.at(2300L) {
        s.releaseKey(enter)
        kv.voiceLabel = getString(R.string.voice2_listening)
        s.bar.setStatus(getString(R.string.voice2_listening))
        kv.dictating = true
    }
    val speak = 3600L
    s.at(speak) { s.caption.text = getString(R.string.voice3_cap_say, getString(R.string.voice3_phrase)) }
    for (i in 0..25) s.at(speak + i * 60L) {
        kv.voiceLevel = if (i == 25) 0f else 0.25f + 0.6f * kotlin.math.abs(kotlin.math.sin(i * 0.9f))
    }
    s.at(speak + 2300L) {
        s.field.text = COMMAND_TEXT
        s.caption.text = getString(R.string.voice3_cap_done)
    }
    s.at(speak + 4200L) {
        kv.dictating = false
        s.bar.setSuggestions(listOf("", "", ""))
    }
    s.endAt = speak + 6000L
}

/**
 * Okno ukazek: I. jak zacit diktovat (uvod, nastaveni, popis modelu), II. mluvim cesky a pise se anglicky,
 * III. vlastni povel (uvod, pridani v nastaveni, pouziti pri diktovani).
 */
internal fun VoiceActivity.showVoiceHelp() {
    val colors = MacroTutorialColors(bg, field, AppColors.RAISED, text, dim, accent)
    val column = LinearLayout(this)
    column.orientation = LinearLayout.VERTICAL
    val words = label("", 17f)
    words.setLineSpacing(0f, 1.15f)
    words.setPadding(dp(14f), dp(14f), dp(14f), dp(14f))
    words.background = rounded(colors.bg, dp(14f).toFloat())
    column.addView(words, rowParams())
    val demo = ScreenDemoView(this, accent, text, 340) { buildSetup(it, colors) }
    column.addView(demo, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    val translate = DemoStageView(this, colors, listOf(getString(R.string.voice2_intro)), { "" }) { s, _ -> buildTranslate(s) }
    translate.outro = getString(R.string.voice2_done)
    column.addView(translate, rowParams())
    val command = ScreenDemoView(this, accent, text, 370) { buildCommand(it, colors) }
    column.addView(command, rowParams())
    // Uvod povelu pise okno samo, ze sceny se hraje jen prubeh.
    val commandUse = DemoStageView(this, colors, listOf(""), { "" }) { s, _ -> buildCommandUse(s) }
    column.addView(commandUse, rowParams())
    val titles = intArrayOf(R.string.voice_help_title, R.string.voice2_title, R.string.voice3_title)
    val window = DemoWindow(this, titles[0], listOf(R.string.swipe_help_tab_write, R.string.swipe_help_tab_erase, R.string.swipe_help_tab_space), column)
    var tab = 0
    var page = 0

    // Text se dopisuje po znacich; nedopsany zbytek je pruhledny, aby se okno pod textem nehybalo.
    var full = ""
    var typedFrom = 0L
    val typing = object : Runnable {
        override fun run() {
            val n = ((SystemClock.uptimeMillis() - typedFrom) / TYPE_MS).toInt().coerceAtMost(full.length)
            val shown = android.text.SpannableString(full)
            shown.setSpan(android.text.style.ForegroundColorSpan(0), n, full.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            words.text = shown
            if (n < full.length) words.postDelayed(this, TYPE_MS) else window.finished()
        }
    }

    fun show() {
        words.removeCallbacks(typing)
        val animated = tab == 0 && page == 1
        val adding = tab == 2 && page == 1
        val using = tab == 2 && page == 2
        val reading = (tab == 0 && !animated) || (tab == 2 && page == 0)
        words.visibility = if (reading) View.VISIBLE else View.GONE
        demo.visibility = if (animated) View.VISIBLE else View.GONE
        translate.visibility = if (tab == 1) View.VISIBLE else View.GONE
        command.visibility = if (adding) View.VISIBLE else View.GONE
        commandUse.visibility = if (using) View.VISIBLE else View.GONE
        // Skryta ukazka nebezi dal.
        if (!animated) demo.stop()
        if (!adding) command.stop()
        val stage = if (using) 1 else 0
        if (commandUse.page != stage || using) commandUse.page = stage
        window.show(titles[tab], tab, finish = page == 2, replay = animated || adding || using || (tab == 1 && page == 1))
        if (tab == 1) {
            translate.page = page
        } else if (animated) {
            demo.restart()
        } else if (adding) {
            command.restart()
        } else if (reading) {
            full = getString(if (tab == 2) R.string.voice3_intro else if (page == 0) R.string.voice_help_intro else R.string.voice_help_notes)
            typedFrom = SystemClock.uptimeMillis()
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
    window.onReplay = {
        when {
            tab == 0 -> demo.restart()
            tab == 1 -> translate.restart()
            page == 2 -> commandUse.restart()
            else -> command.restart()
        }
    }
    demo.onFinished = { if (tab == 0 && page == 1) window.finished() }
    command.onFinished = { if (tab == 2 && page == 1) window.finished() }
    commandUse.onFinished = { if (tab == 2 && page == 2) window.finished() }
    window.onClose = {
        words.removeCallbacks(typing)
        demo.stop()
        command.stop()
    }
    show()
}
