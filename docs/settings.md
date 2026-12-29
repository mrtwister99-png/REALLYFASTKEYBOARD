# Seznam nastavení

Přehled všech nastavení Tomovnice (`settings.json`). **Jediný zdroj pravdy je struktura `Settings` v `crates/keyboard-core/src/settings.rs`**, kde se hodnoty při načtení i zápisu ořezávají (`validate`). Tenhle soubor vznikl ze zdrojů; po přidání nastavení ho udržuj v souladu (postup je v [architecture.md](architecture.md), kapitola „Jak přidat nové nastavení“).

- **Prázdná barva** znamená „automatická“ nebo „vypnuto“, podle řádku.
- **`rainbow`** je zvláštní hodnota barvy (duha: 16 odstínů od červené přes žlutou, zelenou, modrou a fialovou po světlé a šedé), povolená u všech barev. U první barvy dostane každá klávesa odstín podle své vodorovné polohy (barva efektu po klepnutí náhodný), u druhé barvy vznikne přechod z první barvy do duhy. Barva úspěšného slova (`glow_color`) nabízí duhu v aplikaci jen po dokončení Waiting.
- **Kde v aplikaci:** čtyři oblasti se záložkami: *Psaní a gesta* (Klepání, Swipe, Gesta, Jazyk), *Vzhled* (Styly, Tvar, Barvy, Efekty, Klávesy, Waiting), *Nástroje* (Schránka, Osobní slovník, Makra, Hlas) a *Soukromí a systém* (Soukromí, Záloha, Zvuk, Aplikace). V Barvách a Waiting se nejdřív vybírá stav (Základ, Po klepnutí, Na stopě, Úspěšné slovo).
- **Profily (styly) 1–5** ukládají jen klíče ze seznamu `STYLE_KEYS` v `settings.rs`: barvy, přechody, obrys, efekty, rozměry, polohy znaků a nápověd, tloušťky písma. Jazyk, rozložení, makra, přemapování kláves a chování psaní se do stylů neukládají.

Ve struktuře `Settings` je **182 klíčů**; v tabulkách níže jsou ta, která uživatel mění (část vnitřních klíčů, např. `style_slots`, `key_macros`, `macro_faces`, je v sekci Interní). Staré klíče `hover_text_color2`, `outline_hover_color2` a spol. UI už nenabízí, zůstávají jen kvůli starým `settings.json`.


## Jazyk, rozložení, spodní řada

| Klíč | Výchozí | Rozsah / hodnoty | Co dělá | Kde v aplikaci |
|---|---|---|---|---|
| `language` | `cs+en` | `cs`, `en`, `cs+en` | Jazyk psaní a slovníku. | Psaní a gesta → Jazyk |
| `layout` | `qwertz` | `qwertz`, `qwerty` | Rozložení písmen. | Psaní a gesta → Jazyk |
| `show_number_row` | `true` | zap / vyp | Řada čísel nad písmeny. | Psaní a gesta → Jazyk |
| `number_divider` | `true` | zap / vyp | Čára mezi řadou čísel a písmeny (jen když je řada čísel zapnutá). | Psaní a gesta → Jazyk |
| `macro_key` | `right` | `left`, `right` | Kde je ve spodní řadě tlačítko maker (výchozí vpravo vedle mezerníku); podržením otevře emoji (emoji jsou jen tady; podržení ?123 nabízí schránku a nastavení). | Psaní a gesta → Jazyk |

## Psaní a tah

