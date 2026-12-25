//! Navrhy na procisteni osobniho slovniku: ulozena slova, ktera vypadaji jako preklepy.
//! Nic se tu nemaze, vyber je vzdy na uzivateli.

use super::*;
use std::collections::HashMap;

/// Nejvyse tolik navrhu najednou.
const MAX_CLEANUP: usize = 200;
/// Casto pouzivane slovo je zamer, i kdyz ho slovnik nezna.
const DELIBERATE_USES: u32 = 8;
/// Nejkratsi slovo, u ktereho se hleda preklep o jedno pismeno (kratsi se podobaji cemukoli).
const MIN_TYPO_LEN: usize = 4;
/// Nejkratsi slovo, u ktereho se hleda preklep i pres chybejici diakritiku.
const MIN_BLIND_LEN: usize = 7;
/// Nejnizsi frekvence slovnikoveho slova (zipf * 32), ktere muze byt tim spravnym tvarem.
const MIN_TARGET_FREQ: u8 = 96;

#[derive(serde::Serialize)]
pub struct Cleanup {
    pub word: String,
    /// Slovo, misto ktereho nejspis vzniklo.
    pub similar: String,
    pub count: u32,
}

impl Engine {
    /// Neznama a malo pouzivana osobni slova, ke kterym existuje velmi podobne zname slovo:
    /// lisi se jen diakritikou, nebo jednim pismenem (chybi, prebyva, jine, prohozene).
    pub fn cleanup_suggestions(&self) -> Vec<Cleanup> {
        // Zname jsou vsechny nactene jazyky, ne jen prave zapnuty.
        let known = |enc: &[u8]| self.dicts.iter().any(|d| d.lookup(enc).is_some());
        // Osobni slova podle zakodovaneho tvaru; z tvaru lisicich se velikosti pismen plati ten castejsi.
        let mut mine: HashMap<&[u8], (&String, u32)> = HashMap::new();
        for (w, u, e) in self.user.iter_enc() {
            let slot = mine.entry(e).or_insert((w, u.count));
            if u.count > slot.1 {
                *slot = (w, u.count);
            }
        }
        let mut out = Vec::new();
        for (word, u, enc) in self.user.iter_enc() {
            if enc.len() < 3 || u.count >= DELIBERATE_USES || known(enc) {
                continue;
            }
            let similar = self
                .accented_form(enc)
                .or_else(|| (enc.len() >= MIN_TYPO_LEN).then(|| self.one_letter_off(enc, u.count, &mine)).flatten());
            if let Some(similar) = similar {
                out.push(Cleanup { word: word.clone(), similar, count: u.count });
            }
        }
        out.sort_by(|a, b| a.count.cmp(&b.count).then(a.word.cmp(&b.word)));
        out.truncate(MAX_CLEANUP);
        out
    }

    /// Slovnikove slovo, ktere se lisi jen diakritikou ("kdyz" -> "kdyz" s hackem).
    fn accented_form(&self, enc: &[u8]) -> Option<String> {
        let folded = charmap::fold_bytes(enc);
        let mut best: Option<(u8, String)> = None;
        for d in &self.dicts {
            // Vsechny kombinace diakritiky se prochazi po trie, takze staci platne predpony.
            let mut paths: Vec<Vec<u8>> = vec![Vec::new()];
            for &b in &folded {
                paths = paths
                    .iter()
                    .flat_map(|p| charmap::variants(b).map(move |v| [p.as_slice(), &[v]].concat()))
                    .filter(|p| d.walk(p).is_some())
                    .collect();
            }
            for p in paths {
                if let Some(e) = d.lookup(&p) {
                    if p != enc && e.freq >= MIN_TARGET_FREQ && best.as_ref().is_none_or(|b| e.freq > b.0) {
                        best = Some((e.freq, d.render(&p)));
                    }
                }
            }
        }
        best.map(|b| b.1)
    }

    /// Zname slovo vzdalene o jednu upravu: prednost ma casto psane osobni, pak nejcastejsi slovnikove.
    fn one_letter_off(&self, enc: &[u8], count: u32, mine: &HashMap<&[u8], (&String, u32)>) -> Option<String> {
        let edits = one_edit(enc);
        let own = edits
            .iter()
            .filter_map(|e| mine.get(e.as_slice()))
            .filter(|(_, c)| *c >= 3 && *c >= count.saturating_mul(3))
            .max_by(|a, b| a.1.cmp(&b.1).then(b.0.cmp(a.0)));
        if let Some((w, _)) = own {
            return Some((*w).clone());
        }
        let mut best: Option<(u8, String)> = None;
        for e in &edits {
            for d in &self.dicts {
                if let Some(entry) = d.lookup(e) {
                    if entry.freq >= MIN_TARGET_FREQ && best.as_ref().is_none_or(|b| entry.freq > b.0) {
                        best = Some((entry.freq, d.render(e)));
                    }
                }
            }
        }
        best.map(|b| b.1).or_else(|| self.typo_without_accents(enc))
    }

    /// Preklep a k tomu chybejici diakritika ("klavesnce" -> klavesnice s carkou). Jen u delsich slov, u kratkych by hadal.
    fn typo_without_accents(&self, enc: &[u8]) -> Option<String> {
        if enc.len() < MIN_BLIND_LEN {
            return None;
        }
        one_edit(&charmap::fold_bytes(enc))
            .iter()
            // `swipe_fst` zna slova bez diakritiky, takze se plne hleda jen u tvaru, ktere existuji.
            .filter(|e| e.iter().all(u8::is_ascii) && self.dicts.iter().any(|d| d.swipe_fst().get(e).is_some()))
            .find_map(|e| self.accented_form(e))
    }
}

/// Vsechny tvary o jednu upravu od `w`: vypusteni, prohozeni sousednich, zamena a vlozeni pismene.
fn one_edit(w: &[u8]) -> Vec<Vec<u8>> {
    let letters: Vec<u8> = (b'a'..=b'z').flat_map(charmap::variants).collect();
    let mut out = Vec::new();
    for i in 0..=w.len() {
        let (head, tail) = w.split_at(i);
        for &c in &letters {
            out.push([head, &[c], tail].concat());
            if !tail.is_empty() && tail[0] != c {
                out.push([head, &[c], &tail[1..]].concat());
            }
        }
        if !tail.is_empty() {
            out.push([head, &tail[1..]].concat());
        }
        if tail.len() >= 2 && tail[0] != tail[1] {
            out.push([head, &[tail[1], tail[0]], &tail[2..]].concat());
        }
    }
    out
}
