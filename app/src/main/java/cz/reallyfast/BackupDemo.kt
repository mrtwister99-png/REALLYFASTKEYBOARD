package cz.reallyfast

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.SystemClock
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView

// Ukazky v Zaloze a obnoveni ("?"): I. ulozeni, II. nahrani, III. kod od kamarada. Napodobene obrazovky a bod, ktery
// po nich klepe. Cely prubeh se sklada predem do snimku, kresleni nealokuje.

private const val MOVE_MS = 700L
private const val PULSE_MS = 450L
private const val STAGE_DP = 330f
private const val LOOP_PAUSE_MS = 700L
private const val CHAR_MS = 22L

private const val TITLE = 0
private const val NOTE = 1
private const val BUTTON = 2
private const val FIELD = 3
private const val SCRIM = 4
private const val CARD = 5
private const val CHECK = 6
private const val SQUARE = 7
private const val EYE = 8
private const val CENTER = 9

/** Prvek napodobene obrazovky: vodorovne v podilu sirky, svisle v dp. */
private class Item(val type: Int, val left: Float, val top: Float, val right: Float, val height: Float, val text: String, val on: Boolean)

/** Jeden snimek: obrazovka, kam bod dojede, jak dlouho snimek trva a zda na konci cesty klepne nebo drzi. */
private class Frame(
    val items: Array<Item>,
    val x: Float,
    val y: Float,
    val duration: Long,
    val tap: Boolean,
    val held: Boolean,
    val caption: Int,
)

/** Skladani obrazovky; `copy` vyjde z jine (napr. dialog nad obrazovkou). */
private class Screen(private val items: ArrayList<Item> = ArrayList()) {
    fun add(type: Int, left: Float, top: Float, right: Float, height: Float, text: String = "", on: Boolean = false): Screen {
        items.add(Item(type, left, top, right, height, text, on))
        return this
    }

    fun title(text: String, top: Float = 14f) = add(TITLE, 0.05f, top, 0.95f, 24f, text)
    fun note(text: String, top: Float, left: Float = 0.08f) = add(NOTE, left, top, 0.92f, 18f, text)
    fun button(text: String, top: Float, on: Boolean = false, left: Float = 0.1f, right: Float = 0.9f) = add(BUTTON, left, top, right, 34f, text, on)
    fun field(text: String, top: Float, on: Boolean = false, right: Float = 0.9f) = add(FIELD, 0.1f, top, right, 34f, text, on)
    fun dialog(top: Float, bottom: Float, title: String) =
        add(SCRIM, 0f, 0f, 1f, STAGE_DP).add(CARD, 0.05f, top, 0.95f, bottom - top).add(TITLE, 0.1f, top + 12f, 0.9f, 24f, title)

    fun copy() = Screen(ArrayList(items))
    fun build(): Array<Item> = items.toTypedArray()
}

private class Script {
    val frames = ArrayList<Frame>()
    private var x = 0.5f
    private var y = 165f
    var caption = 0

    /** Obrazovka stoji, bod se nehybe. */
    fun show(screen: Screen, ms: Long, held: Boolean = false) {
        frames.add(Frame(screen.build(), x, y, ms, false, held, caption))
    }

    /** Bod dojede na cil a klepne; `after` je cas na prohlednuti po klepnuti. */
    fun tap(screen: Screen, x: Float, y: Float, after: Long = 500L) {
        this.x = x
        this.y = y
        frames.add(Frame(screen.build(), x, y, MOVE_MS + after, true, false, caption))
    }

    /** Psani po castech: `screen` dostane pocet napsanych znaku. */
    fun type(length: Int, step: Int, screen: (Int) -> Screen) {
        var n = 0
        while (n < length) {
            n = minOf(length, n + step)
            show(screen(n), 150L)
        }
        show(screen(length), 350L)
    }
}

@SuppressLint("ViewConstructor")
private class BackupDemoView(context: Context, private val colors: MacroTutorialColors) : View(context) {
    private val d = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val bold = Typeface.DEFAULT_BOLD
    private val onAccent = if (Theme.luminance(colors.accent) > 0.55f) 0xFF111113.toInt() else 0xFFFFFFFF.toInt()
    private var frames: List<Frame> = emptyList()
    private var total = 0L
    private var startAt = 0L
    private var caption = 0
    private var finished = false
    var onCaption: ((Int) -> Unit)? = null
    var onFinished: (() -> Unit)? = null

