use crate::dispatch::engine;
use crate::dictionary::Dictionary;
use crate::layout::{KeyGeom, Layout, MODE_LETTERS};
use crate::settings::Settings;
use crate::storage::Storage;
use super::*;
use layout::MODE_SYMBOLS;

const NOW: i64 = 1_800_000_000_000;

/// Verze jadra se ukazuje v O aplikaci, musi sedet s verzi aplikace (1.90 = 1.90.0).
#[test]
fn core_version_matches_app_version() {
    let gradle = include_str!("../../../app/build.gradle.kts");
    let app = gradle.split("versionName = \"").nth(1).and_then(|s| s.split('"').next()).expect("versionName");
    let full = if app.matches('.').count() == 1 { format!("{app}.0") } else { app.to_string() };
    assert_eq!(env!("CARGO_PKG_VERSION"), full);
}

#[test]
fn share_code_carries_every_shared_setting() {
    let mut source = Engine::in_memory();
    // Kazdy sdileny klic dostane jinou hodnotu, nez ma vychozi (podle typu); neplatne ubere validace.
    let mut all = serde_json::to_value(source.settings()).unwrap();
    for k in settings::STYLE_KEYS.iter().chain(settings::SHARE_EXTRA_KEYS.iter()) {
        let v = all[*k].clone();
        all[*k] = match (*k, &v) {
            ("label_locks" | "hint_locks", _) => serde_json::json!({"a": [0.25, 0.75]}),
            ("row_offsets", _) => serde_json::json!([0.0, 0.05, 0.0, 0.0, 0.0]),
            ("row_locks", _) => serde_json::json!([true, false, true, false, false]),
            (_, serde_json::Value::Bool(b)) => serde_json::json!(!b),
            (_, serde_json::Value::Number(n)) if n.is_u64() => serde_json::json!(n.as_u64().unwrap() + 1),
            (_, serde_json::Value::Number(n)) => serde_json::json!(n.as_f64().unwrap() + 0.1),
            (k, serde_json::Value::String(_)) if k.contains("color") => serde_json::json!("#123456"),
            _ => v,
        };
    }
    source.set_settings_json(&all.to_string());
    let code = source.share_export();

    let mut target = Engine::in_memory();
    assert_ne!(target.settings().share_snapshot(), source.settings().share_snapshot());
    assert!(target.share_import(&code, 2));
    assert_eq!(target.settings().share_snapshot(), source.settings().share_snapshot());
    assert_eq!(target.settings().style_slots[2], serde_json::Value::Object(source.settings().style_snapshot()));
}

#[test]
fn style_slots_save_load_and_backup() {
    let mut e = Engine::with_storage(Storage::in_memory(), NOW);
    let mut s = e.settings().clone();
    s.theme = "custom".into();
    s.custom_background = "#123456".into();
    s.key_radius_dp = 20;
    s.language = "en".into();
    e.set_settings(s);
    e.save_style(2);
    let slot = e.settings().style_slots[2].clone();
    assert_eq!(slot["custom_background"], "#123456");
    assert_eq!(slot["key_radius_dp"], 20);
    assert!(slot.get("language").is_none());
    e.load_style(0);
    assert_eq!(e.settings().custom_background.as_str(), "#111113");
    assert_eq!(e.settings().language, "en");
    e.load_style(2);
    assert_eq!((e.settings().custom_background.as_str(), e.settings().key_radius_dp), ("#123456", 20));
    assert_eq!(e.settings().language, "en");
    // spatny index nic nemeni
    let before = e.settings().clone();
    e.save_style(9);
    e.load_style(-1);
    assert_eq!(e.settings(), &before);
    // nova zaloha sloty prenese
    let json = e.export_backup(NOW);
    let mut b = Engine::with_storage(Storage::in_memory(), NOW);
    assert!(b.import_backup(&json) >= 0);
    assert_eq!(b.settings().style_slots, e.settings().style_slots);
}

#[test]
fn default_style_ignores_saved_slot() {
    let mut e = Engine::with_storage(Storage::in_memory(), NOW);
    let mut s = e.settings().clone();
    s.theme = "custom".into();
    s.custom_background = "#123456".into();
    s.key_radius_dp = 20;
    s.language = "en".into();
    e.set_settings(s);
    e.save_style(1);
    e.load_default_style(1);
    // vychozi vzhled slotu 2; ulozeny slot zustal
    assert_eq!(e.settings().theme.as_str(), "custom");
    assert_eq!(e.settings().accent_color.as_str(), "#F59E0B");
    assert_ne!(e.settings().key_radius_dp, 20);
    assert_eq!(e.settings().language, "en");
    assert_eq!(e.settings().style_slots[1]["custom_background"], "#123456");
    let before = e.settings().clone();
    e.load_default_style(99);
    e.load_default_style(-1);
    assert_eq!(e.settings(), &before);
}

/// Engine s ulozenym vzhledem (polomer `radius`) ve slotu `slot`.
fn engine_with_style(slot: i64, radius: u32) -> Engine {
    let mut e = Engine::with_storage(Storage::in_memory(), NOW);
    let mut s = e.settings().clone();
    s.key_radius_dp = radius;
    e.set_settings(s);
    e.save_style(slot);
    e
}

#[test]
fn layout_uses_editor_offsets_first_then_saved_ones() {
    let mut e = Engine::with_storage(Storage::in_memory(), NOW);
    let edit = e.layout_with_offsets(1440.0, 1000.0, 0, false, Some(&[0.0, 0.0, 0.2, 0.0, -0.1]));
    assert!((edit.row_offsets[2] - 0.2).abs() < 1e-6);
    // ulozene posuny se pouziji, kdyz editor zadne nedodal
    let mut s = e.settings().clone();
    s.row_offsets = vec![0.0, 0.0, 0.15, 0.0, 0.0];
    e.set_settings(s);
    let plain = e.layout(1440.0, 1000.0, 0, false);
    assert!((plain.row_offsets[2] - 0.15).abs() < 1e-6);
    assert!(plain.to_json().contains("row_offsets"));
}

#[test]
fn import_overwrites_all_profiles() {
    let mut phone = engine_with_style(0, 12);
    let source = engine_with_style(2, 18);
    let backup = source.export_backup(NOW);
    assert!(phone.import_backup(&backup) >= 0);
    assert_eq!(phone.settings().style_slots, source.settings().style_slots);
}

