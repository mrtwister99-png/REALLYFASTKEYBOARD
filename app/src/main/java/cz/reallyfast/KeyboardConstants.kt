package cz.reallyfast

// Konstanty klavesnice (casy animaci, druhy klaves a dotyku, velikosti), sdilene soubory s jejim kreslenim.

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
internal const val PUNCT_CHARS = ".,?!:;-_()/@#&+*\"'=%"

internal const val KIND_CHAR = 0
internal const val KIND_SHIFT = 1
internal const val KIND_BACKSPACE = 2
internal const val KIND_MODE = 3
internal const val KIND_ENTER = 4
internal const val KIND_SPACE = 5
internal const val KIND_EMOJI = 7

internal const val CODE_SYMBOLS = -3
internal const val CODE_LETTERS = -4
internal const val CODE_SYMBOLS2 = -5

internal const val MODE_LETTERS = 0
internal const val MODE_SYMBOLS = 1
internal const val MODE_SYMBOLS2 = 2

internal const val SHIFT_OFF = 0
internal const val SHIFT_ONCE = 1
internal const val SHIFT_CAPS = 2

internal const val ENTER_DEFAULT = 0
internal const val ENTER_SEARCH = 1
internal const val ENTER_SEND = 2
internal const val ENTER_NEXT = 3
internal const val ENTER_DONE = 4

internal const val PRESS_ANIM_MS = 80f
internal const val RELEASE_ANIM_MS = 140f
internal const val PREVIEW_IN_MS = 60f
internal const val PREVIEW_OUT_MS = 90f
/** Za jak dlouho konec ocasu dojede tam, kde byl prst (pri vychozi delce). */
internal const val TAIL_DELAY_MS = 850f
internal const val LOCKS_LABEL = 1
internal const val LOCKS_HINT = 2
internal const val ONLY_TAIL = 1
internal const val ONLY_TRACE = 2
internal const val ONLY_WORD = 3
/** Delka ohnive stopy. */
internal const val TRAIL_LENGTH_DP = 220f
/** Cara, carkovana a pixelova stopa jsou o tretinu delsi. */
internal const val LINE_TRAIL_LENGTH_DP = 293f
/** Nejvyssi pocet vzorku, ze kterych se stopa za prstem kresli. */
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
/** Polozka nabidky znaku, ktera vlozi makro klavesy. */
internal const val MACRO_ITEM = "\u0001"
/** Vejir znaku z okraje horni rady. */
internal const val T_FAN = 11
/** Podil vlny gumy: nabihani a vydrz (zbytek je vyblednuti), jako u vyplne po slovu. */
internal const val ERASE_IN = 0.5f
internal const val ERASE_HOLD = 0.67f
internal const val ERASE_ORANGE = 0xFFFF9F1C.toInt()
internal const val ERASE_RED = 0xFFFF2D2D.toInt()
internal const val ERASE_BLUE = 0xFF2D8CFF.toInt()
/** Barva zamceneho zamku a obrysu zamcene rady v uprave radku. */
internal const val LOCK_ON = 0xFFFFA726.toInt()
internal const val COPIED_GREEN = 0xFF22C55E.toInt()
internal const val COPIED_MS = 2600L
internal const val GHOST_BANNER_MS = 2800L
internal const val GHOST_IN_MS = 450L
internal const val GHOST_OUT_MS = 700L
/** Do kdy po otevreni nabidky maker se klep na jeji tlacitko bere jako dvojklep. */
internal const val MACRO_DOUBLE_TAP_MS = 400L
internal const val GHOST_EDGE = 0xD06D28D9.toInt()
/** Druha barva okraju ghost modu: strany se mezi obema prelevaji, kazda opacne. */
internal const val GHOST_EDGE2 = 0xD01E3A8A.toInt()
internal const val GHOST_PULSE_MS = 3600L
/** Pulz okraju bezi dlouho (az 15 minut), proto se prekresluje jen asi dvacetkrat za vterinu. */
internal const val GHOST_PULSE_STEP_MS = 50L
/** Jedno bliknuti po pridani slova (rozsviceni a zhasnuti); probehnou dve po sobe. */
internal const val SAVED_BLINK_MS = 650L
internal const val SAVED_GREEN = 0xFF22C55E.toInt()
internal const val SAVED_BLUE = 0xFF2D8CFF.toInt()

internal const val KIND_MACRO = 8

internal const val MENU_CLIPBOARD = 0
internal const val MENU_LANGUAGE = 1
internal const val MENU_SETTINGS = 2

/** Druh nabidky: rychla (drzeni ?123) nebo seznam maker. */
internal const val MENU_KIND_QUICK = 0
internal const val MENU_KIND_MACRO = 1
/** Nabidka Zpet po tahu z klavesy smazani nahoru. */
internal const val MENU_KIND_UNDO = 2

internal const val ICON_NONE = -1
internal const val ICON_CLIPBOARD = 1
internal const val ICON_GEAR = 2
internal const val ICON_BOLT = 3
internal const val ICON_LANGUAGE = 4

