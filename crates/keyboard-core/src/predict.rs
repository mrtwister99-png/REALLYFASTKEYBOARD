//! Navrhy pri psani: doplnovani slova, varianty s diakritikou, autocorrect (edit distance <= 2)
//! a predikce dalsiho slova (bigramy vestaveneho slovniku + osobni bigramy).
//!
//! Opravy se nabizeji v liste navrhu; samo prepisuje jen `auto_replace` (zapnute nastavenim).

use crate::charmap::{self, fold_byte, variants, APOSTROPHE};
use crate::dictionary::{Dictionary, Entry, PREFIX_TABLE_LEN};
use crate::learning::UserDict;
use fst::raw::{Fst, Node};
use std::collections::HashMap;

pub const MAX_SUGGESTIONS: usize = 3;
pub const MAX_EDIT_DISTANCE: u8 = 2;
/// Strop poctu navstivenych uzlu trie na jedno hledani (drzi predikci hluboko pod 50 ms).
const NODE_BUDGET: u32 = 60_000;
const COLLECT_TOP: usize = 12;

pub struct Context<'a> {
    pub dicts: &'a [&'a Dictionary],
    pub user: &'a UserDict,
    pub now: i64,
    pub autocorrect: bool,
    pub predictions: bool,
    /// Rozlozeni pismen (kvuli sousednim klavesam u preklepu).
    pub qwertz: bool,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Found {
    pub enc: Vec<u8>,
    pub entry: Entry,
    /// Pocet rozdilu oproti napsanemu textu (diakritika / editacni vzdalenost).
    pub dist: u8,
}

/// Smi `word_byte` stat na miste napsaneho `typed_byte`?
/// Pismeno bez diakritiky odpovida vsem svym variantam, pismeno s diakritikou jen sobe.
#[inline]
fn compatible(typed_byte: u8, word_byte: u8) -> bool {
    typed_byte == word_byte || (typed_byte < 0x80 && fold_byte(word_byte) == typed_byte)
}

fn keep_top(out: &mut Vec<Found>, f: Found, limit: usize) {
    if out.len() < limit {
        out.push(f);
    } else if let Some(min) = out.iter_mut().min_by_key(|x| x.entry.freq) {
        if f.entry.freq > min.entry.freq {
            *min = f;
        }
    }
}

// ---------------------------------------------------------------- varianty s diakritikou

#[allow(clippy::too_many_arguments)]
fn variants_rec(fst: &Fst<Vec<u8>>, node: Node<'_>, typed: &[u8], pos: usize, out_sum: u64, dist: u8, buf: &mut Vec<u8>, res: &mut Vec<Found>) {
    if pos == typed.len() {
        if node.is_final() {
            let value = out_sum + node.final_output().value();
            res.push(Found { enc: buf.clone(), entry: Entry::from_value(value), dist });
        }
        return;
    }
    let t = typed[pos];
    // Vynechany apostrof ("dont" -> "don't").
    if t != APOSTROPHE && pos > 0 {
        if let Some(i) = node.find_input(APOSTROPHE) {
            let tr = node.transition(i);
            buf.push(APOSTROPHE);
            variants_rec(fst, fst.node(tr.addr), typed, pos, out_sum + tr.out.value(), dist + 1, buf, res);
            buf.pop();
        }
    }
    let try_byte = |b: u8, buf: &mut Vec<u8>, res: &mut Vec<Found>| {
        if let Some(i) = node.find_input(b) {
            let tr = node.transition(i);
            buf.push(b);
            let d = dist + (b != t) as u8;
            variants_rec(fst, fst.node(tr.addr), typed, pos + 1, out_sum + tr.out.value(), d, buf, res);
            buf.pop();
        }
    };
    if t < 0x80 {
        for v in variants(t) {
            try_byte(v, buf, res);
        }
    } else {
        try_byte(t, buf, res);
    }
}

/// Slova, ktera se od napsaneho textu lisi jen diakritikou (vcetne presne shody, dist = 0).
pub fn accent_variants(dict: &Dictionary, typed: &[u8]) -> Vec<Found> {
    let mut res = Vec::new();
    let mut buf = Vec::with_capacity(typed.len() + 2);
    let fst = dict.fst();
    variants_rec(fst, fst.root(), typed, 0, 0, 0, &mut buf, &mut res);
    res
}

// ---------------------------------------------------------------- doplnovani

fn subtree(fst: &Fst<Vec<u8>>, node: Node<'_>, out_sum: u64, buf: &mut Vec<u8>, budget: &mut u32, res: &mut Vec<Found>, limit: usize) {
    if *budget == 0 {
        return;
    }
    *budget -= 1;
    if node.is_final() {
        let value = out_sum + node.final_output().value();
        keep_top(res, Found { enc: buf.clone(), entry: Entry::from_value(value), dist: 0 }, limit);
    }
    if buf.len() >= charmap::MAX_WORD {
        return;
    }
    for tr in node.transitions() {
        buf.push(tr.inp);
        subtree(fst, fst.node(tr.addr), out_sum + tr.out.value(), buf, budget, res, limit);
        buf.pop();
    }
}

#[allow(clippy::too_many_arguments)]
fn prefix_rec(fst: &Fst<Vec<u8>>, node: Node<'_>, typed: &[u8], pos: usize, out_sum: u64, buf: &mut Vec<u8>, budget: &mut u32, res: &mut Vec<Found>, limit: usize) {
    if pos == typed.len() {
        subtree(fst, node, out_sum, buf, budget, res, limit);
        return;
    }
    let t = typed[pos];
    for tr in node.transitions() {
        if compatible(t, tr.inp) {
            buf.push(tr.inp);
            prefix_rec(fst, fst.node(tr.addr), typed, pos + 1, out_sum + tr.out.value(), buf, budget, res, limit);
            buf.pop();
        }
    }
}

/// Nejcastejsi slova zacinajici napsanou predponou (diakritika se doplni sama).
pub fn completions(dict: &Dictionary, typed: &[u8], limit: usize) -> Vec<Found> {
    let mut res = Vec::new();
    if typed.len() <= PREFIX_TABLE_LEN {
        // Kratke predpony: predpocitana tabulka (podstrom by byl obrovsky).
        let folded = charmap::fold_bytes(typed);
        for enc in dict.top_for_prefix(&folded) {
            if enc.len() >= typed.len() && typed.iter().zip(&enc).all(|(&t, &w)| compatible(t, w)) {
                if let Some(entry) = dict.lookup(&enc) {
                    res.push(Found { enc, entry, dist: 0 });
                }
            }
        }
        res.truncate(limit);
        return res;
    }
    let fst = dict.fst();
    let mut buf = Vec::with_capacity(charmap::MAX_WORD + 1);
    let mut budget = NODE_BUDGET;
    prefix_rec(fst, fst.root(), typed, 0, 0, &mut buf, &mut budget, &mut res, limit);
    res.sort_by(|a, b| b.entry.freq.cmp(&a.entry.freq).then(a.enc.len().cmp(&b.enc.len())));
    res
}