| Klíč | Výchozí | Rozsah / hodnoty | Co dělá | Kde v aplikaci |
|---|---|---|---|---|
| `swipe_enabled` | `true` | zap / vyp | Psaní tahem přes písmena. | Psaní a gesta → Swipe |
| `swipe_sensitivity` | `1.0` | 0,5 – 1,5 | Citlivost psaní tahem. | Psaní a gesta → Swipe |
| `swipe_adapt` | `true` | zap / vyp | Přizpůsobení tahů tvému stylu: posouvá středy kláves podle potvrzených tahů. | Psaní a gesta → Swipe |
| `tap_adapt` | `true` | zap / vyp | Přizpůsobení klepání: citlivá místa písmen se posunou (nejvýš o pětinu klávesy) tam, kam opravdu klepeš. Učí se jen ze známých slov, po 20 klepnutích na písmeno; ne v heslech, inkognitu a ghost módu. Vzhled se nemění. | Psaní a gesta → Klepání |
| `swipe_log` | `false` | zap / vyp | Záznam tahů pro ladění vah (jen v zařízení, drží se posledních 1000 tahů). | Psaní a gesta → Swipe |
| `autocorrect` | `true` | zap / vyp | Nabízení oprav překlepů v liště. Vypnuté vypíná i automatické opravy (`auto_replace`). | Psaní a gesta → Klepání |
| `auto_replace` | `true` | zap / vyp | Automatické opravy (od 1.82): mezerník nebo interpunkce `. , ! ? : ;` za **neznámým** slovem ho samy opraví, když je oprava jasná (jediný kandidát ve vzdálenosti 1 nebo aspoň 1,5× lepší než druhý; slovo má aspoň 4 písmena, jen písmena, žádné velké písmeno uprostřed, není v žádném slovníku). Nikdy v polích pro hesla, URL, e-mail, jména, „bez návrhů“ a inkognito, ani uprostřed adresy (`@ # / . _ - :` před slovem). Prohozená sousední písmena se počítají jako jedna chyba a překlep na sousední klávesu má přednost. Náhradu, kterou uživatel třikrát vybral z lišty (nebo ručně přepsal), udělá sám i u kratšího slova. Neznámé slovo v osobním slovníku platí za známé až po druhém použití. Oprava je 2 s vidět v mezerníku (původní slovo červeně, nové zeleně, stejně i doplněná diakritika) a dvojí klepnutí na mezerník v té době ji vrátí. Backspace do 15 s po opravě vrátí původní slovo (jako rozepsané) a slovo se už neopraví. Slovo lze nechat i klepnutím na první návrh v liště. Mimo styl. | Psaní a gesta → Klepání |
| `auto_diacritics` | `true` | zap / vyp | Mezerník (nebo interpunkce) za neznámým slovem bez diakritiky ho opraví na jedinou podobu s diakritikou (kdyz → když). Známá a osobní slova se nemění. | Psaní a gesta → Klepání |
| `predictions` | `true` | zap / vyp | Predikce dalšího slova. | Psaní a gesta → Klepání |
| `autosave_style` | `true` | zap / vyp | Automatické ukládání (od 1.82): po změně vzhledu nebo rozložení se po 0,9 s klidu aktuální vzhled sám uloží do vybraného profilu 1–5; při odchodu z obrazovky a při přepnutí profilu se uloží hned. Při nastavování nápovědy (bez uložení) se nic neukládá. Vypnuté: ukládá tlačítko Uložit. Mimo styl. | Vzhled → Styly |
| `learn_from_typing` | `true` | zap / vyp | Učení nových slov z psaní. | Psaní a gesta → Klepání; také Nástroje → Osobní slovník |
| `show_suggestions` | `true` | zap / vyp | Lišta s návrhy nad klávesnicí. | Psaní a gesta → Klepání |
| `auto_capitalize` | `true` | zap / vyp | Automatická velká písmena podle pole. | Psaní a gesta → Klepání |
| `double_space_to_period` | `true` | zap / vyp | Dvojitá mezera vloží tečku a mezeru. | Psaní a gesta → Klepání |
| `long_press_delay_ms` | `250` | 150 – 500 | Prodleva dlouhého stisku (ms). | Psaní a gesta → Klepání |
| `vibration_ms` | `10` | 0 – 50 | Délka vibrace při stisku (ms), 0 = bez vibrace. | Soukromí a systém → Zvuk |
| `sound_enabled` | `false` | zap / vyp | Systémový zvuk kláves; v tichém režimu a na vibrace není slyšet. | Soukromí a systém → Zvuk |
| `sound_style` | `1` | `1` / `2` / `3` | Zvuk kláves: 1 = systémový, 2 = vlastní nahrávka kliknutí (16 krátkých vzorků v `res/raw/key2_*.wav`), 3 = *Vesmír* (11 syntetických tónů `key3_*.wav`, mezerník, Enter a ⌫ jsou hlubší). U 2 a 3 se při stisku vybere pokaždé jiný vzorek. | Soukromí a systém → Zvuk |
| `sound_volume` | `100` | 10–100 % | Hlasitost zvuku kláves a chybového tónu, když tah přes číslicovou řadu nedá žádné slovo. | Soukromí a systém → Zvuk |
| `erase_full_at` | `4.5` | 1–8 | Natahovací mazání: kde je plná rychlost a kde se klávesa přestane natahovat (v šířkách klávesy od ⌫; 4,5 = písmeno C). | Psaní a gesta → Gesta |
| `voice_engine` | `off` | `off`, `offline`, `system` | Čím se diktuje: vypnuto (podržení Enteru nebo mikrofon otevře nastavení Hlas), model Whisper v telefonu, nebo služba rozpoznávání v telefonu (ta může použít internet). | Nástroje → Hlas |
| `voice_input` | `true` | zap / vyp | Diktování podržením Enteru. | Nástroje → Hlas |
| `voice_silence_ds` | `0` | 0 nebo 5 – 50 | Ticho před koncem promluvy při diktování v desetinách sekundy; 0 = výchozí 3 s. Offline diktování hodnotu dodržuje, služby rozpoznávání v telefonu ji mohou ignorovat. | Nástroje → Hlas |
| *(není v nastavení)* | podle klávesnice | Cz→Cz, En→En, Cz→En | Rezim offline diktování: popisek nahoře uprostřed na obrazovce diktování, klepnutím se přepíná. Cz→En přeloží mluvenou češtinu do angličtiny (jen model Whisper). Ukládá se mimo JSON nastavení (`reallyfast_voice`), do zálohy nejde. | Diktování |
| `voice_button` | `true` | zapnuto / vypnuto | Diktování tlačítkem s mikrofonem v liště vedle schránky (nezávisle na podržení Enteru, které řídí `voice_input`). | Nástroje → Hlas |

## Gesta a schránka

**Ghost mode** (délka `ghost_minutes`): dvojklep na tlačítko maker na zvolených 5, 10 nebo 15 minut (při zkopírování blikne po stranách zelená a v mezerníku proběhne „Zkopírováno! Nic se neukládá!“) zastaví veškeré zaznamenávání z psaní – učení slov a oprav, přizpůsobení swipe, záznam tahů, přidávání do slovníku, historii schránky (zkopírovaný text se dál nabídne v liště, jen z paměti), nedávná emoji i počítadlo tahů. Mezerník ukazuje `ghost mode` a odpočet, okraje klávesnice pulzují mezi fialovou a tmavě modrou, každá strana opačně (bez animací jsou jen fialové), na začátku i na konci klávesnice třikrát zabrní. Dalším dvojklepem se vypne dřív; ukončí ho i nové spuštění služby klávesnice. Je-li tlačítko maker skryté (`macro_key`), ghost mode nejde zapnout.

