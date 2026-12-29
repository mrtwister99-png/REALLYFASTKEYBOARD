# Architektura Tomovnice

Tři vrstvy. Rust drží **veškerou logiku a data**, Kotlin jen **kreslí, drží stav obrazovky a mluví s Androidem**, most mezi nimi je jedna funkce.

```
┌────────────────────────── Kotlin (app/) ───────────────────────────┐
│ KeyboardService  ── InputConnection, haptika, diktování, schránka  │
│ KeyboardView     ── Canvas: klávesy, efekty, dotyk, TalkBack       │
│ SuggestionBar, *Panel ─ lišta návrhů, emoji, schránka, povel       │
│ Appearance & spol. ─ obrazovky nastavení, živý náhled              │
│ Settings / Theme ── pohled na JSON nastavení, barvy                │
└───────────────┬────────────────────────────────────────────────────┘
                │ RustBridge.call(OP_xxx, a, b, num)   (UTF-8 bajty)
┌───────────────┴──────────── JNI (jni.rs, jediné `unsafe`) ─────────┐
│ nativeCall(op, byte[], byte[], long) -> byte[]                     │
│ nativeSwipe(float[] body, count, flags) -> byte[]                  │
└───────────────┬────────────────────────────────────────────────────┘
┌───────────────┴──────────── Rust (crates/keyboard-core) ───────────┐
│ lib.rs `dispatch` → Engine: nastavení, rozložení, swipe, slovník,  │
│ predikce, učení, schránka, makra, hlasové povely, záloha, SQLite   │
└────────────────────────────────────────────────────────────────────┘
```

## Rust jádro (`crates/keyboard-core/src`)

| Modul | Co dělá |
|---|---|
| `lib.rs` | Jen seznam modulů a to, co z jádra vidí okolí. |
| `ops.rs` | Kódy `OP_*` (1–72, číslo 64 je volné; shodu s `RustBridge.kt` hlídá JVM test `OpCodesTest`) a příznaky `FLAG_*`. |
| `dispatch.rs` | `dispatch(op, a, b, num)`, jediný vstupní bod pro Kotlin, a sdílený `Engine`. Nikdy nepanikaří; neznámá operace vrací prázdnou odpověď. |
| `engine/` | `Engine` (celý stav): `mod.rs` založení a rozložení, `words.rs` psaní a učení, `looks_api.rs` nastavení a styly, `content.rs` makra, povely, schránka a emoji, `backups.rs` záloha, `swipe_log.rs` záznam tahů, `cleanup.rs` návrhy na pročištění osobního slovníku (nic nemaže). |
| `settings.rs` | struktura `Settings` (182 klíčů, z toho část vnitřních: sloty stylů, přiřazení maker apod.; uživatelská nastavení jsou v [settings.md](settings.md)), výchozí hodnoty, styly 1–5 (`STYLE_KEYS`, `style_slots`). Jediný zdroj pravdy pro nastavení. V `settings/` je kontrola a ořezání hodnot (`validate.rs`), převody ze starších verzí (`migrate.rs`) a testy (`tests.rs`). |
| `layout.rs` | geometrie kláves (CZ QWERTZ / EN QWERTY, čísla, symboly) v pixelech. Kotlin ji jen kreslí a swipe decoder ji používá taky, takže se kreslení a dekódování nemůže rozejít. |
| `swipe.rs` | dráha → 64 bodů → sekvence nejbližších kláves → beam search (šířka 50) přes trie → skóre → top 3 |
| `dictionary.rs`, `charmap.rs` | vestavěný slovník (FST slovo → frekvence, bigramy, trigramy), jednobajtové kódování znaků |
| `predict.rs` | návrhy při psaní, doplnění diakritiky, oprava (edit distance ≤ 2), predikce dalšího slova |
| `learning.rs` | osobní slovník, bigramy a trigramy, opravy, zapomínání |
| `gestures.rs` | smazání slova, posun kurzoru, Caps, schování, pinch, Shift, velká písmena, dvojitá mezera |
| `clipboard.rs`, `emoji.rs` | pravidla schránky (limit, expirace, detekce hesel), kategorie a hledání emoji |
| `macros.rs`, `voice.rs` | makra a zkratky (`{datum}`, `{cas}`), hlasové povely pro diktování |
| `storage.rs` | `settings.json` + SQLite `reallyfast.db` (tabulky `user_words`, `user_bigrams`, `user_trigrams`, `corrections`, `clipboard`, `emoji_recent`, `macros`, `voice_commands`, `key_calibration`, `swipe_log`) |
| `backup.rs` | formát úplné zálohy do jednoho JSON |
| `jni.rs` | hranice JNI, psané ručně bez crate `jni` (jen pět funkcí z tabulky `JNINativeInterface`) |
| `bin/build_dict.rs`, `bin/tune.rs` | sestavení slovníku, offline ladění vah swipe |