// ---------------------------------------------------------------- fuzzy (edit distance)

struct Fuzzy<'a> {
    fst: &'a Fst<Vec<u8>>,
    typed: &'a [u8],
    max: u8,
    /// Radky DP matice, jeden na hloubku rekurze (zadne alokace behem hledani).
    rows: Vec<u8>,
    width: usize,
    budget: u32,
    buf: Vec<u8>,
    res: Vec<Found>,
}

impl Fuzzy<'_> {
    fn go(&mut self, node: Node<'_>, depth: usize, out_sum: u64) {
        if self.budget == 0 || depth >= self.typed.len() + self.max as usize {
            return;
        }
        self.budget -= 1;
        let w = self.width;
        for tr in node.transitions() {
            // Prvni pismeno musi sedet (az na diakritiku) - zasadne to zmensuje prohledavany prostor.
            if depth == 0 && fold_byte(tr.inp) != fold_byte(self.typed[0]) {
                continue;
            }
            let (prev_rows, cur_rows) = self.rows.split_at_mut((depth + 1) * w);
            let prev = &prev_rows[depth * w..];
            let cur = &mut cur_rows[..w];
            cur[0] = prev[0].saturating_add(1);
            let mut min = cur[0];
            for j in 1..w {
                let sub = (fold_byte(self.typed[j - 1]) != fold_byte(tr.inp)) as u8;
                let mut v = (prev[j - 1] + sub).min(prev[j].saturating_add(1)).min(cur[j - 1].saturating_add(1));
                // Prohozena sousedni pismena ("ahjo") jsou jedna chyba.
                if j >= 2 && depth >= 1 {
                    let last = fold_byte(self.buf[depth - 1]);
                    if fold_byte(self.typed[j - 1]) == last && fold_byte(self.typed[j - 2]) == fold_byte(tr.inp) {
                        v = v.min(prev_rows[(depth - 1) * w + j - 2].saturating_add(1));
                    }
                }
                cur[j] = v;
                min = min.min(v);
            }
            if min > self.max {
                continue;
            }
            let d = cur[w - 1];
            let child = self.fst.node(tr.addr);
            let sum = out_sum + tr.out.value();
            self.buf.push(tr.inp);
            if d <= self.max && child.is_final() {
                let value = sum + child.final_output().value();
                let f = Found { enc: self.buf.clone(), entry: Entry::from_value(value), dist: d };
                // Nejdriv mensi vzdalenost, pak frekvence.
                if self.res.len() < 4 * COLLECT_TOP {
                    self.res.push(f);
                } else if let Some(worst) = self.res.iter_mut().max_by_key(|x| (x.dist, 255 - x.entry.freq)) {
                    if (f.dist, 255 - f.entry.freq) < (worst.dist, 255 - worst.entry.freq) {
                        *worst = f;
                    }
                }
            }
            self.go(child, depth + 1, sum);
            self.buf.pop();
        }
    }
}

/// Slova s editacni vzdalenosti <= `max_dist` od napsaneho textu (rozdil v diakritice se nepocita).
pub fn fuzzy(dict: &Dictionary, typed: &[u8], max_dist: u8) -> Vec<Found> {
    if typed.is_empty() || typed.len() > charmap::MAX_WORD {
        return Vec::new();
    }
    let width = typed.len() + 1;
    let depth_max = typed.len() + max_dist as usize + 1;
    let mut f = Fuzzy {
        fst: dict.fst(),
        typed,
        max: max_dist,
        rows: vec![0u8; width * (depth_max + 1)],
        width,
        budget: NODE_BUDGET,
        buf: Vec::with_capacity(depth_max),
        res: Vec::new(),
    };
    for j in 0..width {
        f.rows[j] = j as u8;
    }
    let root = f.fst.root();
    f.go(root, 0, 0);
    f.res.sort_by(|a, b| a.dist.cmp(&b.dist).then(b.entry.freq.cmp(&a.entry.freq)));
    f.res
}

// ---------------------------------------------------------------- vaha preklepu

/// Sousedi dve pismena (bez diakritiky) na klavesnici?
fn adjacent(a: u8, b: u8, qwertz: bool) -> bool {
    let rows: [&[u8]; 3] = if qwertz { [b"qwertzuiop", b"asdfghjkl", b"yxcvbnm"] } else { [b"qwertyuiop", b"asdfghjkl", b"zxcvbnm"] };
    let pos = |c: u8| {
        rows.iter().enumerate().find_map(|(r, row)| row.iter().position(|&k| k == c).map(|i| (r, i as f32 + [0.0, 0.5, 1.5][r])))
    };
    match (pos(a), pos(b)) {
        (Some((ra, xa)), Some((rb, xb))) => a != b && ra.abs_diff(rb) <= 1 && (xa - xb).abs() <= 1.0,
        _ => false,
    }
}

/// Jak pravdepodobny je preklep `typed` misto `word`: prohozeni a sousedni klavesa vic, vzdalena klavesa min.
fn typo_weight(typed: &[u8], word: &[u8], qwertz: bool) -> f32 {
    let (a, b) = (charmap::fold_bytes(typed), charmap::fold_bytes(word));
    if a.len() != b.len() {
        return 1.0;
    }
    let diff: Vec<usize> = (0..a.len()).filter(|&i| a[i] != b[i]).collect();
    match diff[..] {
        [i] if adjacent(a[i], b[i], qwertz) => 1.3,
        [_] => 0.8,
        [i, j] if j == i + 1 && a[i] == b[j] && a[j] == b[i] => 1.3,
        _ => 1.0,
    }
}

/// Zname slovo: je ve vestavenem slovniku, nebo v osobnim uz potvrzene.
fn trusted(ctx: &Context, word: &str, enc: &[u8]) -> bool {
    ctx.user.is_confirmed(word) || ctx.dicts.iter().any(|d| d.lookup(enc).is_some())
}

/// Osobni slovo, ktere se smi samo nabizet (nepotvrzene nezname slovo ne).
fn offerable(ctx: &Context, word: &str) -> bool {
    ctx.user.get(word).is_none() || charmap::encode_word(word).is_some_and(|e| trusted(ctx, word, &e))
}

/// Kolik vyberu stejne nahrady staci, aby se priste provedla sama.
const AUTO_CHOSEN: u32 = 3;