    fun play(list: List<Frame>) {
        frames = list
        total = list.sumOf { it.duration }
        restart()
    }

    fun restart() {
        finished = false
        rewind()
    }

    /** Dalsi kolo opakovani: od zacatku, ale uz bez noveho ohlaseni konce. */
    private fun rewind() {
        startAt = SystemClock.uptimeMillis()
        caption = -1
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), (STAGE_DP * d).toInt())
    }

    private fun box(canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float, color: Int, radius: Float) {
        rect.set(left, top, right, bottom)
        paint.style = Paint.Style.FILL
        paint.color = color
        canvas.drawRoundRect(rect, radius * d, radius * d, paint)
    }

    private fun ring(canvas: Canvas, color: Int, radius: Float, stroke: Float) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = stroke * d
        paint.color = color
        canvas.drawRoundRect(rect, radius * d, radius * d, paint)
    }

    /** Text na stred vysky `mid`; kdyz se do `max` nevejde, zmensi se. */
    private fun line(canvas: Canvas, s: String, x: Float, mid: Float, size: Float, color: Int, max: Float, center: Boolean) {
        paint.style = Paint.Style.FILL
        paint.textSize = size * d
        val wide = paint.measureText(s)
        if (wide > max && wide > 0f) paint.textSize = size * d * max / wide
        paint.color = color
        paint.textAlign = if (center) Paint.Align.CENTER else Paint.Align.LEFT
        canvas.drawText(s, x, mid - (paint.ascent() + paint.descent()) / 2f, paint)
        paint.textAlign = Paint.Align.LEFT
    }

    private fun draw(canvas: Canvas, item: Item) {
        val w = width.toFloat()
        val l = item.left * w
        val r = item.right * w
        val t = item.top * d
        val b = t + item.height * d
        val mid = (t + b) / 2f
        val cx = (l + r) / 2f
        paint.typeface = Typeface.DEFAULT
        when (item.type) {
            TITLE -> {
                paint.typeface = bold
                line(canvas, item.text, l, mid, 15f, colors.text, r - l, false)
            }
            NOTE -> line(canvas, item.text, l, mid, 12f, colors.dim, r - l, false)
            CENTER -> line(canvas, item.text, cx, mid, 14f, colors.text, r - l, true)
            BUTTON -> {
                box(canvas, l, t, r, b, if (item.on) colors.accent else colors.field, 10f)
                line(canvas, item.text, cx, mid, 13f, if (item.on) onAccent else colors.text, r - l - 12f * d, true)
            }
            FIELD -> {
                box(canvas, l, t, r, b, colors.field, 10f)
                if (item.on) ring(canvas, colors.accent, 10f, 1.5f)
                line(canvas, item.text, l + 10f * d, mid, 13f, colors.text, r - l - 20f * d, false)
            }
            SCRIM -> box(canvas, 0f, 0f, w, STAGE_DP * d, 0xAA000000.toInt(), 14f)
            CARD -> box(canvas, l, t, r, b, colors.card, 18f)
            CHECK -> {
                rect.set(cx - 7f * d, mid - 7f * d, cx + 7f * d, mid + 7f * d)
                ring(canvas, if (item.on) colors.accent else colors.dim, 3f, 1.5f)
                if (item.on) line(canvas, "✓", cx, mid, 13f, colors.accent, 14f * d, true)
            }
            SQUARE -> {
                val half = item.height * d / 2f
                box(canvas, cx - half, t, cx + half, b, colors.field, 8f)
                ring(canvas, if (item.on) colors.accent else colors.dim, 8f, if (item.on) 2f else 1f)
                paint.typeface = bold
                line(canvas, item.text, cx, mid, 14f, if (item.on) colors.accent else colors.text, half * 2f, true)
            }
            EYE -> line(canvas, "👁", cx, mid, 17f, colors.text, r - l, true)
        }
    }

    override fun onDraw(canvas: Canvas) {
        if (frames.isEmpty()) return
        val elapsed = SystemClock.uptimeMillis() - startAt
        val t = elapsed.coerceAtMost(total)
        var i = 0
        var from = 0L
        while (i < frames.size - 1 && t >= from + frames[i].duration) {
            from += frames[i].duration
            i++
        }
        val frame = frames[i]
        box(canvas, 0f, 0f, width.toFloat(), STAGE_DP * d, colors.bg, 14f)
        for (k in frame.items.indices) draw(canvas, frame.items[k])

        val since = t - from
        val px = if (i > 0) frames[i - 1].x else frame.x
        val py = if (i > 0) frames[i - 1].y else frame.y
        val q = (since.toFloat() / MOVE_MS).coerceIn(0f, 1f)
        val ease = q * q * (3f - 2f * q)
        val after = since - MOVE_MS
        val pulse = if (frame.tap && after >= 0L && after < PULSE_MS) after.toFloat() / PULSE_MS else 0f
        drawFinger(
            canvas, paint, (px + (frame.x - px) * ease) * width, (py + (frame.y - py) * ease) * d, d, colors.accent,
            frame.held, pulse,
        )

        if (frame.caption != caption) {
            caption = frame.caption
            val c = caption
            post { onCaption?.invoke(c) }
        }
        if (t >= total && !finished) {
            finished = true
            post { onFinished?.invoke() }
        }
        if (elapsed >= total + LOOP_PAUSE_MS) rewind() else postInvalidateOnAnimation()
    }
}

