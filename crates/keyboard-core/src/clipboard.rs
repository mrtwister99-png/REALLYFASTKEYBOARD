//! Historie schranky: pravidla (limit, expirace, detekce hesel). Data jsou v SQLite (storage.rs).

use serde::Serialize;

/// Nepripnutych polozek historie.
pub const MAX_ITEMS: usize = 100;
/// Pripnutych polozek (zustavaji, dokud je uzivatel neodepne; jdou do zalohy).
pub const MAX_PINNED: usize = 100;
pub const MAX_TEXT_CHARS: usize = 4000;

#[derive(Debug, Clone, PartialEq, Serialize)]
pub struct ClipItem {
    pub id: i64,
    pub text: String,
    pub created: i64,
    pub pinned: bool,
}

/// Heuristika: vypada text jako heslo nebo jednorazovy kod? Takovy text se neuklada.
/// - jedno "slovo" bez mezer, 8-64 znaku, alespon 3 ze 4 trid znaku (mala, velka, cislice, symboly)
/// - nebo ciste ciselny kod o 5-8 cislicich (OTP)
///
/// URL (i bez "https://") a e-maily se za heslo nepovazuji.
pub fn looks_like_password(text: &str) -> bool {
    let t = text.trim();
    let n = t.chars().count();
    if n == 0 || t.chars().any(char::is_whitespace) {
        return false;
    }
    if (5..=8).contains(&n) && t.chars().all(|c| c.is_ascii_digit()) {
        return true;
    }
    if !(8..=64).contains(&n) {
        return false;
    }
    let lower = t.to_lowercase();
    if lower.contains("://") || lower.starts_with("www.") || is_bare_link(t) {
        return false;
    }
    if let Some((user, domain)) = t.split_once('@') {
        if !user.is_empty() && domain.contains('.') && !domain.contains('@') {
            return false;
        }
    }
    let classes = [
        t.chars().any(|c| c.is_lowercase()),
        t.chars().any(|c| c.is_uppercase()),
        t.chars().any(|c| c.is_ascii_digit()),
        t.chars().any(|c| !c.is_alphanumeric()),
    ];
    classes.iter().filter(|&&c| c).count() >= 3
}

/// Odkaz bez "https://": domena se znamou koncovkou malymi pismeny, volitelne s cestou (youtu.be/AbC123).
fn is_bare_link(t: &str) -> bool {
    const ENDINGS: [&str; 18] = ["cz", "sk", "com", "net", "org", "eu", "io", "info", "de", "uk", "app", "dev", "me", "tv", "be", "ly", "gl", "co"];
    let host = t.split(['/', '?', '#']).next().unwrap_or("");
    let Some((name, ending)) = host.rsplit_once('.') else { return false };
    !name.is_empty() && ENDINGS.contains(&ending) && name.chars().all(|c| c.is_ascii_alphanumeric() || c == '-' || c == '.')
}

/// Smi se text ulozit do historie?
pub fn is_storable(text: &str) -> bool {
    !text.trim().is_empty() && text.chars().count() <= MAX_TEXT_CHARS && !looks_like_password(text)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn detects_passwords_and_otp() {
        assert!(looks_like_password("Tr0ub4dor&3"));
        assert!(looks_like_password("xK9#mP2$vL"));
        assert!(looks_like_password("Heslo12345"));
        assert!(looks_like_password("482913"));
    }

    #[test]
    fn normal_text_is_not_password() {
        assert!(!looks_like_password("Ahoj, jak se máš?"));
        assert!(!looks_like_password("dobrýden"));
        assert!(!looks_like_password("https://example.com/Path?x=1"));
        assert!(!looks_like_password("Jan.Novak2@example.com"));
        assert!(!looks_like_password("2025"));
        assert!(!looks_like_password("123456789012"));
        // odkazy bez https:// se ukladaji
        assert!(!looks_like_password("youtu.be/dQw4w9WgXcQ"));
        assert!(!looks_like_password("youtube.com/watch?v=dQw4w9WgXcQ"));
        assert!(!looks_like_password("Mapy.cz/s/Abc12"));
        assert!(looks_like_password("Heslo.Silne1"));
    }

    #[test]
    fn storable_rules() {
        assert!(is_storable("nějaký text"));
        assert!(!is_storable("   "));
        assert!(!is_storable("Tr0ub4dor&3"));
        assert!(!is_storable(&"x".repeat(MAX_TEXT_CHARS + 1)));
    }
}
