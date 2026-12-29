package cz.reallyfast

import android.animation.ValueAnimator
import android.content.Intent
import android.graphics.Rect
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Vzhled. Nahore pevna hlavicka (Zpet, nahodny styl, sdileni, obnova, Ulozit a profily 1-5), pod ni
 * zalozky (Styly, Tvar, Barvy, Efekty, Klavesy, Waiting) a dole porad zivy nahled klavesnice ve skutecne velikosti.
 * Klepnuti na radek nastaveni ukaze napovedu a na nahledu zablikne v barve akcentu to, co se meni (ostatni klavesy
 * se ztlumi). Klepnuti na klavesu v nahledu v zalozce Klavesy otevre nad ni bublinu s editorem znaku.
 * Tlacitko TEST zapne zkusebni rezim nahledu: klavesy reaguji jako na pravde (klepnuti i swipe)
 * a napsany text se ukazuje v radku nad nahledem; nic se nikam nezapisuje ani neuci.
 * "Nastavit" u male napovedy zapne nad klavesnici ovladac polohy napovedy; stejny ovladac nastavuje
 * i polohu hlavniho znaku.
 */
class AppearanceActivity : SettingsScreen() {

    internal lateinit var preview: KeyboardView
    internal val hasPreview: Boolean get() = ::preview.isInitialized
    internal lateinit var previewBox: LinearLayout
    internal lateinit var previewHost: LinearLayout
    internal lateinit var backBtn: View
    /** Tlacitka vpravo nahore: nahodny styl, sdilet, obnovit, ulozit. */
    internal lateinit var headButtons: LinearLayout
    /** Zalozky i s castmi Efektu; pri prichodu prijedou shora. */
    internal lateinit var tabsBox: LinearLayout
    internal lateinit var column: LinearLayout
    internal lateinit var backArrow: ChevronView
    internal lateinit var restoreBtn: FrameLayout
    internal lateinit var randomBtn: TextView
    internal lateinit var randomRing: View
    internal lateinit var shareIcon: ImageView
    internal lateinit var shareBtn: View
    internal lateinit var restoreIcon: RestoreIconView
    internal lateinit var saveBtn: TextView
    internal val slotViews = ArrayList<StyleSlotView>()
    internal val slotLight = SlotLight(slotViews)
    internal var previewOpen = false
    internal var leaving = false
    internal var slideAnim: ValueAnimator? = null

    // Zmeny vzhledu od otevreni obrazovky: Ulozit se rozsviti az po zmene.
    internal var lastSnap = ""
    internal var changedSinceSave = false

    /** Obrazovka je prave v popredi; jen tehdy smi zmeny nastaveni ukladat do profilu. */
    internal var inFront = false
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
    internal lateinit var tabScroll: ScrollView
    internal var extraOpen = false
    internal var expandedCat = -1
    internal val catDefs = ArrayList<CatDef>()
    internal val catBodies = ArrayList<LinearLayout>()
    internal val catLevelBoxes = ArrayList<ArrayList<LinearLayout>>()
    internal val catPart = IntArray(8)
    internal val catPartBars = ArrayList<StateBar?>()
    /** Zalozky nahore; `tabCats` je obsah, ktery zalozka se stejnym poradim otevre. */
    internal val tabPills = ArrayList<TextView>()
    internal val tabCats = intArrayOf(CAT_STYLES, CAT_SHAPE, CAT_COLORS, CAT_TAP, CAT_KEYS, CAT_WAITING)
    internal lateinit var tabNeon: NeonTabs
    internal lateinit var fxBar: StateBar
    internal var modeBar: StateBar? = null
    internal var shownMode = MODE_LETTERS
    internal val hintRange = FloatArray(4)
    internal val fontPainters = ArrayList<() -> Unit>()
    internal val fontFaces = HashMap<String, Typeface>()
    /** Znovu nacte seznam pisem (po vlozeni nebo smazani vlastniho). */
    internal var reloadFonts: (() -> Unit)? = null
    /** Vlozene pismo, ktere dorazilo, kdyz obrazovka nebyla v popredi: nastavi se po navratu. */
    internal var pendingFont: String? = null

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
    /** Vybrany stav v Barvach: 0 zaklad, 1 po klepnuti, 2 na stope, 3 uspesne slovo. */
    internal var colorState = 0
    /** Naposledy vybrany stav ve Waiting; v zakladu (0) nahled stoji, jinak predvadi ten stav. */
    internal var waitingState = 0
    // Waiting: za nazvem postupne naskakuji tecky (po 1 s), po treti zmizi a zacne se znovu.
    internal var waitingTitle: TextView? = null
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

