//! Uloziste: `settings.json` (serde) + SQLite `reallyfast.db` (osobni slovnik, bigramy,
//! schranka, nedavne emoji) + export/import osobniho slovniku jako JSON.
//!
//! SIFROVANI: databaze neni sifrovana na urovni aplikace. Duvod: SQLCipher vyzaduje
//! krizovou kompilaci OpenSSL pro Android a ChaCha20Poly1305 dalsi kryptografickou
//! zavislost mimo povoleny seznam (serde, serde_json, rusqlite, fst).
//! Data lezi v privatnim adresari aplikace (/data/data/cz.reallyfast/files), ktery je
//! chranen sandboxem Androidu a sifrovan systemovym file-based encryption. Aplikace nema opravneni INTERNET a zalohy jsou vypnute
//! (allowBackup=false), takze data zarizeni neopusti a pri odinstalaci se smazou.

use crate::clipboard::{self, ClipItem};
use crate::layout::KeyGeom;
use crate::learning::{Export, UserDict};
use crate::macros::Macro;
use crate::swipe::Calibration;
use crate::tap::TapModel;
use crate::voice::VoiceCommand;
use crate::settings::Settings;
use rusqlite::types::Value;
use rusqlite::{params, params_from_iter, Connection, ErrorCode};
use serde::{Deserialize, Serialize};
use std::fs;
use std::io;
use std::path::{Path, PathBuf};

const SETTINGS_FILE: &str = "settings.json";
const DB_FILE: &str = "reallyfast.db";
/// Poskozena databaze odlozena stranou; smaze ji dalsi start s databazi v poradku.
const BAD_DB_FILE: &str = "reallyfast.db.bad";
const EMOJI_RECENT_MAX: usize = 32;
/// Nejvyse tolik tahu se drzi v zaznamu (nejstarsi se mazou).
pub const SWIPE_LOG_MAX: i64 = 1000;

const SCHEMA: &str = "
CREATE TABLE IF NOT EXISTS user_words (
    word TEXT PRIMARY KEY, count INTEGER NOT NULL, last_used INTEGER NOT NULL);
CREATE TABLE IF NOT EXISTS user_bigrams (
    w1 TEXT NOT NULL, w2 TEXT NOT NULL, count INTEGER NOT NULL, PRIMARY KEY (w1, w2));
CREATE TABLE IF NOT EXISTS clipboard (
    id INTEGER PRIMARY KEY AUTOINCREMENT, text TEXT NOT NULL UNIQUE,
    created INTEGER NOT NULL, pinned INTEGER NOT NULL DEFAULT 0);
CREATE TABLE IF NOT EXISTS emoji_recent (
    emoji TEXT PRIMARY KEY, last_used INTEGER NOT NULL);
CREATE TABLE IF NOT EXISTS user_trigrams (
    ctx TEXT NOT NULL, w TEXT NOT NULL, count INTEGER NOT NULL, PRIMARY KEY (ctx, w));
CREATE TABLE IF NOT EXISTS corrections (
    bad TEXT NOT NULL, good TEXT NOT NULL, count INTEGER NOT NULL, PRIMARY KEY (bad, good));
CREATE TABLE IF NOT EXISTS macros (
    id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, text TEXT NOT NULL,
    shortcut TEXT NOT NULL DEFAULT '');
CREATE TABLE IF NOT EXISTS voice_commands (
    id INTEGER PRIMARY KEY AUTOINCREMENT, phrase TEXT NOT NULL, action TEXT NOT NULL,
    text TEXT NOT NULL DEFAULT '');
CREATE TABLE IF NOT EXISTS key_calibration (
    key INTEGER PRIMARY KEY, sx REAL NOT NULL, sy REAL NOT NULL, n INTEGER NOT NULL);
CREATE TABLE IF NOT EXISTS tap_calibration (
    key INTEGER PRIMARY KEY, sx REAL NOT NULL, sy REAL NOT NULL, n INTEGER NOT NULL);
CREATE TABLE IF NOT EXISTS swipe_log (
    id INTEGER PRIMARY KEY AUTOINCREMENT, ts INTEGER NOT NULL, word TEXT NOT NULL,
    first TEXT NOT NULL, outcome INTEGER NOT NULL, geom TEXT NOT NULL, points TEXT NOT NULL);
";

/// Jeden zaznamenany tah. `outcome`: 0 = prijato prvni navrh, 1 = vybrana alternativa,
/// 2 = slovo hned smazano. `points` jsou syrove trojice (x, y, t) tak, jak prisly do decoderu.
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
pub struct SwipeTrace {
    pub ts: i64,
    pub word: String,
    pub first: String,
    pub outcome: i64,
    pub geom: KeyGeom,
    pub points: Vec<f32>,
}

/// Soubor s exportem zaznamu tahu (vstup nastroje `tune`).
#[derive(Debug, Clone, Default, Serialize, Deserialize)]
#[serde(default)]
pub struct SwipeLogFile {
    pub app: String,
    pub version: u32,
    pub swipes: Vec<SwipeTrace>,
}

pub struct Storage {
    dir: Option<PathBuf>,
    conn: Option<Connection>,
    /// Databaze byla poskozena a pri tomhle startu se zalozila nova.
    reset: bool,
}

fn open_db(path: Option<&Path>) -> Option<Connection> {
    let conn = match path {
        Some(p) => Connection::open(p).ok()?,
        None => Connection::open_in_memory().ok()?,
    };
    // WAL + synchronous=NORMAL: zapis jednoho slova trva zlomky ms a neblokuje psani.
    let _ = conn.pragma_update(None, "journal_mode", "WAL");
    let _ = conn.pragma_update(None, "synchronous", "NORMAL");
    conn.execute_batch(SCHEMA).ok()?;
    Some(conn)
}

/// Soubory databaze: hlavni a pomocne (WAL).
fn db_files(path: &Path) -> [PathBuf; 3] {
    ["", "-wal", "-shm"].map(|end| {
        let mut name = path.as_os_str().to_owned();
        name.push(end);
        PathBuf::from(name)
    })
}

fn remove_db(path: &Path) {
    for f in db_files(path) {
        let _ = fs::remove_file(f);
    }
}

