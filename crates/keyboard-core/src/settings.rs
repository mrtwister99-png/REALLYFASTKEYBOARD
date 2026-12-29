//! Nastaveni klavesnice. Jediny zdroj pravdy: `settings.json` v app files dir.
//! Kotlin (SettingsActivity) i Rust ctou a zapisuji stejny soubor pres tento modul.

mod migrate;
mod validate;
pub use validate::is_hex_color;

use serde::{Deserialize, Serialize};
use std::collections::BTreeMap;
use std::sync::OnceLock;

pub const SETTINGS_VERSION: u32 = 5;
pub const DEFAULT_ACCENT: &str = "#0080FF";
pub const LANGUAGES: [&str; 3] = ["cs", "en", "cs+en"];
pub const LAYOUTS: [&str; 2] = ["qwertz", "qwerty"];
pub const KEY_PLACES: [&str; 2] = ["left", "right"];
/// Jednorucni rezim: vypnuty, nebo strana, ke ktere je zmensena klavesnice prilepena.
pub const ONE_HAND: [&str; 3] = ["off", "left", "right"];
pub const THEMES: [&str; 4] = ["dark", "light", "oled_black", "custom"];
pub const GLOW_STYLES: [&str; 7] = ["neon", "paint", "ghost", "flip", "pixel", "turn", "stars"];
pub const TAP_EFFECTS: [&str; 10] = ["neon", "glitch", "paint", "ghost", "orbit", "pop", "cut", "plasma", "rubber", "shape"];
/// Vzhled stopy za prstem pri tahu: cara, nebo horici cara (ohen a dohorivajici stopy).
pub const TRAIL_STYLES: [&str; 8] = ["line", "dashed", "fire", "pixel", "wavy", "neon", "ribbon", "bolt"];
/// Druha barva: prechod uvnitr klavesy, stridani po sobe, stridani nahodne.
pub const COLOR2_MODES: [&str; 3] = ["grad", "next", "rand"];
/// Cim se diktuje: vypnuto, model v telefonu, sluzba rozpoznavani v telefonu.
pub const VOICE_ENGINES: [&str; 3] = ["off", "offline", "system"];
/// Zacatek prechodu druhych barev: odkud (shora, zdola, zleva, zprava) se prechod rozbiha.
pub const GRAD_DIRS: [&str; 4] = ["top", "bottom", "left", "right"];
/// Zvlastni hodnota barvy "duha": povolena jen u druhych barev prechodu (klavesy, pozadi, znaky, obrys),
/// u druhe barvy efektu po klepnuti a u barvy pismen po tahu.
pub const RAINBOW: &str = "rainbow";
/// Pocet slotu vlastnich stylu.
pub const STYLE_SLOTS: usize = 5;
/// Klice nastaveni, ktere tvori vzhled (ulozi se do slotu stylu). Jazyk, rozlozeni, cislicova rada,
/// mapy klaves, makra, gesta ani chovani psani sem nepatri.
pub const STYLE_KEYS: &[&str] = &[
    "theme", "accent_color", "custom_background", "custom_key", "custom_text",
    "key_height_dp", "bar_height_dp", "key_width_dp", "key_radius_dp", "key_text_percent", "key_gap_dp", "row_gap_dp", "key_font", "trail_width_dp", "trail_length_percent",
    "tap_time_percent", "trace_time_percent", "done_time_percent",
    "key_label_x", "key_label_y", "word_x", "word_y", "key_hint_x", "key_hint_y", "key_hint_pos", "label_locks", "hint_locks",
    "key_popup", "key_hints", "key_shadow", "animations", "swipe_trail", "swipe_glow", "key_glow",
    "hint_color", "hint_percent", "tap_effect", "tap_key_color", "neon_color", "glow_color", "glow_style",
    "popup_color", "alts_color", "number_divider", "trail_color", "trail_style", "text_color2",
    "digit_text_color", "digit_key_color", "key_color2", "background_color2",
    "digit_key_color2", "digit_text_color2",
    "bg_grad_dir", "key_grad_dir", "digit_key_grad_dir", "text_grad_dir", "digit_text_grad_dir", "outline_grad_dir",
    "paint_color1", "paint_color2", "paint_color3", "paint_color4", "paint_color5", "paint_color6",
    "passed_text_color", "tap_text_color", "hover_text_color", "label_weight", "digit_weight",
    "neon_color2", "outline_color", "outline_color2", "digit_outline_color", "digit_outline_color2", "outline_tap_color", "outline_hover_color",
    "outline_passed_color", "trace_key_color", "trace_key_color2", "trace_outline_color", "trace_outline_color2", "trace_text_color", "trace_text_color2", "hover_text_color2", "outline_hover_color2", "passed_text_color2", "outline_passed_color2", "outline_width_dp", "char_outline", "char_outline_color", "digit_char_outline", "digit_char_outline_color", "tap_hint_color", "trace_hint_color", "passed_hint_color", "trail_lift", "trail_extra", "color2_rest", "color2_tap", "color2_swipe", "color2_done",
    "color2_rest_key", "color2_rest_text", "color2_rest_outline",
    "color2_tap_key", "color2_tap_text", "color2_tap_outline",
    "color2_swipe_key", "color2_swipe_text", "color2_swipe_outline",
    "color2_done_key", "color2_done_text", "color2_done_outline",
    "tap_char_outline_color", "trace_char_outline_color", "passed_char_outline_color", "tap_digit_char_outline_color", "tap_key_grad_dir", "tap_text_grad_dir", "tap_outline_grad_dir", "trace_key_grad_dir", "trace_text_grad_dir", "trace_outline_grad_dir", "done_key_grad_dir", "done_text_grad_dir", "done_outline_grad_dir",
    "special_outline", "paint_more", "trail_color2", "glow_color2", "tap_text_color2", "outline_tap_color2",
    // Rozlozeni daneho profilu: posuny radku a poloha tlacitek emoji / maker ve spodni rade.
    "row_offsets", "row_locks", "macro_key",
];
/// Predpona nastaveni `key_font` pro pismo, ktere vlozil uzivatel (musi sedet s `KeyFonts.USER_PREFIX` v Kotlinu).
pub const USER_FONT_PREFIX: &str = "user:";
/// Navic ke STYLE_KEYS: nastaveni "Rychle" (jazyk, rozlozeni pismen, cislicova rada), ktera se sdili spolu s vzhledem.
pub const SHARE_EXTRA_KEYS: &[&str] = &["language", "layout", "show_number_row"];
/// Jeden slot stylu: klic nastaveni -> hodnota (jen klice ze STYLE_KEYS).
pub type StyleSlot = serde_json::Map<String, serde_json::Value>;
/// Vychozi vzhled profilu 1 (a cele klavesnice po prvni instalaci).
const FIRST_SLOT_LOOK: &str = r##"{
    "accent_color": "#1C70FF",
    "alts_color": "",
    "animations": true,
    "background_color2": "",
    "bar_height_dp": 44,
    "bg_grad_dir": "top",
    "char_outline": false,
    "char_outline_color": "",
    "color2_done": "grad",
    "color2_rest": "grad",
    "color2_swipe": "grad",
    "color2_tap": "grad",
    "custom_background": "#111113",
    "custom_key": "",
    "custom_text": "#F4F4F5",
    "digit_char_outline": false,
    "digit_char_outline_color": "",
    "digit_key_color": "",
    "digit_key_color2": "",
    "digit_key_grad_dir": "top",
    "digit_outline_color": "",
    "digit_outline_color2": "",
    "digit_text_color": "",
    "digit_text_color2": "",
    "digit_text_grad_dir": "top",
    "digit_weight": 500,
    "glow_color": "#4D8FFF",
    "glow_color2": "",
    "glow_style": "neon",
    "hint_color": "",
    "hint_locks": {},
    "hint_percent": 123,
    "hover_text_color": "",
    "hover_text_color2": "",
    "key_color2": "",
    "key_font": "system",
    "key_gap_dp": 5,
    "key_glow": true,
    "key_grad_dir": "top",
    "key_height_dp": 53,
    "key_hint_pos": "top_right",
    "key_hint_x": -0.2770000100135803,
    "key_hint_y": -0.12300000339746475,
    "key_hints": true,
    "key_label_x": 0.35600000619888306,
    "key_label_y": 0.49399998784065247,
    "key_popup": true,
    "key_radius_dp": 10,
    "key_shadow": false,
    "key_text_percent": 123,
    "key_width_dp": 38,
    "label_locks": {},
    "label_weight": 600,
    "macro_key": "right",
    "neon_color": "#1C70FF",
    "neon_color2": "",
    "number_divider": true,
    "outline_color": "",
    "outline_color2": "",
    "outline_grad_dir": "top",
    "outline_hover_color": "",
    "outline_hover_color2": "",
    "outline_passed_color": "",
    "outline_passed_color2": "",
    "outline_tap_color": "",
    "outline_tap_color2": "",
    "outline_width_dp": 2,
    "paint_color1": "#0080FF",
    "paint_color2": "#FF5100",
    "paint_color3": "#6A02E8",
    "paint_color4": "#22C55E",
    "paint_color5": "#FFD60A",
    "paint_color6": "#EC4899",
    "paint_more": false,
    "passed_hint_color": "",
    "passed_text_color": "",
    "passed_text_color2": "",
    "popup_color": "",
    "row_gap_dp": 5,
    "row_locks": [false, false, false, false, false],
    "row_offsets": [0.0, 0.0, 0.0, 0.0, 0.0],
    "special_outline": false,
    "swipe_glow": true,
    "swipe_trail": true,
    "tap_effect": "neon",
    "tap_hint_color": "",
    "tap_text_color": "",
    "tap_text_color2": "",
    "text_color2": "",
    "text_grad_dir": "top",
    "theme": "dark",
    "trace_hint_color": "",
    "trace_key_color": "#5B0A0A",
    "trace_key_color2": "",
    "trace_outline_color": "",
    "trace_outline_color2": "",
    "trace_text_color": "",
    "trace_text_color2": "",
    "trail_color": "",
    "trail_color2": "",
    "trail_extra": "domino",
    "trail_length_percent": 100,
    "trail_lift": false,
    "trail_style": "wavy",
    "trail_width_dp": 4
}"##;
/// Vychozi sloty 3-5: jen jedna barva (accent; neon a barva pismen po tahu jsou stejne), zbytek jako vychozi vzhled.
/// Drivejsi vychozi sloty 2-5 (cele barvy hotovych stylu): nezmenene se pri nacteni nahradi novymi vychozimi.
const LEGACY_SLOT_COLORS: [(&str, &str, &str, &str); 4] = [
    ("#0B1220", "#1B2740", "#E6EDF7", "#60A5FA"),
    ("#0F1A14", "#1E3328", "#E8F3EC", "#34D399"),
    ("#E6E8EC", "#FFFFFF", "#15151A", "#2563EB"),
    ("#1A1114", "#33202A", "#F8E9EE", "#FB7185"),
];