// ---------------------------------------------------------------------------------------------- napodobene obrazovky

private fun BackupActivity.backupScreen(code: String = "") = Screen()
    .title(getString(R.string.backup_open))
    .button(getString(R.string.backup_export), 52f)
    .button(getString(R.string.backup_import), 96f)
    .title(getString(R.string.share_code_title), 160f)
    .field(code.ifEmpty { getString(R.string.share_code_hint) }, 196f)
    .button(getString(R.string.share_code_apply), 240f)

private fun masked(n: Int) = "•".repeat(n)

private const val DEMO_PASSWORD = "hesloHESLO.123"
private const val DEMO_CODE = "FAZT1-eJyrVkpLLClVslIqzs9NBQA"

/** I.: ulozeni s heslem, vse, slova, misto ulozeni. */
private fun BackupActivity.exportScript(): List<Frame> {
    val s = Script()
    val base = backupScreen()
    val pick = getString(R.string.backup_export)
    s.caption = R.string.backup_help_cap_save
    s.show(base, 700L)
    s.tap(base.copy(), 0.5f, 69f)

    s.caption = R.string.backup_help_cap_password_yes
    val protect = base.copy().dialog(80f, 240f, getString(R.string.backup_protection))
        .button(getString(R.string.backup_with_password), 130f)
        .button(getString(R.string.backup_without_password), 176f)
    s.show(protect, 500L)
    s.tap(protect, 0.5f, 147f)

    s.caption = R.string.backup_help_cap_all
    val scope = base.copy().dialog(80f, 240f, getString(R.string.backup_choose))
        .button(getString(R.string.backup_scope_all), 130f)
        .button(getString(R.string.backup_scope_some), 176f)
    s.show(scope, 500L)
    s.tap(scope, 0.5f, 147f)

    s.caption = R.string.backup_help_cap_type
    val length = DEMO_PASSWORD.length
    fun pw(a: String, b: String, active: Int): Screen = base.copy()
        .dialog(40f, 290f, getString(R.string.backup_seal_title))
        .note(getString(R.string.backup_password), 80f, 0.1f)
        .field(a, 100f, active == 1, 0.78f)
        .add(EYE, 0.8f, 100f, 0.9f, 34f)
        .note(getString(R.string.backup_password2), 148f, 0.1f)
        .field(b, 168f, active == 2, 0.78f)
        .add(EYE, 0.8f, 168f, 0.9f, 34f)
        .button(getString(R.string.backup_seal_yes), 232f)
    s.show(pw("", "", 0), 500L)
    s.tap(pw("", "", 0), 0.4f, 117f, 200L)
    s.type(length, 2) { pw(masked(it), "", 1) }
    s.tap(pw(masked(length), "", 1), 0.4f, 185f, 200L)
    s.type(length, 2) { pw(masked(length), masked(it), 2) }
    s.caption = R.string.backup_help_cap_eye
    val hidden = pw(masked(length), masked(length), 0)
    s.tap(hidden, 0.85f, 117f, 0L)
    s.show(pw(DEMO_PASSWORD, masked(length), 0), 1400L, held = true)
    s.tap(hidden, 0.85f, 185f, 0L)
    s.show(pw(masked(length), DEMO_PASSWORD, 0), 1400L, held = true)
    s.show(hidden, 300L)
    s.tap(hidden, 0.5f, 249f)

    s.caption = R.string.backup_help_cap_words
    val words = getString(R.string.backup_help_words).split(',')
    val list = base.copy().dialog(20f, 310f, getString(R.string.words_title))
    for ((i, word) in words.withIndex()) {
        val left = if (i < 6) 0.12f else 0.55f
        list.add(NOTE, left, 62f + (i % 6) * 30f, left + 0.35f, 22f, "${i + 1}.  $word")
    }
    list.button(getString(R.string.words_written), 262f)
    s.show(list, 3500L)
    s.tap(list, 0.5f, 279f)

    s.caption = R.string.backup_help_cap_check
    val asked = intArrayOf(1, 4, 10)
    fun check(filled: Int): Screen {
        val screen = base.copy().dialog(40f, 290f, getString(R.string.words_check))
        for ((n, index) in asked.withIndex()) {
            val value = if (n < filled) words.getOrElse(index) { "" } else getString(R.string.words_number, index + 1)
            screen.field(value, 90f + n * 46f, n == filled - 1)
        }
        return screen.button(getString(R.string.backup_continue), 240f)
    }
    s.show(check(0), 400L)
    for (n in asked.indices) {
        s.tap(check(n), 0.4f, 107f + n * 46f, 250L)
        s.show(check(n + 1), 450L)
    }
    s.tap(check(3), 0.5f, 257f)

    s.caption = R.string.backup_help_cap_place
    val places = Screen()
        .title(getString(R.string.backup_help_place))
        .button(getString(R.string.voice_help_downloads), 60f)
        .button(getString(R.string.backup_help_documents), 104f)
    s.show(places, 600L)
    s.tap(places, 0.5f, 77f)
    val folder = Screen()
        .title(getString(R.string.voice_help_downloads))
        .field(getString(R.string.file_backup), 60f)
        .button(pick, 112f, on = true)
    s.show(folder, 500L)
    s.tap(folder, 0.5f, 129f)

    s.caption = R.string.backup_help_cap_done
    val done = base.copy().dialog(100f, 230f, getString(R.string.backup_exported))
        .button(getString(R.string.notice_ok), 170f, left = 0.55f)
    s.show(done, 900L)
    s.tap(done, 0.725f, 187f)
    s.show(base, 800L)
    return s.frames
}

