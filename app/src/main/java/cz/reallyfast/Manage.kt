package cz.reallyfast

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView

/** Zaklad podobrazovky: nadpis se sipkou zpet + rolovaci obsah. */
abstract class SubScreen : SettingsScreen() {
    protected lateinit var container: LinearLayout

    /** Co ukaze svitici "?" v nadpisu (jen zalozky rozcestniku). */
    protected var onHelp: (() -> Unit)? = null

    /** Obrazovka se prave otevrela (ne obnova po otoceni). */
    private var fresh = true

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        fresh = savedInstanceState == null
    }

    internal fun setUp(titleRes: Int, hub: Hub? = null, tryTyping: Boolean = false) {
        RustBridge.init(this)
        val scroll = TabScroll(this)
        container = LinearLayout(this)
        container.orientation = LinearLayout.VERTICAL
        scroll.addView(container, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        if (hub == null) {
            scroll.fitsSystemWindows = true
            container.setPadding(dp(16f), dp(20f), dp(16f), dp(40f))
            setContentView(scroll)
            title(container, getString(titleRes))
            return
        }
        // Zalozka rozcestniku: stejna hlavicka jako rozcestnik, roluje jen obsah pod ni.
        container.setPadding(dp(16f), 0, dp(16f), dp(24f))
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.fitsSystemWindows = true
        val current = hub.screens.indexOf(javaClass as Class<*>)
        val head = hubHead(root, hub, { if (it != current) leaveTo(hub, it, current, container) }) { onHelp?.invoke() }
        head.start(cameFrom(), cameSince())
        head.show(current)
        scroll.onSide = { head.step(current, it) }
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        val test = if (tryTyping) testField(root) else null
        setContentView(root)
        if (fresh) arrive(root, head, test, container)
        leave = { depart(head, test, container) }
    }

    /** Zpet ze zalozky rozcestniku: vsechno nejdriv odjede. */
    private var leave: (() -> Boolean)? = null

    override fun onBackRequested(): Boolean = leave?.invoke() ?: false

    protected fun input(hint: String, multiLine: Boolean = false): EditText = EditText(this).apply {
        this.hint = hint
        setHintTextColor(dim)
        setTextColor(this@SubScreen.text)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        background = rounded(field, dp(12f).toFloat())
        setPadding(dp(14f), dp(12f), dp(14f), dp(12f))
        inputType = if (multiLine) {
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        } else {
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        }
        if (multiLine) minLines = 3
    }
}

/**
 * Osobni slovnik: prehled naucenych slov, rucni pridani, hledani, mazani, export / import.
 */
class DictionaryActivity : SubScreen() {
    private companion object {
        const val REQ_EXPORT = 1
        const val REQ_IMPORT = 2
        const val MAX_SHOWN = 300
    }

    private lateinit var list: LinearLayout
    private lateinit var search: EditText

   /** Zabrneni po pridani slova (stejny vzor jako pri pridani slova tlacitkem + v liste). */
    private fun vibrateSaved() {
        try {
            val v = deviceVibrator(this) ?: return
            val pattern = longArrayOf(0, 70, 90, 120)
            v.vibrate(android.os.VibrationEffect.createWaveform(pattern, -1))
        } catch (_: Throwable) {
            // bez vibrace
        }
    }

    private var adding = false

