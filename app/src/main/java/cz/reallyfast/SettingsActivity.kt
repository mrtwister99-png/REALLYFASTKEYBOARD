package cz.reallyfast

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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


/** Klavesnice zada o povoleni mikrofonu (sluzba o nej pozadat nemuze). */
const val EXTRA_REQUEST_MIC = "request_mic"

/**
 * Hlavni obrazovka: jazyk a zkusebni pole, par rychlych nastaveni, rozcestnik na podobrazovky a aktivace
 * klavesnice. Dokud klavesnice neni aktivni, je aktivace hned pod zkusebnim polem; pak se presune uplne dolu.
 */
class SettingsActivity : SettingsScreen() {

    private companion object {
        const val TITLE_MS = 900L
        const val TITLE_BRAKE_AT = 0.7f

        /** Po doleteni se logo1 a logo2 stridaji nad zakladem po 1 s; po 10 prepnutich (10 s) zustane vzdy videt logo1. */
        const val LOGO_FLIP_MS = 1000L
        const val LOGO_FLIPS = 10

        /**
         * Nadpis: prvnich 70 % drahy rovnomerne, zbytek zpomaluje (kvadraticky) az do klidu; casy jsou zvolene tak,
         * aby na styku rychlost navazovala (rovnomerna cast zabere ~54 % casu).
         */
        val TITLE_SLIDE = android.animation.TimeInterpolator { f ->
            val linearTime = 1f / (1f + (1f - TITLE_BRAKE_AT) * 2f / TITLE_BRAKE_AT)
            if (f < linearTime) {
                TITLE_BRAKE_AT * f / linearTime
            } else {
                val u = (f - linearTime) / (1f - linearTime)
                TITLE_BRAKE_AT + (1f - TITLE_BRAKE_AT) * (1f - (1f - u) * (1f - u))
            }
        }
    }

    private var animateTitle = false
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
    /** Tlacitko, jehoz obrys prave bliká (krok nastaveni, ktery zbyva), a jeho animace. */
    private var blinkTarget: View? = null
    private var blinkAnim: ObjectAnimator? = null
    private var enableMark: StepMark? = null
    private var selectMark: StepMark? = null
    private var markReady = false
    private var logoTop: ImageView? = null
    private var logoAlt: ImageView? = null
    private var logoSlide: ValueAnimator? = null
    private var logoFlips = 0
    private val logoFlip = object : Runnable {
        override fun run() {
            val a = logoTop ?: return
            val b = logoAlt ?: return
            logoFlips++
            val second = logoFlips % 2 == 1
            a.visibility = if (second) View.INVISIBLE else View.VISIBLE
            b.visibility = if (second) View.VISIBLE else View.INVISIBLE
            if (logoFlips < LOGO_FLIPS) a.postDelayed(this, LOGO_FLIP_MS)
        }
    }

    // ------------------------------------------------------------------ zivotni cyklus

