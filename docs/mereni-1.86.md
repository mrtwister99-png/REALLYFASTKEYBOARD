# Měření plynulosti na telefonu (prosinec 2026)

Telefon: Samsung Galaxy S25 Ultra. Zdroj: `dumpsys gfxinfo cz.reallyfast` po jednotlivých úsecích
(skript pro testovací relaci). Psalo se hlavně ve WhatsAppu, otevřených bylo asi 5 aplikací.
Čísla zahrnují všechna okna aplikace (klávesnici a podle úseku i nastavení). Obnovovací frekvence
displeje, spotřeba baterie, procesor a paměť procesu měřeny nebyly.

Sloupce: **p50 / p90 / p99** = doba snímku v ms; **> 16 ms** = podíl snímků delších než 16 ms (z histogramu);
**janky** = údaj systému „Janky frames“ (nedodržený termín snímku).

## 1. fáze: jedna barva (1.–2. 12., verze 1.83)

| Úsek | Snímků | p50 / p90 / p99 | > 16 ms | janky |
|---|---|---|---|---|
| Neon bez barev | 11 939 | 5 / 9 / 19 | 4,3 % | 2,4 % |
| Glitch bez barev | 7 824 | 5 / 6 / 12 | 0,7 % | 1,3 % |
| Efekt Barvy | 8 490 | 5 / 7 / 16 | 1,0 % | 1,9 % |
| Duch | 12 848 | 5 / 7 / 16 | 0,8 % | 1,1 % |
| Výbuch a Řez dohromady | 38 849 | 6 / 14 / 19 | 4,6 % | 2,2 % |
| Slide (efekt mezitím zrušen) | 3 273 | 5 / 14 / 16 | 0,3 % | 0,3 % |
| Plazma | 8 733 | 5 / 7 / 16 | 0,8 % | 1,2 % |
| Swipe čára + Neon | 26 987 | 9 / 13 / 20 | 4,5 % | 2,0 % |
| Ohnivá čára + výplň | 9 839 | 10 / 16 / 20 | 8,7 % | 2,6 % |
| Ohnivá čára + text | 9 105 | 9 / 18 / 26 | 14,4 % | 4,9 % |
| Pixelová čára + otáčení písmen | 9 456 | 11 / 16 / 19 | 7,1 % | 2,5 % |
| Mix pěti profilů | 11 385 | 6 / 17 / 18 | 11,0 % | 1,3 % |

## 2. fáze: plné barvy (3. 12., verze 1.86.1)

| Úsek | Snímků | p50 / p90 / p99 | > 16 ms | janky |
|---|---|---|---|---|
| Neon se vším | 5 206 | 8 / 10 / 12 | 0,7 % | 55,9 % |
| Glitch se vším | 5 719 | 7 / 9 / 12 | 0,5 % | 37,3 % |
| Efekt Barvy | 10 538 | 9 / 13 / 17 | 1,3 % | 43,6 % |
| Duch | 26 640 | 8 / 10 / 13 | 0,2 % | 11,5 % |
| Obvod | 9 159 | 8 / 10 / 12 | 0,6 % | 41,7 % |
| **Výbuch** | 4 717 | **13 / 19 / 23** | **30,1 %** | 7,6 % |
| Řez | 6 319 | 8 / 10 / 15 | 0,6 % | 29,6 % |
| Plazma | 6 649 | 8 / 10 / 15 | 0,7 % | 39,0 % |
| Nastavování | 24 103 | 10 / 18 / 21 | 15,0 % | 0,6 % |
| Swipe čára + Neon, největší | 9 182 | 10 / 17 / 21 | 12,6 % | 1,8 % |
| Swipe čárkovaná + výplň | 5 807 | 9 / 17 / 20 | 12,7 % | 11,8 % |
| Swipe oheň + otáčení písmen | 7 346 | 10 / 18 / 22 | 14,0 % | 6,0 % |
| Swipe pixel + text | 6 467 | 10 / 19 / 23 | 21,9 % | 2,2 % |

## Závěry

1. **Zásek ani pád se neukázal.** Snímků nad 32 ms je ve všech úsecích nejvýš 0,5 % (mimo Výbuch pod 0,2 %),
   pomalé vlákno rozhraní se vyskytlo jen v jednotkách až desítkách snímků. V logu 2. fáze je jediné varování
   aplikace („rozepsané slovo v poli chybí, zahazuji: 10 znaků“), žádný pád.
2. **Nejdražší je Výbuch s plnými barvami:** typický snímek 13 ms, desetina snímků 19 ms a víc. Ostatní efekty po
   klepnutí mají typický snímek 7–9 ms a nad 16 ms jen zlomky procenta.
