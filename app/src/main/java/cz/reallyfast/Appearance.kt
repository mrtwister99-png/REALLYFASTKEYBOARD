package cz.reallyfast

import android.animation.ValueAnimator
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.PorterDuff
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.max

/**
 * Vzhled a rozlozeni. Nahore je pevna hlavicka: Zpet, Test, Ulozit a posuvnik se styly 1-5. Pod ni
 * jezdi seznam kategorii; po rozbaleni kategorie vyjede dole zivy nahled klavesnice ve skutecne velikosti.
 * Kazda kategorie ma az tri urovne (I, II, III); klepnuti na radek nastaveni ukaze napovedu a na nahledu
 * zablikne v barve akcentu to, co se meni (ostatni klavesy se ztlumi). Klepnuti na klavesu v nahledu
 * v kategorii 5 otevre nad ni bublinu s editorem znaku. Posledni kategorie (IV) je zamcena.
 * Tlacitko TEST zapne zkusebni rezim nahledu: klavesy reaguji jako na pravde (klepnuti i swipe)
 * a napsany text se ukazuje v radku nad nahledem; nic se nikam nezapisuje ani neuci.
 * "Nastavit" u male napovedy zapne nad klavesnici ovladac polohy napovedy; stejny ovladac nastavuje
 * i polohu hlavniho znaku.
 */
class AppearanceActivity : SettingsScreen() {

    /** Radky s vyberem stopy a animace slova (pro otevreni primo z novinek). */
    internal var traceKindRow: View? = null
    internal var wordKindRow: View? = null

    /** Jedna kategorie: nazev, zamcena?, builder pro kazdou uroven a popisky tlacitek urovni. */
    private class CatDef(
        val titleRes: Int,
        val levels: List<(LinearLayout) -> Unit>,
        val labels: List<String>,
        val showBar: Boolean,
        var locked: Boolean = false,
        /** Casti kategorie (vybrana je vzdy jedna); `levels` pak jdou po castech: vsechny urovne prvni, pak druhe... */
        val parts: List<Int> = emptyList(),
    )

    internal lateinit var preview: KeyboardView
    internal lateinit var previewBox: LinearLayout
    private lateinit var previewHost: LinearLayout
    internal lateinit var backBtn: View
    internal lateinit var backArrow: ChevronView
    internal lateinit var restoreBtn: FrameLayout
    internal lateinit var randomBtn: TextView
    internal lateinit var randomIcon: ImageView
    internal lateinit var shareIcon: ImageView
    internal lateinit var shareBtn: View
    internal lateinit var restoreIcon: RestoreIconView
    internal lateinit var saveBtn: TextView
    internal val slotViews = ArrayList<StyleSlotView>()
    internal var previewOpen = false
    internal var leaving = false
    private var slideAnim: ValueAnimator? = null

    // Zmeny vzhledu od otevreni obrazovky: Ulozit se rozsviti az po zmene.
    internal var lastSnap = ""
    internal var changedSinceSave = false

    /** Obrazovka je prave v popredi; jen tehdy smi zmeny nastaveni ukladat do profilu. */
    private var inFront = false
    /** Po obnove profilu se do nej automaticky neuklada, dokud uzivatel neco dalsiho nezmeni. */
    internal var holdAutosave = false
    internal var autosaving = false
    internal val autosaveRun = Runnable { autosaveNow() }

    // Vlastni styly (sloty 1-5).
    internal var chosenSlot = -1
    internal lateinit var rootView: View
    internal lateinit var testButton: TextView
    internal lateinit var testView: TextView
    internal lateinit var captionRow: LinearLayout
    internal lateinit var editBar: LinearLayout
    internal lateinit var hintPanel: LinearLayout
    internal lateinit var hintPad: KeyPad
    internal lateinit var hintTip: TextView
    internal lateinit var lockAllButton: TextView

    /** Rozpracovane zamky poloh (kod pozice -> [x, y]) behem nastavovani. */
    internal var adjLocks = HashMap<Int, FloatArray>()
    internal lateinit var hintSave: TextView
    internal var hintAdjustButton: TextView? = null
    internal var labelAdjustButton: TextView? = null
    internal lateinit var captionView: TextView
    internal var statusView: TextView? = null
    internal var cancelSwapView: TextView? = null
    private lateinit var tabScroll: ScrollView
    internal var extraOpen = false
    internal var expandedCat = -1
    /** Blok Rychle nastaveni: dotyk jeho radku ukaze nahled i bez otevrene kategorie. */
    private var quickBox: View? = null
    private var quickPreview = true
    private val catDefs = ArrayList<CatDef>()
    private val catCards = ArrayList<LinearLayout>()
    private val catBodies = ArrayList<LinearLayout>()
    private val catArrows = ArrayList<ChevronView>()
    private val catLevelBoxes = ArrayList<ArrayList<LinearLayout>>()
    private val catLevelBtns = ArrayList<ArrayList<TextView>>()
    private val catLevel = IntArray(8)
    private val catPart = IntArray(8)
    private val catPartBtns = ArrayList<ArrayList<TextView>>()
    private var swipeSample: RowSampleView? = null
    internal val pills = ArrayList<TextView>()
    internal var shownMode = MODE_LETTERS
    internal val hintRange = FloatArray(4)
    internal val fontPainters = ArrayList<() -> Unit>()
    internal val fontFaces = HashMap<String, Typeface>()

