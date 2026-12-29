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
fn second_color_mode_of_each_part() {
    let parts: Vec<String> = ["rest", "tap", "swipe", "done"].iter()
        .flat_map(|s| ["key", "text", "outline"].map(|p| format!("color2_{s}_{p}"))).collect();
    let d = serde_json::to_value(Settings::default()).unwrap();
    for k in &parts {
        // prazdne = plati spolecna volba stavu, takze se starsi vzhledy nezmeni
        assert_eq!(d[k], "", "{k}");
        assert!(STYLE_KEYS.contains(&k.as_str()), "{k}");
        for (given, kept) in [("next", "next"), ("rand", "rand"), ("grad", "grad"), ("x", ""), ("", "")] {
            let s = Settings::from_json(&format!(r#"{{"{k}":"{given}"}}"#)).unwrap();
            assert_eq!(serde_json::to_value(&s).unwrap()[k], kept, "{k}={given}");
            assert_eq!(Settings::from_json(&s.to_json()).unwrap(), s);
        }
    }
}

#[test]
fn older_style_resets_modes_of_parts() {
    let s = Settings::from_json(r#"{"color2_rest_key":"next","color2_done_text":"next"}"#).unwrap();
    let old: StyleSlot = serde_json::from_str(r#"{"color2_rest":"next","color2_tap":"grad"}"#).unwrap();
    let back = s.with_style(&old);
    assert_eq!((back.color2_rest.as_str(), back.color2_rest_key.as_str(), back.color2_done_text.as_str()), ("next", "", ""));
    // novy styl si volby casti nese s sebou a cast bez techto klicu je nemeni
    assert_eq!(back.with_style(&s.style_snapshot()).color2_done_text, "next");
    assert_eq!(s.with_style(&StyleSlot::new()).color2_rest_key, "next");
}

#[test]
fn second_color_modes_default_to_gradient_and_reject_other_values() {
    let d = Settings::default();
    assert_eq!((d.color2_rest.as_str(), d.color2_tap.as_str(), d.color2_swipe.as_str(), d.color2_done.as_str()), ("grad", "grad", "grad", "grad"));
    let s = Settings::from_json(r#"{"color2_rest":"next","color2_tap":"x","color2_swipe":"grad","color2_done":""}"#).unwrap();
    assert_eq!((s.color2_rest.as_str(), s.color2_tap.as_str(), s.color2_swipe.as_str(), s.color2_done.as_str()), ("next", "grad", "grad", "grad"));
    assert_eq!(Settings::from_json(&s.to_json()).unwrap().color2_swipe, "grad");
    assert_eq!(Settings::from_json(r#"{"color2_rest":"rand"}"#).unwrap().color2_rest, "rand");
    for k in ["color2_rest", "color2_tap", "color2_swipe", "color2_done"] {
        assert!(STYLE_KEYS.contains(&k));
    }
}

#[test]
fn trail_extra_is_validated_and_replaces_lift() {
    assert_eq!(Settings::default().trail_extra, "none");
    for v in ["off", "press", "wave", "domino", "draw", "smoke", "lines"] {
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
    let kotlin = include_str!("../../../../app/src/main/java/cz/reallyfast/Settings.kt");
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

/// Nahodny styl v Kotlinu losuje ze vsech efektu a sahne na kazde nastaveni vzhledu krome tech, ktera patri uzivateli.
#[test]
fn random_style_offers_everything() {
    let kotlin = include_str!("../../../../app/src/main/java/cz/reallyfast/AppearanceRandom.kt");
    let line = |start: &str| kotlin.lines().find(|l| l.contains(start)).unwrap_or_else(|| panic!("chybi radek {start}"));
    let mut wrong = Vec::new();
    let traces = ["press", "wave", "domino", "draw", "smoke", "lines"];
    for (start, values) in [
        ("m[\"tap_effect\"] = pick(", &TAP_EFFECTS[..]),
        ("m[\"glow_style\"] = pick(", &GLOW_STYLES[..]),
        ("m[\"trail_style\"] = pick(", &TRAIL_STYLES[..]),
        ("val trace = pick(", &traces[..]),
        ("for (k in partModes) items.add", &COLOR2_MODES[..]),
        ("fun dir()", &GRAD_DIRS[..]),
    ] {
        for value in values {
            if !line(start).contains(&format!("\"{value}\"")) {
                wrong.push(format!("{start} {value}"));
            }
        }
    }
    // Polohy, rozlozeni, napovedy a zapinani animaci zustavaji podle uzivatele; hover_* se uz nepouziva.
    let kept = [
        "bar_height_dp", "key_label_x", "key_label_y", "word_x", "word_y", "key_hint_x", "key_hint_y", "key_hint_pos", "label_locks",
        "hint_locks", "key_popup", "key_hints", "animations", "row_offsets", "row_locks", "macro_key",
    ];
    for key in STYLE_KEYS {
        // Tyto dve skupiny sklada Kotlin z casti nazvu.
        let built = key.starts_with("paint_color") || (key.starts_with("color2_") && key.matches('_').count() == 2);
        if !built && !kept.contains(key) && !kotlin.contains(&format!("\"{key}\"")) {
            wrong.push((*key).to_string());
        }
    }
    assert!(wrong.is_empty(), "nahodny styl nezna: {}", wrong.join(", "));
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
fn effect_times_of_each_state() {
    let times = |s: &Settings| (s.tap_time_percent, s.trace_time_percent, s.done_time_percent);
    assert_eq!(times(&Settings::default()), (100, 100, 100));
    let s = Settings::from_json(r#"{"tap_time_percent":250,"trace_time_percent":60,"done_time_percent":400}"#).unwrap();
    assert_eq!(times(&Settings::from_json(&s.to_json()).unwrap()), (250, 60, 400));
    let s = Settings::from_json(r#"{"tap_time_percent":0,"trace_time_percent":9000,"done_time_percent":49}"#).unwrap();
    assert_eq!(times(&s), (50, 400, 50));
    for key in ["tap_time_percent", "trace_time_percent", "done_time_percent"] {
        assert!(STYLE_KEYS.contains(&key), "{key}");
    }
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
    let s = Settings { language: "en".into(), swipe_sensitivity: 1.3, theme: "oled_black".into(), ..Settings::default() };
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
    assert!(s.voice_input && s.swipe_glow && s.swipe_adapt && s.tap_adapt);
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
fn one_hand_validation() {
    let d = Settings::default();
    assert_eq!((d.one_hand.as_str(), d.gesture_one_hand), ("off", true));
    for side in ["off", "left", "right"] {
        let s = Settings::from_json(&format!(r#"{{"one_hand":"{side}","gesture_one_hand":false}}"#)).unwrap();
        assert_eq!((s.one_hand.as_str(), s.gesture_one_hand), (side, false));
        assert_eq!(Settings::from_json(&s.to_json()).unwrap(), s);
    }
    assert_eq!(Settings::from_json(r#"{"one_hand":"middle"}"#).unwrap().one_hand, "off");
}

#[test]
fn bottom_keys_validation() {
    let s = Settings::default();
    assert_eq!(s.macro_key, "right");
    let s = Settings::from_json(r#"{"macro_key":"left"}"#).unwrap();
    assert_eq!(s.macro_key, "left");
    // skryt uz nejde: starsi ulozena hodnota se vrati na vychozi
    let s = Settings::from_json(r#"{"macro_key":"hidden"}"#).unwrap();
    assert_eq!(s.macro_key, "right");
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
    let a = Settings { key_radius_dp: 9, language: "en".into(), paint_more: true, voice_button: false, ..Settings::default() };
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
    let many: BTreeMap<String, u32> = (0..60u32).map(|i| (char::from_u32(0x100 + i).unwrap().to_string(), i + 1)).collect();
    let mut s = Settings { key_macros: many, ..Settings::default() };
    s.validate();
    assert_eq!(s.key_macros_hold.len(), MAX_KEY_MACROS);
    let back = Settings::from_json(&s.to_json()).unwrap();
    assert_eq!(back, s);
}

#[test]
fn several_macros_on_one_key() {
    let json = r#"{"key_macros_hold":{"q":1,"q1":2,"q2":3,"q5":4,"q0":5,"q12":6,"12":7,",4":8," 1":9,"1":10}}"#;
    let s = Settings::from_json(json).unwrap();
    let keys: Vec<(&str, u32)> = s.key_macros_hold.iter().map(|(k, v)| (k.as_str(), *v)).collect();
    // poradi 1 az 4 za znakem pozice; jine klice se zahodi
    assert_eq!(keys, vec![(",4", 8), ("1", 10), ("12", 7), ("q", 1), ("q1", 2), ("q2", 3)]);
    assert_eq!(Settings::from_json(&s.to_json()).unwrap(), s);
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
    let many: BTreeMap<String, u32> = (0..60u32).map(|i| (char::from_u32(0x100 + i).unwrap().to_string(), i + 1)).collect();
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
    let s = Settings { outline_color: "#123456".into(), neon_color2: "rainbow".into(), ..Settings::default() };
    let slot = s.style_snapshot();
    assert_eq!(slot["outline_color"], "#123456");
    let back = Settings::default().with_style(&slot);
    assert_eq!((back.outline_color.as_str(), back.neon_color2.as_str()), ("#123456", "rainbow"));
}

#[test]
fn orbit_and_pop_tap_effects_are_valid() {
    for e in ["orbit", "pop", "cut", "plasma", "rubber", "shape"] {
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
    for ok in ["neon", "ribbon", "bolt"] {
        let s = Settings::from_json(&format!(r#"{{"trail_style":"{ok}"}}"#)).unwrap();
        assert_eq!(Settings::from_json(&s.to_json()).unwrap().trail_style, ok);
    }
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
    for ok in ["neon", "paint", "ghost", "flip", "turn", "stars"] {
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
    "double_space_to_period", "erase_full_at", "fan_left", "fan_right", "gesture_delete_word", "gesture_one_hand", "gesture_pinch_resize", "gesture_space_cursor",
    "gesture_swipe_down_hide", "gesture_swipe_up_caps", "ghost_minutes", "key_alts", "key_macros", "key_macros_hold", "key_map",
    "keyboard_height_percent", "learn_from_typing", "long_press_delay_ms", "macro_faces", "one_hand", "predictions",
    "settings_version", "show_suggestions", "sound_enabled", "sound_style", "sound_volume", "style_slots", "swap_mode_enter",
    "swap_shift_delete", "swipe_adapt", "swipe_enabled", "swipe_log", "swipe_sensitivity", "tap_adapt", "vibration_ms",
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
    // Obrys cislic ve stavech: vychozi prazdne, ceka #RRGGBB, kulata cesta a clenstvi ve STYLE_KEYS.
    assert_eq!(d.tap_digit_char_outline_color, "");
    let s = Settings::from_json(r##"{"tap_digit_char_outline_color":"#AABBCC"}"##).unwrap();
    assert_eq!(s.tap_digit_char_outline_color, "#AABBCC");
    assert_eq!(Settings::from_json(&s.to_json()).unwrap(), s);
    assert!(STYLE_KEYS.contains(&"tap_digit_char_outline_color"));
}

#[test]
fn fan_characters_are_validated() {
    let d = Settings::default();
    assert_eq!((d.fan_left.as_str(), d.fan_right.as_str()), ("+×÷=%", "()[]&"));
    let s = Settings::from_json(r#"{"fan_left":" a b  c123456789 ","fan_right":""}"#).unwrap();
    assert_eq!(s.fan_left, "abc12");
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
fn ghost_minutes_snap_to_allowed_values() {
    assert_eq!(Settings::default().ghost_minutes, 5);
    // starsi nastaveni bez klice
    assert_eq!(Settings::from_json("{}").unwrap().ghost_minutes, 5);
    for (input, expected) in [(0, 5), (5, 5), (7, 5), (8, 10), (10, 10), (12, 10), (13, 15), (15, 15), (99, 15)] {
        let s = Settings::from_json(&format!(r#"{{"ghost_minutes":{input}}}"#)).unwrap();
        assert_eq!(s.ghost_minutes, expected, "vstup {input}");
        assert_eq!(Settings::from_json(&s.to_json()).unwrap(), s);
    }
    assert!(!STYLE_KEYS.contains(&"ghost_minutes") && !SHARE_EXTRA_KEYS.contains(&"ghost_minutes"));
}

#[test]
fn sound_volume_is_clamped() {
    assert_eq!(Settings::default().sound_volume, 100);
    assert_eq!(Settings::from_json(r#"{"sound_volume":0}"#).unwrap().sound_volume, 10);
    assert_eq!(Settings::from_json(r#"{"sound_volume":250}"#).unwrap().sound_volume, 100);
    let s = Settings::from_json(r#"{"sound_volume":40}"#).unwrap();
    assert_eq!(Settings::from_json(&s.to_json()).unwrap().sound_volume, 40);
}

#[test]
fn sound_style_is_validated() {
    assert_eq!(Settings::default().sound_style, "1");
    for style in SOUND_STYLES {
        let s = Settings::from_json(&format!(r#"{{"sound_style":"{style}"}}"#)).unwrap();
        assert_eq!(s.sound_style, style);
        assert_eq!(Settings::from_json(&s.to_json()).unwrap(), s);
    }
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

#[test]
fn user_font_is_accepted_and_round_trips() {
    for name in ["user:Moje pismo.ttf", "user:\u{11b}\u{161}.otf"] {
        let mut s = Settings { key_font: name.into(), ..Settings::default() };
        s.validate_fields();
        assert_eq!(s.key_font, name);
        assert_eq!(Settings::from_json(&s.to_json()).unwrap().key_font, name);
    }
}

#[test]
fn bad_user_font_falls_back_to_system() {
    let long = format!("user:{}.ttf", "a".repeat(60));
    for name in ["user:", "user:   ", "user:../x.ttf", "user:a/b.ttf", "user:a\\b.ttf", "user:a\nb.ttf", long.as_str()] {
        let mut s = Settings { key_font: name.into(), ..Settings::default() };
        s.validate_fields();
        assert_eq!(s.key_font, "system", "{name:?}");
    }
}

#[test]
fn user_font_stays_in_profiles_but_is_not_shared() {
    let s = Settings { key_font: "user:Moje.ttf".into(), ..Settings::default() };
    assert_eq!(s.style_snapshot()["key_font"], "user:Moje.ttf");
    assert_eq!(s.share_snapshot()["key_font"], "system");
}