### Protokol mostu

`RustBridge.call(op, a, b, num)` pošle `byte[]` v UTF-8 (řetězce, JSON) a `long`, vrátí `byte[]` s odpovědí (nejčastěji JSON nebo řádky
oddělené `\n`). Žádné objekty přes hranici nechodí. Důsledek: nový kus funkcionality v Rustu = nový `OP_*` v `ops.rs`, stejné číslo v `RustBridge.kt`
(`private const val OP_… `), větev v `dispatch` a tenká funkce v `RustBridge`. **Čísla musí sedět**: překlad to nepozná, proto je hlídá `OpCodesTest` (běží v `:app:testDebugUnitTest`; jediná výjimka je `OP_DICT_READY`, který Kotlin nepoužívá).
Swipe má vlastní vstup `nativeSwipe` (pole `float` x, y, t a příznaky).

### Start a životní cyklus

1. `RustBridge.init(context)` (volá `KeyboardService` i obrazovky nastavení; je idempotentní): načte knihovnu, `OP_INIT` s adresářem `filesDir`,
   načte nastavení. Když `settings.json` ještě neexistuje, obnoví ho ze záložní kopie v SharedPreferences.
2. Slovník (`dictionary.bin` z assets) se na pozadí zkopíruje do `filesDir` a načte (`OP_LOAD_DICT`). Psaní tapem funguje hned; návrhy a swipe až po načtení.
3. Po každé změně nastavení a po načtení slovníku se zavolají `RustBridge.listeners` na hlavním vlákně (klávesnice a obrazovky se překreslí).

## Tok nastavení (nejdůležitější cesta v celém projektu)

```
UI řádek (SettingsScreen.update / sliderRow / colorRow …)
   └─ j = RustBridge.settings.edit()  (kopie JSON)  →  j.put(klíč, hodnota)
        └─ RustBridge.setSettings(j)  →  OP_SET_SETTINGS
             └─ Engine.set_settings:  Settings::from_json → validate → uložit settings.json
                  └─ odpověď = platný JSON  →  Settings(JSON) v Kotlinu + kopie do SharedPreferences
                       └─ listeners → KeyboardView.reloadLayout → applyAppearance → updateMetrics → onDraw
```

Hodnotu tedy **vždy rozhoduje Rust** (`validate`): nepovolená volba se nahradí výchozí, číslo se ořízne, barva se opraví nebo vyprázdní. UI se po zápisu
vždy znovu přečte z odpovědi (`refreshers` v `SettingsScreen`), takže zobrazuje to, co je skutečně uloženo.

Náhradní hodnoty v `Settings.kt` (pro čtení JSON) musí být stejné jako výchozí v Rustu; hlídá to test `kotlin_fallbacks_match_rust_defaults` v `settings/tests.rs`. Připravené styly se `slot` načítá jádro (`ready_look`): 0–4 výchozí vzhledy profilů, od 5 styly v `looks.rs`.

## Vykreslení (`KeyboardView`)

- `reloadLayout()` → `OP_LAYOUT` vrátí geometrii kláves → `Key` objekty.
- `applyAppearance()` přečte nastavení do polí (barvy, přepínače, `Theme`) a `updateMetrics()` z nich postaví shadery (přechody kláves, znaků, pozadí, obrysu).
  **Cokoli, co se může spočítat dopředu, se počítá tady, ne v `onDraw`.**
- `onDraw` vykreslí pozadí, klávesy (barva klávesy + efekty po klepnutí: Neon, Glitch, Barvy, Duch, Obvod, Výbuch, na znakových klávesách i na mezerníku; rozsvícení po tahu), obrys, znaky, nápovědy, stopu, bublinu,
  animaci Slovo. Stavy kláves (`pressed`, `passed`, `tapAt`, `passedFadeAt`, `neonAt`, `ghostAt`, `orbitAt`, `popAt`) se mění v dotykové logice; v `onDraw` se jen čtou a časují.
  Dokud něco běží, `onDraw` nastaví `animating = true` a vyžádá další snímek.