/// Odlozi databazi i s pomocnymi soubory; false = hlavni soubor presunout nejde.
fn move_db(from: &Path, to: &Path) -> bool {
    let (from, to) = (db_files(from), db_files(to));
    for i in 1..3 {
        let _ = fs::rename(&from[i], &to[i]);
    }
    fs::rename(&from[0], &to[0]).is_ok()
}

/// Je soubor databaze prokazatelne poskozeny? Jina chyba (plne uloziste, zamek) neni duvod ho odlozit.
fn is_damaged(path: &Path) -> bool {
    if !path.is_file() {
        return false;
    }
    let check = Connection::open(path).and_then(|c| c.query_row("PRAGMA quick_check(1)", [], |r| r.get::<_, String>(0)));
    match check {
        Ok(verdict) => verdict != "ok",
        Err(e) => matches!(e.sqlite_error_code(), Some(ErrorCode::DatabaseCorrupt | ErrorCode::NotADatabase)),
    }
}

/// Prenese z poskozene databaze do nove radky, ktere jdou jeste precist.
fn rescue(bad: &Path, new: &Connection) {
    let Ok(old) = Connection::open(bad) else { return };
    let _ = new.execute_batch("BEGIN;");
    for table in [
        "user_words", "user_bigrams", "user_trigrams", "corrections", "clipboard", "emoji_recent", "macros", "voice_commands",
        "key_calibration", "tap_calibration", "swipe_log",
    ] {
        let Ok(mut read) = old.prepare(&format!("SELECT * FROM {table}")) else { continue };
        let names: Vec<String> = read.column_names().iter().map(|c| c.to_string()).collect();
        let marks = vec!["?"; names.len()].join(", ");
        let sql = format!("INSERT OR IGNORE INTO {table} ({}) VALUES ({marks})", names.join(", "));
        let (Ok(mut write), Ok(mut rows)) = (new.prepare(&sql), read.query([])) else { continue };
        while let Ok(Some(row)) = rows.next() {
            let values: Result<Vec<Value>, _> = (0..names.len()).map(|i| row.get::<_, Value>(i)).collect();
            if let Ok(values) = values {
                let _ = write.execute(params_from_iter(values));
            }
        }
    }
    let _ = new.execute_batch("COMMIT;");
}

impl Storage {
    /// Otevre uloziste v adresari aplikace. Kdyz databaze nejde otevrit,
    /// klavesnice bezi dal jen s daty v pameti (zadny crash).
    pub fn open(dir: &Path) -> Storage {
        let _ = fs::create_dir_all(dir);
        let path = dir.join(DB_FILE);
        let bad = dir.join(BAD_DB_FILE);
        if !is_damaged(&path) {
            let conn = open_db(Some(&path));
            if conn.is_some() && bad.exists() {
                remove_db(&bad);
            }
            return Storage { dir: Some(dir.to_path_buf()), conn, reset: false };
        }
        remove_db(&bad);
        let moved = move_db(&path, &bad);
        let conn = if moved { open_db(Some(&path)) } else { None };
        if let Some(c) = &conn {
            rescue(&bad, c);
        }
        Storage { dir: Some(dir.to_path_buf()), reset: conn.is_some(), conn }
    }

    /// Uloziste jen v pameti (testy).
    pub fn in_memory() -> Storage {
        Storage { dir: None, conn: open_db(None), reset: false }
    }

    pub fn has_db(&self) -> bool {
        self.conn.is_some()
    }

    /// Zalozila se pri tomhle startu nova databaze misto poskozene?
    pub fn was_reset(&self) -> bool {
        self.reset
    }

    // ------------------------------------------------------------------ nastaveni

    /// Nacte nastaveni. Druha hodnota rika, zda soubor existoval a byl platny.
    pub fn load_settings(&self) -> (Settings, bool) {
        let loaded = self
            .dir
            .as_ref()
            .and_then(|d| fs::read_to_string(d.join(SETTINGS_FILE)).ok())
            .and_then(|json| Settings::from_json(&json));
        match loaded {
            Some(s) => (s, true),
            None => (Settings::first_run(), false),
        }
    }

    /// Atomicky zapis (docasny soubor + rename), aby se nastaveni neposkodilo pri padu.
    pub fn save_settings(&self, settings: &Settings) -> io::Result<()> {
        let Some(dir) = &self.dir else { return Ok(()) };
        let tmp = dir.join("settings.json.tmp");
        fs::write(&tmp, settings.to_json())?;
        fs::rename(&tmp, dir.join(SETTINGS_FILE))
    }

    // ------------------------------------------------------------------ osobni slovnik

    pub fn load_user(&self) -> UserDict {
        let mut user = UserDict::new();
        let Some(conn) = &self.conn else { return user };
        if let Ok(mut st) = conn.prepare("SELECT word, count, last_used FROM user_words") {
            if let Ok(rows) = st.query_map([], |r| Ok((r.get::<_, String>(0)?, r.get::<_, u32>(1)?, r.get::<_, i64>(2)?))) {
                for (w, c, t) in rows.flatten() {
                    user.insert_word(&w, c, t);
                }
            }
        }
        if let Ok(mut st) = conn.prepare("SELECT w1, w2, count FROM user_bigrams ORDER BY count DESC") {
            if let Ok(rows) = st.query_map([], |r| Ok((r.get::<_, String>(0)?, r.get::<_, String>(1)?, r.get::<_, u32>(2)?))) {
                for (a, b, c) in rows.flatten() {
                    user.insert_bigram(&a, &b, c);
                }
            }
        }
        if let Ok(mut st) = conn.prepare("SELECT ctx, w, count FROM user_trigrams ORDER BY count DESC") {
            if let Ok(rows) = st.query_map([], |r| Ok((r.get::<_, String>(0)?, r.get::<_, String>(1)?, r.get::<_, u32>(2)?))) {
                for (a, b, c) in rows.flatten() {
                    user.insert_trigram(&a, &b, c);
                }
            }
        }
        if let Ok(mut st) = conn.prepare("SELECT bad, good, count FROM corrections WHERE count > 0 ORDER BY good = '' DESC, count DESC") {
            if let Ok(rows) = st.query_map([], |r| Ok((r.get::<_, String>(0)?, r.get::<_, String>(1)?, r.get::<_, u32>(2)?))) {
                for (a, b, c) in rows.flatten() {
                    // Delsi text (drive i obsah makra) do oprav nepatri.
                    if b.is_empty() || crate::learning::is_learnable(&b) {
                        user.insert_correction(&a, &b, c);
                    }
                }
            }
        }
        user
    }

