@file:Suppress("SpellCheckingInspection")

package cz.reallyfast

import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Rect
import android.graphics.Region
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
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

/**
 * fAZT! - InputMethodService. Tenka slupka: zivotni cyklus, InputConnection, haptika, zvuk.
 * Rozhodovani (navrhy, swipe, uceni, gesta, velka pismena...) dela Rust pres RustBridge.
 *
 * Zadne pozadi: zadny polling, zadne wake locky, zadne vlastni sluzby ani sit.
 */
class KeyboardService : InputMethodService(), KeyboardView.Listener,
    SuggestionBar.Callbacks, EmojiPanel.Callbacks, ClipboardPanel.Callbacks, CommandPanel.Callbacks {

    private companion object {
        const val BACKEND_ON_DEVICE = 0
        const val BACKEND_GOOGLE = 1
        const val BACKEND_DEFAULT = 2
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
    private class SwipeCommit(var text: String, var word: String, val before: String)

    private var root: LinearLayout? = null
    private var shoal: Shoal? = null
    private val shoreSpot = Rect()
    private val shoreAt = IntArray(2)
    private val ebbRun = Runnable { ebbNow() }
    private var bar: SuggestionBar? = null
    private var content: FrameLayout? = null
    private var keyboard: KeyboardView? = null
    private var emojiPanel: EmojiPanel? = null
    private var clipPanel: ClipboardPanel? = null
    private var cmdPanel: CommandPanel? = null
    /** Tabulka nad listou navrhu pri nahravani spoustece noveho povelu. */
    private var learnTip: TextView? = null
    /** Dikuje se spoustec noveho hlasoveho povelu (podrzeni mikrofonu): vysledek se nevklada do textu. */
    private var learningPhrase = false
    private var theme: Theme = Theme.from(RustBridge.settings)

    private val composing = StringBuilder()
    private var lastSwipe: SwipeCommit? = null
    private var autoSpace = false
    private var shift = KeyboardView.SHIFT_OFF
    private var lastShiftTap = 0L
    private var passwordField = false
    private var noLearning = false
    private var useComposing = true

    /** Pole, kde se nikdy neopravuje samo: hesla, URL, e-mail, jmena, pole bez navrhu a inkognito. */
    private var noAutoFix = false

    /** Samocinna oprava slova: puvodni podoba, opravena podoba a znak, ktery se za ni vlozil. */
    private class AutoFix(val original: String, val fixed: String, val tail: String, val at: Long)
    private var pendingFix: Pair<String, String>? = null
    private var lastFix: AutoFix? = null
    /** Slovo, jehoz opravu uzivatel vratil: v teto relaci se uz samo neopravuje (i kdyz se uceni vypne). */
    private var rejectedFix: String? = null

    /** Slovo znovu pripojene k rozepsanemu po smazani zpet do nej (nenauci se podruhe, kdyz se nezmenilo). */
    private var reattached: String? = null
    private var reattachAt = 0L
    private var reattachEnd = -1
    private var searchMode = false
    private var addWordMode = false

    /** Oprava slova ze swipe (dvojklep na slovo v liste): puvodni vlozeni, ktere se prepise. */
    private var editWordMode = false
    private var editTarget: SwipeCommit? = null
    private var lastWordTapAt = 0L
    private var lastWordTapIndex = -1
    private val searchQuery = StringBuilder()

    private val handler = Handler(Looper.getMainLooper())
    private val suggestionUpdate = Runnable { refreshSuggestions() }
    private val settingsListener: () -> Unit = { applySettings() }
    private var clipboard: ClipboardManager? = null
    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener { captureClipboard() }
    private var vibrator: Vibrator? = null
    private var audio: AudioManager? = null

    private val settings: Settings get() = RustBridge.settings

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
        vibrator = (getSystemService(VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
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
        RustBridge.listeners.remove(settingsListener)
        clipboard?.removePrimaryClipChangedListener(clipListener)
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

        // Edge-to-edge: kdyz system necha okno klavesnice zasahovat pod gesto lista One UI,
        // odsadime obsah o vysku navigacni listy (jinak je inset 0 a nic se nemeni).
        root.setOnApplyWindowInsetsListener { v, insets ->
            val bottom = insets.getInsets(android.view.WindowInsets.Type.navigationBars()).bottom
            v.setPadding(0, 0, 0, bottom)
            insets
        }

        // Pruh nad listou (jinak GONE): pruhledny, bez barvy pozadi; barvu ma jen vnitrni root.
        val outer = LinearLayout(this)
        outer.orientation = LinearLayout.VERTICAL
        outer.clipChildren = false
        outer.clipToPadding = false
        val shoal = Shoal(this) { onNetted() }
        shoal.visibility = View.GONE
        outer.addView(shoal, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, shoal.strip))
        val tip = TextView(this)
        tip.text = getString(R.string.voice_learn_tip)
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

    private fun updateBarVisibility() {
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
            val flag = android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            w.insetsController?.setSystemBarsAppearance(if (theme.isLight) flag else 0, flag)
        } catch (_: Throwable) {
            // jen kosmetika
        }
    }

    /** Krajina: zadny fullscreen "extract" rezim, klavesnice zustava dole. */
    override fun onEvaluateFullscreenMode(): Boolean = false

    /** Jazyk rozhrani, na ktery jsou prave prepnuta zdroje sluzby (prazdny = jeste ne). */
    private var appliedUiLang = ""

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
        if (s.soundEnabled) {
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
            v.vibrate(
                VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE),
                VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH),
            )
        } catch (_: Throwable) {
            // bez vibrace
        }
    }

    /** Potvrzeni ulozeni slova: dve vyrazne vibrace, druha delsi (i kdyz je vibrace klaves vypnuta). */
    private fun vibrateSaved() {
        val v = vibrator ?: return
        try {
            val pattern = longArrayOf(0, 70, 90, 120)
            v.vibrate(VibrationEffect.createWaveform(pattern, -1))
        } catch (_: Throwable) {
            // bez vibrace
        }
    }

    // ------------------------------------------------------------------ klavesy

    override fun onKeyTap(key: KeyboardView.Key) {
        if (dictating) cancelDictation() // psani behem diktovani poslech ukonci
        when (key.kind) {
            KeyboardView.KIND_CHAR -> {
                val macro = key.macro
                if (macro != null && !searchMode) insertMacro(macro) else typeText(String(Character.toChars(key.code)))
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

    private val keyboardSpaceKey = KeyboardView.Key(0f, 0f, 0f, 0f, 0f, 0f, 32, KeyboardView.KIND_SPACE, "", "", "")
    private val keyboardBackspaceKey = KeyboardView.Key(0f, 0f, 0f, 0f, 0f, 0f, -2, KeyboardView.KIND_BACKSPACE, "", "", "")

    private fun setShift(state: Int) {
        shift = state
        keyboard?.shiftState = state
    }

    /** Text pred kurzorem (nejvyse `n` znaku), prazdny retezec kdyz editor neodpovi. */
    private fun InputConnection.textBefore(n: Int): String = getTextBeforeCursor(n, 0)?.toString() ?: ""

    /** Konci text pred kurzorem presne retezcem `t`? */
    private fun InputConnection.endsWithBefore(t: String): Boolean = getTextBeforeCursor(t.length, 0)?.toString() == t

    private fun isWordChar(text: String): Boolean {
        if (text.isEmpty()) return false
        val cp = text.codePointAt(0)
        if (Character.charCount(cp) != text.length) return false
        return Character.isLetter(cp) || (cp == '\''.code && composing.isNotEmpty())
    }

    private fun typeText(text: String, alreadyCased: Boolean = false) {
        if (searchMode) {
            searchQuery.append(if (!alreadyCased && shift != KeyboardView.SHIFT_OFF) text.uppercase() else text)
            if (shift == KeyboardView.SHIFT_ONCE) setShift(KeyboardView.SHIFT_OFF)
            updateSearch()
            return
        }
        val ic = currentInputConnection ?: return
        flushSwipeLearning()
        lastFix = null
        val out = if (!alreadyCased && shift != KeyboardView.SHIFT_OFF) text.uppercase() else text
        if (useComposing && isWordChar(out)) {
            dropStaleComposing(ic)
            if (composing.isEmpty()) reattached = null
            composing.append(out)
            ic.setComposingText(composing, 1)
            autoSpace = false
            if (shift == KeyboardView.SHIFT_ONCE) setShift(KeyboardView.SHIFT_OFF)
        } else {
            val punctuation = out.length == 1 && out[0] in ".,!?:;"
            ic.beginBatchEdit()
            fixAccents(ic)
            if (punctuation) autoReplace(ic)
            commitComposing(ic)
            // Po automaticke mezere (swipe / navrh) patri interpunkce tesne za slovo.
            if (punctuation && autoSpace && ic.endsWithBefore(" ")) {
                ic.deleteSurroundingText(1, 0)
            }
            ic.commitText(out, 1)
            finishFix(out)
            ic.endBatchEdit()
            autoSpace = false
            if (shift == KeyboardView.SHIFT_ONCE) setShift(KeyboardView.SHIFT_OFF)
            updateShift()
        }
        scheduleSuggestions(if (composing.isNotEmpty()) SUGGEST_DELAY_MS else 0L)
    }

    /**
     * Aplikace (napr. po odeslani zpravy) mohla pole vyprazdnit bez hlaseni zmeny vyberu.
     * Kdyz rozepsane slovo neni pred kurzorem, zahodime ho, aby se nevratilo zpet do pole.
     */
    private fun dropStaleComposing(ic: InputConnection) {
        if (composing.isEmpty()) return
        if (ic.endsWithBefore(composing.toString())) return
        Log.w("fAZT", "rozepsane slovo v poli chybi, zahazuji: ${composing.length} znaku")
        composing.setLength(0)
        reattached = null
    }

    /**
     * Mezernik / interpunkce: neznamemu rozepsanemu slovu bez diakritiky se diakritika doplni
     * (kdyz -> když), je-li to zapnute. Znama slova a osobni slova se nemeni.
     */
    private fun fixAccents(ic: InputConnection) {
        if (composing.isEmpty() || !settings.autoDiacritics) return
        val typed = composing.toString()
        val fixed = RustBridge.autoAccent(typed)
        if (fixed.isEmpty() || fixed == typed) return
        composing.setLength(0)
        composing.append(fixed)
        ic.setComposingText(composing, 1)
    }

    /**
     * Mezernik / interpunkce: neznamemu slovu s jednoznacnou opravou (preklep) se oprava provede sama (Rust rozhoduje).
     * Ne v polich bez oprav, ne uprostred adresy (@ # / . _ - :), ne u slova, jehoz opravu uzivatel prave vratil.
     * Backspace hned po oprave vrati puvodni slovo.
     */
    private fun autoReplace(ic: InputConnection) {
        pendingFix = null
        if (composing.isEmpty() || noAutoFix || editWordMode || !settings.autoReplace) return
        val typed = composing.toString()
        if (typed == rejectedFix) return
        val before = ic.getTextBeforeCursor(typed.length + 1, 0)?.toString() ?: ""
        if (before.length > typed.length && AUTOFIX_STOP.indexOf(before[before.length - typed.length - 1]) >= 0) return
        val fixed = RustBridge.autoReplace(typed)
        if (fixed.isEmpty() || fixed == typed) return
        composing.setLength(0)
        composing.append(fixed)
        ic.setComposingText(composing, 1)
        pendingFix = typed to fixed
    }

    /** Za opravenym slovem se vlozil `tail`: zapamatuje si opravu pro Backspace. */
    private fun finishFix(tail: String) {
        val p = pendingFix
        pendingFix = null
        lastFix = if (p == null) null else AutoFix(p.first, p.second, tail, SystemClock.uptimeMillis())
    }

    /** Backspace hned po samocinne oprave: vrati puvodni slovo (jako rozepsane) a zapamatuje si, ze oprava nepatri. */
    private fun revertFix(ic: InputConnection): Boolean {
        val fx = lastFix
        lastFix = null
        if (fx == null || composing.isNotEmpty() || SystemClock.uptimeMillis() - fx.at > AUTOFIX_REVERT_MS) return false
        val done = fx.fixed + fx.tail
        if (!ic.endsWithBefore(done)) return false
        ic.beginBatchEdit()
        ic.deleteSurroundingText(done.length, 0)
        composing.setLength(0)
        composing.append(fx.original)
        ic.setComposingText(composing, 1)
        ic.endBatchEdit()
        rejectedFix = fx.original
        if (!noLearning) RustBridge.correction(fx.original, "")
        return true
    }

    /** Potvrdi rozepsane slovo (a nauci se ho). */
    private fun commitComposing(ic: InputConnection) {
        if (composing.isEmpty()) return
        val word = composing.toString()
        composing.setLength(0)
        val unchanged = word == reattached
        reattached = null
        val before = ic.getTextBeforeCursor(64, 0)?.toString()?.removeSuffix(word) ?: ""
        ic.finishComposingText()
        if (!unchanged) learn(word, before)
    }

    private fun learn(word: String, textBefore: String) {
        if (noLearning) return
        RustBridge.learn(word, textBefore, false)
    }

    private fun flushSwipeLearning() {
        if (editWordMode) return // slovo se prave opravuje, nebylo to potvrzene
        val ls = lastSwipe ?: return
        lastSwipe = null
        if (!noLearning) RustBridge.learn(ls.word, ls.before, true)
    }

    /** Pred dekodovanim dalsiho swipe: predchozi slovo je potvrzene (a jeho draha jeste v pameti). */
    override fun onBeforeSwipe() = flushSwipeLearning()

    private fun space() {
        if (searchMode) {
            searchQuery.append(' ')
            updateSearch()
            return
        }
        val ic = currentInputConnection ?: return
        flushSwipeLearning()
        lastFix = null
        if (expandShortcut(ic)) {
            autoSpace = true
            updateShift()
            scheduleSuggestions()
            return
        }
        ic.beginBatchEdit()
        if (composing.isNotEmpty()) {
            fixAccents(ic)
            autoReplace(ic)
            commitComposing(ic)
            ic.commitText(" ", 1)
            finishFix(" ")
        } else if (autoSpace) {
            // Mezera uz byla vlozena automaticky za slovem ze swipe / navrhu.
        } else {
            val before = ic.textBefore(2)
            if (settings.doubleSpaceToPeriod && useComposing && RustBridge.doubleSpacePeriod(before)) {
                ic.deleteSurroundingText(1, 0)
                ic.commitText(". ", 1)
            } else {
                ic.commitText(" ", 1)
            }
        }
        ic.endBatchEdit()
        autoSpace = false
        if (keyboard?.mode != KeyboardView.MODE_LETTERS && useComposing) keyboard?.setMode(KeyboardView.MODE_LETTERS)
        updateShift()
        scheduleSuggestions()
    }

    /**
     * Zkratka makra: kdyz posledni "slovo" pred kurzorem (i rozepsane) odpovida zkratce,
     * nahradi se textem makra. Vraci true, kdyz doslo k nahrade.
     */
    private fun expandShortcut(ic: InputConnection): Boolean {
        if (passwordField || autoSpace) return false
        val before = ic.getTextBeforeCursor(24, 0)?.toString() ?: return false
        val token = before.takeLastWhile { !it.isWhitespace() }
        if (token.isEmpty() || token.length == before.length && before.length == 24) return false
        val text = RustBridge.expandShortcut(token)
        if (text.isEmpty()) return false
        ic.beginBatchEdit()
        composing.setLength(0)
        ic.finishComposingText()
        ic.deleteSurroundingText(token.length, 0)
        ic.commitText(fillPlaceholders(text) + " ", 1)
        ic.endBatchEdit()
        return true
    }

    /** {datum} / {date} a {cas} / {time} v textu makra se nahradi aktualnim datem a casem. */
    private fun fillPlaceholders(text: String): String {
        if (text.indexOf('{') < 0) return text
        val now = java.util.Date()
        val date = java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(now)
        val time = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(now)
        return text.replace("{datum}", date).replace("{date}", date).replace("{cas}", time).replace("{time}", time)
    }

    // ------------------------------------------------------------------ makra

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

    private fun openScreen(cls: Class<*>, flag: String? = null) {
        try {
            val i = Intent(this, cls).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (flag != null) i.putExtra(flag, true)
            startActivity(i)
            requestHideSelf(0)
        } catch (_: Throwable) {
            // obrazovku se nepodarilo otevrit - klavesnice bezi dal
        }
    }

    private fun backspace() {
        if (searchMode) {
            if (searchQuery.isNotEmpty()) searchQuery.setLength(searchQuery.offsetByCodePoints(searchQuery.length, -1))
            updateSearch()
            return
        }
        val ic = currentInputConnection ?: return
        var wholeWord = false
        dropStaleComposing(ic)
        if (revertFix(ic)) {
            autoSpace = false
            updateShift()
            scheduleSuggestions(SUGGEST_DELAY_MS)
            return
        }
        if (composing.isNotEmpty()) {
            composing.setLength(composing.offsetByCodePoints(composing.length, -1))
            ic.setComposingText(composing, 1)
        } else {
            val ls = lastSwipe
            lastSwipe = null
            if (ls != null && ic.endsWithBefore(ls.text)) {
                wholeWord = true
                // Backspace hned po swipe smaze cele vlozene slovo; klavesnice si zapamatuje,
                // ze tohle slovo nebylo to prave, a priste ho nabidne niz.
                ic.deleteSurroundingText(ls.text.length, 0)
                if (!noLearning) RustBridge.correction(ls.word, "")
            } else {
                if (ls != null && !noLearning) RustBridge.learn(ls.word, ls.before, true)
                sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            }
        }
        autoSpace = false
        if (!wholeWord) reattachWord(ic)
        updateShift()
        scheduleSuggestions(if (composing.isNotEmpty()) SUGGEST_DELAY_MS else 0L)
    }

    /**
     * Po smazani zpet do slova (kurzor tesne za slovem, za kurzorem uz neni pismeno) se slovo znovu stane
     * rozepsanym: ukazou se k nemu navrhy a psani / mazani v nem pokracuje. Slova jsou posloupnosti pismen
     * s apostrofem uvnitr, nejvyse REATTACH_MAX znaku (delsi se nepripojuji, aby se nerezala v pulce).
     */
    private fun reattachWord(ic: InputConnection) {
        if (!useComposing || passwordField || composing.isNotEmpty()) return
        val before = ic.getTextBeforeCursor(REATTACH_MAX + 1, 0)?.toString() ?: return
        val after = ic.getTextAfterCursor(1, 0)?.toString() ?: return
        if (before.isEmpty() || !Character.isLetter(before.codePointBefore(before.length))) return
        if (after.isNotEmpty() && isWordCodePoint(after.codePointAt(0))) return
        var i = before.length
        while (i > 0) {
            val cp = before.codePointBefore(i)
            if (!isWordCodePoint(cp)) break
            i -= Character.charCount(cp)
        }
        while (i < before.length && before[i] == '\'') i++ // apostrof na zacatku slova k nemu nepatri
        val word = before.substring(i)
        if (word.isEmpty() || word.length > REATTACH_MAX) return
        val et = ic.getExtractedText(reattachRequest, 0) ?: return
        if (et.selectionStart != et.selectionEnd) return // vyber textu
        val end = et.startOffset + et.selectionEnd
        val start = end - word.length
        if (start < 0) return
        ic.beginBatchEdit()
        ic.setComposingRegion(start, end)
        ic.endBatchEdit()
        composing.append(word)
        reattached = word
        reattachAt = SystemClock.uptimeMillis()
        reattachEnd = end
    }

    private fun isWordCodePoint(cp: Int) = Character.isLetter(cp) || cp == '\''.code

    private val reattachRequest = ExtractedTextRequest().apply { hintMaxChars = 1 }

    private fun enter() {
        if (searchMode) {
            val query = searchQuery.toString().trim()
            val target = editTarget
            if (editWordMode && target != null) {
                finishEditWord(target, query)
            } else if (addWordMode && query.isNotEmpty()) {
                val ok = RustBridge.addUserWord(query)
                if (ok) bar?.markConfirmed()
                closeSearch(true)
                showAddWordResult(ok, query)
            } else {
                closeSearch(true)
            }
            return
        }
        val ic = currentInputConnection ?: return
        flushSwipeLearning()
        commitComposing(ic)
        val info = currentInputEditorInfo
        val options = info?.imeOptions ?: 0
        val action = options and EditorInfo.IME_MASK_ACTION
        val multiLine = ((info?.inputType ?: 0) and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0
        val hasAction = (options and EditorInfo.IME_FLAG_NO_ENTER_ACTION) == 0 &&
            action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED
        when {
            hasAction -> ic.performEditorAction(action)
            multiLine -> ic.commitText("\n", 1)
            else -> sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
        }
        autoSpace = false
        updateShift()
        scheduleSuggestions()
    }

    private fun needsSpaceBefore(ic: InputConnection): Boolean {
        val before = ic.textBefore(1)
        if (before.isEmpty()) return false
        val c = before[0]
        return !c.isWhitespace() && c !in "([{\"'/-@#_"
    }

    // ------------------------------------------------------------------ swipe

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
        keyboard?.glowWord(word)
        autoSpace = true
        if (shift == KeyboardView.SHIFT_ONCE) setShift(KeyboardView.SHIFT_OFF)
        swipeWords = words
        handler.removeCallbacks(suggestionUpdate)
        bar?.setSuggestions(words, 0)
    }

    // ------------------------------------------------------------------ navrhy

    /** Naplanuje prepocet navrhu; s `delayMs` se pri rychlem psani spoji do jednoho vypoctu po poslednim pismenu. */
    private fun scheduleSuggestions(delayMs: Long = 0L) {
        handler.removeCallbacks(suggestionUpdate)
        if (delayMs > 0L) handler.postDelayed(suggestionUpdate, delayMs) else handler.post(suggestionUpdate)
    }

    private fun refreshSuggestions() {
        val bar = bar ?: return
        if (searchMode) {
            syncBarToMode() // invariant: v rezimu hledani / opravy je v liste vzdy pole, nikdy navrhy
            return
        }
        if (dictating) return
        if (lastSwipe != null) {
            // Po docasne hlasce (napr. "pridano do slovniku") vratit alternativy posledniho swipe.
            if (voiceStatus) {
                voiceStatus = false
                bar.setSuggestions(swipeWords, 0)
            }
            return
        }
        voiceStatus = false
        if (!settings.showSuggestions || passwordField || !useComposing) {
            bar.setSuggestions(emptyList())
            return
        }
        if (composing.isNotEmpty()) {
            bar.setSuggestions(RustBridge.suggest(composing.toString(), "", false))
        } else {
            val ic = currentInputConnection
            tapWord = ic?.let { midWordAt(it) }
            val tw = tapWord
            if (tw != null) {
                // Kurzor uprostred slova (klepnuti do textu): navrhy jsou podobna slova k cemu slovu, ne dalsi slovo.
                bar.setSuggestions(RustBridge.suggest(tw.word, "", false))
                return
            }
            val before = ic?.getTextBeforeCursor(48, 0)?.toString() ?: ""
            bar.setSuggestions(RustBridge.suggest("", before, shift != KeyboardView.SHIFT_OFF))
        }
    }

    /** Slovo, v jehoz strede stoji kurzor (bez rozepsaneho slova): kolik znaku je pred a za kurzorem. */
    private class TapWord(val before: Int, val after: Int, val word: String)

    private var tapWord: TapWord? = null

    private fun midWordAt(ic: InputConnection): TapWord? {
        val b = ic.getTextBeforeCursor(REATTACH_MAX + 1, 0)?.toString() ?: return null
        val a = ic.getTextAfterCursor(REATTACH_MAX + 1, 0)?.toString() ?: return null
        val wb = b.takeLastWhile { it.isLetter() || it == '\'' }
        val wa = a.takeWhile { it.isLetter() || it == '\'' }
        if (wb.isEmpty() || wa.isEmpty() || wb.length + wa.length > REATTACH_MAX) return null
        return TapWord(wb.length, wa.length, wb + wa)
    }

    /** Podrzeni navrhu v liste: dalsi dve slova ke stejnemu slovu / kontextu, ktera v liste nejsou. */
    override fun onMoreSuggestions(slot: Int): List<String> {
        val bar = bar ?: return emptyList()
        if (searchMode || dictating || voiceStatus || lastSwipe != null) return emptyList()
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

    override fun onSuggestionPicked(index: Int, word: String) {
        if (searchMode) return // v liste je pole hledani / opravy, ne navrhy
        if (dictating || voiceStatus) return // v liste je stav diktovani, ne navrh
        val ic = currentInputConnection ?: return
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
        ic.beginBatchEdit()
        // Navrh muze byt text makra: doplni se datum a cas (u slov se nic nemeni).
        val insert = fillPlaceholders(word)
        val before: String
        var midWordPicked = false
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
                ic.commitText((if (needsSpaceBefore(ic)) " " else "") + insert + " ", 1)
            }
        }
        ic.endBatchEdit()
        learn(word, before)
        autoSpace = !midWordPicked
        tapWord = null
        if (shift == KeyboardView.SHIFT_ONCE) setShift(KeyboardView.SHIFT_OFF)
        updateShift()
        scheduleSuggestions()
    }

    /** Alternativy posledniho swipe (zobrazene v liste, dokud uzivatel nepise dal). */
    private var swipeWords: List<String> = emptyList()

    // ------------------------------------------------------------------ velka pismena

    private fun updateShift() {
        if (shift == KeyboardView.SHIFT_CAPS) return
        var want = KeyboardView.SHIFT_OFF
        val info = currentInputEditorInfo
        if (settings.autoCapitalize && useComposing && info != null && composing.isEmpty()) {
            val type = info.inputType
            val variation = type and InputType.TYPE_MASK_VARIATION
            val excluded = variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS ||
                variation == InputType.TYPE_TEXT_VARIATION_URI
            if (!excluded) {
                val before = currentInputConnection?.getTextBeforeCursor(32, 0)?.toString() ?: ""
                want = when {
                    type and InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS != 0 -> KeyboardView.SHIFT_ONCE
                    type and InputType.TYPE_TEXT_FLAG_CAP_WORDS != 0 &&
                        (before.isEmpty() || before.last().isWhitespace()) -> KeyboardView.SHIFT_ONCE
                    type and InputType.TYPE_TEXT_FLAG_CAP_SENTENCES != 0 &&
                        RustBridge.shouldCapitalize(before) -> KeyboardView.SHIFT_ONCE
                    else -> KeyboardView.SHIFT_OFF
                }
            }
        }
        setShift(want)
    }

    // ------------------------------------------------------------------ gesta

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
    private fun deleteWordBeforeCursor(ic: InputConnection) {
        val n = RustBridge.deleteWordLen(ic.textBefore(64))
        if (n > 0) ic.deleteSurroundingText(n, 0) else sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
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

    override fun onPinchScale(scale: Float) = RustBridge.pinch(scale)

    // ------------------------------------------------------------------ diktovani

    private var recognizer: SpeechRecognizer? = null
    private var recognizerBackend = -1
    private var dictating = false
    /** Relace diktovani bezi (od podrzeni Enteru, dokud uzivatel nezavre panel krizkem nebo se diktovani nezrusi). */
    private var voiceSession = false
    /** V liste navrhu je zobrazena hlaska diktovani (ne slova k vyberu). */
    private var voiceStatus = false
    private var dictationText = ""
    /** Diktovani je pozastavene: promluva skoncila, poslech nebezi a ceka na klepnuti na Play. */
    private var voicePaused = false
    private var busyRetried = false
    private var dictationPrefix = ""
    private var dictationCapitalize = false
    /** Ktera sluzba rozpoznavani se pouzije (index do voiceBackends()); pamatuje se ta, ktera fungovala. */
    private var backendIndex = -1
    private var backendAttempts = 0
    private val voiceTimeout = Runnable {
        if (dictating) {
            cancelDictation()
            showVoiceStatus(getString(R.string.voice_nothing), 1500)
        }
    }

    private val voicePrefs by lazy { getSharedPreferences("reallyfast_voice", MODE_PRIVATE) }

    /**
     * Dostupne sluzby rozpoznavani reci v poradi, v jakem se zkousi:
     * 1) rozpoznavani primo v zarizeni, 2) sluzba aplikace Google, 3) vychozi sluzba systemu.
     * Kdyz jedna selze (napr. nema stazenou cestinu), zkusi se dalsi. Sluzby 2 a 3 mohou posilat zvuk na server.
     */
    private fun voiceBackends(): List<Int> {
        val list = ArrayList<Int>(3)
        if (onDeviceAvailable()) list.add(BACKEND_ON_DEVICE)
        try {
            packageManager.getPackageInfo(GOOGLE_APP, 0)
            list.add(BACKEND_GOOGLE)
        } catch (_: Throwable) {
            // aplikace Google neni nainstalovana
        }
        if (SpeechRecognizer.isRecognitionAvailable(this)) list.add(BACKEND_DEFAULT)
        return list
    }

    /** Vrati rozpoznavac pro zvolenou sluzbu; pri zmene sluzby stary zrusi. */
    private fun useRecognizer(backend: Int): SpeechRecognizer {
        recognizer?.let { if (recognizerBackend == backend) return it }
        try {
            recognizer?.destroy()
        } catch (_: Throwable) {
            // stara sluzba uz nemusi existovat
        }
        recognizer = null
        val r = when (backend) {
            BACKEND_ON_DEVICE -> SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
            BACKEND_GOOGLE -> SpeechRecognizer.createSpeechRecognizer(this, ComponentName(GOOGLE_APP, GOOGLE_RECOGNIZER))
            else -> SpeechRecognizer.createSpeechRecognizer(this)
        }
        r.setRecognitionListener(recognitionListener)
        recognizer = r
        recognizerBackend = backend
        return r
    }

    private fun onDeviceAvailable(): Boolean = try {
        SpeechRecognizer.isOnDeviceRecognitionAvailable(this)
    } catch (_: Throwable) {
        false // nektere systemy tu vyhazuji vyjimku - povazovat za nedostupne
    }

    /** Otevre nastaveni hlasoveho zadavani v telefonu (kde se stahuje offline rec); nejde-li, aspon hlavni nastaveni. */
    private fun openVoiceSettings() {
        val ok = try {
            startActivity(Intent(android.provider.Settings.ACTION_VOICE_INPUT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: Throwable) {
            try {
                startActivity(Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            } catch (_: Throwable) {
                false
            }
        }
        if (ok) {
            requestHideSelf(0)
            Toast.makeText(this, R.string.voice_open_settings, Toast.LENGTH_LONG).show()
        } else {
            showVoiceStatus(getString(R.string.voice_error_language), 3500)
        }
    }

    /**
     * Offline model reci chybi: telefon se zepta, jestli ho umi stahnout (systemova sluzba, aplikace sama nic nestahuje
     * a internet nepouziva). Kdyz ano, stahovani se spusti; kdyz ne (nebo to nejde zjistit), otevre se nastaveni
     * hlasoveho zadavani, kde se model stahuje rucne.
     */
    private fun offerSpeechModel() {
        val tag = if (settings.language.startsWith("cs")) "cs-CZ" else "en-US"
        val lang = tag.substring(0, 2)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag)
        try {
            val rec = if (onDeviceAvailable()) useRecognizer(BACKEND_ON_DEVICE) else null
            if (rec == null) {
                openVoiceSettings()
                return
            }
            rec.checkRecognitionSupport(intent, mainExecutor, object : RecognitionSupportCallback {
                override fun onSupportResult(support: RecognitionSupport) {
                    val has = { l: List<String> -> l.any { it.startsWith(lang, ignoreCase = true) } }
                    when {
                        has(support.installedOnDeviceLanguages) -> showVoiceStatus(getString(R.string.voice_try_again), 3000)
                        has(support.pendingOnDeviceLanguages) -> showVoiceStatus(getString(R.string.voice_model_downloading), 4000)
                        has(support.supportedOnDeviceLanguages) -> {
                            try {
                                rec.triggerModelDownload(intent)
                                showVoiceStatus(getString(R.string.voice_model_downloading), 4000)
                            } catch (_: Throwable) {
                                openVoiceSettings()
                            }
                        }
                        else -> openVoiceSettings()
                    }
                }

                override fun onError(error: Int) {
                    openVoiceSettings()
                }
            })
        } catch (_: Throwable) {
            openVoiceSettings()
        }
    }

    private fun showVoiceStatus(text: String, holdMs: Long = 0) {
        if (searchMode) return // pole hledani / opravy ma prednost, stav by se ukazal jen v neviditelne radce
        voiceStatus = true
        handler.removeCallbacks(suggestionUpdate)
        bar?.setStatus(text)
        keyboard?.voiceLabel = text
        if (holdMs > 0) handler.postDelayed(suggestionUpdate, holdMs)
    }

    private fun startListening(): Boolean {
        val backends = voiceBackends()
        if (backends.isEmpty()) return false
        if (backendIndex < 0) backendIndex = voicePrefs.getInt("backend", 0)
        if (backendIndex !in backends.indices) backendIndex = 0
        val backend = backends[backendIndex]
        return try {
            val rec = useRecognizer(backend)
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (settings.language.startsWith("cs")) "cs-CZ" else "en-US")
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
            if (backend == BACKEND_ON_DEVICE) intent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            // Ticho pred koncem promluvy: 0 = vychozi chovani sluzby, jinak hodnota z nastaveni (desetiny sekundy).
            val silenceMs = settings.voiceSilenceDs * 100L
            if (silenceMs > 0L) {
                intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, silenceMs)
                intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, silenceMs)
            }
            rec.startListening(intent)
            true
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Podrzeny Enter: prepis reci na text pres sluzbu rozpoznavani reci v telefonu.
     * Aplikace sama nema pristup k internetu; zvuk zpracovava zvolena sluzba systemu.
     */
    override fun onVoiceStart() {
        if (dictating || searchMode || passwordField || !settings.voiceInput) return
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

    /** Spoustec povelu je nadiktovany: ukonci poslech a otevre panel s vyberem akce. */
    private fun finishLearn(raw: String) {
        learningPhrase = false
        voiceSession = false
        try {
            recognizer?.cancel()
        } catch (_: Throwable) {
            // ignorovat
        }
        endDictation(false)
        voiceStatus = false
        // Spoustec smi mit nejvyse 4 slova a 40 znaku (jinak by ho Rust odmitl a povel by se tise neulozil).
        val phrase = raw.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(4).joinToString(" ").take(40).trim()
        if (phrase.isEmpty()) {
            showVoiceStatus(getString(R.string.voice_nothing), 1500)
            return
        }
        val content = content ?: return
        cmdPanel?.let { content.removeView(it) }
        val panel = CommandPanel(this, theme, phrase, this)
        cmdPanel = panel
        content.addView(panel, panelParams())
        keyboard?.visibility = View.GONE
        emojiPanel?.visibility = View.GONE
        clipPanel?.visibility = View.GONE
        panel.visibility = View.VISIBLE
        scheduleSuggestions()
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
        } catch (_: Throwable) {
            cancelDictation()
            return
        }
        showVoiceStatus(getString(R.string.voice_processing))
        // Kdyby sluzba neodpovedela, nenechat klavesnici viset v rezimu diktovani.
        handler.removeCallbacks(voiceTimeout)
        handler.postDelayed(voiceTimeout, 7000)
    }

    /** Promluva skoncila: panel zustane otevreny, poslech se nespousti sam (zadne dalsi pipnuti), ceka na Play. */
    private fun pauseSession() {
        handler.removeCallbacks(voiceTimeout)
        dictationText = ""
        voicePaused = true
        keyboard?.voiceLevel = 0f
        keyboard?.voicePaused = true
        showVoiceStatus(getString(R.string.voice_paused))
    }

    /** Po dokonceni diktovani se stiskne Enter (tlacitko Odeslat). */
    private var sendAfterVoice = false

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

    /** Spusti poslech znovu (po Play, po zahozeni prepisu tlacitkem smazani nebo po jednorazovem BUSY). */
    private fun continueSession() {
        val ic = currentInputConnection
        dictationText = ""
        if (ic != null) refreshDictationContext(ic)
        keyboard?.voiceLevel = 0f
        showVoiceStatus(getString(R.string.voice_preparing))
        if (!startListening()) {
            voiceSession = false
            endDictation()
            showVoiceStatus(getString(R.string.voice_unavailable), 3000)
        }
    }

    /** Mezera pred diktovanym textem a velke pocatecni pismeno podle textu pred kurzorem. */
    private fun refreshDictationContext(ic: InputConnection) {
        val before = ic.textBefore(48)
        dictationPrefix = if (needsSpaceBefore(ic)) " " else ""
        dictationCapitalize = settings.autoCapitalize && RustBridge.shouldCapitalize(before)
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
    private var lastDictated = ""

    /**
     * Vlozi nadiktovany text; hlasove povely v nem provede (smazat, novy radek, vlozit text...).
     * Vraci true, kdyz zazel povel "ukoncit diktovani".
     */
    private fun commitDictation(ic: InputConnection, text: String): Boolean {
        val segments = RustBridge.voiceSplit(text)
        if (segments.size <= 1 && segments.firstOrNull()?.action.isNullOrEmpty()) {
            val out = dictated(text) + " "
            ic.commitText(out, 1) // nahradi prubezny prepis
            lastDictated = out
            autoSpace = true
            return false
        }
        var stop = false
        var spaceAfter = false
        ic.beginBatchEdit()
        ic.commitText("", 1) // odstrani rozepsany prubezny prepis
        lastSwipe = null
        for (s in segments) {
            refreshDictationContext(ic)
            spaceAfter = false
            when (s.action) {
                "" -> {
                    val out = dictated(s.text) + " "
                    ic.commitText(out, 1)
                    lastDictated = out
                    spaceAfter = true
                }
                "delete_word" -> deleteWordBeforeCursor(ic)
                "delete_last" -> {
                    val n = lastDictated.length
                    if (n > 0 && ic.endsWithBefore(lastDictated)) {
                        ic.deleteSurroundingText(n, 0)
                        lastDictated = ""
                    } else {
                        deleteWordBeforeCursor(ic)
                    }
                }
                "newline" -> {
                    if (ic.endsWithBefore(" ")) ic.deleteSurroundingText(1, 0)
                    ic.commitText("\n", 1)
                }
                "enter" -> enter()
                "text" -> {
                    val t = s.text
                    var out = t
                    if (t.isNotEmpty() && t[0] in ".,!?:;)") {
                        if (ic.endsWithBefore(" ")) ic.deleteSurroundingText(1, 0)
                    } else if (needsSpaceBefore(ic)) {
                        out = " $t"
                    }
                    ic.commitText("$out ", 1)
                    spaceAfter = true
                }
                "stop" -> stop = true
            }
        }
        ic.endBatchEdit()
        autoSpace = spaceAfter
        return stop
    }

    private fun dictated(raw: String): String {
        val t = raw.trim()
        if (t.isEmpty()) return ""
        val cased = if (dictationCapitalize) t.replaceFirstChar { it.uppercase() } else t
        return dictationPrefix + cased
    }

    private fun endDictation(allowSend: Boolean = true) {
        handler.removeCallbacks(voiceTimeout)
        learnTip?.visibility = View.GONE
        dictating = false
        voicePaused = false
        keyboard?.voicePaused = false
        keyboard?.dictating = false
        keyboard?.voiceLevel = 0f
        val send = sendAfterVoice && allowSend
        sendAfterVoice = false
        if (send) enter()
    }

    /** Okamzite ukonceni bez vysledku (psani, schovani klavesnice). Rozepsany prepis zustane v textu. */
    private fun cancelDictation() {
        learningPhrase = false
        if (!dictating) return
        voiceSession = false
        try {
            recognizer?.cancel()
        } catch (_: Throwable) {
            // ignorovat
        }
        currentInputConnection?.finishComposingText()
        endDictation(false)
        voiceStatus = false
        scheduleSuggestions()
    }

    private fun voiceErrorText(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> getString(R.string.voice_nothing)
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> getString(R.string.voice_permission)
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> getString(R.string.voice_error_network)
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> getString(R.string.voice_error_language)
        else -> getString(R.string.voice_failed, error)
    }

    private val recognitionListener = object : RecognitionListener {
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
        when (index) {
            KeyboardView.MENU_CLIPBOARD -> if (clipPanel?.visibility != View.VISIBLE) onClipboardClicked()
            KeyboardView.MENU_SETTINGS -> {
                openScreen(SettingsActivity::class.java)
            }
        }
    }

    private fun keyboardMenuSize(): Int = keyboard?.lastMenuSize ?: 0

    // ------------------------------------------------------------------ panely

    private fun showKeyboard() {
        val wasHidden = keyboard?.visibility != View.VISIBLE
        keyboard?.visibility = View.VISIBLE
        if (wasHidden) keyboard?.reveal()
        emojiPanel?.visibility = View.GONE
        clipPanel?.visibility = View.GONE
        cmdPanel?.visibility = View.GONE
    }

    private fun panelParams() = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, keysHeight())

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
        calmShoal()
        currentInputConnection?.let {
            flushSwipeLearning()
            commitComposing(it)
        }
        val panel = clipPanel ?: ClipboardPanel(this, theme, this).also {
            clipPanel = it
            content.addView(it, panelParams())
        }
        panel.layoutParams = panelParams()
        panel.refresh()
        keyboard?.visibility = View.GONE
        emojiPanel?.visibility = View.GONE
        panel.visibility = View.VISIBLE
        panel.reveal()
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

    override fun onClipPaste(text: String) {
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

    /** Vstup do hledani / pridani / opravy: zrusi cekajici obnovu navrhu a vzdy ukaze pole v liste. */
    private fun beginSearch(add: Boolean, edit: Boolean, target: SwipeCommit?, initial: String) {
        handler.removeCallbacks(suggestionUpdate)
        if (!dictating) {
            voiceStatus = false
            keyboard?.voiceLabel = ""
        }
        searchMode = true
        addWordMode = add
        editWordMode = edit
        editTarget = target
        lastWordTapAt = 0L
        searchQuery.setLength(0)
        searchQuery.append(initial)
        showKeyboard()
        keyboard?.setMode(KeyboardView.MODE_LETTERS)
        syncBarToMode()
    }

    /**
     * Invariant: searchMode == v liste je videt pole (s krizkem). Vola se po zmene rezimu, z obnovy navrhu
     * a po vytvoreni noveho pohledu; kdyz se rozejdou, pole se ukaze (rezim trva) nebo schova (rezim skoncil).
     */
    private fun syncBarToMode() {
        val b = bar ?: return
        updateBarVisibility()
        if (searchMode) {
            updateSearch()
        } else if (b.searchShown) {
            b.hideSearch()
        }
    }

    private fun updateSearch() {
        val q = searchQuery.toString()
        if (editWordMode) bar?.showSearch(q, emptyList(), getString(R.string.fix_word_hint))
        else if (addWordMode) bar?.showSearch(q, emptyList(), getString(R.string.add_word_hint))
        else bar?.showSearch(q, RustBridge.emojiSearch(q))
    }

    private fun showAddWordResult(ok: Boolean, word: String) {
        bar?.spinPlus()
        if (ok) { vibrateSaved(); keyboard?.showSavedWord(word); keyboard?.glowWord(word) }
        showVoiceStatus(if (ok) getString(R.string.word_added, word) else getString(R.string.dictionary_add_failed), 1800)
    }

    /** Otevre v liste pole pro opravu slova vlozeneho swipem (predvyplnene tim slovem). */
    private fun startEditWord(ls: SwipeCommit) {
        onPressFeedback(keyboardSpaceKey)
        beginSearch(add = true, edit = true, target = ls, initial = ls.word)
    }

    /** Enter v rezimu opravy: zmenene slovo prepise to ze swipe, nezmenene se jen prida do slovniku, prazdne nic nedela. */
    private fun finishEditWord(target: SwipeCommit, query: String) {
        if (query.isEmpty()) {
            closeSearch(true)
            return
        }
        if (query == target.word) {
            // Nezmenene slovo: dvojklep + ulozit ho prida do osobniho slovniku (neopravuje se) a zavibruje.
            bar?.markConfirmed()
            closeSearch(true)
            showAddWordResult(RustBridge.addUserWord(query), query)
            return
        }
        val ic = currentInputConnection ?: return closeSearch(true)
        val replace = ic.endsWithBefore(target.text)
        bar?.markConfirmed()
        closeSearch(false)
        if (replace) {
            val newText = (if (target.text.startsWith(" ")) " " else "") + query + " "
            ic.beginBatchEdit()
            ic.deleteSurroundingText(target.text.length, 0)
            ic.commitText(newText, 1)
            ic.endBatchEdit()
            if (!noLearning) RustBridge.correction(target.word, query)
            val ok = RustBridge.addUserWord(query)
            lastSwipe = null
            autoSpace = true
            updateShift()
            scheduleSuggestions()
            if (ok) {
                vibrateSaved()
                keyboard?.showSavedWord(query)
                showVoiceStatus(getString(R.string.word_corrected, query), 1800)
            } else {
                showVoiceStatus(getString(R.string.dictionary_add_failed), 1800)
            }
        } else {
            updateShift()
            scheduleSuggestions()
            showAddWordResult(RustBridge.addUserWord(query), query)
        }
    }

    /** Tlacitko "+" v liste: prida slovo u kurzoru (nebo rozepsane) do osobniho slovniku, jinak necha slovo napsat. */
    override fun onAddWordClicked() {
        // V polich pro hesla a bez uceni se z textu nic nebere.
        if (noLearning) return
        onPressFeedback(keyboardSpaceKey)
        bar?.spinPlus()
        val word = if (composing.isNotEmpty()) composing.toString()
        else RustBridge.lastWord(currentInputConnection?.getTextBeforeCursor(48, 0)?.toString() ?: "")
        if (word.isNotBlank()) {
            showAddWordResult(RustBridge.addUserWord(word), word)
        } else {
            beginSearch(add = true, edit = false, target = null, initial = "")
        }
    }

    override fun onSearchResultPicked(emoji: String) = onEmojiPicked(emoji)

    override fun onSearchClosed() = closeSearch(true)

    private fun closeSearch(refresh: Boolean) {
        if (!searchMode) {
            syncBarToMode() // pojistka: pole nesmi zustat videt bez rezimu
            return
        }
        searchMode = false
        addWordMode = false
        editWordMode = false
        editTarget = null
        lastWordTapAt = 0L
        searchQuery.setLength(0)
        syncBarToMode()
        // Alternativy posledniho swipe se vraci hned (zvyrazni se vlozene slovo), ostatni dopocita obnova navrhu.
        val ls = lastSwipe
        if (ls != null && swipeWords.isNotEmpty()) bar?.setSuggestions(swipeWords, swipeWords.indexOf(ls.word))
        if (refresh) {
            updateShift()
            scheduleSuggestions()
        }
    }

    // ------------------------------------------------------------------ schranka

    /**
     * Zaznamena zkopirovany text do historie. Bezi jen na udalost systemu (zadny polling).
     * Citlive polozky (EXTRA_IS_SENSITIVE) a text, ktery vypada jako heslo, se neukladaji
     * (kontrolu hesla dela Rust). Nic se nikam neodesila.
     */
    private fun captureClipboard() {
        if (!settings.clipboardEnabled) return
        try {
            val clip = clipboard?.primaryClip ?: return
            if (clip.itemCount == 0) return
            val extras = clip.description?.extras
            if (extras != null && extras.getBoolean("android.content.extra.IS_SENSITIVE", false)) return
            val text = clip.getItemAt(0)?.text?.toString() ?: return
            RustBridge.clipAdd(text)
        } catch (_: Throwable) {
            // Schranka nemusi byt dostupna (klavesnice neni aktivni) - ignorovat.
        }
    }
}
