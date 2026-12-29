# Finální TODO před Google Play

Sepsáno 24. 12. 2026, upraveno 29. 12. 2026 (verze 1.290). Podrobnosti k obchodu (účet, prohlášení, stránka v obchodě) jsou v [obchodplayroad.md](obchodplayroad.md).

Značka ✅ znamená hotové a zkontrolované testy a na emulátoru; dál se to ještě bude doupravovat podle zkoušení v telefonu.

## Co zbývá podle toho, kdo to musí udělat

**Jen ty:** snímky licencí písem (6), záloha klíče a hesel (10.2), testeři (10.3), prohlášení v Play Console (10.6), zkouška na telefonech (8), rozhodnutí o galerii (3) a pozadí (4).

**Umí udělat Claude, stačí říct:** přejmenování vlastního písma (1), obrázek na pozadí (4), okno *Co je nového* (10.5), měření výkonu s připojeným telefonem (8), `.aab` (10.4).

**Bez čeho vydat nejde:** testeři na 14 dní (10.3), klíč v záloze (10.2), snímky obrazovky (10.5), prohlášení (10.6). Přejmenování písma, pozadí a galerie počkají na aktualizaci.

## Co ještě chybí u písma

1. **Licence:** ✅ pět písem od Khurasana bez výslovného souhlasu je z aplikace pryč (1.276).
2. **Důkazy (před vydáním):** snímek stránky s licencí a datem ještě u písma Gameplay (ostatní jsou v `docs/licence-snimky`).
3. **Přejmenování vlastního písma (může počkat):** nahrání, kontrola, mazání i doplnění háčků hotové jsou.

## Doporučené pořadí

1. **Hned:** snímky licencí písem (6), testeři (10.3), záloha klíče (10.2). Uzavřený test trvá nejméně 14 dní, proto začít co nejdřív.
2. Zkouška na telefonech a měření (8), hlavně Android 8–14.
3. Snímky obrazovky, *Co je nového*, prohlášení (10), finální kontrola (9).
4. Uzavřený test, potom produkce.
5. Až po vydání: přejmenování písma (1), pozadí (4), galerie (3).

## 1. Vlastní písmo uživatele

- [x] Volba „Nahrát písmo“ (`.ttf`, `.otf`) přes systémový výběr souboru, bez nového oprávnění.
- [x] Kontrola souboru: jde načíst, rozumná velikost, poškozený soubor nesmí shodit klávesnici.
- [x] Kopie do soukromé složky aplikace, víc vlastních písem a smazání.
- [ ] Přejmenování vlastního písma.
- [x] Chybějící háčky a čárky doplnit písmem Oxanium, uživatele upozornit.
- [x] Rust: `key_font` musí přijmout vlastní písmo; po smazání písma návrat na systémové.
- [x] Rozhodnuto: písmo zatím v záloze není. Do kódu designu nepatří; příjemce dostane systémové písmo.
- [x] Texty CZ/EN, dokumentace, zásady soukromí.

## 2. Předělání nastavení ✅ (ještě budeme doupravovat)

- [x] Zadání od tebe (nová struktura obrazovek).
- [x] Návrh: co kam patří, podle [seznamu nastavení](settings.md), ať se nic neztratí.
- [x] Přestavba po částech: čtyři oblasti se záložkami, hledání, barvy podle stavu, ukázky efektů v dlaždicích.
- [x] Dokumentace popisuje nové rozložení.
- [ ] Doupravit podle zkoušení v telefonu.
- [ ] Rozhodnout o volbách bez ovládání (`key_popup`, `key_hints`, `animations`): doplnit přepínač, nebo je nechat vždy zapnuté. Staré klíče `hover_*` musí zůstat kvůli kódům designu a zálohám.

## 3. Předělání galerie klávesnic

