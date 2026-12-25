#!/usr/bin/env bash
# Baut App, Studio und das Startprogramm. Ergebnis liegt in "ausgabe".
set -euo pipefail
cd "$(dirname "$0")"
[ -f tv/local.properties ] || [ -n "${ANDROID_HOME:-}" ] || { echo "Bitte ANDROID_HOME auf den Android-SDK-Ordner setzen."; exit 1; }
mkdir -p ausgabe
(cd tv && gradle :app:assembleRelease -q)
apk=$(ls tv/app/build/outputs/apk/release/*.apk | head -1)
cp "$apk" studio/lagzero-tv.apk          # steckt im Studio mit drin
cp "$apk" fernseher/daten/lagzero-tv.apk  # und im PC-Fernseher
cp "$apk" "ausgabe/LAGZERO TV.apk"
export GOOS=windows GOARCH=amd64 CGO_ENABLED=0
(cd studio && go build -trimpath -ldflags "-s -w -H windowsgui" -o "../ausgabe/LAGZERO TV Studio.exe" .)
(cd fernseher && go build -trimpath -ldflags "-s -w -H windowsgui" -o "../ausgabe/LAGZERO TV Fernseher.exe" .)
cp docs/Anleitung.html ausgabe/
if command -v makensis >/dev/null && [ -f "ausgabe/Apps/2 SmartTube.apk" ] && [ -f "ausgabe/Apps/3 Kodi.apk" ] && [ -f ausgabe/platform-tools/adb.exe ]; then
  makensis -V2 "-DPAKET=$PWD/ausgabe" "-DAUSGABE=$PWD/ausgabe/LAGZERO TV Installer.exe" installer/installer.nsi
else
  echo "Installer übersprungen: NSIS, Apps oder platform-tools fehlen (siehe README)."
fi
echo "Fertig: ausgabe/"