    /// Provede vic zapisu v jedne transakci (jeden fsync/WAL zapis misto nekolika). Bez databaze jen zavola `f`.
    pub fn batch(&self, f: impl FnOnce()) {
        // Hlidac: kdyz `f` zpanikari nebo COMMIT selze, transakce se vrati (jinak by zustala otevrena
        // a dalsi zapisy by se ztratily v neuzavrene transakci).
        struct Guard<'a> {
            conn: Option<&'a Connection>,
        }
        impl Drop for Guard<'_> {
            fn drop(&mut self) {
                if let Some(c) = self.conn {
                    let _ = c.execute_batch("ROLLBACK;");
                }
            }
        }
        let began = self.conn.as_ref().map(|c| c.execute_batch("BEGIN;").is_ok()).unwrap_or(false);
        let mut guard = Guard { conn: if began { self.conn.as_ref() } else { None } };
        f();
        if let Some(c) = guard.conn {
            if c.execute_batch("COMMIT;").is_ok() {
                guard.conn = None;
            }
        }
    }

    pub fn put_trigram(&self, ctx: &str, word: &str, count: u32) {
        if let Some(conn) = &self.conn {
            let _ = conn.execute(
                "INSERT INTO user_trigrams (ctx, w, count) VALUES (?1, ?2, ?3)
                 ON CONFLICT(ctx, w) DO UPDATE SET count = ?3",
                params![ctx, word, count],
            );
        }
    }

    /// Uceni z oprav; `good` prazdne = slovo bylo smazano.
    pub fn put_correction(&self, bad: &str, good: &str, count: u32) {
        if let Some(conn) = &self.conn {
            let _ = conn.execute(
                "INSERT INTO corrections (bad, good, count) VALUES (?1, ?2, ?3)
                 ON CONFLICT(bad, good) DO UPDATE SET count = ?3",
                params![bad, good, count],
            );
        }
    }

    pub fn put_word(&self, word: &str, count: u32, last_used: i64) {
        if let Some(conn) = &self.conn {
            let _ = conn.execute(
                "INSERT INTO user_words (word, count, last_used) VALUES (?1, ?2, ?3)
                 ON CONFLICT(word) DO UPDATE SET count = ?2, last_used = ?3",
                params![word, count, last_used],
            );
        }
    }

    pub fn put_bigram(&self, w1: &str, w2: &str, count: u32) {
        if let Some(conn) = &self.conn {
            let _ = conn.execute(
                "INSERT INTO user_bigrams (w1, w2, count) VALUES (?1, ?2, ?3)
                 ON CONFLICT(w1, w2) DO UPDATE SET count = ?3",
                params![w1, w2, count],
            );
        }
    }

    pub fn delete_word(&self, word: &str) {
        if let Some(conn) = &self.conn {
            let _ = conn.execute("DELETE FROM user_words WHERE word = ?1", params![word]);
            // Slovo je jen z pismen a apostrofu, ve vzoru LIKE tedy zadny zastupny znak neni.
            let _ = conn.execute(
                "DELETE FROM user_trigrams WHERE w = ?1 OR ctx LIKE ?2 || ' %' OR ctx LIKE '% ' || ?2",
                params![word, word.to_lowercase()],
            );
            let _ = conn.execute(
                "DELETE FROM corrections WHERE bad = ?1 OR good = ?1 OR good = ?2",
                params![word, word.to_lowercase()],
            );
            let _ = conn.execute(
                "DELETE FROM user_bigrams WHERE w2 = ?1 OR w1 = ?2",
                params![word, word.to_lowercase()],
            );
        }
    }

    /// Smaze vic slov najednou se vsim, co na ne odkazuje (jako `delete_word`, ale jednim pruchodem tabulkami).
    pub fn delete_words(&self, words: &[String]) {
        let Some(conn) = &self.conn else { return };
        if words.is_empty() {
            return;
        }
        let run = || -> rusqlite::Result<()> {
            conn.execute_batch("CREATE TEMP TABLE IF NOT EXISTS gone (word TEXT PRIMARY KEY, low TEXT NOT NULL); DELETE FROM gone;")?;
            let mut st = conn.prepare("INSERT OR IGNORE INTO gone (word, low) VALUES (?1, ?2)")?;
            for w in words {
                st.execute(params![w, w.to_lowercase()])?;
            }
            conn.execute_batch(
                "DELETE FROM user_words WHERE word IN (SELECT word FROM gone);
                 DELETE FROM user_trigrams WHERE w IN (SELECT word FROM gone)
                    OR substr(ctx, 1, instr(ctx, ' ') - 1) IN (SELECT low FROM gone)
                    OR substr(ctx, instr(ctx, ' ') + 1) IN (SELECT low FROM gone);
                 DELETE FROM corrections WHERE bad IN (SELECT word FROM gone)
                    OR good IN (SELECT word FROM gone) OR good IN (SELECT low FROM gone);
                 DELETE FROM user_bigrams WHERE w2 IN (SELECT word FROM gone) OR w1 IN (SELECT low FROM gone);
                 DELETE FROM gone;",
            )
        };
        self.batch(|| {
            let _ = run();
        });
    }

    /// Smaze jednoho naslednika (`trigram` = z trojic, `key` je pak kontext dvou slov).
    pub fn delete_follower(&self, trigram: bool, key: &str, word: &str) {
        if let Some(conn) = &self.conn {
            let sql = if trigram {
                "DELETE FROM user_trigrams WHERE ctx = ?1 AND w = ?2"
            } else {
                "DELETE FROM user_bigrams WHERE w1 = ?1 AND w2 = ?2"
            };
            let _ = conn.execute(sql, params![key, word]);
        }
    }

    pub fn clear_user(&self) {
        if let Some(conn) = &self.conn {
            let _ = conn.execute_batch(
                "DELETE FROM user_words; DELETE FROM user_bigrams; DELETE FROM user_trigrams; DELETE FROM corrections;",
            );
        }
    }

    /// Prepise cely osobni slovnik v jedne transakci (po importu).
    pub fn replace_user(&self, data: &Export) {
        let Some(conn) = &self.conn else { return };
        let run = || -> rusqlite::Result<()> {
            conn.execute_batch("BEGIN; DELETE FROM user_words; DELETE FROM user_bigrams; DELETE FROM user_trigrams;")?;
            {
                let mut st = conn.prepare("INSERT OR REPLACE INTO user_words (word, count, last_used) VALUES (?1, ?2, ?3)")?;
                for w in &data.words {
                    st.execute(params![w.word, w.count, w.last_used])?;
                }
                let mut st = conn.prepare("INSERT OR REPLACE INTO user_bigrams (w1, w2, count) VALUES (?1, ?2, ?3)")?;
                for b in &data.bigrams {
                    st.execute(params![b.w1, b.w2, b.count])?;
                }
                let mut st = conn.prepare("INSERT OR REPLACE INTO user_trigrams (ctx, w, count) VALUES (?1, ?2, ?3)")?;
                for t in &data.trigrams {
                    st.execute(params![t.w1, t.w2, t.count])?;
                }
            }
            conn.execute_batch("COMMIT;")
        };
        if run().is_err() {
            let _ = conn.execute_batch("ROLLBACK;");
        }
    }

    // ------------------------------------------------------------------ schranka

    /// Prida text do historie. Vraci false, kdyz se text neuklada (heslo, prazdny, moc dlouhy).
    pub fn clip_add(&self, text: &str, now: i64) -> bool {
        if !clipboard::is_storable(text) {
            return false;
        }
        let Some(conn) = &self.conn else { return false };
        let ok = conn
            .execute(
                "INSERT INTO clipboard (text, created, pinned) VALUES (?1, ?2, 0)
                 ON CONFLICT(text) DO UPDATE SET created = ?2",
                params![text, now],
            )
            .is_ok();
        // Limit MAX_ITEMS nepripnutych polozek: nejstarsi nepripnute pryc (pripnute se nepocitaji).
        let _ = conn.execute(
            "DELETE FROM clipboard WHERE pinned = 0 AND id NOT IN (
                 SELECT id FROM clipboard WHERE pinned = 0 ORDER BY created DESC, id DESC LIMIT ?1)",
            params![clipboard::MAX_ITEMS as i64],
        );
        ok
    }

    /// Smaze nepripnute polozky starsi nez `ttl_minutes`.
    pub fn clip_expire(&self, now: i64, ttl_minutes: u32) {
        if let Some(conn) = &self.conn {
            let cutoff = now - ttl_minutes as i64 * 60_000;
            let _ = conn.execute("DELETE FROM clipboard WHERE pinned = 0 AND created < ?1", params![cutoff]);
        }
    }

    /// Pripnute prvni, pak od nejnovejsich.
    pub fn clip_list(&self) -> Vec<ClipItem> {
        let Some(conn) = &self.conn else { return Vec::new() };
        let Ok(mut st) = conn.prepare(
            "SELECT id, text, created, pinned FROM clipboard ORDER BY pinned DESC, created DESC, id DESC LIMIT ?1",
        ) else {
            return Vec::new();
        };
        let rows = st.query_map(params![(clipboard::MAX_ITEMS + clipboard::MAX_PINNED) as i64], |r| {
            Ok(ClipItem { id: r.get(0)?, text: r.get(1)?, created: r.get(2)?, pinned: r.get::<_, i64>(3)? != 0 })
        });
        match rows {
            Ok(rows) => rows.flatten().collect(),
            Err(_) => Vec::new(),
        }
    }

    /// Pripne / odepne polozku; pripnout jde nejvyse MAX_PINNED polozek (vraci false, kdyz je limit plny).
    pub fn clip_pin(&self, id: i64, pinned: bool) -> bool {
        let Some(conn) = &self.conn else { return false };
        if pinned {
            let count: i64 = conn
                .query_row("SELECT COUNT(*) FROM clipboard WHERE pinned = 1 AND id != ?1", params![id], |r| r.get(0))
                .unwrap_or(0);
            if count >= clipboard::MAX_PINNED as i64 {
                return false;
            }
        }
        conn.execute("UPDATE clipboard SET pinned = ?2 WHERE id = ?1", params![id, pinned as i64]).is_ok()
    }

    /// Texty vsech pripnutych polozek (pro zalohu), od nejnovejsich.
    pub fn clip_pinned_texts(&self) -> Vec<String> {
        let Some(conn) = &self.conn else { return Vec::new() };
        let Ok(mut st) = conn.prepare("SELECT text FROM clipboard WHERE pinned = 1 ORDER BY created DESC, id DESC") else {
            return Vec::new();
        };
        let rows = st.query_map([], |r| r.get::<_, String>(0));
        match rows {
            Ok(rows) => rows.flatten().collect(),
            Err(_) => Vec::new(),
        }
    }

    /// Prida text rovnou jako pripnuty (import zalohy). Vraci true, kdyz je po volani pripnuty.
    pub fn clip_add_pinned(&self, text: &str, now: i64) -> bool {
        if !clipboard::is_storable(text) {
            return false;
        }
        let Some(conn) = &self.conn else { return false };
        let pinned: i64 = conn.query_row("SELECT COUNT(*) FROM clipboard WHERE pinned = 1", [], |r| r.get(0)).unwrap_or(0);
        let existing: Option<i64> = conn
            .query_row("SELECT id FROM clipboard WHERE text = ?1", params![text], |r| r.get(0))
            .ok();
        match existing {
            Some(id) => self.clip_pin(id, true),
            None => {
                if pinned >= clipboard::MAX_PINNED as i64 {
                    return false;
                }
                conn.execute(
                    "INSERT INTO clipboard (text, created, pinned) VALUES (?1, ?2, 1)",
                    params![text, now],
                )
                .is_ok()
            }
        }
    }

    /// Smaze vsechny pripnute polozky (nepripnuta historie zustane).
    pub fn clip_delete_pinned(&self) {
        if let Some(conn) = &self.conn {
            let _ = conn.execute_batch("DELETE FROM clipboard WHERE pinned = 1;");
        }
    }

    pub fn clip_delete(&self, id: i64) {
        if let Some(conn) = &self.conn {
            let _ = conn.execute("DELETE FROM clipboard WHERE id = ?1", params![id]);
        }
    }

    /// Smaze celou historii vcetne pripnutych.
    pub fn clip_clear(&self) {
        if let Some(conn) = &self.conn {
            let _ = conn.execute_batch("DELETE FROM clipboard;");
        }
    }

    // ------------------------------------------------------------------ makra

    pub fn macro_list(&self) -> Vec<Macro> {
        let Some(conn) = &self.conn else { return Vec::new() };
        let Ok(mut st) = conn.prepare("SELECT id, name, text, shortcut FROM macros ORDER BY id") else {
            return Vec::new();
        };
        let out = match st.query_map([], |r| {
            Ok(Macro { id: r.get(0)?, name: r.get(1)?, text: r.get(2)?, shortcut: r.get(3)? })
        }) {
            Ok(rows) => rows.flatten().collect(),
            Err(_) => Vec::new(),
        };
        out
    }

    /// Ulozi makro (id 0 = nove). Vraci false pri prekroceni limitu nebo chybe databaze.
    pub fn macro_save(&self, m: &Macro) -> bool {
        self.macro_save_id(m) > 0
    }

    /// Ulozi makro (id 0 = nove) a vrati jeho id; 0 pri prekroceni limitu nebo chybe databaze.
    pub fn macro_save_id(&self, m: &Macro) -> i64 {
        let Some(conn) = &self.conn else { return 0 };
        if m.id > 0 {
            let ok = conn
                .execute(
                    "UPDATE macros SET name = ?2, text = ?3, shortcut = ?4 WHERE id = ?1",
                    params![m.id, m.name, m.text, m.shortcut],
                )
                .is_ok();
            if ok { m.id } else { 0 }
        } else {
            let count: i64 = conn.query_row("SELECT COUNT(*) FROM macros", [], |r| r.get(0)).unwrap_or(0);
            if count as usize >= crate::macros::MAX_MACROS {
                return 0;
            }
            match conn.execute("INSERT INTO macros (name, text, shortcut) VALUES (?1, ?2, ?3)", params![m.name, m.text, m.shortcut]) {
                Ok(_) => conn.last_insert_rowid(),
                Err(_) => 0,
            }
        }
    }

    pub fn macro_delete(&self, id: i64) {
        if let Some(conn) = &self.conn {
            let _ = conn.execute("DELETE FROM macros WHERE id = ?1", params![id]);
        }
    }

    // ------------------------------------------------------------------ hlasove povely

    pub fn voice_list(&self) -> Vec<VoiceCommand> {
        let Some(conn) = &self.conn else { return Vec::new() };
        let Ok(mut st) = conn.prepare("SELECT id, phrase, action, text FROM voice_commands ORDER BY id") else {
            return Vec::new();
        };
        let out = match st.query_map([], |r| {
            Ok(VoiceCommand { id: r.get(0)?, phrase: r.get(1)?, action: r.get(2)?, text: r.get(3)? })
        }) {
            Ok(rows) => rows.flatten().collect(),
            Err(_) => Vec::new(),
        };
        out
    }

    /// Ulozi povel (id 0 = novy). Vraci false pri prekroceni limitu nebo chybe databaze.
    pub fn voice_save(&self, c: &VoiceCommand) -> bool {
        let Some(conn) = &self.conn else { return false };
        if c.id > 0 {
            conn.execute(
                "UPDATE voice_commands SET phrase = ?2, action = ?3, text = ?4 WHERE id = ?1",
                params![c.id, c.phrase, c.action, c.text],
            )
            .is_ok()
        } else {
            let count: i64 = conn.query_row("SELECT COUNT(*) FROM voice_commands", [], |r| r.get(0)).unwrap_or(0);
            if count as usize >= crate::voice::MAX_COMMANDS {
                return false;
            }
            conn.execute(
                "INSERT INTO voice_commands (phrase, action, text) VALUES (?1, ?2, ?3)",
                params![c.phrase, c.action, c.text],
            )
            .is_ok()
        }
    }

    pub fn voice_delete(&self, id: i64) {
        if let Some(conn) = &self.conn {
            let _ = conn.execute("DELETE FROM voice_commands WHERE id = ?1", params![id]);
        }
    }

    // ------------------------------------------------------------------ prizpusobeni swipe

    pub fn load_calibration(&self) -> Calibration {
        let mut cal = Calibration::default();
        let Some(conn) = &self.conn else { return cal };
        if let Ok(mut st) = conn.prepare("SELECT key, sx, sy, n FROM key_calibration") {
            if let Ok(rows) = st.query_map([], |r| Ok((r.get::<_, i64>(0)?, r.get::<_, f64>(1)?, r.get::<_, f64>(2)?, r.get::<_, u32>(3)?))) {
                for (k, sx, sy, n) in rows.flatten() {
                    if (0..26).contains(&k) {
                        cal.sum[k as usize] = (sx as f32, sy as f32);
                        cal.n[k as usize] = n;
                    }
                }
            }
        }
        cal
    }

    pub fn save_calibration(&self, cal: &Calibration) {
        let Some(conn) = &self.conn else { return };
        let run = || -> rusqlite::Result<()> {
            conn.execute_batch("BEGIN;")?;
            {
                let mut st = conn.prepare("INSERT OR REPLACE INTO key_calibration (key, sx, sy, n) VALUES (?1, ?2, ?3, ?4)")?;
                for k in 0..26 {
                    if cal.n[k] > 0 {
                        st.execute(params![k as i64, cal.sum[k].0 as f64, cal.sum[k].1 as f64, cal.n[k]])?;
                    }
                }
            }
            conn.execute_batch("COMMIT;")
        };
        if run().is_err() {
            let _ = conn.execute_batch("ROLLBACK;");
        }
    }

    pub fn clear_calibration(&self) {
        if let Some(conn) = &self.conn {
            let _ = conn.execute_batch("DELETE FROM key_calibration;");
        }
    }

    // ------------------------------------------------------------------ prizpusobeni klepani

    pub fn load_tap_model(&self) -> TapModel {
        let mut model = TapModel::default();
        let Some(conn) = &self.conn else { return model };
        if let Ok(mut st) = conn.prepare("SELECT key, sx, sy, n FROM tap_calibration") {
            if let Ok(rows) = st.query_map([], |r| Ok((r.get::<_, i64>(0)?, r.get::<_, f64>(1)?, r.get::<_, f64>(2)?, r.get::<_, u32>(3)?))) {
                for (k, sx, sy, n) in rows.flatten() {
                    if (0..26).contains(&k) {
                        model.sum[k as usize] = (sx as f32, sy as f32);
                        model.n[k as usize] = n;
                    }
                }
            }
        }
        model
    }

    pub fn save_tap_model(&self, model: &TapModel) {
        let Some(conn) = &self.conn else { return };
        self.batch(|| {
            for k in (0..26).filter(|&k| model.n[k] > 0) {
                let _ = conn.execute(
                    "INSERT OR REPLACE INTO tap_calibration (key, sx, sy, n) VALUES (?1, ?2, ?3, ?4)",
                    params![k as i64, model.sum[k].0 as f64, model.sum[k].1 as f64, model.n[k]],
                );
            }
        });
    }

    pub fn clear_tap_model(&self) {
        if let Some(conn) = &self.conn {
            let _ = conn.execute_batch("DELETE FROM tap_calibration;");
        }
    }

    // ------------------------------------------------------------------ zaznam tahu

    /// Prida tah do zaznamu a orizne zaznam na poslednich `SWIPE_LOG_MAX` radku.
    pub fn swipe_log_add(&self, ts: i64, word: &str, first: &str, outcome: i64, geom: &str, points: &str) {
        let Some(conn) = &self.conn else { return };
        let _ = conn.execute(
            "INSERT INTO swipe_log (ts, word, first, outcome, geom, points) VALUES (?1, ?2, ?3, ?4, ?5, ?6)",
            params![ts, word, first, outcome, geom, points],
        );
        let _ = conn.execute(
            "DELETE FROM swipe_log WHERE id NOT IN (SELECT id FROM swipe_log ORDER BY id DESC LIMIT ?1)",
            params![SWIPE_LOG_MAX],
        );
    }

    /// Prida hotovy zaznam (import ze zalohy); stejny zapis jako u zivych tahu.
    pub fn swipe_log_add_trace(&self, t: &SwipeTrace) {
        let Ok(geom) = serde_json::to_string(&t.geom) else { return };
        let points = t.points.iter().map(|v| v.to_string()).collect::<Vec<_>>().join(",");
        self.swipe_log_add(t.ts, &t.word, &t.first, t.outcome, &geom, &points);
    }

    pub fn swipe_log_count(&self) -> i64 {
        let Some(conn) = &self.conn else { return 0 };
        conn.query_row("SELECT COUNT(*) FROM swipe_log", [], |r| r.get(0)).unwrap_or(0)
    }

    pub fn swipe_log_clear(&self) {
        if let Some(conn) = &self.conn {
            let _ = conn.execute_batch("DELETE FROM swipe_log;");
        }
    }

    /// Zaznam od nejstarsiho; radky s necitelnou geometrii se preskoci.
    pub fn swipe_log_list(&self) -> Vec<SwipeTrace> {
        let Some(conn) = &self.conn else { return Vec::new() };
        let Ok(mut st) = conn.prepare("SELECT ts, word, first, outcome, geom, points FROM swipe_log ORDER BY id") else {
            return Vec::new();
        };
        let rows = st.query_map([], |r| {
            Ok((
                r.get::<_, i64>(0)?,
                r.get::<_, String>(1)?,
                r.get::<_, String>(2)?,
                r.get::<_, i64>(3)?,
                r.get::<_, String>(4)?,
                r.get::<_, String>(5)?,
            ))
        });
        let out = match rows {
            Ok(rows) => rows
                .flatten()
                .filter_map(|(ts, word, first, outcome, geom, points)| {
                    let geom: KeyGeom = serde_json::from_str(&geom).ok()?;
                    let points = points.split(',').map(|p| p.trim().parse::<f32>()).collect::<Result<Vec<f32>, _>>().ok()?;
                    Some(SwipeTrace { ts, word, first, outcome, geom, points })
                })
                .collect(),
            Err(_) => Vec::new(),
        };
        out
    }

    // ------------------------------------------------------------------ emoji

    pub fn emoji_used(&self, emoji: &str, now: i64) {
        if let Some(conn) = &self.conn {
            let _ = conn.execute(
                "INSERT INTO emoji_recent (emoji, last_used) VALUES (?1, ?2)
                 ON CONFLICT(emoji) DO UPDATE SET last_used = ?2",
                params![emoji, now],
            );
            let _ = conn.execute(
                "DELETE FROM emoji_recent WHERE emoji NOT IN (
                     SELECT emoji FROM emoji_recent ORDER BY last_used DESC LIMIT ?1)",
                params![EMOJI_RECENT_MAX as i64],
            );
        }
    }

    pub fn emoji_recent(&self) -> Vec<String> {
        let Some(conn) = &self.conn else { return Vec::new() };
        let Ok(mut st) = conn.prepare("SELECT emoji FROM emoji_recent ORDER BY last_used DESC LIMIT ?1") else {
            return Vec::new();
        };
        let out = match st.query_map(params![EMOJI_RECENT_MAX as i64], |r| r.get::<_, String>(0)) {
            Ok(rows) => rows.flatten().collect(),
            Err(_) => Vec::new(),
        };
        out
    }
}