- [ ] Zadání od tebe.
- [ ] Rozhodnout: galerie v aplikaci, na webu, nebo obojí. Aplikace nemá internet, takže stahování z webu v ní nejde.
- [ ] Web `galerie.totujestenebylo.cz`: nasadit, nahrát `web/k/index.html` a `assetlinks.json` ([sharing-web.md](sharing-web.md)).
- [ ] Pokud budou designy nahrávat uživatelé: schvalování (zatím není). Nahlášení, mazání, pravidla a zásady soukromí webu ✅; ověřit pravidla Play pro obsah od uživatelů.
- [ ] Staré kódy designu (NICE1) musí dál fungovat.

## 4. Obrázek nebo kresba na pozadí

- [ ] Výběr obrázku přes systémový výběr (bez oprávnění k fotkám).
- [ ] Ořez, posun, přiblížení; ztmavení a průhlednost kláves, aby šly znaky přečíst.
- [ ] Kreslení prstem: barva, tloušťka, guma, krok zpět, smazat vše.
- [ ] Zmenšení obrázku na velikost klávesnice, žádné alokace v `onDraw`.
- [ ] Chování při změně výšky klávesnice, otočení displeje a u lišty návrhů.
- [ ] Profily 1–5, záloha, smazání obrázku. Do kódu designu se nevejde.
- [ ] Zásady soukromí.

## 5. Kontrola kódu a angličtiny ✅ dvě kola (naposledy 1.275)

- [x] Náhodný styl dokončený a v gitu.
- [x] Mrtvý kód, duplicity, nepoužité řetězce a obrázky.
- [x] Angličtina v textech aplikace (popis v obchodě až v bodě 10).
- [x] Android lint a dokumentace (počty testů a klíčů).
- [x] Druhé kolo (1.275): opraven pád na Androidu 8–14 z verze 1.274, sjednocené názvy v angličtině, zdvojené kreslení hlášek a ikon, nepoužitá operace jádra.
- [x] Rozdělit největší soubory (1.278): `KeyboardView.kt` z 1580 na 1170 řádků (zbyl hlavně stav efektů), `Appearance.kt` z 1020 na 480.
- [x] Zbytky starého názvu (1.278): log, hlášky sestavení, knihovna diktování a popisy přejmenované. Zůstává jen to, na čem závisí data a odkazy: značka `reallyFAST` a šifrovací značky `fazt-…` v záloze, `reallyfast.db`, názvy uložených předvoleb, kódy `FAZT1-`, adresa repozitáře. Balíček `cz.reallyfast` zůstává (rozhodnuto 29. 12. 2026), po vydání už změnit nejde.
- [x] Upozornění Clippy v testech Rustu (1.278): žádné nezbývá.

## Hotovo navíc ✅ (ještě budeme doupravovat)

- [x] Klávesnice se učí klepání a „Nauč se z mého textu“.
- [x] Osobní slovník: návrh na pročištění překlepů.
- [x] Ikony lišty jako vektory, zelená aktivace, hlasitost zvuku kláves, chyba tahu přes čísla.

## 6. Licence a oficiality

- [x] **Khurasan** (Abrakadaboom, Eazy Chat, Showclick, This Cafe, Matcha Block): odebráno ve verzi 1.276. Ve starší historii gitu soubory zůstávají.
- [x] **Super Bopstar:** odebráno ve verzi 1.282.1 (stejný důvod jako u Khurasana).
- [x] **Vectroid, You're Gone:** snímky stránek z 29. 12. 2026 jsou v `docs/licence-snimky`.
- [ ] **Gameplay:** znovu projít podmínky, schovat si snímek stránky s datem.
- [x] **Vlastní písma uživatelů** (1.277): základ přibalený od nás, vlastní soubor na odpovědnost uživatele, upozornění při vložení i před galerií.
- [x] Galerie (web 1.25): pravidla `/pravidla` (za práva k písmu na snímku odpovídá autor příspěvku), kontakt, tlačítka *Nahlásit* a *Smazat*, přehled nahlášených pro správce. **Zbývá na serveru:** nastavit `GALLERY_ADMINS` a galerii restartovat.
- [ ] Podmínky AI nástroje, kterým vznikly ikony a obličeje (komerční použití).
- [ ] Zvuky, slovníky, whisper.cpp: porovnat [licence.md](licence.md), `NOTICE` a `licenses.txt`.
- [x] Název „Tomovnice“: ověřeno vlastníkem 29. 12. 2026, nic takového neexistuje.
- [ ] GPL: tag `vX.Y` u každé vydané verze (vede na něj tlačítko *Zdrojový kód*; bez tagu odkaz nefunguje), zdrojový kód veřejný.
- [ ] Zásady soukromí na webu doplnit (galerie, vlastní písma, obrázky).
- [ ] DONATE nechat schovaný; vlastní platební brána v aplikaci z Play obecně není dovolená.

