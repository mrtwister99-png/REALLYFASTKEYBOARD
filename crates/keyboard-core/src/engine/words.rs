//! Psani: navrhy, tah, opravy diakritiky a uceni slov.

use super::*;

impl Engine {
    /// Text pred kurzorem pro nasledujici tah; plati jen pro nej.
    pub fn set_swipe_context(&mut self, before: &str) {
        self.swipe_before = before.to_string();
    }

    /// Podoby slova lisici se jen diakritikou (vejir po podrzeni slova v liste).
    pub fn variants(&self, word: &str, now: i64) -> Vec<String> {
        let dicts = active(&self.dicts, &self.settings);
        let ctx = self.predict_ctx(&dicts, now);
        predict::diacritic_variants(&ctx, word)
    }

    fn predict_ctx<'a>(&'a self, dicts: &'a [&'a Dictionary], now: i64) -> predict::Context<'a> {
        predict::Context {
            dicts,
            user: &self.user,
            now,
            autocorrect: self.settings.autocorrect,
            predictions: self.settings.predictions,
            qwertz: self.settings.is_qwertz(),
        }
    }

    /// Swipe decode. Prazdny vysledek = brat jako tap.
    pub fn swipe(&mut self, raw: &[f32], capitalize: bool, now: i64) -> Vec<String> {
        self.swipe_pending = None;
        let before = std::mem::take(&mut self.swipe_before);
        if !self.settings.swipe_enabled {
            return Vec::new();
        }
        let Some(raw_geom) = self.geom else { return Vec::new() };
        // Prizpusobeni stylu psani: stredy klaves posunute podle potvrzenych tahu.
        let geom = if self.settings.swipe_adapt { self.calibration.apply(&raw_geom) } else { raw_geom };
        let dicts = active(&self.dicts, &self.settings);
        let (prev2, prev) = gestures::last_two_words(&before);
        self.decoder.context = predict::context_scores(&dicts, &self.user, prev2, prev);
        let res = self.decoder.decode(raw, &geom, &dicts, &self.user, self.settings.swipe_sensitivity, now);
        if !self.ghost && self.settings.swipe_log && raw.iter().all(|v| v.is_finite()) {
            if let Some(first) = res.first() {
                // Geometrie se uklada pred prizpusobenim, aby sel tah presne prehrat.
                self.swipe_pending = Some(PendingSwipe { raw: raw.to_vec(), geom: raw_geom, first: first.word.clone() });
            }
        }
        res.into_iter().map(|c| if capitalize { charmap::capitalize(&c.word) } else { c.word }).collect()
    }

    /// Navrhy do suggestion baru: pro rozepsane slovo doplneni/opravy, jinak predikce dalsiho slova.
    /// `before` je text pred kurzorem (bez rozepsaneho slova) - z nej se bere kontext dvou slov.
    pub fn suggest(&self, composing: &str, before: &str, capitalize: bool, now: i64) -> Vec<String> {
        self.suggest_n(composing, before, capitalize, now, predict::MAX_SUGGESTIONS)
    }

    /// Jako `suggest`, ale nejvyse `limit` navrhu.
    pub fn suggest_n(&self, composing: &str, before: &str, capitalize: bool, now: i64, limit: usize) -> Vec<String> {
        if !self.settings.show_suggestions {
            return Vec::new();
        }
        let dicts = active(&self.dicts, &self.settings);
        let ctx = self.predict_ctx(&dicts, now);
        if composing.is_empty() {
            let (prev2, prev) = gestures::last_two_words(before);
            predict::predict_next_n(&ctx, prev2, prev, capitalize, limit)
        } else {
            let mut out = predict::suggest_composing_n(&ctx, composing, limit);
            // Zkratka makra: rozvinuty text jako prvni navrh.
            // Viceradkove makro se v liste nenabizi (navrhy se oddeluji koncem radku); rozvine ho mezera.
            if let Some(text) = macros::expand(&self.macros, composing).filter(|t| !t.contains(['\n', '\r'])) {
                out.retain(|w| w != text);
                out.insert(0, text.to_string());
                out.truncate(limit);
            }
            out
        }
    }

    /// Automaticke doplneni diakritiky pro slovo napsane pred mezerou; prazdny retezec = nechat jak je.
    pub fn auto_accent(&self, typed: &str, now: i64) -> String {
        if !self.settings.auto_diacritics {
            return String::new();
        }
        let dicts = active(&self.dicts, &self.settings);
        let ctx = self.predict_ctx(&dicts, now);
        // Slovo, ktere uzivatel opakovane nahrazuje, resi samocinna oprava; diakritika by ho zmenila driv.
        if self.settings.auto_replace && self.settings.autocorrect && predict::chosen_correction(&ctx, typed).is_some() {
            return String::new();
        }
        predict::auto_accent(&ctx, typed).unwrap_or_default()
    }

    /// Samocinna oprava slova napsaneho pred mezerou / interpunkci (jen kdyz je zapnute `auto_replace` i `autocorrect`);
    /// prazdny retezec = nechat jak je. Rozhoduje `predict::auto_replace`.
    pub fn auto_replace(&self, typed: &str, now: i64) -> String {
        if !self.settings.auto_replace || !self.settings.autocorrect {
            return String::new();
        }
        let dicts = active(&self.dicts, &self.settings);
        let ctx = self.predict_ctx(&dicts, now);
        predict::auto_replace(&ctx, typed).unwrap_or_default()
    }

    /// Sjednoti velikost pismen: zname slovo podle slovniku, nezname na zacatku vety malymi.
    pub(super) fn normalize_word(&self, word: &str, sentence_start: bool) -> String {
        match charmap::encode_word(word) {
            Some(enc) => match self.dicts.iter().find(|d| d.lookup(&enc).is_some()) {
                Some(d) => d.render(&enc),
                None if sentence_start => word.to_lowercase(),
                None => word.to_string(),
            },
            None => word.to_string(),
        }
    }

    /// Nauci se potvrzene slovo. Vraci false, kdyz je uceni vypnute nebo slovo neni k uceni.
    /// `before` je text pred slovem (kontext pro bigramy / trigramy a zacatek vety),
    /// `from_swipe` rika, ze slovo vzniklo poslednim swipem (pouzije se k prizpusobeni swipe).
    pub fn learn(&mut self, word: &str, before: &str, from_swipe: bool, now: i64) -> bool {
        if self.ghost {
            return false;
        }
        if from_swipe {
            self.finish_swipe_log(Some(word));
        }
        if !self.settings.learn_from_typing {
            return false;
        }
        let (prev2, prev) = gestures::last_two_words(before);
        let stored = self.normalize_word(word, gestures::should_capitalize(before));
        if from_swipe && self.settings.swipe_adapt {
            self.adapt_swipe(&stored);
        }
        let Some(l) = self.user.learn(&stored, prev, now) else { return false };
        // Slovo, bigram, trigram a oprava se zapisou v jedne transakci.
        let user = &mut self.user;
        let storage = &self.storage;
        storage.batch(|| {
            storage.put_word(&l.word, l.count, now);
            if let Some((w1, w2, c)) = l.bigram {
                storage.put_bigram(&w1, &w2, c);
            }
            if let Some((ctx, w, c)) = user.learn_trigram(prev2, prev, &stored) {
                storage.put_trigram(&ctx, &w, c);
            }
            for (trigram, key, word) in user.take_evicted() {
                storage.delete_follower(trigram, &key, &word);
            }
            if let Some(c) = user.forgive(&stored) {
                storage.put_correction(&stored, "", c);
            }
        });
        true
    }

    /// Jako `learn` pro slovo z psani, ktere uzivatel vyslovne potvrdil (vybral napsany tvar, vratil opravu).
    pub fn learn_confirmed(&mut self, word: &str, before: &str, now: i64) -> bool {
        if !self.learn(word, before, false, now) {
            return false;
        }
        let stored = self.normalize_word(word, gestures::should_capitalize(before));
        if let Some(c) = self.user.confirm(&stored) {
            self.storage.put_word(&stored, c, now);
        }
        true
    }

    /// Uzivatel slovo smazal a napsal znovu: `bad` -> `good` je oprava jen u neznameho `bad`,
    /// zname nahrady a male odlisnosti (ne pouhe dopsani slova).
    pub fn note_retype(&mut self, bad: &str, good: &str) {
        let (Some(b), Some(g)) = (charmap::encode_word(bad), charmap::encode_word(good)) else { return };
        let (bad_low, good_low) = (bad.to_lowercase(), good.to_lowercase());
        if b.len() < 3 || good_low.starts_with(&bad_low) {
            return;
        }
        let max = if b.len() < 5 { 1 } else { 2 };
        if edit_distance(&charmap::fold_bytes(&b), &charmap::fold_bytes(&g)) > max {
            return;
        }
        let known = |w: &str, enc: &[u8]| {
            self.user.is_confirmed(w) || self.user.is_confirmed(&w.to_lowercase()) || self.dicts.iter().any(|d| d.lookup(enc).is_some())
        };
        if known(bad, &b) || !known(good, &g) {
            return;
        }
        self.note_correction(bad, good);
    }

    /// Posuny klaves pro klepani (viz `TapModel::encode`); prazdne pri vypnutem prizpusobeni.
    pub fn tap_offsets(&self) -> String {
        if self.settings.tap_adapt {
            self.taps.encode()
        } else {
            String::new()
        }
    }

    /// Klepnuti napsaneho slova: `samples` = "pismeno,dx,dy;...". Uci se jen ze znamych slov.
    /// Vraci nove posuny, prazdny retezec = nic se nezmenilo.
    pub fn tap_learn(&mut self, word: &str, samples: &str) -> String {
        if self.ghost || !self.settings.tap_adapt {
            return String::new();
        }
        let Some(enc) = charmap::encode_word(word) else { return String::new() };
        let known = self.user.is_confirmed(word)
            || self.user.is_confirmed(&word.to_lowercase())
            || active(&self.dicts, &self.settings).iter().any(|d| d.lookup(&enc).is_some());
        if !known {
            return String::new();
        }
        let mut added = false;
        for sample in samples.split(';').take(charmap::MAX_WORD) {
            let mut f = sample.split(',');
            let (Some(c), Some(dx), Some(dy)) = (f.next(), f.next(), f.next()) else { continue };
            let (Some(c @ b'a'..=b'z'), Ok(dx), Ok(dy)) = (c.bytes().next(), dx.parse(), dy.parse()) else { continue };
            added |= self.taps.add((c - b'a') as usize, dx, dy);
        }
        if !added {
            return String::new();
        }
        self.storage.save_tap_model(&self.taps);
        self.taps.encode()
    }

    pub fn reset_tap_model(&mut self) {
        self.taps = tap::TapModel::default();
        self.storage.clear_tap_model();
    }

    /// Nauci se slova a jejich navaznosti z vlozeneho textu (vlastni zpravy a e-maily).
    /// Adresy, odkazy a slova s cislicemi se preskoci. Vraci (pocet slov, z toho novych v osobnim slovniku).
    pub fn learn_text(&mut self, text: &str, now: i64) -> (usize, usize) {
        if self.ghost {
            return (0, 0);
        }
        const OPEN: &[char] = &['(', '[', '{', '"', '\'', '„', '“', '‚', '‘', '«', '»', '-', '–', '—', '*', '_'];
        const CLOSE: &[char] = &['.', ',', ';', ':', '!', '?', ')', ']', '}', '"', '\'', '…', '“', '”', '‘', '«', '»', '-', '–', '—', '*', '_'];
        let (mut total, mut new) = (0, 0);
        for line in text.lines() {
            let (mut prev2, mut prev) = (String::new(), String::new());
            let mut sentence_start = true;
            for token in line.split_whitespace() {
                let token = token.replace('’', "'");
                let open = token.trim_start_matches(OPEN);
                let core = open.trim_end_matches(CLOSE);
                let ends = open[core.len()..].contains(['.', '!', '?', '…']);
                if learning::is_learnable(core) {
                    let stored = self.normalize_word(core, sentence_start);
                    let is_new = self.user.get(&stored).is_none();
                    if self.user.learn(&stored, &prev, now).is_some() {
                        self.user.learn_trigram(&prev2, &prev, &stored);
                        total += 1;
                        new += is_new as usize;
                    }
                    prev2 = std::mem::replace(&mut prev, stored);
                    sentence_start = false;
                } else if !core.is_empty() {
                    prev2.clear();
                    prev.clear();
                    sentence_start = false;
                }
                if ends {
                    prev2.clear();
                    prev.clear();
                    sentence_start = true;
                }
            }
        }
        if total > 0 {
            self.user.take_evicted();
            self.storage.replace_user(&self.user.export());
        }
        (total, new)
    }

    /// Potvrzeny swipe: posune stredy klaves smerem k mistum, kudy uzivatel skutecne jezdi.
    pub(super) fn adapt_swipe(&mut self, word: &str) {
        let Some(geom) = self.geom else { return };
        let Some(enc) = charmap::encode_word(word) else { return };
        let folded = charmap::fold_bytes(&enc);
        let pts = *self.decoder.last_resampled();
        if self.calibration.learn(&folded, &pts, &geom, self.settings.swipe_sensitivity) {
            self.storage.save_calibration(&self.calibration);
        }
    }

    pub fn reset_calibration(&mut self) {
        self.calibration = swipe::Calibration::default();
        self.storage.clear_calibration();
    }

    /// Uceni z oprav: uzivatel po swipe nahradil `bad` slovem `good`,
    /// nebo slovo smazal (`good` prazdne).
    pub fn note_correction(&mut self, bad: &str, good: &str) {
        if self.ghost {
            return;
        }
        if good.is_empty() && !bad.is_empty() {
            self.finish_swipe_log(None); // smazano hned po swipe
        }
        if !self.settings.learn_from_typing || bad.is_empty() {
            return;
        }
        // Vlozeni makra misto zkratky neni oprava (a text makra se nesmi dostat do oprav a zalohy).
        if macros::expand(&self.macros, bad) == Some(good) || (!good.is_empty() && !learning::is_learnable(good)) {
            return;
        }
        let bad = self.normalize_word(bad, true);
        let good = if good.is_empty() { String::new() } else { self.normalize_word(good, true) };
        if bad == good {
            return;
        }
        let c = self.user.note_correction(&bad, &good);
        self.storage.put_correction(&bad, &good, c);
    }

    /// Rucni pridani slova do osobniho slovniku (z nastaveni) - funguje i pri vypnutem uceni.
    pub fn add_user_word(&mut self, word: &str, now: i64) -> bool {
        let word = word.trim();
        match self.user.learn(word, "", now) {
            Some(l) => {
                let count = self.user.confirm(&l.word).unwrap_or(l.count);
                self.storage.put_word(&l.word, count, now);
                true
            }
            None => false,
        }
    }

    pub fn delete_user_word(&mut self, word: &str) {
        self.user.remove(word);
        self.storage.delete_word(word);
    }

    pub fn clear_user(&mut self) {
        self.user.clear();
        self.storage.clear_user();
    }

    pub fn export_user(&self) -> String {
        storage::export_json(&self.user)
    }

    /// Import osobniho slovniku z JSON. Vraci pocet slov, -1 pri neplatnem JSON.
    pub fn import_user(&mut self, json: &str) -> i64 {
        match storage::parse_export(json) {
            Some(data) => {
                let n = self.user.import(&data);
                self.storage.replace_user(&self.user.export());
                n as i64
            }
            None => -1,
        }
    }
}

/// Editacni vzdalenost s prohozenim sousednich znaku.
fn edit_distance(a: &[u8], b: &[u8]) -> usize {
    let w = b.len() + 1;
    let mut d = vec![0usize; (a.len() + 1) * w];
    for i in 0..=a.len() {
        for j in 0..w {
            d[i * w + j] = if i == 0 || j == 0 {
                i + j
            } else {
                let sub = d[(i - 1) * w + j - 1] + (a[i - 1] != b[j - 1]) as usize;
                let mut v = sub.min(d[(i - 1) * w + j] + 1).min(d[i * w + j - 1] + 1);
                if i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1] {
                    v = v.min(d[(i - 2) * w + j - 2] + 1);
                }
                v
            };
        }
    }
    d[d.len() - 1]
}
