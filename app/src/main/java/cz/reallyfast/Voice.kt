package cz.reallyfast

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Diktovani: vyber, cim se diktuje, model pro offline rozpoznavani, spoustece a vlastni hlasove povely
 * (slovo nebo fraze, ktera pri diktovani misto zapsani neco udela).
 */
class VoiceActivity : SubScreen() {
    private companion object {
        const val REQ_MODEL = 41
        val ENGINES = listOf("off", "offline", "system")
        val ENGINE_LABELS = listOf(R.string.voice_engine_off, R.string.voice_engine_offline, R.string.voice_engine_system)
        val ENGINE_HINTS = listOf(R.string.voice_engine_off_hint, R.string.voice_engine_offline_hint, R.string.voice_engine_system_hint)
        val ACTIONS = listOf("delete_word", "delete_last", "newline", "enter", "stop", "text")
        val ACTION_LABELS = listOf(
            R.string.voice_action_delete_word,
            R.string.voice_action_delete_last,
            R.string.voice_action_newline,
            R.string.voice_action_enter,
            R.string.voice_action_stop,
            R.string.voice_action_text,
        )
    }

    private lateinit var list: LinearLayout
    private lateinit var modelSection: LinearLayout
    private val engineRows = ArrayList<TextView>()
    private var modelStatus: TextView? = null
    private var modelDelete: TextView? = null
    private var modelLoad: TextView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setUp(R.string.voice_open)

        val offline = label(getString(R.string.voice_offline_note), 14f, dim)
        offline.setPadding(dp(6f), dp(14f), dp(6f), 0)
        container.addView(offline, rowParams())
        addEngineChoice(section(container, getString(R.string.sec_voice_engine)))
        addModelSection()
        paintEngine()

