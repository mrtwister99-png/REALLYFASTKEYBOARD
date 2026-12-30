# Changelog

Jedna věta za verzi, nejnovější nahoře. Čísla verzí odpovídají commitům (`vX.Y: …`).

## 1.293 – 2026-12-30

- Hlavní obrazovka: odjíždějící karty jsou vidět až k okraji displeje, dřív je kousek před ním uřízl neviditelný okraj.

## 1.292 – 2026-12-30

- První spuštění: při aktivaci je vidět jen název, ozubená kola a kroky aktivace. Po uvítání nejdřív přijede celá obrazovka a teprve pak se ztmaví a začne pulzovat otazník.

## 1.291 – 2026-12-30

- První spuštění: otazník má dvě stránky (kde co najdeš a co je nového) a zavře se až na druhé. Pak zůstanou jen ozubená kola, zespodu vyjede zkušební pole, profily, hledání a zbytek a nakonec název Tomovnice.
- Hlavní obrazovka: při otevření další stránky všechno ostatní odjede, každé jinak rychle a jiným směrem, vybraná položka poslední doprava. Po návratu se vše vrátí.

## 1.290 – 2026-12-29

- Efekty po klepnutí běží skoro dvakrát déle (Neon, Plazma, Duch, Výbuch, Řez, Glitch, Guma, Tvary; Obvod o čtvrtinu, Barvy držely dlouho už dřív).
- Úspěšné slovo déle drží a pomaleji mizí ve všech stylech, stopa na klávesách bledne pomaleji. *Waiting → Čas efektu* se počítá z téhle delší doby.

## 1.289 – 2026-12-29

- *Waiting → Čas efektu*: po klepnutí, na stopě i u úspěšného slova jde zvlášť nastavit, jak dlouho drží barva klávesy, znaku a obrysu (50 až 400 % původní doby).
- Stopa *Kouř* plápolá na klávesách, ale pod znaky, takže jsou písmena pořád vidět; výchozí šedá je o něco klidnější.
- Úspěšné slovo *All Stars* má menší hvězdičky i jiskry.
- Odebrané písmo Geet Block; vzhledy, které ho měly, použijí systémové.

## 1.288 – 2026-12-29

- Automatická oprava v mezerníku už mezerník nepřebarví na černo: zůstane v barvě klávesnice a odstín červené a zelené se přizpůsobí, aby byla slova čitelná na světlém i tmavém stylu.

## 1.287 – 2026-12-29

- Emoji: místo necelých 300 je jich přes 1700, přibyly kategorie *Cestování a věci* a *Vlajky*. Hledání dává napřed celá slova. Co telefon neumí nakreslit, se neukáže.
- *Co je nového* má nový obsah: nastavení aplikace a galerie a devět nových efektů, každý s odkazem rovnou na jeho výběr.
- Úklid nepoužitého kódu podle Android Studia.

## 1.286 – 2026-12-29

- Ukázka maker má stejné okno jako ostatní: *I. Nové makro* a *II. Použití makra*, s přepínačem nahoře a žlutým obrysem.
- *Nástroje → Hlas → Čím diktovat*: pod volbou je jen popis té vybrané, podrobnější než dřív.

## 1.285 – 2026-12-29

- Stopa *Random linka* je jednodušší: mezi dvěma sousedními klávesami vede vždy jen jedna krátká čárka z okraje na okraj, pokaždé v jiné výšce a sklonu.

## 1.284 – 2026-12-29

- Ghost mode: okraje klávesnice pulzují mezi fialovou a tmavě modrou, každá strana opačně (bez animací zůstanou fialové).
- Zkopírovaný odkaz a e-mail mají lištu pro sebe: vlevo celý odkaz nebo adresa, vpravo *Sdílet?* / *Napsat?*. Návrh slova vlevo v tu chvíli není.
- Ukázka schránky III projde záložky Poslední, Připnuté, Odkazy, E-maily a Telefony; ukázka ghost módu říká, že trvá 5, 10 nebo 15 minut.

## 1.283 – 2026-12-29

- Nová písma: GLF Cikutra (8 tlouštěk, umí háčky), Pixel12x10, Pixel12x10 Mono a Geet Block. Znaky, které v písmu chybí, se doplní z Oxania.
- První APK se změnami z 1.282.1 (stropy importu, práce na pozadí, obnova databáze, bez Super Bopstar).

## 1.282.1 – 2026-12-29

- Import zálohy, slovníku i záznamu tahů má stropy: poškozený nebo škodný soubor už klávesnici trvale nezpomalí. Čtení, import i export běží na pozadí, obrazovka nezamrzne.
- Poškozená databáze se odloží, založí se nová, přenese se, co jde přečíst, a klávesnice to jednou oznámí.
- Odebrané písmo Super Bopstar (chyběl výslovný souhlas s přibalením); kdo ho měl, dostane systémové.
- Drobnosti: diktování nezapisuje do logu text chyb, model řeči se při nahrání nenačítá podruhé, čtení souborů je na jednom místě. Nové APK zatím nevyšlo.

## 1.282 – 2026-12-29

- Sdílení klávesnice je bez QR kódu. Odkaz zůstává ve zprávě *Odeslat kamarádovi*.
- Další úklid upozornění Android Studia, chování se nemění.

## 1.281.1 – 2026-12-29

- Úklid upozornění Android Studia: nepoužité importy a proměnné, skládané texty přesunuté do překladů, popisy u správných funkcí. Chování se nemění, nové APK kvůli tomu nevyšlo.

## 1.281 – 2026-12-29

- Nový tah naváže na ocas toho předchozího: dokud ještě dojíždí, přeletí k prstu a jede dál s ním. Platí pro všechny ocasy.
- Stopy a ocasy dobíhají i při psaní v náhledu Vzhledu a když si aplikace klávesnici načte znovu.
- Nová stopa *Random linka*: projetá písmena spojí krátké čárky, každá začíná i končí na náhodném místě klávesy.
- Nová animace úspěšného slova *All Stars*: klávesy slova se promění v hvězdičky, povyrostou a kolem proletí jiskry.
- Oprava: nad číslicemi po klepnutí nezůstává proužek z uříznuté bubliny.

## 1.280 – 2026-12-29

- Přepnutí profilu (Vzhled i úvod): starý profil zhasne, světlo po sobě problikne přes profily po cestě a rozsvítí se na novém.
- Náhodný vzhled losuje opravdu ze všeho: přibylo střídání barev *Náhodně*, duha u zbývajících barev a vlastní vložená písma.
- Po otevření Vzhledu zůstanou nevybrané profily ztlumené.
- Oprava: přepnutí z výchozího profilu 1 se zbytečně ptalo na neuložené změny.

## 1.279 – 2026-12-29

- Nový tah už nepřeruší animaci toho předchozího: ocas, jiskry, čára, kouř, vlny, Domino i úspěšné slovo doběhnou a nové běží vedle nich.
- *3D obrat*: písmeno se otočí dvakrát.
- *Tvary*: přibyl kosočtverec, kapka a srdíčko.

## 1.278 – 2026-12-29

- Úklid kódu beze změny chování: `KeyboardView.kt` a `Appearance.kt` rozdělené do menších souborů, starý název zůstává jen tam, kde na něm závisí data a odkazy, Clippy bez upozornění.

## 1.277 – 2026-12-29

- Nová stopa *Kouř*: projeté klávesy se zakouří, kouř stoupá vzhůru a rozplyne se.
- Nový efekt po klepnutí *Tvary*: klávesa se promění v trojúhelník, kolečko, čtverec, šestiúhelník nebo obdélník, pokaždé jinak, a zase se vrátí.
- Vlastní písmo: upozornění, že licenci posuzuje uživatel, při vložení i před přidáním klávesnice do galerie.

## 1.276 – 2026-12-29

- Z aplikace zmizela písma Abrakadaboom, Eazy Chat, Matcha Block, Showclick a This Cafe (licence nezmiňuje přibalení do aplikace). Profil, který některé používal, přejde na systémové písmo; vlastní soubor jde vložit v *Tvar → Písmo*.

## 1.275 – 2026-12-29

- Nový zvuk kláves *Vesmír*: jedenáct krátkých kosmických tónů, mezerník, Enter a ⌫ znějí hlouběji.
- Oprava pádu z verze 1.274 na Androidu 8 až 14 (náhodné rozdání barev po swipu a při otevření klávesnice).
- První stisk po zapnutí zvuku už respektuje nastavenou hlasitost.
- Angličtina: sjednocené názvy (*suggestion bar*, *Backspace*) a opravené kostrbaté věty.
- Balíček pro Google Play nese vždy oba jazyky, aby přepnutí jazyka v aplikaci fungovalo.
- Úklid: společné kreslení hlášek v mezerníku a záře po stranách, nepoužité texty, importy a operace jádra pryč; doplněná dokumentace a seznam pro Google Play.

## 1.274 – 2026-12-29

- *Waiting*: u *Střídání* se vybírá i pořadí barev, *Po sobě* nebo *Náhodně*, pro každý stav a každou část (znak, klávesa, obrys) zvlášť. V klidu se náhodné barvy rozdají znovu při každém otevření klávesnice.
- Nový efekt po klepnutí *Guma*: klávesa se pod prstem zmáčkne a po puštění se vypruží zpět.
- Tři nové ocasy: *Neonový*, *Stuha* a *Blesk* (Android 10 a novější, na starším se kreslí *Čára*).
- Nová animace úspěšného slova *3D obrat*: písmena se jedno po druhém otočí v prostoru.

## 1.273 – 2026-12-29

- *Vzhled a rozložení*: při otevření přijede zleva šipka zpět, zprava postupně náhodný styl, sdílení, obnova a uložení, pak se rozsvítí profily, shora přijedou záložky a nakonec karty ze stran. Při návratu zpět všechno odletí v opačném pořadí a až potom se obrazovka zavře.
- Záložky ve Vzhledu se přepínají stejně jako jinde: staré karty odjedou do stran a nové přijedou.
- Mezi záložkami se dá přejíždět tahem prstu doleva a doprava ve všech oblastech: Psaní a gesta, Vzhled a rozložení, Nástroje i Soukromí a systém.
- Výběr jiného profilu ve Vzhledu: klávesnice sjede dolů a vyjede nová. Na hlavní stránce vyjede skutečná klávesnice už v novém vzhledu (otevřená nejdřív sjede) a dá se jako vždy shodit.
- *Schránka*: *Smazat historii* je vidět rovnou, ne až v Pokročilých.
- *Psaní a gesta*: při příjezdu už u kraje neproblikne posuvník a karty se na okraji neořezávají.

## 1.272 – 2026-12-29

- Když klávesnice sama opraví slovo nebo doplní diakritiku, ukáže to na 2 sekundy v mezerníku: červeně původní slovo, zeleně nové. Dvojí klepnutí na mezerník v té chvíli vrátí původní slovo a příště se už neopraví.

## 1.271 – 2026-12-29

- *Waiting*: ve všech čtyřech stavech má znak, klávesa i obrys vlastní volbu druhé barvy, *Přechod* (s výběrem, odkud začíná) nebo *Střídání*. Starší styly vypadají stejně jako dřív.
- *Nástroje*, *Soukromí a systém* a *Psaní a gesta*: při návratu zpět odjedou karty do stran, nadpis s otazníky a záložkami nahoru a zkušební pole dolů, až potom se obrazovka zavře.
- *Psaní a gesta* má stejné příjezdy a odjezdy karet jako Nástroje a tři otazníky: Klepání, Swipe a Gesta.
- *Jazyk*: zespoda vyjede klávesnice a při každé volbě v ní zabliká to, čeho se týká (mezerník, Y a Z, řada číslic, oddělovač, tlačítko maker).
- *Gesta* mají vlastní ukázky: Mazání tahem, nová Caps Lock a schování, Zvětšit a zmenšit a Vějíř znaků. Ve *Swipe* zůstalo psaní, diakritika, kurzor, označování a úprava slova.

## 1.270 – 2026-12-29

- V *ghost modu* se **+** v liště návrhů přetvaruje na **G** a po jeho konci zase zpátky.
- *Nástroje* a *Soukromí a systém*: při otevření přijede nadpis s otazníky a záložkami shora, zkušební pole zespoda a až potom karty ze stran.
- *Vějíř znaků*: každý z pěti znaků má své políčko a mění se zvlášť.
- *Klávesy*: i možnosti při podržení mají každá své políčko (3, u čárky a tečky 5) a v každém může být znak nebo makro, takže na jednu klávesu jdou dát až tři makra. Změny se uloží samy při zavření bubliny, zůstala jen tlačítka Prohodit, Původní a Makro.
- Tlačítko *Makro*: vybereš makro, klepneš na klávesu a přidá se na další volné místo; když je klávesa plná, vybereš, co nahradí. Stejně se chová i volba klávesy v editoru makra. Maker na klávesách může být dohromady 48.

## 1.269 – 2026-12-29

