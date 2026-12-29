//! Zaloha a obnova vseho do jednoho textu a zpet.

use super::*;

impl Engine {
    /// Uplna zaloha (nastaveni, slovnik, opravy, makra, hlasove povely, prizpusobeni swipe, zaznam tahu) jako JSON.
    pub fn export_backup(&self, now: i64) -> String {
        let calibration = (0..26)
            .filter(|&k| self.calibration.n[k] > 0)
            .map(|k| backup::BackupKey {
                key: k as u32,
                sx: self.calibration.sum[k].0,
                sy: self.calibration.sum[k].1,
                n: self.calibration.n[k],
            })
            .collect();
        let tap_calibration = (0..26)
            .filter(|&k| self.taps.n[k] > 0)
            .map(|k| backup::BackupKey { key: k as u32, sx: self.taps.sum[k].0, sy: self.taps.sum[k].1, n: self.taps.n[k] })
            .collect();
        let data = backup::Backup {
            app: backup::APP_NAME.to_string(),
            version: backup::BACKUP_VERSION,
            created: now,
            settings: serde_json::to_value(&self.settings).ok(),
            user: self.user.export(),
            corrections: self
                .user
                .corrections_list()
                .into_iter()
                .map(|(bad, good, count)| backup::BackupCorrection { bad, good, count })
                .collect(),
            macros: self.macros.clone(),
            voice: self.voice.clone(),
            calibration,
            tap_calibration,
            swipe_log: self.storage.swipe_log_list(),
            pinned_clips: self.storage.clip_pinned_texts(),
        };
        serde_json::to_string_pretty(&data).unwrap_or_else(|_| "{}".to_string())
    }

    /// Profily (sloty stylu) ze zalohy po stejnem overeni jako pri obnove, jako JSON pole; prazdny retezec,
    /// kdyz soubor neni nase zaloha nebo zadne profily nema. Nic nemeni.
    pub fn backup_slots(&self, json: &str) -> String {
        let Ok(data) = serde_json::from_str::<backup::Backup>(json) else { return String::new() };
        if data.app != backup::APP_NAME || data.version > backup::BACKUP_VERSION {
            return String::new();
        }
        data.settings
            .filter(|v| v.get("style_slots").is_some())
            .and_then(|v| Settings::from_json(&v.to_string()))
            .map(|s| s.style_slots.to_string())
            .unwrap_or_default()
    }