| Klíč | Výchozí | Rozsah / hodnoty | Co dělá | Kde v aplikaci |
|---|---|---|---|---|
| `ghost_minutes` | `5` | 5 / 10 / 15 | Délka ghost modu v minutách (jiná hodnota se srovná na nejbližší). Změna za běhu přepočítá odpočet od původního začátku. Mimo styl. | Soukromí a systém → Soukromí |
| `gesture_delete_word` | `true` | zap / vyp | Gesto: tah vlevo z ⌫ smaže slovo. | Psaní a gesta → Gesta |
| `gesture_space_cursor` | `true` | zap / vyp | Gesto: tah po mezerníku posouvá kurzor; po podržení (prst na místě) tah do strany označuje text po slovech a tah nahoru nebo dolů po řádcích. | Psaní a gesta → Gesta |
| `gesture_swipe_up_caps` | `true` | zap / vyp | Gesto: švih nahoru přepne Caps. | Psaní a gesta → Gesta |
| `gesture_swipe_down_hide` | `true` | zap / vyp | Gesto: švih dolů schová klávesnici. | Psaní a gesta → Gesta |
| `gesture_pinch_resize` | `true` | zap / vyp | Gesto: pinch mění výšku klávesnice. | Psaní a gesta → Gesta |
| `gesture_one_hand` | `true` | zap / vyp | Gesto: tah dvěma prsty od kraje dovnitř zapne jednoruční režim. | Psaní a gesta → Gesta |
| `one_hand` | `off` | `off`, `left`, `right` | Jednoruční režim: zmenšená klávesnice u levého nebo pravého okraje. Mimo styl. | Psaní a gesta → Gesta, gesto dvěma prsty |
| `clipboard_enabled` | `true` | zap / vyp | Historie schránky. | Nástroje → Schránka |
| `clipboard_ttl_minutes` | `60` | 1 – 1440 | Za jak dlouho se položky schránky automaticky mažou (min). | Nástroje → Schránka |

## Rozměry a polohy

| Klíč | Výchozí | Rozsah / hodnoty | Co dělá | Kde v aplikaci |
|---|---|---|---|---|
| `key_height_dp` | `56` | 40 – 72 | Výška kláves (dp); mění ji i gesto dvěma prsty na klávesnici. | Vzhled → Tvar |
| `key_width_dp` | `0` | 0 nebo 24 – 48 | Pevná šířka kláves (dp); 0 = klávesy se roztáhnou na šířku (na posuvníku pravá poloha „Výchozí“, levá je nejužší). | Vzhled → Tvar |
| `bar_height_dp` | `44` | 36 – 64 | Výška lišty návrhů nad klávesami (dp). | Vzhled → Tvar → Upravit polohu řad |
| `keyboard_height_percent` | `38` | 30 – 50 | Celková výška klávesnice v % výšky obrazovky; mění se gestem pinch. | gesto pinch |
| `key_radius_dp` | `10` | 2 – 22 | Zaoblení kláves (dp). | Vzhled → Tvar |
| `key_text_percent` | `100` | 70 – 200 | Velikost znaků na klávesách (%). | Vzhled → Tvar |
| `key_font` | `system` | `system`, název souboru z `assets/fonts`, název písma s více řezy (`Oxanium`) nebo `user:<soubor>` (vlastní písmo) | Písmo znaků na klávesách i malé nápovědy (bez cesty; neplatný název nebo chybějící soubor = systémové). Tloušťku jde měnit u systémového písma a u písem s více řezy. Vlastní písmo se ukládá do profilů, ale v kódu designu se posílá jako `system`. | Vzhled → Tvar |
| `key_gap_dp` | `5` | 0 – 10 | Vodorovná mezera mezi klávesami (dp). | Vzhled → Tvar |
| `row_gap_dp` | `8` | 0 – 16 | Svislá mezera mezi řadami (dp); menší mezera zmenší i celkovou výšku klávesnice (řada = `key_height_dp` + `row_gap_dp` − 8); u starého souboru se odvodí z `key_gap_dp`. | Vzhled → Tvar |
| `row_offsets` | `[0,0,0,0,0]` | 5 čísel −1 – 1 | Posun jednotlivých řad nahoru (−) a dolů (+) v násobcích výšky řady, číslováno od spodní řady (0 = mezerník, 4 = číslice). Při použití se omezí: nejvyšší řada jde jen kousek nahoru, spodní kousek dolů a sousední řady se k sobě přiblíží nejvýš o desetinu výšky řady a nikdy o víc než o mezeru `row_gap_dp`, takže se klávesy nepřekryjí. | Vzhled → Tvar → Upravit polohu řad |
| `row_locks` | `[false ×5]` | pole 5 hodnot true / false | Zamčené řady (od spodní řady): drží svou polohu a ostatní řady je netlačí; v úpravě mají oranžový obrys. Pokud si zamčené polohy odporují (např. z cizího profilu), posune se řada jen o nutný kus a přednost má ta spodní. | Vzhled → Tvar → Upravit polohu řad |
| `word_x` | `0.5` | 0 – 1 | Kam vodorovně doletí slovo u animace Text (0,5 = střed; slovo zůstane celé na obrazovce). Nastavuje se přetažením rámečku. | Vzhled → Efekty → Swipe → Úspěšné slovo |
| `word_y` | `0` | 0 – 1 | Jak vysoko nad klávesnicí slovo u animace Text skončí (0 = těsně nad lištou návrhů, 1 = v polovině obrazovky). | Vzhled → Efekty → Swipe → Úspěšné slovo |
| `key_label_x` | `0.5` | 0 – 1 | Vodorovná poloha hlavního znaku na klávese (0,5 = uprostřed). | Vzhled → Tvar |
| `key_label_y` | `0.5` | 0 – 1 | Svislá poloha hlavního znaku na klávese (0,5 = uprostřed). | Vzhled → Tvar |
| `label_weight` | `400` | 100 – 900 po 100 | Tloušťka písma znaků na písmenech. | Vzhled → Tvar |
| `digit_weight` | `400` | 100 – 900 po 100 | Tloušťka písma číslic. | Vzhled → Tvar |
| `key_hint_x` | `1.0` | −1 – 2 | Vodorovná poloha nápovědy (0 vlevo, 1 vpravo; mimo 0..1 = za okrajem klávesy, nejdále −1..2). | Vzhled → Tvar |
| `key_hint_y` | `0.0` | −1 – 2 | Svislá poloha nápovědy (0 nahoře, 1 dole; mimo 0..1 = za okrajem klávesy, nejdále −1..2). | Vzhled → Tvar |
| `label_locks` | `{}` | kód klávesy → [x, y], 0–1 | Písmena se zamčenou polohou znaku. | Poloha znaku, klepnutím na písmeno |
| `hint_locks` | `{}` | kód klávesy → [x, y], −1 – 2 | Písmena se zamčenou polohou nápovědy. | Poloha nápovědy, klepnutím na písmeno |
| `hint_percent` | `100` | 60 – 180 | Velikost nápovědy (%). Podle ní se kreslí i obrázek makra na podržení. | Vzhled → Tvar |
| `key_hint_pos` | `top_right` | `top_right`, `top_left`, `top_center`, `bottom_right`, `bottom_left`, `bottom_center` | Starý způsob určení polohy nápovědy; slouží už jen k migraci na `key_hint_x/y`. | neviditelné |

