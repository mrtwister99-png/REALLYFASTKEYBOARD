# Audit celé aplikace (stav k verzi 1.81, 2026-11-30)

Kontrola Rust jádra i Kotlinu proti aktuálnímu kódu, včetně vyhodnocení tří cizích AI recenzí. Žádný z nich neměl Kotlin (v `apk.csv` byly jen
Rust, docs a Gradle), takže jejich tvrzení o Kotlinu jsou domněnky; tady jsem je ověřil v kódu.

**Ověřeno:** `cargo test --lib` (224 testů prošlo), čtení kódu, `diff` kódů `OP_*`. **Neověřeno:** vzhled, animace a gesta na displeji, výkon při
dlouhém psaní, velký osobní slovník (5 000 a víc slov), release build.

## 1. Celkový závěr

- **Architektura drží.** Rust drží logiku a data, Kotlin kreslí a mluví s Androidem; jeden vstupní bod `dispatch`, `unsafe` jen v `jni.rs`, validace nastavení
  v Rustu, geometrie kláves jedna pro kreslení i swipe. Nenašel jsem designovou chybu, kvůli které by se muselo přepisovat.
- **Největší dluh není výkon, ale údržba a „pozdní fáze“**: tiché chyby úložiště, nekontrolovaná verze zálohy, duplicitní kód kolem stylů,
  zastaralé docs a nesouhlasící čísla verzí. Všechno je malé a opravitelné bez zásahu do architektury.
- **Kompaktnost** je v balení (APK asi 10 MB, bez AndroidX, 2 oprávnění), ne v rozsahu funkcí: 125 klíčů nastavení, 5 slotů stylů, mnoho efektů.
  Pro „finální“ stav je správné rozhodnutí vzhled zmrazit (viz [roadmap.md](roadmap.md)).
- Rust ≈ 9 400 řádků, Kotlin ≈ 17 000 řádků (`KeyboardView.kt` 4 478, `Appearance.kt` 2 590, `KeyboardService.kt` 1 941). Kotlin je tedy výrazně větší než
  „tenká slupka“; je to kreslení efektů a obrazovky, ne logika, ale `KeyboardView.kt` je už na hranici udržitelnosti (viz bod 3.9).

## 2. Cizí recenze: s čím souhlasím a s čím ne

