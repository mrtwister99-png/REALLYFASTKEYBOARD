# Finální TODO před Google Play

Sepsáno 24. 12. 2026 (verze 1.247). Podrobnosti k obchodu (účet, prohlášení, stránka v obchodě) jsou v [obchodplayroad.md](obchodplayroad.md).

## Doporučené pořadí

1. **Hned a souběžně:** účet v Play Console a ověření totožnosti (bod 8.1). Uzavřený test trvá nejméně 14 dní.
2. **Přestavba nastavení (2)**, aby se nové volby z bodů 1 a 4 nestavěly dvakrát.
3. Vlastní písmo (1), pozadí (4), galerie (3).
4. Úklid a angličtina (5), licence (6).
5. Testování a měření (7), pak stránka v obchodě a vydání (8).

## 1. Vlastní písmo uživatele

- [ ] Volba „Nahrát písmo“ (`.ttf`, `.otf`) přes systémový výběr souboru, bez nového oprávnění.
- [ ] Kontrola souboru: jde načíst, rozumná velikost, poškozený soubor nesmí shodit klávesnici.
- [ ] Kopie do soukromé složky aplikace, víc vlastních písem, přejmenování a smazání.
- [ ] Chybějící háčky a čárky doplnit písmem Oxanium, uživatele upozornit.
- [ ] Rust: `key_font` musí přijmout vlastní písmo; po smazání písma návrat na systémové.
- [ ] Rozhodnout: patří písmo do zálohy? (Do kódu designu ne; příjemce dostane náhradní písmo.)
- [ ] Texty CZ/EN, dokumentace, zásady soukromí.

## 2. Předělání nastavení

- [ ] Zadání od tebe (nová struktura obrazovek).
- [ ] Návrh: co kam patří, podle [seznamu nastavení](settings.md), ať se nic neztratí.
- [ ] Přestavba po částech, po každé build a zkouška na telefonu.
- [ ] Projít ukázky a nápovědy „?“, aby odpovídaly novým místům.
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

## 5. Kontrola kódu a angličtiny

- [ ] Commitnout rozdělanou změnu náhodného stylu.
- [ ] Mrtvý kód, duplicity, nepoužité řetězce a obrázky.
- [ ] Rozdělit největší soubory (hlavně `Appearance.kt`), ideálně spolu s bodem 2.
- [ ] Zbytky starého názvu (`reallyFAST!` ve zprávách sestavení, názvy `reallyfast_*`). Balíček `cz.reallyfast` po vydání změnit nejde, rozhodni se před ním.
- [ ] Celá angličtina znovu: texty, ukázky, popis v obchodě. Ideálně ji přečte i někdo další.
- [ ] Clippy, Android lint, dokumentace (počty testů a klíčů).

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

## 7. Testování a měření

- [ ] Plynulost (`dumpsys gfxinfo`) pro každý efekt po klepnutí, ocas, stopu a animaci slova.
- [ ] Totéž s druhou barvou, duhou, přechody a obrysy, pak s obrázkem na pozadí a vlastním písmem.
- [ ] Nejhorší kombinace najednou při rychlém psaní.
- [ ] Paměť, spotřeba baterie, rychlost prvního vyjetí klávesnice.
- [ ] Android 8–12 (náhradní efekty bez shaderů), slabší a 32bit telefon.
- [ ] Tablet, na šířku, rozdělená obrazovka, velké písmo v systému, TalkBack.
- [ ] Různé aplikace a pole: heslo, e-mail, číslo, adresa, chat, prohlížeč.
- [ ] Ručně: první spuštění, záloha a obnova, aktualizace ze starší verze, diktování, sdílení.
- [ ] Zapsat výsledky jako v [mereni-1.86.md](mereni-1.86.md).

## 8. Obchod a vydání

- [ ] 8.1 Účet vývojáře (25 USD), ověření totožnosti a zařízení.
- [ ] 8.2 Zálohovat keystore a hesla na dvě místa mimo počítač.
- [ ] 8.3 Sehnat 15–20 testerů (u osobního účtu je nutných 12 po 14 dní v kuse).
- [ ] 8.4 Sestavit `.aab`, zapnout Play App Signing.
- [ ] 8.5 Snímky obrazovky (2–8), aktualizovat texty v [play-store.md](play-store.md), okno *Co je nového*.
- [ ] 8.6 Prohlášení: soukromí, Data safety, hodnocení obsahu (brokovnice a výstřel), publikum, pokyny pro recenzenta.
- [ ] 8.7 Projít pre-launch report, pak produkce s postupným zaváděním.