/// Export osobniho slovniku jako JSON text.
pub fn export_json(user: &UserDict) -> String {
    serde_json::to_string_pretty(&user.export()).unwrap_or_else(|_| "{}".to_string())
}

/// Nacte export z JSON; `None` pri neplatnem vstupu.
pub fn parse_export(json: &str) -> Option<Export> {
    serde_json::from_str(json).ok()
}

#[cfg(test)]
mod tests {
    use super::*;

    const NOW: i64 = 1_800_000_000_000;

    fn temp_dir(tag: &str) -> PathBuf {
        let d = std::env::temp_dir().join(format!("rb_storage_{}_{}", tag, std::process::id()));
        let _ = fs::remove_dir_all(&d);
        d
    }

    #[test]
    fn settings_created_with_defaults_then_persisted() {
        let dir = temp_dir("settings");
        let st = Storage::open(&dir);
        let (s, existed) = st.load_settings();
        assert!(!existed);
        assert_eq!(s, Settings::first_run());
        let mut changed = s.clone();
        changed.theme = "light".into();
        changed.vibration_ms = 25;
        st.save_settings(&changed).unwrap();
        let (again, existed) = Storage::open(&dir).load_settings();
        assert!(existed);
        assert_eq!(again, changed);
        let _ = fs::remove_dir_all(&dir);
    }

