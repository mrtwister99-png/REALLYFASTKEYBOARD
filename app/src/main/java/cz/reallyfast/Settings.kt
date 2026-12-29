@file:Suppress("SpellCheckingInspection")

package cz.reallyfast

import android.graphics.Color
import android.util.SparseIntArray
import org.json.JSONObject
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Pohled na nastaveni (JSON ze settings.json, ktery vlastni a validuje Rust).
 * Kotlin hodnoty jen cte; zmeny jdou vzdy pres RustBridge.setSettings().
 */
class Settings(val json: JSONObject) {
    val language: String get() = json.optString("language", "cs+en")
    val layout: String get() = json.optString("layout", "qwertz")
    val swipeEnabled: Boolean get() = json.optBoolean("swipe_enabled", true)
    val tapAdapt: Boolean get() = json.optBoolean("tap_adapt", true)
    val vibrationMs: Int get() = json.optInt("vibration_ms", 10)
    val soundEnabled: Boolean get() = json.optBoolean("sound_enabled", false)
    val soundStyle: String get() = json.optString("sound_style", "1")
    val soundVolume: Int get() = json.optInt("sound_volume", 100).coerceIn(10, 100)
    /** Delka ghost modu v minutach (5, 10 nebo 15). */
    val ghostMinutes: Int get() = json.optInt("ghost_minutes", 5)
    val keyHeightDp: Int get() = json.optInt("key_height_dp", 56)
    val barHeightDp: Int get() = json.optInt("bar_height_dp", 44).coerceIn(36, 64)
    val keyWidthDp: Int get() = json.optInt("key_width_dp", 0).let { if (it == 0) 0 else it.coerceIn(24, 48) }
    val keyFont: String get() = json.optString("key_font", "system")
    val trailWidthDp: Int get() = json.optInt("trail_width_dp", 4).coerceIn(1, 12)
    val trailLengthPercent: Int get() = json.optInt("trail_length_percent", 100).coerceIn(30, 200)
    /** Doba barev po klepnuti, na stope a u uspesneho slova v procentech vychozi doby. */
    val tapTimePercent: Int get() = json.optInt("tap_time_percent", 100).coerceIn(50, 400)
    val traceTimePercent: Int get() = json.optInt("trace_time_percent", 100).coerceIn(50, 400)
    val doneTimePercent: Int get() = json.optInt("done_time_percent", 100).coerceIn(50, 400)
    val theme: String get() = json.optString("theme", "dark")
    val accentColor: String get() = json.optString("accent_color", "#0080FF")
    val showNumberRow: Boolean get() = json.optBoolean("show_number_row", true)
    val showSuggestions: Boolean get() = json.optBoolean("show_suggestions", true)
    val autoCapitalize: Boolean get() = json.optBoolean("auto_capitalize", true)
    val doubleSpaceToPeriod: Boolean get() = json.optBoolean("double_space_to_period", true)
    val autoDiacritics: Boolean get() = json.optBoolean("auto_diacritics", true)
    val autoReplace: Boolean get() = json.optBoolean("auto_replace", true)
    val autosaveStyle: Boolean get() = json.optBoolean("autosave_style", true)
    /** Posuny radku (radkove vysky, od spodni rady, kladne = dolu); vzdy 5 hodnot. */
    val rowOffsets: FloatArray get() {
        val a = json.optJSONArray("row_offsets")
        return FloatArray(5) { a?.optDouble(it, 0.0)?.toFloat() ?: 0f }
    }
    /** Zamcene rady (od spodni rady): drzi svou polohu v editoru. */
    val rowLocks: BooleanArray get() {
        val a = json.optJSONArray("row_locks")
        return BooleanArray(5) { a?.optBoolean(it, false) ?: false }
    }
    val longPressDelayMs: Int get() = json.optInt("long_press_delay_ms", 250)
    val customBackground: String get() = json.optString("custom_background", "#111113")
    /** Barva klaves; prazdna = klavesy bez vyplne. */
    val customKey: String get() = json.optString("custom_key", "")
    val customText: String get() = json.optString("custom_text", "#F4F4F5")
    val gestureSpaceCursor: Boolean get() = json.optBoolean("gesture_space_cursor", true)
    val gestureDeleteWord: Boolean get() = json.optBoolean("gesture_delete_word", true)
    /** Hranice plne rychlosti natahovaciho mazani v sirkach klavesy od klavesy smazani. */
    val eraseFullAt: Float get() = json.optDouble("erase_full_at", 4.5).toFloat()
    /** Znaky vejire z leveho a praveho okraje horni rady (prazdne = vejir vypnuty). */
    val fanLeft: String get() = json.optString("fan_left", "+×÷=%")
    val fanRight: String get() = json.optString("fan_right", "()[]&")
    val gestureOneHand: Boolean get() = json.optBoolean("gesture_one_hand", true)
    /** Jednorucni rezim: -1 = u leveho okraje, 1 = u praveho, 0 = pres celou sirku. */
    val oneHandSide: Int get() = when (json.optString("one_hand", "off")) { "left" -> -1; "right" -> 1; else -> 0 }
    val gesturePinchResize: Boolean get() = json.optBoolean("gesture_pinch_resize", true)
    val clipboardEnabled: Boolean get() = json.optBoolean("clipboard_enabled", true)

