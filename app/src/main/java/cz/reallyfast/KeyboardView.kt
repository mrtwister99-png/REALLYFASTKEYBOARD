package cz.reallyfast

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeProvider
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Vykresleni klaves pres Canvas a zpracovani dotyku.
 *
 * Geometrii klaves pocita Rust (RustBridge.layout); tady se jen kresli a sbiraji vzorky tahu.
 * 120 Hz: onDraw nealokuje (Paint/Path/RectF se znovu pouzivaji), prekresluje se jen pri zmene
 * a animace stisku (scale 0.96 + barva, 80 ms) bezi pres postInvalidateOnAnimation.
 * S Pen: hover se ignoruje (zadne nahodne stisky), dotyk perem funguje jako prst.
 */
class KeyboardView(context: Context) : View(context) {

    class Key(
        val x: Float, val y: Float, val w: Float, val h: Float,
        val vx: Float, val vw: Float,
        val code: Int, val kind: Int,
        val label: String, val alts: String, val desc: String,
        /** Puvodni kod pozice (jiny nez `code`, kdyz je klavesa premapovana). */
        val src: Int = code,
    ) {
        var pressed = false

        /** Prst pres klavesu prejel behem aktualniho swipe. */
        var passed = false

        /** Podle ceho si klavesu pamatuje efekt Barvy (v ukazkove rade ma kazda vlastni, i se stejnym pismenem). */
        var paintId = src

        /** Poradi, v jakem klavesa pri tahu prejela (jen parita se pouziva: druhe barvy se strida). */
        var passSeq = 0

        /** Zacatek doznivani barvy znaku po projeti (po skonceni tahu); 0 = nedoznivaji. */
        var passedFadeAt = 0L

        /** Zacatek doznivani neonu po klepnuti; 0 = nesviti, -1 = klavesa je drzena (naplno). */
        var neonAt = 0L
        /** Barva neonu tohoto klepnuti (stridani dvou barev / duha); 0 = barva efektu. Nastavuje se pri stisku. */
        var neonCol = 0
        /** Cas klepnuti pro efekt Duch (dozvuk), 0 = zadny. */
        var ghostAt = 0L
        var ghostCol2 = 0
        var ghostMask = 0
        /** Efekt Obvod: cas klepnuti (0 = nic) a nahodny bod startu na obrysu (0..1 delky obvodu). */
        var orbitAt = 0L
        var orbitStart = 0f
        /** Druha barva efektu pro toto klepnuti (duha = nahodny odstin); 0 = odvodit z prvni. */
        var fxCol2 = 0
        /** Efekt Plazma: cas klepnuti (0 = nic) a bod (0..1 v klavese), odkud se vlna rozbehne. */
        var plasmaAt = 0L
        /** Vlna pri prejeti klavesy / pulz pri spatnem tahu: cas (0 = nic), bod (0..1 v klavese) a priznak spatneho tahu. */
        var ringAt = 0L
        var ringX = 0.5f
        var ringY = 0.5f
        var ringBad = false
        var plasmaX = 0.5f
        var plasmaY = 0.5f
        /** Efekt Vybuch: cas klepnuti (0 = nic) a nahodne zrno, z ktereho se odvozuje draha kazde jiskry. */
        var popAt = 0L
        var popSeed = 0f
        /** Barva znaku / obrysu tohoto klepnuti (stridani dvou barev); 0 = zakladni barva. Nastavuje se pri stisku. */
        var tapTxt = 0
        var tapOut = 0
        var changedAt = 0L

        /** Cas posledniho klepnuti (pro barvu znaku po klepnuti); 0 = zadne. */
        var tapAt = 0L
        /** Sila stavu pro barvu napovedy v tomto snimku (po klepnuti, stopa, uspesne slovo). */
        var hintTap = 0f
        var hintTrace = 0f
        var hintDone = 0f
        var cutAt = 0L
        var cutTilt = 0f
        var flipAt = 0L
        /** Efekt Guma: cas stisku (0 = nic), cas pusteni (0 = prst ji porad drzi) a roztazeni v tomto snimku. */
        var rubberAt = 0L
        var rubberUp = 0L
        /** Efekt Tvary: cas stisku (0 = nic), cas pusteni (0 = prst ji porad drzi) a tvar. */
        var shapeAt = 0L
        var shapeUp = 0L
        var shapeKind = 0
        /** Stopa Kour: kdy se klavesa zakourila (0 = nekouri se) a zrno oblacku. */
        var smokeAt = 0L
        var smokeSeed = 0
        var stretchX = 1f
        var stretchY = 1f
        /** Kazda druha klavesa v rade (pro druhou barvu "dalsi klavesa"). */
        var odd = false
        /** Pohyb pri tahu: kdy zacal, jak je silny (0..1) a posun v px a meritko v tomto snimku. */
        var liftAt = 0L
        var liftPow = 1f
        var liftNow = 0f
        var scaleNow = 1f
        var flipTarget = 0f
        var flipMix = 0f
        /** Poradi pismene ve slove pri otoceni po tahu (stridani prvni a druhe barvy). */
        var flipIdx = 0

        /** Makra na podrzeni klavesy podle mista v nabidce (klavesa si drzi znak i vzhled); nastavuje reloadLayout. */
        internal var holdMacros: List<HoldMacro> = emptyList()
            set(value) {
                field = value
                val first = value.firstOrNull()?.takeIf { it.slot == 0 || alts.isEmpty() }
                holdMacro = first?.macro
                macroFace = first?.face ?: 0
            }

        /** Makro na prvnim miste nabidky (null = je tam znak nebo nic) a jeho obrazek (index do `faceBitmaps`). */
        var holdMacro: RustBridge.Macro? = null
            private set
        var macroFace = 0
            private set

        /** Zamcena poloha znaku a napovedy (NaN = ridi se spolecnou); nastavuje applyLocks. */
        var labelLockX = Float.NaN
        var labelLockY = Float.NaN
        var hintLockX = Float.NaN
        var hintLockY = Float.NaN
        val isLetter: Boolean get() = kind == KIND_CHAR && code in 'a'.code..'z'.code

        /** Misto posledniho dotyku, ktery klavesu vybral (pro prizpusobeni klepani). */
        var hitX = 0f
        var hitY = 0f

        /** Hlavni popisek je jedna ASCII cislice. */
        val isDigit: Boolean = kind == KIND_CHAR && label.length == 1 && label[0] in '0'..'9'

        /** Prvni varianta dlouheho stisku - mala napoveda v rohu klavesy. */
        val hint: String =
            if (kind == KIND_CHAR && alts.isNotEmpty()) String(Character.toChars(alts.codePointAt(0))) else ""
    }

    interface Listener {
        /** Okamzita odezva na dotyk (haptika, zvuk). */
        fun onPressFeedback(key: Key)
        fun onKeyTap(key: Key)
        /** Drzeni smazani zacina opakovane mazat (pred prvnim smazanim). */
        fun onEraseArm() {}
        /** Dotyk na smazani skoncil nebo zacal znovu: zachyceny stav se zahodi. */
        fun onEraseDisarm() {}
        /** Tah z klavesy smazani dovnitr klavesnice; `true` = natahovaci mazani bezi (geometrie viz `eraseGeometry`). */
        fun onEraseStart(geo: FloatArray): Boolean = false
        fun onEraseMove(u: Float) {}
        fun onEraseEnd() {}
        fun onEraseCancel() {}
        /** Je co vratit po smazani? (Tah z klavesy smazani nahoru pak nabidne Zpet.) */
        fun onUndoAvailable(): Boolean = false
        /** Znak vybrany z nabidky dlouheho stisku. */
        fun onAltText(text: String)
        /** Dlouhy stisk: `macro` vybrane z nabidky klavesy (nebo jedine na ni), null u tlacitka maker. */
        fun onKeyHold(key: Key, macro: RustBridge.Macro?)
        /** Dvojklep na tlacitko maker (druhy klep prijde do otevrene nabidky). */
        fun onMacroDoubleTap() {}
        fun onSwipeWords(words: List<String>)
        /** Tah najel do cislicove rady. */
        fun onBadSwipe() {}
        fun onGestureAction(action: Int)
        fun onCursorSteps(steps: Int)
        /** Tah po mezerniku nahoru (-1) nebo dolu (1): kurzor o radek. */
        fun onCursorLine(direction: Int) {}
        /** Po podrzeni mezerniku: vychyleni prstu od mista drzeni v sirkach klavesy (oznacovani textu). */
        fun onSelectMove(x: Float, y: Float) {}
        fun onSelectEnd() {}
        /** Konec tahu po mezerniku; `edit` = prst dojel na horni radu a zpatky na mezernik (uprava slova). */
        fun onSpaceTrip(edit: Boolean) {}
        /** Pinch zacal: nasleduji prubezne zmeny meritka od vychozi velikosti klavesnice. */
        fun onPinchStart() {}
        /** Prubezne meritko pinche (prst dnes / prst na zacatku); vola se pri kazdem pohybu. */
        fun onPinchScale(scale: Float)
        /** Pinch skoncil. */
        fun onPinchEnd() {}
        /** Tah dvema prsty od kraje: klavesnice se prilepi k prave (1) nebo leve (-1) strane. */
        fun onOneHand(side: Int) {}
        /** Polozka nabidky po dlouhem stisku ?123: 0 = schranka, 1 = nastaveni (emoji jsou jen na podrzeni tlacitka maker). */
        fun onMenuAction(kind: Int, index: Int)
        /** Tesne pred dekodovanim noveho swipe (sluzba uzavre uceni predchoziho slova). */
        fun onBeforeSwipe()
        /** Enter podrzen: zacit diktovat. */
        fun onVoiceStart()
        /** Ukoncit diktovani (tlacitko na obrazovce diktovani). */
        fun onVoiceStop()
        /** Tlacitko smazani na obrazovce diktovani (opakuje se pri drzeni). */
        fun onVoiceDelete()
        /** Tlacitko Play na pozastavene obrazovce diktovani: znovu spustit poslech. */
        fun onVoiceResume()
        /** Velke tlacitko "Odeslat" vpravo uprostred pri diktovani: dokonci prepis a stiskne Enter. */
        fun onVoiceSend()
        /** Klepnuti na popisek rezimu nad mikrofonem pri diktovani: prepnout na dalsi rezim. */
        fun onVoiceMode() {}
    }