    /// Obnova ze zalohy. Nastaveni se prepise (stejna validace jako `set_settings_json`; sloty stylu jen kdyz jsou v zaloze),
    /// slovnik, opravy, makra a zaznam tahu se slouci, prizpusobeni swipe se nahradi (kdyz je v souboru).
    /// Vraci pocet prijatych slov slovniku, -1 pri neplatnem souboru.
    pub fn import_backup(&mut self, json: &str) -> i64 {
        let Ok(data) = serde_json::from_str::<backup::Backup>(json) else { return -1 };
        if data.app != backup::APP_NAME || data.version > backup::BACKUP_VERSION {
            // cizi aplikace nebo zaloha z novejsiho formatu, kteremu bychom nerozumeli
            return -1;
        }
        // Prirazeni maker klavesam: zaloha je vede pod svymi id, po vlozeni maker se musi prepsat na nova.
        let before = (self.settings.key_macros.clone(), self.settings.key_macros_hold.clone(), self.settings.macro_faces.clone());
        let mut imported_settings = false;
        if let Some(v) = data.settings.as_ref().filter(|v| v.is_object()) {
            if let Some(mut s) = Settings::from_json(&v.to_string()) {
                // Soubor sam nesmi zapnout nic, pri cem data odchazeji z telefonu: diktovani pres sluzbu telefonu
                // si uzivatel voli jen sam.
                if s.voice_engine == "system" && self.settings.voice_engine != "system" {
                    s.voice_engine = self.settings.voice_engine.clone();
                }
                // Profily (sloty stylu) ze zalohy prepisi ty v telefonu; co si uzivatel chce nechat, dosadil Kotlin
                // do zalohy jeste pred obnovou. Starsi zaloha bez slotu stylu je nemeni.
                if v.get("style_slots").is_none() {
                    s.style_slots = self.settings.style_slots.clone();
                }
                self.set_settings(s);
                imported_settings = true;
            }
        }
        let n = self.user.import(&data.user);
        self.storage.replace_user(&self.user.export());
        let (user, storage) = (&mut self.user, &self.storage);
        storage.batch(|| {
            for c in data.corrections.iter().take(learning::MAX_CORRECTIONS) {
                let bad_good = !c.good.is_empty() && !learning::is_learnable(&c.good);
                if c.bad.is_empty() || c.count == 0 || c.bad.chars().count() > 64 || bad_good {
                    continue;
                }
                if let Some(count) = user.merge_correction(&c.bad, &c.good, c.count) {
                    storage.put_correction(&c.bad, &c.good, count);
                }
            }
        });
        let mut known: Vec<((String, String, String), i64)> =
            self.macros.iter().map(|m| ((m.name.clone(), m.text.clone(), m.shortcut.clone()), m.id)).collect();
        let mut ids: Vec<(i64, i64)> = Vec::new();
        for m in &data.macros {
            let Some(mut m) = m.clone().normalized() else { continue };
            let old = m.id;
            m.id = 0;
            let triple = (m.name.clone(), m.text.clone(), m.shortcut.clone());
            let new = match known.iter().find(|(t, _)| *t == triple) {
                Some((_, id)) => *id,
                None => {
                    let id = self.storage.macro_save_id(&m);
                    if id > 0 {
                        known.push((triple, id));
                    }
                    id
                }
            };
            if new > 0 {
                ids.push((old, new));
            }
        }
        self.macros = self.storage.macro_list();
        if imported_settings {
            let mut s = self.settings.clone();
            if data.macros.is_empty() {
                // Zaloha bez maker (treba bez hesla): prirazeni v telefonu zustanou.
                (s.key_macros, s.key_macros_hold, s.macro_faces) = before;
            } else {
                let new_id = |old: i64| ids.iter().find(|(o, _)| *o == old).map(|(_, n)| *n as u32);
                for map in [&mut s.key_macros, &mut s.key_macros_hold] {
                    *map = std::mem::take(map).into_iter().filter_map(|(k, v)| Some((k, new_id(i64::from(v))?))).collect();
                }
                s.macro_faces = std::mem::take(&mut s.macro_faces)
                    .into_iter()
                    .filter_map(|(k, v)| Some((new_id(k.parse().ok()?)?.to_string(), v)))
                    .collect();
            }
            self.set_settings(s);
        }
        let mut known_voice: Vec<(String, String, String)> =
            self.voice.iter().map(|c| (c.phrase.clone(), c.action.clone(), c.text.clone())).collect();
        for c in &data.voice {
            let Some(mut c) = c.clone().normalized() else { continue };
            c.id = 0;
            let triple = (c.phrase.clone(), c.action.clone(), c.text.clone());
            if !known_voice.contains(&triple) && self.storage.voice_save(&c) {
                known_voice.push(triple);
            }
        }
        self.voice = self.storage.voice_list();
        // Zaznam tahu: pridaji se jen radky, ktere tam jeste nejsou (cely radek se porovnava).
        self.merge_swipe_traces(&data.swipe_log);
        let mut cal = swipe::Calibration::default();
        let mut any = false;
        for k in &data.calibration {
            if k.key < 26 && k.n > 0 && k.sx.is_finite() && k.sy.is_finite() {
                cal.sum[k.key as usize] = (k.sx, k.sy);
                cal.n[k.key as usize] = k.n;
                any = true;
            }
        }
        if any {
            self.calibration = cal;
            self.storage.clear_calibration();
            self.storage.save_calibration(&self.calibration);
        }
        let mut taps = tap::TapModel::default();
        for k in data.tap_calibration.iter().filter(|k| k.key < 26 && k.n > 0 && k.sx.is_finite() && k.sy.is_finite()) {
            taps.sum[k.key as usize] = (k.sx, k.sy);
            taps.n[k.key as usize] = k.n;
        }
        if taps != tap::TapModel::default() {
            self.taps = taps;
            self.storage.clear_tap_model();
            self.storage.save_tap_model(&self.taps);
        }
        // Pripnute polozky schranky: pridaji se ty, ktere tam jeste nejsou (nejstarsi prvni, aby poradi zustalo).
        self.storage.batch(|| {
            for (i, t) in data.pinned_clips.iter().enumerate().rev() {
                self.storage.clip_add_pinned(t, data.created.saturating_add((data.pinned_clips.len() - i) as i64));
            }
        });
        n as i64
    }

    /// Vrati stav presne podle zalohy `json` (porizene tesne pred importem): osobni slovnik, opravy, makra, povely,
    /// zaznam tahu, prizpusobeni swipe, pripnute polozky i nastaveni. Neplatny soubor nic nesmaze (vraci -1).
    pub fn replace_backup(&mut self, json: &str) -> i64 {
        let Ok(data) = serde_json::from_str::<backup::Backup>(json) else { return -1 };
        if data.app != backup::APP_NAME || data.version > backup::BACKUP_VERSION {
            return -1;
        }
        let wanted = data.settings.as_ref().and_then(|v| Settings::from_json(&v.to_string()));
        self.clear_user();
        for id in self.macros.iter().map(|m| m.id).collect::<Vec<_>>() {
            self.delete_macro(id);
        }
        for id in self.voice.iter().map(|c| c.id).collect::<Vec<_>>() {
            self.delete_voice(id);
        }
        self.clear_swipe_log();
        self.reset_calibration();
        self.reset_tap_model();
        self.storage.clip_delete_pinned();
        // Prirazeni maker z doby po importu by ukazovala na smazana makra.
        let mut s = self.settings.clone();
        s.key_macros.clear();
        s.key_macros_hold.clear();
        s.macro_faces.clear();
        self.set_settings(s);
        let n = self.import_backup(json);
        if let Some(wanted) = wanted {
            let mut s = self.settings.clone();
            s.style_slots = wanted.style_slots;
            s.voice_engine = wanted.voice_engine;
            self.set_settings(s);
        }
        n
    }
}