    /** "off", "offline" nebo "system"; jine hodnoty Rust nepropusti. */
    val voiceEngine: String get() = json.optString("voice_engine", "off")
    val voiceInput: Boolean get() = json.optBoolean("voice_input", true)
    /** Diktovani podrzenim Enteru ridi voice_input, tlacitkem v liste vedle schranky voice_button. */
    val voiceByEnter: Boolean get() = voiceInput
    val voiceByButton: Boolean get() = json.optBoolean("voice_button", true)
    val voiceSilenceDs: Int get() = json.optInt("voice_silence_ds", 0)
    /** Ticho, po kterem skonci poslech; 0 v nastaveni = vychozi 3 s. */
    val voiceSilenceMs: Long get() = if (voiceSilenceDs > 0) voiceSilenceDs * 100L else 3000L

    // Vzhled
    val keyPopup: Boolean get() = json.optBoolean("key_popup", true)
    val keyHints: Boolean get() = json.optBoolean("key_hints", true)
    val keyShadow: Boolean get() = json.optBoolean("key_shadow", false)
    val keyRadiusDp: Int get() = json.optInt("key_radius_dp", 10)
    val animations: Boolean get() = json.optBoolean("animations", true)
    val swipeTrail: Boolean get() = json.optBoolean("swipe_trail", true)
    /** Vzhled stopy: "line" (cara) nebo "fire" (horici cara se stopami, ktere dohori). */
    val trailStyle: String get() = json.optString("trail_style", "line")
    val swipeGlow: Boolean get() = json.optBoolean("swipe_glow", true)
    val keyGlow: Boolean get() = json.optBoolean("key_glow", true)
    // Poloha napovedy: 0..1 = uvnitr klavesy, -1..2 = az za okraj (viz KeyboardView.drawHint).
    val keyHintX: Float get() = json.optDouble("key_hint_x", 1.0).toFloat().coerceIn(-1f, 2f)
    val keyHintY: Float get() = json.optDouble("key_hint_y", 0.0).toFloat().coerceIn(-1f, 2f)
    /** Prazdny retezec = automaticka barva napovedy podle motivu. */
    val hintColor: String get() = json.optString("hint_color", "")
    val tapHintColor: String get() = json.optString("tap_hint_color", "")
    val traceHintColor: String get() = json.optString("trace_hint_color", "")
    val passedHintColor: String get() = json.optString("passed_hint_color", "")
    val hintPercent: Int get() = json.optInt("hint_percent", 100).coerceIn(60, 180)
    /** Efekt po klepnuti: "neon", "glitch", "paint", "ghost", "orbit" nebo "pop". */
    val tapEffect: String get() = json.optString("tap_effect", "neon")
    val neonColor: String get() = json.optString("neon_color", "#0080FF")

