//! Kontrola a orezani hodnot nastaveni (vydeleno ze settings.rs).

use super::migrate::{drop_unfilled_key_color, migrate_key_color};
use super::*;

/// Jediny znak, ktery neni mezera ani ridici.
pub(super) fn single_char(s: &str) -> Option<char> {
    let mut it = s.chars();
    let c = it.next()?;
    if it.next().is_some() || c.is_whitespace() || c.is_control() {
        return None;
    }
    Some(c)
}

/// Vychozi accent barva do verze 1 (oranzova).
const LEGACY_ACCENT: &str = "#F59E0B";

/// `#RRGGBB` nebo `#AARRGGBB`.
pub fn is_hex_color(s: &str) -> bool {
    let b = s.as_bytes();
    (b.len() == 7 || b.len() == 9) && b[0] == b'#' && b[1..].iter().all(|c| c.is_ascii_hexdigit())
}

pub(super) fn fix_color(value: &mut String, default: &str) {
    if is_hex_color(value) {
        *value = value.to_ascii_uppercase();
    } else {
        *value = default.to_string();
    }
}

/// Prazdna hodnota = automaticka barva; jinak platna barva, nebo prazdno.
pub(super) fn fix_optional_color(value: &mut String) {
    if is_hex_color(value) {
        *value = value.to_ascii_uppercase();
    } else {
        value.clear();
    }
}

/// `color2_<stav>_<cast>`: prechod / stridani jedne casti klavesy (spolecna volba stavu ma jen `color2_<stav>`).
fn is_part_mode(key: &str) -> bool {
    key.strip_prefix("color2_").is_some_and(|rest| rest.contains('_'))
}

/// Neznamy smer prechodu = shora.
pub(super) fn fix_grad_dir(value: &mut String) {
    if !GRAD_DIRS.contains(&value.as_str()) {
        *value = "top".into();
    }
}

/// Jako `fix_optional_color`, navic povoli duhu (bez ohledu na velikost pismen).
pub(super) fn fix_optional_color_or_rainbow(value: &mut String) {
    if value.eq_ignore_ascii_case(RAINBOW) {
        *value = RAINBOW.to_string();
    } else {
        fix_optional_color(value);
    }
}

/// Jako `fix_color`, navic povoli duhu.
pub(super) fn fix_color_or_rainbow(value: &mut String, default: &str) {
    if value.eq_ignore_ascii_case(RAINBOW) {
        *value = RAINBOW.to_string();
    } else {
        fix_color(value, default);
    }
}

/// Stara pojmenovana poloha napovedy -> (x, y).
pub(super) fn legacy_hint_xy(pos: &str) -> (f32, f32) {
    let x = match pos {
        "top_left" | "bottom_left" => 0.0,
        "top_center" | "bottom_center" => 0.5,
        _ => 1.0,
    };
    let y = if pos.starts_with("bottom") { 1.0 } else { 0.0 };
    (x, y)
}

/// Klic mapy maker na podrzeni: znak pozice a za nim pripadne poradi v nabidce (1 az 4).
fn is_hold_slot(k: &str) -> bool {
    let mut chars = k.chars();
    let Some(first) = chars.next() else { return false };
    let place = match chars.next() {
        None => true,
        Some(c) => c.to_digit(10).is_some_and(|d| (1..MAX_HOLD_SLOTS).contains(&d)),
    };
    single_char(first.encode_utf8(&mut [0; 4])).is_some() && place && chars.next().is_none()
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
        // Vlastni pismo prijemce nema a nazev soukromeho souboru nema opustit telefon.
        if self.key_font.starts_with(USER_FONT_PREFIX) {
            out.insert("key_font".into(), "system".into());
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
    pub(super) fn overlay(&self, slot: &StyleSlot) -> Option<Settings> {
        let mut all = match serde_json::to_value(self) {
            Ok(serde_json::Value::Object(m)) => m,
            _ => return None,
        };
        for k in STYLE_KEYS {
            if let Some(v) = slot.get(*k) {
                all.insert((*k).to_string(), v.clone());
            } else if is_part_mode(k) && slot.keys().any(|own| own.starts_with("color2_")) {
                // Starsi styl zna jen spolecnou volbu stavu: volby casti z predchoziho vzhledu nesmi zustat.
                all.insert((*k).to_string(), "".into());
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

    pub(super) fn validate_fields(&mut self) {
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
        // Jen 5, 10 nebo 15: ostatni na nejblizsi (cela cisla shodu vzdalenosti nemaji).
        self.ghost_minutes = match self.ghost_minutes {
            0..=7 => 5,
            8..=12 => 10,
            _ => 15,
        };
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
        for time in [&mut self.tap_time_percent, &mut self.trace_time_percent, &mut self.done_time_percent] {
            *time = (*time).clamp(50, 400);
        }
        // Nazev pisma: jen jednoduchy nazev souboru (zadna cesta), jinak systemove.
        if !valid_key_font(&self.key_font) {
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
            .filter(|(k, v)| is_hold_slot(k) && *v > 0)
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
        if !ONE_HAND.contains(&self.one_hand.as_str()) {
            self.one_hand = d.one_hand.clone();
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
        fix_optional_color(&mut self.tap_digit_char_outline_color);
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
        if !["none", "off", "press", "wave", "domino", "draw", "smoke", "lines"].contains(&self.trail_extra.as_str()) {
            self.trail_extra = "none".into();
        }
        if self.trail_extra != "none" {
            self.trail_lift = false;
        }
        for (value, def) in [(&mut self.color2_rest, &d.color2_rest), (&mut self.color2_tap, &d.color2_tap),
            (&mut self.color2_swipe, &d.color2_swipe), (&mut self.color2_done, &d.color2_done)]
        {
            if !COLOR2_MODES.contains(&value.as_str()) {
                value.clone_from(def);
            }
        }
        for value in [
            &mut self.color2_rest_key, &mut self.color2_rest_text, &mut self.color2_rest_outline,
            &mut self.color2_tap_key, &mut self.color2_tap_text, &mut self.color2_tap_outline,
            &mut self.color2_swipe_key, &mut self.color2_swipe_text, &mut self.color2_swipe_outline,
            &mut self.color2_done_key, &mut self.color2_done_text, &mut self.color2_done_outline,
        ] {
            if !COLOR2_MODES.contains(&value.as_str()) {
                value.clear();
            }
        }
        // Hranice gumy: konecne cislo 1 az 8 klaves.
        let full = if self.erase_full_at.is_finite() { self.erase_full_at } else { d.erase_full_at };
        self.erase_full_at = (full.clamp(1.0, 8.0) * 100.0).round() / 100.0;
        self.sound_volume = self.sound_volume.clamp(10, 100);
        if !SOUND_STYLES.contains(&self.sound_style.as_str()) {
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

/// Platny nazev pisma: kratky a bez cesty; u vlastniho pisma za predponou neco je. Ridici znaky se neberou.
fn valid_key_font(name: &str) -> bool {
    if name.is_empty() || name.len() > 64 || name.contains(['/', '\\']) || name.contains("..") {
        return false;
    }
    if name.chars().any(char::is_control) {
        return false;
    }
    match name.strip_prefix(USER_FONT_PREFIX) {
        Some(rest) => !rest.trim().is_empty(),
        None => true,
    }
}