## Základní barvy a profily

| Klíč | Výchozí | Rozsah / hodnoty | Co dělá | Kde v aplikaci |
|---|---|---|---|---|
| `theme` | `dark` | `dark`, `light`, `oled_black`, `custom` | Téma: tmavé, světlé, OLED černé nebo vlastní barvy. | Vzhled → Styly |
| `accent_color` | `#0080FF` | `#RRGGBB` | Accent barva klávesnice (zvýraznění, Enter). Aplikace sama má barvy pevné. | Vzhled → Barvy → Základ |
| `custom_background` | `#111113` | `#RRGGBB` | Barva pozadí ve vlastním tématu. | Vzhled → Barvy → Základ |
| `custom_key` | prázdné | `#RRGGBB` / prázdné | Barva kláves. Prázdné (Výchozí) = klávesy bez výplně a stínu: kreslí se jen znaky a vrstvy efektů, Enter a Caps Lock mají znak v barvě akcentu. Zvolená barva klávesy vyplní a motiv přepne na vlastní. Číslice vyplní i samotná `digit_key_color`. | Vzhled → Barvy → Základ |
| `custom_text` | `#F4F4F5` | `#RRGGBB` | Barva textu ve vlastním tématu. | Vzhled → Barvy → Základ |
| `style_slots` | `5 výchozích stylů` | pole 5 objektů | Profily 1–5: pět uložených vzhledů (každý obsahuje právě klíče z `STYLE_KEYS`). Chybějící nebo neplatné sloty se doplní výchozími (slot 1 = výchozí vzhled, sloty 2–5 = výchozí vzhled s jednou jinou barvou; nezměněné starší výchozí sloty s plnými barvami se při načtení nahradí novými). | hlavička Vzhledu: 1–5 |

## Přepínače vzhledu a efekty

| Klíč | Výchozí | Rozsah / hodnoty | Co dělá | Kde v aplikaci |
|---|---|---|---|---|
| `key_popup` | `true` | zap / vyp | Bublina s písmenem nad stisknutou klávesou. | bez ovládání (jen v profilech a sdíleném designu) |
| `key_hints` | `true` | zap / vyp | Malé nápovědy znaků pro dlouhý stisk v rozích kláves. | bez ovládání (jen v profilech a sdíleném designu) |
| `key_shadow` | `false` | zap / vyp | Jemný stín pod klávesami. Přepínač jde zapnout, když je zvolená barva obrysu; u kláves bez výplně je stín pod spodní hranou obrysu. | Vzhled → Tvar |
| `animations` | `true` | zap / vyp | Plynulé animace (stisk, přechody panelů, návrhy). | bez ovládání (jen v profilech a sdíleném designu) |
| `special_outline` | `false` | zap / vyp | Obrys speciálních kláves (Shift, ?123, ⌫, Enter, tlačítko maker) v barvě akcentu; vypnuto = tyto klávesy nemají žádný obrys (ani obecný z `outline_color`). | Vzhled → Tvar |
| `swipe_trail` | `true` | zap / vyp | Ocas: čára, která jede za prstem při tahu. | Vzhled → Efekty → Swipe → Ocas |
| `trail_style` | `line` | `line`, `dashed`, `fire`, `pixel`, `wavy`, `neon`, `ribbon`, `bolt` | Vzhled ocasu: čára, čárkovaná, hořící, pixely, vlnitá, neonový, stuha nebo blesk (poslední tři od Androidu 10, jinak čára). Konec ocasu dojíždí za prstem se zpožděním. | Vzhled → Efekty → Swipe → Ocas |
| `swipe_glow` | `true` | zap / vyp | Animace po úspěšném tahu (zapíná se výběrem animace, „Bez animace“ ji vypne). | Vzhled → Efekty → Swipe → Úspěšné slovo |
| `key_glow` | `true` | zap / vyp | Efekt po klepnutí (zapíná se výběrem efektu). | Vzhled → Efekty → Po klepnutí |
| `tap_effect` | `neon` | `neon`, `glitch`, `paint`, `ghost`, `orbit`, `pop`, `cut`, `plasma`, `rubber`, `shape` | Který efekt se spustí po klepnutí (když je zapnutý `key_glow`). `shape` (Tvary) klávesu promění v trojúhelník, kolečko, čtverec, šestiúhelník, obdélník, kosočtverec, kapku nebo srdíčko (pokaždé jiný než minule) a po puštění ji vrátí. `rubber` (Guma) klávesu pod prstem zmáčkne a po puštění ji nechá vypružit zpět. `orbit` (nenápadná čárka dojede ze středu klávesy na hranu na libovolné straně, odtud zářící čára obejde klávesu dokola, vrátí se kolem ní a čárka zajede zpět do středu) a `pop` (písmeno se rozprskne na jiskry s náhodnými směry, rychlostmi, časy a zakřivením drah a znovu se zrodí); `plasma` je shader. Neon (záře kolem klávesy), Výbuch (jiskry a kusy), Obvod (zářící obrys), Duch (dva pulzy po sobě), Barvy (vlna barvy) i Plazma jsou od Androidu 13 shadery (AGSL); na Androidu 8 až 12 je kreslí jednodušší náhrada z obyčejných tvarů. | Vzhled → Efekty → Po klepnutí |
| `neon_color` | `#0080FF` | `#RRGGBB` | Barva efektu po klepnutí (Neon, Glitch, Duch). | Vzhled → Barvy → Po klepnutí |
| `glow_style` | `neon` | `neon`, `paint`, `ghost`, `flip`, `pixel`, `turn`, `stars` | Animace po úspěšném tahu (když je zapnutý `swipe_glow`): Neon, Výplň (`paint`), Text (`ghost` = písmena složí slovo nad klávesnicí), Otočení písmen (`flip` = písmena slova se za sebou otočí o 90–180°), 3D obrat (`turn` = písmena se za sebou otočí o dvě celé otáčky kolem svislé osy), All Stars (`stars` = klávesy slova se změní na hvězdičky a kolem proletí jiskry). Starší hodnoty se převedou na `neon`. | Vzhled → Efekty → Swipe → Úspěšné slovo |
| `glow_color` | `#0080FF` | `#RRGGBB` nebo `rainbow` | Barva písmen po úspěšném tahu. Smí být `rainbow`. | Vzhled → Barvy → Úspěšné slovo |

