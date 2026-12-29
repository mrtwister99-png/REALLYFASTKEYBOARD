package cz.reallyfast

import android.inputmethodservice.InputMethodService.Insets
import android.graphics.Region
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

// Pohledy klavesnice: sestaveni, insets a spodni lista, pouziti nastaveni a barvy okna.
// Presunuto z KeyboardService.kt (rozsireni tridy).

internal fun KeyboardService.handleCreateInputView(): View {
    theme = Theme.from(settings)
    val root = LinearLayout(this)
    root.orientation = LinearLayout.VERTICAL
    root.setBackgroundColor(theme.backgroundBottom)
    // Bublina nad klavesou a nabidka variant smi presahnout z plochy klaves nad listu navrhu.
    root.clipChildren = false
    root.clipToPadding = false

    val bar = SuggestionBar(this, theme, this)
    root.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, barHeight))

    val content = FrameLayout(this)
    content.clipChildren = false
    val keyboard = KeyboardView(this)
    keyboard.listener = this
    keyboard.theme = theme
    keyboard.desiredHeight = keysHeight()
    keyboard.onTopGap = { g -> applyTopGap(g) }
    keyboard.shiftState = shift
    content.addView(keyboard, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    root.addView(content, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

    // Edge-to-edge: kdyz okno klavesnice zasahuje pod systemovou listu, obsah se odsadi o jeji vysku (jinak se nic nemeni).
    navInset = 0
    root.setOnApplyWindowInsetsListener { v, insets ->
        navInset = navigationInset(insets)
        liftAboveNavigation(v)
        insets
    }
    // Nektere systemy (HyperOS) vysku listy oknu klavesnice neohlasi: prekryv se zmeri i podle polohy na obrazovce.
    root.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ -> v.post { liftAboveNavigation(v) } }

    // Pruh nad listou (jinak GONE): pruhledny, bez barvy pozadi; barvu ma jen vnitrni root.
    val outer = LinearLayout(this)
    outer.orientation = LinearLayout.VERTICAL
    outer.clipChildren = false
    outer.clipToPadding = false
    val shoal = Shoal(this) { onNetted() }
    shoal.visibility = View.GONE
    outer.addView(shoal, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, shoal.strip))
    val tip = TextView(this)
    tip.text = listOf(getString(R.string.voice_learn_heading), getString(R.string.voice_learn_tip)).joinToString("\n")
    tip.setTextColor(theme.text)
    tip.setBackgroundColor(theme.key)
    tip.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 15f)
    tip.typeface = android.graphics.Typeface.DEFAULT_BOLD
    tip.gravity = android.view.Gravity.CENTER
    val pad = (8f * resources.displayMetrics.density).toInt()
    tip.setPadding(0, pad, 0, pad)
    tip.visibility = View.GONE
    outer.addView(tip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    learnTip = tip
    val frame = OneHandFrame(root) { setOneHand(0) }
    outer.addView(frame, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    this.shoal?.stop()
    this.shoal = shoal

    this.root = root
    oneHand = frame
    this.bar = bar
    this.content = content
    this.keyboard = keyboard
    emojiPanel = null
    cmdPanel = null
    clipPanel = null
    updateBarVisibility()
    // Novy pohled listy: kdyz bezi hledani / oprava, musi se v nem znovu ukazat pole, jinak by se psalo naslepo.
    syncBarToMode()
    return outer
}

/**
 * Spodni odsazeni klavesnice: vetsi z ohlasene vysky listy a skutecne zmereneho prekryvu spodku pohledu s listou.
 * Kdyz okno konci nad listou, je prekryv nula a nic se nemeni.
 */
internal fun KeyboardService.liftAboveNavigation(v: View) {
    if (!v.isAttachedToWindow || v.height <= 0) return
    // Pred Androidem 11 okno klavesnice pod systemovou listu nezasahuje.
    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) return
    var overlap = 0
    try {
        val screen = getSystemService(android.view.WindowManager::class.java).currentWindowMetrics
        val bar = screen.windowInsets.getInsetsIgnoringVisibility(android.view.WindowInsets.Type.navigationBars()).bottom
        v.getLocationOnScreen(screenAt)
        overlap = (screenAt[1] + v.height - (screen.bounds.bottom - bar)).coerceIn(0, bar)
    } catch (_: Throwable) {
        // zustane jen ohlasena vyska
    }
    val bottom = maxOf(navInset, overlap)
    if (bottom != v.paddingBottom) {
        Log.i("tomovnice", "spodni lista: ohlaseno=$navInset zmereno=$overlap")
        v.setPadding(0, 0, 0, bottom)
    }
}