    /** Vybrane makro, ktere ceka na klepnuti na klavesu. */
    internal var pendingMacro: RustBridge.Macro? = null

    // Akce tlacitek v radku nahledu a zapis zmen pri zavreni (nastavuje editor klavesy).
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
        root.addView(buildTabs(), rowParams())

        // Obsah jezdi pod hlavickou. Obal ScrollView orezava, aby obsah nikdy nepreleznul hlavicku
        // (root neorezava kvuli slovu "Slovo", ktere se kresli nad klavesnici).
        val scrollHolder = FrameLayout(this)
        val scroll = TabScroll(this)
        scroll.onSide = { stepCat(it) }
        tabScroll = scroll
        val container = contentColumn()
        column = container
        scroll.addView(container, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        scrollHolder.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        root.addView(scrollHolder, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        // Zivy nahled: dole, ve skutecne velikosti klavesnice; root nesmi orezavat slovo, ktere leti nad nahled.
        root.clipChildren = false
        root.addView(buildPreview(), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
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
        if (savedInstanceState == null) arriveLook()
        // Z novinek: rovnou na vyber noveho efektu (jen pri prvnim vytvoreni obrazovky).
        val wanted = intent?.getStringExtra(EXTRA_EFFECT)
        if (savedInstanceState == null && wanted != null) window.decorView.post { if (!isFinishing) openEffect(wanted) }
        // Design z odkazu nebo QR od kamarada: nabidne se k potvrzeni (jen pri prvnim vytvoreni obrazovky).
        val incoming = intent?.getStringExtra(EXTRA_SHARE_CODE)
        if (savedInstanceState == null && incoming != null) window.decorView.post { if (!isFinishing) askIncomingDesign(incoming) }
    }

    override fun beforeDesignStore() {
        // Nic z drive rozpracovaneho se uz do profilu nezapisuje.
        ui.removeCallbacks(autosaveRun)
        changedSinceSave = false
    }

    /** Odchod z obrazovky: vsechno odleti opacne, nez prijelo, a az potom se obrazovka zavre. */
    public override fun onBackRequested(): Boolean {
        if (leaving) return true
        if (!canSlide() && !previewOpen) return false
        leaving = true
        tabLeaving = true
        if (testMode) stopTest()
        if (canSlide()) {
            tabScroll.postDelayed({ if (!isFinishing && !isDestroyed) finish() }, departLook())
            return true
        }
        slidePreview(false)
        tabScroll.postDelayed({ finish() }, 300L)
        return true
    }

    override fun onResume() {
        super.onResume()
        inFront = true
        adoptChosenSlot()
        pendingFont?.let {
            pendingFont = null
            useUserFont(it)
        }
        // Makro prirazene mezitim v Makrech je hned videt i na klavesach nahledu.
        if (::preview.isInitialized) {
            preview.resolveMacros()
            preview.invalidate()
        }
        val notice = {
            if (Lantern.smoke(this)) {
                extraOpen = true
                catDefs.lastOrNull()?.locked = false
                paintTabs()
                confirmDialog(getString(R.string.downgrade_done), getString(R.string.notice_ok), null, false, 0xFF22C55E.toInt()) { expandCat(CAT_WAITING) }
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
        editSave?.invoke()
        if (testMode) stopTest()
        flushAutosave()
        inFront = false
        ui.removeCallbacks(loopRun)
        ui.removeCallbacks(dotsRun)
        Lantern.onLit = null
        super.onPause()
    }

    @Deprecated("bez AndroidX zustava starsi zpusob")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION") super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_FONT || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        importFont(uri)
    }

    override fun onDestroy() {
        removeEditorListener()
        super.onDestroy()
    }

    // ------------------------------------------------------------------ nahled a zalozky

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
        if (spotDone == key) {
            spotDone = ""
        } else if (demoKind(key) == DEMO_NONE && key !in NO_SPOT) {
            spotFor(key)
        }
    }

    // ------------------------------------------------------------------ opakovana ukazka animaci (kategorie 3 a 4)

    internal fun restartLoop(delay: Long) {
        ui.removeCallbacks(loopRun)
        if (loopWanted()) ui.postDelayed(loopRun, delay) else if (::preview.isInitialized) preview.stopFinger()
    }

    internal val testListener = createTestListener()

    // ------------------------------------------------------------------ poloha male napovedy a hlavniho znaku

    /** Zamcene rady pri vstupu do editoru (pro Zrusit) a zda se upravy ulozily. */
    internal var origLocks = BooleanArray(5)
    internal var rowsSaved = false

    // ------------------------------------------------------------------ obsah

    private fun build(container: LinearLayout) {
        container.setPadding(dp(16f), dp(4f), dp(16f), dp(20f))
        extraOpen = Lantern.lit(this)
        catDefs.add(CatDef(R.string.tab_styles, listOf { buildStyles(it) }))
        catDefs.add(CatDef(R.string.tab_shape, listOf { buildShape(it) }))
        catDefs.add(CatDef(R.string.tab_colors, listOf { buildColorStates(it) }))
        catDefs.add(CatDef(R.string.cat_tap_anim, listOf { buildTapFx(it) }))
        catDefs.add(CatDef(
            R.string.cat_swipe,
            listOf({ buildTail(it) }, { buildTrace(it) }, { buildWord(it) }),
            parts = listOf(R.string.swipe_part_tail, R.string.swipe_part_trace, R.string.swipe_part_word),
        ))
        catDefs.add(CatDef(R.string.tab_keys, listOf { buildCatKeys(it) }))
        catDefs.add(CatDef(R.string.cat_waiting, listOf { buildCatWaiting(it) }))
        for (d in catDefs) buildCategory(container, d)
        updateActions()
        val wanted = intent?.getIntExtra(EXTRA_TAB, CAT_STYLES) ?: CAT_STYLES
        expandCat(if (wanted in catDefs.indices && !catDefs[wanted].locked) wanted else CAT_STYLES)
        val part = intent?.getIntExtra(EXTRA_PART, 0) ?: 0
        if (part > 0 && part < catDefs[expandedCat].parts.size) {
            catPart[expandedCat] = part
            showLevel(expandedCat)
        }
        applyPickMode()
        paintPills()
        applyTestButton()
        applyImeLayout()
        autoTestIfNeeded()
    }

    // ------------------------------------------------------------------ vlastni styly (sloty)

    internal fun updateStatus() {
        val swapping = pendingSrc >= 0
        val macro = pendingMacro
        statusView?.text = if (swapping) getString(R.string.layout_status_swap, pendingChar) else if (macro != null) getString(R.string.key_macro_pick_key, macro.name) else ""
        cancelSwapView?.setText(if (macro != null) R.string.cancel else R.string.layout_swap_cancel)
        val shown = if (swapping || macro != null) View.VISIBLE else View.GONE
        statusView?.visibility = shown
        cancelSwapView?.visibility = shown
        // Vyzva je i nad nahledem, kde se klepe (radek nize na strance nemusi byt videt).
        val waiting = swapping || macro != null
        captionView.text = if (waiting) statusView?.text else getString(R.string.preview).uppercase()
        captionView.letterSpacing = if (waiting) 0f else 0.08f
        captionView.textSize = if (waiting) 13f else 11f
        captionView.maxLines = 2
        applyTestButton()
        applyEditBar()
    }

    internal companion object {
        /** Vyber souboru vlastniho pisma. */
        const val REQ_FONT = 61
        const val EXTRA_EFFECT = "show_effect"
        const val EXTRA_SHARE_CODE = "share_code"
        /** Cast obsahu (u efektu pri tahu: 0 ocas, 1 stopa, 2 uspesne slovo). */
        const val EXTRA_PART = "part"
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

        const val CAT_STYLES = 0
        const val CAT_SHAPE = 1
        const val CAT_COLORS = 2
        const val CAT_WAITING = 6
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
        val NO_SPOT: Set<String> = setOf(
            "preset", "bar_height_dp",
        )

        /** Mapy maker na klavesach (podrzeni; `key_macros` je jen ze starsich nastaveni); rusi se spolecne. */
        val MACRO_MAPS = arrayOf("key_macros", "key_macros_hold")
        const val BLUE = 0xFF3B82F6.toInt()
        const val ORANGE = 0xFFF59E0B.toInt()
        const val GREEN = 0xFF22C55E.toInt()
        const val PURPLE = 0xFFA855F7.toInt()
    }
}
