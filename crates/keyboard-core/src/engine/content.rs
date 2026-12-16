//! Obsah uzivatele: makra, hlasove povely, schranka a emoji.

use super::*;

impl Engine {
    pub fn macros(&self) -> &[macros::Macro] {
        &self.macros
    }

    /// Ulozi makro z JSON ({id, name, text, shortcut}); id 0 = nove.
    pub fn save_macro(&mut self, json: &str) -> bool {
        self.save_macro_id(json) > 0
    }

    /// Ulozi makro (jako `save_macro`) a vrati jeho id; 0 = nic se neulozilo.
    pub fn save_macro_id(&mut self, json: &str) -> i64 {
        let Some(m) = serde_json::from_str::<macros::Macro>(json).ok().and_then(macros::Macro::normalized) else {
            return 0;
        };
        let id = self.storage.macro_save_id(&m);
        self.macros = self.storage.macro_list();
        id
    }

    pub fn delete_macro(&mut self, id: i64) {
        self.storage.macro_delete(id);
        self.macros = self.storage.macro_list();
    }

    /// Text makra pro napsanou zkratku; prazdny retezec, kdyz zadna nesedi.
    pub fn expand_shortcut(&self, token: &str) -> &str {
        macros::expand(&self.macros, token).unwrap_or("")
    }

    pub fn voice_commands(&self) -> &[voice::VoiceCommand] {
        &self.voice
    }

    /// Ulozi hlasovy povel z JSON ({id, phrase, action, text}); id 0 = novy.
    pub fn save_voice(&mut self, json: &str) -> bool {
        let Some(c) = serde_json::from_str::<voice::VoiceCommand>(json).ok().and_then(voice::VoiceCommand::normalized) else {
            return false;
        };
        let ok = self.storage.voice_save(&c);
        self.voice = self.storage.voice_list();
        ok
    }

    pub fn delete_voice(&mut self, id: i64) {
        self.storage.voice_delete(id);
        self.voice = self.storage.voice_list();
    }

    /// Rozdeli nadiktovany text na obycejny text a povely (JSON pole segmentu).
    pub fn voice_split(&self, spoken: &str) -> String {
        serde_json::to_string(&voice::split(&self.voice, spoken)).unwrap_or_else(|_| "[]".to_string())
    }

    pub fn clip_add(&self, text: &str, now: i64) -> bool {
        if self.ghost {
            // Stejny verdikt jako jindy (heslo se nenabidne), jen bez zapisu do historie.
            return self.settings.clipboard_enabled && clipboard::is_storable(text);
        }
        self.settings.clipboard_enabled && self.storage.clip_add(text, now)
    }

    /// Zapamatuje pouzite emoji (v ghost modu ne).
    pub fn emoji_used(&self, emoji: &str, now: i64) {
        if !self.ghost {
            self.storage.emoji_used(emoji, now);
        }
    }

    pub fn clip_list(&self, now: i64) -> Vec<clipboard::ClipItem> {
        self.storage.clip_expire(now, self.settings.clipboard_ttl_minutes);
        self.storage.clip_list()
    }

    pub fn emoji_category(&self, cat: usize) -> Vec<String> {
        if cat == emoji::CATEGORY_RECENT {
            self.storage.emoji_recent()
        } else {
            emoji::category(cat).into_iter().map(String::from).collect()
        }
    }
}