- Klávesnice naležato: klávesy drží stejný poměr šířky k řadě jako na výšku (žádné velké díry) a písmena, nápovědy, mezery i zaoblení se zmenší podle výšky řady, takže nepřetékají.
- Jednoruční režim: tah dvěma prsty od kraje dovnitř zmenší klávesnici a přilepí ji na stranu, ke které táhneš. Šipky vedle ní ji vrátí na celou šířku; vypnout gesto nebo zvolit stranu jde v *Psaní a gesta → Gesta*.
- *Klepání* má čtvrtou ukázku: Jednoruční režim.

## 1.268 – 2026-12-29

- Nové gesto: z mezerníku nahoru na čísla a hned zpátky na mezerník otevře v liště slovo u kurzoru (po swipu to poslední). Přepíšeš ho a Enter ho opraví a uloží do slovníku. Funguje i na starší slovo, do kterého předtím klepneš.
- *Swipe* má osmou ukázku: Uprav a ulož slovo.
- Karty při přepnutí záložky odjíždějí a přijíždějí i v *Soukromí a systému*; příjezd je delší než odjezd.
- Otazníky v nadpisu jsou blíž u sebe.

## 1.267 – 2026-12-29

- *Vzhled a rozložení → Klávesy* má otazník se dvěma ukázkami: Úprava kláves (jiný znak, znaky při podržení, prohození, makro, návrat k původní) a Emoji (podržení tlačítka maker, záložky, hledání podle názvu).
- *Nástroje → Hlas* má třetí ukázku: jak si přidat vlastní hlasový povel a jak ho použít při diktování.
- *Barvy → Základ* má otazník s ukázkou všech stavů: klepání, potom tah jen s ocasem, jen se stopou, jen s úspěšným slovem a nakonec se vším.

## 1.266 – 2026-12-29

- Z hlavní obrazovky zmizely *Náhodný styl* a *Sdílet design*; obojí je dál ve *Vzhledu a rozložení*.
- *Schránka* má svoje ukázky: Kopírování a Vkládání (přesunuté z *Klepání*) a novou Schránka a funkce.
- *Osobní slovník* má dvě nové ukázky: Nauč se z mého textu a Návrh na pročištění.
- Ukázka Ghost mode je v *Soukromí*. V *Záloze* zůstalo Uložení a Obnovení, Skin od kamaráda je pod otazníkem u sdílení ve *Vzhled → Styly*.

## 1.265 – 2026-12-29

- V *Nástrojích* karty při odchodu ze záložky odjedou do stran, každá podle losu, a teprve pak přijedou karty nové záložky.
- *Nástroje* mají čtyři otazníky, přibyl první pro *Schránku* (zatím bez ukázky).

## 1.264 – 2026-12-26

- V *Nástrojích* karty po přepnutí záložky přijedou ze stran, zleva nebo zprava podle losu.
- Otazník otevřené záložky se rozsvítí bliknutím a při odchodu zhasne.
- Vybraná volba má ve všech lištách neonový obrys, který při přepnutí blikne jako hlavní záložky *Vzhledu*.

## 1.263 – 2026-12-26

- Kouř je jen ve vybrané volbě. Při přepnutí z ní vyjede, cestou je tmavě červený a v nové volbě zase zmodrá.
- Přepnutí výběru zní jako krátké ťuknutí místo zafouknutí.

## 1.262 – 2026-12-26

- Kouř mají i záložky obrazovek *Psaní a gesta*, *Nástroje* a *Soukromí a systém*, výběr rozpoznávání řeči a přepínač CZ / EN na hlavní stránce.
- Otazníky s ukázkami jsou nahoře vedle nadpisu: v *Nástrojích* tři (slovník, makra, hlas), v *Soukromí a systém* jeden (zálohy). Svítí jen ten, který patří k otevřené záložce; zhasnutý na ni přepne.
- *Schránka* ukazuje připnuté položky a jde je odepnout.
- *Zálohy* už nemají galerii a sdílení designu, zato mají pole na vyzkoušení psaní.
- *Kam dál* na hlavní stránce: šipka se po klepnutí vyplní modrou, odletí doprava a pak se otevře obrazovka.

## 1.261 – 2026-12-26

- Kouř je ve všech výběrech v jedné liště (Barvy, Efekty, Klávesy, Waiting i volby v ostatních nastaveních) a v bloku hlavních záložek: mimo vybraný díl je tmavě červený, ve vybraném modrý. Nahrazuje čtverečky, vodu a padající znaky.
- Volby v nastavení (třeba *Druhá barva* a směry přechodu ve *Waiting*) jsou místo samostatných tlačítek jedna lišta.
- Přepnutí výběru má zvuk krátkého zafouknutí.

## 1.260 – 2026-12-26

- *Klávesy*: výběr *Písmena / Symboly / Další symboly* plní kouř místo černé díry: starý díl se odfoukne směrem k novému a ten se zahalí.
- Posuvníky při tažení cvachtají jako želé a po puštění se doklepou.
- Přepínače mají zvuk: zapnutí jede nahoru, vypnutí klesá. V tichém režimu telefonu zvuky mlčí.

## 1.259 – 2026-12-26

- Aplikace má pevné barvy: šedočervené pozadí a vše vybrané, zapnuté a zvýrazněné ve světle modré z loga. *Barva akcentu* teď mění jen klávesnici.
- *Vzhled*: hlavní záložky jsou v jednom bloku o dvou řadách a vybraná svítí jako neon.
- *Efekty*: znaky ve vybraném dílu lišty padají pořád, dokud je lišta vidět, a jsou modré.

## 1.258 – 2026-12-26

- *Vzhled*: hlavní záložky jsou zatopené vodou a jen ta vybraná je vypuštěná (místo rtuti).
- *Klávesy*: výběr *Písmena / Symboly / Další symboly* je lišta s černou dírou, při přepnutí se ve starém dílu vcucne a v novém rozvine.
- Želé mají všechny posuvníky v aplikaci.

## 1.257 – 2026-12-26

- *Vzhled*: vybraná hlavní záložka je zalitá rtutí a při přepnutí se rtuť přelije do nové, i mezi řadami.
- *Tvar*: tlačítka posuvníků jsou ze želé, při tažení se nakloní a po puštění se klepou.
- *Efekty*: výběr *Po klepnutí / Při tahu* a *Ocas / Stopa / Úspěšné slovo* jsou lišty, které plní padající znaky.

## 1.256 – 2026-12-26

- *Waiting* má zase jeden výběr stavu nahoře a pod ním všechny karty toho stavu (*Obrys znaků a čísel*, *Barva nápovědy*, *Přechod*). Výběr je lišta jako v Barvách, vybraný díl se ale napustí vodou a při přepnutí se vypustí.

## 1.255 – 2026-12-26

- V záložce *Barvy* je výběr stavu jedna zaoblená lišta: vybraný díl vyplňují čtverečky jako u efektu Pixelious, při přepnutí ve starém slezou dolů a v novém vyrostou odspodu.

## 1.254 – 2026-12-26

- Záložka *Waiting* má tři karty (*Obrys znaků a čísel*, *Barva nápovědy*, *Přechod*), každá s vlastním výběrem stavu (Základ, Po klepnutí, Na stopě, Úspěšné slovo), a náhled zvolený stav předvádí.

## 1.253 – 2026-12-26

- Délku ghost modu jde v *Soukromí a systém → Soukromí* nastavit na 5, 10 nebo 15 minut a změna se projeví i na právě běžícím odpočtu.

## 1.252 – 2026-12-26

- Galerie vzhledů se otevírá v kartě prohlížeče nad aplikací (aplikace dál nemá internet) a tlačítko **Použít** v galerii otevře výběr profilu i tehdy, když se stejná klávesnice použije znovu.

## 1.251 – 2026-12-26

- Na hlavní obrazovce se profily, **Náhodný styl** i **Sdílet** dělají rovnou tam (náhodný styl po potvrzení přepíše vybraný profil), v nabídce sdílení přibylo **Přidat do galerie** a tlačítko **Použít** na webu galerie otevře aplikaci s výběrem profilu.

## 1.250 – 2026-12-26

- V nabídce *Sdílet klávesnici* přibylo **Uložit snímek do telefonu**: obrázek klávesnice bez popisku se uloží do *Pictures/Tomovnice* (pod 2 MB, bez nového oprávnění; na Androidu 9 a starším se nabídne k odeslání).

## 1.249 – 2026-12-25

- Předělané nastavení (čtyři oblasti se záložkami, hledání, ukázky efektů v dlaždicích), hlasitost zvuku kláves, varování při tahu do číslicové řady, nejmenší šířka kláves podle velikosti písma tlačítko Vložit kód, ukázky ve smyčce v Barvách, stejné dlaždice profilů všude a plynulý konec efektu úspěšného slova, slovník, makra, diktování a záloha přímo v záložkách, Waiting otevřená, Uložit jako ikona, duhová výplň náhodného stylu, ztlumené nevybrané profily, ikony lišty jako vektory jedné barvy, chybový tón jen když tah nedá slovo, víc způsobů plnění náhodného tlačítka, zelená aktivace, opravy angličtiny a úklid nepoužitých textů, obrázků a zdvojeného kódu; v osobním slovníku návrh na pročištění překlepů (maže se jen to, co sám zaškrtneš).
- Do kláves jde vložit vlastní písmo ze souboru `.ttf` nebo `.otf` (*Vzhled → Tvar → Písmo*); zůstává jen v telefonu a v kódu designu se nahrazuje systémovým.

## 1.248 – 2026-12-24

- Náhodný styl losuje i mezery mezi klávesami, oddělovač, barvu klávesy po klepnutí a obrys čísel, občas použije duhu a všechny tloušťky písma; přibyl seznam úkolů před Google Play ([docs/todo-play.md](docs/todo-play.md)).

## 1.247 – 2026-12-24

- Klávesnice se přizpůsobuje i klepání (citlivá místa písmen se posouvají podle skutečných klepnutí, jde vypnout a zapomenout) a tlačítko Nauč se z mého textu otevře okno, ze kterého se slova a jejich návaznosti zapíšou do osobního slovníku.

## 1.246 – 2026-12-24

- Učení: neznámé slovo platí za známé až po druhém použití (ručně přidané nebo vybrané přesně tak, jak bylo napsané, hned), prohozená písmena a sousední klávesy se opravují lépe, náhrada vybraná třikrát se dělá sama a ručně přepsaný překlep se bere jako oprava; v Osobním slovníku je zatím nefunkční tlačítko Nauč se z mého textu, opravená angličtina.

## 1.245 – 2026-12-23

- Ve Waiting se sekce jmenuje Obrys znaků a u Na stopě a Úspěšné slovo už není barva obrysu čísel (nepoužívala se).

## 1.244 – 2026-12-21

- Tlačítko OK ve výběru barvy je vidět i při tmavé barvě akcentu (dřív splývalo s tmavým oknem).

## 1.243 – 2026-12-21

- Seznam písem v nabídce jde opravdu posouvat (tři položky vidět, zbytek tahem), dřív ho přebíjelo posouvání celé obrazovky.

## 1.242 – 2026-12-20

- Přibyla písma Showclick, Abrakadaboom a This Cafe, seznam písem ukazuje tři položky a zbytek se posouvá, a pod výběrem je upozornění, že ne každé písmo má všechny znaky.

## 1.241 – 2026-12-20

- Znaky, které vybrané písmo nemá (např. háčky v Eazy Chat), se kreslí písmem Oxanium.

## 1.240 – 2026-12-20

- Přibyla písma Black Ops One (OFL), Bungee (OFL) a Eazy Chat (zdarma i komerčně) a středová čárka efektu Obvod je o 30 % průhlednější.

## 1.239 – 2026-12-20

- Barva obrysu (klávesy i znaku) po klepnutí už po zhasnutí neonu znovu nenaskočí, klesá stejně jako efekt.

## 1.238 – 2026-12-20

- Obvod: středová čárka je nenápadná (slabá bílá, bez záře) a začíná na libovolné straně klávesy, ne pořád nahoře.

## 1.237 – 2026-12-20

- Obvod: čára vyjede ze středu klávesy na hranu, obejde celou klávesu, vrátí se kolem klávesy a zajede zpět do středu.

## 1.236 – 2026-12-20

- Výplň po tahu je o čtvrt vteřiny pomalejší, barvy klepnutí (klávesa, znak, obrys, nápověda) mizí společně s efektem, duha se ukáže v kolečku barvy pozadí a textu, ikona jazyka v nabídce ?123 je tenká jako ostatní a nabídka říká jen Nastavení, ukázky v Po klepnutí a Swipe běží vždy na písmenech. Waiting má nově Přechod, Obrys (i obrys čísel) a Barvu nápovědy s výběrem stavu (Základ, Po klepnutí, Na stopě, Úspěšné slovo).

## 1.235 – 2026-12-20

- Vložení kódu nabídne výběr profilu 1–5 (i z odkazu), QR je jen malá ukázka a posílá se odkaz, web má tlačítko Otevřít v aplikaci, dokumentace sdílení (docs/sharing-web.md).

## 1.234 – 2026-12-20

