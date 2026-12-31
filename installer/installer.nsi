; Installer für LAGZERO TV Studio. Bauen: makensis -DPAKET=<Ordner mit dem fertigen Paket> -DAUSGABE=<Datei.exe> installer.nsi
Unicode true
ManifestDPIAware true
!include "MUI2.nsh"
!include "FileFunc.nsh"
!define NAME "LAGZERO TV Studio"
!define VERSION "1.7.0"
!define REG "Software\Microsoft\Windows\CurrentVersion\Uninstall\LAGZERO TV Studio"
Name "${NAME}"
OutFile "${AUSGABE}"
InstallDir "$LOCALAPPDATA\Programs\${NAME}"
InstallDirRegKey HKCU "${REG}" "InstallLocation"
RequestExecutionLevel user
SetCompressor /SOLID lzma
BrandingText "LAGZERO TV ${VERSION} · Adem Tasdemir"
VIProductVersion "${VERSION}.0"
VIAddVersionKey "ProductName" "${NAME}"
VIAddVersionKey "FileDescription" "${NAME} Installer"
VIAddVersionKey "CompanyName" "Adem Tasdemir"
VIAddVersionKey "LegalCopyright" "© 2026 Adem Tasdemir"
VIAddVersionKey "FileVersion" "${VERSION}"
VIAddVersionKey "ProductVersion" "${VERSION}"
!define MUI_ICON "installer.ico"
!define MUI_UNICON "installer.ico"
!define MUI_HEADERIMAGE
!define MUI_HEADERIMAGE_RIGHT
!define MUI_HEADERIMAGE_BITMAP "kopf.bmp"
!define MUI_HEADERIMAGE_UNBITMAP "kopf.bmp"
!define MUI_WELCOMEFINISHPAGE_BITMAP "seite.bmp"
!define MUI_UNWELCOMEFINISHPAGE_BITMAP "seite.bmp"
!define MUI_WELCOMEPAGE_TITLE "LAGZERO TV Studio"
!define MUI_WELCOMEPAGE_TEXT "Dieses Programm richtet LAGZERO TV auf einem Android-Fernseher ein.$\r$\n$\r$\nDabei sind: LAGZERO TV, SmartTube, Kodi und die Anleitung.$\r$\n$\r$\nAdministratorrechte sind nicht nötig. Am Fernseher ändert sich erst etwas, wenn du es im Programm anklickst."
!define MUI_FINISHPAGE_TITLE "Fertig"
!define MUI_FINISHPAGE_TEXT "LAGZERO TV Studio ist installiert. Du findest es auf dem Desktop und im Startmenü."
!define MUI_FINISHPAGE_RUN "$INSTDIR\LAGZERO TV Studio.exe"
!define MUI_FINISHPAGE_RUN_TEXT "LAGZERO TV Studio jetzt starten"
!define MUI_FINISHPAGE_SHOWREADME "$INSTDIR\Anleitung.html"
!define MUI_FINISHPAGE_SHOWREADME_TEXT "Anleitung öffnen"
!define MUI_FINISHPAGE_SHOWREADME_NOTCHECKED
!insertmacro MUI_PAGE_WELCOME
!insertmacro MUI_PAGE_DIRECTORY
!insertmacro MUI_PAGE_INSTFILES
!insertmacro MUI_PAGE_FINISH
!insertmacro MUI_UNPAGE_CONFIRM
!insertmacro MUI_UNPAGE_INSTFILES
!insertmacro MUI_LANGUAGE "German"

; Läuft das Studio noch, lässt sich seine Datei nicht öffnen. Dann freundlich nachfragen statt halb zu überschreiben.
!macro Frei UN
Function ${UN}Frei
  nochmal:
  IfFileExists "$INSTDIR\LAGZERO TV Studio.exe" 0 ok
  ClearErrors
  FileOpen $0 "$INSTDIR\LAGZERO TV Studio.exe" a
  IfErrors 0 zu
  MessageBox MB_RETRYCANCEL|MB_ICONINFORMATION "LAGZERO TV Studio läuft noch.$\r$\nBitte schließ es und klick auf „Wiederholen“." /SD IDCANCEL IDRETRY nochmal
  Abort
  zu:
  FileClose $0
  ok:
  IfFileExists "$INSTDIR\platform-tools\adb.exe" 0 +2
  nsExec::Exec '"$INSTDIR\platform-tools\adb.exe" kill-server'
  Pop $0
