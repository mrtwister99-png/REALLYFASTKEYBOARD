@file:Suppress("SpellCheckingInspection")

package cz.reallyfast

import android.content.ClipboardManager
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Rect
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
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
        /** Jak dlouho po zkopirovani se zare ukaze jeste pri zobrazeni klavesnice. */
        const val COPIED_PENDING_MS = 30_000L
        const val BACKEND_GOOGLE = 1
        const val BACKEND_DEFAULT = 2
        const val BACKEND_OFFLINE = 3
        const val GOOGLE_APP = "com.google.android.googlequicksearchbox"
        const val GOOGLE_RECOGNIZER = "com.google.android.voicesearch.serviceapi.GoogleRecognitionService"
        /** Pauza pred prepoctem navrhu behem psani slova (ms). */
        const val SUGGEST_DELAY_MS = 35L
        /** Backspace vrati samocinnou opravu jen par vterin po ni. */
        const val AUTOFIX_REVERT_MS = 15_000L
        /** Nejdelsi pauza mezi dvema klepnutimi na mezernik, ktera vrati opravu. */
        const val FIX_DOUBLE_MS = 450L
        /** Pred timto znakem (hned pred slovem) se neopravuje: adresy, e-maily, hashtagy, cesty. */
        const val AUTOFIX_STOP = "@#/\\._-:"
        const val REATTACH_MAX = 48
        const val REATTACH_GRACE_MS = 400L
    }

    /** Posledni slovo vlozene swipem - lze ho nahradit alternativou nebo smazat jednim backspace. */
    internal class SwipeCommit(var text: String, var word: String, val before: String)

    internal var root: LinearLayout? = null
    internal var oneHand: OneHandFrame? = null
    internal var shoal: Shoal? = null
    internal val shoreSpot = Rect()
    internal val shoreAt = IntArray(2)
    internal val ebbRun = Runnable { ebbNow() }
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
    internal var shift = SHIFT_OFF
    private var lastShiftTap = 0L
    internal var passwordField = false
    internal var noLearning = false
    internal var useComposing = true

    /** Pole, kde se nikdy neopravuje samo: hesla, URL, e-mail, jmena, pole bez navrhu a inkognito. */
    internal var noAutoFix = false

    /**
     * Samocinna oprava slova: puvodni podoba, opravena podoba a znak, ktery se za ni vlozil.
     * `byBackspace`: vrati ji i Backspace (preklep ano, samotne doplneni diakritiky ne).
     */
    internal class AutoFix(val original: String, val fixed: String, val tail: String, val at: Long, val byBackspace: Boolean)
    /** Diakritika doplnena prave ted: slovo, jak bylo napsane, a jak je po doplneni. */
    internal var accentFix: Pair<String, String>? = null
    /** Prvni klepnuti na mezernik po oprave (0 = zadne): druhe hned po nem opravu vrati. */
    internal var fixTapAt = 0L
    internal var pendingFix: Pair<String, String>? = null
    internal var lastFix: AutoFix? = null
    /** Slovo, jehoz opravu uzivatel vratil: v teto relaci se uz samo neopravuje (i kdyz se uceni vypne). */
    internal var rejectedFix: String? = null

    /** Slovo znovu pripojene k rozepsanemu po smazani zpet do nej (nenauci se podruhe, kdyz se nezmenilo). */
    internal var reattached: String? = null
    /** Rozepsane slovo pred prvnim smazanim znaku (pozna se z nej rucne prepsany preklep). */
    internal var retypedFrom: String? = null
    /** Klepnuti na pismena rozepsaneho slova (pro prizpusobeni klepani). */
    internal val taps = ArrayList<Tap>()
    internal var reattachAt = 0L
    internal var reattachEnd = -1
    internal var searchMode = false
    internal var addWordMode = false

    /** Oprava slova ze swipe (dvojklep na slovo v liste): puvodni vlozeni, ktere se prepise. */
    internal var editWordMode = false
    internal var editTarget: SwipeCommit? = null
    /** Upravuje se slovo u kurzoru (ne posledni tah): kde v poli lezi. */
    internal var editSpan: WordSpan? = null
    /** Bezici tah po mezerniku: stav pred nim. */
    internal var spaceTrip: SpaceTripStart? = null
    internal var lastWordTapAt = 0L
    internal var lastWordTapIndex = -1
    internal val searchQuery = StringBuilder()

    internal val handler = Handler(Looper.getMainLooper())
    internal val suggestionUpdate = Runnable { refreshSuggestions() }
    internal val ghostTick = Runnable { syncGhost() }
    /** Ghost mode skoncil, kdyz klavesnice nebyla videt: konec se ukaze pri zobrazeni. */
    internal var ghostEndPending = false
    private val settingsListener: () -> Unit = { applySettings() }
    internal var clipboard: ClipboardManager? = null
    /** Prave zkopirovany text nabizeny v liste a kdy se zkopiroval; zmizi po vlozeni, pri psani a po dvou minutach. */
    internal var clipOffer: String? = null
    internal var clipOfferAt = 0L
    /** Nabidka je citliva (heslo, kod): v liste je jen zamek s teckami, nikam se neuklada a nabizi se i v poli hesla. */
    internal var clipOfferSensitive = false
    internal var lastClipStamp = 0L
    /** Zkopirovano, kdyz klavesnice nebyla videt (cas, 0 = nic). */
    internal var copiedPendingAt = 0L
    /** Posledni zachyceny text: kdyz telefon neda casove razitko, pozna se podle nej, ze je ve schrance neco noveho. */
    internal var lastClipText = ""
    internal var lastSensitiveStamp = 0L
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
    internal val selectLineTick = Runnable { tickSpaceSelectLine() }
    private val clipListener = ClipboardManager.OnPrimaryClipChangedListener { captureClipboard() }
    internal var vibrator: Vibrator? = null
    private var audio: AudioManager? = null
    private var clicks: KeyClicks? = null
    private var badTone: android.media.ToneGenerator? = null
    private var badToneVolume = 0

    internal val settings: Settings get() = RustBridge.settings

    // ------------------------------------------------------------------ zivotni cyklus

    override fun onCreate() {
        super.onCreate()
        Notice.host = this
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
        if (Notice.host === this) Notice.host = null
        try {
            recognizer?.destroy()
        } catch (_: Throwable) {
            // sluzba rozpoznavani uz nemusi existovat
        }
        recognizer = null
        offlineVoice?.release()
        offlineVoice = null
        handler.removeCallbacks(ghostTick)
        RustBridge.listeners.remove(settingsListener)
        clipboard?.removePrimaryClipChangedListener(clipListener)
        clicks?.release()
        clicks = null
        badTone?.release()
        badTone = null
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    internal val barHeight: Int get() = (settings.barHeightDp * resources.displayMetrics.density + 0.5f).toInt()

    /** Vyska plochy klaves: radky * key_height_dp, nejvyse 50 % obrazovky; v jednorucnim rezimu na vysku o neco nizsi. */
    internal fun keysHeight(): Int {
        val h = keyboardKeysHeight(resources, settings, barHeight)
        val portrait = resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE
        return if (settings.oneHandSide != 0 && portrait) (h * ONE_HAND_HEIGHT).toInt() else h
    }

    override fun onCreateInputView(): View = handleCreateInputView()

    /** Vyska listy ohlasena pres insets (0 = nic neprislo). */
    internal var navInset = 0
    internal val screenAt = IntArray(2)

    /** Okno se zvetsi o pruh, ale aplikace pod nim se nehne; dotyk jen na klavesnici a viditelne casti. */
    override fun onComputeInsets(outInsets: Insets) {
        super.onComputeInsets(outInsets)
        handleComputeInsets(outInsets)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        calmShoal()
        super.onConfigurationChanged(newConfig)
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
        if (!restarting) keyboard?.mixColors()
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
        accentFix = null
        fixTapAt = 0L
        keyboard?.hideFix()

        if (!restarting) {
                composing.setLength(0)
            reattached = null
            retypedFrom = null
            lastSwipe = null
            autoSpace = false
            shift = SHIFT_OFF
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
            it.enterAction = if (options and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0) ENTER_DEFAULT else {
                when (options and EditorInfo.IME_MASK_ACTION) {
                    EditorInfo.IME_ACTION_SEARCH -> ENTER_SEARCH
                    EditorInfo.IME_ACTION_SEND -> ENTER_SEND
                    EditorInfo.IME_ACTION_NEXT, EditorInfo.IME_ACTION_GO -> ENTER_NEXT
                    EditorInfo.IME_ACTION_DONE -> ENTER_DONE
                    else -> ENTER_DEFAULT
                }
            }
            it.desiredHeight = keysHeight()
            val numeric = cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE || cls == InputType.TYPE_CLASS_DATETIME
            it.setMode(if (numeric) MODE_SYMBOLS else MODE_LETTERS)
            it.reloadLayout()
        }
        updateBarVisibility()
        applyWindowColors()
        updateShift()
        // Zvuky 2 a 3: vzorky nacist predem, aby hral uz prvni stisk.
        if (settings.soundEnabled && KeyClicks.has(settings.soundStyle)) {
            clicks = try { KeyClicks.of(this, settings.soundStyle, clicks) } catch (_: Throwable) { null }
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
        if (copiedPendingAt != 0L && SystemClock.uptimeMillis() - copiedPendingAt < COPIED_PENDING_MS) keyboard?.showCopiedNotice()
        copiedPendingAt = 0L
        keyboard?.reloadLayout()
        syncGhost()
    }

    override fun onWindowHidden() {
        Notice.keyboardHidden()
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
            Log.w("tomovnice", "editor zrusil skladani: cand=$candidatesStart..$candidatesEnd sel=$newSelStart composing=${composing.length}")
            composing.setLength(0)
            reattached = null
            retypedFrom = null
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

    /** Tah prstem najel do cislicove rady: kratky chybovy ton (v tichem rezimu a na vibrace nehraje). */
    override fun onBadSwipe() {
        if (audio?.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        try {
            val volume = settings.soundVolume
            if (badTone == null || badToneVolume != volume) {
                badTone?.release()
                badTone = android.media.ToneGenerator(AudioManager.STREAM_SYSTEM, volume)
                badToneVolume = volume
            }
            badTone?.startTone(android.media.ToneGenerator.TONE_PROP_NACK, BAD_TONE_MS)
        } catch (_: Throwable) {
            // zvuk neni kriticky
        }
    }

    override fun onPressFeedback(key: KeyboardView.Key) {
        val s = settings
        if (s.vibrationMs > 0) vibrate(s.vibrationMs.toLong())
        if (s.soundEnabled && KeyClicks.has(s.soundStyle)) {
            try {
                KeyClicks.of(this, s.soundStyle, clicks).also { clicks = it }.play(key.kind, s.soundVolume / 100f)
            } catch (_: Throwable) {
                // zvuk neni kriticky
            }
        } else if (s.soundEnabled) {
            val fx = when (key.kind) {
                KIND_BACKSPACE -> AudioManager.FX_KEYPRESS_DELETE
                KIND_SPACE -> AudioManager.FX_KEYPRESS_SPACEBAR
                KIND_ENTER -> AudioManager.FX_KEYPRESS_RETURN
                else -> AudioManager.FX_KEYPRESS_STANDARD
            }
            try {
                audio?.playSoundEffect(fx, 0.6f * s.soundVolume / 100f)
            } catch (_: Throwable) {
                // zvuk neni kriticky
            }
        }
    }

    /**
     * Haptika pres Vibrator s USAGE_TOUCH: system (One UI) na ni uplatni vlastni nastaveni
     * intenzity dotykove odezvy, vcetne jejiho uplneho vypnuti.
     */
    internal fun vibrate(ms: Long) {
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

    override fun onSpaceTrip(edit: Boolean) = endSpaceTrip(edit)

    override fun onKeyTap(key: KeyboardView.Key) {
        if (dictating) cancelDictation() // psani behem diktovani poslech ukonci
        when (key.kind) {
            KIND_CHAR -> {
                typeText(String(Character.toChars(key.code)))
                noteTap(key)
            }
            KIND_SHIFT -> {
                val now = SystemClock.uptimeMillis()
                setShift(RustBridge.shiftTap(shift, now - lastShiftTap))
                lastShiftTap = now
            }
            KIND_BACKSPACE -> backspace()
            KIND_MODE -> keyboard?.setMode(
                when (key.code) {
                    CODE_SYMBOLS -> MODE_SYMBOLS
                    CODE_SYMBOLS2 -> MODE_SYMBOLS2
                    else -> MODE_LETTERS
                }
            )
            KIND_ENTER -> enter()
            KIND_SPACE -> space()
            KIND_MACRO -> showMacroMenu(key)
            KIND_EMOJI -> showEmoji()
        }
    }

    override fun onAltText(text: String) = typeText(text, alreadyCased = true)

    override fun onKeyHold(key: KeyboardView.Key, macro: RustBridge.Macro?) {
        if (dictating) cancelDictation()
        if (key.kind == KIND_MACRO) {
            showEmoji()
            return
        }
        if (macro != null && !searchMode) insertMacro(macro)
    }

    override fun onMacroDoubleTap() {
        toggleGhost()
    }

    internal val keyboardSpaceKey = KeyboardView.Key(0f, 0f, 0f, 0f, 0f, 0f, 32, KIND_SPACE, "", "", "")
    internal val keyboardBackspaceKey = KeyboardView.Key(0f, 0f, 0f, 0f, 0f, 0f, -2, KIND_BACKSPACE, "", "", "")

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

    internal var macroMenu: List<RustBridge.Macro> = emptyList()

    /** Tlacitko maker: nabidka ulozenych maker + polozka pro jejich spravu. */
    private fun showMacroMenu(key: KeyboardView.Key) {
        val kv = keyboard ?: return
        macroMenu = RustBridge.macros().take(6)
        val labels = macroMenu.map { it.name } + getString(R.string.macros_edit)
        val icons = IntArray(labels.size) { if (it == labels.size - 1) ICON_GEAR else ICON_BOLT }
        kv.showMenu(key, labels, icons, MENU_KIND_MACRO)
    }

    internal fun insertMacro(m: RustBridge.Macro) {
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

    override fun onSwipeWords(words: List<String>) = handleSwipeWords(words)

    // ------------------------------------------------------------------ navrhy

    /** Slovo, v jehoz strede stoji kurzor (bez rozepsaneho slova): kolik znaku je pred a za kurzorem. */
    internal class TapWord(val before: Int, val after: Int, val word: String)

    internal var tapWord: TapWord? = null

    /** Podrzeni navrhu v liste: dalsi dve slova ke stejnemu slovu / kontextu, ktera v liste nejsou. */
    override fun onMoreSuggestions(slot: Int): List<String> = handleMoreSuggestions(slot)

    /** Podrzeni slova po tahu: jeho podoby s diakritikou. Jindy prazdne (podrzeni ukaze dalsi slova). */
    override fun onSuggestionVariants(slot: Int): List<String> = handleSuggestionVariants(slot)

    /** Vyber z vejire: podoba nahradi v liste podrzene slovo a vlozi se misto slova z tahu. */
    override fun onVariantPicked(slot: Int, word: String) = handleVariantPicked(slot, word)

    /** Posledni slovo vlozene navrhem z listy a kdy / z jakeho policka; dvojklep na stejne policko ho otevre k uprave. */
    internal var lastPick: SwipeCommit? = null
    internal var lastPickAt = 0L
    internal var lastPickIndex = -1

    override fun onSuggestionPicked(index: Int, word: String) = handleSuggestionPicked(index, word)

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
            RustBridge.ACTION_CAPS_ON -> setShift(SHIFT_CAPS)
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
        beginSpaceTrip(ic)
        autoSpace = false
        val code = if (steps < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
        repeat(min(abs(steps), 40)) { sendDownUpKeyEvents(code) }
    }

    /** Tah po mezerniku nahoru / dolu: kurzor o radek; na kraji textu se sipka neposila, at pole neztrati fokus. */
    override fun onCursorLine(direction: Int) {
        if (searchMode) return
        val ic = currentInputConnection ?: return
        beginSpaceTrip(ic)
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

    override fun onOneHand(side: Int) = setOneHand(side)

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
    internal var busyRetried = false
    internal var dictationPrefix = ""
    internal var dictationCapitalize = false
    /** Ktera sluzba rozpoznavani se pouzije (index do voiceBackends()); pamatuje se ta, ktera fungovala. */
    internal var backendIndex = -1
    internal var backendAttempts = 0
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
    override fun onVoiceStart() = handleVoiceStart()

    internal val openSettingsLater = Runnable { openVoiceSettings() }

    /** Podrzeni mikrofonu: jednorazove nadiktovani spoustece noveho povelu, pak vyber, co udela. */
    override fun onVoiceLearn() = handleVoiceLearn()

    override fun onCommandSaved(ok: Boolean) = handleCommandSaved(ok)

    override fun onVoiceStop() = handleVoiceStop()

    /** Po dokonceni diktovani se stiskne Enter (tlacitko Odeslat). */
    internal var sendAfterVoice = false

    /** Velke tlacitko "Odeslat": dokonci rozpracovany prepis a pak stiskne Enter (odeslani zpravy). */
    override fun onVoiceSend() = handleVoiceSend()

    /** Klepnuti na Play: znovu spusti poslech ve stejne relaci. */
    override fun onVoiceResume() = handleVoiceResume()

    /** Klepnuti na popisek rezimu nad mikrofonem (Cz->Cz / En->En / Cz->En). */
    override fun onVoiceMode() = handleVoiceMode()

    /**
     * Tlacitko smazani na obrazovce diktovani: je-li videt prubezny prepis, zahodi ho a poslech
     * zacne znovu; jinak smaze posledni slovo pred kurzorem.
     */
    override fun onVoiceDelete() = handleVoiceDelete()

    /** Posledni text vlozeny diktovanim (povel "smazat naposledy nadiktovane"). */
    internal var lastDictated = ""

    internal val recognitionListener = buildRecognitionListener()

    /** Nabidka nad klavesou: rychla (drzeni ?123) nebo makra. */
    override fun onMenuAction(kind: Int, index: Int) = handleMenuAction(kind, index)

    internal fun keyboardMenuSize(): Int = keyboard?.lastMenuSize ?: 0

    internal fun panelParams() = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, keysHeight())

    /** Mikrofon v liste: klepnutim se spusti diktovani stejne jako podrzenim Enteru. */
    override fun onVoiceClicked() {
        if (!settings.voiceByButton) return
        onVoiceStart()
    }

    override fun onClipboardClicked() = handleClipboardClicked()

    override fun onPanelBack() = showKeyboard()

    override fun onPanelBackspace() = handlePanelBackspace()

    override fun onEmojiPicked(emoji: String) = handleEmojiPicked(emoji)

    /** Chytra akce k zkopirovanemu textu: telefon do kontaktu, odkaz ke sdileni, e-mail k napsani. */
    override fun onClipAction(text: String) = handleClipAction(text)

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

    override fun onClipPaste(text: String) = handleClipPaste(text)

    override fun onClipDragText(): String? = clipDragText()

    // ------------------------------------------------------------------ hledani emoji

    override fun onEmojiSearch() = handleEmojiSearch()

    /** Tlacitko "+" v liste: prida slovo u kurzoru (nebo rozepsane) do osobniho slovniku, jinak necha slovo napsat. */
    override fun onAddWordClicked() = handleAddWordClicked()

    override fun onSearchResultPicked(emoji: String) = onEmojiPicked(emoji)

    override fun onSearchClosed() = closeSearch(true)

}