#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(default)]
pub struct Settings {
    /// Verze schematu nastaveni (pro migrace vychozich hodnot). Chybejici pole = 0.
    #[serde(default)]
    pub settings_version: u32,
    pub language: String,
    pub layout: String,
    pub swipe_enabled: bool,
    pub swipe_sensitivity: f32,
    pub autocorrect: bool,
    /// Mezernik za neznamym slovem doplni diakritiku (kdyz -> když).
    pub auto_diacritics: bool,
    /// Mezernik / interpunkce za neznamym slovem ho samo opravi, kdyz je oprava jednoznacna (Backspace ji vrati).
    pub auto_replace: bool,
    /// Obrazovka Vzhled a rozlozeni po kazde zmene sama ulozi vybrany profil (po chvilce klidu a pri odchodu).
    pub autosave_style: bool,
    pub predictions: bool,
    pub learn_from_typing: bool,
    pub vibration_ms: u32,
    pub sound_enabled: bool,
    /// Natahovaci mazani: hranice plne rychlosti a konec natazeni (v sirkach klavesy od smazani).
    pub erase_full_at: f32,
    /// Zvuk kláves: "1" = systémový, "2" = vlastní nahrávka kliknutí.
    pub sound_style: String,
    /// Hlasitost zvuku klaves v procentech (10-100).
    pub sound_volume: u32,
    /// Delka ghost modu v minutach (5, 10 nebo 15); mimo styl.
    pub ghost_minutes: u32,
    pub key_height_dp: u32,
    pub bar_height_dp: u32,
    pub key_width_dp: u32,
    pub keyboard_height_percent: u32,
    pub theme: String,
    pub accent_color: String,
    pub show_number_row: bool,
    pub show_suggestions: bool,
    pub auto_capitalize: bool,
    pub double_space_to_period: bool,
    pub long_press_delay_ms: u32,
    // --- vlastni tema ---
    pub custom_background: String,
    pub custom_key: String,
    pub custom_text: String,
    /// Cim se diktuje: "off" (vychozi), "offline" (model v telefonu) nebo "system" (sluzba telefonu, muze pouzit internet).
    pub voice_engine: String,
    /// Diktovani: podrzeni Enteru prepise rec na text.
    pub voice_input: bool,
    /// Diktovani tlacitkem s mikrofonem v liste vedle schranky (nezavisle na podrzeni Enteru).
    pub voice_button: bool,
    /// Ticho pred koncem promluvy pri diktovani v desetinach sekundy (0 = vychozi 3 s, jinak 5-50).
    pub voice_silence_ds: u32,
    // --- vzhled (Faze 2) ---
    /// Bublina s pismenem nad stisknutou klavesou.
    pub key_popup: bool,
    /// Male napovedy znaku pro dlouhy stisk v rohu klaves.
    pub key_hints: bool,
    /// Jemny stin pod klavesami.
    pub key_shadow: bool,
    /// Zaobleni klaves v dp.
    pub key_radius_dp: u32,
    /// Animace (stisk, prechody panelu, navrhy).
    pub animations: bool,
    /// Stopa za prstem pri swipe.
    pub swipe_trail: bool,
    /// Rozsviceni klaves: projete klavesy behem tahu + pismena vysledneho slova.
    pub swipe_glow: bool,
    /// Prizpusobeni swipe stylu psani (posun stredu klaves podle potvrzenych tahu).
    pub swipe_adapt: bool,
    /// Prizpusobeni klepani: citliva mista klaves se posouvaji podle skutecnych klepnuti.
    pub tap_adapt: bool,
    /// Zaznam tahu pro ladeni: ulozi drahy tahu spolu s potvrzenymi slovy (jen v zarizeni).
    pub swipe_log: bool,
    /// Neonove rozsviceni klavesy pri klepnuti.
    pub key_glow: bool,
    /// Premapovani klaves: puvodni znak pozice -> znak, ktery tam je.
    pub key_map: BTreeMap<String, String>,
    /// Znaky pro dlouhy stisk: puvodni znak pozice -> retezec variant (prazdny = zadne).
    pub key_alts: BTreeMap<String, String>,
    /// Poloha male napovedy na klavese (viz HINT_POSITIONS).
    pub key_hint_pos: String,
    /// Volna poloha male napovedy: x (0 = vlevo, 1 = vpravo), y (0 = nahore, 1 = dole);
    /// mimo 0..1 (az -1..2) lezi napoveda za okrajem klavesy. Chybejici hodnota (NaN) se odvodi
    /// ze stareho `key_hint_pos`.
    #[serde(default = "hint_unset")]
    pub key_hint_x: f32,
    #[serde(default = "hint_unset")]
    pub key_hint_y: f32,
    /// Barva znaku napovedy ("" = automaticka podle motivu).
    pub hint_color: String,
    /// Velikost znaku napovedy v procentech (100 = vychozi).
    pub hint_percent: u32,
    /// Efekt po klepnuti na klavesu (viz `TAP_EFFECTS`). Zapina ho `key_glow`.
    pub tap_effect: String,
    /// Barva neonu po klepnuti.
    pub neon_color: String,
    /// Barva klavesy po klepnuti, kdyz je efekt vypnuty (`key_glow` = false); prazdna = zadna.
    pub tap_key_color: String,
    /// Druha barva efektu po klepnuti ("" = jen jedna barva, "rainbow" = nahodny odstin duhy):
    /// neon a glitch stridaji obe barvy, efekt "paint" ma vlastni barvy.
    pub neon_color2: String,
    /// Barva pismen po uspesnem tahu.
    pub glow_color: String,
    /// Animace pismen po uspesnem tahu (viz `GLOW_STYLES`).
    pub glow_style: String,
    /// Vzhled stopy za prstem (viz `TRAIL_STYLES`).
    pub trail_style: String,
    /// Vodorovna mezera mezi klavesami v dp.
    pub key_gap_dp: u32,
    /// Svisla mezera mezi radky v dp. Chybejici hodnota (-1) se odvodi z `key_gap_dp` (1,6x).
    #[serde(default = "row_gap_unset")]
    pub row_gap_dp: i32,
    /// Posun jednotlivych radku nahoru / dolu v radkovych vyskach (od spodni rady, kladne = dolu); presne ROW_OFFSET_SLOTS hodnot.
    pub row_offsets: Vec<f32>,
    /// Zamcene rady (od spodni rady, presne ROW_OFFSET_SLOTS hodnot): drzi svou polohu a ostatni je netlaci.
    pub row_locks: Vec<bool>,
    /// Barva bubliny nad stisknutou klavesou ("" = automaticka podle motivu).
    pub popup_color: String,
    /// Barva listy znaku pri podrzeni klavesy ("" = automaticka podle motivu).
    pub alts_color: String,
    /// Cara mezi radou cislic a pismeny.
    pub number_divider: bool,
    /// Prohozene pozice ?123/ABC a Enter.
    pub swap_mode_enter: bool,
    /// Prohozene pozice Shift (nebo prepinace symbolu) a Backspace.
    pub swap_shift_delete: bool,
    /// Velikost znaku na klavesach v procentech (100 = vychozi).
    pub key_text_percent: u32,
    /// Tlacitko maker ve spodni rade: "left" nebo "right" (vychozi, vedle mezerniku); emoji se otevira jeho podrzenim.
    pub macro_key: String,
    // --- gesta (kazde lze vypnout) ---
    pub gesture_delete_word: bool,
    pub gesture_space_cursor: bool,
    pub gesture_swipe_up_caps: bool,
    pub gesture_swipe_down_hide: bool,
    pub gesture_pinch_resize: bool,
    /// Tah dvema prsty od kraje pres klavesnici zapne jednorucni rezim.
    pub gesture_one_hand: bool,
    /// Jednorucni rezim, viz `ONE_HAND`.
    pub one_hand: String,
    /// Znaky vejire z leveho a praveho okraje horni rady (tah po klavesach dovnitr); prazdne = vejir vypnuty.
    pub fan_left: String,
    pub fan_right: String,
    // --- schranka ---
    pub clipboard_enabled: bool,
    pub clipboard_ttl_minutes: u32,
    // --- barvy klaves a pozadi navic ---
    /// Barva cary za prstem pri swipe ("" = automaticka).
    pub trail_color: String,
    /// Druha barva znaku: prechod shora (barva textu) dolu (tato barva); "" = vypnuto.
    pub text_color2: String,
    /// Barva znaku cislicovych klaves ("" = automaticka).
    pub digit_text_color: String,
    /// Barva cislicovych klaves ("" = automaticka).
    pub digit_key_color: String,
    /// Druhe barvy cislicovych klaves, jejich znaku a obrysu: prechod zleva doprava; "" = vypnuto.
    pub digit_key_color2: String,
    pub digit_text_color2: String,
    /// Zacatek prechodu druhe barvy pro pozadi, klavesy, klavesy cisel, znaky, znaky cisel, obrysy a obrysy cisel.
    pub bg_grad_dir: String,
    pub key_grad_dir: String,
    pub digit_key_grad_dir: String,
    pub text_grad_dir: String,
    pub digit_text_grad_dir: String,
    pub outline_grad_dir: String,
    /// Druha barva klaves: prechod zleva (barva klavesy) doprava (barva klavesy) dolu (tato barva); "" = vypnuto.
    pub key_color2: String,
    /// Druha barva pozadi: prechod zleva (pozadi) doprava (tato barva); "" = vypnuto.
    pub background_color2: String,
    /// Tri barvy efektu "paint" (klepnuti obarvi klavesu dalsi barvou v poradi).
    pub paint_color1: String,
    pub paint_color2: String,
    pub paint_color3: String,
    pub paint_color4: String,
    pub paint_color5: String,
    pub paint_color6: String,
    /// Poloha hlavniho znaku na klavese: x, y v 0..1 (0,5 = uprostred).
    pub key_label_x: f32,
    pub key_label_y: f32,
    /// Kam doleti slovo po uspesnem tahu (styl "ghost" = text): vodorovne 0..1 (0,5 = stred) a svisle
    /// 0..1 (0 = nad klavesnici, 1 = u spodni hrany).
    pub word_x: f32,
    pub word_y: f32,
    /// Barva znaku uspesneho slova (animace po tahu) ("" = automaticka).
    pub passed_text_color: String,
    /// Barva znaku po klepnuti ("" = vypnuto).
    pub tap_text_color: String,
    /// Barva znaku klavesy primo pod prstem pri tahu ("" = automaticka).
    pub hover_text_color: String,
    /// Tloustka pisma znaku (pismena) a cislic: 100..900 po 100 (400 = normalni).
    pub label_weight: u32,
    pub digit_weight: u32,
    /// Obrys klaves ("" = bez staleho obrysu).
    pub outline_color: String,
    /// Druha barva obrysu: prechod shora (barva obrysu) dolu (tato barva); "" = vypnuto, "rainbow" = duha.
    pub outline_color2: String,
    /// Obrys klaves cisel: vlastni barva ("" = jako obrys klaves) a jeji druha barva (prechod, "rainbow" = duha).
    pub digit_outline_color: String,
    pub digit_outline_color2: String,
    /// Barva obrysu po klepnuti ("" = vypnuto).
    pub outline_tap_color: String,
    /// Barva obrysu klavesy pod prstem ("" = vypnuto).
    pub outline_hover_color: String,
    /// Barva obrysu uspesneho slova (animace po tahu) ("" = vypnuto).
    pub outline_passed_color: String,
    /// Swipe: barva stopy = klavesy oznacene pri pruchodu prstem ("" = barva cary, bez ni akcent).
    pub trace_key_color: String,
    /// Druha barva stopy: klavesy se pri pruchodu strida (prvni, druha, prvni...), "" = jen jedna.
    pub trace_key_color2: String,
    /// Obrys stopy: obrys klaves oznacenych pri pruchodu prstem a jeho druha barva (strida se); "" = bez zmeny obrysu.
    pub trace_outline_color: String,
    pub trace_outline_color2: String,
    /// Znak stopy: barva znaku klaves oznacenych pri pruchodu prstem a jeji druha barva (strida se); "" = automaticka.
    pub trace_text_color: String,
    pub trace_text_color2: String,
    /// Legacy (UI uz nenabizi, zustava jen kvuli starym settings.json): druha barva znaku / obrysu pod prstem.
    pub hover_text_color2: String,
    pub outline_hover_color2: String,
    /// Druha barva znaku / obrysu uspesneho slova (animace po tahu); strida se po pismenech.
    pub passed_text_color2: String,
    pub outline_passed_color2: String,
    /// Tloustka obrysu v dp (1..6).
    pub outline_width_dp: u32,
    pub char_outline: bool,
    /// Obrys cislic (i bez obrysu pismen) a jeho barva; prazdna = stejna jako u obrysu znaku.
    pub digit_char_outline: bool,
    pub digit_char_outline_color: String,
    /// Barva napovedy po klepnuti, na klavesach stopy a u uspesneho slova ("" = beze zmeny).
    pub tap_hint_color: String,
    pub trace_hint_color: String,
    pub passed_hint_color: String,
    /// Druha barva po stavech (v klidu, po klepnuti, pri tahu, po uspesnem tahu): "grad" prechod uvnitr klavesy, "next" strida klavesy po sobe, "rand" nahodne.
    pub color2_rest: String,
    pub color2_tap: String,
    pub color2_swipe: String,
    pub color2_done: String,
    /// Totez pro kazdou cast zvlast (klavesa, znak, obrys): "grad" / "next" / "rand"; prazdne = podle spolecneho `color2_*` stavu.
    pub color2_rest_key: String,
    pub color2_rest_text: String,
    pub color2_rest_outline: String,
    pub color2_tap_key: String,
    pub color2_tap_text: String,
    pub color2_tap_outline: String,
    pub color2_swipe_key: String,
    pub color2_swipe_text: String,
    pub color2_swipe_outline: String,
    pub color2_done_key: String,
    pub color2_done_text: String,
    pub color2_done_outline: String,
    /// Zdvih: klavesy projete tahem se nadzvednou a po chvili klesnou.
    pub trail_lift: bool,
    /// Jina stopa misto zdvihu: "none", "press", "wave", "domino", "draw" (tenka cara po draze prstu), "smoke" (projete klavesy se zakouri),
    /// "lines" (carky mezi projetymi pismeny).
    pub trail_extra: String,
    /// Barva obrysu znaku (prazdna = barva obrysu klavesy, jinak akcent).
    pub char_outline_color: String,
    /** Barva obrysu znaku po klepnuti, na stope a u uspesneho slova; prazdna = beze zmeny. */
    pub tap_char_outline_color: String,
    pub trace_char_outline_color: String,
    pub passed_char_outline_color: String,
    /** Totez pro cislice: vlastni barva obrysu v danem stavu; prazdna = jako u ostatnich znaku. */
    pub tap_digit_char_outline_color: String,
    /** Zacatek prechodu druhe barvy po klepnuti, na stope a u uspesneho slova (klavesa, znak, obrys). */
    pub tap_key_grad_dir: String,
    pub tap_text_grad_dir: String,
    pub tap_outline_grad_dir: String,
    pub trace_key_grad_dir: String,
    pub trace_text_grad_dir: String,
    pub trace_outline_grad_dir: String,
    pub done_key_grad_dir: String,
    pub done_text_grad_dir: String,
    pub done_outline_grad_dir: String,
    pub trail_width_dp: u32,
    /// Delka ocasu za prstem v procentech vychozi delky (30 az 200).
    pub trail_length_percent: u32,
    /// Jak dlouho drzi a miznou barvy po klepnuti, na stope a u uspesneho slova, v procentech vychozi doby (50 az 400).
    pub tap_time_percent: u32,
    pub trace_time_percent: u32,
    pub done_time_percent: u32,
    /// Pismo klaves: "system", nazev souboru pisma z assets/fonts (bez cesty), nebo vlastni pismo uzivatele
    /// "user:<nazev souboru>" (soubor lezi v telefonu, viz `USER_FONT_PREFIX`).
    pub key_font: String,
    /// Obrys specialnich klaves (Shift, ?123, Backspace) v barve akcentu.
    pub special_outline: bool,
    /// Efekt Barvy: false = jen tri barvy (paint_color1-3), true = i dalsi tri (paint_color4-6).
    pub paint_more: bool,
    /// Druha barva stopy za prstem: konec stopy ("" = jen jedna barva).
    pub trail_color2: String,
    /// Druha barva pismen po uspesnem tahu: pismena plynule prechazeji z `glow_color` do teto barvy ("" = vypnuto).
    pub glow_color2: String,
    /// Druha barva znaku po klepnuti: klepnuti stridaji obe barvy ("" = vypnuto).
    pub tap_text_color2: String,
    /// Druha barva obrysu po klepnuti: klepnuti stridaji obe barvy ("" = vypnuto).
    pub outline_tap_color2: String,
    /// Makro prirazene primo klavese: puvodni znak pozice -> id makra.
    pub key_macros: BTreeMap<String, u32>,
    /// Makra na podrzeni klavesy (klavesa si drzi znak i vzhled): puvodni znak pozice -> id makra. Za znakem muze byt
    /// poradi v nabidce (`q2` = treti misto klavesy q); bez nej je makro prvni.
    pub key_macros_hold: BTreeMap<String, u32>,
    /// Obrazek makra (zvoleny pri tvorbe makra): id makra -> 0 (trol), 1 (chocho), 2 (dollo) nebo 3 (maskot); plati vsude, kde se makro na klavese ukaze (klik i podrzeni).
    pub macro_faces: BTreeMap<String, u32>,
    /// Klavesy se zamcenou polohou znaku: kod pozice -> [x, y] (jako `key_label_x/y`).
    pub label_locks: BTreeMap<String, [f32; 2]>,
    /// Klavesy se zamcenou polohou napovedy: kod pozice -> [x, y] (jako `key_hint_x/y`).
    pub hint_locks: BTreeMap<String, [f32; 2]>,
    /// Vlastni styly (sloty 1-5): kazdy je objekt s klici STYLE_KEYS. Vzdy presne STYLE_SLOTS platnych slotu
    /// (chybejici nebo neplatne se doplni vychozimi).
    pub style_slots: serde_json::Value,
}

