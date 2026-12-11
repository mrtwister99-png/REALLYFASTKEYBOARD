package cz.reallyfast

import android.animation.ValueAnimator
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.PorterDuff
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random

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
    private var previewOpen = false
    private var leaving = false
    private var slideAnim: ValueAnimator? = null

    // Zmeny vzhledu od otevreni obrazovky: Ulozit se rozsviti az po zmene.
    internal var lastSnap = ""
    internal var changedSinceSave = false
    /** Po obnove profilu se do nej automaticky neuklada, dokud uzivatel neco dalsiho nezmeni. */
    internal var holdAutosave = false
    internal var autosaving = false
    internal val autosaveRun = Runnable { autosaveNow() }

    // Vlastni styly (sloty 1-5).
    internal var chosenSlot = -1
    internal lateinit var rootView: View
    private lateinit var testButton: TextView
    private lateinit var testView: TextView
    internal lateinit var captionRow: LinearLayout
    internal lateinit var editBar: LinearLayout
    private lateinit var hintPanel: FrameLayout
    private lateinit var hintPad: HintPad
    private lateinit var hintSave: TextView
    internal var hintAdjustButton: TextView? = null
    internal var labelAdjustButton: TextView? = null
    private lateinit var captionView: TextView
    internal var statusView: TextView? = null
    internal var cancelSwapView: TextView? = null
    private lateinit var tabScroll: ScrollView
    internal var extraOpen = false
    private var expandedCat = -1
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
    private var swipeSample: SwipeSampleView? = null
    internal val pills = ArrayList<TextView>()
    internal var shownMode = KeyboardView.MODE_LETTERS
    internal val hintRange = FloatArray(4)
    internal val fontPainters = ArrayList<() -> Unit>()
    private val fontFaces = HashMap<String, Typeface>()

    /** Klic, jehoz ukazka uz zabliknula pred zapisem (zmizela klavesa), aby po zapisu nezablikla znovu. */
    private var spotDone = ""

    private var testMode = false
    // Zkusebni rezim zapnuty sam kategoriemi 0-4 (tlacitko Test je jen v kategorii 5).
    private var autoTest = false
    private var lastTouchAt = 0L
    internal val ui = Handler(Looper.getMainLooper())
    private var loopIdx = 0
    private val loopRun = Runnable { runLoopStep() }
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
    private val testTyped = StringBuilder()
    private var testLeaving = false
    private var imeVisible = false
    internal var adjusting = false
    private var adjLabel = false
    /** Probiha uprava vysky radku (misto polohy znaku / napovedy). */
    private var adjRows = false
    private var adjOffsets = FloatArray(5)
    internal var rowEditButton: TextView? = null
    private lateinit var rowHint: TextView
    private lateinit var barEdit: BarEditView
    private var sharing = false
    private var adjBarDp = 44
    private var saving = false
    private var adjX = 1f
    private var adjY = 0f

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
        root.setBackgroundColor(bg)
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
        // Napoveda k uprave radku (jen v tomto rezimu): nad nahledem, misto popisku.
        val rh = label(getString(R.string.row_edit_hint), 12f, dim)
        rh.visibility = View.GONE
        captionRow.addView(rh, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        rowHint = rh
        // Tlacitka editoru klavesy: behem upravy nahrazuji popisek a napsany text.
        val bar = LinearLayout(this)
        bar.visibility = View.GONE
        fun editButton(textRes: Int, color: Int, first: Boolean, onClick: () -> Unit) {
            val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            if (!first) lp.leftMargin = dp(6f)
            bar.addView(outlinedButton(textRes, color, onClick), lp)
        }
        editButton(R.string.swap_short, BLUE, true) { editSwap?.invoke() }
        editButton(R.string.original_short, ORANGE, false) { editOriginal?.invoke() }
        editButton(R.string.save, GREEN, false) { editSave?.invoke() }
        editButton(R.string.macro_short, PURPLE, false) { editMacro?.invoke() }
        val blp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        blp.leftMargin = dp(8f)
        captionRow.addView(bar, blp)
        editBar = bar
        box.addView(captionRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        // Ovladac polohy male napovedy (jen v rezimu nastavovani): kruh s kulickou + tlacitko Ulozit.
        val panel = FrameLayout(this)
        panel.visibility = View.GONE
        val pad = HintPad(this) { x, y ->
            adjX = x
            adjY = y
            if (adjLabel) preview.setLabelOverride(x, y) else preview.setHintOverride(x, y)
        }
        panel.addView(pad, FrameLayout.LayoutParams(dp(156f), dp(156f), Gravity.CENTER))
        val save = label(getString(R.string.save), 15f, GREEN)
        save.typeface = Typeface.DEFAULT_BOLD
        save.gravity = Gravity.CENTER
        save.setPadding(dp(22f), dp(11f), dp(22f), dp(11f))
        save.background = outline(GREEN)
        save.setOnClickListener { saveAdjust() }
        val slp = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.END or Gravity.CENTER_VERTICAL)
        slp.rightMargin = dp(22f)
        panel.addView(save, slp)
        box.addView(panel, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(170f)))
        hintPanel = panel
        hintPad = pad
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
        kv.addOnLayoutChangeListener { _, _, top, _, _, _, _, _, _ -> kv.overflowTop = 2 * (top - captionRow.top) + dp(80f) }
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
    }

    /** Pevna hlavicka: Zpet (vlevo), Test a Ulozit (vpravo) a pod nimi posuvnik se styly 1-5 (nejvyse pul sirky). */
    private fun buildHeader(): LinearLayout {
        val header = LinearLayout(this)
        header.orientation = LinearLayout.VERTICAL
        header.setBackgroundColor(bg)
        header.setPadding(dp(14f), dp(10f), dp(14f), dp(6f))
        // Zpet vlevo, Test / Obnovit / Ulozit vpravo (pevne ke krajum, ne pres pruznou mezeru).
        // Jeden vodorovny radek: Zpet vlevo, pruzna mezera, Test / Obnovit / Ulozit vpravo (nic se neprekryva).
        val top = LinearLayout(this)
        top.orientation = LinearLayout.HORIZONTAL
        top.gravity = Gravity.CENTER_VERTICAL
        val right = LinearLayout(this)
        right.gravity = Gravity.CENTER_VERTICAL
        // Zpetna sipka: tlacitko zustane stat, sipka z nej po klepnuti vystreli doleva.
        val back = FrameLayout(this)
        back.clipChildren = false
        val arrow = chevron(false, 42f, text, back = true)
        arrow.contentDescription = getString(R.string.back)
        back.addView(arrow, FrameLayout.LayoutParams(dp(48f), dp(42f)))
        back.setOnClickListener { if (arrow.isEnabled) playBack(arrow) { if (!onBackRequested()) finish() else arrow.returnHome() } }
        arrow.setOnClickListener { back.performClick() }
        backBtn = back
        backArrow = arrow
        top.clipChildren = false
        header.clipChildren = false
        top.addView(back, LinearLayout.LayoutParams(dp(48f), dp(42f)))
        top.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        val test = label(getString(R.string.preview_test), 13f)
        test.typeface = Typeface.DEFAULT_BOLD
        test.letterSpacing = 0.08f
        test.gravity = Gravity.CENTER
        test.setPadding(dp(20f), 0, dp(20f), 0)
        test.setOnClickListener { if (testMode) stopTest() else startTest() }
        testButton = test
        val tlp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(42f))
        tlp.rightMargin = dp(8f)
        right.addView(test, tlp)
        // R: uplne nahodny styl (barvy, tvary, efekty); vratit ho jde tlacitkem Obnovit nebo dalsim R.
        val rnd = label("", 17f)
        rnd.typeface = Typeface.DEFAULT_BOLD
        rnd.gravity = Gravity.CENTER
        rnd.contentDescription = getString(R.string.style_random)
        rnd.setOnClickListener {
            // Potvrzeni: nahodny styl prepise vsechny barvy aktualniho vzhledu, at to nikdo neudela omylem.
            confirmDialog(getString(R.string.style_random_confirm), getString(R.string.style_random_do), getString(R.string.cancel), false, accent) {
                // Nejdriv se vse tise vyrandomizuje (bez ztlumeni a bez ukazek), az pak se rozbehne animace.
                randomStyle()
                shakeIcon(randomIcon)
                rnd.postDelayed({
                    confetti(rnd)
                    afterRandomDemo()
                }, 150L)
            }
        }
        randomBtn = rnd
        val rndLp = LinearLayout.LayoutParams(dp(42f), dp(42f))
        rndLp.rightMargin = dp(8f)
        // Kolem R bezi duhovy obrys: nabehne dokola, odbehne do nuly a znovu.
        val rndHolder = FrameLayout(this)
        rndHolder.addView(rnd, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        // Ikona kostky (obrazek), barvi se podle motivu; klepnuti propusti na tlacitko pod ni.
        val rIcon = ImageView(this)
        rIcon.setImageResource(R.drawable.ic_random)
        rIcon.setPadding(dp(8f), dp(8f), dp(8f), dp(8f))
        rIcon.setColorFilter(text, PorterDuff.Mode.SRC_IN)
        randomIcon = rIcon
        rndHolder.addView(rIcon, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        rndHolder.addView(RainbowRingView(this), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        right.addView(rndHolder, rndLp)
        // Sdilet: zkopiruje kod soucasneho designu (Rychle, rozlozeni a pismo, barvy, animace po kliknuti, swipe) do schranky.
        // Jen obrys kolecka (bez vyplne), stejne jako u Obnovit; barva obrysu se nastavuje v updateActions.
        val share = FrameLayout(this)
        share.contentDescription = getString(R.string.share_design)
        val sIcon = ImageView(this)
        sIcon.setImageResource(R.drawable.ic_share)
        sIcon.setPadding(dp(9f), dp(9f), dp(9f), dp(9f))
        sIcon.setColorFilter(text, PorterDuff.Mode.SRC_IN)
        sIcon.translationX = -1f
        shareIcon = sIcon
        share.addView(sIcon, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        share.setOnClickListener {
            // Ikona se nejdriv otoci o 360 stupnu, teprve pak se otevre sdileni.
            if (!sharing) {
                sharing = true
                val ic = shareIcon
                ic.animate().cancel()
                ic.rotation = 0f
                ic.animate().rotation(360f).setDuration(450L).setInterpolator(AccelerateDecelerateInterpolator()).withEndAction {
                    ic.rotation = 0f
                    sharing = false
                    shareDesign()
                }.start()
            }
        }
        shareBtn = share
        val shareLp = LinearLayout.LayoutParams(dp(42f), dp(42f))
        shareLp.rightMargin = dp(8f)
        right.addView(share, shareLp)
        // Obnova profilu: nedokonceny kruh se sipkou na konci; po zeptani nacte do vybraneho profilu vychozi vzhled.
        val restore = FrameLayout(this)
        val ricon = RestoreIconView(this, text)
        restore.contentDescription = getString(R.string.style_restore)
        restore.addView(ricon, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        restore.setOnClickListener { askRestoreSlot() }
        restoreBtn = restore
        restoreIcon = ricon
        val rlp0 = LinearLayout.LayoutParams(dp(42f), dp(42f))
        rlp0.rightMargin = dp(8f)
        right.addView(restore, rlp0)
        val s = SaveButton(this)
        s.text = getString(R.string.save)
        s.setTextColor(text)
        s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        s.gravity = Gravity.CENTER
        s.typeface = Typeface.DEFAULT_BOLD
        s.setPadding(dp(24f), 0, dp(24f), 0)
        saveBtn = s
        // Po ulozeni se tlacitko zvetsi a barvy (zelena zleva, zluta zprava) ho zaplni jako vrchni vrstva.
        right.clipChildren = false
        s.setOnClickListener {
            if (saveSlot()) {
                // Tlacitko se zvetsi, zleva nabiha zelena a zprava zluta do stredu, pak se vrati do normalu.
                s.animate().cancel()
                s.animate().scaleX(1.3f).scaleY(1.3f).setDuration(200L).start()
                s.play(1000L) { s.animate().scaleX(1f).scaleY(1f).setDuration(260L).start() }
            }
        }
        right.addView(s, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(42f)))
        top.addView(right, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(42f)))
        header.addView(top, rowParams())

        val bar = LinearLayout(this)
        bar.gravity = Gravity.CENTER
        val size = dp(40f)
        for (i in 0 until STYLE_SLOTS) {
            val v = StyleSlotView(this, (i + 1).toString(), size)
            v.contentDescription = getString(R.string.style_slot_n, i + 1)
            v.setOnClickListener { pickSlot(i) }
            slotViews.add(v)
            val lp = LinearLayout.LayoutParams(size, size)
            if (i > 0) lp.leftMargin = dp(10f)
            bar.addView(v, lp)
        }
        val remembered = getSharedPreferences(UI_PREFS, MODE_PRIVATE).getInt(KEY_CHOSEN_SLOT, -1)
        // Vzdy je vybrany nejaky profil (vychozi prvni), aby bylo jasne, co se upravuje.
        chosenSlot = (0 until STYLE_SLOTS).firstOrNull { slotMatches(it) }
            ?: remembered.takeIf { it in 0 until STYLE_SLOTS } ?: 0
        val plp = rowParams()
        plp.topMargin = dp(6f)
        header.addView(bar, plp)
        paintSlots()
        updateActions()
        return header
    }

    /** Odchod z obrazovky: nahled nejdriv plynule zajede dolu a az potom se obrazovka zavre. */
    override fun onBackRequested(): Boolean {
        if (!previewOpen || leaving) return false
        leaving = true
        if (testMode) stopTest()
        slidePreview(false)
        tabScroll.postDelayed({ finish() }, 300L)
        return true
    }

    override fun onResume() {
        super.onResume()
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
        previewBox.setBackgroundColor(theme.background)
    }

    override fun onSettingsChanged() {
        if (!autosaving) {
            trackChange()
            holdAutosave = false
            scheduleAutosave()
        }
        updateActions()
        updatePreview()
        holdPickerDemo()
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

    override fun onSettingWillUpdate(key: String, value: Any) {
        // Zmizi-li kvuli zmene klavesy (rada cislic, tlacitko), zablikne jejich misto jeste pred zapisem.
        val removed = key == "macro_key" && value == "hidden"
        if (removed) {
            spotFor(key)
            spotDone = key
        }
    }

    /** Klic nastaveni, jehoz vyber barvy je prave otevreny (prazdny = zadny). */
    private var pickerKey = ""

    override fun onColorPickerState(key: String, open: Boolean) {
        if (open) pickerKey = key else if (pickerKey == key) pickerKey = ""
        if (::previewHost.isInitialized && !explicitTest() && !adjusting && previewOpen) {
            if (key == "popup_color") preview.holdPopup(open)
            if (key == "alts_color") preview.holdAlts(open)
        }
    }

    override fun onSettingTouched(key: String, anchor: View) {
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
    private fun applyImeLayout() {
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

    /** Radek nahledu: pri uprave klavesy tri tlacitka, jinak napsany text a TEST. */
    internal fun setEditing(on: Boolean) {
        editBar.visibility = if (on) View.VISIBLE else View.GONE
        captionView.visibility = if (on) View.GONE else View.VISIBLE // tlacitka dostanou celou sirku radku
        testView.visibility = if (on) View.GONE else View.VISIBLE
        if (adjusting) testButton.visibility = View.GONE else applyTestButton()
        applyImeLayout()
    }

    /** Vyber klavesy v nahledu funguje porad, jen ne v zkusebnim rezimu a pri nastavovani napovedy. */
    private fun applyPickMode() {
        preview.onKeyPick = if (!testMode && !adjusting) { key -> onPick(key) } else null
    }

    // ------------------------------------------------------------------ zkusebni rezim nahledu

    private fun applyTestButton() {
        testButton.visibility = if (expandedCat == CAT_KEYS && !adjusting) View.VISIBLE else View.GONE
    }

    /** Mimo kategorii Klavesy (a mimo prave upravovane polozky) je nahled v zkusebnim rezimu: jde na nem psat. */
    private fun autoTestIfNeeded() {
        if (leaving || adjusting || editor != null) return
        // Bez otevrene kategorie (hned po vstupu) i v kategoriich 0-4 jde na nahledu psat.
        if (expandedCat < CAT_KEYS || expandedCat == CAT_EXTRA) {
            if (!testMode) {
                startTest()
                autoTest = testMode
            }
        } else if (autoTest && testMode) {
            stopTest()
        }
        applyTestButton()
        restartLoop(900L)
    }

    private fun explicitTest() = testMode && !autoTest

    private fun userTouched() {
        lastTouchAt = SystemClock.uptimeMillis()
        ui.removeCallbacks(loopRun)
        // Po dopsani (3 s bez doteku) se ukazka znovu rozbehne.
        restartLoop(USER_IDLE_MS)
    }

    // ------------------------------------------------------------------ opakovana ukazka animaci (kategorie 3 a 4)

    /** Ukazka bezi dokola jen v kategoriich animaci, kdyz je nahled otevreny a nic jineho se nedeje. */
    private fun loopWanted(): Boolean =
        (expandedCat == CAT_TAP || expandedCat == CAT_SWIPE) && previewOpen && !leaving && !adjusting && editor == null && !explicitTest() && !imeVisible

    private fun restartLoop(delay: Long) {
        ui.removeCallbacks(loopRun)
        if (loopWanted()) ui.postDelayed(loopRun, delay) else if (::preview.isInitialized) preview.stopFinger()
    }

    /** Dve slova za sebou dokola: FAZT a ahoj (98 %), jednou za cas NEČUM (2 %). */
    private fun loopWord(): String {
        if (Random.nextInt(100) < 2) return "NE\u010cUM"
        return if (loopIdx++ % 2 == 0) "FAZT" else "ahoj"
    }

    /** Slovo ukazky swipu: ahoj, jednou ze sta (1 %) NECUM. */
    private fun swipeWord(): String = if (Random.nextInt(100) < 1) "NE\u010cUM" else "ahoj"

    private fun runLoopStep() {
        if (!loopWanted()) return
        val idle = SystemClock.uptimeMillis() - lastTouchAt
        if (idle < USER_IDLE_MS) {
            ui.postDelayed(loopRun, USER_IDLE_MS - idle + 50L)
            return
        }
        // Dalsi kolo az po dobehnuti vsech animaci.
        val again = { restartLoop(200L) }
        if (expandedCat == CAT_TAP) preview.demoFingerTap(loopWord(), again) else preview.demoFingerSwipe(swipeWord(), again)
    }

    private fun startTest() {
        if (adjusting) return
        currentBubble?.hide(immediate = true)
        cancelSwap()
        testMode = true
        clearTestRow()
        // Swipe se dekoduje jen v pismenech.
        if (shownMode != KeyboardView.MODE_LETTERS) {
            shownMode = KeyboardView.MODE_LETTERS
            preview.setMode(KeyboardView.MODE_LETTERS)
        }
        preview.listener = testListener
        applyImeLayout()
        preview.swipeAllowed = true
        // Zapne zkusebni rezim a zaregistruje geometrii nahledu pro swipe decoder.
        preview.previewTouch = true
        applyPickMode()
        testButton.text = getString(R.string.preview_back)
        paintPills()
    }

    private fun stopTest() {
        testMode = false
        autoTest = false
        applyImeLayout()
        preview.previewTouch = false
        preview.swipeAllowed = false
        preview.listener = null
        preview.shiftState = KeyboardView.SHIFT_OFF
        clearTestRow()
        applyPickMode()
        testButton.text = getString(R.string.preview_test)
        paintPills()
    }

    /** Pridani textu do zkusebniho pole (poslednich ~300 znaku). */
    private fun testAppend(t: String) {
        // Predchozi tri slova uz odjizdeji: nove pismeno zacina na prazdnem radku.
        if (testLeaving) clearTestRow()
        testTyped.append(t)
        if (testTyped.length > 300) testTyped.delete(0, testTyped.length - 300)
        testView.text = testTyped.toString()
        // Po dokonceni tretiho slova (nasleduje mezera) vsechna odjedou doprava za okraj.
        if (testTyped.endsWith(" ") && testTyped.trim().split(Regex("\\s+")).size >= TEST_WORDS) {
            testLeaving = true
            testView.animate().translationX(captionRow.width.toFloat()).alpha(0f)
                .setStartDelay(350L).setDuration(450L).setInterpolator(AccelerateInterpolator())
                .withEndAction { clearTestRow() }.start()
        }
    }

    /** Vyprazdni radek zkusebniho psani a vrati ho na misto. */
    private fun clearTestRow() {
        testLeaving = false
        testView.animate().setListener(null)
        testView.animate().cancel()
        testView.translationX = 0f
        testView.alpha = 1f
        testTyped.setLength(0)
        testView.text = ""
    }

    /**
     * Posluchac zkusebniho rezimu: jen vypisuje do pole nahledu. Zadne uceni, slovnik, schranka ani
     * diktovani; ostatni udalosti (gesta, kurzor, nabidky, pinch) se ignoruji.
     */
    private val testListener = object : KeyboardView.Listener {
        private fun afterLetter() {
            if (preview.shiftState == KeyboardView.SHIFT_ONCE) preview.shiftState = KeyboardView.SHIFT_OFF
        }

        override fun onPressFeedback(key: KeyboardView.Key) {}

        override fun onKeyTap(key: KeyboardView.Key) {
            when (key.kind) {
                KeyboardView.KIND_CHAR -> {
                    val macro = key.macro
                    val upper = preview.shiftState != KeyboardView.SHIFT_OFF && preview.mode == KeyboardView.MODE_LETTERS
                    testAppend(macro?.text ?: if (upper) key.label.uppercase() else key.label)
                    afterLetter()
                }
                KeyboardView.KIND_SPACE -> testAppend(" ")
                KeyboardView.KIND_BACKSPACE -> if (testTyped.isNotEmpty()) {
                    testTyped.setLength(testTyped.length - Character.charCount(Character.codePointBefore(testTyped, testTyped.length)))
                    testView.text = testTyped.toString()
                }
                KeyboardView.KIND_SHIFT -> preview.shiftState =
                    if (preview.shiftState == KeyboardView.SHIFT_OFF) KeyboardView.SHIFT_ONCE else KeyboardView.SHIFT_OFF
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
        override fun onSpaceLongPress() {}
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

    /** Zapne nastavovani polohy napovedy, nebo (`label`) polohy hlavniho znaku na klavese. */
    internal fun startAdjust(label: Boolean) {
        if (adjusting) return
        if (testMode) stopTest()
        currentBubble?.hide(immediate = true)
        cancelSwap()
        adjusting = true
        adjLabel = label
        saving = false
        applyPickMode()
        if (shownMode != KeyboardView.MODE_LETTERS) {
            shownMode = KeyboardView.MODE_LETTERS
            preview.setMode(KeyboardView.MODE_LETTERS)
        }
        val s = RustBridge.settings
        hintPad.linear = label
        if (label) {
            adjX = s.keyLabelX
            adjY = s.keyLabelY
            hintPad.setHint(adjX, adjY)
            preview.setLabelOverride(adjX, adjY)
        } else {
            adjX = s.keyHintX
            adjY = s.keyHintY
            preview.hintFocus = true
            refreshHintRange()
        }
        testButton.visibility = View.GONE
        testView.visibility = View.INVISIBLE
        (if (label) labelAdjustButton else hintAdjustButton)?.text = getString(R.string.cancel)
        hintPanel.visibility = View.VISIBLE
        // Tlacitko Ulozit pritece zprava zpoza okraje obrazovky.
        hintSave.animate().cancel()
        hintSave.translationX = resources.displayMetrics.widthPixels.toFloat()
        hintSave.animate().translationX(0f).setDuration(250).start()
        paintPills()
    }

    /**
     * Volne misto nad prvni radou (rady posunute dolu) se v nahledu prekryje s tim, co je nad nim (stejne jako na skutecne
     * klavesnici s listou navrhu), aby radek nahledu nebyl zbytecne vysoky. V uprave radku plati prave nastavovana vyska listy.
     */
    private fun applyPreviewOverlap() {
        val barDp = if (adjusting && adjRows) adjBarDp else RustBridge.settings.barHeightDp
        val eff = minOf(preview.topGap(), (barDp * resources.displayMetrics.density).toInt()).coerceAtLeast(0)
        preview.skipTopPx = eff
        val lp = preview.layoutParams as? LinearLayout.LayoutParams ?: return
        if (lp.topMargin != -eff) {
            lp.topMargin = -eff
            preview.layoutParams = lp
        } else {
            preview.invalidate()
        }
    }

    /** Zamcene rady pri vstupu do editoru (pro Zrusit) a zda se upravy ulozily. */
    private var origLocks = BooleanArray(5)
    private var rowsSaved = false

    /** Zamkne / odemkne radu (od spodni rady): zapise se hned, aby rozlozeni v nahledu respektovalo zamek. */
    private fun setRowLock(row: Int, on: Boolean) {
        val locks = RustBridge.settings.rowLocks
        if (row !in locks.indices) return
        locks[row] = on
        writeRowLocks(locks)
        preview.reloadLayout()
    }

    private fun writeRowLocks(locks: BooleanArray) {
        val arr = org.json.JSONArray()
        for (v in locks) arr.put(v)
        val j = RustBridge.settings.edit()
        j.put("row_locks", arr)
        RustBridge.setSettings(j)
    }

    /** Zapne upravu vysky radku: ztmavena klavesnice bez pismen, u kazde rady sipka, tah posouva celou radu. */
    internal fun startRowEdit() {
        if (adjusting) return
        if (testMode) stopTest()
        currentBubble?.hide(immediate = true)
        cancelSwap()
        adjusting = true
        adjLabel = false
        adjRows = true
        saving = false
        applyPickMode()
        if (shownMode != KeyboardView.MODE_LETTERS) {
            shownMode = KeyboardView.MODE_LETTERS
            preview.setMode(KeyboardView.MODE_LETTERS)
        }
        adjOffsets = RustBridge.settings.rowOffsets
        origLocks = RustBridge.settings.rowLocks
        rowsSaved = false
        preview.editOffsets = adjOffsets.copyOf()
        preview.onRowEdited = { adjOffsets = it }
        preview.onRowLock = { row, on -> setRowLock(row, on) }
        preview.rowEditMode = true
        testButton.visibility = View.GONE
        testView.visibility = View.INVISIBLE
        rowEditButton?.text = getString(R.string.cancel)
        hintPad.visibility = View.GONE
        // Napoveda je nad nahledem (misto popisku), panel zustane jen pro tlacitko Ulozit.
        captionView.visibility = View.GONE
        testView.visibility = View.GONE
        rowHint.visibility = View.VISIBLE
        hintPanel.layoutParams = hintPanel.layoutParams.also { it.height = dp(64f) }
        adjBarDp = RustBridge.settings.barHeightDp
        barEdit.barDp = adjBarDp
        barEdit.visibility = View.VISIBLE
        applyPreviewOverlap()
        hintPanel.visibility = View.VISIBLE
        hintSave.animate().cancel()
        hintSave.translationX = resources.displayMetrics.widthPixels.toFloat()
        hintSave.animate().translationX(0f).setDuration(250).start()
        paintPills()
    }

    /**
     * Prenastavi ovladac na rozsah polohy napovedy pro soucasne mezery a zasadi do nej ulozenou
     * hodnotu (pri zmene mezer behem nastavovani se hodnota ohrani novym rozsahem).
     */
    private fun refreshHintRange() {
        val r = hintRange
        if (!preview.hintRange(r)) {
            r[0] = -0.5f
            r[1] = 1.5f
            r[2] = -0.5f
            r[3] = 1.5f
        }
        hintPad.setRange(r[0], r[1], r[2], r[3])
        adjX = adjX.coerceIn(r[0], r[1])
        adjY = adjY.coerceIn(r[2], r[3])
        hintPad.setHint(adjX, adjY)
        preview.setHintOverride(adjX, adjY)
    }

    /** Ukonci rezim nastavovani (pri ulozeni jsou hodnoty zapsane uz predtim). */
    internal fun finishAdjust() {
        if (!adjusting) return
        adjusting = false
        saving = false
        hintSave.animate().cancel()
        hintSave.translationX = 0f
        hintPanel.visibility = View.GONE
        if (adjRows) {
            adjRows = false
            // Zrusit: zamky se vrati, jak byly pred upravou.
            if (!rowsSaved && !RustBridge.settings.rowLocks.contentEquals(origLocks)) writeRowLocks(origLocks)
            preview.onRowLock = null
            preview.rowEditMode = false
            preview.editOffsets = null
            preview.onRowEdited = null
            hintPad.visibility = View.VISIBLE
            rowHint.visibility = View.GONE
            captionView.visibility = View.VISIBLE
            hintPanel.layoutParams = hintPanel.layoutParams.also { it.height = dp(170f) }
            barEdit.visibility = View.GONE
            applyPreviewOverlap()
            rowEditButton?.text = getString(R.string.row_edit)
        } else if (adjLabel) {
            preview.clearLabelOverride()
        } else {
            preview.hintFocus = false
            preview.clearHintOverride()
        }
        hintPad.linear = false
        applyTestButton()
        testView.visibility = View.VISIBLE
        hintAdjustButton?.text = getString(R.string.hint_adjust)
        labelAdjustButton?.text = getString(R.string.label_adjust)
        applyPickMode()
        // Po uprave se v kategoriich 0-4 nahled vraci do zkusebniho rezimu (jde zase psat).
        autoTestIfNeeded()
        paintPills()
    }

    /** Uplne nahodny styl: barvy, tvary klaves a efekty se vylosuji; citelnost textu se hlida jen minimalne. */
    /**
     * Cisty nahodny styl: vzdy nova zakladni paleta (s citelnym textem), efekty a jejich barvy; k tomu nahodny pocet
     * (jedna az vsechny) skupin uprav navic: vsechny barvy (i z Waiting), druhe barvy s nahodnym smerem prechodu, cisla, obrysy, barvy po klepnuti a po tahu.
     * Co nevyjde, se vrati na vychozi (prazdne / top), aby po predchozim stylu nic nezustalo.
     */
    private fun randomStyle() {
        val r = java.util.Random()
        fun hex(): String = hex(r.nextInt(0x1000000))
        fun hsv(v0: Float, v1: Float): String {
            val c = android.graphics.Color.HSVToColor(floatArrayOf(r.nextFloat() * 360f, 0.45f + r.nextFloat() * 0.55f, v0 + r.nextFloat() * (v1 - v0)))
            return hex(c)
        }
        fun <T> pick(vararg v: T): T = v[r.nextInt(v.size)]
        fun int(lo: Int, hi: Int): Int = lo + r.nextInt(hi - lo + 1)
        fun dir(): String = pick("top", "bottom", "left", "right")
        fun rb(c: String): String = if (r.nextInt(8) == 0) "rainbow" else c
        val bgc = hex()
        val keyc = hex()
        // Polovina nahodnych stylu je bez vyplne klaves, pak se text ladi proti pozadi.
        val filled = r.nextBoolean()
        val keyLight = Theme.luminance(Theme.parse(if (filled) keyc else bgc, 0xFF000000.toInt())) > 0.5f
        // Text citelny na klavese: na svetle klavese tmavy, na tmave svetly.
        fun readable(): String = if (keyLight) hsv(0.05f, 0.35f) else hsv(0.75f, 1f)
        val m = LinkedHashMap<String, Any>()
        for (k in listOf(
            "key_color2", "text_color2", "background_color2", "digit_key_color2", "digit_text_color2", "outline_color", "outline_color2", "digit_outline_color", "digit_outline_color2",
            "neon_color2", "trail_color2", "glow_color2", "tap_text_color", "tap_text_color2", "outline_tap_color", "outline_tap_color2",
            "hover_text_color", "passed_text_color", "outline_hover_color", "outline_passed_color",
     "trace_key_color", "trace_key_color2", "trace_outline_color", "trace_outline_color2", "trace_text_color", "trace_text_color2", "hover_text_color2", "outline_hover_color2", "passed_text_color2", "outline_passed_color2",
            "popup_color", "alts_color", "hint_color", "digit_key_color", "digit_text_color", "char_outline_color", "digit_char_outline_color",
            "tap_hint_color", "trace_hint_color", "passed_hint_color",
        )) m[k] = ""
        // Waiting: zpusob druhych barev a obrys znaku se vrati na vychozi, pripadne se nize vylosuji znovu.
        m["color2_rest"] = "grad"
        m["color2_tap"] = "grad"
        m["color2_swipe"] = "next"
        m["color2_done"] = "next"
        m["char_outline"] = false
        m["digit_char_outline"] = false
        m["swipe_glow"] = true
        for (k in listOf("bg_grad_dir", "key_grad_dir", "digit_key_grad_dir", "text_grad_dir", "digit_text_grad_dir", "outline_grad_dir")) m[k] = "top"
        m["theme"] = "custom"
        m["accent_color"] = hex()
        m["custom_background"] = bgc
        m["custom_key"] = if (filled) keyc else ""
        m["custom_text"] = readable()
        m["key_glow"] = true
        m["tap_effect"] = pick("neon", "glitch", "paint", "ghost", "orbit", "pop", "cut", "plasma")
        m["neon_color"] = hex()
        for (i in 1..6) m["paint_color$i"] = hex()
        m["glow_style"] = pick("neon", "paint", "ghost", "flip")
        m["glow_color"] = hex()
        m["trail_style"] = pick("line", "dashed", "fire", "pixel", "wavy")
        m["trail_color"] = hex()
        // Kazda uprava zvlast (kazda druha barva i kazdy smer prechodu); sance na zarazeni je nahodna: od jedne po vsechny.
        val items = ArrayList<() -> Unit>()
        // Rozlozeni (velikosti, mezery, zaobleni, cislicova rada, oddelovac) se nenahodi: zustava podle uzivatele.
        items.add { m["key_shadow"] = r.nextBoolean() }
        items.add { m["special_outline"] = r.nextBoolean() }
        items.add { m["paint_more"] = r.nextBoolean() }
        items.add { m["outline_width_dp"] = int(1, 6) }
        items.add { m["popup_color"] = hex() }
        items.add { m["alts_color"] = hex() }
        items.add { m["hint_color"] = readable() }
        items.add { m["digit_key_color"] = hex() }
        items.add { m["digit_text_color"] = readable() }
        items.add { m["char_outline"] = true; m["char_outline_color"] = hex() }
        items.add { m["color2_rest"] = pick("grad", "next") }
        items.add { m["color2_tap"] = pick("grad", "next") }
        items.add { m["color2_swipe"] = pick("grad", "next") }
        items.add { m["color2_done"] = pick("grad", "next") }
        items.add { m["key_color2"] = rb(hex()); m["key_grad_dir"] = dir() }
        items.add { m["text_color2"] = rb(readable()); m["text_grad_dir"] = dir() }
        items.add { m["background_color2"] = rb(hex()); m["bg_grad_dir"] = dir() }
        items.add { m["digit_key_color2"] = rb(hex()); m["digit_key_grad_dir"] = dir() }
        items.add { m["digit_text_color2"] = rb(readable()); m["digit_text_grad_dir"] = dir() }
        items.add { m["outline_color"] = hex(); m["outline_grad_dir"] = dir() }
        items.add { m["outline_color"] = hex(); m["outline_color2"] = rb(hex()); m["outline_grad_dir"] = dir() }
        items.add { m["neon_color2"] = rb(hex()) }
        items.add { m["tap_text_color"] = hex() }
        items.add { m["tap_text_color2"] = hex() }
        items.add { m["outline_tap_color"] = hex() }
        items.add { m["outline_tap_color2"] = hex() }
        items.add { m["trace_text_color"] = hex() }      
        items.add { m["passed_text_color"] = hex() }
        items.add { m["trace_key_color"] = hex() }
        items.add { m["trace_key_color2"] = hex() }
        items.add { m["trace_outline_color"] = hex() }
        items.add { m["trace_outline_color2"] = hex() }
       items.add { m["trace_text_color2"] = hex() }
        items.add { m["passed_text_color2"] = hex() }
        items.add { m["outline_passed_color2"] = hex() }
         // outline_hover smazano - uz se nepouziva, outline_passed uz je v seznamu o radek niz.
        items.add { m["outline_passed_color"] = hex() }
        items.add { m["glow_color2"] = hex() }
        items.add { m["trail_color2"] = hex() }
        val chance = r.nextFloat()
        var any = false
        for (it in items) if (r.nextFloat() < chance) {
            it()
            any = true
        }
        if (!any) items[r.nextInt(items.size)]()
        // Tichy zapis: bez onSettingUpdated, aby se nespustila zadna ukazka ani ztlumeni klaves, dokud neni vse nastavene.
        val j = RustBridge.settings.edit()
        for ((k, v) in m) j.put(k, v)
        RustBridge.setSettings(j)
    }

    /** Ikona se zatrese (rychle kyvani doleva a doprava, utlumene). */
    private fun shakeIcon(v: View) {
        android.animation.ObjectAnimator.ofFloat(v, View.ROTATION, 0f, -22f, 22f, -17f, 17f, -10f, 10f, -4f, 0f).setDuration(480L).start()
    }

    /** Po nahodnem stylu se rozbehne jedna ukazka (opakovana v kategoriich animaci, jinak slovo) bez ztlumeni klaves. */
    private fun afterRandomDemo() {
        if (explicitTest() || adjusting || !previewOpen) return
        if (loopWanted()) {
            restartLoop(200L)
        } else {
            preview.demoNeon(demoWord())
        }
    }

    private fun saveAdjust() {
        if (!adjusting || saving) return
        saving = true
        val j = RustBridge.settings.edit()
        if (adjRows) {
            val arr = org.json.JSONArray()
            for (v in adjOffsets) arr.put((v * 1000f).roundToInt() / 1000.0)
            j.put("row_offsets", arr)
            j.put("bar_height_dp", adjBarDp)
            rowsSaved = true
        } else {
            j.put(if (adjLabel) "key_label_x" else "key_hint_x", (adjX * 1000f).roundToInt() / 1000.0)
            j.put(if (adjLabel) "key_label_y" else "key_hint_y", (adjY * 1000f).roundToInt() / 1000.0)
        }
        RustBridge.setSettings(j)
        SaveSound.play(this)
        // Tlacitko nejdriv odjede doprava za okraj, az pak se obrazovka vrati do normalu.
        hintSave.animate().cancel()
        hintSave.animate().translationX(resources.displayMetrics.widthPixels.toFloat()).setDuration(250)
            .withEndAction { finishAdjust() }.start()
    }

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
        sliderRow(quick, R.string.key_height, "key_height_dp", 48, 72, 1) { getString(R.string.unit_dp, it) }
        switchRow(quick, R.string.show_number_row, "show_number_row")
        sliderRow(quick, R.string.key_text_size, "key_text_percent", 70, 200, 1) { getString(R.string.unit_percent, it) }
        colorRow(quick, R.string.custom_key, "custom_key", allowAuto = true)
        colorRow(quick, R.string.custom_background, "custom_background")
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
            val sample = SwipeSampleView(this)
            swipeSample = sample
            fontPainters.add { if (sample.isShown) sample.refresh() }
            val slp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(150f))
            slp.setMargins(dp(16f), 0, dp(16f), dp(8f))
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
            if (def.locked) { Toast.makeText(this, R.string.tab_locked, Toast.LENGTH_SHORT).show(); return@setOnClickListener }
            if (expandedCat == index) collapseCat(index) else expandCat(index)
        }
    }

    /** Zobrazi uroven `lv` kategorie `index` (obsah se postavi pri prvnim zobrazeni). */
    private fun showLevel(index: Int, lv: Int) {
        catLevel[index] = lv
        val def = catDefs[index]
        val shown = if (def.parts.isEmpty()) lv else catPart[index] * def.labels.size + lv
        if (def.parts.isNotEmpty()) swipeSample?.part = KeyboardView.ONLY_TAIL + catPart[index]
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
        animateArrow(index, true)
        paintCatCard(index)
        catBodies[index].visibility = View.VISIBLE
        // Vzdy se zacina prvni casti a prvni urovni.
        catPart[index] = 0
        showLevel(index, 0)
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
                    // Sipka se zleva doprava vyplni zlutou a vyletí jiskry (stejne jako u radku na hlavni obrazovce).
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

    /** Pismo ze souboru v assets/fonts (nebo systemove); pri chybe systemove. */
    private fun faceOf(name: String): Typeface {
        if (name == "system") return Typeface.DEFAULT
        return fontFaces.getOrPut(name) {
            try { Typeface.createFromAsset(assets, "fonts/${KeyFonts.file(assets, name, 400)}") } catch (_: Throwable) { Typeface.DEFAULT }
        }
    }

    /**
     * Vyber pisma: radek ukazuje vybrane pismo jeho vlastnim pismem; klepnuti rozvine seznam, kde je
     * kazde pismo vykreslene sebou samym (ukazka textu + nazev). Seznam se sklada az pri prvnim otevreni.
     */
   internal fun fontRow(box: LinearLayout, labelRes: Int) {
        val fonts = ArrayList<String>()
        fonts.add("system")
        fonts.addAll(KeyFonts.list(assets))
        fun nice(f: String) = if (f == "system") getString(R.string.font_system) else f.substringBeforeLast('.')
        fun current(): String = RustBridge.settings.json.optString("key_font", "system").let { if (it in fonts) it else "system" }   
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(0, dp(4f), 0, dp(6f))
        val head = LinearLayout(this)
        head.gravity = Gravity.CENTER_VERTICAL
        head.minimumHeight = dp(52f)
        head.addView(label(getString(labelRes)), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val shown = label("", 16f, accent)
        shown.maxLines = 1
        head.addView(shown)
        val arrow = label("\u203A", 24f, dim)
        arrow.setPadding(dp(10f), 0, dp(4f), 0)
        head.addView(arrow)
        col.addView(head, rowParams())
        val list = LinearLayout(this)
        list.orientation = LinearLayout.VERTICAL
        list.visibility = View.GONE
        col.addView(list, rowParams())
        val items = ArrayList<LinearLayout>()
        val names = ArrayList<TextView>()
        val samples = ArrayList<TextView>()
        fun paint() {
            val cur = current()
            shown.text = nice(cur)
            shown.typeface = faceOf(cur)
            shown.setTextColor(accent)
            val onA = if (Theme.luminance(accent) > 0.55f) 0xFF111113.toInt() else 0xFFFFFFFF.toInt()
            for ((i, row) in items.withIndex()) {
                val on = fonts[i] == cur
                row.background = if (on) selectedPill(accent, dp(14f).toFloat()) else rounded(field, dp(14f).toFloat())
                samples[i].setTextColor(if (on) onA else text)
                names[i].setTextColor(if (on) onA else dim)
            }
        }
        fun fill() {
            for (f in fonts) {
                val item = LinearLayout(this)
                item.orientation = LinearLayout.VERTICAL
                item.setPadding(dp(16f), dp(10f), dp(16f), dp(10f))
                val sample = label(getString(R.string.font_sample), 22f)
                sample.typeface = faceOf(f)
                sample.maxLines = 1
                val name = label(if (KeyFonts.isFamily(assets, f)) getString(R.string.font_has_weights, nice(f)) else nice(f), 11f, dim)
                item.addView(sample, rowParams())
                item.addView(name, rowParams())
                item.setOnClickListener {
                    keepInPlace(head) {
                        update("key_font", f)
                        list.visibility = View.GONE
                        arrow.text = "›"
                    }
                     onSettingTouched("key_font", col)
                }
                val lp = rowParams()
                lp.topMargin = dp(6f)
                list.addView(item, lp)
                items.add(item)
                samples.add(sample)
                names.add(name)
            }
            paint()
        }
        head.setOnClickListener {
            val open = list.visibility != View.VISIBLE
            keepInPlace(head) {
                if (open && items.isEmpty()) fill()
                list.visibility = if (open) View.VISIBLE else View.GONE
                arrow.text = if (open) "⌄" else "›"
            }
             onSettingTouched("key_font", col)
        }
        box.addView(col, rowParams())
        paint()
        fontPainters.add { paint() }
    }

    // ------------------------------------------------------------------ zive ukazky a napoveda k radkum

    /** Slovo do ukazek: FAZT nebo ahoj, jednou za cas (2 %) NEČUM. */
    private fun demoWord(): String {
        val r = Random.nextInt(100)
        return if (r < 2) "NE\u010cUM" else if (r % 2 == 0) "FAZT" else "ahoj"
    }

    /** Zakladni pismena slova (bez diakritiky, malymi). */
    private fun baseLetters(word: String): String {
        val n = java.text.Normalizer.normalize(word, java.text.Normalizer.Form.NFD)
        val sb = StringBuilder()
        for (c in n) if (c in 'a'..'z' || c in 'A'..'Z') sb.append(c.lowercaseChar())
        return sb.toString()
    }

    /** Zablikne klavesami slova, ostatni ztlumi. */
    private fun spotWord(word: String) {
        val letters = baseLetters(word)
        preview.spotKeys(1400L) { it.isLetter && letters.indexOf(it.code.toChar()) >= 0 }
    }

    /** Druh zive ukazky k nastaveni: co se na klavesach zahraje (slovo, bublina...). */
    private fun demoKind(key: String): Int = when (key) {
        "neon_color", "neon_color2", "tap_effect", "tap_text_color", "tap_text_color2", "outline_tap_color", "outline_tap_color2", "tap_hint_color" -> DEMO_TAP
        "paint_color1", "paint_color2", "paint_color3", "paint_color4", "paint_color5", "paint_color6" -> DEMO_PAINT
        "key_popup", "popup_color" -> DEMO_POPUP
        "alts_color" -> DEMO_ALTS
        "animations" -> DEMO_PRESS
        "swipe_trail", "trail_lift", "trail_extra", "trail_style", "trail_color", "trail_color2", "trail_width_dp", "trail_length_percent", "trace_text_color", "trace_text_color2", "trace_hint_color",
        "passed_text_color", "outline_passed_color",
        "trace_key_color", "trace_key_color2", "trace_outline_color", "trace_outline_color2", "passed_text_color2", "outline_passed_color2" -> DEMO_SWIPE
        "glow_style", "glow_color", "glow_color2", "swipe_glow", "passed_hint_color" -> DEMO_GLOW
        else -> DEMO_NONE
    }

    private fun demoFor(key: String) {
        if (explicitTest() || adjusting || !previewOpen) return
        // Pri vyberu barvy bubliny bublina zustava videt (po zmene se jen obnovi).
        if (pickerKey == "popup_color" && demoKind(key) == DEMO_POPUP) {
            preview.holdPopup(true)
            return
        }
        if (pickerKey == "alts_color" && demoKind(key) == DEMO_ALTS) {
            preview.holdAlts(true)
            return
        }
        // V kategoriich animaci bezi opakovana ukazka: po zmene se jen rozbehne hned.
        if (loopWanted() && demoKind(key) != DEMO_NONE) {
            restartLoop(250L)
            return
        }
        if (SystemClock.uptimeMillis() - lastTouchAt < USER_IDLE_MS) return
        val kind = demoKind(key)
        if (kind == DEMO_NONE) return
        val w = demoWord()
        when (kind) {
            DEMO_TAP -> { spotWord(w); preview.demoNeon(w) }
            DEMO_PAINT -> { spotWord(w); preview.demoPaint(w) }
            DEMO_FONT -> preview.demoFont()
            DEMO_POPUP -> preview.demoPopup()
            DEMO_ALTS -> preview.demoAlts()
            DEMO_PRESS -> { spotWord(w); preview.demoPress(w) }
            DEMO_SWIPE -> preview.demoSwipe(swipeWord())
            DEMO_GLOW -> { spotWord(w); preview.glowWord(w) }
        }
    }

    /** V nahledu zablikne to, k cemu nastaveni patri (v barve akcentu), ostatni klavesy se ztlumi. */
    private fun spotFor(key: String) {
        if (explicitTest() || adjusting || !previewOpen || loopWanted()) return
        val kv = preview
        when (key) {
            "number_divider" -> kv.spotDivider()
            "outline_width_dp", "outline_color", "outline_color2" -> kv.spotKeys(mode = KeyboardView.SPOT_OUTLINE) { true }
            "custom_text", "text_color2" -> kv.spotKeys(mode = KeyboardView.SPOT_TEXT) { it.kind == KeyboardView.KIND_CHAR }
            "digit_text_color", "digit_text_color2" -> kv.spotKeys(mode = KeyboardView.SPOT_TEXT) { it.isDigit }
            "digit_outline_color", "digit_outline_color2" -> kv.spotKeys(mode = KeyboardView.SPOT_OUTLINE) { it.isDigit }
            "key_shadow" -> kv.spotShadow()
            "custom_background", "background_color2" -> kv.spotBackground()
            // Vyska klaves: blikaji jen svisle strany klaves.
            "key_height_dp" -> kv.spotKeys(mode = KeyboardView.SPOT_SIDES) { true }
            // Sirka kláves: blikaji vodorovne strany; zaobleni: jen rohy; mezery: prazdna mista.
            "key_width_dp" -> kv.spotKeys(mode = KeyboardView.SPOT_SIDES_X) { true }
            "key_radius_dp" -> kv.spotKeys(mode = KeyboardView.SPOT_CORNERS) { true }
            "key_gap_dp" -> kv.spotGaps()
            "row_gap_dp" -> kv.spotRowGaps()
            "hint_percent" -> kv.spotHints { it.hint.isNotEmpty() }
            "digit_weight" -> kv.spotKeys(mode = KeyboardView.SPOT_TEXT) { it.isDigit }
            // Bez rady cislic jsou cislice videt jako napoveda u pismen: blikne tam.
            "show_number_row" -> if (RustBridge.settings.showNumberRow) kv.spotKeys { it.isDigit }
                else kv.spotHints { it.hint.isNotEmpty() && it.hint[0].isDigit() }
            "digit_key_color", "digit_key_color2" -> kv.spotKeys { it.isDigit }
            "key_text_percent" -> kv.spotKeys(mode = KeyboardView.SPOT_TEXT) { it.kind == KeyboardView.KIND_CHAR }
            "layout" -> kv.spotKeys { it.isLetter && (it.code == 'y'.code || it.code == 'z'.code) }
            "language" -> kv.spotKeys { it.kind == KeyboardView.KIND_SPACE }
            "macro_key" -> kv.spotKeys { it.kind == KeyboardView.KIND_MACRO }
            "special_outline" -> kv.spotKeys(mode = KeyboardView.SPOT_OUTLINE) { it.kind == KeyboardView.KIND_SHIFT || it.kind == KeyboardView.KIND_MODE || it.kind == KeyboardView.KIND_BACKSPACE || it.kind == KeyboardView.KIND_EMOJI || it.kind == KeyboardView.KIND_MACRO || it.kind == KeyboardView.KIND_ENTER }
            // Akcent: Enter a (kdyz je ma uzivatel zapnute) obrysy specialnich klaves v barve akcentu.
            "accent_color" -> {
                val special = RustBridge.settings.specialOutline
                kv.spotKeys {
                    it.kind == KeyboardView.KIND_ENTER || (special && (it.kind == KeyboardView.KIND_SHIFT || it.kind == KeyboardView.KIND_MODE ||
                        it.kind == KeyboardView.KIND_BACKSPACE || it.kind == KeyboardView.KIND_EMOJI || it.kind == KeyboardView.KIND_MACRO))
                }
            }
            "hint_color" -> kv.spotHints { it.hint.isNotEmpty() }
            "key_hints" -> kv.spotKeys { it.hint.isNotEmpty() }
            "label_weight" -> kv.spotKeys(mode = KeyboardView.SPOT_TEXT) { it.kind == KeyboardView.KIND_CHAR && it.isLetter }
            // Pismo neblika.
            "key_font" -> return
            else -> kv.spotKeys { true }
        }
    }

    /** Napoveda k radku: bublina s popiskem nad radkem, po chvilce se sama zasune. */
    private fun showTip(key: String, anchor: View) {
        if (editor != null || adjusting) return
        val res = TIPS[key] ?: return
        val tv = label(getString(res), 13.5f)
        tv.setPadding(dp(12f), dp(12f), dp(12f), dp(12f))
        val bubble = Bubble(this, tv, passThrough = true, autoHideMs = 3500L)
        bubble.show(bubble.anchorOf(anchor))
    }

    // ------------------------------------------------------------------ vlastni styly (sloty)

    internal fun paintPills() {
        val a = accent
        val onA = if (Theme.luminance(a) > 0.55f) 0xFF111113.toInt() else 0xFFFFFFFF.toInt()
        fun paint(p: TextView, on: Boolean) {
            p.background = if (on) selectedPill(a, dp(12f).toFloat()) else rounded(field, dp(12f).toFloat())
            p.setTextColor(if (on) onA else text)
        }
        val order = listOf(KeyboardView.MODE_LETTERS, KeyboardView.MODE_SYMBOLS, KeyboardView.MODE_SYMBOLS2)
        for ((i, p) in pills.withIndex()) paint(p, order[i] == shownMode)
        for ((i, btns) in catLevelBtns.withIndex()) {
            for ((j, b) in btns.withIndex()) paint(b, j == catLevel[i])
        }
        for ((i, btns) in catPartBtns.withIndex()) {
            for ((j, b) in btns.withIndex()) paint(b, j == catPart[i])
        }
        // Tlacitko TEST je plne zaobleny "pill".
        testButton.background = rounded(if (testMode) a else field, dp(21f).toFloat())
        testButton.setTextColor(if (testMode) onA else text)
        hintAdjustButton?.setTextColor(a)
        labelAdjustButton?.setTextColor(a)
    }

    internal fun updateStatus() {
        val swapping = pendingSrc >= 0
        statusView?.text = if (swapping) {
            getString(R.string.layout_status_swap, pendingChar)
        } else {
            val n = (readMap().keys + readAlts().keys + readMacroKeys()).size
            if (n == 0) getString(R.string.layout_status_none) else getString(R.string.layout_status_changed, n)
        }
        cancelSwapView?.visibility = if (swapping) View.VISIBLE else View.GONE
    }

    internal companion object {
        const val STYLE_SLOTS = 5
        const val TEST_WORDS = 3
        const val AUTOSAVE_MS = 900L
        const val UI_PREFS = "appearance_ui"
        const val KEY_CHOSEN_SLOT = "chosen_slot"
        const val MAX_ALTS_EDIT = 5

        const val CAT_TAP = 3
        const val CAT_SWIPE = 4
        const val CAT_KEYS = 5
        const val CAT_EXTRA = 6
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


        /** Mapy maker na klavesach (klik, podrzeni) a obrazku maker na klik; vsechny se rusi spolecne. */
        val MACRO_MAPS = arrayOf("key_macros", "key_macros_hold")
        const val BLUE = 0xFF3B82F6.toInt()
        const val ORANGE = 0xFFF59E0B.toInt()
        const val GREEN = 0xFF22C55E.toInt()
        const val PURPLE = 0xFFA855F7.toInt()
    }
}



