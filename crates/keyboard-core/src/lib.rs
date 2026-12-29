//! Tomovnice, keyboard-core: veskera logika klavesnice (rozlozeni, swipe decoder, slovnik,
//! predikce, autocorrect, uceni, nastaveni, gesta, schranka, emoji).
//! Kotlin je jen tenka slupka (InputMethodService, vykresleni, haptika) a vola `dispatch` pres JNI.
//!
//! Zadna sit, zadna telemetrie. `unsafe` je pouze v modulu `jni` (hranice JNI).

pub mod backup;
mod looks;
pub mod calc;
pub mod charmap;
pub mod clipboard;
pub mod dictionary;
pub mod emoji;
pub mod gestures;
mod jni;
pub mod layout;
pub mod learning;
pub mod macros;
pub mod predict;
pub mod settings;
pub mod storage;
pub mod swipe;
pub mod tap;
pub mod voice;
mod dispatch;
mod engine;
mod ops;

pub use dispatch::{dispatch, swipe_global};
pub use engine::Engine;
pub use ops::*;
use std::time::{SystemTime, UNIX_EPOCH};

pub fn now_ms() -> i64 {
    SystemTime::now().duration_since(UNIX_EPOCH).map(|d| d.as_millis() as i64).unwrap_or(0)
}

#[cfg(test)]
mod tests;