- Klávesa ?123 má v rohu miniaturní kolečko nastavení (nápověda k podržení). Tlačítko Sdílet ve Vzhledu a rozložení otevírá okno Vložit klávesnici / Sdílet klávesnici (odeslat kamarádovi, jen kód, QR s odesláním odkazu). Kódy začínají NICE1- (starší TOMO1- a FAZT1- se berou), odkaz otevře aplikaci k výběru profilu, jinak web s Google Play. „Zadat kód“ ze Zálohy zmizelo, ukázka v nápovědě Zálohy ukazuje nový postup.

## 1.233 – 2026-12-17

- Ukázka IV. Kopírování v návodu k psaní: žlutý obrys kolem návrhu po dobliknutí zmizí, už nezůstává viset.

## 1.232 – 2026-12-17

- Stopa swipu a jiskry se kreslí nanejvýš do lišty návrhů (v náhledu do řádku Náhled), přechody barev se na mezerníku roztáhnou na celou šířku a náhodný styl losuje i výšku a šířku kláves, zaoblení, velikost znaků a nápovědy.

## 1.231 – 2026-12-17

- Tlačítko TEST je v řádku Náhled hned nad klávesnicí, ne v hlavičce.

## 1.230 – 2026-12-17

- Efekt Řez rozřízne klávesu z libovolné strany; v O aplikaci přibyl otazník v kolečku.

## 1.229 – 2026-12-16

- Efekt Plazma je delší a hustší; barva a obrys znaku i obrys klávesy po tahu nebo klepnutí doznívají bez probliknutí; hlášky při otevřené klávesnici proběhnou přes mezerník, jinak se ukážou jako dosud.

## 1.228 – 2026-12-16

- Opravená anglická ukázka tvarů v liště a drobnosti v angličtině; chyby při zálohování a volání jádra se zapisují do systémového logu (jen druh chyby, bez textu).

## 1.227 – 2026-12-16

- Úklid kódu beze změny chování: panely schránky, povelů a emoji mají společný základ, efekty po klepnutí a konstanty klávesnice vlastní soubory a jádro je rozdělené na menší moduly.

## 1.226 – 2026-12-16

- V O aplikaci je odkaz na zásady ochrany soukromí, v angličtině jsou opravené drobnosti, verze jádra sedí s verzí aplikace a dokumentace je doplněná.

## 1.225 – 2026-12-16

- Efekt po klepnutí Duch posílá dva pulzy po sobě: první dojede a zmizí, teprve pak vyrazí druhý.

## 1.224 – 2026-12-16

- Označování mezerníkem po tahu do strany a potom nahoru už neproblikává: běží vždy jen jeden směr (slova, nebo řádky) a přepíná se bez zvednutí prstu.

## 1.223 – 2026-12-16

- Galerie vzhledů je na adrese galerie.totujestenebylo.cz a otevře se i z hlavní obrazovky (nad Vzhledem a rozložením) a z okna pod otazníkem; řádek Galerie obíhá červenomodrý obrys.

## 1.222 – 2026-12-16

- Druhá řada karet v ukázkách je vidět, tlačítko maker nejde skrýt, ukázka použití makra běží na klávesnici v ukázce překladu je vidět přepsaný text a tah po mezerníku už nezamyká směr, takže kurzor i označování jdou vést šikmo.

## 1.221 – 2026-12-16

- Duha má 16 barev, stín pod klávesami se zapíná k obrysu (ne k barvě kláves), zkopírování v ghost modu blikne zeleně a řekne, že se nic neukládá, v Psaní přibyla ukázka Ghost mode a vějíř ve Swipe je nově VI. ukázka.

## 1.220 – 2026-12-16

- Ukázky maker a nastavení hlasu vypadají jako skutečné obrazovky, v Psaní přibylo vkládání tahem ze schránky a ukázky mají nové pořadí, karty v Záloze a Hlasu se jmenují Ukázka I–III a tlačítka diktování mají obrys v barvě akcentu.

## 1.219 – 2026-12-16

- Přibyly ukázky Poloha řad a Mluv česky, píše anglicky; ukázky v Hlasu mají karty a psaný úvod a tlačítka na obrazovce diktování mají obrys.

## 1.218 – 2026-12-16

- Jazyk se přepíná v nabídce po podržení ?123 (ne podržením mezerníku); úprava řad umí vybrat řadu a posunout ji šipkami; u polohy znaků přibyla ukázka pod „?“; čára Kreslení jde nejvýš do lišty návrhů, záře po stranách leží pod klávesami a ukázky mají lištu jako skutečná klávesnice.

## 1.217 – 2026-12-15

- Pixelious se skládá z kostiček o něco pomaleji a už bez přejíždějícího lesku; čára Kreslení se při odjezdu už neobjeví naráz nad klávesami, nad ně se dostává postupně.

## 1.216 – 2026-12-15

- Oprava profilů vzhledu: obrazovka Vzhled ležící na pozadí už neukládá po přepnutí nový profil do toho předchozího.

## 1.215 – 2026-12-15

- Offline diktování má nad mikrofonem přepínač Cz→Cz / En→En / Cz→En (mluvíš česky, píše se anglicky); volba se pamatuje a dřív se jazyk bral jen z klávesnice.

## 1.214 – 2026-12-14

- Příprava pro Google Play: tlačítko podpory je zatím schované, balíček nese symboly nativních knihoven pro hlášení pádů a přibyly texty a grafika stránky v obchodě.

## 1.213 – 2026-12-14

- Ghost mode jde vypnout dřív dalším dvojklepem na tlačítko maker.

## 1.212 – 2026-12-14

- Ghost mode: dvojklep na tlačítko maker na 5 minut vypne veškeré zaznamenávání (učení, slovník, historie schránky, nedávná emoji, záznam tahů); mezerník ukazuje odpočet a okraje klávesnice ztmavnou do fialova.

## 1.211 – 2026-12-14

- Zkopírovaný text jde přetáhnout prstem: podrž ikonu schránky v liště, táhni nahoru a pusť na místě, kam ho chceš vložit.
- Opraveno: obrys znaku (Waiting) je vidět i na tučnějších písmenech, má ho i bublina po klepnutí, efekt řezu a letící úspěšné slovo; vybrání jeho barvy obrys rovnou zapne.

## 1.210 – 2026-12-14

- Ukázky ve Swipe: nová **I. Psaní tahem** (klasický tah), dosavadní je **II. diakritika a zdvojená písmena**, ostatní se posunuly; **VII. Vějíř znaků** má nový úvod a na konci poznámku pro klávesnici bez řady čísel.
- Po běžném zkopírování textu v libovolné aplikaci zazáří strany klávesnice zeleně (dřív jen po kopírování tlačítkem klávesnice).

## 1.209 – 2026-12-14

Ve Vzhledu a rozložení svítí zapnuté tlačítko Test žlutě a v Konfiguraci klávesnice zhasne; šipka zpět je stejná jako jinde, bez výplně a obrysu.

## 1.208 – 2026-12-14

Pixelious má na Androidu 13 a novějším shader (čtverečky naskakují se zábleskem, přejede je lesk a rozpadnou se), na starších telefonech vypadá jako dřív; efekt trvá o čtvrt sekundy déle.

## 1.207 – 2026-12-14

Opraveno: efekt Obvod umí duhu i jako druhou barvu, barva obrysu znaku po klepnutí a u úspěšného slova se ukáže, lišta návrhů ladí s přechodem pozadí zdola a u stopy Kreslení leží úspěšné slovo nad čarou.

## 1.206 – 2026-12-14

V Záloze a obnovení je tlačítko Prohlédnout galerii: otevře webovou galerii vzhledů v prohlížeči (aplikace sama internet dál nemá).

## 1.205 – 2026-12-14

Stopa Kreslení při odjezdu je vidět celá (i v mezerách mezi klávesami) až za okraj klávesnice.

## 1.204 – 2026-12-14

Stopa Kreslení drží 2,5 s a potom celá odjede do klávesy Smazat a za okraj (0,5 až 1 s, pokaždé trochu jinak).

## 1.203 – 2026-12-14

Nové efekty v okně Co je nového jsou klepací: nastaví efekt a otevřou jeho výběr s ukázkou.

## 1.202 – 2026-12-13

Ukázka posunu kurzoru mezerníkem nově ukazuje i chození po řádcích nahoru a dolů od místa, kde prst začal.

## 1.201 – 2026-12-13

Ukázka posunu kurzoru se přesunula z Psaní do Swipe (šest ukázek ve dvou řadách), v Psaní je nová ukázka Kopírování s rychlými akcemi a nové slovo ve slovníku blikne zeleně a modře.

## 1.200 – 2026-12-13

Po aktivaci klávesnice se jednou ukáže čtyřstránkové uvítání a potom ztmavená obrazovka s otazníkem novinek; po potvrzení novinek se vše odtmaví.

## 1.199 – 2026-12-13

Úklid kódu beze změny chování: služba klávesnice a nastavení v jádře jsou rozdělené do menších souborů a zmizela nepoužitá operace pinch.

## 1.198 – 2026-12-13

Kulaté otazníky jsou žluté s pulzujícím obrysem, pod výběrem efektu je popis jen zvolené možnosti a okno Co je nového je aktualizované.

## 1.197 – 2026-12-13

Tah z mezerníku nahoru a dolů posouvá kurzor po řádcích, klávesa s makrem i znaky ukáže při podržení všechno, makro je vidět v Konfiguraci klávesnice, Náhodně losuje i nová nastavení a proběhl úklid nepoužitého kódu.

## 1.196 – 2026-12-13

Kreslení je pod znakem, ve Waiting jde nastavit obrys znaku po klepnutí, na stopě i u úspěšného slova a začátek přechodu zvlášť pro každý stav.

## 1.195 – 2026-12-13

Klávesa makra vypadá jako klávesa pod příkazem, O aplikaci má přehledné zdroje a licence na jedné stránce a obrázek v něm na klepnutí reaguje.

## 1.194 – 2026-12-13

Pixelious umí dvě barvy půl na půl, záloha nese i otevření kategorie IV, tlačítko TEST je průhledné s obrysem a Kreslení zase kreslí jen na klávesách.

## 1.193 – 2026-12-13

Znaky při podržení (nejvýš 3) se ukazují kolem klávesy do tří směrů, popis v Konfiguraci klávesnice, nový obrázek v O aplikaci, obrázek makra youdontsay a nová ikonka Po klepnutí.

## 1.192 – 2026-12-13

Nová animace úspěšného slova Pixelious, šest nových obrázků maker a u makra jde rovnou vybrat klávesu, na které bude.

## 1.191 – 2026-12-13

O aplikaci ukazuje zdroje dat, odkaz na zdrojový kód a licence, místo maskota je malá brokovnice, ikona pro Play má průhlednost a doplněné licence písem.

## 1.190 – 2026-12-13

Správné zvuky výstřelu a nabití s doloženou licencí, autoři uvedení v O aplikaci a pohyb předpažbí sladěný s novým zvukem.

## 1.189 – 2026-12-13

Nové zvuky výstřelu a nabití v úvodu, ikonka u kategorie Základní a doplněné údaje o původu ikon a zvuků.

## 1.188 – 2026-12-13

Kategorie ve Vzhledu a tlačítka zálohy mají ikonky, obrázky maker piky, kříže a lebka jsou ve stejném stylu jako srdce a čtyřlístek má oddělené lístky.

## 1.187 – 2026-12-13

Zkušební reklama je pryč, DONATE oznámí připravovanou platební stránku a doplněná dokumentace včetně cesty do Google Play (docs/obchodplayroad.md).

## 1.186.1 – 2026-12-13

Výsledné slovo u stylu Text je vybraným písmem kláves.

## 1.186 – 2026-12-13

U stylu Text se pozice slova nastavuje přetažením rámečku nad náhledem (od místa nad lištou návrhů po polovinu obrazovky) a slovo tam doletí i nad klávesnici; proběhl i zbytek úklidu varování.

## 1.185.5 – 2026-12-13

U efektu Barvy se v Po klepnutí III neukazuje druhá barva klávesy a proběhl další úklid varování z vývojového prostředí.

## 1.185.4 – 2026-12-13

Další úklid varování z vývojového prostředí, beze změny chování.

## 1.185.3 – 2026-12-13

Úklid varování z vývojového prostředí (nepoužité importy a části kódu), beze změny chování.

## 1.185.2 – 2026-12-13

Úklid kódu bez změny chování: zobrazení klávesnice je rozdělené do samostatných souborů a ukázka v Hlasu má stejné okraje jako ostatní.

## 1.185.1 – 2026-12-13

Úklid kódu bez změny chování: okna ukázek mají jeden společný základ a lišta s panely je rozdělená do samostatných souborů.

## 1.185 – 2026-12-13

Opravená angličtina, ukázky zálohy píšou text postupně a opakují se, při nahrání zálohy jsou vidět i moje profily, záloha nese i jazyk aplikace a Náhodný styl losuje také písmo, tloušťky, ocas a vzhled stopy.

## 1.184 – 2026-12-13

Podržený mezerník označuje i po řádcích nahoru a dolů, po přidání slova strany dvakrát bliknou (žlutě a modře), načtený model řeči má tlačítko „Model je načtený“ se zeleným obrysem a upravené ukázky v Hlasu, Slovníku a Psaní.