        // Cim se diktovani spousti
        val box = section(container, getString(R.string.sec_voice_controls))
        val row = LinearLayout(this)
        row.gravity = Gravity.CENTER_VERTICAL
        row.minimumHeight = dp(52f)
        row.addView(label(getString(R.string.voice_input)), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val sw = ToggleView(this)
        sw.accent = accent
        sw.contentDescription = getString(R.string.voice_input)
        sw.setChecked(RustBridge.settings.voiceInput, false)
        sw.onChange = { checked ->
            if (RustBridge.settings.voiceInput != checked) {
                val j = RustBridge.settings.edit()
                j.put("voice_input", checked)
                RustBridge.setSettings(j)
                if (checked) ensureMicrophone()
            }
        }
        row.addView(sw)
        row.setOnClickListener { sw.toggle() }
        box.addView(row, rowParams())

        // Druhy prepinac: diktovani tlacitkem s mikrofonem v liste vedle schranky.
        val row2 = LinearLayout(this)
        row2.gravity = Gravity.CENTER_VERTICAL
        row2.minimumHeight = dp(52f)
        row2.addView(label(getString(R.string.voice_button)), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val sw2 = ToggleView(this)
        sw2.accent = accent
        sw2.contentDescription = getString(R.string.voice_button)
        sw2.setChecked(RustBridge.settings.voiceByButton, false)
        sw2.onChange = { checked ->
            if (RustBridge.settings.voiceByButton != checked) {
                val j = RustBridge.settings.edit()
                j.put("voice_button", checked)
                RustBridge.setSettings(j)
                if (checked) ensureMicrophone()
            }
        }
        row2.addView(sw2)
        row2.setOnClickListener { sw2.toggle() }
        box.addView(row2, rowParams())
        addSilenceRow(box)

        // Hlasove povely
        val commands = section(container, getString(R.string.sec_voice_commands))
        hintText(commands, getString(R.string.voice_commands_hint)).setPadding(0, dp(10f), 0, dp(10f))
        addNewCommandButton(commands)

        list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        container.addView(list, rowParams())
        refresh()
        // Dole misto pro kulate "?", aby neprekryvalo posledni povel.
        container.setPadding(container.paddingLeft, container.paddingTop, container.paddingRight, dp(90f))
        addHelpButton(getString(R.string.voice_help_title)) { showVoiceHelp() }
    }

    /** Tri volby, vybrana je zvyraznena; pod kazdou je vysvetleni vcetne toho, kam jde zvuk. */
    private fun addEngineChoice(box: LinearLayout) {
        for (i in ENGINES.indices) {
            val p = label(getString(ENGINE_LABELS[i]), 15f)
            p.setPadding(dp(14f), dp(11f), dp(14f), dp(11f))
            p.setOnClickListener {
                if (RustBridge.settings.voiceEngine == ENGINES[i]) return@setOnClickListener
                val j = RustBridge.settings.edit()
                j.put("voice_engine", ENGINES[i])
                RustBridge.setSettings(j)
                paintEngine()
                if (ENGINES[i] != "off") ensureMicrophone()
            }
            engineRows.add(p)
            val lp = rowParams()
            lp.topMargin = dp(8f)
            lp.bottomMargin = dp(4f)
            box.addView(p, lp)
            hintText(box, getString(ENGINE_HINTS[i]))
        }
    }

    private fun paintEngine() {
        val a = accent
        val onA = if (Theme.luminance(a) > 0.55f) 0xFF111113.toInt() else 0xFFFFFFFF.toInt()
        val engine = RustBridge.settings.voiceEngine
        for ((i, p) in engineRows.withIndex()) {
            val on = ENGINES[i] == engine
            p.background = if (on) selectedPill(a, dp(12f).toFloat()) else rounded(field, dp(12f).toFloat())
            p.setTextColor(if (on) onA else text)
            p.isSelected = on
        }
        modelSection.visibility = if (engine == "offline") View.VISIBLE else View.GONE
    }

    /** Model pro offline diktovani: stazeni prohlizecem, nacteni ze souboru, smazani. */
    private fun addModelSection() {
        modelSection = LinearLayout(this)
        modelSection.orientation = LinearLayout.VERTICAL
        container.addView(modelSection, rowParams())
        val box = section(modelSection, getString(R.string.sec_voice_model))
        val status = label("", 15f)
        status.setPadding(0, dp(10f), 0, dp(6f))
        box.addView(status, rowParams())
        modelStatus = status
        hintText(box, getString(R.string.voice_model_steps))
        buttonRow(box, getString(R.string.voice_model_get_base), accent) { browse(SpeechModel.URL_BASE) }
        buttonRow(box, getString(R.string.voice_model_get_small), accent) { browse(SpeechModel.URL_SMALL) }
        modelLoad = buttonRow(box, getString(R.string.voice_model_load), accent) { pickModel() }
        modelDelete = buttonRow(box, getString(R.string.voice_model_delete), danger) {
            AlertDialog.Builder(this)
                .setMessage(R.string.voice_model_delete_confirm)
                .setPositiveButton(R.string.delete) { _, _ ->
                    SpeechModel.delete(this)
                    showModel()
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }
        showModel()
    }

    private fun showModel() {
        val installed = SpeechModel.installed(this)
        modelStatus?.text = if (installed) {
            getString(R.string.voice_model_ready, SpeechModel.name(this), (SpeechModel.file(this).length() / 1_000_000L).toInt())
        } else {
            getString(R.string.voice_model_none)
        }
        modelDelete?.visibility = if (installed) View.VISIBLE else View.GONE
        modelLoad?.let { b ->
            b.setText(if (installed) R.string.voice_model_loaded else R.string.voice_model_load)
            // Zeleny obrys = model uz v aplikaci je; klepnutim jde dal nahrat jiny.
            b.foreground = if (installed) {
                GradientDrawable().apply {
                    cornerRadius = dp(12f).toFloat()
                    setStroke(dp(2f), KeyboardView.COPIED_GREEN)
                }
            } else {
                null
            }
        }
    }

    /** Stahuje prohlizec, aplikace sama internet nema. */
    private fun browse(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Throwable) {
            Toast.makeText(this, R.string.voice_model_no_browser, Toast.LENGTH_LONG).show()
        }
    }

    private fun pickModel() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
        try {
            @Suppress("DEPRECATION") startActivityForResult(i, REQ_MODEL)
        } catch (_: Throwable) {
            Toast.makeText(this, R.string.voice_model_failed, Toast.LENGTH_LONG).show()
        }
    }

