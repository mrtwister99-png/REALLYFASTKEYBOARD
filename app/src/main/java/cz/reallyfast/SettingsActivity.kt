package cz.reallyfast

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.content.Intent
import android.os.Bundle
import android.provider.Settings as SystemSettings
import android.text.InputType
import android.util.TypedValue
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView


private const val NEWS_TEXT = 0xFFF2F2F5.toInt()

/** Klavesnice zada o povoleni mikrofonu (sluzba o nej pozadat nemuze). */
const val EXTRA_REQUEST_MIC = "request_mic"

private const val NEWS_PREFS = "news"
private const val NEWS_SEEN = "seen"

/**
 * Hlavni obrazovka: jazyk a zkusebni pole, par rychlych nastaveni, rozcestnik na podobrazovky a aktivace
 * klavesnice. Dokud klavesnice neni aktivni, je aktivace hned pod zkusebnim polem; pak se presune uplne dolu.
 */
class SettingsActivity : SettingsScreen() {
    override val mainScreen = true

    private var animateTitle = false
    private var titleView: View? = null
    private var gearsView: View? = null
    private var dimmed = false
    private var statusView: TextView? = null
    /** Cely blok aktivace (nadpis a karta) a mista, mezi ktera se presouva. */
    private var activationBlock: LinearLayout? = null
    private var mainColumn: LinearLayout? = null
    private var testCard: View? = null
    private var statusCard: LinearLayout? = null
    private var statusBadge: TextView? = null
    private var statusCheck: View? = null
    private var gearViews: List<GearView> = emptyList()
    private var enableButton: TextView? = null
    private var selectButton: TextView? = null
    private var testField: EditText? = null
    /** Uzivatel uz do zkusebniho pole psal (blikani pole se pak uz nevraci). */
    private var typedOnce = false
    private var hintAnim: ObjectAnimator? = null
    /** Tlacitko, jehoz obrys prave blika (krok nastaveni, ktery zbyva), a jeho animace. */
    private var blinkTarget: View? = null
    private var blinkAnim: ObjectAnimator? = null
    private var blinkColor = 0
    private var enableMark: StepMark? = null
    private var selectMark: StepMark? = null
    private var markReady = false
    private var logoSlide: ValueAnimator? = null
    private var splash: View? = null
    private var scrollView: ScrollView? = null
    internal var paintProfiles: (() -> Unit)? = null

    /** Vlozena klavesnice: na uvodu staci prekreslit dlazdice, zbytek obnovi zmena nastaveni. */
    override fun afterDesignStore() {
        paintProfiles?.invoke()
    }
    private var newsDot: View? = null
    /** Uvitani: okno se strankami a ztmaveni s otaznikem novinek. */
    private var introDialog: android.app.AlertDialog? = null
    private var spotlight: View? = null
    private val introLater = Runnable { if (!isFinishing) updateStatus() }

    // ------------------------------------------------------------------ zivotni cyklus

