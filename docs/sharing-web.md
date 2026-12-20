# Sdílení odkazem: co musí běžet na webu

Aplikace sama internet nemá (žádné oprávnění `INTERNET`). Odkaz na sdílený design otevírá telefon, takže potřebuje dvě věci na `galerie.totujestenebylo.cz`.

## 1. Stránka pro lidi bez aplikace

Soubor [`web/k/index.html`](../web/k/index.html) nahraj tak, aby šel otevřít na `https://galerie.totujestenebylo.cz/k`. Ukáže tlačítko **Otevřít v aplikaci** (zkusí spustit aplikaci, jinak jde do Google Play), tlačítko do Google Play a kód ke zkopírování. Kód čte z části adresy za `#`, na server nejde.

## 2. Ověření odkazů (App Links)

Bez něj Android 12+ otevře odkaz v prohlížeči, ne rovnou v aplikaci (tlačítko „Otevřít v aplikaci“ na stránce to obejde). Na `https://galerie.totujestenebylo.cz/.well-known/assetlinks.json` musí ležet soubor (bez přesměrování):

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

Otisk (SHA-256, dvojice znaků s dvojtečkami) je u klíče, kterým se aplikace podepisuje. Při podpisu přes Google Play (App Signing) ho vezmi z Play Console (*Nastavení → Integrita aplikace*), ne z lokálního klíče.

## Co zatím chybí

- Aplikace v Google Play (odkaz `https://play.google.com/store/apps/details?id=cz.reallyfast`).
- Nahraná stránka a `assetlinks.json`.

Do té doby funguje ruční vložení kódu (*Vzhled a rozložení → Sdílet → Vložit klávesnici*).
