# Sdílení odkazem: co musí běžet na webu

Aplikace sama internet nemá (žádné oprávnění `INTERNET`). Odkaz na sdílený design otevírá telefon, takže potřebuje dvě věci na `galerie.totujestenebylo.cz`.

## 1. Stránka pro lidi bez aplikace

Adresu `https://galerie.totujestenebylo.cz/k` obsluhuje přímo galerie (repozitář `tominice-galerie`), nic se ručně nenahrává. Soubor [`web/k/index.html`](../web/k/index.html) je starší samostatná verze stránky. Kód je v části adresy za `#`, na server nejde.

Tlačítko **Použít** v galerii otevírá `tomovnice://k/KÓD`; aplikace se zeptá, do kterého profilu klávesnici uložit. **Přidat do galerie** v aplikaci otevírá `/pridat#KÓD`.

## 2. Ověření odkazů (App Links)

Bez něj Android 12+ otevře odkaz v prohlížeči, ne rovnou v aplikaci (tlačítko „Otevřít v aplikaci“ na stránce to obejde). Soubor `https://galerie.totujestenebylo.cz/.well-known/assetlinks.json` (bez přesměrování) obsluhuje také přímo galerie, v tomto tvaru:

```json
[{
  "relation": ["delegate_permission/common.handle_all_urls"],
  "target": {
    "namespace": "android_app",
    "package_name": "cz.reallyfast",
    "sha256_cert_fingerprints": ["OTISK:PODPISOVEHO:KLICE"]
  }
}]
```

Otisk (SHA-256, dvojice znaků s dvojtečkami) je dnes u klíče, kterým se podepisuje APK na GitHubu. Po vydání na Google Play se do souboru musí přidat i otisk z Play Console (*Nastavení → Integrita aplikace*, App Signing).

## Co zatím chybí

- Aplikace v Google Play (odkaz `https://play.google.com/store/apps/details?id=cz.reallyfast`).
- Otisk z Play Console v `assetlinks.json` (po vydání na Google Play).

Do té doby funguje ruční vložení kódu (*Sdílet → Vložit klávesnici*).