    #[test]
    fn corrupt_settings_fall_back_to_defaults() {
        let dir = temp_dir("corrupt");
        let st = Storage::open(&dir);
        fs::write(dir.join(SETTINGS_FILE), "{{{").unwrap();
        let (s, existed) = st.load_settings();
        assert!(!existed);
        assert_eq!(s, Settings::first_run());
        let _ = fs::remove_dir_all(&dir);
    }

    #[test]
    fn user_words_survive_reopen() {
        let dir = temp_dir("user");
        {
            let st = Storage::open(&dir);
            st.put_word("ahoj", 3, NOW);
            st.put_word("ahoj", 4, NOW + 1);
            st.put_bigram("dobrý", "den", 2);
        }
        let st = Storage::open(&dir);
        let user = st.load_user();
        assert_eq!(user.get("ahoj").unwrap().count, 4);
        assert_eq!(user.next_words("dobrý")[0], ("den".to_string(), 2));
        st.delete_word("ahoj");
        assert!(st.load_user().get("ahoj").is_none());
        drop(st);
        let _ = fs::remove_dir_all(&dir);
    }

    #[test]
    fn clipboard_keeps_100_newest() {
        let st = Storage::in_memory();
        for i in 0..110 {
            assert!(st.clip_add(&format!("položka číslo {i}"), NOW + i));
        }
        let list = st.clip_list();
        assert_eq!(list.len(), 100);
        assert_eq!(list[0].text, "položka číslo 109");
        assert_eq!(list[99].text, "položka číslo 10");
    }

