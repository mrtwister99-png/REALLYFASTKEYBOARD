# Roadmapa: finální podoba a „pozdní fáze“

Stav k verzi 1.88 (2026-12-03). Poslední kontrola celé aplikace: [audit-1.88.md](audit-1.88.md). Dokument říká, co je hotové a zmrazené, co se plánuje a co je potřeba rozhodnout. Důvody a ověření jsou v [audit-1.81.md](audit-1.81.md).

## 1. Zmrazeno: barvy, animace, efekty, vzhled

Rozhodnuto: **vzhled je hotový** (finální sada barev a efektů je zapsaná v [settings.md](settings.md), sekce „Finální sada barev a efektů“). Barvy, přechody, efekty po klepnutí a po tahu, stopa, obrysy, styly 1–5 se dál nerozšiřují.

Důsledky pro vývoj:

- Nová vzhledová nastavení (nový klíč ve `STYLE_KEYS`, nový efekt, nová barva) se **nepřidávají**; výjimka jen po výslovné dohodě.
- Povolené jsou opravy chyb, ladění hodnot a úklid (duplicity, mrtvý kód), vždy s testem.
- Počet klíčů `Settings` (dnes 138) by se tím měl zastavit. Nová nastavení, která přijdou (autokorekce, diktování), jsou chování, ne vzhled, a nepatří do `STYLE_KEYS`.
- Pojistka proti zapomenutému klíči: test, že každé pole `Settings` je buď ve `STYLE_KEYS`, nebo na explicitním seznamu výjimek (audit, bod 3.3).
- Po dokončení autokorekce je vhodné rozdělit `KeyboardView.kt` (přes 4 000 řádků) na dotyk a efekty; do té doby se nemíchají dva druhy změn. *Ve verzi 1.90 rozděleno mechanicky; kreslení kláves (`drawKeys`) zůstává jedna velká funkce.* *Od 1.91 je i `drawKeys` rozdělené na části.*

## 2. Pozdní fáze: hodně slov, velká data

Cíl: klávesnice po letech používání (tisíce osobních slov, velká záloha) zůstane rychlá a data se neztratí.

| Co | Stav | Další krok |
|---|---|---|
| Velikost nastavení | `settings.json` ≈ 138 klíčů, zápis celého souboru při každé změně, `setSettings` 14–18 ms | Po zmrazení vzhledu už neroste; ověřit na telefonu, že tah posuvníku nezapisuje soubor na každý pixel. |
| Osobní slovník | Čistí se podle stáří (`forget_stale`); dotazy procházejí slova lineárně (`predict.rs`, `swipe.rs`) | Bench s 5 000 a 20 000 slov. Při překročení rozpočtu (návrhy 8 ms, swipe 30 ms) index podle prefixu ([plan-vykon.md](plan-vykon.md), krok 2) + strop počtu slov. |
| Úložiště | WAL, jedna transakce v `learn()`, `ROLLBACK` při chybě (od 1.81), stav DB v O aplikaci | Beze změny. |
| Záloha | `BACKUP_VERSION = 2`, import odmítne vyšší verzi (od 1.81) | Při změně formátu zvednout číslo a umět číst starší. |
| Swipe log | max. 1 000 záznamů, opt-in | Beze změny. |
| Schránka | 30 nepřipnutých + 100 připnutých, expirace | Beze změny. |

## 3. Šifrovaný export (jen schránka a makra): hotovo ve verzi 1.81

V záložním souboru jsou **připnuté položky schránky a makra šifrované heslem** (volitelně při ukládání), zbytek zůstává čitelný JSON. Šifruje Kotlin přes `javax.crypto`
(AES-256-GCM, PBKDF2-SHA256, 200 000 kol), bez nové závislosti; `BACKUP_VERSION` je 2. Zapomenuté heslo znamená ztracená makra a připnuté položky z té zálohy;
aplikace to řekne před uložením a heslo se žádá dvakrát. Od 1.89 se šifruje i osobní slovník s opravami a záznam tahů. Podrobnosti: [architecture.md](architecture.md), sekce Záloha. Testy: `SealedBackupTest` (kulatá cesta, špatné heslo,
poškození, zlomyslné parametry, krátké heslo), Rust test importu zálohy s polem `sealed`.

## 4. Automatická oprava: základ hotový ve verzi 1.82

Nastavení `auto_replace` (Psaní → Automatické opravy, výchozí zapnuto; funguje jen při zapnutém `autocorrect`). Rozhoduje Rust (`predict::auto_replace`, `OP_AUTO_REPLACE` = 60), Kotlin jen vymění rozepsané slovo.

- Opraví se jen neznámé slovo (ne ve slovníku ani v osobním), aspoň 4 písmena, jen písmena, bez velkého písmene uprostřed; kandidát je jediný ve vzdálenosti 1, nebo má aspoň 1,5× lepší skóre než druhý. Diakritika zůstává věcí `auto_diacritics`.
- Jen při mezerníku a interpunkci `. , ! ? : ;`, nikdy v polích pro hesla, URL, e-mail, jména, „bez návrhů“ a inkognito, ani za `@ # / . _ - :`.
- **Backspace do 15 s po opravě vrátí původní slovo** (jako rozepsané) a zapíše odmítnutí (`corrections`), takže se slovo už neopraví; po potvrzení se navíc naučí jako osobní.
- Testy: `auto_replace_*` v `predict.rs`, `autosave_style_*` a `auto_replace_*` v `settings.rs`. **Neověřeno na telefonu:** chování v různých aplikacích (editory, které rozepsané slovo ruší), pocit z agresivity.
- Možné později: jemnější stupně (jen diakritika / konzervativní / agresivní), jen pokud se ukáže potřeba.

## 5. Diktování úplně offline: zavedeno v 1.81, zrušeno v 1.89

Na telefonu uživatele offline čeština není, diktování proto nešlo. Od 1.89 se znovu zkouší i služba Google a výchozí služba systému (viz [privacy.md](privacy.md)).
Níže stav verzí 1.81–1.88.

Používá se **jen `createOnDeviceSpeechRecognizer`** s `EXTRA_PREFER_OFFLINE`; cesta přes aplikaci Google i výchozí službu systému je odstraněná (včetně dotazu na balíček Google v manifestu).
Když offline rozpoznávání nebo český model chybí, aplikace to napíše a diktování nepoběží. Od 1.83 aplikace při chybějícím modelu zjistí přes `checkRecognitionSupport`, jestli ho telefon umí stáhnout, a spustí stahování (`triggerModelDownload`, API 33; stahuje systémová služba, aplikace internet nepoužívá); jinak otevře nastavení hlasového zadávání (`ACTION_VOICE_INPUT_SETTINGS`). **Neověřeno na telefonu**, chování se liší podle výrobce. `privacy.md` a README upravené.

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
2. ~~Diktování jen offline~~ (hotovo 1.81, v 1.89 zrušeno).
3. ~~Šifrovaný export maker a připnuté schránky~~ (hotovo 1.81).
4. Bench „pozdní fáze“ (osobní slovník) a podle výsledku index.
5. ~~Automatická oprava~~ (základ hotový 1.82, ladit podle zkušenosti z telefonu).
6. Úklid duplicit (styly, barvy, `put_*`), pak rozdělení `KeyboardView.kt`.
7. Překlad při diktování a galerie: až po rozhodnutí z bodů 6 a 7.
