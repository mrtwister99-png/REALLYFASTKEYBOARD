//! Nastaveni klavesnice. Jediny zdroj pravdy: `settings.json` v app files dir.
//! Kotlin (SettingsActivity) i Rust ctou a zapisuji stejny soubor pres tento modul.

use serde::{Deserialize, Serialize};
use std::collections::BTreeMap;
use std::sync::OnceLock;

pub const LANGUAGES: [&str; 3] = ["cs", "en", "cs+en"];
pub const LAYOUTS: [&str; 2] = ["qwertz", "qwerty"];
pub const KEY_PLACES: [&str; 3] = ["left", "right", "hidden"];
pub const THEMES: [&str; 4] = ["dark", "light", "oled_black", "custom"];
pub const GLOW_STYLES: [&str; 5] = ["neon", "paint", "ghost", "flip", "pixel"];
pub const TAP_EFFECTS: [&str; 8] = ["neon", "glitch", "paint", "ghost", "orbit", "pop", "cut", "plasma"];
/// Vzhled stopy za prstem pri tahu: cara, nebo horici cara (ohen a dohorivajici stopy).
pub const TRAIL_STYLES: [&str; 5] = ["line", "dashed", "fire", "pixel", "wavy"];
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
    "tap_char_outline_color", "trace_char_outline_color", "passed_char_outline_color", "tap_key_grad_dir", "tap_text_grad_dir", "tap_outline_grad_dir", "trace_key_grad_dir", "trace_text_grad_dir", "trace_outline_grad_dir", "done_key_grad_dir", "done_text_grad_dir", "done_outline_grad_dir",
    "special_outline", "paint_more", "trail_color2", "glow_color2", "tap_text_color2", "outline_tap_color2",
    // Rozlozeni daneho profilu: posuny radku a poloha tlacitek emoji / maker ve spodni rade.
    "row_offsets", "row_locks", "macro_key",
];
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
    /// Tlacitko maker ve spodni rade: "left", "right" (vychozi, vedle mezerniku) nebo "hidden"; emoji se otevira jeho podrzenim.
    pub macro_key: String,
    // --- gesta (kazde lze vypnout) ---
    pub gesture_delete_word: bool,
    pub gesture_space_cursor: bool,
    pub gesture_swipe_up_caps: bool,
    pub gesture_swipe_down_hide: bool,
    pub gesture_pinch_resize: bool,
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
    /// Druha barva po stavech (v klidu, po klepnuti, pri tahu, po uspesnem tahu): "grad" prechod uvnitr klavesy, "next" strida klavesy.
    pub color2_rest: String,
    pub color2_tap: String,
    pub color2_swipe: String,
    pub color2_done: String,
    /// Zdvih: klavesy projete tahem se nadzvednou a po chvili klesnou.
    pub trail_lift: bool,
    /// Jina stopa misto zdvihu: "none", "press", "wave", "domino", "draw" (tenka cara po draze prstu).
    pub trail_extra: String,
    /// Barva obrysu znaku (prazdna = barva obrysu klavesy, jinak akcent).
    pub char_outline_color: String,
    /** Barva obrysu znaku po klepnuti, na stope a u uspesneho slova; prazdna = beze zmeny. */
    pub tap_char_outline_color: String,
    pub trace_char_outline_color: String,
    pub passed_char_outline_color: String,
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
    /// Pismo klaves: "system" nebo nazev souboru pisma z assets/fonts (bez cesty).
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
    /// Makro prirazene podrzeni klavesy (klavesa si drzi znak i vzhled): puvodni znak pozice -> id makra.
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
            trail_lift: false,
            trail_extra: "none".into(),
            char_outline_color: String::new(),
            tap_char_outline_color: String::new(),
            trace_char_outline_color: String::new(),
            passed_char_outline_color: String::new(),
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

/// Do verze 2 mely klavesy barvu vzdy nastavenou a o vyplni rozhodoval (kratce) prepinac `key_fill`.
/// Barva se vymaze (= bez vyplne), kdyz byl prepinac vypnuty, nebo u stareho souboru (`old`) neexistoval.
fn drop_unfilled_key_color(obj: &mut serde_json::Map<String, serde_json::Value>, old: bool) {
    let unfilled = match obj.get("key_fill").and_then(|v| v.as_bool()) {
        Some(on) => !on,
        None => old,
    };
    if unfilled && obj.contains_key("custom_key") {
        obj.insert("custom_key".to_string(), serde_json::Value::String(String::new()));
    }
}

/// Totez pro cely ulozeny soubor vcetne slotu stylu.
fn migrate_key_color(root: &mut serde_json::Value) {
    let Some(obj) = root.as_object_mut() else { return };
    let old = obj.get("settings_version").and_then(|v| v.as_u64()).is_some_and(|v| v < 3);
    drop_unfilled_key_color(obj, old);
    if let Some(slots) = obj.get_mut("style_slots").and_then(|v| v.as_array_mut()) {
        for slot in slots.iter_mut().filter_map(|s| s.as_object_mut()) {
            drop_unfilled_key_color(slot, old);
        }
    }
    drop_default_special_outline(obj);
    gradient_second_colors(obj);
}

/// Do verze 4 se druha barva pri tahu a po uspesnem tahu stridala po klavesach; nyni je vychozi prechod.
fn gradient_second_colors(root: &mut serde_json::Map<String, serde_json::Value>) {
    if !root.get("settings_version").and_then(|v| v.as_u64()).is_some_and(|v| v < 5) {
        return;
    }
    let gradient = |obj: &mut serde_json::Map<String, serde_json::Value>| {
        for k in ["color2_swipe", "color2_done"] {
            if obj.contains_key(k) {
                obj.insert(k.to_string(), serde_json::Value::String("grad".to_string()));
            }
        }
    };
    gradient(root);
    if let Some(slots) = root.get_mut("style_slots").and_then(|v| v.as_array_mut()) {
        for slot in slots.iter_mut().filter_map(|s| s.as_object_mut()) {
            gradient(slot);
        }
    }
}