## Další barvy a obrys

| Klíč | Výchozí | Rozsah / hodnoty | Co dělá | Kde v aplikaci |
|---|---|---|---|---|
| `hint_color` | *(prázdné)* | `#RRGGBB` nebo prázdné | Barva znaků nápovědy; prázdná = automatická. | Vzhled → Barvy → Základ |
| `trail_color` | *(prázdné)* | `#RRGGBB` nebo prázdné | Barva ocasu; prázdná = accent. | Vzhled → Barvy → Na stopě |
| `popup_color` | *(prázdné)* | `#RRGGBB` nebo prázdné | Barva bubliny nad klávesou; prázdná = automatická podle klávesy. | Vzhled → Barvy → Základ |
| `alts_color` | *(prázdné)* | `#RRGGBB` nebo prázdné | Barva lišty znaků při podržení klávesy; prázdná = automatická. | Vzhled → Barvy → Základ |
| `digit_text_color` | *(prázdné)* | `#RRGGBB` nebo prázdné | Barva znaků číslicových kláves; prázdná = automatická. | Vzhled → Barvy → Základ |
| `digit_key_color` | *(prázdné)* | `#RRGGBB` nebo prázdné | Barva číslicových kláves; prázdná = automatická. | Vzhled → Barvy → Základ |
| `digit_key_color2` | *(prázdné)* | `#RRGGBB`, `rainbow` nebo prázdné | Druhá barva kláves čísel: přechod od první barvy (směr `digit_key_grad_dir`, výchozí shora dolů). | Vzhled → Barvy → Základ |
| `digit_text_color2` | *(prázdné)* | `#RRGGBB`, `rainbow` nebo prázdné | Druhá barva znaků čísel: přechod (směr `digit_text_grad_dir`, výchozí shora dolů). | Vzhled → Barvy → Základ |
| `digit_outline_color` | *(prázdné)* | `#RRGGBB` nebo prázdné | Barva obrysu kláves čísel; prázdná = jako obrys kláves. | Vzhled → Barvy → Základ |
| `digit_outline_color2` | *(prázdné)* | `#RRGGBB`, `rainbow` nebo prázdné | Druhá barva obrysu čísel (přechod, duha). | Vzhled → Barvy → Základ |
| `bg_grad_dir`, `key_grad_dir`, `digit_key_grad_dir`, `text_grad_dir`, `digit_text_grad_dir`, `outline_grad_dir` | `top` | `top`, `bottom`, `left`, `right` | Odkud se rozbíhá přechod druhé barvy (pozadí, klávesy, klávesy čísel, znaky, znaky čísel, obrysy). | Waiting (bez kláves a znaků čísel) |
| `outline_color` | *(prázdné)* | `#RRGGBB` nebo prázdné | Barva stálého obrysu kláves; prázdná = bez obrysu. | Vzhled → Barvy → Základ |
| `outline_width_dp` | `2` | 1 – 6 | Tloušťka obrysu (dp). | Vzhled → Barvy → Základ |
| `paint_color1` | `#0080FF` | `#RRGGBB` | Efekt Barvy: první barva v pořadí. | Vzhled → Efekty → Po klepnutí |
| `paint_color2` | `#FF5100` | `#RRGGBB` | Efekt Barvy: druhá barva v pořadí. | Vzhled → Efekty → Po klepnutí |
| `paint_color3` | `#6A02E8` | `#RRGGBB` | Efekt Barvy: třetí barva v pořadí. | Vzhled → Efekty → Po klepnutí |
| `paint_more` | `false` | zap / vyp | Efekt Barvy: střídají se jen tři barvy (I), nebo i další tři (III). | Vzhled → Efekty → Po klepnutí |
| `paint_color4` | `#22C55E` | `#RRGGBB` | Efekt Barvy: čtvrtá barva v pořadí. | Vzhled → Efekty → Po klepnutí |
| `paint_color5` | `#FFD60A` | `#RRGGBB` | Efekt Barvy: pátá barva v pořadí. | Vzhled → Efekty → Po klepnutí |
| `paint_color6` | `#EC4899` | `#RRGGBB` | Efekt Barvy: šestá barva v pořadí. | Vzhled → Efekty → Po klepnutí |

## Vzhled po instalaci

Po první instalaci (a po „Obnovit“ u profilu 1) platí vzhled profilu 1 (`FIRST_SLOT_LOOK` v `settings.rs`). Profil 2 je ve výchozím stavu Amber, 3 Paper, 4 Black&white a 5 No way!; „Obnovit“ u profilu vrátí právě tento vzhled. Připravené styly navíc (Black&white, Easy, Night, We cute, Go for it!, No way!) jsou v `looks.rs`. Sloupec „Výchozí“ v tabulkách uvádí základní hodnoty, kterými se doplňují chybějící klíče a ze kterých vycházejí profily 3–5.

## Druhé barvy

Druhé barvy fungují i bez první barvy: místo ní se doplní nenápadný základ, takže výsledek je o něco slabší.