    /** Klic, jehoz ukazka uz zabliknula pred zapisem (zmizela klavesa), aby po zapisu nezablikla znovu. */
    private var spotDone = ""

    internal var testMode = false
    // Zkusebni rezim zapnuty sam kategoriemi 0-4 (tlacitko Test je jen v kategorii 5).
    internal var autoTest = false

    /** Uzivatel TEST vypnul: nahled na dotyk nereaguje a ukazky nebezi, dokud ho zase nezapne. */
    internal var testOff = false
    internal var lastTouchAt = 0L
    internal val ui = Handler(Looper.getMainLooper())
    internal var loopIdx = 0
    internal val loopRun = Runnable { runLoopStep() }
    // Waiting: za nazvem postupne naskakuji tecky (po 1 s), po treti zmizi a zacne se znovu.
    private var waitingTitle: TextView? = null
    private var waitingDots = 0
    private val dotsRun = object : Runnable {
        override fun run() {
            waitingDots = (waitingDots + 1) % 4
            waitingTitle?.text = buildString {
                append(getString(R.string.cat_waiting))
                repeat(waitingDots) { append(" .") }
            }
            ui.postDelayed(this, 1000L)
        }
    }
    internal val testTyped = StringBuilder()
    internal var testLeaving = false
    internal var imeVisible = false
    internal var adjusting = false
    internal var adjLabel = false
    /** Probiha uprava vysky radku (misto polohy znaku / napovedy). */
    internal var adjRows = false
    internal var adjOffsets = FloatArray(5)
    internal var rowEditButton: TextView? = null
    internal lateinit var rowArrows: LinearLayout
    internal lateinit var barEdit: BarEditView
    internal var sharing = false
    internal var adjBarDp = 44
    internal var saving = false
    internal var adjX = 1f
    internal var adjY = 0f

    /** Editor znaku (bublina nad klavesou) a kotva klavesy v okne - nahled se muze schovat za klavesnici. */
    internal var editor: Bubble? = null
    internal var editorKey: KeyboardView.Key? = null
    internal val editorKeyRect = Rect()
    internal val editorLayoutListener = ViewTreeObserver.OnGlobalLayoutListener { repositionEditor() }

    /** Cekajici prohozeni: puvodni kod pozice prvni klavesy a znak, ktery na ni ted je. */
    internal var pendingSrc = -1
    internal var pendingChar = ""

