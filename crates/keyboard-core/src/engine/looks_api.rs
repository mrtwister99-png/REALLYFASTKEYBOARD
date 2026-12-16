//! Nastaveni, ulozene styly a sdileni vzhledu kodem.

use super::*;
use crate::dispatch::style_index;

impl Engine {
    /// Ulozi nove nastaveni (po validaci) a vrati jeho vyslednou podobu.
    pub fn set_settings(&mut self, mut s: Settings) -> &Settings {
        s.validate();
        self.settings = s;
        let _ = self.storage.save_settings(&self.settings);
        &self.settings
    }

    pub fn set_settings_json(&mut self, json: &str) -> String {
        if let Some(s) = Settings::from_json(json) {
            self.set_settings(s);
        }
        self.settings.to_json()
    }

    /// Ulozi soucasny vzhled do slotu stylu (0..STYLE_SLOTS); jiny index nic nemeni.
    pub fn save_style(&mut self, slot: i64) {
        let Some(i) = style_index(slot) else { return };
        let mut s = self.settings.clone();
        let snap = serde_json::Value::Object(s.style_snapshot());
        if let Some(t) = s.style_slots.as_array_mut().and_then(|a| a.get_mut(i)) {
            *t = snap;
            self.set_settings(s);
        }
    }

    /// Nacte vzhled ze slotu stylu; ostatni nastaveni zustane. Jiny index nic nemeni.
    pub fn load_style(&mut self, slot: i64) {
        let Some(i) = style_index(slot) else { return };
        let Some(saved) = self.settings.style_slots.get(i).and_then(|v| v.as_object()).cloned() else { return };
        let s = self.settings.with_style(&saved);
        self.set_settings(s);
    }

    /// Vzhled ke sdileni jako JSON (viz `Settings::share_snapshot`).
    pub fn share_export(&self) -> String {
        serde_json::to_string(&self.settings.share_snapshot()).unwrap_or_default()
    }

    /// Pouzije cizi vzhled (JSON objekt) a ulozi ho do slotu stylu `slot` (0..STYLE_SLOTS; jiny index = jen pouzit);
    /// false = nic pouzitelneho, nastaveni se nezmeni.
    pub fn share_import(&mut self, json: &str, slot: i64) -> bool {
        let Ok(serde_json::Value::Object(shared)) = serde_json::from_str::<serde_json::Value>(json) else { return false };
        match self.settings.with_share(&shared) {
            Some(s) => {
                self.set_settings(s);
                self.save_style(slot);
                true
            }
            None => false,
        }
    }

    /// Ktere sloty stylu uz maji vlastni (zmeneny) styl: retezec "10100" (1 = slot se lisi od vychoziho).
    pub fn style_slots_used(&self) -> String {
        (0..settings::STYLE_SLOTS)
            .map(|i| {
                let cur = self.settings.style_slots.get(i).and_then(|v| v.as_object());
                let def = settings::default_style_slot(i);
                if cur.is_some() && cur != def.as_ref() { '1' } else { '0' }
            })
            .collect()
    }

    /// Nacte VYCHOZI vzhled slotu `slot` (ne ulozeny): ulozeny slot se nemeni, ostatni nastaveni zustane.
    pub fn load_default_style(&mut self, slot: i64) {
        let Ok(i) = usize::try_from(slot) else { return };
        let Some(d) = settings::ready_look(i) else { return };
        let s = self.settings.with_style(&d);
        self.set_settings(s);
    }
}