/** II.: nahrani souboru s heslem, zadny profil se neponechava. */
private fun BackupActivity.importScript(): List<Frame> {
    val s = Script()
    val base = backupScreen()
    s.caption = R.string.backup_help_cap_load
    s.show(base, 700L)
    s.tap(base, 0.5f, 113f)

    s.caption = R.string.backup_help_cap_file
    val files = Screen()
        .title(getString(R.string.voice_help_downloads))
        .button("IMG_2041.jpg", 60f)
        .button(getString(R.string.file_backup), 104f)
        .button("faktura.pdf", 148f)
    s.show(files, 600L)
    s.tap(files, 0.5f, 121f)

    s.caption = R.string.backup_help_cap_unlock
    val length = DEMO_PASSWORD.length
    fun unlock(value: String, active: Boolean): Screen = base.copy()
        .dialog(80f, 240f, getString(R.string.backup_unlock_title))
        .field(value, 126f, active, 0.78f)
        .add(EYE, 0.8f, 126f, 0.9f, 34f)
        .button(getString(R.string.backup_unlock), 184f)
    s.show(unlock("", false), 400L)
    s.tap(unlock("", false), 0.4f, 143f, 200L)
    s.type(length, 2) { unlock(masked(it), true) }
    s.tap(unlock(masked(length), false), 0.5f, 201f)

    s.caption = R.string.backup_help_cap_profiles
    val profiles = base.copy().dialog(20f, 310f, getString(R.string.profiles_title))
        .note(getString(R.string.backup_help_mine), 62f, 0.1f)
    for (i in 0 until 5) {
        val left = 0.1f + i * 0.16f
        profiles.add(SQUARE, left, 84f, left + 0.16f, 30f, "${i + 1}")
        profiles.add(CHECK, left, 120f, left + 0.16f, 20f)
    }
    profiles.note(getString(R.string.backup_help_theirs), 158f, 0.1f)
    for (i in 0 until 5) {
        val left = 0.1f + i * 0.16f
        profiles.add(SQUARE, left, 180f, left + 0.16f, 30f, "${i + 1}", on = i == 0)
    }
    profiles.note(getString(R.string.backup_help_nothing_kept), 228f, 0.1f)
        .button(getString(R.string.backup_continue), 260f)
    s.show(profiles, 2600L)
    s.tap(profiles, 0.5f, 277f)

    s.caption = R.string.backup_help_cap_preview
    val preview = base.copy().dialog(60f, 270f, getString(R.string.preview_title))
        .note(getString(R.string.preview_settings), 106f, 0.1f)
        .note(getString(R.string.preview_macros, 2), 130f, 0.1f)
        .note(getString(R.string.preview_words, 148), 154f, 0.1f)
        .button(getString(R.string.backup_restore), 214f)
    s.show(preview, 1600L)
    s.tap(preview, 0.5f, 231f)

    s.caption = R.string.backup_help_cap_loaded
    val loaded = base.copy().dialog(100f, 230f, getString(R.string.backup_loaded))
        .button(getString(R.string.backup_undo), 170f, left = 0.1f, right = 0.48f)
        .button(getString(R.string.notice_ok), 170f, left = 0.55f)
    s.show(loaded, 900L)
    s.tap(loaded, 0.725f, 187f)
    s.show(base, 800L)
    return s.frames
}