| Klíč | Výchozí | Rozsah / hodnoty | Co dělá | Kde v aplikaci |
|---|---|---|---|---|
| `key_color2` | *(prázdné)* | `#RRGGBB`, `rainbow` nebo prázdné | Druhá barva kláves: přechod shora (barva klávesy) dolů. | Vzhled → Barvy → Základ |
| `text_color2` | *(prázdné)* | `#RRGGBB`, `rainbow` nebo prázdné | Druhá barva znaků: přechod shora (barva textu) dolů. | Vzhled → Barvy → Základ |
| `background_color2` | *(prázdné)* | `#RRGGBB`, `rainbow` nebo prázdné | Druhá barva pozadí: přechod shora dolů; poslední odstín je i pod klávesnicí a v navigační liště. | Vzhled → Barvy → Základ |
| `tap_key_color` | *(prázdné)* | `#RRGGBB` nebo prázdné | Bez efektu: klávesa se po klepnutí přebarví na tuto barvu a zase vybledne; prázdné = nic. Druhá barva (`neon_color2`) s ní tvoří přechod. | Vzhled → Barvy → Po klepnutí |
| `neon_color2` | *(prázdné)* | `#RRGGBB`, `rainbow` nebo prázdné | Druhá barva efektu po klepnutí: Neon, Výbuch a Řez střídají obě barvy, Glitch losuje barvu u každého záblesku, Duch losuje barvu každého pulzu; Obvod ji má jako přechod uvnitř klávesy. `rainbow` = náhodný odstín. | Vzhled → Barvy → Po klepnutí |
| `trail_lift` | `false` | zap / vyp | Stopa: Klasická (vyp), nebo Zdvih (zap): klávesy projeté swipem se nadzvednou a po chvíli klesnou. | Vzhled → Efekty → Swipe → Stopa |
| `trail_extra` | `none` | `none` / `off` / `press` / `wave` / `domino` / `draw` / `smoke` / `lines` | Vzhled stopy: Bez vzhledu (`off`, klávesy se při tahu nezvýrazní), Zamáčknutí, Vlna nebo Domino. Platí vždy jen jedna stopa: nahradí Klasickou i Zdvih (`trail_lift` se vypne). Barvy stopy platí pro všechny stejně.  `draw` = po prstu zůstává tenká čára v barvě stopy přes klávesy i pozadí; po zvednutí prstu drží 3 s a vybledne. `lines` (Random linka) = každou dvojici sousedních projetých kláves spojí jedna krátká čárka z okraje na okraj, v náhodném místě a sklonu. `smoke` (Kouř) = projeté klávesy se zahalí kouřem v barvě stopy (bez ní šedým), kouř stoupá a rozplyne se; s vypnutými animacemi se jen obarví. | Vzhled → Efekty → Swipe → Stopa |
| `trail_color2` | *(prázdné)* | `#RRGGBB` nebo prázdné | Druhá barva ocasu: konec přechází do této barvy. | Vzhled → Barvy → Na stopě |
| `glow_color2` | *(prázdné)* | `#RRGGBB` nebo prázdné | Druhá barva písmen po tahu: s `color2_done` = `grad` přechod z `glow_color` do této barvy (u animace Text přes celé slovo), s `next` se barvy po písmenech střídají. | Vzhled → Barvy → Úspěšné slovo |
| `tap_text_color2` | *(prázdné)* | `#RRGGBB` nebo prázdné | Druhá barva znaku po klepnutí: klepnutí střídají obě barvy. | Vzhled → Barvy → Po klepnutí |
| `outline_color2` | *(prázdné)* | `#RRGGBB`, `rainbow` nebo prázdné | Druhá barva obrysu: přechod shora (barva obrysu) dolů. | Vzhled → Barvy → Základ |
| `outline_tap_color2` | *(prázdné)* | `#RRGGBB` nebo prázdné | Druhá barva obrysu po klepnutí: klepnutí střídají obě barvy. | Vzhled → Barvy → Po klepnutí |

## Barvy podle prstu