impl Settings {
    /// Vychozi hodnoty bez slotu stylu (sloty se z nich pocitaji, proto zvlast kvuli rekurzi).
    fn base_default() -> Settings {
        Settings {
            settings_version: SETTINGS_VERSION,
            language: "cs+en".into(),
            layout: "qwertz".into(),
            swipe_enabled: true,
            swipe_sensitivity: 1.0,
            autocorrect: true,
            auto_diacritics: true,
            auto_replace: true,
            autosave_style: true,
            predictions: true,
            learn_from_typing: true,
            vibration_ms: 10,
            sound_enabled: false,
            sound_style: "1".into(),
            sound_volume: 100,
            ghost_minutes: 5,
            erase_full_at: 4.5,
            key_height_dp: 56,
            bar_height_dp: 44,
            key_width_dp: 0,
            keyboard_height_percent: 38,
            theme: "dark".into(),
            accent_color: DEFAULT_ACCENT.into(),
            show_number_row: true,
            show_suggestions: true,
            auto_capitalize: true,
            double_space_to_period: true,
            long_press_delay_ms: 250,
            custom_background: "#111113".into(),
            custom_key: String::new(),
            custom_text: "#F4F4F5".into(),
            voice_engine: "off".into(),
            voice_input: true,
            voice_button: true,
            voice_silence_ds: 0,
            key_popup: true,
            key_hints: true,
            key_shadow: false,
            key_radius_dp: 10,
            animations: true,
            swipe_trail: true,
            swipe_glow: true,
            swipe_adapt: true,
            tap_adapt: true,
            swipe_log: false,
            key_glow: true,
            key_map: BTreeMap::new(),
            key_alts: BTreeMap::new(),
            key_hint_pos: "top_right".into(),
            key_hint_x: 1.0,
            key_hint_y: 0.0,
            hint_color: String::new(),
            hint_percent: 100,
            tap_effect: "neon".into(),
            neon_color: DEFAULT_ACCENT.into(),
            tap_key_color: String::new(),
            neon_color2: String::new(),
            glow_color: DEFAULT_ACCENT.into(),
            glow_style: "neon".into(),
            trail_style: "line".into(),
            key_gap_dp: 5,
            row_gap_dp: 8,
            row_offsets: vec![0.0; crate::layout::ROW_OFFSET_SLOTS],
            row_locks: vec![false; crate::layout::ROW_OFFSET_SLOTS],
            popup_color: String::new(),
            alts_color: String::new(),
            number_divider: true,
            swap_mode_enter: false,
            swap_shift_delete: false,
            key_text_percent: 100,
            macro_key: "right".into(),
            gesture_delete_word: true,
            gesture_space_cursor: true,
            gesture_swipe_up_caps: true,
            gesture_swipe_down_hide: true,
            gesture_pinch_resize: true,
            gesture_one_hand: true,
            one_hand: "off".into(),
            fan_left: "+×÷=%".into(),
            fan_right: "()[]&".into(),
            clipboard_enabled: true,
            clipboard_ttl_minutes: 60,
            trail_color: String::new(),
            text_color2: String::new(),
            digit_text_color: String::new(),
            digit_key_color: String::new(),
            key_color2: String::new(),
            digit_key_color2: String::new(),
            digit_text_color2: String::new(),
            bg_grad_dir: "top".into(),
            key_grad_dir: "top".into(),
            digit_key_grad_dir: "top".into(),
            text_grad_dir: "top".into(),
            digit_text_grad_dir: "top".into(),
            outline_grad_dir: "top".into(),
            background_color2: String::new(),
            paint_color1: "#0080FF".into(),
            paint_color2: "#FF5100".into(),
            paint_color3: "#6A02E8".into(),
            paint_color4: "#22C55E".into(),
            paint_color5: "#FFD60A".into(),
            paint_color6: "#EC4899".into(),
            key_label_x: 0.5,
            key_label_y: 0.5,
            word_x: 0.5,
            word_y: 0.0,
            passed_text_color: String::new(),
            tap_text_color: String::new(),
            hover_text_color: String::new(),
            label_weight: 400,
            digit_weight: 400,
            outline_color: String::new(),
            outline_color2: String::new(),
            digit_outline_color: String::new(),
            digit_outline_color2: String::new(),
            outline_tap_color: String::new(),
            outline_hover_color: String::new(),
            outline_passed_color: String::new(),
            trace_key_color: String::new(),
            trace_key_color2: String::new(),
            trace_outline_color: String::new(),
            trace_outline_color2: String::new(),
            trace_text_color: String::new(),
            trace_text_color2: String::new(),
            hover_text_color2: String::new(),
            outline_hover_color2: String::new(),
            passed_text_color2: String::new(),
            outline_passed_color2: String::new(),
            outline_width_dp: 2,
            char_outline: false,
            digit_char_outline: false,
            digit_char_outline_color: String::new(),
            tap_hint_color: String::new(),
            trace_hint_color: String::new(),
            passed_hint_color: String::new(),
            color2_rest: "grad".into(),
            color2_tap: "grad".into(),
            color2_swipe: "grad".into(),
            color2_done: "grad".into(),
            color2_rest_key: String::new(),
            color2_rest_text: String::new(),
            color2_rest_outline: String::new(),
            color2_tap_key: String::new(),
            color2_tap_text: String::new(),
            color2_tap_outline: String::new(),
            color2_swipe_key: String::new(),
            color2_swipe_text: String::new(),
            color2_swipe_outline: String::new(),
            color2_done_key: String::new(),
            color2_done_text: String::new(),
            color2_done_outline: String::new(),
            trail_lift: false,
            trail_extra: "none".into(),
            char_outline_color: String::new(),
            tap_char_outline_color: String::new(),
            trace_char_outline_color: String::new(),
            passed_char_outline_color: String::new(),
            tap_digit_char_outline_color: String::new(),
            tap_key_grad_dir: "top".into(),
            tap_text_grad_dir: "top".into(),
            tap_outline_grad_dir: "top".into(),
            trace_key_grad_dir: "top".into(),
            trace_text_grad_dir: "top".into(),
            trace_outline_grad_dir: "top".into(),
            done_key_grad_dir: "top".into(),
            done_text_grad_dir: "top".into(),
            done_outline_grad_dir: "top".into(),
            trail_width_dp: 4,
            trail_length_percent: 100,
            tap_time_percent: 100,
            trace_time_percent: 100,
            done_time_percent: 100,
            key_font: "system".into(),
            special_outline: false,
            paint_more: false,
            trail_color2: String::new(),
            glow_color2: String::new(),
            tap_text_color2: String::new(),
            outline_tap_color2: String::new(),
            key_macros: BTreeMap::new(),
            key_macros_hold: BTreeMap::new(),
            macro_faces: BTreeMap::new(),
            label_locks: BTreeMap::new(),
            hint_locks: BTreeMap::new(),
            style_slots: serde_json::Value::Array(Vec::new()),
        }
    }
}

