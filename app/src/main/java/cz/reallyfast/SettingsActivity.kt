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

/** Jak dlouho se zatmi a zase rozsviti obrazovka kolem otazniku. */
private const val COVER_MS = 400L

private const val NEWS_PREFS = "news"
/** S novym obsahem okna se cislo zvedne, aby otaznik zase upozornil. */
private const val NEWS_SEEN = "seen_3"

/** Novy efekt: nazev, kde se pouziva a klic pro `AppearanceActivity.openEffect`. */
private class NewsEffect(val name: Int, val kind: Int, val key: String)

private val NEWS_EFFECTS = listOf(
    NewsEffect(R.string.tap_effect_rubber, R.string.cat_tap_anim, "tap:rubber"),
    NewsEffect(R.string.tap_effect_shape, R.string.cat_tap_anim, "tap:shape"),
    NewsEffect(R.string.trail_style_neon, R.string.swipe_part_tail, "tail:neon"),
    NewsEffect(R.string.trail_style_ribbon, R.string.swipe_part_tail, "tail:ribbon"),
    NewsEffect(R.string.trail_style_bolt, R.string.swipe_part_tail, "tail:bolt"),
    NewsEffect(R.string.trail_kind_smoke, R.string.swipe_part_trace, "trace:smoke"),
    NewsEffect(R.string.trail_kind_lines, R.string.swipe_part_trace, "trace:lines"),
    NewsEffect(R.string.glow_style_turn, R.string.swipe_part_word, "word:turn"),
    NewsEffect(R.string.glow_style_stars, R.string.swipe_part_word, "word:stars"),
)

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
    internal var testField: EditText? = null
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
    /** Odjezdy a prijezdy polozek teto obrazovky. */
    private var motion: HomeMotion? = null
    private var inFront = false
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
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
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

    /**
     * Okno otazniku o dvou strankach: kde co hledat a co je noveho. Zavrit jde az na druhe tlacitkem OK.
     */
    private fun showNews(onClose: (() -> Unit)? = null) {
        newsSeen()
        fun page(): LinearLayout {
            val column = LinearLayout(this)
            column.orientation = LinearLayout.VERTICAL
            column.setPadding(dp(24f), dp(12f), dp(24f), 0)
            return column
        }
        val find = page()
        find.addView(HelpDot(this), LinearLayout.LayoutParams(dp(48f), dp(48f)).also {
            it.gravity = Gravity.CENTER_HORIZONTAL
            it.bottomMargin = dp(14f)
        })
        find.addView(label(getString(R.string.find_body), 16f, NEWS_TEXT).also { it.setLineSpacing(0f, 1.2f) })
        val column = page()
        column.addView(label(getString(R.string.news_body), 16f, NEWS_TEXT))
        val holder = LinearLayout(this)
        holder.orientation = LinearLayout.VERTICAL
        holder.addView(find, rowParams())
        holder.addView(column, rowParams())
        val number = label("", 12f, dim).also { it.gravity = Gravity.CENTER }
        holder.addView(number, rowParams().also { it.topMargin = dp(16f) })
        val scroll = ScrollView(this)
        scroll.addView(holder)
        val dialog = android.app.AlertDialog.Builder(this)
            .setTitle(R.string.find_title)
            .setView(scroll)
            .setPositiveButton(R.string.intro_next, null)
            .setNegativeButton(R.string.intro_back, null)
            .setCancelable(false)
            .create()
        // Odkaz: cely radek je podtrzeny a da se na nej klepnout.
        fun link(caption: String, open: () -> Unit) {
            val line = label("$caption  \u203A", 16f, HELP_YELLOW)
            line.gravity = Gravity.CENTER_VERTICAL
            line.minHeight = dp(48f)
            line.paintFlags = line.paintFlags or android.graphics.Paint.UNDERLINE_TEXT_FLAG
            line.setOnClickListener { open() }
            column.addView(line, rowParams())
        }
        link(getString(R.string.news_gallery)) { openGallery() }
        column.addView(label(getString(R.string.news_effects), 16f, NEWS_TEXT).also { it.setPadding(0, dp(10f), 0, 0) }, rowParams())
        // Nove efekty vedou na svuj vyber s ukazkou.
        for (effect in NEWS_EFFECTS) {
            link(getString(R.string.news_effect, getString(effect.name), getString(effect.kind))) {
                dialog.dismiss()
                onClose?.invoke()
                startActivity(Intent(this, AppearanceActivity::class.java).putExtra(AppearanceActivity.EXTRA_EFFECT, effect.key))
            }
        }
        dialog.show()
        frameDialog(dialog, HELP_YELLOW)
        val next = dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE)
        val back = dialog.getButton(android.app.AlertDialog.BUTTON_NEGATIVE)
        var last = false
        fun show(second: Boolean) {
            last = second
            dialog.setTitle(if (second) R.string.news_title else R.string.find_title)
            find.visibility = if (second) View.GONE else View.VISIBLE
            column.visibility = if (second) View.VISIBLE else View.GONE
            back.visibility = if (second) View.VISIBLE else View.INVISIBLE
            next.setText(if (second) R.string.notice_ok else R.string.intro_next)
            number.text = getString(R.string.intro_page_of, if (second) 2 else 1, 2)
            scroll.scrollTo(0, 0)
        }
        next.setOnClickListener {
            if (!last) {
                show(true)
            } else {
                dialog.dismiss()
                onClose?.invoke()
            }
        }
        back.setOnClickListener { show(false) }
        show(false)
    }

    /** Po aktivaci klavesnice: stranky uvitani, prijezd obrazovky a otaznik s novinkami. Kazde jen jednou. */
    private fun maybeIntro(active: Boolean) {
        window.decorView.removeCallbacks(introLater)
        if (!active || introDialog != null || spotlight != null || motion?.arriving == true) return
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
                val m = motion
                if (m == null) showSpotlight() else m.arrive { if (!isFinishing && !isDestroyed) showSpotlight() }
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
                val old = spotlight
                spotlight = null
                if (old != null) {
                    if (canSlide()) old.animate().alpha(0f).setDuration(COVER_MS).withEndAction { (old.parent as? ViewGroup)?.removeView(old) }.start()
                    else (old.parent as? ViewGroup)?.removeView(old)
                }
                updateStatus()
            }
        }
        spotlight = cover
        // Pod tmou blika jen otaznik.
        stopBlink()
        pulseNews(target)
        if (canSlide()) {
            cover.alpha = 0f
            cover.animate().alpha(1f).setDuration(COVER_MS).start()
        }
        addContentView(cover, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }

    override fun onResume() {
        super.onResume()
        inFront = true
        updateStatus()
        motion?.comeBack()
        // Profily se mohly zmenit na jine obrazovce.
        paintProfiles?.invoke()
    }

    override fun onPause() {
        inFront = false
        stopBlink()
        stopLogo()
        super.onPause()
    }

    override fun onDestroy() {
        window.decorView.removeCallbacks(introLater)
        introDialog?.dismiss()
        introDialog = null
        motion?.stop()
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
        val subtitle = label(getString(R.string.settings_subtitle), 14f, dim)
        container.addView(subtitle)

        if (!RustBridge.isLoaded) {
            val warn = label(getString(R.string.core_missing), 14f, danger)
            warn.setPadding(0, dp(12f), 0, 0)
            container.addView(warn)
        }

        // Prvni blok: jen jazyk a zkusebni pole. Odsazeni shora drzi kartu pod ozubenymi koly.
        val box = cardBox(container).also { (it.layoutParams as LinearLayout.LayoutParams).topMargin = dp(50f) }
        testCard = box
        mainColumn = container
        motion = HomeMotion(container, logo, subtitle, box)
        // Prepinac jazyka aplikace CZ / EN (vychozi cesky), hned nahore.
        val langRow = LinearLayout(this)
        langRow.gravity = Gravity.END or Gravity.CENTER_VERTICAL
        val curLang = UiLang.get(this)
        // Zlute "?" vlevo: co je noveho.
        val news = HelpDot(this)
        news.contentDescription = getString(R.string.news_title)
        news.setOnClickListener { showNews() }
        newsDot = news
        // Pred uvitanim jeste ne: otaznik zacne pulzovat, az se kolem nej setmi.
        if (Intro.stage(this) != Intro.PAGES) pulseNews(news)
        langRow.addView(news, LinearLayout.LayoutParams(dp(34f), dp(34f)))
        langRow.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        val codes = listOf(UiLang.CS, UiLang.EN)
        val langBar = StateBar(this, listOf("CZ", "EN")) { i ->
            UiLang.set(this, codes[i])
            // Kour stihne dojet, nez se obrazovka postavi znovu.
            window.decorView.postDelayed({ if (!isDestroyed) recreate() }, if (RustBridge.settings.animations) SmokeLayout.SWITCH_MS else 0L)
        }
        langBar.contentDescription = getString(R.string.ui_language)
        langBar.select(codes.indexOf(curLang))
        langRow.addView(langBar, LinearLayout.LayoutParams(dp(120f), dp(34f)))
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
        navRow(box, getString(R.string.gallery_nav), R.drawable.ic_nav_galerie, tint = true) { leaveFor(box) { openGallery() } }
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

    /** Polozky odjedou (`left` doleva, `chosen` posledni doprava) a teprve potom se otevre dalsi stranka. */
    internal fun leaveFor(chosen: View, left: List<View> = emptyList(), open: () -> Unit) {
        val m = motion ?: return open()
        closeIme()
        m.leave(chosen, left, { inFront && !isFinishing && !isDestroyed }, open)
    }

    /** Otevre obrazovku; kdyz uz vse odjelo, bez systemoveho prechodu. */
    internal fun openPage(page: Intent) {
        startActivity(page)
        if (motion?.away == true) @Suppress("DEPRECATION") overridePendingTransition(0, 0)
    }

    internal val leaving: Boolean get() = motion?.away == true

    /** Systemove zpet na hlavni obrazovce se nejdriv zepta (bublina se zavira driv, v BaseScreen). */
    override fun onBackRequested(): Boolean {
        if (leaving) return true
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
        // Pred uvitanim je videt jen nazev, ozubena kola a aktivace, po aktivaci jen kola.
        if (Intro.stage(this) == Intro.PAGES) {
            motion?.hide(activationBlock)
            if (active) {
                stopLogo()
                motion?.hideTitle()
            }
        }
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
        blinkOutline(if (active) (if (typedOnce || spotlight != null) null else testField) else if (enabled) selectButton else enableButton)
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