| Klíč | Výchozí | Rozsah / hodnoty | Co dělá | Kde v aplikaci |
|---|---|---|---|---|
| `tap_text_color` | *(prázdné)* | `#RRGGBB` nebo prázdné | Barva znaku po klepnutí (mizí společně s efektem; bez efektu drží asi 2,5 s a 0,4 s bledne; dobu mění `tap_time_percent`); prázdná = vypnuto. | Vzhled → Barvy → Po klepnutí |
| `trace_key_color` | *(prázdné)* | `#RRGGBB` nebo prázdné | Barva stopy: klávesy označené při průjezdu prstem (barva ocasu je samostatná); prázdná = akcent. Platí, když vzhled stopy není `off`. | Vzhled → Barvy → Na stopě |
| `trace_key_color2` | *(prázdné)* | `#RRGGBB` nebo prázdné | Druhá barva stopy: klávesy se při průjezdu střídají (sudé první, liché druhá barva). | Vzhled → Barvy → Na stopě |
| `trace_outline_color` | *(prázdné)* | `#RRGGBB` nebo prázdné | Obrys stopy: obrys kláves označených při průjezdu prstem (po tahu bledne). | Vzhled → Barvy → Na stopě |
| `trace_outline_color2` | *(prázdné)* | `#RRGGBB` nebo prázdné | Druhá barva obrysu stopy (střídá se po klávesách). | Vzhled → Barvy → Na stopě |
| `trace_text_color` | *(prázdné)* | `#RRGGBB` nebo prázdné | Barva znaku kláves označených při průchodu prstem (stopa). | Vzhled → Barvy → Na stopě |
| `trace_text_color2` | *(prázdné)* | `#RRGGBB` nebo prázdné | Druhá barva znaku stopy (střídá se po klávesách). | Vzhled → Barvy → Na stopě |
| `trail_width_dp` | `4` | 1 – 12 | Tloušťka ocasu (dp). | Vzhled → Efekty → Swipe → Ocas |
| `trail_length_percent` | `100` | 30 – 200 | Délka ocasu v procentech výchozí délky (zároveň i to, jak dlouho dojíždí). | Vzhled → Efekty → Swipe → Ocas |
| `tap_hint_color` | *(prázdné)* | `#RRGGBB` nebo prázdné | Barva nápovědy na klávese po klepnutí; prázdná = beze změny. | Vzhled → Waiting → Barva nápovědy |
| `trace_hint_color` | *(prázdné)* | `#RRGGBB` nebo prázdné | Barva nápovědy na klávesách stopy; prázdná = beze změny. | Vzhled → Waiting → Barva nápovědy |
| `passed_hint_color` | *(prázdné)* | `#RRGGBB` nebo prázdné | Barva nápovědy při animaci úspěšného slova; prázdná = beze změny. | Vzhled → Waiting → Barva nápovědy |
| `hover_text_color2` | *(prázdné)* | `#RRGGBB` nebo prázdné | Druhá barva znaku při přejetí (střídá se podle pořadí přejetých kláves). | bez ovládání (starý klíč) |
| `outline_hover_color2` | *(prázdné)* | `#RRGGBB` nebo prázdné | Druhá barva obrysu při přejetí. | bez ovládání (starý klíč) |
| `passed_text_color2` | *(prázdné)* | `#RRGGBB` nebo prázdné | Druhá barva znaku úspěšného slova (střídá se po písmenech slova). | Vzhled → Barvy → Úspěšné slovo |
| `outline_passed_color2` | *(prázdné)* | `#RRGGBB` nebo prázdné | Druhá barva obrysu úspěšného slova (střídá se po písmenech slova). | Vzhled → Barvy → Úspěšné slovo |
| `hover_text_color` | *(prázdné)* | `#RRGGBB` nebo prázdné | Barva znaku klávesy pod prstem při tahu; prázdná = automatická. Funguje jen se zapnutým `swipe_glow`. | bez ovládání (starý klíč) |
| `passed_text_color` | *(prázdné)* | `#RRGGBB` nebo prázdné | Barva znaku písmen úspěšného slova: uplatní se až při animaci po úspěšném tahu, ne při průchodu prstem. | Vzhled → Barvy → Úspěšné slovo |
| `outline_tap_color` | *(prázdné)* | `#RRGGBB` nebo prázdné | Barva obrysu po klepnutí (mizí společně s efektem; bez efektu drží asi 2,5 s a 0,4 s bledne; dobu mění `tap_time_percent`). | Vzhled → Barvy → Po klepnutí |
| `outline_hover_color` | *(prázdné)* | `#RRGGBB` nebo prázdné | Barva obrysu klávesy pod prstem. Funguje jen se zapnutým `swipe_glow`. | bez ovládání (starý klíč) |
| `outline_passed_color` | *(prázdné)* | `#RRGGBB` nebo prázdné | Barva obrysu písmen úspěšného slova: uplatní se až při animaci po úspěšném tahu, ne při průchodu prstem. | Vzhled → Barvy → Úspěšné slovo |

## Waiting (kategorie IV)

| Klíč | Výchozí | Rozsah | Popis | Kde v aplikaci |
|---|---|---|---|---|
| `color2_rest` | `grad` | `grad` / `next` / `rand` | Druhá barva v klidu: přechod uvnitř klávesy, střídání po klávesách po sobě (`next`), nebo náhodně (`rand`, nově při každém otevření klávesnice). | Vzhled → Waiting |
| `color2_tap` | `grad` | `grad` / `next` / `rand` | Druhá barva znaku a obrysu po klepnutí. | Vzhled → Waiting |
| `color2_swipe` | `grad` | `grad` / `next` / `rand` | Druhé barvy projetých kláves při tahu. | Vzhled → Waiting |
| `color2_done` | `grad` | `grad` / `next` / `rand` | Druhé barvy po úspěšném tahu. | Vzhled → Waiting |
| `color2_rest_*`, `color2_tap_*`, `color2_swipe_*`, `color2_done_*` (`key`, `text`, `outline`) | *(prázdné)* | `grad` / `next` / `rand` nebo prázdné | Druhá barva klávesy, znaku a obrysu v daném stavu zvlášť: přechod, střídání po sobě, nebo náhodně. Prázdné = platí společná volba stavu `color2_*` (tu mají starší styly). | Vzhled → Waiting |
| `tap_time_percent`, `trace_time_percent`, `done_time_percent` | `100` | 50 – 400 | Jak dlouho drží a mizí barvy klávesy, znaku a obrysu po klepnutí, na stopě a u úspěšného slova, v procentech běžné doby (od 1.289; běžná doba je od 1.290 delší). Duch, Obvod a Plazma, kouř a čáry stopy trvají celé stejně dlouho jako barvy; Výbuch, Řez, Glitch a pohyb kláves běží pořád stejně rychle. | Vzhled → Waiting → Čas efektu |
| `char_outline` | `false` | zap / vyp | Znak na klávese má tenký obrys. | Vzhled → Waiting → Obrys znaků a čísel |
| `char_outline_color` | *(prázdné)* | `#RRGGBB` nebo prázdné | Barva obrysu znaku; prázdná = barva obrysu klávesy (bez ní akcent). Vybráním barvy se obrys zapne. | Vzhled → Waiting → Obrys znaků a čísel |
| `digit_char_outline` | `false` | zap / vyp | Číslice mají obrys i bez obrysu znaků. | Vzhled → Waiting → Obrys znaků a čísel |
| `digit_char_outline_color` | *(prázdné)* | `#RRGGBB` nebo prázdné | Barva obrysu čísel; prázdná = jako obrys znaku. Vybráním barvy se obrys čísel zapne. | Vzhled → Waiting → Obrys znaků a čísel |
| `tap_char_outline_color`, `trace_char_outline_color`, `passed_char_outline_color` | *(prázdné)* | `#RRGGBB` nebo prázdné | Obrys znaku po klepnutí, na stopě a u úspěšného slova; prázdná = beze změny. Stav se vybírá v liště nahoře (Základ, Po klepnutí, Na stopě, Úspěšné slovo). | Vzhled → Waiting → Obrys znaků a čísel |
| `tap_digit_char_outline_color` | *(prázdné)* | `#RRGGBB` nebo prázdné | Obrys číslic po klepnutí; prázdná = jako obrys ostatních znaků. | Vzhled → Waiting → Obrys znaků a čísel |
| `tap_*_grad_dir`, `trace_*_grad_dir`, `done_*_grad_dir` (`key`, `text`, `outline`) | `top` | `top`, `bottom`, `left`, `right` | Začátek přechodu druhé barvy klávesy, znaku a obrysu v daném stavu. | Vzhled → Waiting |
| `bg_grad_dir`, `key_grad_dir`, `text_grad_dir`, `outline_grad_dir` | `top` | `top`, `bottom`, `left`, `right` | Začátek přechodu druhé barvy pro pozadí, klávesy, znaky a obrysy v základu. | Vzhled → Waiting |

