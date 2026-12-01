//! Uplna zaloha do jednoho JSON souboru: nastaveni, osobni slovnik (slova, bigramy, trigramy),
//! opravy, makra, hlasove povely, prizpusobeni swipe a zaznam tahu (swipe_log, stejny tvar radku jako
//! export zaznamu). Nepripnuta schranka a nedavne emoji se zamerne nezalohuji (soukromi), pripnute polozky schranky ano. Vsechna pole maji `#[serde(default)]`, takze starsi / castecne
//! soubory se nactou.

use crate::learning::Export;
use crate::macros::Macro;
use crate::storage::SwipeTrace;
use crate::voice::VoiceCommand;
use serde::{Deserialize, Serialize};

pub const APP_NAME: &str = "reallyFAST";
/// 2 = zaloha muze nest pole `sealed` (sifrovana makra a pripnute polozky; sifruje a rozsifruje Kotlin). Rust pole ignoruje.
pub const BACKUP_VERSION: u32 = 2;
/// Verze souboru se zaznamem tahu (export zaznamu); nezavisla na zalohe.
pub const SWIPE_LOG_VERSION: u32 = 1;

#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
#[serde(default)]
pub struct BackupCorrection {
    pub bad: String,
    pub good: String,
    pub count: u32,
}

/// Prizpusobeni jedne klavesy (index 0 = a ... 25 = z): soucet posunu a pocet vzorku.
#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
#[serde(default)]
pub struct BackupKey {
    pub key: u32,
    pub sx: f32,
    pub sy: f32,
    pub n: u32,
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
#[serde(default)]
pub struct Backup {
    pub app: String,
    pub version: u32,
    /// Cas vytvoreni (ms od epochy).
    pub created: i64,
    /// Nastaveni jako JSON objekt; chybi-li, zustane aktualni nastaveni.
    pub settings: Option<serde_json::Value>,
    pub user: Export,
    pub corrections: Vec<BackupCorrection>,
    pub macros: Vec<Macro>,
    pub voice: Vec<VoiceCommand>,
    pub calibration: Vec<BackupKey>,
    /// Zaznam tahu (radky jako v `SwipeLogFile`).
    pub swipe_log: Vec<SwipeTrace>,
    /// Pripnute polozky schranky (texty); nepripnuta historie se nezalohuje.
    pub pinned_clips: Vec<String>,
}
