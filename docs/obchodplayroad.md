# Cesta do obchodu Google Play

Stav ke dni **13. 12. 2026**, verze **1.195** (`versionCode` 226). Pravidla Googlu se mění: před odesláním si je ověř na odkazech dole.

## Stručně

Technicky je aplikace skoro připravená. Vydání teď brání hlavně **pár souborů bez doložené licence** (ověření podoby u `face_youdontsay`); před zapojením platební brány je navíc potřeba vyřešit pravidla pro příspěvky (2.3). Pokud máš nový osobní účet, počítej navíc s **nejméně 14 dny uzavřeného testu s 12 lidmi**.

## 1. Co už je hotové (ověřeno)

| Požadavek | Stav |
|---|---|
| Cílové API 36 (od 31. 8. 2026 povinné pro nové aplikace i aktualizace) | ✅ `targetSdk = 36` |
| 64bitová verze | ✅ `arm64-v8a` (k tomu 32bit `armeabi-v7a`) |
| Stránky paměti 16 KB u 64bit knihoven | ✅ zkontrolováno v APK 1.186.1 |
| Podpis vlastním klíčem, bez debug klíče | ✅ release build se sestaví jen s klíčem z `local.properties` |
| Bez oprávnění `INTERNET`, bez reklamních a analytických knihoven | ✅ |
| Systémová záloha a přenos dat vypnuté | ✅ |
| Veřejná adresa zásad ochrany soukromí | ✅ <https://mrtwister99-png.github.io/tomovnice-privacy/> odpovídá (obsah porovnej s [privacy.md](privacy.md)) |
| Testy | ✅ 276 testů Rustu, 62 JVM testů |
| Texty česky a anglicky | ✅ |
| Ikona 512 × 512 | ✅ `branding/play-store-512.png`, 32bit PNG s alfou |

## 2. Musí se vyřešit před nahráním

### 2.1 Licence (největší riziko)

Podrobnosti v [licence.md](licence.md).

- [x] Zvuky úvodu – mají doložený zdroj a licenci (Pixabay Content License a CC BY 4.0 s uvedením autora v *O aplikaci*), viz [licence.md](licence.md).
- [x] `raw/save.mp3` – autor ho po úpravách považuje za svou tvorbu.
- [x] `drawable-nodpi/guest.png` – vyměněný za obrázek dodaný autorem.
- [x] Ikony `ic_*.png` – vytvořil autor s pomocí AI a upravil je; u použitého AI nástroje ověřit, že výstupy smí být použité komerčně.
- [x] Písma **Matcha Block**, **Vectroid** a **You're Gone** – licence ověřené na stránkách písem.
- [x] Obličeje u maker – vytvořené s pomocí AI.
- [x] Všechny obličeje u maker vytvořil autor s pomocí AI, aby nepřebíral cizí kresby.
- [ ] U `face_youdontsay` počítej s tím, že i kresba z AI může připomínat skutečného herce; kdyby ji obchod napadl, vyřaď ji.
- [x] Písmo **Super Bopstar** – licence ověřená na stránce písma.

### 2.2 GPL a uvedení autorů

Jádro je `GPL-2.0-or-later` (kvůli slovníku z Hunspell), takže s každou vydanou verzí musí být dostupný zdrojový kód a licence.

- [x] Repozitář je veřejný a vydané verze se **označují tagem** (od `v1.191`). Před každým vydáním tag přidej, vede na něj tlačítko *Zdrojový kód*.
- [x] *O aplikaci* má odkaz na zdrojový kód, plné znění licencí (i GPL) a zdroje dat (ČNK, Leipzig Corpora, Hunspell, whisper.cpp).

### 2.3 Sekce Podpořit

Zkušební reklama je **odstraněná** (verze 1.187). V *O aplikaci → ?* zůstalo tlačítko **DONATE**; zatím jen oznámí, že se stránka s platební bránou připravuje.

- [ ] Než na tlačítko napojíš odkaz na vlastní platební bránu: **v aplikaci z Google Play to pravidla plateb obecně nedovolují.** Výjimkou jsou dary ověřeným charitám; příspěvek vývojáři má jít přes Google Play Billing. Riziko je zamítnutí nebo stažení aplikace.
- [ ] Možnosti: pro Play verzi tlačítko skrýt (a odkaz nechat jen u APK mimo Play), použít Play Billing (nová knihovna, dnes ji pravidla projektu nedovolují), nebo si nechat pravidlo pro svou zemi potvrdit v nápovědě Play Console.

### 2.4 Zkouška na telefonech