| Tvrzení | Verdikt | Proč |
|---|---|---|
| „`OP_*` čísla se rozejdou, generovat je z `ops.json`“ (recenze I, II, III) | **Nesouhlasím s „největším rizikem“** | Hlídá to `OpCodesTest.kt` (čte `lib.rs` i `RustBridge.kt`, porovná všechna čísla, hlídá jedinečnost a chybějící). Rozdíl dnes: jen `OP_DICT_READY` je záměrně jen v Rustu. Generátor by přidal build krok a nic nezlepšil. Docs ale říkaly 1–50, ve skutečnosti je 1–59. |
| „`EXTRA_IS_SENSITIVE` ve schránce zvaž“ (II) | **Zbytečné, už hotovo** | `KeyboardService.kt` (okolo řádku 1934) ignoruje citlivé položky a text, který vypadá jako heslo. |
| „Poškozený `dictionary.bin` → `.expect()` spadne“ (II) | **Nesouhlasím** | `.expect` v `dictionary.rs` je v pomocné funkci pro slovník v paměti (testy). `load_file` vrací `Result`, `OP_LOAD_DICT` vrátí `0`. Kotlin kopíruje slovník přes `.tmp` + přejmenování a razítko verze, takže přerušené kopírování nevadí. |
| „Race u `OP_LOAD_DICT`“ (III) | **Nesouhlasím** | Soubor se čte mimo zámek schválně (psaní tapem funguje i bez slovníku); do `Engine` se vkládá až pod zámkem. Důsledek je jen to, že návrhy a swipe naběhnou později. |
| „Dva zdroje pravdy: `settings.json` a SharedPreferences“ (I, III) | **Částečně** | SharedPreferences je jen záloha, čte se jen když `settings.json` chybí (`RustBridge.init`). Pravdou je vždy Rust. Dokud je to jen tohle, riziko je nízké. |
| „Globální `Mutex<Option<Engine>>` bude brzdit“ (I, III) | **Dnes zbytečné** | Všechno běží na hlavním vlákně a trvá jednotky ms. Řešit až s novým paralelním zdrojem práce (autokorekce na pozadí apod.). |
| „`Storage::batch()` nemá rollback, selhání `COMMIT` se ignoruje“ (III) | **Souhlasím** | `storage.rs:173`: `BEGIN`, `f()`, `COMMIT` bez kontroly. Při panice uvnitř `f()` zůstane transakce otevřená a další `BEGIN` selže, zápisy pak čekají v neuzavřené transakci. Vzácné, ale u „pozdní fáze“ s mnoha daty je to ten typ tichého ztracení učení. |
| „Tiché polykání chyb (33× `let _ =`)“ (III) | **Souhlasím** | Když se DB neotevře, klávesnice běží jen v paměti. **Oprava mé výtky:** stav už O aplikaci ukazuje (`db: ok` / `nedostupna` v `Engine::info`), takže „nikdo se to nedozví“ neplatilo; zbývá jen to, že samotné `let _ =` chyby nehlásí. |
| „`import_backup` nekontroluje `version`“ (III) | **Souhlasím, vysoká priorita** | `lib.rs:667`: kontroluje jen `app`. Před šifrováním a sdílením (viz roadmap) je nutné: odmítnout `version > BACKUP_VERSION`. |
| „Komentář/docs: schránka se nezálohuje, ale `pinned_clips` ano“ (II, III) | **Souhlasím** | Opraveno v docs a v komentáři `backup.rs`. Připnuté položky v záloze **jsou** (a po zavedení šifrování budou chráněné). |
| „JNI: chybí `ExceptionCheck`, `read_bytes` bez stropu, indexy tabulky“ (I, II, III) | **Spíš zbytečné** | Indexy 171/176/200/205/208 jsou pevná část JNI ABI a sedí. `null` z `nativeCall` Kotlin ošetřuje (`?: ""`). Vstupy pocházejí jen z naší aplikace. `ExceptionCheck` po `NewByteArray` by byl levný a bezpečný, ale je to kosmetika. |
| „Verze nesedí: Cargo 1.47.1, Gradle 1.75, audit 1.41“ (II, III) | **Souhlasím** | Navíc commity 1.76 a 1.77 `versionName` nezvedly (zůstává 1.75) a v CHANGELOGu byl 1.65 nad 1.75. CHANGELOG opraven, `versionName` a `Cargo.toml` jsem nechal na tobě (viz bod 4). |
| „`privacy.md` má nedoplněný kontakt“ (II) | **Souhlasím** | Je to tvé rozhodnutí; před Google Play nutné. |
| „`minSdk 33` vyřazuje Android 12“ (III) | **Zbytečná výtka** | Je to vědomé rozhodnutí (build skript to říká); pozor jen na docs, které psaly „Android 12+“ u rozpoznávání v zařízení. |
| „edition 2021, ne 2024“ (III) | **Zbytečné** | Žádný přínos, žádné riziko. |
| „Obří `Settings` (94 → 125+), `STYLE_KEYS` se zapomíná“ (I) | **Souhlasím, levné řešení** | Viz 3.3: jeden test, který zavře celou třídu chyb. |
| „Duplicity: styly v `settings.rs` a `lib.rs`, `put_*` ve `storage.rs`, `fix_*_color`“ (III) | **Souhlasím, střední priorita** | Viz bod 3.4. Nic nespadne, ale oprava jednoho místa a zapomenutí druhého je přesně ta chyba, která se objevuje po půl roce. |
| „Index osobních slov podle prefixu“ (I, III) | **Souhlasím pro „pozdní fázi“** | Viz 3.2; dosud neměřeno na tisících slov. |
| „Záloha šifrovaná“ (II, III) | **Souhlasím, ale jen pro schránku a makra** | Viz [roadmap.md](roadmap.md). Zbytek zůstane čitelný, jak sis přál. |
| „`swipe_log` je skoro biometrika“ (III) | **Spíš zbytečné** | Je opt-in, výchozí vypnuto, maže se, 1 000 záznamů, popsáno v `privacy.md`. |
| „Předsestavený `.so` může být starý“ (III) | **Souhlasím, drobně** | Pravidlo v CLAUDE.md (po buildu zkontrolovat změnu `.so`) to řeší procesem; skutečná pojistka by byl test/CI krok „Rust zdroj novější než `.so` → chyba“. |
| Hodnocení 9/10 architektura, 9/10 výkon (I) | **Přeháněné** | Výkon je změřen jen v nastavení s náhledem, ne při psaní. Bez měření na telefonu nevím. |

## 3. Co jsem našel sám

1. **README a docs porušovaly vlastní pravidlo** z CLAUDE.md o nedokumentování zvláštních částí aplikace: jedna z nich byla vyjmenovaná mezi JVM testy. Odstraněno.
2. **Pozdní fáze (hodně slov)**: osobní slovník se čistí podle stáří (`forget_stale`: jednou použité slovo po 30 dnech, málo používané po 180, vše po roce),
   takže roste omezeně. `predict.rs:378` a `swipe.rs:576` ale při každém dotazu procházejí všechna osobní slova lineárně. Dokud nejsou naměřeny tisíce slov,
   je to jen riziko, ne chyba. Doporučuju: bench s 5 000 / 20 000 slov (`benches/core.rs`), a teprve při překročení rozpočtu index podle prefixu
   (plán v [plan-vykon.md](plan-vykon.md), krok 2). Strop počtu slov (např. 50 000, nejméně používaná pryč) je levná pojistka.
