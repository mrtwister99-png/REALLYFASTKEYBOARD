@file:Suppress("SpellCheckingInspection")

package cz.reallyfast

import android.content.ClipboardManager
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Rect
import android.graphics.Region
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.SpeechRecognizer
import android.text.InputType
import android.util.Log
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Tomovnice - InputMethodService. Tenka slupka: zivotni cyklus, InputConnection, haptika, zvuk.
 * Rozhodovani (navrhy, swipe, uceni, gesta, velka pismena...) dela Rust pres RustBridge.
 *
 * Zadne pozadi: zadny polling, zadne wake locky, zadne vlastni sluzby ani sit.
 */
class KeyboardService : InputMethodService(), KeyboardView.Listener,
    SuggestionBar.Callbacks, EmojiPanel.Callbacks, ClipboardPanel.Callbacks, CommandPanel.Callbacks {

    internal companion object {
        const val BACKEND_ON_DEVICE = 0
        const val BACKEND_GOOGLE = 1
        const val BACKEND_DEFAULT = 2
        const val BACKEND_OFFLINE = 3
        const val GOOGLE_APP = "com.google.android.googlequicksearchbox"
        const val GOOGLE_RECOGNIZER = "com.google.android.voicesearch.serviceapi.GoogleRecognitionService"
        /** Pauza pred prepoctem navrhu behem psani slova (ms). */
        const val SUGGEST_DELAY_MS = 35L
        /** Backspace vrati samocinnou opravu jen par vterin po ni. */
        const val AUTOFIX_REVERT_MS = 15_000L
        /** Pred timto znakem (hned pred slovem) se neopravuje: adresy, e-maily, hashtagy, cesty. */
        const val AUTOFIX_STOP = "@#/\\._-:"
        const val REATTACH_MAX = 48
        const val REATTACH_GRACE_MS = 400L
    }

    /** Posledni slovo vlozene swipem - lze ho nahradit alternativou nebo smazat jednim backspace. */
    internal class SwipeCommit(var text: String, var word: String, val before: String)

    private var root: LinearLayout? = null
    private var shoal: Shoal? = null
    private val shoreSpot = Rect()
    private val shoreAt = IntArray(2)
    private val ebbRun = Runnable { ebbNow() }
    internal var bar: SuggestionBar? = null
    internal var content: FrameLayout? = null
    internal var keyboard: KeyboardView? = null
    internal var emojiPanel: EmojiPanel? = null
    internal var clipPanel: ClipboardPanel? = null
    internal var cmdPanel: CommandPanel? = null
    /** Tabulka nad listou navrhu pri nahravani spoustece noveho povelu. */
    internal var learnTip: TextView? = null
    /** Dikuje se spoustec noveho hlasoveho povelu (podrzeni mikrofonu): vysledek se nevklada do textu. */
    internal var learningPhrase = false
    internal var theme: Theme = Theme.from(RustBridge.settings)

    internal val composing = StringBuilder()
    internal var lastSwipe: SwipeCommit? = null
    internal var autoSpace = false
    internal var shift = KeyboardView.SHIFT_OFF
    private var lastShiftTap = 0L
    internal var passwordField = false
    internal var noLearning = false
    internal var useComposing = true

    /** Pole, kde se nikdy neopravuje samo: hesla, URL, e-mail, jmena, pole bez navrhu a inkognito. */
    internal var noAutoFix = false

    /** Samocinna oprava slova: puvodni podoba, opravena podoba a znak, ktery se za ni vlozil. */
    internal class AutoFix(val original: String, val fixed: String, val tail: String, val at: Long)
    internal var pendingFix: Pair<String, String>? = null
    internal var lastFix: AutoFix? = null
    /** Slovo, jehoz opravu uzivatel vratil: v teto relaci se uz samo neopravuje (i kdyz se uceni vypne). */
    internal var rejectedFix: String? = null

    /** Slovo znovu pripojene k rozepsanemu po smazani zpet do nej (nenauci se podruhe, kdyz se nezmenilo). */
    internal var reattached: String? = null
    internal var reattachAt = 0L
    internal var reattachEnd = -1
    internal var searchMode = false
    internal var addWordMode = false

    /** Oprava slova ze swipe (dvojklep na slovo v liste): puvodni vlozeni, ktere se prepise. */
    internal var editWordMode = false
    internal var editTarget: SwipeCommit? = null
    internal var lastWordTapAt = 0L
    private var lastWordTapIndex = -1
    internal val searchQuery = StringBuilder()

    internal val handler = Handler(Looper.getMainLooper())
    internal val suggestionUpdate = Runnable { refreshSuggestions() }
    private val settingsListener: () -> Unit = { applySettings() }
    private var clipboard: ClipboardManager? = null
    /** Prave zkopirovany text nabizeny v liste a kdy se zkopiroval; zmizi po vlozeni, pri psani a po dvou minutach. */
    internal var clipOffer: String? = null
    internal var clipOfferAt = 0L
    /** Nabidka je citliva (heslo, kod): v liste je jen zamek s teckami, nikam se neuklada a nabizi se i v poli hesla. */
    internal var clipOfferSensitive = false
    private var lastClipStamp = 0L
    /** Posledni zachyceny text: kdyz telefon neda casove razitko, pozna se podle nej, ze je ve schrance neco noveho. */
    private var lastClipText = ""
    private var lastSensitiveStamp = 0L
    /** Prave nabizeny vysledek vypoctu (samostatna nabidka, ne slovni navrh). */
    internal var calcOffer: RustBridge.CalcHit? = null
    /** Poradi vstupniho pole (zmena = jine nebo znovu spustene pole) a bezici natahovaci mazani. */
    internal var inputSerial = 0
    internal var eraser: EraserGesture? = null
    internal var eraseSnapshot: EraseSnapshot? = null
    /** Naposledy smazany text pro Zpet (viz Undo.kt): pred kurzorem, za kurzorem a stav pro navazovani. */
    internal val undoSteps = ArrayList<UndoStep>()
    internal val eraserTick = Runnable { tickEraser() }
    internal var selecting: SpaceSelecting? = null
    internal val selectTick = Runnable { tickSpaceSelect() }
    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener { captureClipboard() }
    private var vibrator: Vibrator? = null
    private var audio: AudioManager? = null
    private var clicks: KeyClicks? = null

    internal val settings: Settings get() = RustBridge.settings

    // ------------------------------------------------------------------ zivotni cyklus

    override fun onCreate() {
        super.onCreate()
        // Jazyk rozhrani (CZ / EN z nastaveni) hned na zacatku, aby se pohled klavesnice postavil ve spravnem jazyce.
        UiLang.applyTo(this, "")
        appliedUiLang = UiLang.get(this)
        RustBridge.init(this)
        RustBridge.listeners.add(settingsListener)
        clipboard = getSystemService(CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.addPrimaryClipChangedListener(clipListener)
        vibrator = deviceVibrator(this)
        audio = getSystemService(AUDIO_SERVICE) as? AudioManager
        // Systemove zvuky dotyku muzou byt vypnute a nenactene; nacist predem, aby klik zaznel hned.
        try {
            audio?.loadSoundEffects()
        } catch (_: Throwable) {
            // zvuk neni kriticky
        }
    }

    override fun onDestroy() {
        try {
            recognizer?.destroy()
        } catch (_: Throwable) {
            // sluzba rozpoznavani uz nemusi existovat
        }
        recognizer = null
        offlineVoice?.release()
        offlineVoice = null
        RustBridge.listeners.remove(settingsListener)
        clipboard?.removePrimaryClipChangedListener(clipListener)
        clicks?.release()
        clicks = null
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private val barHeight: Int get() = (settings.barHeightDp * resources.displayMetrics.density + 0.5f).toInt()

    /** Vyska plochy klaves: radky * key_height_dp, nejvyse 50 % obrazovky. */
    private fun keysHeight(): Int = keyboardKeysHeight(resources, settings, barHeight)

    override fun onCreateInputView(): View {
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
        outer.addView(root, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        this.shoal?.stop()
        this.shoal = shoal

        this.root = root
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

    /** Vyska listy ohlasena pres insets (0 = nic neprislo). */
    private var navInset = 0
    private val screenAt = IntArray(2)

    /**
     * Spodni odsazeni klavesnice: vetsi z ohlasene vysky listy a skutecne zmereneho prekryvu spodku pohledu s listou.
     * Kdyz okno konci nad listou, je prekryv nula a nic se nemeni.
     */
    private fun liftAboveNavigation(v: View) {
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
            Log.i("fAZT", "spodni lista: ohlaseno=$navInset zmereno=$overlap")
            v.setPadding(0, 0, 0, bottom)
        }
    }

    /** Okno se zvetsi o pruh, ale aplikace pod nim se nehne; dotyk jen na klavesnici a viditelne casti. */
    override fun onComputeInsets(outInsets: Insets) {
        super.onComputeInsets(outInsets)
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

    private fun ebbNow() {
        if (passwordField || dictating || isFullscreenMode || !isInputViewShown) return
        if (keyboard?.visibility != View.VISIBLE) return
        shoal?.ebb()
    }

    private fun calmShoal() {
        handler.removeCallbacks(ebbRun)
        shoal?.stop()
    }

    private fun onNetted() {
        val n = Tide.gather(this)
        vibrate(30)
        showVoiceStatus("$n / x", 1500)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        calmShoal()
        super.onConfigurationChanged(newConfig)
    }

    /** Okamzita zmena tematu / velikosti / jazyka bez restartu klavesnice. */
    private fun applySettings() {
        val t0 = Perf.now()
        applySettingsInner()
        Perf.end("applySettings", t0)
    }

    private fun applySettingsInner() {
        theme = Theme.from(settings)
        root?.setBackgroundColor(theme.backgroundBottom)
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
    private fun applyTopGap(g: Int) {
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

    internal fun updateBarVisibility() {
        val s = settings
        val visible = s.showSuggestions || s.clipboardEnabled || searchMode
        bar?.visibility = if (visible) View.VISIBLE else View.GONE
        bar?.setClipboardVisible(s.clipboardEnabled)
        bar?.setMicVisible(s.voiceByButton && !passwordField)
        keyboard?.overflowTop = if (visible) barHeight else 0
        keyboard?.pushTopGap()
    }

    private fun applyWindowColors() {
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

    /** Krajina: zadny fullscreen "extract" rezim, klavesnice zustava dole. */
    override fun onEvaluateFullscreenMode(): Boolean = false

    /** Jazyk rozhrani, na ktery jsou prave prepnuta zdroje sluzby (prazdny = jeste ne). */
    private var appliedUiLang = ""

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        // Jine pole: rozdelane mazani se uz nikam nevraci ani nepokracuje.
        inputSerial++
        clearUndo()
        handler.removeCallbacks(eraserTick)
        eraser = null
        eraseSnapshot = null
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        // Jazyk rozhrani (CZ / EN z nastaveni): pri zmene se prepnou zdroje a pohled klavesnice se postavi znovu.
        if (UiLang.applyTo(this, appliedUiLang)) {
            appliedUiLang = UiLang.get(this)
            setInputView(onCreateInputView())
        }
        calmShoal()
        val type = info?.inputType ?: 0
        val cls = type and InputType.TYPE_MASK_CLASS
        val variation = type and InputType.TYPE_MASK_VARIATION
        passwordField = (cls == InputType.TYPE_CLASS_TEXT && (
            variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD)) ||
            (cls == InputType.TYPE_CLASS_NUMBER && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD)
        // Hesla a pole s "no personalized learning" (inkognito) se nikdy neuci.
        noLearning = passwordField ||
            ((info?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0
        useComposing = cls == InputType.TYPE_CLASS_TEXT && !passwordField
        noAutoFix = noLearning || cls != InputType.TYPE_CLASS_TEXT ||
            variation == InputType.TYPE_TEXT_VARIATION_URI ||
            variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS ||
            variation == InputType.TYPE_TEXT_VARIATION_PERSON_NAME ||
            variation == InputType.TYPE_TEXT_VARIATION_FILTER ||
            (type and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) != 0
        lastFix = null
        pendingFix = null

        if (!restarting) {
                composing.setLength(0)
            reattached = null
            lastSwipe = null
            autoSpace = false
            shift = KeyboardView.SHIFT_OFF
        } else {
            // Aplikace pole vyprazdnila (typicky po odeslani zpravy): rozepsane slovo se nesmi vratit.
            currentInputConnection?.let { dropStaleComposing(it) }
        }
        closeSearch(false)
        showKeyboard()
        keyboard?.let {
            it.swipeAllowed = !passwordField
            it.popupAllowed = !passwordField
            it.voiceAllowed = !passwordField
            val options = info?.imeOptions ?: 0
            it.enterAction = if (options and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0) KeyboardView.ENTER_DEFAULT else {
                when (options and EditorInfo.IME_MASK_ACTION) {
                    EditorInfo.IME_ACTION_SEARCH -> KeyboardView.ENTER_SEARCH
                    EditorInfo.IME_ACTION_SEND -> KeyboardView.ENTER_SEND
                    EditorInfo.IME_ACTION_NEXT, EditorInfo.IME_ACTION_GO -> KeyboardView.ENTER_NEXT
                    EditorInfo.IME_ACTION_DONE -> KeyboardView.ENTER_DONE
                    else -> KeyboardView.ENTER_DEFAULT
                }
            }
            it.desiredHeight = keysHeight()
            val numeric = cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE || cls == InputType.TYPE_CLASS_DATETIME
            it.setMode(if (numeric) KeyboardView.MODE_SYMBOLS else KeyboardView.MODE_LETTERS)
            it.reloadLayout()
        }
        updateBarVisibility()
        applyWindowColors()
        updateShift()
        // Zvuk 2: vzorky nacist predem, aby hral uz prvni stisk.
        if (settings.soundEnabled && settings.soundStyle == "2" && clicks == null) {
            clicks = try { KeyClicks(this) } catch (_: Throwable) { null }
        }
        // Kopie z doby, kdy klavesnice nebezela nebo ji system neohlasil.
        captureClipboard(changed = false)
        scheduleSuggestions()
        if (!restarting && !passwordField && !dictating && !isFullscreenMode && Tide.swell(this)) {
            handler.postDelayed(ebbRun, 1200L)
        }
    }

    /**
     * Pri kazdem zobrazeni znovu zaregistruje geometrii klaves pro swipe decoder (jadro je sdilene
     * s nastavenim; zkusebni rezim nahledu v nastaveni tam muze mit zapamatovanou svoji geometrii).
     */
    override fun onWindowShown() {
        super.onWindowShown()
        keyboard?.reloadLayout()
    }

    override fun onWindowHidden() {
        calmShoal()
        closeSearch(false)
        super.onWindowHidden()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        // Klavesnice mizi uprostred gesta: vratit vychozi stav, dokud je pole jeste nase.
        cancelEraser()
        endSpaceSelect()
        calmShoal()
        cancelDictation()
        flushSwipeLearning()
        composing.setLength(0)
        closeSearch(false)
        super.onFinishInputView(finishingInput)
        // Uzivatel uz z pole odesel: nastaveni se samo neotevre.
        handler.removeCallbacks(openSettingsLater)
    }

    override fun onUpdateSelection(oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int, candidatesStart: Int, candidatesEnd: Int) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        // Behem gumy se kurzor hybe nasimi zmenami: slova se znovu neskladaji a navrhy se neprepocitavaji.
        if (eraser != null || selecting != null) return
        // Uzivatel presunul kurzor mimo rozepsane slovo (nebo ho aplikace zrusila): ukoncit skladani.
        // Opozdena zprava po mazani (kandidati jeste nejsou nastaveni) nesmi zrusit prave pripojene slovo.
        val staleAfterReattach = candidatesStart == -1 && newSelStart == reattachEnd && newSelEnd == reattachEnd &&
            SystemClock.uptimeMillis() - reattachAt < REATTACH_GRACE_MS
        if (composing.isNotEmpty() && !staleAfterReattach &&
            (candidatesStart == -1 || newSelStart != candidatesEnd || newSelEnd != candidatesEnd)) {
            Log.w("fAZT", "editor zrusil skladani: cand=$candidatesStart..$candidatesEnd sel=$newSelStart composing=${composing.length}")
            composing.setLength(0)
            reattached = null
            currentInputConnection?.finishComposingText()
        }
        // Klepnuti (nebo posun kurzoru) na konec slova: slovo se znovu stane rozepsanym, aby se k nemu ukazaly podobna slova.
        if (composing.isEmpty() && !dictating && !searchMode && candidatesStart == -1 && newSelStart == newSelEnd && newSelStart != oldSelStart) {
            currentInputConnection?.let { reattachWord(it) }
        }
        if (composing.isEmpty() && SystemClock.uptimeMillis() - lastShiftTap > 600) updateShift()
        // Pri psani slova se navrhy pocitaji az po kratke pauze (kazde dalsi pismeno starsi vypocet zahodi).
        scheduleSuggestions(if (composing.isNotEmpty()) SUGGEST_DELAY_MS else 0L)
    }

    // ------------------------------------------------------------------ odezva

    override fun onPressFeedback(key: KeyboardView.Key) {
        val s = settings
        if (s.vibrationMs > 0) vibrate(s.vibrationMs.toLong())
        if (s.soundEnabled && s.soundStyle == "2") {
            try {
                (clicks ?: KeyClicks(this).also { clicks = it }).play(key.kind)
            } catch (_: Throwable) {
                // zvuk neni kriticky
            }
        } else if (s.soundEnabled) {
            val fx = when (key.kind) {
                KeyboardView.KIND_BACKSPACE -> AudioManager.FX_KEYPRESS_DELETE
                KeyboardView.KIND_SPACE -> AudioManager.FX_KEYPRESS_SPACEBAR
                KeyboardView.KIND_ENTER -> AudioManager.FX_KEYPRESS_RETURN
                else -> AudioManager.FX_KEYPRESS_STANDARD
            }
            try {
                audio?.playSoundEffect(fx, 0.6f)
            } catch (_: Throwable) {
                // zvuk neni kriticky
            }
        }
    }

    /**
     * Haptika pres Vibrator s USAGE_TOUCH: system (One UI) na ni uplatni vlastni nastaveni
     * intenzity dotykove odezvy, vcetne jejiho uplneho vypnuti.
     */
    private fun vibrate(ms: Long) {
        val v = vibrator ?: return
        try {
            v.vibrateTouch(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (_: Throwable) {
            // bez vibrace
        }
    }

    /** Potvrzeni ulozeni slova: dve vyrazne vibrace, druha delsi (i kdyz je vibrace klaves vypnuta). */
    internal fun vibrateSaved() {
        val v = vibrator ?: return
        try {
            val pattern = longArrayOf(0, 70, 90, 120)
            v.vibrate(VibrationEffect.createWaveform(pattern, -1))
        } catch (_: Throwable) {
            // bez vibrace
        }
    }

    // ------------------------------------------------------------------ klavesy

    override fun onEraseArm() = armEraser()

    override fun onEraseDisarm() {
        if (eraser == null) eraseSnapshot = null
    }

    override fun onEraseStart(geo: FloatArray): Boolean = startEraser(geo)

    override fun onEraseMove(u: Float) = moveEraser(u)

    override fun onEraseEnd() = endEraser()

    override fun onEraseCancel() = cancelEraser()

    override fun onSelectMove(x: Float, y: Float) = moveSpaceSelect(x, y)

    override fun onSelectEnd() = endSpaceSelect()

    override fun onKeyTap(key: KeyboardView.Key) {
        if (dictating) cancelDictation() // psani behem diktovani poslech ukonci
        when (key.kind) {
            KeyboardView.KIND_CHAR -> {
                typeText(String(Character.toChars(key.code)))
            }
            KeyboardView.KIND_SHIFT -> {
                val now = SystemClock.uptimeMillis()
                setShift(RustBridge.shiftTap(shift, now - lastShiftTap))
                lastShiftTap = now
            }
            KeyboardView.KIND_BACKSPACE -> backspace()
            KeyboardView.KIND_MODE -> keyboard?.setMode(
                when (key.code) {
                    KeyboardView.CODE_SYMBOLS -> KeyboardView.MODE_SYMBOLS
                    KeyboardView.CODE_SYMBOLS2 -> KeyboardView.MODE_SYMBOLS2
                    else -> KeyboardView.MODE_LETTERS
                }
            )
            KeyboardView.KIND_ENTER -> enter()
            KeyboardView.KIND_SPACE -> space()
            KeyboardView.KIND_MACRO -> showMacroMenu(key)
            KeyboardView.KIND_EMOJI -> showEmoji()
        }
    }

    override fun onAltText(text: String) = typeText(text, alreadyCased = true)

    override fun onKeyHold(key: KeyboardView.Key) {
        if (dictating) cancelDictation()
        if (key.kind == KeyboardView.KIND_MACRO) {
            showEmoji()
            return
        }
        val macro = key.holdMacro
        if (macro != null && !searchMode) insertMacro(macro)
    }

    override fun onSpaceLongPress() {
        onPressFeedback(keyboardSpaceKey)
        RustBridge.cycleLanguage()
    }

    internal val keyboardSpaceKey = KeyboardView.Key(0f, 0f, 0f, 0f, 0f, 0f, 32, KeyboardView.KIND_SPACE, "", "", "")
    private val keyboardBackspaceKey = KeyboardView.Key(0f, 0f, 0f, 0f, 0f, 0f, -2, KeyboardView.KIND_BACKSPACE, "", "", "")

    @JvmName("applyShift")
    internal fun setShift(state: Int) {
        shift = state
        keyboard?.shiftState = state
    }

    /** Text pred kurzorem (nejvyse `n` znaku), prazdny retezec kdyz editor neodpovi. */
    internal fun InputConnection.textBefore(n: Int): String = getTextBeforeCursor(n, 0)?.toString() ?: ""

    /** Konci text pred kurzorem presne retezcem `t`? */
    internal fun InputConnection.endsWithBefore(t: String): Boolean = getTextBeforeCursor(t.length, 0)?.toString() == t

    internal fun isWordChar(text: String): Boolean {
        if (text.isEmpty()) return false
        val cp = text.codePointAt(0)
        if (Character.charCount(cp) != text.length) return false
        return Character.isLetter(cp) || (cp == '\''.code && composing.isNotEmpty())
    }

    /** Pred dekodovanim dalsiho swipe: predchozi slovo je potvrzene (a jeho draha jeste v pameti). */
    override fun onBeforeSwipe() {
        flushSwipeLearning()
        // Predchozi slova pro razeni kandidatu; pri psani do pole v liste kontext aplikace neplati.
        if (!searchMode && !passwordField) RustBridge.swipeContext(currentInputConnection?.textBefore(48) ?: "")
    }

    private var macroMenu: List<RustBridge.Macro> = emptyList()

    /** Tlacitko maker: nabidka ulozenych maker + polozka pro jejich spravu. */
    private fun showMacroMenu(key: KeyboardView.Key) {
        val kv = keyboard ?: return
        macroMenu = RustBridge.macros().take(6)
        val labels = macroMenu.map { it.name } + getString(R.string.macros_edit)
        val icons = IntArray(labels.size) { if (it == labels.size - 1) KeyboardView.ICON_GEAR else KeyboardView.ICON_BOLT }
        kv.showMenu(key, labels, icons, KeyboardView.MENU_KIND_MACRO)
    }

    private fun insertMacro(m: RustBridge.Macro) {
        val ic = currentInputConnection ?: return
        flushSwipeLearning()
        ic.beginBatchEdit()
        commitComposing(ic)
        ic.commitText(fillPlaceholders(m.text), 1)
        ic.endBatchEdit()
        autoSpace = false
        updateShift()
        scheduleSuggestions()
    }

    internal fun openScreen(cls: Class<*>, flag: String? = null) {
        try {
            val i = Intent(this, cls).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (flag != null) i.putExtra(flag, true)
            startActivity(i)
            requestHideSelf(0)
        } catch (_: Throwable) {
            // obrazovku se nepodarilo otevrit - klavesnice bezi dal
        }
    }

    internal val reattachRequest = ExtractedTextRequest().apply { hintMaxChars = 1 }

    override fun onSwipeWords(words: List<String>) {
        if (words.isEmpty()) return
        if (searchMode) {
            // Pri oprave / pridani slova swipe nahradi napsane slovo (do vyhledavani emoji se nic nevklada).
            if (addWordMode) {
                searchQuery.setLength(0)
                searchQuery.append(words[0])
                if (shift == KeyboardView.SHIFT_ONCE) setShift(KeyboardView.SHIFT_OFF)
                updateSearch()
            }
            return
        }
        val ic = currentInputConnection ?: return
        flushSwipeLearning()
        ic.beginBatchEdit()
        commitComposing(ic)
        val before = ic.textBefore(64)
        val word = words[0]
        val text = (if (needsSpaceBefore(ic)) " " else "") + word + " "
        ic.commitText(text, 1)
        ic.endBatchEdit()
        // Uceni se odklada: uzivatel muze slovo jeste nahradit alternativou nebo smazat.
        lastSwipe = SwipeCommit(text, word, before)
        SwipeStats.add(this)
        keyboard?.glowWord(word)
        autoSpace = true
        if (shift == KeyboardView.SHIFT_ONCE) setShift(KeyboardView.SHIFT_OFF)
        swipeWords = words
        handler.removeCallbacks(suggestionUpdate)
        bar?.setSuggestions(words, 0)
    }

    // ------------------------------------------------------------------ navrhy

    /** Slovo, v jehoz strede stoji kurzor (bez rozepsaneho slova): kolik znaku je pred a za kurzorem. */
    internal class TapWord(val before: Int, val after: Int, val word: String)

    internal var tapWord: TapWord? = null

    /** Podrzeni navrhu v liste: dalsi dve slova ke stejnemu slovu / kontextu, ktera v liste nejsou. */
    override fun onMoreSuggestions(slot: Int): List<String> {
        val bar = bar ?: return emptyList()
        if (searchMode || dictating || voiceStatus) return emptyList()
        val swiped = lastSwipe
        if (swiped != null) {
            // Slovo po tahu se nelibi: dalsi dve podobna slova k podrzenemu navrhu, ktera v liste nejsou.
            val base = swipeWords.getOrNull(slot) ?: swiped.word
            val shownNow = bar.shownWords + swiped.word
            return RustBridge.suggestMore(base, "", false).filter { it !in shownNow }.take(2)
        }
        val ic = currentInputConnection ?: return emptyList()
        val tw = tapWord
        val all = when {
            composing.isNotEmpty() -> RustBridge.suggestMore(composing.toString(), "", false)
            tw != null -> RustBridge.suggestMore(tw.word, "", false)
            else -> RustBridge.suggestMore("", ic.textBefore(48), shift != KeyboardView.SHIFT_OFF)
        }
        val shown = bar.shownWords
        // Sest dalsich slov (3 sloty po dvou): kazdy slot ukaze svou dvojici; je-li jich min, dvojice se opakuji.
        val pairs = all.filter { it !in shown }.take(6).chunked(2)
        return if (pairs.isEmpty()) emptyList() else pairs[slot % pairs.size]
    }

    /** Podrzeni slova po tahu: jeho podoby s diakritikou. Jindy prazdne (podrzeni ukaze dalsi slova). */
    override fun onSuggestionVariants(slot: Int): List<String> {
        if (searchMode || dictating || voiceStatus || lastSwipe == null) return emptyList()
        val word = swipeWords.getOrNull(slot) ?: return emptyList()
        val variants = RustBridge.variants(word)
        if (variants.isNotEmpty()) return variants
        // Bez podob s diakritikou se podrzenim ukazou dalsi dve slova vedle sebe (vejir), ne nad sebou.
        val shownNow = bar?.shownWords.orEmpty() + (lastSwipe?.word ?: "")
        return RustBridge.suggestMore(word, "", false).filter { it !in shownNow }.take(2)
    }

    /** Vyber z vejire: podoba nahradi v liste podrzene slovo a vlozi se misto slova z tahu. */
    override fun onVariantPicked(slot: Int, word: String) {
        val ls = lastSwipe ?: return
        if (word == ls.word || currentInputConnection?.endsWithBefore(ls.text) != true) return
        var index = swipeWords.indexOf(word)
        if (index < 0) {
            if (slot !in swipeWords.indices) return
            index = slot
            swipeWords = swipeWords.toMutableList().also { it[slot] = word }
        }
        onSuggestionPicked(index, word)
    }

    /** Posledni slovo vlozene navrhem z listy a kdy / z jakeho policka; dvojklep na stejne policko ho otevre k uprave. */
    private var lastPick: SwipeCommit? = null
    private var lastPickAt = 0L
    private var lastPickIndex = -1

    override fun onSuggestionPicked(index: Int, word: String) {
        if (searchMode) return // v liste je pole hledani / opravy, ne navrhy
        if (dictating || voiceStatus) return // v liste je stav diktovani, ne navrh
        val ic = currentInputConnection ?: return
        // Dvojklep na navrh (normalni psani): slovo se neprepise dalsim navrhem, ale otevre se k uprave a pridani do slovniku.
        val pick = lastPick
        if (pick != null && lastSwipe == null && index == lastPickIndex && index != SuggestionBar.MORE_INDEX &&
            SystemClock.uptimeMillis() - lastPickAt <= 350L && composing.isEmpty() && ic.endsWithBefore(pick.text)
        ) {
            lastPick = null
            startEditWord(pick)
            return
        }
        lastPick = null
        onPressFeedback(keyboardSpaceKey)
        // Slovo z podrzene nabidky: lehke zabrneni i kdyz jsou vibrace klaves vypnute.
        if (index == SuggestionBar.MORE_INDEX && settings.vibrationMs <= 0) vibrate(30)
        val ls = lastSwipe
        if (ls != null) {
            if (word == ls.word) {
                // Dvojklep na vlozene slovo = oprava slova.
                val now = SystemClock.uptimeMillis()
                if (lastWordTapIndex == index && now - lastWordTapAt <= 350) {
                    lastWordTapAt = 0L
                    startEditWord(ls)
                    return
                }
                lastWordTapAt = now
                lastWordTapIndex = index
            } else {
                lastWordTapAt = 0L
            }
            // Nahrada slova ze swipe jinou alternativou.
            if (word != ls.word && ic.endsWithBefore(ls.text)) {
                val newText = (if (ls.text.startsWith(" ")) " " else "") + word + " "
                ic.beginBatchEdit()
                ic.deleteSurroundingText(ls.text.length, 0)
                ic.commitText(newText, 1)
                ic.endBatchEdit()
                // Uceni z oprav: prvni navrh byl spatne, uzivatel vybral jiny.
                if (!noLearning) RustBridge.correction(ls.word, word)
                ls.text = newText
                ls.word = word
            }
            bar?.setSuggestions(swipeWords, index)
            return
        }
        dropStaleComposing(ic)
        ic.beginBatchEdit()
        // Navrh muze byt text makra: doplni se datum a cas (u slov se nic nemeni).
        val insert = fillPlaceholders(word)
        val before: String
        var midWordPicked = false
        var insertedText = "$insert "
        if (composing.isNotEmpty()) {
            val typed = composing.toString()
            before = ic.getTextBeforeCursor(64, 0)?.toString()?.removeSuffix(typed) ?: ""
            composing.setLength(0)
            ic.commitText("$insert ", 1) // nahradi rozepsane slovo
            // Opravu (vybrane slovo neni jen doplneni napsaneho) si klavesnice pamatuje: priste ji nabidne drive.
            if (!noLearning && !word.startsWith(typed, ignoreCase = true)) RustBridge.correction(typed, word)
            if (word == reattached) {
                reattached = null
                ic.endBatchEdit()
                autoSpace = true
                if (shift == KeyboardView.SHIFT_ONCE) setShift(KeyboardView.SHIFT_OFF)
                updateShift()
                scheduleSuggestions()
                return // slovo uz je naucene, nezapocitat ho podruhe
            }
            reattached = null
        } else {
            val raw = ic.textBefore(64)
            val tw = tapWord?.takeIf { ic.endsWithBefore(it.word.substring(0, it.before)) }
            // Editor (typicky po zalomeni radku) muze rozepsane slovo uz "ztratit": kurzor je stale tesne za
            // jeho zacatkem. Navrh pak nahradi tento zacatek, aby se slovo nezdvojilo.
            val tail = raw.takeLastWhile { it.isLetter() || it == '\'' }
            if (tw != null) {
                // Klepnuti doprostred slova: navrh nahradi cele slovo (kus pred i za kurzorem), mezera se nepridava.
                before = raw.dropLast(tw.before)
                ic.deleteSurroundingText(tw.before, tw.after)
                ic.commitText(insert, 1)
                midWordPicked = true
                if (!noLearning && !word.equals(tw.word, ignoreCase = true)) RustBridge.correction(tw.word, word)
            } else if (tail.isNotEmpty() && tail.length <= REATTACH_MAX && word.startsWith(tail, ignoreCase = true)) {
                Log.w("fAZT", "navrh nahradil ztracene slovo: ${tail.length} -> ${word.length} znaku")
                before = raw.dropLast(tail.length)
                ic.deleteSurroundingText(tail.length, 0)
                ic.commitText("$insert ", 1)
            } else {
                before = raw
                insertedText = (if (needsSpaceBefore(ic)) " " else "") + insert + " "
                ic.commitText(insertedText, 1)
            }
        }
        ic.endBatchEdit()
        if (!midWordPicked && index != SuggestionBar.MORE_INDEX) {
            lastPick = SwipeCommit(insertedText, word, before)
            lastPickAt = SystemClock.uptimeMillis()
            lastPickIndex = index
        }
        learn(word, before)
        autoSpace = !midWordPicked
        tapWord = null
        if (shift == KeyboardView.SHIFT_ONCE) setShift(KeyboardView.SHIFT_OFF)
        updateShift()
        scheduleSuggestions()
    }

    /** Alternativy posledniho swipe (zobrazene v liste, dokud uzivatel nepise dal). */
    internal var swipeWords: List<String> = emptyList()

    // ------------------------------------------------------------------ velka pismena

    override fun onUndoAvailable(): Boolean = undoAvailable()

    override fun onGestureAction(action: Int) {
        if (searchMode) {
            // Gesta se v poli hledani / opravy tykaji dotazu, ne textu v aplikaci.
            if (action == RustBridge.ACTION_DELETE_WORD) {
                searchQuery.setLength(0)
                updateSearch()
            }
            return
        }
        val ic = currentInputConnection ?: return
        when (action) {
            RustBridge.ACTION_DELETE_WORD -> {
                lastSwipe = null
                if (composing.isNotEmpty()) {
                    composing.setLength(0)
                    ic.setComposingText("", 1)
                } else {
                    deleteWordBeforeCursor(ic)
                }
                autoSpace = false
                updateShift()
                scheduleSuggestions()
            }
            RustBridge.ACTION_CAPS_ON -> setShift(KeyboardView.SHIFT_CAPS)
            RustBridge.ACTION_HIDE_KEYBOARD -> requestHideSelf(0)
            RustBridge.ACTION_CURSOR_WORD_LEFT, RustBridge.ACTION_CURSOR_WORD_RIGHT -> {
                flushSwipeLearning()
                commitComposing(ic)
                val forward = action == RustBridge.ACTION_CURSOR_WORD_RIGHT
                val text = (if (forward) ic.getTextAfterCursor(64, 0) else ic.getTextBeforeCursor(64, 0))?.toString() ?: ""
                val n = RustBridge.wordJumpLen(text, forward)
                if (n > 0) moveCursorBy(ic, if (forward) n else -n)
            }
        }
    }

    /** Smaze slovo pred kurzorem (bez rozepsaneho slova). */
    internal fun deleteWordBeforeCursor(ic: InputConnection) {
        val before = ic.textBefore(64)
        val n = RustBridge.deleteWordLen(before)
        if (n > 0) {
            noteDeletedBefore(ic, before.takeLast(n))
            ic.deleteSurroundingText(n, 0)
        } else {
            noteSingleDeleted(ic)
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
        }
    }

    /** Pomaly tah po mezerniku: posun kurzoru po znacich. */
    override fun onCursorSteps(steps: Int) {
        if (searchMode) return
        val ic = currentInputConnection ?: return
        flushSwipeLearning()
        commitComposing(ic)
        autoSpace = false
        val code = if (steps < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
        repeat(min(abs(steps), 40)) { sendDownUpKeyEvents(code) }
    }

    /** Tah po mezerniku nahoru / dolu: kurzor o radek; na kraji textu se sipka neposila, at pole neztrati fokus. */
    override fun onCursorLine(direction: Int) {
        if (searchMode) return
        val ic = currentInputConnection ?: return
        flushSwipeLearning()
        commitComposing(ic)
        autoSpace = false
        val edge = if (direction < 0) ic.getTextBeforeCursor(1, 0) else ic.getTextAfterCursor(1, 0)
        if (edge != null && edge.isEmpty()) return
        sendDownUpKeyEvents(if (direction < 0) KeyEvent.KEYCODE_DPAD_UP else KeyEvent.KEYCODE_DPAD_DOWN)
    }

    private fun moveCursorBy(ic: InputConnection, deltaUtf16: Int) {
        val et = try {
            ic.getExtractedText(ExtractedTextRequest(), 0)
        } catch (_: Throwable) {
            null
        }
        if (et != null) {
            val pos = max(0, et.startOffset + et.selectionEnd + deltaUtf16)
            ic.setSelection(pos, pos)
        } else {
            val code = if (deltaUtf16 < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
            repeat(min(abs(deltaUtf16), 64)) { sendDownUpKeyEvents(code) }
        }
    }

    /** Vychozi velikost klavesnice na zacatku pinche (vyska v % obrazovky a vyska klavesy v dp), z ni se pocita zive. */
    private var pinchBase: IntArray? = null

    override fun onPinchStart() {
        val j = RustBridge.settings.json
        pinchBase = intArrayOf(j.optInt("key_height_dp", 56), j.optInt("row_gap_dp", 8))
    }

    override fun onPinchScale(scale: Float) {
        val base = pinchBase ?: return
        if (!settings.gesturePinchResize || !scale.isFinite() || scale <= 0f) return
        val k = scale.coerceIn(0.5f, 2f)
        // Meritko plati pro celou radu (klavesa + mezera), at se klavesnice meni presne tak, jak se hybou prsty.
        val pitch = base[0] + base[1] - 8
        val keyDp = ((pitch * k).roundToInt() - base[1] + 8).coerceIn(40, 72)
        // Zapisuje se jen skutecna zmena (cele dp), ne kazdy pohyb prstu.
        if (RustBridge.settings.json.optInt("key_height_dp", -1) == keyDp) return
        val edit = RustBridge.settings.edit()
        edit.put("key_height_dp", keyDp)
        RustBridge.setSettings(edit)
    }

    override fun onPinchEnd() {
        pinchBase = null
    }

    // ------------------------------------------------------------------ diktovani

    internal var recognizer: SpeechRecognizer? = null
    internal var recognizerBackend = -1
    /** Offline diktovani modelem v telefonu; vznikne pri prvnim pouziti. */
    internal var offlineVoice: WhisperDictation? = null
    internal var dictating = false
    /** Relace diktovani bezi (od podrzeni Enteru, dokud uzivatel nezavre panel krizkem nebo se diktovani nezrusi). */
    internal var voiceSession = false
    /** V liste navrhu je zobrazena hlaska diktovani (ne slova k vyberu). */
    internal var voiceStatus = false
    internal var dictationText = ""
    /** Diktovani je pozastavene: promluva skoncila, poslech nebezi a ceka na klepnuti na Play. */
    internal var voicePaused = false
    private var busyRetried = false
    internal var dictationPrefix = ""
    internal var dictationCapitalize = false
    /** Ktera sluzba rozpoznavani se pouzije (index do voiceBackends()); pamatuje se ta, ktera fungovala. */
    internal var backendIndex = -1
    private var backendAttempts = 0
    internal val voiceTimeout = Runnable {
        if (dictating) {
            cancelDictation()
            showVoiceStatus(getString(R.string.voice_nothing), 1500)
        }
    }

    internal val voicePrefs by lazy { getSharedPreferences("reallyfast_voice", MODE_PRIVATE) }

    /**
     * Podrzeny Enter: prepis reci na text pres sluzbu rozpoznavani reci v telefonu.
     * Aplikace sama nema pristup k internetu; zvuk zpracovava zvolena sluzba systemu.
     */
    override fun onVoiceStart() {
        if (dictating || searchMode || passwordField || !settings.voiceInput) return
        // Vypnute diktovani nebo chybejici model: otevre se nastaveni Hlas, kde se vse vybere.
        val engine = settings.voiceEngine
        if (engine == "off" || (engine == "offline" && !SpeechModel.installed(this))) {
            openVoiceScreen(if (engine == "off") R.string.voice_choose else R.string.voice_model_missing)
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            // Sluzba klavesnice o opravneni pozadat nemuze - otevre nastaveni, ktere se zepta.
            try {
                startActivity(
                    Intent(this, SettingsActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        .putExtra(EXTRA_REQUEST_MIC, true)
                )
            } catch (_: Throwable) {
                showVoiceStatus(getString(R.string.voice_permission), 2500)
            }
            return
        }
        val ic = currentInputConnection ?: return
        calmShoal()
        flushSwipeLearning()
        commitComposing(ic)
        closeSearch(false)
        showKeyboard()
        refreshDictationContext(ic)
        dictationText = ""
        backendAttempts = 0
        busyRetried = false
        voicePaused = false
        voiceSession = true
        dictating = true
        keyboard?.voiceLevel = 0f
        keyboard?.dictating = true
        showVoiceStatus(getString(R.string.voice_preparing))
        if (!startListening()) {
            endDictation()
            showVoiceStatus(getString(R.string.voice_unavailable), 3000)
            // Telefon nema zadnou sluzbu rozpoznavani: nabidne se nastaveni, kde se zapina / stahuje.
            if (voiceBackends().isEmpty()) handler.postDelayed(openSettingsLater, 1200)
        }
    }

    private val openSettingsLater = Runnable { openVoiceSettings() }

    /** Podrzeni mikrofonu: jednorazove nadiktovani spoustece noveho povelu, pak vyber, co udela. */
    override fun onVoiceLearn() {
        if (dictating || searchMode || passwordField || !settings.voiceInput) return
        learningPhrase = true
        onVoiceStart()
        if (!dictating) {
            learningPhrase = false
            return
        }
        voiceSession = false // jedna promluva, zadne Play / pauza
        learnTip?.visibility = View.VISIBLE
    }

    override fun onCommandSaved(ok: Boolean) {
        showKeyboard()
        showVoiceStatus(getString(if (ok) R.string.voice_learn_saved else R.string.voice_command_save_failed), 1800)
    }

    override fun onVoiceStop() {
        voiceSession = false
        if (!dictating) return
        if (voicePaused) {
            // Poslech nebezi, neni na co cekat: rovnou ukoncit.
            endDictation()
            voiceStatus = false
            updateShift()
            scheduleSuggestions()
            return
        }
        try {
            recognizer?.stopListening()
            offlineVoice?.stop()
        } catch (_: Throwable) {
            cancelDictation()
            return
        }
        showVoiceStatus(getString(R.string.voice_processing))
        // Kdyby sluzba neodpovedela, nenechat klavesnici viset v rezimu diktovani. Prepis modelem v telefonu trva dele.
        handler.removeCallbacks(voiceTimeout)
        handler.postDelayed(voiceTimeout, if (settings.voiceEngine == "offline") 180_000L else 7000L)
    }

    /** Po dokonceni diktovani se stiskne Enter (tlacitko Odeslat). */
    internal var sendAfterVoice = false

    /** Velke tlacitko "Odeslat": dokonci rozpracovany prepis a pak stiskne Enter (odeslani zpravy). */
    override fun onVoiceSend() {
        if (!dictating) return
        sendAfterVoice = true
        onVoiceStop()
    }

    /** Klepnuti na Play: znovu spusti poslech ve stejne relaci. */
    override fun onVoiceResume() {
        if (!dictating || !voicePaused) return
        voicePaused = false
        keyboard?.voicePaused = false
        continueSession()
    }

    /**
     * Tlacitko smazani na obrazovce diktovani: je-li videt prubezny prepis, zahodi ho a poslech
     * zacne znovu; jinak smaze posledni slovo pred kurzorem.
     */
    override fun onVoiceDelete() {
        if (!dictating) return
        onPressFeedback(keyboardBackspaceKey)
        val ic = currentInputConnection ?: return
        if (dictationText.isNotBlank()) {
            try {
                recognizer?.cancel()
                offlineVoice?.cancel()
            } catch (_: Throwable) {
                // ignorovat
            }
            ic.setComposingText("", 1)
            ic.finishComposingText()
            continueSession()
            return
        }
        lastSwipe = null
        deleteWordBeforeCursor(ic)
        autoSpace = false
        refreshDictationContext(ic)
    }

    /** Posledni text vlozeny diktovanim (povel "smazat naposledy nadiktovane"). */
    internal var lastDictated = ""

    internal val recognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            if (dictating) showVoiceStatus(getString(R.string.voice_listening))
        }

        override fun onBeginningOfSpeech() {}

        override fun onRmsChanged(rmsdB: Float) {
            // Hlasitost (cca -2 az 10 dB) -> 0..1; ridi velikost mikrofonu na klavesnici.
            keyboard?.voiceLevel = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
        }

        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onPartialResults(partialResults: Bundle?) {
            if (!dictating || voicePaused) return
            val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: return
            if (text.isBlank()) return
            dictationText = text
            if (learningPhrase) {
                showVoiceStatus(text) // spoustec povelu se do textu nevklada
                return
            }
            currentInputConnection?.setComposingText(dictated(text), 1)
        }

        override fun onResults(results: Bundle?) {
            if (!dictating || voicePaused) return
            val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                ?.takeIf { it.isNotBlank() } ?: dictationText
            val ic = currentInputConnection
            busyRetried = false
            if (learningPhrase) {
                finishLearn(text)
                return
            }
            if (text.isBlank() || ic == null) {
                ic?.finishComposingText()
                if (voiceSession && ic != null) {
                    pauseSession()
                    return
                }
                voiceSession = false
                endDictation()
                showVoiceStatus(getString(R.string.voice_nothing), 1500)
                return
            }
            voicePrefs.edit().putInt("backend", backendIndex).apply() // tahle sluzba funguje
            if (commitDictation(ic, text)) voiceSession = false
            if (voiceSession) {
                pauseSession()
                return
            }
            endDictation()
            voiceStatus = false
            updateShift()
            scheduleSuggestions()
        }

        override fun onError(error: Int) {
            if (!dictating || voicePaused) return
            if (learningPhrase) {
                if (dictationText.isNotBlank()) {
                    finishLearn(dictationText)
                    return
                }
                learningPhrase = false
            }
            val ic = currentInputConnection
            if (dictationText.isNotBlank() && ic != null) {
                // Castecny prepis nezahazovat.
                if (commitDictation(ic, dictationText)) voiceSession = false
                if (voiceSession) {
                    pauseSession()
                    return
                }
                endDictation()
                voiceStatus = false
                updateShift()
                scheduleSuggestions()
                return
            }
            val quiet = error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
            if (quiet && voiceSession) {
                ic?.finishComposingText()
                pauseSession()
                return
            }
            if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY && voiceSession && !busyRetried) {
                busyRetried = true
                handler.postDelayed({ if (dictating && voiceSession && !voicePaused) continueSession() }, 300)
                return
            }
            val permission = error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS
            val backends = voiceBackends().size
            backendAttempts++
            if (!quiet && !permission && backendAttempts < backends) {
                // Tahle sluzba nefunguje (napr. nema cestinu): zkusit dalsi.
                backendIndex = (backendIndex + 1) % backends
                if (voiceSession) {
                    showVoiceStatus(getString(R.string.voice_preparing))
                    if (startListening()) return
                } else {
                    ic?.finishComposingText()
                    endDictation(allowSend = false)
                    showVoiceStatus(getString(R.string.voice_retry), 3000)
                    return
                }
            }
            voiceSession = false
            ic?.finishComposingText()
            // Po chybe se nic samo neodesle (posledni veta by chybela).
            endDictation(allowSend = quiet)
            if (error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED || error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE) {
                // Chybi offline model jazyka: zkusi se stahnout, nebo se otevre nastaveni telefonu.
                showVoiceStatus(voiceErrorText(error), 2500)
                offerSpeechModel()
                return
            }
            showVoiceStatus(voiceErrorText(error), 3500)
        }
    }

    /** Nabidka nad klavesou: rychla (drzeni ?123) nebo makra. */
    override fun onMenuAction(kind: Int, index: Int) {
        if (kind == KeyboardView.MENU_KIND_MACRO) {
            // Nabidka muze byt oriznuta shora (malo mista): polozky se pocitaji od konce.
            val fromEnd = index - (keyboardMenuSize() - 1)
            val macroIndex = macroMenu.size + fromEnd
            if (fromEnd == 0) openScreen(MacrosActivity::class.java)
            else macroMenu.getOrNull(macroIndex)?.let { insertMacro(it) }
            return
        }
        if (kind == KeyboardView.MENU_KIND_UNDO) {
            performUndo()
            return
        }
        when (index) {
            KeyboardView.MENU_CLIPBOARD -> if (clipPanel?.visibility != View.VISIBLE) onClipboardClicked()
            KeyboardView.MENU_SETTINGS -> {
                openScreen(SettingsActivity::class.java)
            }
        }
    }

    private fun keyboardMenuSize(): Int = keyboard?.lastMenuSize ?: 0

    // ------------------------------------------------------------------ panely

    internal fun showKeyboard() {
        val wasHidden = keyboard?.visibility != View.VISIBLE
        keyboard?.visibility = View.VISIBLE
        if (wasHidden) keyboard?.reveal()
        emojiPanel?.visibility = View.GONE
        clipPanel?.visibility = View.GONE
        cmdPanel?.visibility = View.GONE
    }

    internal fun panelParams() = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, keysHeight())

    private fun showEmoji() {
        val content = content ?: return
        calmShoal()
        currentInputConnection?.let {
            flushSwipeLearning()
            commitComposing(it)
        }
        val panel = emojiPanel ?: EmojiPanel(this, theme, this).also {
            emojiPanel = it
            content.addView(it, panelParams())
        }
        panel.layoutParams = panelParams()
        panel.open()
        keyboard?.visibility = View.GONE
        clipPanel?.visibility = View.GONE
        panel.visibility = View.VISIBLE
        panel.reveal()
    }

    /** Mikrofon v liste: klepnutim se spusti diktovani stejne jako podrzenim Enteru. */
    override fun onVoiceClicked() {
        if (!settings.voiceByButton) return
        onVoiceStart()
    }

    override fun onClipboardClicked() {
        val content = content ?: return
        if (clipPanel?.visibility == View.VISIBLE) {
            showKeyboard()
            return
        }
        // Je-li neco oznaceneho, tlacitko schranky to zkopiruje; panel se otevira jen bez vyberu.
        if (copySelection()) return
        calmShoal()
        currentInputConnection?.let {
            flushSwipeLearning()
            commitComposing(it)
        }
        val panel = clipPanel ?: ClipboardPanel(this, theme, this).also {
            clipPanel = it
            content.addView(it, panelParams())
        }
        captureClipboard(changed = false)
        panel.layoutParams = panelParams()
        panel.refresh()
        keyboard?.visibility = View.GONE
        emojiPanel?.visibility = View.GONE
        panel.visibility = View.VISIBLE
        panel.reveal()
    }

    /** Zkopiruje oznaceny text do schranky; false = nic oznaceneho (nebo pole pro heslo). */
    private fun copySelection(): Boolean {
        if (passwordField) return false
        val selected = currentInputConnection?.getSelectedText(0)
        if (selected.isNullOrEmpty()) return false
        val manager = clipboard ?: return false
        manager.setPrimaryClip(android.content.ClipData.newPlainText("", selected.toString()))
        keyboard?.showCopiedNotice()
        return true
    }

    override fun onPanelBack() = showKeyboard()

    override fun onPanelBackspace() {
        onPressFeedback(keyboardSpaceKey)
        backspace()
    }

    override fun onEmojiPicked(emoji: String) {
        onPressFeedback(keyboardSpaceKey)
        currentInputConnection?.commitText(emoji, 1)
        RustBridge.emojiUsed(emoji)
    }

    /** Chytra akce k zkopirovanemu textu: telefon do kontaktu, odkaz ke sdileni, e-mail k napsani. */
    override fun onClipAction(text: String) {
        val t = ClipOffer.clean(text)
        val intent = when (ClipOffer.kind(text)) {
            ClipOffer.Kind.PHONE -> Intent(android.provider.ContactsContract.Intents.Insert.ACTION).apply {
                type = android.provider.ContactsContract.RawContacts.CONTENT_TYPE
                putExtra(android.provider.ContactsContract.Intents.Insert.PHONE, t)
            }
            ClipOffer.Kind.LINK -> Intent.createChooser(
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, t)
                },
                getString(R.string.clip_share_title),
            )
            ClipOffer.Kind.EMAIL -> Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:$t"))
            else -> return
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        clipOffer = null
        bar?.setOffer(null)
        scheduleSuggestions()
        try {
            startActivity(intent)
        } catch (_: Throwable) {
            // aplikace pro tuto akci v telefonu neni
        }
    }

    /** Klepnuti na vysledek: vlozi ho za vyraz, jen kdyz u kurzoru porad stoji ten, ke kteremu patri. */
    override fun onCalcPicked() {
        val offered = calcOffer ?: return
        calcOffer = null
        if (searchMode || dictating || passwordField) return
        val ic = currentInputConnection ?: return
        val now = calcAt(ic.getTextBeforeCursor(CALC_WINDOW, 0)?.toString() ?: "")
        if (now != offered || !ic.getSelectedText(0).isNullOrEmpty()) {
            scheduleSuggestions()
            return
        }
        ic.commitText(offered.insert, 1)
        autoSpace = false
        updateShift()
        scheduleSuggestions()
    }

    /** Zkopiruje nabizeny vysledek do schranky; vypocet v liste zustane. */
    override fun onCalcCopy() {
        val result = calcOffer?.result ?: return
        clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("", result))
    }

    override fun onClipPaste(text: String) {
        clipOffer = null
        bar?.setOffer(null)
        val ic = currentInputConnection ?: return
        flushSwipeLearning()
        commitComposing(ic)
        ic.commitText(text, 1)
        autoSpace = false
        showKeyboard()
        updateShift()
        scheduleSuggestions()
    }

    // ------------------------------------------------------------------ hledani emoji

    override fun onEmojiSearch() {
        beginSearch(add = false, edit = false, target = null, initial = "")
        setShift(KeyboardView.SHIFT_OFF)
    }

    /** Tlacitko "+" v liste: prida slovo u kurzoru (nebo rozepsane) do osobniho slovniku, jinak necha slovo napsat. */
    override fun onAddWordClicked() {
        // V polich pro hesla a bez uceni se z textu nic nebere.
        if (noLearning) return
        onPressFeedback(keyboardSpaceKey)
        bar?.spinPlus()
        val beforeText = currentInputConnection?.getTextBeforeCursor(48, 0)?.toString() ?: ""
        var word = if (composing.isNotEmpty()) composing.toString() else RustBridge.lastWord(beforeText)
        // Kurzor uprostred slova: pridava se cele slovo (i cast za kurzorem).
        if (composing.isEmpty() && word.isNotBlank() && beforeText.isNotEmpty() && beforeText.last().let { it.isLetter() || it == '\'' }) {
            val after = currentInputConnection?.getTextAfterCursor(48, 0)?.toString() ?: ""
            word += after.takeWhile { it.isLetter() || it == '\'' }
        }
        if (word.isNotBlank()) {
            showAddWordResult(RustBridge.addUserWord(word), word)
        } else {
            beginSearch(add = true, edit = false, target = null, initial = "")
        }
    }

    override fun onSearchResultPicked(emoji: String) = onEmojiPicked(emoji)

    override fun onSearchClosed() = closeSearch(true)

    /**
     * Zaznamena zkopirovany text do historie. Bezi jen na udalost systemu (zadny polling).
     * Citlive polozky (EXTRA_IS_SENSITIVE) a text, ktery vypada jako heslo, se neukladaji
     * (kontrolu hesla dela Rust). Nic se nikam neodesila.
     */
    /** `changed` = vola system pri zkopirovani; jinak dobirani pri zobrazeni, jen kdyz je ve schrance neco noveho. */
    /** Dvojite silne zabrneni: citliva informace ve schrance (plati i pri vypnute vibraci klaves). */
    private fun vibrateTwice() {
        try {
            val v = vibrator ?: deviceVibrator(this) ?: return
            v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 90, 110, 90), intArrayOf(0, 255, 0, 255), -1))
        } catch (_: Throwable) {
            // bez vibrace
        }
    }

    /** Citlivy text se nikam neuklada; jen se na chvili (jen v pameti) nabidne k vlozeni v liste, zakryty teckami. */
    private fun offerSensitive(text: String?) {
        if (text == null || !ClipOffer.usable(text)) return
        clipOffer = text
        clipOfferSensitive = true
        clipOfferAt = SystemClock.uptimeMillis()
        scheduleSuggestions()
    }

    private fun captureClipboard(changed: Boolean = true) {
        if (!settings.clipboardEnabled) return
        try {
            val clip = clipboard?.primaryClip ?: return
            if (clip.itemCount == 0) return
            val extras = clip.description?.extras
            val stamp = clip.description?.timestamp ?: 0L
            if (extras != null && extras.getBoolean("android.content.extra.IS_SENSITIVE", false)) {
                // Citliva polozka se nikam neuklada; uzivatel se to dozvi z hlasky na klavesnici.
                if (changed || (stamp != 0L && stamp != lastSensitiveStamp && System.currentTimeMillis() - stamp < 120_000L)) {
                    lastSensitiveStamp = stamp
                    val secret = clip.getItemAt(0)?.text?.toString()
                    handler.post {
                        keyboard?.showSensitiveNotice()
                        vibrateTwice()
                        offerSensitive(secret)
                    }
                }
                return
            }
            if (!changed && stamp != 0L && stamp == lastClipStamp) return
            lastClipStamp = stamp
            // Nektere aplikace davaji odkaz do schranky jako adresu, ne jako text.
            val item = clip.getItemAt(0) ?: return
            val text = item.text?.toString()
                ?: item.uri?.takeIf { it.scheme == "http" || it.scheme == "https" }?.toString() ?: return
            // Bez casoveho razitka se zdrojem noveho textu stava jiny text nez posledne zachyceny.
            if (!changed && stamp == 0L && text == lastClipText) return
            lastClipText = text
            // Co jadro nevzalo (heslo, kod), se nenabizi; jinak se text nabidne k vlozeni primo v liste.
            val fresh = changed || stamp == 0L || System.currentTimeMillis() - stamp < 120_000L
            val stored = RustBridge.clipAdd(text)
            if (stored && ClipOffer.usable(text) && fresh) {
                clipOffer = text
                clipOfferSensitive = false
                clipOfferAt = SystemClock.uptimeMillis()
                handler.post { scheduleSuggestions() }
            } else if (!stored && fresh && text.isNotBlank()) {
                // Text vypada jako heslo nebo kod: jadro ho nevzalo, klavesnice to rekne.
                handler.post {
                    keyboard?.showSensitiveNotice()
                    vibrateTwice()
                    offerSensitive(text)
                }
            }
        } catch (_: Throwable) {
            // Schranka nemusi byt dostupna (klavesnice neni aktivni) - ignorovat.
        }
    }
}