/// Slovo, kterym uzivatel napsany text uz nekolikrat nahradil.
pub fn chosen_correction(ctx: &Context, typed: &str) -> Option<String> {
    if is_known(ctx, typed) || ctx.user.rejections(typed) > 0 || ctx.user.rejections(&typed.to_lowercase()) > 0 {
        return None;
    }
    let lower = typed.to_lowercase();
    ctx.user
        .corrections_from(&lower)
        .chain(ctx.user.corrections_from(typed))
        .filter(|(g, c)| *c >= AUTO_CHOSEN && g.to_lowercase() != lower)
        .max_by_key(|(_, c)| *c)
        .map(|(g, _)| apply_case(g.to_string(), typed))
}

// ---------------------------------------------------------------- skladani navrhu

fn quality(freq: u8, personal: f32) -> f32 {
    // Stejny pomer vah jako u swipe: jazyk 0.25, osobni frekvence 0.15.
    (0.25 * (freq as f32 / 255.0) + 0.15 * personal) / 0.40
}

/// Sber kandidatu na navrhy: slovo se zapamatuje jednou (bez ohledu na velikost pismen) s nejlepsim skore.
/// Hledani duplikatu jde pres hash mapu, takze `add` je O(1) a sber zvlada i velke osobni slovniky
/// (tisice kandidatu na kratkou predponu); `top` vybere nejlepsi bez razeni vseho.
struct Pool {
    /// (slovo, skore) v poradi vlozeni.
    items: Vec<(String, f32)>,
    /// Klic (slovo malymi pismeny) -> index v `items`.
    index: std::collections::HashMap<String, usize>,
}

impl Pool {
    fn new() -> Pool {
        Pool { items: Vec::new(), index: std::collections::HashMap::new() }
    }

    fn add(&mut self, word: String, score: f32) {
        let key = word.to_lowercase();
        match self.index.get(&key) {
            Some(&i) => {
                if score > self.items[i].1 {
                    self.items[i] = (word, score);
                }
            }
            None => {
                self.index.insert(key, self.items.len());
                self.items.push((word, score));
            }
        }
    }

    /// `n` nejlepsich slov podle skore; shodne skore rozhoduje poradi vlozeni (stejny vysledek jako stabilni razeni).
    fn top(self, n: usize) -> Vec<String> {
        let items = self.items;
        let better = |a: &usize, b: &usize| items[*b].1.total_cmp(&items[*a].1).then(a.cmp(b));
        let mut order: Vec<usize> = (0..items.len()).collect();
        if n == 0 {
            return Vec::new();
        }
        if order.len() > n {
            order.select_nth_unstable_by(n - 1, better);
            order.truncate(n);
        }
        order.sort_unstable_by(better);
        order.into_iter().map(|i| items[i].0.clone()).collect()
    }
}

fn render(enc: &[u8], entry: Entry) -> String {
    let s = charmap::decode_word(enc);
    if entry.cap {
        charmap::capitalize(&s)
    } else {
        s
    }
}

fn apply_case(word: String, typed: &str) -> String {
    let mut chars = typed.chars();
    let first_upper = chars.next().is_some_and(|c| c.is_uppercase());
    let all_upper = first_upper && typed.chars().count() > 1 && typed.chars().all(|c| !c.is_lowercase());
    if all_upper {
        word.to_uppercase()
    } else if first_upper {
        charmap::capitalize(&word)
    } else {
        word
    }
}

/// Je slovo zname (vestaveny nebo osobni slovnik)?
pub fn is_known(ctx: &Context, word: &str) -> bool {
    if ctx.user.is_confirmed(word) || ctx.user.is_confirmed(&word.to_lowercase()) {
        return true;
    }
    match charmap::encode_word(word) {
        Some(enc) => ctx.dicts.iter().any(|d| d.lookup(&enc).is_some()),
        None => false,
    }
}

/// Navrhy pro rozepsane slovo: nejvyse 3. Nezname napsane slovo je vzdy prvni
/// (aby ho slo potvrdit tak, jak je), opravy a doplneni nasleduji.
pub fn suggest_composing(ctx: &Context, typed: &str) -> Vec<String> {
    suggest_composing_n(ctx, typed, MAX_SUGGESTIONS)
}

/// Jako `suggest_composing`, ale nejvyse `limit` navrhu (podrzeni navrhu v liste ukaze dalsi slova).
pub fn suggest_composing_n(ctx: &Context, typed: &str, limit: usize) -> Vec<String> {
    if typed.is_empty() {
        return Vec::new();
    }
    let Some(enc) = charmap::encode_word(typed) else {
        return vec![typed.to_string()];
    };
    let typed_lower = typed.to_lowercase();
    let mut pool = Pool::new();
    let mut exact_known = false;

    for dict in ctx.dicts {
        for f in accent_variants(dict, &enc) {
            let word = render(&f.enc, f.entry);
            let q = quality(f.entry.freq, ctx.user.strength(&word, ctx.now));
            if f.dist == 0 {
                exact_known = true;
                pool.add(word, 1.0 + q);
            } else if ctx.autocorrect {
                pool.add(word, 0.75 + q - 0.03 * f.dist as f32);
            }
        }
        if ctx.predictions {
            for f in completions(dict, &enc, COLLECT_TOP) {
                if f.enc.len() == enc.len() {
                    continue; // presna delka = varianta, uz zapocitana vyse
                }
                let word = render(&f.enc, f.entry);
                let p = ctx.user.strength(&word, ctx.now);
                let q = quality(f.entry.freq, p);
                // Slovo z osobniho slovniku (p > 0) se nabizi casteji nez stejne caste cizi slovo.
                pool.add(word, 0.35 + 0.5 * q + if p > 0.0 { PERSONAL_BONUS + 0.2 * p } else { 0.0 });
            }
        }
    }

    // Osobni slova (i ta mimo vestaveny slovnik). Slovo pridane uzivatelem ma spodni mez sily,
    // aby ho jedno pouziti nenechalo propadnout za bezna slova.
    let folded = charmap::fold_bytes(&enc);
    for (w, uw, wenc) in ctx.user.iter_enc() {
        // Rychle vyrazeni: delka musi sedet (shoda) nebo byt delsi (doplneni).
        if wenc.len() < enc.len() || !trusted(ctx, w, wenc) {
            continue;
        }
        let s = crate::learning::strength_of(*uw, ctx.now).max(PERSONAL_FLOOR);
        if wenc == enc.as_slice() {
            exact_known = true;
            pool.add(w.clone(), 1.0 + quality(USER_FREQ, s));
        } else if ctx.predictions && wenc.len() > enc.len() && charmap::fold_bytes(&wenc[..enc.len()]) == folded {
            pool.add(w.clone(), 0.45 + PERSONAL_BONUS + 0.5 * quality(USER_FREQ, s));
        }
    }

    // Opravy a podobna slova ("slova kolem"): u neznameho slova jako oprava, u znameho jen jako
    // doplnek (nizke skore, vejdou se az za doplneni).
    if ctx.autocorrect && enc.len() >= 3 {
        let max = if exact_known || enc.len() < 5 { 1 } else { MAX_EDIT_DISTANCE };
        for dict in ctx.dicts {
            for f in fuzzy(dict, &enc, max).into_iter().take(COLLECT_TOP) {
                if f.dist == 0 {
                    continue;
                }
                let word = render(&f.enc, f.entry);
                let q = quality(f.entry.freq, ctx.user.strength(&word, ctx.now));
                let base = if exact_known {
                    0.22
                } else if f.dist == 1 {
                    0.30
                } else {
                    0.10
                };
                pool.add(word, base + 0.4 * q * typo_weight(&enc, &f.enc, ctx.qwertz));
            }
        }
    }

    // Slova, kterymi uzivatel toto slovo uz drive nahrazoval (vybral je z listy): nabizeji se
    // hned za napsanym slovem a s kazdym dalsim vyberem vys.
    for key in [typed_lower.as_str(), typed] {
        for (good, count) in ctx.user.corrections_from(key) {
            pool.add(good.to_string(), CHOSEN_BASE + CHOSEN_STEP * count.min(CHOSEN_MAX_COUNT) as f32);
        }
    }

    let mut out: Vec<String> = Vec::with_capacity(limit);
    if !exact_known {
        out.push(typed.to_string());
    }
    for w in pool.top(limit + 1) {
        let w = apply_case(w, typed);
        if out.len() < limit && !out.contains(&w) && (exact_known || w.to_lowercase() != typed_lower) {
            out.push(w);
        }
    }
    out
}