## 7. Ukázková videa a ukázky (před testováním a finální kontrolou)

- [x] Sepsat, co všechno má mít ukázku: psaní, swipe, diakritika, mazání, gesta, vějíř, schránka, kalkulačka, makra, diktování, záloha, sdílení, vzhled a efekty.
- [ ] Zkontrolovat stávající ukázky a nápovědy „?“: sedí s dnešním rozložením, názvy a texty (CZ i EN), běží plynule a dokola.
- [x] Doplnit chybějící ukázky (barvy podle stavu, úprava kláves, emoji, vlastní hlasové povely, pročištění slovníku, Nauč se z mého textu, schránka, úprava slova, Caps a schování, jednoruční režim).
- [ ] Opravit nebo smazat zastaralé.
- [ ] Natočit videa pro web a stránku v obchodě a zkontrolovat je.

## 8. Testování a měření

- [ ] Plynulost (`dumpsys gfxinfo`) pro každý efekt po klepnutí, ocas, stopu a animaci slova.
- [ ] Totéž s druhou barvou, duhou, přechody a obrysy, pak s obrázkem na pozadí a vlastním písmem.
- [ ] Nejhorší kombinace najednou při rychlém psaní.
- [ ] Paměť, spotřeba baterie, rychlost prvního vyjetí klávesnice.
- [ ] Android 8–14 (na 8–12 náhradní efekty bez shaderů, na 8–9 místo nových ocasů čára), slabší a 32bit telefon.
- [ ] Tablet, na šířku, rozdělená obrazovka, velké písmo v systému, TalkBack.
- [ ] Různé aplikace a pole: heslo, e-mail, číslo, adresa, chat, prohlížeč.
- [ ] Ručně: první spuštění, záloha a obnova, aktualizace ze starší verze, diktování, sdílení.
- [ ] Zapsat výsledky jako v [mereni-1.86.md](mereni-1.86.md).

## 9. Finální kontrola

- [ ] Projít znovu celý seznam, texty CZ/EN, licence a dokumentaci.
- [ ] Znovu kód: mrtvé a zdvojené části, lint, testy.
- [ ] Nainstalovat release na čistý telefon a projít od prvního spuštění.

## 10. Obchod a vydání

- [x] 10.1 Účet vývojáře (25 USD), ověření totožnosti a zařízení.
- [ ] 10.2 Zálohovat keystore a hesla na dvě místa mimo počítač.
- [ ] 10.3 Sehnat 15–20 testerů (u osobního účtu je nutných 12 po 14 dní v kuse).
- [ ] 10.4 Sestavit `.aab` (sestavuje se, oba jazyky jsou uvnitř), zapnout Play App Signing.
- [ ] 10.5 Snímky obrazovky (2–8), aktualizovat texty v [play-store.md](play-store.md), okno *Co je nového*.
- [ ] 10.6 Prohlášení: soukromí, Data safety, hodnocení obsahu (brokovnice a výstřel), publikum, pokyny pro recenzenta.
- [ ] 10.7 Projít pre-launch report, pak produkce s postupným zaváděním.