- `Theme` (v `Settings.kt`) počítá z nastavení všechny odvozené barvy (`keyPressed`, `popup`, `hint`, `barText` …). Barva textu nad klávesnicí (`barText`) se
  volí podle kontrastu s pozadím (WCAG).
- Duha: hodnota barvy `"rainbow"` se v Rustu povolí jen u vyjmenovaných nastavení; Kotlin ji rozpozná (`Theme.RAINBOW`) a postaví gradient přes `Theme.RAINBOW_COLORS`.

## Obrazovky nastavení

- `SettingsActivity` je hlavní obrazovka (`Home.kt`: profily, hledání v nastavení, rychlé přepínače, čtyři oblasti). Oblasti: `SwipeActivity` (Psaní a gesta), `AppearanceActivity` (Vzhled a rozložení), `ToolsActivity` (Nástroje) a `PrivacyActivity` (Soukromí a systém); záložky společné staví `HubScreen.kt`. `DictionaryActivity`, `MacrosActivity`, `VoiceActivity` a `BackupActivity` jsou záložky oblastí (`SubScreen.setUp` v `Manage.kt` vykreslí hlavičku a lištu záložek). Všechny dědí z `BaseScreen` (`Ui.kt`). Je to jen kód v Kotlinu, žádné layouty.
- Hlavičku oblastí (nadpis, otazníky podle `Hub.helps`, záložky v liště s kouřem) staví `hubHead` v `HubScreen.kt`, a to i pro samostatné obrazovky oblasti (`SubScreen.setUp` s `hub`); ukázku otazníku nastavuje obrazovka přes `onHelp`. Ve všech třech oblastech (Psaní a gesta, Nástroje, Soukromí a systém) karty při přepnutí záložky odjedou do stran (`leaveTo`, `pickTab`, `slideOut`) a nové přijedou (`slideIn`); výběr a otazníky na nové obrazovce navážou na rozběhnutou animaci (`HubHead.start`). Při prvním vstupu přijede hlavička shora a spodek zespoda (`arrive`), při návratu zpět všechno odjede (`depart`, volá ho `onBackRequested`). Zkušební pole dole je `testField`; záložka `dockTab` místo něj ukáže vlastní pohled z `makeDock` (Jazyk: klávesnice, ve které `spotLayoutKey` zabliká to, čeho se volba týká).
- Části `KeyboardView` jsou v rozšiřujících funkcích ve vlastních souborech: vzhled z nastavení `KeyboardAppearance.kt`, kreslení snímku `KeyboardFrame.kt`, načtení kláves `KeyboardLoad.kt`, prsty `KeyboardPointers.kt` a `KeyboardTouch.kt`, TalkBack `KeyboardAccess.kt`, dále `KeyboardTrail.kt`, `KeyboardIcons.kt`, `KeyboardVoice.kt`, `KeyboardDemos.kt` a kreslení v `KeyboardDrawKey.kt` (klávesa), `KeyboardHints.kt`, `KeyboardPopups.kt`, `KeyboardBanners.kt`, `KeyboardWordFx.kt`, `KeyboardMotion.kt` a `KeyboardRowEdit.kt`. Každý efekt po klepnutí má vlastní soubor `Tap*.kt` (spouští se v `TapEffects.kt`), konstanty jsou v `KeyboardConstants.kt` a panely místo kláves stojí na `KeyboardPanel.kt`. Barvy kreslené klávesy (duha, druhé barvy, úspěšné slovo) jsou v `KeyboardColors.kt`, hledání klávesy pod prstem v `KeyboardHit.kt`, stisk a bublina v `KeyboardPress.kt`, poloha nápovědy a znaku v `KeyboardHintPlace.kt`. V `KeyboardView.kt` zůstává stav. Obrazovka Vzhled má v `Appearance.kt` stav a životní cyklus, záložky v `AppearanceTabs.kt`, živý náhled v `AppearancePreview.kt`, texty nápověd v `AppearanceTips.kt`, obsah kategorií v `AppearanceBuilders.kt`, profily v `AppearanceSlots.kt`, editor kláves v `AppearanceEditor.kt`, hlavičku v `AppearanceHeader.kt`, zkušební psaní v `AppearanceTest.kt`, výběr písma v `AppearanceFonts.kt`, ukázky k řádkům v `AppearanceSpot.kt`, náhodný styl v `AppearanceRandom.kt`, nastavování poloh v `AppearanceAdjust.kt` a polohu letícího slova v `AppearanceWordPlace.kt`. Společné chování oken je v `Dialogs.kt`, okna ukázek „?“ mají společný základ `DemoWindow.kt`.
- Tah z mezerníku na horní řadu a zpět (`TripWatch` v `SpaceSelect.kt`, nejvýš `TRIP_MS`) otevře úpravu slova: `ServiceTrip.kt` si před prvním posunem uloží kurzor a neuložené slovo z tahu, po návratu je obnoví a slovo otevře v liště (`startEditWord`, u staršího slova `startEditSpan`).
- Jednoruční režim (`OneHand.kt`): `OneHandFrame` drží lištu, klávesy i panely u jedné strany, gesto pozná `SideDrag` dřív než pinch. Naležato a v jednoručním režimu se obsah kláves násobí `KeyboardView.fit` (`updateFit`) a šířka kláves se počítá poměrem (`fixedKeyWidth`).
- Běžící text v mezerníku kreslí `drawRunningText` a záři po stranách `drawSideGlow` (`KeyboardBanners.kt`); nová hláška má použít je, ne vlastní kopii.
- Informační hlášky jdou přes `notice()` (`Notice.kt`), ne přímo přes `Toast`: s otevřenou klávesnicí proběhnou mezerníkem, jinak se ukáže systémový toast.
- Slovo stylu Text doletí nad klávesnici: kreslí ho `WordOverlay.kt` (PopupWindow nad klávesnicí, na dotyk nereaguje). Cíl počítá `wordLandY` (`word_y` 0 = nad lištou návrhů, 1 = polovina obrazovky); stejnou funkci používá i nastavení polohy.
- `KeyboardService` má psaní, návrhy, hledání a diktování v souborech `ServiceTyping.kt`, `ServiceSuggest.kt`, `ServiceSearch.kt`, `ServiceDictation.kt`; shadery dědí ze `ShaderFx.kt`.
- Offline diktování: `WhisperDictation.kt` (nahrávání, čekání na ticho, přepis), `SpeechModel.kt` (načtení modelu ze souboru; před předáním knihovně ověří SHA-256 a délku, přijme jen nabízený base a small — při změně souborů na stránce je nutné otisky upravit), `WhisperNative.kt` a `app/src/main/cpp` (JNI a whisper.cpp v1.9.6, jen CPU; na arm64 dvě varianty knihovny). Model není součástí APK.
- **`AppearanceMotion.kt`** řídí příjezd a odjezd Vzhledu, přepínání jeho záložek a výměnu náhledu při změně profilu. **`SlotLight.kt`** přitom vede světlo po dlaždicích profilů (Vzhled i úvod). **`TabScroll.kt`** je rolovací obsah všech rozcestníků; vodorovný tah v něm přepne na sousední záložku.
- **`Appearance.kt`** (s `AppearanceTabs.kt`) skládá záložky Styly, Tvar, Barvy, Efekty (Po klepnutí a Swipe s částmi Ocas, Stopa a Úspěšné slovo), Klávesy a Waiting; obsah staví `buildStyles`, `buildShape`, `buildColorStates`, `buildTapFx`, `buildTail`, `buildTrace`, `buildWord`, `buildCatKeys` a `buildCatWaiting` (`AppearanceBuilders.kt`). Výběry jedné možnosti jsou lišta `StateBar.kt` (i `choiceRow`) s kouřem (`SmokeFx.kt`) jen ve vybraném dílu; cestou mezi díly je tmavě červený. Neonový obrys vybraného dílu kreslí `SmokeLayout.drawNeon`. Šum kouře je předpočítaná dlaždice, `SmokeLayout` ho překresluje asi 30× za sekundu, jen dokud je lišta vidět. Pevné barvy aplikace jsou v `AppColors` (`Ui.kt`). Zvuky kláves 2 a 3 přehrává `KeyClicks.kt` (`res/raw/key2_*.wav` nahrávka, `key3_*.wav` syntéza; seznam hodnot je `SOUND_STYLES` v `settings.rs`). Zvuky posuvníků, přepínačů a výběrů hraje `UiSounds.kt` (`res/raw/ui_*.wav`). Hlavní záložky kreslí `NeonTabs.kt` (jeden blok o dvou řadách, stejný kouř i neon), posuvníky mají `JellyThumb.kt`. Kouř má na Androidu 12 a starším jednoduchou náhradu bez shaderu. Profily 1–5 jsou připnuté nahoře. Po „Obnovit profil“ se automaticky neukládá, dokud uživatel něco nezmění.
  Dole je živý náhled (`KeyboardView` v režimu `preview`), který ukazuje každou změnu; `onSettingUpdated` spouští krátké ukázky (`demoNeon`, `demoSwipe`, …).
  Součástí je editor klávesy (bublina), nastavování polohy znaku a nápovědy, výběr kláves k prohození a přiřazení maker.