    /**
     * Pismena tlacitka Pridat po pridani slova odleti kazde jinam (nahoru na okraj, dolu za obrazovku, doprava) a pak se tlacitko vrati.
     * Pismena leti v preklopne vrstve okna, aby je nic neorezavalo. Smery se opakuji podle poradi pismene.
     */
    private fun playAddedAnimation(add: android.widget.TextView) {
        if (adding) return
        adding = true
        val decor = window.decorView as ViewGroup
        val dloc = IntArray(2)
        decor.getLocationOnScreen(dloc)
        val aloc = IntArray(2)
        add.getLocationOnScreen(aloc)
        val text = add.text.toString()
        val baseX = (aloc[0] - dloc[0] + add.totalPaddingLeft).toFloat()
        val baseY = (aloc[1] - dloc[1] + add.totalPaddingTop).toFloat()
        val dirs = intArrayOf(0, 1, 1, 0, 1, 2) // 0 nahoru, 1 dolu, 2 doprava
        val letters = ArrayList<android.widget.TextView>()
        add.alpha = 0f
        for (i in text.indices) {
            val ch = text.substring(i, i + 1)
            if (ch.isBlank()) continue
            val tv = android.widget.TextView(this)
            tv.text = ch
            tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, add.textSize)
            tv.typeface = add.typeface
            tv.setTextColor(accent)
            tv.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
            val x = (baseX + add.paint.measureText(text, 0, i)).toInt()
            val y = baseY.toInt()
            tv.layout(x, y, x + tv.measuredWidth, y + tv.measuredHeight)
            decor.overlay.add(tv)
            letters.add(tv)
            var dx = 0f
            var dy = 0f
            when (dirs[i % dirs.size]) {
                0 -> dy = -y.toFloat()
                1 -> dy = (decor.height - y + tv.measuredHeight).toFloat()
                else -> dx = (decor.width - x + tv.measuredWidth).toFloat()
            }
            tv.animate().translationX(dx).translationY(dy).setStartDelay(i * 40L).setDuration(560L)
                .setInterpolator(android.view.animation.AccelerateInterpolator(1.4f)).start()
        }
        add.postDelayed({
            for (tv in letters) {
                tv.animate().cancel()
                decor.overlay.remove(tv)
            }
            add.scaleX = 0.6f
            add.scaleY = 0.6f
            add.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(260L)
                .setInterpolator(android.view.animation.OvershootInterpolator(1.6f))
                .withEndAction { adding = false }.start()
        }, 900L)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setUp(R.string.sec_dictionary, TOOLS_HUB)
        onHelp = { showDictionaryHelp() }

        var box = cardBox(container).also { (it.layoutParams as LinearLayout.LayoutParams).topMargin = dp(18f) }
        switchRow(box, R.string.learn_from_typing, "learn_from_typing")
        // Uceni z vlozeneho textu.
        box = cardBox(container).also { (it.layoutParams as LinearLayout.LayoutParams).topMargin = dp(18f) }
        buttonRow(box, getString(R.string.dictionary_learn_text), accent) { askForText() }
        buttonRow(box, getString(R.string.dictionary_cleanup), accent) { suggestCleanup() }