    /** Posune stranku tak, aby cele testovaci pole bylo videt (po prekresleni, az ma novou vysku). */
    private fun keepVisible(v: View) {
        v.post { v.requestRectangleOnScreen(android.graphics.Rect(0, 0, v.width, v.height + dp(12f)), false) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        animateTitle = true
        val scroll = ScrollView(this)
        scroll.setBackgroundColor(bg)
        // Okraje podle systemovych list i otevrene klavesnice, aby se obsah dal posunout nad ni.
        scroll.setOnApplyWindowInsetsListener { v, insets ->
            val i = insets.getInsets(android.view.WindowInsets.Type.systemBars() or android.view.WindowInsets.Type.ime())
            v.setPadding(i.left, i.top, i.right, i.bottom)
            testField?.takeIf { it.isFocused }?.let { keepVisible(it) }
            android.view.WindowInsets.CONSUMED
        }
        val container = contentColumn()
        scroll.addView(container, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        setContentView(scroll)
        build(container)
        if (intent?.getBooleanExtra(EXTRA_REQUEST_MIC, false) == true) ensureMicrophone()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (intent?.getBooleanExtra(EXTRA_REQUEST_MIC, false) == true) ensureMicrophone()
    }

    private var swipeCount: android.widget.TextView? = null

    private fun showSwipeCount() {
        swipeCount?.text = getString(R.string.swipe_count_badge, SwipeStats.count(this))
    }

    override fun onResume() {
        showSwipeCount()
        super.onResume()
        // Po navratu na obrazovku se stridani loga znovu rozbehne (pokud uz neprobiha vjezd).
        if (logoSlide == null) logoTop?.let {
            logoFlips = 0
            it.removeCallbacks(logoFlip)
            it.postDelayed(logoFlip, LOGO_FLIP_MS)
        }
        updateStatus()
    }

    override fun onPause() {
        stopBlink()
        stopLogo()
        super.onPause()
    }

    override fun onDestroy() {
        stopLogo()
        logoTop = null
        logoAlt = null
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) updateStatus()
    }

    // ------------------------------------------------------------------ obsah

    private fun build(container: LinearLayout) {
        // Nadpis: zaklad stoji porad; logo1 a logo2 (stejne platno 1700x650) lezi presne nad nim ve stejnem
        // FrameLayoutu (stejna velikost, FIT_XY, stejne zmenseni pri dekodovani).
        val logoW = dp(220f)
        val sample = logoSample(R.drawable.zaklad, logoW)
        val base = logoBitmap(R.drawable.zaklad, sample)
        val logoH = if (base != null && base.width > 0) logoW * base.height / base.width else logoW * 650 / 1700
        val frame = FrameLayout(this)
        frame.contentDescription = getString(R.string.app_name)
        fun layer(bmp: Bitmap?): ImageView {
            val v = ImageView(this)
            v.scaleType = ImageView.ScaleType.FIT_XY
            v.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            if (bmp != null) v.setImageBitmap(bmp)
            frame.addView(v, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            return v
        }
        layer(base)
        val top = layer(logoBitmap(R.drawable.logo1, sample))
        val alt = layer(logoBitmap(R.drawable.logo2, sample))
        alt.visibility = View.INVISIBLE
        logoTop = top
        logoAlt = alt
        val hlp = LinearLayout.LayoutParams(logoW, logoH)
        hlp.bottomMargin = dp(4f)
        container.addView(frame, hlp)
        // Dve ozubena kola vpravo nahore (velke a male), tocici se pomalu a stejnou rychlosti; lezi nad ostatnimi prvky.
        val gears = FrameLayout(this)
        gears.clipChildren = false
        container.clipChildren = false
        val bigGear = GearView(this, R.drawable.ic_gear_big, dim, 30, 98)
        val blp = FrameLayout.LayoutParams(dp(110f), dp(104f), Gravity.TOP or Gravity.END)
        blp.topMargin = dp(86f) - logoH - dp(4f)
        blp.rightMargin = dp(19f)
        gears.addView(bigGear, blp)
        val smallGear = GearView(this, R.drawable.ic_gear_small, dim, 284, 440)
        val slp = FrameLayout.LayoutParams(dp(55f), dp(54f), Gravity.TOP or Gravity.END)
        slp.topMargin = dp(33f) - logoH - dp(4f)
        slp.rightMargin = dp(3f)
        gears.addView(smallGear, slp)
        gearViews = listOf(bigGear, smallGear)
        container.addView(gears, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0))
        if (animateTitle) {
            // logo1 a logo2 vyjedou zprava za okrajem obrazovky a dolete nad zaklad; pak se stridaji (jen pri vytvoreni obrazovky).
            animateTitle = false
            val from = resources.displayMetrics.widthPixels.toFloat()
            top.translationX = from
            alt.translationX = from
            val a = ValueAnimator.ofFloat(from, 0f)
            a.duration = TITLE_MS
            a.interpolator = TITLE_SLIDE
            a.startDelay = 60L
            a.addUpdateListener {
                val x = it.animatedValue as Float
                top.translationX = x
                alt.translationX = x
            }
            a.addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (logoSlide !== animation) return
                    logoSlide = null
                    logoFlips = 0
                    top.postDelayed(logoFlip, LOGO_FLIP_MS)
                }
            })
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
        val onAccent = if (Theme.luminance(accent) > 0.55f) 0xFF111113.toInt() else 0xFFFFFFFF.toInt()
        val curLang = UiLang.get(this)
        for ((code, caption) in listOf(UiLang.CS to "CZ", UiLang.EN to "EN")) {
            val on = code == curLang
            val pill = TextView(this)
            pill.text = caption
            pill.gravity = Gravity.CENTER
            pill.typeface = android.graphics.Typeface.DEFAULT_BOLD
            pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            pill.setTextColor(if (on) onAccent else text)
            pill.background = if (on) selectedPill(accent, dp(15f).toFloat()) else rounded(field, dp(15f).toFloat())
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

        // Par nejcastejsich voleb pro rychle nastaveni; stejne radky zustavaji i ve Vzhledu a rozlozeni.
        box = section(container, getString(R.string.sec_quick), upper = false)
        sliderRow(box, R.string.key_height, "key_height_dp", 48, 72, 1) { getString(R.string.unit_dp, it) }
        switchRow(box, R.string.show_number_row, "show_number_row")
        sliderRow(box, R.string.key_text_size, "key_text_percent", 70, 200, 1) { getString(R.string.unit_percent, it) }
        colorRow(box, R.string.custom_key, "custom_key", allowAuto = true)
        colorRow(box, R.string.custom_background, "custom_background")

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
        badge.setTextColor(0xFF10B981.toInt())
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

        // Podobrazovky nastaveni
        box = cardBox(container).also { (it.layoutParams as LinearLayout.LayoutParams).topMargin = dp(26f) }
        navRow(box, getString(R.string.appearance_open), R.drawable.ic_nav_vzhled, tint = true) { startActivity(Intent(this, AppearanceActivity::class.java)) }
        // Vedle "Swipe" pocet slov napsanych tahem; klepnuti na cislo ho na chvili popise.
        val count = label("", 15f, dim)
        count.setPadding(dp(8f), dp(10f), dp(12f), dp(10f))
        count.setOnClickListener {
            val n = SwipeStats.count(this)
            android.widget.Toast.makeText(this, resources.getQuantityString(R.plurals.swipe_count_total, n, n), android.widget.Toast.LENGTH_SHORT).show()
        }
        swipeCount = count
        showSwipeCount()
        navRow(box, getString(R.string.swipe_open), R.drawable.ic_nav_swipe, tint = true, badge = count) { startActivity(Intent(this, SwipeActivity::class.java)) }
        navRow(box, getString(R.string.macros_open), R.drawable.maskot) { startActivity(Intent(this, MacrosActivity::class.java)) }
        navRow(box, getString(R.string.dictionary_open), R.drawable.ic_nav_slovnik, tint = true) { startActivity(Intent(this, DictionaryActivity::class.java)) }
        navRow(box, getString(R.string.voice_open), R.drawable.ic_nav_hlas, tint = true) { startActivity(Intent(this, VoiceActivity::class.java)) }
        navRow(box, getString(R.string.typing_open), R.drawable.ic_nav_psani, tint = true) { startActivity(Intent(this, TypingActivity::class.java)) }
        navRow(box, getString(R.string.backup_open), R.drawable.ic_nav_zaloha, tint = true) { startActivity(Intent(this, BackupActivity::class.java)) }
        navRow(box, getString(R.string.sec_about), R.drawable.ic_nav_o_aplikaci, tint = true) { startActivity(Intent(this, AboutActivity::class.java)) }

        updateStatus()
    }

