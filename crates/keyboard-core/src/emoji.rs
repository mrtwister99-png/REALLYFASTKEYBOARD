//! Emoji: kategorie a vyhledavani podle nazvu (cesky i anglicky, bez ohledu na diakritiku).

use crate::charmap::fold_str;

#[rustfmt::skip]
mod tables;
use tables::*;

pub const CATEGORY_RECENT: usize = 0;
pub const CATEGORY_NAMES: [&str; 8] = ["Nedávné", "Smajlíci", "Zvířata", "Jídlo", "Aktivity", "Cestování a věci", "Symboly", "Vlajky"];

type Table = &'static [(&'static str, &'static str)];

fn table(category: usize) -> Table {
    match category {
        1 => SMILEYS,
        2 => ANIMALS,
        3 => FOOD,
        4 => ACTIVITIES,
        5 => OBJECTS,
        6 => SYMBOLS,
        7 => FLAGS,
        _ => &[],
    }
}

/// Emoji v kategorii 1..=7 (kategorie 0 "nedavne" je v ulozisti).
pub fn category(category: usize) -> Vec<&'static str> {
    table(category).iter().map(|(e, _)| *e).collect()
}

/// Vyhledavani podle nazvu; vsechna slova dotazu musi byt obsazena v popisu. Napred cele slovo, pak zacatek.
pub fn search(query: &str) -> Vec<&'static str> {
    let q = fold_str(query.trim());
    if q.is_empty() {
        return Vec::new();
    }
    let terms: Vec<&str> = q.split_whitespace().collect();
    let mut exact_hits = Vec::new();
    let mut prefix_hits = Vec::new();
    let mut other_hits = Vec::new();
    for cat in 1..CATEGORY_NAMES.len() {
        for (emoji, names) in table(cat) {
            if terms.iter().all(|t| names.contains(t)) {
                if names.split(' ').any(|n| n == terms[0]) {
                    exact_hits.push(*emoji);
                } else if names.split(' ').any(|n| n.starts_with(terms[0])) {
                    prefix_hits.push(*emoji);
                } else {
                    other_hits.push(*emoji);
                }
            }
        }
    }
    exact_hits.extend(prefix_hits);
    exact_hits.extend(other_hits);
    exact_hits.truncate(40);
    exact_hits
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn categories_are_populated() {
        assert!(category(0).is_empty());
        for c in 1..CATEGORY_NAMES.len() {
            assert!(category(c).len() >= 40, "kategorie {c}");
        }
        assert_eq!(CATEGORY_NAMES.len(), 8);
    }

    #[test]
    fn search_by_czech_and_english_name() {
        assert_eq!(search("pes")[0], "🐶");
        assert_eq!(search("dog")[0], "🐶");
        assert!(search("srdce").contains(&"❤️"));
        assert!(search("Kočka").contains(&"🐱")); // diakritika a velikost pismen nevadi
        assert!(search("zelene srdce").contains(&"💚"));
    }

    /// Kazdy znak je v seznamech jen jednou a nazvy jsou bez diakritiky, jinak by je hledani nenaslo.
    #[test]
    fn tables_are_unique_and_folded() {
        let mut seen = std::collections::HashSet::new();
        for c in 1..CATEGORY_NAMES.len() {
            for (emoji, names) in table(c) {
                assert!(seen.insert(emoji.replace('\u{fe0f}', "")), "dvakrat: {emoji}");
                assert_eq!(fold_str(names), *names, "{emoji}");
            }
        }
        assert!(seen.len() > 1500);
    }

    #[test]
    fn new_emoji_are_found() {
        assert!(search("tygr").contains(&"🐅"));
        assert!(search("nemecko").contains(&"🇩🇪"));
        assert!(search("programatorka").contains(&"👩‍💻"));
        assert_eq!(search("kolo")[0], "🚴");
    }

    #[test]
    fn search_handles_empty_and_unknown() {
        assert!(search("").is_empty());
        assert!(search("   ").is_empty());
        assert!(search("qwxzqwxz").is_empty());
    }
}