## 1.183 – 2026-12-13

Zvětšování a zmenšování klávesnice dvěma prsty funguje plynule (výška kláves 40–72 dp), profily 1–5 mají nové výchozí vzhledy (Default, Amber, Paper, Black&white, No way!) a vypadají jako skutečné klávesy, upravené ukázky v Psaní a Swipe.

## 1.182 – 2026-12-13

Kreslení barví přes celou klávesnici a drží 3 s, v nastavení polohy je Zamknout vše, v Rychlém nastavení barva akcentu, přerovnané a obnovené připravené styly (nově No way!), duha u všech barev (i u druhých barev číslic) a u animace Text nastavitelné místo dopadu a druhá barva jako přechod.

## 1.181 – 2026-12-13

Ve Stopě přibylo Kreslení (tenká čára přesně po dráze prstu), Duch dělá dvě vlny po sobě, Obvod po dojetí počká a vrátí se a efekt Barvy v ukázce už nebarví stejná písmena najednou.

## 1.180 – 2026-12-13

Bez efektu lze zvolit barvu klávesy po klepnutí (i s druhou barvou); druhé barvy stopy a úspěšného slova tvoří přechod místo střídání po klávesách.

## 1.179 – 2026-12-13

V O aplikaci přibylo „?“ s poděkováním a oknem na dobrovolnou podporu; příspěvek i reklama jsou zatím jen nanečisto.

## 1.178 – 2026-12-13

Po zkopírování označeného textu tlačítkem schránky proběhne v mezerníku „Zkopírováno“ a strany klávesnice krátce zeleně zazáří.

## 1.177 – 2026-12-13

Nový výchozí vzhled profilu 1; tlačítko schránky zkopíruje označený text; v konfiguraci klávesnice otevírá čárka a tečka svislou nabídku nahoru jako při psaní.

## 1.176 – 2026-12-13

Při drženém Shiftu se znak smazání poskládá v šipku Zpět, která po klepnutí zčervená a obloukem odletí; změna barvy při výběru už nezastavuje ukázky v náhledu.

## 1.175 – 2026-12-13

Makro jde na klávesu dát už jen na podržení (starší na klik se tam přesunou), posuvník šířky klávesy má vlevo nejužší klávesy a okénko Klik/Podrž má obrys v barvě akcentu.

## 1.174 – 2026-12-13

Obnova zálohy profily 1–5 přepisuje a předtím nabídne, které vlastní ponechat, s náhledem profilů ze zálohy; v Záloze a obnovení přibylo „?“ se třemi ukázkami (uložení, nahrání, kód od kamaráda).

## 1.173 – 2026-12-12

Odstraněna účtenka opravy (štítek nad klávesnicí po samočinné opravě) i její nastavení; klepnutí na klávesy pažby v úvodu přehrává zvuk kláves 2.

## 1.172 – 2026-12-11

Nadpis hlavní obrazovky je jen text Tomovnice bez bílého pozadí a jeho části při spuštění přijedou z různých stran (To zleva, mov a ni shora, ce zprava); dokud klávesnice není aktivní (první spuštění), je vše kromě nadpisu a aktivace ztmavené.

## 1.171 – 2026-12-11

Úvod má jiný průběh: pomalu se ukáže jen brokovnice, vystřelí a nabije, pak se na pažbě proklikají klávesy, objeví se název Tomovnice a úvod přejde do nastavení.

## 1.170 – 2026-12-11

Nový úvod: výstřel (zpětný ráz a záblesk) a pak krátké nabití, každé s vlastním zvukem (`strela.mp3`, `nabiti.mp3`); v nastavení nahoře je jen název Tomovnice, ukázková klávesa při nastavení polohy znaku je T, odstraněny staré audity a roadmapa a staré APK.

## 1.169 – 2026-12-11

Ukázka úspěšného slova (i ostatních částí) nahoře se po změně barvy znovu rozběhne a hotové styly Amber a Paper vždy vycházejí ze základního vzhledu, takže po předchozím stylu nezůstanou zbytky.

## 1.168 – 2026-12-11
Nové pořadí a názvy připravených stylů (přibyl Black&white). Poloha znaku a nápovědy se nastavuje na zvětšené klávese a jednotlivá písmena jde zamknout. Prohozené barevné přechody v nastavení.

## 1.167 – 2026-12-11
Na hlavní obrazovce je žluté „?“ s přehledem novinek.

## 1.166 – 2026-12-11
Tlačítko TEST je ve všech kategoriích Vzhledu a svítí žlutě, když je zapnuté. Konfigurace klávesnice je bez popisků a s barevnými tlačítky, která jsou vidět stále. Nastavení má barevný přechod na pozadí a nová je i animace tlačítka Uložit.

## 1.165 – 2026-12-11
Vzhled ocasu, stopy, animaci slova i efekt po klepnutí vybíráš v okně s ukázkou nahoře a seznamem pod ní; ukázky jsou na jedné řadě kláves TOMOVNICE přes celou šířku.

## 1.164 – 2026-12-11
Nová podoba brokovnice s obrysem: v ikoně aplikace i v úvodním logu, obojí na bílém pozadí.

## 1.163 – 2026-12-11
Dokončen refaktoring: obrazovka Vzhled je rozdělená do menších souborů, okna sdílejí společný kód a GitHub už do jazyků projektu nepočítá převzatou knihovnu whisper.cpp.

## 1.162 – 2026-12-11
Kreslení klávesnice je rozdělené z KeyboardView.kt do sedmi souborů beze změny chování.

## 1.161 – 2026-12-11
Mezi připravenými styly jsou nově lo, ko a mo a nový test hlídá, aby se náhradní výchozí hodnoty v Kotlinu nerozešly s Rustem.

## 1.160 – 2026-12-11
Aplikace se jmenuje Tomovnice, má nové logo s brokovnicí, ikonu a úvodní animaci s klepáním na klávesy v pažbě a makra mají osm nových obrázků místo dřívějších memů.

## 1.159 – 2026-12-11
Ikona schránky je znovu ta s nápisem Ctrl+C, v Hlasu přibylo „?“ s ukázkou Jak začnu diktovat a zásady soukromí mají vlastní veřejnou stránku.

## 1.158 – 2026-12-11
O aplikaci uvádí autory písem a přibyl dokument docs/licence.md s licencemi cizího obsahu.

## 1.157 – 2026-12-11
Přibyla písma Chango, Matcha Block a Super Bopstar a z aplikace zmizela Stabillo Medium a Gunplay 3D kvůli licencím.

## 1.156 – 2026-12-11
Stín pod klávesami je ve výchozím stavu vypnutý.

## 1.155 – 2026-12-11
Ve Swipe jde zvolit Bez ocasu, Bez stopy nebo Bez animace a ostatní volby té části se zatmaví, Waiting má barvy nápovědy po klepnutí, na stopě a u úspěšného slova, kopírování kódu barvy se animuje, ve zkušebním psaní tři slova odjedou doprava a bod v ukázkách je menší s novými obrysy.

## 1.154 – 2026-12-11
Záloha má jen dvě tlačítka Uložit a Nahrát: nejdřív s heslem nebo bez, pak vše nebo jednotlivě; bez hesla jde po varování uložit cokoli a vrácení nahrání se nabízí hned po něm.

## 1.153 – 2026-12-11
Záloha má tlačítko Zálohovat vše a nový postup (heslo ano / ne, heslo s okem pro zobrazení, 12 slov, kontrola tří, potvrzení), tlačítko se záložními slovy zmizelo a u každého výběru barvy jde kód barvy zkopírovat jedním klepnutím.

## 1.152 – 2026-12-11
Nová záloha: vybíráš, co uložit, citlivé části jsou vždy šifrované a otevře je heslo (s ukazatelem síly, Argon2id) nebo 12 záložních slov, před obnovou je náhled se zvýrazněnými odkazy, import jde vrátit a soubor sám nikdy nezapne diktování přes službu telefonu; model pro offline diktování se přijme jen se správným otiskem souboru.

## 1.151 – 2026-12-11
Tlačítko maker + smajlíci je nově ve Vzhledu v kategorii Základní nad písmem a vějíř znaků se po puštění plynule zatáhne (po výběru nejdřív ostatní znaky a chvíli po nich vybraný).

## 1.150 – 2026-12-11
V náhledu v Po klepnutí a Swipe jezdí bod (přijede zleva, klepne nebo drží a táhne) a další kolo začne až po doběhnutí animací, vybraný znak ve vějíři má větší kolečko, angličtina používá jednotně americký pravopis a z projektu zmizely dva historické dokumenty a pět nepoužitých textů.

## 1.149 – 2026-12-11
Přibylo písmo Oxanium s nastavitelnou tloušťkou, nahoře v kategorii Swipe běží ukázka vybrané části (ocas, stopa, úspěšné slovo), bod v ukázkách je plná tečka a při držení tečka v bílém kolečku (stejnou hlavičku má vlnitý ocas), ocas mizí pomaleji a export, import a smazání záznamu tahů se přesunuly ze Zálohy do Swipe.

## 1.148 – 2026-12-11
Swipe je rozdělený na Ocas, Stopu a Úspěšné slovo (každé s I, II, III), ocas dojíždí za prstem a nově umí vlnitý vzhled a délku, stopu jde vypnout samostatně, efekt po klepnutí se vybírá v okně s ukázkou na třech klávesách (samostatná klávesa T je pryč), bod v ukázkách má stavy volný, klepnutí a držení, Ukázka I ve Swipe pomalu předvádí čekání na y → ý a z aplikace zmizela tři písma.

## 1.147 – 2026-12-09
Kategorie Po klepnutí (dřív Animace po kliknutí) má samostatnou klávesu T, na kterou stále klepá bod a ukazuje jen právě upravovanou vlastnost; II je barva znaku a obrysu, III druhá barva klávesy, znaku a obrysu.

## 1.146 – 2026-12-09
Při drženém Shiftu lze na Smazat klepat opakovaně a každé klepnutí vrátí další krok mazání (po slovech nebo po smazaných úsecích), v ukázce V druhý prst dojede na Smazat ze středu klávesnice.

## 1.145 – 2026-12-09
Zpět se nově spouští podržením Shiftu a klepnutím druhým prstem na Smazat (tah nahoru z Smazat zrušen), znaky ve vějíři jsou o pětinu větší, mají obrys v barvě akcentu a horní znak je výš, v Psaní přibyla Ukázka V Krok zpět.

## 1.144 – 2026-12-09
Tah z krajní klávesy horní řady (1 a 0, bez řady čísel q a p) po klávesách dovnitř rozvine vějíř pěti znaků (vlevo + × ÷ = %, vpravo ( ) [ ] &), který jde nastavit ve Swipe a vyzkoušet v nové Ukázce V, podržení , a . funguje i po přemapování kláves a na obou stránkách symbolů a Slovník má Ukázku III o přidání předchozího slova.