- Stavební prvky: `switchRow`, `valueSwitchRow`, `sliderRow`, `choiceRow`, `colorRow` (s barevným kolem, volitelně „Výchozí“ a „Duha“, volitelně `dependsOn`),
  `buttonRow`, `navRow`, `confirmDialog`.
- **Zápisy do SQLite**: `Engine::learn()` zapisuje slovo, bigram, trigram a opravu v jedné transakci (`Storage::batch`; s `ROLLBACK` při panice nebo selhání `COMMIT`). Poškozenou databázi `Storage::open` pozná (`PRAGMA quick_check`), odloží ji jako `reallyfast.db.bad`, založí novou a přenese řádky, které jdou přečíst; odložený soubor smaže další start. Když se databáze neotevře vůbec, klávesnice běží jen v paměti. Obojí se uživateli jednou oznámí a stav je vidět v O aplikaci (`db: OK` / `db: nedostupná`).
- **Import** (záloha, slovník, záznam tahů) je cizí vstup: soubor nejvýš 15 MB, v jádru stropy na slova, kontexty, následníky, opravy i délku tahu. Čtení, import i export běží přes `inBackground` mimo hlavní vlákno.
- **Styly 1–5**: pole `style_slots` v nastavení; ukládání a načítání dělá Rust (`OP_STYLE_SAVE` / `OP_STYLE_LOAD`), takže seznam klíčů vzhledu (`STYLE_KEYS`) existuje jen na jednom místě.
  Klíče, které do stylu patří, se přidávají do `STYLE_KEYS` (jinak se nový vzhledový prvek do stylů neuloží).