impl Default for Settings {
    fn default() -> Self {
        let mut s = Settings::base_default();
        s.style_slots = default_slots_value();
        s
    }
}

/// Nejvic zamcenych klaves (vic jich na klavesnici neni).
const MAX_LOCKS: usize = 64;

/// Zamky poloh: jen ciselny kod klavesy a konecne hodnoty, orezane do rozsahu.
fn clean_locks(map: BTreeMap<String, [f32; 2]>, min: f32, max: f32) -> BTreeMap<String, [f32; 2]> {
    map.into_iter()
        .filter(|(k, v)| k.parse::<u32>().is_ok() && v.iter().all(|n| n.is_finite()))
        .map(|(k, v)| (k, [v[0].clamp(min, max), v[1].clamp(min, max)]))
        .take(MAX_LOCKS)
        .collect()
}

/// Desetinna cisla zaokrouhlena stejne, jako kdyz projdou polem typu f32 (jinak by se profil po nacteni lisil).
fn as_f32(v: serde_json::Value) -> serde_json::Value {
    match v {
        serde_json::Value::Number(n) if n.is_f64() => serde_json::Value::from(f64::from(n.as_f64().unwrap_or(0.0) as f32)),
        serde_json::Value::Array(a) => serde_json::Value::Array(a.into_iter().map(as_f32).collect()),
        other => other,
    }
}

