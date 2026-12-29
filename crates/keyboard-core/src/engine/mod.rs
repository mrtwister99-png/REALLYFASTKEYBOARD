//! Stav klavesnice (`Engine`): zalozeni, slovniky a rozlozeni. Dalsi oblasti jsou v souborech vedle.

use crate::dictionary::Dictionary;
use crate::layout::{KeyGeom, Layout, MODE_LETTERS};
use crate::learning::UserDict;
use crate::settings::Settings;
use crate::storage::Storage;
use crate::swipe::SwipeDecoder;
use crate::*;
use std::path::Path;

mod words;
mod cleanup;
mod swipe_log;
mod content;
mod backups;
mod looks_api;

/// Posledni dekodovany swipe cekajici na vysledek (potvrzeni / vyber alternativy / smazani).
pub(crate) struct PendingSwipe {
    raw: Vec<f32>,
    geom: KeyGeom,
    first: String,
}

pub struct Engine {
    pub(crate) storage: Storage,
    settings: Settings,
    settings_existed: bool,
    dicts: Vec<Dictionary>,
    user: UserDict,
    decoder: SwipeDecoder,
    geom: Option<KeyGeom>,
    macros: Vec<macros::Macro>,
    voice: Vec<voice::VoiceCommand>,
    pub(crate) calibration: swipe::Calibration,
    pub(crate) taps: tap::TapModel,
    swipe_pending: Option<PendingSwipe>,
    /// Text pred kurzorem pro pristi tah (kontext dvou slov); tahem se spotrebuje.
    swipe_before: String,
    /// Ghost mode: z psani se nic nezaznamenava (uceni, zaznam tahu, historie schranky, nedavna emoji).
    ghost: bool,
}

fn active<'a>(dicts: &'a [Dictionary], s: &Settings) -> Vec<&'a Dictionary> {
    dicts.iter().filter(|d| s.uses_lang(&d.lang)).collect()
}

impl Engine {
    pub fn with_storage(storage: Storage, now: i64) -> Engine {
        let (settings, existed) = storage.load_settings();
        if !existed {
            // Prvni spusteni: vytvorit vychozi nastaveni.
            let _ = storage.save_settings(&settings);
        }
        let mut user = storage.load_user();
        storage.delete_words(&user.forget_stale(now));
        storage.clip_expire(now, settings.clipboard_ttl_minutes);
        let macros = storage.macro_list();
        let voice = storage.voice_list();
        let calibration = storage.load_calibration();
        let taps = storage.load_tap_model();
        Engine {
            macros,
            voice,
            calibration,
            taps,
            storage,
            settings,
            settings_existed: existed,
            dicts: Vec::new(),
            user,
            decoder: SwipeDecoder::new(),
            geom: None,
            swipe_pending: None,
            swipe_before: String::new(),
            ghost: false,
        }
    }

    /// Zapne / vypne ghost mode; rozdelany zaznam tahu se v obou smerech zahodi.
    pub fn set_ghost(&mut self, on: bool) {
        self.ghost = on;
        self.swipe_pending = None;
    }

    pub fn open(dir: &Path) -> Engine {
        Engine::with_storage(Storage::open(dir), now_ms())
    }

    pub fn in_memory() -> Engine {
        Engine::with_storage(Storage::in_memory(), now_ms())
    }

    pub fn settings(&self) -> &Settings {
        &self.settings
    }

    pub fn settings_existed(&self) -> bool {
        self.settings_existed
    }

    pub fn set_dictionaries(&mut self, dicts: Vec<Dictionary>) {
        self.dicts = dicts;
    }

    pub fn dict_ready(&self) -> bool {
        !self.dicts.is_empty()
    }

    pub fn user(&self) -> &UserDict {
        &self.user
    }

    /// Spocita rozlozeni pro danou plochu. S `remember` si rozlozeni pismen zapamatuje
    /// pro swipe decoder (nahled v nastaveni vola s `remember = false`).
    pub fn layout(&mut self, width: f32, height: f32, mode: u8, remember: bool) -> Layout {
        self.layout_with_offsets(width, height, mode, remember, None)
    }

    /// Jako `layout`, ale s vlastnimi posuny radku (nahled upravy radku v nastaveni) misto ulozenych.
    pub fn layout_with_offsets(&mut self, width: f32, height: f32, mode: u8, remember: bool, offsets: Option<&[f32]>) -> Layout {
        let mut l = Layout::build_with(
            width,
            height,
            self.settings.is_qwertz(),
            mode,
            self.settings.show_number_row,
            self.settings.language_label(),
            layout::BottomKeys {
                macros: layout::KeyPlace::parse(&self.settings.macro_key),
                swap_mode_enter: self.settings.swap_mode_enter,
                swap_shift_delete: self.settings.swap_shift_delete,
            },
        );
        // Premapovani pred zapamatovanim geometrie, aby swipe sel podle noveho rozlozeni.
        l.apply_key_map(&self.settings.key_map);
        l.apply_key_alts(&self.settings.key_alts);
        let squeeze = layout::row_squeeze(self.settings.key_height_dp, self.settings.row_gap_dp);
        l.apply_row_offsets_locked(offsets.unwrap_or(&self.settings.row_offsets), &self.settings.row_locks, squeeze);
        if remember && mode == MODE_LETTERS {
            self.geom = Some(l.geom());
        }
        l
    }

    /// Stav jadra jako JSON; text pro obrazovku sklada Kotlin podle jazyka.
    pub fn info(&self) -> String {
        let dicts: Vec<serde_json::Value> =
            self.dicts.iter().map(|d| serde_json::json!({ "lang": d.lang, "words": d.len() })).collect();
        serde_json::json!({
            "version": env!("CARGO_PKG_VERSION"),
            "dicts": dicts,
            "user_words": self.user.len(),
            "db": self.storage.has_db(),
            "db_reset": self.storage.was_reset(),
        })
        .to_string()
    }
}