## Ukázky a bod prstu

- Okna „?“ staví `showDemoDialog` (`DemoStage.kt`): ukázky hraje scéna se skutečnou klávesnicí, u položek v `screens` kopie obrazovky (`ScreenDemoView`). Panel schránky v ukázce je skutečný `ClipboardPanel` s vymyšlenými položkami (`sample`), historie uživatele se nedotkne. Úprava kláves (`KeysTutorial.kt`) mění jen klávesy ukázky (`relabel`), ne nastavení; ukázka barev (`ColorsTutorial.kt`) přepíná části tahu přes `sampleOnly` a vypnuté části zapíná jen ve své kopii nastavení (`look`).
- Bod prstu má jedno kreslení (`drawFinger` v `DemoStage.kt`): plná tečka, klepnutí s kruhem a držení (tečka v bílém kolečku). Používá ho `DemoDot` (okna ukázek, výběr efektu) i `KeyboardView` přímo na klávesnici.
- Smyčky náhledu v Po klepnutí a Swipe jsou `demoFingerTap` / `demoFingerSwipe` (`KeyboardDemos.kt`): běží po snímcích přes `demoToken`, po zvednutí prstu čekají, až doběhnou animace (`demoBusy`), a pak zavolají `onDone`. `RowSample.kt` používá totéž na jedné řadě kláves se slovem TOMOVNICE (`KeyboardView.sampleRow`) a se `sampleOnly` kreslí jen vybranou část tahu; je nahoře ve Swipe i v oknech výběru (`Picker.kt`).
- Ocas předchozího tahu, který ještě dojíždí, naváže na nový (`TailChase.kt`): stará dráha, oblý most a vzorky nového tahu tvoří jednu křivku a hlava po ní dožene prst. Zásobník `samples` pro rozpoznání slova se přitom nemění.
- Animace po tahu se navzájem nepřerušují (`KeyboardRuns.kt`): ocas, jiskry, čára Kreslení, kouř, vlna na klávese i animace úspěšného slova mají předem připravená místa pro několik tahů. Nový tah si vezme volné (jinak nejstarší), starý ve svém doběhne. Co na jedné klávese nejde naráz (poskok Domina, otočení písmene), počká ve frontě; letící slovo uvolní místo dalšímu dřívějším zmizením.
- Ocas za prstem (`KeyboardTrail.kt`) se počítá z časů vzorků: konec je tam, kde byl prst před `TAIL_DELAY_MS` × délka ocasu, takže po zastavení nebo zvednutí dojíždí. Ocasy Neonový, Stuha a Blesk (`TrailMesh.kt`) jsou jeden pás trojúhelníků s barvou v každém bodě (`drawVertices`, od Androidu 10).