/// Vychozi sloty (spocitaji se jednou): 1 = Default, 2 = Amber, 3 = Paper, 4 = Black&white, 5 = No way!.
fn default_style_slots() -> &'static [StyleSlot] {
    static SLOTS: OnceLock<Vec<StyleSlot>> = OnceLock::new();
    SLOTS.get_or_init(|| {
        let mut base = Settings::base_default();
        base.validate_fields();
        // Jen slouceni klicu: cteni pres serde by volalo default() a tim znovu tuto funkci.
        let plain = base.style_snapshot();
        let from_json = |json: &str| {
            let look: StyleSlot = serde_json::from_str(json).unwrap_or_default();
            let mut slot = plain.clone();
            slot.extend(look.into_iter().map(|(k, v)| (k, as_f32(v))));
            slot
        };
        // Amber a Paper: zakladni vzhled s vlastnimi barvami (Amber bez vyplne klaves, Paper s bilou).
        let colored = |bg: &str, key: &str, text: &str, accent: &str| {
            let mut s = Settings::base_default();
            s.theme = "custom".into();
            s.custom_background = bg.into();
            s.custom_key = key.into();
            s.custom_text = text.into();
            s.accent_color = accent.into();
            s.neon_color = accent.into();
            s.glow_color = accent.into();
            s.key_glow = true;
            s.tap_effect = "neon".into();
            s.glow_style = "neon".into();
            s.validate_fields();
            s.style_snapshot()
        };
        vec![
            from_json(FIRST_SLOT_LOOK),
            colored("#101012", "", "#F5F5F7", "#F59E0B"),
            colored("#E6E8EC", "#FFFFFF", "#15151A", "#2563EB"),
            from_json(crate::looks::BW_LOOK),
            from_json(crate::looks::NOWAY_LOOK),
        ]
    })
}