/** III.: z nastaveni do zalohy, vlozit kod, vybrat profil. */
private fun BackupActivity.codeScript(): List<Frame> {
    val s = Script()
    val home = Screen().title(getString(R.string.app_name))
    val rows = intArrayOf(R.string.appearance_open, R.string.swipe_open, R.string.macros_open, R.string.voice_open, R.string.typing_open, R.string.backup_open)
    for ((i, row) in rows.withIndex()) home.button(getString(row), 48f + i * 42f)
    s.caption = R.string.backup_help_cap_open
    s.show(home, 800L)
    s.tap(home, 0.5f, 275f)

    s.caption = R.string.backup_help_cap_paste
    val empty = backupScreen()
    s.show(empty, 700L)
    s.tap(empty, 0.4f, 213f, 300L)
    val filled = backupScreen(DEMO_CODE)
    s.show(filled, 1000L)
    s.tap(filled, 0.5f, 257f)

    s.caption = R.string.backup_help_cap_slot
    fun pick(chosen: Int): Screen {
        val screen = filled.copy().dialog(90f, 220f, getString(R.string.share_code_pick))
        for (i in 0 until 5) {
            val left = 0.1f + i * 0.16f
            screen.add(SQUARE, left, 145f, left + 0.16f, 36f, "${i + 1}", on = i == chosen)
        }
        return screen
    }
    s.show(pick(-1), 1200L)
    s.tap(pick(-1), 0.1f + 2 * 0.16f + 0.08f, 163f, 300L)
    s.show(pick(2), 500L)

    s.caption = R.string.backup_help_cap_code_done
    s.show(empty.copy().button(getString(R.string.share_code_applied_slot, 3), 288f, on = true, left = 0.04f, right = 0.96f), 1800L)
    return s.frames
}

// ---------------------------------------------------------------------------------------------- okno

/** Cast ukazky: nazev, popisek zalozky, uvodni text, prubeh a shrnuti (0 = bez shrnuti). */
private class Part(val name: Int, val tab: Int, val intro: Int, val outro: Int, val frames: () -> List<Frame>)