/** Okno se zvetsi o pruh, ale aplikace pod nim se nehne; dotyk jen na klavesnici a viditelne casti. */
internal fun KeyboardService.handleComputeInsets(outInsets: Insets) {
    learnTip?.let {
        if (it.visibility == View.VISIBLE) {
            outInsets.contentTopInsets += it.height
            outInsets.visibleTopInsets += it.height
        }
    }
    val s = shoal ?: return
    if (!s.active || s.visibility != View.VISIBLE) return
    val h = s.height
    outInsets.contentTopInsets += h
    outInsets.visibleTopInsets += h
    val decor = window?.window?.decorView ?: return
    outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_REGION
    val r = outInsets.touchableRegion
    r.set(0, outInsets.contentTopInsets, decor.width, decor.height)
    if (!s.spot.isEmpty) {
        s.getLocationInWindow(shoreAt)
        shoreSpot.set(s.spot)
        shoreSpot.offset(shoreAt[0], shoreAt[1])
        r.op(shoreSpot, Region.Op.UNION)
    }
}

internal fun KeyboardService.ebbNow() {
    if (passwordField || dictating || isFullscreenMode || !isInputViewShown) return
    if (keyboard?.visibility != View.VISIBLE) return
    shoal?.ebb()
}

internal fun KeyboardService.calmShoal() {
    handler.removeCallbacks(ebbRun)
    shoal?.stop()
}

internal fun KeyboardService.onNetted() {
    val n = Tide.gather(this)
    vibrate(30)
    showVoiceStatus("$n / x", 1500)
}

/** Okamzita zmena tematu / velikosti / jazyka bez restartu klavesnice. */
internal fun KeyboardService.applySettings() {
    val t0 = Perf.now()
    applySettingsInner()
    retimeGhost()
    Perf.end("applySettings", t0)
}

internal fun KeyboardService.applySettingsInner() {
    theme = Theme.from(settings)
    root?.setBackgroundColor(theme.backgroundBottom)
    syncOneHand()
    bar?.applyTheme(theme)
    bar?.layoutParams?.let { lp ->
        if (lp.height != barHeight) {
            lp.height = barHeight
            bar?.layoutParams = lp
        }
    }
    keyboard?.let {
        it.theme = theme
        it.desiredHeight = keysHeight()
        it.reloadLayout()
        it.pushTopGap()
    }
    // Panely se vytvori znovu s novym tematem pri pristim otevreni.
    showKeyboard()
    emojiPanel?.let { content?.removeView(it) }
    clipPanel?.let { content?.removeView(it) }
    emojiPanel = null
    clipPanel = null
    updateBarVisibility()
    applyWindowColors()
    scheduleSuggestions()
}

/**
 * Volne misto nad prvni radou (rady posunute dolu) se prekryje s listou navrhu: klavesy se posunou nahoru pod listu, takze lista
 * lezi primo nad vrchni radou a klavesnice je o to nizsi. Bez listy navrhu se nic neprekryva.
 */
internal fun KeyboardService.applyTopGap(g: Int) {
    val kb = keyboard ?: return
    val eff = if (bar?.visibility == View.VISIBLE) minOf(g, barHeight).coerceAtLeast(0) else 0
    kb.skipTopPx = eff
    val lp = kb.layoutParams as? FrameLayout.LayoutParams ?: return
    if (lp.topMargin != -eff) {
        lp.topMargin = -eff
        kb.layoutParams = lp
    } else {
        kb.invalidate()
    }
}

internal fun KeyboardService.updateBarVisibility() {
    val s = settings
    val visible = s.showSuggestions || s.clipboardEnabled || searchMode
    bar?.visibility = if (visible) View.VISIBLE else View.GONE
    bar?.setClipboardVisible(s.clipboardEnabled)
    bar?.setMicVisible(s.voiceByButton && !passwordField)
    syncOneHand()
    keyboard?.overflowTop = if (visible) barHeight else 0
    keyboard?.pushTopGap()
}

internal fun KeyboardService.applyWindowColors() {
    try {
        val w = window?.window ?: return
        @Suppress("DEPRECATION")
        w.navigationBarColor = theme.backgroundBottom
        // Svetle tema -> tmave ikony v navigacni liste (a naopak).
        lightNavigationBar(w, theme.isLight)
    } catch (_: Throwable) {
        // jen kosmetika
    }
}