internal const val NEON_FADE_MS = 1800f
internal const val GLOW_MAX_LETTERS = 48
/** Kolik animaci drivejsich tahu dobiha vedle nove: ocas / jiskry / letici slovo, rozsvicena slova, cary Kresleni, kour na klavese. */
internal const val RUN_SLOTS = 3
internal const val GLOW_SLOTS = 5
internal const val DRAWN_SLOTS = 4
internal const val SMOKE_SLOTS = 3
// Styl "postupne": pismeno i startuje v i * STEP, plynule se rozsviti za RISE a zustane svitit;
// po rozsviceni posledniho a prodleve HOLD zhasnou vsechna naraz behem FADE.
/** Otoceni: doba na 10 stupnu a vydrz. */
internal const val FLIP_STEP_MS = 45L
internal const val FLIP_HOLD_MS = 500L
internal const val BLINK_STEP_MS = 320L
internal const val BLINK_RISE_MS = 650L
internal const val BLINK_HOLD_MS = 900L
internal const val BLINK_FADE_MS = 900L
internal const val HINT_MIN = -1f
internal const val HINT_MAX = 2f
// Efekt "glitch": 2-4 zablesky (55 ms svit, 45 ms pauza) dvou obrysu klavesy; nahodne hodnoty se losuji pri klepnuti.
internal const val GLITCH_SLOTS = 8
internal const val GLITCH_MAX_FLASHES = 4
internal const val GLITCH_ON_MS = 55L
internal const val GLITCH_PERIOD_MS = 100L
internal const val GLITCH_MIN_ANGLE = 30f
internal const val GLITCH_ANGLE_SPAN = 147f
// Posun kopie: nahodne 4-22 % rozmeru klavesy -> kopie vzdy z vetsiny prekryva klavesu.
internal const val GLITCH_MIN_SHIFT = 0.04f
internal const val GLITCH_MAX_SHIFT = 0.22f
// Efekt "barvy": klavesa drzi barvu 3,0-7,5 s a pak za 1,5 s vybledne; barva znaku po klepnuti drzi 2,5 s a vybledne za 0,4 s.
internal const val PAINT_SLOTS = 48
internal const val PAINT_FLOOD_MS = 420L
internal const val PAINT_MIN_MS = 3000
internal const val PAINT_SPAN_MS = 4500
internal const val PAINT_FADE_MS = 1500f
internal const val TAP_TEXT_MS = 2500L
internal const val TAP_TEXT_FADE_MS = 400f
internal const val PASSED_FADE_MS = 1200f
// Duch: dva pulzy po sobe; druhy vyrazi, az prvni dojede a zmizi.
internal const val GHOST_MS = 900L
internal const val GHOST_SECOND_MS = 970L
// Efekt Obvod: obrys o 2 dp tlustsi probehne obvodem od nahodneho bodu (RUN), chvili drzi (HOLD) a zhasne (FADE).
internal const val DRAWN_HOLD_MS = 2500L
/** Odjezd cary do klavesy Smazat: nejkratsi a nejdelsi doba. */
internal const val DRAWN_RIDE_MIN_MS = 500L
internal const val DRAWN_RIDE_MAX_MS = 1000L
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
/** Obvod: vyjeti ze stredu klavesy na hranu, cely okruh, chvilka klidu, zpetny okruh a navrat do stredu. */
internal const val ORBIT_IN_MS = 325L
internal const val ORBIT_RUN_MS = 1250L
internal const val ORBIT_HOLD_MS = 250L
internal const val ORBIT_BACK_MS = 1000L
internal const val ORBIT_OUT_MS = 325L
internal const val ORBIT_TOTAL_MS = ORBIT_IN_MS + ORBIT_RUN_MS + ORBIT_HOLD_MS + ORBIT_BACK_MS + ORBIT_OUT_MS
internal const val PLASMA_MS = 1700L