/// Frekvence pripsana osobnim slovum bez zaznamu ve vestavenem slovniku.
const USER_FREQ: u8 = 110;
/// Spodni mez osobni sily slova z osobniho slovniku pri razeni navrhu.
const PERSONAL_FLOOR: f32 = 0.4;
/// Priplatek k skore slova, ktere je v osobnim slovniku.
const PERSONAL_BONUS: f32 = 0.12;
/// Skore slova, ktere uzivatel uz drive vybral misto napsaneho (zaklad + krok za kazdy vyber, nejvyse CHOSEN_MAX_COUNT).
const CHOSEN_BASE: f32 = 0.8;
const CHOSEN_STEP: f32 = 0.06;
const CHOSEN_MAX_COUNT: u32 = 5;

/// Automaticke doplneni diakritiky pri mezere: jen kdyz napsane slovo samo neni znamym slovem
/// a existuje varianta lisici se jen diakritikou (kdyz -> když); vybere se ta nejcastejsi.
pub fn auto_accent(ctx: &Context, typed: &str) -> Option<String> {
    if typed.chars().count() < 2 {
        return None;
    }
    let enc = charmap::encode_word(typed)?;
    if ctx.user.iter_enc().any(|(w, _, wenc)| wenc == enc.as_slice() && ctx.user.is_confirmed(w)) {
        return None; // osobni slovo se nemeni
    }
    let mut best: Option<(String, f32)> = None;
    for dict in ctx.dicts {
        for f in accent_variants(dict, &enc) {
            if f.dist == 0 {
                return None; // napsane slovo je znama podoba, nechat
            }
            let word = render(&f.enc, f.entry);
            let q = quality(f.entry.freq, ctx.user.strength(&word, ctx.now));
            if best.as_ref().is_none_or(|b| q > b.1) {
                best = Some((word, q));
            }
        }
    }
    best.map(|(w, _)| apply_case(w, typed))
}

/// Samocinna oprava pri mezerniku / interpunkci: jen neznamé slovo, jen kdyz je kandidat jednoznacny.
/// Konzervativni pravidla: aspon 4 pismena, jen pismena (zadna cislice ani apostrof), zadne velke pismeno
/// uprostred slova ani samé velke (zkratky), slovo neni v zadnem slovniku, nikdy drive nevratene (`rejections`).
/// Kandidat musi mit editacni vzdalenost 1 a byt jediny, nebo mit aspon 1,5x lepsi skore nez druhy.
pub fn auto_replace(ctx: &Context, typed: &str) -> Option<String> {
    let n = typed.chars().count();
    if n < 2 || !typed.chars().all(|c| c.is_alphabetic()) {
        return None;
    }
    let mut rest = typed.chars();
    rest.next();
    if rest.any(|c| c.is_uppercase()) {
        return None; // zkratka, CamelCase, VELKA PISMENA
    }
    if is_known(ctx, typed) || ctx.user.rejections(&typed.to_lowercase()) > 0 || ctx.user.rejections(typed) > 0 {
        return None;
    }
    if let Some(word) = chosen_correction(ctx, typed) {
        return Some(word);
    }
    if n < 4 {
        return None;
    }
    let enc = charmap::encode_word(typed)?;
    // Uz pritomna varianta s diakritikou je vec auto_accent, ne teto opravy.
    if ctx.dicts.iter().any(|d| accent_variants(d, &enc).iter().any(|f| f.dist == 0)) {
        return None;
    }
    let mut cands: Vec<(String, f32)> = Vec::new();
    for dict in ctx.dicts {
        for f in fuzzy(dict, &enc, 1).into_iter().take(COLLECT_TOP) {
            if f.dist != 1 {
                continue;
            }
            let word = render(&f.enc, f.entry);
            let q = quality(f.entry.freq, ctx.user.strength(&word, ctx.now)) * typo_weight(&enc, &f.enc, ctx.qwertz);
            match cands.iter_mut().find(|(w, _)| w.to_lowercase() == word.to_lowercase()) {
                Some(c) => c.1 = c.1.max(q),
                None => cands.push((word, q)),
            }
        }
    }
    cands.sort_by(|a, b| b.1.total_cmp(&a.1));
    let best = cands.first()?;
    if let Some(second) = cands.get(1) {
        if best.1 < second.1 * 1.5 + 0.02 {
            return None;
        }
    }
    Some(apply_case(best.0.clone(), typed))
}