    /** Druha barva efektu po klepnuti: prazdny retezec = jen jedna barva, "rainbow" = nahodny odstin. */
    val tapKeyColor: String get() = json.optString("tap_key_color", "")
    val neonColor2: String get() = json.optString("neon_color2", "")
    val glowColor: String get() = json.optString("glow_color", "#0080FF")
    val glowStyle: String get() = json.optString("glow_style", "neon")
    val keyGapDp: Int get() = json.optInt("key_gap_dp", 5).coerceIn(0, 10)
    val rowGapDp: Int
        get() {
            val v = json.optInt("row_gap_dp", -1)
            return (if (v < 0) (keyGapDp * 1.6f).roundToInt() else v).coerceIn(2, 16)
        }
    /** Prazdny retezec = automaticka barva podle motivu. */
    val popupColor: String get() = json.optString("popup_color", "")
    val altsColor: String get() = json.optString("alts_color", "")
    val numberDivider: Boolean get() = json.optBoolean("number_divider", true)
    val keyTextPercent: Int get() = json.optInt("key_text_percent", 100).coerceIn(70, 200)
    /** Barvy cislic a druhe barvy klaves / pozadi: prazdny retezec = automaticky / vypnuto. */
    val trailColor: String get() = json.optString("trail_color", "")
    val textColor2: String get() = json.optString("text_color2", "")
    val digitTextColor: String get() = json.optString("digit_text_color", "")
    val digitKeyColor: String get() = json.optString("digit_key_color", "")
    val keyColor2: String get() = json.optString("key_color2", "")
    val digitKeyColor2: String get() = json.optString("digit_key_color2", "")
    val digitTextColor2: String get() = json.optString("digit_text_color2", "")
    val bgGradDir: String get() = json.optString("bg_grad_dir", "top")
    val keyGradDir: String get() = json.optString("key_grad_dir", "top")
    val digitKeyGradDir: String get() = json.optString("digit_key_grad_dir", "top")
    val textGradDir: String get() = json.optString("text_grad_dir", "top")
    val digitTextGradDir: String get() = json.optString("digit_text_grad_dir", "top")
    val outlineGradDir: String get() = json.optString("outline_grad_dir", "top")
    val backgroundColor2: String get() = json.optString("background_color2", "")
    val paintColor1: String get() = json.optString("paint_color1", "#0080FF")
    val paintColor2: String get() = json.optString("paint_color2", "#FF5100")
    val paintColor3: String get() = json.optString("paint_color3", "#6A02E8")
    val paintColor4: String get() = json.optString("paint_color4", "#22C55E")
    val paintColor5: String get() = json.optString("paint_color5", "#FFD60A")
    val paintColor6: String get() = json.optString("paint_color6", "#EC4899")
    /** Poloha hlavniho znaku na klavese: 0..1, 0,5 = uprostred. */
    val keyLabelX: Float get() = json.optDouble("key_label_x", 0.5).toFloat().coerceIn(0f, 1f)
    val keyLabelY: Float get() = json.optDouble("key_label_y", 0.5).toFloat().coerceIn(0f, 1f)
    val wordX: Float get() = json.optDouble("word_x", 0.5).toFloat().coerceIn(0f, 1f)
    val wordY: Float get() = json.optDouble("word_y", 0.0).toFloat().coerceIn(0f, 1f)
    /** Prazdny retezec = automaticka barva znaku pri prejeti tahem / vypnuta barva znaku po klepnuti. */
    val passedTextColor: String get() = json.optString("passed_text_color", "")
    val tapTextColor: String get() = json.optString("tap_text_color", "")
    /** Tloustka pisma znaku a cislic na klavesach: 100..900 po 100 (400 = normalni). */
    val labelWeight: Int get() = (json.optInt("label_weight", 400) / 100 * 100).coerceIn(100, 900)
    val digitWeight: Int get() = (json.optInt("digit_weight", 400) / 100 * 100).coerceIn(100, 900)