    /** Posune stranku tak, aby cele testovaci pole bylo videt (po prekresleni, az ma novou vysku). */
    private fun keepVisible(v: View) {
        v.post { v.requestRectangleOnScreen(android.graphics.Rect(0, 0, v.width, v.height + dp(12f)), false) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        animateTitle = true
        val scroll = ScrollView(this)
        // Okraje podle systemovych list i otevrene klavesnice, aby se obsah dal posunout nad ni.
        scroll.setOnApplyWindowInsetsListener { v, insets ->
            val i = systemInsets(insets, withIme = true)
            v.setPadding(i.left, i.top, i.right, i.bottom)
            testField?.takeIf { it.isFocused }?.let { keepVisible(it) }
            consumed(insets)
        }
        val container = contentColumn()
        scroll.addView(container, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        setContentView(scroll)
        scrollView = scroll
        build(container)
        // Uvod jen po spusteni z plochy (ne po navratu, otoceni nebo otevreni z klavesnice).
        if (savedInstanceState == null && intent?.action == Intent.ACTION_MAIN) {
            val intro = SplashView(this)
            splash = intro
            addContentView(intro, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        if (intent?.getBooleanExtra(EXTRA_REQUEST_MIC, false) == true) ensureMicrophone()
        if (savedInstanceState == null) openSharedLink(intent)
    }

    /** Odkaz na sdileny design (https://.../k#KOD nebo tomovnice://k/KOD): preda kod obrazovce Vzhled, ta se zepta na potvrzeni. */
    private fun openSharedLink(i: Intent?) {
        if (i?.action != Intent.ACTION_VIEW) return
        val code = ShareCode.fromAddress(i.data?.toString() ?: return) ?: return
        if (ShareCode.decode(code) == null) {
            notice(R.string.share_incoming_bad)
            return
        }
        startActivity(Intent(this, AppearanceActivity::class.java).putExtra(AppearanceActivity.EXTRA_SHARE_CODE, code))
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        openSharedLink(intent)
        if (intent?.getBooleanExtra(EXTRA_REQUEST_MIC, false) == true) ensureMicrophone()
    }

    private var newsPulse: ObjectAnimator? = null

    /** Dokud uzivatel novinky neotevrel, otaznik se zvetsuje a zmensuje, aby byl videt. */
    private fun pulseNews(dot: View) {
        newsPulse?.cancel()
        newsPulse = null
        if (getSharedPreferences(NEWS_PREFS, MODE_PRIVATE).getBoolean(NEWS_SEEN, false)) return
        // Zvetseny otaznik nesmi nic oriznout: ani radek, ani okraj karty.
        dot.post {
            var p = dot.parent as? ViewGroup
            while (p != null && p !== mainColumn) {
                p.clipChildren = false
                p.clipToPadding = false
                p = p.parent as? ViewGroup
            }
        }
        newsPulse = ObjectAnimator.ofPropertyValuesHolder(
            dot,
            android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, PULSE_SCALE),
            android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, PULSE_SCALE),
        ).apply {
            duration = 620L
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            start()
        }
    }

    private fun newsSeen() {
        getSharedPreferences(NEWS_PREFS, MODE_PRIVATE).edit().putBoolean(NEWS_SEEN, true).apply()
        newsPulse?.cancel()
        newsPulse = null
        newsDot?.scaleX = 1f
        newsDot?.scaleY = 1f
    }

    /** Okno "Co je noveho"; s `onOk` ho zavre jen tlacitko OK. */
    private fun showNews(onOk: (() -> Unit)? = null) {
        newsSeen()
        val column = LinearLayout(this)
        column.orientation = LinearLayout.VERTICAL
        column.setPadding(dp(24f), dp(12f), dp(24f), 0)
        column.addView(label(getString(R.string.news_body), 16f, NEWS_TEXT))
        val scroll = ScrollView(this)
        scroll.addView(column)
        val dialog = android.app.AlertDialog.Builder(this)
            .setTitle(R.string.news_title)
            .setView(scroll)
            .setPositiveButton(R.string.notice_ok) { _, _ -> onOk?.invoke() }
            .setCancelable(onOk == null)
            .create()
        // Nove efekty: cely radek vede na jejich vyber s ukazkou.
        for ((caption, effect) in listOf(R.string.news_word to AppearanceActivity.EFFECT_PIXEL, R.string.news_trace to AppearanceActivity.EFFECT_DRAW)) {
            val line = label(getString(caption) + "  \u203A", 16f, HELP_YELLOW)
            line.gravity = Gravity.CENTER_VERTICAL
            line.minHeight = dp(48f)
            line.paintFlags = line.paintFlags or android.graphics.Paint.UNDERLINE_TEXT_FLAG
            line.setOnClickListener {
                dialog.dismiss()
                onOk?.invoke()
                startActivity(Intent(this, AppearanceActivity::class.java).putExtra(AppearanceActivity.EXTRA_EFFECT, effect))
            }
            column.addView(line, rowParams())
        }
        // Odkaz na webovou galerii vzhledu (otevre se v prohlizeci).
        val gallery = label(getString(R.string.gallery_nav) + "  \u203A", 16f, HELP_YELLOW)
        gallery.gravity = Gravity.CENTER_VERTICAL
        gallery.minHeight = dp(48f)
        gallery.paintFlags = gallery.paintFlags or android.graphics.Paint.UNDERLINE_TEXT_FLAG
        gallery.setOnClickListener { openGallery() }
        column.addView(gallery, rowParams())
        dialog.show()
        frameDialog(dialog, HELP_YELLOW)
    }

    /** Po aktivaci klavesnice: nejdriv stranky uvitani, potom otaznik s novinkami. Kazde jen jednou. */
    private fun maybeIntro(active: Boolean) {
        window.decorView.removeCallbacks(introLater)
        if (!active || introDialog != null || spotlight != null) return
        val stage = Intro.stage(this)
        if (stage == Intro.DONE) return
        // Az dobehne uvodni obrazek.
        if (splash?.parent != null) {
            window.decorView.postDelayed(introLater, 300L)
            return
        }
        if (stage == Intro.PAGES) {
            introDialog = showIntroPages {
                introDialog = null
                Intro.reach(this, Intro.NEWS)
                showSpotlight()
            }
        } else {
            showSpotlight()
        }
    }

    private fun showSpotlight() {
        val target = newsDot ?: return
        if (spotlight != null) return
        testField?.let {
            (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(it.windowToken, 0)
            it.clearFocus()
        }
        scrollView?.scrollTo(0, 0)
        val cover = Spotlight(this, target) {
            showNews {
                Intro.reach(this, Intro.DONE)
                spotlight?.let { (it.parent as? ViewGroup)?.removeView(it) }
                spotlight = null
            }
        }
        spotlight = cover
        addContentView(cover, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    override fun onResume() {
        super.onResume()
        updateStatus()
        // Profily se mohly zmenit na jine obrazovce.
        paintProfiles?.invoke()
    }

    override fun onPause() {
        stopBlink()
        stopLogo()
        super.onPause()
    }

    override fun onDestroy() {
        window.decorView.removeCallbacks(introLater)
        introDialog?.dismiss()
        introDialog = null
        stopLogo()
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) updateStatus()
    }

    // ------------------------------------------------------------------ obsah

    @android.annotation.SuppressLint("ClickableViewAccessibility") // dotyk jen posune pole nad klavesnici, klepnuti zpracuje samo
    private fun build(container: LinearLayout) {
        // Nadpis: jen nazev bez pozadi, jehoz casti pri spusteni prijedou z ruznych stran.
        val logoW = dp(220f)
        val logoH = dp(46f)
        // Ozubena kola zustavaji v miste, kde byla pri vyssi desticce s brokovnici.
        val gearBaseH = logoW * 419 / 1200
        val logo = TitleView(this)
        titleView = logo
        val hlp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, logoH)
        hlp.bottomMargin = dp(4f)
        container.addView(logo, hlp)
        // Dve ozubena kola vpravo nahore (velke a male), tocici se pomalu a stejnou rychlosti; lezi nad ostatnimi prvky.
        val gears = FrameLayout(this)
        gears.clipChildren = false
        container.clipChildren = false
        val bigGear = GearView(this, R.drawable.ic_gear_big, dim, 30, 98)
        val blp = FrameLayout.LayoutParams(dp(110f), dp(104f), Gravity.TOP or Gravity.END)
        blp.topMargin = dp(86f) - gearBaseH - dp(4f)
        blp.rightMargin = dp(19f)
        gears.addView(bigGear, blp)
        val smallGear = GearView(this, R.drawable.ic_gear_small, dim, 284, 440)
        val slp = FrameLayout.LayoutParams(dp(55f), dp(54f), Gravity.TOP or Gravity.END)
        slp.topMargin = dp(33f) - gearBaseH - dp(4f)
        slp.rightMargin = dp(3f)
        gears.addView(smallGear, slp)
        gearViews = listOf(bigGear, smallGear)
        gearsView = gears
        container.addView(gears, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0))
        if (animateTitle) {
            // Casti nazvu prijedou z ruznych stran (jen pri vytvoreni obrazovky).
            animateTitle = false
            logo.progress = 0f
            val a = ValueAnimator.ofFloat(0f, 1f)
            a.duration = TITLE_TOTAL_MS
            a.startDelay = 60L
            a.addUpdateListener { logo.progress = it.animatedValue as Float }
            logoSlide = a
            a.start()
        }
        container.addView(label(getString(R.string.settings_subtitle), 14f, dim))

        if (!RustBridge.isLoaded) {
            val warn = label(getString(R.string.core_missing), 14f, danger)
            warn.setPadding(0, dp(12f), 0, 0)
            container.addView(warn)
        }

        // Prvni blok: jen jazyk a zkusebni pole. Odsazeni shora drzi kartu pod ozubenymi koly.
        var box = cardBox(container).also { (it.layoutParams as LinearLayout.LayoutParams).topMargin = dp(50f) }
        testCard = box
        mainColumn = container
        // Prepinac jazyka aplikace CZ / EN (vychozi cesky), hned nahore.
        val langRow = LinearLayout(this)
        langRow.gravity = Gravity.END or Gravity.CENTER_VERTICAL
        val curLang = UiLang.get(this)
        // Zlute "?" vlevo: co je noveho.
        val news = HelpDot(this)
        news.contentDescription = getString(R.string.news_title)
        news.setOnClickListener { showNews() }
        newsDot = news
        pulseNews(news)
        langRow.addView(news, LinearLayout.LayoutParams(dp(34f), dp(34f)))
        langRow.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        for ((code, caption) in listOf(UiLang.CS to "CZ", UiLang.EN to "EN")) {
            val on = code == curLang
            val pill = TextView(this)
            pill.text = caption
            pill.gravity = Gravity.CENTER
            pill.typeface = android.graphics.Typeface.DEFAULT_BOLD
            pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            onRefresh {
                val onAccent = if (Theme.luminance(accent) > 0.55f) 0xFF111113.toInt() else 0xFFFFFFFF.toInt()
                pill.setTextColor(if (on) onAccent else text)
                pill.background = if (on) selectedPill(accent, dp(15f).toFloat()) else rounded(field, dp(15f).toFloat())
            }
            pill.contentDescription = getString(R.string.ui_language)
            pill.setOnClickListener {
                if (!on) {
                    UiLang.set(this, code)
                    recreate()
                }
            }
            val plp = LinearLayout.LayoutParams(dp(52f), dp(30f))
            plp.leftMargin = dp(8f)
            langRow.addView(pill, plp)
        }
        val llp = rowParams()
        llp.topMargin = dp(10f)
        box.addView(langRow, llp)
        val test = EditText(this)
        test.hint = getString(R.string.test_hint)
        test.setHintTextColor(dim)
        test.setTextColor(text)
        test.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        test.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        test.background = rounded(field, dp(12f).toFloat())
        test.setPadding(dp(14f), dp(12f), dp(14f), dp(12f))
        testField = test
        // Nejvyse par radku: dal se posouva obsah pole a cele pole zustava nad klavesnici.
        test.maxLines = 4
        test.isVerticalScrollBarEnabled = true
        test.setOnTouchListener { v, _ ->
            if (v.canScrollVertically(1) || v.canScrollVertically(-1)) v.parent?.requestDisallowInterceptTouchEvent(true)
            false
        }
        // Jakmile se zacne psat, obrys pomalu zhasne a napoveda zmizi jako obvykle.
        test.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
            override fun afterTextChanged(e: android.text.Editable?) {
                keepVisible(test)
                if (e.isNullOrEmpty()) return
                typedOnce = true
                if (blinkTarget === test) fadeOutBlink()
            }
        })
        val tlp = rowParams()
        tlp.topMargin = dp(6f)
        tlp.bottomMargin = dp(10f)
        box.addView(test, tlp)

        // Aktivace: krok 1, krok 2 a pod nimi stav; misto bloku na obrazovce urcuje updateStatus.
        val activation = LinearLayout(this)
        activation.orientation = LinearLayout.VERTICAL
        activation.clipChildren = false
        activationBlock = activation
        val setupBox = section(activation, getString(R.string.sec_setup))
        setupBox.setPadding(dp(16f), dp(12f), dp(16f), dp(6f))
        // Kazdy krok ma vlevo znacku: obrys je videt vzdy, po splneni kroku pribude zelena vyplnena a znacka se zvetsi.
        fun stepButton(label: String, mark: (StepMark) -> Unit, onClick: () -> Unit): TextView {
            val b = buttonView(label, accent, onClick)
            onRefresh { b.setTextColor(accent) }
            val holder = FrameLayout(this)
            holder.clipChildren = false
            holder.addView(b, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            val m = StepMark(this, dim)
            mark(m)
            val mlp = FrameLayout.LayoutParams(dp(17f), dp(17f), Gravity.START or Gravity.CENTER_VERTICAL)
            mlp.leftMargin = dp(14f)
            holder.addView(m, mlp)
            val lp = rowParams()
            lp.topMargin = dp(5f)
            lp.bottomMargin = dp(5f)
            setupBox.addView(holder, lp)
            return b
        }
        enableButton = stepButton(getString(R.string.setup_enable), { enableMark = it }) {
            startActivity(Intent(SystemSettings.ACTION_INPUT_METHOD_SETTINGS))
        }
        selectButton = stepButton(getString(R.string.setup_select), { selectMark = it }) {
            (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
        }
        // Stav klavesnice: velke barevne policko se symbolem (zelena = aktivni, oranzova = zapnuta, cervena = vypnuta).
        val card = LinearLayout(this)
        card.gravity = Gravity.CENTER_VERTICAL
        card.setPadding(dp(14f), dp(14f), dp(14f), dp(14f))
        val badge = TextView(this)
        badge.gravity = Gravity.CENTER
        badge.setTextColor(DONE_GREEN)
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 39f)
        badge.typeface = android.graphics.Typeface.DEFAULT_BOLD
        // Kdyz je klavesnice aktivni, misto znaku je obrazek zatrzitka: vyplneny a obrys, stejne jako u kroku 1 a 2 pres sebe.
        val badgeBox = FrameLayout(this)
        badgeBox.addView(badge, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val check = FrameLayout(this)
        val checkFill = ImageView(this)
        checkFill.setImageResource(R.drawable.ic_check_fill)
        val checkLine = ImageView(this)
        checkLine.setImageResource(R.drawable.ic_check_line)
        checkLine.setColorFilter(dim, android.graphics.PorterDuff.Mode.SRC_IN)
        check.addView(checkFill, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        check.addView(checkLine, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        check.visibility = View.GONE
        badgeBox.addView(check, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        statusCheck = check
        card.addView(badgeBox, LinearLayout.LayoutParams(dp(78f), dp(78f)))
        val st = label("", 17f, text)
        st.typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        st.setPadding(dp(14f), 0, 0, 0)
        card.addView(st, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val clp = rowParams()
        clp.topMargin = dp(8f)
        clp.bottomMargin = dp(10f)
        setupBox.addView(card, clp)
        statusCard = card
        statusBadge = badge
        statusView = st

        buildHome(container)

        updateStatus()
        // Blikajici obrys ma barvu akcentu: po zmene profilu se nakresli znovu.
        onRefresh { if (blinkTarget != null && blinkColor != accent) blinkOutline(blinkTarget) }
    }

    /** Radek Galerie s obihajicim cervenomodrym obrysem (stejny pohyb jako u nahodneho stylu). */
    internal fun galleryRow(box: LinearLayout) {
        val at = box.childCount
        navRow(box, getString(R.string.gallery_nav), R.drawable.ic_nav_galerie, tint = true) { openGallery() }
        val row = box.getChildAt(at)
        box.removeViewAt(at)
        row.setPadding(dp(8f), 0, dp(8f), 0)
        val frame = FrameLayout(this)
        frame.addView(row, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val red = 0xFFFF3B30.toInt()
        val blue = 0xFF007AFF.toInt()
        val ring = RainbowRingView(this, intArrayOf(red, blue, red, blue, red), 14f)
        frame.addView(ring, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        // Obrys presahuje do okraje karty, aby obsah radku zustal zarovnany s ostatnimi.
        box.clipToPadding = false
        val lp = rowParams()
        lp.leftMargin = -dp(8f)
        lp.rightMargin = -dp(8f)
        box.addView(frame, lp)
    }

    /** Systemove zpet na hlavni obrazovce se nejdriv zepta (bublina se zavira driv, v BaseScreen). */
    override fun onBackRequested(): Boolean {
        confirmDialog(getString(R.string.leave_settings_confirm), getString(R.string.leave), getString(R.string.stay), true) { finish() }
        return true
    }

    /** Konec animace nadpisu bez uniku. */
    private fun stopLogo() {
        val a = logoSlide
        logoSlide = null
        a?.end()
        a?.removeAllUpdateListeners()
    }

    /** Dokud neni klavesnice aktivni (prvni spusteni), je vse krome nazvu a aktivace ztmavene. */
    private fun dimRest(on: Boolean) {
        val column = mainColumn ?: return
        val animate = dimmed != on && RustBridge.settings.animations
        dimmed = on
        for (i in 0 until column.childCount) {
            val v = column.getChildAt(i)
            if (v === titleView || v === gearsView || v === activationBlock) continue
            val target = if (on) 0.3f else 1f
            if (animate) v.animate().alpha(target).setDuration(400L).start() else { v.animate().cancel(); v.alpha = target }
        }
    }

    /** Neaktivni klavesnice: aktivace hned pod zkusebnim polem. Aktivni: na uvodu neni (je v Soukromi - Aplikace). */
    private fun placeActivation(active: Boolean) {
        val column = mainColumn ?: return
        val block = activationBlock ?: return
        block.visibility = if (active) View.GONE else View.VISIBLE
        if (block.parent == null) column.addView(block, column.indexOfChild(testCard) + 1, rowParams())
    }

    private fun updateStatus() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        val enabled = try {
            imm.enabledInputMethodList.any { it.packageName == packageName }
        } catch (_: Throwable) {
            false
        }
        val current = SystemSettings.Secure.getString(contentResolver, SystemSettings.Secure.DEFAULT_INPUT_METHOD) ?: ""
        val active = current.startsWith("$packageName/")
        placeActivation(active)
        dimRest(!active)
        statusView?.setText(
            when {
                active -> R.string.setup_status_active
                enabled -> R.string.setup_status_enabled
                else -> R.string.setup_status_disabled
            }
        )
        // Barva a symbol podle stavu; policko ma pruhledne pozadi v barve stavu a obrys.
        val tone = when {
            active -> DONE_GREEN
            enabled -> 0xFFF59E0B.toInt()
            else -> 0xFFEF4444.toInt()
        }
        statusBadge?.text = if (active) "" else if (enabled) "!" else "✕"
        statusCheck?.visibility = if (active) View.VISIBLE else View.GONE
        // Kdyz je klavesnice aktivni, kazde kolo se pri kazdem pootoceni toci nahodnym smerem.
        for (g in gearViews) g.randomDirection = active
        // Symbol bez vyplneneho kolecka: jen znak v barve stavu.
        statusBadge?.setTextColor(tone)
        statusCard?.background = android.graphics.drawable.GradientDrawable().apply {
            cornerRadius = dp(16f).toFloat()
            setColor((tone and 0x00FFFFFF) or 0x26000000)
            setStroke(dp(2f), tone)
        }
        enableMark?.setDone(enabled || active, markReady)
        selectMark?.setDone(active, markReady)
        markReady = true
        // Zbyvajici krok nastaveni blika obrysem: 1. povolit klavesnici v systemu, 2. vybrat ji; kdyz je vse hotove, zhasne.
        blinkOutline(if (active) (if (typedOnce) null else testField) else if (enabled) selectButton else enableButton)
        maybeIntro(active)
    }

    /** Obrys `target` blika (plynule pulzuje); null = nic neblika. Pri vypnutych animacich obrys jen sviti. */
    private fun blinkOutline(target: View?) {
        if (blinkTarget === target && (target == null || (blinkColor == accent && (blinkAnim != null || !RustBridge.settings.animations)))) return
        stopBlink()
        blinkColor = accent
        blinkTarget = target
        if (target == null) return
        val outline = android.graphics.drawable.GradientDrawable().apply {
            cornerRadius = dp(12f).toFloat()
            setColor(0)
            setStroke(dp(3f), accent)
        }
        target.foreground = outline
        val slow = target === testField
        if (RustBridge.settings.animations) {
            if (slow) {
                // Zkusebni pole: obrys i napoveda "Vyzkousej psani" pomalu pulsuji do barvy akcentu.
                hintAnim = ObjectAnimator.ofArgb(target as TextView, "hintTextColor", dim, accent).apply {
                    duration = 1200L
                    repeatMode = ValueAnimator.REVERSE
                    repeatCount = ValueAnimator.INFINITE
                    start()
                }
            }
            blinkAnim = ObjectAnimator.ofInt(outline, "alpha", 40, 255).apply {
                duration = if (slow) 1200L else 650L
                repeatMode = ValueAnimator.REVERSE
                repeatCount = ValueAnimator.INFINITE
                start()
            }
        }
    }

    private fun stopBlink() {
        blinkAnim?.cancel()
        blinkAnim = null
        hintAnim?.cancel()
        hintAnim = null
        testField?.setHintTextColor(dim)
        blinkTarget?.foreground = null
        blinkTarget = null
    }

    /** Obrys zkusebniho pole pomalu zhasne (po prvnim napsanem znaku); pak se blikani uz nevraci. */
    private fun fadeOutBlink() {
        val target = blinkTarget ?: return
        val d = target.foreground as? android.graphics.drawable.GradientDrawable
        blinkAnim?.cancel()
        blinkAnim = null
        hintAnim?.cancel()
        hintAnim = null
        testField?.setHintTextColor(dim)
        blinkTarget = null
        if (d == null) {
            target.foreground = null
            return
        }
        ValueAnimator.ofInt(d.alpha, 0).apply {
            duration = 900L
            addUpdateListener { d.alpha = it.animatedValue as Int }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (target.foreground === d) target.foreground = null
                }
            })
            start()
        }
    }
}
