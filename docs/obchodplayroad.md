# Cesta do obchodu Google Play

Stav ke dni **29. 12. 2026**, verze **1.275**. Řádky s „ověřeno 16. 12.“ se od té doby znovu neověřovaly. Pravidla Googlu se mění: před odesláním si je ověř na odkazech dole.

## Stručně

Technická příprava, texty a grafika jsou hotové. Účet je založený. Zbývá: **písma od Khurasana, snímky obrazovky, zkouška na telefonech a vyplnění prohlášení**. Pokud máš nový osobní účet, počítej navíc s **nejméně 14 dny uzavřeného testu s 12 lidmi**.

## 1. Co už je hotové (ověřeno)

| Požadavek | Stav |
|---|---|
| Cílové API 36 (od 31. 8. 2026 povinné pro nové aplikace i aktualizace) | ✅ `targetSdk = 36` |
| 64bitová verze | ✅ `arm64-v8a` (k tomu 32bit `armeabi-v7a`) |
| Stránky paměti 16 KB u 64bit knihoven | ✅ `arm64-v8a` zarovnané na 16 KB (ověřeno 16. 12.) |
| Podpis vlastním klíčem, bez debug klíče | ✅ release build se sestaví jen s klíčem z `local.properties` |
| Bez oprávnění `INTERNET`, bez reklamních a analytických knihoven | ✅ |
| Systémová záloha a přenos dat vypnuté | ✅ |
| Veřejná adresa zásad ochrany soukromí | ✅ <https://mrtwister99-png.github.io/tomovnice-privacy/> odpovídá a aplikace na ni odkazuje v *O aplikaci*; **web je potřeba doplnit o část Webová galerie z [privacy.md](privacy.md)** |
| Testy | ✅ 294 testů Rustu, 104 JVM testů, lint bez chyb |
| Texty česky a anglicky | ✅ |
| Ikona 512 × 512 | ✅ `branding/play-store-512.png`, 32bit PNG s alfou |
| Hlavní grafika 1024 × 500 | ✅ `branding/play/feature-graphic-cs.png` a `-en.png`, PNG bez alfy |
| Názvy a popisy CZ / EN | ✅ [play-store.md](play-store.md) |
| Balíček `.aab` | ✅ sestaví se; obsahuje `mapping` z R8 i symboly nativních knihoven |
| Tlačítko DONATE | ✅ schované (`SUPPORT_VISIBLE` v `Support.kt`) |

## 2. Musí se vyřešit před nahráním

### 2.1 Licence (největší riziko)

Podrobnosti v [licence.md](licence.md).

- [x] Zvuky úvodu – mají doložený zdroj a licenci (Pixabay Content License a CC BY 4.0 s uvedením autora v *O aplikaci*), viz [licence.md](licence.md).
- [x] `raw/save.mp3` – autor ho po úpravách považuje za svou tvorbu.
- [x] `drawable-nodpi/guest.png` – vyměněný za obrázek dodaný autorem.
- [x] Ikony `ic_*.png` – vytvořil autor s pomocí AI a upravil je; u použitého AI nástroje ověřit, že výstupy smí být použité komerčně.
- [x] Písma **Vectroid** a **You're Gone** – licence ověřené na stránkách písem.
- [ ] Písma od autora **Khurasan** (Abrakadaboom, Eazy Chat, Matcha Block, Showclick, This Cafe) – zdarma i komerčně, ale o přibalení do aplikace se prohlášení nezmiňuje. Čeká se na odpověď autora; bez ní písma do vydání odstranit.
- [x] Obličeje u maker – vytvořené s pomocí AI.
- [x] Všechny obličeje u maker vytvořil autor s pomocí AI, aby nepřebíral cizí kresby.
- [x] `face_youdontsay` – autor potvrdil, že obrázek vytvořila AI.
- [x] Písmo **Super Bopstar** – licence ověřená na stránce písma.

### 2.2 GPL a uvedení autorů

Jádro je `GPL-2.0-or-later` (kvůli slovníku z Hunspell), takže s každou vydanou verzí musí být dostupný zdrojový kód a licence.

- [x] Repozitář je veřejný a vydané verze se **označují tagem** (od `v1.191`; verze 1.253 až 1.274 tag nemají, nešly do obchodu). Před každým vydáním tag přidej, vede na něj tlačítko *Zdrojový kód*.
- [x] *O aplikaci* má odkaz na zdrojový kód, plné znění licencí (i GPL) a zdroje dat (ČNK, Leipzig Corpora, Hunspell, whisper.cpp).

### 2.3 Sekce Podpořit

Tlačítko **?** v *O aplikaci* s příspěvkem (**DONATE**) je od verze 1.214 **schované** (`SUPPORT_VISIBLE = false` v `Support.kt`); kód zůstává.

- [ ] Než ho zase zapneš: **v aplikaci z Google Play pravidla plateb vlastní platební bránu pro příspěvek vývojáři obecně nedovolují** (výjimkou jsou dary ověřeným charitám). Možnosti: nechat ho jen u APK mimo Play, použít Play Billing (nová knihovna, dnes ji pravidla projektu nedovolují), nebo si nechat pravidlo potvrdit v nápovědě Play Console.

### 2.4 Zkouška na telefonech

- [ ] Vyzkoušet na **Androidu 8–12** a pokud možno na 32bit telefonu (zatím jen překlad a lint).
- [ ] Projít ručně: první spuštění a povolení klávesnice, psaní, swipe, mezerník, diktování, zálohu a obnovu, všechny „?“ ukázky, slovo stylu Text nad klávesnicí, české i anglické rozhraní.
- [ ] Po nahrání do testu projít v Play Console **pre-launch report**.
- [ ] Upravit okno *Co je nového* (`news_body`) na to, co má vidět nový uživatel.