    /** Obrys klaves: prazdny retezec = bez obrysu / bez zmeny barvy obrysu; druha barva muze byt "rainbow". */
    val outlineColor: String get() = json.optString("outline_color", "")
    val outlineColor2: String get() = json.optString("outline_color2", "")
    val digitOutlineColor: String get() = json.optString("digit_outline_color", "")
    val digitOutlineColor2: String get() = json.optString("digit_outline_color2", "")
    val outlineTapColor: String get() = json.optString("outline_tap_color", "")
    val traceKeyColor: String get() = json.optString("trace_key_color", "")
    val traceKeyColor2: String get() = json.optString("trace_key_color2", "")
    val traceOutlineColor: String get() = json.optString("trace_outline_color", "")
    val traceOutlineColor2: String get() = json.optString("trace_outline_color2", "")
    val traceTextColor: String get() = json.optString("trace_text_color", "")
    val traceTextColor2: String get() = json.optString("trace_text_color2", "")
    val passedTextColor2: String get() = json.optString("passed_text_color2", "")
    val outlinePassedColor2: String get() = json.optString("outline_passed_color2", "")
    val outlinePassedColor: String get() = json.optString("outline_passed_color", "")
    val outlineWidthDp: Int get() = json.optInt("outline_width_dp", 2).coerceIn(1, 6)
    /**
     * Stridaji se u casti `part` ("key", "text", "outline") ve stavu `state` ("rest", "tap", "swipe", "done") obe barvy po
     * klavesach? Jinak je druha barva prechod uvnitr klavesy. Cast bez vlastni volby se ridi spolecnou volbou stavu.
     */
    fun color2Next(state: String, part: String): Boolean = color2Mode(state, part).let { it == "next" || it == "rand" }

    /** Zpusob druhe barvy casti: "grad" prechod, "next" stridani po sobe, "rand" stridani nahodne. */
    fun color2Mode(state: String, part: String): String =
        json.optString("color2_${state}_$part").ifEmpty { json.optString("color2_$state") }
    val trailLift: Boolean get() = json.optBoolean("trail_lift", false)
    val trailExtra: String get() = json.optString("trail_extra", "none")
    val charOutline: Boolean get() = json.optBoolean("char_outline", false)
    val charOutlineColor: String get() = json.optString("char_outline_color", "")
    val tapCharOutlineColor: String get() = json.optString("tap_char_outline_color", "")
    val traceCharOutlineColor: String get() = json.optString("trace_char_outline_color", "")
    val passedCharOutlineColor: String get() = json.optString("passed_char_outline_color", "")
    val tapDigitCharOutlineColor: String get() = json.optString("tap_digit_char_outline_color", "")
    val tapKeyGradDir: String get() = json.optString("tap_key_grad_dir", "top")
    val tapTextGradDir: String get() = json.optString("tap_text_grad_dir", "top")
    val tapOutlineGradDir: String get() = json.optString("tap_outline_grad_dir", "top")
    val traceKeyGradDir: String get() = json.optString("trace_key_grad_dir", "top")
    val traceTextGradDir: String get() = json.optString("trace_text_grad_dir", "top")
    val traceOutlineGradDir: String get() = json.optString("trace_outline_grad_dir", "top")
    val doneKeyGradDir: String get() = json.optString("done_key_grad_dir", "top")
    val doneTextGradDir: String get() = json.optString("done_text_grad_dir", "top")
    val doneOutlineGradDir: String get() = json.optString("done_outline_grad_dir", "top")
    val digitCharOutline: Boolean get() = json.optBoolean("digit_char_outline", false)
    val digitCharOutlineColor: String get() = json.optString("digit_char_outline_color", "")