    var listener: Listener? = null

    /** Nahled v nastaveni: nereaguje na dotyk a neovlivni swipe decoder. */
    var preview = false

    /**
     * Zkusebni rezim nahledu: klavesy reaguji vizualne jako na pravde (stisk, neon, bublina,
     * nabidka variant), ale do zadne aplikace se nepise, diktovani je vypnute.
     * Rust se vola jen jako u nahledu (`preview` zustava zapnuty).
     */
    var previewTouch = false
        set(value) {
            if (field != value) {
                cancelTouch()
                field = value
                // Zkusebni rezim se swipem: Rust si zapamatuje geometrii nahledu pro dekodovani
                // (po skonceni si ji zase prevezme skutecna klavesnice v reloadLayout()).
                reloadLayout()
                invalidate()
            }
        }

    /** Nahled s vyberem klavesy (obrazovka rozlozeni): klepnuti vola tuto funkci. */
    var onKeyPick: ((Key) -> Unit)? = null

    /** Znakova klavesa s timto puvodnim kodem se vykresli zvyraznene (cekajici prohozeni). */
    var markedSrc = Int.MIN_VALUE
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }
    /** Zvetsena klavesa pri nastavovani polohy: misto klavesnice jen tato, s okrajem `sampleMargin` px. */
    internal var sampleKey: Key? = null
    internal var sampleMargin = 0

    /** Rozpracovane zamky behem nastavovani polohy (null = plati ulozene) a ktere se oznacuji zameckem. */
    internal var editLabelLocks: HashMap<Int, FloatArray>? = null
    internal var editHintLocks: HashMap<Int, FloatArray>? = null
    internal var lockMarks = 0

    /** Ukazka: misto klavesnice jedina rada klaves s pismeny tohoto slova (prazdne = cela klavesnice). */
    var sampleRow = ""
    /** Ukazka ve Swipe: kresli se jen tato cast tahu (ONLY_*; 0 = vsechno). */
    var sampleOnly = 0
    /** Kde v ukazce pristane slovo stylu Text (v souradnicich klavesnice); zaporne = obvykle misto. */
    var flyLandY = -1f
    /** Kam doleti slovo po tahu (nastaveni word_x / word_y), jeho stred a prechod druhe barvy. */
    internal var flyPosX = 0.5f
    internal var flyPosY = 0f
    internal var flyCenterX = 0f
    internal var flyShader: Shader? = null
    /** Kam slovo doleti (svisle, v souradnicich klavesnice) a pruhledna vrstva nad klavesnici, do ktere se kresli. */
    internal var flyTargetY = 0f
    internal var wordPopup: android.widget.PopupWindow? = null
    internal val wordClose = Runnable { hideWordOverlay() }
    /** Bod ukazky kresleny primo na klavesnici (nahled v nastaveni). */
    internal var fingerRunning = false
    internal var fingerShown = false
    internal var fingerHeld = false
    internal var fingerX = 0f
    internal var fingerY = 0f
    internal var fingerTap = 0f
    var fingerScale = 1f
    internal val fingerPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    var swipeAllowed = true
    var desiredHeight = 0
        set(value) {
            if (field != value) {
                field = value
                requestLayout()
            }
        }
    /** Bubliny nad klavesou lze vypnout (pole pro hesla - nikdo nema videt, co se pise). */
    var popupAllowed = true

    /** O kolik px smi bublina / nabidka variant presahnout nad horni okraj (vyska listy navrhu). */
    var overflowTop = 0

    /** Jak vysoko nad klavesnici smi stopa a cara (vyska listy navrhu); -1 = podle overflowTop. V nahledu je to jen radek Nahled. */
    var barReach = -1
    internal val topReach: Int get() = if (barReach >= 0) barReach else overflowTop

    /** Polovicni sirka klavesy, na kterou jsou nastavene prechody (pro siroke klavesy se prechod roztahne). */
    internal var gradHalfW = 1f
    internal val gradFit = android.graphics.Matrix()
    internal var spaceFitted = false
    /** Prechody pouzite na mezerniku (sestavuje updateMetrics, pri kresleni se nealokuje). */
    internal var spaceShaderArr: Array<android.graphics.Shader?> = emptyArray()

    /** O kolik px nahore se klavesy prekryvaji s listou navrhu (volne misto nad prvni radou patri liste); tam se nic nekresli. */
    var skipTopPx = 0

    /** Zavola se po sestaveni rozlozeni, kdyz se zmeni volne misto nad prvni radou (px). */
    var onTopGap: ((Int) -> Unit)? = null
    internal var lastGap = -1

    /** Volne misto nad prvni radou (px, 0 = zadne). */
    fun topGap(): Int = lastGap.coerceAtLeast(0)

    /** Pripomene soucasne volne misto posluchaci (po zmene vysky listy apod.). */
    fun pushTopGap() {
        onTopGap?.invoke(topGap())
    }
    /** Diktovani podrzenim Enteru (vypnuto v polich pro hesla a v nastaveni). */
    var voiceAllowed = true

    /** Prave se diktuje: Enter ukazuje mikrofon. */
    var dictating = false
        set(value) {
            if (field != value) {
                field = value
                if (!value) {
                    stopVoiceDelete()
                    voicePaused = false
                }
                invalidate()
            }
        }
    var enterAction = ENTER_DEFAULT
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }
    /** Jiny vzhled nez ulozene nastaveni (nahled profilu ze zalohy); null = bezne nastaveni. */
    var look: Settings? = null

    var theme: Theme = Theme.from(RustBridge.settings)
        set(value) {
            field = value
            applyAppearance()
            invalidate()
        }

    // Barvy neonu a zablikani slova: pocitaji se jen pri zmene nastaveni (applyAppearance), ne v onDraw.
    internal var neon = Theme.parse(RustBridge.settings.neonColor, 0xFF0080FF.toInt())
    internal var neonText = textOn(neon)
    internal var glowColor = Theme.parse(RustBridge.settings.glowColor, 0xFF0080FF.toInt())
    internal var glowText = textOn(glowColor)

    // Duha v barve pismen po tahu: odstin se pocita bez alokace; `glowHit` = poradi pismene posledniho glowAmount.
    internal var glowRainbow = false
    private var glowHit = -1

    /** Ktere prvni barvy jsou duha (RB_*): kazda klavesa pak dostane odstin podle sve vodorovne polohy. */
    internal var rbMask = 0L
    /** Druhe barvy s duhou (RB2_*): prechod z prvni barvy do duhy. */
    internal var rb2Mask = 0L
    /** Barvy klavesy, pisma a zvyrazneni prave kreslene klavesy. */
    internal var baseKey = 0
    internal var baseText = 0
    internal var keyAccent = 0
    internal var drawnRainbow: LinearGradient? = null

    /** Nastavi barvy pro klavesu se stredem `cx` (bez alokace). */
    internal fun applyRainbow(cx: Float) {
        baseKey = theme.key
        baseText = theme.text
        keyAccent = theme.accent
        val m = rbMask
        if (m == 0L) return
        val c = rainbow(cx / max(1f, width.toFloat()))
        if (m and RB_KEY != 0L) baseKey = c
        if (m and RB_TEXT != 0L) baseText = c
        if (m and RB_ACCENT != 0L) keyAccent = c
        if (m and RB_OUTLINE != 0L) outlineCol = c
        if (m and RB_DIGIT_KEY != 0L) digitKeyCol = c
        if (m and RB_DIGIT_TEXT != 0L) digitTextCol = c
        if (m and RB_DIGIT_OUTLINE != 0L) digitOutlineCol = c
        if (m and RB_NEON != 0L) { neon = c; neonText = textOn(c) }
        if (m and RB_PLAIN != 0L) plainTap = c
        if (m and RB_TAP_TEXT != 0L) tapTextCol = c
        if (m and RB_TAP_OUTLINE != 0L) outlineTapCol = c
        if (m and RB_TRACE_KEY != 0L) passedKeyCol = c
        if (m and RB_TRACE_OUTLINE != 0L) traceOutCol = c
        if (m and RB_TRACE_TEXT != 0L) traceTextCol = c
        if (m and RB_DONE_OUTLINE != 0L) outlinePassedCol = c
        if (m and RB_DONE_TEXT != 0L) passedTextCol = c
        if (m and RB_HINT != 0L) hintColor = c
        if (m and RB_TAP_HINT != 0L) tapHintCol = c
        if (m and RB_TRACE_HINT != 0L) traceHintCol = c
        if (m and RB_DONE_HINT != 0L) doneHintCol = c
        if (m and RB_CHAR_OUTLINE != 0L) charOutlineCol = c
        if (m and RB_DIGIT_CHAR_OUTLINE != 0L) digitCharOutlineCol = c
    }

    /** Duha v bublinach: odstin podle klavesy, nad kterou se otviraji. */
    internal fun tintBubbles(cx: Float) {
        if (rbMask and (RB_POPUP or RB_ALTS) == 0L) return
        val c = rainbow(cx / max(1f, width.toFloat()))
        if (rbMask and RB_POPUP != 0L) { popupFill = c; popupFg = textOn(c) }
        if (rbMask and RB_ALTS != 0L) { altsFill = c; altsFg = textOn(c) }
    }

    /** Ma druha barva uspesneho slova duhu? */
    internal val glow2Rainbow: Boolean get() = rb2Mask and RB2_GLOW != 0L

    /** Barva useku ocasu (bez pruhlednosti): `f` 0..1 od konce k prstu, `x` vodorovna poloha (pro duhu). */
    internal fun trailSeg(f: Float, x: Float): Int {
        val c1 = if (rbMask and RB_TRAIL != 0L) rainbow(x / max(1f, width.toFloat())) and 0x00FFFFFF else trailCol
        if (trailCol2 == 0) return c1
        val c2 = if (rb2Mask and RB2_TRAIL != 0L) rainbow(1f - f) and 0x00FFFFFF else trailCol2
        return Theme.blend(c2, c1, f) and 0x00FFFFFF
    }

    /** Barva duhy v miste `f` (0..1): prechod mezi sousednimi barvami. Bez alokace. */
    internal fun rainbow(f: Float): Int {
        val colors = Theme.RAINBOW_COLORS
        val x = f.coerceIn(0f, 1f) * (colors.size - 1)
        val i = x.toInt().coerceAtMost(colors.size - 2)
        return Theme.blend(colors[i], colors[i + 1], x - i)
    }

    internal fun textOn(c: Int) = if (Theme.luminance(c) > 0.6f) 0xFF15151A.toInt() else WHITE

    // Barvy bubliny nad klavesou a listy znaku pri podrzeni (pocita applyAppearance, ne onDraw).
    internal var popupFill = Theme.autoPopup(theme.key)
    internal var popupFg = theme.text
    internal var altsFill = Theme.autoPopup(theme.key)
    internal var altsFg = theme.text
    internal var altsSelFill = theme.accent
    internal var altsSelFg = theme.onAccent

    var shiftState = SHIFT_OFF
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }
    var mode = MODE_LETTERS
        private set

    internal var keys: List<Key> = emptyList()
    internal var unitW = 1f
    internal var rowH = 1f
    internal val density = resources.displayMetrics.density

    // --- vzhled z nastaveni (cte se jen pri zmene, ne v onDraw)
    internal var animate = true
    // Mazani, obrys znaku, posun Enteru a banner ulozeni.
    internal var deleteFillStart = 0L
    internal var deleteKey: Key? = null
    internal var charOutlineOn = false
    internal var digitCharOutlineOn = false
    internal var digitCharOutlineCol = 0
    /** Druha barva po stavech a castech (klavesa, znak, obrys): stridani klaves (true), nebo prechod uvnitr klavesy. */
    internal var restKeyNext = false
    internal var restTextNext = false
    internal var restOutNext = false
    internal var tapKeyNext = false
    internal var tapTextNext = false
    internal var tapOutNext = false
    internal var traceKeyNext = false
    internal var traceTextNext = false
    internal var traceOutNext = false
    internal var doneKeyNext = false
    internal var doneTextNext = false
    internal var doneOutNext = false
    /** Ktere casti stridaji barvy nahodne (bity C2_*) a zrna nahody: pro klavesnici a pro posledni uspesne slovo. */
    internal var randMask = 0
    private var mixSeed = 1 + (SystemClock.uptimeMillis() and 0xFFFFF).toInt()
    internal var doneSeed = 1

    /** Dostane `i`-ta klavesa (pismeno, klepnuti) druhou barvu? Po sobe = kazda druha, nahodne = podle zrna. Bez alokace. */
    internal fun isSecond(bit: Int, i: Int, seed: Int = mixSeed): Boolean = SecondColor.pick(randMask and bit != 0, bit, i, seed)

    /** Druha barva klavesy v klidu: po sobe v rade, nebo nahodne (stejne az do dalsiho otevreni klavesnice). */
    internal fun restSecond(k: Key, bit: Int): Boolean = if (randMask and bit != 0) isSecond(bit, k.paintId) else k.odd

    /** Nove nahodne rozdani barev (pri otevreni klavesnice). */
    internal fun mixColors() {
        if (randMask == 0) return
        mixSeed = 1 + random.nextInt(1 shl 20)
        invalidate()
    }
    private var tapCount = 0
    internal var traceKeyShader: Shader? = null
    internal var traceOutShader: Shader? = null
    internal var traceTextShader: Shader? = null
    internal var doneKeyShader: Shader? = null
    internal var doneOutShader: Shader? = null
    internal var doneTextShader: Shader? = null
    /** Sila stopy a uspesneho slova prave kreslene klavesy. */
    internal var keyTraceA = 0f
    internal var keyDoneA = 0f
    /** Druh pohybu klaves pri tahu (MOTION_*) a jeho prubeh: nahoru, vydrz, zpet. */
    internal var trailMotion = MOTION_NONE
    internal var motionUp = 120L
    internal var motionStay = 700L
    internal var motionDown = 450L
    /** Domino: projete klavesy v poradi. */
    internal val dominoKeys = arrayOfNulls<Key>(DOMINO_MAX)
    internal var dominoCount = 0

    // --- uprava vysky radku (nahled v nastaveni): tmava klavesnice bez pismen a u kazde rady sipka, kterou jde tahnout nahoru a dolu
    /** Je zapnuta uprava radku. */
    var rowEditMode = false
    /** Uprava radku: vybrana rada (od spodni; -1 = zadna) a bezici tip v mezerniku. */
    internal var selectedRow = -1
    internal var rowTip = ""
        set(value) {
            if (field != value) {
                field = value
                dragRow = -1
                reloadLayout()
                invalidate()
            }
        }

    /** Posuny radku nastavovane editorem (od spodni rady); null = ulozene z nastaveni. */
    var editOffsets: FloatArray? = null

    /** Po kazde zmene posunu v editoru: skutecne pouzite (omezene) posuny od spodni rady. */
    var onRowEdited: ((FloatArray) -> Unit)? = null
    /** Klepnuti na zamek rady `j` (od spodni rady); zapise ho editor do nastaveni. */
    var onRowLock: ((Int, Boolean) -> Unit)? = null
    /** Zamcene rady (kopie nastaveni, plni se pri nacteni rozlozeni; kresleni nealokuje). */
    internal val rowLocked = BooleanArray(5)
    internal val effOffsets = FloatArray(5)
    internal val rowTops = FloatArray(5)
    internal var rowCount = 0
    internal var dragRow = -1
    internal var dragStartY = 0f
    internal var dragStartOffset = 0f
    internal val handlePath = Path()
    internal val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    internal val lockPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    internal val lockRect = RectF()
    internal val dimPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    internal var charOutlineCol = 0
    /** Barva obrysu znaku po klepnuti, na stope a u uspesneho slova (0 = beze zmeny). */
    internal var tapCharOutlineCol = 0
    internal var traceCharOutlineCol = 0
    internal var doneCharOutlineCol = 0
    /** Totez pro cislice (0 = jako ostatni znaky). */
    internal var tapDigitCharOutlineCol = 0
    /** Zacatky prechodu druhych barev v jednotlivych stavech. */
    internal var tapKeyDir = 0
    internal var tapTextDir = 0
    internal var tapOutlineDir = 0
    internal var traceKeyDir = 0
    internal var traceTextDir = 0
    internal var traceOutlineDir = 0
    internal var doneKeyDir = 0
    internal var doneTextDir = 0
    internal var doneOutlineDir = 0
    /** Pruhlednost cary "Kresleni" v tomto snimku (0 = nekreslit). */
    internal var frameDrawnA = 0f
    internal var frameDrawnRide = false
    internal var keyWidthDp = 0
    /** Kdy naposledy tah najel do cislicove rady (0 = nic neblika) a jestli v ni prave je. */
    internal var badRowAt = 0L
    internal var swipeOnDigits = false
    internal var cutEffect = false
    internal val fontCache = HashMap<String, Typeface>()
    internal var dashedTrail = false
    internal var pixelTrail = false
    internal var trailWidthDp = 4
    internal var wavyTrail = false
    /** Delka ocasu jako nasobek vychozi (trail_length_percent). */
    internal var trailLength = 1f
    /** Presny konec viditelneho ocasu (pocita trailStart). */
    internal var trailTailX = 0f
    internal var trailTailY = 0f
    /** Stopa na projetych klavesach (vzhled stopy neni "off"). */
    internal var traceOn = true
    /** Stopa "Kresleni": misto vybarveni celych klaves zustava po prstu tenka cara jen na klavesach. */
    internal var traceDraw = false
    /** Stopa "Kour": z projetych klaves stoupa kour (viz TraceSmoke). */
    internal var traceSmoke = false
    internal var smokeFx: TraceSmoke? = null
    internal var smokeGray = 0
    internal val drawnPath = Path()
    /** Cast jedouci cary, ktera uz prejela konec nakreslene drahy: ta jedina lezi nad klavesami. */
    internal val drawnOverPath = Path()
    /** "Kresleni": cara prstu je jeste ziva; po zvednuti od kdy (ms) dobiha jeji vydrz. */
    internal var drawnLive = false
    internal var drawnEndAt = 0L
    /** Odjezd cary: trasa (cara + cesta pres Smazat za okraj), jeji mereni, delka cary a doba jizdy (0 = nejede). */
    internal val drawnRoute = Path()
    internal val drawnMeasure = PathMeasure()
    internal var drawnLength = 0f
    internal var drawnRideMs = 0L
    internal val drawnClip = Path()
    internal val drawnPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    internal var enterSlideStart = 0L
    internal var enterSlideKey: Key? = null
    internal var savedBannerText = ""
    /** Kde v textu banneru je ulozene slovo (zvyrazni se akcentem). */
    internal var savedWordFrom = 0
    internal var savedWordTo = 0
    internal var savedBannerStart = 0L
    internal var savedBannerEndedAt = 0L
    internal var savedGlowStart = 0L
    internal var savedGreenLeft: LinearGradient? = null
    internal var savedGreenRight: LinearGradient? = null
    internal var savedBlueLeft: LinearGradient? = null
    internal var savedBlueRight: LinearGradient? = null
    /** Hlaska o zkopirovane citlive informaci: zacatek (0 = nic), zare po stranach a oranzovy zamek ve mezerniku. */
    internal var sensitiveStart = 0L
    internal var sensitiveText = ""
    internal var copiedStart = 0L
    /** Obecna informacni hlaska bezici pres mezernik; delka behu se spocita pri prvnim kresleni (0 = jeste ne). */
    internal var infoText = ""
    internal var infoStart = 0L
    internal var infoDur = 0L
    /** Samocinna oprava ve mezerniku: zacatek (0 = nic), slovo pred opravou a po ni. */
    internal var fixStart = 0L
    internal var fixOld = ""
    internal var fixNew = ""
    internal var copiedText = ""
    internal var copiedLeft: LinearGradient? = null
    internal var copiedRight: LinearGradient? = null
    /** Ghost mode: odpocet (prazdny = vypnuto), napis, najezd / zatazeni okraju a bezici hlaska. */
    internal var ghostClock = ""
    internal var ghostLabel = ""
    internal var ghostInAt = 0L
    internal var ghostOutAt = 0L
    internal var ghostBannerStart = 0L
    internal var ghostBannerText = ""
    internal var ghostLeft: LinearGradient? = null
    internal var ghostRight: LinearGradient? = null
    internal val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    internal var glowLeft: LinearGradient? = null
    internal var glowRight: LinearGradient? = null
    internal var drawShadow = true
    internal var drawHints = true
    internal var drawTrailEnabled = true
    internal var showPreview = true
    internal var keyRadius = 10f * density
    /** Zmensena klavesnice jednorucniho rezimu. */
    internal var compact = false
    /** Meritko znaku a mezer (viz `updateFit`). */
    internal var fit = 1f
    internal val shadowOffset = 1.5f * density
    internal var fontScale = 1f
    internal var gapDp = 5
    internal var rowGapDp = 8
    internal var showDivider = true
    internal var textPercent = 100
    internal var glowFillStyle = false
    /** Styl Pixelious: klavesy slova se zaplni ctverecky; kresli se s casovanim Vyplne. */
    internal var glowPixelStyle = false
    internal var glowPixel = false
    internal var pixelFx: PixelFx? = null
    /** Postup celeho efektu Pixelious 0..1 (pro lesk v shaderu). */
    internal var frameFillTime = 0f
    internal var glitchEffect = false
    internal var ghostEffect = false
    internal var orbitEffect = false
    internal var plasmaEffect = false
    internal var plasma: PlasmaFx? = null
    /** Shadery Neon (zare) a Vybuch (jiskry a kusy); vytvori se jednou, selze-li preklad, efekt se tise nekresli. */
    internal var glowFx: GlowFx? = null
    internal var popFx: PopFx? = null
    internal var orbitFx: OrbitFx? = null
    internal var ghostFx: GhostFx? = null
    internal var paintFx: PaintFx? = null
    internal var ringFx: RingFx? = null
    internal var burstFx: BurstFx? = null
    internal var fillFx: FillFx? = null
    // Rozprsknuti cary: 32 bodu podel cary (v souradnicich ohraniceni), cas zacatku a ohraniceni.
    internal val burstPts = FloatArray(TRAIL_BURST_N * 2)
    internal var burstAt = 0L
    internal var burstL = 0f
    internal var burstT = 0f
    internal var burstSeed = 0f
    internal var popEffect = false
    internal var rubberEffect = false
    /** Efekt Tvary: posledni tvar a promena klavesy, ktera se prave kresli (-1 = obycejna klavesa). */
    internal var shapeEffect = false
    internal var shapeLast = -1
    internal var frameShape = -1
    internal var frameShapeA = 0f
    internal var frameShapeWide = false
    internal val shapePath = Path()
    internal val shapePt = FloatArray(2)
    internal var meshTrail = MESH_OFF
    internal var trailMesh: TrailMesh? = null
    internal var fireTrail = false
    internal val ghostPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    internal var glowFlyStyle = false
    // Efekt "barvy": pevna tabulka obarvenych klaves podle `src` (index barvy, cas obarveni, doba drzeni); jen v pameti.
    internal var paintEffect = false
    internal val paintCols = IntArray(6)
    // Kolik barev efektu Barvy se strida: 3, nebo 6 (prepinac "dalsi tri barvy").
    internal var paintCount = 3
    internal val paintSrc = IntArray(PAINT_SLOTS)
    internal val paintIdx = IntArray(PAINT_SLOTS) { -1 }
    internal val paintAt = LongArray(PAINT_SLOTS)
    internal val paintHold = IntArray(PAINT_SLOTS)
    internal var paintNext = 0
    internal var effectSig = ""
    internal var paintUndoSlot = -1
    internal var paintUndoSrc = 0
    internal var paintUndoIdx = -1
    internal var paintUndoAt = 0L
    internal var paintUndoHold = 0
    internal var paintUndoNext = 0
    // Barva znaku uspesneho slova (animace po tahu) a po klepnuti (0 = automaticky / vypnuto).
    internal var passedTextCol = 0
    internal var tapTextCol = 0
    internal val wake = Runnable { invalidate() }
    // Barvy cislic, druha barva klaves a pozadi (0 = vypnuto / automaticky); shadery se stavi jen pri zmene.
    internal var digitTextCol = 0
    internal var digitKeyCol = 0
    internal var keyCol2 = 0
    internal var bgCol2 = 0
    internal var keyRainbow = false
    internal var bgRainbow = false
    internal var textRainbow = false
    // Druha barva efektu po klepnuti (0 = vypnuto) a prepinac stridani; barva se vybira pri klepnuti, ne v onDraw.
    internal var neon2 = 0
    internal var neon2Rainbow = false
    // Obrys klaves (0 = bez obrysu / bez zmeny); prechod obrysu se stavi jen pri zmene (updateMetrics).
    internal var outlineOn = false
    internal var outlineCol = 0
    internal var outlineCol2 = 0
    internal var outlineRainbow = false
    internal var digitOutlineRainbow = false
    internal var outlineTapCol = 0
    internal var outlineTapCol2 = 0
    internal var tapTextCol2 = 0
    internal var specialOutline = false
    internal var keyFill = false
    /** Ma prave kreslena klavesa vypln (obecna barva klaves, u cislic i jejich vlastni). */
    internal var curFill = false
    internal var glowCol2 = 0
    internal var trailCol2 = 0
    // Obrys uspesneho slova (animace po tahu).
    internal var outlinePassedCol = 0
    internal var traceKeyCol2 = 0
    internal var traceOutCol = 0
    internal var traceOutCol2 = 0
    internal var traceTextCol = 0
    internal var traceTextCol2 = 0
    internal var passedTextCol2 = 0
    internal var outlinePassedCol2 = 0
    private var passCounter = 0
    internal var outlineW = 2f * density
    internal var outlineShader: LinearGradient? = null
    // Obrys klaves cisel: vlastni barva a druha barva (prechod), stavi se jen pri zmene nastaveni.
    internal var digitOutlineCol = 0
    internal var digitOutlineCol2 = 0
    internal var digitOutlineShader: LinearGradient? = null
    internal val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    internal var keyShader: LinearGradient? = null
    // Druhe barvy cislic (klavesy, znak, obrys): prechod zleva doprava, stavi se jen pri zmene.
    internal var digitKeyCol2 = 0
    internal var digitTextCol2 = 0
    internal var digitKeyShader: LinearGradient? = null
    internal var digitTextShader: LinearGradient? = null
    internal var tapTextShader: LinearGradient? = null
    internal var tapOutShader: LinearGradient? = null
    /** Neon se dvema barvami a volbou "Prechod": prechod pres vyplnenou klavesu. */
    internal var neonShader: LinearGradient? = null
    // Styl stopy "otoceni pismen".
    internal var glowFlipStyle = false
    /** 3D obrat: pismena se misto otoceni v rovine otoci kolem svisle osy. */
    internal var glowTurnStyle = false
    internal val turnCamera = android.graphics.Camera()
    internal val turnMatrix = android.graphics.Matrix()
    internal var labelExtra = 0f
    internal var digitExtra = 0f
    internal var passedKeyCol = 0
    internal var shiftScale = 0.75f
    internal var shiftNeedsFrame = false
    // Zacatek prechodu druhe barvy: 0 shora, 1 zdola, 2 zleva, 3 zprava (pozadi, klavesy, cisla, znaky, obrysy).
    internal var bgDir = 0
    internal var keyDir = 0
    internal var digitKeyDir = 0
    internal var textDir = 0
    internal var digitTextDir = 0
    internal var outlineDir = 0
    internal var bgShader: LinearGradient? = null
    // Prekryti stisku / neonu / zare pres prechod klavesy: barva a pruhlednost slozena z kroku `tint`.
    internal var gradKey = false
    internal var ovA = 0f
    internal var ovR = 0f
    internal var ovG = 0f
    internal var ovB = 0f
    // Barva a velikost napovedy (pocita applyAppearance).
    internal var hintColor = 0
    internal var tapHintCol = 0
    internal var traceHintCol = 0
    internal var doneHintCol = 0
    internal var hintScale = 1f
    // Mezery mezi klavesami a velikost znaku (pocita updateMetrics, ne onDraw).
    internal var padX = 2.5f * density
    internal var padY = 4f * density
    internal var labelSize = 1f
    // Prvni radek je rada cislic: pod ni se kresli deliciska.
    internal var numberRow = false
    // Poloha male napovedy: x 0 = vlevo .. 1 = vpravo, y 0 = nahore .. 1 = dole.
    internal var hintX = 1f
    internal var hintY = 0f
    internal var hintOverride = false
    // Poloha hlavniho znaku na klavese: 0..1, 0,5 = uprostred.
    internal var labelX = 0.5f
    internal var labelY = 0.5f
    internal var labelOverride = false

    // Rezim nastavovani napovedy: ukazuje napovedy i kdyz jsou vypnute, klavesy bez napovedy ztlumi.
    private var anyHint = false
    internal var hintSample: Key? = null
    var hintFocus = false
        set(value) {
            if (field != value) {
                field = value
                updateHintInfo()
                invalidate()
            }
        }

    /** Ziva poloha napovedy bez ukladani (tazeni v nastaveni). */
    fun setHintOverride(x: Float, y: Float) {
        hintOverride = true
        hintX = x.coerceIn(HINT_MIN, HINT_MAX)
        hintY = y.coerceIn(HINT_MIN, HINT_MAX)
        invalidate()
    }

    /**
     * Rozsah polohy napovedy pro soucasne mezery: out = [xMin, xMax, yMin, yMax] v normalizovanych
     * souradnicich (0..1 = uvnitr klavesy). Krajni hodnota klade napovedu na obrys sousedni klavesy.
     * Vraci false, kdyz neni zadna znakova klavesa.
     */
    fun hintRange(out: FloatArray): Boolean {
        val k = hintSample ?: keys.firstOrNull { it.kind == KIND_CHAR } ?: return false
        val hw = max(1f, k.vw / 2f - padX)
        val hh = max(1f, k.h / 2f - padY)
        val pb = LABEL_BASE_DP * density * fit // poloha napovedy nezavisi na velikosti znaku
        val mx = pb * 0.34f
        val spanX = max(1f, 2f * (hw - mx))
        val yT = -hh + pb * 0.52f
        val yB = hh - pb * 0.22f
        val spanY = max(1f, yB - yT)
        out[0] = (-(2f * padX + mx) / spanX).coerceIn(HINT_MIN, 0f)
        out[1] = (1f + (2f * padX + mx) / spanX).coerceIn(1f, HINT_MAX)
        out[2] = (-(2f * padY + pb * 0.52f) / spanY).coerceIn(HINT_MIN, 0f)
        out[3] = (1f + (2f * padY + pb * 0.22f) / spanY).coerceIn(1f, HINT_MAX)
        return true
    }

    /** Ziva poloha hlavniho znaku bez ukladani (tazeni v nastaveni). */
    fun setLabelOverride(x: Float, y: Float) {
        labelOverride = true
        labelX = x.coerceIn(0f, 1f)
        labelY = y.coerceIn(0f, 1f)
        invalidate()
    }

    fun clearLabelOverride() {
        labelOverride = false
        applyAppearance()
        invalidate()
    }

    fun clearHintOverride() {
        hintOverride = false
        applyAppearance()
        invalidate()
    }

    /** Pocita se pri zmene klaves / rezimu, ne v onDraw. */
    internal fun updateHintInfo() {
        anyHint = false
        hintSample = null
        for (k in keys) if (k.hint.isNotEmpty() && k.holdMacro == null) anyHint = true
        if (hintFocus && !anyHint) hintSample = keys.firstOrNull { it.kind == KIND_CHAR }
    }

    /** Sila barvy otaceneho pismene: pri otaceni zpet plynule mizi do vychozi barvy. */
    internal fun flipStrength(k: Key, now: Long): Float {
        if (glowTurnStyle) return LetterTurn.strength(now - k.flipAt)
        val up = abs(k.flipTarget) / 10f * 30L
        val back = now - k.flipAt - up - 250L
        return if (back <= 0f) 1f else (1f - back / up).coerceIn(0f, 1f)
    }

    /** Rotace pismenka po uspesnem tahu (styl "otoceni"): cil 90-180 stupnu na jednu stranu, krok 10 stupnu, vydrz 0,25 s, zpet. */
    internal fun flipRotation(k: Key, now: Long): Float {
        if (k.flipAt == 0L) return 0f
        val dt = now - k.flipAt
        if (dt < 0L) return 0f
        if (glowTurnStyle) {
            // 3D obrat kresli drawKeyFace pres kameru, v rovine se znak netoci.
            if (dt >= LetterTurn.TOTAL_MS) k.flipAt = 0L
            return 0f
        }
        val target = k.flipTarget
        val up = abs(target) / 10f * 30L // 30 ms na 10 stupnu
        val hold = 250L
        return when {
            dt < up -> target * (dt / up)
            dt < up + hold -> target
            dt < up + hold + up -> target * (1f - (dt - up - hold) / up)
            else -> {
                k.flipAt = 0L
                0f
            }
        }
    }

    /** Barva pismene pri otoceni po uspesnem tahu: barva pismen po tahu (a druha barva se s ni strida po pismenech). */
    internal fun flipColor(k: Key): Int = when {
        glowRainbow -> rainbow(k.flipMix)
        glowCol2 != 0 && !doneKeyNext -> if (glow2Rainbow) rainbow(k.flipMix) else mixArgb(glowColor, glowCol2, k.flipMix)
        glowCol2 != 0 -> if (isSecond(C2_DONE_KEY, k.flipIdx, doneSeed)) glowCol2 else glowColor
        else -> glowColor
    }

    internal var neonToggle = false

    internal fun tint(cur: Int, x: Int, t: Float): Int {
        // Prechod i klavesa bez vyplne: barvy efektu se skladaji do samostatne pruhledne vrstvy.
        if ((gradKey || !curFill) && t > 0f) {
            val keep = 1f - t
            val na = 1f - (1f - ovA) * keep
            if (na > 0f) {
                ovR = (ovR * ovA * keep + Color.red(x) * t) / na
                ovG = (ovG * ovA * keep + Color.green(x) * t) / na
                ovB = (ovB * ovA * keep + Color.blue(x) * t) / na
            }
            ovA = na
        }
        return Theme.blend(cur, x, t)
    }

    // --- nabidka po dlouhem stisku ?123
    internal fun quickLabels(): List<String> = listOf(
        context.getString(R.string.clipboard),
        context.getString(R.string.menu_language, context.getString(when (RustBridge.settings.language) {
            "cs" -> R.string.menu_lang_cs
            "en" -> R.string.menu_lang_en
            else -> R.string.menu_lang_auto
        })),
        context.getString(R.string.menu_settings),
    )
    internal val quickIcons = intArrayOf(ICON_CLIPBOARD, ICON_LANGUAGE, ICON_GEAR)

    // Ikony schranky a nastaveni v rychle nabidce (podrzeni ?123): obrazky jako alfa masky (barvi se podle stavu polozky),
    // jednou zmensene na velikost ikony; onDraw nealokuje.
    internal var clipMask: Bitmap? = null
    internal var gearMask: Bitmap? = null
    internal val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    internal var menuItems: List<String> = emptyList()
    internal var menuIcons: IntArray = IntArray(0)
    internal var menuKind = MENU_KIND_QUICK
    internal var glowEnabled = true
    internal var neonEnabled = true
    /** Bez efektu: barva, na kterou se klavesa po klepnuti prebarvi (0 = zadna). */
    internal var plainTap = 0

    // --- postupne rozsviceni pismen slova po swipe (indexy klaves)
    // --- styl "slovo": pismena leti z klaves nad klavesnici, kde se slozi do slova (vse predpocitano pri glowWord)
    internal val flyChars = CharArray(GLOW_MAX_LETTERS)
    internal val flyKey = IntArray(GLOW_MAX_LETTERS)
    internal val flyFromX = FloatArray(GLOW_MAX_LETTERS)
    internal val flyFromY = FloatArray(GLOW_MAX_LETTERS)
    internal val flyToX = FloatArray(GLOW_MAX_LETTERS)
    internal val flyWidths = FloatArray(GLOW_MAX_LETTERS)
    internal var flyCount = 0
    internal var flyStart = 0L
    internal var flyStartSize = 0f
    internal var flyEndSize = 0f
    internal var flyPopScale = FLY_POP_SCALE
    internal var flyFlash = FLY_FLASH
    internal val flyFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    internal val flyOutline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
    }
    internal val glowSeq = IntArray(GLOW_MAX_LETTERS)
    internal var glowCount = 0
    // Styl "vybarveni": vsechny klavesy slova naraz, strana vybarveni (GLOW_SIDE_*) se losuje pro kazdou
    // klavesu; -1 = klavesa neni ve slove. Pole se alokuje pri nacteni rozlozeni, ne za behu.
    internal var glowFill = false
    internal var glowSide = IntArray(0)
    internal val random = java.util.Random()
    internal val demoToken = Any()
    internal var glowStart = 0L

    // --- efekt "glitch": pevny zasobnik klepnuti (klavesa, cas, pocet zablesku, nahodne hodnoty), bez alokace za behu
    internal val glitchKeys = arrayOfNulls<Key>(GLITCH_SLOTS)
    internal val glitchAt = LongArray(GLITCH_SLOTS)
    internal val glitchCount = IntArray(GLITCH_SLOTS)
    internal val glitchInv = IntArray(GLITCH_SLOTS)
    internal val glitchAngle = FloatArray(GLITCH_SLOTS * GLITCH_MAX_FLASHES)
    internal val glitchDx = FloatArray(GLITCH_SLOTS * GLITCH_MAX_FLASHES)
    internal val glitchDy = FloatArray(GLITCH_SLOTS * GLITCH_MAX_FLASHES)
    internal val glitchCol = IntArray(GLITCH_SLOTS * GLITCH_MAX_FLASHES)

    /** Vejir znaku z okraje horni rady: klavesa, strana (levy / pravy), znaky, vybrany a zacatek otevirani. */
    internal var fanKey: Key? = null
    internal var fanLeft = true
    internal var fanChars = ""
    internal var fanSel = -1
    internal var fanStart = 0L
    /** Kdy se vejir zacal zatahovat (0 = je otevreny nebo zavreny). */
    internal var fanCloseAt = 0L
    internal var menuKey: Key? = null
    internal var menuSel = -1
    /** Nabidka zustala otevrena po zvednuti prstu - polozka se vybere dalsim klepnutim. */
    internal var menuSticky = false
    internal var menuOpenedAt = 0L
    internal var menuLeft = 0f
    internal var menuTop = 0f
    internal var menuW = 0f
    internal var menuCell = 0f

    // --- bublina nad klavesou a stopa swipe
    internal var previewKey: Key? = null
    internal var previewStartedAt = 0L
    internal var previewEndedAt = 0L
    internal var trailCount = 0
    internal var trailEndedAt = 0L
    internal var trailHeld = false // ukazka stopy v nastaveni: stopa nebledne, dokud se nenakresli cela
    internal var trailCol = theme.accent and 0x00FFFFFF
    internal var textCol2 = 0
    internal var textShader: Shader? = null

    internal fun startPreview(k: Key) {
        if (!showPreview || !popupAllowed || k.kind != KIND_CHAR) return
        previewKey = k
        previewStartedAt = SystemClock.uptimeMillis()
        previewEndedAt = 0L
    }

    internal fun endPreview() {
        if (previewKey != null && previewEndedAt == 0L) {
            previewEndedAt = SystemClock.uptimeMillis()
            invalidate()
        }
    }

    // --- kresleni (vse predalokovano)
    internal val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    internal val baseFace: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    internal var labelFace: Typeface = baseFace
    internal var digitFace: Typeface = baseFace
    internal var hintFace: Typeface = baseFace
    internal val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = baseFace
    }
    internal val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    internal val rect = RectF()
    /** Obrazek na klavese maker; dekoduje se jednou (null = nepodarilo se, kresli se blesk). */
    internal val macroBitmap: Bitmap? = try {
        BitmapFactory.decodeResource(resources, R.drawable.maskot)
    } catch (_: Throwable) {
        null
    }
    /** Obrazky na klavese s makrem (poradi jako MacroFaces); dekoduji se jednou (null = nepodarilo se, kresli se znak). */
    internal val faceBitmaps: Array<Bitmap?> = MacroFaces.IMAGES.map { id ->
        try {
            BitmapFactory.decodeResource(resources, id)
        } catch (_: Throwable) {
            null
        }
    }.toTypedArray()
    internal val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    internal val path = Path()
    internal val charBuf = CharArray(8)

    // --- dotyk
    internal val handler = Handler(Looper.getMainLooper())
    internal val samples = FloatArray(3 * MAX_SAMPLES)
    internal var sampleCount = 0
    internal var touchMode = T_NONE
    internal var activeId = -1
    internal var downKey: Key? = null
    internal var downX = 0f
    internal var downY = 0f
    internal var downTime = 0L
    internal var moved = false
    internal var longPressFired = false
    internal var cursorMoved = false
    internal var consumedDx = 0f
    /** Osy tahu po mezerniku (0 jeste zadna, bity AXIS_SIDE a AXIS_LINES) a prave probihajici posun po radcich. */
    internal var spaceAxis = 0
    internal var lineDir = 0
    internal val tripWatch = TripWatch()
    internal val sideDrag = SideDrag()
    internal var lineY = 0f
    internal val lineRepeat = object : Runnable {
        override fun run() {
            if (lineDir == 0) return
            listener?.onCursorLine(lineDir)
            handler.postDelayed(this, lineDelay(lineY))
        }
    }
    /** Polozky otevrene nabidky: ktera je makro a s jakym obrazkem. */
    internal var popupItems: List<HoldItem> = emptyList()
    /** Posledni poloha prstu a misto, kde se podrzel mezernik (od nej se meri vychyleni pri oznacovani). */
    internal var lastX = 0f
    internal var lastY = 0f
    internal var holdX = 0f
    internal var holdY = 0f
    internal var repeatCount = 0
    /** Natahovaci mazani: tazena klavesa, poloha prstu a smer dovnitr klavesnice; `eraseRefused` = v tomto dotyku uz nezkouset. */
    internal var eraseKey: Key? = null
    internal var eraseX = 0f
    /** Nejdal, kam se klavesa natahne (konec osy z nastaveni, px od jeji vnitrni hrany). */
    internal var eraseMax = 0f
    internal var eraseInwardLeft = true
    internal var eraseRefused = false
    /** Barva a sila linky uvnitr natazene klavesy (LOOK_*). */
    internal var eraseLook = LOOK_NONE
    internal var eraseStrength = 0f

    /** Ukazka: natazena klavesa mazani bez skutecneho dotyku. */
    private var demoErase = false

    /** Ukazka: natahne klavesu `k` (mazani vpravo) az k prstu `x`. */
    fun demoStretch(k: Key, x: Float, look: Int, strength: Float) {
        if (!demoErase) {
            prepareErase()
            demoErase = true
        }
        eraseKey = k
        eraseInwardLeft = k.vx + k.vw / 2f > width / 2f
        eraseX = if (eraseInwardLeft) min(x, k.x) else max(x, k.x + k.w)
        eraseLook = look
        eraseStrength = strength
        invalidate()
    }

    fun demoStretchEnd() {
        if (!demoErase) return
        demoErase = false
        eraseKey = null
        invalidate()
    }

    fun showEraseState(look: Int, strength: Float) {
        eraseLook = look
        eraseStrength = strength
        if (touchMode == T_ERASE) invalidate()
    }
    internal var secondId = -1
    internal var secondKey: Key? = null
    /** Sipka Zpet na klavese smazani (viz UndoArrow.kt). */
    internal var arrowOn = false
    internal var arrowMore = false
    internal var arrowMorphAt = 0L
    internal var arrowBackAt = 0L
    internal var arrowFlyAt = 0L
    internal var arrowX = 0f
    internal var arrowY = 0f
    internal var arrowSize = 0f
    /** Shift se drzi dost dlouho a je co vracet: smazani se zmeni v sipku. */
    internal val arrowRun = Runnable {
        if (downKey?.kind == KIND_SHIFT && (touchMode == T_TAP || undoHeld) && listener?.onUndoAvailable() == true) showUndoArrow()
    }

    /** Drzeny Shift uz vracel kroky; `undoId` = prst prave stisknuty na smazani. */
    internal var undoHeld = false
    internal var undoId = -1
    internal var pinching = false
    internal var span0 = 0f
    internal var lastSpan = 0f

    // --- nabidka variant (dlouhy stisk)
    internal var popupKey: Key? = null
    internal var popupAlts: List<String> = emptyList()
    internal var popupSel = 0
    internal var popupLeft = 0f
    internal var popupTop = 0f
    /** Bunky nabidky znaku do smeru: levy horni roh kazde z nich. */
    internal val popupCellX = FloatArray(4)
    internal val popupCellY = FloatArray(4)
    internal var popupCell = 0f
    /** Svisla nabidka (klavesy , a .): bunky nad sebou od klavesy nahoru, `popupCell` je vyska bunky. */
    internal var popupVertical = false
    internal var popupStart = 0L
    /** Kdy se svisla nabidka zacala zavirat (po pusteni prstu zajede zpet na klavesu); 0 = neni zavirana. */
    internal var popupEndAt = 0L

    internal val longPress = Runnable { onLongPress() }
    internal val repeat = object : Runnable {
        override fun run() {
            val k = downKey ?: return
            if (touchMode != T_BACKSPACE) return
            if (repeatCount == 0) listener?.onEraseArm()
            repeatCount++
            listener?.onKeyTap(k)
            // Zrychlujici se mazani: 110 ms -> 25 ms.
            handler.postDelayed(this, max(25L, 110L - repeatCount * 8L))
        }
    }

    init {
        isHapticFeedbackEnabled = false // haptiku ridi sluzba podle nastaveni
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    // ------------------------------------------------------------------ rozlozeni

    fun setMode(newMode: Int) {
        if (mode != newMode) {
            mode = newMode
            reloadLayout()
            if (animate && !preview) {
                // Jemne prolnuti pri prepnuti pismena / symboly.
                alpha = 0.5f
                animate().alpha(1f).setDuration(130).start()
            }
        }
    }

    /** Podoba naposledy nactenych klaves nahledu (viz reloadLayoutInner). */
    internal var layoutShape: String? = null

    /** Nacte geometrii klaves z Rustu pro aktualni velikost a rezim. */
    fun reloadLayout() {
        val t0 = Perf.now()
        Perf.count("reloadLayout")
        reloadLayoutInner()
        if (!preview) setTapOffsets(RustBridge.tapOffsets())
        Perf.end("reloadLayout", t0)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = if (desiredHeight > 0) desiredHeight else MeasureSpec.getSize(heightMeasureSpec)
        setMeasuredDimension(w, h)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        // Zare po stranach pro hlasku o citlive informaci: oranzova do 15 % sirky (shadery se pripravi tady, ne pri kresleni).
        val edge = w * 0.15f
        glowLeft = LinearGradient(0f, 0f, edge, 0f, LOCK_ON, LOCK_ON and 0x00FFFFFF, Shader.TileMode.CLAMP)
        glowRight = LinearGradient(w.toFloat(), 0f, w - edge, 0f, LOCK_ON, LOCK_ON and 0x00FFFFFF, Shader.TileMode.CLAMP)
        copiedLeft = LinearGradient(0f, 0f, edge, 0f, COPIED_GREEN, COPIED_GREEN and 0x00FFFFFF, Shader.TileMode.CLAMP)
        copiedRight = LinearGradient(w.toFloat(), 0f, w - edge, 0f, COPIED_GREEN, COPIED_GREEN and 0x00FFFFFF, Shader.TileMode.CLAMP)
        ghostLeft = LinearGradient(0f, 0f, edge, 0f, GHOST_EDGE, GHOST_EDGE and 0x00FFFFFF, Shader.TileMode.CLAMP)
        ghostRight = LinearGradient(w.toFloat(), 0f, w - edge, 0f, GHOST_EDGE, GHOST_EDGE and 0x00FFFFFF, Shader.TileMode.CLAMP)
        savedGreenLeft = LinearGradient(0f, 0f, edge, 0f, SAVED_GREEN, SAVED_GREEN and 0x00FFFFFF, Shader.TileMode.CLAMP)
        savedGreenRight = LinearGradient(w.toFloat(), 0f, w - edge, 0f, SAVED_GREEN, SAVED_GREEN and 0x00FFFFFF, Shader.TileMode.CLAMP)
        savedBlueLeft = LinearGradient(0f, 0f, edge, 0f, SAVED_BLUE, SAVED_BLUE and 0x00FFFFFF, Shader.TileMode.CLAMP)
        savedBlueRight = LinearGradient(w.toFloat(), 0f, w - edge, 0f, SAVED_BLUE, SAVED_BLUE and 0x00FFFFFF, Shader.TileMode.CLAMP)
        reloadLayout()
    }

    /** Posuny pismen (dx, dy v sirkach / vyskach klavesy) pro a az z; same nuly = bez prizpusobeni. */
    internal val tapOffsets = FloatArray(52)

    /** Nacte posuny z jadra (viz `RustBridge.tapOffsets`). */
    internal fun setTapOffsets(encoded: String) {
        tapOffsets.fill(0f)
        encoded.split(';').take(26).forEachIndexed { i, pair ->
            val c = pair.indexOf(',')
            if (c > 0) {
                tapOffsets[2 * i] = pair.substring(0, c).toFloatOrNull() ?: 0f
                tapOffsets[2 * i + 1] = pair.substring(c + 1).toFloatOrNull() ?: 0f
            }
        }
    }

    /**
     * Klavesa pod dotykem pro psani. Mezi pismeny rozhoduji posunute klavesy (kam uzivatel opravdu klepa);
     * ostatni klavesy se nehybou.
     */
    internal fun tapKeyAt(x: Float, y: Float): Key? {
        val hit = keyAt(x, y) ?: return null
        var best = hit
        if (hit.isLetter && mode == MODE_LETTERS && !preview) {
            var bestD = Float.MAX_VALUE
            var bestC = Float.MAX_VALUE
            for (k in keys) {
                if (!k.isLetter) continue
                val i = 2 * (k.code - 'a'.code)
                val left = k.x + tapOffsets[i] * k.w
                val top = k.y + tapOffsets[i + 1] * k.h
                val dx = max(max(left - x, 0f), x - (left + k.w))
                val dy = max(max(top - y, 0f), y - (top + k.h))
                val d = dx * dx + dy * dy
                val cx = (x - left) / k.w - 0.5f
                val cy = (y - top) / k.h - 0.5f
                val c = cx * cx + cy * cy
                if (d < bestD || d == bestD && c < bestC) {
                    bestD = d
                    bestC = c
                    best = k
                }
            }
        }
        best.hitX = x
        best.hitY = y
        return best
    }

    internal fun keyAt(x: Float, y: Float): Key? {
        var best: Key? = null
        var bestD = Float.MAX_VALUE
        for (k in keys) {
            val dx = max(max(k.x - x, 0f), x - (k.x + k.w))
            val dy = max(max(k.y - y, 0f), y - (k.y + k.h))
            val d = dx * dx + dy * dy
            if (d == 0f) return k
            if (d < bestD) {
                bestD = d
                best = k
            }
        }
        return best
    }

    // ------------------------------------------------------------------ kresleni

    internal fun pressAmount(k: Key, now: Long): Float {
        if (!animate) return if (k.pressed) 1f else 0f
        // Stisk je rychly (80 ms), uvolneni doznniva pomaleji a mekceji.
        return if (k.pressed) {
            min(1f, (now - k.changedAt) / PRESS_ANIM_MS)
        } else {
            val t = 1f - min(1f, (now - k.changedAt) / RELEASE_ANIM_MS)
            t * t
        }
    }

    override fun onDraw(canvas: Canvas) {
        val t0 = Perf.now()
        drawKeys(canvas)
        if (touchMode == T_ERASE || demoErase) drawErase(canvas)
        if (rowEditMode) drawRowEdit(canvas)
        Perf.end("onDraw", t0)
    }

    internal val erasePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    internal val eraseRect = RectF()
    internal var eraseFx: FillFx? = null
    internal var erasePhase = 0f
    internal var eraseFrameAt = 0L

    // Stav prave kresleneho snimku (jen pro drawKeys a jeho casti).
    internal var frameAnimating = false
    internal var frameWake = Long.MAX_VALUE
    internal var framePaintLive = false
    internal var frameFlyLabel = 1f
    internal var frameFillProgress = 0f
    internal var frameFillAlpha = 0f
    internal var frameGlowActive = false
    internal var frameSpotOn = false
    internal var frameSpotDims = false
    internal var frameShadowMul = 1f
    internal var frameShadowSpot = 0f

    internal val burstDx = floatArrayOf(0.866f, 0.5f, -0.866f, -0.5f)
    internal val burstDy = floatArrayOf(-0.5f, 0.866f, 0.5f, -0.866f)

    /** Pocet polozek naposledy otevrene nabidky (po pripadnem oriznuti). */
    var lastMenuSize = 0
        internal set

    // --- ukazka nastaveni: blikajici skupina klaves, ostatni ztlumene
    internal val spotRects = FloatArray(SPOT_MAX * 4)
    /** Pracovni pole svislych poloh radku (bez alokace pri blikani mezer mezi radami). */
    internal val spotRowYs = FloatArray(8)
    internal var spotCount = 0
    internal var spotAt = 0L
    internal var spotUntil = 0L

    internal var spotMode = SPOT_FILL
    internal var spotPick: ((Key) -> Boolean)? = null

    /** Bublina nad klavesou zustane videt, dokud je `on` (vyber barvy bubliny v nastaveni); po vypnuti zmizi. */
    internal var popupHeld = false

    /** Zavola se pri kazdem polozeni prstu na nahled v zkusebnim rezimu (nastaveni). */
    var onUserTouch: (() -> Unit)? = null

    // --- ukazka nabidky variant dlouheho stisku (editor klavesy v nastaveni)
    internal var altsDemo = false

    /** Lista variant zustane videt, dokud je `on` (vyber barvy listy v nastaveni); po vypnuti zmizi. */
    internal var altsHeld = false

    /** Je klavesa v nejnizsi rade klaves (spodni rada se mezernikem)? */
    fun isBottomRow(key: Key): Boolean {
        var lowest = 0f
        for (k in keys) if (k.y > lowest) lowest = k.y
        return key.y >= lowest - 0.5f
    }

    /** Horni okraj nabidky variant (souradnice pohledu), kdyz je zobrazena pro `key`; jinak horni okraj klavesy. */
    fun stripTopFor(key: Key): Float = if (altsDemo && popupKey === key) popupTop else key.y

    internal fun markPassed(k: Key) {
        if (!k.passed) {
            k.passSeq = passCounter++
            startSmoke(k)
        }
        k.passed = true
    }

    /** Barva pismene uspesneho slova: sude pismeno prvni barva, liche druha (ve vybarveni podle sloupce klavesy). */
    internal fun succPick(c1: Int, c2: Int, next: Boolean, glow: Float, cx: Float, bit: Int): Int {
        if (c2 == 0 || !next) return c1
        val odd = doneSecond(bit, glow, cx)
        return if (odd) c2 else c1
    }

    /** Druha barva klavesy uspesneho slova: podle poradi pismene, ve vybarveni podle sloupce; nahodne podle zrna slova. */
    private fun doneSecond(bit: Int, glow: Float, cx: Float): Boolean = when {
        glow > 0f -> isSecond(bit, glowHit, doneSeed)
        randMask and bit != 0 -> isSecond(bit, cx.toInt(), doneSeed)
        else -> (cx / max(1f, width / 10f)).toInt() % 2 == 1
    }

    /** Barva klavesy `k` pri tahu: sude klavesy prvni barva, liche druha (kdyz je zadana). */
    internal fun passAlt(k: Key, c1: Int, c2: Int, next: Boolean, bit: Int): Int = if (next && c2 != 0 && isSecond(bit, k.passSeq)) c2 else c1

    /** Barva klavesy po tahu: duha, nebo dve barvy (v postupnem stylu podle poradi pismene, ve vybarveni podle sloupce klavesy). */
    internal fun swipeGlowCol(glow: Float, fillSide: Int, cx: Float): Int = when {
        glowRainbow && glow > 0f -> rainbow(if (glowCount > 1) glowHit / (glowCount - 1f) else 0f)
        glowRainbow && fillSide >= 0 -> rainbow(cx / max(1f, width.toFloat()))
        glowRainbow -> glowColor
        glowCol2 != 0 && doneKeyNext && (glow > 0f || fillSide >= 0) -> if (doneSecond(C2_DONE_KEY, glow, cx)) glowCol2 else glowColor
        else -> glowColor
    }

    /**
     * Intenzita rozsviceni klavesy 0..1 ve stylu "postupne": rozsviti se na prvni pozici pismene ve slove
     * (plynule, zpomalene) a zustane svitit; po prodleve zhasnou vsechna pismena spolecne.
     */
    internal fun glowAmount(index: Int, now: Long): Float {
        glowHit = -1
        val elapsed = now - glowStart
        val fadeT = elapsed - ((glowCount - 1) * BLINK_STEP_MS + BLINK_RISE_MS + BLINK_HOLD_MS)
        val out = (fadeT / BLINK_FADE_MS.toFloat()).coerceIn(0f, 1f)
        val fade = 1f - out * out * (3f - 2f * out)
        if (fade <= 0f) return 0f
        for (j in 0 until glowCount) {
            if (glowSeq[j] != index) continue
            glowHit = j
            val t = elapsed - j * BLINK_STEP_MS
            if (t <= 0L) return 0f
            val x = min(1f, t / BLINK_RISE_MS.toFloat())
            return (1f - (1f - x) * (1f - x)) * fade
        }
        return 0f
    }

    // ------------------------------------------------------------------ diktovani

    /** Hlasitost reci 0..1 - ridi velikost mikrofonu. */
    var voiceLevel = 0f

    /** Text pod mikrofonem ("Posloucham..."). */
    var voiceLabel = ""
        set(value) {
            field = value
            if (dictating) invalidate()
        }
    internal var shownLevel = 0f

    /** Diktovani je pozastavene: mikrofon je tlumeny a pod nim je tlacitko Play. */
    var voicePaused = false
        set(value) {
            if (field != value) {
                field = value
                if (dictating) invalidate()
            }
        }

    /** Velke tlacitko "Znovu mluvit": vpravo uprostred, velke jako tlacitko Odeslat (Enter). */
    internal val voiceAgainBox = RectF()

    /** Popisek rezimu diktovani nad mikrofonem ("Cz->En"); prazdny = nezobrazuje se. */
    var voiceModeLabel = ""
        set(value) {
            field = value
            if (dictating) invalidate()
        }
    internal val voiceModeBox = RectF()
    internal var voiceModeTouch = false
    // ------------------------------------------------------------------ dotyk

    internal fun press(k: Key?, down: Boolean) {
        if (k == null || k.pressed == down) return
        k.pressed = down
        val now = SystemClock.uptimeMillis()
        k.changedAt = now
        if (down) {
            // Neon svici po dobu stisku i bez animaci; doznivani po pusteni jen s animacemi.
            if (k.kind == KIND_BACKSPACE) { deleteFillStart = now; deleteKey = k }
            if (k.kind == KIND_ENTER) { enterSlideStart = now; enterSlideKey = k }
            if (neonEnabled && (k.kind == KIND_CHAR || k.kind == KIND_SPACE)) {
                startTapEffect(k, now)
            } else if (plainTap != 0 && (k.kind == KIND_CHAR || k.kind == KIND_SPACE)) {
                k.neonCol = nextPlain()
                k.neonAt = -1L
            }
            if ((tapTextCol != 0 || outlineTapCol != 0 || tapTextCol2 != 0 || outlineTapCol2 != 0 || tapHintCol != 0 || tapCharOutlineCol != 0) && (k.kind == KIND_CHAR || k.kind == KIND_SPACE)) {
                // Druha barva jako "dalsi klavesa": kazde druhe klepnuti dostane druhou barvu.
                val n = tapCount++
                k.tapTxt = if (tapTextNext && tapTextCol2 != 0 && isSecond(C2_TAP_TEXT, n)) tapTextCol2 else tapTextCol
                k.tapOut = if (tapOutNext && outlineTapCol2 != 0 && isSecond(C2_TAP_OUT, n)) outlineTapCol2 else outlineTapCol
                k.tapAt = now
            }
        } else {
            if (k.neonAt == -1L) k.neonAt = if (animate) now else 0L
            if (k.rubberAt != 0L && k.rubberUp == 0L) k.rubberUp = now
            if (k.shapeAt != 0L && k.shapeUp == 0L) k.shapeUp = now
        }
        invalidate()
    }

    internal var voiceDeleting = false
    internal val voiceDeleteRepeat = object : Runnable {
        override fun run() {
            if (!dictating || !voiceDeleting) return
            listener?.onVoiceDelete()
            handler.postDelayed(this, 220)
        }
    }

    internal var voiceTouch = false
    internal var voicePlayTouch = false
    internal var voiceAgainTouch2 = false

    @SuppressLint("ClickableViewAccessibility") // klavesnice ma vlastni virtualni uzly pro TalkBack
    override fun onTouchEvent(e: MotionEvent): Boolean = handleTouch(e)

    internal val accessibility = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
    internal var hoveredIndex = -1

    override fun dispatchHoverEvent(e: MotionEvent): Boolean = handleHover(e)

    private val nodeProvider = buildNodeProvider()

    override fun getAccessibilityNodeProvider(): AccessibilityNodeProvider = nodeProvider

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility != VISIBLE) hideWordOverlay()
    }

    override fun onDetachedFromWindow() {
        hideWordOverlay()
        handler.removeCallbacks(wake)
        cancelTouch()
        // Zadne zbytkove casovace (opakovani mazani, dlouhy stisk) po odpojeni pohledu.
        handler.removeCallbacksAndMessages(null)
        super.onDetachedFromWindow()
    }
}