    /** Systemove zpet na hlavni obrazovce se nejdriv zepta (bublina se zavira driv, v BaseScreen). */
    override fun onBackRequested(): Boolean {
        confirmDialog(getString(R.string.leave_settings_confirm), getString(R.string.leave), getString(R.string.stay), true) { finish() }
        return true
    }

    /** Zmenseni pri dekodovani (mocnina 2), aby obrazek nebyl zbytecne vetsi nez `targetW` px; stejne pro vsechny vrstvy. */
    private fun logoSample(id: Int, targetW: Int): Int {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeResource(resources, id, o)
        var sample = 1
        while (o.outWidth > 0 && o.outWidth / (sample * 2) >= targetW) sample *= 2
        return sample
    }

    private fun logoBitmap(id: Int, sample: Int): Bitmap? = try {
        BitmapFactory.decodeResource(resources, id, BitmapFactory.Options().apply { inSampleSize = sample })
    } catch (_: Throwable) {
        null
    }

    /** Konec animace nadpisu bez uniku: animator i odlozene prepnuti pryc, logo1 zustane na miste nad zakladem. */
    private fun stopLogo() {
        val a = logoSlide
        logoSlide = null
        a?.removeAllListeners()
        a?.removeAllUpdateListeners()
        a?.cancel()
        logoTop?.removeCallbacks(logoFlip)
        logoTop?.let {
            it.translationX = 0f
            it.visibility = View.VISIBLE
        }
        logoAlt?.let {
            it.translationX = 0f
            it.visibility = View.INVISIBLE
        }
    }

    /** Neaktivni klavesnice: aktivace hned pod zkusebnim polem. Aktivni: uplne dole. */
    private fun placeActivation(active: Boolean) {
        val column = mainColumn ?: return
        val block = activationBlock ?: return
        val now = column.indexOfChild(block)
        val top = column.indexOfChild(testCard) + 1
        if (now >= 0 && (if (active) now == column.childCount - 1 else now == top)) return
        if (now >= 0) column.removeViewAt(now)
        column.addView(block, if (active) column.childCount else top, rowParams())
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
        statusView?.setText(
            when {
                active -> R.string.setup_status_active
                enabled -> R.string.setup_status_enabled
                else -> R.string.setup_status_disabled
            }
        )
        // Barva a symbol podle stavu; policko ma pruhledne pozadi v barve stavu a obrys.
        val tone = when {
            active -> 0xFF10B981.toInt()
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
        // Zbyvajici krok nastaveni bliká obrysem: 1. povolit klavesnici v systemu, 2. vybrat ji; kdyz je vse hotove, zhasne.
        blinkOutline(if (active) (if (typedOnce) null else testField) else if (enabled) selectButton else enableButton)
    }

    /** Obrys `target` bliká (plynule pulzuje); null = nic nebliká. Pri vypnutych animacich obrys jen svítí. */
    private fun blinkOutline(target: View?) {
        if (blinkTarget === target && (target == null || blinkAnim != null || !RustBridge.settings.animations)) return
        stopBlink()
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