/// Vychozi vzhled slotu `i` (0..STYLE_SLOTS).
pub fn default_style_slot(i: usize) -> Option<StyleSlot> {
    default_style_slots().get(i).cloned()
}

/// Pripraveny styl `i`: 0..STYLE_SLOTS jsou vychozi vzhledy profilu, za nimi styly navic (viz `EXTRA_LOOKS`).
pub fn ready_look(i: usize) -> Option<StyleSlot> {
    if i < STYLE_SLOTS {
        return default_style_slot(i);
    }
    let json = crate::looks::EXTRA_LOOKS.get(i - STYLE_SLOTS)?;
    let look: StyleSlot = serde_json::from_str(json).ok()?;
    let mut base = Settings::base_default();
    base.validate_fields();
    let mut slot = base.style_snapshot();
    slot.extend(look.into_iter().map(|(k, v)| (k, as_f32(v))));
    Some(slot)
}

/// Drivejsi vychozi sloty 2-5 (index 0 = slot 2); jen pro rozpoznani nezmenenych a jejich nahrazeni.
fn legacy_style_slots() -> &'static [StyleSlot] {
    static SLOTS: OnceLock<Vec<StyleSlot>> = OnceLock::new();
    SLOTS.get_or_init(|| {
        let mut out = Vec::new();
        for (bg, key, text, accent) in LEGACY_SLOT_COLORS {
            let mut s = Settings::base_default();
            s.theme = "custom".into();
            s.custom_background = bg.into();
            s.custom_key = key.into();
            s.custom_text = text.into();
            s.accent_color = accent.into();
            s.neon_color = accent.into();
            s.glow_color = accent.into();
            s.validate_fields();
            out.push(s.style_snapshot());
        }
        out
    })
}

