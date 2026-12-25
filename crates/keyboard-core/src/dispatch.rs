//! Vstup z mostu (JNI): jeden sdileny `Engine` a rozbocka operaci.

use crate::*;
use std::path::Path;
use std::sync::{Mutex, MutexGuard};


// ---------------------------------------------------------------------------- globalni stav

static ENGINE: Mutex<Option<Engine>> = Mutex::new(None);

pub(crate) fn engine() -> MutexGuard<'static, Option<Engine>> {
    // Otraveny zamek (panika v jinem vlakne) nesmi klavesnici vyradit.
    ENGINE.lock().unwrap_or_else(|e| e.into_inner())
}

/// Index slotu stylu z JNI cisla; mimo rozsah None.
pub(crate) fn style_index(slot: i64) -> Option<usize> {
    usize::try_from(slot).ok().filter(|&i| i < settings::STYLE_SLOTS)
}

fn bool_bytes(b: bool) -> Vec<u8> {
    vec![if b { b'1' } else { b'0' }]
}

fn lines(v: Vec<String>) -> Vec<u8> {
    v.join("\n").into_bytes()
}

fn floats(s: &str) -> Vec<f32> {
    s.split(',').map(|p| p.trim().parse::<f32>().unwrap_or(0.0)).collect()
}

/// Swipe decode nad globalnim enginem (vola JNI). `raw` = trojice x, y, t.
pub fn swipe_global(raw: &[f32], flags: i64) -> Vec<u8> {
    let mut guard = engine();
    match guard.as_mut() {
        Some(e) => {
            let out = e.swipe(raw, flags & FLAG_CAPITALIZE != 0, now_ms());
            if flags & FLAG_PREVIEW != 0 {
                e.discard_swipe_pending();
            }
            lines(out)
        }
        None => Vec::new(),
    }
}