/// Jak moc kazde slovo (malymi pismeny) navazuje na predchozi jedno az dve slova, 0..1. Slouzi k razeni
/// kandidatu tahu. Osobni dvojice a trojice se vazi podle toho, jak casto po stejnem kontextu nasledovaly.
pub fn context_scores(dicts: &[&Dictionary], user: &UserDict, prev2: &str, prev: &str) -> HashMap<String, f32> {
    let mut out: HashMap<String, f32> = HashMap::new();
    if prev.is_empty() {
        return out;
    }
    let mut add = |word: String, score: f32| {
        let e = out.entry(word.to_lowercase()).or_insert(0.0);
        *e = e.max(score);
    };
    let (prev2, prev) = (prev2.to_lowercase(), prev.to_lowercase());
    for (list, base) in [(user.next_after(&prev2, &prev), 1.0f32), (user.next_words(&prev), 0.8)] {
        let top = list.first().map_or(1, |e| e.1.max(1)) as f32;
        for (word, count) in list {
            add(word, base * count as f32 / top);
        }
    }
    let Some(e1) = charmap::encode_word(&prev) else { return out };
    let e2 = charmap::encode_word(&prev2);
    for dict in dicts {
        if let Some(e2) = &e2 {
            for (i, next) in dict.trigrams(e2, &e1).iter().enumerate() {
                add(dict.render(next), (0.9 - 0.05 * i as f32).max(0.3));
            }
        }
        for (i, next) in dict.bigrams(&e1).iter().enumerate() {
            add(dict.render(next), (0.7 - 0.05 * i as f32).max(0.2));
        }
    }
    out
}

/// Nejvic variant diakritiky ve vejiri nad slovem.
pub const MAX_VARIANTS: usize = 5;

/// Slova lisici se od `word` jen diakritikou, vcetne neho sameho: nejdriv podoba bez diakritiky,
/// dal podle frekvence. Velikost pismen podle `word`. Mene nez dve podoby = prazdny seznam.
pub fn diacritic_variants(ctx: &Context, word: &str) -> Vec<String> {
    let Some(enc) = charmap::encode_word(word) else { return Vec::new() };
    let folded = charmap::fold_bytes(&enc);
    // (ma diakritiku, frekvence, slovo)
    let mut found: Vec<(bool, u8, String)> = Vec::new();
    let mut add = |accented: bool, freq: u8, w: String| {
        let lower = w.to_lowercase();
        if !found.iter().any(|f| f.2.to_lowercase() == lower) {
            found.push((accented, freq, w));
        }
    };
    for dict in ctx.dicts {
        for f in accent_variants(dict, &folded) {
            add(f.enc != folded, f.entry.freq, render(&f.enc, f.entry));
        }
    }
    for (w, _, wenc) in ctx.user.iter_enc() {
        if charmap::fold_bytes(wenc) == folded {
            add(wenc != folded.as_slice(), USER_FREQ, w.clone());
        }
    }
    found.sort_by(|a, b| a.0.cmp(&b.0).then(b.1.cmp(&a.1)).then(a.2.cmp(&b.2)));
    found.truncate(MAX_VARIANTS);
    if found.len() < 2 {
        return Vec::new();
    }
    found.into_iter().map(|f| apply_case(f.2, word)).collect()
}

/// Predikce dalsiho slova po `prev` (prazdne `prev` = zacatek vety). `prev2` je slovo pred nim
/// (prazdne, kdyz neni): dvojice slov ma prednost (trigramy), pak jedno slovo (bigramy),
/// nakonec nejcastejsi slova jazyka. Osobni data maji vzdy prednost pred vestavenymi.
pub fn predict_next(ctx: &Context, prev2: &str, prev: &str, capitalize: bool) -> Vec<String> {
    predict_next_n(ctx, prev2, prev, capitalize, MAX_SUGGESTIONS)
}

/// Jako `predict_next`, ale nejvyse `limit` navrhu.
pub fn predict_next_n(ctx: &Context, prev2: &str, prev: &str, capitalize: bool, limit: usize) -> Vec<String> {
    if !ctx.predictions {
        return Vec::new();
    }
    let mut pool = Pool::new();
    let prev_lower = prev.to_lowercase();
    let prev2_lower = prev2.to_lowercase();

    for (i, (w, count)) in ctx.user.next_after(&prev2_lower, &prev_lower).into_iter().filter(|(w, _)| offerable(ctx, w)).enumerate().take(6) {
        pool.add(w, 3.0 + (count.min(50) as f32) * 0.02 - i as f32 * 0.001);
    }
    if let (Some(e2), Some(e1)) = (charmap::encode_word(&prev2_lower), charmap::encode_word(&prev_lower)) {
        for dict in ctx.dicts {
            for (i, next) in dict.trigrams(&e2, &e1).iter().enumerate() {
                let word = dict.render(next);
                let p = ctx.user.strength(&word, ctx.now);
                pool.add(word, 1.6 - i as f32 * 0.05 + 0.3 * p);
            }
        }
    }

    for (i, (w, count)) in ctx.user.next_words(&prev_lower).into_iter().filter(|(w, _)| offerable(ctx, w)).enumerate().take(6) {
        pool.add(w, 2.0 + (count.min(50) as f32) * 0.02 - i as f32 * 0.001);
    }
    let prev_enc = charmap::encode_word(&prev_lower);
    for dict in ctx.dicts {
        if let Some(enc) = &prev_enc {
            for (i, next) in dict.bigrams(enc).iter().enumerate() {
                let word = dict.render(next);
                let p = ctx.user.strength(&word, ctx.now);
                pool.add(word, 1.0 - i as f32 * 0.05 + 0.3 * p);
            }
        }
        // Zaloha: nejcastejsi slova jazyka.
        for (i, w) in dict.top_for_prefix(&[]).iter().enumerate() {
            pool.add(dict.render(w), 0.3 - i as f32 * 0.02);
        }
    }
    // Nejpouzivanejsi osobni slova (i pridana rucne) se nabidnou drive nez obecna nejcastejsi slova.
    // Razeni podle (pocet, posledni pouziti) je levne (bez mocniny); sila se pocita jen pro dve vitezne.
    let mut best: [Option<(&String, &crate::learning::UserWord)>; 2] = [None, None];
    let key = |u: &crate::learning::UserWord| (u.count, u.last_used);
    for (w, uw) in ctx.user.iter() {
        if !offerable(ctx, w) {
            continue;
        }
        if best[1].is_none_or(|(_, b)| key(uw) > key(b)) {
            best[1] = Some((w, uw));
            if best[0].is_none_or(|(_, b)| key(uw) > key(b)) {
                best.swap(0, 1);
            }
        }
    }
    for (w, uw) in best.into_iter().flatten() {
        let s = crate::learning::strength_of(*uw, ctx.now).max(PERSONAL_FLOOR * 0.5);
        pool.add(w.clone(), 0.5 + 0.4 * s);
    }
    pool.top(limit)
        .into_iter()
        .map(|w| if capitalize { charmap::capitalize(&w) } else { w })
        .collect()
}

#[cfg(test)]
mod tests {
    use super::*;

    const NOW: i64 = 1_800_000_000_000;

