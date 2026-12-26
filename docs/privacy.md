# Zásady ochrany soukromí – Tomovnice

*Poslední úprava: 25. 12. 2026. Veřejná adresa pro Google Play a uživatele: <https://mrtwister99-png.github.io/tomovnice-privacy/> (samostatný repozitář `tomovnice-privacy`; po změně tohoto textu je potřeba ji upravit i tam).*

## Stručně

Tomovnice **nemá přístup k internetu**. Nesbírá žádná data o tobě, nemá reklamy, analytiku ani telemetrii. Všechno, co si klávesnice pamatuje, zůstává v tvém telefonu.

**Jediné místo, kde se může uplatnit internet, je diktování přes službu telefonu (Google), a jen když si ho sám zapneš.** Diktování je ve výchozím stavu vypnuté.
Odchází při něm **pouze zvuk** z mikrofonu, a to do služby rozpoznávání řeči v telefonu, která ho
může poslat na své servery (podrobně v části [Diktování](#diktování)). Napsaný text, slovník, opravy, makra, schránka, záznam tahů ani nastavení se nikam
neposílají. Soubor zálohy nebo kód stylu opustí telefon jen tehdy, když ho sám někam uložíš nebo pošleš.

## Co aplikace ukládá (a kde)

Vše v privátním úložišti aplikace, ke kterému nemají přístup jiné aplikace:

| Data | K čemu slouží |
|---|---|
| Nastavení a uložené styly | vzhled a chování klávesnice (`settings.json`) |
| Osobní slovník, bigramy, trigramy | návrhy a psaní tahem se přizpůsobují slovům, která používáš |
| Přizpůsobení klepání (průměrná odchylka od středu písmen) | citlivá místa kláves se přizpůsobí tomu, kam klepeš |
| Opravy (co sis zvolil místo návrhu) | chybné slovo se příště nabídne níž |
| Makra, zkratky, hlasové povely | tvoje vlastní textové bloky a povely |
| Přizpůsobení tahů | průměrný posun středů kláves podle tvých tahů |
| Historie schránky | zkopírované texty (100 položek, ve výchozím stavu se po 60 minutách mažou; hesla a kódy se neukládají) |
| Nedávná emoji | seznam naposledy použitých |
| Záznam tahů | **jen když ho sám zapneš** (výchozí je vypnuto): dráhy tahů a potvrzená slova, nejvýše 1000 posledních, pro ladění přesnosti |

V polích pro hesla a v polích, která si říkají o „no personalized learning“, se nic neučí, nezaznamenává ani nezapisuje do slovníku a psaní tahem je vypnuté. Ani tlačítko **+** (přidat slovo) tam z textu nic nevezme.
Mezi opravy se neukládá text vložených maker.
Počítadlo slov napsaných tahem je jen číslo, žádná slova neobsahuje.
**Nauč se z mého textu:** z vloženého textu se uloží jen slova a jejich návaznosti do osobního slovníku; samotný text se neukládá. **Návrh na pročištění** porovnává uložená slova se slovníkem v telefonu a nic sám nemaže.
Vlastní písmo, které vložíš, se zkopíruje do soukromého úložiště aplikace, z telefonu neodchází a smaže se, když ho odebereš nebo aplikaci odinstaluješ.
Natahovací mazání si po dobu gesta drží obsah pole v paměti, aby ho uměl vrátit; nikam ho neukládá. Kalkulačka v liště čte jen krátký úsek před kurzorem.

## Webová galerie vzhledů

Tlačítko **Galerie vzhledů** jen otevře v kartě prohlížeče nad aplikací web <https://galerie.totujestenebylo.cz>; aplikace na něj sama nic neposílá. Web je samostatná služba: kdo se na něm
dobrovolně zaregistruje, má tam uloženou přezdívku, otisk hesla a obnovovacího kódu, vložené kódy stylů, obrázky a hvězdičky; kvůli ochraně před zneužitím se ukládá
i otisk IP adresy. E-mail se nevyžaduje. O smazání účtu požádej na adrese v části Kontakt.

## Oprávnění

- **Vibrace** (`VIBRATE`): odezva při stisku kláves.
- **Mikrofon** (`RECORD_AUDIO`): pouze pro diktování, které spustíš sám (podržením Enteru nebo tlačítkem s mikrofonem v liště). Bez udělení oprávnění klávesnice funguje, jen bez diktování.
- **Internet aplikace nemá** (oprávnění `INTERNET` v ní není).

## Diktování

Diktování je **ve výchozím stavu vypnuté**. V nastavení Hlas si vybereš, čím diktovat.

**Offline model.** Zvuk přepisuje model Whisper přímo v aplikaci a telefon neopouští; žádná jiná služba se nezkouší. Model aplikace nestahuje:
stáhneš si ho sám prohlížečem a vybereš soubor, aplikace si ho zkopíruje do svého úložiště. Smazat ho jde tamtéž.

**Služba telefonu (Google).** Zvuk nepřepisuje Tomovnice, ale služba rozpoznávání řeči v telefonu. Aplikace je zkouší v tomto pořadí: rozpoznávání přímo
v zařízení, služba aplikace Google, výchozí služba systému; příště začne tou, která naposledy fungovala. **Tyto služby mohou zvuk posílat na své
servery** a řídí se vlastními zásadami ochrany soukromí.

Tomovnice sama přístup k internetu nemá a zvuk neukládá. Mikrofon se zapíná jen při diktování; oprávnění k němu jde kdykoli odebrat v systému.

## Zálohy

- Systémová záloha Androidu a přenos dat do jiného zařízení jsou pro aplikaci **vypnuté**.
- Vlastní záloha do souboru vzniká **jen na tvoje vyžádání** a ukládá se tam, kam ji uložíš; sám vybíráš, co v ní je. **S heslem** zůstávají čitelné jen nastavení a vzhled; slovník s opravami, tahy, připnuté položky schránky, hlasové povely a makra jsou zašifrované a otevře je tvoje heslo (nikde se neukládá), nebo 12 záložních slov. **Bez hesla** je celý soubor čitelný pro každého, kdo ho získá; aplikace na to před uložením upozorní. Nepřipnutá historie schránky v záloze není. 12 slov zůstává v telefonu zašifrovaných klíčem z Android Keystore. Před obnovou si aplikace uloží do svého soukromého úložiště snímek současného stavu, aby šel hned po nahrání vrátit; po potvrzení se snímek smaže.

## Zabezpečení

Data jsou v sandboxu aplikace a chrání je šifrování úložiště telefonu. **Osobní slovník aplikace sama dodatečně nešifruje.**
Odinstalování aplikace smaže všechna její data. Kdykoli lze také smazat jednotlivé části v nastavení (osobní slovník, schránka, záznam tahů, přizpůsobení tahů).

## Sdílení s třetími stranami

Žádné. Aplikace neobsahuje reklamní ani analytické knihovny a data nikomu nepředává.

## Děti

Aplikace nesbírá žádné osobní údaje, takže se nijak neliší pro děti a dospělé.

## Změny zásad

Změny se zapíšou do [CHANGELOGu](../CHANGELOG.md) a do data poslední úpravy nahoře.

## Kontakt

Vydavatel a autor: **Tomáš Pavlíček**, e-mail: **loyo.gruup@gmail.com**.