    // Akce tri tlacitek v radku nahledu (nastavuje editor klavesy).
    internal var editSwap: (() -> Unit)? = null
    internal var editOriginal: (() -> Unit)? = null
    internal var editSave: (() -> Unit)? = null
    internal var editMacro: (() -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.fitsSystemWindows = true
        lastSnap = RustBridge.settings.json.toString()

        // Pevna hlavicka: Zpet vlevo, Test a Ulozit vpravo, pod nimi posuvnik se styly.
        root.addView(buildHeader(), rowParams())

        // Obsah jezdi pod hlavickou. Obal ScrollView orezava, aby obsah nikdy nepreleznul hlavicku
        // (root neorezava kvuli slovu "Slovo", ktere se kresli nad klavesnici).
        val scrollHolder = FrameLayout(this)
        val scroll = ScrollView(this)
        tabScroll = scroll
        val container = contentColumn()
        scroll.addView(container, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        scrollHolder.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        root.addView(scrollHolder, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        // Zivy nahled: dole, ve skutecne velikosti klavesnice; vyjizdi plynule po rozbaleni kategorie.
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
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
        editButton(R.string.save, GREEN, false) { editSave }
        editButton(R.string.macro_short, PURPLE, false) { editMacro }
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

        // Slovo po tahu (styl "Slovo") pristane v urovni radku nahledu nad klavesnici: pohled smi kreslit nad sebe.
        box.clipChildren = false
        root.clipChildren = false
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
        root.addView(host, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        preview = kv
        previewBox = box
        previewHost = host
        rootView = root
        updatePreview()

        // Kdyz je otevrena skutecna klavesnice, nahled se schova - je videt ta prava. Behem upravy
        // klavesy se schova jen klavesnice nahledu, radek s tlacitky zustane nad skutecnou klavesnici.
        watchIme(root) {
            imeVisible = it
            applyImeLayout()
        }

        setContentView(root)
        build(container)
        // Z novinek: rovnou na vyber noveho efektu (jen pri prvnim vytvoreni obrazovky).
        val wanted = intent?.getStringExtra(EXTRA_EFFECT)
        if (savedInstanceState == null && wanted != null) window.decorView.post { if (!isFinishing) openEffect(wanted) }
        // Design z odkazu nebo QR od kamarada: nabidne se k potvrzeni (jen pri prvnim vytvoreni obrazovky).
        val incoming = intent?.getStringExtra(EXTRA_SHARE_CODE)
        if (savedInstanceState == null && incoming != null) window.decorView.post { if (!isFinishing) askIncomingDesign(incoming) }
    }

    /** Odchod z obrazovky: nahled nejdriv plynule zajede dolu a az potom se obrazovka zavre. */
    public override fun onBackRequested(): Boolean {
        if (!previewOpen || leaving) return false
        leaving = true
        if (testMode) stopTest()
        slidePreview(false)
        tabScroll.postDelayed({ finish() }, 300L)
        return true
    }

    override fun onResume() {
        super.onResume()
        inFront = true
        adoptChosenSlot()
        // Makro prirazene mezitim v Makrech je hned videt i na klavesach nahledu.
        if (::preview.isInitialized) {
            preview.resolveMacros()
            preview.invalidate()
        }
        val notice = {
            if (Lantern.smoke(this)) {
                extraOpen = true
                catDefs.lastOrNull()?.locked = false
                confirmDialog(getString(R.string.downgrade_done), getString(R.string.notice_ok), null, false, 0xFF22C55E.toInt()) { expandCat(6) }
            }
        }
        Lantern.onLit = notice
        // Postup dokonceny mimo tuhle obrazovku (psanim): zprava pocka sem.
        ui.post { notice() }
        ui.removeCallbacks(dotsRun)
        ui.postDelayed(dotsRun, 1000L)
        // Po navratu z plochy se zkusebni rezim kategorii obnovi (onPause ho vypina).
        if (::previewHost.isInitialized) autoTestIfNeeded()
    }

    override fun onPause() {
        // Odejiti z obrazovky ukonci nastavovani napovedy (bez ulozeni) i zkusebni rezim.
        if (adjusting) finishAdjust()
        if (testMode) stopTest()
        flushAutosave()
        inFront = false
        ui.removeCallbacks(loopRun)
        ui.removeCallbacks(dotsRun)
        Lantern.onLit = null
        super.onPause()
    }

    override fun onDestroy() {
        removeEditorListener()
        super.onDestroy()
    }

    // ------------------------------------------------------------------ nahled a zalozky

    /** Nahled ukazuje presne to, co klavesnice: tema, vysku, radu cislic, zaobleni, znaky... */
    private fun updatePreview() {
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

    override fun onSettingsChanged() {
        if (!inFront) {
            // Zmena prisla, kdyz byla obrazovka na pozadi (treba prepnuti profilu jinde): nepatri do naseho profilu.
            lastSnap = RustBridge.settings.json.toString()
        } else if (!autosaving) {
            trackChange()
            holdAutosave = false
            scheduleAutosave()
        }
        updateActions()
        updatePreview()
        holdPickerDemo()
        // Zmena, ktera prestavela klavesy (mezery, vyska...), rozehranou ukazku zrusila: rozbehne se znovu.
        if (::preview.isInitialized && loopWanted() && !preview.fingerRunning) restartLoop(250L)
        updateStatus()
        paintPills()
        paintSlots()
        for (f in fontPainters) f()
        if (adjusting && !adjLabel && !adjRows) refreshHintRange()
    }

    /** Prekresleni nahledu zrusi bublinu / listu variant: pri vyberu jejich barvy se po kazde zmene ukazou znovu (zive). */
    private fun holdPickerDemo() {
        if (!::previewHost.isInitialized || explicitTest() || adjusting || !previewOpen) return
        if (pickerKey == "popup_color") preview.holdPopup(true)
        if (pickerKey == "alts_color") preview.holdAlts(true)
    }

    override fun onSettingUpdated(key: String, value: Any) {
        // Zmena, kterou neni na staticke klavesnici videt, se ukaze kratkou ukazkou slova v nahledu.
        demoFor(key)
    }

    /** Klic nastaveni, jehoz vyber barvy je prave otevreny (prazdny = zadny). */
    internal var pickerKey = ""

    override fun onColorPickerState(key: String, open: Boolean) {
        if (open) pickerKey = key else if (pickerKey == key) pickerKey = ""
        // U barvy bubliny a listy ukazka s bodem stoji (drzi se bublina); po zavreni se zase rozbehne.
        if (::preview.isInitialized) {
            if (open && (key == "popup_color" || key == "alts_color")) preview.stopFinger()
            if (!open) restartLoop(400L)
        }
        if (::previewHost.isInitialized && !explicitTest() && !adjusting && previewOpen) {
            if (key == "popup_color") preview.holdPopup(open)
            if (key == "alts_color") preview.holdAlts(open)
        }
    }

    public override fun onSettingTouched(key: String, anchor: View) {
        showTip(key, anchor)
        // Rychle nastaveni lezi mimo kategorie: nahled se musi nejdriv vysunout, blikne se az potom.
        val opening = expandedCat < 0 && !quickPreview && inQuick(anchor)
        if (opening) {
            quickPreview = true
            applyImeLayout()
        }
        if (spotDone == key) {
            spotDone = ""
        } else if (demoKind(key) == DEMO_NONE && key !in NO_SPOT) {
            if (opening) preview.postDelayed({ spotFor(key) }, QUICK_OPEN_MS) else spotFor(key)
        }
    }

    private fun inQuick(v: View): Boolean {
        var p: Any? = v
        while (p is View) {
            if (p === quickBox) return true
            p = p.parent
        }
        return false
    }

    /** Skutecna klavesnice otevrena = nahled schovany; jinak je nahled videt, kdyz je rozbalena kategorie, pri testu a pri uprave klavesy. */
    internal fun applyImeLayout() {
        if (leaving) return
        val editing = editor != null
        val want = (testMode || expandedCat >= 0 || quickPreview || editing) && !(imeVisible && !editing)
        preview.visibility = if (imeVisible && editing) View.GONE else View.VISIBLE
        slidePreview(want)
    }

    /** Plynule vyjede (nebo zajede) nahled dole: vyska obalu se animuje, nahled ma behem toho pevnou vysku. */
    private fun slidePreview(show: Boolean) {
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

    internal fun setEditing() {
        applyEditBar()
        if (adjusting) testButton.visibility = View.GONE else applyTestButton()
        applyImeLayout()
    }

    /** Tlacitka editoru jsou videt porad v Konfiguraci klavesnice; radek s popiskem nahledu tam je jen pri testu. */
    internal fun applyEditBar() {
        val show = !adjusting && (expandedCat == CAT_KEYS || editor != null)
        editBar.visibility = if (show) View.VISIBLE else View.GONE
        captionRow.visibility = if (show && !testMode) View.GONE else View.VISIBLE
    }

    // ------------------------------------------------------------------ zkusebni rezim nahledu

    // ------------------------------------------------------------------ opakovana ukazka animaci (kategorie 3 a 4)

    internal fun restartLoop(delay: Long) {
        ui.removeCallbacks(loopRun)
        if (loopWanted()) ui.postDelayed(loopRun, delay) else if (::preview.isInitialized) preview.stopFinger()
    }

    /**
     * Posluchac zkusebniho rezimu: jen vypisuje do pole nahledu. Zadne uceni, slovnik, schranka ani
     * diktovani; ostatni udalosti (gesta, kurzor, nabidky, pinch) se ignoruji.
     */
    internal val testListener = object : KeyboardView.Listener {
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

        override fun onKeyHold(key: KeyboardView.Key) {
            key.holdMacro?.let { testAppend(it.text) }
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

    // ------------------------------------------------------------------ poloha male napovedy a hlavniho znaku

    /** Zamcene rady pri vstupu do editoru (pro Zrusit) a zda se upravy ulozily. */
    internal var origLocks = BooleanArray(5)
    internal var rowsSaved = false

    // ------------------------------------------------------------------ obsah

    private fun build(container: LinearLayout) {
        // Kategorie 0.-5. + Waiting (IV) jako posledni zamcena. Kazda ma az tri urovne I, II, III.
        extraOpen = Lantern.lit(this)
        val roman = listOf("I", "II", "III")
        catDefs.add(CatDef(R.string.cat_fast, listOf { buildFastLevel(it) }, roman, showBar = false))
        catDefs.add(CatDef(R.string.cat_layout, listOf({ buildLayoutDims(it) }, { buildLayoutPos(it) }, { buildLayoutBottom(it) }), roman, showBar = true)) 
        catDefs.add(CatDef(R.string.cat_colors, listOf({ buildColors1(it) }, { buildColors2(it) }, { buildColors3(it) }), roman, showBar = true))
        catDefs.add(CatDef(R.string.cat_tap_anim, listOf({ buildTap1(it) }, { buildTap2(it) }, { buildTap3(it) }), roman, showBar = true))     
        catDefs.add(CatDef(
            R.string.cat_swipe,
            listOf(
                { buildTail1(it) }, { buildTail2(it) }, { buildTail3(it) },
                { buildTrace1(it) }, { buildTrace2(it) }, { buildTrace3(it) },
                { buildWord1(it) }, { buildWord2(it) }, { buildWord3(it) },
            ),
            roman, showBar = true, parts = listOf(R.string.swipe_part_tail, R.string.swipe_part_trace, R.string.swipe_part_word),
        ))
        catDefs.add(CatDef(R.string.cat_keys, listOf { buildCatKeys(it) }, roman, showBar = false))
        catDefs.add(CatDef(R.string.cat_waiting, listOf { buildCatWaiting(it) }, listOf("IV"), showBar = true, locked = !extraOpen))
        // Uplne nahore samostatne automaticke ukladani, pod nim Rychle nastaveni a az pak kategorie.
        switchRow(cardBox(container), R.string.autosave_style, "autosave_style", hintRes = R.string.autosave_style_hint)
        val quick = section(container, getString(R.string.sec_quick_setup), upper = false)
        quickBox = quick
        presetRow(quick)
        sliderRow(quick, R.string.key_height, "key_height_dp", 40, 72, 1) { getString(R.string.unit_dp, it) }
        switchRow(quick, R.string.show_number_row, "show_number_row")
        sliderRow(quick, R.string.key_text_size, "key_text_percent", 70, 200, 1) { getString(R.string.unit_percent, it) }
        colorRow(quick, R.string.custom_key, "custom_key", allowAuto = true)
        colorRow(quick, R.string.custom_background, "custom_background")
        colorRow(quick, R.string.accent_color, "accent_color")
        for ((i, d) in catDefs.withIndex()) buildCategory(container, i, d)
        for (i in catDefs.indices) paintCatCard(i)
        updateActions()
        applyPickMode()
        paintPills()
        applyTestButton()
        applyImeLayout()
        autoTestIfNeeded()
    }

    /** Jedna kategorie: hlavicka, tlacitka urovni I / II / III a pod nimi obsah vybrane urovne (sklada se az pri prvnim zobrazeni). */
    private fun buildCategory(container: LinearLayout, index: Int, def: CatDef) {
        val card = cardBox(container)
        (card.layoutParams as LinearLayout.LayoutParams).topMargin = dp(12f)
        val head = LinearLayout(this)
        head.gravity = Gravity.CENTER_VERTICAL
        head.minimumHeight = dp(56f)
        head.setPadding(dp(16f), dp(8f), dp(16f), dp(8f))
        val titleView = label(getString(def.titleRes), 16f)
        if (def.titleRes == R.string.cat_waiting) waitingTitle = titleView
        // Ikona kategorie (bila carova, barvi se jako text); bez ikony zustane volne misto, at nazvy stoji pod sebou.
        val icon = ImageView(this)
        val picture = categoryIcon(def.titleRes)
        if (picture != 0) icon.setImageResource(picture)
        icon.setColorFilter(text, PorterDuff.Mode.SRC_IN)
        head.addView(icon, LinearLayout.LayoutParams(dp(38f), dp(38f)).also { it.rightMargin = dp(8f) })
        head.addView(titleView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val arrow = ChevronView(this, true, dim)
        head.addView(arrow, LinearLayout.LayoutParams(dp(28f), dp(28f)))
        card.addView(head, rowParams())
        val body = LinearLayout(this)
        body.orientation = LinearLayout.VERTICAL
        body.visibility = View.GONE
        val btns = ArrayList<TextView>()
        val partBtns = ArrayList<TextView>()
        if (def.parts.isNotEmpty()) {
            val row = LinearLayout(this)
            row.setPadding(dp(16f), dp(2f), dp(16f), dp(8f))
            for ((p, res) in def.parts.withIndex()) {
                val b = label(getString(res), 14f)
                b.gravity = Gravity.CENTER
                b.setPadding(dp(4f), dp(10f), dp(4f), dp(10f))
                b.setOnClickListener { catPart[index] = p; showLevel(index, 0) }
                partBtns.add(b)
                val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                if (p > 0) lp.leftMargin = dp(6f)
                row.addView(b, lp)
            }
            body.addView(row, rowParams())
            val sample = RowSampleView(this, ONLY_TAIL)
            swipeSample = sample
            fontPainters.add { if (sample.isShown) sample.refresh() }
            val slp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            slp.setMargins(dp(4f), 0, dp(4f), dp(8f))
            body.addView(sample, slp)
        }
        if (def.showBar) {
            val bar = LinearLayout(this)
            bar.gravity = Gravity.CENTER_VERTICAL
            bar.setPadding(0, dp(2f), 0, dp(10f))
            for (j in 0 until minOf(def.levels.size, def.labels.size)) {
                val b = label(def.labels[j], 15f)
                b.typeface = Typeface.DEFAULT_BOLD
                b.gravity = Gravity.CENTER
                b.minWidth = dp(54f)
                b.setPadding(dp(14f), dp(9f), dp(14f), dp(9f))
                b.setOnClickListener { showLevel(index, j) }
                btns.add(b)
                val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                lp.rightMargin = dp(8f)
                bar.addView(b, lp)
            }
            body.addView(bar, rowParams())
        }
        val boxes = ArrayList<LinearLayout>()
repeat(def.levels.size) {
    val lb = LinearLayout(this)
            lb.orientation = LinearLayout.VERTICAL
            lb.visibility = View.GONE
            body.addView(lb, rowParams())
            boxes.add(lb)
        }
        card.addView(body, rowParams())
        catCards.add(card)
        card.background = null
        catBodies.add(body)
        catArrows.add(arrow)
        catLevelBoxes.add(boxes)
        catLevelBtns.add(btns)
        catPartBtns.add(partBtns)
        head.setOnClickListener {
            if (def.locked) { notice(R.string.tab_locked); return@setOnClickListener }
            if (expandedCat == index) collapseCat(index) else expandCat(index)
        }
    }

    /**
     * Otevre Swipe na prislusne casti, nastavi dany efekt a ukaze okno s vyberem, ve kterem hned bezi ukazka.
     */
    private fun openEffect(which: String) {
        val index = catDefs.indexOfFirst { it.titleRes == R.string.cat_swipe }
        if (index < 0) return
        val trace = which == EFFECT_DRAW
        expandCat(index)
        catPart[index] = if (trace) 1 else 2
        showLevel(index, 0)
        if (trace) updateAll("trail_extra" to "draw", "trail_lift" to false) else updateAll("swipe_glow" to true, "glow_style" to "pixel")
        (if (trace) traceKindRow else wordKindRow)?.performClick()
    }

    /** Zobrazi uroven `lv` kategorie `index` (obsah se postavi pri prvnim zobrazeni). */
    private fun showLevel(index: Int, lv: Int) {
        catLevel[index] = lv
        val def = catDefs[index]
        val shown = if (def.parts.isEmpty()) lv else catPart[index] * def.labels.size + lv
        if (def.parts.isNotEmpty()) swipeSample?.part = ONLY_TAIL + catPart[index]
        for ((j, b) in catLevelBoxes[index].withIndex()) {
            b.visibility = if (j == shown) View.VISIBLE else View.GONE
            if (j == shown && b.childCount == 0) def.levels[j](b)
        }
        paintCatCard(index)
        paintPills()
    }

    /**
     * Pozadi karty kategorie: zavrena = prechod zleva doprava mezi sedou a modrou (sude karty ze tmave sede do svetle modre,
     * liche z tmave modre do svetle sede); otevrena kategorie s urovnemi (1.-4.) = prechod shora dolu podle urovne
     * (I zelenosedou, II oranzovosedou, III cervenosedou) do barvy karty.
     */
    private fun categoryIcon(titleRes: Int): Int = when (titleRes) {
        R.string.cat_fast -> R.drawable.ic_zakladni_nastaveni
        R.string.cat_layout -> R.drawable.ic_velikost_pozice
        R.string.cat_colors -> R.drawable.ic_barvy
        R.string.cat_tap_anim -> R.drawable.ic_po_klepnuti
        R.string.cat_swipe -> R.drawable.ic_nav_swipe
        R.string.cat_keys -> R.drawable.ic_konfigurace_klavesnice
        R.string.cat_waiting -> R.drawable.ic_waiting
        else -> 0
    }

    private fun paintCatCard(index: Int) {
        val open = expandedCat == index
        val def = catDefs[index]
        val g = if (open && def.showBar && def.titleRes != R.string.cat_waiting) {
            val tone = when (catLevel[index]) { 0 -> 0xFF3A5A3C.toInt(); 1 -> 0xFF66503A.toInt(); else -> 0xFF633B3B.toInt() }
            GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(tone, card))
        } else {
            val cols = if (index % 2 == 0) intArrayOf(0xFF26262C.toInt(), 0xFF2E4A68.toInt()) else intArrayOf(0xFF1F3552.toInt(), 0xFF38383F.toInt())
            GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, cols)
        }
        g.cornerRadius = dp(16f).toFloat()
        catCards[index].background = g
    }

    private fun expandCat(index: Int) {
        for (i in catBodies.indices) { if (i != index) collapseCat(i) }
        expandedCat = index
        // Ukazky v Po klepnuti a Swipe maji bezet na klavesnici s pismeny, ne na cislech ci symbolech.
        if (index == CAT_TAP || index == CAT_SWIPE) ensureLettersForDemo()
        animateArrow(index, true)
        paintCatCard(index)
        catBodies[index].visibility = View.VISIBLE
        // Vzdy se zacina prvni casti a prvni urovni.
        catPart[index] = 0
        showLevel(index, 0)
        // Konfigurace klaves: test zhasne, klepnuti na klavesu ji upravuje.
        if (index == CAT_KEYS && testMode) stopTest()
        autoTestIfNeeded()
        applyImeLayout()
        tabScroll.post { tabScroll.smoothScrollTo(0, max(0, catCards[index].top - dp(8f))) }
    }

    /** Sipka otevrene kategorie: pomalu se otoci o 45 stupnu, pak se zvetsi na 150 % a zabarvi do akcentu. */
    private fun animateArrow(index: Int, open: Boolean) {
        val a = catArrows[index]
        a.animate().cancel()
        if (open) {
            a.animate().rotation(45f).setDuration(700L).setInterpolator(DecelerateInterpolator()).withEndAction {
                if (expandedCat == index) {
                    a.outline = accent
                    a.animate().scaleX(1.5f).scaleY(1.5f).setDuration(220L).start()
                    // Sipka se zleva doprava vyplni zlutou a vyleti jiskry (stejne jako u radku na hlavni obrazovce).
                    a.fillTo(true, ChevronView.YELLOW, true)
                }
            }.start()
        } else {
            // Nejdriv se otoci zpet o 45 stupnu, teprve potom se zmensi a zabarvi.
            a.animate().rotation(0f).setDuration(450L).setInterpolator(DecelerateInterpolator()).withEndAction {
                if (expandedCat != index) {
                    a.outline = dim
                    a.animate().scaleX(1f).scaleY(1f).setDuration(220L).start()
                    a.fillTo(false, ChevronView.YELLOW, false)
                }
            }.start()
        }
    }

    private fun collapseCat(index: Int) {
        if (index !in catBodies.indices) return
        catBodies[index].visibility = View.GONE
        animateArrow(index, false)
        if (expandedCat == index) {
            expandedCat = -1
            autoTestIfNeeded()
        }
        paintCatCard(index)
        applyImeLayout()
    }

    // ------------------------------------------------------------------ zive ukazky a napoveda k radkum

    // ------------------------------------------------------------------ vlastni styly (sloty)

    internal fun paintPills() {
        val a = accent
        val onA = if (Theme.luminance(a) > 0.55f) 0xFF111113.toInt() else 0xFFFFFFFF.toInt()
        fun paint(p: TextView, on: Boolean) {
            p.background = if (on) selectedPill(a, dp(12f).toFloat()) else rounded(field, dp(12f).toFloat())
            p.setTextColor(if (on) onA else text)
        }
        val order = listOf(MODE_LETTERS, MODE_SYMBOLS, MODE_SYMBOLS2)
        for ((i, p) in pills.withIndex()) paint(p, order[i] == shownMode)
        for ((i, btns) in catLevelBtns.withIndex()) {
            for ((j, b) in btns.withIndex()) paint(b, j == catLevel[i])
        }
        for ((i, btns) in catPartBtns.withIndex()) {
            for ((j, b) in btns.withIndex()) paint(b, j == catPart[i])
        }
        // Tlacitko TEST: zapnuty test sviti zlute (vypln a mekka zare), vypnuty je zhasnuty (jen tlumeny obrys).
        testButton.background = if (testMode) {
            rounded(ChevronView.YELLOW, dp(18f).toFloat()).apply { setStroke(dp(3f), TEST_HALO) }
        } else {
            rounded(0, dp(18f).toFloat()).apply { setStroke(dp(1.5f), dim) }
        }
        testButton.setTextColor(if (testMode) 0xFF111113.toInt() else dim)
        testButton.isSelected = testMode
        hintAdjustButton?.setTextColor(a)
        labelAdjustButton?.setTextColor(a)
    }

    internal fun updateStatus() {
        val swapping = pendingSrc >= 0
        statusView?.text = if (swapping) getString(R.string.layout_status_swap, pendingChar) else ""
        statusView?.visibility = if (swapping) View.VISIBLE else View.GONE
        cancelSwapView?.visibility = if (swapping) View.VISIBLE else View.GONE
    }

    internal companion object {
        const val EXTRA_EFFECT = "show_effect"
        const val EXTRA_SHARE_CODE = "share_code"
        const val EFFECT_DRAW = "draw"
        const val EFFECT_PIXEL = "pixel"
        const val STYLE_SLOTS = 5
        const val TEST_WORDS = 3
        /** Pruhledna zluta zare kolem rozsviceneho tlacitka TEST. */
        const val TEST_HALO = 0x66FFD60A
        const val AUTOSAVE_MS = 900L
        const val UI_PREFS = "appearance_ui"
        const val KEY_CHOSEN_SLOT = "chosen_slot"
        /** Znaky pri podrzeni; musi sedet s MAX_HOLD_ALTS a MAX_PUNCT_ALTS v layout.rs. */
        const val MAX_ALTS_EDIT = 3
        const val MAX_PUNCT_ALTS = 5

        const val CAT_TAP = 3
        const val CAT_SWIPE = 4
        const val CAT_KEYS = 5
        const val USER_IDLE_MS = 3000L

        const val DEMO_NONE = 0
        const val DEMO_TAP = 1
        const val DEMO_PAINT = 2
        const val DEMO_POPUP = 3
        const val DEMO_ALTS = 4
        const val DEMO_PRESS = 5
        const val DEMO_SWIPE = 6
        const val DEMO_GLOW = 8
        const val DEMO_FONT = 9

        /** Plynule meneny rozmer: pri tazeni posuvniku klavesy neblikaji (zmena je videt sama). */
        /** Doba vysunuti nahledu, nez ma smysl v nem blikat. */
        const val QUICK_OPEN_MS = 360L
        val NO_SPOT: Set<String> = setOf(
            "preset", "bar_height_dp",
        )

        /** Napoveda k radkum nastaveni: klic -> text. */
        val TIPS: Map<String, Int> = mapOf(
            "show_number_row" to R.string.tip_number_row,
            "number_divider" to R.string.number_divider_hint,
            "key_shadow" to R.string.key_shadow_hint,
            "special_outline" to R.string.special_outline_hint,
            "language" to R.string.tip_language,
            "layout" to R.string.tip_layout,
            "key_height_dp" to R.string.tip_key_height,
            "key_width_dp" to R.string.tip_key_width,
            "digit_key_color2" to R.string.tip_digit_colors2,
            "digit_text_color2" to R.string.tip_digit_colors2,
            "digit_outline_color2" to R.string.tip_digit_colors2,
            "key_radius_dp" to R.string.tip_key_radius,
            "key_gap_dp" to R.string.tip_key_gap,
            "row_gap_dp" to R.string.tip_row_gap,
            "key_text_percent" to R.string.tip_key_text,
            "hint_percent" to R.string.tip_hint_size,
            "key_font" to R.string.tip_key_font,
            "label_weight" to R.string.tip_label_weight,
            "digit_weight" to R.string.tip_digit_weight,
            "macro_key" to R.string.tip_macro_key,
            "hint_color" to R.string.tip_hint_color,
            "custom_background" to R.string.tip_colors_base,
            "custom_key" to R.string.tip_colors_base,
            "custom_text" to R.string.tip_colors_base,
            "outline_color" to R.string.tip_outline_color,
            "outline_width_dp" to R.string.tip_outline_width,
            "accent_color" to R.string.tip_accent,
            "key_popup" to R.string.key_popup_hint,
            "animations" to R.string.animations_hint,
            "popup_color" to R.string.tip_popup_color,
            "alts_color" to R.string.tip_alts_color,
            "digit_key_color" to R.string.tip_digit_colors,
            "digit_text_color" to R.string.tip_digit_colors,
            "background_color2" to R.string.tip_colors2,
            "key_color2" to R.string.tip_colors2,
            "text_color2" to R.string.tip_colors2,
            "outline_color2" to R.string.tip_colors2,
            "neon_color2" to R.string.tip_colors2,
            "trail_color2" to R.string.tip_colors2,
            "glow_color2" to R.string.tip_colors2,
            "tap_text_color2" to R.string.tip_colors2,
            "outline_tap_color2" to R.string.tip_colors2,
            "tap_effect" to R.string.tip_tap_effect,
            "neon_color" to R.string.tip_neon_color,
            "tap_key_color" to R.string.tip_tap_plain_color,
            "tap_text_color" to R.string.tip_tap_text,
            "outline_tap_color" to R.string.tip_outline_tap,
            "swipe_trail" to R.string.tip_swipe_trail,
            "trail_style" to R.string.tip_trail_style,
            "trail_color" to R.string.tip_trail_color,
            "trail_width_dp" to R.string.tip_trail_width,
            "swipe_glow" to R.string.tip_swipe_glow,
            "glow_style" to R.string.tip_glow_style,
            "glow_color" to R.string.tip_glow_color,
            "passed_text_color" to R.string.tip_passed,
            "outline_passed_color" to R.string.tip_passed,
        )


        /** Mapy maker na klavesach (podrzeni; `key_macros` je jen ze starsich nastaveni); rusi se spolecne. */
        val MACRO_MAPS = arrayOf("key_macros", "key_macros_hold")
        const val BLUE = 0xFF3B82F6.toInt()
        const val ORANGE = 0xFFF59E0B.toInt()
        const val GREEN = 0xFF22C55E.toInt()
        const val PURPLE = 0xFFA855F7.toInt()
    }
}