    /** Obrys specialnich klaves (Shift, ?123, Backspace) v barve akcentu. */
    val specialOutline: Boolean get() = json.optBoolean("special_outline", false)
    val keyFill: Boolean get() = customKey.isNotEmpty()
    val paintMore: Boolean get() = json.optBoolean("paint_more", false)

    /** Druhe barvy stavu: konec stopy, konec prechodu pismen po tahu, druha barva znaku / obrysu po klepnuti. */
    val trailColor2: String get() = json.optString("trail_color2", "")
    val glowColor2: String get() = json.optString("glow_color2", "")
    val tapTextColor2: String get() = json.optString("tap_text_color2", "")
    val outlineTapColor2: String get() = json.optString("outline_tap_color2", "")


    /** Makra na podrzeni klavesy (klavesa si drzi znak i vzhled): puvodni znak pozice -> id makra podle mista v nabidce (0 = zadne). */
    val keyMacrosHold: android.util.SparseArray<IntArray> by lazy {
        val out = android.util.SparseArray<IntArray>()
        val o = json.optJSONObject("key_macros_hold")
        if (o != null) for (k in o.keys()) {
            if (k.isEmpty()) continue
            val src = holdSrc(k)
            val slot = if (k.length == src.length) 0 else k.substring(src.length).toIntOrNull() ?: continue
            val id = o.optInt(k, 0)
            if (id <= 0 || slot !in 0 until MAX_HOLD_SLOTS) continue
            val code = src.codePointAt(0)
            (out.get(code) ?: IntArray(MAX_HOLD_SLOTS).also { out.put(code, it) })[slot] = id
        }
        out
    }

    /** Obrazek makra: id makra -> poradi v MacroFaces (0 az 7); chybejici = 0. */
    val macroFaces: SparseIntArray by lazy {
        val out = SparseIntArray()
        val o = json.optJSONObject("macro_faces")
        if (o != null) for (k in o.keys()) k.toIntOrNull()?.let { out.put(it, o.optInt(k, 0)) }
        out
    }

    /** Kopie k uprave (SettingsActivity). */
    fun edit(): JSONObject = JSONObject(json.toString())
}

/**
 * Vyska plochy klaves v px: radky * key_height_dp, nejvyse 50 % obrazovky (na sirku 58 %).
 * Pevny bezpecnostni strop; ulozena hodnota `keyboard_height_percent` se uz nepouziva.
 * Pouziva klavesnice i zivy nahled v nastaveni, aby ukazovaly totez.
 */
fun keyboardKeysHeight(res: android.content.res.Resources, s: Settings, barHeightPx: Int): Int {
    val dm = res.displayMetrics
    val rows = if (s.showNumberRow) 5 else 4
    val landscape = res.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    val percent = if (landscape) 58 else 50
    // Radek = vyska klavesy + mezera mezi radami (vztazena k vychozim 8 dp): mensi mezera zmensi celou klavesnici.
    val byKeys = rows * (s.keyHeightDp + s.rowGapDp - 8) * dm.density
    val cap = dm.heightPixels * percent / 100f - barHeightPx
    val minimum = rows * (if (landscape) 30f else 36f) * dm.density
    return maxOf(minOf(byKeys, cap), minimum).toInt()
}

/**
 * Barvy klavesnice odvozene z nastaveni. Zadne gradienty: ploche tony, jedna accent barva,
 * hloubku dela jen jemny tmavsi obrys pod klavesou.
 */
