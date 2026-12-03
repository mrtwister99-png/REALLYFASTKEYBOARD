# Kontrola celé aplikace (verze 1.88, 3. 12. 2026)

Prošlo se Rust jádro, Kotlin, texty (CZ i EN), Android lint, clippy, CI a dokumentace. Navazuje na [audit-1.81.md](audit-1.81.md).

**Ověřeno:** testy Rustu (234) a JVM testy mostu, debug i release build, `lintDebug` bez chyb. **Neověřeno:** opravené chování na telefonu
(dotyk, efekty, dialogy, diktování), výkon po úpravách, velký osobní slovník.

## Opraveno ve verzi 1.88

**Data a soukromí**
- Obnova zálohy: makra dostávala nová čísla, ale přiřazení klávesám a obrázky zůstaly na starých (špatné makro na klávese).
- Text makra vybraného v liště návrhů se ukládal mezi „opravy“, takže se nabízel i po smazání makra a šel do zálohy nešifrovaný.
- Tlačítko **+** v liště mohlo v poli pro heslo uložit napsaný text do osobního slovníku.
- Do systémového logu se v jednom místě zapisoval kus napsaného textu (teď jen délky).
- Smazané slovo se dál nabízelo jako náhrada po opravě a zůstávalo v trojicích.
- Po 12 následujících slovech se nové už nenaučilo.
- Export do souboru hlásil úspěch i při nezapsaném souboru; přepis delšího souboru mohl nechat zbytek na konci.
- Import slovníku nemá neomezenou velikost; import záznamu tahů zpracuje nejvýš 1000 nejnovějších.

**Klávesnice**
- Nabídka po podržení `?123` mohla po přerušeném dotyku zůstat viset a druhý prst při ní psal.
- Duch při psaní nepoužíval druhou barvu; ukázka Plazmy a Řezu ukazovala Neon.
- Obrys znaku měnil tloušťku tučného písma; Řez u kláves bez výplně kreslil plné půlky.
- Víceřádkové makro se v liště rozpadlo na víc návrhů; `{datum}` a `{cas}` se z lišty nedoplnily.
- Po chybě rozpoznávání se při „odeslat“ mohla zpráva odeslat bez poslední věty; nastavení hlasu se mohlo otevřít i po odchodu z pole.

**Nastavení**
- Po „Obnovit profil“ automatické ukládání hned přepsalo uložený profil.
- Obnova zálohy s plnými profily neukázala výběr, který profil nahradit.
- Automatickou šířku kláves nešlo po pohnutí posuvníkem vrátit.
- Editor makra po neúspěšném uložení zahodil napsaný text.
- Možný pád obrazovky Hlas při odchodu během animace.

**Texty a údržba**
- Dva chybějící anglické texty (kvůli nim padalo CI), nepřesné a nejednotné formulace, „profil“ sjednocen v obou jazycích.
- Nestabilní test `saving_a_macro_returns_its_id` (závisel na pořadí testů).
- Odstraněn mrtvý kód (nepoužívané efekty, třídy `LineIcon` a `RingWaveView`, historie „zpět“, nepoužívané texty) a zastaralé komentáře.

## Zbývá (nic z toho není pád)

| Co | Kde | Poznámka |
|---|---|---|
| Smazání makra v editoru se neptá na potvrzení | `Manage.kt` | snadná úprava, mění chování |
| O aplikaci ukazuje stav jádra vždy česky | `lib.rs` (`info`) | v anglickém rozhraní |
| Navrhované názvy exportovaných souborů jsou české | `Backup.kt`, `Manage.kt` | |
| Efekty po klepnutí (kromě Neonu, Glitche a Barev) doběhnou i na první klávese tahu | `KeyboardView.kt` | možná záměr |
| Iterátory ve smyčkách mimo hlavní kreslení, duplicity v kreslení efektů a stylech | více souborů | údržba |
| Bench osobního slovníku s tisíci slov, rozdělení `KeyboardView.kt` | | viz [roadmap.md](roadmap.md) |
| `targetSdk` 35 / `compileSdk` 35 (lint hlásí novější) | `app/build.gradle.kts` | rozhodnout před vydáním do obchodu |
