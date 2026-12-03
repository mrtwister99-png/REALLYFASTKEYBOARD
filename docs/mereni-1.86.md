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

## Co z toho dál

- Zlevnit **Výbuch** (kreslení jisker při více barvách).
- Zlevnit **stopu swipe**, hlavně pixelovou a ohnivou s animací písmen.
- Ostatní efekty není potřeba kvůli výkonu měnit.
- Příště zaznamenat i obnovovací frekvenci displeje a spotřebu baterie.
