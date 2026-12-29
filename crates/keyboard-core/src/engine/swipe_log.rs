//! Zaznam tahu pro ladeni presnosti.

use super::*;

/// Nejdelsi tah (cisel; klavesnice jich posila nejvys 3 na bod) a slovo, ktere import do zaznamu pusti.
const MAX_POINTS: usize = 3 * 4096;
const MAX_WORD_CHARS: usize = 64;

/// Je tah ze souboru pouzitelny? (Soubor je cizi vstup.)
fn sane(t: &storage::SwipeTrace) -> bool {
    let g = &t.geom;
    (0..=2).contains(&t.outcome)
        && t.points.len().is_multiple_of(3)
        && t.points.len() <= MAX_POINTS
        && t.points.iter().all(|v| v.is_finite())
        && [&t.word, &t.first].iter().all(|w| w.chars().count() <= MAX_WORD_CHARS)
        && g.centers.iter().all(|c| c.0.is_finite() && c.1.is_finite())
        && g.unit_w.is_finite()
        && g.row_h.is_finite()
}

impl Engine {
    /// Zapomene rozdelany tah (zkusebni tah z nahledu se nema zapsat do zaznamu).
    pub fn discard_swipe_pending(&mut self) {
        self.swipe_pending = None;
    }

    /// Zapise zapamatovany tah do zaznamu, kdyz je zaznam zapnuty, a tah zapomene.
    /// `chosen` = potvrzene slovo (outcome 0 / 1), `None` = slovo smazano (outcome 2).
    pub(super) fn finish_swipe_log(&mut self, chosen: Option<&str>) {
        let Some(p) = self.swipe_pending.take() else { return };
        if !self.settings.swipe_log {
            return;
        }
        let (word, outcome) = match chosen {
            Some("") => return,
            Some(w) => (w, if w.to_lowercase() == p.first.to_lowercase() { 0 } else { 1 }),
            None => ("", 2),
        };
        let trace = storage::SwipeTrace {
            ts: now_ms(),
            word: word.to_string(),
            first: p.first.clone(),
            outcome,
            geom: p.geom,
            points: p.raw.clone(),
        };
        self.storage.swipe_log_add_trace(&trace);
    }

    pub fn swipe_log_count(&self) -> i64 {
        self.storage.swipe_log_count()
    }

    pub fn clear_swipe_log(&mut self) {
        self.storage.swipe_log_clear();
    }

    /// Pridá do zaznamu tahy, ktere tam jeste nejsou (cely radek se porovnava, nesmyslne se zahodi); vraci pocet pridanych.
    pub(super) fn merge_swipe_traces(&mut self, traces: &[storage::SwipeTrace]) -> i64 {
        let mut known = self.storage.swipe_log_list();
        let mut added = 0;
        // Vic nez drzi zaznam se neprochazi (velky nebo skodny soubor nesmi aplikaci zastavit).
        let newest = traces.len().saturating_sub(storage::SWIPE_LOG_MAX as usize);
        self.storage.batch(|| {
            for t in &traces[newest..] {
                if sane(t) && !known.contains(t) {
                    self.storage.swipe_log_add_trace(t);
                    known.push(t.clone());
                    added += 1;
                }
            }
        });
        added
    }

    /// Import zaznamu tahu ze souboru exportu (`export_swipe_log`); slouci se s tim, co uz je. Vraci pocet pridanych, -1 = neplatny soubor.
    pub fn import_swipe_log(&mut self, json: &str) -> i64 {
        let Ok(file) = serde_json::from_str::<storage::SwipeLogFile>(json) else { return -1 };
        if file.app != backup::APP_NAME {
            return -1;
        }
        self.merge_swipe_traces(&file.swipes)
    }

    /// Zaznam tahu jako JSON (vstup nastroje `tune`).
    pub fn export_swipe_log(&self) -> String {
        let file = storage::SwipeLogFile {
            app: backup::APP_NAME.to_string(),
            version: backup::SWIPE_LOG_VERSION,
            swipes: self.storage.swipe_log_list(),
        };
        serde_json::to_string(&file).unwrap_or_else(|_| "{}".to_string())
    }

    /// Prumerna geometricka chyba nejlepsiho kandidata pro danou drahu (jen pro testy a ladeni).
    pub fn decoder_cost(&mut self, raw: &[f32]) -> f32 {
        let Some(geom) = self.geom else { return f32::INFINITY };
        let geom = if self.settings.swipe_adapt { self.calibration.apply(&geom) } else { geom };
        let dicts = active(&self.dicts, &self.settings);
        self.decoder
            .decode(raw, &geom, &dicts, &self.user, self.settings.swipe_sensitivity, 0)
            .first()
            .map_or(f32::INFINITY, |c| c.cost)
    }
}
