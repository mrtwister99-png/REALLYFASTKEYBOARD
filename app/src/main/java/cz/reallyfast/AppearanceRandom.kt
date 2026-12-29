package cz.reallyfast

import android.view.View

// Nahodny styl (tlacitko ve Vzhledu i na uvodu).
// Presunuto z Appearance.kt (rozsireni obrazovky Vzhled a rozlozeni).

/**
 * Cisty nahodny styl: vzdy nova zakladni paleta (s citelnym textem), efekty a jejich barvy; k tomu nahodny pocet
 * (jedna az vsechny) skupin uprav navic: vsechny barvy (i z Waiting), druhe barvy s nahodnym smerem prechodu, cisla, obrysy, barvy po klepnuti a po tahu.
 * Losuje se ze vsech hodnot, ktere zna Rust (hlida test `random_style_offers_everything`).
 * Co nevyjde, se vrati na vychozi (prazdne / top), aby po predchozim stylu nic nezustalo.
 */
internal fun SettingsScreen.randomStyle() {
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
        "tap_key_color", "neon_color2", "trail_color2", "glow_color2", "tap_text_color", "tap_text_color2", "outline_tap_color", "outline_tap_color2",
        "hover_text_color", "passed_text_color", "outline_hover_color", "outline_passed_color",
        "trace_key_color", "trace_key_color2", "trace_outline_color", "trace_outline_color2", "trace_text_color", "trace_text_color2", "hover_text_color2", "outline_hover_color2", "passed_text_color2", "outline_passed_color2",
        "popup_color", "alts_color", "hint_color", "digit_key_color", "digit_text_color", "char_outline_color", "digit_char_outline_color",
        "tap_hint_color", "trace_hint_color", "passed_hint_color",
        "tap_char_outline_color", "trace_char_outline_color", "passed_char_outline_color",
        "tap_digit_char_outline_color",
    )) m[k] = ""
    // Waiting: zpusob druhych barev a obrys znaku se vrati na vychozi, pripadne se nize vylosuji znovu.
    m["color2_rest"] = "grad"
    m["color2_tap"] = "grad"
    m["color2_swipe"] = "grad"
    m["color2_done"] = "grad"
    val partModes = listOf("rest", "tap", "swipe", "done").flatMap { state -> listOf("key", "text", "outline").map { "color2_${state}_$it" } }
    for (k in partModes) m[k] = ""
    m["char_outline"] = false
    m["digit_char_outline"] = false
    m["swipe_glow"] = true
    for (k in listOf("bg_grad_dir", "key_grad_dir", "digit_key_grad_dir", "text_grad_dir", "digit_text_grad_dir", "outline_grad_dir",
        "tap_key_grad_dir", "tap_text_grad_dir", "tap_outline_grad_dir", "trace_key_grad_dir", "trace_text_grad_dir", "trace_outline_grad_dir", "done_key_grad_dir", "done_text_grad_dir", "done_outline_grad_dir")) m[k] = "top"
    m["theme"] = "custom"
    m["accent_color"] = hex()
    m["custom_background"] = bgc
    m["custom_key"] = if (filled) keyc else ""
    m["custom_text"] = readable()
    m["key_glow"] = true
    m["tap_effect"] = pick("neon", "glitch", "paint", "ghost", "orbit", "pop", "cut", "plasma", "rubber", "shape")
    m["neon_color"] = rb(hex())
    for (i in 1..6) m["paint_color$i"] = rb(hex())
    m["glow_style"] = pick("neon", "paint", "ghost", "flip", "pixel", "turn", "stars")
    m["glow_color"] = rb(hex())
    m["trail_style"] = pick("line", "dashed", "fire", "pixel", "wavy", "neon", "ribbon", "bolt")
    m["trail_color"] = rb(hex())
    m["swipe_trail"] = true
    val fonts = listOf("system") + KeyFonts.list(assets) + KeyFonts.userList(this)
    m["key_font"] = fonts[r.nextInt(fonts.size)]
    m["label_weight"] = pick(300, 400, 500, 600, 700, 800, 900)
    m["digit_weight"] = pick(300, 400, 500, 600, 700, 800, 900)
    m["trail_width_dp"] = int(3, 8)
    m["trail_length_percent"] = int(60, 160)
    for (k in listOf("tap_time_percent", "trace_time_percent", "done_time_percent")) m[k] = int(80, 200)
    // Vzhled stopy: klasicka a zdvih drzi trail_lift, ostatni trail_extra.
    val trace = pick("classic", "lift", "press", "wave", "domino", "draw", "smoke", "lines")
    m["trail_extra"] = if (trace == "classic" || trace == "lift") "none" else trace
    m["trail_lift"] = trace == "lift"
    // Kazda uprava zvlast (kazda druha barva i kazdy smer prechodu); sance na zarazeni je nahodna: od jedne po vsechny.
    val items = ArrayList<() -> Unit>()
    // Rozmery a velikosti se losuji vzdy: vyska a sirka klaves, zaobleni, velikost znaku a napovedy (v mezich nastaveni).
    m["key_height_dp"] = int(44, 64)
    m["key_width_dp"] = if (r.nextInt(3) == 0) int(28, 46) else 0
    m["key_radius_dp"] = int(2, 20)
    m["key_text_percent"] = int(85, 140)
    m["hint_percent"] = int(80, 140)
    m["key_gap_dp"] = int(2, 8)
    m["row_gap_dp"] = int(2, 12)
    // Polohy znaku, napoved, radku a tlacitek i cislicova rada zustavaji podle uzivatele.
    items.add { m["number_divider"] = r.nextBoolean() }
    items.add { m["tap_key_color"] = rb(hex()) }
    items.add { m["digit_outline_color"] = rb(hex()) }
    items.add { m["digit_outline_color"] = rb(hex()); m["digit_outline_color2"] = rb(hex()) }
    items.add { m["key_shadow"] = r.nextBoolean() }
    items.add { m["special_outline"] = r.nextBoolean() }
    items.add { m["paint_more"] = r.nextBoolean() }
    items.add { m["outline_width_dp"] = int(1, 6) }
    items.add { m["popup_color"] = rb(hex()) }
    items.add { m["alts_color"] = rb(hex()) }
    items.add { m["hint_color"] = rb(readable()) }
    items.add { m["digit_key_color"] = rb(hex()) }
    items.add { m["digit_text_color"] = rb(readable()) }
    items.add { m["char_outline"] = true; m["char_outline_color"] = rb(hex()) }
    items.add { m["digit_char_outline"] = true; m["digit_char_outline_color"] = rb(hex()) }
    items.add { m["tap_hint_color"] = rb(hex()) }
    items.add { m["trace_hint_color"] = rb(hex()) }
    items.add { m["passed_hint_color"] = rb(hex()) }
    items.add { m["tap_char_outline_color"] = hex() }
    items.add { m["trace_char_outline_color"] = hex() }
    items.add { m["passed_char_outline_color"] = hex() }
    items.add { m["tap_digit_char_outline_color"] = hex() }
    items.add { for (k in listOf("tap_key_grad_dir", "tap_text_grad_dir", "tap_outline_grad_dir")) m[k] = dir() }
    items.add { for (k in listOf("trace_key_grad_dir", "trace_text_grad_dir", "trace_outline_grad_dir")) m[k] = dir() }
    items.add { for (k in listOf("done_key_grad_dir", "done_text_grad_dir", "done_outline_grad_dir")) m[k] = dir() }
    for (k in partModes) items.add { m[k] = pick("grad", "next", "rand") }
    items.add { m["key_color2"] = rb(hex()); m["key_grad_dir"] = dir() }
    items.add { m["text_color2"] = rb(readable()); m["text_grad_dir"] = dir() }
    items.add { m["background_color2"] = rb(hex()); m["bg_grad_dir"] = dir() }
    items.add { m["digit_key_color2"] = rb(hex()); m["digit_key_grad_dir"] = dir() }
    items.add { m["digit_text_color2"] = rb(readable()); m["digit_text_grad_dir"] = dir() }
    items.add { m["outline_color"] = rb(hex()); m["outline_grad_dir"] = dir() }
    items.add { m["outline_color"] = rb(hex()); m["outline_color2"] = rb(hex()); m["outline_grad_dir"] = dir() }
    items.add { m["neon_color2"] = rb(hex()) }
    items.add { m["tap_text_color"] = rb(hex()) }
    items.add { m["tap_text_color2"] = rb(hex()) }
    items.add { m["outline_tap_color"] = rb(hex()) }
    items.add { m["outline_tap_color2"] = rb(hex()) }
    items.add { m["trace_text_color"] = rb(hex()) }
    items.add { m["passed_text_color"] = rb(hex()) }
    items.add { m["trace_key_color"] = rb(hex()) }
    items.add { m["trace_key_color2"] = rb(hex()) }
    items.add { m["trace_outline_color"] = rb(hex()) }
    items.add { m["trace_outline_color2"] = rb(hex()) }
    items.add { m["trace_text_color2"] = rb(hex()) }
    items.add { m["passed_text_color2"] = rb(hex()) }
    items.add { m["outline_passed_color2"] = rb(hex()) }
    items.add { m["outline_passed_color"] = rb(hex()) }
    items.add { m["glow_color2"] = rb(hex()) }
    items.add { m["trail_color2"] = rb(hex()) }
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
internal fun shakeIcon(v: View) {
    android.animation.ObjectAnimator.ofFloat(v, View.ROTATION, 0f, -22f, 22f, -17f, 17f, -10f, 10f, -4f, 0f).setDuration(480L).start()
}

/** Po nahodnem stylu se rozbehne jedna ukazka (opakovana v kategoriich animaci, jinak slovo) bez ztlumeni klaves. */
internal fun AppearanceActivity.afterRandomDemo() {
    if (explicitTest() || adjusting || !previewOpen) return
    if (loopWanted()) {
        restartLoop(200L)
    } else {
        preview.demoNeon(demoWord())
    }
}
