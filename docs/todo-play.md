# Finální TODO před Google Play

Sepsáno 24. 12. 2026, upraveno 25. 12. 2026 (verze 1.249). Podrobnosti k obchodu (účet, prohlášení, stránka v obchodě) jsou v [obchodplayroad.md](obchodplayroad.md).

Značka ✅ znamená hotové a zkontrolované testy a na emulátoru; dál se to ještě bude doupravovat podle zkoušení v telefonu.

## Doporučené pořadí

1. **Hned a souběžně:** účet v Play Console a ověření totožnosti (bod 10.1). Uzavřený test trvá nejméně 14 dní.
2. **Přestavba nastavení (2)**, aby se nové volby z bodů 1 a 4 nestavěly dvakrát.
3. Vlastní písmo (1), pozadí (4), galerie (3).
4. Úklid a angličtina (5), licence (6).
5. Ukázková videa a ukázky (7), potom testování a měření (8), finální kontrola (9), stránka v obchodě a vydání (10).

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
- [ ] Rozhodnout o volbách bez ovládání (`key_popup`, `key_hints`, `animations`, staré klíče `hover_*`): doplnit, nebo odstranit.

## 3. Předělání galerie klávesnic

- [ ] Zadání od tebe.
- [ ] Rozhodnout: galerie v aplikaci, na webu, nebo obojí. Aplikace nemá internet, takže stahování z webu v ní nejde.
- [ ] Web `galerie.totujestenebylo.cz`: nasadit, nahrát `web/k/index.html` a `assetlinks.json` ([sharing-web.md](sharing-web.md)).
- [ ] Pokud budou designy nahrávat uživatelé: schvalování, nahlášení, mazání, pravidla a doplnění zásad soukromí (ověřit pravidla Play pro obsah od uživatelů).
- [ ] Staré kódy designu (NICE1) musí dál fungovat.

## 4. Obrázek nebo kresba na pozadí

- [ ] Výběr obrázku přes systémový výběr (bez oprávnění k fotkám).
- [ ] Ořez, posun, přiblížení; ztmavení a průhlednost kláves, aby šly znaky přečíst.
- [ ] Kreslení prstem: barva, tloušťka, guma, krok zpět, smazat vše.
- [ ] Zmenšení obrázku na velikost klávesnice, žádné alokace v `onDraw`.
- [ ] Chování při změně výšky klávesnice, otočení displeje a u lišty návrhů.
- [ ] Profily 1–5, záloha, smazání obrázku. Do kódu designu a QR se nevejde.
- [ ] Zásady soukromí.

## 5. Kontrola kódu a angličtiny ✅ první kolo (před vydáním zopakovat, bod 9)

- [x] Náhodný styl dokončený a v gitu.
- [x] Mrtvý kód, duplicity, nepoužité řetězce a obrázky.
- [x] Angličtina v textech aplikace (popis v obchodě až v bodě 10).
- [x] Android lint a dokumentace (počty testů a klíčů).
- [ ] Rozdělit největší soubory (hlavně `Appearance.kt`).
- [ ] Zbytky starého názvu (`reallyFAST!` ve zprávách sestavení, názvy `reallyfast_*`). Balíček `cz.reallyfast` po vydání změnit nejde, rozhodni se před ním.
- [ ] Zbývající upozornění Clippy v testech Rustu.

## Hotovo navíc ✅ (ještě budeme doupravovat)

- [x] Klávesnice se učí klepání a „Nauč se z mého textu“.
- [x] Osobní slovník: návrh na pročištění překlepů.
- [x] Ikony lišty jako vektory, zelená aktivace, hlasitost zvuku kláves, chyba tahu přes čísla.

## 6. Licence a oficiality

- [ ] **Khurasan** (Abrakadaboom, Eazy Chat, Showclick, This Cafe, Matcha Block): e-mail odeslán, čeká se na odpověď. Uložit si ji.
- [ ] Bez odpovědi do vydání: písma z aplikace i z repozitáře odstranit (uživatel si je může nahrát sám, bod 1). Ve starší historii gitu zůstanou.
- [ ] **Super Bopstar, Vectroid, You're Gone, Gameplay:** znovu projít podmínky, schovat si snímky stránek s datem.
- [ ] Podmínky AI nástroje, kterým vznikly ikony a obličeje (komerční použití).
- [ ] Zvuky, slovníky, whisper.cpp: porovnat [licence.md](licence.md), `NOTICE` a `licenses.txt`.
- [ ] Název „Tomovnice“: ověřit, že není cizí ochranná známka ani aplikace v Play.
- [ ] GPL: tag `vX.Y` u každé vydané verze, zdrojový kód veřejný.
- [ ] Zásady soukromí na webu doplnit (galerie, vlastní písma, obrázky).
- [ ] DONATE nechat schovaný; vlastní platební brána v aplikaci z Play obecně není dovolená.

## 7. Ukázková videa a ukázky (před testováním a finální kontrolou)

- [ ] Sepsat, co všechno má mít ukázku: psaní, swipe, diakritika, mazání, gesta, vějíř, schránka, kalkulačka, makra, diktování, záloha, sdílení, vzhled a efekty.
- [ ] Zkontrolovat stávající ukázky a nápovědy „?“: sedí s dnešním rozložením, názvy a texty (CZ i EN), běží plynule a dokola.
- [x] Doplnit chybějící ukázky (barvy podle stavu, úprava kláves, emoji, vlastní hlasové povely, pročištění slovníku, Nauč se z mého textu).
- [ ] Opravit nebo smazat zastaralé.
- [ ] Natočit videa pro web a stránku v obchodě a zkontrolovat je.

## 8. Testování a měření

- [ ] Plynulost (`dumpsys gfxinfo`) pro každý efekt po klepnutí, ocas, stopu a animaci slova.
- [ ] Totéž s druhou barvou, duhou, přechody a obrysy, pak s obrázkem na pozadí a vlastním písmem.
- [ ] Nejhorší kombinace najednou při rychlém psaní.
- [ ] Paměť, spotřeba baterie, rychlost prvního vyjetí klávesnice.
- [ ] Android 8–12 (náhradní efekty bez shaderů), slabší a 32bit telefon.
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
- [ ] 10.4 Sestavit `.aab`, zapnout Play App Signing.
- [ ] 10.5 Snímky obrazovky (2–8), aktualizovat texty v [play-store.md](play-store.md), okno *Co je nového*.
- [ ] 10.6 Prohlášení: soukromí, Data safety, hodnocení obsahu (brokovnice a výstřel), publikum, pokyny pro recenzenta.
- [ ] 10.7 Projít pre-launch report, pak produkce s postupným zaváděním.
