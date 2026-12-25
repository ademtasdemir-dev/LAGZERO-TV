<img src="docs/logo.png" width="96" alt="LAGZERO TV">

# LAGZERO TV

Eigene, werbefreie Fernsehoberfläche für Android TV mit türkischer Senderliste. Aktueller Stand: **App 1.5.0**, von Adem Tasdemir.

> Getestet im Emulator (Android TV 11). Der Test am echten Fernseher steht noch aus.

## Was drin ist

| Ordner | Inhalt |
|---|---|
| `tv/` | Die App für den Fernseher (Java, ohne Fremdbibliotheken außer ZXing für QR-Codes) |
| `tv/simulator/` | Test-Sender-App für den Emulator |
| `studio/` | LAGZERO TV Studio: Windows-Programm zum Installieren und Einrichten über WLAN (Go) |
| `fernseher/` | LAGZERO TV Fernseher: startet den Emulator als Fernseher auf dem PC (Go) |
| `docs/Anleitung.html` | Installation und Bedienung Schritt für Schritt |

## Funktionen

- Das Fernsehbild läuft weiter, unten eine Leiste mit Karten
- Kanalliste mit OK, auch über Sendern, die in SmartTube oder Kodi laufen
- Sender am Handy sortieren (QR-Code), je Sender eigene Quelle: App, Kodi, YouTube oder Adresse
- Begrüßung mit Logo, Unterschrift und Klang in immer gleicher Lautstärke
- Einstellungen mit PIN

## Bauen

Nötig: JDK 17, Gradle 8, Android SDK 34, Go ab 1.22.

```bash
export ANDROID_HOME=/pfad/zum/android-sdk
./bauen.sh
```

Für Updates auf schon eingerichteten Fernsehern muss die App mit demselben Schlüssel signiert sein. Dafür `lagzero-tv.jks` und `keystore.properties` nach `tv/` legen. Beide gehören **nicht** ins Repo.

## Vor einer Veröffentlichung

- `tv/app/src/main/res/raw/mehter.ogg` ist eine fremde Aufnahme und muss vorher ersetzt werden. Sie steckt auch im Git-Verlauf, deshalb dann ein neues Repo ohne Verlauf anlegen.
- Zusätzliche Programme (SmartTube, Kodi, Android-Emulator, adb) sind nicht enthalten und kommen direkt vom jeweiligen Hersteller.