3. **`STYLE_KEYS` a zapomenutý klíč**: existující testy hlídají, že klíče ze seznamu existují, ne že žádné pole vzhledu nechybí. Reflexe v Rustu není, ale jde to
   přes `serde_json::to_value(Settings::default())`: test „každý klíč je buď ve `STYLE_KEYS`, nebo na explicitním seznamu výjimek“. Tím zmizí nejčastější chyba z docs.
4. **Duplicity (pořadí podle užitku):** (a) `style_snapshot` / `share_snapshot` / `with_share` / `overlay` / `with_style` v `settings.rs` a
   `save_style` / `place_pending_style` / `load_style` / `load_default_style` v `lib.rs`; (b) čtveřice `fix_color`, `fix_optional_color`,
   `fix_optional_color_or_rainbow`, `fix_color_or_rainbow`; (c) `put_word` / `put_bigram` / `put_trigram` / `put_correction` a `load_user` ve `storage.rs`.
   Žádná se nemá přepisovat „na čisto“ naslepo: nejdřív test, který zafixuje chování, pak sloučit.
5. **Migrace starých hodnot** (`glow_style`, `tap_effect`, akcent `#F59E0B`, `legacy_hint_xy`, `legacy_style_slots`, `hover_text_color2` a spol., které UI
   už nenabízí): dokud uživatelé mají staré `settings.json`, musí zůstat. Doporučuju je dát na jedno místo s komentářem „od verze X lze smazat“.
6. **Docs byly zastaralé**: počet `OP_*` (50 → 59), počet nastavení (94 → 125 klíčů), počty testů (215 → 221 Rust, 20 → 22 JVM), verze v README (1.47.1 → 1.75),
   chyběly `key_width_dp`, `trail_width_dp`, `trace_text_color(2)`. Opraveno.
7. **Diktování a soukromí**: vyřešeno ve verzi 1.81, diktování používá jen rozpoznávání v zařízení; cesta přes Google a výchozí službu systému je pryč. *Od verze 1.89 neplatí: obě cesty jsou zpět, viz [privacy.md](privacy.md).*
8. **Soukromí – drobnost**: `looks_like_password` nechytí víceslovné heslo ani token delší než 64 znaků; je to vlastnost heuristiky a stojí za jednu větu v `privacy.md`
   (už je tam „hesla a kódy se neukládají“, ale nepřesně).
9. **`KeyboardView.kt` (4 478 řádků)**: kreslení efektů, dotyk, TalkBack a stav v jednom souboru. Po zmrazení vzhledu je vhodná chvíle rozdělit
   (např. dotyk a efekty zvlášť), až bude hotová autokorekce; ne dřív, ať se nemíchají dva druhy změn.
10. **Ověřeno v pořádku:** atomický zápis nastavení, WAL a jedna transakce v `learn()`, `catch_unwind` na obou JNI vstupech, `allowBackup=false`, žádné `INTERNET`,
    žádný `unwrap()` v produkčním kódu mimo testy, žádné `TODO` / `FIXME`.

## 4. Co je opraveno ve verzi 1.81

- Import zálohy odmítne `version > BACKUP_VERSION` (test `import_rejects_newer_backup_version_and_foreign_app`).
- `Storage::batch` vrací transakci při panice nebo selhání `COMMIT` (test `batch_rolls_back_after_panic_and_next_batch_works`).
- Test `every_setting_is_style_or_listed_as_non_style`: každý nový klíč `Settings` musí být ve `STYLE_KEYS` / `SHARE_EXTRA_KEYS`, nebo v `NON_STYLE_KEYS`.
- Diktování jen offline a šifrování maker a připnuté schránky v záloze (viz [roadmap.md](roadmap.md), body 3 a 5).
- Verze sjednocené: `versionName` 1.81, `versionCode` 98, `Cargo.toml` 1.81.0.
- Pozn.: test `saving_a_macro_returns_its_id` používá globální engine a při samostatném spuštění selže i bez mých změn (závisí na pořadí testů); v celé sadě prochází.

Zbývá z původního seznamu: bench osobního slovníku, duplicity, `privacy.md`.

## 5. Původní doporučené pořadí oprav

1. ~~Kontrola `version` zálohy~~ (hotovo 1.81).
2. ~~`ROLLBACK` v `batch`~~ (hotovo 1.81; příznak úložiště už existoval).
3. ~~Test úplnosti `STYLE_KEYS`~~ (hotovo 1.81).
4. ~~Sjednotit verze~~ (hotovo 1.81).
5. Bench osobního slovníku (5 000 / 20 000 slov) a rozhodnutí o indexu a stropu.
6. Duplicity (bod 3.4) po krocích, každý s testem.
7. `privacy.md`: kontakt a přesná věta o diktování po odstranění služeb Google.

Kroky 1–4 jsou hotové ve verzi 1.81; ostatní čekají.