fn default_slots_value() -> serde_json::Value {
    serde_json::Value::Array(default_style_slots().iter().cloned().map(serde_json::Value::Object).collect())
}

/// Presne STYLE_SLOTS slotu; kazdy = vychozi slot prepsany ulozenymi hodnotami, zvalidovany, jen klice STYLE_KEYS.
fn normalize_slots(v: &serde_json::Value) -> serde_json::Value {
    let defaults = default_style_slots();
    let given = v.as_array();
    serde_json::Value::Array(
        (0..STYLE_SLOTS)
            .map(|i| {
                let d = &defaults[i];
                let Some(raw) = given.and_then(|a| a.get(i)).and_then(|s| s.as_object()) else {
                    return serde_json::Value::Object(d.clone());
                };
                match Settings::base_default().overlay(d).and_then(|t| t.overlay(raw)) {
                    Some(mut t) => {
                        t.validate_fields();
                        let snap = t.style_snapshot();
                        // Nezmeneny drivejsi vychozi slot (cele barvy) se nahradi novym jednobarevnym.
                        // Barva klaves se pri porovnani nebere (migrace ji mohla vymazat).
                        let untouched = i >= 1
                            && legacy_style_slots().get(i - 1).is_some_and(|l| {
                                let mut same = snap.clone();
                                if same.get("custom_key").and_then(|v| v.as_str()) == Some("") {
                                    same.insert("custom_key".to_string(), l["custom_key"].clone());
                                }
                                same == *l
                            });
                        if untouched {
                            serde_json::Value::Object(d.clone())
                        } else {
                            serde_json::Value::Object(snap)
                        }
                    }
                    None => serde_json::Value::Object(d.clone()),
                }
            })
            .collect(),
    )
}