## 1.143 – 2026-12-09
Tah z klávesy smazání nahoru nabídne Zpět a vrátí smazaný text (znak, slovo i to, co smazala guma), podržení , a . ukáže znaky přesně tak, jak je uživatel nastaví v Konfiguraci klávesnice (výchozí čárka -_@/"), ukázka IV ve Swipe mění velikost klávesnice od horního okraje a spodek zůstává dole, kategorie Velikosti a pozice a Barvy jsou bez čísla a jádro má opět stejné číslo verze jako aplikace.

## 1.142 – 2026-12-09
Kulatá „?“ mají žlutý obrys, okno s ukázkami má žlutý rámeček a zkopírovanou citlivou informaci (heslo, kód) lze vložit z lišty predikce, kde je jen zámek s tečkami a nikam se neukládá.

## 1.141 – 2026-12-09
Hláška o zkopírované citlivé informaci začíná větou „Citlivá data zkopírována.“ a pak pokračuje „Nikam se neukládají!“.

## 1.140 – 2026-12-09
Ve Swipe přibyla ukázka IV. Zvětšit a zmenšit se skutečnou klávesnicí: dva prsty se přisunou k sobě a klávesnice se zmenší, pak se roztáhnou a naroste.

## 1.139 – 2026-12-09
Citlivá informace ve schránce dvakrát silně zabzučí a ukáže „Nikam se neukládá!“ se zámkem, oranžová záře leží pod klávesami a plynule se rozsvítí, Enter má vždy výplň v barvě akcentu a velikost klávesnice se při svírání a rozevírání dvou prstů mění živě.

## 1.138 – 2026-12-09
Účtenka, která zmizí sama, odjede doprava jako při příchodu další, Barvy jsou přeskupené (I základní, II bublina, obrys, nápověda a číslice, III druhé barvy) s blikáním podle toho, co se mění, a barva bubliny a lišty variant se při tažení ukazuje živě.

## 1.137 – 2026-12-09
Prodloužené tlačítko u . a , po výběru znaku zajede zpět na klávesu, po tahu se další návrhy ukážou vedle sebe, ikona vložení čísla je stejná jako ikona schránky, plus přidá celé slovo, ve kterém stojí kurzor, a ukázka Slovníku II to předvádí na slově babičku.

## 1.136 – 2026-12-09
Kategorie 1 se jmenuje Velikosti a pozice (I výška, šířka, zaoblení, velikost znaků a nápovědy; II mezery, tloušťka znaků a číslic, tlačítko maker; III polohy), každé nastavení bliká to, čeho se týká (strany, rohy, mezery, znaky, nápověda), a dlouhé slovo v liště i v nabídce dalších návrhů se pomalu posouvá, aby bylo vidět celé.

## 1.135 – 2026-12-09
Dlouhé slovo v nabídce dalších návrhů se posouvá, dvojklep na návrh v liště otevře slovo k úpravě přes plus, po tahu podržení návrhu ukáže další dvě slova a zkopírovaná citlivá informace spustí ve mezerníku hlášku se zámkem a oranžovou záři po stranách.

## 1.134 – 2026-12-09
Podržení kláves , a . otevře svislou nabídku, která se natáhne nahoru (nejvýš do řady čísel) s pěti znaky oddělenými jemnou čárou, blikání oddělovače sedí na skutečné čáře, při vypnutí řady čísel bliká jen nápověda a v Psaní přibyla ukázka IV. Lišta predikcí.

## 1.133 – 2026-12-09
Lišta nabídne Sdílet? i u odkazu zapsaného jako [www.x.cz](https://www.x.cz) a Napsat? u e-mailu (i když telefon nedá časové razítko schránky), telefonní číslo je v liště celé s malým tlačítkem pro vložení, kalkulačka umí procenta (10%250), stín kláves se zapne jen s vybranou barvou kláves a při ukázce se opravdu odsune, po vstupu do Vzhledu jde na náhledu psát a ukázky ve Swipe a v Psaní používají skutečnou klávesnici (švih mezerníkem o celé slovo, číslo 777 000 111, procenta).

## 1.132 – 2026-12-09
Kalkulačka v liště násobí i písmenem x (a X), v Psaní přibylo „?“ se třemi animovanými ukázkami (mezerník a posun kurzoru, kalkulačka, přidání kontaktu ze schránky) a ukázky Slovníku používají společný základ.

## 1.131 – 2026-12-09
Náhled klávesnice se ve Vzhledu a rozložení ukáže hned po vstupu, účtenka vyjede jen na tři čtvrtiny, drží 3 s, nové slovo má zeleně a původní červeně na poloprůhledném pozadí, ikony plus a mikrofonu mají silnější linku, ukázky ve Slovníku používají skutečnou klávesnici, lištu a plus a názvy ukázek jsou nahoře v nadpisu okna (Slovník i Swipe); návod k makrům ukazuje, že příkaz může začínat jakkoli.

## 1.130 – 2026-12-09
Ve Vzhledu je nahoře samostatně automatické ukládání, pod ním Rychlé nastavení s pěti připravenými styly (fAZT!, Night, Amber, Paper, Sand) a kategorie Základní místo 0. Rychle; náhled bliká i při úpravách v Rychlém nastavení a blikání odpovídá tomu, co se mění.

## 1.129 – 2026-12-09
Účtenka opravy je vidět jen jedna a vpravo: nová vyjede zespodu a ta předchozí odjede doprava; v Psaní přibyl vypínač Účtenky oprav.

## 1.128 – 2026-12-09
Ve Slovníku přibylo „?“ se dvěma ukázkami (přidání nového slova a přidání napsaného slova) a ikony plus a mikrofonu v liště mají o 10 % silnější linku.

## 1.127 – 2026-12-09
Rychlé volby se z hlavní obrazovky přesunuly úplně nahoru do Vzhledu a rozložení, psaní tahem a gesta z Psaní do Swipe, historie schránky drží 100 položek (bez otazníku u přepínače) a výchozí profil má řady odemčené.

## 1.126 – 2026-12-09
Barva se na klávesnici mění už během tažení ve výběru, druhá barva po klepnutí s volbou Přechod dělá přechod i přes klávesu u efektu Neon, ve Waiting přibyl obrys čísel s barvou, čára, čárkovaná a pixelová stopa jsou o třetinu delší, všechny druhy stopy jsou ve Swipe II a nový výchozí vzhled (profil 1) vychází z autorova třetího profilu.

## 1.125.1 – 2026-12-09
Nový text zprávy v ukázce makra s e-mailem (česky i anglicky).

## 1.125 – 2026-12-09
Ukázky ve Swipe (mýdlo, přerušit, mazání tahem, označování mezerníkem) se stále opakují a přepínače nahoře se jmenují jen Ukázka I, II a III; návod k makrům místo IBANu předvádí makro s e-mailem (/email).

## 1.124 – 2026-12-09
Diktování je ve výchozím stavu vypnuté a v nastavení Hlas se vybírá offline model Whisper (uživatel si ho sám stáhne a načte ze souboru) nebo služba telefonu; Vosk a přibalený model jsou pryč.

## 1.123 – 2026-12-09
Offline diktování už neskončí po první krátké pauze, řídí se nastaveným tichem před koncem a výchozí ticho se prodloužilo na 3 s.

## 1.122 – 2026-12-09
Zkušebně na větvi vosk: čeština se diktuje offline knihovnou Vosk s modelem přibaleným v APK, bez služeb telefonu a bez internetu.

## 1.121 – 2026-12-09
Aplikace cílí na Android 16 (API 36), běží na Androidu 8.0 a novějším a i na 32bit telefonech: na Androidu pod 13 kreslí efekty kláves jednodušší náhrada místo shaderů a vibrace, tlačítko zpět, okraje obrazovky, import slovníku a diktování mají starší cestu.

## 1.120 – 2026-12-08
Náhled v nastavení po posunutí řad už nemá nad klávesami prázdný pruh, po odeslání zprávy se rozepsané slovo nemá vracet do pole (mezerník, interpunkce, Enter, návrh i restart pole ho nejdřív ověří), ikony (lišta, rychlá nabídka, hlavní nabídka, náhodný styl) mají stejně tlustou linku včetně plusu a schránky, která má místo vlasových řádků tři linky, Swipe a Slovník mají v nastavení nové ikony, mazání tahem se na maximu zrychlí už po 3 s a popisy kláves pro TalkBack se řídí jazykem aplikace.

## 1.119 – 2026-12-08
Řady se při úpravě polohy už nemohou překrýt, ať jsou jakkoli zamčené a posunuté (i z uloženého profilu nebo zálohy), při malé mezeře mezi řadami se k sobě přiblíží jen o tu mezeru, zamyká se poloha, která je vidět, a zamčená řada má oranžový obrys; k tomu opravené texty v aplikaci (CZ i EN, hlavně otevírání emoji a tlačítko maker) a aktualizovaná dokumentace.

## 1.118 – 2026-12-08
Účtenky oprav vyjíždějí zpoza horního okraje klávesnice, vedle sebe jsou nejvýš dvě, každá drží 5 vteřin a třetí vytlačí tu nejstarší.

## 1.117 – 2026-12-08
Když klávesnice sama změní slovo, ukáže nad sebou účtenku (zítra ← Zita) a klepnutí na ni vrátí jen tuhle opravu, i když už je za ní další text.

## 1.116 – 2026-12-08
Podržení slova v liště po tahu rozevře vějíř podob s diakritikou (rada · ráda · řada), na kterou stačí sklouznout, a kandidáti tahu se při těsné shodě tvaru řadí i podle předchozích jednoho až dvou slov.

## 1.115 – 2026-12-07
V ukázkách ve Swipe přibyla III · Mezerník = text: úvod, označení celé věty a celého odstavce podrženým mezerníkem.

## 1.114 – 2026-12-07
V ukázkách maker a Swipe po dohrání stránky problikává Pokračovat nebo Hotovo, při nahrávání nového povelu je nad pokynem „Přidáváš nový povel!“ a posuvníky mají větší mezeru kolem čtverečku.

## 1.113 – 2026-12-07
Podržený mezerník a tah do strany označuje text po slovech (návrat k místu držení označování zastaví, puštění bez tahu dál přepíná jazyk) a ukázky ve Swipe jsou dvě samostatné se záložkami I a II nahoře.

## 1.112 – 2026-12-07
Úvodní obrazovka začíná jazykem a zkušebním polem, pod nimi je blok pěti rychlých nastavení „Úroveň nastavení = NECHCI!“ a po aktivaci klávesnice se blok Aktivace přesune úplně dolů.

## 1.111 – 2026-12-07
Když při tahu na písmenu počkáš, upřednostní se slovo s diakritikou nebo zdvojeným písmenem; ve Swipe je kulaté ? s ukázkami psaní tahem a mazání a vedle Swipe v nastavení je počet slov napsaných tahem.

## 1.110 – 2026-12-07
Mazání tahem zrychluje plynule od 0 do 100 % (výchozí u písmene C, ve Swipe jeden bod) a po 5 s na maximu mnohem víc, červené vlny jsou pomalejší a u výsledku výpočtu je kopírování v úzké buňce a výsledek v široké.

## 1.109 – 2026-12-07
Natažená klávesa ⌫ se místo komet plní vlnami jako po úspěšném slovu: při mazání zprava doleva, při návratu opačně.

## 1.108 – 2026-12-07
Natahovací mazání funguje i na stránkách symbolů (?123), ne jen na písmenech.

## 1.107 – 2026-12-07
Zvuk 2 hraje hned napoprvé (vzorky se načtou předem), výběr druhu zvuku zvuk rovnou zapne a je o něco hlasitější.

## 1.106 – 2026-12-07
Při výpočtu je v liště jen ikona pro zkopírování a výsledek; natažená klávesa ⌫ má místo vnitřní linky živý shader s letícími kometami v barvě stupně.

## 1.105 – 2026-12-07
Natažená klávesa ⌫ se na konci osy nastavené ve Swipe zastaví a dál se nenatahuje.

## 1.104 – 2026-12-07
Odkazy bez https:// se už neberou jako heslo a ukládají se do schránky (a dobírají se i při otevření klávesnice), u telefonního čísla je v liště jen ikona pro vložení a Do kontaktů a v testovacím poli je při psaní víc řádků pořád vidět.

## 1.103 – 2026-12-07
Natahovací mazání je jednodušší (od prvního bodu maže znaky pomalu, od druhého rychle, tah zpět vrací), uvnitř klávesy je barevná linka (oranžová, červená, při návratu modrá) a v nastavení je nová kategorie Swipe, kde si body mazání posuneš na ose.

## 1.102 – 2026-12-07
Kalkulačka přímo v liště návrhů (výsledek uprostřed, klepnutím se doplní za výraz) a natahovací ⌫: tahem se maže slovo, znaky, věta nebo celé pole a tahem zpět se text vrací; v ukázce maker doplněná mezera před příkazem.

## 1.101 – 2026-12-07
V úpravě polohy řad má každá řada vpravo zámek (šedý = volná, oranžový = zamčená): zamčená řada drží polohu a ostatní řady ji netlačí; obrys plusu v liště je o 0,33 dp tenčí.

## 1.100 – 2026-12-07
Návod k makrům má tři stránky s tlačítkem Pokračovat (co je makro, jak se vytvoří, jak se použije), plus v liště je tenčí a vybrané volby (CZ / EN, písma, hlasové povely) mají zase obrys.

## 1.99 – 2026-12-07
Posuvníky mají mezeru mezi čtverečkem a linkou, zkopírovaný telefon, odkaz a e-mail v liště nabídnou chytrou akci (do kontaktů, sdílet, napsat) a panel schránky má záložky Poslední, Připnuté, Odkazy, E-maily, Telefony a Čísla.

## 1.98 – 2026-12-07
Zvuk kláves jde vybrat (Zvuk 1 systémový, Zvuk 2 z tvé nahrávky), Duch střídá obě barvy náhodně po vlnách, Řez nemá barvy, neaktivní profily jsou zhasnuté, zkopírovaný text se nabídne v liště k vložení, v Makrech je kulaté ? s animovaným návodem a zkratka se jmenuje Příkaz; v commitu jsou i dřívější úpravy: obrys vybrané volby, barevný přechod vybarvení a potvrzení náhodného stylu.

## 1.97 – 2026-12-05
Profil 2 má nový výchozí vzhled, který je zároveň posledním připraveným stylem „Night“ (nahradil Mono).

## 1.96 – 2026-12-05
Profil 1 a čerstvá instalace mají nový vzhled; oddělovač pod čísly sedí i s posunutými řádky a velkými znaky, černá barva čáry funguje a efekty Obvod a Domino trvají déle.

## 1.95 – 2026-12-05
Všechny druhé barvy fungují i bez první (jen slaběji, jako u kláves čísel) a barvy stopy platí i pro Zamáčknutí, Vlnu a Domino.

## 1.94 – 2026-12-04
Ve Waiting jsou tři nové stopy (Zamáčknutí, Vlna, Domino); platí vždy jen jedna stopa, takže vybraná ve Waiting nahradí Klasickou i Zdvih ze Swipe → II.

## 1.93 – 2026-12-04
Efekt Náběh je odebraný a Zdvih se přesunul z Waiting do Swipe → II jako volba Stopa: Klasická, nebo Zdvih.

## 1.92.3 – 2026-12-04
Poslední varování z kontroly Android Studia: zbytečná potlačení a nepoužitý parametr šipky; stav databáze v O aplikaci je „OK“.

## 1.92.2 – 2026-12-04
Další varování z Android Studia: zbytečná přetypování, anotace pro Android 13, zastíněné názvy a podmínka, která platila vždy; chování se nemění.

## 1.92.1 – 2026-12-04
Úklid po rozdělení souborů: nepoužité importy, parametry a příjemci funkcí hlášené Android Studiem; chování se nemění.

## 1.92 – 2026-12-04
Ve Waiting jde pro klid, klepnutí, tah a úspěšný tah zvlášť zvolit, jestli je druhá barva přechod uvnitř klávesy, nebo se střídá po klávesách; klávesnice už nemá propadat pod systémovou lištu na telefonech, které její výšku neohlásí (na Xiaomi neověřeno).

## 1.91 – 2026-12-04
Dva nové efekty ve Waiting (Náběh: držená klávesa se vybarvuje akcentem; Zdvih: klávesy projeté swipem se nadzvednou), levnější záblesk po tahu (kruhy místo shaderu, úspora zatím nezměřena) a rozdělení kreslení kláves, služby klávesnice a shaderů na menší části.

## 1.90.1 – 2026-12-04
Stopa za prstem má délku podle dráhy (asi pět kláves) místo pevného počtu vzorků dotyku, takže ji při tahu neschová prst; platí pro všechny vzhledy čáry. Barvy projetých kláves, otočeného písmene a červené výplně mazání už nemizí skokem, ale plynule.

## 1.90 – 2026-12-04
Smazání makra se ptá na potvrzení, stav jádra v O aplikaci a názvy exportovaných souborů jsou i anglicky, opravené texty (Čára, profily místo stylů u zálohy) a verze jádra sedí s verzí aplikace; efekt Výbuch je přepsaný tak, aby méně zatěžoval grafický čip (úspora zatím nezměřena), a KeyboardView a Appearance jsou rozdělené do menších souborů beze změny chování.

## 1.89.1 – 2026-12-04
Z úvodní obrazovky zmizelo „bez přístupu k internetu“ a texty i dokumentace říkají, že internet se může týkat jen diktování a odchází při něm pouze zvuk.

## 1.89 – 2026-12-03
Diktování opět funguje i přes službu rozpoznávání řeči Google a výchozí službu systému, když rozpoznávání přímo v telefonu neumí zvolený jazyk; tyto služby mohou zvuk posílat na internet. Heslem v záloze jde nově zašifrovat i slovník s opravami a záznam tahů, připravené styly nastaví neon v barvě svého akcentu a uložené profily ztratí dřívější výchozí obrys speciálních kláves.

## 1.88 – 2026-12-03
Opravy po kontrole celé aplikace: obnova zálohy drží makra na správných klávesách, text makra se neukládá mezi opravy, tlačítko + nic nebere z polí pro hesla, smazané slovo se přestane nabízet, nová následující slova se učí i při plném seznamu, chyby v nabídce po podržení ?123, v Duchu, Plazmě a Řezu, výběr slotu při obnově zálohy, automatická šířka kláves, editor makra neztratí text, anglické texty, mrtvý kód pryč a CI zase prochází.

## 1.87 – 2026-12-03
Efekt Glitch má tloušťku čáry podle tloušťky obrysu kláves a drží tvar klávesy; závěry z měření plynulosti na telefonu jsou v docs/mereni-1.86.md.

## 1.86.1 – 2026-12-03
Posuvníky v nastavení: jeden čtvereček o třetinu menší, při držení jen obrys; bez kolečka kolem prstu a bez problikávající hvězdičky.

## 1.86 – 2026-12-03
Přepínač Výplň kláves je pryč: Barva kláves má stav Výchozí (bez výplně) a zvolená barva klávesy vyplní; obrys speciálních kláves platí i pro Enter; u zvuku kláves je vysvětlení a upozornění, že na vibrace a v tichém režimu není slyšet, a zvuky se načítají předem.

## 1.85 – 2026-12-03
Klávesy jsou ve výchozím stavu bez výplně, stínu i obrysu (nový přepínač Barvy I → Výplň kláves; obrys speciálních kláves je výchozí vypnutý).

## 1.84 – 2026-12-02
Efekt Slide je zrušen (uložená hodnota se vrátí na Neon), Duch prochází přes sousední klávesy na obě strany (kreslí se po všech klávesách), rozbalený seznam efektů se posune tak, aby byl vidět celý, a chycený posuvník je průhledný a o třetinu menší.

## 1.83 – 2026-12-01
Chybí-li offline model řeči, diktování zkusí spustit jeho stažení (systémová služba), nebo otevře nastavení hlasového zadávání; vypnutý obrys speciálních kláves je opravdu bez obrysu; O aplikaci bez řádku s verzí a sestavením (verze zůstává za názvem); kontakt na autora v zásadách soukromí a README.

## 1.82.1 – 2026-12-01
Efekt Obvod (a ostatní efekty se shaderem) drží tvar klávesy i při úzké nebo nízké klávese a velkém zaoblení: poloměr rohu se ořízne stejně jako u `drawRoundRect` (`fitRadius`); drobná úprava v SettingsScreen.kt.

## 1.82 – 2026-12-01
Automatické opravy překlepů při mezerníku a interpunkci (Psaní → Automatické opravy, jde vypnout; Backspace hned po opravě vrátí původní slovo a příště se už neopraví), automatické ukládání vzhledu a rozložení do vybraného profilu (Vzhled → Rychle, jde vypnout) a verze s číslem sestavení v O aplikaci.

## 1.81 – 2026-12-01
Diktování je jen offline (rozpoznávání v telefonu, žádná služba Google ani výchozí služba systému); makra a připnuté položky schránky jde při zálohování zašifrovat heslem (AES-256-GCM, `BACKUP_VERSION` 2); Čísla mají vlastní barvu obrysu a druhou barvu obrysu (`digit_outline_color`, `digit_outline_color2`); Vzhled (barvy a efekty) je finální a zapsaný v `docs/settings.md`; import zálohy odmítne novější formát, `Storage::batch` vrací transakci při chybě, test úplnosti `STYLE_KEYS`; verze sjednoceny (1.76 a 1.77 číslo nezvedly: úklid kódu, lint, stopa má vlastní barvy znaku `trace_text_color(2)`); dokumentace sjednocena s kódem, přidán [audit-1.81](docs/audit-1.81.md) a [roadmap](docs/roadmap.md).

## 1.75 – 2026-11-29
Rychlá nabídka (podržení ?123) má ikony schránky a nastavení z obrázků; při potvrzení nového slova se červený křížek nejdřív odbarví a pak pokračuje v animaci; O aplikaci ukazuje za názvem aktuální verzi.

## 1.74.2 – 2026-11-29
Přidání slova ručně: potvrzené slovo otočí červený křížek o 190°, zespoda se vyplní žlutě a shora obrys zeleně, pak se srovná na plus; odchod bez potvrzení křížek vcucne do sebe. Text „slovo uloženo“ běží jen uvnitř mezerníku (ořez na tvar klávesy).

## 1.74.1 – 2026-11-29
Volné místo nad první řadou (řady posunuté dolů) se překryje s lištou návrhů: lišta leží přímo nad vrchní řadou a klávesnice je o to nižší; stejné je to v úpravě výšky řádků (šipka lišty je těsně nad šipkou první řady). Plus v liště je kreslený jednou souvislou konturou podle obrázku (dřív se uvnitř křížily dvě čáry).

## 1.74 – 2026-11-29
Plus v liště návrhů: po klepnutí se zvětší o 50 %, otočí o 20°, zespoda se vyplní zeleně a shora se obrys vyplní žlutě, pak se dootočí na červený křížek; klepnutí na křížek ho smrskne na nulu a narodí se nový plus. Ikona schránky je bílá (na světlé liště tmavá).

## 1.73.2 – 2026-11-29
Volné místo nad první řadou v úpravě výšky řádků splývá s lištou návrhů (lišta je opticky přímo nad klávesami).

## 1.73.1 – 2026-11-29
Barva čáry už neobarvuje stopu (klávesy při průjezdu), stopa má vlastní barvu a nově i obrys (II, druhá barva ve III); barvy znaku a obrysu úspěšného slova se uplatní až při animaci složeného slova; ikony schránky a mikrofonu v liště se zmenšují po půlkách na přesnou velikost, aby nebyly zkreslené.

## 1.73 – 2026-11-29
Swipe přeskládaný: I čára, stopa (nová barva kláves při průjezdu) a animace; II druhá barva čáry a stopy, obrys a znak při přejetí a u úspěšného slova; III druhé barvy (obrys při přejetí, animace, znak při přejetí, obrys a znak úspěšného slova). Ukázka swipu dokola jen slovo ahoj (1 % NEČUM).

## 1.72 – 2026-11-29
Zadání kódu designu nabídne 5 čtverců (profilů 1–5), kam se design uloží; je-li profil zabraný vlastním stylem, zeptá se, zda ho opravdu přepsat. Ikona schránky v liště je vrácená na obrázek z v1.71.

## 1.71.1 – 2026-11-29
Ikona schránky v liště je zřetelnější (větší a silnější linky).

## 1.71 – 2026-11-29
Výška lišty návrhů se upravuje v „Upravit výšku řádků“ vlastní šipkou u pruhu nad náhledem (posuvník je pryč) a nápověda je nad náhledem; Náhodný styl má bílý obrys; ikona Sdílet je o 1 px vlevo a před otevřením sdílení se otočí o 360°; ikona Náhodného stylu se při klepnutí zatřese.

## 1.70 – 2026-11-29
Sdílet otevře systémovou nabídku sdílení (WhatsApp…) s textem s kódem a obrázkem náhledu klávesnice (kód se zároveň zkopíruje do schránky); Sdílet a Obnovit mají jen obrys kolečka ve vlastní barvě (bílá, na světlém pozadí černá).

## 1.69 – 2026-11-29
Záznam tahů jde i importovat (sloučí se s tím, co už je); Sdílet je v kroužku s duhovým obrysem a obě tlačítka (Sdílet, Náhodný styl) mají nové obrázkové ikony; náhodný styl se nejdřív tiše nastaví (bez ztlumení a ukázek) a až potom se rozběhne animace.

## 1.68 – 2026-11-29
Nové ikony v hlavní nabídce (Vzhled, Slovník, Hlas, Psaní, Záloha, O aplikaci) a obrázkové ikony schránky a mikrofonu v liště klávesnice; zvuk při uložení v nastavení (styl, úprava polohy, zadaný kód).

## 1.67 – 2026-11-29
Hlas: bez popisku pod přepínači, u povelů „max. 4 slova“, nastavení ticha před koncem diktování (výchozí beze změny). Schránka a záznam tahů (jen přepínač; export a smazání v Záloze a obnově) přesunuté do Psaní. Vedle R je tlačítko Sdílet, které zkopíruje kód designu (Rychlé, rozložení a písmo, barvy, animace po kliknutí, swipe); v Záloze a obnově ho kamarád zadá do „Zadat kód“ a vzhled se nastaví stejně.

## 1.66 – 2026-11-28
Symboly přeskládané podle Samsung klávesnice: strana 1/2 má pět řad (číslice, + × ÷ = / _ < > [ ], ! @ # $ % ^ & * ( ), - ' " : ; , ?), € už není vedle otazníku a je na straně 2/2; tlačítko přepínání stran je „1/2“ a „2/2“.

## 1.65 – 2026-11-28
Efekt Barvy má na výběr tři barvy a přepínač „Další tři barvy“ (II); u něj se skrývá „Barva efektu“; stav aktivace ukazuje při dokončení obou kroků obrázek zatržítka (stejné jako u kroků 1 a 2) místo ✓.

## 1.64 – 2026-11-28
Plazma se zase ukazuje (kreslení omylem zmizelo při přepisu Obvodu); Výplň po tahu (0–100 % ze 4 stran) a Neon po tahu jsou shadery: výplň s měkkou zvlněnou hranou a leskem, neon se září kolem kláves slova.

## 1.63 – 2026-11-28
Přepínač jazyka aplikace CZ / EN hned u Aktivace (výchozí čeština, nezávisle na jazyku systému); platí pro obrazovky i klávesnici a po změně se rozhraní postaví znovu.

## 1.62 – 2026-11-28
Chycený čtvereček posuvníku se změní na samotný obrys bez výplně a po puštění se výplň vrátí.

## 1.61 – 2026-11-28
Swipe: vlna (shader) při přejetí klávesy z místa dotyku, rozprsknutí čáry na jiskry po úspěšném tahu a dvojitý červený pulz přejetých kláves při špatném tahu (dost dlouhý, ale nerozpoznaný); ukázka tahu v nastavení vlnu i rozprsknutí ukazuje. Opraven Duch (uniform `step` je vestavěná funkce shaderu) a záře Obvodu zůstává uvnitř klávesy.

## 1.60 – 2026-11-28
Obvod, Duch a Barvy jako shadery (AGSL): Obvod je zářící obrys s barevným přechodem a bílou hlavou, Duch tři ozvěny jedním průchodem, Barvy vlna barvy rozlitá po klávese (po čase bledne); staré kreslení cesty a obrysů je pryč.

## 1.59 – 2026-11-28
Animace po kliknutí přerovnaná: I efekt + barva efektu, II barva znaku + barva obrysu + druhá barva efektu (u Barev i barvy 4–6), III druhá barva obrysu + druhá barva znaku; Uložit kreslí zelenou (zleva) a žlutou (zprava) přímo v tlačítku jako vrchní vrstvu, dojedou do středu a vyblednou.

## 1.58 – 2026-11-28
Neon a Výbuch jako shadery (AGSL): Neon má mekkou záři kolem klávesy kreslenou pod všemi klávesami, Výbuch jiskry a kusy výplně jedním průchodem shaderu místo desítek malých kreseb; staré kreslení je pryč a aplikace vyžaduje Android 13+ (`minSdk` 33).

## 1.57 – 2026-11-28
Výbuch: rozletí se jen kusy kolem, klávesa zůstane; Obnovit jde vždy a vrací výchozí vzhled profilu (nový `OP_STYLE_DEFAULT`); Uložit se rozsvítí i po změně mimo vzhled (Rychle); Uložit se zvětší, zleva nabíhá zelená a zprava žlutá do středu; R vystřelí duhové konfety; Animace po kliknutí II má Barvu klávesy po klepnutí (`neon_color`); Swipe: I čára a stopa, II druhé barvy čáry a stopy, III barva průchodu a pod prstem.

## 1.56 – 2026-11-28
Uložit: zleva projede přes celou výšku tlačítka žlutozelený pruh (a text povyskočí); R má kolem sebe duhový obrys, který nabíhá dokola, odbíhá do nuly a pořád dokola.

## 1.55 – 2026-11-28
Swipe: druhá barva čáry je ve Swipe II (u ohně skrytá), popisky mluví o „čáře“; ukázka tahu v náhledu je jen slovo „ahoj“ (a–h–o–j) místo přejetí od a do l.

## 1.54 – 2026-11-28
Nový efekt po klepnutí Plazma: shader (AGSL, Android 13+) zvlněné dvoubarevné kruhové světlo jen přes stisknutou klávesu; na starším systému se chová jako Neon.

## 1.53 – 2026-11-27
Uložit ve vzhledu: text povyskočí a přes tlačítko projedou zleva doprava dva křivé pruhy (zelený a žlutý); R losuje každou druhou barvu i směr přechodu zvlášť (od jedné úpravy po všechny); při nahrávání nového povelu je nad lištou návrhů tabulka „Nahraj max. 4 slova!“ a na výběr jsou i klasické povely (smazat slovo, nový řádek, Enter, ukončit diktování).

## 1.52 – 2026-11-27
Podržení ?123 už nenabízí emoji (jen schránku a nastavení; emoji zůstaly na podržení tlačítka maker); nový hlasový povel z podržení mikrofonu se ukládá i při delším spouštěči (ořízne se na 4 slova) a seznam povelů se při návratu na obrazovku obnoví.

## 1.51 – 2026-11-27
Tlačítko R losuje navíc náhodný počet skupin úprav (od žádné po všechny): tvary, druhé barvy se směrem přechodu (klávesy, znaky, pozadí, čísla, obrys), barvy po klepnutí a po tahu; nevylosované se vrátí na výchozí; Řez a Slide přidány do přehledu nastavení.

## 1.50 – 2026-11-27
Druhá barva klávesy po klepnutí je v Animaci po kliknutí III a řídí se efektem (Neon, Výbuch, Řez a Slide střídají, Glitch losuje, Duch střídá barvu dozvuků); Barvy mají další tři barvy (4–6); Výbuch rozmetá i celou klávesu na větší kusy; nahoře vedle Obnovit je tlačítko R s úplně náhodným stylem.

## 1.49 – 2026-11-27
Po úpravě polohy / výšky řádků se náhled vrací do zkušebního režimu; nový posuvník Výška lišty návrhů (`bar_height_dp`); podržení ikony schránky otevře nabídku připnutých položek (až 100, ukládají se jen v telefonu a jdou do zálohy); podržení mikrofonu nadiktuje spouštěč nového hlasového povelu a nabídne „Použít makro“ nebo „Poslat ze schránky“.

## 1.48 – 2026-11-27
Nová obrazovka Záloha a obnovení (export a import s vysvětlením, že data nikam neodcházejí); jiskry u „Nový povel“ v Hlasu vybuchují přesně na plusu; podržený návrh otevírá své dvě další slova přímo nad sebou, každý slot má vlastní dvojici (šest slov celkem, Rust vrací o 6 slov víc), výběr z nich lehce zabrní.

## 1.47.6 – 2026-11-27
Po přidání slova v osobním slovníku písmena tlačítka Přidat odletí (P nahoru, ř dolů, i dolů, d nahoru, a dolů, t doprava) a tlačítko se vrátí; když je klávesnice aktivní, obě ozubená kola na úvodní stránce se při každém pootočení točí nahodilým směrem (stejně nebo každé jinak).

## 1.47.5 – 2026-11-27
Osobní slovník má zpět textové pole před Přidat (jiskry roztahovaly obal tlačítka); stav klávesnice je samostatný symbol bez kolečka a 1,5× větší (✓, !, ✕), znaky kroků 1 a 2 jsou o třetinu menší.

## 1.47.4 – 2026-11-27
Skutečná příčina slepeného řádku hlavičky: vlna kolem tlačítka Uložit roztahovala obal na celou šířku; má teď vlastní míru nula, takže Obnovit a Uložit leží vpravo ke kraji.

## 1.47.3 – 2026-11-27
Revize kódu: klávesnice po odpojení ruší zbylé časovače, dva bezpečnostní přepisy `!!` na lokální hodnoty; release APK sestaven a podepsán.

## 1.47.2 – 2026-11-27
Hlavička Vzhledu je jeden vodorovný řádek: Zpět vlevo, Test, Obnovit a Uložit vpravo ke kraji obrazovky, bez překrývání tlačítek.

## 1.47.1 – 2026-11-27
Hlavička Vzhledu má pevnou šířku, takže Obnovit a Uložit leží vpravo a ne přes sebe; Hlas má dva samostatné přepínače: diktování podržením Enteru a diktování tlačítkem vedle schránky (volba „Jak spouštět“ zmizela).

## 1.47 – 2026-11-27
Osobní slovník má kompaktní horní pole a po přidání slova vystřelí kolem tlačítka žlutozelená vlna a jiskry, velké ozubené kolo je schované za panelem aktivace a malé je posunuté, Obnovit a Uložit jsou zpět vpravo v hlavičce, kulička přepínače má tenký obrys, čtvercové tlačítko posuvníku se při tažení občas glitchne do žlutooranžové hvězdičky s tyrkysovou a červenou kopií obrysu.

## 1.46 – 2026-11-27
Tlačítko emoji je pryč: emoji se otevírají podržením tlačítka maker, které je výchozně vpravo vedle mezerníku (a jde přesunout nebo skrýt), nové makro má vlnu textu, výběr barvy bez OK vrací původní barvu, obnova profilu má nový obrázek a po potvrzení se otočí o 360°, přepínače mají nový vzhled (obrys kapsle, kulička v barvě akcentu, dvojí glitch na čtvereček), úvodní stránka má u kroků aktivace zaškrtávátka a dvě pomalu se otáčející ozubená kola, Uložit se zvětší a vystřelí zlutozelenou vlnu.

## 1.45 – 2026-11-27
Profil (styl 1–5) obsahuje i rozložení (posuny řad, poloha tlačítek emoji a maker) a tlačítko obnovy ho vrací celé, ze Swipe I zmizel přepínač průchodu a barva kláves průchodu (je to barva stopy), animace Text po tahu přistává nad celým náhledem, nové slovo v osobním slovníku zabrní a tlačítko Přidat se zvětší, zezelená a vybouchne, Hlas má volbu spouštění (podržení Enteru / tlačítko v liště / obojí) a nový povel má animaci křížku, šipky posuvníků po klepnutí zablikají zeleně nebo žlutě, přepínač je o třetinu větší a při přepnutí se zploští, dojede a nafoukne na 125 %.

## 1.44 – 2026-11-27
APK jen pro arm64 (z 13,3 na 9,9 MB), návrhy se při psaní počítají po 35 ms pauze, rychlejší sběr kandidátů na návrhy (`Pool` s hash mapou) i pro velké osobní slovníky, audit doplněn o rozhodnutí k `panic = abort` a `mmap`.

## 1.43 – 2026-11-27
Úprava výšky řádků (Rozložení a písmo III: ztmavená klávesnice bez písmen, šipky u řad, tah nahoru a dolů s mezemi pro každou řadu, nové nastavení `row_offsets` platné i pro swipe), šipka zpět podle nového obrázku, úroveň I se v kartách vybarvuje do zelena.

## 1.42 – 2026-11-27
Nové duté šipky (zpět, otevření obrazovky, konce posuvníků, karty vzhledu) s výplní zleva doprava, jiskrami a vystřelením, čtvercové jezdce posuvníků, tlačítko obnovy profilu ve Vzhledu, pulzující zkušební pole po dokončení nastavení, Waiting jen s obrysem znaku (nová barva `char_outline_color`) a začátky přechodů, obrys speciálních kláves pevně v akcentu, tloušťka čáry stopy podle nastavení, pomalejší a zvýrazněný banner uloženého slova.

## 1.41 – 2026-11-27
Na hlavní obrazovce bliká obrys dalšího kroku nastavení (povolit klávesnici, pak ji vybrat) a po dokončení zhasne, podržení návrhu v liště ukáže další dvě slova, obrys znaku ve Waiting drží průhlednost i barvu obrysu, zapsán audit a první měření výkonu (docs/audit-1.41.md).

## 1.40 – 2026-11-27
Obnova ze zálohy sloučí uložené styly: tvoje zůstanou, styl ze zálohy se uloží na své číslo (je-li volné) nebo na první volný slot, a když je všech 5 obsazených, zeptá se, který slot nahradit; testovací skript ukládá log spolehlivě po Ctrl+C.

## 1.39 – 2026-11-27
Mikrofon v liště vedle schránky, lišta variant zůstává vidět při výběru své barvy, výběr písma, animace a efektu už po zavření neposune obsah, mezerník doplní diakritiku neznámému slovu (kdyz → když, nový přepínač v Psaní), klepnutí na slovo nabídne podobná slova (i uprostřed slova) a vybraná oprava se příště nabídne dřív, test výchozího rozložení kláves.

## 1.38 – 2026-11-27
Po odeslání zprávy se rozepsané slovo už nevrací do prázdného pole (Messenger), bublina zůstává vidět při výběru její barvy, ukázka tahu běží dokola po řadě od a do l i s barvami průchodu, druhá barva písmen po tahu se střídá po písmenech, odstraněna druhá barva obrysu čísel a nadbytečné druhé barvy ze Swipe II a Animace po kliknutí III, Animace po kliknutí II má druhou barvu klávesy a znaku, barva nápovědy je jen v Barvách II.

## 1.37.1 – 2026-11-26
Osobní slova se v Rustu kódují jen jednou (rychlejší návrhy a swipe), úklid mrtvého kódu a 38 nepoužitých řetězců, pomocné funkce pro text před kurzorem, bez alokace v kreslení hlasového režimu, ladicí zápisy `fAZT` do logcatu a testovací slovník (`testdata/`).

## 1.37 – 2026-11-26
Vzhled a Rozložení má vždy vybraný profil (výchozí první), zkušební režim se obnoví po návratu z plochy a platí i ve Waiting; lišta návrhů nabízí i podobná slova a slova z vlastního slovníku častěji; návrh nezdvojí slovo, když editor po zalomení řádku ztratí rozepsané slovo.

## 1.36.1 – 2026-11-25
Nový postup odemykání poslední kategorie; po dokončení se dotčená nastavení vrátí do výchozího stavu.

## 1.36 – 2026-11-25
Karty kategorií: zavřené mají přechod zleva doprava šedá–modrá (střídavě), otevrené podle úrovně shora dolů (I žlutošedá, II oranžovošedá, III červenošedá); barvy se dělí na první (I), druhé (II) a barvy číslic (III); plus v liště se při každém přidání/úpravě slova protočí o 180° tam a zpět na obě strany; poloha znaku a nápovědy je na sobě i na velikostech nezávislá; šipka kategorie se při zavření nejdřív otočí zpět a pak se zmenší a zabarví.

## 1.35.1 – 2026-11-25
Karta Rozložení se podle úrovně zespodu nahoru vybarví: I zelenošedě, II oranžovošedě, III červenošedě.

## 1.35 – 2026-11-25
Mezera mezi řadami (až 0) zmenšuje i celkovou výšku klávesnice; velikost znaků a napovědy se mění jen svým nastavením (`key_text_percent`, `hint_percent`) a nezávisí na výšce a šířce kláves.

## 1.34.1 – 2026-11-25
Tloušťka a barva obrysu v ukázce blikají jen obrysem; při probíhajícím textu v mezerníku (uložené slovo) je základní popisek mezerníku schovaný a po skončení se krátce objeví.

## 1.34 – 2026-11-25
Tloušťka písma kláves a číslic skutečně funguje (rodiny thin–black + dokreslení pro tlustší, číslice mají vlastní tloušťku); Řez rozřízne i nápovědu; nové nastavení `passed_key_color` (barva kláves průchodu); Enter se při klepnutí protočí o 360°; Shift se plynule zvětší a zabarví do akcentu a zmenší zpět, klon znaku je pryč; smazané popisky u stopy, průchodu a bubliny; výběr barvy je čtverec s pruhem odstínu, hex kódem a tlačítkem OK a otevírá se jen klepnutím na kolečko barvy.

## 1.33 – 2026-11-25
Blikání v náhledu se přepočítává z aktuálních kláves (sedí i při vyšších klávesách); šířka klávesy 24–48 dp; tloušťka písma se u vlastního písma zatmí; druhá barva znaků a všechny přechody se kreslí bez měnících se shaderů; druhé barvy po klepnutí (znak, obrys) a neonu (Neon, Obvod, Duch) tvoří přechod uvnitř jedné klávesy; Ohnivá stopa má jen šířku, která mění velikost plamene; Otočení písmen mění barvu písmen podle barvy po úspěšném tahu (+ druhá barva); u Waiting naskakují tečky.

## 1.32 – 2026-11-25
Druhé barvy jdou zase shora dolů; ve Waiting se u každé (pozadí, klávesy, klávesy čísel, znaky, znaky čísel, obrysy, obrysy čísel) vybírá začátek přechodu (shora, zdola, zleva, zprava). Slide odjíždí v náhodném směru z 360°. Pod výběrem efektu Barvy jsou tři kolečka barev. Otočení písmen je mezi animacemi po úspěšném tahu (ne mezi stopami). Tlačítko Odeslat při diktování je víc vpravo a jen se zelenou šipkou. Zrušen nefunkční posuvník výšky klávesnice; mezeru mezi řadami jde stáhnout až na 0. Šipka otevřené kategorie se pomalu otočí o 45°, zvětší na 150 % a zabarví. Po přidání slova přes + slovo zabliká a text přes mezerník má barvu opačnou k barvě kláves.

## 1.31 – 2026-11-25
Ukázky v Nastavení blikají přesně to, čeho se týkají (oddělovač jen jako čára, jemný stín se zvětší na 200 % a zabliká, obrys speciálních kláves jen obrysem, barva pozadí jen pozadím); makro a smajlík mají skutečně speciální obrys. Smazat: znak se rozčtvrtí a čtvrtiny odletí na 2., 5., 8. a 11. hodinu. Enter: zelená výplň zleva doprava a zelený pulz kolem tlačítka. Shift je normálně menší a při velkých písmenech větší. Zrušeno samostatné písmo nápovědy (nápověda má písmo kláves, nastavení `hint_font` zaniklo).

## 1.30 – 2026-11-25
Styly 1–5 zpět jako čtverečky; náhled je v kategoriích 0–4 trvale zkušební (jde psát, ukázka se po 3 s znovu rozběhne), Test zůstal jen v kategorii 5; v Animacích a Swipe běží dokola ukázka slov FAZT/ahoj (2 % NEČUM) místo blikání; Slide má směr po 30°; Řez rozpůlí celou klávesu, půlky odletí a nová se zrodí; úspěšný tah má jen Neon / Výplň / Text; nový vzhled stopy „otočení písmen“ (90–180°); stopa a animace tahu se vybírají rozbalovacím seznamem; druhé barvy čísel (klávesy, znak, obrys); všechny druhé barvy jdou zleva doprava a v Waiting je mají všechny; Duch se kreslí jen na klepnuté klávese (žádné okolní).

## 1.29.2 – 2026-11-24
Výběr barvy má hex pole (jde z něj kopírovat i do něj vložit kód); při diktování je místo „Znovu mluvit“ tlačítko Odeslat (dokončí přepis a stiskne Enter); šířka samostatné klávesy je omezena na 24–48 dp a nikdy nepřesáhne šířku svého místa; posuvníky rozměrů (výška klávesnice a kláves, šířka, velikost písma) v náhledu neblikají; výběr písma ukáže bublinu, lištu variant i nápovědu v novém písmu.

## 1.29 – 2026-11-23
Přestavba obrazovky Vzhled: pevná hlavička (Zpět, Test, Uložit a posuvník stylů 1–5), náhled klávesnice vyjíždí plynule po rozbalení kategorie, kategorie mají tlačítka úrovní I–III, klepnutí na řádek ukáže nápovědu a v náhledu zabliká dotčená část v barvě akcentu (ostatní klávesy se ztlumí), ukázky animací píšou slova FAZT / ahoj (občas NEČUM); nové nastavení `hint_font` (písmo nápovědy), výběr písma ukazuje každé písmo samo sebou; tloušťka obrysu je dostupná v Barvách; zkušební tahy z Testu se nezapisují do záznamu tahů a při odchodu z obrazovky náhled plynule zajede.

## 1.28 – 2026-11-21
Výbuch je živější (jiskry létají do všech stran po náhodných, zakřivených drahách s náhodným časem a rychlostí); efekt stopy „Memorocht“ a efekt po klepnutí „Obličej“ jsou smazané (staré hodnoty se vrátí na Čáru a Neon); nová stopa „Oheň“ (hořící čára se žhavými stopami, které dohoří) a nová animace po tahu „Řez“ (každé písmeno slova se rozřízne a půlky odpadnou).

## 1.27 – 2026-11-20
Nový efekt stopy „Memorocht“ (za prstem se po dráze tahu objevují obrázky maker jedna za druhou, `trail_style`) a nový efekt po klepnutí „Obličej“ (písmeno se změní na obrázek makra a klávesa se pak rozsvítí).

## 1.26 – 2026-11-20
Úklid podle revize: jádro vrací id uloženého makra (obrázek se přiřadí přesně jemu), test hlídá shodu kódů operací Rust ↔ Kotlin, release bez klíče se nesestaví (žádné podepsání debug klíčem), zapnutý lint, CI testuje i Android (JVM testy, debug build, lint), animace Slovo používá předpočítanou tabulku písmen, opravené zastaralé komentáře a `targetApi`.

## 1.25 – 2026-11-20
Waiting se po správném zadání jen otevře (nic se nepřepisuje) a ukáže okno „Downgrade dokončen!“; řádky v Nastavení mají tenké čárové ikony; nepoužité styly 2–5 mají jednu barvu a základní efekty (nezměněné starší se nahradí); přepnutí stylu je okamžité a při neuložených změnách se zeptá, zda ho změnit bez uložení.

## 1.24.2 – 2026-11-20
Oprava: Waiting se po správném zadání opravdu otevře.

## 1.24.1 – 2026-11-20
Po správném zadání se Waiting hned otevře.

## 1.24 – 2026-11-20
Efekt při klepnutí se vybírá z rozbalovacího seznamu a Obvod a Výbuch jsou v něm na Hlavní záložce (z Waiting zmizely); v seznamu maker je před názvem vidět obrázek makra; Waiting se odemyká novým postupem.

## 1.23.3 – 2026-11-20
Měření výkonu jen v debug buildu (`Perf.kt`, logcat `fazt-perf`): návrhy, swipe, učení, změna nastavení, přestavba geometrie a kreslení. Výsledky v `docs/plan-vykon.md`; v release je vypnuté.

## 1.23.2 – 2026-11-20
Dvojklepnutí na napsané slovo v liště návrhů a uložení beze změny ho přidá do osobního slovníku a zavibruje.

## 1.23.1 – 2026-11-20
Učení slova zapisuje do databáze v jedné transakci; nastavení se ukládá jako kompaktní JSON; `KeyboardView` po odpojení ruší naplánované překreslení; aktualizovaná dokumentace (README, uživatelská příručka, architektura, soukromí) a nový plán výkonu `docs/plan-vykon.md`.

## 1.23 – 2026-11-19
Výběr stylu 1–5 je pod záložkami nahoře a při posouvání zůstává; nad náhledem vlevo šipka Zpět (vrací změny vzhledu krok za krokem) a vpravo Uložit (do vybraného stylu), obě se rozsvítí až po změně.

## 1.22.1 – 2026-11-19
Efekty po klepnutí (včetně Obvodu a Výbuchu) a barvy po klepnutí fungují i na mezerníku.

## 1.22 – 2026-11-19
Výběr stylu 1–5 je připnutý nad náhledem a vybraný styl je stále zvýrazněný (pamatuje se); tlačítko Yoda je pryč; chycená hlava vyjede celá, otočí se o 360° a zajede zpět; ve Waiting dva nové efekty po klepnutí (Obvod a Výbuch).

## 1.21.4 – 2026-11-19
targetSdk 35; release se minifikuje a zmenšuje se o nepoužité zdroje; release podpis z local.properties (bez něj varování a debug klíč); AndroidX vypnuto.

## 1.21.3 – 2026-11-19
Mazání schránky se vždy provede; posuvníky zapisují nastavení nejvýše každých 100 ms; doplněné anglické řetězce; varování, že záloha není šifrovaná; LICENSE a NOTICE; verze jádra sjednocena s aplikací; build hlasitě varuje, když se Rust nepřeložil.

## 1.21.1 – 2026-11-19
Prohození speciálních kláves (?123, Enter, Shift, ⌫) se vždy potvrzuje (Ano / Ne); obrázek makra na podržení je stejně velký jako nápověda.

## 1.21 – 2026-11-19
Obrázek patří makru a vybírá se při jeho tvorbě (pod zkratkou); nový maskot je i ikonou aplikace; animace loga vždy skončí na `logo1`.

## 1.20 – 2026-11-19
Všechny druhé barvy jsou ve Waiting (nově stopa, písmena po tahu, znak a obrys po klepnutí); obrys Shiftu, ?123 a ⌫ v barvě akcentu; makro na podržení se kreslí na pozici nápovědy; výrazné pole se stavem klávesnice.

## 1.19 – 2026-11-19
Nastavení rozdělené do tří úrovní (Základ, Pokročilé, Expert/Waiting); nový efekt Duch (dozvuk); Barvy a Slovo jsou ve výběru efektů.

## 1.18 – 2026-11-19
Obrys kláves (stálý i podle stavu prstu), druhá barva efektu, výběr obrázku makra, maskot na tlačítku maker, nové logo s animací, návštěvník nad celým náhledem.

## 1.17 – 2026-11-19
Náhodná velikost posunu kopie u Glitche, duha jako barva, uložené styly 1–5, tlačítko Yoda pro zkoušení, čitelný text nad číslicemi.

## 1.16 – 2026-11-16
Občasný návštěvník nad klávesnicí, logo v nastavení.

## 1.15.1 – 2026-11-16
Výraznější vibrace při uložení slova, animace Slovo vyskočí a problikne.

## 1.15 – 2026-11-16
Barva stopy, druhá barva znaků, rychlejší Postupně, jednodušší hlavní záložka.

## 1.14 – 2026-11-16
Volby bez animace, makro na klik nebo na podržení, druhý obličej, úklid varování.

## 1.13 – 2026-11-16
Oprava zaseknutí v režimu opravy slova, tloušťka písma, barvy znaku při tahu.

## 1.12 – 2026-11-15
Napojení na slovo při mazání, Glitch, makro na klávese, pozice znaku.

## 1.11 – 2026-11-15
Přepracovaný Vzhled a rozložení, barevné kolo, nové efekty a záložka Waiting.

## 1.8 – 2026-11-15
Název fAZT!, obrázek na klávese maker, pozastavené diktování, tlačítka v nastavení.

## 1.7 – 2026-11-15
Animace vybarvení po tahu, mezery a velikost znaků, test s psaním, nový editor klávesy.

## 1.6 – 2026-11-15
Oprava slova po tahu, volná pozice nápovědy, bubliny, nový přepínač, test náhledu.

## 1.5 – 2026-11-15
Nové členění nastavení, záložky vzhledu a rozložení, spodní řada, tahy v záloze.

## 1.4 – 2026-11-15
Znaky při podržení, pozice nápovědy, barvy neonu a tahu, oprava hlášky v liště.

## 1.3 – 2026-11-15
Rozložení kláves, hlasové povely, neon při klepnutí, postupná animace swipe.

## 1.2 – 2026-11-15
Záloha a obnova, záznam tahů pro ladění swipe, nástroj `tune`.

## 1.1 – 2026-11-15
Makra a zkratky, trigramy, učení z oprav, přizpůsobení swipe, živý náhled, tlačítko + pro rychlé přidání slova, diktování bez držení Enteru.

## 1.0 – 2026-11-14
První plně funkční offline swipe klávesnice (Rust jádro + Kotlin), pak přejmenování na reallyFAST!, vzhled a animace (Fáze 2), výchozí modrá, diktování podržením Enteru.

> Verze 1.9 a 1.10 se v historii commitů nevyskytují; jejich změny jsou součástí verze 1.11.