    #[test]
    fn clipboard_rejects_passwords_and_dedups() {
        let st = Storage::in_memory();
        assert!(!st.clip_add("Tr0ub4dor&3", NOW));
        assert!(st.clip_add("stejný text", NOW));
        assert!(st.clip_add("jiný text", NOW + 1));
        assert!(st.clip_add("stejný text", NOW + 2));
        let list = st.clip_list();
        assert_eq!(list.len(), 2);
        assert_eq!(list[0].text, "stejný text");
    }

    #[test]
    fn clipboard_expiry_spares_pinned() {
        let st = Storage::in_memory();
        st.clip_add("stará připnutá", NOW);
        st.clip_add("stará", NOW + 1);
        st.clip_add("nová", NOW + 61 * 60_000);
        let pinned_id = st.clip_list().iter().find(|c| c.text == "stará připnutá").unwrap().id;
        st.clip_pin(pinned_id, true);
        st.clip_expire(NOW + 62 * 60_000, 60);
        let texts: Vec<String> = st.clip_list().into_iter().map(|c| c.text).collect();
        assert_eq!(texts, vec!["stará připnutá", "nová"]);
        st.clip_clear();
        assert!(st.clip_list().is_empty());
    }

    #[test]
    fn clipboard_pinned_limit_100_and_survives_new_items() {
        let st = Storage::in_memory();
        for i in 0..105 {
            assert!(st.clip_add(&format!("pripnuta polozka {i}"), NOW + i));
        }
        let ids: Vec<i64> = st.clip_list().iter().map(|c| c.id).collect();
        let mut pinned = 0;
        for id in &ids {
            if st.clip_pin(*id, true) {
                pinned += 1;
            }
        }
        // Nepripnutych je po pridani max. MAX_ITEMS; pripnout jde 100 celkem.
        assert!(pinned <= 100);
        // Dalsi polozky nesmi smazat pripnute.
        for i in 0..110 {
            assert!(st.clip_add(&format!("nova polozka {i}"), NOW + 1000 + i));
        }
        let list = st.clip_list();
        assert_eq!(list.iter().filter(|c| c.pinned).count(), pinned);
        assert_eq!(list.iter().filter(|c| !c.pinned).count(), 100);
        // Import zalohy: stovka pripnutych se nepretaci.
        for i in 0..150 {
            st.clip_add_pinned(&format!("zalozni polozka {i}"), NOW + 5000 + i);
        }
        assert_eq!(st.clip_pinned_texts().len(), 100);
    }

