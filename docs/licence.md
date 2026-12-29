# Cizí obsah v aplikaci a jeho licence

Stav k verzi 1.283. Stručný seznam je i v souboru [NOTICE](../NOTICE); autory písem aplikace uvádí v *O aplikaci*.

Zdrojový kód je veřejný na GitHubu. Jádro klávesnice je pod GPL-2.0-or-later (viz [LICENSE](../LICENSE)), protože obsahuje slovník odvozený z Hunspell.

## Písma (`app/src/main/assets/fonts`)

| Písmo | Autor | Licence nebo prohlášení autora | Poznámka |
|---|---|---|---|
| Oxanium | The Oxanium Project Authors | SIL Open Font License 1.1 (`Oxanium-OFL.txt`) | přibalení do aplikace je povolené |
| Chango | Fontstage | SIL Open Font License 1.1 (`Chango-OFL.txt`) | přibalení do aplikace je povolené |
| Gameplay | GeronimoFonts | CC BY-SA 3.0 (uvedeno v souboru písma) | autora je nutné uvést |
| Vectroid | Ray Larabie | public domain / CC0; stránka písma uvádí volné osobní i komerční použití (ověřil autor aplikace 13. 12. 2026) | [snímek](licence-snimky/vectroid-2026-12-29.png) |
| You're Gone | Raymond Larabie | CC0 1.0 (poznámka autora na DaFont, ověřil autor aplikace 13. 12. 2026) | na 1001Fonts public domain; [snímek](licence-snimky/youre-gone-2026-12-29.png) |
| Black Ops One | The Black-Ops Project Authors | SIL Open Font License 1.1 (`BlackOpsOne-OFL.txt`) | přibalení do aplikace je povolené |
| Bungee | The Bungee Project Authors (David Jonathan Ross) | SIL Open Font License 1.1 (`Bungee-OFL.txt`) | přibalení do aplikace je povolené |
| GLF Cikutra (8 tlouštěk) | Gliftype Foundry | SIL Open Font License 1.1 (`GLFCikutra-OFL.txt`) | přibalení do aplikace je povolené; [snímek](licence-snimky/glf-cikutra-2026-12-29.png) |
| Pixel12x10, Pixel12x10 Mono | Corne2Plum3 | SIL Open Font License 1.1 (`Pixel12x10-OFL.txt`) | přibalení do aplikace je povolené; [snímek](licence-snimky/pixel12x10-2026-12-29.png) |
| Geet Block | Gitika | CC BY-ND 3.0 (<https://www.1001fonts.com/geet-block-font.html>) | autorku nebo autora je nutné uvést a **soubor se nesmí upravovat** (ani doplnit háčky); [snímek](licence-snimky/geet-block-2026-12-29.png) |

Kvůli licencím byla odstraněna písma Stabillo Medium a Gunplay 3D (ve verzi 1.157; ve starší historii repozitáře zůstávají). Ve verzi 1.276 z aplikace odešlo i pět písem od autora Khurasan (Abrakadaboom, Eazy Chat, Matcha Block, Showclick, This Cafe): jsou zdarma i komerčně, ale souhlas s přibalením do aplikace výslovný nebyl. Ze stejného důvodu odešel ve verzi 1.282.1 i Super Bopstar (fsuarez913, DaFont). Kdo je chce, vloží si je jako vlastní písmo.

**Flowline Demo** (Taras Pasternak) se nepřibaluje: stránka 1001Fonts sice uvádí komerční použití, ale přímo v souboru písma je „Free for personal use only“ a pro komerční použití odkaz na placenou licenci.

**Vlastní písma uživatelů:** aplikace je nešíří. Soubor zůstává v telefonu, není v kódu designu, v záloze ani v galerii. Před vložením i před přidáním do galerie aplikace upozorní, že licenci posuzuje uživatel; pro galerii musí dovolovat veřejné a komerční použití. V galerii je vidět jen snímek a případně odkaz na stránku písma.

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
| `raw/key3_*.wav` (zvuk *Vesmír*) | vytvořené pro tuto aplikaci vlastní syntézou, bez cizích vzorků |
| `raw/ui_*.wav` (posuvníky, přepínače, výběry) | vytvořené pro tuto aplikaci |
| `drawable-nodpi/maskot.png` | malá brokovnice z ikony aplikace (logo autora) |
| ikona aplikace, `branding/` | logo dodané autorem aplikace |
| `drawable-nodpi/face_*.png` (obrázky maker) | karty a čtyřlístek nakreslené pro tuto aplikaci; **všechny obličeje** (`face_skeptical`, `face_coco`, `face_wink`, `face_smug`, `face_fuu`, `face_facepalm`, `face_youdontsay`) vytvořil autor aplikace s pomocí AI, aby nepřebíral cizí kresby |
| ikony `drawable-nodpi/ic_*.png` | vytvořil autor aplikace s pomocí AI a sám je upravoval (např. přesýpací hodiny graficky dopracoval) |
| `raw/save.mp3` | původní nahrávka od autorova kamaráda, kterou autor několikrát upravil; považuje ji za svou tvorbu |
| `raw/strela.mp3` (výstřel v úvodu) | „Shotgun Blast“, Universfield, <https://pixabay.com/sound-effects/film-special-effects-shotgun-blast-352038/>; Pixabay Content License (zdarma i komerčně, uvedení autora se nevyžaduje; uvádíme ho). Oříznuté ticho na začátku |
| `raw/nabiti.wav` (nabití v úvodu) | „Shotgun Shoot and Reload“, PieTheAnimator45, <https://freesound.org/people/PieTheAnimator45/sounds/608946/>; **CC BY 4.0** (<https://creativecommons.org/licenses/by/4.0/>) – autora **je nutné uvést** (je v *O aplikaci*) i to, že byl zvuk zkrácen |
| `drawable-nodpi/splash_gun.png`, `splash_pump.png`, `logo_nazev.png` | z loga dodaného autorem aplikace (brokovnice rozdělená na tělo a předpažbí pro úvod) |

## Ještě ověřit před vydáním do obchodu

| Soubory | Co zjistit |
|---|---|
| `Gameplay.ttf` | uložit snímek stránky s licencí a datem (Vectroid a You're Gone už ho mají) |
| `youregone.ttf` | nic, jen pozor: používá profil 4, takže při odstranění je nutné změnit i `looks.rs` |

**Kde všude se písmo odstraňuje:** soubor v `app/src/main/assets/fonts`, řádek `about_fonts` v obou `strings.xml`, `NOTICE`, `assets/licenses.txt`, tabulka výše. Profil s chybějícím písmem se sám vrátí na systémové.

`drawable-nodpi/guest.png` vytvořil autor aplikace s pomocí AI.

## Licence v aplikaci

*O aplikaci → Zdroje a licence* vypisuje autory přímo na stránce a tlačítko *Licence* rozbalí `app/src/main/assets/licenses.txt` (NOTICE, MIT pro whisper.cpp a knihovny v Rustu, OFL písem, GPL-2.0). Po změně `NOTICE` nebo přidání knihovny je potřeba soubor doplnit. Každé vydané verzi patří tag `vX.Y`, na který vede tlačítko *Zdrojový kód*.