## 3. Účet v Play Console

- [x] Založit účet vývojáře (jednorázový poplatek 25 USD, platební kartou) a projít ověřením totožnosti.
- [x] Osobní účet: ověřit i **zařízení** – aplikace Play Console na telefonu bez rootu s Androidem 10 a novějším.
- [ ] Rozhodnout **osobní × firemní** účet:
  - **Osobní** (založený po 13. 11. 2023): před vydáním do produkce **uzavřený test s nejméně 12 testery, kteří jsou přihlášení 14 dní v kuse** (interní test se nepočítá; kdo se odhlásí a vrátí, začíná znovu). Potom se o produkci žádá formulářem a posouzení trvá zhruba týden. Sežeň radši 15–20 lidí, ať výpadek jednoho nevadí.
  - **Firemní**: test povinný není, ale potřebuje registrovanou firmu a číslo D-U-N-S.
- [ ] Kontaktní e-mail bude na stránce aplikace veřejný – zvaž zvláštní adresu.
- [ ] Ověření vývojáře a **registrace názvu balíčku** `cz.reallyfast`: nové aplikaci se zaregistruje při založení v Play Console. Zkontroluj, že název nikdo nepoužívá.

## 4. Sestavení balíčku

Play chce **Android App Bundle** (`.aab`), ne APK:

```powershell
./gradlew.bat :app:bundleRelease --console=plain
```

Výsledek: `app/build/outputs/bundle/release/app-release.aab`.

- [x] Balíček nedělí jazyky (`language { enableSplit = false }`): jinak by po přepnutí jazyka v aplikaci chyběly texty.
- [ ] Zapnout **Play App Signing** (tvůj klíč bude „upload key“).
- [ ] **Zálohovat keystore a hesla** na dvě místa mimo počítač. Do gitu nepatří.
- [ ] Každé nahrání musí mít vyšší `versionCode`.
- [x] Čitelná hlášení o pádech: `mapping` z R8 i tabulky symbolů nativních knihoven jsou přímo v `.aab`, nic se nenahrává zvlášť.

## 5. Stránka v obchodě

| Položka | Požadavek | Máme? |
|---|---|---|
| Název | nejvýše 30 znaků | ✅ v [play-store.md](play-store.md) (ověř, že „Tomovnice“ nekoliduje s cizí značkou) |
| Krátký popis | nejvýše 80 znaků | ✅ CZ i EN |
| Úplný popis | nejvýše 4000 znaků | ✅ CZ i EN |
| Ikona | 512 × 512, PNG s alfou | ✅ `branding/play-store-512.png` |
| Hlavní grafika | 1024 × 500, JPEG nebo PNG bez alfy | ✅ CZ i EN v `branding/play/` |
| Snímky obrazovky telefonu | 2 až 8; strany 320–3840 px, delší nejvýše 2,3× kratší | ❌ chybí (vysoké snímky z telefonu ořízni) |
| Kategorie | Nástroje (Tools) | |
| Kontakt a zásady soukromí | e-mail a adresa | ✅ |

## 6. Prohlášení v Play Console (App content)

- [ ] **Zásady ochrany soukromí:** adresa výše.
- [ ] **Reklamy:** Ne.
- [ ] **Přístup k aplikaci:** bez přihlášení. Do pokynů pro recenzenta napsat, jak klávesnici povolit a vybrat, a popsat i části, které nejsou hned dostupné (skryté funkce bez vysvětlení mohou vést k zamítnutí).
- [ ] **Hodnocení obsahu:** vyplnit dotazník pravdivě – logo, úvod a zvuky pracují s **brokovnicí a výstřelem**, to se může do hodnocení promítnout.
- [ ] **Cílové publikum:** nejlépe 13+ (aplikace není určená dětem, jinak platí přísnější pravidla pro rodiny).
- [ ] **Bezpečnost údajů (Data safety):** aplikace sama nic nesbírá ani neposílá. Posuď zvlášť diktování přes službu telefonu (zvuk zpracuje služba Google na žádost uživatele) podle definic v Play Console; při pochybnosti raději uveď zvuk.
- [ ] **Mikrofon (`RECORD_AUDIO`):** před systémovým dotazem musí být v aplikaci jasně řečeno, k čemu je (obrazovka Hlas). Zkontroluj na čistém telefonu.
- [ ] Zdraví, finance, vládní aplikace: Ne.

## 7. Doporučené pořadí

1. Účet a ověření totožnosti.
2. Zkouška na telefonech (2.4).
3. Sestavení `.aab` a záloha klíče.
4. Snímky obrazovky, vložení textů a grafiky, prohlášení (6).
5. Interní test → uzavřený test (12 lidí, 14 dní) → žádost o produkci.
6. Produkce s **postupným zaváděním** (např. 20 % uživatelů).

Po vydání: sledovat Android vitals (pády, ANR) a recenze, každoročně zvednout `targetSdk`.

## Zdroje

- [Požadavky na cílové API](https://support.google.com/googleplay/android-developer/answer/11926878)
- [Testování u nových osobních účtů](https://support.google.com/googleplay/android-developer/answer/14151465)
- [Registrace názvů balíčků](https://support.google.com/googleplay/android-developer/answer/16984799)
- [Grafika a popisy stránky v obchodě](https://support.google.com/googleplay/android-developer/answer/1078870)

Údaje o platbách, příspěvcích, bezpečnosti údajů a rozměrech snímků vycházejí z obecné znalosti pravidel a z neoficiálních shrnutí; před odesláním je ověř v nápovědě Play Console.
