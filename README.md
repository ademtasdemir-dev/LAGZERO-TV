<p align="center"><img src="docs/logo.png" width="110" alt="Logo von LAGZERO TV"></p>
<h1 align="center">LAGZERO TV</h1>
<p align="center">Eigene, werbefreie Fernsehoberfläche für Android TV mit türkischer Senderliste.<br>Version 1.7.0 · von Adem Tasdemir</p>

![Startseite: Das Fernsehprogramm läuft weiter, unten liegt eine Leiste mit Karten](docs/bilder/startseite.jpg)

Die Oberfläche ist auf Türkisch und bewusst einfach. Alles zum Einrichten ist auf Deutsch und mit einer PIN geschützt.

> **Stand:** Getestet im Emulator mit Android TV 11. Der Test am echten Fernseher mit Satellit und Fernbedienung steht noch aus.

## Neu in 1.7.0

- **Karte „Uygulamalar“ auf der Startseite:** zeigt alle installierten Apps, OK startet sie. Damit sind zum Beispiel Disney+ und andere Apps wieder direkt erreichbar.
- **Google Play Store:** öffnen oder direkt nach einer App suchen.
- **Webbrowser:** startet den installierten Browser. Fehlt einer, öffnet sich „TV Bro“ im Play Store.
- **APKs aus anderen Quellen:** über einen Link, aus den Downloads oder vom USB-Stick.
- **App-Listen** aktualisieren sich sofort, wenn eine App dazukommt oder verschwindet.
- App, Studio und Installer haben jetzt dieselbe Versionsnummer.

Getestet im Emulator mit Android TV 11. Studio und Installer 1.7.0 sind noch nicht unter Windows getestet.

## Installieren

1. Unter [Releases](../../releases/latest) die Datei **`LAGZERO.TV.Installer.exe`** laden und auf einem Windows-Laptop starten. Administratorrechte sind nicht nötig.
2. Meldet Windows einen unbekannten Herausgeber: auf „Weitere Informationen“ und dann „Trotzdem ausführen“ klicken. Das liegt daran, dass die Datei kein gekauftes Zertifikat hat.
3. LAGZERO TV Studio öffnen und **„LAGZERO TV installieren“** anklicken. Es führt durch den Rest.

<img src="docs/bilder/installer.png" width="497" alt="Erste Seite des Installers">

Der Installer enthält das Studio, die App, SmartTube, Kodi, das Android-Werkzeug `adb` und die Anleitung. Entfernen lässt er sich wie jedes Programm über die Windows-Einstellungen. Ausführlich steht alles in `docs/Anleitung.html`.

## Am Fernseher

### Startseite
Links und rechts wählen eine Karte, OK startet sie. Mit der Maus springen die beiden runden Pfeile über den Karten eine Karte weiter, gedrückt halten läuft weiter.

### Begrüßung
Beim Einschalten erscheint das Logo, danach schreibt sich die Unterschrift. Der Klang dazu ist immer gleich laut, egal wie der Fernseher eingestellt ist. Beides lässt sich abschalten.

![Begrüßung mit Logo und Unterschrift](docs/bilder/begruessung.jpg)

### Kanalliste
**OK** öffnet die Kanalliste über dem laufenden Programm, auch wenn der Sender gerade in SmartTube oder Kodi läuft.

![Kanalliste über dem laufenden Programm](docs/bilder/kanalliste.jpg)

| Taste | Wirkung |
|---|---|
| OK | Kanalliste öffnen, Sender auswählen |
| ▲ ▼ | Sender wechseln |
| Zahlen | Direkt zum Sender |
| Zurück | Leiste ausblenden, Vollbild |
| Home | Zurück zur Startseite |

### Sender am Handy sortieren
Der Fernseher zeigt einen QR-Code. Mit dem Handy scannen, Sender mit dem Finger ziehen oder die türkische Standardliste nehmen, speichern, fertig. Handy und Fernseher müssen im selben WLAN sein, eine Handy-App ist nicht nötig.

![QR-Code am Fernseher](docs/bilder/qr-code.jpg)

<p>
<img src="docs/bilder/handy-sortieren.png" width="300" alt="Sender am Handy sortieren">
<img src="docs/bilder/handy-belegen.png" width="300" alt="Sender am Handy belegen">
</p>