        // Pridani slova
        box = cardBox(container).also { (it.layoutParams as LinearLayout.LayoutParams).topMargin = dp(18f) }
        val addRow = LinearLayout(this)
        addRow.gravity = Gravity.CENTER_VERTICAL
        addRow.setPadding(0, dp(8f), 0, dp(8f))
        val word = input(getString(R.string.dictionary_add_hint))
        word.imeOptions = EditorInfo.IME_ACTION_DONE
        addRow.addView(word, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val add = label(getString(R.string.dictionary_add), 15f, accent)
        add.setPadding(dp(16f), dp(12f), dp(4f), dp(12f))
        val doAdd = {
            val w = word.text.toString().trim()
            if (w.isNotEmpty()) {
                if (RustBridge.addUserWord(w)) {
                    Lantern.jotted(this, w)
                    word.setText("")
                    refresh()
                    vibrateSaved()
                    playAddedAnimation(add)
                } else {
                    notice(R.string.dictionary_add_failed)
                }
            }
        }
        add.setOnClickListener { doAdd() }
        word.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                doAdd()
                true
            } else false
        }
        // Tlacitko Pridat v obalu, aby jiskry a zvetseni mohly prekrocit jeho okraj.
        val addHolder = FrameLayout(this)
        addHolder.clipChildren = false
        addHolder.addView(add, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        addRow.clipChildren = false
        box.clipChildren = false
        addRow.addView(addHolder)
        box.addView(addRow, rowParams())

        // Seznam
        box = section(container, getString(R.string.sec_dictionary))
        search = input(getString(R.string.dictionary_search))
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) = refresh()
        })
        val slp = rowParams()
        slp.topMargin = dp(10f)
        box.addView(search, slp)
        list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        box.addView(list, rowParams())

        // Export / import / smazani
        box = cardBox(container).also { (it.layoutParams as LinearLayout.LayoutParams).topMargin = dp(18f) }
        buttonRow(box, getString(R.string.dictionary_export), accent) {
            val i = Intent(Intent.ACTION_CREATE_DOCUMENT)
            i.addCategory(Intent.CATEGORY_OPENABLE)
            i.type = "application/json"
            i.putExtra(Intent.EXTRA_TITLE, getString(R.string.file_dictionary))
            @Suppress("DEPRECATION") startActivityForResult(i, REQ_EXPORT)
        }
        buttonRow(box, getString(R.string.dictionary_import), accent) {
            val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
            i.addCategory(Intent.CATEGORY_OPENABLE)
            i.type = "*/*"
            @Suppress("DEPRECATION") startActivityForResult(i, REQ_IMPORT)
        }
        buttonRow(box, getString(R.string.dictionary_clear), danger) {
            AlertDialog.Builder(this)
                .setMessage(R.string.dictionary_clear_confirm)
                .setPositiveButton(R.string.delete) { _, _ ->
                    RustBridge.clearUserDictionary()
                    refresh()
                }
                .setNegativeButton(R.string.cancel, null)
                .show()
        }
        refresh()
    }

    /** Nabidne slova, ktera vypadaji jako preklepy; smaze jen ta, ktera uzivatel sam zaskrtne. */
    private fun suggestCleanup() {
        val found = RustBridge.cleanupSuggestions()
        if (found.isEmpty()) {
            notice(R.string.cleanup_nothing)
            return
        }
        val items = Array<CharSequence>(found.size) { getString(R.string.cleanup_item, found[it].first, found[it].second) }
        val checked = BooleanArray(found.size)
        var dialog: AlertDialog? = null
        // Tlacitko Odebrat ukazuje pocet a bez vyberu nejde zmacknout.
        fun paintRemove() {
            val n = checked.count { it }
            val b = dialog?.getButton(AlertDialog.BUTTON_POSITIVE) ?: return
            b.text = getString(R.string.cleanup_remove, n)
            b.isEnabled = n > 0
        }
        dialog = AlertDialog.Builder(this)
            .setTitle(R.string.dictionary_cleanup)
            .setMultiChoiceItems(items, checked) { _, i, on ->
                checked[i] = on
                paintRemove()
            }
            .setPositiveButton(getString(R.string.cleanup_remove, 0)) { _, _ ->
                for (i in found.indices) if (checked[i]) RustBridge.deleteUserWord(found[i].first)
                refresh()
            }
            .setNeutralButton(R.string.cleanup_all, null)
            .setNegativeButton(R.string.cancel, null)
            .create()
        dialog.show()
        paintRemove()
        // Oznacit vse nesmi okno zavrit.
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
            for (i in checked.indices) {
                checked[i] = true
                dialog.listView.setItemChecked(i, true)
            }
            paintRemove()
        }
    }

    /** Okno s textovym polem: z vlozeneho textu se klavesnice nauci slova. Text se nikam neuklada. */
    private fun askForText() {
        val field = EditText(this)
        field.hint = getString(R.string.learn_text_hint)
        field.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        field.gravity = Gravity.TOP or Gravity.START
        field.minLines = 6
        field.maxLines = 12
        val frame = FrameLayout(this)
        frame.setPadding(dp(20f), dp(8f), dp(20f), 0)
        frame.addView(field)
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.dictionary_learn_text)
            .setMessage(R.string.learn_text_info)
            .setView(frame)
            .setPositiveButton(R.string.learn_text_go) { _, _ ->
                val text = field.text.toString().take(MAX_LEARN_CHARS)
                if (text.isNotBlank()) {
                    val (total, new) = RustBridge.learnText(text)
                    notice(if (total > 0) getString(R.string.learn_text_done, total, new) else getString(R.string.learn_text_nothing))
                    refresh()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .create()
        // Okno ukazane omylem zavrene klepnutim vedle by zahodilo vlozeny text.
        dialog.setCanceledOnTouchOutside(false)
        dialog.show()
    }

    private fun refresh() {
        list.removeAllViews()
        val all = RustBridge.userWords()
        val q = search.text.toString().trim().lowercase()
        val shown = if (q.isEmpty()) all else all.filter { it.word.lowercase().contains(q) }
        val head = label(
            if (all.isEmpty()) getString(R.string.dictionary_empty) else getString(R.string.dictionary_count, all.size),
            14f, dim,
        )
        head.setPadding(0, dp(12f), 0, dp(6f))
        list.addView(head, rowParams())
        for (w in shown.take(MAX_SHOWN)) {
            val row = LinearLayout(this)
            row.gravity = Gravity.CENTER_VERTICAL
            row.addView(label(w.word, 16f), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(label("${w.count}×", 13f, dim))
            val del = IconView(this, IconView.CLOSE)
            del.color = dim
            del.contentDescription = getString(R.string.delete)
            del.setOnClickListener {
                RustBridge.deleteUserWord(w.word)
                refresh()
            }
            row.addView(del, LinearLayout.LayoutParams(dp(44f), dp(44f)))
            list.addView(row, rowParams())
        }
        if (shown.size > MAX_SHOWN) {
            list.addView(label(getString(R.string.dictionary_show_more, MAX_SHOWN), 13f, dim).also { it.setPadding(0, dp(6f), 0, dp(10f)) }, rowParams())
        }
    }

    @Suppress("DEPRECATION") // bez AndroidX neni jina cesta k vysledku aktivity
    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) return
        try {
            when (requestCode) {
                REQ_EXPORT -> {
                    contentResolver.openOutputStream(uri, "wt")!!.use {
                        it.write(RustBridge.exportUserDictionary().toByteArray(Charsets.UTF_8))
                    }
                    notice(R.string.dictionary_exported)
                }
                REQ_IMPORT -> {
                    // Stejny strop jako u zalohy: omylem vybrany velky soubor nesmi zamrznout obrazovku.
                    val json = contentResolver.openInputStream(uri)?.use { input ->
                        val bytes = input.readUpTo(MAX_IMPORT_BYTES + 1)
                        if (bytes.size > MAX_IMPORT_BYTES) "" else bytes.toString(Charsets.UTF_8)
                    } ?: ""
                    val n = RustBridge.importUserDictionary(json)
                    val msg = if (n >= 0) getString(R.string.dictionary_imported, n) else getString(R.string.dictionary_import_failed)
                    notice(msg)
                    refresh()
                }
            }
        } catch (_: Throwable) {
            notice(R.string.dictionary_import_failed)
        }
    }
}

