//! Uplna zaloha do jednoho JSON souboru: nastaveni, osobni slovnik (slova, bigramy, trigramy),
//! opravy, makra, hlasove povely, prizpusobeni swipe a zaznam tahu (swipe_log, stejny tvar radku jako
//! export zaznamu). Nepripnuta schranka a nedavne emoji se zamerne nezalohuji (soukromi), pripnute polozky schranky ano. Vsechna pole maji `#[serde(default)]`, takze starsi / castecne
//! soubory se nactou.

use crate::learning::Export;
use crate::macros::Macro;
use crate::storage::SwipeTrace;
use crate::voice::VoiceCommand;
use serde::{Deserialize, Serialize};

// Puvodni nazev aplikace zustava: je to znacka souboru, podle ktere se poznaji i starsi zalohy.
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
    /// Prizpusobeni klepani.
    pub tap_calibration: Vec<BackupKey>,
    /// Zaznam tahu (radky jako v `SwipeLogFile`).
    pub swipe_log: Vec<SwipeTrace>,
    /// Pripnute polozky schranky (texty); nepripnuta historie se nezalohuje.
    pub pinned_clips: Vec<String>,
}

/// Meze parametru Argon2id (soubor zalohy je cizi vstup: nesmi si vynutit gigabajty pameti ani minuty prace).
pub const KDF_MIN_KIB: u32 = 8 * 1024;
pub const KDF_MAX_KIB: u32 = 128 * 1024;
pub const KDF_MAX_PASSES: u32 = 10;
pub const KDF_KEY_BYTES: usize = 32;

/// Klic pro zasifrovani zalohy z hesla (Argon2id, 1 vlakno). `None` pri parametrech mimo meze nebo kratke soli.
/// Nepotrebuje stav jadra, takze neblokuje psani.
pub fn derive_key(password: &[u8], salt: &[u8], memory_kib: u32, passes: u32) -> Option<[u8; KDF_KEY_BYTES]> {
    if password.is_empty() || !(KDF_MIN_KIB..=KDF_MAX_KIB).contains(&memory_kib) || !(1..=KDF_MAX_PASSES).contains(&passes) {
        return None;
    }
    let params = argon2::Params::new(memory_kib, passes, 1, Some(KDF_KEY_BYTES)).ok()?;
    let argon = argon2::Argon2::new(argon2::Algorithm::Argon2id, argon2::Version::V0x13, params);
    let mut out = [0u8; KDF_KEY_BYTES];
    argon.hash_password_into(password, salt, &mut out).ok()?;
    Some(out)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn key_depends_on_password_salt_and_parameters() {
        let a = derive_key(b"dlouhe heslo", b"sul-sul-sul-sul!", KDF_MIN_KIB, 1).unwrap();
        assert_eq!(a, derive_key(b"dlouhe heslo", b"sul-sul-sul-sul!", KDF_MIN_KIB, 1).unwrap());
        assert_ne!(a, derive_key(b"jine heslo123", b"sul-sul-sul-sul!", KDF_MIN_KIB, 1).unwrap());
        assert_ne!(a, derive_key(b"dlouhe heslo", b"jina-sul-jina-s!", KDF_MIN_KIB, 1).unwrap());
        assert_ne!(a, derive_key(b"dlouhe heslo", b"sul-sul-sul-sul!", KDF_MIN_KIB, 2).unwrap());
    }

    #[test]
    fn hostile_parameters_are_refused() {
        let salt = b"sul-sul-sul-sul!";
        assert!(derive_key(b"x", salt, KDF_MAX_KIB + 1, 1).is_none());
        assert!(derive_key(b"x", salt, 1024, 1).is_none());
        assert!(derive_key(b"x", salt, KDF_MIN_KIB, 0).is_none());
        assert!(derive_key(b"x", salt, KDF_MIN_KIB, KDF_MAX_PASSES + 1).is_none());
        assert!(derive_key(b"", salt, KDF_MIN_KIB, 1).is_none());
        assert!(derive_key(b"x", b"abc", KDF_MIN_KIB, 1).is_none());
    }
}