3. **Swipe je druhá nejnáročnější oblast:** 12–22 % snímků nad 16 ms, nejhůř pixelová čára s barvou textu.
   Grafický čip má v těchto úsecích p99 15–16 ms, takže jde hlavně o kreslení na grafice.
4. **Plné barvy samy o sobě výrazně nezdražují** běžné efekty po klepnutí: p99 zůstalo 12–17 ms.
5. **Sloupec „janky“ ve 2. fázi neodpovídá dobám snímků** (např. Neon 56 % při p99 12 ms). Starší (legacy)
   ukazatel je u týchž úseků 2–12 %. Příčina ověřena není (možná jiný termín snímku podle obnovovací frekvence);
   pro porovnání ber p90, p99 a podíl nad 16 ms.
6. Fáze nejsou přesně srovnatelné: jiná verze aplikace, jiná délka úseků i způsob psaní.

## 3. fáze: doměření (4. 12., verze 1.89.1)

Po jednotlivých testech, nastavování se neměřilo. Obnovovací frekvence 120 Hz (část úseků 60/120 Hz), snímek má při 120 Hz asi 8,3 ms.

| Test | Snímků | p50 / p90 / p99 | > 8 ms | > 16 ms | paměť (PSS) |
|---|---|---|---|---|---|
| Bez efektu, ťukání | 6 419 | 5 / 5 / 6 | 0,3 % | 0,1 % | 163 MB |
| Bez efektu, swipe bez stopy | 12 485 | 5 / 8 / 15 | 5,4 % | 0,2 % | 253 MB |
| Obvod, jedna barva | 22 778 | 5 / 8 / 17 | 3,2 % | 1,1 % | 259 MB |
| Výbuch, jedna barva | 18 455 | 6 / 11 / 20 | 29,7 % | 4,5 % | 238 MB |
| Řez, jedna barva | 15 709 | 5 / 8 / 9 | 8,0 % | 0,1 % | 178 MB |
| Čárkovaná čára, jedna barva | 4 331 | 9 / 15 / 18 | 52,9 % | 4,5 % | 208 MB |
| Glitch, všechny barvy | 3 691 | 7 / 8 / 13 | 3,1 % | 0,7 % | 211 MB |
| Řez, všechny barvy | 20 780 | 5 / 8 / 13 | 9,9 % | 0,0 % | 329 MB |
| Duch, všechny barvy | 5 859 | 7 / 8 / 11 | 6,7 % | 0,8 % | 252 MB |
| Výbuch, všechny barvy (jen 47 s) | 5 692 | 10 / 14 / 17 | 61,2 % | 1,5 % | 284 MB |
| Výbuch, všechny barvy (zopakováno) | 6 337 | 11 / 18 / 29 | 64,5 % | 17,2 % | 274 MB |
| Zátěž, swipe (slovník 20 000 slov, více aplikací) | 14 366 | 8 / 13 / 26 | 45,4 % | 5,1 % | 332 MB |
| Zátěž, mix (167 s) | 29 065 | 6 / 12 / 22 | 35,1 % | 3,5 % | 249 MB |

Zátěžový test ťukáním (11) neplatí: byl ukončen dřív, než vznikl jediný snímek.

## Celkový závěr (4. 12.)

1. **Pád ani zásek se neukázal.** Snímků nad 32 ms je ve 3. fázi nejvýš 0,8 %.
2. **Klávesnice sama je rychlá:** bez efektu je typický snímek 5 ms a nad 8 ms jen 0,3 % snímků.
3. **Při 120 Hz je nejnáročnější Výbuch se všemi barvami** (asi dvě třetiny snímků nad 8 ms), pak čárkovaná čára s animací po tahu a swipe v zátěži (45–53 %).
4. **Zátěž se slovníkem 20 000 slov** prošla bez pádu a záseků. Vliv samotného slovníku z těchto čísel oddělit nejde a zpoždění návrhů a swipe se tímto neměří.
5. **Paměť** kolísala mezi 163 a 340 MB; po nejdelším testu byla 249 MB, trvalý růst vidět není.
6. Během zátěže se v logu během čtyř sekund 17× objevilo „rozepsané slovo v poli chybí, zahazuji“. Příčina ani aplikace známá není, stojí za ověření.

Ve verzi 1.90 je Výbuch zlevněný (polohy částic se počítají jednou za snímek a kreslí se jen plocha s částicemi). **Úspora zatím změřena není.**
Stopa swipe se neměnila: samotná čára je nejvýš 56 úseků za snímek a z těchto čísel nelze určit, co při tahu stojí čas.

## Co z toho dál

- Přeměřit Výbuch na verzi 1.90 (testy 4 a 10).
- U swipe zjistit, co je drahé (profil snímku; porovnání se zapnutou a vypnutou animací po tahu).
- Zjistit, ve které aplikaci se zahazuje rozepsané slovo.
- Baterie a procesor změřeny nebyly.