### Sender selbst belegen
Für jeden Sender lässt sich festlegen, womit er läuft: mit einer App, einem Sender aus Kodi, einem YouTube-Link oder einer Internet-Adresse. TV8 hat ab Werk keine Quelle und erscheint erst nach dem Belegen oder über Satellit.

![Übersicht: Sender belegen](docs/bilder/sender-belegen.jpg)

Für Kodi den Sender dort einmal als Favorit speichern. Danach steht er hier zur Auswahl.

![Sender aus Kodi auswählen](docs/bilder/kodi.jpg)

### Apps holen und öffnen
Die Karte **„Uygulamalar“** auf der Startseite zeigt alle installierten Apps und holt neue: aus dem Google Play Store (mit Suche), über einen Webbrowser, über einen direkten Link zur APK-Datei, aus den Downloads oder vom USB-Stick. Ist kein Browser installiert, öffnet sich „TV Bro“ im Play Store.

![Apps holen und öffnen](docs/bilder/neue-app.jpg)

## LAGZERO TV Studio

Das Windows-Programm richtet den Fernseher über WLAN ein.

![Menü des Studios](docs/bilder/studio-menue.png)

Beim ersten Mal erklärt es, wie der Fernseher die Verbindung erlaubt:

![Fernseher verbinden](docs/bilder/studio-verbinden.png)

Danach installiert es alles und zeigt jeden Schritt an:

![Installation abgeschlossen](docs/bilder/studio-installieren.png)

Der alte Startbildschirm wird nur auf Klick abgeschaltet. **„Alles zurück“** stellt den Fernseher wieder her.

### Ballast abschalten
Listet alle Apps und Dienste auf und legt nur still, was sicher entbehrlich ist. Gelöscht wird nichts, ein Klick holt alles zurück.

![Ballast abschalten](docs/bilder/studio-ballast.png)

- Abschalten lässt sich nur, was in der geprüften Liste in `studio/ballast.go` steht. Unbekanntes bleibt immer an.
- Tuner, Bild, Ton, Fernbedienung, WLAN, Updates und Firmware sind zusätzlich gesperrt, ebenso Tastatur, Startbildschirm und Bedienungshilfen, die gerade benutzt werden.
- Vor dem Abschalten merkt sich das Studio die Liste. Danach prüft es, ob alle TV-Eingänge noch da sind, und nimmt sonst alles zurück.

## Was im Repo liegt

| Ordner | Inhalt |
|---|---|
| `tv/` | App für den Fernseher (Java, einzige Fremdbibliothek ist ZXing für QR-Codes) |
| `tv/simulator/` | Test-Sender für den Emulator |
| `studio/` | LAGZERO TV Studio für Windows (Go), aktuell 1.7.0, mit derselben App-Version |
| `fernseher/` | LAGZERO TV Fernseher: startet den Emulator auf dem PC, mit deutscher Fernbedienung (Go). Fertig zum Laden im Repo [LAGZERO-TV-Emulator](https://github.com/ademtasdemir-dev/LAGZERO-TV-Emulator) |
| `installer/` | Windows-Installer (NSIS) |
| `docs/` | Anleitung und Bilder |

## Selbst bauen

Nötig sind JDK 17, Gradle 8, Android SDK 34 und Go ab 1.22. Für den Installer zusätzlich NSIS 3.

```bash
export ANDROID_HOME=/pfad/zum/android-sdk
./bauen.sh
```

Die Ergebnisse liegen in `ausgabe/`. Den Installer baut das Skript mit, wenn dort diese Dateien liegen:

```
ausgabe/Apps/2 SmartTube.apk
ausgabe/Apps/3 Kodi.apk
ausgabe/platform-tools/     adb.exe, AdbWinApi.dll, AdbWinUsbApi.dll, NOTICE.txt, source.properties
```

Updates funktionieren nur, wenn die App immer mit demselben Schlüssel signiert ist. Dafür `lagzero-tv.jks` und `keystore.properties` nach `tv/` legen. Beide gehören **nie** ins Repo.

## Vor einer Veröffentlichung

- `mehter.ogg` ist eine fremde Aufnahme. Sie steckt in der App, im Git-Verlauf und im Installer. Zum Veröffentlichen erst ersetzen und ein neues Repo ohne Verlauf anlegen.
- Der Installer enthält Programme anderer Hersteller (SmartTube, Kodi, adb). Vorher deren Lizenzen prüfen.
- Zwei Bilder zeigen laufendes Fernsehprogramm und sollten ersetzt werden.