## Písma

`KeyFonts.kt` nabízí soubory z `app/src/main/assets/fonts`. Aspoň dva soubory `Název-Tloušťka.ttf` (`Light`, `Regular`, `Bold`…) tvoří jedno písmo `Název`; jeho řez se vybírá podle `label_weight` / `digit_weight`. Znaky, které písmo nemá (např. háčky a čárky), se kreslí písmem Oxanium (`KeyFonts.load`, od Androidu 10). Licence přibalených písem je v `NOTICE`.

Vlastní písmo (`key_font` = `user:<soubor>`) leží ve `filesDir/fonts`. `KeyFonts.importUser` ho načte ze systémového výběru souboru (nejvýš 10 MB), `FontFile.inspect` ověří, že je to `.ttf` / `.otf`, a zjistí chybějící znaky, a ještě před uložením se písmem zkušebně kreslí. Klávesnice si ho pamatuje podle času a délky souboru; chybějící nebo vadný soubor znamená systémové písmo. Do kódu designu ani do zálohy se soubor nedostává.

## Makra a obrázky

- Texty maker jsou v SQLite (`macros`), na klávesy se přiřazují jen na podržení přes `key_macros_hold` – klíč je původní znak pozice a za ním případně pořadí v nabídce (1–4), hodnota id makra; nabídku ze znaků (`key_alts`) a maker skládá `mergeHold` v `HoldItems.kt` (starší `key_macros` na klik se při ověření nastavení přesunou na podržení).
- Obrázek makra patří **makru**, ne klávese: mapa `macro_faces` (id makra → 0 čtyřlístek, 1 srdce, 2 káry, 3 piky, 4 kříže, 5 vločka, 6 diamant, 7 lebka), volí se v editoru makra. Číslo i pořadí
  musí sedět mezi `MACRO_FACES` (`settings.rs`), `MacroFaces.IMAGES` (`Manage.kt`) a `faceBitmaps` (`KeyboardView.kt`).
- Smazání makra (`RustBridge.deleteMacro`) smaže i jeho přiřazení klávesám a jeho obrázek.

## Záloha

`OP_BACKUP_EXPORT` / `OP_BACKUP_IMPORT` (`backup.rs`, `Engine::export_backup` / `import_backup`). `BACKUP_VERSION` je 2 (od 1.81: zálohy mohou nést šifrovanou část; starší aplikace, která kontroluje verzi, takovou zálohu odmítne místo tichého zahození maker). Záznam tahů má vlastní `SWIPE_LOG_VERSION`.

