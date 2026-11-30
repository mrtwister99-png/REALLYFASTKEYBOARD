# Roadmapa: finální podoba a „pozdní fáze“

Stav k verzi 1.81 (2026-11-30). Dokument říká, co je hotové a zmrazené, co se plánuje a co je potřeba rozhodnout. Důvody a ověření jsou v [audit-1.81.md](audit-1.81.md).

## 1. Zmrazeno: barvy, animace, efekty, vzhled

Rozhodnuto: **vzhled je hotový** (finální sada barev a efektů je zapsaná v [settings.md](settings.md), sekce „Finální sada barev a efektů“). Barvy, přechody, efekty po klepnutí a po tahu, stopa, obrysy, styly 1–5 se dál nerozšiřují.

Důsledky pro vývoj:

- Nová vzhledová nastavení (nový klíč ve `STYLE_KEYS`, nový efekt, nová barva) se **nepřidávají**; výjimka jen po výslovné dohodě.
- Povolené jsou opravy chyb, ladění hodnot a úklid (duplicity, mrtvý kód), vždy s testem.
- Počet klíčů `Settings` (dnes 125) by se tím měl zastavit. Nová nastavení, která přijdou (autokorekce, diktování), jsou chování, ne vzhled, a nepatří do `STYLE_KEYS`.
- Pojistka proti zapomenutému klíči: test, že každé pole `Settings` je buď ve `STYLE_KEYS`, nebo na explicitním seznamu výjimek (audit, bod 3.3).
- Po dokončení autokorekce je vhodné rozdělit `KeyboardView.kt` (4 478 řádků) na dotyk a efekty; do té doby se nemíchají dva druhy změn.

## 2. Pozdní fáze: hodně slov, velká data

Cíl: klávesnice po letech používání (tisíce osobních slov, velká záloha) zůstane rychlá a data se neztratí.

| Co | Stav | Další krok |
|---|---|---|
| Velikost nastavení | `settings.json` ≈ 125 klíčů, zápis celého souboru při každé změně, `setSettings` 14–18 ms | Po zmrazení vzhledu už neroste; ověřit na telefonu, že tah posuvníku nezapisuje soubor na každý pixel. |
| Osobní slovník | Čistí se podle stáří (`forget_stale`); dotazy procházejí slova lineárně (`predict.rs`, `swipe.rs`) | Bench s 5 000 a 20 000 slov. Při překročení rozpočtu (návrhy 8 ms, swipe 30 ms) index podle prefixu ([plan-vykon.md](plan-vykon.md), krok 2) + strop počtu slov. |
| Úložiště | WAL, jedna transakce v `learn()`, `ROLLBACK` při chybě (od 1.81), stav DB v O aplikaci | Beze změny. |
| Záloha | `BACKUP_VERSION = 1`, import odmítne vyšší verzi (od 1.81) | Při změně formátu zvednout číslo a umět číst starší. |
| Swipe log | max. 1 000 záznamů, opt-in | Beze změny. |
| Schránka | 30 nepřipnutých + 100 připnutých, expirace | Beze změny. |

## 3. Šifrovaný export (jen schránka a makra)

Cíl: v záložním souboru jsou **připnuté položky schránky a makra šifrované**, zbytek (nastavení, slovník, opravy, hlasové povely, kalibrace, záznam tahů) zůstává čitelný JSON jako dnes.

Návrh (k potvrzení):

- Šifrování dělá **Kotlin přes `javax.crypto`** (AES-256-GCM, klíč z hesla přes PBKDF2WithHmacSHA256, náhodná sůl a IV v souboru). Nepřidává se žádná závislost ani Rust crate, což odpovídá pravidlu „nové závislosti jen po dohodě“.
- Tvar souboru: stejný JSON, jen pole `macros` a `pinned_clips` se přesunou do pole `sealed` (`{salt, iv, data}`). Rust při importu dostane už rozbalený JSON; neposkytne-li uživatel heslo, import proběhne bez maker a připnutých položek a řekne to.
- Verze zálohy se zvedne na 2 a import verzi kontroluje (bod 2). Záloha verze 1 (bez `sealed`) se dál načte.
- **Zapomenuté heslo = ztracená makra a připnuté položky.** Aplikace to musí říct před exportem. Heslo se nikde neukládá.
- Testy: kulatá cesta (export → import se správným heslem), špatné heslo, poškozený soubor, záloha verze 1, záloha s verzí vyšší než umíme.

## 4. Automatická oprava

Dnes (`autocorrect = true`) se opravy jen **nabízejí v liště**; samy nic nepřepisují. Cíl: volitelné samočinné opravy.

Pravidla (konzervativní, aby oprava nikdy nepřekvapila):