/// Jednotny vstupni bod pro Kotlin. Nikdy nepanikari; neznama operace vraci prazdnou odpoved.
pub fn dispatch(op: i32, a: &[u8], b: &[u8], num: i64) -> Vec<u8> {
    let sa = String::from_utf8_lossy(a);
    let sb = String::from_utf8_lossy(b);
    let now = now_ms();

    if op == OP_INIT {
        let mut guard = engine();
        if guard.is_none() {
            *guard = Some(Engine::open(Path::new(sa.as_ref())));
        }
        return bool_bytes(guard.as_ref().is_some_and(|e| e.settings_existed()));
    }
    if op == OP_LOAD_DICT {
        // Cteni souboru mimo zamek: UI vlakno muze mezitim psat (tap funguje i bez slovniku).
        return match dictionary::load_file(Path::new(sa.as_ref())) {
            Ok(dicts) => {
                if let Some(e) = engine().as_mut() {
                    e.set_dictionaries(dicts);
                    return bool_bytes(true);
                }
                bool_bytes(false)
            }
            Err(_) => bool_bytes(false),
        };
    }
    // Operace bez stavu.
    match op {
        OP_BACKUP_KEY => {
            let memory = u32::try_from(num >> 8).unwrap_or(0);
            return backup::derive_key(a, b, memory, (num & 0xff) as u32).map(|k| k.to_vec()).unwrap_or_default();
        }
        OP_EMOJI_SEARCH => return emoji::search(&sa).join("\n").into_bytes(),
        OP_CALC => return calc::offer_encoded(&sa, num > 0).into_bytes(),
        OP_DELETE_WORD_LEN => return gestures::delete_word_len(&sa).to_string().into_bytes(),
        OP_WORD_JUMP_LEN => return gestures::word_jump_len(&sa, num > 0).to_string().into_bytes(),
        OP_SHOULD_CAPITALIZE => return bool_bytes(gestures::should_capitalize(&sa)),
        OP_DOUBLE_SPACE => return bool_bytes(gestures::double_space_period(&sa)),
        OP_LAST_WORD => return gestures::last_word(&sa).as_bytes().to_vec(),
        OP_LOCATE_WORD => {
            // b = text pred slovem + "\n" + slovo (slovo konec radku neobsahuje).
            let (lead, word) = sb.rsplit_once('\n').unwrap_or(("", &sb));
            let found = gestures::locate_word(&sa, lead, word, usize::try_from(num).ok());
            return found.map_or(-1, |n| n as i64).to_string().into_bytes();
        }
        OP_SHIFT_TAP => {
            let state = sa.trim().parse::<u8>().unwrap_or(0);
            return gestures::shift_tap(state, num).to_string().into_bytes();
        }
        OP_CURSOR_STEPS => {
            let f = floats(&sa);
            let steps = if f.len() >= 2 { gestures::cursor_steps(f[0], f[1]) } else { 0 };
            return steps.to_string().into_bytes();
        }
        _ => {}
    }

    let mut guard = engine();
    let Some(e) = guard.as_mut() else { return Vec::new() };
    match op {
        OP_GET_SETTINGS => e.settings().to_json().into_bytes(),
        OP_SET_SETTINGS => e.set_settings_json(&sa).into_bytes(),
        OP_LAYOUT => {
            let f = floats(&sa);
            if f.len() < 3 {
                return Vec::new();
            }
            // Volitelne dalsich ROW_OFFSET_SLOTS cisel = posuny radku z editoru (misto ulozenych).
            let offs = (f.len() >= 3 + layout::ROW_OFFSET_SLOTS).then(|| &f[3..3 + layout::ROW_OFFSET_SLOTS]);
            e.layout_with_offsets(f[0], f[1], f[2] as u8, num == 0, offs).to_json().into_bytes()
        }
        OP_SUGGEST => {
            let limit = if num & FLAG_MORE != 0 { predict::MAX_SUGGESTIONS + 6 } else { predict::MAX_SUGGESTIONS };
            lines(e.suggest_n(&sa, &sb, num & FLAG_CAPITALIZE != 0, now, limit))
        }
        OP_VARIANTS => lines(e.variants(&sa, now)),
        OP_SWIPE_CONTEXT => {
            e.set_swipe_context(&sa);
            Vec::new()
        }
        OP_LEARN if num & FLAG_CONFIRMED != 0 => bool_bytes(e.learn_confirmed(&sa, &sb, now)),
        OP_LEARN => bool_bytes(e.learn(&sa, &sb, num & FLAG_FROM_SWIPE != 0, now)),
        OP_USER_ADD => bool_bytes(e.add_user_word(&sa, now)),
        OP_MACRO_LIST => serde_json::to_vec(e.macros()).unwrap_or_default(),
        // Odpoved: id ulozeneho makra (nebo "0" pri neuspechu).
        OP_MACRO_SAVE => e.save_macro_id(&sa).to_string().into_bytes(),
        OP_MACRO_DELETE => {
            e.delete_macro(num);
            Vec::new()
        }
        OP_VOICE_LIST => serde_json::to_vec(e.voice_commands()).unwrap_or_default(),
        OP_VOICE_SAVE => bool_bytes(e.save_voice(&sa)),
        OP_VOICE_DELETE => {
            e.delete_voice(num);
            Vec::new()
        }
        OP_VOICE_SPLIT => e.voice_split(&sa).into_bytes(),
        OP_SHORTCUT => e.expand_shortcut(&sa).as_bytes().to_vec(),
        OP_AUTO_ACCENT => e.auto_accent(&sa, now).into_bytes(),
        OP_AUTO_REPLACE => e.auto_replace(&sa, now).into_bytes(),
        OP_CORRECTION => {
            if num & FLAG_RETYPED != 0 {
                e.note_retype(&sa, &sb);
            } else {
                e.note_correction(&sa, &sb);
            }
            Vec::new()
        }
        OP_TAP_LEARN => e.tap_learn(&sa, &sb).into_bytes(),
        OP_TAP_OFFSETS => e.tap_offsets().into_bytes(),
        OP_TAP_RESET => {
            e.reset_tap_model();
            Vec::new()
        }
        OP_LEARN_TEXT => {
            let (total, new) = e.learn_text(&sa, now);
            format!("{total};{new}").into_bytes()
        }
        OP_CALIBRATION_RESET => {
            e.reset_calibration();
            Vec::new()
        }
        OP_SWIPE_LOG_EXPORT => e.export_swipe_log().into_bytes(),
        OP_SWIPE_LOG_CLEAR => {
            e.clear_swipe_log();
            Vec::new()
        }
        OP_SWIPE_LOG_COUNT => e.swipe_log_count().to_string().into_bytes(),
        OP_SLOTS_USED => e.style_slots_used().into_bytes(),
        OP_SWIPE_LOG_IMPORT => e.import_swipe_log(&sa).to_string().into_bytes(),
        OP_BACKUP_EXPORT => e.export_backup(now).into_bytes(),
        OP_BACKUP_IMPORT => e.import_backup(&sa).to_string().into_bytes(),
        OP_BACKUP_REPLACE => e.replace_backup(&sa).to_string().into_bytes(),
        OP_USER_WORDS => serde_json::to_vec(&e.user().list()).unwrap_or_default(),
        OP_USER_DELETE => {
            e.delete_user_word(&sa);
            Vec::new()
        }
        OP_USER_CLEANUP => serde_json::to_vec(&e.cleanup_suggestions()).unwrap_or_default(),
        OP_USER_EXPORT => e.export_user().into_bytes(),
        OP_USER_IMPORT => e.import_user(&sa).to_string().into_bytes(),
        OP_USER_CLEAR => {
            e.clear_user();
            Vec::new()
        }
        OP_CLIP_ADD => bool_bytes(e.clip_add(&sa, now)),
        OP_CLIP_LIST => serde_json::to_vec(&e.clip_list(now)).unwrap_or_default(),
        OP_CLIP_PIN => {
            bool_bytes(e.storage.clip_pin(num, sa.trim() == "1"))
        }
        OP_CLIP_DELETE => {
            e.storage.clip_delete(num);
            Vec::new()
        }
        OP_CLIP_CLEAR => {
            e.storage.clip_clear();
            Vec::new()
        }
        OP_EMOJI_CATEGORY => lines(e.emoji_category(num.max(0) as usize)),
        OP_GHOST => {
            e.set_ghost(num > 0);
            Vec::new()
        }
        OP_EMOJI_USED => {
            e.emoji_used(&sa, now);
            Vec::new()
        }
        OP_GESTURE => {
            let f = floats(&sa);
            if f.len() < 6 {
                return b"0".to_vec();
            }
            gestures::classify(f[0] as u8, f[1], f[2], f[3], f[4], f[5], e.settings()).to_string().into_bytes()
        }
        OP_DICT_READY => bool_bytes(e.dict_ready()),
        OP_CYCLE_LANGUAGE => {
            let mut s = e.settings().clone();
            s.cycle_language();
            e.set_settings(s).to_json().into_bytes()
        }
        OP_STYLE_SAVE => {
            e.save_style(num);
            e.settings().to_json().into_bytes()
        }
        OP_BACKUP_SLOTS => e.backup_slots(&sa).into_bytes(),
        OP_STYLE_LOAD => {
            e.load_style(num);
            e.settings().to_json().into_bytes()
        }
        OP_STYLE_DEFAULT => {
            e.load_default_style(num);
            e.settings().to_json().into_bytes()
        }
        OP_SHARE_EXPORT => e.share_export().into_bytes(),
        OP_SHARE_IMPORT => {
            if e.share_import(&sa, num) {
                e.settings().to_json().into_bytes()
            } else {
                Vec::new()
            }
        }
        OP_INFO => e.info().into_bytes(),
        _ => Vec::new(),
    }
}