/** Informacni hlaska v mezerniku: rychlost posunu (dp za ms) a nejkratsi doba behu. */
internal const val INFO_DP_PER_MS = 0.14f
internal const val INFO_MIN_MS = 2600L
internal const val RING_MS = 450L
internal const val RING_BAD_MS = 800L
/** Cervene bliknuti cislicove rady, kdyz do ni najede tah. */
internal const val BAD_ROW_MS = 450L
internal const val BAD_ROW_RGB = 0x00FF3B30
internal const val BAD_TONE_MS = 160
internal const val TRAIL_BURST_MS = 800L
internal const val TRAIL_BURST_N = 32
// Efekt Vybuch: pismeno se rozprskne (BURST), chvili neni (GAP) a znovu se narodi (BORN); jiskry leti SPARK_MS.
internal const val POP_BURST_MS = 170L
internal const val POP_GAP_MS = 110L
internal const val POP_BORN_MS = 330L
// Jiskry vybuchu: kazda ma nahodny smer, rychlost, zpozdeni, dobu letu, zakriveni drahy a velikost (z popSeed).
internal const val POP_SPARK_MAX_DELAY_MS = 90
internal const val POP_SPARK_MIN_LIFE_MS = 260
internal const val POP_SPARK_LIFE_SPAN_MS = 480
internal const val POP_SPARK_END_MS = POP_SPARK_MAX_DELAY_MS + POP_SPARK_MIN_LIFE_MS + POP_SPARK_LIFE_SPAN_MS
internal const val POP_TOTAL_MS = POP_SPARK_END_MS.toLong()
// Horici cara: okno poslednich bodu stopy, doba dohoreni po zvednuti prstu a prodleva plamenu (zmena nahody).
internal const val FIRE_POINTS = 140
internal const val FIRE_OUT_MS = 1150f
internal const val FIRE_FLICKER_MS = 70L
internal const val FIRE_HOT = 0xFFFFE070.toInt()
internal const val FIRE_MID = 0xFFFF7A00.toInt()
internal const val FIRE_COLD = 0xFFB3200A.toInt()
// Styl "rez": po dopadu slovo chvili drzi, pak se kazde pismeno rozrizne (30-70 % vysky, nahodny sklon) a poloviny odpadnou.
// Casy Vybuchu, Rezu a Glitche plati ve zpomalenem case (viz slowed).
internal const val CUT_FLY_MS = 420L
internal const val CUT_GAP_MS = 140L
internal const val CUT_BORN_MS = 360L
internal const val CUT_TOTAL_MS = CUT_FLY_MS + CUT_GAP_MS + CUT_BORN_MS
// Styl "slovo": pismena vzletnou z klaves, slozi slovo, chvili drzi a vybledou.
internal const val FLY_MS = 600L
// Po slozeni slovo vyskoci na 1.5x a problikne (POP), pomalu se vrati na 100 % (SETTLE), pak zmizi.
internal const val FLY_POP_MS = 180L
internal const val FLY_SETTLE_MS = 1100L
internal const val FLY_HOLD_MS = FLY_POP_MS + FLY_SETTLE_MS
internal const val FLY_FADE_MS = 600L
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
internal const val FILL_IN_MS = 700L
internal const val FILL_HOLD_MS = 450L
internal const val FILL_OUT_MS = 1100L
/** Vyplni (styl Vypln) se skladani zpomalilo o ctvrt sekundy. */
internal const val FILL_SLOW_MS = 250L
/** Pixelious trva dele nez vybarveni: o tolik se prodlouzi skladani a drzeni. */
internal const val PIXEL_IN_EXTRA_MS = 500L
internal const val PIXEL_HOLD_EXTRA_MS = 100L
internal const val DEMO_POPUP_MS = 700L
internal const val DEMO_FONT_MS = 1800L
internal const val DEMO_TRAIL_POINTS = 36
internal const val DEMO_SWIPE_MS = 1600L
/** Jak dlouho banner "slovo ulozeno" projizdi pres mezernik. */
internal const val SAVED_BANNER_MS = 5200L
internal const val SENSITIVE_MS = 5200L
/** Jak dlouho je v mezerniku videt samocinna oprava, z toho najezd a zmizeni. */
internal const val FIX_SHOW_MS = 2000L
internal const val FIX_IN_MS = 140L
internal const val FIX_OUT_MS = 320L
/** Barvy slov opravy: svetlejsi pro tmavou klavesu, tmavsi pro svetlou. Pod timto kontrastem se vezme barva pisma. */
internal const val FIX_OLD = 0xFFFF6B6B.toInt()
internal const val FIX_NEW = 0xFF4ADE80.toInt()
internal const val FIX_OLD_DEEP = 0xFFB91C1C.toInt()
internal const val FIX_NEW_DEEP = 0xFF166534.toInt()
internal const val FIX_MIN_CONTRAST = 2.5f
internal const val DEMO_SWIPE_STEPS = 32
internal const val DEMO_ALTS_MS = 900L
internal const val DEMO_PRESS_STEP_MS = 230L
internal const val SPOT_MAX = 64
/** Doba, za kterou se svisla nabidka roztahne. */
internal const val STACK_MS = 140f
internal const val SPOT_MS = 1100L
internal const val SPOT_FILL = 0
internal const val SPOT_OUTLINE = 1
internal const val SPOT_LINE = 2
internal const val SPOT_SHADOW = 3
internal const val SPOT_BG = 4
/** Blikaji jen svisle strany klaves. */
internal const val SPOT_SIDES = 5
/** Blikaji samotne znaky. */
internal const val SPOT_TEXT = 6
/** Blikaji jen male napovedy na klavesach vybranych `spotPick`. */
internal const val SPOT_HINT = 7
/** Blikaji vodorovne strany klaves (horni a dolni hrana). */
internal const val SPOT_SIDES_X = 8
/** Blikaji jen rohy klaves: zaobleny roh a 10 % hrany od nej. */
internal const val SPOT_CORNERS = 9
/** Blikaji prazdna mista mezi klavesami v rade. */
internal const val SPOT_GAPS = 10
/** Blikaji prazdna mista (linky) mezi radami. */
internal const val SPOT_ROWGAPS = 11
internal const val BURST_MS = 450L
internal const val LABEL_BASE_DP = 19f
internal const val HINT_BASE_DP = 8.7f
internal const val ENTER_SPIN_MS = 520L
internal const val WHITE = 0xFFFFFFFF.toInt()
