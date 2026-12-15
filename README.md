# GridCharge Atlas – Android

Native Android-App (Kotlin, Jetpack Compose, minSdk 26 / Android 8.0) zum Web-Projekt **GridChargeAtlas V2**
(<https://github.com/skopf87/GridChargeAtlas>, Branch `v2-rebuild`). Sie enthält das **vollständige** Ladesäulenregister der
Bundesnetzagentur (Stand 08.12.2026: 120.074 Stationen, davon 119.867 mit plausibler Position auf der Karte) offline im App-Paket.

## Funktionen
- **Karte** (osmdroid/OpenStreetMap): alle Stationen, Clustering im sichtbaren Ausschnitt, Filter AC / DC / HPC, Ladeleistung in acht kW-Stufen (bis 11, 12–22, 23–49, 50–99, 100–149, 150–249, 250–349, ab 350 kW; kombinierbar, mit Stationszahl je Stufe), 24/7, frei zugänglich, Betreiberauswahl (größte Betreiber mit Stationszahl, Suche, Mehrfachauswahl; Schreibweisen und Niederlassungen einer Marke sind zusammengefasst), eigener Standort, Detailkarte mit Route (öffnet die installierte Karten-App) und Teilen.
- **In der Nähe**: die 40 nächstgelegenen Stationen passend zu den Filtern (Luftlinie), Tipp → Karte.
- **Kreise**: alle 401 Kreise/kreisfreien Städte, sortier- und durchsuchbar (Ladepunkte, kW, Schnelllader je Einwohner, Einwohner je Ladepunkt), Detaildialog, „Auf der Karte“.
- **Info**: Datenstand, Quellen (nicht eingebundene Quellen sind gekennzeichnet), Methodik, Datenschutz.

Keine Konten, kein Tracking. Netzwerkzugriff nur für Kartenkacheln von `tile.openstreetmap.org` (IP-Übertragung, siehe Info-Seite). Der Standort wird nur lokal verwendet.

## Bauen und starten
Voraussetzungen: JDK 17+, Android SDK (Platform 35, Build-Tools 35). `local.properties` mit `sdk.dir=…` anlegen oder `ANDROID_HOME` setzen.

```bash
./gradlew :app:assembleDebug        # app/build/outputs/apk/debug/app-debug.apk  (zum Sideloaden/Testen)
./gradlew :app:installDebug         # auf verbundenes Gerät/Emulator installieren
./gradlew :app:testDebugUnitTest :app:lintDebug
./gradlew :app:assembleRelease      # unsigniert; für Veröffentlichung mit eigenem Schlüssel signieren
```

## Daten aktualisieren
Die App liest `app/src/main/assets/` (`stations.bin`, `operators.txt`, `kreise.json`, `meta.json`). Neu erzeugen aus einem aktuellen Stand des Web-Projekts:

```bash
# im Web-Projekt: npm run data:refresh
node tools/build-assets.mjs ../GridChargeAtlas-v2
```
Dann App neu bauen und veröffentlichen – die App ruft keine Live-Daten ab.

## Grenzen
- Daten sind ein Schnappschuss (Stand siehe Info-Seite), kein Live-Abruf; keine Preise, keine Echtzeit-Belegung (nicht im Register).
- Stationen ohne Namen/Adresse: das Binärformat enthält Betreiber, Leistung, Ladepunkte, Zugang, 24/7 und Position – keine Straßenadressen.
- Keine Grüner-Strom-Ampel, Handels-Finder und Lückenanalyse der Web-Version.
- Karte nutzt die öffentlichen OSM-Kacheln (Nutzungsrichtlinie beachten; für größere Nutzerzahlen eigenen/kommerziellen Kachelserver verwenden).
- Release-Signierung, Play-Store-Eintrag und Datenschutzerklärung für den Store sind nicht Teil dieses Repos.

## Aufbau
`data/` (Binärformat, Filter, Clusterer, Nearest, Parser – reine Kotlin-Logik, per JVM-Test gegen die echten Assets geprüft) ·
`map/` (osmdroid-Overlays) · `ui/` (Compose-Screens) · `AppViewModel`, `LocationHelper`, `MainActivity`.
