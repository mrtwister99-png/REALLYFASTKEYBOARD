//! Kody operaci a priznaky pro `dispatch`; musi odpovidat RustBridge.kt.
//! Chybejici cisla (26, 53, 54, 64) patrila zrusenym operacim; znovu se nepouzivaji.

pub const OP_INIT: i32 = 1;
pub const OP_LOAD_DICT: i32 = 2;
pub const OP_GET_SETTINGS: i32 = 3;
pub const OP_SET_SETTINGS: i32 = 4;
pub const OP_LAYOUT: i32 = 5;
pub const OP_SUGGEST: i32 = 6;
pub const OP_LEARN: i32 = 7;
pub const OP_USER_WORDS: i32 = 8;
pub const OP_USER_DELETE: i32 = 9;
pub const OP_USER_EXPORT: i32 = 10;
pub const OP_USER_IMPORT: i32 = 11;
pub const OP_USER_CLEAR: i32 = 12;
pub const OP_CLIP_ADD: i32 = 13;
pub const OP_CLIP_LIST: i32 = 14;
pub const OP_CLIP_PIN: i32 = 15;
pub const OP_CLIP_DELETE: i32 = 16;
pub const OP_CLIP_CLEAR: i32 = 17;
pub const OP_EMOJI_CATEGORY: i32 = 18;
pub const OP_EMOJI_SEARCH: i32 = 19;
pub const OP_EMOJI_USED: i32 = 20;
pub const OP_GESTURE: i32 = 21;
pub const OP_DELETE_WORD_LEN: i32 = 22;
pub const OP_WORD_JUMP_LEN: i32 = 23;
pub const OP_SHOULD_CAPITALIZE: i32 = 24;
pub const OP_DOUBLE_SPACE: i32 = 25;
/// Jen v Rustu (Kotlin stav slovniku nedotazuje, spoleha na listenery po nacteni); drzi se pro nastroje a testy.
pub const OP_DICT_READY: i32 = 27;
pub const OP_CYCLE_LANGUAGE: i32 = 28;
pub const OP_SHIFT_TAP: i32 = 29;
pub const OP_LAST_WORD: i32 = 30;
pub const OP_CURSOR_STEPS: i32 = 31;
pub const OP_INFO: i32 = 32;
pub const OP_USER_ADD: i32 = 33;
pub const OP_MACRO_LIST: i32 = 34;
pub const OP_MACRO_SAVE: i32 = 35;
pub const OP_MACRO_DELETE: i32 = 36;
pub const OP_SHORTCUT: i32 = 37;
pub const OP_CORRECTION: i32 = 38;
pub const OP_CALIBRATION_RESET: i32 = 39;
pub const OP_SWIPE_LOG_EXPORT: i32 = 40;
pub const OP_SWIPE_LOG_CLEAR: i32 = 41;
pub const OP_SWIPE_LOG_COUNT: i32 = 42;
pub const OP_BACKUP_EXPORT: i32 = 43;
pub const OP_BACKUP_IMPORT: i32 = 44;
pub const OP_VOICE_LIST: i32 = 45;
pub const OP_VOICE_SAVE: i32 = 46;
pub const OP_VOICE_DELETE: i32 = 47;
pub const OP_VOICE_SPLIT: i32 = 48;
pub const OP_STYLE_SAVE: i32 = 49;
pub const OP_STYLE_LOAD: i32 = 50;
pub const OP_AUTO_ACCENT: i32 = 51;
/// Profily 1-5 ze souboru zalohy (overene), pred obnovou.
pub const OP_BACKUP_SLOTS: i32 = 52;
pub const OP_STYLE_DEFAULT: i32 = 55;
pub const OP_SHARE_EXPORT: i32 = 56;
pub const OP_SHARE_IMPORT: i32 = 57;
pub const OP_SWIPE_LOG_IMPORT: i32 = 58;
pub const OP_SLOTS_USED: i32 = 59;
pub const OP_AUTO_REPLACE: i32 = 60;
pub const OP_CALC: i32 = 61;
pub const OP_VARIANTS: i32 = 62;
pub const OP_SWIPE_CONTEXT: i32 = 63;
/// Klic z hesla zalohy: a = heslo, b = sul, num = pamet v KiB * 256 + pocet pruchodu; odpoved 32 bajtu (nebo nic).
pub const OP_BACKUP_KEY: i32 = 65;
/// Presne obnoveni stavu ze zalohy (vraceni importu): co v ni neni, se smaze.
pub const OP_BACKUP_REPLACE: i32 = 66;
/// Ghost mode: `num` > 0 zapne, 0 vypne (jen v pameti, neuklada se).
pub const OP_GHOST: i32 = 67;
/// Klepnuti napsaneho slova: a = slovo, b = "pismeno,dx,dy;..."; odpoved = nove posuny klaves.
pub const OP_TAP_LEARN: i32 = 68;
/// Posuny klaves pro klepani.
pub const OP_TAP_OFFSETS: i32 = 69;
/// Zapomenuti prizpusobeni klepani.
pub const OP_TAP_RESET: i32 = 70;
/// Uceni z vlozeneho textu (a); odpoved "slov;novych".
pub const OP_LEARN_TEXT: i32 = 71;
/// Osobni slova, ktera vypadaji jako preklepy (JSON); nic nemaze.
pub const OP_USER_CLEANUP: i32 = 72;

/// Priznaky pro swipe / suggest.
pub const FLAG_CAPITALIZE: i64 = 1;
/// Navrhy: misto 3 az 5 slov (podrzeni navrhu v liste ukaze dalsi dva).
pub const FLAG_MORE: i64 = 8;
/// Zkusebni tah z nahledu v nastaveni: nesmi skoncit v zaznamu tahu.
pub const FLAG_PREVIEW: i64 = 2;
/// Uceni: slovo bylo napsano swipem (pouzije se k prizpusobeni swipe).
pub const FLAG_FROM_SWIPE: i64 = 4;
/// `OP_LEARN`: slovo uzivatel vyslovne potvrdil.
pub const FLAG_CONFIRMED: i64 = 16;
/// `OP_CORRECTION`: slovo smazane a napsane znovu (jadro rozhodne, zda je to oprava).
pub const FLAG_RETYPED: i64 = 32;