    @Deprecated("bez AndroidX zustava starsi zpusob")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_MODEL || resultCode != Activity.RESULT_OK) return
        val uri = data?.data ?: return
        val wait = AlertDialog.Builder(this).setMessage(R.string.voice_model_loading).setCancelable(false).show()
        val app = applicationContext
        Thread {
            val result = SpeechModel.import(app, uri)
            runOnUiThread {
                val message = when (result) {
                    SpeechModel.Result.OK -> R.string.voice_model_loaded
                    SpeechModel.Result.NOT_A_MODEL -> R.string.voice_model_wrong
                    SpeechModel.Result.UNKNOWN_FILE -> R.string.voice_model_unknown
                    SpeechModel.Result.NO_SPACE -> R.string.voice_model_space
                    SpeechModel.Result.FAILED -> R.string.voice_model_failed
                }
                Toast.makeText(app, message, Toast.LENGTH_LONG).show()
                if (isDestroyed) return@runOnUiThread
                wait.dismiss()
                showModel()
            }
        }.start()
    }

    /** Ticho pred koncem promluvy: 0 = vychozi 3 s, jinak 0,5 az 5 s po 0,5 s (tlacitka - a +). */
    private fun addSilenceRow(box: LinearLayout) {
        val steps = intArrayOf(0, 5, 10, 15, 20, 25, 30, 35, 40, 45, 50)
        var idx = steps.indices.minByOrNull { abs(steps[it] - RustBridge.settings.voiceSilenceDs) } ?: 0
        val row = LinearLayout(this)
        row.gravity = Gravity.CENTER_VERTICAL
        row.minimumHeight = dp(52f)
        row.addView(label(getString(R.string.voice_silence)), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val minus = label("\u2212", 24f, accent)
        val value = label("", 15f)
        val plus = label("+", 24f, accent)
        for (v in arrayOf(minus, plus)) {
            v.gravity = Gravity.CENTER
            v.setPadding(dp(8f), 0, dp(8f), 0)
            v.minWidth = dp(44f)
        }
        value.gravity = Gravity.CENTER
        value.minWidth = dp(64f)
        fun show() {
            val ds = steps[idx]
            value.text = if (ds == 0) getString(R.string.voice_silence_default) else String.format(Locale.getDefault(), "%.1f s", ds / 10f)
            minus.alpha = if (idx == 0) 0.35f else 1f
            plus.alpha = if (idx == steps.size - 1) 0.35f else 1f
        }
        fun move(delta: Int) {
            val n = (idx + delta).coerceIn(0, steps.size - 1)
            if (n == idx) return
            idx = n
            val j = RustBridge.settings.edit()
            j.put("voice_silence_ds", steps[idx])
            RustBridge.setSettings(j)
            show()
        }
        minus.setOnClickListener { move(-1) }
        plus.setOnClickListener { move(1) }
        show()
        row.addView(minus, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        row.addView(value, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        row.addView(plus, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        box.addView(row, rowParams())
        hintText(box, getString(R.string.voice_silence_hint))
    }

    /**
     * Tlacitko "+ Novy povel": po klepnuti se krizek protoci o 446 stupnu a zvetsi na 300 %, zelene par krat zapulzuje
     * a vyleti zlute jiskry; potom se vrati do zakladu a otevre se editor povelu.
     */
    private fun addNewCommandButton(commands: LinearLayout) {
        commands.clipChildren = false
        val holder = FrameLayout(this)
        holder.clipChildren = false
        val btn = LinearLayout(this)
        btn.clipChildren = false
        btn.gravity = Gravity.CENTER_VERTICAL
        btn.minimumHeight = dp(46f)
        btn.setPadding(dp(16f), 0, dp(16f), 0)
        btn.background = rounded(field, dp(12f).toFloat())
        val plus = IconView(this, IconView.PLUS)
        plus.color = accent
        btn.addView(plus, LinearLayout.LayoutParams(dp(26f), dp(26f)))
        val txt = label(getString(R.string.voice_command_new), 15f, accent)
        txt.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        txt.setPadding(dp(14f), 0, 0, 0)
        btn.addView(txt)
        holder.addView(btn, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val burst = BurstView(this)
        // Pohled s jiskrami ma velikost presne jako plus a lezi na nem (stred na stred); jiskry kresli mimo sve hranice.
        val blp = FrameLayout.LayoutParams(dp(26f), dp(26f), Gravity.START or Gravity.CENTER_VERTICAL)
        blp.leftMargin = dp(16f)
        holder.addView(burst, blp)
        holder.post {
            var up = holder.parent as? ViewGroup
            while (up != null && up !is ScrollView) {
                up.clipChildren = false
                up = up.parent as? ViewGroup
            }
        }
        val lp = rowParams()
        lp.topMargin = dp(5f)
        lp.bottomMargin = dp(5f)
        commands.addView(holder, lp)
        btn.setOnClickListener {
            if (!btn.isEnabled) return@setOnClickListener
            btn.isEnabled = false
            val base = accent
            val green = 0xFF22C55E.toInt()
            val yellow = 0xFFFFD60A.toInt()
            // 1. Krizek se protoci o 446 stupnu a zvetsi na 300 %.
            plus.animate().rotation(446f).scaleX(3f).scaleY(3f).setDuration(650L)
                .setInterpolator(DecelerateInterpolator()).withEndAction {
                    // 2. Zelene zapulzuje nekolikrat a vyleti zlute jiskry.
                    burst.burst(yellow, 14, 62f, 800L)
                    ValueAnimator.ofFloat(0f, 1f).apply {
                        duration = 840L
                        addUpdateListener {
                            val f = it.animatedFraction * 3f
                            val k = sin((f - f.toInt()) * PI).toFloat()
                            plus.color = Theme.blend(base, green, k)
                            plus.scaleX = 3f + 0.35f * k
                            plus.scaleY = 3f + 0.35f * k
                        }
                        addListener(object : AnimatorListenerAdapter() {
                            override fun onAnimationEnd(animation: Animator) {
                                // 3. Zpet do zakladu a otevre se editor.
                                plus.color = base
                                plus.animate().rotation(450f).scaleX(1f).scaleY(1f).setDuration(260L).withEndAction {
                                    plus.rotation = 0f
                                    btn.isEnabled = true
                                    edit(null)
                                }.start()
                            }
                        })
                        start()
                    }
                }.start()
        }
    }

    private fun actionLabel(action: String): String {
        val i = ACTIONS.indexOf(action)
        return if (i >= 0) getString(ACTION_LABELS[i]) else action
    }

    override fun onResume() {
        super.onResume()
        // Povel pridany z klavesnice (podrzeni mikrofonu) se musi objevit i v uz otevrene obrazovce.
        if (::list.isInitialized) {
            refresh()
            paintEngine()
            showModel()
        }
    }

    private fun refresh() {
        list.removeAllViews()
        val commands = RustBridge.voiceCommands()
        if (commands.isEmpty()) {
            list.addView(label(getString(R.string.voice_commands_empty), 14f, dim).also { it.setPadding(dp(6f), dp(18f), 0, 0) }, rowParams())
            return
        }
        for (c in commands) {
            val item = LinearLayout(this)
            item.orientation = LinearLayout.VERTICAL
            item.background = rounded(card, dp(16f).toFloat())
            item.setPadding(dp(16f), dp(12f), dp(16f), dp(12f))
            item.addView(label(c.phrase, 16f), rowParams())
            val detail = if (c.action == "text") actionLabel(c.action) + ": " + c.text else actionLabel(c.action)
            val body = label(detail, 14f, dim)
            body.maxLines = 2
            body.ellipsize = TextUtils.TruncateAt.END
            body.setPadding(0, dp(4f), 0, 0)
            item.addView(body, rowParams())
            item.setOnClickListener { edit(c) }
            val lp = rowParams()
            lp.topMargin = dp(10f)
            list.addView(item, lp)
        }
    }

    private fun edit(existing: RustBridge.VoiceCommand?) {
        // Editor se otevira po animaci; obrazovka uz mezitim muze byt pryc.
        if (isFinishing || isDestroyed) return
        val form = LinearLayout(this)
        form.orientation = LinearLayout.VERTICAL
        form.setPadding(dp(20f), dp(12f), dp(20f), 0)
        val phrase = input(getString(R.string.voice_command_phrase))
        val body = input(getString(R.string.voice_command_text))
        var action = existing?.action ?: ACTIONS[0]
        existing?.let {
            phrase.setText(it.phrase)
            body.setText(it.text)
        }
        form.addView(phrase, rowParams())

        // Vyber akce: svisly seznam, vybrana polozka v accent barve (bez Spinneru).
        val pills = ArrayList<TextView>()
        fun paint() {
            val a = accent
            val onA = if (Theme.luminance(a) > 0.55f) 0xFF111113.toInt() else 0xFFFFFFFF.toInt()
            for ((i, p) in pills.withIndex()) {
                val on = ACTIONS[i] == action
                p.background = if (on) selectedPill(a, dp(12f).toFloat()) else rounded(field, dp(12f).toFloat())
                p.setTextColor(if (on) onA else text)
            }
            body.visibility = if (action == "text") View.VISIBLE else View.GONE
        }
        for (i in ACTIONS.indices) {
            val p = label(getString(ACTION_LABELS[i]), 15f)
            p.setPadding(dp(14f), dp(11f), dp(14f), dp(11f))
            p.setOnClickListener {
                action = ACTIONS[i]
                paint()
            }
            pills.add(p)
            val lp = rowParams()
            lp.topMargin = dp(6f)
            form.addView(p, lp)
        }
        val blp = rowParams()
        blp.topMargin = dp(10f)
        form.addView(body, blp)
        paint()

        val scroll = ScrollView(this)
        scroll.addView(form)
        val dialog = AlertDialog.Builder(this)
            .setTitle(if (existing == null) R.string.voice_command_new else R.string.voice_command_edit)
            .setView(scroll)
            .setPositiveButton(R.string.save) { _, _ ->
                val ok = RustBridge.saveVoiceCommand(
                    existing?.id ?: 0, phrase.text.toString(), action, body.text.toString(),
                )
                if (!ok) Toast.makeText(this, R.string.voice_command_save_failed, Toast.LENGTH_LONG).show()
                refresh()
            }
            .setNegativeButton(R.string.cancel, null)
        if (existing != null) {
            dialog.setNeutralButton(R.string.delete) { _, _ ->
                RustBridge.deleteVoiceCommand(existing.id)
                refresh()
            }
        }
        dialog.show()
    }
}