private const val FACES_IN_ROW = 5
/** Nejdelsi text pro uceni najednou. */
private const val MAX_LEARN_CHARS = 200_000

/** Nejvetsi importovany soubor slovniku. */
private const val MAX_IMPORT_BYTES = 15 * 1024 * 1024

/** Obrazky makra na vyber (poradi = index v `macro_faces` i v KeyboardView.faceBitmaps). */
object MacroFaces {
    val IMAGES = intArrayOf(
        R.drawable.face_clover, R.drawable.face_heart, R.drawable.face_diamond, R.drawable.face_spade,
        R.drawable.face_club, R.drawable.face_snow, R.drawable.face_gem, R.drawable.face_skull,
        R.drawable.face_skeptical, R.drawable.face_coco, R.drawable.face_wink, R.drawable.face_smug, R.drawable.face_fuu,
        R.drawable.face_facepalm, R.drawable.face_youdontsay,
    )

    /** Pocet obrazku; musi sedet s MACRO_FACES v settings.rs. */
    val COUNT = IMAGES.size
}

/**
 * Makra: vlastni textove bloky. Vkladaji se tlacitkem maker (s maskotem) na klavesnici,
 * nebo napsanim zkratky a mezery.
 */
class MacrosActivity : SubScreen() {
    private lateinit var list: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setUp(R.string.macros, TOOLS_HUB)
        container.addView(label(getString(R.string.macros_hint), 14f, dim).also { it.setPadding(dp(4f), dp(10f), dp(4f), 0) }, rowParams())

        val box = cardBox(container).also { (it.layoutParams as LinearLayout.LayoutParams).topMargin = dp(18f) }
        // Nove makro: text probehne vlnou zleva doprava a pak se otevre editor.
        val newMacro = WaveTextView(this, "+  " + getString(R.string.macro_new), accent, 15f)
        newMacro.background = rounded(field, dp(12f).toFloat())
        newMacro.setOnClickListener { newMacro.play { edit(null) } }
        val nlp = rowParams()
        nlp.topMargin = dp(5f)
        nlp.bottomMargin = dp(5f)
        box.addView(newMacro, nlp)

        choiceRow(box, R.string.macro_key_label, "macro_key", listOf("left", "right"), listOf(getString(R.string.key_place_left), getString(R.string.key_place_right)))
        hintText(box, getString(R.string.bottom_row_hint))