/// Zaokrouhli tloustku pisma na nejblizsi stovku a omezi na 100..900.
fn round_weight(w: u32) -> u32 {
    (w.saturating_add(50) / 100 * 100).clamp(100, 900)
}

/// Nejvyse tolik premapovanych klaves se drzi v nastaveni.
pub const MAX_KEY_MAP: usize = 64;
/// Nejvyse tolik klaves s vlastnimi znaky pro dlouhy stisk.
pub const MAX_KEY_ALTS: usize = 64;
/// Nejvyse tolik znaku ma vejir (z kazde strany).
pub const MAX_FAN_LEN: usize = 5;
/// Zvuky klaves: 1 = systemovy, 2 = nahrana kliknuti, 3 = vesmirne tony; musi sedet s `KeyClicks.kt`.
pub const SOUND_STYLES: [&str; 3] = ["1", "2", "3"];

/// Nejvyse tolik maker na klavesach dohromady; musi sedet s MAX_KEY_MACROS v Kotlinu.
pub const MAX_KEY_MACROS: usize = 48;
/// Kolik mist ma nabidka pri podrzeni klavesy (carka a tecka maji pet).
pub const MAX_HOLD_SLOTS: u32 = 5;
/// Pocet obrazku makra (ctyrlistek, srdce, kary, piky, krize, vlocka, diamant, lebka); musi sedet s MacroFaces.COUNT v Kotlinu.
pub const MACRO_FACES: u32 = 15;
/// Nejvyse tolik maker ma v nastaveni zvoleny obrazek.
pub const MAX_MACRO_FACES: usize = 256;
pub const HINT_POSITIONS: [&str; 6] =
    ["top_right", "top_left", "top_center", "bottom_right", "bottom_left", "bottom_center"];

/// Hodnota "poloha napovedy neni zadana" (pro migraci ze `key_hint_pos`).
fn hint_unset() -> f32 {
    f32::NAN
}

/// Hodnota "mezera mezi radky neni zadana" (odvodi se z `key_gap_dp`).
fn row_gap_unset() -> i32 {
    -1
}

#[cfg(test)]
mod tests;