- Opraví se jen při mezerníku / interpunkci za slovem, které **není** ve slovníku ani v osobním slovníku, a jen když je kandidát jednoznačný (vzdálenost 1, výrazně lepší skóre než druhý v pořadí).
- Nikdy v polích pro hesla, URL, e-mail a v polích s „no personalized learning“; nikdy na slova s číslicí, velká písmena uprostřed apod.
- **Jedno Backspace hned po opravě vrátí původní text** a zapíše záznam do `corrections` (Rust už tabulku má), takže příště se stejné slovo neopraví.
- Rozhodování je v Rustu (nová operace `OP_*` a test s pevnou sadou slov); Kotlin jen vymění text. Přepínač zůstává `autocorrect`; jemnější stupně (jen diakritika / konzervativní / agresivní) jen pokud se ukáže potřeba.
- Nová nastavení jdou podle seznamu v [architecture.md](architecture.md), ale **mimo `STYLE_KEYS`**.

## 5. Diktování úplně offline

Rozhodnuto: pryč s cestou přes Google. Dnes `KeyboardService.voiceBackends()` zkouší rozpoznávání v zařízení → aplikaci Google → výchozí službu systému; poslední dvě mohou poslat zvuk na server.

Plán:

- Nechat **jen `createOnDeviceSpeechRecognizer`** s `EXTRA_PREFER_OFFLINE`. Odstranit `BACKEND_GOOGLE` a `BACKEND_DEFAULT`.
- Když rozpoznávání v zařízení nebo český offline model chybí: jasná hláška („Stáhni offline češtinu v nastavení telefonu“), žádný záložní server. Podle dokumentace Androidu lze stažení modelu vyvolat voláním `SpeechRecognizer.triggerModelDownload` (API 33, `minSdk` je 33); stažení pak dělá systém, ne aplikace, takže aplikace dál nemá `INTERNET`. Ověřit na telefonu.
- Upravit `privacy.md` (věta o serverech Google / Samsung odpadne) a README, bod 9.
- Hlasové povely a pravidla diktování (`voice.rs`) se nemění.

## 6. Čeština → angličtina při diktování (otevřená otázka)

Pokud tím myslíš „nadiktuju česky a do pole se napíše anglický překlad“, je to **jiná liga než zbytek**:

- Android nemá offline překladač dostupný aplikaci; ML Kit Translate potřebuje služby Google a stahování modelů, což odporuje „žádný internet, žádný Google“.
- Vlastní offline překlad znamená model (typicky desítky až stovky MB) a běhové prostředí (nová závislost nebo velká nativní knihovna), a to jak proti pravidlu o závislostech, tak proti velikosti APK (dnes asi 10 MB).
- Levnější varianty (překlad slovníkem, frázemi) by v praxi dávaly špatné věty.

Doporučení: nejdřív dokončit body 2 až 5; překlad řešit jako samostatný, dobrovolný krok a rozhodnout až s konkrétním modelem a jeho velikostí. Pokud jsi tím mínil něco jiného (např. přepínat jazyk diktování cs/en), je to malá změna v bodě 5.

## 7. Veřejná galerie a sdílení klávesnic (budoucnost)

Dnes: **sdílení stylu už existuje** bez serveru (`ShareCode.kt`, `ShareProvider.kt`, `OP_SHARE_*`); sdílí se jen klíče vzhledu (`share_snapshot`), ne makra ani slovník, a Rust při importu vše validuje (`with_share`).

Galerie je ale první věc, která potřebuje **server a oprávnění `INTERNET`**, tedy porušuje dnešní „žádný internet“. Doporučený postup, který to nerozbije:

1. Aplikace zůstane offline a bez `INTERNET`. Galerie je **web mimo aplikaci** (zatím se neřeší; web by běžel z telefonu doma): autor nahraje sdílecí kód / soubor, ostatní si ho stáhnou prohlížečem a do klávesnice ho **importují** (vložení kódu, otevření souboru, `ShareProvider`).
2. Server, moderace obsahu, zásady ochrany soukromí a podmínky galerie jsou samostatný projekt; nic z toho neleží v tomto repozitáři.
3. Kdyby se někdy přidal přímý přístup z aplikace, je to **nové oprávnění `INTERNET`** (jen po dohodě podle CLAUDE.md), nový text v `privacy.md` a nová sekce o tom, co se posílá. Do té doby se funkce nepřidává.
4. Bezpečnost sdílených stylů: formát nese jen vzhledové klíče, Rust každý ořízne (`validate`); před zveřejněním ještě test s hostile vstupem (obří hodnoty, neznámé klíče, vnořený JSON) a limit velikosti kódu.

## 8. Pořadí

1. ~~Kontrola verze zálohy, `ROLLBACK` v `batch`, test úplnosti `STYLE_KEYS`, sjednocení verzí~~ (hotovo 1.81).
2. Diktování jen offline (malá změna, velký přínos pro soukromí).
3. Šifrovaný export maker a připnuté schránky.
4. Bench „pozdní fáze“ (osobní slovník) a podle výsledku index.
5. Automatická oprava.
6. Úklid duplicit (styly, barvy, `put_*`), pak rozdělení `KeyboardView.kt`.
7. Překlad při diktování a galerie: až po rozhodnutí z bodů 6 a 7.