        list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        container.addView(list, rowParams())
        refresh()
        onHelp = { showHelp() }
    }

    private fun showHelp() {
        val view = MacroTutorialView(this, getString(R.string.macro_help_intro), MacroTutorialColors(bg, card, field, text, dim, accent))
        val holder = LinearLayout(this)
        holder.orientation = LinearLayout.VERTICAL
        holder.setPadding(dp(8f), dp(8f), dp(8f), 0)
        holder.addView(view, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        // Druha stranka je kopie skutecneho okna noveho makra.
        val form = macroFormDemo()
        holder.addView(form, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        // Treti stranka: pouziti makra na klavesnici.
        val use = macroUseDemo()
        holder.addView(use, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.macro_help_title)
            .setView(ScrollView(this).apply { addView(holder) })
            .setPositiveButton(R.string.macro_help_next, null)
            .setNeutralButton(R.string.macro_help_replay, null)
            .setNegativeButton(R.string.macro_help_close, null)
            .show()
        val next = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
        val blink = TutorialBlink(next, accent)
        var current = 0
        view.onFinished = { if (current == 0) blink.start() }
        form.onFinished = { if (current == 1) blink.start() }
        use.onFinished = { if (current == 2) blink.start() }
        dialog.setOnDismissListener {
            blink.stop()
            form.stop()
        }
        fun show(page: Int) {
            blink.stop()
            current = page
            view.visibility = if (page == 0) View.VISIBLE else View.GONE
            use.visibility = if (page == 2) View.VISIBLE else View.GONE
            use.page = if (page == 2) 1 else 0
            form.visibility = if (page == 1) View.VISIBLE else View.GONE
            if (page == 1) form.restart() else form.stop()
            if (page == 0) view.restart()
            dialog.setTitle(getString(R.string.macro_help_title) + " " + (page + 1) + "/" + MacroTutorialView.PAGES)
            next.setText(if (page < MacroTutorialView.PAGES - 1) R.string.macro_help_next else R.string.macro_help_finish)
        }
        show(0)
        // Pokracovat jde na dalsi stranku (na posledni navod zavre), Znovu prehraje aktualni; zadne z nich okno samo nezavre.
        next.setOnClickListener {
            if (current < MacroTutorialView.PAGES - 1) show(current + 1) else dialog.dismiss()
        }
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
            blink.stop()
            when (current) {
                0 -> view.restart()
                1 -> form.restart()
                else -> use.restart()
            }
        }
    }

    private fun refresh() {
        list.removeAllViews()
        val macros = RustBridge.macros()
        if (macros.isEmpty()) {
            list.addView(label(getString(R.string.macros_empty), 14f, dim).also { it.setPadding(dp(6f), dp(18f), 0, 0) }, rowParams())
            return
        }
        for (m in macros) {
            val item = LinearLayout(this)
            item.orientation = LinearLayout.VERTICAL
            item.background = rounded(card, dp(16f).toFloat())
            item.setPadding(dp(16f), dp(12f), dp(16f), dp(12f))
            val head = LinearLayout(this)
            head.gravity = Gravity.CENTER_VERTICAL
            // Obrazek makra pred nazvem (stejny, ktery se ukaze na klavese).
            val face = RustBridge.settings.macroFaces.get(m.id.toInt(), 0).coerceIn(0, MacroFaces.COUNT - 1)
            val img = android.widget.ImageView(this)
            img.setImageResource(MacroFaces.IMAGES[face])
            img.scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            head.addView(img, LinearLayout.LayoutParams(dp(34f), dp(34f)).also { it.rightMargin = dp(10f) })
            head.addView(label(m.name, 16f), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (m.shortcut.isNotEmpty()) {
                val chip = label(m.shortcut, 13f, accent)
                chip.background = rounded(field, dp(8f).toFloat())
                chip.setPadding(dp(8f), dp(3f), dp(8f), dp(3f))
                head.addView(chip)
            }
            item.addView(head, rowParams())
            // Text makra a vpravo, pod prikazem, jeho klavesa (nebo krizek).
            val below = LinearLayout(this)
            below.gravity = Gravity.CENTER_VERTICAL
            below.setPadding(0, dp(6f), 0, 0)
            val body = label(m.text, 14f, dim)
            body.maxLines = 2
            body.ellipsize = TextUtils.TruncateAt.END
            below.addView(body, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            below.addView(keyBadge(keysOfMacro(m.id)), LinearLayout.LayoutParams(dp(40f), dp(40f)).also { it.leftMargin = dp(12f) })
            item.addView(below, rowParams())
            item.setOnClickListener { edit(m) }
            val lp = rowParams()
            lp.topMargin = dp(10f)
            list.addView(item, lp)
        }
    }

    /** Klavesy (puvodni znak pozice), na kterych makro `id` lezi. */
    private fun keysOfMacro(id: Long): List<String> {
        val o = RustBridge.settings.json.optJSONObject("key_macros_hold") ?: return emptyList()
        return o.keys().asSequence().filter { o.optLong(it) == id }.map { holdSrc(it) }.distinct().sorted().toList()
    }

    /** Znak, ktery je na klavese videt (muze byt premapovany). */
    private fun keyName(src: String): String {
        val map = RustBridge.settings.json.optJSONObject("key_map")
        return (map?.optString(src)?.ifEmpty { null } ?: src).uppercase()
    }

    /** Nabidka klaves: zadna, pismena a cisla; u obsazenych je videt, ktere makro tam je. */
    private fun pickKey(id: Long, done: (String?) -> Unit) {
        val keys = ('a'..'z').map { it.toString() } + ('0'..'9').map { it.toString() }
        val macros = RustBridge.macros()
        val names = ArrayList<String>()
        names.add(getString(R.string.macro_button_none))
        for (k in keys) {
            val others = holdMacrosOf(k.codePointAt(0), macros).filter { it.macro.id != id }
            names.add(if (others.isEmpty()) keyName(k) else "${keyName(k)}  (${others.joinToString(", ") { it.macro.name }})")
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.macro_button_title)
            .setItems(names.toTypedArray()) { _, which -> done(if (which == 0) null else keys[which - 1]) }
            .show()
    }

    /** Makro `id` bude jen na klavese `src` (null = na zadne): na dalsim volnem miste, u plne klavesy si uzivatel vybere. */
    private fun assignKey(id: Long, src: String?) {
        if (src == null) {
            val j = RustBridge.settings.edit()
            dropHold(j) { _, on -> on == id }
            RustBridge.setSettings(j)
            refresh()
            return
        }
        if (src in keysOfMacro(id)) return
        val m = RustBridge.macros().firstOrNull { it.id == id } ?: return
        placeMacro(src, keyName(src), holdAltsOf(src), m, before = { j -> dropHold(j) { _, on -> on == id } }, done = { refresh() })
    }

    /** Klavesa makra: znak v obrysu akcentu, bez klavesy seda s krizkem. */
    private fun keyBadge(keys: List<String>): android.widget.TextView {
        val v = label("", 18f)
        v.gravity = Gravity.CENTER
        v.typeface = android.graphics.Typeface.DEFAULT_BOLD
        paintBadge(v, keys)
        return v
    }

    private fun paintBadge(v: android.widget.TextView, keys: List<String>) {
        val first = keys.firstOrNull()
        v.text = when {
            first == null -> "\u2715"
            keys.size == 1 -> keyName(first)
            else -> keyName(first) + "+" + (keys.size - 1)
        }
        v.setTextColor(if (first == null) dim else text)
        v.background = rounded(field, dp(10f).toFloat()).apply { setStroke(dp(1.5f), if (first == null) dim else accent) }
        v.contentDescription = if (first == null) getString(R.string.macro_button_none)
        else getString(R.string.macro_button_on, keys.joinToString(", ") { keyName(it) })
    }

    private fun edit(existing: RustBridge.Macro?) {
        val form = LinearLayout(this)
        form.orientation = LinearLayout.VERTICAL
        form.setPadding(dp(20f), dp(12f), dp(20f), 0)
        val name = input(getString(R.string.macro_name))
        val body = input(getString(R.string.macro_text), multiLine = true)
        val shortcut = input(getString(R.string.macro_shortcut))
        existing?.let {
            name.setText(it.name)
            body.setText(it.text)
            shortcut.setText(it.shortcut)
        }
        for ((i, v) in listOf(name, body, shortcut).withIndex()) {
            val lp = rowParams()
            if (i > 0) lp.topMargin = dp(10f)
            form.addView(v, lp)
        }
        // Klavesa makra (pod zkratkou): na podrzeni vlozi makro; nemusi byt zadna.
        val assigned = existing?.let { keysOfMacro(it.id) } ?: emptyList()
        var chosen = assigned.firstOrNull()
        var keyChanged = false
        val keyRow = LinearLayout(this)
        keyRow.gravity = Gravity.CENTER_VERTICAL
        keyRow.setPadding(0, dp(10f), 0, 0)
        val about = LinearLayout(this)
        about.orientation = LinearLayout.VERTICAL
        about.addView(label(getString(R.string.macro_button_title), 14f))
        about.addView(label(getString(R.string.macro_button_hint), 12f, dim))
        keyRow.addView(about, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val keyFace = keyBadge(if (keyChanged) listOfNotNull(chosen) else assigned)
        keyFace.setOnClickListener {
            pickKey(existing?.id ?: 0L) { picked ->
                chosen = picked
                keyChanged = true
                paintBadge(keyFace, listOfNotNull(picked))
            }
        }
        keyRow.addView(keyFace, LinearLayout.LayoutParams(dp(52f), dp(52f)).also { it.leftMargin = dp(12f) })
        form.addView(keyRow, rowParams())
        // Obrazek makra (pod klavesou): ukaze se na klavese, kam makro prirazime; u noveho makra je predvybrany nahodny.
        form.addView(label(getString(R.string.key_macro_face_title), 13f, dim).also { it.setPadding(0, dp(14f), 0, dp(6f)) }, rowParams())
        var face = if (existing != null) RustBridge.settings.macroFaces.get(existing.id.toInt(), 0).coerceIn(0, MacroFaces.COUNT - 1)
        else kotlin.random.Random.nextInt(MacroFaces.COUNT)
        val faceRow = LinearLayout(this)
        faceRow.orientation = LinearLayout.VERTICAL
        var faceLine = LinearLayout(this)
        val faceViews = ArrayList<android.widget.ImageView>()
        fun paintFaces() {
            for ((i, v) in faceViews.withIndex()) {
                v.background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = dp(10f).toFloat()
                    setColor(0)
                    setStroke(dp(if (i == face) 3f else 1f), if (i == face) accent else 0x33FFFFFF)
                }
            }
        }
        for ((i, res) in MacroFaces.IMAGES.withIndex()) {
            val img = android.widget.ImageView(this)
            img.setImageResource(res)
            img.scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            img.setPadding(dp(4f), dp(4f), dp(4f), dp(4f))
            img.contentDescription = getString(R.string.key_macro_face_n, i + 1)
            img.setOnClickListener {
                face = i
                paintFaces()
            }
            faceViews.add(img)
            if (i % FACES_IN_ROW == 0) {
                faceLine = LinearLayout(this)
                faceRow.addView(faceLine, rowParams().also { if (i > 0) it.topMargin = dp(6f) })
            }
            val lp = LinearLayout.LayoutParams(0, dp(52f), 1f)
            if (i % FACES_IN_ROW > 0) lp.leftMargin = dp(6f)
            faceLine.addView(img, lp)
        }
        // Posledni rada se doplni prazdnymi misty, at maji obrazky stejnou sirku.
        val used = faceViews.size % FACES_IN_ROW
        repeat(if (used == 0) 0 else FACES_IN_ROW - used) {
            faceLine.addView(View(this), LinearLayout.LayoutParams(0, dp(52f), 1f).also { it.leftMargin = dp(6f) })
        }
        paintFaces()
        form.addView(faceRow, rowParams())
        val dialog = AlertDialog.Builder(this)
            .setTitle(if (existing == null) R.string.macro_new else R.string.macro_edit)
            .setView(ScrollView(this).apply { addView(form) })
            .setPositiveButton(R.string.save, null)
            .setNegativeButton(R.string.cancel, null)
        if (existing != null) {
            dialog.setNeutralButton(R.string.delete) { _, _ ->
                AlertDialog.Builder(this)
                    .setMessage(R.string.macro_delete_confirm)
                    .setPositiveButton(R.string.delete) { _, _ ->
                        RustBridge.deleteMacro(existing.id)
                        refresh()
                    }
                    .setNegativeButton(R.string.cancel, null)
                    .show()
            }
        }
        // Pri neuspechu zustane dialog otevreny a napsany text se neztrati.
        dialog.showChecked(secure = false) { shown ->
            // Jadro vrati id ulozeneho makra (0 = neulozeno), obrazek se priradi primo jemu.
            val id = RustBridge.saveMacro(
                existing?.id ?: 0, name.text.toString(), body.text.toString(), shortcut.text.toString(),
            )
            if (id <= 0) {
                notice(R.string.macro_save_failed, long = true)
            } else {
                RustBridge.setMacroFace(id, face)
                shown.dismiss()
                refresh()
                if (keyChanged) assignKey(id, chosen)
            }
        }
    }
}