/// Do verze 3 mely ulozene profily 1-5 z drivejsiho vychoziho vzhledu zapnuty obrys specialnich klaves.
/// Dnesni vychozi vzhled je bez obrysu, proto se v profilech jednou vypne.
fn drop_default_special_outline(root: &mut serde_json::Map<String, serde_json::Value>) {
    if !root.get("settings_version").and_then(|v| v.as_u64()).is_some_and(|v| v < 4) {
        return;
    }
    if let Some(slots) = root.get_mut("style_slots").and_then(|v| v.as_array_mut()) {
        for slot in slots.iter_mut().filter_map(|s| s.as_object_mut()) {
            if slot.contains_key("special_outline") {
                slot.insert("special_outline".to_string(), serde_json::Value::Bool(false));
            }
        }
    }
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
pub const MAX_FAN_LEN: usize = 8;
/// Nejvyse tolik klaves s prirazenym makrem.
pub const MAX_KEY_MACROS: usize = 16;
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

/// Jediny znak, ktery neni mezera ani ridici.
fn single_char(s: &str) -> Option<char> {
    let mut it = s.chars();
    let c = it.next()?;
    if it.next().is_some() || c.is_whitespace() || c.is_control() {
        return None;
    }
    Some(c)
}

pub const SETTINGS_VERSION: u32 = 5;
pub const DEFAULT_ACCENT: &str = "#0080FF";
/// Vychozi accent barva do verze 1 (oranzova).
const LEGACY_ACCENT: &str = "#F59E0B";

/// `#RRGGBB` nebo `#AARRGGBB`.
pub fn is_hex_color(s: &str) -> bool {
    let b = s.as_bytes();
    (b.len() == 7 || b.len() == 9) && b[0] == b'#' && b[1..].iter().all(|c| c.is_ascii_hexdigit())
}

fn fix_color(value: &mut String, default: &str) {
    if is_hex_color(value) {
        *value = value.to_ascii_uppercase();
    } else {
        *value = default.to_string();
    }
}

/// Prazdna hodnota = automaticka barva; jinak platna barva, nebo prazdno.
fn fix_optional_color(value: &mut String) {
    if is_hex_color(value) {
        *value = value.to_ascii_uppercase();
    } else {
        value.clear();
    }
}

/// Neznamy smer prechodu = shora.
fn fix_grad_dir(value: &mut String) {
    if !GRAD_DIRS.contains(&value.as_str()) {
        *value = "top".into();
    }
}

/// Jako `fix_optional_color`, navic povoli duhu (bez ohledu na velikost pismen).
fn fix_optional_color_or_rainbow(value: &mut String) {
    if value.eq_ignore_ascii_case(RAINBOW) {
        *value = RAINBOW.to_string();
    } else {
        fix_optional_color(value);
    }
}

/// Jako `fix_color`, navic povoli duhu.
fn fix_color_or_rainbow(value: &mut String, default: &str) {
    if value.eq_ignore_ascii_case(RAINBOW) {
        *value = RAINBOW.to_string();
    } else {
        fix_color(value, default);
    }
}

/// Stara pojmenovana poloha napovedy -> (x, y).
fn legacy_hint_xy(pos: &str) -> (f32, f32) {
    let x = match pos {
        "top_left" | "bottom_left" => 0.0,
        "top_center" | "bottom_center" => 0.5,
        _ => 1.0,
    };
    let y = if pos.starts_with("bottom") { 1.0 } else { 0.0 };
    (x, y)
}

impl Settings {
    /// Orizne hodnoty do povolenych rozsahu a nahradi neplatne volby vychozimi (vcetne slotu stylu).
    pub fn validate(&mut self) {
        self.validate_fields();
        self.style_slots = normalize_slots(&self.style_slots);
    }

    /// Nastaveni po prvni instalaci: vychozi hodnoty se vzhledem profilu 1. `default()` zustava zakladni,
    /// protoze z nej se doplnuji chybejici klice ulozenych souboru.
    pub fn first_run() -> Settings {
        let base = Settings::default();
        let mut s = base.overlay(&default_style_slots()[0]).unwrap_or(base);
        s.validate_fields();
        s
    }

    /// Soucasny vzhled jako slot stylu (jen klice STYLE_KEYS).
    pub fn style_snapshot(&self) -> StyleSlot {
        let mut out = StyleSlot::new();
        if let Ok(serde_json::Value::Object(all)) = serde_json::to_value(self) {
            for k in STYLE_KEYS {
                if let Some(v) = all.get(*k) {
                    out.insert((*k).to_string(), v.clone());
                }
            }
        }
        out
    }

    /// Vzhled ke sdileni kamaradovi: STYLE_KEYS + SHARE_EXTRA_KEYS (zadna makra, povely, slovnik ani mapy kláves).
    pub fn share_snapshot(&self) -> StyleSlot {
        let mut out = self.style_snapshot();
        if let Ok(serde_json::Value::Object(all)) = serde_json::to_value(self) {
            for k in SHARE_EXTRA_KEYS {
                if let Some(v) = all.get(*k) {
                    out.insert((*k).to_string(), v.clone());
                }
            }
        }
        out
    }

    /// Nastaveni s cizim vzhledem (jen klice STYLE_KEYS a SHARE_EXTRA_KEYS, zvalidovane); None = nic pouzitelneho / spatny typ.
    pub fn with_share(&self, slot: &StyleSlot) -> Option<Settings> {
        let mut all = match serde_json::to_value(self) {
            Ok(serde_json::Value::Object(m)) => m,
            _ => return None,
        };
        let mut any = false;
        // Sdileny vzhled s vypnutou vyplni (starsi verze) = klavesy bez barvy.
        let mut slot = slot.clone();
        drop_unfilled_key_color(&mut slot, false);
        for k in STYLE_KEYS.iter().chain(SHARE_EXTRA_KEYS.iter()) {
            if let Some(v) = slot.get(*k) {
                all.insert((*k).to_string(), v.clone());
                any = true;
            }
        }
        if !any {
            return None;
        }
        let mut s: Settings = serde_json::from_value(serde_json::Value::Object(all)).ok()?;
        s.validate();
        Some(s)
    }

    /// Kopie s hodnotami ze slotu (jen klice STYLE_KEYS), bez validace; None, kdyz hodnota nema spravny typ.
    fn overlay(&self, slot: &StyleSlot) -> Option<Settings> {
        let mut all = match serde_json::to_value(self) {
            Ok(serde_json::Value::Object(m)) => m,
            _ => return None,
        };
        for k in STYLE_KEYS {
            if let Some(v) = slot.get(*k) {
                all.insert((*k).to_string(), v.clone());
            }
        }
        serde_json::from_value(serde_json::Value::Object(all)).ok()
    }

    /// Nastaveni s vzhledem ze slotu; ostatni nastaveni (jazyk, mapy, makra...) i sloty zustanou.
    pub fn with_style(&self, slot: &StyleSlot) -> Settings {
        let mut s = self.overlay(slot).unwrap_or_else(|| self.clone());
        s.validate();
        s
    }

    fn validate_fields(&mut self) {
        let d = Settings::base_default();
        if !LANGUAGES.contains(&self.language.as_str()) {
            self.language = d.language.clone();
        }
        if !LAYOUTS.contains(&self.layout.as_str()) {
            self.layout = d.layout.clone();
        }
        if !THEMES.contains(&self.theme.as_str()) {
            self.theme = d.theme.clone();
        }
        if !self.swipe_sensitivity.is_finite() {
            self.swipe_sensitivity = 1.0;
        }
        self.swipe_sensitivity = self.swipe_sensitivity.clamp(0.5, 1.5);
        self.vibration_ms = self.vibration_ms.min(50);
        if !VOICE_ENGINES.contains(&self.voice_engine.as_str()) {
            self.voice_engine = d.voice_engine.clone();
        }
        if self.voice_silence_ds != 0 {
            self.voice_silence_ds = self.voice_silence_ds.clamp(5, 50);
        }
        self.fan_left = self.fan_left.chars().filter(|c| !c.is_whitespace() && !c.is_control()).take(MAX_FAN_LEN).collect();
        self.fan_right = self.fan_right.chars().filter(|c| !c.is_whitespace() && !c.is_control()).take(MAX_FAN_LEN).collect();
        self.key_height_dp = self.key_height_dp.clamp(40, 72);
        self.bar_height_dp = self.bar_height_dp.clamp(36, 64);
        self.keyboard_height_percent = self.keyboard_height_percent.clamp(30, 50);
        self.long_press_delay_ms = self.long_press_delay_ms.clamp(150, 500);
        self.clipboard_ttl_minutes = self.clipboard_ttl_minutes.clamp(1, 1440);
        self.key_radius_dp = self.key_radius_dp.clamp(2, 22);
        self.key_gap_dp = self.key_gap_dp.clamp(0, 10);
        // 0 = automaticka sirka; 23 je leva poloha posuvniku, ktera ji znamena.
        self.key_width_dp = match self.key_width_dp {
            0 | 23 => 0,
            w => w.clamp(24, 48),
        };
        self.trail_width_dp = self.trail_width_dp.clamp(1, 12);
        self.trail_length_percent = self.trail_length_percent.clamp(30, 200);
        // Nazev pisma: jen jednoduchy nazev souboru (zadna cesta), jinak systemove.
        if self.key_font.is_empty() || self.key_font.len() > 64 || self.key_font.contains(['/', '\\'])|| self.key_font.contains("..") {
            self.key_font = "system".into();
        }
        if self.row_gap_dp < 0 {
            self.row_gap_dp = (self.key_gap_dp as f32 * 1.6).round() as i32;
        }
        self.row_gap_dp = self.row_gap_dp.clamp(0, 16);
        self.row_locks.resize(crate::layout::ROW_OFFSET_SLOTS, false);
        self.row_offsets.resize(crate::layout::ROW_OFFSET_SLOTS, 0.0);
        for v in &mut self.row_offsets {
            *v = if v.is_finite() { (v.clamp(-1.0, 1.0) * 1000.0).round() / 1000.0 } else { 0.0 };
        }
        self.key_text_percent = self.key_text_percent.clamp(70, 200);
        match self.glow_style.as_str() { "blink" => self.glow_style = "neon".into(), "fill" => self.glow_style = "paint".into(), "fly" => self.glow_style = "ghost".into(), _ => {} }
        if !GLOW_STYLES.contains(&self.glow_style.as_str()) {
            self.glow_style = d.glow_style.clone();
        }
        if !TRAIL_STYLES.contains(&self.trail_style.as_str()) {
            self.trail_style = d.trail_style.clone();
        }
        if self.tap_effect == "vanish" {
            self.tap_effect = "glitch".into();
        }
        if !TAP_EFFECTS.contains(&self.tap_effect.as_str()) {
            self.tap_effect = d.tap_effect.clone();
        }
        for v in [&mut self.key_label_x, &mut self.key_label_y] {
            *v = if v.is_finite() { v.clamp(0.0, 1.0) } else { 0.5 };
        }
        // Makro jde dat jen na podrzeni: starsi prirazeni na klik se tam presunou (co uz na podrzeni je, ma prednost).
        for (k, v) in std::mem::take(&mut self.key_macros) {
            self.key_macros_hold.entry(k).or_insert(v);
        }
        self.key_macros_hold = std::mem::take(&mut self.key_macros_hold)
            .into_iter()
            .filter(|(k, v)| single_char(k).is_some() && *v > 0)
            .take(MAX_KEY_MACROS)
            .collect();
        self.macro_faces = std::mem::take(&mut self.macro_faces)
            .into_iter()
            .filter(|(k, v)| k.parse::<u64>().is_ok() && *v < MACRO_FACES)
            .take(MAX_MACRO_FACES)
            .collect();
        self.label_locks = clean_locks(std::mem::take(&mut self.label_locks), 0.0, 1.0);
        self.hint_locks = clean_locks(std::mem::take(&mut self.hint_locks), -1.0, 2.0);
        self.hint_percent = self.hint_percent.clamp(60, 180);
        self.key_map = std::mem::take(&mut self.key_map)
            .into_iter()
            .filter(|(k, v)| matches!((single_char(k), single_char(v)), (Some(a), Some(b)) if a != b))
            .take(MAX_KEY_MAP)
            .collect();
        self.key_alts = std::mem::take(&mut self.key_alts)
            .into_iter()
            .filter(|(k, _)| single_char(k).is_some())
            .map(|(k, v)| {
                let limit = crate::layout::hold_limit(&k);
                let v: String = v.chars().filter(|c| !c.is_whitespace() && !c.is_control()).take(limit).collect();
                (k, v)
            })
            .take(MAX_KEY_ALTS)
            .collect();
        if !HINT_POSITIONS.contains(&self.key_hint_pos.as_str()) {
            self.key_hint_pos = d.key_hint_pos.clone();
        }
        let ok = |v: f32| v.is_finite() && (-1.0..=2.0).contains(&v);
        if !ok(self.key_hint_x) || !ok(self.key_hint_y) {
            let (x, y) = legacy_hint_xy(&self.key_hint_pos);
            self.key_hint_x = x;
            self.key_hint_y = y;
        }
        if !KEY_PLACES.contains(&self.macro_key.as_str()) {
            self.macro_key = d.macro_key.clone();
        }
        fix_optional_color_or_rainbow(&mut self.popup_color);
        fix_optional_color_or_rainbow(&mut self.alts_color);
        fix_optional_color_or_rainbow(&mut self.hint_color);
        fix_optional_color_or_rainbow(&mut self.passed_text_color);
        fix_optional_color_or_rainbow(&mut self.tap_text_color);
        fix_optional_color_or_rainbow(&mut self.hover_text_color);
        self.label_weight = round_weight(self.label_weight);
        self.digit_weight = round_weight(self.digit_weight);
        fix_optional_color_or_rainbow(&mut self.trail_color);
        fix_optional_color_or_rainbow(&mut self.text_color2);
        fix_optional_color_or_rainbow(&mut self.digit_text_color);
        fix_optional_color_or_rainbow(&mut self.digit_key_color);
        fix_optional_color_or_rainbow(&mut self.digit_key_color2);
        fix_optional_color_or_rainbow(&mut self.digit_text_color2);
        fix_grad_dir(&mut self.bg_grad_dir);
        fix_grad_dir(&mut self.key_grad_dir);
        fix_grad_dir(&mut self.digit_key_grad_dir);
        fix_grad_dir(&mut self.text_grad_dir);
        fix_grad_dir(&mut self.digit_text_grad_dir);
        fix_grad_dir(&mut self.outline_grad_dir);
        fix_optional_color_or_rainbow(&mut self.key_color2);
        fix_optional_color_or_rainbow(&mut self.background_color2);
        fix_color_or_rainbow(&mut self.paint_color1, &d.paint_color1);
        fix_color_or_rainbow(&mut self.paint_color2, &d.paint_color2);
        fix_color_or_rainbow(&mut self.paint_color3, &d.paint_color3);
        fix_color_or_rainbow(&mut self.paint_color4, &d.paint_color4);
        fix_color_or_rainbow(&mut self.paint_color5, &d.paint_color5);
        fix_color_or_rainbow(&mut self.paint_color6, &d.paint_color6);
        fix_color_or_rainbow(&mut self.neon_color, &d.neon_color);
        fix_optional_color_or_rainbow(&mut self.neon_color2);
        fix_optional_color_or_rainbow(&mut self.tap_key_color);
        fix_optional_color_or_rainbow(&mut self.outline_color);
        fix_optional_color_or_rainbow(&mut self.outline_color2);
        fix_optional_color_or_rainbow(&mut self.digit_outline_color);
        fix_optional_color_or_rainbow(&mut self.digit_outline_color2);
        fix_optional_color_or_rainbow(&mut self.outline_tap_color);
        fix_optional_color_or_rainbow(&mut self.outline_hover_color);
        fix_optional_color_or_rainbow(&mut self.outline_passed_color);
        fix_optional_color_or_rainbow(&mut self.trace_key_color);
        fix_optional_color_or_rainbow(&mut self.trace_key_color2);
        fix_optional_color_or_rainbow(&mut self.trace_outline_color);
        fix_optional_color_or_rainbow(&mut self.trace_outline_color2);
        fix_optional_color_or_rainbow(&mut self.trace_text_color);
        fix_optional_color_or_rainbow(&mut self.trace_text_color2);
        fix_optional_color_or_rainbow(&mut self.hover_text_color2);
        fix_optional_color_or_rainbow(&mut self.outline_hover_color2);
        fix_optional_color_or_rainbow(&mut self.passed_text_color2);
        fix_optional_color_or_rainbow(&mut self.outline_passed_color2);
        self.outline_width_dp = self.outline_width_dp.clamp(1, 6);
        self.word_x = if self.word_x.is_finite() { self.word_x.clamp(0.0, 1.0) } else { d.word_x };
        self.word_y = if self.word_y.is_finite() { self.word_y.clamp(0.0, 1.0) } else { d.word_y };
        fix_optional_color_or_rainbow(&mut self.trail_color2);
        fix_optional_color_or_rainbow(&mut self.glow_color2);
        fix_optional_color_or_rainbow(&mut self.char_outline_color);
        fix_optional_color(&mut self.tap_char_outline_color);
        fix_optional_color(&mut self.trace_char_outline_color);
        fix_optional_color(&mut self.passed_char_outline_color);
        if !GRAD_DIRS.contains(&self.tap_key_grad_dir.as_str()) {
            self.tap_key_grad_dir = "top".into();
        }
        if !GRAD_DIRS.contains(&self.tap_text_grad_dir.as_str()) {
            self.tap_text_grad_dir = "top".into();
        }
        if !GRAD_DIRS.contains(&self.tap_outline_grad_dir.as_str()) {
            self.tap_outline_grad_dir = "top".into();
        }
        if !GRAD_DIRS.contains(&self.trace_key_grad_dir.as_str()) {
            self.trace_key_grad_dir = "top".into();
        }
        if !GRAD_DIRS.contains(&self.trace_text_grad_dir.as_str()) {
            self.trace_text_grad_dir = "top".into();
        }
        if !GRAD_DIRS.contains(&self.trace_outline_grad_dir.as_str()) {
            self.trace_outline_grad_dir = "top".into();
        }
        if !GRAD_DIRS.contains(&self.done_key_grad_dir.as_str()) {
            self.done_key_grad_dir = "top".into();
        }
        if !GRAD_DIRS.contains(&self.done_text_grad_dir.as_str()) {
            self.done_text_grad_dir = "top".into();
        }
        if !GRAD_DIRS.contains(&self.done_outline_grad_dir.as_str()) {
            self.done_outline_grad_dir = "top".into();
        }
        fix_optional_color_or_rainbow(&mut self.digit_char_outline_color);
        fix_optional_color_or_rainbow(&mut self.tap_hint_color);
        fix_optional_color_or_rainbow(&mut self.trace_hint_color);
        fix_optional_color_or_rainbow(&mut self.passed_hint_color);
        // Vzdy plati jen jedna stopa: jina stopa (i vypnuta, "off") vypina zdvih.
        if !["none", "off", "press", "wave", "domino", "draw"].contains(&self.trail_extra.as_str()) {
            self.trail_extra = "none".into();
        }
        if self.trail_extra != "none" {
            self.trail_lift = false;
        }
        for (value, def) in [(&mut self.color2_rest, &d.color2_rest), (&mut self.color2_tap, &d.color2_tap),
            (&mut self.color2_swipe, &d.color2_swipe), (&mut self.color2_done, &d.color2_done)]
        {
            if value != "grad" && value != "next" {
                value.clone_from(def);
            }
        }
        // Hranice gumy: konecne cislo 1 az 8 klaves.
        let full = if self.erase_full_at.is_finite() { self.erase_full_at } else { d.erase_full_at };
        self.erase_full_at = (full.clamp(1.0, 8.0) * 100.0).round() / 100.0;
        if self.sound_style != "1" && self.sound_style != "2" {
            self.sound_style = "1".into();
        }
        fix_optional_color_or_rainbow(&mut self.tap_text_color2);
        fix_optional_color_or_rainbow(&mut self.outline_tap_color2);
        fix_color_or_rainbow(&mut self.glow_color, &d.glow_color);
        fix_color_or_rainbow(&mut self.accent_color, &d.accent_color);
        fix_color_or_rainbow(&mut self.custom_background, &d.custom_background);
        // Prazdna barva klaves = klavesy bez vyplne.
        fix_optional_color_or_rainbow(&mut self.custom_key);
        fix_color_or_rainbow(&mut self.custom_text, &d.custom_text);
    }

    /// Nacte nastaveni z JSON. Chybejici pole dostanou vychozi hodnoty,
    /// neplatny JSON vraci `None`.
    pub fn from_json(json: &str) -> Option<Settings> {
        let mut value: serde_json::Value = serde_json::from_str(json).ok()?;
        migrate_key_color(&mut value);
        let mut s: Settings = serde_json::from_value(value).ok()?;
        // Migrace: kdo mel puvodni vychozi oranzovou, dostane novou vychozi modrou (jen pred verzi 2).
        if s.settings_version < 2 && s.accent_color.eq_ignore_ascii_case(LEGACY_ACCENT) {
            s.accent_color = DEFAULT_ACCENT.into();
        }
        if s.settings_version < SETTINGS_VERSION {
            s.settings_version = SETTINGS_VERSION;
        }
        s.validate();
        Some(s)
    }

    pub fn to_json(&self) -> String {
        serde_json::to_string(self).unwrap_or_else(|_| "{}".to_string())
    }

    pub fn uses_lang(&self, lang: &str) -> bool {
        self.language.split('+').any(|l| l == lang)
    }

    pub fn is_qwertz(&self) -> bool {
        self.layout == "qwertz"
    }

    /// Dalsi jazyk v poradi cs -> en -> cs+en (globus / dlouhy stisk mezerniku).
    /// Rozlozeni se prepne spolu s jazykem.
    pub fn cycle_language(&mut self) {
        let (lang, layout) = match self.language.as_str() {
            "cs" => ("en", "qwerty"),
            "en" => ("cs+en", "qwertz"),
            _ => ("cs", "qwertz"),
        };
        self.language = lang.into();
        self.layout = layout.into();
    }

    pub fn language_label(&self) -> &'static str {
        match self.language.as_str() {
            "cs" => "Čeština",
            "en" => "English",
            _ => "Čeština · English",
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn voice_button_defaults_on_and_roundtrips() {
        assert!(Settings::default().voice_button);
        assert!(!Settings::from_json(r#"{"voice_button":false}"#).unwrap().voice_button);
        // stary klic voice_trigger se ignoruje
        assert!(!Settings::from_json(r#"{"voice_trigger":"enter"}"#).unwrap().to_json().contains("voice_trigger"));
    }

    #[test]
    fn layout_keys_belong_to_profiles() {
        for k in ["row_offsets", "row_locks", "macro_key"] {
            assert!(STYLE_KEYS.contains(&k), "{k}");
        }
    }

    #[test]
    fn row_locks_are_padded_and_round_trip() {
        assert_eq!(Settings::default().row_locks, vec![false; 5]);
        let s = Settings::from_json(r#"{"row_locks":[true,false,true]}"#).unwrap();
        assert_eq!(s.row_locks, vec![true, false, true, false, false]);
        assert_eq!(Settings::from_json(&s.to_json()).unwrap().row_locks, s.row_locks);
    }

    #[test]
    fn row_offsets_are_padded_and_clamped() {
        let d = Settings::default();
        assert_eq!(d.row_offsets, vec![0.0; 5]);
        let s = Settings::from_json(r#"{"row_offsets":[2.0,-3.0,0.12345]}"#).unwrap();
        assert_eq!(s.row_offsets, vec![1.0, -1.0, 0.123, 0.0, 0.0]);
        let s = Settings::from_json(r#"{"row_offsets":[0,0,0,0,0,0,0,9]}"#).unwrap();
        assert_eq!(s.row_offsets.len(), 5);
        assert_eq!(Settings::from_json(&s.to_json()).unwrap().row_offsets, s.row_offsets);
    }

    #[test]
    fn char_outline_color_is_optional_style_key() {
        assert_eq!(Settings::default().char_outline_color, "");
        let s = Settings::from_json(r##"{"char_outline_color":"#abcdef"}"##).unwrap();
        assert_eq!(s.char_outline_color, "#ABCDEF");
        assert_eq!(Settings::from_json(r#"{"char_outline_color":"bad"}"#).unwrap().char_outline_color, "");
        assert!(STYLE_KEYS.contains(&"char_outline_color"));
    }

    #[test]
    fn second_color_modes_default_to_gradient_and_reject_other_values() {
        let d = Settings::default();
        assert_eq!((d.color2_rest.as_str(), d.color2_tap.as_str(), d.color2_swipe.as_str(), d.color2_done.as_str()), ("grad", "grad", "grad", "grad"));
        let s = Settings::from_json(r#"{"color2_rest":"next","color2_tap":"x","color2_swipe":"grad","color2_done":""}"#).unwrap();
        assert_eq!((s.color2_rest.as_str(), s.color2_tap.as_str(), s.color2_swipe.as_str(), s.color2_done.as_str()), ("next", "grad", "grad", "grad"));
        assert_eq!(Settings::from_json(&s.to_json()).unwrap().color2_swipe, "grad");
        for k in ["color2_rest", "color2_tap", "color2_swipe", "color2_done"] {
            assert!(STYLE_KEYS.contains(&k));
        }
    }

    #[test]
    fn trail_extra_is_validated_and_replaces_lift() {
        assert_eq!(Settings::default().trail_extra, "none");
        for v in ["off", "press", "wave", "domino", "draw"] {
            let s = Settings::from_json(&format!(r#"{{"trail_extra":"{v}","trail_lift":true}}"#)).unwrap();
            let back = Settings::from_json(&s.to_json()).unwrap();
            assert_eq!((back.trail_extra.as_str(), back.trail_lift), (v, false));
        }
        let s = Settings::from_json(r#"{"trail_extra":"x","trail_lift":true}"#).unwrap();
        assert_eq!((s.trail_extra.as_str(), s.trail_lift), ("none", true));
        assert!(STYLE_KEYS.contains(&"trail_extra"));
    }

    #[test]
    fn hint_colors_for_tap_trace_and_word() {
        let d = Settings::default();
        assert!(d.tap_hint_color.is_empty() && d.trace_hint_color.is_empty() && d.passed_hint_color.is_empty());
        let s = Settings::from_json(r##"{"tap_hint_color":"#ff0000","trace_hint_color":"#00ff00","passed_hint_color":"modra"}"##).unwrap();
        let back = Settings::from_json(&s.to_json()).unwrap();
        assert_eq!((back.tap_hint_color.as_str(), back.trace_hint_color.as_str(), back.passed_hint_color.as_str()), ("#FF0000", "#00FF00", ""));
        for k in ["tap_hint_color", "trace_hint_color", "passed_hint_color"] {
            assert!(STYLE_KEYS.contains(&k), "{k}");
        }
    }

    #[test]
    fn key_shadow_is_off_by_default_everywhere() {
        let s = Settings::default();
        assert!(!s.key_shadow);
        // stin ma jen vzhled Black&white (profil 4)
        for i in 0..STYLE_SLOTS {
            assert_eq!(default_style_slot(i).unwrap()["key_shadow"], i == 3, "slot {i}");
        }
        assert!(Settings::from_json(r#"{"key_shadow":true}"#).unwrap().key_shadow);
    }

    #[test]
    fn extra_ready_looks_load_without_changes() {
        for i in STYLE_SLOTS..STYLE_SLOTS + 6 {
            let look = ready_look(i).expect("styl navic");
            assert_eq!(look.len(), STYLE_KEYS.len(), "styl {i}");
            // Validace nesmi zadnou hodnotu tise zmenit, jinak by styl vypadal jinak, nez byl ulozen.
            let applied = Settings::default().with_style(&look);
            let mut checked = applied.clone();
            checked.validate();
            for (k, v) in checked.style_snapshot() {
                assert_eq!(&look[&k], &v, "styl {i}, klic {k}");
            }
        }
        assert!(ready_look(STYLE_SLOTS + 6).is_none());
    }

    #[test]
    fn position_locks_are_cleaned_and_kept_in_styles() {
        let s = Settings::default();
        assert!(s.label_locks.is_empty() && s.hint_locks.is_empty());
        let s = Settings::from_json(r#"{"label_locks":{"97":[2.0,-1.0],"x":[0.5,0.5]},"hint_locks":{"98":[-5.0,0.25]}}"#).unwrap();
        assert_eq!(s.label_locks.len(), 1);
        assert_eq!(s.label_locks["97"], [1.0, 0.0]);
        assert_eq!(s.hint_locks["98"], [-1.0, 0.25]);
        assert_eq!(Settings::from_json(&s.to_json()).unwrap().hint_locks, s.hint_locks);
        assert!(STYLE_KEYS.contains(&"label_locks") && STYLE_KEYS.contains(&"hint_locks"));
        assert_eq!(Settings::default().with_style(&s.style_snapshot()).label_locks, s.label_locks);
    }

    /// Kotlin ma v `Settings.kt` nahradni hodnoty pro cteni JSON: musi byt stejne jako vychozi hodnoty v Rustu.
    #[test]
    fn kotlin_fallbacks_match_rust_defaults() {
        let kotlin = include_str!("../../../app/src/main/java/cz/reallyfast/Settings.kt");
        let mut base = Settings::base_default();
        base.validate_fields();
        let rust = serde_json::to_value(&base).unwrap();
        // row_gap_dp: -1 v Kotlinu znamena "spocitej z mezery mezi klavesami".
        let skip = ["row_gap_dp"];
        let mut checked = 0;
        let mut wrong = Vec::new();
        for kind in ["optBoolean", "optString", "optInt", "optDouble"] {
            for part in kotlin.split(&format!("json.{kind}(\"")).skip(1) {
                let Some((key, rest)) = part.split_once('"') else { continue };
                // Bez nahradni hodnoty neni co porovnavat.
                let Some(rest) = rest.strip_prefix(", ") else { continue };
                let literal = if let Some(text) = rest.strip_prefix('"') {
                    serde_json::Value::from(text.split('"').next().unwrap_or(""))
                } else {
                    let word = rest.split(')').next().unwrap_or("").trim();
                    serde_json::from_str(word).unwrap_or_else(|_| panic!("necitelna hodnota u {key}: {word}"))
                };
                if skip.contains(&key) {
                    continue;
                }
                let Some(expected) = rust.get(key) else {
                    wrong.push(format!("{key}: v Rustu takovy klic neni"));
                    continue;
                };
                let same = match (literal.as_f64(), expected.as_f64()) {
                    (Some(a), Some(b)) => (a - b).abs() < 1e-6,
                    _ => &literal == expected,
                };
                if !same {
                    wrong.push(format!("{key}: Kotlin {literal}, Rust {expected}"));
                }
                checked += 1;
            }
        }
        assert!(checked > 100, "prectenych hodnot jen {checked}: zmenil se zapis v Settings.kt?");
        assert!(wrong.is_empty(), "{}", wrong.join("\n"));
    }

    #[test]
    fn trail_length_and_wavy_style() {
        assert_eq!(Settings::default().trail_length_percent, 100);
        let s = Settings::from_json(r#"{"trail_length_percent":160,"trail_style":"wavy"}"#).unwrap();
        let back = Settings::from_json(&s.to_json()).unwrap();
        assert_eq!((back.trail_length_percent, back.trail_style.as_str()), (160, "wavy"));
        assert_eq!(Settings::from_json(r#"{"trail_length_percent":1}"#).unwrap().trail_length_percent, 30);
        assert_eq!(Settings::from_json(r#"{"trail_length_percent":9000}"#).unwrap().trail_length_percent, 200);
        assert!(STYLE_KEYS.contains(&"trail_length_percent"));
    }

    #[test]
    fn trail_lift_is_off_by_default_and_a_style_key() {
        let d = Settings::default();
        assert!(!d.trail_lift);
        let s = Settings::from_json(r#"{"trail_lift":true}"#).unwrap();
        let back = Settings::from_json(&s.to_json()).unwrap();
        assert!(back.trail_lift);
        assert!(STYLE_KEYS.contains(&"trail_lift"));
    }

    #[test]
    fn autosave_style_defaults_on_and_is_not_part_of_a_style() {
        assert!(Settings::default().autosave_style);
        let s = Settings::from_json(r#"{"autosave_style":false}"#).unwrap();
        assert!(!s.autosave_style);
        assert!(!Settings::from_json(&s.to_json()).unwrap().autosave_style);
        assert!(!Settings::default().style_snapshot().contains_key("autosave_style"));
    }

    #[test]
    fn auto_replace_defaults_on_and_round_trips() {
        assert!(Settings::default().auto_replace);
        let s = Settings::from_json(r#"{"auto_replace":false}"#).unwrap();
        assert!(!s.auto_replace);
        assert!(!Settings::from_json(&s.to_json()).unwrap().auto_replace);
        assert!(!Settings::default().style_snapshot().contains_key("auto_replace"));
    }

    #[test]
    fn auto_diacritics_defaults_on_and_round_trips() {
        assert!(Settings::default().auto_diacritics);
        let s = Settings::from_json(r#"{"auto_diacritics":false}"#).unwrap();
        assert!(!s.auto_diacritics);
        assert!(!Settings::from_json(&s.to_json()).unwrap().auto_diacritics);
    }

    #[test]
    fn defaults_match_spec() {
        let s = Settings::default();
        assert_eq!(s.language, "cs+en");
        assert_eq!(s.layout, "qwertz");
        assert!(s.swipe_enabled && s.autocorrect && s.auto_diacritics && s.predictions && s.learn_from_typing);
        assert_eq!(s.swipe_sensitivity, 1.0);
        assert_eq!(s.vibration_ms, 10);
        assert!(!s.sound_enabled);
        assert_eq!(s.key_height_dp, 56);
        assert_eq!(s.bar_height_dp, 44);
        assert_eq!(s.keyboard_height_percent, 38);
        assert_eq!(s.theme, "dark");
        assert_eq!(s.accent_color, "#0080FF");
        assert!(s.show_number_row && s.show_suggestions && s.auto_capitalize && s.double_space_to_period);
        assert_eq!(s.long_press_delay_ms, 250);
    }

    #[test]
    fn json_roundtrip() {
        let mut s = Settings::default();
        s.language = "en".into();
        s.swipe_sensitivity = 1.3;
        s.theme = "oled_black".into();
        let back = Settings::from_json(&s.to_json()).unwrap();
        assert_eq!(back, s);
    }

    #[test]
    fn missing_fields_get_defaults() {
        let s = Settings::from_json(r#"{"language":"cs","vibration_ms":0}"#).unwrap();
        assert_eq!(s.language, "cs");
        assert_eq!(s.vibration_ms, 0);
        assert_eq!(s.key_height_dp, 56);
        assert!(s.swipe_enabled);
    }

    #[test]
    fn second_digit_colors_and_gradient_directions() {
        let d = Settings::default();
        assert_eq!((d.digit_key_color2.as_str(), d.digit_text_color2.as_str()), ("", ""));
        let s = Settings::from_json(r##"{"digit_key_color2":"#ff0000","digit_text_color2":"rainbow","digit_outline_color":"#00ff00","digit_outline_color2":"rainbow"}"##).unwrap();
        assert_eq!((s.digit_key_color2.as_str(), s.digit_text_color2.as_str()), ("#FF0000", "rainbow"));
        assert_eq!((s.digit_outline_color.as_str(), s.digit_outline_color2.as_str()), ("#00FF00", "rainbow"));
        let bad = Settings::from_json(r##"{"digit_outline_color":"zelena","digit_outline_color2":"#12"}"##).unwrap();
        assert_eq!((bad.digit_outline_color.as_str(), bad.digit_outline_color2.as_str()), ("", ""));
        assert_eq!((d.digit_outline_color.as_str(), d.digit_outline_color2.as_str()), ("", ""));
        assert!(Settings::from_json(&s.to_json()).unwrap() == s);
        assert_eq!(d.bg_grad_dir.as_str(), "top");
        let s = Settings::from_json(r#"{"bg_grad_dir":"left","key_grad_dir":"bottom","text_grad_dir":"right","outline_grad_dir":"diag"}"#).unwrap();
        assert_eq!((s.bg_grad_dir.as_str(), s.key_grad_dir.as_str(), s.text_grad_dir.as_str(), s.outline_grad_dir.as_str()), ("left", "bottom", "right", "top"));
        for k in ["digit_key_color2", "digit_text_color2", "digit_outline_color", "digit_outline_color2", "bg_grad_dir", "key_grad_dir", "digit_key_grad_dir", "text_grad_dir", "digit_text_grad_dir", "outline_grad_dir"] {
            assert!(STYLE_KEYS.contains(&k), "{k}");
        }
    }

    #[test]
    fn key_width_is_limited() {
        let s = Settings::from_json(r#"{"key_width_dp":120}"#).unwrap();
        assert_eq!(s.key_width_dp, 48);
        let s = Settings::from_json(r#"{"key_width_dp":5}"#).unwrap();
        assert_eq!(s.key_width_dp, 24);
        for auto in [r#"{"key_width_dp":0}"#, r#"{"key_width_dp":23}"#] {
            assert_eq!(Settings::from_json(auto).unwrap().key_width_dp, 0);
        }
    }

    #[test]
    fn validation_clamps_ranges() {
        let s = Settings::from_json(
            r#"{"swipe_sensitivity":9.0,"vibration_ms":500,"key_height_dp":10,
                "keyboard_height_percent":90,"long_press_delay_ms":1}"#,
        )
        .unwrap();
        assert_eq!(s.swipe_sensitivity, 1.5);
        assert_eq!(s.vibration_ms, 50);
        assert_eq!(s.key_height_dp, 40);
        assert_eq!(s.keyboard_height_percent, 50);
        assert_eq!(s.long_press_delay_ms, 150);
    }

    #[test]
    fn validation_rejects_bad_enums_and_colors() {
        let s = Settings::from_json(r##"{"language":"de","layout":"azerty","theme":"pink","accent_color":"red"}"##)
            .unwrap();
        assert_eq!(s.language, "cs+en");
        assert_eq!(s.layout, "qwertz");
        assert_eq!(s.theme, "dark");
        assert_eq!(s.accent_color, "#0080FF");
        assert!(Settings::from_json("not json").is_none());
    }

    #[test]
    fn appearance_defaults_and_limits() {
        let s = Settings::default();
        assert!(s.key_popup && s.key_hints && s.animations && s.swipe_trail);
        assert!(!s.key_shadow);
        assert!(s.voice_input && s.swipe_glow && s.swipe_adapt);
        assert!(!s.swipe_log);
        assert_eq!(s.key_radius_dp, 10);
        let s = Settings::from_json(r#"{"key_radius_dp":99,"animations":false}"#).unwrap();
        assert_eq!(s.key_radius_dp, 22);
        assert!(!s.animations);
        // stary settings.json z Faze 1 (bez novych poli) se nacte s vychozimi hodnotami
        let old = Settings::from_json(r#"{"theme":"light"}"#).unwrap();
        assert!(old.key_popup && old.swipe_trail);
    }

    #[test]
    fn old_default_accent_migrates_to_blue() {
        // settings.json z verze 1 s puvodni vychozi oranzovou
        let s = Settings::from_json(r##"{"accent_color":"#F59E0B"}"##).unwrap();
        assert_eq!(s.accent_color, "#0080FF");
        assert_eq!(s.settings_version, SETTINGS_VERSION);
        // vlastni barva zustava
        let s = Settings::from_json(r##"{"accent_color":"#EF4444"}"##).unwrap();
        assert_eq!(s.accent_color, "#EF4444");
        // oranzova zvolena uz v nove verzi se neprepise
        let s = Settings::from_json(r##"{"settings_version":2,"accent_color":"#F59E0B"}"##).unwrap();
        assert_eq!(s.accent_color, "#F59E0B");
    }

    #[test]
    fn trail_and_second_text_color() {
        let s = Settings::default();
        assert_eq!((s.trail_color.as_str(), s.text_color2.as_str()), ("", ""));
        let s = Settings::from_json(r##"{"trail_color":"#ff8800","text_color2":"zzz"}"##).unwrap();
        assert_eq!((s.trail_color.as_str(), s.text_color2.as_str()), ("#FF8800", ""));
        assert_eq!(Settings::from_json(&s.to_json()).unwrap(), s);
    }

    #[test]
    fn key_glow_and_key_map_defaults() {
        let s = Settings::default();
        assert!(s.key_glow && s.tap_effect == "neon");
        assert!(s.key_map.is_empty());
        let old = Settings::from_json(r#"{"theme":"light"}"#).unwrap();
        assert!(old.key_glow && old.key_map.is_empty());
    }

    #[test]
    fn invalid_key_map_entries_are_dropped() {
        let s = Settings::from_json(
            r#"{"key_map":{"a":"b","c":"c","d":"","e":"fg"," ":"x","f":" ","g":"\n","":"z","h":"ě"}}"#,
        )
        .unwrap();
        let keys: Vec<&str> = s.key_map.keys().map(String::as_str).collect();
        assert_eq!(keys, vec!["a", "h"]);
        assert_eq!(s.key_map["h"], "ě");
        // limit poctu
        let many: BTreeMap<String, String> =
            (0..100u32).map(|i| (char::from_u32(0x4E00 + i).unwrap().to_string(), "x".to_string())).collect();
        let mut s = Settings { key_map: many, ..Settings::default() };
        s.validate();
        assert_eq!(s.key_map.len(), MAX_KEY_MAP);
    }

    #[test]
    fn key_map_roundtrip() {
        let mut s = Settings::default();
        s.key_map.insert("q".into(), "w".into());
        s.key_map.insert("w".into(), "q".into());
        s.key_glow = false;
        let back = Settings::from_json(&s.to_json()).unwrap();
        assert_eq!(back, s);
    }

    #[test]
    fn key_alts_validation() {
        let s = Settings::from_json(
            r#"{"key_alts":{"a":" á ä\n","b":"","cc":"x"," ":"x","":"y","d":"123456789012345",".":"123456789"}}"#,
        )
        .unwrap();
        let keys: Vec<&str> = s.key_alts.keys().map(String::as_str).collect();
        assert_eq!(keys, vec![".", "a", "b", "d"]);
        assert_eq!(s.key_alts["a"], "áä");
        assert_eq!(s.key_alts["b"], "");
        // obycejna klavesa tri znaky, carka a tecka pet
        assert_eq!(s.key_alts["d"], "123");
        assert_eq!(s.key_alts["."], "12345");
        let many: BTreeMap<String, String> =
            (0..100u32).map(|i| (char::from_u32(0x4E00 + i).unwrap().to_string(), "x".to_string())).collect();
        let mut s = Settings { key_alts: many, ..Settings::default() };
        s.validate();
        assert_eq!(s.key_alts.len(), MAX_KEY_ALTS);
    }

    #[test]
    fn hint_pos_and_colors() {
        let s = Settings::default();
        assert_eq!(s.key_hint_pos, "top_right");
        assert_eq!((s.neon_color.as_str(), s.glow_color.as_str()), ("#0080FF", "#0080FF"));
        assert!(s.key_alts.is_empty());
        let s = Settings::from_json(r##"{"key_hint_pos":"bottom_left","neon_color":"#ff0000","glow_color":"x"}"##).unwrap();
        assert_eq!(s.key_hint_pos, "bottom_left");
        assert_eq!(s.neon_color, "#FF0000");
        assert_eq!(s.glow_color, "#0080FF");
        let s = Settings::from_json(r#"{"key_hint_pos":"middle"}"#).unwrap();
        assert_eq!(s.key_hint_pos, "top_right");
    }

    #[test]
    fn default_colors_are_blue_and_stored_values_stay() {
        let s = Settings::default();
        assert_eq!((s.accent_color.as_str(), s.neon_color.as_str(), s.glow_color.as_str()), ("#0080FF", "#0080FF", "#0080FF"));
        let s = Settings::from_json(r##"{"neon_color":"#59ACFF","glow_color":"#ffd60a"}"##).unwrap();
        assert_eq!((s.neon_color.as_str(), s.glow_color.as_str()), ("#59ACFF", "#FFD60A"));
        // chybejici nebo neplatna barva -> nova vychozi modra
        let s = Settings::from_json(r##"{"neon_color":"x"}"##).unwrap();
        assert_eq!((s.neon_color.as_str(), s.glow_color.as_str()), ("#0080FF", "#0080FF"));
    }

    #[test]
    fn glow_style_gap_and_text_size() {
        let s = Settings::default();
        assert_eq!((s.glow_style.as_str(), s.key_gap_dp, s.key_text_percent), ("neon", 5, 100));
        let s = Settings::from_json(r#"{"glow_style":"paint","key_gap_dp":7,"key_text_percent":120}"#).unwrap();
        assert_eq!((s.glow_style.as_str(), s.key_gap_dp, s.key_text_percent), ("paint", 7, 120));
        let s = Settings::from_json(r#"{"glow_style":"spin","key_gap_dp":0,"key_text_percent":10}"#).unwrap();
        assert_eq!((s.glow_style.as_str(), s.key_gap_dp, s.key_text_percent), ("neon", 0, 70));
        let s = Settings::from_json(r#"{"key_gap_dp":99,"key_text_percent":999}"#).unwrap();
        assert_eq!((s.key_gap_dp, s.key_text_percent), (10, 200));
        // stary soubor bez poli
        let s = Settings::from_json(r#"{"theme":"light"}"#).unwrap();
        assert_eq!((s.glow_style.as_str(), s.key_gap_dp, s.key_text_percent), ("neon", 5, 100));
    }

    #[test]
    fn row_gap_default_derived_and_clamped() {
        let s = Settings::default();
        assert_eq!((s.key_gap_dp, s.row_gap_dp), (5, 8));
        // stary soubor jen s key_gap_dp -> odvozeno 1,6x
        let s = Settings::from_json(r#"{"key_gap_dp":5}"#).unwrap();
        assert_eq!(s.row_gap_dp, 8);
        let s = Settings::from_json(r#"{"key_gap_dp":10}"#).unwrap();
        assert_eq!(s.row_gap_dp, 16);
        let s = Settings::from_json(r#"{"key_gap_dp":1}"#).unwrap();
        assert_eq!(s.row_gap_dp, 2);
        // stary soubor bez poli
        let s = Settings::from_json(r#"{"theme":"light"}"#).unwrap();
        assert_eq!(s.row_gap_dp, 8);
        // explicitni hodnota zustane
        let s = Settings::from_json(r#"{"key_gap_dp":5,"row_gap_dp":3}"#).unwrap();
        assert_eq!((s.key_gap_dp, s.row_gap_dp), (5, 3));
        // mimo rozsah
        let s = Settings::from_json(r#"{"row_gap_dp":99}"#).unwrap();
        assert_eq!(s.row_gap_dp, 16);
        // 0 je platna hodnota (rady klaves bez mezery)
        let s = Settings::from_json(r#"{"row_gap_dp":0}"#).unwrap();
        assert_eq!(s.row_gap_dp, 0);
        // round-trip
        let s2 = Settings::from_json(&s.to_json()).unwrap();
        assert_eq!(s2.row_gap_dp, 0);
    }

    #[test]
    fn popup_and_alts_colors() {
        let s = Settings::default();
        assert_eq!((s.popup_color.as_str(), s.alts_color.as_str()), ("", ""));
        let s = Settings::from_json(r##"{"popup_color":"#ff8800","alts_color":"red"}"##).unwrap();
        assert_eq!((s.popup_color.as_str(), s.alts_color.as_str()), ("#FF8800", ""));
        let s = Settings::from_json(r##"{"popup_color":"","alts_color":"#12"}"##).unwrap();
        assert_eq!((s.popup_color.as_str(), s.alts_color.as_str()), ("", ""));
        let s = Settings::from_json(r#"{"theme":"light"}"#).unwrap();
        assert_eq!((s.popup_color.as_str(), s.alts_color.as_str()), ("", ""));
    }

    #[test]
    fn divider_and_swap_defaults() {
        let s = Settings::default();
        assert!(s.number_divider && !s.swap_mode_enter && !s.swap_shift_delete);
        let s = Settings::from_json(r#"{"theme":"light"}"#).unwrap();
        assert!(s.number_divider && !s.swap_mode_enter && !s.swap_shift_delete);
        let s = Settings::from_json(r#"{"number_divider":false,"swap_mode_enter":true,"swap_shift_delete":true}"#).unwrap();
        assert!(!s.number_divider && s.swap_mode_enter && s.swap_shift_delete);
    }

    #[test]
    fn hint_xy() {
        let s = Settings::default();
        assert_eq!((s.key_hint_x, s.key_hint_y), (1.0, 0.0));
        // jen stary key_hint_pos -> migrace
        let s = Settings::from_json(r#"{"key_hint_pos":"bottom_center"}"#).unwrap();
        assert_eq!((s.key_hint_x, s.key_hint_y), (0.5, 1.0));
        let s = Settings::from_json(r#"{"key_hint_pos":"top_left"}"#).unwrap();
        assert_eq!((s.key_hint_x, s.key_hint_y), (0.0, 0.0));
        let s = Settings::from_json(r#"{"theme":"light"}"#).unwrap();
        assert_eq!((s.key_hint_x, s.key_hint_y), (1.0, 0.0));
        // explicitni hodnoty zustanou
        let s = Settings::from_json(r#"{"key_hint_pos":"bottom_left","key_hint_x":0.3,"key_hint_y":0.7}"#).unwrap();
        assert_eq!((s.key_hint_x, s.key_hint_y), (0.3, 0.7));
        // mimo rozsah -> zpet na stary key_hint_pos
        let s = Settings::from_json(r#"{"key_hint_pos":"bottom_right","key_hint_x":2.5,"key_hint_y":0.2}"#).unwrap();
        assert_eq!((s.key_hint_x, s.key_hint_y), (1.0, 1.0));
        let s = Settings::from_json(r#"{"key_hint_pos":"bottom_right","key_hint_x":0.5,"key_hint_y":-1.5}"#).unwrap();
        assert_eq!((s.key_hint_x, s.key_hint_y), (1.0, 1.0));
        // round-trip pres JSON
        let s2 = Settings::from_json(&s.to_json()).unwrap();
        assert_eq!((s2.key_hint_x, s2.key_hint_y), (1.0, 1.0));
    }

    #[test]
    fn hint_xy_extended_range() {
        // za okrajem klavesy az -1..2 (vcetne mezi)
        let s = Settings::from_json(r#"{"key_hint_x":1.5,"key_hint_y":-0.8}"#).unwrap();
        assert_eq!((s.key_hint_x, s.key_hint_y), (1.5, -0.8));
        let s = Settings::from_json(r#"{"key_hint_x":-1.0,"key_hint_y":2.0}"#).unwrap();
        assert_eq!((s.key_hint_x, s.key_hint_y), (-1.0, 2.0));
        let s2 = Settings::from_json(&s.to_json()).unwrap();
        assert_eq!((s2.key_hint_x, s2.key_hint_y), (-1.0, 2.0));
        // -1 uz neni "nezadano": chybejici hodnota se stale migruje ze stareho key_hint_pos
        let s = Settings::from_json(r#"{"key_hint_pos":"bottom_left"}"#).unwrap();
        assert_eq!((s.key_hint_x, s.key_hint_y), (0.0, 1.0));
    }

    #[test]
    fn hint_look_and_tap_effect() {
        let s = Settings::default();
        assert_eq!((s.hint_color.as_str(), s.hint_percent, s.tap_effect.as_str()), ("", 100, "neon"));
        let s = Settings::from_json(r##"{"hint_color":"#ff8800","hint_percent":150,"tap_effect":"vanish"}"##).unwrap();
        assert_eq!((s.hint_color.as_str(), s.hint_percent, s.tap_effect.as_str()), ("#FF8800", 150, "glitch"));
        let s = Settings::from_json(r#"{"hint_color":"x","hint_percent":10,"tap_effect":"boom"}"#).unwrap();
        assert_eq!((s.hint_color.as_str(), s.hint_percent, s.tap_effect.as_str()), ("", 60, "neon"));
        let s = Settings::from_json(r#"{"hint_percent":999}"#).unwrap();
        assert_eq!(s.hint_percent, 180);
    }

    #[test]
    fn bottom_keys_validation() {
        let s = Settings::default();
        assert_eq!(s.macro_key, "right");
        let s = Settings::from_json(r#"{"macro_key":"hidden"}"#).unwrap();
        assert_eq!(s.macro_key, "hidden");
        let s = Settings::from_json(r#"{"macro_key":""}"#).unwrap();
        assert_eq!(s.macro_key, "right");
        // emoji_key uz neexistuje (emoji se otevira podrzenim tlacitka maker), stary klic se ignoruje
        let s = Settings::from_json(r#"{"emoji_key":"right"}"#).unwrap();
        assert!(!s.to_json().contains("emoji_key"));
        // stary soubor bez poli
        let s = Settings::from_json(r#"{"theme":"light"}"#).unwrap();
        assert_eq!(s.macro_key, "right");
    }

    #[test]
    fn language_cycle() {
        let mut s = Settings::default();
        s.cycle_language();
        assert_eq!((s.language.as_str(), s.layout.as_str()), ("cs", "qwertz"));
        s.cycle_language();
        assert_eq!((s.language.as_str(), s.layout.as_str()), ("en", "qwerty"));
        s.cycle_language();
        assert_eq!(s.language, "cs+en");
        assert!(s.uses_lang("cs") && s.uses_lang("en"));
    }

    #[test]
    fn extra_colors_and_new_styles() {
        let s = Settings::default();
        assert_eq!((s.digit_text_color.as_str(), s.digit_key_color.as_str()), ("", ""));
        assert_eq!((s.key_color2.as_str(), s.background_color2.as_str()), ("", ""));
        assert_eq!(
            (s.paint_color1.as_str(), s.paint_color2.as_str(), s.paint_color3.as_str()),
            ("#0080FF", "#FF5100", "#6A02E8")
        );
        let s = Settings::from_json(
            r##"{"digit_text_color":"#ff0000","digit_key_color":"x","key_color2":"#00ff00",
                "background_color2":"#12","paint_color1":"#abcdef","paint_color2":"","paint_color3":"bad",
                "tap_effect":"paint","glow_style":"ghost"}"##,
        )
        .unwrap();
        assert_eq!((s.digit_text_color.as_str(), s.digit_key_color.as_str()), ("#FF0000", ""));
        assert_eq!((s.key_color2.as_str(), s.background_color2.as_str()), ("#00FF00", ""));
        assert_eq!(
            (s.paint_color1.as_str(), s.paint_color2.as_str(), s.paint_color3.as_str()),
            ("#ABCDEF", "#FF5100", "#6A02E8")
        );
        assert_eq!((s.tap_effect.as_str(), s.glow_style.as_str()), ("paint", "ghost"));
        let back = Settings::from_json(&s.to_json()).unwrap();
        assert_eq!(back, s);
        // stary soubor bez poli
        let old = Settings::from_json(r#"{"theme":"light"}"#).unwrap();
        assert_eq!(old.key_color2, "");
        assert_eq!(old.paint_color2, "#FF5100");
        // dalsi tri barvy efektu Barvy: vychozi vypnuto, kulata cesta
        assert!(!old.paint_more);
        let on = Settings::from_json(r#"{"paint_more":true}"#).unwrap();
        assert!(on.paint_more);
        assert!(Settings::from_json(&on.to_json()).unwrap().paint_more);
        assert!(STYLE_KEYS.contains(&"paint_more"));
    }

    #[test]
    fn swipe_pass_colors_default_empty_validated_and_style_keys() {
        let d = Settings::default();
        let keys = ["trace_key_color", "trace_key_color2", "trace_outline_color", "trace_outline_color2", "trace_text_color", "trace_text_color2", "hover_text_color2", "outline_hover_color2", "passed_text_color2", "outline_passed_color2"];
        let v = serde_json::to_value(&d).unwrap();
        for k in keys {
            assert_eq!(v[k], "", "{k}");
            assert!(STYLE_KEYS.contains(&k), "{k}");
        }
        let s = Settings::from_json(r##"{"trace_key_color":"#abcdef","trace_key_color2":"bad","trace_text_color":"#112233","trace_text_color2":"bad","hover_text_color2":"#00ff00","outline_passed_color2":"x"}"##).unwrap();
        assert_eq!((s.trace_key_color.as_str(), s.trace_key_color2.as_str()), ("#ABCDEF", ""));
        assert_eq!((s.trace_text_color.as_str(), s.trace_text_color2.as_str()), ("#112233", ""));
        assert_eq!((s.hover_text_color2.as_str(), s.outline_passed_color2.as_str()), ("#00FF00", ""));
        assert_eq!(Settings::from_json(&s.to_json()).unwrap(), s);
    }

    #[test]
    fn share_snapshot_roundtrip_and_limits() {
        let mut a = Settings::default();
        a.key_radius_dp = 9;
        a.language = "en".into();
        a.paint_more = true;
        a.voice_button = false;
        let snap = a.share_snapshot();
        // jen vzhled a "Rychle": zadna makra, povely, mapy ani hlas
        assert!(snap.contains_key("key_radius_dp") && snap.contains_key("language") && snap.contains_key("show_number_row"));
        for k in ["key_macros", "key_map", "voice_button", "style_slots", "clipboard_enabled"] {
            assert!(!snap.contains_key(k), "{k}");
        }
        let b = Settings::default().with_share(&snap).unwrap();
        assert_eq!((b.key_radius_dp, b.language.as_str(), b.paint_more), (9, "en", true));
        assert!(b.voice_button, "cizi kod nesmi menit nevzhledova nastaveni");
        // cizi nesmysly se orizne, neznama pole se ignoruji, prazdny / cizi objekt = None
        let mut bad = StyleSlot::new();
        bad.insert("key_radius_dp".into(), serde_json::json!(9999));
        bad.insert("voice_button".into(), serde_json::json!(false));
        let c = Settings::default().with_share(&bad).unwrap();
        assert_eq!(c.key_radius_dp, 22);
        assert!(c.voice_button);
        let mut wrong = StyleSlot::new();
        wrong.insert("key_radius_dp".into(), serde_json::json!("x"));
        assert!(Settings::default().with_share(&wrong).is_none());
        assert!(Settings::default().with_share(&StyleSlot::new()).is_none());
    }

    #[test]
    fn voice_silence_is_zero_or_clamped() {
        assert_eq!(Settings::default().voice_silence_ds, 0);
        assert_eq!(Settings::from_json(r#"{"voice_silence_ds":2}"#).unwrap().voice_silence_ds, 5);
        assert_eq!(Settings::from_json(r#"{"voice_silence_ds":99}"#).unwrap().voice_silence_ds, 50);
        assert_eq!(Settings::from_json(r#"{"voice_silence_ds":0}"#).unwrap().voice_silence_ds, 0);
    }

    #[test]
    fn font_weights_and_hover_color() {
        let s = Settings::default();
        assert_eq!((s.label_weight, s.digit_weight, s.hover_text_color.as_str()), (400, 400, ""));
        let s = Settings::from_json(r##"{"label_weight":640,"digit_weight":349,"hover_text_color":"#00ff00"}"##).unwrap();
        assert_eq!((s.label_weight, s.digit_weight, s.hover_text_color.as_str()), (600, 300, "#00FF00"));
        let s = Settings::from_json(r##"{"label_weight":0,"digit_weight":4000000000,"hover_text_color":"bad"}"##).unwrap();
        assert_eq!((s.label_weight, s.digit_weight, s.hover_text_color.as_str()), (100, 900, ""));
        let s = Settings::from_json(r#"{"theme":"light"}"#).unwrap();
        assert_eq!((s.label_weight, s.digit_weight), (400, 400));
        let back = Settings::from_json(&s.to_json()).unwrap();
        assert_eq!(back, s);
    }

    #[test]
    fn label_position_text_colors_and_key_macros() {
        let s = Settings::default();
        assert_eq!((s.key_label_x, s.key_label_y), (0.5, 0.5));
        assert_eq!((s.passed_text_color.as_str(), s.tap_text_color.as_str()), ("", ""));
        assert!(s.key_macros.is_empty());
        let s = Settings::from_json(r##"{"key_label_x":0.2,"key_label_y":1.7,"passed_text_color":"#ff0000","tap_text_color":"bad"}"##).unwrap();
        assert_eq!((s.key_label_x, s.key_label_y), (0.2, 1.0));
        assert_eq!((s.passed_text_color.as_str(), s.tap_text_color.as_str()), ("#FF0000", ""));
        // passed_key_color uz neexistuje (barva projetych klaves je barva stopy); stary klic v souboru se ignoruje
        let s = Settings::from_json(r##"{"passed_key_color":"#00ff00"}"##).unwrap();
        assert!(!s.to_json().contains("passed_key_color"));
        assert!(!STYLE_KEYS.contains(&"passed_key_color"));
        let s = Settings::from_json(r#"{"key_label_x":-3.0}"#).unwrap();
        assert_eq!((s.key_label_x, s.key_label_y), (0.0, 0.5));
        let s = Settings::from_json(r#"{"key_macros":{"a":3,"bb":4,"c":0," ":5,"d":7}}"#).unwrap();
        let keys: Vec<(&str, u32)> = s.key_macros_hold.iter().map(|(k, v)| (k.as_str(), *v)).collect();
        assert_eq!(keys, vec![("a", 3), ("d", 7)]);
        let many: BTreeMap<String, u32> = (0..40u32).map(|i| (char::from_u32(0x100 + i).unwrap().to_string(), i + 1)).collect();
        let mut s = Settings { key_macros: many, ..Settings::default() };
        s.validate();
        assert_eq!(s.key_macros_hold.len(), MAX_KEY_MACROS);
        let back = Settings::from_json(&s.to_json()).unwrap();
        assert_eq!(back, s);
    }

    #[test]
    fn hold_macros_and_macro_faces() {
        let s = Settings::default();
        assert!(s.key_macros_hold.is_empty() && s.macro_faces.is_empty());
        let s = Settings::from_json(r#"{"key_macros_hold":{"a":3,"bb":4,"c":0," ":5,"d":7},"key_macros":{"a":1}}"#).unwrap();
        let keys: Vec<(&str, u32)> = s.key_macros_hold.iter().map(|(k, v)| (k.as_str(), *v)).collect();
        assert_eq!(keys, vec![("a", 3), ("d", 7)]);
        assert!(s.key_macros.is_empty());
        // prirazeni na klik se presunulo na podrzeni; obsazene podrzeni ma prednost
        assert_eq!(s.key_macros_hold.get("a"), Some(&3));
        let moved = Settings::from_json(r#"{"key_macros":{"q":5}}"#).unwrap();
        assert!(moved.key_macros.is_empty());
        assert_eq!(moved.key_macros_hold.get("q"), Some(&5));
        // obrazek patri makru (klic = id makra): neciselne klice a hodnoty mimo rozsah se zahodi
        let s = Settings::from_json(r#"{"macro_faces":{"1":0,"2":1,"3":2,"4":14,"5":15,"x":1}}"#).unwrap();
        let faces: Vec<(&str, u32)> = s.macro_faces.iter().map(|(k, v)| (k.as_str(), *v)).collect();
        assert_eq!(faces, vec![("1", 0), ("2", 1), ("3", 2), ("4", 14)]);
        let many: BTreeMap<String, u32> = (0..40u32).map(|i| (char::from_u32(0x100 + i).unwrap().to_string(), i + 1)).collect();
        let faces: BTreeMap<String, u32> = (0..300u32).map(|i| (i.to_string(), i % 2)).collect();
        let mut s = Settings { key_macros_hold: many, macro_faces: faces, ..Settings::default() };
        s.validate();
        assert_eq!(s.key_macros_hold.len(), MAX_KEY_MACROS);
        assert_eq!(s.macro_faces.len(), MAX_MACRO_FACES);
        let back = Settings::from_json(&s.to_json()).unwrap();
        assert_eq!(back, s);
    }

    #[test]
    fn vanish_effect_migrates_to_glitch() {
        let s = Settings::from_json(r#"{"tap_effect":"vanish"}"#).unwrap();
        assert_eq!(s.tap_effect, "glitch");
        let s = Settings::from_json(r#"{"tap_effect":"glitch"}"#).unwrap();
        assert_eq!(s.tap_effect, "glitch");
    }

    #[test]
    fn rainbow_second_colors_and_glow() {
        let s = Settings::from_json(
            r##"{"key_color2":"rainbow","background_color2":"RAINBOW","text_color2":"rainbow","glow_color":"Rainbow",
                "neon_color":"rainbow","hint_color":"rainbow"}"##,
        )
        .unwrap();
        assert_eq!(
            (s.key_color2.as_str(), s.background_color2.as_str(), s.text_color2.as_str(), s.glow_color.as_str()),
            ("rainbow", "rainbow", "rainbow", "rainbow")
        );
        // duha je povolena u vsech barev, i prvnich
        assert_eq!((s.neon_color.as_str(), s.hint_color.as_str()), ("rainbow", "rainbow"));
        assert_eq!(Settings::from_json(&s.to_json()).unwrap(), s);
    }

    #[test]
    fn style_keys_exist_and_default_slots_are_full() {
        let all = serde_json::to_value(Settings::default()).unwrap();
        for k in STYLE_KEYS {
            assert!(all.get(*k).is_some(), "{k}");
        }
        let unique: std::collections::BTreeSet<_> = STYLE_KEYS.iter().collect();
        assert_eq!(unique.len(), STYLE_KEYS.len());
        let d = Settings::default();
        let slots = d.style_slots.as_array().unwrap();
        assert_eq!(slots.len(), STYLE_SLOTS);
        for s in slots {
            assert_eq!(s.as_object().unwrap().len(), STYLE_KEYS.len());
        }
        assert_eq!(slots[0]["theme"], "dark");
        assert_eq!(slots[0]["accent_color"], "#1C70FF");
        assert_eq!((slots[1]["accent_color"].as_str(), slots[1]["custom_key"].as_str()), (Some("#F59E0B"), Some("")));
        // vychozi profily 3-5: Paper (s vyplni klaves), Black&white a No way!
        assert_eq!((slots[2]["accent_color"].as_str(), slots[2]["custom_key"].as_str()), (Some("#2563EB"), Some("#FFFFFF")));
        assert_eq!((slots[3]["accent_color"].as_str(), slots[3]["key_font"].as_str()), (Some("#FF3100"), Some("youregone.ttf")));
        assert_eq!((slots[4]["accent_color"].as_str(), slots[4]["key_font"].as_str()), (Some("#07F800"), Some("Oxanium")));
        // stary soubor bez slotu -> vychozi sloty
        assert_eq!(Settings::from_json(r#"{"theme":"light"}"#).unwrap().style_slots, d.style_slots);
    }

    #[test]
    fn untouched_legacy_slots_become_single_colour_and_saved_ones_stay() {
        let legacy: Vec<serde_json::Value> = std::iter::once(Settings::default().style_slots[0].clone())
            .chain(legacy_style_slots().iter().cloned().map(serde_json::Value::Object))
            .collect();
        let json = serde_json::json!({"theme": "dark", "style_slots": legacy});
        let s = Settings::from_json(&json.to_string()).unwrap();
        assert_eq!(s.style_slots, Settings::default().style_slots);
        // slot upraveny uzivatelem se nemeni
        let mut changed = legacy.clone();
        changed[2]["key_radius_dp"] = serde_json::json!(21);
        let json = serde_json::json!({"theme": "dark", "style_slots": changed});
        let s = Settings::from_json(&json.to_string()).unwrap();
        let slots = s.style_slots.as_array().unwrap();
        assert_eq!(slots[2]["key_radius_dp"], 21);
        assert_eq!(slots[2]["custom_background"], "#0F1A14");
        assert_eq!(slots[1], Settings::default().style_slots[1]);
    }

    #[test]
    fn first_run_uses_the_look_of_profile_one() {
        for (i, json) in [FIRST_SLOT_LOOK, crate::looks::BW_LOOK, crate::looks::NOWAY_LOOK].iter().enumerate() {
            let look: StyleSlot = serde_json::from_str(json).unwrap();
            for k in look.keys() {
                assert!(STYLE_KEYS.contains(&k.as_str()), "{k}");
            }
            // hotovy vzhled projde nactenim beze zmeny
            let slot = default_style_slot([0, 3, 4][i]).unwrap();
            let loaded = Settings::default().with_style(&slot);
            assert_eq!(loaded.style_snapshot(), slot);
            assert_eq!(Settings::from_json(&loaded.to_json()).unwrap(), loaded);
        }
        let s = Settings::first_run();
        assert_eq!(s.style_snapshot(), default_style_slot(0).unwrap());
        assert_eq!((s.key_font.as_str(), s.trail_color.as_str(), s.trail_extra.as_str()), ("system", "", "domino"));
        assert_eq!(Settings::from_json(&s.to_json()).unwrap(), s);
        // chybejici klice ulozeneho souboru se dal doplnuji zakladnimi hodnotami
        assert_eq!(Settings::from_json("{}").unwrap().trail_extra, "none");
    }

    #[test]
    fn style_slots_are_normalized() {
        let s = Settings::from_json(
            r##"{"theme":"light","style_slots":[{"key_height_dp":999,"theme":"pink","language":"en",
                "custom_key":"#abcdef","key_color2":"rainbow"},5,{"key_height_dp":"x"}]}"##,
        )
        .unwrap();
        assert_eq!(s.theme, "light");
        let slots = s.style_slots.as_array().unwrap();
        let dv = Settings::default().style_slots;
        let d = dv.as_array().unwrap();
        assert_eq!(slots.len(), STYLE_SLOTS);
        assert_ne!(slots[0]["key_height_dp"], 999);
        assert_eq!(slots[0]["theme"], "dark");
        assert_eq!(slots[0]["custom_key"], "#ABCDEF");
        assert_eq!(slots[0]["key_color2"], "rainbow");
        assert!(slots[0].get("language").is_none());
        assert_eq!(slots[0].as_object().unwrap().len(), STYLE_KEYS.len());
        assert_eq!(&slots[1..2], &d[1..2]);
        assert_eq!(&slots[3..], &d[3..]);
        assert_eq!(Settings::from_json(&s.to_json()).unwrap(), s);
        // nesmysl misto pole -> vychozi sloty, zbytek nastaveni zustane
        let s = Settings::from_json(r#"{"theme":"light","style_slots":"x"}"#).unwrap();
        assert_eq!((s.theme.as_str(), &s.style_slots), ("light", &Settings::default().style_slots));
    }

    #[test]
    fn neon_color2_and_outline() {
        let s = Settings::default();
        assert_eq!(s.neon_color2, "");
        assert_eq!(
            (s.outline_color.as_str(), s.outline_color2.as_str(), s.outline_tap_color.as_str(),
             s.outline_hover_color.as_str(), s.outline_passed_color.as_str(), s.outline_width_dp),
            ("", "", "", "", "", 2)
        );
        let s = Settings::from_json(
            r##"{"neon_color2":"Rainbow","outline_color":"#ff0000","outline_color2":"rainbow","outline_tap_color":"rainbow",
                "outline_hover_color":"#00ff00","outline_passed_color":"bad","outline_width_dp":99}"##,
        )
        .unwrap();
        assert_eq!(s.neon_color2, "rainbow");
        assert_eq!((s.outline_color.as_str(), s.outline_color2.as_str()), ("#FF0000", "rainbow"));
        assert_eq!(
            (s.outline_tap_color.as_str(), s.outline_hover_color.as_str(), s.outline_passed_color.as_str()),
            ("rainbow", "#00FF00", "")
        );
        assert_eq!(s.outline_width_dp, 6);
        assert_eq!(Settings::from_json(&s.to_json()).unwrap(), s);
        let s = Settings::from_json(r##"{"neon_color2":"#abcdef","outline_color":"rainbow","outline_width_dp":0}"##).unwrap();
        assert_eq!((s.neon_color2.as_str(), s.outline_color.as_str(), s.outline_width_dp), ("#ABCDEF", "rainbow", 1));
        let old = Settings::from_json(r#"{"theme":"light"}"#).unwrap();
        assert_eq!((old.neon_color2.as_str(), old.outline_color.as_str(), old.outline_width_dp), ("", "", 2));
    }

    #[test]
    fn word_landing_position() {
        let d = Settings::default();
        assert_eq!((d.word_x, d.word_y), (0.5, 0.0));
        let s = Settings::from_json(r#"{"word_x":7.0,"word_y":-1.0}"#).unwrap();
        assert_eq!((s.word_x, s.word_y), (1.0, 0.0));
        let s = Settings::from_json(r#"{"word_x":0.25,"word_y":0.75}"#).unwrap();
        assert_eq!(Settings::from_json(&s.to_json()).unwrap(), s);
        assert!(STYLE_KEYS.contains(&"word_x") && STYLE_KEYS.contains(&"word_y"));
    }

    #[test]
    fn outline_and_effect_color2_are_style_keys() {
        for k in ["neon_color2", "outline_color", "outline_color2", "outline_tap_color", "outline_hover_color",
                  "outline_passed_color", "outline_width_dp"] {
            assert!(STYLE_KEYS.contains(&k), "{k}");
        }
        let mut s = Settings::default();
        s.outline_color = "#123456".into();
        s.neon_color2 = "rainbow".into();
        let slot = s.style_snapshot();
        assert_eq!(slot["outline_color"], "#123456");
        let back = Settings::default().with_style(&slot);
        assert_eq!((back.outline_color.as_str(), back.neon_color2.as_str()), ("#123456", "rainbow"));
    }

    #[test]
    fn orbit_and_pop_tap_effects_are_valid() {
        for e in ["orbit", "pop", "cut", "plasma"] {
            let s = Settings::from_json(&format!(r#"{{"tap_effect":"{e}"}}"#)).unwrap();
            assert_eq!(s.tap_effect, e);
            let back = Settings::from_json(&s.to_json()).unwrap();
            assert_eq!(back.tap_effect, e);
        }
    }

    #[test]
    fn removed_slide_tap_effect_falls_back_to_neon() {
        let s = Settings::from_json(r#"{"tap_effect":"slide"}"#).unwrap();
        assert_eq!(s.tap_effect, "neon");
    }

    #[test]
    fn trail_style_is_validated_and_part_of_styles() {
        assert_eq!(Settings::default().trail_style, "line");
        let s = Settings::from_json(r#"{"trail_style":"fire"}"#).unwrap();
        assert_eq!(s.trail_style, "fire");
        assert_eq!(Settings::from_json(&s.to_json()).unwrap().trail_style, "fire");
        // Zruseny styl a neznama hodnota se vrati na caru.
        for bad in ["memorocht", "zigzag"] {
            let s = Settings::from_json(&format!(r#"{{"trail_style":"{bad}"}}"#)).unwrap();
            assert_eq!(s.trail_style, "line");
        }
        assert!(STYLE_KEYS.contains(&"trail_style"));
    }

    #[test]
    fn removed_glow_styles_and_face_effect() {
        // Zrusene styly po tahu se vrati na neon, zachovane zustavaji.
        for old in ["cut", "slide", "glitch", "orbit", "pop"] {
            let s = Settings::from_json(&format!(r#"{{"glow_style":"{old}"}}"#)).unwrap();
            assert_eq!(s.glow_style, "neon");
        }
        for ok in ["neon", "paint", "ghost", "flip"] {
            let s = Settings::from_json(&format!(r#"{{"glow_style":"{ok}"}}"#)).unwrap();
            assert_eq!(s.glow_style, ok);
        }
        let s = Settings::from_json(r#"{"trail_style":"flip"}"#).unwrap();
        assert_eq!(s.trail_style, "line");
        // Zruseny efekt Oblicej se vrati na vychozi neon.
        let s = Settings::from_json(r#"{"tap_effect":"face"}"#).unwrap();
        assert_eq!(s.tap_effect, "neon");
    }

    #[test]
    fn ghost_tap_effect_is_valid() {
        let s = Settings::from_json(r#"{"tap_effect":"ghost"}"#).unwrap();
        assert_eq!(s.tap_effect, "ghost");
        let s = Settings::from_json(r#"{"tap_effect":"bogus"}"#).unwrap();
        assert_eq!(s.tap_effect, Settings::default().tap_effect);
    }

    #[test]
    fn special_outline_and_second_state_colors() {
        let d = Settings::default();
        assert!(!d.special_outline && d.custom_key.is_empty());
        assert_eq!(
            (d.trail_color2.as_str(), d.glow_color2.as_str(), d.tap_text_color2.as_str(), d.outline_tap_color2.as_str()),
            ("", "", "", "")
        );
        let s = Settings::from_json(
            r##"{"special_outline":true,"custom_key":"#26262b","trail_color2":"#abcdef","glow_color2":"rainbow","tap_text_color2":"bad","outline_tap_color2":"#00ff00"}"##,
        )
        .unwrap();
        assert!(s.special_outline && s.custom_key == "#26262B");
        assert_eq!(
            (s.trail_color2.as_str(), s.glow_color2.as_str(), s.tap_text_color2.as_str(), s.outline_tap_color2.as_str()),
            ("#ABCDEF", "rainbow", "", "#00FF00")
        );
        for k in ["special_outline", "custom_key", "trail_color2", "glow_color2", "tap_text_color2", "outline_tap_color2"] {
            assert!(STYLE_KEYS.contains(&k), "{k}");
        }
        assert_eq!(Settings::from_json(&s.to_json()).unwrap(), s);
    }

    #[test]
    fn old_key_colour_is_cleared_unless_the_fill_was_on() {
        let load = |json: &str| Settings::from_json(json).unwrap();
        // starsi soubor: barva tam byla vzdy -> bez vyplne, i v ulozenych slotech
        let s = load(r##"{"settings_version":2,"theme":"custom","custom_key":"#112233","style_slots":[{"custom_key":"#445566"}]}"##);
        assert_eq!(s.custom_key, "");
        assert_eq!(s.style_slots[0]["custom_key"], "");
        assert_eq!(s.settings_version, SETTINGS_VERSION);
        // zapnuta vypln -> barva zustane
        let s = load(r##"{"settings_version":2,"key_fill":true,"custom_key":"#112233"}"##);
        assert_eq!(s.custom_key, "#112233");
        let s = load(r##"{"settings_version":2,"key_fill":false,"custom_key":"#112233"}"##);
        assert_eq!(s.custom_key, "");
        // nova verze: zvolena barva zustane
        let s = load(r##"{"settings_version":3,"custom_key":"#112233"}"##);
        assert_eq!(s.custom_key, "#112233");
        assert_eq!(Settings::from_json(&s.to_json()).unwrap(), s);
        // stara oranzova ve verzi 2 byla volba uzivatele a nemeni se
        assert_eq!(load(r##"{"settings_version":2,"accent_color":"#F59E0B"}"##).accent_color, "#F59E0B");
    }

    #[test]
    fn old_profiles_lose_the_former_default_outline_once() {
        let load = |json: &str| Settings::from_json(json).unwrap();
        let s = load(r##"{"settings_version":3,"special_outline":true,"style_slots":[{"special_outline":true,"outline_color":"#112233"}]}"##);
        assert_eq!(s.style_slots[0]["special_outline"], false);
        // vlastni barva obrysu v profilu i aktualni vzhled zustavaji
        assert_eq!(s.style_slots[0]["outline_color"], "#112233");
        assert!(s.special_outline);
        // nova verze: zapnuty obrys v profilu zustane
        let s = load(r##"{"settings_version":4,"style_slots":[{"special_outline":true}]}"##);
        assert_eq!(s.style_slots[0]["special_outline"], true);
        // vychozi profily 2-3 (Amber, Paper): neon v barve akcentu, bez obrysu
        for slot in Settings::default().style_slots.as_array().unwrap().iter().skip(1).take(2) {
            assert_eq!(slot["tap_effect"], "neon");
            assert_eq!(slot["neon_color"], slot["accent_color"]);
            assert_eq!(slot["glow_color"], slot["accent_color"]);
            assert_eq!(slot["outline_color"], "");
            assert_eq!(slot["special_outline"], false);
        }
    }

    /// Chovani a vnitrni stav: tyto klice zamerne nepatri do stylu. Kazdy novy klic `Settings` musi byt
    /// bud ve `STYLE_KEYS` / `SHARE_EXTRA_KEYS`, nebo tady - jinak test selze (zapomenuty klic ve stylu).
    const NON_STYLE_KEYS: &[&str] = &[
        "auto_capitalize", "auto_diacritics", "auto_replace", "autocorrect", "autosave_style", "clipboard_enabled", "clipboard_ttl_minutes",
        "double_space_to_period", "erase_full_at", "fan_left", "fan_right", "gesture_delete_word", "gesture_pinch_resize", "gesture_space_cursor",
        "gesture_swipe_down_hide", "gesture_swipe_up_caps", "key_alts", "key_macros", "key_macros_hold", "key_map",
        "keyboard_height_percent", "learn_from_typing", "long_press_delay_ms", "macro_faces", "predictions",
        "settings_version", "show_suggestions", "sound_enabled", "sound_style", "style_slots", "swap_mode_enter",
        "swap_shift_delete", "swipe_adapt", "swipe_enabled", "swipe_log", "swipe_sensitivity", "vibration_ms",
        "voice_button", "voice_engine", "voice_input", "voice_silence_ds",
    ];

    #[test]
    fn state_outline_colors_and_gradient_starts() {
        let d = Settings::default();
        assert_eq!((d.tap_char_outline_color.as_str(), d.done_text_grad_dir.as_str()), ("", "top"));
        let s = Settings::from_json(r##"{"trace_char_outline_color":"#112233","passed_char_outline_color":"nic","tap_key_grad_dir":"left","done_outline_grad_dir":"sikmo"}"##).unwrap();
        assert_eq!(s.trace_char_outline_color, "#112233");
        assert_eq!(s.passed_char_outline_color, "");
        assert_eq!((s.tap_key_grad_dir.as_str(), s.done_outline_grad_dir.as_str()), ("left", "top"));
        assert_eq!(Settings::from_json(&s.to_json()).unwrap(), s);
        assert!(STYLE_KEYS.contains(&"tap_char_outline_color") && STYLE_KEYS.contains(&"trace_text_grad_dir"));
    }

    #[test]
    fn fan_characters_are_validated() {
        let d = Settings::default();
        assert_eq!((d.fan_left.as_str(), d.fan_right.as_str()), ("+×÷=%", "()[]&"));
        let s = Settings::from_json(r#"{"fan_left":" a b  c123456789 ","fan_right":""}"#).unwrap();
        assert_eq!(s.fan_left, "abc12345");
        assert_eq!(s.fan_right, "");
        assert_eq!(Settings::from_json(&s.to_json()).unwrap(), s);
        assert!(!STYLE_KEYS.contains(&"fan_left"));
    }

    #[test]
    fn voice_engine_is_off_by_default_and_validated() {
        assert_eq!(Settings::default().voice_engine, "off");
        assert_eq!(Settings::from_json(r#"{"voice_engine":"cloud"}"#).unwrap().voice_engine, "off");
        for engine in VOICE_ENGINES {
            let s = Settings::from_json(&format!(r#"{{"voice_engine":"{engine}"}}"#)).unwrap();
            assert_eq!(s.voice_engine, engine);
            assert_eq!(Settings::from_json(&s.to_json()).unwrap(), s);
        }
        assert!(!STYLE_KEYS.contains(&"voice_engine"));
    }

    #[test]
    fn digit_outline_of_characters_is_validated() {
        let d = Settings::default();
        assert!(!d.digit_char_outline && d.digit_char_outline_color.is_empty());
        let s = Settings::from_json(r##"{"digit_char_outline":true,"digit_char_outline_color":"#00ff00"}"##).unwrap();
        assert!(s.digit_char_outline);
        assert_eq!(s.digit_char_outline_color, "#00FF00");
        assert_eq!(Settings::from_json(&s.to_json()).unwrap(), s);
        assert!(Settings::from_json(r#"{"digit_char_outline_color":"zelena"}"#).unwrap().digit_char_outline_color.is_empty());
        for key in ["digit_char_outline", "digit_char_outline_color"] {
            assert!(STYLE_KEYS.contains(&key));
        }
    }

    #[test]
    fn erase_limit_is_clamped() {
        assert_eq!(Settings::default().erase_full_at, 4.5);
        assert_eq!(Settings::from_json(r#"{"erase_full_at":0}"#).unwrap().erase_full_at, 1.0);
        let s = Settings::from_json(r#"{"erase_full_at":99,"erase_slow_at":2}"#).unwrap();
        assert_eq!(s.erase_full_at, 8.0);
        assert_eq!(Settings::from_json(&s.to_json()).unwrap(), s);
    }

    #[test]
    fn sound_style_is_validated() {
        assert_eq!(Settings::default().sound_style, "1");
        assert_eq!(Settings::from_json(r#"{"sound_style":"2"}"#).unwrap().sound_style, "2");
        assert_eq!(Settings::from_json(r#"{"sound_style":"x"}"#).unwrap().sound_style, "1");
    }

    #[test]
    fn every_setting_is_style_or_listed_as_non_style() {
        let all = serde_json::to_value(Settings::default()).unwrap();
        for k in all.as_object().unwrap().keys() {
            let k = k.as_str();
            let in_style = STYLE_KEYS.contains(&k) || SHARE_EXTRA_KEYS.contains(&k);
            let in_non = NON_STYLE_KEYS.contains(&k);
            assert!(in_style || in_non, "klic `{k}` neni ani ve STYLE_KEYS, ani v NON_STYLE_KEYS (zapomenuty klic?)");
            assert!(!(in_style && in_non), "klic `{k}` je zaroven ve stylu i mezi vyjimkami");
        }
        for k in NON_STYLE_KEYS {
            assert!(all.get(*k).is_some(), "NON_STYLE_KEYS obsahuje neexistujici klic `{k}`");
        }
    }
    #[test]
    fn tap_key_color_is_optional_and_part_of_the_look() {
        assert!(Settings::default().tap_key_color.is_empty());
        assert!(STYLE_KEYS.contains(&"tap_key_color"));
        let s = Settings::from_json(r##"{"tap_key_color":"#112233"}"##).unwrap();
        assert_eq!(s.tap_key_color, "#112233");
        assert_eq!(Settings::from_json(&s.to_json()).unwrap(), s);
        assert_eq!(Settings::from_json(r#"{"tap_key_color":"nesmysl"}"#).unwrap().tap_key_color, "");
    }

    #[test]
    fn older_settings_switch_second_swipe_colours_to_gradient() {
        let s = Settings::from_json(r#"{"settings_version":4,"color2_swipe":"next","color2_done":"next","style_slots":[{"color2_done":"next"}]}"#).unwrap();
        assert_eq!((s.color2_swipe.as_str(), s.color2_done.as_str()), ("grad", "grad"));
        assert_eq!(s.style_slots[0]["color2_done"], "grad");
        let kept = Settings::from_json(r#"{"settings_version":5,"color2_swipe":"next"}"#).unwrap();
        assert_eq!(kept.color2_swipe, "next");
    }

}
