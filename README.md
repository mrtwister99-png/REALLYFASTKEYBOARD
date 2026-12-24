# Tomovnice – offline rychlá swipe klávesnice

Klávesnice pro Android s psaním tahem prstu přes písmena, česko-anglickým slovníkem, makry, diktováním
a velmi podrobným přizpůsobením vzhledu. Logika je v Rustu (`crates/keyboard-core`), Kotlin je tenká slupka
(`InputMethodService`, Canvas, haptika). Žádná reklama, žádná telemetrie; aplikace nemá přístup k internetu.
Internet se může týkat **jen diktování přes službu telefonu (Google), a jen když si ho uživatel sám zapne**: odchází při něm pouze zvuk. Nic dalšího z toho, co píšeš nebo máš
v klávesnici uložené, se nikam neposílá.
Oprávnění: `VIBRATE` a `RECORD_AUDIO` (jen pro diktování).

**Autor:** Tomáš Pavlíček, loyo.gruup@gmail.com

**Stav:** verze **1.239** (`versionName` v `app/build.gradle.kts`). Funkce a vzhled se dál ladí. Pokryto 277 testy Rustu
a 62 JVM testy; plynulost kreslení změřena na telefonu ([docs/mereni-1.86.md](docs/mereni-1.86.md)). Novější změny vzhledu zatím nejsou na telefonu systematicky vyzkoušené (viz [Známé limitace](#10-známé-limitace)).

Běží na **Androidu 8.0 a novějším** (64bit i 32bit procesory ARM). Efekty kláves kreslí od Androidu 13 shadery, na starším je nahrazují jednodušší tvary.

**Diktování:** ve výchozím stavu je vypnuté. V nastavení Hlas se vybírá offline model Whisper nebo služba telefonu.
Model není v APK: uživatel si ho stáhne prohlížečem (base asi 60 MB, small asi 190 MB) a načte ze souboru; přijme se jen soubor se správným otiskem SHA-256. Nativní knihovna se překládá
z `app/src/main/cpp` (whisper.cpp v1.9.6), k sestavení je potřeba NDK 27.1 a CMake 3.22.1 z Android SDK.

Identifikátor balíčku je `cz.reallyfast`, zobrazovaný název je „Tomovnice“ (dřív reallyFAST; identifikátor zůstal, aby šla aplikace aktualizovat).
Pokud máš v telefonu starší build „RustBoard“ (`cz.rustboard`), odinstaluj ho – systém ho bere jako jinou aplikaci.

## Dokumentace

| Soubor | Pro koho a o čem |
|---|---|
| [docs/user-guide.md](docs/user-guide.md) | Uživatelský návod: psaní tahem, diktování, makra, schránka, vzhled |
| [docs/sharing-web.md](docs/sharing-web.md) | Sdílení odkazem: stránka a `assetlinks.json` na webu |
| [docs/mereni-1.86.md](docs/mereni-1.86.md) | Měření plynulosti na telefonu a závěry z něj |
| [docs/settings.md](docs/settings.md) | Seznam nastavení (148 klíčů ve struktuře): klíč, výchozí hodnota, rozsah, kde je v aplikaci |
| [docs/architecture.md](docs/architecture.md) | Architektura: Rust jádro ↔ JNI ↔ Kotlin, kam co patří, jak přidat nové nastavení |
| [docs/privacy.md](docs/privacy.md) | Zásady ochrany soukromí; veřejně na <https://mrtwister99-png.github.io/tomovnice-privacy/> |
| [docs/licence.md](docs/licence.md) | Licence cizích písem, dat a knihoven a co ještě ověřit před vydáním |
| [docs/obchodplayroad.md](docs/obchodplayroad.md) | Cesta do obchodu Google Play: co je hotové, co chybí a v jakém pořadí |
| [docs/todo-play.md](docs/todo-play.md) | Finální seznam úkolů před vydáním do Google Play |
| [docs/play-store.md](docs/play-store.md) | Texty a grafika pro stránku v Google Play (česky a anglicky) |
| [CHANGELOG.md](CHANGELOG.md) | Historie verzí, jedna věta za verzi |
| [CLAUDE.md](CLAUDE.md) | Pravidla projektu pro vývoj (styl kódu, testy, commity) |

## 1. Otevření v Android Studiu

1. Android Studio → **File > Open** → vyber tuto složku (root projektu).
2. Počkej na Gradle sync (Gradle 8.14.3, AGP 8.11.0, Kotlin 2.1.20, compileSdk 36, JDK 17+).
3. Nic dalšího není potřeba: přeložené Rust knihovny jsou v `app/src/main/jniLibs/`
   a slovník v `app/src/main/assets/dictionary.bin`.

Pokud je na PATH `cargo` + `cargo-ndk` a v SDK je NDK, Gradle před buildem Rust jádro sám přeloží
znovu (jen když se změnil Rust kód) a přepíše `jniLibs/*/libkeyboard_core.so`. Vypnutí: do `gradle.properties`
přidej `reallyfast.buildRust=false`. Přeložené `.so` jsou součástí repozitáře, takže po změně Rustu patří
do stejného commitu jako zdrojáky.

## 2. Sestavení APK

**Build > Build App Bundle(s) / APK(s) > Build APK(s)**

Výsledek: `app/build/outputs/apk/debug/app-debug.apk` (release cca 18 MB).
Z příkazové řádky: `gradlew.bat :app:assembleDebug` (release: `:app:assembleRelease`; podepisuje se klíčem z `release.keystore`, `release.storePassword`, `release.keyAlias`, `release.keyPassword` v `local.properties`; bez nich release selže, nepodepisuje se debug klíčem).

## 3. Instalace do telefonu

1. Připoj telefon kabelem a přetáhni `app-debug.apk` do telefonu (např. do složky Download).
2. V telefonu otevři soubor v aplikaci Moje soubory a potvrď instalaci
   (při prvním použití povol „Instalovat neznámé aplikace“ pro Moje soubory).
   Alternativa: `adb install -r app/build/outputs/apk/debug/app-debug.apk`.

## 4. Povolení klávesnice

Nejrychleji: otevři aplikaci **Tomovnice** → *1. Povolit klávesnici v systému* → *2. Vybrat Tomovnici jako aktivní*.
Nahoře je velké barevné pole se stavem: zelená ✓ = aktivní klávesnice, oranžový ! = povolená, ale nevybraná,
červený ✕ = zatím nepovolená.

Ručně: **Nastavení > Systém > Jazyky > Klávesnice na obrazovce** (na One UI:
**Nastavení > Obecná správa > Seznam klávesnic a výchozí**) → zapni Tomovnici → nastav jako výchozí.
Android zobrazí standardní varování pro klávesnice třetích stran; Tomovnice nemá oprávnění k internetu,
takže nic odeslat nemůže.

## 5. Co klávesnice umí

| Oblast | Funkce |
|---|---|
| Tap | CZ QWERTZ / EN QWERTY, Shift (tap = jedno písmeno, double tap = Caps Lock), dlouhý stisk = diakritika (a→á, e→é ě, u→ú ů …), zrychlující se backspace, psaní dvěma palci |
| Swipe | 64 bodů, beam search (šířka 50) přes trie, skóre 0.6 geometrie + 0.25 jazyk + 0.15 osobní frekvence, 3 návrhy, diakritika se doplní sama, citlivost 0.5–1.5 |
| Návrhy | doplňování slova, oprava překlepů (edit distance ≤ 2; automaticky jen u neznámého slova s jasnou opravou, jde vypnout), doplnění diakritiky, predikce dalšího slova z bigramů a trigramů |
| Učení | osobní slovník v SQLite (počet + čas použití), osobní bigramy a trigramy, zapomínání, vypínač; samostatná obrazovka Osobní slovník: ruční přidání slova, hledání, mazání, export/import JSON |
| Učení z oprav | když po swipe vybereš jinou alternativu nebo slovo hned smažeš, klávesnice si to zapamatuje a chybné slovo příště nabídne níž |
| Přizpůsobení swipe | z potvrzených tahů se učí, kudy prstem skutečně jezdíš, a posouvá si středy kláves (lze vypnout a smazat) |
| Gesta | tah vlevo z ⌫ = smazat slovo, tah po mezerníku = kurzor (rychlý švih = o slovo), podržený mezerník = označování po slovech (do stran) a po řádcích (nahoru a dolů), švih nahoru = Caps, švih dolů = schovat, pinch = výška; vše vypínatelné |
| Jazyk | podrž ?123 a klepej na „Jazyk“: čeština → english → automaticky |
| Rychlé přidání slova | tlačítko + vlevo v liště návrhů přidá rozepsané nebo poslední slovo do osobního slovníku |
| Makra a zkratky | tlačítko makra (malá brokovnice) otevře seznam vlastních textových bloků; makro se zkratkou se vloží i napsáním zkratky a mezery (`mfg` → „S pozdravem“); v textu lze použít `{datum}` a `{cas}`; makro lze přiřadit i přímo klávese (na podržení, i hned při jeho tvorbě) a každé má vlastní obrázek |
| Diktování | ve výchozím stavu vypnuté, zapíná se v nastavení Hlas (offline model Whisper, nebo služba telefonu); spouští ho podržení Enteru nebo tlačítko s mikrofonem; po každé promluvě se pozastaví a pokračuje se ▶; křížek ho ukončí; vlastní hlasové povely (smazat slovo, nový řádek, vložit text …) |
| Rychlá nabídka | podržení `?123`: schránka, nastavení klávesnice |
| Schránka | historie 100 položek, automatické mazání (výchozí 60 min), připnutí, smazání všeho, hesla a kódy se neukládají; podržením ikony v liště a tažením nahoru se zkopírovaný text přetáhne na místo vložení (v aplikacích, které přetažení textu přijímají) |
| Emoji | podržením tlačítka maker; nedávné, smajlíci, zvířata, jídlo, aktivity, symboly + hledání podle názvu (česky i anglicky) |
| Úprava kláves | v nastavení lze na libovolnou klávesu dát jiný znak, nabídku znaků pro dlouhý stisk nebo makro a prohodit ?123/Enter a Shift/⌫ (vždy s potvrzením Ano/Ne) |
| Záloha a obnova | s heslem (citlivé šifrované, heslo nebo 12 slov) nebo bez hesla, vše nebo jednotlivě, volba které profily ponechat, náhled a vrácení, ukázky pod „?“ |
| Záznam tahů | volitelný, ve výchozím stavu vypnutý; ukládá dráhy tahů s potvrzenými slovy pro ladění vah (nástroj `tune`) |
| Přístupnost | TalkBack (popis každé klávesy), S Pen (hover nic nestiskne), landscape, split screen |

**Ghost mode:** dvojklep na tlačítko maker (dalším se vypne) – 5 minut se z psaní nic nezaznamenává (učení, slovník, historie schránky, nedávná emoji, záznam tahů). V mezerníku běží odpočet, okraje jsou tmavě fialové, začátek i konec ohlásí tři zabrnění.

### Vzhled a nastavení

*Vzhled a rozložení* má kategorie, každá až se třemi úrovněmi (**I–III**), a pod seznamem živý náhled klávesnice:

| Kategorie | Co v ní je |
|---|---|
| Rychlé nastavení | připravené styly (Default, Amber, Paper, Black&white, Easy, Night, We cute, Go for it!, No way!), výška kláves, řada čísel, velikost znaků, barva kláves, pozadí a akcentu; nad ním automatické ukládání |
| Základní | jazyk, rozložení, oddělovač, stín, obrys speciálních kláves, tlačítko maker + smajlíci, písmo |
| Velikosti a pozice | výška, šířka, zaoblení, velikosti, mezery, tloušťka, polohy a posun řad |
| Barvy | první barvy, druhé barvy (přechody, duha), barvy číslic |
| Po klepnutí | žádná / Neon / Glitch / Barvy / Duch / Obvod / Výbuch / Řez / Plazma a jejich barvy |
| Swipe | ocas za prstem (čára, čárkovaná, vlnitá, pixely, oheň; šířka, délka, barvy), stopa na klávesách, animace po úspěšném slově (Neon / Výplň / Text / Otočení písmen / Pixelious; u Textu se nastavuje, kam slovo doletí) |
| Konfigurace klávesnice | vlastní znaky, nabídka při podržení, makra na klávesách, prohození kláves |

Klávesy jsou ve výchozím stavu **bez výplně a obrysu**; vyplní je zvolená *Barva kláves* (Barvy I). Vzhled i rozložení se ukládají do
**profilů 1–5** (automaticky, nebo tlačítkem Uložit). Úplný seznam voleb je v [docs/settings.md](docs/settings.md).

Vzhled jde poslat kódem (`NICE1-…`, starší `TOMO1-…` a `FAZT1-…` se dál berou), QR kódem nebo odkazem a kódy se dají sdílet i ve [veřejné galerii](https://galerie.totujestenebylo.cz);
otevře ji řádek **Galerie vzhledů** na hlavní obrazovce (i tlačítko v Záloze a obnovení) (v prohlížeči, aplikace sama internet nemá).

## 6. Struktura

```
app/                               Android aplikace (Kotlin, bez AndroidX)
  src/main/java/cz/reallyfast/
    KeyboardService.kt             InputMethodService, životní cyklus, psaní do InputConnection, haptika
    ServiceViews.kt  ServiceVoice.kt  ServiceWords.kt  ServicePanels.kt
                                   rozšíření služby: pohledy, diktování, slova a návrhy, panely a schránka
    KeyboardView.kt                vykreslení kláves (Canvas), efekty, TalkBack
    Keyboard{Touch,Trail,Icons,Voice,Demos}.kt   dotyk, ocas za prstem, ikony a nabídka, diktování, ukázky s bodem
    Keyboard{Appearance,Frame,Load,Pointers,Access}.kt   vzhled z nastavení, kreslení snímku, načtení kláves, prsty, TalkBack
    Keyboard{DrawKey,Hints,Popups,Banners,WordFx,Motion,RowEdit}.kt   kreslení kláves, nápověd, bublin, upozornění, efektů
    SuggestionBar.kt               horní lišta návrhů
    {Emoji,Clipboard,Command}Panel.kt  panely emoji, schránky a nového povelu (společné: PanelCommon.kt, IconView.kt)
    DemoWindow.kt                  okno ukázek „?“ (záložky a tlačítka)
    HelpDot.kt                     kulatý otazník (žlutý, s pulzujícím obrysem)
    Intro.kt                       uvítání po první aktivaci klávesnice
    WordOverlay.kt                 průhledná vrstva nad klávesnicí pro letící slovo stylu Text
    AppearanceWordPlace.kt         nastavení, kam slovo stylu Text doletí
    AboutActivity.kt               o aplikaci: zdroje dat, odkaz na zdrojový kód a licence (assets/licenses.txt)
    SettingsActivity.kt            hlavní obrazovka: aktivace, rozcestník, schránka, ladění (záloha je v Backup.kt)
    Service{Typing,Suggest,Search,Dictation}.kt   části služby klávesnice
    Appearance.kt                  Vzhled a rozložení (kategorie, živý náhled)
    Picker.kt, RowSample.kt        okno s výběrem vzhledu a ukázka na jedné řadě kláves
    KeyFonts.kt                    písma z assets/fonts (soubory Název-Tloušťka tvoří jedno písmo)
    Appearance{Builders,Slots,Editor}.kt   obsah kategorií, profily, editor kláves
    Appearance{Header,Test,Fonts,Spot,Random,Adjust}.kt   hlavička, zkušební psaní, písma, ukázky, náhodný styl, polohy
    Dialogs.kt                     společné chování oken
    SettingsScreen.kt, Ui.kt       společné stavební prvky obrazovek (řádky, výběr barvy, dialogy)
    Typing.kt, Voice.kt, Manage.kt obrazovky Psaní, Hlas, Osobní slovník, Makra
    RustBridge.kt                  JNI wrapper (kódy operací OP_*)
    Settings.kt                    pohled na nastavení + barvy tématu (Theme)
    Backup.kt, SealedBackup.kt     záloha a obnova, šifrování citlivých částí
    RecoveryWords.kt, WordsVault.kt, PasswordStrength.kt, ImportPreview.kt   12 slov, síla hesla, náhled před obnovou
    ShareCode.kt, ShareDialog.kt, QrCode.kt, ShareProvider.kt sdílení designu kódem, odkazem, QR a obrázkem (web v web/k, viz docs/sharing-web.md)
    Shaders*.kt, Plasma.kt, CrossFx.kt, Chevron.kt   efekty a animace
    Bubble.kt, ColorPlaneView.kt, ToggleView.kt   malé vlastní prvky
  src/main/res/                    texty (values = česky, values-en = anglicky), ikony, obrázky
  src/main/jniLibs/                přeložené libkeyboard_core.so (arm64-v8a, armeabi-v7a)
  src/main/assets/dictionary.bin   slovník (FST)
  src/test/                        JVM testy (JNI most, kódy operací, sdílení, šifrování a další)
crates/keyboard-core/              Rust jádro
  src/layout.rs  swipe.rs  dictionary.rs  predict.rs  settings.rs  gestures.rs  storage.rs
      learning.rs  clipboard.rs  emoji.rs  charmap.rs  macros.rs  voice.rs  backup.rs  jni.rs  lib.rs  ops.rs  dispatch.rs  engine/
  src/bin/build_dict.rs            sestavení dictionary.bin z TSV
  src/bin/tune.rs                  offline ladění vah swipe nad záznamem tahů
  benches/core.rs                  benchmarky
dictionaries/                      zdrojová data slovníku (cs_CZ.dic, cs_CZ.aff, czech_freq_15k.txt)
branding/                          zdroj ikony, zdroj loga, obrázek pro Google Play
scripts/download-dictionary.py     stažení korpusů + sestavení slovníku
scripts/ci.sh, scripts/ci.ps1      cargo test (CI)
.github/workflows/ci.yml           CI: testy Rustu, JVM testy, build a Android lint
docs/                              dokumentace (viz výše)
```

Závislosti Rustu: `serde`, `serde_json`, `rusqlite` (bundled SQLite), `fst`. JNI je psané ručně
(bez crate `jni`), `unsafe` je jen v `src/jni.rs`. Podrobnosti v [docs/architecture.md](docs/architecture.md).

## 7. Slovník

`python scripts/download-dictionary.py` (potřebuje Python 3 a Rust):

| Zdroj | Použití | Licence |
|---|---|---|
| Hunspell `cs_CZ` (LibreOffice dictionaries) – `dictionaries/cs_CZ.dic/.aff` | správnost: expanze všech tvarů | GPL-2.0 |
| Frekvenční seznam lemmat ČNK – `dictionaries/czech_freq_15k.txt` (15 000 lemmat podle pořadí) | pořadí častosti | CC BY 4.0 |
| Leipzig Corpora `ces_news_2020_300K` | frekvence českých tvarů + bigramy | CC BY 4.0 |
| Leipzig Corpora `eng_news_2020_300K` | anglická slova, frekvence + bigramy | CC BY 4.0 |

Výsledek: **1 979 138 českých tvarů** a **58 100 anglických slov**, 9,3 MB včetně bigramů a trigramů (cs 47 749,
en 113 443). Slova bez frekvence mají nízkou výchozí frekvenci. Slovník se načítá na pozadí; tap psaní funguje okamžitě.
Kvůli licenci Hunspell slovníku je jádro vedeno jako `GPL-2.0-or-later`.

Poznámky k odchylkám od zadání:
- Dodaný frekvenční seznam má 15 000 lemmat bez počtů (ne 50 000 s frekvencí), proto frekvence tvarů
  a bigramy doplňuje český korpus z Leipzig Corpora (stejný zdroj a licence jako u angličtiny).
- Anglický seznam z korpusu 300K má 58 100 slov s výskytem ≥ 2 (požadavek ≥ 50 000 splněn).

## 8. Testy a benchmarky

```
scripts/ci.sh                      # cargo test (277 testů jádra + testy bin a benchů)
scripts/ci.sh --bench --jni        # + benchmarky + JVM test JNI mostu
gradlew.bat :app:testDebugUnitTest # 72 testů (JNI most načtený do JVM, shoda OP_* kódů Rust ↔ Kotlin, sdílení stylu, šifrování zálohy)
```

Rychlá kontrola před commitem (z kořene repozitáře):

```
cd crates/keyboard-core && cargo test --lib
cd ../.. && ./gradlew.bat :app:testDebugUnitTest :app:assembleDebug --console=plain
```

Benchmark `cargo bench` nad reálným slovníkem. **Měřeno na vývojovém PC (x86-64) při vydání Fáze 1, ne na telefonu** –
na S25 Ultra čekej několikanásobně vyšší časy, stále s velkou rezervou proti limitům:

| Měření | Výsledek (PC) | Limit ze zadání |
|---|---|---|
| Načtení slovníku (9,3 MB) | cca 4 ms | neblokuje UI (běží na pozadí) |
| Dictionary lookup | 72 ns / dotaz | – |
| Swipe decode, čeština | průměr 0,66 ms, nejhorší 1,00 ms | 30 ms |
| Swipe decode, cs+en | průměr 1,21 ms, nejhorší 2,00 ms | 30 ms |
| Návrhy při psaní (doplnění + opravy) | průměr 0,43 ms, nejhorší 2,14 ms | 50 ms |
| Predikce dalšího slova | průměr 0,02 ms | 50 ms |
| Přesnost swipe, 600 častých slov, simulovaný tah se šumem | 1. místo 579–581, top 3 600/600 | – |

Přesnost je měřená na simulovaných tazích (ideální dráha + šum), ne na skutečném psaní prstem.
Doby snímků na telefonu jsou v [docs/mereni-1.86.md](docs/mereni-1.86.md). Odezva tapu, start klávesnice, paměť a baterie
změřené nejsou.

### Záloha a obnova

Hlavní obrazovka → **Záloha a obnovení** → *Uložit (export)*: s heslem nebo bez, vše nebo jednotlivě. **S heslem** se slovník s opravami,
tahy, **připnuté** položky schránky, hlasové povely a makra šifrují (AES-256-GCM); nastavení a vzhled zůstávají čitelné. Data zamyká náhodný
klíč, který je v souboru dvakrát: pod heslem (Argon2id, 32 MiB, 3 průchody) a pod 12 slovy. **Bez hesla** je čitelné všechno (po varování).
Nepřipnutá historie schránky a nedávná emoji se do zálohy **nedávají**. Profily vzhledu ze zálohy přepíší ty v telefonu, vybrané vlastní si můžeš ponechat. Před nahráním je náhled a hned po něm jde vrátit. Formát popisuje
[architecture.md](docs/architecture.md).

### Záznam tahů a ladění vah swipe

Přepínač **Záznam tahů pro ladění** (ve výchozím stavu vypnutý) ukládá do databáze v telefonu syrové dráhy
tahů, geometrii kláves a výsledek: potvrzený první návrh, vybraná alternativa nebo slovo hned smazané.
Nezaznamenává se v polích pro hesla ani tam, kde je učení zakázané; drží se nejvýše 1000 posledních tahů.
V nastavení Swipe ho tlačítko *Exportovat záznam tahů* uloží do `tomovnice-tahy.json`, *Importovat záznam tahů* přidá tahy ze souboru a *Smazat záznam tahů* ho vymaže.

Nástroj `tune` tahy přehraje přes decoder, změří přesnost s výchozími vahami, vypíše chyby a zkusí mřížku
vah (geometrie 0,45–0,75, jazyk = 0,85 − geometrie, osobní 0,15, strmost 2,0–4,0). Pod 30 použitelných tahů
jen vypíše, že vzorek je příliš malý na změnu vah. Spuštění z `crates/keyboard-core`:

```
cargo run --release --bin tune -- ../../app/src/main/assets/dictionary.bin <soubor>
```

## 9. Soukromí a bezpečnost

Podrobně v [docs/privacy.md](docs/privacy.md). Ve zkratce:

- Manifest obsahuje `VIBRATE` a `RECORD_AUDIO`, **ne** `INTERNET`; žádná síťová knihovna v projektu není.
- Diktování je ve výchozím stavu vypnuté. **Offline model** zpracuje zvuk v telefonu. **Služba telefonu** (rozpoznávání v zařízení, služba Google,
  výchozí služba systému) **může zvuk posílat na své servery**; Tomovnice sama internet nemá. Mikrofon se zapíná jen při diktování.
- Záloha s heslem má čitelné jen nastavení a vzhled; záloha bez hesla je čitelná celá (aplikace na to upozorní).
- Data jsou v privátním adresáři aplikace (`settings.json`, `reallyfast.db`), zálohy a přenos do jiného
  zařízení systémem jsou vypnuté, při odinstalaci se vše smaže.
- Osobní slovník **není šifrován na úrovni aplikace**: SQLCipher vyžaduje křížovou kompilaci OpenSSL
  a ChaCha20Poly1305 další závislost mimo povolený seznam. Spoléhá se na sandbox Androidu a systémové
  šifrování úložiště (zdůvodnění je i v `storage.rs`).
- V polích pro hesla a v polích s příznakem „no personalized learning“ se nic neučí a swipe je vypnutý.

## 10. Známé limitace

- **Na telefonu se zkouší ručně** (jeden typ zařízení, Galaxy S25 Ultra): vzhled, animace, gesta a chování v různých aplikacích;
  na Androidu 8 až 12 a na 32bit telefonu aplikace zatím vyzkoušená není, ověřuje ji jen překlad a lint
  automatické testy nepokrývají.
- Offline diktování píše text až po domluvení, jedna promluva má nejvýše 60 s a rychlost závisí na telefonu. Diktování přes službu telefonu závisí na jejím umu češtiny. V polích pro hesla je vypnuté.
- Švih nahoru/dolů (Caps / schovat) musí být rychlý, dlouhý a téměř svislý; výjimečně se může splést
  se swipe psaním svislého slova. Lze vypnout.
- Swipe nezná slova mimo slovník, dokud se je nenaučí tapem; nepíše víceslovné výrazy („na shledanou“).
- Predikce se dívá nejvýš dvě slova zpět (trigramy); trigramy jsou jen z 300 tisíc vět korpusu, takže řidší spojení nezná.
- Přizpůsobení swipe neukládá surové tahy – jen průměrný posun pro každé písmeno. Váhy skóre (0,6 / 0,25 / 0,15) se samy nemění.
- Seznam maker na klávesnici ukazuje nejvýš 6 maker (ostatní jdou vložit zkratkou); na klávesy lze přiřadit nejvýš 16 maker.
- Automatická velká písmena se řídí příznaky textového pole; aplikace, které je nenastaví, je nedostanou.
- Historie schránky se plní, jen když je Tomovnice aktivní klávesnice (omezení Androidu 10+).
- Emoji: cca 300 kusů, bez variant barvy pleti.
- Split/floating klávesnice pro foldables není; rozložení se jen přizpůsobí šířce.
- Gradient znaků a výška přechodů je přibližná (počítá se z velikosti písma, ne z přesné výšky glyfu).
- targetSdk 36. Pro Google Play je nutný vlastní release klíč (viz sestavení) a zásady ochrany soukromí.

## 11. Co dál

- Přeměřit efekt Výbuch po zlevnění, zjistit, co stojí čas při tahu (viz měření), doměřit baterii.
- Doladit váhy swipe podle reálných tahů.
- Větší korpus pro trigramy, případně malý neuronový jazykový model.
- Šifrování osobního slovníku klíčem z Android Keystore.
- Jednoruční režim, plovoucí klávesnice, více jazyků.
- Pro Google Play: vytvořit release keystore (mimo repozitář) a zveřejnit [zásady ochrany soukromí](docs/privacy.md).