    #[test]
    fn macros_crud() {
        let st = Storage::in_memory();
        assert!(st.macro_list().is_empty());
        assert!(st.macro_save(&Macro { id: 0, name: "Pozdrav".into(), text: "S pozdravem".into(), shortcut: "mfg".into() }));
        assert!(st.macro_save(&Macro { id: 0, name: "Mail".into(), text: "a@b.cz".into(), shortcut: "@@".into() }));
        let mut list = st.macro_list();
        assert_eq!(list.len(), 2);
        list[0].text = "S přátelským pozdravem".into();
        assert!(st.macro_save(&list[0]));
        assert_eq!(st.macro_list()[0].text, "S přátelským pozdravem");
        st.macro_delete(list[0].id);
        assert_eq!(st.macro_list().len(), 1);
        assert_eq!(st.macro_list()[0].shortcut, "@@");
    }

    #[test]
    fn voice_commands_crud() {
        let st = Storage::in_memory();
        let cmd = |phrase: &str, action: &str, text: &str| VoiceCommand {
            id: 0,
            phrase: phrase.into(),
            action: action.into(),
            text: text.into(),
        };
        assert!(st.voice_list().is_empty());
        assert!(st.voice_save(&cmd("smazat", "delete_word", "")));
        assert!(st.voice_save(&cmd("tecka", "text", ".")));
        let mut list = st.voice_list();
        assert_eq!(list.len(), 2);
        list[1].text = "!".into();
        assert!(st.voice_save(&list[1]));
        assert_eq!(st.voice_list()[1].text, "!");
        st.voice_delete(list[0].id);
        assert_eq!(st.voice_list().len(), 1);
        assert_eq!(st.voice_list()[0].phrase, "tecka");
        // limit poctu
        for i in 0..crate::voice::MAX_COMMANDS {
            let _ = st.voice_save(&cmd(&format!("p{i}"), "enter", ""));
        }
        assert_eq!(st.voice_list().len(), crate::voice::MAX_COMMANDS);
        assert!(!st.voice_save(&cmd("navic", "enter", "")));
    }

