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
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeProvider
import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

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

        /** Makro prirazene klavese (null = obycejna znakova klavesa); nastavuje reloadLayout. */
        var macro: RustBridge.Macro? = null

        /** Makro na podrzeni klavesy (klavesa si drzi znak i vzhled; null = zadne); nastavuje reloadLayout. */
        var holdMacro: RustBridge.Macro? = null

        /** Ktery obrazek (index do `faceBitmaps`) je na klavese s makrem na klik; nastavuje reloadLayout. */
        var macroFace = 0
        val isLetter: Boolean get() = kind == KIND_CHAR && code in 'a'.code..'z'.code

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
        /** Dlouhy stisk klavesy s makrem na podrzeni (`Key.holdMacro`). */
        fun onKeyHold(key: Key)
        fun onSwipeWords(words: List<String>)
        fun onGestureAction(action: Int)
        fun onCursorSteps(steps: Int)
        fun onSpaceLongPress()
        /** Po podrzeni mezerniku: vychyleni prstu od mista drzeni v sirkach klavesy (oznacovani textu). */
        fun onSelectMove(offset: Float) {}
        fun onSelectEnd() {}
        /** Pinch zacal: nasleduji prubezne zmeny meritka od vychozi velikosti klavesnice. */
        fun onPinchStart() {}
        /** Prubezne meritko pinche (prst dnes / prst na zacatku); vola se pri kazdem pohybu. */
        fun onPinchScale(scale: Float)
        /** Pinch skoncil. */
        fun onPinchEnd() {}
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
    }

    companion object {
        /** Zakladni pismeno pro znaky do 0x17F (diakritika pryc); pocita se jednou pri nacteni tridy. */
        private val BASE_LETTER = IntArray(0x180).also { t ->
            for (i in t.indices) {
                t[i] = java.text.Normalizer.normalize(i.toChar().toString(), java.text.Normalizer.Form.NFD)[0].code
            }
        }

        /** Zakladni pismeno (bez diakritiky, malym) jako kod znaku. */
        internal fun baseCode(ch: Char): Int {
            val c = Character.toLowerCase(ch).code
            return if (c < BASE_LETTER.size) BASE_LETTER[c] else c
        }

        /** Znaky se slovnim popisem pro TalkBack, ve stejnem poradi jako pole key_desc_punct. */
        private const val PUNCT_CHARS = ".,?!:;-_()/@#&+*\"'=%"

        const val KIND_CHAR = 0
        const val KIND_SHIFT = 1
        const val KIND_BACKSPACE = 2
        const val KIND_MODE = 3
        const val KIND_ENTER = 4
        const val KIND_SPACE = 5
        const val KIND_EMOJI = 7

        const val CODE_SYMBOLS = -3
        const val CODE_LETTERS = -4
        const val CODE_SYMBOLS2 = -5

        const val MODE_LETTERS = 0
        const val MODE_SYMBOLS = 1
        const val MODE_SYMBOLS2 = 2

        const val SHIFT_OFF = 0
        const val SHIFT_ONCE = 1
        const val SHIFT_CAPS = 2

        const val ENTER_DEFAULT = 0
        const val ENTER_SEARCH = 1
        const val ENTER_SEND = 2
        const val ENTER_NEXT = 3
        const val ENTER_DONE = 4

        private const val PRESS_ANIM_MS = 80f
        private const val RELEASE_ANIM_MS = 140f
        private const val PREVIEW_IN_MS = 60f
        private const val PREVIEW_OUT_MS = 90f
        /** Za jak dlouho konec ocasu dojede tam, kde byl prst (pri vychozi delce). */
        internal const val TAIL_DELAY_MS = 850f
        const val ONLY_TAIL = 1
        const val ONLY_TRACE = 2
        const val ONLY_WORD = 3
        /** Delka viditelne stopy za prstem (asi 5 klaves) a nejvyssi pocet vzorku, ze kterych se kresli. */
        /** Delka ohnive stopy. */
        internal const val TRAIL_LENGTH_DP = 220f
        /** Cara, carkovana a pixelova stopa jsou o tretinu delsi. */
        internal const val LINE_TRAIL_LENGTH_DP = 293f
        internal const val TRAIL_POINTS = 320
        internal const val MAX_SAMPLES = 2000
        internal const val BURST_POINTS = 56

        internal const val T_NONE = 0
        internal const val T_TAP = 1
        internal const val T_SWIPE = 2
        internal const val T_SPACE = 3
        internal const val T_BACKSPACE = 4
        internal const val T_POPUP = 5
        internal const val T_CONSUMED = 6
        internal const val T_MENU = 7
        internal const val T_VOICE = 8
        /** Natahovaci mazani: klavesa smazani se tahne za prstem. */
        internal const val T_ERASE = 9
        /** Podrzeny mezernik: tah do stran oznacuje text. */
        internal const val T_SELECT = 10
        /** Vejir znaku z okraje horni rady. */
        internal const val T_FAN = 11
        /** Podil vlny gumy: nabihani a vydrz (zbytek je vyblednuti), jako u vyplne po slovu. */
        private const val ERASE_IN = 0.5f
        private const val ERASE_HOLD = 0.67f
        private const val ERASE_ORANGE = 0xFFFF9F1C.toInt()
        private const val ERASE_RED = 0xFFFF2D2D.toInt()
        private const val ERASE_BLUE = 0xFF2D8CFF.toInt()
        /** Barva zamceneho zamku a obrysu zamcene rady v uprave radku. */
        private const val LOCK_ON = 0xFFFFA726.toInt()

        const val KIND_MACRO = 8

        const val MENU_CLIPBOARD = 0
        const val MENU_SETTINGS = 1

        /** Druh nabidky: rychla (drzeni ?123) nebo seznam maker. */
        const val MENU_KIND_QUICK = 0
        const val MENU_KIND_MACRO = 1
        /** Nabidka Zpet po tahu z klavesy smazani nahoru. */
        const val MENU_KIND_UNDO = 2

        const val ICON_NONE = -1
        const val ICON_CLIPBOARD = 1
        const val ICON_GEAR = 2
        const val ICON_BOLT = 3

        private const val NEON_FADE_MS = 1000f
        private const val GLOW_MAX_LETTERS = 48
        // Styl "postupne": pismeno i startuje v i * STEP, plynule se rozsviti za RISE a zustane svitit;
        // po rozsviceni posledniho a prodleve HOLD zhasnou vsechna naraz behem FADE (kratke casy = svizny prubeh).
        private const val BLINK_STEP_MS = 280L
        private const val BLINK_RISE_MS = 520L
        private const val BLINK_HOLD_MS = 400L
        private const val BLINK_FADE_MS = 300L
        const val HINT_MIN = -1f
        const val HINT_MAX = 2f
        // Efekt "glitch": 2-4 zablesky (55 ms svit, 45 ms pauza) dvou obrysu klavesy; nahodne hodnoty se losuji pri klepnuti.
        private const val GLITCH_SLOTS = 8
        private const val GLITCH_MAX_FLASHES = 4
        private const val GLITCH_ON_MS = 55L
        private const val GLITCH_PERIOD_MS = 100L
        private const val GLITCH_MIN_ANGLE = 30f
        private const val GLITCH_ANGLE_SPAN = 147f
        // Posun kopie: nahodne 4-22 % rozmeru klavesy -> kopie vzdy z vetsiny prekryva klavesu.
        private const val GLITCH_MIN_SHIFT = 0.04f
        private const val GLITCH_MAX_SHIFT = 0.22f
        // Efekt "barvy": klavesa drzi barvu 3,0-7,5 s a pak za 1,5 s vybledne; barva znaku po klepnuti drzi 2,5 s a vybledne za 0,4 s.
        private const val PAINT_SLOTS = 48
        private const val PAINT_FLOOD_MS = 420L
        private const val PAINT_MIN_MS = 3000
        private const val PAINT_SPAN_MS = 4500
        private const val PAINT_FADE_MS = 1500f
        private const val TAP_TEXT_MS = 2500L
        private const val TAP_TEXT_FADE_MS = 400f
        private const val PASSED_FADE_MS = 750f
        private const val GHOST_MS = 800L
        private const val GHOST_STEP_MS = 110L
        private const val GHOST_ECHOES = 4
        // Efekt Obvod: obrys o 2 dp tlustsi probehne obvodem od nahodneho bodu (RUN), chvili drzi (HOLD) a zhasne (FADE).
        private const val ORBIT_RUN_MS = 1000L
        private const val ORBIT_HOLD_MS = 200L
        private const val ORBIT_FADE_MS = 350L
        private const val ORBIT_TOTAL_MS = ORBIT_RUN_MS + ORBIT_HOLD_MS + ORBIT_FADE_MS
        private const val PLASMA_MS = 650L
        private const val RING_MS = 450L
        private const val RING_BAD_MS = 800L
        internal const val TRAIL_BURST_MS = 800L
        internal const val TRAIL_BURST_N = 32
        // Efekt Vybuch: pismeno se rozprskne (BURST), chvili neni (GAP) a znovu se narodi (BORN); jiskry leti SPARK_MS.
        private const val POP_BURST_MS = 170L
        private const val POP_GAP_MS = 110L
        private const val POP_BORN_MS = 330L
        // Jiskry vybuchu: kazda ma nahodny smer, rychlost, zpozdeni, dobu letu, zakriveni drahy a velikost (z popSeed).
        private const val POP_SPARK_MAX_DELAY_MS = 90
        private const val POP_SPARK_MIN_LIFE_MS = 260
        private const val POP_SPARK_LIFE_SPAN_MS = 480
        private const val POP_SPARK_END_MS = POP_SPARK_MAX_DELAY_MS + POP_SPARK_MIN_LIFE_MS + POP_SPARK_LIFE_SPAN_MS
        private const val POP_TOTAL_MS = POP_SPARK_END_MS.toLong()
        // Horici cara: okno poslednich bodu stopy, doba dohoreni po zvednuti prstu a prodleva plamenu (zmena nahody).
        internal const val FIRE_POINTS = 140
        internal const val FIRE_OUT_MS = 1150f
        internal const val FIRE_FLICKER_MS = 70L
        internal const val FIRE_HOT = 0xFFFFE070.toInt()
        internal const val FIRE_MID = 0xFFFF7A00.toInt()
        internal const val FIRE_COLD = 0xFFB3200A.toInt()
        // Styl "rez": po dopadu slovo chvili drzi, pak se kazde pismeno rozrizne (30-70 % vysky, nahodny sklon) a poloviny odpadnou.
        private const val CUT_FLY_MS = 420L
        private const val CUT_GAP_MS = 140L
        private const val CUT_BORN_MS = 360L
        private const val CUT_TOTAL_MS = CUT_FLY_MS + CUT_GAP_MS + CUT_BORN_MS
        // Styl "slovo": pismena vzletnou z klaves, slozi slovo, chvili drzi a vybledou.
        private const val FLY_MS = 450L
        // Po slozeni slovo vyskoci na 1.5x a problikne (POP), pomalu se vrati na 100 % (SETTLE), pak zmizi.
        private const val FLY_POP_MS = 130L
        private const val FLY_SETTLE_MS = 650L
        private const val FLY_HOLD_MS = FLY_POP_MS + FLY_SETTLE_MS
        private const val FLY_FADE_MS = 300L
        /** Pohyb klaves pri tahu: druh, vyska jako cast vysky klavesy, zmenseni pri zamacknuti. */
        internal const val MOTION_NONE = 0
        internal const val MOTION_LIFT = 1
        internal const val MOTION_PRESS = 2
        internal const val MOTION_WAVE = 3
        internal const val MOTION_DOMINO = 4
        private const val LIFT_PART = 0.3f
        private const val PRESS_PART = 0.08f
        private const val PRESS_SHRINK = 0.18f
        private const val WAVE_PART = 0.38f
        private const val WAVE_REACH = 2.2f
        private const val DOMINO_PART = 0.35f
        private const val DOMINO_STEP_MS = 80L
        private const val DOMINO_MAX = 32
        private const val FLY_POP_SCALE = 1.5f
        private const val FLY_FLASH = 0xFFFFE600.toInt()
        private const val FLY_FLASH_ALT = 0xFFFF2D55.toInt()
        private const val FILL_IN_MS = 450L
        private const val FILL_HOLD_MS = 150L
        private const val FILL_OUT_MS = 300L
        internal const val DEMO_POPUP_MS = 700L
        internal const val DEMO_FONT_MS = 1800L
        internal const val DEMO_TRAIL_POINTS = 36
        internal const val DEMO_SWIPE_MS = 1600L
        /** Jak dlouho banner "slovo ulozeno" projizdi pres mezernik. */
        private const val SAVED_BANNER_MS = 5200L
        private const val SENSITIVE_MS = 5200L
        internal const val DEMO_SWIPE_STEPS = 32
        internal const val DEMO_ALTS_MS = 900L
        internal const val DEMO_PRESS_STEP_MS = 230L
        internal const val SPOT_MAX = 64
        /** Doba, za kterou se svisla nabidka roztahne. */
        internal const val STACK_MS = 140f
        internal const val SPOT_MS = 1100L
        const val SPOT_FILL = 0
        const val SPOT_OUTLINE = 1
        const val SPOT_LINE = 2
        const val SPOT_SHADOW = 3
        const val SPOT_BG = 4
        /** Blikaji jen svisle strany klaves. */
        const val SPOT_SIDES = 5
        /** Blikaji samotne znaky. */
        const val SPOT_TEXT = 6
        /** Blikaji jen male napovedy na klavesach vybranych `spotPick`. */
        const val SPOT_HINT = 7
        /** Blikaji vodorovne strany klaves (horni a dolni hrana). */
        const val SPOT_SIDES_X = 8
        /** Blikaji jen rohy klaves: zaobleny roh a 10 % hrany od nej. */
        const val SPOT_CORNERS = 9
        /** Blikaji prazdna mista mezi klavesami v rade. */
        const val SPOT_GAPS = 10
        /** Blikaji prazdna mista (linky) mezi radami. */
        const val SPOT_ROWGAPS = 11
        internal const val BURST_MS = 450L
        private const val LABEL_BASE_DP = 19f
        private const val HINT_BASE_DP = 8.7f
        private const val ENTER_SPIN_MS = 520L
        internal const val WHITE = 0xFFFFFFFF.toInt()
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
    /** Ukazka nekolika klaves: nactou se jen klavesy s temito znaky (prazdne = cela klavesnice). */
    var soloKeys = ""
    /** Ukazka ve Swipe: kresli se jen tato cast tahu (ONLY_*; 0 = vsechno). */
    var sampleOnly = 0
    /** Kde v ukazce pristane slovo stylu Text (v souradnicich klavesnice); zaporne = obvykle misto. */
    var flyLandY = -1f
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

    /** O kolik px nahore se klavesy prekryvaji s listou navrhu (volne misto nad prvni radou patri liste); tam se nic nekresli. */
    var skipTopPx = 0

    /** Zavola se po sestaveni rozlozeni, kdyz se zmeni volne misto nad prvni radou (px). */
    var onTopGap: ((Int) -> Unit)? = null
    private var lastGap = -1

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
    var theme: Theme = Theme.from(RustBridge.settings)
        set(value) {
            field = value
            applyAppearance()
            invalidate()
        }

    // Barvy neonu a zablikani slova: pocitaji se jen pri zmene nastaveni (applyAppearance), ne v onDraw.
    private var neon = Theme.parse(RustBridge.settings.neonColor, 0xFF0080FF.toInt())
    private var neonText = textOn(neon)
    private var glowColor = Theme.parse(RustBridge.settings.glowColor, 0xFF0080FF.toInt())
    private var glowText = textOn(glowColor)

    // Duha v barve pismen po tahu: odstin se pocita bez alokace do `hsv`; `glowHit` = poradi pismene posledniho glowAmount.
    private var glowRainbow = false
    private var glowHit = -1
    private val hsv = FloatArray(3)

    /** Odstin duhy pro f 0..1 (cervena .. fialova), bez alokace. */
    private fun rainbow(f: Float): Int {
        hsv[0] = 280f * f.coerceIn(0f, 1f)
        hsv[1] = 0.85f
        hsv[2] = 1f
        return Color.HSVToColor(hsv)
    }

    private fun textOn(c: Int) = if (Theme.luminance(c) > 0.6f) 0xFF15151A.toInt() else WHITE

    // Barvy bubliny nad klavesou a listy znaku pri podrzeni (pocita applyAppearance, ne onDraw).
    private var popupFill = Theme.autoPopup(theme.key)
    private var popupFg = theme.text
    private var altsFill = Theme.autoPopup(theme.key)
    private var altsFg = theme.text
    private var altsSelFill = theme.accent
    private var altsSelFg = theme.onAccent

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
    private var deleteFillStart = 0L
    private var deleteKey: Key? = null
    private var charOutlineOn = false
    private var digitCharOutlineOn = false
    private var digitCharOutlineCol = 0
    /** Druha barva po stavech: stridani klaves, nebo prechod uvnitr klavesy. */
    private var restNext = false
    private var tapNext = false
    private var swipeGrad = false
    private var doneGrad = false
    private var tapCount = 0
    private var traceKeyShader: Shader? = null
    private var traceOutShader: Shader? = null
    private var traceTextShader: Shader? = null
    private var doneKeyShader: Shader? = null
    private var doneOutShader: Shader? = null
    private var doneTextShader: Shader? = null
    /** Sila stopy a uspesneho slova prave kreslene klavesy. */
    private var keyTraceA = 0f
    private var keyDoneA = 0f
    /** Druh pohybu klaves pri tahu (MOTION_*) a jeho prubeh: nahoru, vydrz, zpet. */
    internal var trailMotion = MOTION_NONE
    private var motionUp = 120L
    private var motionStay = 700L
    private var motionDown = 450L
    /** Domino: projete klavesy v poradi. */
    private val dominoKeys = arrayOfNulls<Key>(DOMINO_MAX)
    private var dominoCount = 0

    // --- uprava vysky radku (nahled v nastaveni): tmava klavesnice bez pismen a u kazde rady sipka, kterou jde tahnout nahoru a dolu
    /** Je zapnuta uprava radku. */
    var rowEditMode = false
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
    private val rowLocked = BooleanArray(5)
    private val effOffsets = FloatArray(5)
    private val rowTops = FloatArray(5)
    private var rowCount = 0
    private var dragRow = -1
    private var dragStartY = 0f
    private var dragStartOffset = 0f
    private val handlePath = Path()
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val lockPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val lockRect = RectF()
    private val dimPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var charOutlineCol = 0
    private var keyWidthDp = 0
    internal var cutEffect = false
    private val fontCache = HashMap<String, Typeface>()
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
    private var enterSlideStart = 0L
    private var enterSlideKey: Key? = null
    private var savedBannerText = ""
    /** Kde v textu banneru je ulozene slovo (zvyrazni se akcentem). */
    private var savedWordFrom = 0
    private var savedWordTo = 0
    private var savedBannerStart = 0L
    private var savedBannerEndedAt = 0L
    /** Hlaska o zkopirovane citlive informaci: zacatek (0 = nic), zare po stranach a oranzovy zamek ve mezerniku. */
    private var sensitiveStart = 0L
    private var sensitiveText = ""
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var glowLeft: LinearGradient? = null
    private var glowRight: LinearGradient? = null
    internal var drawShadow = true
    private var drawHints = true
    internal var drawTrailEnabled = true
    private var showPreview = true
    internal var keyRadius = 10f * density
    internal val shadowOffset = 1.5f * density
    internal var fontScale = 1f
    private var gapDp = 5
    private var rowGapDp = 8
    private var showDivider = true
    private var textPercent = 100
    private var glowFillStyle = false
    internal var glitchEffect = false
    internal var ghostEffect = false
    internal var orbitEffect = false
    internal var plasmaEffect = false
    private var plasma: PlasmaFx? = null
    /** Shadery Neon (zare) a Vybuch (jiskry a kusy); vytvori se jednou, selze-li preklad, efekt se tise nekresli. */
    private var glowFx: GlowFx? = null
    private var popFx: PopFx? = null
    private var orbitFx: OrbitFx? = null
    private var ghostFx: GhostFx? = null
    private var paintFx: PaintFx? = null
    internal var ringFx: RingFx? = null
    internal var burstFx: BurstFx? = null
    private var fillFx: FillFx? = null
    // Rozprsknuti cary: 32 bodu podel cary (v souradnicich ohraniceni), cas zacatku a ohraniceni.
    internal val burstPts = FloatArray(TRAIL_BURST_N * 2)
    internal var burstAt = 0L
    internal var burstL = 0f
    internal var burstT = 0f
    internal var burstSeed = 0f
    internal var popEffect = false
    internal var fireTrail = false
    internal val ghostPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private var glowFlyStyle = false
    // Efekt "barvy": pevna tabulka obarvenych klaves podle `src` (index barvy, cas obarveni, doba drzeni); jen v pameti.
    internal var paintEffect = false
    private val paintCols = IntArray(6)
    // Kolik barev efektu Barvy se strida: 3, nebo 6 (prepinac "dalsi tri barvy").
    private var paintCount = 3
    private val paintSrc = IntArray(PAINT_SLOTS)
    internal val paintIdx = IntArray(PAINT_SLOTS) { -1 }
    private val paintAt = LongArray(PAINT_SLOTS)
    private val paintHold = IntArray(PAINT_SLOTS)
    internal var paintNext = 0
    private var effectSig = ""
    internal var paintUndoSlot = -1
    private var paintUndoSrc = 0
    private var paintUndoIdx = -1
    private var paintUndoAt = 0L
    private var paintUndoHold = 0
    private var paintUndoNext = 0
    // Barva znaku uspesneho slova (animace po tahu) a po klepnuti (0 = automaticky / vypnuto).
    private var passedTextCol = 0
    internal var tapTextCol = 0
    private val wake = Runnable { invalidate() }
    // Barvy cislic, druha barva klaves a pozadi (0 = vypnuto / automaticky); shadery se stavi jen pri zmene.
    private var digitTextCol = 0
    private var digitKeyCol = 0
    private var keyCol2 = 0
    private var bgCol2 = 0
    private var keyRainbow = false
    private var bgRainbow = false
    private var textRainbow = false
    // Druha barva efektu po klepnuti (0 = vypnuto) a prepinac stridani; barva se vybira pri klepnuti, ne v onDraw.
    private var neon2 = 0
    private var neon2Rainbow = false
    // Obrys klaves (0 = bez obrysu / bez zmeny); prechod obrysu se stavi jen pri zmene (updateMetrics).
    private var outlineOn = false
    private var outlineCol = 0
    private var outlineCol2 = 0
    private var outlineRainbow = false
    private var digitOutlineRainbow = false
    internal var outlineTapCol = 0
    private var outlineTapCol2 = 0
    private var tapTextCol2 = 0
    private var specialOutline = false
    private var keyFill = false
    /** Ma prave kreslena klavesa vypln (obecna barva klaves, u cislic i jejich vlastni). */
    private var curFill = false
    private var glowCol2 = 0
    internal var trailCol2 = 0
    // Obrys uspesneho slova (animace po tahu).
    private var outlinePassedCol = 0
    private var traceKeyCol2 = 0
    private var traceOutCol = 0
    private var traceOutCol2 = 0
    private var traceTextCol = 0
    private var traceTextCol2 = 0
    private var passedTextCol2 = 0
    private var outlinePassedCol2 = 0
    private var passCounter = 0
    private var outlineW = 2f * density
    private var outlineShader: LinearGradient? = null
    // Obrys klaves cisel: vlastni barva a druha barva (prechod), stavi se jen pri zmene nastaveni.
    private var digitOutlineCol = 0
    private var digitOutlineCol2 = 0
    private var digitOutlineShader: LinearGradient? = null
    private val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private var keyShader: LinearGradient? = null
    // Druhe barvy cislic (klavesy, znak, obrys): prechod zleva doprava, stavi se jen pri zmene.
    private var digitKeyCol2 = 0
    private var digitTextCol2 = 0
    private var digitKeyShader: LinearGradient? = null
    private var digitTextShader: LinearGradient? = null
    private var tapTextShader: LinearGradient? = null
    private var tapOutShader: LinearGradient? = null
    /** Neon se dvema barvami a volbou "Prechod": prechod pres vyplnenou klavesu. */
    private var neonShader: LinearGradient? = null
    // Styl stopy "otoceni pismen".
    private var glowFlipStyle = false
    private var labelExtra = 0f
    private var digitExtra = 0f
    private var passedKeyCol = 0
    internal var shiftScale = 0.75f
    internal var shiftNeedsFrame = false
    // Zacatek prechodu druhe barvy: 0 shora, 1 zdola, 2 zleva, 3 zprava (pozadi, klavesy, cisla, znaky, obrysy).
    private var bgDir = 0
    private var keyDir = 0
    private var digitKeyDir = 0
    private var textDir = 0
    private var digitTextDir = 0
    private var outlineDir = 0
    private var bgShader: LinearGradient? = null
    // Prekryti stisku / neonu / zare pres prechod klavesy: barva a pruhlednost slozena z kroku `tint`.
    private var gradKey = false
    private var ovA = 0f
    private var ovR = 0f
    private var ovG = 0f
    private var ovB = 0f
    // Barva a velikost napovedy (pocita applyAppearance).
    private var hintColor = 0
    internal var tapHintCol = 0
    private var traceHintCol = 0
    private var doneHintCol = 0
    private var hintScale = 1f
    // Mezery mezi klavesami a velikost znaku (pocita updateMetrics, ne onDraw).
    internal var padX = 2.5f * density
    internal var padY = 4f * density
    private var labelSize = 1f
    // Prvni radek je rada cislic: pod ni se kresli deliciska.
    private var numberRow = false
    // Poloha male napovedy: x 0 = vlevo .. 1 = vpravo, y 0 = nahore .. 1 = dole.
    private var hintX = 1f
    private var hintY = 0f
    private var hintOverride = false
    // Poloha hlavniho znaku na klavese: 0..1, 0,5 = uprostred.
    private var labelX = 0.5f
    internal var labelY = 0.5f
    private var labelOverride = false

    // Rezim nastavovani napovedy: ukazuje napovedy i kdyz jsou vypnute, klavesy bez napovedy ztlumi.
    private var anyHint = false
    private var hintSample: Key? = null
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
        val pb = LABEL_BASE_DP * density // poloha napovedy nezavisi na velikosti znaku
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
    private fun updateHintInfo() {
        anyHint = false
        hintSample = null
        for (k in keys) if (k.hint.isNotEmpty() && k.macro == null && k.holdMacro == null) anyHint = true
        if (hintFocus && !anyHint) hintSample = keys.firstOrNull { it.kind == KIND_CHAR }
    }

    private fun loadKeyFont(name: String, weight: Int): Typeface {
        if (name == "system" || name.isBlank()) return weightFace(weight)
        val file = KeyFonts.file(context.assets, name, weight)
        fontCache[file]?.let { return it }
        return try { Typeface.createFromAsset(context.assets, "fonts/$file").also { fontCache[file] = it } } catch (_: Throwable) { weightFace(weight) }
    }
    /** Banner "slovo X je ulozeno!" - probehne 1x zprava doleva uvnitr mezerniku. */
    fun showSavedWord(word: String) {
        savedBannerText = context.getString(R.string.word_saved_banner, word)
        savedWordFrom = savedBannerText.indexOf(word).coerceAtLeast(0)
        savedWordTo = if (savedBannerText.indexOf(word) >= 0) savedWordFrom + word.length else 0
        savedBannerStart = SystemClock.uptimeMillis()
        invalidate()
    }
    /** Sila barvy otaceneho pismene: pri otaceni zpet plynule mizi do vychozi barvy. */
    private fun flipStrength(k: Key, now: Long): Float {
        val up = abs(k.flipTarget) / 10f * 30L
        val back = now - k.flipAt - up - 250L
        return if (back <= 0f) 1f else (1f - back / up).coerceIn(0f, 1f)
    }

    /** Rotace pismenka po uspesnem tahu (styl "otoceni"): cil 90-180 stupnu na jednu stranu, krok 10 stupnu, vydrz 0,25 s, zpet. */
   private fun flipRotation(k: Key, now: Long): Float {
        if (k.flipAt == 0L) return 0f
        val dt = now - k.flipAt
        if (dt < 0L) return 0f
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

    /** Kod smeru prechodu: 0 shora, 1 zdola, 2 zleva, 3 zprava. */
    private fun gradDirCode(v: String): Int = when (v) {
        "bottom" -> 1
        "left" -> 2
        "right" -> 3
        else -> 0
    }

    /**
     * Prechod vystredeny na nulu (platno se pri kresleni posune na stred klavesy / znaku): prvni barva je tam, odkud
     * prechod zacina (`dir`: 0 shora, 1 zdola, 2 zleva, 3 zprava), `hw` / `hh` jsou pulrozmery.
     */
    private fun gradShader(c1: Int, c2: Int, rainbow: Boolean, dir: Int, hw: Float, hh: Float): LinearGradient {
        val x0 = when (dir) { 2 -> -hw; 3 -> hw; else -> 0f }
        val x1 = when (dir) { 2 -> hw; 3 -> -hw; else -> 0f }
        val y0 = when (dir) { 0 -> -hh; 1 -> hh; else -> 0f }
        val y1 = when (dir) { 0 -> hh; 1 -> -hh; else -> 0f }
        return if (rainbow) LinearGradient(x0, y0, x1, y1, Theme.rainbowFrom(c1), null, Shader.TileMode.CLAMP)
        else LinearGradient(x0, y0, x1, y1, c1, c2, Shader.TileMode.CLAMP)
    }

    /**
     * Tenky obrys znaku v `charBuf` (Waiting): barva obrysu, pruhlednost znaku (mizeni pri animacich) se zachova
     * a gradient znaku obrys neprebarvi. Po kresleni se pismo vrati do puvodniho stavu.
     */
    private fun drawCharOutline(canvas: Canvas, x: Float, y: Float, n: Int, color: Int) {
        val keepAlpha = textPaint.alpha
        val keepColor = textPaint.color
        val keepShader = textPaint.shader
        val keepStyle = textPaint.style
        val keepWidth = textPaint.strokeWidth
        textPaint.shader = null
        textPaint.style = Paint.Style.STROKE
        textPaint.strokeWidth = 1.5f * density
        textPaint.color = color
        textPaint.alpha = (Color.alpha(color) * keepAlpha / 255).coerceIn(0, 255)
        canvas.drawText(charBuf, 0, n, x, y, textPaint)
        textPaint.style = keepStyle
        textPaint.strokeWidth = keepWidth
        textPaint.shader = keepShader
        textPaint.color = keepColor
        textPaint.alpha = keepAlpha
    }

    /** Barva pismene pri otoceni po uspesnem tahu: barva pismen po tahu (a druha barva se s ni strida po pismenech). */
    private fun flipColor(k: Key): Int = when {
        glowRainbow -> rainbow(k.flipMix)
        glowCol2 != 0 && !doneGrad -> if (k.flipIdx % 2 == 0) glowColor else glowCol2
        else -> glowColor
    }

    /**
     * Systemove pismo dane tloustky (100-900): pojmenovane rodiny (thin, light, regular, medium, bold, black); mezi nimi
     * se tlustsi pismo dokresluje tahem (`weightExtra`), takze se meni i na pristrojich s malo tloustkami.
     */
    private fun weightFace(weight: Int): Typeface {
        val family = when {
            weight <= 150 -> "sans-serif-thin"
            weight <= 350 -> "sans-serif-light"
            weight <= 450 -> "sans-serif"
            weight <= 550 -> "sans-serif-medium"
            weight <= 750 -> "sans-serif"
            else -> "sans-serif-black"
        }
        return Typeface.create(family, if (weight in 551..750) Typeface.BOLD else Typeface.NORMAL)
    }

    /** Dokresleni tahem (podil velikosti znaku) pro tloustky nad 500. */
    private fun weightExtra(weight: Int): Float = if (weight <= 500) 0f else (weight - 500) / 400f * 0.05f

    private fun applyAppearance() {
        prepareMenuMasks()
        val s = RustBridge.settings
        animate = s.animations
        drawShadow = s.keyShadow
        drawHints = s.keyHints
        drawTrailEnabled = s.swipeTrail
        trailCol = trailRgb(s.trailColor)
        if (trailCol == 0) trailCol = theme.accent and 0x00FFFFFF
        textCol2 = Theme.parse(s.textColor2, 0)
        textRainbow = s.textColor2 == Theme.RAINBOW
        glowEnabled = s.swipeGlow
        neonEnabled = s.keyGlow
        showPreview = s.keyPopup
        keyRadius = s.keyRadiusDp * density
        gapDp = s.keyGapDp
        rowGapDp = s.rowGapDp
        showDivider = s.numberDivider
        textPercent = s.keyTextPercent
        glowFillStyle = s.glowStyle == "paint"
        glowFlyStyle = s.glowStyle == "ghost"
        glitchEffect = s.tapEffect == "glitch"
        ghostEffect = s.tapEffect == "ghost"
        cutEffect = s.tapEffect == "cut"
        orbitEffect = s.tapEffect == "orbit"
        // Plazma je shader (Android 13+); na starsim systemu nebo kdyz se shader nepodari prelozit se chova jako Neon.
        plasmaEffect = s.tapEffect == "plasma"
        if (plasmaEffect && plasma == null) plasma = makePlasma()
        if (plasma == null) plasmaEffect = false
        if (glowFx == null) glowFx = try { GlowFx() } catch (_: Throwable) { null }
        if (popFx == null) popFx = try { PopFx() } catch (_: Throwable) { null }
        if (orbitFx == null) orbitFx = try { OrbitFx() } catch (_: Throwable) { null }
        if (ghostFx == null) ghostFx = try { GhostFx() } catch (_: Throwable) { null }
        if (paintFx == null) paintFx = try { PaintFx() } catch (_: Throwable) { null }
        if (ringFx == null) ringFx = try { RingFx() } catch (_: Throwable) { null }
        if (burstFx == null) burstFx = try { BurstFx() } catch (_: Throwable) { null }
        if (fillFx == null) fillFx = try { FillFx() } catch (_: Throwable) { null }
        popEffect = s.tapEffect == "pop"
        glowFlipStyle = s.glowStyle == "flip"
        bgDir = gradDirCode(s.bgGradDir)
        keyDir = gradDirCode(s.keyGradDir)
        digitKeyDir = gradDirCode(s.digitKeyGradDir)
        textDir = gradDirCode(s.textGradDir)
        digitTextDir = gradDirCode(s.digitTextGradDir)
        outlineDir = gradDirCode(s.outlineGradDir)
        charOutlineOn = s.charOutline
        digitCharOutlineOn = s.digitCharOutline
        digitCharOutlineCol = Theme.parse(s.digitCharOutlineColor, 0)
        restNext = s.color2Rest == "next"
        tapNext = s.color2Tap == "next"
        swipeGrad = s.color2Swipe == "grad"
        doneGrad = s.color2Done == "grad"
        applyTrailMotion(s.trailExtra, s.trailLift)
        charOutlineCol = Theme.parse(s.charOutlineColor, 0)
        keyWidthDp = s.keyWidthDp
        dashedTrail = s.trailStyle == "dashed"
        pixelTrail = s.trailStyle == "pixel"
        trailWidthDp = s.trailWidthDp
        wavyTrail = s.trailStyle == "wavy"
        trailLength = s.trailLengthPercent / 100f
        traceOn = s.trailExtra != "off"
        if (sampleOnly != 0) applySampleOnly()
        fireTrail = s.trailStyle == "fire"
        paintEffect = s.tapEffect == "paint" && s.keyGlow
        val sig = s.tapEffect + s.keyGlow
        if (sig != effectSig) {
            effectSig = sig
            java.util.Arrays.fill(paintIdx, -1)
            paintNext = 0
            paintUndoSlot = -1
        }
        // passedTextCol = znak uspesneho slova, ne znak pri pruchodu (ten je traceTextCol).
        passedTextCol = Theme.parse(s.passedTextColor, 0)
        val cf = loadKeyFont(s.keyFont, s.labelWeight)
        labelFace = cf
        digitFace = loadKeyFont(s.keyFont, s.digitWeight)
        // Rodina pisem ma pro tloustku vlastni rezy, nic se nedokresluje.
        val realWeights = KeyFonts.isFamily(context.assets, s.keyFont)
        labelExtra = if (realWeights) 0f else weightExtra(s.labelWeight)
        digitExtra = if (realWeights) 0f else weightExtra(s.digitWeight)
        // Barva stopy je samostatna (barva cary klavesy neobarvuje); prazdna = akcent.
         passedKeyCol = Theme.parse(s.traceKeyColor, 0)
        traceOutCol = Theme.parse(s.traceOutlineColor, 0)
        traceOutCol2 = Theme.parse(s.traceOutlineColor2, 0)
        traceKeyCol2 = Theme.parse(s.traceKeyColor2, 0)
        traceTextCol = Theme.parse(s.traceTextColor, 0)
        traceTextCol2 = Theme.parse(s.traceTextColor2, 0)
        passedTextCol2 = Theme.parse(s.passedTextColor2, 0)
        outlinePassedCol2 = Theme.parse(s.outlinePassedColor2, 0)
        hintFace = cf // napoveda ma stejne pismo jako znaky
        tapTextCol = Theme.parse(s.tapTextColor, 0)
        paintCols[0] = Theme.parse(s.paintColor1, 0xFF0080FF.toInt())
        paintCols[1] = Theme.parse(s.paintColor2, 0xFFFF5100.toInt())
        paintCols[2] = Theme.parse(s.paintColor3, 0xFF6A02E8.toInt())
        paintCols[3] = Theme.parse(s.paintColor4, 0xFF22C55E.toInt())
        paintCols[4] = Theme.parse(s.paintColor5, 0xFFFFD60A.toInt())
        paintCols[5] = Theme.parse(s.paintColor6, 0xFFEC4899.toInt())
        paintCount = if (s.paintMore) 6 else 3
        digitTextCol = Theme.parse(s.digitTextColor, 0)
        digitKeyCol = Theme.parse(s.digitKeyColor, 0)
        digitKeyCol2 = Theme.parse(s.digitKeyColor2, 0)
        digitTextCol2 = Theme.parse(s.digitTextColor2, 0)
        keyCol2 = Theme.parse(s.keyColor2, 0)
        bgCol2 = Theme.parse(s.backgroundColor2, 0)
        keyRainbow = s.keyColor2 == Theme.RAINBOW
        bgRainbow = s.backgroundColor2 == Theme.RAINBOW
        hintScale = s.hintPercent / 100f
        val hc = Theme.parse(s.hintColor, 0)
        hintColor = if (s.hintColor.isEmpty() || hc == 0) theme.hint else hc
        tapHintCol = Theme.parse(s.tapHintColor, 0)
        traceHintCol = Theme.parse(s.traceHintColor, 0)
        doneHintCol = Theme.parse(s.passedHintColor, 0)
        fontScale = resources.configuration.fontScale
        if (!hintOverride) {
            hintX = s.keyHintX
            hintY = s.keyHintY
        }
        if (!labelOverride) {
            labelX = s.keyLabelX
            labelY = s.keyLabelY
        }
        neon = Theme.parse(s.neonColor, 0xFF0080FF.toInt())
        neonText = textOn(neon)
        neon2 = Theme.parse(s.neonColor2, 0)
        neon2Rainbow = s.neonColor2 == Theme.RAINBOW
        outlineCol = Theme.parse(s.outlineColor, 0)
        outlineCol2 = Theme.parse(s.outlineColor2, 0)
        outlineRainbow = s.outlineColor2 == Theme.RAINBOW
        digitOutlineCol = Theme.parse(s.digitOutlineColor, 0)
        digitOutlineCol2 = Theme.parse(s.digitOutlineColor2, 0)
        digitOutlineRainbow = s.digitOutlineColor2 == Theme.RAINBOW
        outlineTapCol = Theme.parse(s.outlineTapColor, 0)
        outlineTapCol2 = Theme.parse(s.outlineTapColor2, 0)
        tapTextCol2 = Theme.parse(s.tapTextColor2, 0)
        specialOutline = s.specialOutline
        keyFill = s.keyFill
        glowCol2 = Theme.parse(s.glowColor2, 0)
        trailCol2 = trailRgb(s.trailColor2)
        outlinePassedCol = Theme.parse(s.outlinePassedColor, 0)
        outlineW = s.outlineWidthDp * density
        fillMissingFirstColors()
         outlineOn = outlineCol != 0 || digitOutlineCol != 0 || outlineTapCol != 0 || outlinePassedCol != 0 || outlinePassedCol2 != 0 || traceOutCol != 0 || traceOutCol2 != 0 || specialOutline
        glowRainbow = s.glowColor == Theme.RAINBOW
        glowColor = if (glowRainbow) Theme.RAINBOW_COLORS[0] else Theme.parse(s.glowColor, 0xFF0080FF.toInt())
        glowText = textOn(glowColor)
        // Prazdna barva = automaticka (podle motivu), jinak vlastni barva s automatickym kontrastem textu.
        val pc = Theme.parse(s.popupColor, 0)
        if (s.popupColor.isEmpty() || pc == 0) {
            popupFill = Theme.autoPopup(theme.key)
            popupFg = textOn(popupFill)
        } else {
            popupFill = pc
            popupFg = textOn(pc)
        }
        val ac = Theme.parse(s.altsColor, 0)
        if (s.altsColor.isEmpty() || ac == 0) {
            altsFill = Theme.autoPopup(theme.key)
            altsFg = textOn(altsFill)
        } else {
            altsFill = ac
            altsFg = textOn(ac)
        }
        // Zvyrazneni vybrane polozky: accent; kdyz je moc blizko barve listy, kontrastni (barva textu listy).
        if (colorDistance(altsFill, theme.accent) < 90f) {
            altsSelFill = altsFg
            altsSelFg = altsFill
        } else {
            altsSelFill = theme.accent
            altsSelFg = theme.onAccent
        }
        updateMetrics()
    }

    /** Vypne casti tahu, ktere ukazka zrovna nepredvadi. */
    private fun applySampleOnly() {
        if (sampleOnly != ONLY_TAIL) drawTrailEnabled = false
        if (sampleOnly != ONLY_TRACE) {
            traceOn = false
            trailMotion = MOTION_NONE
        }
        if (sampleOnly != ONLY_WORD) glowEnabled = false
    }

    /**
     * Druha barva funguje i bez prvni: misto chybejici prvni se doplni nenapadny zaklad (stejne jako u barvy
     * klaves cislic), takze vysledek je jen o neco slabsi.
     */
    private fun fillMissingFirstColors() {
        val soft = Theme.blend(theme.background, theme.text, 0.2f)
        // Obrys cislic drive nez obecny obrys: bez vlastniho si ho bere z obecneho, jen kdyz ten je zadany.
        if (digitOutlineCol == 0 && outlineCol == 0 && (digitOutlineCol2 != 0 || digitOutlineRainbow)) digitOutlineCol = soft
        if (outlineCol == 0 && (outlineCol2 != 0 || outlineRainbow)) outlineCol = soft
        if (outlineTapCol == 0 && outlineTapCol2 != 0) outlineTapCol = soft
        if (traceOutCol == 0 && traceOutCol2 != 0) traceOutCol = soft
        if (outlinePassedCol == 0 && outlinePassedCol2 != 0) outlinePassedCol = soft
        if (tapTextCol == 0 && tapTextCol2 != 0) tapTextCol = theme.text
        if (traceTextCol == 0 && traceTextCol2 != 0) traceTextCol = theme.text
        if (passedTextCol == 0 && passedTextCol2 != 0) passedTextCol = theme.text
        if (passedKeyCol == 0 && traceKeyCol2 != 0) passedKeyCol = Theme.blend(theme.key, theme.accent, 0.55f)
    }

    /** Barva cary jako RGB; 0 = nenastavena. Cista cerna se proto vraci jako 1 (okem stejna). */
    private fun trailRgb(hex: String): Int {
        val color = Theme.parse(hex, 0)
        if (color == 0) return 0
        return max(1, color and 0x00FFFFFF)
    }

    /** Vzdalenost dvou barev v RGB (0..441). */
    private fun colorDistance(a: Int, b: Int): Float {
        val dr = (Color.red(a) - Color.red(b)).toFloat()
        val dg = (Color.green(a) - Color.green(b)).toFloat()
        val db = (Color.blue(a) - Color.blue(b)).toFloat()
        return sqrt(dr * dr + dg * dg + db * db)
    }

    /**
     * Mezery mezi klavesami a velikost znaku. Vodorovna mezera = key_gap_dp, svisla = row_gap_dp.
     * Velikost znaku (key_text_percent) a napovedy (hint_percent) nezavisi na rozmerech klaves: meni se jen tim jednim nastavenim.
     */
    private fun updateMetrics() {
        padX = gapDp * 0.5f * density
        padY = rowGapDp * 0.5f * density
        if (rowH > 1f) padY = min(padY, rowH * 0.3f)
        val effUnitW = if (keyWidthDp > 0) min(keyWidthDp * density, unitW) else unitW
        labelSize = LABEL_BASE_DP * density * textPercent / 100f
        // Prechod klavesy je vystredeny na stred klavesy (onDraw posune platno), pozadi pokryva cely pohled.
        // Prechody jsou vystredene na nulu; kresleni posune platno na stred klavesy (zadna matice, zadny novy shader pri kresleni).
        val kw = max(1f, effUnitW - 2f * padX) / 2f
        val kh = max(1f, rowH - 2f * padY) / 2f
        val tw = max(1f, labelSize * 0.45f)
        val th = max(1f, labelSize * 0.4f)
        keyShader = when {
            keyRainbow -> gradShader(theme.key, 0, true, keyDir, kw, kh)
            keyCol2 != 0 && !restNext -> gradShader(theme.key, keyCol2, false, keyDir, kw, kh)
            else -> null
        }
        outlineShader = when {
            outlineCol == 0 -> null
            outlineRainbow -> gradShader(outlineCol, 0, true, outlineDir, kw, kh)
            outlineCol2 != 0 && !restNext -> gradShader(outlineCol, outlineCol2, false, outlineDir, kw, kh)
            else -> null
        }
        val digitOutBase = if (digitOutlineCol != 0) digitOutlineCol else outlineCol
        digitOutlineShader = when {
            digitOutBase == 0 -> null
            digitOutlineRainbow -> gradShader(digitOutBase, 0, true, outlineDir, kw, kh)
            digitOutlineCol2 != 0 && !restNext -> gradShader(digitOutBase, digitOutlineCol2, false, outlineDir, kw, kh)
            else -> null
        }
        textShader = when {
            labelSize <= 0f -> null
            textRainbow -> gradShader(theme.text, 0, true, textDir, tw, th)
            textCol2 != 0 && !restNext -> gradShader(theme.text, textCol2, false, textDir, tw, th)
            else -> null
        }
        digitKeyShader = if (digitKeyCol2 != 0 && !restNext) gradShader(if (digitKeyCol != 0) digitKeyCol else theme.key, digitKeyCol2, false, digitKeyDir, kw, kh) else null
        digitTextShader = if (digitTextCol2 != 0 && !restNext && labelSize > 0f) gradShader(if (digitTextCol != 0) digitTextCol else theme.text, digitTextCol2, false, digitTextDir, tw, th) else null
        // Druhe barvy po klepnuti a neonu: prechod uvnitr jedne klavesy (shora dolu).
        tapTextShader = if (tapTextCol2 != 0 && !tapNext && labelSize > 0f) gradShader(if (tapTextCol != 0) tapTextCol else theme.text, tapTextCol2, false, 0, tw, th) else null
        tapOutShader = if (outlineTapCol2 != 0 && !tapNext) gradShader(if (outlineTapCol != 0) outlineTapCol else theme.accent, outlineTapCol2, false, 0, kw, kh) else null
        val plainNeon = !(paintEffect || glitchEffect || ghostEffect || orbitEffect || popEffect || plasmaEffect || cutEffect)
        neonShader = if (plainNeon && neon2 != 0 && !neon2Rainbow && !tapNext) gradShader(neon, neon2, false, 0, kw, kh) else null
        // Prechod pri tahu a po uspesnem tahu: jen kdyz jsou zadane obe barvy daneho prvku.
        traceKeyShader = if (swipeGrad && passedKeyCol != 0 && traceKeyCol2 != 0) gradShader(passedKeyCol, traceKeyCol2, false, keyDir, kw, kh) else null
        traceOutShader = if (swipeGrad && traceOutCol != 0 && traceOutCol2 != 0) gradShader(traceOutCol, traceOutCol2, false, outlineDir, kw, kh) else null
        traceTextShader = if (swipeGrad && traceTextCol != 0 && traceTextCol2 != 0 && labelSize > 0f) gradShader(traceTextCol, traceTextCol2, false, textDir, tw, th) else null
        doneKeyShader = if (doneGrad && !glowRainbow && glowCol2 != 0) gradShader(glowColor, glowCol2, false, keyDir, kw, kh) else null
        doneOutShader = if (doneGrad && outlinePassedCol != 0 && outlinePassedCol2 != 0) gradShader(outlinePassedCol, outlinePassedCol2, false, outlineDir, kw, kh) else null
        doneTextShader = if (doneGrad && passedTextCol != 0 && passedTextCol2 != 0 && labelSize > 0f) gradShader(passedTextCol, passedTextCol2, false, textDir, tw, th) else null
        // Prechod uvnitr klavesy jen u obvodu; ostatni efekty druhou barvu strida / losuje (nextNeon).
        val bw = width.toFloat()
        val bh = height.toFloat()
        val bx0 = if (bgDir == 3) bw else 0f
        val bx1 = if (bgDir == 2) bw else if (bgDir == 3) 0f else 0f
        val by0 = if (bgDir == 1) bh else 0f
        val by1 = if (bgDir == 0) bh else if (bgDir == 1) 0f else 0f
        bgShader = when {
            width <= 0 || height <= 0 -> null
            bgRainbow -> LinearGradient(bx0, by0, bx1, by1, Theme.rainbowFrom(theme.background), null, Shader.TileMode.CLAMP)
            bgCol2 != 0 -> LinearGradient(bx0, by0, bx1, by1, theme.background, bgCol2, Shader.TileMode.CLAMP)
            else -> null
        }
    }

    /** Smisi barvu `x` v mire `t` do aktualni barvy klavesy; u prechodu navic sklada prekryti (ovA, ovR..B). */
    /** Smichani dvou barev vcetne pruhlednosti; 0 = pruhledna (prechod z / do "zadneho obrysu"). Bez alokace. */
    private fun mixArgb(a: Int, b: Int, t: Float): Int {
        if (t <= 0f) return a
        if (t >= 1f) return b
        val a0 = if (a == 0) b and 0x00FFFFFF else a
        val u = 1f - t
        return Color.argb(
            (Color.alpha(a0) * u + Color.alpha(b) * t).toInt(),
            (Color.red(a0) * u + Color.red(b) * t).toInt(),
            (Color.green(a0) * u + Color.green(b) * t).toInt(),
            (Color.blue(a0) * u + Color.blue(b) * t).toInt(),
        )
    }

    /** Barva dalsiho klepnuti: duha = nahodny odstin, dve barvy = stridani, jinak barva efektu. */
    internal fun nextNeon(): Int {
        val has2 = neon2 != 0 || neon2Rainbow
        // Obvod: druha barva tvori prechod po obrysu (shader), barva efektu je jedna.
        if (!has2 || orbitEffect || neonShader != null) return neon
        // Glitch losuje barvu pri kazdem zablesku, ostatni efekty se po klepnuti stridaji.
        val second = if (glitchEffect) random.nextBoolean() else { neonToggle = !neonToggle; neonToggle }
        if (!second) return neon
        return if (neon2Rainbow) rainbow(random.nextFloat()) else neon2
    }

    private var neonToggle = false

    /** Druha barva k `first` (barva efektu <-> druha barva); u duhy nahodny odstin. */
    private fun makePlasma(): PlasmaFx? = try {
        PlasmaFx()
    } catch (_: Throwable) {
        null
    }

    /** Duch: kazda ze ctyr vln dostane nahodne jednu ze dvou barev (bez druhe barvy vsechny barvu efektu). */
    internal fun startGhost(k: Key, at: Long) {
        k.neonCol = neon
        k.ghostCol2 = otherNeon(neon)
        k.ghostMask = if (k.ghostCol2 == neon) 0 else random.nextInt(16)
        k.ghostAt = at
    }

    internal fun otherNeon(first: Int): Int {
        if (neon2 == 0 && !neon2Rainbow) return first
        return if (first == neon) (if (neon2Rainbow) rainbow(random.nextFloat()) else neon2) else neon
    }

    private fun tint(cur: Int, x: Int, t: Float): Int {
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
    internal val quickLabels = listOf(
        context.getString(R.string.clipboard),
        context.getString(R.string.menu_settings),
    )
    internal val quickIcons = intArrayOf(ICON_CLIPBOARD, ICON_GEAR)

    // Ikony schranky a nastaveni v rychle nabidce (podrzeni ?123): obrazky jako alfa masky (barvi se podle stavu polozky),
    // jednou zmensene na velikost ikony; onDraw nealokuje.
    internal var clipMask: Bitmap? = null
    internal var gearMask: Bitmap? = null
    internal val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    private fun prepareMenuMasks() {
        if (clipMask != null && gearMask != null) return
        val size = (48f * density * 0.2f * 2.8f * 1.2f).toInt().coerceAtLeast(16)
        clipMask = clipMask ?: maskOf(R.drawable.ic_bar_schranka, size)
        gearMask = gearMask ?: maskOf(R.drawable.ic_menu_nastaveni, size)
    }

    private fun maskOf(id: Int, size: Int): Bitmap? = try {
        var b = BitmapFactory.decodeResource(resources, id)
        while (b.width / 2 >= size) b = Bitmap.createScaledBitmap(b, b.width / 2, b.height / 2, true)
        if (b.width != size) b = Bitmap.createScaledBitmap(b, size, size, true)
        b.extractAlpha()
    } catch (_: Throwable) {
        null
    }
    internal var menuItems: List<String> = emptyList()
    internal var menuIcons: IntArray = IntArray(0)
    internal var menuKind = MENU_KIND_QUICK
    internal var glowEnabled = true
    internal var neonEnabled = true

    // --- postupne rozsviceni pismen slova po swipe (indexy klaves)
    // --- styl "slovo": pismena leti z klaves nad klavesnici, kde se slozi do slova (vse predpocitano pri glowWord)
    private val flyChars = CharArray(GLOW_MAX_LETTERS)
    private val flyKey = IntArray(GLOW_MAX_LETTERS)
    private val flyFromX = FloatArray(GLOW_MAX_LETTERS)
    private val flyFromY = FloatArray(GLOW_MAX_LETTERS)
    private val flyToX = FloatArray(GLOW_MAX_LETTERS)
    private val flyWidths = FloatArray(GLOW_MAX_LETTERS)
    internal var flyCount = 0
    private var flyStart = 0L
    private var flyStartSize = 0f
    private var flyEndSize = 0f
    private var flyPopScale = FLY_POP_SCALE
    private var flyFlash = FLY_FLASH
    private val flyFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val flyOutline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
    }
    private val glowSeq = IntArray(GLOW_MAX_LETTERS)
    internal var glowCount = 0
    // Styl "vybarveni": vsechny klavesy slova naraz, strana vybarveni (GLOW_SIDE_*) se losuje pro kazdou
    // klavesu; -1 = klavesa neni ve slove. Pole se alokuje pri nacteni rozlozeni, ne za behu.
    private var glowFill = false
    private var glowSide = IntArray(0)
    internal val random = java.util.Random()
    internal val demoToken = Any()
    private var glowStart = 0L

    // --- efekt "glitch": pevny zasobnik klepnuti (klavesa, cas, pocet zablesku, nahodne hodnoty), bez alokace za behu
    private val glitchKeys = arrayOfNulls<Key>(GLITCH_SLOTS)
    private val glitchAt = LongArray(GLITCH_SLOTS)
    private val glitchCount = IntArray(GLITCH_SLOTS)
    private val glitchInv = IntArray(GLITCH_SLOTS)
    private val glitchAngle = FloatArray(GLITCH_SLOTS * GLITCH_MAX_FLASHES)
    private val glitchDx = FloatArray(GLITCH_SLOTS * GLITCH_MAX_FLASHES)
    private val glitchDy = FloatArray(GLITCH_SLOTS * GLITCH_MAX_FLASHES)
    private val glitchCol = IntArray(GLITCH_SLOTS * GLITCH_MAX_FLASHES)

    internal fun startGlitch(k: Key, at: Long) {
        var slot = -1
        var oldest = 0
        for (i in 0 until GLITCH_SLOTS) {
            if (glitchKeys[i] == null) {
                slot = i
                break
            }
            if (glitchAt[i] < glitchAt[oldest]) oldest = i
        }
        if (slot < 0) slot = oldest
        glitchKeys[slot] = k
        glitchAt[slot] = at
        glitchCount[slot] = 2 + random.nextInt(3)
        // Invertovana barva vyplne klavesy (RGB opacne).
        val fillCol = if (k.isDigit && digitKeyCol != 0) digitKeyCol else theme.key
        glitchInv[slot] = 0xFF000000.toInt() or (fillCol.inv() and 0x00FFFFFF)
        for (j in 0 until GLITCH_MAX_FLASHES) {
            val i = slot * GLITCH_MAX_FLASHES + j
            glitchAngle[i] = (GLITCH_MIN_ANGLE + random.nextFloat() * GLITCH_ANGLE_SPAN) * (if (random.nextBoolean()) 1f else -1f)
            // Nahodna velikost posunu (procento rozmeru klavesy) a nahodny smer; losuje se jednou pri klepnuti.
            val m = GLITCH_MIN_SHIFT + random.nextFloat() * (GLITCH_MAX_SHIFT - GLITCH_MIN_SHIFT)
            val dir = random.nextFloat() * 2f * PI.toFloat()
            glitchDx[i] = cos(dir) * m
            glitchDy[i] = sin(dir) * m
            glitchCol[i] = nextNeon()
        }
    }

    internal fun clearGlitch(k: Key? = null) {
        for (i in 0 until GLITCH_SLOTS) if (k == null || glitchKeys[i] === k) glitchKeys[i] = null
    }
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
    internal var menuLeft = 0f
    internal var menuTop = 0f
    internal var menuW = 0f
    internal var menuCell = 0f

    // --- bublina nad klavesou a stopa swipe
    internal var previewKey: Key? = null
    private var previewStartedAt = 0L
    private var previewEndedAt = 0L
    internal var trailCount = 0
    internal var trailEndedAt = 0L
    internal var trailHeld = false // ukazka stopy v nastaveni: stopa nebledne, dokud se nenakresli cela
    internal var trailCol = theme.accent and 0x00FFFFFF
    private var textCol2 = 0
    private var textShader: Shader? = null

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
    private val baseFace: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    private var labelFace: Typeface = baseFace
    private var digitFace: Typeface = baseFace
    private var hintFace: Typeface = baseFace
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
    private val macroBitmap: Bitmap? = try {
        BitmapFactory.decodeResource(resources, R.drawable.maskot)
    } catch (_: Throwable) {
        null
    }
    /** Obrazky na klavese s makrem na klik (trol, chocho, dollo, maskot); dekoduji se jednou (null = nepodarilo se, kresli se znak). */
    private val faceBitmaps: Array<Bitmap?> = arrayOf(R.drawable.trol, R.drawable.chocho, R.drawable.dollo, R.drawable.maskot).map { id ->
        try {
            BitmapFactory.decodeResource(resources, id)
        } catch (_: Throwable) {
            null
        }
    }.toTypedArray()
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    internal val path = Path()
    private val charBuf = CharArray(8)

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
    private var eraseStrength = 0f

    fun showEraseState(look: Int, strength: Float) {
        eraseLook = look
        eraseStrength = strength
        if (touchMode == T_ERASE) invalidate()
    }
    internal var secondId = -1
    internal var secondKey: Key? = null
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

    /** Nacte geometrii klaves z Rustu pro aktualni velikost a rezim. */
    fun reloadLayout() {
        val t0 = Perf.now()
        Perf.count("reloadLayout")
        reloadLayoutInner()
        Perf.end("reloadLayout", t0)
    }

    private fun reloadLayoutInner() {
        applyAppearance()
        RustBridge.settings.json.optJSONArray("row_locks").let { a -> for (i in 0 until 5) rowLocked[i] = a?.optBoolean(i, false) ?: false }
        if (width <= 0 || height <= 0) return
        cancelTouch()
        previewKey = null
        trailCount = 0
        glowCount = 0
        flyCount = 0
        clearGlitch()
        popupKey = null
        altsDemo = false
        handler.removeCallbacksAndMessages(demoToken)
        closeMenu()
        val parsed = ArrayList<Key>(48)
        numberRow = false
        try {
            // Zkusebni rezim nahledu registruje geometrii pro swipe (preview = false -> Rust si ji zapamatuje).
            val root = JSONObject(RustBridge.layout(width, height, mode, preview && !previewTouch, if (rowEditMode) editOffsets else null))
            numberRow = root.optBoolean("number_row", false)
            root.optJSONArray("row_offsets")?.let { a ->
                // Bez rady cislic vraci Rust jen 4 posuny: paty slot si drzi svou hodnotu.
                val kept = (if (rowEditMode) editOffsets else null) ?: RustBridge.settings.rowOffsets
                for (i in 0 until 5) effOffsets[i] = if (i < a.length()) a.optDouble(i, 0.0).toFloat() else kept.getOrElse(i) { 0f }
            }
            val arr = root.getJSONArray("keys")
            val rows = max(1, root.optInt("rows", 5))
            unitW = width / 10f
            rowH = height / rows.toFloat()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                parsed.add(
                    Key(
                        o.getDouble("x").toFloat(), o.getDouble("y").toFloat(),
                        o.getDouble("w").toFloat(), o.getDouble("h").toFloat(),
                        o.getDouble("vx").toFloat(), o.getDouble("vw").toFloat(),
                        o.getInt("code"), o.getInt("kind"),
                        o.getString("label"), o.getString("alts"), o.getString("desc"),
                        o.optInt("src", o.getInt("code")),
                    )
                )
            }
        } catch (_: Throwable) {
            // Jadro neni k dispozici: klavesnice zustane prazdna, ale nespadne.
        }
        val adjusted = if (keyWidthDp > 0 && parsed.isNotEmpty()) {
            val unit = width / 10f; val fixed = min(keyWidthDp * density, unit)
            parsed.map { k -> val units = if (unit > 0f) k.vw / unit else 1f; val newVw = fixed * units.coerceIn(1f, 5f); val centre = k.vx + k.vw / 2f; val newVx = (centre - newVw / 2f).coerceIn(k.x, maxOf(k.x, k.x + k.w - newVw)); Key(k.x, k.y, k.w, k.h, newVx, newVw, k.code, k.kind, k.label, k.alts, k.desc, k.src) }
        } else parsed
        keys = if (soloKeys.isNotEmpty()) adjusted.filter { it.kind == KIND_CHAR && soloKeys.indexOf(it.src.toChar()) >= 0 } else adjusted
        // Horni okraje radku (od nejvyssiho) pro ovladaci sipky upravy radku.
        rowCount = 0
        for (k in adjusted) {
            var known = false
            for (i in 0 until rowCount) if (abs(rowTops[i] - k.y) < 1f) known = true
            if (!known && rowCount < 5) rowTops[rowCount++] = k.y
        }
        java.util.Arrays.sort(rowTops, 0, rowCount)
        val gap = if (rowCount > 0) max(0f, rowTops[0]).toInt() else 0
        if (gap != lastGap) {
            lastGap = gap
            onTopGap?.let { cb -> post { cb(gap) } }
        }
        resolveMacros()
        var inRow = 0
        var rowY = -1f
        for (k in keys) {
            if (k.y != rowY) {
                rowY = k.y
                inRow = 0
            }
            k.odd = inRow % 2 == 1
            inRow++
        }
        if (glowSide.size != parsed.size) glowSide = IntArray(parsed.size) { -1 }
        updateMetrics()
        updateHintInfo()
        invalidate()
    }

    /**
     * Prida klavesam makra z `key_macros` (klik, s obrazkem makra z `macro_faces`) a `key_macros_hold` (podrzeni);
     * makro, ktere uz neexistuje, klavesu nechava obycejnou.
     * Vola se jen pri nacteni rozlozeni (to bezi pri kazde zmene nastaveni i pri zobrazeni klavesnice), ne pri
     * kresleni ani klepnuti.
     */
    private fun resolveMacros() {
        val s = RustBridge.settings
        val map = s.keyMacros
        val hold = s.keyMacrosHold
        if (map.size() == 0 && hold.size() == 0) {
            for (k in keys) {
                k.macro = null
                k.holdMacro = null
                k.macroFace = 0
            }
        } else {
            val list = RustBridge.macros()
            val faces = s.macroFaces
            for (k in keys) {
                val id = if (k.kind == KIND_CHAR) map.get(k.src, 0) else 0
                val holdId = if (k.kind == KIND_CHAR) hold.get(k.src, 0) else 0
                k.macro = if (id > 0) list.firstOrNull { it.id == id.toLong() } else null
                k.holdMacro = if (holdId > 0) list.firstOrNull { it.id == holdId.toLong() } else null
                // Obrazek patri makru (zvoleny pri jeho tvorbe), na klik i na podrzeni.
                val shown = k.macro ?: k.holdMacro
                k.macroFace = if (shown == null) 0 else faces.get(shown.id.toInt(), 0).coerceIn(0, faceBitmaps.size - 1)
            }
        }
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
        reloadLayout()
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

    private fun pressAmount(k: Key, now: Long): Float {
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
        if (touchMode == T_ERASE) drawErase(canvas)
        if (rowEditMode) drawRowEdit(canvas)
        Perf.end("onDraw", t0)
    }

    private val erasePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val eraseRect = RectF()
    private var eraseFx: FillFx? = null
    private var erasePhase = 0f
    private var eraseFrameAt = 0L

    /** Pripravi shader gumy na zacatku gesta (ne pri kresleni). */
    internal fun prepareErase() {
        if (eraseFx == null) eraseFx = try { FillFx() } catch (_: Throwable) { null }
        erasePhase = 0f
        eraseFrameAt = SystemClock.uptimeMillis()
    }

    /** Natazena klavesa smazani nad pismeny: vnejsi okraj zustava, vnitrni vede prst o 5 dp. Kresli se jen behem gesta. */
    private fun drawErase(canvas: Canvas) {
        val k = eraseKey ?: return
        val lead = 5f * density
        val l = k.vx + padX
        val r = k.vx + k.vw - padX
        eraseRect.set(
            if (eraseInwardLeft) max(0f, min(l, eraseX - lead)) else l,
            k.y + padY,
            if (eraseInwardLeft) r else min(width.toFloat(), max(r, eraseX + lead)),
            k.y + k.h - padY,
        )
        erasePaint.style = Paint.Style.FILL
        erasePaint.color = theme.keySpecial or 0xFF000000.toInt()
        canvas.drawRoundRect(eraseRect, keyRadius, keyRadius, erasePaint)
        // Vlny vyplne jako po uspesnem slovu: tempo i barva sleduji rychlost mazani, pri navratu opacny smer.
        val q = eraseStrength.coerceIn(0f, 1f)
        // Barva sleduje rychlost: akcent, oranzova, cervena; turbo cervena, navrat modra.
        val color = when (eraseLook) {
            LOOK_SLOW -> if (q < 0.5f) Theme.blend(theme.accent, ERASE_ORANGE, q * 2f) else Theme.blend(ERASE_ORANGE, ERASE_RED, q * 2f - 1f)
            LOOK_FAST -> ERASE_RED
            LOOK_BACK -> Theme.blend(theme.accent, ERASE_BLUE, 0.45f + 0.55f * q)
            else -> theme.accent or 0xFF000000.toInt()
        }
        val strength = when (eraseLook) {
            LOOK_NONE -> 0.35f
            LOOK_FAST -> 1f
            else -> 0.45f + 0.55f * q
        }
        var progress = 1f
        var fade = 1f
        if (animate) {
            val now = SystemClock.uptimeMillis()
            val period = when (eraseLook) {
                LOOK_SLOW -> 1200f - 350f * q
                LOOK_FAST -> 750f
                LOOK_BACK -> 700f - 200f * q
                else -> 1200f
            }
            // Faze v poctu vln, aby zmena rychlosti neposkocila.
            erasePhase = (erasePhase + (now - eraseFrameAt).coerceIn(0L, 50L) / period) % 1f
            eraseFrameAt = now
            val f = min(1f, erasePhase / ERASE_IN)
            progress = 1f - (1f - f) * (1f - f)
            fade = if (erasePhase < ERASE_HOLD) 1f else 1f - (erasePhase - ERASE_HOLD) / (1f - ERASE_HOLD)
            // Bezi po celou dobu gesta, i kdyz prst stoji.
            postInvalidateOnAnimation()
        }
        // Pri mazani vlna nabiha od klavesy smazani dovnitr, pri navratu opacne.
        val fromRight = eraseInwardLeft != (eraseLook == LOOK_BACK)
        eraseFx?.draw(canvas, eraseRect.left, eraseRect.top, eraseRect.width(), eraseRect.height(), keyRadius, progress,
            (fade * strength).coerceIn(0f, 1f), if (fromRight) 1 else 0, color, Theme.blend(color, WHITE, 0.3f), 2)
        erasePaint.style = Paint.Style.STROKE
        erasePaint.strokeWidth = max(outlineW, 1.5f * density)
        erasePaint.color = color
        canvas.drawRoundRect(eraseRect, keyRadius, keyRadius, erasePaint)
        drawIcon(canvas, KIND_BACKSPACE, k.vx + k.vw / 2f, k.y + k.h / 2f, min(k.vw, k.h) * 0.2f, theme.text)
    }

    /** Sirka ovladaci zony se sipkami u leveho okraje. */
    private fun handleZone() = 40f * density

    /**
     * Uprava radku: klavesnice se ztmavi, pismena zmizi (zustanou jen siluety klaves) a u leveho okraje kazde rady je
     * plna sipka doprava; tahem za ni jde cela rada nahoru / dolu.
     */
    private fun drawRowEdit(canvas: Canvas) {
        dimPaint.style = Paint.Style.FILL
        // Volne misto nad prvni radou je ve stejne barve jako pruh lisly navrhu nad nim (lista pak lezi primo nad klavesami).
        val topGap = if (rowCount > 0) max(0f, rowTops[0]) else 0f
        dimPaint.color = 0xFF101012.toInt()
        if (topGap > skipTopPx) canvas.drawRect(0f, skipTopPx.toFloat(), width.toFloat(), topGap, dimPaint)
        dimPaint.color = 0xE6101012.toInt()
        canvas.drawRect(0f, max(topGap, skipTopPx.toFloat()), width.toFloat(), height.toFloat(), dimPaint)
        dimPaint.color = 0xFF3A3A40.toInt()
        for (k in keys) {
            rect.set(k.vx + padX, k.y + padY, k.vx + k.vw - padX, k.y + k.h - padY)
            canvas.drawRoundRect(rect, keyRadius, keyRadius, dimPaint)
        }
        // Zamcene rady: obrys kolem cele rady v barve zamceneho zamku.
        lockPaint.style = Paint.Style.STROKE
        lockPaint.strokeWidth = 2f * density
        lockPaint.color = LOCK_ON
        for (i in 0 until rowCount) {
            if (!rowLocked.getOrElse(rowCount - 1 - i) { false }) continue
            val half = lockPaint.strokeWidth / 2f
            // Pri stlacenych radach obrys konci tam, kde zacina dalsi rada.
            val bottom = if (i + 1 < rowCount) min(rowTops[i] + rowH, rowTops[i + 1]) else rowTops[i] + rowH
            lockRect.set(half, rowTops[i] + half, width - half, bottom - half)
            canvas.drawRoundRect(lockRect, keyRadius, keyRadius, lockPaint)
        }
        handlePaint.style = Paint.Style.FILL
        for (i in 0 until rowCount) {
            val j = rowCount - 1 - i
            val cy = rowTops[i] + rowH / 2f
            val h = min(rowH * 0.62f, 30f * density)
            val w = h * 1.1f
            val x0 = 6f * density
            val y0 = cy - h / 2f
            // Plna sipka doprava: telo (obdelnik) a hlava (trojuhelnik).
            handlePath.reset()
            handlePath.moveTo(x0, y0 + h * 0.30f)
            handlePath.lineTo(x0 + w * 0.60f, y0 + h * 0.30f)
            handlePath.lineTo(x0 + w * 0.60f, y0)
            handlePath.lineTo(x0 + w, y0 + h * 0.50f)
            handlePath.lineTo(x0 + w * 0.60f, y0 + h)
            handlePath.lineTo(x0 + w * 0.60f, y0 + h * 0.70f)
            handlePath.lineTo(x0, y0 + h * 0.70f)
            handlePath.close()
            handlePaint.color = if (dragRow == j) theme.accent or 0xFF000000.toInt() else if (rowLocked.getOrElse(j) { false }) 0xFF77777E.toInt() else 0xFFF4F4F5.toInt()
            canvas.drawPath(handlePath, handlePaint)
            drawRowLock(canvas, width - lockZone() / 2f, cy, h * 0.62f, rowLocked.getOrElse(j) { false })
        }
    }

    /** Sirka zony se zamky u praveho okraje. */
    private fun lockZone() = 52f * density

    /** Zamek: seda = rada se da posouvat, oranzova = zamcena (zavrena petlice). Bez alokace. */
    private fun drawRowLock(canvas: Canvas, cx: Float, cy: Float, size: Float, locked: Boolean) {
        val color = if (locked) LOCK_ON else 0xFF8A8A92.toInt()
        val bw = size * 0.78f
        val bh = size * 0.56f
        val top = cy - size * 0.02f
        lockPaint.style = Paint.Style.FILL
        lockPaint.color = color
        lockRect.set(cx - bw / 2f, top, cx + bw / 2f, top + bh)
        canvas.drawRoundRect(lockRect, 3f * density, 3f * density, lockPaint)
        lockPaint.style = Paint.Style.STROKE
        lockPaint.strokeWidth = 2f * density
        lockPaint.strokeCap = Paint.Cap.ROUND
        val sw = bw * 0.62f
        // Petlice: zavrena (zamceno) nebo pootevrena na jedne strane (odemceno).
        lockRect.set(cx - sw / 2f, top - size * 0.42f, cx + sw / 2f, top + size * 0.30f)
        if (locked) canvas.drawArc(lockRect, 180f, 180f, false, lockPaint)
        else canvas.drawArc(lockRect, 180f, 150f, false, lockPaint)
        if (locked) {
            canvas.drawLine(cx - sw / 2f, top - size * 0.06f, cx - sw / 2f, top, lockPaint)
            canvas.drawLine(cx + sw / 2f, top - size * 0.06f, cx + sw / 2f, top, lockPaint)
        } else {
            canvas.drawLine(cx - sw / 2f, top - size * 0.06f, cx - sw / 2f, top, lockPaint)
        }
        lockPaint.style = Paint.Style.FILL
    }

    /** Dotyk v rezimu upravy radku: tah za sipku posouva celou radu; posun omezuje Rust (kazda rada ma sve meze). */
    private fun rowEditTouch(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                // Prekryvajici se cast nahore patri liste (pruhu nad klavesami), dotyk se ji preda.
                if (e.y < skipTopPx) return false
                var best = -1
                // Klepnuti na zamek u praveho okraje: zamkne / odemkne radu.
                val onLock = e.x > width - lockZone()
                if (!onLock && e.x > handleZone() + 20f * density) return true
                var bestD = Float.MAX_VALUE
                for (i in 0 until rowCount) {
                    val d = abs(e.y - (rowTops[i] + rowH / 2f))
                    if (d < bestD && d <= rowH * 0.6f) {
                        bestD = d
                        best = rowCount - 1 - i
                    }
                }
                if (best >= 0 && onLock) {
                    // Zamyka se poloha, ktera je videt (ne ta, o kterou se predtim tahlo).
                    editOffsets = effOffsets.copyOf()
                    onRowEdited?.invoke(effOffsets.copyOf())
                    val on = !rowLocked[best]
                    rowLocked[best] = on
                    onRowLock?.invoke(best, on)
                    invalidate()
                } else if (best >= 0 && rowLocked[best]) {
                    // Zamcena rada se tahem nehybe.
                    invalidate()
                } else if (best >= 0) {
                    // Kazdy tah zacina od poloh, ktere jsou videt.
                    editOffsets = effOffsets.copyOf()
                    dragRow = best
                    dragStartY = e.y
                    dragStartOffset = effOffsets[best]
                    parent?.requestDisallowInterceptTouchEvent(true)
                    invalidate()
                }
            }
            MotionEvent.ACTION_MOVE -> if (dragRow >= 0 && rowH > 0f) {
                val o = editOffsets ?: effOffsets.copyOf()
                val want = dragStartOffset + (e.y - dragStartY) / rowH
               if (abs(want - o[dragRow]) > 0.002f) {
                    o[dragRow] = want
                    editOffsets = o
                    reloadLayout()
                    onRowEdited?.invoke(effOffsets.copyOf())
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragRow = -1
                invalidate()
            }
        }
        return true
    }

    // Stav prave kresleneho snimku (jen pro drawKeys a jeho casti).
    private var frameAnimating = false
    private var frameWake = Long.MAX_VALUE
    private var framePaintLive = false
    private var frameFlyLabel = 1f
    private var frameFillProgress = 0f
    private var frameFillAlpha = 0f
    private var frameGlowActive = false
    private var frameSpotOn = false
    private var frameSpotDims = false
    private var frameShadowMul = 1f
    private var frameShadowSpot = 0f

    /** Svisla poloha delici cary mezi radou cislic a pismeny (stejna pro kresleni i pro blikani ukazky). */
    internal fun dividerY(): Float {
        val shift = (labelY - 0.5f) * 2f * max(0f, (rowH - 2f * padY) / 2f - labelSize * 0.36f - 2f * density)
        return (rowTops[0] + rowTops[1] + rowH) / 2f + shift
    }

    private fun drawKeys(canvas: Canvas) {
        drawBackdrop(canvas)
        drawSensitiveGlow(canvas, SystemClock.uptimeMillis())
        val now = SystemClock.uptimeMillis()
        frameAnimating = false
        frameWake = Long.MAX_VALUE
        framePaintLive = false
        if (paintEffect) for (i in 0 until PAINT_SLOTS) if (paintIdx[i] >= 0) framePaintLive = true
        val radius = keyRadius
        val upper = shiftState != SHIFT_OFF && mode == MODE_LETTERS

        if (numberRow && showDivider && rowCount > 1 && soloKeys.isEmpty()) {
            // Delici cara mezi znaky cislic a prvni rady pismen: podle skutecne polohy radku i znaku na klavese.
            val line = dividerY()
            fill.color = theme.divider
            canvas.drawRect(0f, line - 0.5f * density, width.toFloat(), line + 0.5f * density, fill)
        }

        prepareSpot(canvas, now)
        frameGlowActive = false
        if (glowCount > 0) {
            val total = if (glowFill) FILL_IN_MS + FILL_HOLD_MS + FILL_OUT_MS
            else (glowCount - 1) * BLINK_STEP_MS + BLINK_RISE_MS + BLINK_HOLD_MS + BLINK_FADE_MS
            if (now - glowStart >= total) glowCount = 0 else frameGlowActive = true
        }
        if (frameGlowActive) frameAnimating = true
        // Styl "vybarveni": postup a pruhlednost jsou pro vsechny klavesy stejne (zacinaji naraz).
        frameFillProgress = 0f
        frameFillAlpha = 0f
        if (frameGlowActive && glowFill) {
            val t = now - glowStart
            val f = min(1f, t / FILL_IN_MS.toFloat())
            frameFillProgress = 1f - (1f - f) * (1f - f) // zpomalovani
            frameFillAlpha = if (t < FILL_IN_MS + FILL_HOLD_MS) 1f else 1f - (t - FILL_IN_MS - FILL_HOLD_MS) / FILL_OUT_MS.toFloat()
        }

        // Styl "slovo": pismena slova mizi z klaves, po dolozeni slova se vraci.
        frameFlyLabel = 1f
        if (flyCount > 0) {
            val ft = now - flyStart
            val hold = FLY_HOLD_MS
            val fadeMs = FLY_FADE_MS
            if (ft >= FLY_MS + hold + fadeMs) {
                flyCount = 0
            } else {
                frameAnimating = true
                frameFlyLabel = if (ft < FLY_MS + hold) 0f else (ft - FLY_MS - hold) / fadeMs.toFloat()
            }
        }

        drawHalos(canvas, now, radius)

        for (ki in keys.indices) drawKey(canvas, ki, keys[ki], now, radius, upper)

        drawGhosts(canvas, now, radius)
        drawHintPass(canvas, now, radius)
        drawOverlays(canvas, now, radius)
        if (frameAnimating) {
            postInvalidateOnAnimation()
        } else if (frameWake != Long.MAX_VALUE) {
            // Barva drzi bez animace: staci jeden zpozdeny prekres na zacatek vybledani.
            handler.removeCallbacks(wake)
            handler.postDelayed(wake, frameWake + 1L)
        }
    }

    /** Pozadi pod klavesami. */
    private fun drawBackdrop(canvas: Canvas) {
        // Pozadi jen v ramci teto plochy: rodic neorezava (kvuli bublinam), takze drawColor
        // by prekreslil i listu navrhu nad klavesami.
        val bs = bgShader
        if (bs != null) {
            fill.color = WHITE
            fill.shader = bs
            canvas.drawRect(0f, skipTopPx.toFloat(), width.toFloat(), height.toFloat(), fill)
            fill.shader = null
        } else {
            fill.color = theme.background
            canvas.drawRect(0f, skipTopPx.toFloat(), width.toFloat(), height.toFloat(), fill)
        }
    }

    /** Ukazka v nastaveni: priprava ztlumeni, stinu a pozadi. */
    private fun prepareSpot(canvas: Canvas, now: Long) {
        // Ukazka v nastaveni: klavesy mimo vybranou skupinu jsou ztlumene, vybrane blikaji v barve akcentu.
        frameSpotOn = now < spotUntil
        if (!frameSpotOn && spotCount > 0) spotCount = 0
        if (frameSpotOn) frameAnimating = true
        if (frameSpotOn && spotMode == SPOT_GAPS) spotCount = fillGapRects()
        if (frameSpotOn && spotMode == SPOT_ROWGAPS) spotCount = fillRowGapRects()
        if (frameSpotOn && (spotMode == SPOT_FILL || spotMode == SPOT_OUTLINE || spotMode == SPOT_SIDES || spotMode == SPOT_TEXT ||
                spotMode == SPOT_SIDES_X || spotMode == SPOT_CORNERS)) {
            // Pri zmene rozmeru klaves se blikajici obdelniky prepocitaji z aktualnich klaves (zmizela-li klavesa, zustane stara poloha).
            val pk = spotPick
            if (pk != null) {
                val sn = fillSpotRects(pk)
                if (sn > 0) spotCount = sn
            }
        }
        if (frameSpotOn && spotMode == SPOT_LINE) {
            val line = dividerY()
            spotRects[1] = line - 1.5f * density
            spotRects[3] = line + 1.5f * density
        }
        frameSpotDims = frameSpotOn && spotCount > 0 && spotMode != SPOT_SHADOW && spotMode != SPOT_BG &&
            spotMode != SPOT_GAPS && spotMode != SPOT_ROWGAPS
        // Stin: pri ukazce se na chvili zvetsi az na 200 % a zabarvi se akcentem.
        frameShadowMul = 1f
        frameShadowSpot = 0f
        if (frameSpotOn && spotMode == SPOT_SHADOW) {
            frameShadowSpot = spotAlpha(now)
            // Pri ukazce se stin odsune az na 4x dal, aby byl dobre videt.
            frameShadowMul = 1f + 3f * frameShadowSpot
        }
        if (frameSpotOn && spotMode == SPOT_BG) {
            val a = spotAlpha(now)
            fill.color = (theme.accent and 0x00FFFFFF) or ((150f * a).toInt().coerceIn(0, 255) shl 24)
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fill)
        }
    }

    /** Zare kolem klaves pod vsemi klavesami. */
    private fun drawHalos(canvas: Canvas, now: Long, radius: Float) {
        // Neon: zare kolem klaves (shader) se kresli pod vsemi klavesami, aby sousedni klavesy nebyly kryty nerovnomerne.
        val gfx = glowFx
        if (gfx != null) {
            val gpad = 10f * density
            for (gi in keys.indices) {
                val gk = keys[gi]
                if (gk.neonAt == 0L || (gk.kind != KIND_CHAR && gk.kind != KIND_SPACE)) continue
                val ga = neonAmount(gk, now)
                if (ga <= 0f) continue
                val gcx = gk.vx + gk.vw / 2f
                val gcy = gk.y + gk.h / 2f
                val ghw = gk.vw / 2f - padX
                val ghh = gk.h / 2f - padY
                gfx.draw(canvas, gcx - ghw - gpad, gcy - ghh - gpad, 2f * (ghw + gpad), 2f * (ghh + gpad), radius, gpad, ga, if (gk.neonCol != 0) gk.neonCol else neon)
            }
            if (frameGlowActive && !glowFill) {
                // Neon po tahu: zare kolem klaves slova (stejny shader), barvy jako u rozsviceni klaves.
                for (ki in keys.indices) {
                    val gk = keys[ki]
                    if (gk.kind != KIND_CHAR && gk.kind != KIND_SPACE) continue
                    val ga = glowAmount(ki, now)
                    if (ga <= 0f) continue
                    val gcx = gk.vx + gk.vw / 2f
                    val gcy = gk.y + gk.h / 2f
                    val ghw = gk.vw / 2f - padX
                    val ghh = gk.h / 2f - padY
                    val gc = (swipeGlowCol(ga, -1, gcx) and 0x00FFFFFF) or 0xFF000000.toInt()
                    gfx.draw(canvas, gcx - ghw - gpad, gcy - ghh - gpad, 2f * (ghw + gpad), 2f * (ghh + gpad), radius, gpad, ga, gc)
                }
            }
        }
    }

    private fun secondKeyFill(k: Key): Boolean = (keyCol2 != 0 || keyRainbow) && (k.kind == KIND_CHAR || k.kind == KIND_SPACE)

    /** Jedna klavesa se vsemi efekty. */
    private fun drawKey(canvas: Canvas, ki: Int, k: Key, now: Long, radius: Float, upper: Boolean) {
        val p = if (k.changedAt == 0L) 0f else pressAmount(k, now)
        if (animate && k.changedAt != 0L && now - k.changedAt < RELEASE_ANIM_MS) frameAnimating = true
        // Pohyb pri tahu: cela klavesa se kresli posunuta nebo zmensena, na jejim miste zustane stin.
        if (k.liftAt != 0L) updateMotion(k, now) else { k.liftNow = 0f; k.scaleNow = 1f }
        if (k.liftAt != 0L) frameAnimating = true
        val moving = k.liftNow != 0f || k.scaleNow != 1f
        if (moving) {
            fill.color = theme.keyShadow
            rect.set(k.vx + padX, k.y + padY, k.vx + k.vw - padX, k.y + k.h - padY)
            canvas.drawRoundRect(rect, radius, radius, fill)
            canvas.save()
            applyMotion(canvas, k)
        }

        val hintText = if (k === hintSample) "1" else k.hint
        val dimKey = (hintFocus && !(k.kind == KIND_CHAR && hintText.isNotEmpty())) ||
            (frameSpotDims && !inSpot(k.vx + k.vw / 2f, k.y + k.h / 2f))
        val marked = k.kind == KIND_CHAR && k.src == markedSrc
        val accentKey = marked || k.kind == KIND_ENTER || (k.kind == KIND_SHIFT && shiftState == SHIFT_CAPS)
        var paintA = 0f
        var pIdx = -1
        var paintFlood = 1f
        var paintSeed = 0f
        if (framePaintLive && (k.kind == KIND_CHAR || k.kind == KIND_SPACE)) {
            var slot = -1
            for (i in 0 until PAINT_SLOTS) if (paintIdx[i] >= 0 && paintSrc[i] == k.src) {
                slot = i
                break
            }
            if (slot >= 0) {
                val t = now - paintAt[slot]
                val hold = paintHold[slot]
                paintSeed = (paintAt[slot] and 1023L) / 1023f
                if (t < hold) {
                    paintA = 1f
                    pIdx = paintIdx[slot]
                    if (t < PAINT_FLOOD_MS) {
                        paintFlood = t / PAINT_FLOOD_MS.toFloat()
                        frameAnimating = true
                    }
                    frameWake = min(frameWake, hold - t)
                } else {
                    val f = (t - hold) / PAINT_FADE_MS
                    if (f >= 1f) {
                        paintIdx[slot] = -1
                    } else {
                        paintA = 1f - f * f * (3f - 2f * f)
                        pIdx = paintIdx[slot]
                        frameAnimating = true
                    }
                }
            }
        }
        val digitOwn = k.isDigit && (digitKeyCol != 0 || digitKeyCol2 != 0)
        val base = when {
            accentKey -> theme.accent
            digitOwn -> if (restNext && k.odd && digitKeyCol2 != 0) digitKeyCol2 else if (digitKeyCol != 0) digitKeyCol else theme.key
            k.kind == KIND_CHAR || k.kind == KIND_SPACE -> if (restNext && k.odd && keyCol2 != 0 && !keyRainbow) keyCol2 else theme.key
            else -> theme.keySpecial
        }
        val shader = if (digitOwn) digitKeyShader else keyShader
        // Druha barva klaves (i duha) vyplni pismena a mezernik i bez prvni barvy klaves.
        curFill = keyFill || digitOwn || secondKeyFill(k) || k.kind == KIND_ENTER
        gradKey = curFill && shader != null && !accentKey && (k.kind == KIND_CHAR || k.kind == KIND_SPACE)
        // Rez: klavesa se rozpuli, pulky odletí a po prodleve se klavesa narodi znovu (cutS = meritko klavesy).
        var cutT = -1L
        var cutS = 1f
        if (k.cutAt != 0L) {
            cutT = now - k.cutAt
            if (cutT >= CUT_TOTAL_MS) {
                k.cutAt = 0L
                cutT = -1L
            } else {
                frameAnimating = true
                if (cutT < 0L) cutT = -1L else cutS = cutScale(cutT)
            }
        }
        ovA = 0f
        ovR = 0f
        ovG = 0f
        ovB = 0f
        val scale = (1f - 0.04f * p) * cutS
        val cx = k.vx + k.vw / 2f
        val cy = k.y + k.h / 2f
        val hw = (k.vw / 2f - padX) * scale
        val hh = (k.h / 2f - padY) * scale

        if (((drawShadow && curFill) || frameShadowSpot > 0f) && p < 1f) {
            // Plochy "stin" = tmavsi obrys posunuty o 1.5 dp dolu (zadny blur -> zadna cena navic).
            fill.color = if (frameShadowSpot > 0f) Theme.blend(theme.keyShadow, theme.accent, frameShadowSpot) else theme.keyShadow
            rect.set(cx - hw, cy - hh + shadowOffset * frameShadowMul * (1f - p), cx + hw, cy + hh + shadowOffset * frameShadowMul * (1f - p))
            canvas.drawRoundRect(rect, radius, radius, fill)
        }
        var keyColor = base
        if (p > 0f) keyColor = tint(keyColor, if (accentKey) theme.text else theme.keyPressed, if (accentKey) 0.25f * p else p)
        if (k.passed) {
            val pk = passAlt(k, passedKeyCol, traceKeyCol2)
            keyColor = if (pk != 0) tint(keyColor, pk, 1f) else tint(keyColor, theme.accent, 0.55f)
        } else if (k.passedFadeAt != 0L) {
            val pk = passAlt(k, passedKeyCol, traceKeyCol2)
            val pkf = 1f - (now - k.passedFadeAt) / PASSED_FADE_MS
            // Bez vlastni barvy stopy se stejne plynule ztraci vychozi zvyrazneni akcentem.
            if (pkf > 0f) keyColor = if (pk != 0) tint(keyColor, pk, pkf) else tint(keyColor, theme.accent, 0.55f * pkf)
        }
        val glow = if (frameGlowActive && !glowFill) glowAmount(ki, now) else 0f
        val fillSide = if (frameGlowActive && glowFill) glowSide[ki] else -1
        // Duha: v postupnem stylu podle poradi pismene ve slove, ve vybarveni podle vodorovne polohy klavesy.
        val gCol = swipeGlowCol(glow, fillSide, cx)
        val gText = if (glowRainbow || glowCol2 != 0) textOn(gCol) else glowText
        // Uspesne slovo: jak moc je pismeno prave v animaci po tahu (rozsviceni, nebo vybarveni).
        val succAmt = if (glow > 0f) glow else if (fillSide >= 0) (frameFillProgress * frameFillAlpha).coerceIn(0f, 1f) else 0f
        keyTraceA = if (k.passed) 1f else if (k.passedFadeAt != 0L) (1f - (now - k.passedFadeAt) / PASSED_FADE_MS).coerceIn(0f, 1f) else 0f
        keyDoneA = succAmt
        if (glow > 0f) keyColor = tint(keyColor, gCol, glow)
        val neonA = if (k.neonAt != 0L) neonAmount(k, now) else 0f
        val nc = if (k.neonCol != 0) k.neonCol else neon
        if (neonA > 0f) {
            if (k.neonAt > 0L) frameAnimating = true
            keyColor = tint(keyColor, nc, neonA)
        }
        if (dimKey) keyColor = tint(keyColor, theme.background, 0.7f)
        if (!curFill) {
            // Bez vyplne: nakresli se jen vrstva efektu (stisk, stopa, zare), kdyz nejaka je.
            rect.set(cx - hw, cy - hh, cx + hw, cy + hh)
            if (ovA > 0f) {
                fill.color = Color.argb((255f * ovA).toInt().coerceIn(0, 255), ovR.toInt(), ovG.toInt(), ovB.toInt())
                canvas.drawRoundRect(rect, radius, radius, fill)
            }
        } else if (gradKey) {
            // Prechod z barvy klavesy do druhe barvy: platno se posune na stred klavesy, kde je shader vystredeny.
            canvas.save()
            canvas.translate(cx, cy)
            rect.set(-hw, -hh, hw, hh)
            fill.color = WHITE
            fill.alpha = 255
            fill.shader = shader
            canvas.drawRoundRect(rect, radius, radius, fill)
            fill.shader = null
            if (ovA > 0f) {
                fill.color = Color.argb((255f * ovA).toInt().coerceIn(0, 255), ovR.toInt(), ovG.toInt(), ovB.toInt())
                canvas.drawRoundRect(rect, radius, radius, fill)
            }
            canvas.restore()
            rect.set(cx - hw, cy - hh, cx + hw, cy + hh)
        } else {
            fill.color = keyColor
            rect.set(cx - hw, cy - hh, cx + hw, cy + hh)
            canvas.drawRoundRect(rect, radius, radius, fill)
        }
        if (paintA > 0f && !accentKey && pIdx >= 0) {
            // Barvy: vlna barvy se rozleje po klavese (shader), po case vybledne.
            paintFx?.draw(canvas, cx - hw, cy - hh, 2f * hw, 2f * hh, radius, paintFlood, paintA, paintSeed, paintCols[pIdx], paintCols[(pIdx + 1) % paintCount])
        }
        if (fillSide >= 0 && frameFillAlpha > 0f) {
            // Vybarveni (shader): klavesa se zleva / zprava / zdola / shora zaplni barvou z 0 na 100 %, pak vybledne.
            val fillC2 = if (doneGrad && !glowRainbow && glowCol2 != 0) glowCol2 else gCol
            fillFx?.draw(canvas, cx - hw, cy - hh, 2f * hw, 2f * hh, radius, frameFillProgress, frameFillAlpha.coerceIn(0f, 1f), fillSide, (gCol and 0x00FFFFFF) or 0xFF000000.toInt(), (fillC2 and 0x00FFFFFF) or 0xFF000000.toInt(), keyDir)
        }

        if (!dimKey) keyOverlay(canvas, neonShader, neonA, cx, cy, hw, hh, radius)
        keyOverlay(canvas, traceKeyShader, keyTraceA, cx, cy, hw, hh, radius)
        if (fillSide < 0) keyOverlay(canvas, doneKeyShader, keyDoneA, cx, cy, hw, hh, radius)

        // Doznivani barvy po projeti tahem a po klepnuti: spolecne pro znak i obrys (bez alokace).
        var passedFade = 0f
        if (!k.passed && k.passedFadeAt != 0L) {
            val f = (now - k.passedFadeAt) / PASSED_FADE_MS
            if (f >= 1f) {
                k.passedFadeAt = 0L
            } else {
                passedFade = 1f - f
                frameAnimating = true
            }
        }
        var tapF = 0f
        if (k.tapAt != 0L) {
            val t = now - k.tapAt
            if (t < TAP_TEXT_MS) {
                tapF = 1f
                frameWake = min(frameWake, TAP_TEXT_MS - t)
            } else {
                val f = (t - TAP_TEXT_MS) / TAP_TEXT_FADE_MS
                if (f >= 1f) {
                    k.tapAt = 0L
                } else {
                    tapF = 1f - f
                    frameAnimating = true
                }
            }
        }
        k.hintTap = tapF
        k.hintTrace = keyTraceA
        k.hintDone = succAmt
        // Obrys klavesy; vraci barvu obrysu znaku.
        val charOc = drawKeyOutline(canvas, k, cx, cy, hw, hh, radius, tapF, passedFade, succAmt, glow, cutS, dimKey)
        drawKeyEffects(canvas, k, now, cx, cy, hw, hh, radius, tapF, cutS, nc)
        val baseFg = when {
            // Bez vyplne je Enter a Caps Lock poznat podle znaku v barve akcentu.
            accentKey -> if (curFill) theme.onAccent else theme.accent
            k.isDigit && digitTextCol != 0 -> digitTextCol
            else -> theme.text
        }
        var fg = baseFg
        if (restNext && k.odd && !accentKey && k.kind == KIND_CHAR) {
            if (k.isDigit && digitTextCol2 != 0) fg = digitTextCol2 else if (textCol2 != 0 && !textRainbow && !(k.isDigit && digitTextCol != 0)) fg = textCol2
        }
        if (paintA > 0f && !accentKey) fg = Theme.blend(fg, textOn(paintCols[pIdx]), paintA)
        if (k.passed) {
            fg = Theme.blend(fg, theme.onAccent, 0.55f)
            // Znak stopy: vsechny projete klavesy, ne jen ta pod prstem.
            val ttc = passAlt(k, traceTextCol, traceTextCol2)
            if (ttc != 0) fg = ttc
        } else if (passedFade > 0f) {
            // Doznivani znaku stopy po zvednuti prstu, stejne jako u klavesy a obrysu.
            fg = Theme.blend(fg, theme.onAccent, 0.55f * passedFade)
            val ttc = passAlt(k, traceTextCol, traceTextCol2)
            if (ttc != 0) fg = Theme.blend(fg, ttc, passedFade)
        }
        if (glow > 0f) fg = Theme.blend(fg, gText, glow)
        if (fillSide >= 0) fg = Theme.blend(fg, gText,(frameFillProgress * frameFillAlpha).coerceIn(0f, 1f))
        // Znak uspesneho slova: az kdyz je slovo slozene (animace po tahu), ne pri pruchodu prstem.
        if (succAmt > 0f) {
            val stc = succPick(passedTextCol, passedTextCol2, glow, cx)
            if (stc != 0) fg = Theme.blend(fg, stc, succAmt)
        }
        if (neonA > 0f) fg = Theme.blend(fg, if (k.neonCol != 0) textOn(k.neonCol) else neonText, neonA)
        if (k.flipAt != 0L && now >= k.flipAt) fg = Theme.blend(fg, flipColor(k), flipStrength(k, now))
        if (tapF > 0f && tapTextCol != 0) {
            val ttc = if (k.tapTxt != 0) k.tapTxt else tapTextCol
            fg = if (tapF >= 1f) ttc else Theme.blend(fg, ttc, tapF)
        }
        if (frameSpotOn && spotMode == SPOT_TEXT && !dimKey) fg = Theme.blend(fg, theme.accent, spotAlpha(now))
        if (dimKey) fg = Theme.blend(fg, theme.background, 0.7f)
        // Vybuch: pismeno se zvetsi a zmizi, rozprsknou se jiskry, pak se pismeno znovu narodi (s malym presahem).
        var popTime = -1L
        var popS = 1f
        var popA = 1f
        if (k.popAt != 0L) {
            popTime = now - k.popAt
            if (popTime >= POP_TOTAL_MS) {
                k.popAt = 0L
                popTime = -1L
            } else {
                frameAnimating = true
                if (popTime >= POP_BURST_MS + POP_GAP_MS + POP_BORN_MS) {
                    popS = 1f
                    popA = 1f
                } else if (popTime < POP_BURST_MS) {
                    val q = popTime / POP_BURST_MS.toFloat()
                    popS = 1f + 0.45f * q
                    popA = 1f - q
                } else if (popTime < POP_BURST_MS + POP_GAP_MS) {
                    popS = 0f
                    popA = 0f
                } else {
                    val q = (popTime - POP_BURST_MS - POP_GAP_MS) / POP_BORN_MS.toFloat()
                    val x = q - 1f
                    popS = 1f + 2.70158f * x * x * x + 1.70158f * x * x
                    popA = min(1f, q * 2f)
                }
            }
        }
        if (cutT >= 0L && cutS < 1f) {
            // Klavesa je rozrezana nebo se jeste rodi: znak se meni spolu s klavesou.
            popTime = 0L
            popS = cutS
            popA = cutS.coerceIn(0f, 1f)
        }
        if (cutT in 0L until CUT_FLY_MS) {
            drawCutHalves(canvas, k, cx, cy, k.vw / 2f - padX, k.h / 2f - padY, radius, cutT / CUT_FLY_MS.toFloat(), keyColor, fg, upper)
        }
        drawKeyFace(canvas, ki, k, now, cx, cy, hw, hh, dimKey, accentKey, fg, baseFg, tapF, charOc, popTime, popS, popA, upper)
        if (k.popAt != 0L && popTime >= 0L) {
            // Vybuch: jiskry a vetsi kusy vyplne klavesy, jeden pruchod shaderu pres plochu s casticemi.
            val pfx = popFx
            if (pfx != null) {
                val baseCol = if (k.isDigit && digitKeyCol != 0) digitKeyCol else theme.key
                pfx.draw(canvas, cx, cy, popTime.toFloat(), k.popSeed * 1000f, hw, hh, density, radius, nc, baseCol)
            }
        }
        if (moving) canvas.restore()
    }

    /** Prechod druhe barvy pres plochu klavesy (shader je vystredeny na nulu). */
    private fun keyOverlay(canvas: Canvas, shader: Shader?, a: Float, cx: Float, cy: Float, hw: Float, hh: Float, radius: Float) {
        if (shader == null || a <= 0f) return
        canvas.save()
        canvas.translate(cx, cy)
        rect.set(-hw, -hh, hw, hh)
        fill.shader = shader
        fill.color = (WHITE and 0x00FFFFFF) or ((255f * a).toInt().coerceIn(0, 255) shl 24)
        canvas.drawRoundRect(rect, radius, radius, fill)
        fill.shader = null
        canvas.restore()
    }

    /** Prechod druhe barvy po obrysu klavesy. */
    private fun outlineOverlay(canvas: Canvas, shader: Shader?, a: Float, cx: Float, cy: Float, hw: Float, hh: Float, radius: Float) {
        if (shader == null || a <= 0f) return
        val ins = outlineW / 2f
        val r = max(0f, radius - ins)
        canvas.save()
        canvas.translate(cx, cy)
        rect.set(-hw + ins, -hh + ins, hw - ins, hh - ins)
        outlinePaint.strokeWidth = outlineW
        outlinePaint.shader = shader
        outlinePaint.color = (WHITE and 0x00FFFFFF) or ((255f * a).toInt().coerceIn(0, 255) shl 24)
        canvas.drawRoundRect(rect, r, r, outlinePaint)
        outlinePaint.shader = null
        canvas.restore()
    }

    /** Obrys klavesy; vraci barvu obrysu znaku. */
    private fun drawKeyOutline(canvas: Canvas, k: Key, cx: Float, cy: Float, hw: Float, hh: Float, radius: Float, tapF: Float, passedFade: Float, succAmt: Float, glow: Float, cutS: Float, dimKey: Boolean): Int {
        // Barva obrysu znaku (Waiting): stejna jako aktualni obrys klavesy, bez nej barva akcentu.
        var charOc = if (charOutlineCol != 0) charOutlineCol else if (outlineCol != 0) outlineCol else theme.accent
        if (outlineOn) {
            // Obrys: zakladni barva (pripadne prechod), po projeti, po klepnuti, pod prstem (posledni vyhrava).
            val specialKind = k.kind == KIND_SHIFT || k.kind == KIND_MODE || k.kind == KIND_BACKSPACE || k.kind == KIND_EMOJI || k.kind == KIND_MACRO || k.kind == KIND_ENTER
            val special = specialOutline && specialKind
            val noOutline = !specialOutline && specialKind // vypnuty obrys specialnich klaves = zadny obrys (ani obecny)
            val digitOutOwn = k.isDigit && (digitOutlineCol != 0 || digitOutlineCol2 != 0)
            var baseOc = if (k.isDigit && digitOutlineCol != 0) digitOutlineCol else outlineCol
            if (restNext && k.odd && baseOc != 0) {
                if (k.isDigit && digitOutlineCol2 != 0) baseOc = digitOutlineCol2 else if (outlineCol2 != 0 && !outlineRainbow) baseOc = outlineCol2
            }
            var oc = if (special) theme.accent else baseOc
            // Obrys stopy: klavesy oznacene pri pruchodu prstem (po tahu doznivaji).
            val toc = passAlt(k, traceOutCol, traceOutCol2)
            if (k.passed && toc != 0) {
                oc = toc
            } else if (passedFade > 0f && toc != 0) {
                oc = mixArgb(oc, toc, passedFade)
            }
            if (tapF > 0f && outlineTapCol != 0 && tapOutShader == null) oc = mixArgb(oc, if (k.tapOut != 0) k.tapOut else outlineTapCol, tapF)
            // Obrys uspesneho slova: az kdyz je slovo slozene (animace po tahu).
            if (succAmt > 0f) {
                val soc = succPick(outlinePassedCol, outlinePassedCol2, glow, cx)
                if (soc != 0) oc = mixArgb(oc, soc, succAmt)
            }
            // Obrys specialnich klaves je pevne v barve akcentu (zadny efekt ho neprebarvuje).
            if (special) oc = theme.accent
            if (noOutline) oc = 0
            if (oc != 0 && charOutlineCol == 0) charOc = oc
            if (oc != 0 && cutS > 0f) {
                val ins = outlineW / 2f
                val r = max(0f, radius - ins)
                outlinePaint.strokeWidth = outlineW
                val os = if (digitOutOwn) digitOutlineShader else outlineShader
                if (os != null && oc == baseOc && !special && !dimKey) {
                    // Prechod obrysu: shader je vystredeny na nulu, platno se posune na stred klavesy.
                    canvas.save()
                    canvas.translate(cx, cy)
                    rect.set(-hw + ins, -hh + ins, hw - ins, hh - ins)
                    outlinePaint.color = WHITE
                    outlinePaint.shader = os
                    canvas.drawRoundRect(rect, r, r, outlinePaint)
                    outlinePaint.shader = null
                    canvas.restore()
                } else {
                    outlinePaint.color = if (dimKey) mixArgb(oc, theme.background, 0.7f) else oc
                    rect.set(cx - hw + ins, cy - hh + ins, cx + hw - ins, cy + hh - ins)
                    canvas.drawRoundRect(rect, r, r, outlinePaint)
                }
            }
            if (!special && !noOutline && cutS > 0f) {
                outlineOverlay(canvas, traceOutShader, keyTraceA, cx, cy, hw, hh, radius)
                outlineOverlay(canvas, doneOutShader, succAmt, cx, cy, hw, hh, radius)
            }
        }
        return charOc
    }

    /** Efekty pres plochu klavesy (obrys po klepnuti, Obvod, Plazma, vlna, mazani). */
    private fun drawKeyEffects(canvas: Canvas, k: Key, now: Long, cx: Float, cy: Float, hw: Float, hh: Float, radius: Float, tapF: Float, cutS: Float, nc: Int) {
        if (tapF > 0f && tapOutShader != null && cutS > 0f) {
            // Druha barva obrysu po klepnuti: prechod uvnitr jedne klavesy (shora dolu).
            val tIns = outlineW / 2f
            val tr = max(0f, radius - tIns)
            canvas.save()
            canvas.translate(cx, cy)
            rect.set(-hw + tIns, -hh + tIns, hw - tIns, hh - tIns)
            outlinePaint.strokeWidth = outlineW
            outlinePaint.shader = tapOutShader
            outlinePaint.color = (WHITE and 0x00FFFFFF) or ((255f * tapF).toInt().coerceIn(0, 255) shl 24)
            canvas.drawRoundRect(rect, tr, tr, outlinePaint)
            outlinePaint.shader = null
            canvas.restore()
        }

        if (k.orbitAt != 0L) {
            // Obvod: zarici obrys (shader) probehne po cele klavese od nahodneho bodu (0 az 100 %), pak zhasne.
            val ot = now - k.orbitAt
            if (ot >= ORBIT_TOTAL_MS) {
                k.orbitAt = 0L
            } else {
                frameAnimating = true
                val run = min(1f, ot / ORBIT_RUN_MS.toFloat())
                val prog = 1f - (1f - run) * (1f - run)
                val fade = if (ot <= ORBIT_RUN_MS + ORBIT_HOLD_MS) 1f else 1f - (ot - ORBIT_RUN_MS - ORBIT_HOLD_MS) / ORBIT_FADE_MS.toFloat()
                val sw = max(outlineW, density) + 2f * density
                val ofx = orbitFx
                if (ofx != null && ot >= 0L) {
                    val oc2 = if (neon2 != 0 && !neon2Rainbow) neon2 else Theme.blend(nc, WHITE, 0.5f)
                    // Svit zustava uvnitr klavesy.
                    ofx.draw(canvas, cx - hw, cy - hh, 2f * hw, 2f * hh, radius, 0f, sw, fade.coerceIn(0f, 1f), k.orbitStart, prog, nc, oc2)
                }
            }
        }

        if (k.plasmaAt != 0L) {
            // Plazma: shader jen pres tuhle klavesu, pak nic.
            val pt = now - k.plasmaAt
            val fx = plasma
            if (pt >= PLASMA_MS || fx == null) {
                k.plasmaAt = 0L
            } else if (pt >= 0L) {
                frameAnimating = true
                val pc2 = if (neon2 != 0 && !neon2Rainbow) (if (nc == neon) neon2 else neon) else Theme.blend(nc, WHITE, 0.55f)
                fx.draw(canvas, cx - hw, cy - hh, hw * 2f, hh * 2f, radius, pt / PLASMA_MS.toFloat(), k.plasmaX, k.plasmaY, nc, pc2)
            }
        }
        if (k.ringAt != 0L) {
            // Vlna pri prejeti klavesy / pulz pri spatnem tahu (shader), orezano na klavesu.
            val rt = now - k.ringAt
            val rdur = if (k.ringBad) RING_BAD_MS else RING_MS
            if (rt >= rdur) {
                k.ringAt = 0L
            } else if (rt >= 0L) {
                frameAnimating = true
                val rc = if (k.ringBad) 0xFFFF3B30.toInt() else if (trailCol != 0 && !fireTrail) (trailCol and 0x00FFFFFF) or 0xFF000000.toInt() else theme.accent
                ringFx?.draw(canvas, cx - hw, cy - hh, 2f * hw, 2f * hh, radius, rt / rdur.toFloat(), k.ringX * 2f * hw, k.ringY * 2f * hh, if (k.ringBad) 2f else 1f, rc)
            }
        }
        if (deleteFillStart != 0L && deleteKey === k) {
            val dt = now - deleteFillStart
            if (dt >= 700L) { deleteFillStart = 0L; deleteKey = null } else { frameAnimating = true; val fillQ = (dt / 300f).coerceIn(0f, 1f); val h = hh * 2f; fill.color = (0xFFFF3B30.toInt() and 0x00FFFFFF) or ((255f * 0.85f * ((700L - dt) / 300f).coerceIn(0f, 1f)).toInt() shl 24); canvas.save(); canvas.clipRect(cx - hw, cy + hh - h * fillQ, cx + hw, cy + hh); canvas.drawRoundRect(cx - hw, cy - hh, cx + hw, cy + hh,radius, radius, fill); canvas.restore() }
        }
    }

    /** Prechod druhe barvy pres znak v `charBuf` (pres zakladni vykresleni). */
    private fun textOverlay(canvas: Canvas, shader: Shader?, a: Float, x: Float, y: Float, rot: Float, n: Int) {
        if (shader == null || a <= 0f) return
        val dy = -(textPaint.ascent() + textPaint.descent()) / 2f
        canvas.save()
        canvas.translate(x, y)
        if (rot != 0f) canvas.rotate(rot, 0f, dy)
        textPaint.shader = shader
        textPaint.color = (WHITE and 0x00FFFFFF) or ((255f * a).toInt().coerceIn(0, 255) shl 24)
        canvas.drawText(charBuf, 0, n, 0f, dy, textPaint)
        textPaint.shader = null
        canvas.restore()
    }

    /** Znak nebo ikona na klavese. */
    private fun drawKeyFace(canvas: Canvas, ki: Int, k: Key, now: Long, cx: Float, cy: Float, hw: Float, hh: Float, dimKey: Boolean, accentKey: Boolean, fg: Int, baseFg: Int, tapF: Float, charOc: Int, popTime: Long, popS: Float, popA: Float, upper: Boolean) {
        val tapGradA = if (tapF > 0f && tapTextShader != null) tapF else 0f
        val face = if (k.macro != null) faceBitmaps[k.macroFace] else null
        when (k.kind) {
            KIND_CHAR -> if (face != null && (drawHints || hintFocus)) {
                drawMacroImage(canvas, face, cx, cy, hw, hh, dimKey, 0.85f)
            } else {
                textPaint.color = fg
                textPaint.typeface = if (k.isDigit) digitFace else labelFace
                val wExtra = (if (k.isDigit) digitExtra else labelExtra) * labelSize
                if (wExtra > 0f) {
                    textPaint.style = Paint.Style.FILL_AND_STROKE
                    textPaint.strokeWidth = wExtra
                }
                if (flyCount > 0 && frameFlyLabel < 1f && isFlying(ki)) {
                    textPaint.color = (fg and 0x00FFFFFF) or ((255f * frameFlyLabel).toInt().coerceIn(0, 255) shl 24)
                }
                textPaint.textSize = labelSize
                // Prechod barvy znaku jen kdyz zadny docasny efekt nemeni barvu znaku.
                val dts = k.isDigit && digitTextShader != null
                val gShader: Shader? = if (dts) digitTextShader else textShader
                val grad = gShader != null && fg == baseFg && !accentKey && (dts || !(k.isDigit && digitTextCol != 0)) &&
                    !(flyCount > 0 && frameFlyLabel < 1f && isFlying(ki))
                val n = labelChars(k.label, upper)
                // Cislice mohou mit vlastni obrys (i bez obrysu pismen) a vlastni barvu.
                val digitOwnOutline = k.isDigit && digitCharOutlineOn
                val outlined = charOutlineOn || digitOwnOutline
                val outlineColor = if (digitOwnOutline && digitCharOutlineCol != 0) digitCharOutlineCol else charOc
                // Poloha znaku: 0,5 / 0,5 = uprostred; jinak se stred pohybuje tam, kde se znak jeste vejde do klavesy.
                val offX = if (labelX == 0.5f) 0f else (labelX - 0.5f) * 2f * max(0f, hw - labelSize * 0.3f - 2f * density)
                val offY = if (labelY == 0.5f) 0f else (labelY - 0.5f) * 2f * max(0f, hh - labelSize * 0.36f - 2f * density)
                var deleteDx = 0f
                if (deleteFillStart != 0L && deleteKey === k) { val dt = now - deleteFillStart; if (dt > 300L) { val q = ((dt - 300L) / 400f).coerceIn(0f, 1f); val dir = if (cx < width / 2f) 1f else -1f; deleteDx = dir * q * (hw * 2f + 20f * density); textPaint.alpha = ((255f * (1f - q)).toInt()).coerceIn(0, 255) } }
                val passRot = flipRotation(k, now)
                if (k.flipAt != 0L) frameAnimating = true
                if (popTime >= 0L) {
                    canvas.save()
                    canvas.scale(popS, popS, cx + offX, cy + offY)
                    textPaint.alpha = (textPaint.alpha * popA).toInt().coerceIn(0, 255)
                }
                if (grad) {
                    // Shader je vystredeny na nulu: platno se posune na stred znaku.
                    canvas.save()
                    canvas.translate(cx + offX + deleteDx, cy + offY)
                    textPaint.shader = gShader
                    if (passRot != 0f) canvas.rotate(passRot, 0f, -(textPaint.ascent() + textPaint.descent()) / 2f)
                    if (outlined) drawCharOutline(canvas, 0f, -(textPaint.ascent() + textPaint.descent()) / 2f, n, outlineColor)
                    canvas.drawText(charBuf, 0, n, 0f, -(textPaint.ascent() + textPaint.descent()) / 2f, textPaint)
                    if (passRot != 0f) canvas.rotate(-passRot, 0f, -(textPaint.ascent() + textPaint.descent()) / 2f)
                    textPaint.shader = null
                    canvas.restore()
                } else {
                    if (passRot != 0f) canvas.save().also { canvas.rotate(passRot, cx + offX + deleteDx, cy + offY - (textPaint.ascent() + textPaint.descent()) / 2f) }
                    if (outlined) drawCharOutline(canvas, cx + offX + deleteDx, cy + offY - (textPaint.ascent() + textPaint.descent()) / 2f, n, outlineColor)
                    canvas.drawText(charBuf, 0, n, cx + offX + deleteDx, cy + offY - (textPaint.ascent() + textPaint.descent()) / 2f, textPaint)
                    if (passRot != 0f) canvas.restore()
                }
                if (tapGradA > 0f) {
                    // Barva znaku po klepnuti s druhou barvou: prechod uvnitr znaku (shora dolu), pres zakladni vykresleni.
                    canvas.save()
                    canvas.translate(cx + offX + deleteDx, cy + offY)
                    if (passRot != 0f) canvas.rotate(passRot, 0f, -(textPaint.ascent() + textPaint.descent()) / 2f)
                    textPaint.shader = tapTextShader
                    textPaint.color = WHITE
                    textPaint.alpha = (255f * tapGradA * popA).toInt().coerceIn(0, 255)
                    canvas.drawText(charBuf, 0, n, 0f, -(textPaint.ascent() + textPaint.descent()) / 2f, textPaint)
                    textPaint.shader = null
                    canvas.restore()
                }
                val ox = cx + offX + deleteDx
                textOverlay(canvas, traceTextShader, keyTraceA * popA, ox, cy + offY, passRot, n)
                textOverlay(canvas, doneTextShader, keyDoneA * popA, ox, cy + offY, passRot, n)
                if (popTime >= 0L) canvas.restore()
                textPaint.typeface = baseFace
                textPaint.style = Paint.Style.FILL
            }
            KIND_SPACE -> {
                textPaint.color = theme.textDim
                textPaint.textSize = min(rowH * 0.24f, 13f * fontScale * density)
                if (popTime >= 0L) {
                    canvas.save()
                    canvas.scale(popS, popS, cx, cy)
                    textPaint.alpha = (textPaint.alpha * popA).toInt().coerceIn(0, 255)
                }
                // Behem probihajiciho textu (ulozene slovo) je zakladni popisek mezerniku schovany, potom se kratce objevi.
                val bannerOn = savedBannerStart != 0L || sensitiveStart != 0L
                var reveal = 1f
                if (savedBannerEndedAt != 0L) {
                    reveal = ((now - savedBannerEndedAt) / 350f).coerceIn(0f, 1f)
                    if (reveal >= 1f) savedBannerEndedAt = 0L else frameAnimating = true
                }
                if (!bannerOn) {
                    canvas.save()
                    canvas.scale(0.8f + 0.2f * reveal, 0.8f + 0.2f * reveal, cx, cy)
                    textPaint.alpha = (textPaint.alpha * reveal).toInt().coerceIn(0, 255)
                    canvas.drawText(k.label, cx, cy - (textPaint.ascent() + textPaint.descent()) / 2f, textPaint)
                    canvas.restore()
                }
                if (popTime >= 0L) canvas.restore()
            }
            KIND_MODE -> {
                textPaint.color = fg
                textPaint.textSize = min(rowH * 0.27f, unitW * 0.36f)
                canvas.drawText(k.label, cx, cy - (textPaint.ascent() + textPaint.descent()) / 2f, textPaint)
            }
            KIND_MACRO -> if (macroBitmap != null) {
                drawMacroImage(canvas, macroBitmap, cx, cy, hw, hh, dimKey)
            } else {
                drawIcon(canvas, k.kind, cx, cy, min(k.vw, k.h) * 0.2f, fg)
            }
            else -> if (k.kind == KIND_BACKSPACE && deleteFillStart != 0L && deleteKey === k) {
                drawBackspaceBurst(canvas, cx, cy, min(k.vw, k.h) * 0.2f, fg, now - deleteFillStart)
            } else if (k.kind == KIND_ENTER && enterSlideKey === k && enterSlideStart != 0L && now - enterSlideStart < ENTER_SPIN_MS) {
                val sq = (now - enterSlideStart) / ENTER_SPIN_MS.toFloat()
                val ease = sq * sq * (3f - 2f * sq)
                canvas.save()
                canvas.rotate(360f * ease, cx, cy)
                drawIcon(canvas, k.kind, cx, cy, min(k.vw, k.h) * 0.2f, fg)
                canvas.restore()
            } else {
                drawIcon(canvas, k.kind, cx, cy, min(k.vw, k.h) * 0.2f, fg)
            }
        }
    }

    /** Dozvuky Ducha pres uz nakreslene klavesy. */
    private fun drawGhosts(canvas: Canvas, now: Long, radius: Float) {
        // Duch: dozvuky se kresli az po vsech klavesach, aby prosly pres sousedni klavesy na obe strany (doleva i doprava).
        val gfx2 = ghostFx
        if (gfx2 != null) {
            val gpad = 18f * density
            for (gi in keys.indices) {
                val k = keys[gi]
                if (k.ghostAt == 0L) continue
                val gt = now - k.ghostAt
                if (gt >= GHOST_MS + (GHOST_ECHOES - 1) * GHOST_STEP_MS) {
                    k.ghostAt = 0L
                    continue
                }
                frameAnimating = true
                if (gt < 0L) continue
                val gcx = k.vx + k.vw / 2f
                val gcy = k.y + k.h / 2f
                val ghw = k.vw / 2f - padX
                val ghh = k.h / 2f - padY
                val gn = if (k.neonCol != 0) k.neonCol else neon
                val gc2 = if (k.ghostCol2 != 0) k.ghostCol2 else gn
                gfx2.draw(canvas, gcx - ghw - gpad, gcy - ghh - gpad, 2f * (ghw + gpad), 2f * (ghh + gpad), radius, gpad, gt.toFloat(), GHOST_MS.toFloat(), GHOST_STEP_MS.toFloat(), gn, gc2, density, k.ghostMask.toFloat())
            }
        }
    }

    /** Napovedy a obrazky maker ve druhem pruchodu. */
    private fun drawHintPass(canvas: Canvas, now: Long, radius: Float) {
        // Napovedy ve druhem pruchodu: napoveda za okrajem klavesy nesmi zakryt sousedni klavesa kreslena pozdeji.
        if (drawHints || hintFocus) {
            for (ki in keys.indices) {
                val k = keys[ki]
                if (k.kind != KIND_CHAR || k.macro != null || k.holdMacro != null) continue
                val hintText = if (k === hintSample) "1" else k.hint
                if (hintText.isEmpty()) continue
                if (drawCutHint(canvas, k, hintText, now, radius)) continue
                canvas.save()
                applyMotion(canvas, k)
                drawHint(canvas, k, hintText, if (k.changedAt == 0L) 0f else pressAmount(k, now), radius)
                canvas.restore()
            }
        }
        // Makro na podrzeni: obrazek makra na pozici napovedy. Skryje se s napovedami.
        if (drawHints || hintFocus) for (hi in keys.indices) {
            val k = keys[hi]
            if (k.kind != KIND_CHAR || k.macro != null || k.holdMacro == null) continue
            drawHint(canvas, k, "", if (k.changedAt == 0L) 0f else pressAmount(k, now), radius, faceBitmaps[k.macroFace])
        }
    }

    /** Vrstvy nad klavesami: stopa, bublina, nabidka, diktovani. */
    private fun drawOverlays(canvas: Canvas, now: Long, radius: Float) {
        if (frameSpotOn) drawSpot(canvas, now, radius)
        if (drawGlitch(canvas, now)) frameAnimating = true
        if (drawTrail(canvas, now)) frameAnimating = true
        if (drawBurst(canvas, now)) frameAnimating = true
        if (drawPreview(canvas, now)) frameAnimating = true
        drawPopup(canvas)
        drawMenu(canvas)
        drawFan(canvas)
        if (shiftNeedsFrame) {
            frameAnimating = true
            shiftNeedsFrame = false
        }
        if (drawEnterSlide(canvas, now)) frameAnimating = true
        if (drawSavedBanner(canvas, now)) frameAnimating = true
        if (drawSensitiveNotice(canvas, now)) frameAnimating = true
        if (fingerShown) drawFinger(canvas, fingerPaint, fingerX, fingerY, density * fingerScale, theme.accent, fingerHeld, fingerTap)
        drawFly(canvas, now)
        if (drawVoice(canvas)) frameAnimating = true
    }

    /**
     * Rez: napoveda se rozpuli stejne jako klavesa, pulky spadnou a pak je napoveda skryta, dokud se klavesa nenarodi.
     * Vraci true, kdyz napovedu kreslila (nebo ji skryla); false = nakreslit normalne.
     */
    private fun drawCutHint(canvas: Canvas, k: Key, text: String, now: Long, radius: Float): Boolean {
        if (k.cutAt == 0L) return false
        val t = now - k.cutAt
        if (t < 0L || t >= CUT_FLY_MS + CUT_GAP_MS) return false
        if (t >= CUT_FLY_MS) return true
        val q = t / CUT_FLY_MS.toFloat()
        val ease = q * q
        val cx = k.vx + k.vw / 2f
        val cy = k.y + k.h / 2f
        val hw = k.vw / 2f - padX
        val hh = k.h / 2f - padY
        val rad = Math.toRadians(k.cutTilt.toDouble())
        val nx = cos(rad).toFloat()
        val ny = sin(rad).toFloat()
        val reach = hw * 0.9f * q
        val fall = hh * 2.2f * ease
        val big = (hw + hh) * 2f
        for (half in 0..1) {
            val dir = if (half == 0) -1f else 1f
            canvas.save()
            canvas.translate(nx * reach * dir, ny * reach * dir + fall)
            canvas.rotate(dir * 18f * q, cx, cy)
            canvas.rotate(k.cutTilt, cx, cy)
            if (half == 0) canvas.clipRect(cx - big, cy - big, cx, cy + big) else canvas.clipRect(cx, cy - big, cx + big, cy + big)
            canvas.rotate(-k.cutTilt, cx, cy)
            drawHint(canvas, k, text, 0f, radius)
            canvas.restore()
        }
        return true
    }

    private fun drawHint(canvas: Canvas, k: Key, text: String, p: Float, radius: Float, bitmap: Bitmap? = null) {
        val scale = 1f - 0.04f * p
        val cx = k.vx + k.vw / 2f
        val cy = k.y + k.h / 2f
        val hw = (k.vw / 2f - padX) * scale
        val hh = (k.h / 2f - padY) * scale
        val blink = if (frameSpotOn && spotMode == SPOT_HINT && spotPick?.invoke(k) == true) spotAlpha(SystemClock.uptimeMillis()) else 0f
        // Napoveda muze mit vlastni barvu na stope, u uspesneho slova a po klepnuti (v tomto poradi se prekryvaji).
        var color = hintColor
        if (traceHintCol != 0 && k.hintTrace > 0f) color = mixArgb(color, traceHintCol, k.hintTrace)
        if (doneHintCol != 0 && k.hintDone > 0f) color = mixArgb(color, doneHintCol, k.hintDone)
        if (tapHintCol != 0 && k.hintTap > 0f) color = mixArgb(color, tapHintCol, k.hintTap)
        textPaint.color = if (blink > 0f) Theme.blend(color, theme.accent, blink) else color
        textPaint.textSize = HINT_BASE_DP * density * hintScale
        // Zaobleny roh ukroji d = r * (1 - 1/sqrt2); posun dovnitr jen blizko rohu.
        val fx = min(1f, abs(2f * hintX - 1f))
        val fy = min(1f, abs(2f * hintY - 1f))
        val d = min(radius, min(hw, hh)) * 0.2929f * fx * fy
        // Poloha napovedy se nemeni s velikosti znaku (pevny zaklad), znak se zase nehybe podle napovedy.
        val pb = LABEL_BASE_DP * density
        val xL = cx - (hw - pb * 0.34f - d)
        val xR = cx + (hw - pb * 0.34f - d)
        val yT = cy - hh + pb * 0.52f + d
        val yB = cy + hh - pb * 0.22f - d
        val x = (xL + (xR - xL) * hintX).coerceIn(k.vx - padX, k.vx + k.vw + padX)
        val y = (yT + (yB - yT) * hintY).coerceIn(k.y - padY, k.y + k.h + padY)
        if (text.isEmpty() && bitmap != null) {
            // Makro na podrzeni: maly obrazek makra na miste napovedy (hybe se spolu s ni).
            val bh = HINT_BASE_DP * 1.09f * density * hintScale // stejne velke jako znak napovedy
            val bw = bh * bitmap.width / bitmap.height
            val by = y - bh * 0.35f
            rect.set(x - bw / 2f, by - bh / 2f, x + bw / 2f, by + bh / 2f)
            bitmapPaint.alpha = 255
            canvas.drawBitmap(bitmap, null, rect, bitmapPaint)
            return
        }
        textPaint.typeface = hintFace
        canvas.drawText(text, x, y, textPaint)
        textPaint.typeface = labelFace
    }

    private fun isFlying(keyIndex: Int): Boolean {
        for (j in 0 until flyCount) if (flyKey[j] == keyIndex) return true
        return false
    }

    /**
     * Styl "slovo": pismena leti najednou z klaves (ease-out, rostou) na vodorovny stred, do urovne nad
     * horni radou (listy navrhu / radku nahledu; bez presahu nad pohled na horni okraj), kde ve spravnem
     * poradi sklada slovo. To vyskoci na 1.5x a problikne vyraznou barvou, pomalu se vrati a vybledne. Bez alokace.
     */
    private fun drawFly(canvas: Canvas, now: Long) {
        if (flyCount == 0) return
        val t = now - flyStart
        val hold = FLY_HOLD_MS
        val fadeMs = FLY_FADE_MS
        if (t >= FLY_MS + hold + fadeMs) return
        val f = min(1f, t / FLY_MS.toFloat())
        val e = 1f - (1f - f) * (1f - f)
        val fade = if (t < FLY_MS + hold) 1f else 1f - (t - FLY_MS - hold) / fadeMs.toFloat()
        val alpha = (255f * fade).toInt().coerceIn(0, 255)
        // Faze po dopadu: rychle zvetseni + probliknuti, pak pomaly navrat na 100 %.
        var pop = 0f
        if (t > FLY_MS) {
            val pt = t - FLY_MS
            pop = if (pt < FLY_POP_MS) {
                pt / FLY_POP_MS.toFloat()
            } else {
                val r = min(1f, (pt - FLY_POP_MS) / FLY_SETTLE_MS.toFloat())
                (1f - r) * (1f - r)
            }
        }
        val scale = 1f + (flyPopScale - 1f) * pop
        val size = (flyStartSize + (flyEndSize - flyStartSize) * e) * scale
        flyFill.textSize = size
        flyOutline.textSize = size
        flyOutline.strokeWidth = size * 0.14f
        val body = if (pop > 0f) Theme.blend(glowColor, flyFlash, pop) else glowColor
        flyFill.color = (body and 0x00FFFFFF) or (alpha shl 24)
        flyOutline.color = ((alpha * 0.6f).toInt().coerceIn(0, 255) shl 24)
        val landY = if (flyLandY >= 0f) flyLandY else if (overflowTop > 0) -overflowTop / 2f else flyEndSize * 0.75f
        val dy = -(flyFill.ascent() + flyFill.descent()) / 2f
        for (j in 0 until flyCount) {
            val tx = width / 2f + (flyToX[j] - width / 2f) * scale
            val x = flyFromX[j] + (tx - flyFromX[j]) * e
            val y = flyFromY[j] + (landY - flyFromY[j]) * e + dy
            if (glowRainbow) {
                // Duha: kazde pismeno slova jinym odstinem.
                val c = rainbow(if (flyCount > 1) j / (flyCount - 1f) else 0f)
                val b = if (pop > 0f) Theme.blend(c, flyFlash, pop) else c
                flyFill.color = (b and 0x00FFFFFF) or (alpha shl 24)
            } else if (glowCol2 != 0) {
                val c = if (j % 2 == 0) glowColor else glowCol2
                val b = if (pop > 0f) Theme.blend(c, flyFlash, pop) else c
                flyFill.color = (b and 0x00FFFFFF) or (alpha shl 24)
            }
            canvas.drawText(flyChars, j, 1, x, y, flyOutline)
            canvas.drawText(flyChars, j, 1, x, y, flyFill)
        }
    }

    /** Pseudonahodne cislo 0..1 z (zrno, index, sul); bez alokace a bez stavu (stejne zrno = stejne hodnoty). */
    internal fun sparkRand(seed: Int, i: Int, salt: Int): Float {
        var h = seed * 374761393 + i * 668265263 + salt * 2147483647
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return (h and 0xFFFFFF) / 16777216f
    }

    /**
     * Styl "rez" po dopadu slova: kazde pismeno se rozrizne ve 30-70 % vysky (nahodny sklon rezu) a obe poloviny
     * odpadnou od rezu (nahoru/dolu kolmo na rez, k tomu tiaz a nahodne natoceni). `q` = 0..1 postup padani. Bez alokace.
     */
    /** Meritko klavesy po rezu: 0 behem letu pulek a prodlevy, pak se klavesa narodi (s malym presahem). */
    private fun cutScale(t: Long): Float {
        if (t < CUT_FLY_MS + CUT_GAP_MS) return 0f
        val q = ((t - CUT_FLY_MS - CUT_GAP_MS) / CUT_BORN_MS.toFloat()).coerceIn(0f, 1f)
        val x = q - 1f
        return 1f + 2.70158f * x * x * x + 1.70158f * x * x
    }

    /** Dve pulky klavesy (se znakem) se rozletí do stran, padaji a miznou. Bez alokace. */
    private fun drawCutHalves(canvas: Canvas, k: Key, cx: Float, cy: Float, hw: Float, hh: Float, radius: Float, q: Float, color: Int, fg: Int, upper: Boolean) {
        val ease = q * q
        val reach = hw * 0.9f * q
        val fall = hh * 2.2f * ease
        val a = (255f * (1f - ease)).toInt().coerceIn(0, 255)
        val rad = Math.toRadians(k.cutTilt.toDouble())
        val nx = cos(rad).toFloat()
        val ny = sin(rad).toFloat()
        val big = (hw + hh) * 2f
        for (half in 0..1) {
            val dir = if (half == 0) -1f else 1f
            canvas.save()
            canvas.translate(nx * reach * dir, ny * reach * dir + fall)
            canvas.rotate(dir * 18f * q, cx, cy)
            canvas.rotate(k.cutTilt, cx, cy)
            if (half == 0) canvas.clipRect(cx - big, cy - big, cx, cy + big) else canvas.clipRect(cx, cy - big, cx + big, cy + big)
            canvas.rotate(-k.cutTilt, cx, cy)
            // Klavesa bez vyplne: rozpuli se jen znak.
            if (keyFill || secondKeyFill(k) || (k.isDigit && (digitKeyCol != 0 || digitKeyCol2 != 0))) {
                fill.color = (color and 0x00FFFFFF) or (a shl 24)
                rect.set(cx - hw, cy - hh, cx + hw, cy + hh)
                canvas.drawRoundRect(rect, radius, radius, fill)
            }
            if (k.kind == KIND_CHAR) {
                textPaint.color = (fg and 0x00FFFFFF) or (a shl 24)
                textPaint.typeface = labelFace
                textPaint.textSize = labelSize
                val n = labelChars(k.label, upper)
                canvas.drawText(charBuf, 0, n, cx, cy - (textPaint.ascent() + textPaint.descent()) / 2f, textPaint)
                textPaint.typeface = baseFace
            }
            canvas.restore()
        }
    }

    /** Pripravi let pismen slova (pozice klaves, sirky pismen, cilove x); vola glowWord. */
    private fun startFly(word: String) {
        var n = 0
        for (ch in word) {
            if (n >= GLOW_MAX_LETTERS) break
            if (!ch.isWhitespace()) flyChars[n++] = ch
        }
        if (n == 0) return
        flyStartSize = labelSize
        var endSize = labelSize * 1.6f
        flyFill.textSize = endSize
        flyFill.getTextWidths(flyChars, 0, n, flyWidths)
        var total = 0f
        for (j in 0 until n) total += flyWidths[j]
        val maxTotal = width * 0.92f
        if (total > maxTotal && total > 0f) {
            val sc = maxTotal / total
            endSize *= sc
            for (j in 0 until n) flyWidths[j] *= sc
            total = maxTotal
        }
        flyEndSize = endSize
        // Zvetsene slovo se musi vejit na sirku; barva probliknuti musi byt jina nez barva slova.
        flyPopScale = if (total > 0f) min(FLY_POP_SCALE, max(1f, width * 0.98f / total)) else FLY_POP_SCALE
        flyFlash = if (Theme.luminance(glowColor) > 0.6f) FLY_FLASH_ALT else FLY_FLASH
        var x = (width - total) / 2f
        for (j in 0 until n) {
            flyToX[j] = x + flyWidths[j] / 2f
            x += flyWidths[j]
            val base = baseCode(flyChars[j])
            var ki = -1
            for (i in keys.indices) {
                if (keys[i].kind == KIND_CHAR && keys[i].code == base) {
                    ki = i
                    break
                }
            }
            flyKey[j] = ki
            if (ki >= 0) {
                flyFromX[j] = keys[ki].vx + keys[ki].vw / 2f
                flyFromY[j] = keys[ki].y + keys[ki].h / 2f
            } else {
                flyFromX[j] = width / 2f
                flyFromY[j] = height / 2f
            }
        }
        flyCount = n
        flyStart = SystemClock.uptimeMillis()
        glowCount = 0
        invalidate()
    }

    /**
     * Efekt "glitch": pro kazdy zablesk obrys klavesy v invertovane barve (otoceny o nahodny uhel kolem
     * stredu klavesy) a obrys v barve efektu bez otoceni, nahodne posunuty. Vraci true, dokud nektery bezi.
     */
    private fun drawGlitch(canvas: Canvas, now: Long): Boolean {
        var active = false
        stroke.style = Paint.Style.STROKE
        // Tloustka i tvar jako obrys klavesy: cara zustava uvnitr klavesy a roh se oreze podle kratsi strany.
        stroke.strokeWidth = outlineW
        val ins = outlineW / 2f
        for (i in 0 until GLITCH_SLOTS) {
            val k = glitchKeys[i] ?: continue
            val count = glitchCount[i]
            val rel = now - glitchAt[i]
            if (rel >= (count - 1) * GLITCH_PERIOD_MS + GLITCH_ON_MS) {
                glitchKeys[i] = null
                continue
            }
            active = true
            if (rel < 0L) continue
            val flash = (rel / GLITCH_PERIOD_MS).toInt()
            if (flash >= count || rel - flash * GLITCH_PERIOD_MS >= GLITCH_ON_MS) continue
            val j = i * GLITCH_MAX_FLASHES + flash
            val cx = k.vx + k.vw / 2f
            val cy = k.y + k.h / 2f
            val hw = max(1f, k.vw / 2f - padX)
            val hh = max(1f, k.h / 2f - padY)
            val r = max(0f, fitRadius(keyRadius, 2f * hw, 2f * hh) - ins)
            val iw = max(0f, hw - ins)
            val ih = max(0f, hh - ins)
            stroke.color = glitchInv[i]
            canvas.save()
            canvas.rotate(glitchAngle[j], cx, cy)
            rect.set(cx - iw, cy - ih, cx + iw, cy + ih)
            canvas.drawRoundRect(rect, r, r, stroke)
            canvas.restore()
            val ox = cx + glitchDx[j] * hw * 2f
            val oy = cy + glitchDy[j] * hh * 2f
            stroke.color = glitchCol[j]
            rect.set(ox - iw, oy - ih, ox + iw, oy + ih)
            canvas.drawRoundRect(rect, r, r, stroke)
        }
        return active
    }

    /** Naplni charBuf popiskem (pripadne velkymi pismeny) bez alokace; vraci pocet znaku. */
    private fun labelChars(label: String, upper: Boolean): Int {
        val n = min(label.length, charBuf.size)
        for (i in 0 until n) {
            val c = label[i]
            charBuf[i] = if (upper) Character.toUpperCase(c) else c
        }
        return n
    }

    /** Obrazek na klavese: stred klavesy, pomer stran bitmapy, ~78 % vnitrni vysky (max `maxWidth` vnitrni sirky). */
    private fun drawMacroImage(
        canvas: Canvas, bmp: Bitmap, cx: Float, cy: Float, hw: Float, hh: Float, dimmed: Boolean, maxWidth: Float = 0.8f,
    ) {
        val ratio = bmp.width.toFloat() / bmp.height
        var h = hh * 2f * 0.78f
        var w = h * ratio
        val maxW = hw * 2f * maxWidth
        if (w > maxW) {
            w = maxW
            h = w / ratio
        }
        rect.set(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f)
        bitmapPaint.alpha = if (dimmed) 77 else 255
        canvas.drawBitmap(bmp, null, rect, bitmapPaint)
    }

    internal val burstDx = floatArrayOf(0.866f, 0.5f, -0.866f, -0.5f)
    internal val burstDy = floatArrayOf(-0.5f, 0.866f, 0.5f, -0.866f)

    /** Enter / Mazat navzdy: znak jede za klavesu do strany, pak 2 mini pulzy nahoru + 2 dolu. */
    private fun drawEnterSlide(canvas: Canvas, now: Long): Boolean {
        val k = enterSlideKey
        if (enterSlideStart == 0L || k == null) return false
        val dt = now - enterSlideStart
        if (dt >= 720L) {
            enterSlideStart = 0L
            enterSlideKey = null
            return false
        }
        val green = 0xFF22C55E.toInt() and 0x00FFFFFF
        val l = k.vx + padX
        val t = k.y + padY
        val r = k.vx + k.vw - padX
        val b = k.y + k.h - padY
        // Zelena vypln roste zleva doprava z 0 na 100 %, potom vybledne.
        val fq = (dt / 300f).coerceIn(0f, 1f)
        val fa = if (dt < 300L) 0.85f else 0.85f * (1f - (dt - 300L) / 420f)
        fill.color = green or ((255f * fa).toInt().coerceIn(0, 255) shl 24)
        canvas.save()
        canvas.clipRect(l, t, l + (r - l) * fq, b)
        rect.set(l, t, r, b)
        canvas.drawRoundRect(rect, keyRadius, keyRadius, fill)
        canvas.restore()
        // Zeleny pulz vystreli dokola celeho tlacitka.
        if (dt > 250L) {
            val pq = ((dt - 250L) / 470f).coerceIn(0f, 1f)
            val g = 12f * density * pq
            ghostPaint.color = green or ((255f * (1f - pq)).toInt().coerceIn(0, 255) shl 24)
            ghostPaint.strokeWidth = 2.5f * density * (1f - 0.5f * pq)
            rect.set(l - g, t - g, r + g, b + g)
            canvas.drawRoundRect(rect, keyRadius + g, keyRadius + g, ghostPaint)
        }
        return true
    }
    /** Zkopirovana citliva informace: ve mezerniku proběhne hlaska se zamkem a po stranach zazari oranzova. */
    fun showSensitiveNotice() {
        sensitiveText = context.getString(R.string.clip_sensitive_notice)
        sensitiveStart = SystemClock.uptimeMillis()
        invalidate()
    }

    /**
     * Zare po stranach pro hlasku o citlive informaci: z 0 na 100 % se rozsviti, lezi nad pozadim a pod klavesami a sahne
     * od spodu nejvys do horni rady (radku cisel); do 15 % sirky. Bez alokace.
     */
    private fun drawSensitiveGlow(canvas: Canvas, now: Long) {
        if (sensitiveStart == 0L) return
        val dt = now - sensitiveStart
        if (dt >= SENSITIVE_MS) return
        val rise = min(1f, dt / 700f)
        val a = rise * rise * (3f - 2f * rise) * min(1f, (SENSITIVE_MS - dt) / 900f)
        var top = height.toFloat()
        for (i in keys.indices) if (keys[i].y < top) top = keys[i].y
        glowPaint.alpha = (255f * a).toInt().coerceIn(0, 255)
        glowPaint.shader = glowLeft
        canvas.drawRect(0f, top, width * 0.15f, height.toFloat(), glowPaint)
        glowPaint.shader = glowRight
        canvas.drawRect(width * 0.85f, top, width.toFloat(), height.toFloat(), glowPaint)
        glowPaint.shader = null
        frameAnimating = true
    }

    /** Hlaska o citlive informaci: zprava doleva bezici text se zamkem ve mezerniku. Bez alokace. */
    private fun drawSensitiveNotice(canvas: Canvas, now: Long): Boolean {
        if (sensitiveStart == 0L) return false
        val dt = now - sensitiveStart
        if (dt >= SENSITIVE_MS) {
            sensitiveStart = 0L
            sensitiveText = ""
            return true
        }
        var space: Key? = null
        for (i in keys.indices) if (keys[i].kind == KIND_SPACE) { space = keys[i]; break }
        if (space == null) return true
        val left = space.vx + padX
        val right = space.vx + space.vw - padX
        val cy = space.y + space.h / 2f
        textPaint.color = LOCK_ON
        textPaint.textSize = min(rowH * 0.32f, 15f * density * fontScale)
        textPaint.typeface = labelFace
        val iconW = rowH * 0.42f
        val tw = textPaint.measureText(sensitiveText) + iconW + 8f * density
        val total = (right - left) + tw + 40f * density
        val x = right + 20f * density - total * (dt / SENSITIVE_MS.toFloat())
        canvas.save()
        rect.set(left, space.y + padY, right, space.y + space.h - padY)
        path.reset()
        path.addRoundRect(rect, keyRadius, keyRadius, Path.Direction.CW)
        canvas.clipPath(path)
        // Stejny zamek jako pri uprave radku (zavreny, oranzovy), vedle nej bezici text.
        drawRowLock(canvas, x + iconW / 2f, cy - iconW * 0.1f, iconW, true)
        val keepAlign = textPaint.textAlign
        textPaint.textAlign = Paint.Align.LEFT
        canvas.drawText(sensitiveText, x + iconW + 8f * density, cy - (textPaint.ascent() + textPaint.descent()) / 2f, textPaint)
        textPaint.textAlign = keepAlign
        canvas.restore()
        textPaint.typeface = baseFace
        return true
    }

    /** Banner ulozeni slova uvnitr mezerniku: 1x zprava doleva, od praveho okraje za levy kraj. */
    private fun drawSavedBanner(canvas: Canvas, now: Long): Boolean {
        if (savedBannerStart == 0L || savedBannerText.isEmpty()) return false
        val dur = SAVED_BANNER_MS; val dt = now - savedBannerStart
        if (dt >= dur) { savedBannerStart = 0L; savedBannerText = ""; savedBannerEndedAt = now; return true }
        var space: Key? = null
        for (i in keys.indices) if (keys[i].kind == KIND_SPACE) { space = keys[i]; break }
        if (space == null) return false
        // Jen uvnitr vykreslene klavesy (bez mezer mezi klavesami), s jejimi zaoblenymi rohy.
        val left = space.vx + padX; val right = space.vx + space.vw - padX; val cy = space.y + space.h / 2f
        textPaint.color = (0xFFFFFF - (theme.key and 0xFFFFFF)) or 0xFF000000.toInt(); textPaint.textSize = min(rowH * 0.32f, 15f * density * fontScale); textPaint.typeface = labelFace
        val tw = textPaint.measureText(savedBannerText)
        val total = (right - left) + tw + 40f * density
        val x = right + 20f * density - total * (dt / dur.toFloat())
        canvas.save()
        rect.set(left, space.y + padY, right, space.y + space.h - padY)
        path.reset()
        path.addRoundRect(rect, keyRadius, keyRadius, Path.Direction.CW)
        canvas.clipPath(path)
        val baseY = cy - (textPaint.ascent() + textPaint.descent()) / 2f
        val keepAlign = textPaint.textAlign
        textPaint.textAlign = Paint.Align.LEFT
        val from = savedWordFrom.coerceIn(0, savedBannerText.length)
        val to = savedWordTo.coerceIn(from, savedBannerText.length)
        val w1 = textPaint.measureText(savedBannerText, 0, from)
        val w2 = textPaint.measureText(savedBannerText, from, to)
        canvas.drawText(savedBannerText, 0, from, x, baseY, textPaint)
        val keepColor = textPaint.color
        textPaint.color = theme.accent or 0xFF000000.toInt()
        canvas.drawText(savedBannerText, from, to, x + w1, baseY, textPaint)
        textPaint.color = keepColor
        canvas.drawText(savedBannerText, to, savedBannerText.length, x + w1 + w2, baseY, textPaint)
        textPaint.textAlign = keepAlign
        canvas.restore(); textPaint.typeface = baseFace
        return true
    }

    /** Bublina s pismenem nad stisknutou klavesou. Vraci true, dokud bezi animace. */
    private fun drawPreview(canvas: Canvas, now: Long): Boolean {
        val k = previewKey ?: return false
        var a = 1f
        var running = false
        if (animate) {
            if (previewEndedAt == 0L) {
                a = min(1f, (now - previewStartedAt) / PREVIEW_IN_MS)
                running = a < 1f
            } else {
                a = 1f - (now - previewEndedAt) / PREVIEW_OUT_MS
                running = true
            }
        } else if (previewEndedAt != 0L) {
            a = 0f
        }
        if (a <= 0f) {
            previewKey = null
            return false
        }
        val w = max(k.vw * 1.25f, 44f * density)
        val h = rowH * 1.02f
        val cx = (k.vx + k.vw / 2f).coerceIn(w / 2f + density, width - w / 2f - density)
        val bottom = k.y + 2f * density
        val top = max(-overflowTop.toFloat() + 2f * density, bottom - h)
        val grow = 0.85f + 0.15f * a
        val hw = w / 2f * grow
        val mid = (top + bottom) / 2f
        val hh = (bottom - top) / 2f * grow
        val alpha = (255f * a).toInt().coerceIn(0, 255)
        if (drawShadow) {
            fill.color = (theme.keyShadow and 0x00FFFFFF) or (alpha shl 24)
            rect.set(cx - hw, mid - hh + shadowOffset, cx + hw, mid + hh + shadowOffset)
            canvas.drawRoundRect(rect, keyRadius * 1.3f, keyRadius * 1.3f, fill)
        }
        fill.color = (popupFill and 0x00FFFFFF) or (alpha shl 24)
        rect.set(cx - hw, mid - hh, cx + hw, mid + hh)
        canvas.drawRoundRect(rect, keyRadius * 1.3f, keyRadius * 1.3f, fill)
        textPaint.color = (popupFg and 0x00FFFFFF) or (alpha shl 24)
        textPaint.textSize = min(rowH * 0.56f, unitW * 0.72f)
        val n = labelChars(k.label, shiftState != SHIFT_OFF && mode == MODE_LETTERS)
        textPaint.typeface = if (k.isDigit) digitFace else labelFace
        canvas.drawText(charBuf, 0, n, cx, mid - (textPaint.ascent() + textPaint.descent()) / 2f, textPaint)
        textPaint.typeface = baseFace
        return running
    }

    /** Pocet polozek naposledy otevrene nabidky (po pripadnem oriznuti). */
    var lastMenuSize = 0
        internal set

    /**
     * Postupne rozsviceni pismen slova: prvni pismeno, pak druhe... az posledni, jako by se slovo
     * skladalo po pismenech; pak zhasne cele naraz. Diakritika se prevede na zakladni pismeno (s blika na klavese s).
     */
    fun glowWord(word: String) {
        if (!glowEnabled || word.isEmpty()) return
        if (glowFlipStyle) {
            val now = SystemClock.uptimeMillis()
            var n = 0
            var total = 0
            for (ch in word) if (baseCode(ch) in 'a'.code..'z'.code) total++
            for (ch in word) {
                val code = baseCode(ch)
                if (code !in 'a'.code..'z'.code) continue
                for (k in keys) {
                    if (k.isLetter && k.code == code) {
                        k.flipMix = if (total > 1) n / (total - 1f) else 0f
                        k.flipIdx = n
                        k.flipAt = now + n * 110L
                        k.flipTarget = (if (random.nextBoolean()) 1f else -1f) * (90f + random.nextFloat() * 90f)
                        n++
                        break
                    }
                }
            }
            if (n > 0) invalidate()
            return
        }
        if (glowFlyStyle) {
            startFly(word)
            return
        }
        var n = 0
        for (ch in word) {
            val code = baseCode(ch)
            if (code !in 'a'.code..'z'.code || n >= glowSeq.size) continue
            for (i in keys.indices) {
                val k = keys[i]
                if (k.isLetter && k.code == code) {
                    glowSeq[n++] = i
                    break
                }
            }
        }
        if (n == 0) return
        glowFill = glowFillStyle
        if (glowFill) {
            // Vybarveni: kazde klavese slova se nahodne urci strana, ze ktere se zaplni.
            java.util.Arrays.fill(glowSide, -1)
            for (j in 0 until n) glowSide[glowSeq[j]] = random.nextInt(4)
        }
        glowCount = n
        glowStart = SystemClock.uptimeMillis()
        invalidate()
    }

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

    /**
     * Obarveni klavesy dalsi barvou v poradi na nahodnou dobu 3,0-7,5 s (potom vybledne); klavesa se hleda podle `src`,
     * stejna klavesa se prebarvi. Bez alokace: pevna tabulka, pri zaplneni se prepise nejstarsi polozka.
     */
    internal fun paintKey(k: Key, now: Long) {
        var slot = -1
        var free = -1
        var oldest = -1
        for (i in 0 until PAINT_SLOTS) {
            if (paintIdx[i] < 0) {
                if (free < 0) free = i
            } else if (paintSrc[i] == k.src) {
                slot = i
                break
            } else if (oldest < 0 || paintAt[i] < paintAt[oldest]) {
                oldest = i
            }
        }
        if (slot < 0) slot = if (free >= 0) free else oldest
        paintUndoSlot = slot
        paintUndoSrc = paintSrc[slot]
        paintUndoIdx = paintIdx[slot]
        paintUndoAt = paintAt[slot]
        paintUndoHold = paintHold[slot]
        paintUndoNext = paintNext
        paintSrc[slot] = k.src
        paintIdx[slot] = paintNext
        paintAt[slot] = now
        paintHold[slot] = PAINT_MIN_MS + random.nextInt(PAINT_SPAN_MS + 1)
        paintNext = (paintNext + 1) % paintCount
    }

    private fun applyTrailMotion(extra: String, lift: Boolean) {
        trailMotion = when {
            extra == "press" -> MOTION_PRESS
            extra == "wave" -> MOTION_WAVE
            extra == "domino" -> MOTION_DOMINO
            lift -> MOTION_LIFT
            else -> MOTION_NONE
        }
        motionUp = when (trailMotion) { MOTION_PRESS -> 90L; MOTION_WAVE -> 0L; MOTION_DOMINO -> 150L; else -> 120L }
        motionStay = when (trailMotion) { MOTION_PRESS -> 500L; MOTION_WAVE -> 200L; MOTION_DOMINO -> 90L; else -> 700L }
        motionDown = when (trailMotion) { MOTION_PRESS -> 350L; MOTION_WAVE -> 280L; MOTION_DOMINO -> 330L; else -> 450L }
        dominoCount = 0
        for (k in keys) k.liftAt = 0L
    }

    /** Zacatek tahu. */
    internal fun motionStart() {
        dominoCount = 0
    }

    /** Prst (nebo hlava ukazkove cary) je v bode x, y. */
    internal fun motionAt(x: Float, y: Float) {
        when (trailMotion) {
            MOTION_LIFT, MOTION_PRESS -> keyAt(x, y)?.let { if (it.isLetter) move(it) }
            MOTION_WAVE -> wave(x, y)
            MOTION_DOMINO -> keyAt(x, y)?.let { if (it.isLetter) remember(it) }
        }
    }

    /** Konec uspesneho tahu: domino poskoci v poradi, v jakem slo. */
    internal fun motionEnd() {
        if (trailMotion != MOTION_DOMINO || dominoCount == 0) return
        val now = SystemClock.uptimeMillis()
        for (i in 0 until dominoCount) {
            val k = dominoKeys[i] ?: continue
            k.liftAt = now + i * DOMINO_STEP_MS
            k.liftPow = 1f
        }
        dominoCount = 0
        invalidate()
    }

    private fun remember(k: Key) {
        if (dominoCount >= DOMINO_MAX) return
        for (i in 0 until dominoCount) if (dominoKeys[i] === k) return
        dominoKeys[dominoCount++] = k
    }

    /** Zdvih a zamacknuti: kdyz je prst porad na klavese, zustane v krajni poloze. */
    private fun move(k: Key) {
        val now = SystemClock.uptimeMillis()
        val t = now - k.liftAt
        k.liftPow = 1f
        if (k.liftAt == 0L || t >= motionUp + motionStay + motionDown) k.liftAt = now
        else if (t >= motionUp) k.liftAt = now - motionUp
        invalidate()
    }

    /** Vlna: klavesa pod prstem nejvys, sousedni podle vzdalenosti mene. */
    private fun wave(x: Float, y: Float) {
        val now = SystemClock.uptimeMillis()
        val reach = WAVE_REACH * unitW
        for (k in keys) {
            if (!k.isLetter) continue
            val near = 1f - hypot(k.vx + k.vw / 2f - x, k.y + k.h / 2f - y) / reach
            if (near <= 0f) continue
            val pow = near * near * (3f - 2f * near)
            val current = if (k.liftAt == 0L) 0f else k.liftPow * envelope(now - k.liftAt)
            if (pow >= current) {
                k.liftPow = pow
                k.liftAt = now
            }
        }
        invalidate()
    }

    /** Prubeh pohybu 0..1 po `t` ms od zacatku. */
    private fun envelope(t: Long): Float {
        if (t < 0L) return 0f
        if (t < motionUp) {
            val q = t / motionUp.toFloat()
            return 1f - (1f - q) * (1f - q)
        }
        if (t < motionUp + motionStay) return 1f
        val q = (t - motionUp - motionStay) / motionDown.toFloat()
        if (q >= 1f) return 0f
        return 1f - q * q * (3f - 2f * q)
    }

    private fun updateMotion(k: Key, now: Long) {
        val t = now - k.liftAt
        if (t >= motionUp + motionStay + motionDown) k.liftAt = 0L
        val e = if (k.liftAt == 0L) 0f else envelope(t) * k.liftPow
        k.liftNow = k.h * e * when (trailMotion) {
            MOTION_PRESS -> -PRESS_PART
            MOTION_WAVE -> WAVE_PART
            MOTION_DOMINO -> DOMINO_PART
            else -> LIFT_PART
        }
        k.scaleNow = if (trailMotion == MOTION_PRESS) 1f - PRESS_SHRINK * e else 1f
    }

    /** Posun (a pri zamacknuti zmenseni) platna pro klavesu `k`. */
    private fun applyMotion(canvas: Canvas, k: Key) {
        canvas.translate(0f, -k.liftNow)
        if (k.scaleNow != 1f) canvas.scale(k.scaleNow, k.scaleNow, k.vx + k.vw / 2f, k.y + k.h / 2f)
    }

    internal fun markPassed(k: Key) {
        if (!k.passed) k.passSeq = passCounter++
        k.passed = true
    }

    /** Barva pismene uspesneho slova: sude pismeno prvni barva, liche druha (ve vybarveni podle sloupce klavesy). */
    private fun succPick(c1: Int, c2: Int, glow: Float, cx: Float): Int {
        if (c2 == 0 || doneGrad) return c1
        val odd = if (glow > 0f) (glowHit and 1) == 1 else (cx / max(1f, width / 10f)).toInt() % 2 == 1
        return if (odd) c2 else c1
    }

    /** Barva klavesy `k` pri tahu: sude klavesy prvni barva, liche druha (kdyz je zadana). */
    private fun passAlt(k: Key, c1: Int, c2: Int): Int = if (!swipeGrad && c2 != 0 && (k.passSeq and 1) == 1) c2 else c1

    /** Tah misto klepnuti: vrati posledni obarveni. */
    internal fun undoPaint(k: Key) {
        val slot = paintUndoSlot
        if (slot < 0 || paintSrc[slot] != k.src || paintIdx[slot] < 0) return
        paintSrc[slot] = paintUndoSrc
        paintIdx[slot] = paintUndoIdx
        paintAt[slot] = paintUndoAt
        paintHold[slot] = paintUndoHold
        paintNext = paintUndoNext
        paintUndoSlot = -1
    }

    /**
     * Intenzita rozsviceni klavesy 0..1 ve stylu "postupne": rozsviti se na prvni pozici pismene ve slove
     * (plynule, zpomalene) a zustane svitit; po prodleve zhasnou vsechna pismena spolecne.
     */
    /** Barva klavesy po tahu: duha, nebo dve barvy (v postupnem stylu podle poradi pismene, ve vybarveni podle sloupce klavesy). */
    private fun swipeGlowCol(glow: Float, fillSide: Int, cx: Float): Int = when {
        glowRainbow && glow > 0f -> rainbow(if (glowCount > 1) glowHit / (glowCount - 1f) else 0f)
        glowRainbow && fillSide >= 0 -> rainbow(cx / max(1f, width.toFloat()))
        glowRainbow -> glowColor
        glowCol2 != 0 && !doneGrad && glow > 0f -> if (glowHit % 2 == 0) glowColor else glowCol2
        glowCol2 != 0 && !doneGrad && fillSide >= 0 -> if ((cx / max(1f, width / 10f)).toInt() % 2 == 0) glowColor else glowCol2
        else -> glowColor
    }

    private fun glowAmount(index: Int, now: Long): Float {
        glowHit = -1
        val elapsed = now - glowStart
        val fadeT = elapsed - ((glowCount - 1) * BLINK_STEP_MS + BLINK_RISE_MS + BLINK_HOLD_MS)
        val fade = if (fadeT > 0L) 1f - fadeT / BLINK_FADE_MS.toFloat() else 1f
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

    /** Intenzita neonu po klepnuti 0..1 (a vynulovani po dobehnuti). */
    private fun neonAmount(k: Key, now: Long): Float {
        val at = k.neonAt
        if (at == 0L) return 0f
        if (at == -1L) return 1f
        val a = 1f - (now - at) / NEON_FADE_MS
        if (a <= 0f) {
            k.neonAt = 0L
            return 0f
        }
        return a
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
    private fun drawPopup(canvas: Canvas) {
        if (popupKey == null || popupAlts.isEmpty()) return
        if (popupVertical) {
            drawStackPopup(canvas)
            return
        }
        val n = popupAlts.size
        val radius = keyRadius * 1.3f
        if (drawShadow) {
            fill.color = theme.keyShadow
            rect.set(popupLeft, popupTop + shadowOffset, popupLeft + popupCell * n, popupTop + rowH + shadowOffset)
            canvas.drawRoundRect(rect, radius, radius, fill)
        }
        rect.set(popupLeft, popupTop, popupLeft + popupCell * n, popupTop + rowH)
        fill.color = altsFill
        canvas.drawRoundRect(rect, radius, radius, fill)
        textPaint.textSize = min(rowH * 0.42f, unitW * 0.55f)
        textPaint.typeface = labelFace
        val baseline = popupTop + rowH / 2f - (textPaint.ascent() + textPaint.descent()) / 2f
        for (i in 0 until n) {
            val cx = popupLeft + popupCell * (i + 0.5f)
            if (i == popupSel) {
                rect.set(popupLeft + popupCell * i + 3 * density, popupTop + 3 * density,
                    popupLeft + popupCell * (i + 1) - 3 * density, popupTop + rowH - 3 * density)
                fill.color = altsSelFill
                canvas.drawRoundRect(rect, radius * 0.75f, radius * 0.75f, fill)
                textPaint.color = altsSelFg
            } else {
                textPaint.color = altsFg
            }
            canvas.drawText(popupAlts[i], cx, baseline, textPaint)
        }
        textPaint.typeface = baseFace
    }

    /** Svisla nabidka: klavesa se z dolni hrany natahne nahoru a ukaze znaky nad sebou, bunky jsou oddelene jemnou carou. */
    private fun drawStackPopup(canvas: Canvas) {
        val k = popupKey ?: return
        val n = popupAlts.size
        val radius = keyRadius * 1.3f
        val bottom = k.y + rowH - padY
        val nowMs = SystemClock.uptimeMillis()
        val closing = popupEndAt != 0L
        val q = if (closing) (1f - (nowMs - popupEndAt) / STACK_MS).coerceIn(0f, 1f)
        else if (animate) ((nowMs - popupStart) / STACK_MS).coerceIn(0f, 1f) else 1f
        if (closing && q <= 0f) {
            // Natazena klavesa je zpet na vychozi poloze: nabidka zmizi.
            popupKey = null
            popupVertical = false
            popupEndAt = 0L
            return
        }
        val e = 1f - (1f - q) * (1f - q)
        val full = popupCell * n - padY
        val top = bottom - full * e
        val left = k.vx + padX
        val right = k.vx + k.vw - padX
        if (q < 1f || closing) postInvalidateOnAnimation()
        if (drawShadow) {
            fill.color = theme.keyShadow
            rect.set(left, top + shadowOffset, right, bottom + shadowOffset)
            canvas.drawRoundRect(rect, radius, radius, fill)
        }
        rect.set(left, top, right, bottom)
        fill.color = altsFill
        canvas.drawRoundRect(rect, radius, radius, fill)
        textPaint.textSize = min(rowH * 0.42f, unitW * 0.55f)
        textPaint.typeface = labelFace
        for (i in 0 until n) {
            val cellBottom = bottom - popupCell * i + (if (i == 0) 0f else padY)
            val cellTop = cellBottom - popupCell + (if (i == 0) padY else 0f)
            if (cellTop < top - 1f) continue
            val cy = (cellTop + cellBottom) / 2f
            if (i == popupSel) {
                rect.set(left + 3 * density, cellTop + 3 * density, right - 3 * density, cellBottom - 3 * density)
                fill.color = altsSelFill
                canvas.drawRoundRect(rect, radius * 0.75f, radius * 0.75f, fill)
                textPaint.color = altsSelFg
            } else {
                textPaint.color = altsFg
            }
            canvas.drawText(popupAlts[i], (left + right) / 2f, cy - (textPaint.ascent() + textPaint.descent()) / 2f, textPaint)
            if (i < n - 1 && i != popupSel && i + 1 != popupSel) {
                // Jemna cara mezi znaky.
                fill.color = (altsFg and 0x00FFFFFF) or 0x44000000
                canvas.drawRect(left + 10 * density, cellTop - density * 0.5f, right - 10 * density, cellTop + density * 0.5f, fill)
            }
        }
        textPaint.typeface = baseFace
    }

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
                if (paintEffect) {
                    paintKey(k, now)
                } else if (glitchEffect) {
                    startGlitch(k, now)
                } else if (ghostEffect) {
                    startGhost(k, now)
                } else if (orbitEffect) {
                    k.neonCol = nextNeon()
                    k.orbitStart = random.nextFloat()
                    k.orbitAt = now
                } else if (popEffect) {
                    k.neonCol = nextNeon()
                    k.popSeed = random.nextFloat() * 2f * PI.toFloat()
                    k.popAt = now
                } else if (plasmaEffect) {
                    k.neonCol = nextNeon()
                    k.plasmaX = 0.15f + random.nextFloat() * 0.7f
                    k.plasmaY = 0.15f + random.nextFloat() * 0.7f
                    k.plasmaAt = now
                } else if (cutEffect) {
                    k.neonCol = nextNeon()
                    k.cutTilt = (random.nextFloat() - 0.5f) * 50f
                    k.cutAt = now
                } else {
                    k.neonCol = nextNeon()
                    k.neonAt = -1L
                }
            }
            if ((tapTextCol != 0 || outlineTapCol != 0 || tapTextCol2 != 0 || outlineTapCol2 != 0 || tapHintCol != 0) && (k.kind == KIND_CHAR || k.kind == KIND_SPACE)) {
                // Druha barva jako "dalsi klavesa": kazde druhe klepnuti dostane druhou barvu.
                val second = tapNext && (tapCount++ and 1) == 1
                k.tapTxt = if (second && tapTextCol2 != 0) tapTextCol2 else tapTextCol
                k.tapOut = if (second && outlineTapCol2 != 0) outlineTapCol2 else outlineTapCol
                k.tapAt = now
            }
        } else if (k.neonAt == -1L) {
            k.neonAt = if (animate) now else 0L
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

    private var voiceTouch = false
    private var voicePlayTouch = false
    private var voiceAgainTouch2 = false

    @SuppressLint("ClickableViewAccessibility") // klavesnice ma vlastni virtualni uzly pro TalkBack
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (rowEditMode) return rowEditTouch(e)
        // Nahled: volne misto nad prvni radou prekryva radek s popiskem, klepnuti tam patri jemu.
        if (preview && e.actionMasked == MotionEvent.ACTION_DOWN && e.y < skipTopPx) return false
        if (preview && previewTouch && e.actionMasked == MotionEvent.ACTION_DOWN) {
            stopDemos()
            onUserTouch?.invoke()
        }
        if (preview && !previewTouch) {
            val pick = onKeyPick ?: return false
            if (e.actionMasked == MotionEvent.ACTION_UP) keyAt(e.x, e.y)?.let(pick)
            return true
        }
        if (dictating) {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    voiceTouch = true
                    voicePlayTouch = voicePaused && inPlayButton(e.x, e.y)
                    voiceAgainTouch2 = inVoiceAgainButton(e.x, e.y)
                    if (inVoiceButton(e.x, e.y, 32 * density)) {
                        // Smazani: hned jednou, pri drzeni se opakuje.
                        voiceDeleting = true
                        listener?.onVoiceDelete()
                        handler.postDelayed(voiceDeleteRepeat, 450)
                    }
                }
                MotionEvent.ACTION_UP -> {
                    stopVoiceDelete()
                    // prst, ktery diktovani spustil dlouhym stiskem, muze byt stale dole: jen dokoncit gesto
                    if (touchMode != T_NONE) cancelTouch()
                    if (voiceAgainTouch2 && inVoiceAgainButton(e.x, e.y)) listener?.onVoiceSend()
                    else if (voiceTouch && inVoiceButton(e.x, e.y, width - 32 * density)) listener?.onVoiceStop()
                    else if (voicePlayTouch && voicePaused && inPlayButton(e.x, e.y)) listener?.onVoiceResume()
                    voiceTouch = false
                    voicePlayTouch = false
                    voiceAgainTouch2 = false
                }
                MotionEvent.ACTION_CANCEL -> {
                    stopVoiceDelete()
                    cancelTouch()
                    voiceTouch = false
                    voicePlayTouch = false
                    voiceAgainTouch2 = false
                }
            }
            return true
        }
        if (menuKey != null && menuSticky) {
            // Otevrena nabidka: klepnuti na polozku ji spusti, klepnuti mimo nabidku zavre.
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    val sel = menuAt(e.x, e.y)
                    if (sel != menuSel) {
                        menuSel = sel
                        invalidate()
                    }
                }
                MotionEvent.ACTION_UP -> {
                    val sel = menuAt(e.x, e.y)
                    val kind = menuKind
                    closeMenu()
                    if (sel >= 0) listener?.onMenuAction(kind, sel)
                }
                MotionEvent.ACTION_CANCEL -> closeMenu()
            }
            return true
        }
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                cancelTouch()
                startPrimary(e.getPointerId(0), e.x, e.y, e.eventTime)
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                // Druhy prst: bud krok Zpet (drzeny Shift), rychle psani dvema palci, nebo pinch.
                if (!undoTap(e) && e.pointerCount == 2 && secondId == -1 && activeId != -1 &&
                    touchMode != T_SWIPE && touchMode != T_POPUP && touchMode != T_CONSUMED && touchMode != T_MENU && touchMode != T_ERASE && touchMode != T_SELECT && touchMode != T_FAN) {
                    val i = e.actionIndex
                    handler.removeCallbacks(longPress)
                    handler.removeCallbacks(repeat)
                    secondId = e.getPointerId(i)
                    secondKey = keyAt(e.getX(i), e.getY(i))
                    press(secondKey, true)
                    secondKey?.let { startPreview(it) }
                    secondKey?.let { listener?.onPressFeedback(it) }
                    span0 = span(e)
                    lastSpan = span0
                    pinching = false
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (secondId != -1) {
                    if (e.pointerCount >= 2) {
                        lastSpan = span(e)
                        if (!pinching && RustBridge.settings.gesturePinchResize && span0 > 0f &&
                            abs(lastSpan / span0 - 1f) > 0.10f) {
                            pinching = true
                            press(downKey, false)
                            press(secondKey, false)
                            listener?.onPinchStart()
                        }
                        // Velikost se meni zive, uz behem pohybu prstu.
                        if (pinching && span0 > 0f) listener?.onPinchScale(lastSpan / span0)
                    }
                } else {
                    val idx = e.findPointerIndex(activeId)
                    if (idx >= 0) movePrimary(e, idx)
                }
            }
            MotionEvent.ACTION_POINTER_UP -> {
                val id = e.getPointerId(e.actionIndex)
                if (undoHeld && (id == undoId || id == activeId)) {
                    // Zvednuti prstu ze smazani nechava Shift drzeny pro dalsi krok.
                    if (id == undoId) {
                        press(secondKey, false)
                        secondKey = null
                        undoId = -1
                    } else {
                        press(downKey, false)
                    }
                } else if (secondId != -1 && (id == activeId || id == secondId)) {
                    if (pinching) {
                        finishPinch()
                    } else if (id == activeId) {
                        // Prvni prst nahoru driv: potvrdit jeho klavesu, druhy prst pokracuje jako tap.
                        commitSimple(downKey)
                        press(downKey, false)
                        val idx = e.findPointerIndex(secondId)
                        activeId = secondId
                        downKey = secondKey
                        if (idx >= 0) {
                            downX = e.getX(idx)
                            downY = e.getY(idx)
                        }
                        downTime = e.eventTime
                        sampleCount = 0
                        moved = false
                        longPressFired = false
                        repeatCount = 0
                        touchMode = T_TAP
                        secondId = -1
                        secondKey = null
                    } else {
                        // Druhy prst nahoru driv: zachovat poradi stisku.
                        commitSimple(downKey)
                        commitSimple(secondKey)
                        press(downKey, false)
                        press(secondKey, false)
                        touchMode = T_CONSUMED
                        secondId = -1
                        secondKey = null
                    }
                }
            }
            MotionEvent.ACTION_UP -> {
                if (pinching) finishPinch() else upPrimary(e)
                cancelTouch()
            }
            MotionEvent.ACTION_CANCEL -> cancelTouch()
        }
        return true
    }

    private val accessibility = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
    private var hoveredIndex = -1

    /**
     * Hover (S Pen nad displejem, mys) nesmi nic stisknout. Vyjimka je TalkBack
     * (explore-by-touch): hover oznamuje klavesy a zvednuti prstu klavesu potvrdi.
     */
    override fun dispatchHoverEvent(e: MotionEvent): Boolean {
        val am = accessibility
        if (preview || am == null || !am.isEnabled || !am.isTouchExplorationEnabled) return false
        val k = keyAt(e.x, e.y)
        val index = if (k == null) -1 else keys.indexOf(k)
        when (e.actionMasked) {
            MotionEvent.ACTION_HOVER_ENTER, MotionEvent.ACTION_HOVER_MOVE -> if (index != hoveredIndex) {
                if (hoveredIndex >= 0) sendVirtualEvent(hoveredIndex, AccessibilityEvent.TYPE_VIEW_HOVER_EXIT)
                hoveredIndex = index
                if (index >= 0) sendVirtualEvent(index, AccessibilityEvent.TYPE_VIEW_HOVER_ENTER)
            }
            MotionEvent.ACTION_HOVER_EXIT -> {
                if (hoveredIndex >= 0) {
                    sendVirtualEvent(hoveredIndex, AccessibilityEvent.TYPE_VIEW_HOVER_EXIT)
                    keys.getOrNull(hoveredIndex)?.let {
                        listener?.onPressFeedback(it)
                        listener?.onKeyTap(it)
                    }
                }
                hoveredIndex = -1
            }
        }
        return true
    }

    /** Popis klavesy pro TalkBack v jazyce aplikace; pismena a ostatni znaky se ctou tak, jak jsou. */
    private fun spokenName(k: Key): String {
        val id = when (k.kind) {
            KIND_SHIFT -> R.string.key_desc_shift
            KIND_BACKSPACE -> R.string.key_desc_delete
            KIND_MODE -> when (k.code) {
                CODE_LETTERS -> R.string.key_desc_letters
                CODE_SYMBOLS2 -> R.string.key_desc_more_symbols
                else -> R.string.key_desc_symbols
            }
            KIND_ENTER -> R.string.key_desc_enter
            KIND_SPACE -> R.string.key_desc_space
            KIND_MACRO -> R.string.key_desc_macros
            else -> 0
        }
        if (id != 0) return context.getString(id)
        val at = if (k.code in 1..0xFFFF) PUNCT_CHARS.indexOf(k.code.toChar()) else -1
        return if (at >= 0) context.resources.getStringArray(R.array.key_desc_punct).getOrElse(at) { k.desc } else k.desc
    }

    @Suppress("DEPRECATION") // nahrada obtain() existuje az od API 30, minSdk je 33
    private fun sendVirtualEvent(index: Int, type: Int) {
        val k = keys.getOrNull(index) ?: return
        val event = AccessibilityEvent.obtain(type)
        event.packageName = context.packageName
        event.className = "android.widget.Button"
        event.contentDescription = spokenName(k)
        event.setSource(this, index)
        parent?.requestSendAccessibilityEvent(this, event)
    }

    private val nodeProvider = object : AccessibilityNodeProvider() {
        private val tmp = IntArray(2)

        @Suppress("DEPRECATION") // nahrada obtain() existuje az od API 30, minSdk je 33
        override fun createAccessibilityNodeInfo(virtualViewId: Int): AccessibilityNodeInfo? {
            if (virtualViewId == HOST_VIEW_ID) {
                val info = AccessibilityNodeInfo.obtain(this@KeyboardView)
                onInitializeAccessibilityNodeInfo(info)
                for (i in keys.indices) info.addChild(this@KeyboardView, i)
                return info
            }
            val k = keys.getOrNull(virtualViewId) ?: return null
            val info = AccessibilityNodeInfo.obtain()
            info.setSource(this@KeyboardView, virtualViewId)
            info.setParent(this@KeyboardView)
            info.packageName = context.packageName
            info.className = "android.widget.Button"
            info.contentDescription = spokenName(k)
            val r = Rect(k.x.toInt(), k.y.toInt(), (k.x + k.w).toInt(), (k.y + k.h).toInt())
            @Suppress("DEPRECATION")
            info.setBoundsInParent(r)
            getLocationOnScreen(tmp)
            r.offset(tmp[0], tmp[1])
            info.setBoundsInScreen(r)
            info.isEnabled = true
            info.isVisibleToUser = true
            info.isClickable = true
            info.isFocusable = true
            info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK)
            info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_ACCESSIBILITY_FOCUS)
            return info
        }

        override fun performAction(virtualViewId: Int, action: Int, arguments: Bundle?): Boolean {
            val k = keys.getOrNull(virtualViewId) ?: return false
            return when (action) {
                AccessibilityNodeInfo.ACTION_CLICK -> {
                    listener?.onPressFeedback(k)
                    listener?.onKeyTap(k)
                    true
                }
                AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS -> {
                    sendVirtualEvent(virtualViewId, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED)
                    true
                }
                else -> false
            }
        }
    }

    override fun getAccessibilityNodeProvider(): AccessibilityNodeProvider = nodeProvider

    override fun onDetachedFromWindow() {
        handler.removeCallbacks(wake)
        cancelTouch()
        // Zadne zbytkove casovace (opakovani mazani, dlouhy stisk) po odpojeni pohledu.
        handler.removeCallbacksAndMessages(null)
        super.onDetachedFromWindow()
    }
}
