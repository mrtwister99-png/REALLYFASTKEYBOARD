# Automatické vydávání podepsaného APK na GitHubu

Po pushi na větev `main` GitHub Actions sestaví a podepíše APK. Z `versionName` v sestaveném balíčku vznikne tag i název releasu `v1.264` a soubor `reallyfast-1.264.apk`. Pro každou verzi vznikne jeden release. Další push se stejnou verzí už zveřejněné APK nepřepíše.

## 1. Připrav si stávající podpisový klíč

Použij soubor keystore (`.jks` nebo `.keystore`) a alias, kterými byla podepsaná předchozí APK. Android při aktualizaci kontroluje podpis aplikace. Pokud už aplikaci sestavuješ lokálně, cestu ke keystore a údaje najdeš v `local.properties` pod položkami `release.*`.

Pokud si nejsi jistý názvem aliasu, vypiš si položky v keystore. `keytool` je součástí JDK a zeptá se na heslo ke keystore.

```sh
keytool -list -keystore "release.jks"
```

Vyber alias položky typu `PrivateKeyEntry`, který používáš pro podepisování aplikace.

## 2. Zkopíruj keystore jako Base64

Base64 převede binární obsah souboru na text, který lze vložit do GitHub Secret. Base64 lze převést zpět na původní soubor, proto s ním zacházej stejně jako s klíčem. Do Gitu neukládej soubor keystore, jeho Base64 ani hesla.

V příkazech nahraď `release.jks` cestou ke svému souboru. Uvozovky můžeš ponechat i u cest s mezerami.

### Windows (PowerShell)

```powershell
$keystorePath = (Resolve-Path -LiteralPath 'C:\cesta\k\release.jks').Path
[Convert]::ToBase64String([IO.File]::ReadAllBytes($keystorePath)) | Set-Clipboard
```

V prohlížeči vlož obsah schránky pomocí **Ctrl+V**. Příkaz nic citlivého nevypíše do terminálu.

### Linux

Pro Wayland použij `wl-copy` z balíčku `wl-clipboard`.

```bash
base64 -w 0 -- "/cesta/k/release.jks" | wl-copy
```

Pro X11 použij `xclip`.

```bash
base64 -w 0 -- "/cesta/k/release.jks" | xclip -selection clipboard
```

Volba `-w 0` vytvoří jeden řádek bez zalamování. V prohlížeči obsah vlož pomocí **Ctrl+V**. Pokud nemáš přístup ke schránce, třeba přes SSH, spusť příkaz bez části za znakem `|` a zkopíruj výstup ručně v soukromém terminálu.

GitHub přijímá hodnoty do 48 KB na jeden secret. U souboru to odpovídá přibližně 36 KiB před převodem do Base64. [Dokumentace GitHub Actions k secrets](https://docs.github.com/en/actions/how-tos/write-workflows/choose-what-workflows-do/use-secrets)

## 3. Přidej čtyři repository secrets

V repozitáři otevři **Settings → Secrets and variables → Actions → New repository secret**. Pro tento fork můžeš přejít přímo na [formulář pro nový secret](https://github.com/mrtwister99-png/REALLYFASTKEYBOARD/settings/secrets/actions/new) nebo na [přehled secrets](https://github.com/mrtwister99-png/REALLYFASTKEYBOARD/settings/secrets/actions). Pokud workflow nasazuješ do jiného forku, použij stejné nastavení v jeho repozitáři.

Pro každý řádek tabulky vyplň **Name** a **Secret**, klikni na **Add secret** a otevři formulář znovu. Hodnoty vkládej bez okolních uvozovek.

| Name | Hodnota pole Secret | Odpovídá v `local.properties` |
| --- | --- | --- |
| `ANDROID_KEYSTORE_BASE64` | Base64 obsah celého souboru ze schránky | Obsah souboru uvedeného v `release.keystore` |
| `ANDROID_KEYSTORE_PASSWORD` | Heslo k souboru keystore | `release.storePassword` |
| `ANDROID_KEY_ALIAS` | Alias podpisového klíče uvnitř keystore | `release.keyAlias` |
| `ANDROID_KEY_PASSWORD` | Heslo k podpisovému klíči | `release.keyPassword` |

Pokud mají keystore a klíč stejné heslo, vlož ho do obou položek. Pro publikaci GitHub vytvoří dočasný `GITHUB_TOKEN` automaticky. U forku může být před prvním pushem potřeba povolit workflow v záložce **Actions**.

## 4. Vydej novou verzi

1. Pro každou novou verzi změň `versionName` a zvyš `versionCode` v [app/build.gradle.kts](../app/build.gradle.kts).
2. Pushni změny na `main`. Tag vytvoří workflow na commitu, ze kterého sestavilo APK.
3. V **Actions → Android release** zkontroluj výsledek. Po úspěchu najdeš podepsaný soubor v části **Assets** příslušného releasu. [Releases](https://github.com/mrtwister99-png/REALLYFASTKEYBOARD/releases)

Pokud build hlásí `Missing repository secret`, doplň secret podle názvu v chybě. Pokud selže podpis, zkontroluj soubor, obě hesla a alias. Po opravě spusť v **Actions** stejný běh znovu přes **Re-run jobs**. Pokud po chybě nahrávání zůstal koncept releasu, zkontroluj ho v **Releases** a před opakováním běhu odstraň pouze tento neúspěšný koncept.