    #[test]
    fn trigrams_corrections_and_calibration_persist() {
        let dir = temp_dir("phase3");
        {
            let st = Storage::open(&dir);
            st.put_trigram("jak se", "máš", 3);
            st.put_correction("mas", "máš", 2);
            st.put_correction("blbost", "", 1);
            let mut cal = Calibration::default();
            for _ in 0..10 {
                cal.add(0, 0.2, -0.1);
            }
            st.save_calibration(&cal);
        }
        let st = Storage::open(&dir);
        let user = st.load_user();
        assert_eq!(user.next_after("jak", "se")[0], ("máš".to_string(), 3));
        assert_eq!(user.corrections_from("mas").collect::<Vec<_>>(), vec![("máš", 2)]);
        assert_eq!(user.rejections("blbost"), 1);
        let cal = st.load_calibration();
        assert_eq!(cal.n[0], 10);
        assert!((cal.offset(0).0 - 0.2).abs() < 1e-4);
        st.clear_calibration();
        assert_eq!(st.load_calibration().n[0], 0);
        drop(st);
        let _ = fs::remove_dir_all(&dir);
    }

    #[test]
    fn swipe_log_keeps_newest_1000() {
        let st = Storage::in_memory();
        let geom = crate::layout::Layout::build(1440.0, 1000.0, true, crate::layout::MODE_LETTERS, true, "x").geom();
        let g = serde_json::to_string(&geom).unwrap();
        for i in 0..1005 {
            st.swipe_log_add(i, &format!("slovo{i}"), "prvni", i % 3, &g, "1.5,2.5,0,3,4,16");
        }
        assert_eq!(st.swipe_log_count(), SWIPE_LOG_MAX);
        let list = st.swipe_log_list();
        assert_eq!(list.len(), 1000);
        assert_eq!(list[0].word, "slovo5");
        assert_eq!(list[999].word, "slovo1004");
        assert_eq!(list[0].points, vec![1.5, 2.5, 0.0, 3.0, 4.0, 16.0]);
        assert_eq!(list[0].geom.centers, geom.centers);
        st.swipe_log_clear();
        assert_eq!(st.swipe_log_count(), 0);
    }

    #[test]
    fn emoji_recents_ordered_by_last_use() {
        let st = Storage::in_memory();
        st.emoji_used("😀", NOW);
        st.emoji_used("🐶", NOW + 1);
        st.emoji_used("😀", NOW + 2);
        assert_eq!(st.emoji_recent(), vec!["😀", "🐶"]);
    }

    #[test]
    fn export_import_through_storage() {
        let st = Storage::in_memory();
        let mut user = UserDict::new();
        user.learn("Novák", "pan", NOW);
        let json = export_json(&user);
        let data = parse_export(&json).unwrap();
        st.replace_user(&data);
        let loaded = st.load_user();
        assert_eq!(loaded.get("Novák").unwrap().count, 1);
        assert!(parse_export("nonsense").is_none());
    }

    #[test]
    fn batch_rolls_back_after_panic_and_next_batch_works() {
        let st = Storage::in_memory();
        let r = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
            st.batch(|| {
                st.put_word("zahozene", 1, 1);
                panic!("zamerna chyba v testu");
            });
        }));
        assert!(r.is_err());
        // transakce se vratila: dalsi davka se zacne a zapise
        st.batch(|| st.put_word("ulozene", 1, 1));
        let words: Vec<String> = st.load_user().export().words.into_iter().map(|w| w.word).collect();
        assert!(words.contains(&"ulozene".to_string()));
        assert!(!words.contains(&"zahozene".to_string()));
    }

    #[test]
    fn garbage_database_is_set_aside_once() {
        let dir = temp_dir("garbage");
        fs::create_dir_all(&dir).unwrap();
        fs::write(dir.join(DB_FILE), vec![0x5a; 20_000]).unwrap();
        let st = Storage::open(&dir);
        assert!(st.has_db() && st.was_reset());
        assert!(dir.join(BAD_DB_FILE).exists());
        st.put_word("nove", 3, NOW);
        drop(st);
        // Dalsi start: vse v poradku, odlozeny soubor (jsou v nem osobni data) zmizi.
        let st = Storage::open(&dir);
        assert!(st.has_db() && !st.was_reset());
        assert!(!dir.join(BAD_DB_FILE).exists());
        assert!(st.load_user().get("nove").is_some());
        drop(st);
        let _ = fs::remove_dir_all(&dir);
    }

    #[test]
    fn damaged_page_keeps_readable_rows() {
        let dir = temp_dir("page");
        let st = Storage::open(&dir);
        assert!(st.has_db() && !st.was_reset());
        st.put_correction("mas", "máš", 4);
        st.batch(|| {
            for i in 0..3000 {
                st.put_word(&format!("slovo{i:05}"), 3, NOW);
            }
        });
        drop(st);
        let path = dir.join(DB_FILE);
        let mut bytes = fs::read(&path).unwrap();
        let at = bytes.len() / 4096 / 2 * 4096;
        bytes[at..at + 4096].fill(0xff);
        fs::write(&path, bytes).unwrap();
        let st = Storage::open(&dir);
        assert!(st.has_db() && st.was_reset());
        assert_eq!(st.load_user().corrections_list().len(), 1);
        drop(st);
        assert!(!Storage::open(&dir).was_reset());
        let _ = fs::remove_dir_all(&dir);
    }

    #[test]
    fn delete_words_matches_delete_word() {
        let fill = || {
            let st = Storage::in_memory();
            for w in ["Řeka", "les", "pole"] {
                st.put_word(w, 1, NOW);
            }
            st.put_bigram("řeka", "teče", 1);
            st.put_bigram("les", "Řeka", 1);
            st.put_bigram("les", "pole", 1);
            st.put_trigram("řeka je", "tu", 1);
            st.put_trigram("ta řeka", "tu", 1);
            st.put_trigram("za řekami", "pole", 1);
            st.put_trigram("a pak", "les", 1);
            st.put_correction("reka", "řeka", 1);
            st.put_correction("lex", "les", 1);
            st.put_correction("poke", "pole", 1);
            st
        };
        let (one, many) = (fill(), fill());
        one.delete_word("Řeka");
        one.delete_word("les");
        many.delete_words(&["Řeka".to_string(), "les".to_string()]);
        let (a, b) = (one.load_user(), many.load_user());
        assert_eq!(a.export(), b.export());
        assert_eq!(a.corrections_list(), b.corrections_list());
        assert_eq!(b.export().words.len(), 1);
        assert_eq!(b.export().trigrams.len(), 1);
    }
}