    fn dict() -> Dictionary {
        Dictionary::from_words_bigrams(
            "cs",
            &[
                ("být", 230), ("byt", 150), ("příliš", 170), ("přítel", 150), ("přítelkyně", 120),
                ("prosím", 180), ("Praha", 170), ("pes", 140), ("den", 190), ("dobrý", 175),
                ("večer", 150), ("klávesnice", 120), ("klávesa", 110), ("a", 240), ("se", 235), ("v", 238),
                ("děkuji", 150), ("don't", 160),
            ],
            &[("dobrý", "den", 100), ("dobrý", "večer", 40), ("v", "Praha", 5)],
        )
    }

    fn ctx<'a>(dicts: &'a [&'a Dictionary], user: &'a UserDict) -> Context<'a> {
        Context { dicts, user, now: NOW, autocorrect: true, predictions: true, qwertz: true }
    }

    fn enc(s: &str) -> Vec<u8> {
        charmap::encode_word(s).unwrap()
    }

    #[test]
    fn accent_variants_restore_diacritics() {
        let d = dict();
        let v = accent_variants(&d, &enc("prilis"));
        assert_eq!(v.len(), 1);
        assert_eq!(charmap::decode_word(&v[0].enc), "příliš");
        assert_eq!(v[0].dist, 3);
        let both: Vec<String> = accent_variants(&d, &enc("byt")).iter().map(|f| charmap::decode_word(&f.enc)).collect();
        assert!(both.contains(&"byt".to_string()) && both.contains(&"být".to_string()));
    }

    #[test]
    fn pool_keeps_best_per_word_and_stable_order_for_ties() {
        let mut p = Pool::new();
        p.add("Ahoj".into(), 0.5);
        p.add("ahoj".into(), 0.9); // stejne slovo, lepsi skore: prepise
        p.add("dobry".into(), 0.5);
        p.add("den".into(), 0.5);
        p.add("AHOJ".into(), 0.1); // horsi: ignoruje se
        assert_eq!(p.top(3), vec!["ahoj", "dobry", "den"]);
        let mut p = Pool::new();
        for w in ["a", "b", "c", "d"] {
            p.add(w.into(), 1.0);
        }
        assert_eq!(p.top(0), Vec::<String>::new());
        let mut p = Pool::new();
        for w in ["a", "b", "c", "d"] {
            p.add(w.into(), 1.0);
        }
        assert_eq!(p.top(2), vec!["a", "b"]);
    }

    #[test]
    fn pool_copes_with_huge_candidate_lists() {
        // Narocny uzivatel: desetitisice osobnich slov na kratkou predponu. Sber nesmi byt kvadraticky.
        let mut p = Pool::new();
        for i in 0..60_000u32 {
            p.add(format!("slovo{i}"), (i % 997) as f32 / 997.0);
        }
        let start = std::time::Instant::now();
        let best = p.top(MAX_SUGGESTIONS + 1);
        assert_eq!(best.len(), MAX_SUGGESTIONS + 1);
        assert!(start.elapsed().as_millis() < 200, "top trva {:?}", start.elapsed());
    }

    #[test]
    fn one_off_typo_is_not_known_until_confirmed() {
        let d = dict();
        let dicts = [&d];
        let mut u = UserDict::new();
        u.learn("klavesnicw", "", NOW);
        let c = ctx(&dicts, &u);
        assert!(!is_known(&c, "klavesnicw"));
        assert!(!suggest_composing(&c, "klavesnic").contains(&"klavesnicw".to_string()));
        u.learn("klavesnicw", "", NOW);
        assert!(is_known(&ctx(&dicts, &u), "klavesnicw"));
    }

    #[test]
    fn swapped_letters_count_as_one_typo() {
        let d = dict();
        let dicts = [&d];
        let u = UserDict::new();
        assert_eq!(auto_replace(&ctx(&dicts, &u), "veecr").as_deref(), Some("večer"));
    }

    #[test]
    fn neighbour_keys_weigh_more_than_distant_ones() {
        assert!(typo_weight(&enc("pws"), &enc("pes"), true) > typo_weight(&enc("pms"), &enc("pes"), true));
        assert!(adjacent(b'z', b'u', true) && !adjacent(b'z', b'u', false));
    }

    #[test]
    fn three_picks_make_the_replacement_automatic() {
        let d = dict();
        let dicts = [&d];
        let mut u = UserDict::new();
        u.note_correction("jj", "den");
        u.note_correction("jj", "den");
        assert_eq!(auto_replace(&ctx(&dicts, &u), "jj"), None);
        u.note_correction("jj", "den");
        assert_eq!(auto_replace(&ctx(&dicts, &u), "Jj").as_deref(), Some("Den"));
        u.note_correction("jj", ""); // uzivatel opravu vratil
        assert_eq!(auto_replace(&ctx(&dicts, &u), "jj"), None);
    }

    #[test]
    fn auto_accent_fixes_only_unknown_words() {
        let d = dict();
        let u = UserDict::new();
        let dicts = [&d];
        let c = ctx(&dicts, &u);
        assert_eq!(auto_accent(&c, "prilis").as_deref(), Some("příliš"));
        assert_eq!(auto_accent(&c, "Prilis").as_deref(), Some("Příliš"));
        assert_eq!(auto_accent(&c, "dobry").as_deref(), Some("dobrý"));
        assert_eq!(auto_accent(&c, "byt"), None); // "byt" je samo znamy tvar
        assert_eq!(auto_accent(&c, "den"), None);
        assert_eq!(auto_accent(&c, "xyz"), None);
        assert_eq!(auto_accent(&c, "a"), None);
        assert_eq!(auto_accent(&c, "příliš"), None);
    }

    #[test]
    fn auto_replace_fixes_only_clear_typos() {
        let d = dict();
        let u = UserDict::new();
        let dicts = [&d];
        let c = ctx(&dicts, &u);
        assert_eq!(auto_replace(&c, "klavesnicw").as_deref(), Some("klávesnice"));
        assert_eq!(auto_replace(&c, "Klavesnicw").as_deref(), Some("Klávesnice"));
        assert_eq!(auto_replace(&c, "klavesnice"), None); // jen diakritika: to je auto_accent
        assert_eq!(auto_replace(&c, "děkuji"), None); // zname
        assert_eq!(auto_replace(&c, "pes"), None); // kratke
        assert_eq!(auto_replace(&c, "xyzqw"), None); // zadny kandidat
        assert_eq!(auto_replace(&c, "klavesnicW"), None); // velke pismeno uprostred
        assert_eq!(auto_replace(&c, "KLAVESNICW"), None); // samé velke
        assert_eq!(auto_replace(&c, "klaves1ice"), None); // cislice
    }

    #[test]
    fn auto_replace_skips_personal_and_rejected_words() {
        let d = dict();
        let mut u = UserDict::new();
        let dicts = [&d];
        assert!(auto_replace(&ctx(&dicts, &u), "klavesnicw").is_some());
        u.note_correction("klavesnicw", ""); // uzivatel opravu vratil
        assert_eq!(auto_replace(&ctx(&dicts, &u), "klavesnicw"), None);
        let mut u2 = UserDict::new();
        u2.insert_word("klavesnicw", 3, NOW); // osobni slovo
        assert_eq!(auto_replace(&ctx(&dicts, &u2), "klavesnicw"), None);
    }

    #[test]
    fn auto_replace_needs_a_clear_winner() {
        // dve stejne dobra slova ve vzdalenosti 1 (prosim / prosím jsou jen akcent; "kladesa" -> klavesa? jen jedno)
        let d = Dictionary::from_words_bigrams("cs", &[("kolo", 150), ("polo", 150), ("molo", 150)], &[]);
        let u = UserDict::new();
        let dicts = [&d];
        assert_eq!(auto_replace(&ctx(&dicts, &u), "xolo"), None, "tri stejne kandidaty");
    }

    #[test]
    fn higher_limit_extends_the_same_ranking() {
        let d = dict();
        let u = UserDict::new();
        let dicts = [&d];
        let c = ctx(&dicts, &u);
        let three = predict_next(&c, "", "", false);
        let five = predict_next_n(&c, "", "", false, MAX_SUGGESTIONS + 2);
        assert_eq!(three.len(), MAX_SUGGESTIONS);
        assert_eq!(five.len(), MAX_SUGGESTIONS + 2);
        assert_eq!(five[..MAX_SUGGESTIONS], three[..]);
        let t3 = suggest_composing(&c, "pr");
        let t5 = suggest_composing_n(&c, "pr", MAX_SUGGESTIONS + 2);
        assert_eq!(t5[..t3.len()], t3[..]);
        assert!(t5.len() > t3.len(), "{t3:?} {t5:?}");
    }

    #[test]
    fn auto_accent_leaves_personal_words() {
        let d = dict();
        let mut u = UserDict::new();
        u.insert_word("prilis", 3, NOW);
        let dicts = [&d];
        assert_eq!(auto_accent(&ctx(&dicts, &u), "prilis"), None);
    }

    #[test]
    fn chosen_replacement_is_offered_next_time() {
        let d = dict();
        let mut u = UserDict::new();
        let dicts = [&d];
        let before = suggest_composing(&ctx(&dicts, &u), "pesk");
        u.note_correction("pesk", "klávesa");
        let after = suggest_composing(&ctx(&dicts, &u), "pesk");
        assert_eq!(after[0], "pesk");
        assert_eq!(after[1], "klávesa", "{before:?} -> {after:?}");
        // vic vyberu = vyssi skore, ale nikdy nad napsane slovo
        for _ in 0..4 {
            u.note_correction("pesk", "klávesa");
        }
        assert_eq!(suggest_composing(&ctx(&dicts, &u), "pesk")[..2], ["pesk", "klávesa"]);
    }

    #[test]
    fn typed_accent_is_respected() {
        let d = dict();
        // "být" napsane s diakritikou nesmi nabidnout "byt"
        let v: Vec<String> = accent_variants(&d, &enc("být")).iter().map(|f| charmap::decode_word(&f.enc)).collect();
        assert_eq!(v, vec!["být"]);
    }

    #[test]
    fn missing_apostrophe_is_restored() {
        let d = dict();
        let v: Vec<String> = accent_variants(&d, &enc("dont")).iter().map(|f| charmap::decode_word(&f.enc)).collect();
        assert_eq!(v, vec!["don't"]);
    }

    #[test]
    fn completions_short_prefix_use_table() {
        let d = dict();
        let v: Vec<String> = completions(&d, &enc("pr"), 8).iter().map(|f| charmap::decode_word(&f.enc)).collect();
        assert_eq!(v[0], "prosím");
        assert!(v.contains(&"příliš".to_string()) && v.contains(&"praha".to_string()));
    }

    #[test]
    fn completions_long_prefix_walk_trie_with_accents() {
        let d = dict();
        let v: Vec<String> = completions(&d, &enc("prit"), 8).iter().map(|f| charmap::decode_word(&f.enc)).collect();
        assert_eq!(v, vec!["přítel", "přítelkyně"]);
        assert!(completions(&d, &enc("xyzq"), 8).is_empty());
    }

    #[test]
    fn fuzzy_finds_within_distance_two() {
        let d = dict();
        let names = |v: Vec<Found>| v.into_iter().map(|f| (charmap::decode_word(&f.enc), f.dist)).collect::<Vec<_>>();
        assert!(names(fuzzy(&d, &enc("klavesnicw"), 2)).contains(&("klávesnice".to_string(), 1)));
        assert!(names(fuzzy(&d, &enc("klvesnce"), 2)).contains(&("klávesnice".to_string(), 2)));
        assert!(names(fuzzy(&d, &enc("klvsnc"), 2)).iter().all(|(w, _)| w != "klávesnice"));
    }

    #[test]
    fn unknown_word_is_first_then_correction() {
        let d = dict();
        let u = UserDict::new();
        let dicts = [&d];
        let s = suggest_composing(&ctx(&dicts, &u), "prilis");
        assert_eq!(s[0], "prilis");
        assert_eq!(s[1], "příliš");
        let s = suggest_composing(&ctx(&dicts, &u), "klavesnicw");
        assert_eq!(s[0], "klavesnicw");
        assert!(s.contains(&"klávesnice".to_string()));
    }

    #[test]
    fn known_word_offers_accented_twin_and_completion() {
        let d = dict();
        let u = UserDict::new();
        let dicts = [&d];
        let s = suggest_composing(&ctx(&dicts, &u), "byt");
        assert_eq!(s.len(), 2);
        assert!(s.contains(&"byt".to_string()) && s.contains(&"být".to_string()));
        let s = suggest_composing(&ctx(&dicts, &u), "kláves");
        assert!(s.contains(&"klávesnice".to_string()) && s.contains(&"klávesa".to_string()));
    }

    #[test]
    fn suggestions_follow_typed_case() {
        let d = dict();
        let u = UserDict::new();
        let dicts = [&d];
        let s = suggest_composing(&ctx(&dicts, &u), "Prosi");
        assert!(s.contains(&"Prosím".to_string()), "{s:?}");
        let s = suggest_composing(&ctx(&dicts, &u), "prah");
        assert!(s.contains(&"Praha".to_string()), "{s:?}");
    }

    #[test]
    fn autocorrect_and_predictions_can_be_disabled() {
        let d = dict();
        let u = UserDict::new();
        let dicts = [&d];
        let mut c = ctx(&dicts, &u);
        c.autocorrect = false;
        c.predictions = false;
        assert_eq!(suggest_composing(&c, "prilis"), vec!["prilis"]);
        assert!(predict_next(&c, "", "dobrý", false).is_empty());
    }

    #[test]
    fn non_alphabet_input_is_returned_verbatim() {
        let d = dict();
        let u = UserDict::new();
        let dicts = [&d];
        assert_eq!(suggest_composing(&ctx(&dicts, &u), "abc123"), vec!["abc123"]);
        assert!(suggest_composing(&ctx(&dicts, &u), "").is_empty());
    }

    #[test]
    fn diacritic_variants_list_plain_form_first() {
        let d = Dictionary::from_words("cs", &[("ráda", 200), ("rada", 150), ("řada", 180), ("pes", 100)]);
        let dicts = [&d];
        let user = UserDict::new();
        let c = ctx(&dicts, &user);
        assert_eq!(diacritic_variants(&c, "rada"), vec!["rada", "ráda", "řada"]);
        // Stejny vejir i z podoby s diakritikou, velke pismeno se drzi.
        assert_eq!(diacritic_variants(&c, "Řada"), vec!["Rada", "Ráda", "Řada"]);
        assert!(diacritic_variants(&c, "pes").is_empty());
        assert!(diacritic_variants(&c, "123").is_empty());
    }

    #[test]
    fn context_scores_prefer_frequent_personal_followers() {
        let d = Dictionary::from_words_bigrams("cs", &[("chci", 200), ("být", 250), ("byt", 150)], &[("chci", "být", 10)]);
        let dicts = [&d];
        let mut user = UserDict::new();
        assert!(context_scores(&dicts, &user, "", "").is_empty());
        assert!(context_scores(&dicts, &user, "", "Chci")["být"] > 0.5);
        for _ in 0..4 {
            user.learn("byt", "můj", 0);
        }
        user.learn("být", "můj", 0);
        let s = context_scores(&dicts, &user, "", "můj");
        assert!(s["byt"] > s["být"]);
    }

    #[test]
    fn next_word_from_builtin_bigrams() {
        let d = dict();
        let u = UserDict::new();
        let dicts = [&d];
        let p = predict_next(&ctx(&dicts, &u), "", "Dobrý", false);
        assert_eq!(p[..2], ["den", "večer"]);
        assert_eq!(p.len(), 3);
        assert_eq!(predict_next(&ctx(&dicts, &u), "", "v", false)[0], "Praha");
    }

    #[test]
    fn next_word_prefers_personal_bigrams() {
        let d = dict();
        let mut u = UserDict::new();
        u.learn("pes", "dobrý", NOW);
        let dicts = [&d];
        let p = predict_next(&ctx(&dicts, &u), "", "dobrý", false);
        assert_eq!(p[0], "pes");
        assert_eq!(p[1], "den");
    }

    #[test]
    fn two_word_context_beats_one_word() {
        let words: Vec<(String, u8, bool)> =
            ["jak", "se", "máš", "to", "v", "a"].iter().map(|w| (w.to_string(), 200u8, false)).collect();
        let data = crate::dictionary::DictData::build_with_trigrams(
            &words,
            &[("se".into(), "to".into(), 50)],
            &[("jak".into(), "se".into(), "máš".into(), 20)],
        )
        .unwrap();
        let d = Dictionary::from_data("cs", data).unwrap();
        let mut u = UserDict::new();
        let dicts = [&d];
        // jen jedno slovo kontextu -> bigram
        assert_eq!(predict_next(&ctx(&dicts, &u), "", "se", false)[0], "to");
        // dve slova -> trigram ma prednost
        assert_eq!(predict_next(&ctx(&dicts, &u), "Jak", "se", false)[0], "máš");
        // osobni trigram ma prednost pred vestavenym
        u.learn_trigram("jak", "se", "v");
        assert_eq!(predict_next(&ctx(&dicts, &u), "jak", "se", false)[..2], ["v", "máš"]);
    }

    #[test]
    fn sentence_start_predictions_are_capitalized_fallbacks() {
        let d = dict();
        let u = UserDict::new();
        let dicts = [&d];
        let p = predict_next(&ctx(&dicts, &u), "", "", true);
        assert_eq!(p, vec!["A", "V", "Se"]);
    }

    #[test]
    fn personal_words_complete_and_count_as_known() {
        let d = dict();
        let mut u = UserDict::new();
        u.learn("Rustboard", "", NOW);
        u.learn("Rustboard", "", NOW);
        let dicts = [&d];
        let c = ctx(&dicts, &u);
        assert!(suggest_composing(&c, "rustb").contains(&"Rustboard".to_string()));
        assert!(is_known(&c, "Rustboard"));
        assert!(is_known(&c, "pes"));
        assert!(!is_known(&c, "xqzw"));
    }

    #[test]
    fn known_word_still_offers_similar_words() {
        let d = Dictionary::from_words_bigrams("cs", &[("mama", 200), ("mana", 150), ("mamu", 140), ("kolo", 100)], &[]);
        let u = UserDict::new();
        let dicts = [&d];
        // "mama" je zname slovo (zustane prvni), ale nabidnou se i podobna slova.
        let s = suggest_composing(&ctx(&dicts, &u), "mama");
        assert_eq!(s[0], "mama");
        assert!(s.contains(&"mana".to_string()) || s.contains(&"mamu".to_string()), "{s:?}");
    }

    #[test]
    fn personal_word_beats_common_word_on_completion() {
        let d = dict();
        let mut u = UserDict::new();
        u.learn("pruvodka", "", NOW);
        u.learn("pruvodka", "", NOW);
        let dicts = [&d];
        let s = suggest_composing(&ctx(&dicts, &u), "pr");
        assert!(s.contains(&"pruvodka".to_string()), "{s:?}");
    }

    #[test]
    fn personal_word_appears_in_empty_context_predictions() {
        let d = dict();
        let mut u = UserDict::new();
        u.learn("Krakonos", "", NOW);
        u.learn("Krakonos", "", NOW);
        let dicts = [&d];
        let p = predict_next(&ctx(&dicts, &u), "", "", false);
        assert!(p.contains(&"Krakonos".to_string()), "{p:?}");
    }

    #[test]
    fn encoded_cache_follows_add_and_remove() {
        let mut u = UserDict::new();
        u.learn("Krakonos", "", NOW);
        assert_eq!(u.iter_enc().count(), 1);
        u.remove("Krakonos");
        assert_eq!(u.iter_enc().count(), 0);
        u.insert_word("pes", 3, NOW);
        assert_eq!(u.iter_enc().next().unwrap().2, enc("pes").as_slice());
        u.clear();
        assert_eq!(u.iter_enc().count(), 0);
    }
}