**Šifrování (od 1.152, `SealedBackup.kt`):** pole `user`, `corrections`, `swipe_log`, `calibration`, `pinned_clips`, `voice` a `macros` se přesunou do `sealed` `{"v":3, "iv", "data", "password":{"kdf":"argon2id","m","t","salt","iv","key"}, "words":{"salt","iv","key"}}`. Data šifruje náhodný klíč (AES-256-GCM, javax.crypto); ten je uložen pod klíčem z hesla (Argon2id v Rustu, `OP_BACKUP_KEY`, bez zámku jádra) a pod klíčem z 12 slov (SHA-256; slova mají 128 bitů). AAD dat obsahuje otisk čitelné části v jednotném zápisu, takže se pozná její úprava. Formáty 1 a 2 (PBKDF2, jen heslo) jde dál otevřít. 12 slov (`RecoveryWords.kt`, seznam `assets/recovery-words.txt` se nikdy nemění) drží telefon zašifrované klíčem z Android Keystore (`WordsVault.kt`). Před importem se ukládá snímek stavu (`before-import.json`); vrácení dělá `OP_BACKUP_REPLACE`. Import z cizího souboru nikdy nepřepne `voice_engine` na službu telefonu.
Při obnově dostávají makra nová id; přiřazení klávesám a obrázky se na ně přepíšou (zálohám bez maker zůstane přiřazení v telefonu).
Jazyk aplikace (`UiLang`) a otevření kategorie IV drží Kotlin; do zálohy je doplní `Backup.kt` (patří k části „Nastavení a vzhled“), starší zálohy je nenesou a nic nemění.
Profily (`style_slots`) ze zálohy **přepíší** profily v telefonu. Když se liší, Kotlin před obnovou nabídne, které vlastní profily ponechat, ukáže náhled profilů ze zálohy (`OP_BACKUP_SLOTS`) a nechá vybrat, které se nenahrají (`ProfilePlan`); výsledné sloty dosadí do zálohy ještě před importem. Zálohy bez pole `style_slots` (starší verze) sloty stylů v telefonu **zachovají**. Nepřipnutá schránka a nedávná emoji se nezálohují záměrně; **připnuté položky schránky v záloze jsou** (pole `pinned_clips`). Záloha nese `version` (`BACKUP_VERSION`); import odmítne cizí `app` i zálohu s `version` vyšší než `BACKUP_VERSION` (vrací `-1`, nic se nezmění); chybějící `version` (nejstarší zálohy) projde.

## Jak přidat nové nastavení (podrobně)

Příklad: nová barva `foo_color` (volitelná, výchozí prázdná, patří do vzhledu úrovně 2).

1. **`settings.rs`**
   - pole `pub foo_color: String` ve `struct Settings` s komentářem `///`;
   - výchozí hodnota `foo_color: String::new()` v `base_default()`;
   - v `validate_fields()`: `fix_optional_color(&mut self.foo_color);` (nebo `fix_optional_color_or_rainbow`, `fix_color`, `clamp`, kontrola výběru);
   - je-li to vzhled: přidat `"foo_color"` do `STYLE_KEYS`.
2. **Test** v `settings/tests.rs`: výchozí hodnota, ořezání špatné hodnoty, kulatá cesta `Settings::from_json(&s.to_json()) == s`,
   `STYLE_KEYS.contains(..)`. Spustit `cargo test --lib`. (Existující testy `style_keys_exist_and_default_slots_are_full` a `style_slots_are_normalized` hlídají, že klíče ze `STYLE_KEYS` skutečně existují.)
3. **`Settings.kt`**: `val fooColor: String get() = json.optString("foo_color", "")`.
4. **Použití**: pro vzhled `KeyboardView.applyAppearance()` (načíst do pole, případně sestavit shader v `updateMetrics()`) a kreslení v `onDraw` (bez alokací).
5. **UI řádek** v `AppearanceBuilders.kt`: `colorRow(box, R.string.foo_color, "foo_color", allowAuto = true)` ve funkci příslušné záložky;
   pro barvy doplnit `autoColor` v `SettingsScreen.kt` (barva, která se v kole ukáže u „Výchozí“); v `onSettingUpdated` přidat klíč k ukázce v náhledu.
6. **Řetězce** `foo_color` (a případně `foo_color_hint`) do `values/strings.xml` a `values-en/strings.xml`.
7. **Build** (`./gradlew.bat :app:testDebugUnitTest :app:assembleDebug`) a kontrola, že se `jniLibs/*/libkeyboard_core.so` změnilo.
8. **Dokumentace**: řádek do [settings.md](settings.md), věta do [CHANGELOG](../CHANGELOG.md).

Nejčastější chyby: zapomenutý klíč ve `STYLE_KEYS`; česky bez anglického řetězce; alokace v `onDraw`; nezměněné `.so` (nové klíče by se tiše zahazovaly);
změněné číslo `OP_*` jen na jedné straně.

## Ostatní drobnosti

Další dokument: [mereni-1.86.md](mereni-1.86.md) (měření plynulosti na telefonu).

Menší doplňkové moduly (`Lantern.kt`, `Tide.kt`, `Shoal.kt`) mají záměrně neutrální pojmenování a nejsou součástí uživatelské dokumentace.
Pravidla pro jejich údržbu jsou v [CLAUDE.md](../CLAUDE.md).