## Přehled barev a efektů

Seznam níž je to, co uživatel nastavuje, a klíč, který za tím stojí. Zkontrolováno proti `Appearance.kt` (kategorie Barvy, Animace po kliknutí, Swipe).

**Barvy (17)**

| Co | Klíč |
|---|---|
| Barva klávesy, znaku, obrysu | `custom_key`, `custom_text`, `outline_color` |
| Druhá barva klávesy, znaku, obrysu | `key_color2`, `text_color2`, `outline_color2` |
| Barva nápovědy | `hint_color` |
| Barva lišty znaků při podržení | `alts_color` |
| Barva pozadí, druhá barva pozadí | `custom_background`, `background_color2` |
| Barva akcentu | `accent_color` |
| Řada číslic: barva znaku, klávesy | `digit_text_color`, `digit_key_color` |
| Řada číslic: druhá barva znaku, klávesy | `digit_text_color2`, `digit_key_color2` |
| Řada číslic: barva obrysu, druhá barva obrysu | `digit_outline_color`, `digit_outline_color2` |

**Po kliknutí (7):** efekt `tap_effect` (+ `key_glow`), barva efektu `neon_color`, druhá barva efektu `neon_color2`, barva znaku `tap_text_color`, barva obrysu `outline_tap_color`, druhá barva znaku `tap_text_color2`, druhá barva obrysu `outline_tap_color2`. U efektu Barvy místo barvy efektu platí šest vzorků `paint_color1`–`paint_color6` (druhé tři za přepínačem `paint_more`).

**Swipe (19):** délka ocasu `trail_length_percent`, stopa za prstem `swipe_trail`, čára `trail_style`, šířka čáry `trail_width_dp`, barva čáry `trail_color`, druhá barva čáry `trail_color2`, barva stopy `trace_key_color`, druhá barva stopy `trace_key_color2`, animace po úspěšném tahu `glow_style` (+ `swipe_glow`), barva animace `glow_color`, druhá barva animace `glow_color2`, barva obrysu stopy `trace_outline_color`, barva znaku stopy `trace_text_color`, druhá barva obrysu stopy `trace_outline_color2`, druhá barva znaku stopy `trace_text_color2`, barva obrysu úspěšného slova `outline_passed_color`, barva znaku úspěšného slova `passed_text_color`, druhá barva znaku úspěšného slova `passed_text_color2`, druhá barva obrysu úspěšného slova `outline_passed_color2`.

**Navíc v aplikaci, mimo seznam výše:** barva bubliny `popup_color`, tloušťka obrysu `outline_width_dp`, stín kláves `key_shadow`, zvláštní obrys `special_outline`, obrys znaku `char_outline` / `char_outline_color` a směry přechodů `*_grad_dir` (Waiting).

**Poznámka k číslicím:** obrys číslic má vlastní barvu a druhou barvu (od 1.81); prázdná znamená obrys jako u ostatních kláves (`outline_color`). Směr přechodu obrysu je společný (`outline_grad_dir`).

## Úprava kláves a makra

| Klíč | Výchozí | Rozsah / hodnoty | Co dělá | Kde v aplikaci |
|---|---|---|---|---|
| `key_map` | `{}` | mapa, nejvýše 64 záznamů | Přemapování kláves: původní znak pozice → znak, který tam je. | Vzhled → Klávesy |
| `fan_left`, `fan_right` | `+×÷=%`, `()[]&` | až 5 znaků, mezery se zahodí; prázdné = vějíř z dané strany vypnutý | Znaky vějíře: tah z krajní klávesy horní řady po klávesách dovnitř (jen na základní klávesnici s písmeny). | Psaní a gesta → Gesta → Vějíř znaků |
| `key_alts` | `{}` | mapa znak klávesy → znaky při podržení (nejvýš 3, u `,` a `.` 5) | Vlastní znaky při podržení klávesy. | Vzhled → Klávesy |
| `swap_mode_enter` | `false` | zap / vyp | Prohozené pozice ?123/ABC a Enter. | Vzhled → Klávesy |
| `swap_shift_delete` | `false` | zap / vyp | Prohozené pozice Shift (nebo přepínače symbolů) a ⌫. | Vzhled → Klávesy |
| `key_macros` | `{}` | mapa | Jen ze starších nastavení (makro na klik); při ověření se přesune do `key_macros_hold`. | – |
| `key_macros_hold` | `{}` | mapa, nejvýše 48 záznamů | Makra na podržení klávesy: původní znak pozice, za ním případně pořadí v nabídce 1–4 (`q2` = třetí místo; bez čísla první) → id makra. | Vzhled → Klávesy |
| `macro_faces` | `{}` | mapa, nejvýše 256 záznamů, hodnoty 0 – 14 | Obrázek makra (zvolený při jeho tvorbě): id makra → číslo obrázku v pořadí `MacroFaces.IMAGES` (`Manage.kt`). | Nástroje → Makra |

## Interní

| Klíč | Výchozí | Rozsah / hodnoty | Co dělá | Kde v aplikaci |
|---|---|---|---|---|
| `settings_version` | `4` | interní | Verze schématu nastavení; slouží k migracím výchozích hodnot (starý soubor bez pole = 0). | neviditelné |

**Mimo `settings.json`:** jazyk rozhraní aplikace (CZ / EN, výchozí čeština nezávisle na systému) je v preferencích `ui_lang` a přepíná se u Aktivace na úvodní obrazovce; platí pro obrazovky i klávesnici.
