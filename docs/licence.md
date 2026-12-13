# Cizí obsah v aplikaci a jeho licence

Stav k verzi 1.186.1. Stručný seznam je i v souboru [NOTICE](../NOTICE); autory písem aplikace uvádí v *O aplikaci*.

Zdrojový kód je veřejný na GitHubu. Jádro klávesnice je pod GPL-2.0-or-later (viz [LICENSE](../LICENSE)), protože obsahuje slovník odvozený z Hunspell.

## Písma (`app/src/main/assets/fonts`)

| Písmo | Autor | Licence nebo prohlášení autora | Poznámka |
|---|---|---|---|
| Oxanium | The Oxanium Project Authors | SIL Open Font License 1.1 (`Oxanium-OFL.txt`) | přibalení do aplikace je povolené |
| Chango | Fontstage | SIL Open Font License 1.1 (`Chango-OFL.txt`) | přibalení do aplikace je povolené |
| Gameplay | GeronimoFonts | CC BY-SA 3.0 (uvedeno v souboru písma) | autora je nutné uvést |
| Vectroid | Ray Larabie | public domain (stránka písma) | |
| You're Gone | Raymond Larabie | CC0 1.0 | |
| Matcha Block | Khurasan | „100% FREE for Personal & Commercial Use“ (DaFont), součást bezplatných písem Creative Fabrica | o přibalení do aplikace se prohlášení nezmiňuje |
| Super Bopstar | fsuarez913 (DaFont) | „Free for personal use & commercial use“ (DaFont) | o přibalení do aplikace se prohlášení nezmiňuje |

Kvůli licencím byla odstraněna písma Stabillo Medium a Gunplay 3D (ve verzi 1.157; ve starší historii repozitáře zůstávají).

## Slovníky, knihovny a modely

| Co | Licence |
|---|---|
| Hunspell cs_CZ (LibreOffice) | GPL-2.0 |
| Frekvenční seznam lemmat ČNK (i seznam záložních slov z něj) | CC BY 4.0 |
| Leipzig Corpora (čeština, angličtina) | CC BY 4.0 |
| whisper.cpp a ggml | MIT |
| Modely Whisper (nejsou v aplikaci) | MIT |
| argon2 (RustCrypto) | MIT nebo Apache-2.0 |
| serde, serde_json, rusqlite, fst | MIT / Apache-2.0 (rusqlite a SQLite: MIT / public domain) |

## Vlastní obsah a obsah se souhlasem

| Soubory | Původ |
|---|---|
| `raw/key2_*.wav` (zvuky kláves) | nahrál je autor aplikace |
| `drawable-nodpi/maskot.png` | autorova vlastní tvorba |
| ikona aplikace, `branding/` | logo dodané autorem aplikace |
| `drawable-nodpi/face_*.png` (obrázky maker) | nakreslené pro tuto aplikaci |
| ikony `drawable-nodpi/ic_*.png` | vytvořil autor aplikace s pomocí AI a sám je upravoval (např. přesýpací hodiny graficky dopracoval) |
| `raw/save.mp3` | od autorova kamaráda (doporučeno mít souhlas písemně) |
| `raw/strela.mp3` (výstřel v úvodu) | „Shotgun Blast“, Universfield, <https://pixabay.com/sound-effects/film-special-effects-shotgun-blast-352038/>; Pixabay Content License (zdarma i komerčně, uvedení autora se nevyžaduje; uvádíme ho). Oříznuté ticho na začátku |
| `raw/nabiti.wav` (nabití v úvodu) | „Shotgun Shoot and Reload“, PieTheAnimator45, <https://freesound.org/people/PieTheAnimator45/sounds/608946/>; **CC BY 4.0** (<https://creativecommons.org/licenses/by/4.0/>) – autora **je nutné uvést** (je v *O aplikaci*) i to, že byl zvuk zkrácen |
| `drawable-nodpi/splash_gun.png`, `splash_pump.png`, `logo_nazev.png` | z loga dodaného autorem aplikace (brokovnice rozdělená na tělo a předpažbí pro úvod) |

## Ještě ověřit před vydáním do obchodu

| Soubory | Co zjistit |
|---|---|
| `drawable-nodpi/guest.png` | odkud je a zda ho lze použít |
| Matcha Block, Super Bopstar | písemné potvrzení autora, že písmo smí být přibalené v aplikaci |
| Vectroid, You're Gone | údaje uvnitř souborů neříkají totéž co tabulka výše (Vectroid: „All rights reserved“, You're Gone: „freeware, read attached text file“); stáhnout znovu z <https://typodermicfonts.com> nebo od autora a uložit k nim text licence |