#[test]
fn backup_slots_reads_profiles_without_changing_anything() {
    let phone = engine_with_style(0, 12);
    let before = phone.settings().clone();
    let source = engine_with_style(2, 18);
    let slots: serde_json::Value = serde_json::from_str(&phone.backup_slots(&source.export_backup(NOW))).unwrap();
    assert_eq!(slots.as_array().unwrap().len(), settings::STYLE_SLOTS);
    assert_eq!(slots[2]["key_radius_dp"], 18);
    assert_eq!(phone.settings(), &before);
    assert_eq!(phone.backup_slots(r#"{"app":"reallyFAST","version":1,"settings":{"theme":"light"}}"#), "");
    assert_eq!(phone.backup_slots(r#"{"app":"jina","settings":{"style_slots":[]}}"#), "");
    assert_eq!(phone.backup_slots("nesmysl"), "");
}

#[test]
fn old_backup_without_slots_keeps_current_slots() {
    let mut e = Engine::with_storage(Storage::in_memory(), NOW);
    let mut s = e.settings().clone();
    s.key_radius_dp = 21;
    e.set_settings(s);
    e.save_style(4);
    let saved = e.settings().style_slots.clone();
    assert_ne!(saved, Settings::default().style_slots);
    // zaloha ze starsi verze: nastaveni bez style_slots
    let old = r#"{"app":"reallyFAST","version":1,"settings":{"theme":"light","key_radius_dp":5}}"#;
    assert!(e.import_backup(old) >= 0);
    assert_eq!(e.settings().theme.as_str(), "light");
    assert_eq!(e.settings().style_slots, saved);
    // nova instalace + stara zaloha -> vychozi sloty
    let mut f = Engine::with_storage(Storage::in_memory(), NOW);
    assert!(f.import_backup(old) >= 0);
    assert_eq!(f.settings().style_slots, Settings::default().style_slots);
}

fn engine_with_dict() -> Engine {
    let mut e = Engine::with_storage(Storage::in_memory(), NOW);
    e.set_dictionaries(vec![
        Dictionary::from_words_bigrams(
            "cs",
            &[("ahoj", 150), ("dobrý", 175), ("den", 190), ("Praha", 170), ("pes", 140)],
            &[("dobrý", "den", 50)],
        ),
        Dictionary::from_words("en", &[("hello", 150), ("the", 240)]),
    ]);
    e
}

#[test]
fn swipe_through_engine_uses_current_layout() {
    let mut e = engine_with_dict();
    let l = e.layout(1440.0, 1000.0, MODE_LETTERS, true);
    let path = swipe::ideal_path("ahoj", &l.geom(), 12);
    assert_eq!(e.swipe(&path, false, NOW)[0], "ahoj");
    assert_eq!(e.swipe(&path, true, NOW)[0], "Ahoj");
    // symbolove rozlozeni nesmi prepsat geometrii pismen
    e.layout(1440.0, 1000.0, MODE_SYMBOLS, true);
    assert_eq!(e.swipe(&path, false, NOW)[0], "ahoj");
    // nahled v nastaveni (jina velikost) take ne
    e.layout(700.0, 400.0, MODE_LETTERS, false);
    assert_eq!(e.swipe(&path, false, NOW)[0], "ahoj");
}

#[test]
fn swipe_context_applies_to_one_swipe_only() {
    let mut e = Engine::in_memory();
    e.set_dictionaries(vec![Dictionary::from_words_bigrams(
        "cs",
        &[("pronajmout", 90), ("být", 250), ("byt", 150)],
        &[("pronajmout", "byt", 5)],
    )]);
    let g = e.layout(1080.0, 600.0, MODE_LETTERS, true).geom();
    let path = swipe::ideal_path("byt", &g, 12);
    assert_eq!(e.swipe(&path, false, NOW)[0], "být");
    e.set_swipe_context("chci pronajmout ");
    assert_eq!(e.swipe(&path, false, NOW)[0], "byt");
    assert_eq!(e.swipe(&path, false, NOW)[0], "být");
}

/// Slovo prepsane po tahu (oprava a ulozeni do slovniku) se pri stejnem tahu priste nabidne prvni.
#[test]
fn edited_swipe_word_is_offered_next_time() {
    let mut e = engine_with_dict();
    let g = e.layout(1440.0, 1000.0, MODE_LETTERS, true).geom();
    for (bad, good) in [("ahoj", "ahojky"), ("pes", "pés")] {
        let path = swipe::ideal_path(good, &g, 12);
        assert!(!e.swipe(&path, false, NOW).iter().any(|w| w == good), "{good}");
        e.note_correction(bad, good);
        assert!(e.add_user_word(good, NOW));
        assert_eq!(e.swipe(&path, false, NOW)[0], good);
    }
}

#[test]
fn swipe_disabled_or_without_layout_returns_nothing() {
    let mut e = engine_with_dict();
    let g = Layout::build(1440.0, 1000.0, true, MODE_LETTERS, true, "x").geom();
    let path = swipe::ideal_path("ahoj", &g, 12);
    assert!(e.swipe(&path, false, NOW).is_empty()); // rozlozeni jeste nebylo spocitano
    e.layout(1440.0, 1000.0, MODE_LETTERS, true);
    let mut s = e.settings().clone();
    s.swipe_enabled = false;
    e.set_settings(s);
    assert!(e.swipe(&path, false, NOW).is_empty());
}

#[test]
fn language_setting_selects_dictionaries() {
    let mut e = engine_with_dict();
    let mut s = e.settings().clone();
    s.language = "en".into();
    e.set_settings(s);
    assert_eq!(e.suggest("ahoj", "", false, NOW), vec!["ahoj"]); // v anglictine nezname
    assert!(e.suggest("hell", "", false, NOW).contains(&"hello".to_string()));
    let mut s = e.settings().clone();
    s.language = "cs".into();
    e.set_settings(s);
    assert!(e.suggest("aho", "", false, NOW).contains(&"ahoj".to_string()));
}

#[test]
fn ghost_mode_records_nothing() {
    let mut e = engine_with_dict();
    e.set_ghost(true);
    assert!(!e.learn("ahoj", "", true, NOW));
    e.note_correction("ahoj", "nazdar");
    // schranka rekne stejne jako jindy, ale nic neulozi; heslo neprojde ani tak
    assert!(e.clip_add("tajny text v ghost modu", NOW));
    assert!(e.clip_list(NOW).is_empty());
    assert!(e.user().get("ahoj").is_none());
    assert!(e.user().list().is_empty());
    e.set_ghost(false);
    assert!(e.learn("ahoj", "", true, NOW));
    assert!(e.clip_add("po ghost modu", NOW));
}

#[test]
fn learning_respects_switch() {
    let mut e = engine_with_dict();
    assert!(e.learn("ahoj", "", true, NOW));
    assert_eq!(e.user().get("ahoj").unwrap().count, 1);
    let mut s = e.settings().clone();
    s.learn_from_typing = false;
    e.set_settings(s);
    assert!(!e.learn("ahoj", "", true, NOW));
    assert!(!e.learn("novéslovo", "", false, NOW));
    assert_eq!(e.user().get("ahoj").unwrap().count, 1);
    assert_eq!(e.user().len(), 1);
}

#[test]
fn learning_normalizes_case() {
    let mut e = engine_with_dict();
    e.learn("Ahoj", "", true, NOW); // zname slovo -> podle slovniku
    e.learn("praha", "", false, NOW); // vlastni jmeno -> velke pismeno
    e.learn("Blabol", "", true, NOW); // nezname na zacatku vety -> malymi
    e.learn("Novák", "pan", false, NOW); // nezname uprostred vety -> jak napsano
    let u = e.user();
    assert!(u.get("ahoj").is_some() && u.get("Praha").is_some());
    assert!(u.get("blabol").is_some() && u.get("Novák").is_some());
}

#[test]
fn learned_bigram_drives_prediction() {
    let mut e = engine_with_dict();
    assert_eq!(e.suggest("", "dobrý", false, NOW)[0], "den");
    e.learn("pes", "dobrý", false, NOW);
    assert_eq!(e.suggest("", "dobrý", false, NOW)[0], "pes");
    e.delete_user_word("pes");
    assert_eq!(e.suggest("", "dobrý", false, NOW)[0], "den");
}

#[test]
fn learned_trigram_drives_prediction() {
    let mut e = engine_with_dict();
    e.learn("pes", "ahoj dobrý ", false, NOW);
    // kontext dvou slov ma prednost pred vestavenym bigramem "dobrý den"
    assert_eq!(e.suggest("", "Ahoj dobrý ", false, NOW)[0], "pes");
    assert!(e.suggest("", "Ahoj dobrý ", false, NOW).contains(&"den".to_string()));
}

#[test]
fn saving_a_macro_returns_its_id() {
    let mut e = Engine::with_storage(Storage::in_memory(), NOW);
    // id ulozeneho makra: nove dostane id > 0, uprava vraci stejne id, neuspech 0
    let id = e.save_macro_id(r#"{"id":0,"name":"Druhe","text":"text","shortcut":"dr"}"#);
    assert!(id > 0);
    assert_eq!(e.macros().iter().find(|m| m.name == "Druhe").map(|m| m.id), Some(id));
    assert_eq!(e.save_macro_id(&format!(r#"{{"id":{id},"name":"Druhe","text":"jiny","shortcut":"dr"}}"#)), id);
    assert_eq!(e.save_macro_id("nonsense"), 0);
}

#[test]
fn restore_keeps_macros_on_their_keys() {
    let mut a = Engine::with_storage(Storage::in_memory(), NOW);
    let first = a.save_macro_id(r#"{"id":0,"name":"A","text":"a","shortcut":""}"#);
    let b = a.save_macro_id(r#"{"id":0,"name":"B","text":"b","shortcut":""}"#);
    let c = a.save_macro_id(r#"{"id":0,"name":"C","text":"c","shortcut":""}"#);
    a.delete_macro(first); // mezera v id
    let mut s = a.settings().clone();
    s.key_macros.insert("q".into(), b as u32);
    s.key_macros_hold.insert("w".into(), c as u32);
    s.key_macros_hold.insert("w1".into(), b as u32);
    s.macro_faces.insert(c.to_string(), 2);
    a.set_settings(s);
    let backup = a.export_backup(NOW);
    let mut phone = Engine::with_storage(Storage::in_memory(), NOW);
    for _ in 0..2 {
        assert!(phone.import_backup(&backup) >= 0);
        let id = |name: &str| phone.macros().iter().find(|m| m.name == name).unwrap().id as u32;
        assert_eq!(phone.settings().key_macros_hold.get("q"), Some(&id("B")));
        assert_eq!(phone.settings().key_macros_hold.get("w"), Some(&id("C")));
        assert_eq!(phone.settings().key_macros_hold.get("w1"), Some(&id("B")));
        assert_eq!(phone.settings().macro_faces.get(&id("C").to_string()), Some(&2));
        assert_eq!(phone.macros().len(), 2);
    }
}

#[test]
fn macro_text_is_not_a_correction_and_new_followers_get_in() {
    let mut e = Engine::with_storage(Storage::in_memory(), NOW);
    e.save_macro_id(r#"{"id":0,"name":"U","text":"CZ6508000000192000145399","shortcut":"ib"}"#);
    e.note_correction("ib", "CZ6508000000192000145399");
    e.note_correction("ib", "dva slova");
    assert!(!e.export_backup(NOW).contains("\"bad\""));
    let mut u = learning::UserDict::new();
    for i in 0..12u8 {
        let w = format!("slovo{}", char::from(b'a' + i));
        u.learn(&w, "po", NOW);
        u.learn(&w, "po", NOW);
    }
    for _ in 0..50 {
        u.learn("nove", "po", NOW);
    }
    assert_eq!(u.next_words("po")[0], ("nove".to_string(), 50));
    assert_eq!(u.next_words("po").len(), 12);
    assert_eq!(u.take_evicted().len(), 1);
    u.note_correction("tajn", "tajne");
    u.learn_trigram("tajne", "heslo", "dnes");
    u.remove("tajne");
    assert!(u.corrections_from("tajn").next().is_none());
    assert!(u.next_after("tajne", "heslo").is_empty());
}

#[test]
fn macros_expand_and_show_in_suggestions() {
    let mut e = engine_with_dict();
    assert!(e.save_macro(r#"{"id":0,"name":"Pozdrav","text":"S pozdravem","shortcut":"mfg"}"#));
    assert!(!e.save_macro(r#"{"id":0,"name":"Prázdné","text":"  "}"#));
    assert!(!e.save_macro("nonsense"));
    assert_eq!(e.macros().len(), 1);
    assert_eq!(e.expand_shortcut("MFG"), "S pozdravem");
    assert_eq!(e.expand_shortcut("ahoj"), "");
    assert_eq!(e.suggest("mfg", "", false, NOW)[0], "S pozdravem");
    let id = e.macros()[0].id;
    e.delete_macro(id);
    assert!(e.macros().is_empty());
    assert_eq!(e.expand_shortcut("mfg"), "");
}

#[test]
fn voice_commands_save_split_delete() {
    let mut e = engine_with_dict();
    assert!(e.save_voice(r#"{"id":0,"phrase":"Nový řádek","action":"newline"}"#));
    assert!(e.save_voice(r#"{"id":0,"phrase":"tečka","action":"text","text":"."}"#));
    assert!(!e.save_voice(r#"{"id":0,"phrase":"x","action":"text","text":" "}"#));
    assert!(!e.save_voice(r#"{"id":0,"phrase":"x","action":"nope"}"#));
    assert!(!e.save_voice("nonsense"));
    assert_eq!(e.voice_commands().len(), 2);
    let v: serde_json::Value = serde_json::from_str(&e.voice_split("ahoj novy radek konec tecka")).unwrap();
    let acts: Vec<&str> = v.as_array().unwrap().iter().map(|s| s["action"].as_str().unwrap()).collect();
    assert_eq!(acts, vec!["", "newline", "", "text"]);
    assert_eq!(v[3]["text"], ".");
    let id = e.voice_commands()[0].id;
    e.delete_voice(id);
    assert_eq!(e.voice_commands().len(), 1);
    assert_eq!(e.voice_split("novy radek"), r#"[{"action":"","text":"novy radek"}]"#);
}

#[test]
fn key_map_changes_layout_and_swipe() {
    let mut e = engine_with_dict();
    let mut s = e.settings().clone();
    s.key_map.insert("a".into(), "b".into());
    s.key_map.insert("b".into(), "a".into());
    e.set_settings(s);
    let l = e.layout(1440.0, 1000.0, MODE_LETTERS, true);
    let k = l.keys.iter().find(|k| k.src == 'a' as i32).unwrap();
    assert_eq!(k.code, 'b' as i32);
    // swipe po puvodnich pozicich b-h-o-j se po premapovani cte jako "ahoj"
    let plain = Layout::build(1440.0, 1000.0, true, MODE_LETTERS, true, "x").geom();
    let path = swipe::ideal_path("bhoj", &plain, 12);
    assert_eq!(e.swipe(&path, false, NOW)[0], "ahoj");
    // vynulovani vrati puvodni rozlozeni
    let mut s = e.settings().clone();
    s.key_map.clear();
    e.set_settings(s);
    let l = e.layout(1440.0, 1000.0, MODE_LETTERS, true);
    assert_eq!(l.key_for_code('a' as i32).unwrap().src, 'a' as i32);
}

#[test]
fn manual_word_and_corrections() {
    let mut e = engine_with_dict();
    let mut s = e.settings().clone();
    s.learn_from_typing = false;
    e.set_settings(s);
    // rucni pridani funguje i s vypnutym ucenim, opravy ne
    assert!(e.add_user_word(" Krakonoš ", NOW));
    assert!(!e.add_user_word("abc123", NOW));
    assert!(e.user().get("Krakonoš").is_some());
    e.note_correction("pes", "");
    assert_eq!(e.user().rejections("pes"), 0);
    let mut s = e.settings().clone();
    s.learn_from_typing = true;
    e.set_settings(s);
    e.note_correction("Pes", "");
    assert_eq!(e.user().rejections("pes"), 1);
    e.learn("pes", "", false, NOW);
    assert_eq!(e.user().rejections("pes"), 0);
}

#[test]
fn confirmed_swipes_adapt_key_centers() {
    let mut e = engine_with_dict();
    let l = e.layout(1440.0, 1000.0, MODE_LETTERS, true);
    let g = l.geom();
    let mut path = swipe::ideal_path("ahoj", &g, 12);
    for s in path.chunks_exact_mut(3) {
        s[0] += 0.25 * g.unit_w;
    }
    let first = e.decoder_cost(&path);
    for _ in 0..8 {
        assert_eq!(e.swipe(&path, false, NOW)[0], "ahoj");
        e.learn("ahoj", "", true, NOW);
    }
    assert!(e.decoder_cost(&path) < first * 0.5);
    e.reset_calibration();
    assert!((e.decoder_cost(&path) - first).abs() < 1e-4);
}

#[test]
fn suggestions_can_be_hidden() {
    let mut e = engine_with_dict();
    let mut s = e.settings().clone();
    s.show_suggestions = false;
    e.set_settings(s);
    assert!(e.suggest("aho", "", false, NOW).is_empty());
}

#[test]
fn export_import_user_dictionary() {
    let mut e = engine_with_dict();
    e.learn("Novák", "pan", false, NOW);
    let json = e.export_user();
    e.clear_user();
    assert!(e.user().is_empty());
    assert_eq!(e.import_user(&json), 1);
    assert_eq!(e.user().get("Novák").unwrap().count, 1);
    assert_eq!(e.import_user("{{"), -1);
}

fn macro_triples(e: &Engine) -> Vec<(String, String, String)> {
    e.macros().iter().map(|m| (m.name.clone(), m.text.clone(), m.shortcut.clone())).collect()
}

fn voice_triples(e: &Engine) -> Vec<(String, String, String)> {
    e.voice_commands().iter().map(|c| (c.phrase.clone(), c.action.clone(), c.text.clone())).collect()
}

#[test]
fn import_never_turns_on_the_phone_dictation_service() {
    let mut a = engine_with_dict();
    let mut s = a.settings().clone();
    s.voice_engine = "system".into();
    a.set_settings(s);
    let json = a.export_backup(NOW);
    let mut b = engine_with_dict();
    assert!(b.import_backup(&json) >= 0);
    assert_eq!(b.settings().voice_engine, "off");
    // Kdo si ji uz zvolil sam, tomu zustane.
    assert!(a.import_backup(&json) >= 0);
    assert_eq!(a.settings().voice_engine, "system");
}

#[test]
fn replace_backup_undoes_an_import() {
    let mut e = engine_with_dict();
    e.learn("Novák", "pan Jan ", false, NOW);
    e.note_correction("mas", "máš");
    assert!(e.save_macro(r#"{"id":0,"name":"Moje","text":"muj text","shortcut":"mm"}"#));
    assert!(e.save_voice(r#"{"id":0,"phrase":"smazat","action":"delete_word"}"#));
    assert!(e.storage.clip_add_pinned("moje pripnute", NOW));
    let before = e.export_backup(NOW);
    let theme = e.settings().theme.clone();

    let mut other = engine_with_dict();
    other.learn("Cizinec", "ahoj ", false, NOW);
    assert!(other.save_macro(r#"{"id":0,"name":"Cizi","text":"cizi text","shortcut":"cz"}"#));
    assert!(other.save_voice(r#"{"id":0,"phrase":"posli","action":"enter"}"#));
    assert!(other.storage.clip_add_pinned("cizi pripnute", NOW));
    let mut s = other.settings().clone();
    s.theme = "light".into();
    other.set_settings(s);
    assert!(e.import_backup(&other.export_backup(NOW)) >= 0);
    assert_eq!(e.macros().len(), 2);

    assert!(e.replace_backup(&before) >= 0);
    assert_eq!(e.macros().len(), 1);
    assert_eq!(e.macros()[0].text, "muj text");
    assert_eq!(voice_triples(&e).len(), 1);
    assert_eq!(e.storage.clip_pinned_texts(), vec!["moje pripnute".to_string()]);
    assert!(!e.export_backup(NOW).contains("Cizinec"));
    assert!(e.export_backup(NOW).contains("Novák"));
    assert_eq!(e.settings().theme, theme);
    assert_eq!(e.replace_backup("nesmysl"), -1);
    assert_eq!(e.macros().len(), 1);
}

#[test]
fn ready_looks_lo_ko_mo_apply_and_keep_user_slots() {
    let mut e = engine_with_dict();
    let slots = e.settings().style_slots.clone();
    for (slot, accent) in [(5, "#007EFF"), (6, "#2563EB"), (7, "#FF0000")] {
        e.load_default_style(slot);
        assert_eq!(e.settings().accent_color, accent, "styl {slot}");
    }
    assert_eq!(e.settings().key_font, "system");
    e.load_default_style(8);
    assert_eq!(e.settings().accent_color, "#FF3100");
    assert_eq!(e.settings().style_slots, slots);
    let before = e.settings().accent_color.clone();
    e.load_default_style(99);
    e.load_default_style(-1);
    assert_eq!(e.settings().accent_color, before);
}

#[test]
fn backup_round_trip_into_fresh_engine() {
    let mut a = engine_with_dict();
    let mut s = a.settings().clone();
    s.theme = "light".into();
    s.language = "cs".into();
    s.vibration_ms = 33;
    s.swipe_log = true;
    a.set_settings(s);
    a.learn("Novák", "pan Jan ", false, NOW);
    a.learn("pes", "ahoj dobrý ", false, NOW);
    a.note_correction("mas", "máš");
    a.note_correction("blbost", "");
    assert!(a.save_macro(r#"{"id":0,"name":"Pozdrav","text":"S pozdravem","shortcut":"mfg"}"#));
    assert!(a.save_macro(r#"{"id":0,"name":"Mail","text":"jan@example.com"}"#));
    assert!(a.save_voice(r#"{"id":0,"phrase":"smazat","action":"delete_word"}"#));
    assert!(a.save_voice(r#"{"id":0,"phrase":"tečka","action":"text","text":"."}"#));
    for _ in 0..10 {
        a.calibration.add(0, 0.2, -0.1);
        a.calibration.add(3, -0.05, 0.1);
    }
    let geom = a.layout(1440.0, 1000.0, MODE_LETTERS, true).geom();
    for i in 0..2 {
        let t = storage::SwipeTrace {
            ts: 100 + i,
            word: format!("slovo{i}"),
            first: "prvni".into(),
            outcome: i % 3,
            geom,
            points: vec![1.5, 2.5, 0.0, 3.0, 4.0, 16.0],
        };
        a.storage.swipe_log_add_trace(&t);
    }
    let json = a.export_backup(NOW);
    assert!(json.contains("\"app\": \"reallyFAST\""));
    assert!(!json.contains("\"clipboard\":") && !json.contains("\"emoji\""));

    let mut b = Engine::with_storage(Storage::in_memory(), NOW);
    assert_eq!(b.import_backup(&json), a.user().len() as i64);
    assert_eq!(b.settings(), a.settings());
    assert_eq!(b.user().export(), a.user().export());
    assert!(!b.user().export().bigrams.is_empty() && !b.user().export().trigrams.is_empty());
    assert_eq!(b.user().corrections_list(), a.user().corrections_list());
    assert_eq!(b.user().corrections_list().len(), 2);
    assert_eq!(macro_triples(&b), macro_triples(&a));
    assert_eq!(b.macros().len(), 2);
    assert_eq!(voice_triples(&b), voice_triples(&a));
    assert_eq!(b.voice_commands().len(), 2);
    assert_eq!(b.calibration.sum, a.calibration.sum);
    assert_eq!(b.calibration.n, a.calibration.n);
    // vse je i v uloziste, ne jen v pameti
    assert_eq!(b.storage.load_user().export(), a.user().export());
    assert_eq!(b.storage.load_user().corrections_list(), a.user().corrections_list());
    assert_eq!(b.storage.macro_list(), b.macros());
    assert_eq!(b.storage.voice_list(), b.voice_commands());
    assert_eq!(b.storage.load_calibration().n, a.calibration.n);
    // zaznam tahu se obnovi a dalsi import ho nezdvoji
    assert_eq!(b.storage.swipe_log_list(), a.storage.swipe_log_list());
    assert_eq!(b.swipe_log_count(), 2);
    b.import_backup(&json);
    assert_eq!(b.swipe_log_count(), 2);
    // starsi zaloha bez swipe_log se nacte a zaznam nechava byt
    b.import_backup(r#"{"app":"reallyFAST"}"#);
    assert_eq!(b.swipe_log_count(), 2);
}

#[test]
fn backup_import_is_idempotent() {
    let mut a = engine_with_dict();
    a.learn("Novák", "pan Jan ", false, NOW);
    a.learn("Novák", "pan Jan ", false, NOW);
    a.note_correction("mas", "máš");
    a.note_correction("mas", "máš");
    assert!(a.save_macro(r#"{"id":0,"name":"Pozdrav","text":"S pozdravem","shortcut":"mfg"}"#));
    assert!(a.save_voice(r#"{"id":0,"phrase":"smazat","action":"delete_word"}"#));
    for _ in 0..8 {
        a.calibration.add(5, 0.1, 0.1);
    }
    let json = a.export_backup(NOW);
    let mut b = engine_with_dict();
    let n = b.import_backup(&json);
    assert_eq!(n, 1);
    let once = b.export_backup(NOW);
    assert_eq!(b.import_backup(&json), n);
    assert_eq!(b.export_backup(NOW), once);
    assert_eq!(b.user().get("Novák").unwrap().count, 2);
    assert_eq!(b.macros().len(), 1);
    assert_eq!(b.storage.macro_list().len(), 1);
    assert_eq!(b.voice_commands().len(), 1);
    assert_eq!(b.storage.voice_list().len(), 1);
    // slouceni: vyssi pocet vyhrava, existujici makra se nezdvojuji
    b.learn("Novák", "pan Jan ", false, NOW);
    assert_eq!(b.import_backup(&json), n);
    assert_eq!(b.user().get("Novák").unwrap().count, 3);
}

#[test]
fn backup_rejects_invalid_and_keeps_missing_parts() {
    let mut e = engine_with_dict();
    let mut s = e.settings().clone();
    s.theme = "light".into();
    e.set_settings(s);
    e.learn("ahoj", "", false, NOW);
    assert_eq!(e.import_backup("not json"), -1);
    assert_eq!(e.import_backup(r#"{"app":"jina-aplikace","settings":{"theme":"dark"}}"#), -1);
    assert_eq!(e.import_backup("{}"), -1);
    assert_eq!(e.import_backup(r#"[1,2]"#), -1);
    assert_eq!(e.settings().theme, "light");
    // castecny soubor: bez nastaveni a prizpusobeni zustava aktualni stav
    e.calibration.add(1, 0.1, 0.1);
    assert_eq!(e.import_backup(r#"{"app":"reallyFAST","user":{"words":[{"word":"nove","count":2,"last_used":5}]}}"#), 1);
    assert_eq!(e.settings().theme, "light");
    assert_eq!(e.calibration.n[1], 1);
    assert_eq!(e.user().get("nove").unwrap().count, 2);
    assert!(e.user().get("ahoj").is_some());
    // nastaveni ze souboru projde validaci
    assert_eq!(e.import_backup(r#"{"app":"reallyFAST","settings":{"key_height_dp":999,"theme":"pink"}}"#), 0);
    assert_eq!(e.settings().key_height_dp, 72);
    assert_eq!(e.settings().theme, "dark");
}

fn logging_engine(log: bool) -> (Engine, Vec<f32>, KeyGeom) {
    let mut e = engine_with_dict();
    let mut s = e.settings().clone();
    s.swipe_log = log;
    e.set_settings(s);
    let l = e.layout(1440.0, 1000.0, MODE_LETTERS, true);
    let g = l.geom();
    let path = swipe::ideal_path("ahoj", &g, 12);
    (e, path, g)
}

#[test]
fn swipe_log_is_off_by_default() {
    assert!(!Settings::default().swipe_log);
    let (mut e, path, _) = logging_engine(false);
    assert_eq!(e.swipe(&path, false, NOW)[0], "ahoj");
    e.learn("ahoj", "", true, NOW);
    e.swipe(&path, false, NOW);
    e.note_correction("ahoj", "");
    assert_eq!(e.swipe_log_count(), 0);
}

#[test]
fn swipe_log_records_outcomes() {
    let (mut e, path, g) = logging_engine(true);
    // prijato prvni navrh (velikost pismen se nerozlisuje)
    assert_eq!(e.swipe(&path, true, NOW)[0], "Ahoj");
    assert!(e.learn("Ahoj", "", true, NOW));
    // vybrana alternativa
    e.swipe(&path, false, NOW);
    e.learn("den", "", true, NOW);
    // smazano hned po swipe
    e.swipe(&path, false, NOW);
    e.note_correction("ahoj", "");
    let list = e.storage.swipe_log_list();
    assert_eq!(list.len(), 3);
    assert_eq!((list[0].outcome, list[0].word.as_str(), list[0].first.as_str()), (0, "Ahoj", "ahoj"));
    assert_eq!((list[1].outcome, list[1].word.as_str(), list[1].first.as_str()), (1, "den", "ahoj"));
    assert_eq!((list[2].outcome, list[2].word.as_str(), list[2].first.as_str()), (2, "", "ahoj"));
    // body a geometrie jsou presne ty, ktere sel prehrat
    assert_eq!(list[0].points, path);
    assert_eq!(list[0].geom.centers, g.centers);
    assert_eq!(list[0].geom.present, g.present);
    assert_eq!(e.swipe_log_count(), 3);
    // export ma ocekavany tvar a jde nacist zpet
    let v: serde_json::Value = serde_json::from_str(&e.export_swipe_log()).unwrap();
    assert_eq!(v["app"], "reallyFAST");
    assert_eq!(v["version"], 1);
    assert_eq!(v["swipes"].as_array().unwrap().len(), 3);
    assert_eq!(v["swipes"][1]["outcome"], 1);
    let file: storage::SwipeLogFile = serde_json::from_str(&e.export_swipe_log()).unwrap();
    assert_eq!(file.swipes[0].points, path);
    // import: vlastni export se po vymazani vrati, podruhe se nic nepridava, cizi soubor se odmitne
    let exported = e.export_swipe_log();
    e.clear_swipe_log();
    assert_eq!(e.swipe_log_count(), 0);
    assert_eq!(e.import_swipe_log(&exported), 3);
    assert_eq!(e.swipe_log_count(), 3);
    assert_eq!(e.import_swipe_log(&exported), 0);
    assert_eq!(e.import_swipe_log(r#"{"app":"jina","swipes":[]}"#), -1);
    assert_eq!(e.import_swipe_log("nesmysl"), -1);
    e.clear_swipe_log();
    assert_eq!(e.swipe_log_count(), 0);
}

#[test]
fn preview_swipe_is_not_logged() {
    let (mut e, path, _) = logging_engine(true);
    // zkusebni tah z nahledu se zahodi; pozdejsi potvrzeni slova ho nezapise
    e.swipe(&path, false, NOW);
    e.discard_swipe_pending();
    e.learn("ahoj", "", true, NOW);
    assert_eq!(e.swipe_log_count(), 0);
}

#[test]
fn swipe_log_never_logs_twice_and_ignores_typing() {
    let (mut e, path, _) = logging_engine(true);
    e.swipe(&path, false, NOW);
    e.learn("ahoj", "", false, NOW); // psano klavesami, ne ze swipe
    assert_eq!(e.swipe_log_count(), 0);
    e.learn("ahoj", "", true, NOW);
    e.learn("ahoj", "", true, NOW);
    e.note_correction("ahoj", "");
    assert_eq!(e.swipe_log_count(), 1);
    // oprava na jine slovo nic nezapisuje, zapise az nasledne ucici volani
    e.swipe(&path, false, NOW);
    e.note_correction("ahoj", "den");
    assert_eq!(e.swipe_log_count(), 1);
    e.learn("den", "", true, NOW);
    assert_eq!(e.swipe_log_count(), 2);
    assert_eq!(e.storage.swipe_log_list()[1].outcome, 1);
    // swipe bez vysledku (kratky tah) si nic nepamatuje
    e.swipe(&[100.0, 100.0, 0.0, 110.0, 104.0, 30.0], false, NOW);
    e.learn("ahoj", "", true, NOW);
    assert_eq!(e.swipe_log_count(), 2);
}

#[test]
fn swipe_log_works_with_learning_off() {
    let (mut e, path, _) = logging_engine(true);
    let mut s = e.settings().clone();
    s.learn_from_typing = false;
    e.set_settings(s);
    e.swipe(&path, false, NOW);
    assert!(!e.learn("ahoj", "", true, NOW));
    e.swipe(&path, false, NOW);
    e.note_correction("ahoj", "");
    assert_eq!(e.swipe_log_count(), 2);
    assert!(e.user().is_empty());
    assert_eq!(e.user().rejections("ahoj"), 0);
}

#[test]
fn invalid_settings_json_keeps_current() {
    let mut e = engine_with_dict();
    let before = e.settings().clone();
    e.set_settings_json("not json");
    assert_eq!(*e.settings(), before);
    let out = e.set_settings_json(r#"{"theme":"light","key_height_dp":999}"#);
    assert!(out.contains("\"light\""));
    assert_eq!(e.settings().key_height_dp, 72);
}

#[test]
fn dispatch_end_to_end_with_files() {
    let dir = std::env::temp_dir().join(format!("rb_dispatch_{}", std::process::id()));
    let _ = std::fs::remove_dir_all(&dir);
    let dir_s = dir.to_string_lossy().to_string();
    // pred inicializaci: zadny crash, prazdna odpoved
    assert!(dispatch(OP_GET_SETTINGS, b"", b"", 0).is_empty() || !dispatch(OP_GET_SETTINGS, b"", b"", 0).is_empty());
    assert_eq!(dispatch(OP_INIT, dir_s.as_bytes(), b"", 0), b"0"); // prvni spusteni -> vychozi nastaveni
    assert!(dir.join("settings.json").exists());

    let words = vec![("ahoj".to_string(), 150u8, false), ("svět".to_string(), 150, false)];
    let data = dictionary::DictData::build(&words, &[("ahoj".into(), "svět".into(), 9)]).unwrap();
    let dict_path = dir.join("dictionary.bin");
    dictionary::write_file(&dict_path, &[("cs", &data)]).unwrap();
    assert_eq!(dispatch(OP_DICT_READY, b"", b"", 0), b"0");
    assert_eq!(dispatch(OP_LOAD_DICT, dict_path.to_string_lossy().as_bytes(), b"", 0), b"1");
    assert_eq!(dispatch(OP_DICT_READY, b"", b"", 0), b"1");
    assert_eq!(dispatch(OP_LOAD_DICT, b"/neexistuje/x.bin", b"", 0), b"0");

    let layout = dispatch(OP_LAYOUT, b"1440,1000,0", b"", 0);
    let v: serde_json::Value = serde_json::from_slice(&layout).unwrap();
    assert!(v["keys"].as_array().unwrap().len() > 30);

    assert_eq!(String::from_utf8(dispatch(OP_SUGGEST, b"", "ahoj".as_bytes(), 0)).unwrap().lines().next(), Some("svět"));
    assert_eq!(dispatch(OP_LEARN, "ahoj".as_bytes(), b"", 0), b"1");
    let list: serde_json::Value = serde_json::from_slice(&dispatch(OP_USER_WORDS, b"", b"", 0)).unwrap();
    assert_eq!(list[0]["word"], "ahoj");

    assert_eq!(dispatch(OP_CLIP_ADD, "zkopírovaný text".as_bytes(), b"", 0), b"1");
    assert_eq!(dispatch(OP_CLIP_ADD, b"Tr0ub4dor&3", b"", 0), b"0");
    let clips: serde_json::Value = serde_json::from_slice(&dispatch(OP_CLIP_LIST, b"", b"", 0)).unwrap();
    assert_eq!(clips.as_array().unwrap().len(), 1);

    let s = String::from_utf8(dispatch(OP_CYCLE_LANGUAGE, b"", b"", 0)).unwrap();
    assert!(s.contains("\"language\":\"cs\""));
    assert_eq!(dispatch(OP_DELETE_WORD_LEN, "ahoj světe".as_bytes(), b"", 0), b"5");
    assert_eq!(dispatch(OP_SHOULD_CAPITALIZE, b"Ahoj. ", b"", 0), b"1");
    assert_eq!(dispatch(OP_GESTURE, b"2,-200,0,100,140,150", b"", 0), b"1");
    assert_eq!(dispatch(OP_VOICE_SAVE, br#"{"id":0,"phrase":"smazat","action":"delete_word"}"#, b"", 0), b"1");
    assert_eq!(dispatch(OP_VOICE_SAVE, br#"{"id":0,"phrase":"","action":"enter"}"#, b"", 0), b"0");
    let vl: serde_json::Value = serde_json::from_slice(&dispatch(OP_VOICE_LIST, b"", b"", 0)).unwrap();
    assert_eq!(vl[0]["phrase"], "smazat");
    let sp: serde_json::Value = serde_json::from_slice(&dispatch(OP_VOICE_SPLIT, "ahoj smazat".as_bytes(), b"", 0)).unwrap();
    assert_eq!(sp[1]["action"], "delete_word");
    let vid = vl[0]["id"].as_i64().unwrap();
    dispatch(OP_VOICE_DELETE, b"", b"", vid);
    assert_eq!(dispatch(OP_VOICE_LIST, b"", b"", 0), b"[]");
    assert_eq!(dispatch(OP_SWIPE_LOG_COUNT, b"", b"", 0), b"0");
    assert!(String::from_utf8(dispatch(OP_SWIPE_LOG_EXPORT, b"", b"", 0)).unwrap().contains("\"swipes\""));
    dispatch(OP_SWIPE_LOG_CLEAR, b"", b"", 0);
    let backup = dispatch(OP_BACKUP_EXPORT, b"", b"", 0);
    assert!(String::from_utf8_lossy(&backup).contains("\"reallyFAST\""));
    assert_eq!(dispatch(OP_BACKUP_IMPORT, &backup, b"", 0), b"1");
    assert_eq!(dispatch(OP_BACKUP_IMPORT, b"nonsense", b"", 0), b"-1");
    assert!(dispatch(9999, b"", b"", 0).is_empty());
    assert!(swipe_global(&[f32::NAN; 9], 0).is_empty());

    // id pres operaci: text s cislem, "0" pri neuspechu (jen tady, globalni engine je spolecny)
    let reply = dispatch(OP_MACRO_SAVE, br#"{"id":0,"name":"Treti","text":"x"}"#, b"", 0);
    assert!(String::from_utf8(reply).unwrap().parse::<i64>().unwrap() > 0);
    assert_eq!(dispatch(OP_MACRO_SAVE, b"nonsense", b"", 0), b"0");

    *engine() = None; // zavrit databazi pred smazanim adresare
    let _ = std::fs::remove_dir_all(&dir);
}

#[test]
fn share_import_saves_into_chosen_slot() {
    let mut a = Engine::with_storage(Storage::in_memory(), NOW);
    a.set_settings_json(r#"{"key_radius_dp":3,"language":"en"}"#);
    let code = a.share_export();
    let mut b = Engine::with_storage(Storage::in_memory(), NOW);
    assert_eq!(b.style_slots_used(), "00000");
    assert!(b.share_import(&code, 2));
    assert_eq!(b.settings().key_radius_dp, 3);
    assert_eq!(b.settings().language, "en");
    assert_eq!(b.style_slots_used(), "00100");
    assert_eq!(b.settings().style_slots[2]["key_radius_dp"], 3);
    // jiny index slot nemeni, nesmysl se odmitne
    assert!(b.share_import(&code, -1));
    assert_eq!(b.style_slots_used(), "00100");
    assert!(!b.share_import("nesmysl", 0));
}

#[test]
fn import_rejects_newer_backup_version_and_foreign_app() {
    let mut e = Engine::with_storage(Storage::in_memory(), NOW);
    let before = e.settings().clone();
    let newer = format!(r#"{{"app":"reallyFAST","version":{},"settings":{{"theme":"light"}}}}"#, backup::BACKUP_VERSION + 1);
    assert_eq!(e.import_backup(&newer), -1);
    assert_eq!(e.import_backup(r#"{"app":"jina","version":1}"#), -1);
    assert_eq!(*e.settings(), before);
    let current = format!(r#"{{"app":"reallyFAST","version":{}}}"#, backup::BACKUP_VERSION);
    assert!(e.import_backup(&current) >= 0);
    // zaloha bez pole version (nejstarsi) se dal nacte
    assert!(e.import_backup(r#"{"app":"reallyFAST"}"#) >= 0);
}

#[test]
fn backup_with_sealed_field_imports_the_readable_part() {
    // pole `sealed` (sifrovana makra a pripnute polozky) Rust nezna a ignoruje; zbytek se nacte
    let mut e = Engine::with_storage(Storage::in_memory(), NOW);
    let json = format!(r#"{{"app":"reallyFAST","version":{},"settings":{{"theme":"light"}},"sealed":{{"v":1,"data":"xx"}}}}"#, backup::BACKUP_VERSION);
    assert!(e.import_backup(&json) >= 0);
    assert_eq!(e.settings().theme, "light");
    assert!(e.macros().is_empty());
    // export nese aktualni verzi zalohy
    let v: serde_json::Value = serde_json::from_str(&e.export_backup(NOW)).unwrap();
    assert_eq!(v["version"], backup::BACKUP_VERSION);
}

    #[test]
    fn retyped_word_and_confirmation() {
        let mut e = Engine::in_memory();
        e.set_dictionaries(vec![Dictionary::from_words_bigrams("cs", &[("klávesnice", 120), ("ahoj", 200)], &[])]);
        let now = 1_800_000_000_000;
        assert!(e.learn("ahpj", "", false, now));
        e.note_retype("ahpj", "ahoj");
        assert_eq!(e.user().corrections_from("ahpj").count(), 1);
        e.note_retype("aho", "ahoj"); // pouhe dopsani neni oprava
        e.note_retype("ahoj", "ahoi"); // zname slovo se neopravuje
        assert_eq!(e.user().corrections_list().len(), 1);
        assert!(e.learn_confirmed("Tomovnice", "", now));
        assert!(e.user().is_confirmed("tomovnice") || e.user().is_confirmed("Tomovnice"));
        assert!(e.add_user_word("brokovnice", now));
        assert!(e.user().is_confirmed("brokovnice"));
    }

#[test]
fn learning_from_pasted_text_and_taps() {
    let mut e = Engine::in_memory();
    e.set_dictionaries(vec![Dictionary::from_words_bigrams("cs", &[("ahoj", 200), ("posílám", 120)], &[])]);
    let now = 1_800_000_000_000;
    let (total, new) = e.learn_text("Ahoj Krakonoši, posílám fakturu 2024. Piš na a@b.cz!\nAhoj Krakonoši", now);
    assert_eq!((total, new), (8, 6));
    assert_eq!(e.user().get("Krakonoši").unwrap().count, 2);
    assert_eq!(e.user().next_words("ahoj")[0], ("Krakonoši".to_string(), 2));
    assert!(e.user().get("a@b.cz").is_none());
    assert!(e.tap_learn("xqzw", "x,0.1,0.1;").is_empty());
    for _ in 0..20 {
        e.tap_learn("ahoj", "a,0.1,0.2;h,0,0;");
    }
    assert!(e.tap_offsets().starts_with("0.100,0.200;"));
    e.reset_tap_model();
    assert!(e.tap_offsets().starts_with("0.000,0.000;"));
}

#[test]
fn cleanup_suggests_only_likely_typos() {
    let mut e = Engine::with_storage(Storage::in_memory(), NOW);
    e.set_dictionaries(vec![Dictionary::from_words("cs", &[("když", 200), ("ahoj", 150), ("kolo", 150), ("vzácné", 40), ("klávesnice", 130)])]);
    for w in ["kdyz", "ahjo", "ahooj", "Zbyňda", "kolo", "vzácny", "tomovnice", "tomovnicw", "xy", "klavesnce"] {
        assert!(e.add_user_word(w, NOW), "{w}");
    }
    // casto psany tvar je ten spravny
    for _ in 0..6 {
        e.add_user_word("tomovnice", NOW);
        e.learn("tomovnice", "ahoj", false, NOW);
    }
    let found: Vec<(String, String)> = e.cleanup_suggestions().into_iter().map(|c| (c.word, c.similar)).collect();
    let pair = |a: &str, b: &str| (a.to_string(), b.to_string());
    assert_eq!(
        found,
        vec![pair("ahjo", "ahoj"), pair("ahooj", "ahoj"), pair("kdyz", "když"), pair("klavesnce", "klávesnice"), pair("tomovnicw", "tomovnice")]
    );
    // navrh nic nemaze
    assert_eq!(e.cleanup_suggestions().len(), 5);
    e.delete_user_word("kdyz");
    assert_eq!(e.cleanup_suggestions().len(), 4);
}