/** Okno ukazek: zalozky I.-III., kazda ma uvod, prubeh a pripadne shrnuti. */
internal fun BackupActivity.showBackupHelp() {
    val parts = listOf(
        Part(R.string.backup_help_name_1, R.string.backup_help_tab_1, R.string.backup_help_intro_1, R.string.backup_help_outro_1) { exportScript() },
        Part(R.string.backup_help_name_2, R.string.backup_help_tab_2, R.string.backup_help_intro_2, R.string.backup_help_outro_2) { importScript() },
        Part(R.string.backup_help_name_3, R.string.backup_help_tab_3, R.string.backup_help_intro_3, 0) { codeScript() },
    )
    val colors = MacroTutorialColors(bg, field, 0xFF2F2F36.toInt(), text, dim, accent)
    val column = LinearLayout(this)
    column.orientation = LinearLayout.VERTICAL
    column.setPadding(dp(8f), dp(8f), dp(8f), 0)
    val tabRow = LinearLayout(this)
    val tabs = parts.mapIndexed { i, part ->
        val tab = label(getString(part.tab), 12f)
        tab.gravity = Gravity.CENTER
        tab.setPadding(dp(6f), dp(8f), dp(6f), dp(8f))
        tab.minHeight = dp(48f)
        val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
        if (i > 0) lp.leftMargin = dp(6f)
        tabRow.addView(tab, lp)
        tab
    }
    column.addView(tabRow, rowParams().also { it.bottomMargin = dp(8f) })
    val words = label("", 16f)
    words.setLineSpacing(0f, 1.15f)
    words.setPadding(dp(8f), dp(6f), dp(8f), dp(6f))
    column.addView(words, rowParams())
    val demo = BackupDemoView(this, colors)
    column.addView(demo, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    val say = label("", 13f, dim)
    say.setPadding(dp(4f), dp(8f), dp(4f), dp(4f))
    say.minLines = 2
    column.addView(say, rowParams())
    demo.onCaption = { if (it != 0) say.setText(it) }
    val scroll = ScrollView(this)
    scroll.addView(column)
    val dialog = AlertDialog.Builder(this)
        .setTitle(parts[0].name)
        .setView(scroll)
        .setPositiveButton(R.string.macro_help_next, null)
        .setNeutralButton(R.string.macro_help_replay, null)
        .setNegativeButton(R.string.macro_help_close, null)
        .show()
    frameDialog(dialog, HELP_YELLOW)
    val next = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
    val replay = dialog.getButton(AlertDialog.BUTTON_NEUTRAL)
    val onAccent = if (Theme.luminance(accent) > 0.55f) 0xFF111113.toInt() else 0xFFFFFFFF.toInt()
    val blink = TutorialBlink(next, accent)
    demo.onFinished = { blink.start() }
    // Uvodni text a shrnuti se pisou po znacich; nedopsany zbytek je pruhledny, aby se okno pod textem nehybalo.
    var full = ""
    var typedFrom = 0L
    val typing = object : Runnable {
        override fun run() {
            val n = minOf(full.length.toLong(), (SystemClock.uptimeMillis() - typedFrom) / CHAR_MS).toInt()
            val shown = SpannableString(full)
            if (n < full.length) shown.setSpan(ForegroundColorSpan(0), n, full.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            words.text = shown
            if (n < full.length) words.postDelayed(this, 16L) else blink.start()
        }
    }
    dialog.setOnDismissListener {
        words.removeCallbacks(typing)
        blink.stop()
    }

    var part = 0
    /** 0 = uvod, 1 = prubeh, 2 = shrnuti. */
    var page = 0
    fun last() = if (parts[part].outro == 0) 1 else 2
    fun show() {
        blink.stop()
        words.removeCallbacks(typing)
        val p = parts[part]
        val animated = page == 1
        dialog.setTitle(p.name)
        words.visibility = if (animated) View.GONE else View.VISIBLE
        demo.visibility = if (animated) View.VISIBLE else View.GONE
        say.visibility = demo.visibility
        if (!animated) {
            full = getString(if (page == 0) p.intro else p.outro)
            typedFrom = SystemClock.uptimeMillis()
            typing.run()
        }
        replay.visibility = if (animated) View.VISIBLE else View.GONE
        next.setText(if (page == last()) R.string.macro_help_finish else R.string.macro_help_next)
        for ((i, tab) in tabs.withIndex()) {
            val on = i == part
            tab.background = if (on) selectedPill(accent, dp(12f).toFloat()) else rounded(field, dp(12f).toFloat())
            tab.setTextColor(if (on) onAccent else text)
            tab.isSelected = on
        }
        if (animated) demo.play(p.frames())
        scroll.scrollTo(0, 0)
    }
    for ((i, tab) in tabs.withIndex()) {
        tab.setOnClickListener {
            part = i
            page = 0
            show()
        }
    }
    next.setOnClickListener {
        if (page == last()) {
            dialog.dismiss()
        } else {
            page++
            show()
        }
    }
    replay.setOnClickListener {
        blink.stop()
        demo.restart()
    }
    show()
}