- [ ] Vyzkoušet na **Androidu 8–12** a pokud možno na 32bit telefonu (zatím jen překlad a lint).
- [ ] Projít ručně: první spuštění a povolení klávesnice, psaní, swipe, mezerník, diktování, zálohu a obnovu, všechny „?“ ukázky, slovo stylu Text nad klávesnicí, české i anglické rozhraní.
- [ ] Po nahrání do testu projít v Play Console **pre-launch report**.
- [ ] Upravit okno *Co je nového* (`news_body`) na to, co má vidět nový uživatel.

## 3. Účet v Play Console

- [ ] Založit účet vývojáře (jednorázový poplatek 25 USD) a projít ověřením totožnosti.
- [ ] Rozhodnout **osobní × firemní** účet:
  - **Osobní** (založený po 13. 11. 2023): před vydáním do produkce **uzavřený test s nejméně 12 testery, kteří jsou přihlášení 14 dní v kuse**. Sežeň radši 15–20 lidí, ať výpadek jednoho nevadí.
  - **Firemní**: test povinný není, ale potřebuje registrovanou firmu a číslo D-U-N-S.
- [ ] Kontaktní e-mail bude na stránce aplikace veřejný – zvaž zvláštní adresu.
- [ ] Ověření vývojáře a **registrace názvu balíčku** `cz.reallyfast`: nové aplikaci se zaregistruje při založení v Play Console. Zkontroluj, že název nikdo nepoužívá.

## 4. Sestavení balíčku

Play chce **Android App Bundle** (`.aab`), ne APK:

```powershell
./gradlew.bat :app:bundleRelease --console=plain
```

Výsledek: `app/build/outputs/bundle/release/app-release.aab`.

- [ ] Zapnout **Play App Signing** (tvůj klíč bude „upload key“).
- [ ] **Zálohovat keystore a hesla** na dvě místa mimo počítač. Do gitu nepatří.
- [ ] Každé nahrání musí mít vyšší `versionCode`.
- [ ] K vydání přiložit `mapping.txt` (R8) z `app/build/outputs/mapping/release/` a ladicí symboly nativních knihoven, ať jsou hlášení o pádech čitelná.

## 5. Stránka v obchodě

| Položka | Požadavek | Máme? |
|---|---|---|
| Název | nejvýše 30 znaků | „Tomovnice“ (ověř, že nekoliduje s cizí značkou) |
| Krátký popis | nejvýše 80 znaků | návrh níže |
| Úplný popis | nejvýše 4000 znaků | napsat (osnova níže) |
| Ikona | 512 × 512, PNG s alfou | ✅ `branding/play-store-512.png` |
| Hlavní grafika | **1024 × 500**, JPEG nebo PNG bez alfy | ❌ chybí |
| Snímky obrazovky telefonu | nejméně 2, doporučeně 4–8; delší strana nejvýše dvojnásobek kratší | ❌ chybí (snímky ze S25 Ultra jsou vyšší než 2 : 1, ořízni je) |
| Kategorie | Nástroje (Tools) | |
| Kontakt a zásady soukromí | e-mail a adresa | ✅ |

**Krátký popis (návrh):**

- CZ: `Offline swipe klávesnice česky i anglicky. Bez internetu a bez reklam.`
- EN: `Offline swipe keyboard for Czech and English. No internet, no ads.`

**Osnova úplného popisu:** psaní tahem a slovníky → soukromí (žádné oprávnění k internetu; výjimka jen diktování přes službu telefonu, když si ho uživatel zapne) → vzhled a profily → makra, schránka, kalkulačka → diktování offline modelem (stahuje se zvlášť) → záloha s heslem.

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

1. Licence a odkazy na zdroje (2.1), licence v *O aplikaci* (2.2), rozhodnutí o příspěvcích (2.3).
2. Zkouška na telefonech (2.4).
3. Účet, ověření, sestavení `.aab`.
4. Grafika, snímky a texty stránky.
5. Interní test → uzavřený test (12 lidí, 14 dní) → žádost o produkci.
6. Produkce s **postupným zaváděním** (např. 20 % uživatelů).

Po vydání: sledovat Android vitals (pády, ANR) a recenze, každoročně zvednout `targetSdk`.

## Zdroje

- [Požadavky na cílové API](https://support.google.com/googleplay/android-developer/answer/11926878)
- [Testování u nových osobních účtů](https://support.google.com/googleplay/android-developer/answer/14151465)
- [Registrace názvů balíčků](https://support.google.com/googleplay/android-developer/answer/16984799)
- [Grafika a popisy stránky v obchodě](https://support.google.com/googleplay/android-developer/answer/1078870)

Údaje o platbách, příspěvcích, bezpečnosti údajů a rozměrech snímků vycházejí z obecné znalosti pravidel a z neoficiálních shrnutí; před odesláním je ověř v nápovědě Play Console.