class Theme(
    val background: Int,
    val key: Int,
    val keySpecial: Int,
    val keyPressed: Int,
    val keyShadow: Int,
    val popup: Int,
    val text: Int,
    val textDim: Int,
    val hint: Int,
    val divider: Int,
    val accent: Int,
    val onAccent: Int,
    val isLight: Boolean,
    /** Druha barva pozadi (prechod dolu); 0 = vypnuto. */
    val background2: Int = 0,
    /** Prechod pozadi zacina dole: nahore (lista navrhu) je druha barva, dole prvni. */
    val fromBottom: Boolean = false,
) {
    /** Barva pozadi u horniho okraje klaves: na ni navazuje lista navrhu. */
    val barBackground: Int get() = if (fromBottom && background2 != 0) background2 else background

    /** Barva pozadi dole (u prechodu druha barva): pod klavesnici a v navigacni liste. */
    val backgroundBottom: Int get() = if (background2 != 0 && !fromBottom) background2 else background

    /** Text nad klavesnici (lista navrhu, radek nahledu): tmavy nebo svetly podle vetsiho kontrastu s pozadim. */
    val barText: Int get() = if (contrast(BAR_DARK, barBackground) >= contrast(BAR_LIGHT, barBackground)) BAR_DARK else BAR_LIGHT

    /** Tlumeny text a ikony nad klavesnici. */
    val barDim: Int get() = blend(barText, barBackground, 0.4f)

    /** Zvyrazneni nad klavesnici: accent, jen kdyz je na pozadi citelny (kontrast >= 3), jinak barText. */
    val barAccent: Int get() = if (contrast(accent, barBackground) >= 3f) accent else barText

    companion object {
        private const val BAR_DARK = 0xFF111113.toInt()
        private const val BAR_LIGHT = 0xFFF5F5F7.toInt()

        private fun channel(v: Int): Double {
            val s = v / 255.0
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }

        /** Relativni jas podle WCAG (0..1). */
        fun relLuminance(c: Int): Float =
            (0.2126 * channel(Color.red(c)) + 0.7152 * channel(Color.green(c)) + 0.0722 * channel(Color.blue(c))).toFloat()

        /** Kontrast dvou barev podle WCAG (1..21). */
        fun contrast(a: Int, b: Int): Float {
            val la = relLuminance(a)
            val lb = relLuminance(b)
            return (maxOf(la, lb) + 0.05f) / (minOf(la, lb) + 0.05f)
        }

        /** Zvlastni hodnota barvy: duha (prechod pres vsechny odstiny) misto jedne barvy. */
        const val RAINBOW = "rainbow"

        /** Zelena a fialova z duhy (kde se bere jedna zastupna barva). */
        const val RAINBOW_GREEN = 0xFF34C759.toInt()
        const val RAINBOW_PURPLE = 0xFFAF52DE.toInt()

        /** Odstiny duhy shora dolu: od cervene po fialovou a pak svetle a sede. */
        val RAINBOW_COLORS = intArrayOf(
            0xFFFF3B30.toInt(), 0xFFFF9500.toInt(), 0xFFFFCC00.toInt(), 0xFFFFF700.toInt(),
            0xFFD1FF03.toInt(), 0xFF00FF77.toInt(), RAINBOW_GREEN, 0xFF74B8A0.toInt(),
            0xFF00FFF2.toInt(), 0xFF32ADE6.toInt(), 0xFF007AFF.toInt(), RAINBOW_PURPLE,
            0xFFE0C3C3.toInt(), 0xFFFCFCFC.toInt(), 0xFF787878.toInt(), 0xFF2B2B2B.toInt(),
        )

        /** Prechod z barvy `first` do duhy (pro shadery; vola se jen pri zmene nastaveni, ne v onDraw). */
        fun rainbowFrom(first: Int): IntArray = IntArray(RAINBOW_COLORS.size + 1) { if (it == 0) first else RAINBOW_COLORS[it - 1] }

        fun parse(hex: String, fallback: Int): Int = try {
            Color.parseColor(hex)
        } catch (_: Throwable) {
            fallback
        }

        fun blend(a: Int, b: Int, t: Float): Int {
            val u = 1f - t
            return Color.argb(
                255,
                (Color.red(a) * u + Color.red(b) * t).toInt(),
                (Color.green(a) * u + Color.green(b) * t).toInt(),
                (Color.blue(a) * u + Color.blue(b) * t).toInt(),
            )
        }

        /** Automaticka barva bubliny a listy znaku: svetlejsi odstin tmave klavesy, tmavsi odstin svetle. */
        fun autoPopup(key: Int): Int =
            if (luminance(key) < 0.5f) blend(key, 0xFFFFFFFF.toInt(), 0.22f) else blend(key, 0xFF000000.toInt(), 0.18f)

        fun luminance(c: Int): Float =
            (0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)) / 255f

        /** Barvy z konkretnich hodnot (pouziva i nahled hotovych stylu v nastaveni). */
        fun of(bg: Int, key: Int, text: Int, accent: Int, special: Int? = null, bg2: Int = 0, fromBottom: Boolean = false): Theme {
            val light = luminance(bg) > 0.5f
            val black = 0xFF000000.toInt()
            return Theme(
                background = bg,
                key = key,
                keySpecial = special ?: blend(key, bg, 0.55f),
                keyPressed = blend(key, text, if (light) 0.16f else 0.22f),
                keyShadow = blend(bg, black, if (light) 0.16f else 0.55f),
                popup = blend(key, text, if (light) 0.04f else 0.12f),
                text = text,
                textDim = blend(text, bg, 0.45f),
                hint = blend(text, key, 0.62f),
                divider = blend(bg, text, 0.12f),
                accent = accent,
                onAccent = if (luminance(accent) > 0.55f) 0xFF111113.toInt() else 0xFFFFFFFF.toInt(),
                isLight = light,
                background2 = bg2,
                fromBottom = fromBottom,
            )
        }

        // Puvodni pojmenovana temata mela rucne ladenou barvu specialnich klaves; vlastni tema se
        // stejnymi barvami ji dostane taky, aby se po prechodu na "vzdy vlastni barvy" nic nezmenilo.
        private fun legacySpecial(bg: Int, key: Int, text: Int): Int? = when {
            bg == 0xFFE6E8EC.toInt() && key == 0xFFFFFFFF.toInt() && text == 0xFF15151A.toInt() -> 0xFFCBCFD8.toInt()
            bg == 0xFF000000.toInt() && key == 0xFF17171A.toInt() && text == 0xFFF5F5F7.toInt() -> 0xFF0D0D0F.toInt()
            bg == 0xFF101012.toInt() && key == 0xFF2A2A30.toInt() && text == 0xFFF5F5F7.toInt() -> 0xFF1C1C21.toInt()
            else -> null
        }

        fun from(s: Settings): Theme {
            val accent = parse(s.accentColor, 0xFF0080FF.toInt())
            // Duha konci fialovou: ta je dole pod klavesnici a v navigacni liste.
            val bg2 = if (s.backgroundColor2 == RAINBOW) RAINBOW_PURPLE else parse(s.backgroundColor2, 0)
            val up = s.bgGradDir == "bottom"
            return when (s.theme) {
                "light" -> of(0xFFE6E8EC.toInt(), 0xFFFFFFFF.toInt(), 0xFF15151A.toInt(), accent, 0xFFCBCFD8.toInt(), bg2, up)
                "oled_black" -> of(0xFF000000.toInt(), 0xFF17171A.toInt(), 0xFFF5F5F7.toInt(), accent, 0xFF0D0D0F.toInt(), bg2, up)
                "custom" -> {
                    val bg = parse(s.customBackground, 0xFF111113.toInt())
                    val text = parse(s.customText, 0xFFF4F4F5.toInt())
                    // Bez barvy klaves: bubliny a panely si ji odvodi z pozadi a textu.
                    val key = parse(s.customKey, blend(bg, text, 0.11f))
                    of(bg, key, text, accent, legacySpecial(bg, key, text), bg2, up)
                }
                else -> of(0xFF101012.toInt(), 0xFF2A2A30.toInt(), 0xFFF5F5F7.toInt(), accent, 0xFF1C1C21.toInt(), bg2, up)
            }
        }
    }
}
