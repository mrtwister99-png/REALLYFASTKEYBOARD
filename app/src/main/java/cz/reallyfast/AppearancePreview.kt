package cz.reallyfast

import android.animation.ValueAnimator
import android.graphics.Typeface
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import cz.reallyfast.AppearanceActivity.Companion.BLUE
import cz.reallyfast.AppearanceActivity.Companion.CAT_KEYS
import cz.reallyfast.AppearanceActivity.Companion.GREEN
import cz.reallyfast.AppearanceActivity.Companion.ORANGE
import cz.reallyfast.AppearanceActivity.Companion.PURPLE
import kotlin.math.max

// Zivy nahled klavesnice dole na obrazovce Vzhled.
// Presunuto z Appearance.kt, kde zustava stav obrazovky.

/** Sestavi zivy nahled: tlacitka editoru, radek Nahled, nastavovani poloh a klavesnici. */
internal fun AppearanceActivity.buildPreview(): LinearLayout {
    // Zivy nahled: dole, ve skutecne velikosti klavesnice; vyjizdi plynule po rozbaleni kategorie.
    val box = LinearLayout(this)
    box.orientation = LinearLayout.VERTICAL
    // Bublina, ocas a jiskry z horni rady presahuji do radku Nahled; oriznute by z bubliny zbyl jen prouzek.
    box.clipChildren = false
    val captionRow = LinearLayout(this)
    captionRow.gravity = Gravity.CENTER_VERTICAL
    captionRow.minimumHeight = dp(46f)
    captionRow.setPadding(dp(22f), dp(6f), dp(16f), dp(4f))
    this.captionRow = captionRow
    val caption = label(getString(R.string.preview).uppercase(), 11f, dim)
    caption.letterSpacing = 0.08f
    captionView = caption
    captionRow.addView(caption, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    // Text napsany v zkusebnim rezimu (jednoradkovy, zkracuje se zepredu).
    val typed = label("", 13f)
    typed.maxLines = 1
    typed.isSingleLine = true
    typed.ellipsize = TextUtils.TruncateAt.START
    typed.gravity = Gravity.END or Gravity.CENTER_VERTICAL
    typed.setPadding(dp(12f), 0, dp(12f), 0)
    captionRow.addView(typed, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    testView = typed
    // TEST je v radku Nahled, hned nad klavesnici, kde se pise.
    captionRow.addView(testButton, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36f)))
    // Tlacitka editoru klavesy: vlastni radek, v Konfiguraci klavesnice porad videt.
    val bar = LinearLayout(this)
    bar.visibility = View.GONE
    bar.setPadding(dp(16f), dp(6f), dp(16f), dp(4f))
    fun editButton(textRes: Int, color: Int, first: Boolean, action: () -> (() -> Unit)?) {
        val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        if (!first) lp.leftMargin = dp(6f)
        // Bez vybrane klavesy tlacitko jen rekne, co udelat.
        bar.addView(filledButton(textRes, color) {
            action()?.invoke() ?: notice(if (testMode) R.string.layout_test_off_first else R.string.layout_pick_first)
        }, lp)
    }
    editButton(R.string.swap_short, BLUE, true) { editSwap }
    editButton(R.string.original_short, ORANGE, false) { editOriginal }
    // Makro jde vybrat i bez klavesy: ta se zvoli az potom.
    editButton(R.string.macro_short, PURPLE, false) { editMacro ?: if (testMode) null else ({ pickMacro(null) }) }
    box.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    editBar = bar
    box.addView(captionRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

    // Nastavovani polohy (jen v tomto rezimu): vlevo tip, uprostred zvetsena klavesa, vpravo Ulozit.
    val panel = LinearLayout(this)
    panel.gravity = Gravity.CENTER_VERTICAL
    panel.visibility = View.GONE
    panel.clipChildren = false
    val tipText = android.text.SpannableString(getString(R.string.lock_tip_title) + "\n" + getString(R.string.lock_tip))
    tipText.setSpan(android.text.style.ForegroundColorSpan(HELP_YELLOW), 0, getString(R.string.lock_tip_title).length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    val tip = label("", 12f)
    tip.text = tipText
    tip.gravity = Gravity.CENTER
    tip.setPadding(dp(8f), 0, dp(4f), 0)
    val tipColumn = LinearLayout(this)
    tipColumn.orientation = LinearLayout.VERTICAL
    tipColumn.gravity = Gravity.CENTER_HORIZONTAL
    tipColumn.addView(tip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    val lockAll = buttonView(getString(R.string.lock_all), accent) { toggleAllLocks() }
    val lockAllLp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    lockAllLp.topMargin = dp(8f)
    tipColumn.addView(lockAll, lockAllLp)
    lockAllButton = lockAll
    panel.addView(tipColumn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    // Uprava radku: sipky nahoru a dolu posouvaji vybranou radu po malych krocich.
    val arrows = LinearLayout(this)
    arrows.orientation = LinearLayout.VERTICAL
    arrows.visibility = View.GONE
    for (dir in intArrayOf(-1, 1)) {
        val b = label(if (dir < 0) "\u25B2" else "\u25BC", 22f, 0xFF111113.toInt())
        b.gravity = Gravity.CENTER
        b.background = rounded(accent, dp(12f).toFloat())
        b.contentDescription = getString(if (dir < 0) R.string.row_up else R.string.row_down)
        b.setOnClickListener {
            if (adjusting && adjRows && !saving && !preview.nudgeRow(dir)) notice(R.string.row_pick_first)
        }
        val lp = LinearLayout.LayoutParams(dp(96f), dp(46f))
        if (dir > 0) lp.topMargin = dp(10f)
        arrows.addView(b, lp)
    }
    panel.addView(arrows, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    rowArrows = arrows
    val pad = KeyPad(this) { x, y ->
        adjX = x
        adjY = y
        if (adjLabel) preview.setLabelOverride(x, y) else preview.setHintOverride(x, y)
    }
    panel.addView(pad, LinearLayout.LayoutParams(dp(156f), dp(160f)))
    val save = label(getString(R.string.save), 15f, 0xFF111113.toInt())
    save.typeface = Typeface.DEFAULT_BOLD
    save.gravity = Gravity.CENTER
    save.setPadding(dp(18f), dp(11f), dp(18f), dp(11f))
    save.background = rounded(GREEN, dp(10f).toFloat())
    save.setOnClickListener { saveAdjust() }
    val saveHolder = FrameLayout(this)
    saveHolder.clipChildren = false
    saveHolder.addView(save, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.END or Gravity.CENTER_VERTICAL))
    val shlp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
    shlp.rightMargin = dp(14f)
    panel.addView(saveHolder, shlp)
    box.addView(panel, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(170f)))
    hintPanel = panel
    hintPad = pad
    hintTip = tip
    hintSave = save

    val host = LinearLayout(this)
    host.orientation = LinearLayout.VERTICAL
    host.clipChildren = false
    host.visibility = View.GONE
    val kv = KeyboardView(this)
    // Slovo po tahu (styl Text) pristane nad celym nahledem, az nad caption radkem (nad jeho horni caru), ne uvnitr nej.
    kv.addOnLayoutChangeListener { _, _, top, _, _, _, _, _, _ -> kv.overflowTop = 2 * (top - captionRow.top) + dp(80f); kv.barReach = top - captionRow.top }
    kv.preview = true
    kv.swipeAllowed = false
    kv.voiceAllowed = false
    kv.onUserTouch = { userTouched() }
    kv.onTopGap = { applyPreviewOverlap() }
    // Pruh lisly navrhu (jen v uprave radku): sipka u leveho okraje meni vysku lisly.
    val be = BarEditView(this) {
        adjBarDp = it
        applyPreviewOverlap()
    }
    be.accent = accent
    be.visibility = View.GONE
    barEdit = be
    box.addView(be, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    box.addView(kv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    host.addView(box, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    preview = kv
    previewBox = box
    previewHost = host
    return host
}

/** Nahled ukazuje presne to, co klavesnice: tema, vysku, radu cislic, zaobleni, znaky... */
internal fun AppearanceActivity.updatePreview() {
    val s = RustBridge.settings
    val theme = Theme.from(s)
    preview.theme = theme
    // Text v radku nad nahledem lezi na pozadi klavesnice: vzdy kontrastni k nemu.
    testView.setTextColor(theme.barText)
    captionView.setTextColor(theme.barDim)
    // Nejvyse 45 % obrazovky, aby zbylo misto na nastaveni.
    val real = keyboardKeysHeight(resources, s, dp(s.barHeightDp.toFloat()))
    preview.desiredHeight = minOf(real, (resources.displayMetrics.heightPixels * 0.45f).toInt())
    preview.reloadLayout()
    applyPreviewOverlap()
    previewBox.setBackgroundColor(theme.barBackground)
    if (adjusting && !adjRows) showPad()
}

/** Skutecna klavesnice otevrena = nahled schovany; jinak je nahled videt, kdyz je rozbalena kategorie, pri testu a pri uprave klavesy. */
internal fun AppearanceActivity.applyImeLayout() {
    if (leaving) return
    val editing = editor != null
    val want = !(imeVisible && !editing)
    preview.visibility = if (imeVisible && editing) View.GONE else View.VISIBLE
    slidePreview(want)
}

/** Plynule vyjede (nebo zajede) nahled dole: vyska obalu se animuje, nahled ma behem toho pevnou vysku. */
internal fun AppearanceActivity.slidePreview(show: Boolean) {
    if (show == previewOpen) return
    previewOpen = show
    slideAnim?.cancel()
    val host = previewHost
    val hostLp = host.layoutParams
    val boxLp = previewBox.layoutParams
    val from: Int
    val to: Int
    if (show) {
        host.visibility = View.VISIBLE
        boxLp.height = ViewGroup.LayoutParams.WRAP_CONTENT
        previewBox.measure(
            View.MeasureSpec.makeMeasureSpec(max(1, rootView.width), View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        to = previewBox.measuredHeight
        from = if (host.height > 0 && hostLp.height >= 0) hostLp.height else 0
    } else {
        to = 0
        from = if (host.height > 0) host.height else 0
    }
    boxLp.height = if (show) to else max(previewBox.height, 1)
    hostLp.height = from
    host.requestLayout()
    val anim = ValueAnimator.ofInt(from, to)
    anim.duration = 280L
    anim.interpolator = DecelerateInterpolator()
    anim.addUpdateListener {
        hostLp.height = it.animatedValue as Int
        host.requestLayout()
    }
    var cancelled = false
    anim.addListener(object : android.animation.AnimatorListenerAdapter() {
        override fun onAnimationCancel(animation: android.animation.Animator) {
            cancelled = true
        }

        override fun onAnimationEnd(animation: android.animation.Animator) {
            if (cancelled) return
            boxLp.height = ViewGroup.LayoutParams.WRAP_CONTENT
            if (show) {
                hostLp.height = ViewGroup.LayoutParams.WRAP_CONTENT
            } else {
                host.visibility = View.GONE
            }
            host.requestLayout()
        }
    })
    slideAnim = anim
    anim.start()
}

internal fun AppearanceActivity.setEditing() {
    applyEditBar()
    if (adjusting) testButton.visibility = View.GONE else applyTestButton()
    applyImeLayout()
}

/** Tlacitka editoru jsou videt porad v Konfiguraci klavesnice; radek s popiskem nahledu tam je jen pri testu. */
internal fun AppearanceActivity.applyEditBar() {
    val show = !adjusting && (expandedCat == CAT_KEYS || editor != null)
    editBar.visibility = if (show) View.VISIBLE else View.GONE
    captionRow.visibility = if (show && !testMode && pendingSrc < 0 && pendingMacro == null) View.GONE else View.VISIBLE
}

/**
 * Posluchac zkusebniho rezimu: jen vypisuje do pole nahledu. Zadne uceni, slovnik, schranka ani
 * diktovani; ostatni udalosti (gesta, kurzor, nabidky, pinch) se ignoruji.
 */
internal fun AppearanceActivity.createTestListener() = object : KeyboardView.Listener {
    private fun afterLetter() {
        if (preview.shiftState == SHIFT_ONCE) preview.shiftState = SHIFT_OFF
    }

    override fun onPressFeedback(key: KeyboardView.Key) {}

    override fun onKeyTap(key: KeyboardView.Key) {
        when (key.kind) {
            KIND_CHAR -> {
                val upper = preview.shiftState != SHIFT_OFF && preview.mode == MODE_LETTERS
                testAppend(if (upper) key.label.uppercase() else key.label)
                afterLetter()
            }
            KIND_SPACE -> testAppend(" ")
            KIND_BACKSPACE -> if (testTyped.isNotEmpty()) {
                testTyped.setLength(testTyped.length - Character.charCount(Character.codePointBefore(testTyped, testTyped.length)))
                testView.text = testTyped.toString()
            }
            KIND_SHIFT -> preview.shiftState =
                if (preview.shiftState == SHIFT_OFF) SHIFT_ONCE else SHIFT_OFF
        }
    }

    override fun onAltText(text: String) {
        testAppend(text)
        afterLetter()
    }

    override fun onKeyHold(key: KeyboardView.Key, macro: RustBridge.Macro?) {
        macro?.let { testAppend(it.text) }
    }

    override fun onSwipeWords(words: List<String>) {
        val word = words.firstOrNull() ?: return
        testAppend("$word ")
        preview.glowWord(word)
        afterLetter()
    }

    override fun onGestureAction(action: Int) {}
    override fun onCursorSteps(steps: Int) {}
    override fun onPinchScale(scale: Float) {}
    override fun onMenuAction(kind: Int, index: Int) {}
    override fun onBeforeSwipe() {}
    override fun onVoiceStart() {}
    override fun onVoiceStop() {}
    override fun onVoiceDelete() {}
    override fun onVoiceResume() {}
    override fun onVoiceSend() {}
}
