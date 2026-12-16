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
        let ctx = predict::Context {
            dicts: &dicts,
            user: &self.user,
            now,
            autocorrect: self.settings.autocorrect,
            predictions: self.settings.predictions,
        };
        predict::diacritic_variants(&ctx, word)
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
        let ctx = predict::Context {
            dicts: &dicts,
            user: &self.user,
            now,
            autocorrect: self.settings.autocorrect,
            predictions: self.settings.predictions,
        };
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
        let ctx = predict::Context {
            dicts: &dicts,
            user: &self.user,
            now,
            autocorrect: self.settings.autocorrect,
            predictions: self.settings.predictions,
        };
        predict::auto_accent(&ctx, typed).unwrap_or_default()
    }

    /// Samocinna oprava slova napsaneho pred mezerou / interpunkci (jen kdyz je zapnute `auto_replace` i `autocorrect`);
    /// prazdny retezec = nechat jak je. Rozhoduje `predict::auto_replace`.
    pub fn auto_replace(&self, typed: &str, now: i64) -> String {
        if !self.settings.auto_replace || !self.settings.autocorrect {
            return String::new();
        }
        let dicts = active(&self.dicts, &self.settings);
        let ctx = predict::Context {
            dicts: &dicts,
            user: &self.user,
            now,
            autocorrect: self.settings.autocorrect,
            predictions: self.settings.predictions,
        };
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
                self.storage.put_word(&l.word, l.count, now);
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