FunctionEnd
!macroend
!insertmacro Frei ""
!insertmacro Frei "un."

Section
  Call Frei
  SetOutPath "$INSTDIR"
  File "${PAKET}/LAGZERO TV Studio.exe"
  File "${PAKET}/LAGZERO TV.apk"
  File "${PAKET}/Anleitung.html"
  SetOutPath "$INSTDIR\Apps"
  File "${PAKET}/Apps/2 SmartTube.apk"
  File "${PAKET}/Apps/3 Kodi.apk"
  SetOutPath "$INSTDIR\platform-tools"
  File "${PAKET}/platform-tools/*.*"
  SetOutPath "$INSTDIR"
  WriteUninstaller "$INSTDIR\Deinstallieren.exe"
  CreateShortcut "$DESKTOP\${NAME}.lnk" "$INSTDIR\LAGZERO TV Studio.exe"
  CreateDirectory "$SMPROGRAMS\LAGZERO TV"
  CreateShortcut "$SMPROGRAMS\LAGZERO TV\${NAME}.lnk" "$INSTDIR\LAGZERO TV Studio.exe"
  CreateShortcut "$SMPROGRAMS\LAGZERO TV\Anleitung.lnk" "$INSTDIR\Anleitung.html"
  WriteRegStr HKCU "${REG}" "DisplayName" "${NAME}"
  WriteRegStr HKCU "${REG}" "DisplayVersion" "${VERSION}"
  WriteRegStr HKCU "${REG}" "Publisher" "Adem Tasdemir"
  WriteRegStr HKCU "${REG}" "DisplayIcon" "$INSTDIR\LAGZERO TV Studio.exe"
  WriteRegStr HKCU "${REG}" "InstallLocation" "$INSTDIR"
  WriteRegStr HKCU "${REG}" "UninstallString" '"$INSTDIR\Deinstallieren.exe"'
  WriteRegStr HKCU "${REG}" "QuietUninstallString" '"$INSTDIR\Deinstallieren.exe" /S'
  WriteRegDWORD HKCU "${REG}" "NoModify" 1
  WriteRegDWORD HKCU "${REG}" "NoRepair" 1
  ${GetSize} "$INSTDIR" "/S=0K" $0 $1 $2
  IntFmt $0 "0x%08X" $0
  WriteRegDWORD HKCU "${REG}" "EstimatedSize" "$0"
SectionEnd

; Entfernt nur, was der Installer angelegt hat. Eigene Dateien im Ordner bleiben.
Section "Uninstall"
  Call un.Frei
  Delete "$INSTDIR\LAGZERO TV Studio.exe"
  Delete "$INSTDIR\LAGZERO TV.apk"
  Delete "$INSTDIR\Anleitung.html"
  Delete "$INSTDIR\Apps\2 SmartTube.apk"
  Delete "$INSTDIR\Apps\3 Kodi.apk"
  RMDir "$INSTDIR\Apps"
  Delete "$INSTDIR\platform-tools\adb.exe"
  Delete "$INSTDIR\platform-tools\AdbWinApi.dll"
  Delete "$INSTDIR\platform-tools\AdbWinUsbApi.dll"
  Delete "$INSTDIR\platform-tools\NOTICE.txt"
  Delete "$INSTDIR\platform-tools\source.properties"
  RMDir "$INSTDIR\platform-tools"
  Delete "$INSTDIR\Deinstallieren.exe"
  RMDir "$INSTDIR"
  Delete "$DESKTOP\${NAME}.lnk"
  Delete "$SMPROGRAMS\LAGZERO TV\${NAME}.lnk"
  Delete "$SMPROGRAMS\LAGZERO TV\Anleitung.lnk"
  RMDir "$SMPROGRAMS\LAGZERO TV"
  DeleteRegKey HKCU "${REG}"
SectionEnd
