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


        /** Makro na podrzeni klavesy (klavesa si drzi znak i vzhled; null = zadne); nastavuje reloadLayout. */
        var holdMacro: RustBridge.Macro? = null

        /** Ktery obrazek (index do `faceBitmaps`) je na klavese s makrem na podrzeni; nastavuje reloadLayout. */
        var macroFace = 0

        /** Zamcena poloha znaku a napovedy (NaN = ridi se spolecnou); nastavuje applyLocks. */
        var labelLockX = Float.NaN
        var labelLockY = Float.NaN
        var hintLockX = Float.NaN
        var hintLockY = Float.NaN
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
        fun onSelectMove(x: Float, y: Float) {}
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
        internal const val RELEASE_ANIM_MS = 140f
        internal const val PREVIEW_IN_MS = 60f
        internal const val PREVIEW_OUT_MS = 90f
        /** Za jak dlouho konec ocasu dojede tam, kde byl prst (pri vychozi delce). */
        internal const val TAIL_DELAY_MS = 850f
        const val LOCKS_LABEL = 1
        const val LOCKS_HINT = 2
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
        internal const val LOCK_ON = 0xFFFFA726.toInt()
        internal const val COPIED_GREEN = 0xFF22C55E.toInt()
        internal const val COPIED_MS = 2600L
        /** Jedno bliknuti po pridani slova (rozsviceni a zhasnuti); probehnou dve po sobe. */
        internal const val SAVED_BLINK_MS = 650L
        internal const val SAVED_YELLOW = 0xFFFFD60A.toInt()
        internal const val SAVED_BLUE = 0xFF2D8CFF.toInt()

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
        internal const val GLOW_MAX_LETTERS = 48
        // Styl "postupne": pismeno i startuje v i * STEP, plynule se rozsviti za RISE a zustane svitit;
        // po rozsviceni posledniho a prodleve HOLD zhasnou vsechna naraz behem FADE (kratke casy = svizny prubeh).
        private const val BLINK_STEP_MS = 280L
        private const val BLINK_RISE_MS = 520L
        private const val BLINK_HOLD_MS = 400L
        private const val BLINK_FADE_MS = 300L
        const val HINT_MIN = -1f
        const val HINT_MAX = 2f
        // Efekt "glitch": 2-4 zablesky (55 ms svit, 45 ms pauza) dvou obrysu klavesy; nahodne hodnoty se losuji pri klepnuti.
        internal const val GLITCH_SLOTS = 8
        internal const val GLITCH_MAX_FLASHES = 4
        internal const val GLITCH_ON_MS = 55L
        internal const val GLITCH_PERIOD_MS = 100L
        private const val GLITCH_MIN_ANGLE = 30f
        private const val GLITCH_ANGLE_SPAN = 147f
        // Posun kopie: nahodne 4-22 % rozmeru klavesy -> kopie vzdy z vetsiny prekryva klavesu.
        private const val GLITCH_MIN_SHIFT = 0.04f
        private const val GLITCH_MAX_SHIFT = 0.22f
        // Efekt "barvy": klavesa drzi barvu 3,0-7,5 s a pak za 1,5 s vybledne; barva znaku po klepnuti drzi 2,5 s a vybledne za 0,4 s.
        internal const val PAINT_SLOTS = 48
        internal const val PAINT_FLOOD_MS = 420L
        private const val PAINT_MIN_MS = 3000
        private const val PAINT_SPAN_MS = 4500
        internal const val PAINT_FADE_MS = 1500f
        internal const val TAP_TEXT_MS = 2500L
        internal const val TAP_TEXT_FADE_MS = 400f
        internal const val PASSED_FADE_MS = 750f
        internal const val GHOST_MS = 800L
        internal const val GHOST_STEP_MS = 110L
        internal const val GHOST_ECHOES = 4
        /** Druha vlna Ducha zacne o tolik po prvni. */
        internal const val GHOST_SECOND_MS = 550L
        // Efekt Obvod: obrys o 2 dp tlustsi probehne obvodem od nahodneho bodu (RUN), chvili drzi (HOLD) a zhasne (FADE).
        private const val DRAWN_HOLD_MS = 3000L
        private const val DRAWN_FADE_MS = 400L
        internal const val RB_KEY = 1L
        internal const val RB_TEXT = 1L shl 1
        internal const val RB_ACCENT = 1L shl 2
        internal const val RB_OUTLINE = 1L shl 3
        internal const val RB_DIGIT_KEY = 1L shl 4
        internal const val RB_DIGIT_TEXT = 1L shl 5
        internal const val RB_DIGIT_OUTLINE = 1L shl 6
        internal const val RB_NEON = 1L shl 7
        internal const val RB_PLAIN = 1L shl 8
        internal const val RB_TAP_TEXT = 1L shl 9
        internal const val RB_TAP_OUTLINE = 1L shl 10
        internal const val RB_TRACE_KEY = 1L shl 11
        internal const val RB_TRACE_OUTLINE = 1L shl 12
        internal const val RB_TRACE_TEXT = 1L shl 13
        internal const val RB_DONE_OUTLINE = 1L shl 14
        internal const val RB_DONE_TEXT = 1L shl 15
        internal const val RB_HINT = 1L shl 16
        internal const val RB_TAP_HINT = 1L shl 17
        internal const val RB_TRACE_HINT = 1L shl 18
        internal const val RB_DONE_HINT = 1L shl 19
        internal const val RB_CHAR_OUTLINE = 1L shl 20
        internal const val RB_DIGIT_CHAR_OUTLINE = 1L shl 21
        internal const val RB_POPUP = 1L shl 22
        internal const val RB_ALTS = 1L shl 23
        internal const val RB_TRAIL = 1L shl 24
        /** Sest bitu od tohoto: barvy efektu Barvy. */
        internal const val RB_PAINT = 1L shl 25
        internal const val RB2_DIGIT_KEY = 1L
        internal const val RB2_DIGIT_TEXT = 1L shl 1
        internal const val RB2_DIGIT_OUTLINE = 1L shl 2
        internal const val RB2_TAP_TEXT = 1L shl 3
        internal const val RB2_TAP_OUTLINE = 1L shl 4
        internal const val RB2_TRACE_KEY = 1L shl 5
        internal const val RB2_TRACE_OUTLINE = 1L shl 6
        internal const val RB2_TRACE_TEXT = 1L shl 7
        internal const val RB2_DONE_TEXT = 1L shl 8
        internal const val RB2_DONE_OUTLINE = 1L shl 9
        internal const val RB2_GLOW = 1L shl 10
        internal const val RB2_TRAIL = 1L shl 11
        internal const val ORBIT_RUN_MS = 1000L
        internal const val ORBIT_HOLD_MS = 250L
        internal const val ORBIT_BACK_MS = 600L
        internal const val ORBIT_TOTAL_MS = ORBIT_RUN_MS + ORBIT_HOLD_MS + ORBIT_BACK_MS
        internal const val PLASMA_MS = 650L
        internal const val RING_MS = 450L
        internal const val RING_BAD_MS = 800L
        internal const val TRAIL_BURST_MS = 800L
        internal const val TRAIL_BURST_N = 32
        // Efekt Vybuch: pismeno se rozprskne (BURST), chvili neni (GAP) a znovu se narodi (BORN); jiskry leti SPARK_MS.
        internal const val POP_BURST_MS = 170L
        internal const val POP_GAP_MS = 110L
        internal const val POP_BORN_MS = 330L
        // Jiskry vybuchu: kazda ma nahodny smer, rychlost, zpozdeni, dobu letu, zakriveni drahy a velikost (z popSeed).
        private const val POP_SPARK_MAX_DELAY_MS = 90
        private const val POP_SPARK_MIN_LIFE_MS = 260
        private const val POP_SPARK_LIFE_SPAN_MS = 480
        private const val POP_SPARK_END_MS = POP_SPARK_MAX_DELAY_MS + POP_SPARK_MIN_LIFE_MS + POP_SPARK_LIFE_SPAN_MS
        internal const val POP_TOTAL_MS = POP_SPARK_END_MS.toLong()
        // Horici cara: okno poslednich bodu stopy, doba dohoreni po zvednuti prstu a prodleva plamenu (zmena nahody).
        internal const val FIRE_POINTS = 140
        internal const val FIRE_OUT_MS = 1150f
        internal const val FIRE_FLICKER_MS = 70L
        internal const val FIRE_HOT = 0xFFFFE070.toInt()
        internal const val FIRE_MID = 0xFFFF7A00.toInt()
        internal const val FIRE_COLD = 0xFFB3200A.toInt()
        // Styl "rez": po dopadu slovo chvili drzi, pak se kazde pismeno rozrizne (30-70 % vysky, nahodny sklon) a poloviny odpadnou.
        internal const val CUT_FLY_MS = 420L
        internal const val CUT_GAP_MS = 140L
        internal const val CUT_BORN_MS = 360L
        internal const val CUT_TOTAL_MS = CUT_FLY_MS + CUT_GAP_MS + CUT_BORN_MS
        // Styl "slovo": pismena vzletnou z klaves, slozi slovo, chvili drzi a vybledou.
        internal const val FLY_MS = 450L
        // Po slozeni slovo vyskoci na 1.5x a problikne (POP), pomalu se vrati na 100 % (SETTLE), pak zmizi.
        internal const val FLY_POP_MS = 130L
        internal const val FLY_SETTLE_MS = 650L
        internal const val FLY_HOLD_MS = FLY_POP_MS + FLY_SETTLE_MS
        internal const val FLY_FADE_MS = 300L
        /** Pohyb klaves pri tahu: druh, vyska jako cast vysky klavesy, zmenseni pri zamacknuti. */
        internal const val MOTION_NONE = 0
        internal const val MOTION_LIFT = 1
        internal const val MOTION_PRESS = 2
        internal const val MOTION_WAVE = 3
        internal const val MOTION_DOMINO = 4
        internal const val LIFT_PART = 0.3f
        internal const val PRESS_PART = 0.08f
        internal const val PRESS_SHRINK = 0.18f
        internal const val WAVE_PART = 0.38f
        internal const val WAVE_REACH = 2.2f
        internal const val DOMINO_PART = 0.35f
        internal const val DOMINO_STEP_MS = 80L
        internal const val DOMINO_MAX = 32
        internal const val FLY_POP_SCALE = 1.5f
        internal const val FLY_FLASH = 0xFFFFE600.toInt()
        internal const val FLY_FLASH_ALT = 0xFFFF2D55.toInt()
        private const val FILL_IN_MS = 450L
        private const val FILL_HOLD_MS = 150L
        private const val FILL_OUT_MS = 300L
        internal const val DEMO_POPUP_MS = 700L
        internal const val DEMO_FONT_MS = 1800L
        internal const val DEMO_TRAIL_POINTS = 36
        internal const val DEMO_SWIPE_MS = 1600L
        /** Jak dlouho banner "slovo ulozeno" projizdi pres mezernik. */
        internal const val SAVED_BANNER_MS = 5200L
        internal const val SENSITIVE_MS = 5200L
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
        internal const val LABEL_BASE_DP = 19f
        internal const val HINT_BASE_DP = 8.7f
        internal const val ENTER_SPIN_MS = 520L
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

    // Duha v barve pismen po tahu: odstin se pocita bez alokace do `hsv`; `glowHit` = poradi pismene posledniho glowAmount.
    internal var glowRainbow = false
    private var glowHit = -1
    private val hsv = FloatArray(3)

    /** Odstin duhy pro f 0..1 (cervena .. fialova), bez alokace. */
    /** Ktere prvni barvy jsou duha (RB_*): kazda klavesa pak dostane odstin podle sve vodorovne polohy. */
    internal var rbMask = 0L
    /** Druhe barvy s duhou (RB2_*): prechod z prvni barvy do duhy. */
    private var rb2Mask = 0L
    /** Barvy klavesy, pisma a zvyrazneni prave kreslene klavesy. */
    internal var baseKey = 0
    internal var baseText = 0
    internal var keyAccent = 0
    private var drawnRainbow: LinearGradient? = null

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

    /** Barva efektu Barvy: u duhy nahodny odstin (`seed` 0..1). */
    internal fun paintColor(i: Int, seed: Float): Int =
        if (rbMask and (RB_PAINT shl i) != 0L) rainbow((seed + i * 0.17f) % 1f) else paintCols[i]

    /** Duha v bublinach: odstin podle klavesy, nad kterou se otviraji. */
    internal fun tintBubbles(cx: Float) {
        if (rbMask and (RB_POPUP or RB_ALTS) == 0L) return
        val c = rainbow(cx / max(1f, width.toFloat()))
        if (rbMask and RB_POPUP != 0L) { popupFill = c; popupFg = textOn(c) }
        if (rbMask and RB_ALTS != 0L) { altsFill = c; altsFg = textOn(c) }
    }

    private fun readRainbow(s: Settings) {
        var m = 0L
        var m2 = 0L
        val j = s.json
        fun on(key: String) = j.optString(key) == Theme.RAINBOW
        fun first(key: String, bit: Long): Boolean = on(key).also { if (it) m = m or bit }
        fun second(key: String, bit: Long): Boolean = on(key).also { if (it) m2 = m2 or bit }
        val one = Theme.RAINBOW_COLORS[0]
        val two = Theme.RAINBOW_COLORS[3]
        if (j.optString("theme") == "custom") {
            first("custom_key", RB_KEY)
            first("custom_text", RB_TEXT)
            if (on("custom_background")) bgRainbow = true
        }
        first("accent_color", RB_ACCENT)
        if (first("outline_color", RB_OUTLINE)) outlineCol = one
        if (first("digit_key_color", RB_DIGIT_KEY)) digitKeyCol = one
        if (first("digit_text_color", RB_DIGIT_TEXT)) digitTextCol = one
        if (first("digit_outline_color", RB_DIGIT_OUTLINE)) digitOutlineCol = one
        if (first("neon_color", RB_NEON)) neon = one
        if (s.keyGlow.not() && first("tap_key_color", RB_PLAIN)) plainTap = one
        if (first("tap_text_color", RB_TAP_TEXT)) tapTextCol = one
        if (first("outline_tap_color", RB_TAP_OUTLINE)) outlineTapCol = one
        if (first("trace_key_color", RB_TRACE_KEY)) passedKeyCol = one
        if (first("trace_outline_color", RB_TRACE_OUTLINE)) traceOutCol = one
        if (first("trace_text_color", RB_TRACE_TEXT)) traceTextCol = one
        if (first("outline_passed_color", RB_DONE_OUTLINE)) outlinePassedCol = one
        if (first("passed_text_color", RB_DONE_TEXT)) passedTextCol = one
        if (first("hint_color", RB_HINT)) hintColor = one
        if (first("tap_hint_color", RB_TAP_HINT)) tapHintCol = one
        if (first("trace_hint_color", RB_TRACE_HINT)) traceHintCol = one
        if (first("passed_hint_color", RB_DONE_HINT)) doneHintCol = one
        if (first("char_outline_color", RB_CHAR_OUTLINE)) charOutlineCol = one
        if (first("digit_char_outline_color", RB_DIGIT_CHAR_OUTLINE)) digitCharOutlineCol = one
        first("popup_color", RB_POPUP)
        first("alts_color", RB_ALTS)
        first("trail_color", RB_TRAIL)
        for (i in 0 until 6) first("paint_color${i + 1}", RB_PAINT shl i)
        if (second("digit_key_color2", RB2_DIGIT_KEY)) digitKeyCol2 = two
        if (second("digit_text_color2", RB2_DIGIT_TEXT)) digitTextCol2 = two
        if (second("digit_outline_color2", RB2_DIGIT_OUTLINE)) digitOutlineCol2 = two
        if (second("tap_text_color2", RB2_TAP_TEXT)) tapTextCol2 = two
        if (second("outline_tap_color2", RB2_TAP_OUTLINE)) outlineTapCol2 = two
        if (second("trace_key_color2", RB2_TRACE_KEY)) traceKeyCol2 = two
        if (second("trace_outline_color2", RB2_TRACE_OUTLINE)) traceOutCol2 = two
        if (second("trace_text_color2", RB2_TRACE_TEXT)) traceTextCol2 = two
        if (second("passed_text_color2", RB2_DONE_TEXT)) passedTextCol2 = two
        if (second("outline_passed_color2", RB2_DONE_OUTLINE)) outlinePassedCol2 = two
        if (second("glow_color2", RB2_GLOW)) glowCol2 = two
        if (second("trail_color2", RB2_TRAIL)) trailCol2 = two and 0x00FFFFFF
        rbMask = m
        rb2Mask = m2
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

    internal fun rainbow(f: Float): Int {
        hsv[0] = 280f * f.coerceIn(0f, 1f)
        hsv[1] = 0.85f
        hsv[2] = 1f
        return Color.HSVToColor(hsv)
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
    /** Druha barva po stavech: stridani klaves, nebo prechod uvnitr klavesy. */
    internal var restNext = false
    private var tapNext = false
    private var swipeGrad = false
    internal var doneGrad = false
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
    /** Stopa "Kresleni": misto vybarveni celych klaves zustava po prstu tenka cara jen na klavesach. */
    internal var traceDraw = false
    internal val drawnPath = Path()
    /** "Kresleni": cara prstu je jeste ziva; po zvednuti od kdy (ms) dobiha jeji vydrz. */
    private var drawnLive = false
    private var drawnEndAt = 0L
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
    internal var savedYellowLeft: LinearGradient? = null
    internal var savedYellowRight: LinearGradient? = null
    internal var savedBlueLeft: LinearGradient? = null
    internal var savedBlueRight: LinearGradient? = null
    /** Hlaska o zkopirovane citlive informaci: zacatek (0 = nic), zare po stranach a oranzovy zamek ve mezerniku. */
    internal var sensitiveStart = 0L
    internal var sensitiveText = ""
    internal var copiedStart = 0L
    internal var copiedText = ""
    internal var copiedLeft: LinearGradient? = null
    internal var copiedRight: LinearGradient? = null
    internal val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    internal var glowLeft: LinearGradient? = null
    internal var glowRight: LinearGradient? = null
    internal var drawShadow = true
    internal var drawHints = true
    internal var drawTrailEnabled = true
    private var showPreview = true
    internal var keyRadius = 10f * density
    internal val shadowOffset = 1.5f * density
    internal var fontScale = 1f
    private var gapDp = 5
    private var rowGapDp = 8
    private var showDivider = true
    private var textPercent = 100
    internal var glowFillStyle = false
    internal var glitchEffect = false
    internal var ghostEffect = false
    internal var orbitEffect = false
    internal var plasmaEffect = false
    internal var plasma: PlasmaFx? = null
    /** Shadery Neon (zare) a Vybuch (jiskry a kusy); vytvori se jednou, selze-li preklad, efekt se tise nekresli. */
    private var glowFx: GlowFx? = null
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
    private var effectSig = ""
    internal var paintUndoSlot = -1
    private var paintUndoSrc = 0
    private var paintUndoIdx = -1
    private var paintUndoAt = 0L
    private var paintUndoHold = 0
    private var paintUndoNext = 0
    // Barva znaku uspesneho slova (animace po tahu) a po klepnuti (0 = automaticky / vypnuto).
    internal var passedTextCol = 0
    internal var tapTextCol = 0
    private val wake = Runnable { invalidate() }
    // Barvy cislic, druha barva klaves a pozadi (0 = vypnuto / automaticky); shadery se stavi jen pri zmene.
    internal var digitTextCol = 0
    internal var digitKeyCol = 0
    internal var keyCol2 = 0
    private var bgCol2 = 0
    internal var keyRainbow = false
    private var bgRainbow = false
    internal var textRainbow = false
    // Druha barva efektu po klepnuti (0 = vypnuto) a prepinac stridani; barva se vybira pri klepnuti, ne v onDraw.
    internal var neon2 = 0
    internal var neon2Rainbow = false
    // Obrys klaves (0 = bez obrysu / bez zmeny); prechod obrysu se stavi jen pri zmene (updateMetrics).
    internal var outlineOn = false
    internal var outlineCol = 0
    internal var outlineCol2 = 0
    internal var outlineRainbow = false
    private var digitOutlineRainbow = false
    internal var outlineTapCol = 0
    private var outlineTapCol2 = 0
    private var tapTextCol2 = 0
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
    internal var labelExtra = 0f
    internal var digitExtra = 0f
    internal var passedKeyCol = 0
    internal var shiftScale = 0.75f
    internal var shiftNeedsFrame = false
    // Zacatek prechodu druhe barvy: 0 shora, 1 zdola, 2 zleva, 3 zprava (pozadi, klavesy, cisla, znaky, obrysy).
    private var bgDir = 0
    internal var keyDir = 0
    private var digitKeyDir = 0
    private var textDir = 0
    private var digitTextDir = 0
    private var outlineDir = 0
    private var bgShader: LinearGradient? = null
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
    private var numberRow = false
    // Poloha male napovedy: x 0 = vlevo .. 1 = vpravo, y 0 = nahore .. 1 = dole.
    internal var hintX = 1f
    internal var hintY = 0f
    private var hintOverride = false
    // Poloha hlavniho znaku na klavese: 0..1, 0,5 = uprostred.
    internal var labelX = 0.5f
    internal var labelY = 0.5f
    private var labelOverride = false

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
        for (k in keys) if (k.hint.isNotEmpty() && k.holdMacro == null) anyHint = true
        if (hintFocus && !anyHint) hintSample = keys.firstOrNull { it.kind == KIND_CHAR }
    }

    private fun loadKeyFont(name: String, weight: Int): Typeface {
        if (name == "system" || name.isBlank()) return weightFace(weight)
        val file = KeyFonts.file(context.assets, name, weight)
        fontCache[file]?.let { return it }
        return try { Typeface.createFromAsset(context.assets, "fonts/$file").also { fontCache[file] = it } } catch (_: Throwable) { weightFace(weight) }
    }
    /** Sila barvy otaceneho pismene: pri otaceni zpet plynule mizi do vychozi barvy. */
    internal fun flipStrength(k: Key, now: Long): Float {
        val up = abs(k.flipTarget) / 10f * 30L
        val back = now - k.flipAt - up - 250L
        return if (back <= 0f) 1f else (1f - back / up).coerceIn(0f, 1f)
    }

    /** Rotace pismenka po uspesnem tahu (styl "otoceni"): cil 90-180 stupnu na jednu stranu, krok 10 stupnu, vydrz 0,25 s, zpet. */
   internal fun flipRotation(k: Key, now: Long): Float {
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

    /** Barva pismene pri otoceni po uspesnem tahu: barva pismen po tahu (a druha barva se s ni strida po pismenech). */
    internal fun flipColor(k: Key): Int = when {
        glowRainbow -> rainbow(k.flipMix)
        glowCol2 != 0 && doneGrad -> if (glow2Rainbow) rainbow(k.flipMix) else mixArgb(glowColor, glowCol2, k.flipMix)
        glowCol2 != 0 -> if (k.flipIdx % 2 == 0) glowColor else glowCol2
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
        val s = look ?: RustBridge.settings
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
        flyPosX = s.wordX
        flyPosY = s.wordY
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
        traceDraw = s.trailExtra == "draw"
        if (!traceDraw) { drawnLive = false; drawnEndAt = 0L }
        drawnPaint.color = Theme.parse(s.traceKeyColor, 0).let { if (it == 0) theme.accent else it }
        drawnPaint.strokeWidth = (1.5f + s.trailWidthDp * 1.1f) * density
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
        // Bez efektu plati vlastni barva klavesy; druha barva funguje i bez ni (nenapadny zaklad).
        plainTap = if (s.keyGlow) 0 else Theme.parse(s.tapKeyColor, 0)
        if (!s.keyGlow && plainTap == 0 && (neon2 != 0 || neon2Rainbow)) plainTap = Theme.blend(theme.background, theme.text, 0.2f)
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
        readRainbow(s)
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
        baseKey = theme.key
        baseText = theme.text
        keyAccent = theme.accent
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
        digitKeyShader = if (digitKeyCol2 != 0 && !restNext) gradShader(if (digitKeyCol != 0) digitKeyCol else theme.key, digitKeyCol2, rb2Mask and RB2_DIGIT_KEY != 0L, digitKeyDir, kw, kh) else null
        digitTextShader = if (digitTextCol2 != 0 && !restNext && labelSize > 0f) gradShader(if (digitTextCol != 0) digitTextCol else theme.text, digitTextCol2, rb2Mask and RB2_DIGIT_TEXT != 0L, digitTextDir, tw, th) else null
        // Druhe barvy po klepnuti a neonu: prechod uvnitr jedne klavesy (shora dolu).
        tapTextShader = if (tapTextCol2 != 0 && !tapNext && labelSize > 0f) gradShader(if (tapTextCol != 0) tapTextCol else theme.text, tapTextCol2, rb2Mask and RB2_TAP_TEXT != 0L, 0, tw, th) else null
        tapOutShader = if (outlineTapCol2 != 0 && !tapNext) gradShader(if (outlineTapCol != 0) outlineTapCol else theme.accent, outlineTapCol2, rb2Mask and RB2_TAP_OUTLINE != 0L, 0, kw, kh) else null
        val plainNeon = !(paintEffect || glitchEffect || ghostEffect || orbitEffect || popEffect || plasmaEffect || cutEffect)
        neonShader = when {
            neon2 == 0 || neon2Rainbow || tapNext -> null
            !neonEnabled -> if (plainTap != 0) gradShader(plainTap, neon2, false, 0, kw, kh) else null
            plainNeon -> gradShader(neon, neon2, false, 0, kw, kh)
            else -> null
        }
        // Prechod pri tahu a po uspesnem tahu: jen kdyz jsou zadane obe barvy daneho prvku.
        traceKeyShader = if (swipeGrad && passedKeyCol != 0 && traceKeyCol2 != 0) gradShader(passedKeyCol, traceKeyCol2, rb2Mask and RB2_TRACE_KEY != 0L, keyDir, kw, kh) else null
        traceOutShader = if (swipeGrad && traceOutCol != 0 && traceOutCol2 != 0) gradShader(traceOutCol, traceOutCol2, rb2Mask and RB2_TRACE_OUTLINE != 0L, outlineDir, kw, kh) else null
        traceTextShader = if (swipeGrad && traceTextCol != 0 && traceTextCol2 != 0 && labelSize > 0f) gradShader(traceTextCol, traceTextCol2, rb2Mask and RB2_TRACE_TEXT != 0L, textDir, tw, th) else null
        doneKeyShader = if (doneGrad && !glowRainbow && glowCol2 != 0) gradShader(glowColor, glowCol2, rb2Mask and RB2_GLOW != 0L, keyDir, kw, kh) else null
        doneOutShader = if (doneGrad && outlinePassedCol != 0 && outlinePassedCol2 != 0) gradShader(outlinePassedCol, outlinePassedCol2, rb2Mask and RB2_DONE_OUTLINE != 0L, outlineDir, kw, kh) else null
        doneTextShader = if (doneGrad && passedTextCol != 0 && passedTextCol2 != 0 && labelSize > 0f) gradShader(passedTextCol, passedTextCol2, rb2Mask and RB2_DONE_TEXT != 0L, textDir, tw, th) else null
        // Prechod uvnitr klavesy jen u obvodu; ostatni efekty druhou barvu strida / losuje (nextNeon).
        drawnRainbow = if (rbMask and RB_TRACE_KEY != 0L) LinearGradient(0f, 0f, max(1f, width.toFloat()), 0f, Theme.RAINBOW_COLORS, null, Shader.TileMode.CLAMP) else null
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
    internal fun mixArgb(a: Int, b: Int, t: Float): Int {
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
        if (!has2 || orbitEffect || neonShader != null) return mainNeon()
        // Glitch losuje barvu pri kazdem zablesku, ostatni efekty se po klepnuti stridaji.
        val second = if (glitchEffect) random.nextBoolean() else { neonToggle = !neonToggle; neonToggle }
        if (!second) return mainNeon()
        return if (neon2Rainbow) rainbow(random.nextFloat()) else neon2
    }

    private var neonToggle = false

    /** Barva efektu pro jedno klepnuti (u duhy nahodny odstin). */
    private fun mainNeon(): Int = if (rbMask and RB_NEON != 0L) rainbow(random.nextFloat()) else neon

    /** Bez efektu: barva dalsiho klepnuti (s druhou barvou "dalsi klavesa" se stridaji). */
    internal fun nextPlain(): Int {
        val main = if (rbMask and RB_PLAIN != 0L) rainbow(random.nextFloat()) else plainTap
        if ((neon2 == 0 && !neon2Rainbow) || neonShader != null) return main
        neonToggle = !neonToggle
        if (!neonToggle) return main
        return if (neon2Rainbow) rainbow(random.nextFloat()) else neon2
    }

    /** Druha barva k `first` (barva efektu <-> druha barva); u duhy nahodny odstin. */
    private fun makePlasma(): PlasmaFx? = try {
        PlasmaFx()
    } catch (_: Throwable) {
        null
    }

    /** Duch: kazda ze ctyr vln dostane nahodne jednu ze dvou barev (bez druhe barvy vsechny barvu efektu). */
    internal fun startGhost(k: Key, at: Long) {
        val main = mainNeon()
        k.neonCol = main
        k.ghostCol2 = otherNeon(main)
        k.ghostMask = if (k.ghostCol2 == main) 0 else random.nextInt(16)
        k.ghostAt = at
    }

    internal fun otherNeon(first: Int): Int {
        if (neon2 == 0 && !neon2Rainbow) return first
        return if (first == neon) (if (neon2Rainbow) rainbow(random.nextFloat()) else neon2) else neon
    }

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
    private var eraseStrength = 0f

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
    private var layoutShape: String? = null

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
        // Nahled: kdyz se meni jen vzhled (barvy, obrysy, pismo...) a klavesy zustavaji na mistech, rozehrana
        // ukazka bezi dal; jinak by ji kazda zmena barvy pri vyberu zastavila v pulce.
        var layoutJson: String? = null
        if (preview && !rowEditMode) {
            val t = sampleKey
            if (sampleRow.isEmpty() && t == null) {
                layoutJson = try {
                    RustBridge.layout(width, height, mode, !previewTouch, null)
                } catch (_: Throwable) {
                    null
                }
            }
            val key = if (t == null) "" else "${t.w},${t.h},${t.vw},${t.vx - t.x},${t.label},${t.alts},$sampleMargin"
            val shape = "$width,$height,$mode,$previewTouch,$keyWidthDp,$sampleRow,$key,$layoutJson"
            if (shape == layoutShape && keys.isNotEmpty()) {
                resolveMacros()
                applyLocks()
                updateMetrics()
                updateHintInfo()
                invalidate()
                return
            }
            layoutShape = shape
        } else {
            layoutShape = null
        }
        // Zmena velikosti dvema prsty prestavuje klavesy behem gesta: to se zrusit nesmi.
        if (!pinching) cancelTouch()
        previewKey = null
        trailCount = 0
        glowCount = 0
        flyCount = 0
        clearGlitch()
        popupKey = null
        altsDemo = false
        handler.removeCallbacksAndMessages(demoToken)
        // Zruseny snimek ukazky s bodem uz nepobezi: bez tohoto by fingerRunning zustal true a ukazka se nikdy znovu nespustila.
        fingerRunning = false
        fingerShown = false
        fingerHeld = false
        closeMenu()
        if (sampleRow.isNotEmpty()) {
            loadSampleRow()
            return
        }
        if (sampleKey != null) {
            loadSampleKey()
            return
        }
        val parsed = ArrayList<Key>(48)
        numberRow = false
        try {
            // Zkusebni rezim nahledu registruje geometrii pro swipe (preview = false -> Rust si ji zapamatuje).
            val root = JSONObject(layoutJson ?: RustBridge.layout(width, height, mode, preview && !previewTouch, if (rowEditMode) editOffsets else null))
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
        keys = adjusted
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
        applyLocks()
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

    /** Jedna rada klaves pres celou sirku, uprostred vysky (pohled je vysoky jako dve klavesy); bez maker a napoved. */
    private fun loadSampleRow() {
        numberRow = false
        unitW = width / sampleRow.length.toFloat()
        rowH = height / 2f
        keys = sampleRow.mapIndexed { i, c ->
            Key(i * unitW, rowH / 2f, unitW, rowH, i * unitW, unitW, c.lowercaseChar().code, KIND_CHAR, c.uppercase(), "", c.toString())
        }
        rowCount = 1
        rowTops[0] = rowH / 2f
        for ((i, k) in keys.withIndex()) {
            k.odd = i % 2 == 1
            k.paintId = -2 - i
        }
        if (glowSide.size != keys.size) glowSide = IntArray(keys.size) { -1 }
        updateMetrics()
        updateHintInfo()
        invalidate()
    }

    private fun loadSampleKey() {
        val t = sampleKey ?: return
        val m = sampleMargin.toFloat()
        numberRow = false
        unitW = t.w
        rowH = t.h
        keys = listOf(Key(m, m, t.w, t.h, m + (t.vx - t.x), t.vw, t.code, KIND_CHAR, t.label, t.alts, t.desc, t.src))
        rowCount = 1
        rowTops[0] = m
        if (glowSide.size != 1) glowSide = IntArray(1) { -1 }
        updateMetrics()
        updateHintInfo()
        invalidate()
    }

    /** Klavesa pismene `code` na `position`-tem miste slova (v ukazkove rade se pismena opakuji), jinak prvni s nim; -1. */
    internal fun wordKeyIndex(code: Int, position: Int): Int {
        if (sampleRow.isNotEmpty() && position < keys.size && keys[position].code == code) return position
        for (i in keys.indices) if (keys[i].kind == KIND_CHAR && keys[i].code == code) return i
        return -1
    }

    /**
     * Prida klavesam makra z `key_macros_hold` (podrzeni, s obrazkem makra z `macro_faces`);
     * makro, ktere uz neexistuje, klavesu nechava obycejnou.
     * Vola se jen pri nacteni rozlozeni (to bezi pri kazde zmene nastaveni i pri zobrazeni klavesnice), ne pri
     * kresleni ani klepnuti.
     */
    private fun resolveMacros() {
        val s = RustBridge.settings
        val hold = s.keyMacrosHold
        if (hold.size() == 0) {
            for (k in keys) {
                k.holdMacro = null
                k.macroFace = 0
            }
        } else {
            val list = RustBridge.macros()
            val faces = s.macroFaces
            for (k in keys) {
                val holdId = if (k.kind == KIND_CHAR) hold.get(k.src, 0) else 0
                k.holdMacro = if (holdId > 0) list.firstOrNull { it.id == holdId.toLong() } else null
                // Obrazek patri makru (zvoleny pri jeho tvorbe).
                val shown = k.holdMacro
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
        copiedLeft = LinearGradient(0f, 0f, edge, 0f, COPIED_GREEN, COPIED_GREEN and 0x00FFFFFF, Shader.TileMode.CLAMP)
        copiedRight = LinearGradient(w.toFloat(), 0f, w - edge, 0f, COPIED_GREEN, COPIED_GREEN and 0x00FFFFFF, Shader.TileMode.CLAMP)
        savedYellowLeft = LinearGradient(0f, 0f, edge, 0f, SAVED_YELLOW, SAVED_YELLOW and 0x00FFFFFF, Shader.TileMode.CLAMP)
        savedYellowRight = LinearGradient(w.toFloat(), 0f, w - edge, 0f, SAVED_YELLOW, SAVED_YELLOW and 0x00FFFFFF, Shader.TileMode.CLAMP)
        savedBlueLeft = LinearGradient(0f, 0f, edge, 0f, SAVED_BLUE, SAVED_BLUE and 0x00FFFFFF, Shader.TileMode.CLAMP)
        savedBlueRight = LinearGradient(w.toFloat(), 0f, w - edge, 0f, SAVED_BLUE, SAVED_BLUE and 0x00FFFFFF, Shader.TileMode.CLAMP)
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

    /** Svisla poloha delici cary mezi radou cislic a pismeny (stejna pro kresleni i pro blikani ukazky). */
    internal fun dividerY(): Float {
        val shift = (labelY - 0.5f) * 2f * max(0f, (rowH - 2f * padY) / 2f - labelSize * 0.36f - 2f * density)
        return (rowTops[0] + rowTops[1] + rowH) / 2f + shift
    }

    /** Draha prstu pro "Kresleni"; po zvednuti prstu zustava posledni a doznivaji s ni klavesy. */
    private fun buildDrawnPath() {
        val n = if (touchMode == T_SWIPE) sampleCount else if (trailHeld) trailCount else 0
        if (n < 2) {
            if (drawnLive) {
                drawnLive = false
                drawnEndAt = SystemClock.uptimeMillis()
            }
            return
        }
        drawnLive = true
        drawnPath.rewind()
        drawnPath.moveTo(samples[0], samples[1])
        for (i in 1 until n) drawnPath.lineTo(samples[i * 3], samples[i * 3 + 1])
    }

    /** Cara "Kresleni" pres cele pozadi i klavesy: drzi DRAWN_HOLD_MS po zvednuti prstu a pak vybledne. */
    private fun drawDrawnLine(canvas: Canvas, now: Long) {
        if (!(traceOn && traceDraw)) return
        var a = 1f
        if (!drawnLive) {
            if (drawnEndAt == 0L) return
            val t = now - drawnEndAt
            if (t >= DRAWN_HOLD_MS + DRAWN_FADE_MS) {
                drawnEndAt = 0L
                return
            }
            if (t < DRAWN_HOLD_MS) frameWake = min(frameWake, DRAWN_HOLD_MS - t)
            else {
                a = 1f - (t - DRAWN_HOLD_MS) / DRAWN_FADE_MS.toFloat()
                frameAnimating = true
            }
        }
        val full = drawnPaint.alpha
        drawnPaint.alpha = (full * a).toInt().coerceIn(0, 255)
        if (rbMask and RB_TRACE_KEY != 0L) drawnPaint.shader = drawnRainbow
        canvas.drawPath(drawnPath, drawnPaint)
        drawnPaint.shader = null
        drawnPaint.alpha = full
    }

    private fun drawKeys(canvas: Canvas) {
        if (traceOn && traceDraw) buildDrawnPath()
        drawBackdrop(canvas)
        drawSensitiveGlow(canvas, SystemClock.uptimeMillis())
        drawCopiedGlow(canvas, SystemClock.uptimeMillis())
        val now = SystemClock.uptimeMillis()
        frameAnimating = false
        frameWake = Long.MAX_VALUE
        // Az po vynulovani frameAnimating, at se bliknuti po pridani slova prekresluje samo.
        drawSavedGlow(canvas, SystemClock.uptimeMillis())
        framePaintLive = false
        if (paintEffect) for (i in 0 until PAINT_SLOTS) if (paintIdx[i] >= 0) framePaintLive = true
        val radius = keyRadius
        val upper = shiftState != SHIFT_OFF && mode == MODE_LETTERS

        if (numberRow && showDivider && rowCount > 1) {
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
        drawDrawnLine(canvas, now)

        drawGhosts(canvas, now, radius)
        drawHintPass(canvas, now, radius)
        drawPositionLocks(canvas)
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
                // Bez efektu se klavesa jen prebarvi, zadna zare kolem.
                if (!neonEnabled || gk.neonAt == 0L || (gk.kind != KIND_CHAR && gk.kind != KIND_SPACE)) continue
                val ga = neonAmount(gk, now)
                if (ga <= 0f) continue
                val gcx = gk.vx + gk.vw / 2f
                applyRainbow(gcx)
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
                applyRainbow(gcx)
                    val gcy = gk.y + gk.h / 2f
                    val ghw = gk.vw / 2f - padX
                    val ghh = gk.h / 2f - padY
                    val gc = (swipeGlowCol(ga, -1, gcx) and 0x00FFFFFF) or 0xFF000000.toInt()
                    gfx.draw(canvas, gcx - ghw - gpad, gcy - ghh - gpad, 2f * (ghw + gpad), 2f * (ghh + gpad), radius, gpad, ga, gc)
                }
            }
        }
    }

    /** Vrstvy nad klavesami: stopa, bublina, nabidka, diktovani. */
    private fun drawOverlays(canvas: Canvas, now: Long, radius: Float) {
        if (frameSpotOn) drawSpot(canvas, now, radius)
        if (drawGlitch(canvas, now)) frameAnimating = true
        if (drawTrail(canvas, now)) frameAnimating = true
        if (drawBurst(canvas, now)) frameAnimating = true
        if (drawPreview(canvas, now)) frameAnimating = true
        drawArrowFlight(canvas, now, theme.text)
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
        if (drawCopiedNotice(canvas, now)) frameAnimating = true
        if (fingerShown) drawFinger(canvas, fingerPaint, fingerX, fingerY, density * fingerScale, theme.accent, fingerHeld, fingerTap)
        drawFly(canvas, now)
        if (drawVoice(canvas)) frameAnimating = true
    }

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
            } else if (paintSrc[i] == k.paintId) {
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
        paintSrc[slot] = k.paintId
        paintIdx[slot] = paintNext
        paintAt[slot] = now
        paintHold[slot] = PAINT_MIN_MS + random.nextInt(PAINT_SPAN_MS + 1)
        paintNext = (paintNext + 1) % paintCount
    }

    internal fun markPassed(k: Key) {
        if (!k.passed) k.passSeq = passCounter++
        k.passed = true
    }

    /** Barva pismene uspesneho slova: sude pismeno prvni barva, liche druha (ve vybarveni podle sloupce klavesy). */
    internal fun succPick(c1: Int, c2: Int, glow: Float, cx: Float): Int {
        if (c2 == 0 || doneGrad) return c1
        val odd = if (glow > 0f) (glowHit and 1) == 1 else (cx / max(1f, width / 10f)).toInt() % 2 == 1
        return if (odd) c2 else c1
    }

    /** Barva klavesy `k` pri tahu: sude klavesy prvni barva, liche druha (kdyz je zadana). */
    internal fun passAlt(k: Key, c1: Int, c2: Int): Int = if (!swipeGrad && c2 != 0 && (k.passSeq and 1) == 1) c2 else c1

    /** Tah misto klepnuti: vrati posledni obarveni. */
    internal fun undoPaint(k: Key) {
        val slot = paintUndoSlot
        if (slot < 0 || paintSrc[slot] != k.paintId || paintIdx[slot] < 0) return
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
    internal fun swipeGlowCol(glow: Float, fillSide: Int, cx: Float): Int = when {
        glowRainbow && glow > 0f -> rainbow(if (glowCount > 1) glowHit / (glowCount - 1f) else 0f)
        glowRainbow && fillSide >= 0 -> rainbow(cx / max(1f, width.toFloat()))
        glowRainbow -> glowColor
        glowCol2 != 0 && !doneGrad && glow > 0f -> if (glowHit % 2 == 0) glowColor else glowCol2
        glowCol2 != 0 && !doneGrad && fillSide >= 0 -> if ((cx / max(1f, width / 10f)).toInt() % 2 == 0) glowColor else glowCol2
        else -> glowColor
    }

    internal fun glowAmount(index: Int, now: Long): Float {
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
    internal fun neonAmount(k: Key, now: Long): Float {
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
            } else if (plainTap != 0 && (k.kind == KIND_CHAR || k.kind == KIND_SPACE)) {
                k.neonCol = nextPlain()
                k.neonAt = -1L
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
                        handler.removeCallbacks(arrowRun)
                        hideUndoArrow()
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
