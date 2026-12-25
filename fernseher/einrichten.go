package main

// Richtet den Fernseher auf einem neuen PC ein. Emulator und Android TV kommen direkt von Google,
// weil sie nicht weitergegeben werden dürfen.

import (
	"archive/zip"
	"crypto/sha1"
	_ "embed"
	"fmt"
	"io"
	"net/http"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"strings"
	"sync/atomic"
	"syscall"
	"time"
	"unsafe"
)

//go:embed daten/config.ini
var avdConfig string

type stück struct {
	name, datei, ziel, wurzel, sha1 string // wurzel: oberster Ordner im Archiv
	größe                           int64
}

const google = "https://dl.google.com/android/repository/"

var stücke = []stück{
	{"Android-Werkzeuge", "platform-tools_r37.0.3-win.zip", "platform-tools", "platform-tools", "7fea85bc18d0480bc81d3603952d666f49496e5a", 8188601},
	{"Android-Plattform", "platform-30_r03.zip", `platforms\android-30`, "android-11", "e7c6280901dcfa511af098d67dd88c4dfcbc6ea2", 52328361},
	{"Emulator", "emulator-windows_x64-16970787.zip", "emulator", "emulator", "7599293267e61ce67423f87848ff8219da09258b", 456613348},
	{"Android TV 11", "sys-img/android-tv/x86-30_r04.zip", `system-images\android-30\android-tv\x86`, "x86", "f4151d2390fc015ddb2a7715bea9bc69a5ee0b4e", 699304963},
}

func w16(s string) uintptr { p, _ := syscall.UTF16PtrFromString(s); return uintptr(unsafe.Pointer(p)) }

func frage(s string) bool {
	return ruf("MessageBoxW", 0, w16(s), w16("LAGZERO TV Fernseher"), 0x4|0x20|0x10000) == 6
}

// einrichten fragt, lädt und legt alles in den Ordner ziel.
func einrichten(ziel string) bool {
	if os.Getenv("LAGZERO_TEST") == "" && !frage("Der Fernseher ist auf diesem PC noch nicht eingerichtet. Jetzt einrichten?\n\n"+
		"• Lädt rund 1,2 GB direkt von Google\n• Braucht etwa 15 GB Platz\n• Kommt in den Ordner:\n   "+ziel+"\n\n"+
		"Mit „Ja“ stimmst du den Lizenzbedingungen von Google für das Android SDK zu:\nhttps://developer.android.com/studio/terms") {
		return false
	}
	var frei uint64
	os.MkdirAll(ziel, 0o755)
	kern.NewProc("GetDiskFreeSpaceExW").Call(w16(ziel), uintptr(unsafe.Pointer(&frei)), 0, 0)
	if frei < 15<<30 {
		meldung(fmt.Sprintf("Es ist zu wenig Platz frei: %d GB. Nötig sind etwa 15 GB.", frei>>30))
		return false
	}
	var fertig atomic.Bool
	var fehler error
	go func() {
		defer fertig.Store(true)
		var vorher int64
		for i, s := range stücke {
			if fehler = holen(s, ziel, i+1, vorher); fehler != nil {
				return
			}
			vorher += s.größe
		}
		os.Remove(filepath.Join(ziel, "laden"))
		fehler = gerätAnlegen(ziel)
	}()
	ergebnis := balken(&fertig)
	if !ergebnis {
		return false // abgebrochen, beim nächsten Mal geht es mit den fertigen Teilen weiter
	}
	if fehler != nil {
		meldung("Das Einrichten hat nicht geklappt:\n\n" + fehler.Error() + "\n\nPrüf die Internetverbindung und starte das Programm noch einmal. Fertige Teile werden nicht neu geladen.")
		return false
	}
	o, _ := still(exec.Command(filepath.Join(ziel, "emulator", "emulator.exe"), "-accel-check")).CombinedOutput()
	if !strings.Contains(string(o), "usable") {
		meldung("Alles ist geladen, aber Windows braucht noch eine Einstellung:\n\n1. Startmenü öffnen und „Windows-Features“ eintippen\n2. „Windows-Features aktivieren oder deaktivieren“ öffnen\n3. Haken bei „Windows-Hypervisor-Plattform“ setzen und OK klicken\n4. PC neu starten und dieses Programm wieder öffnen\n\nGibt es den Eintrag nicht, muss die Virtualisierung im BIOS eingeschaltet werden.")
		return false
	}
	return true
}

var (
	stand     atomic.Int64 // Promille
	zeile     atomic.Value
	abbrechen atomic.Bool
)

type zähler struct {
	n, vorher, alle int64
	name            string
	seit            time.Time
}

func (z *zähler) Write(b []byte) (int, error) {
	if abbrechen.Load() {
		return 0, fmt.Errorf("abgebrochen")
	}
	z.n += int64(len(b))
	stand.Store((z.vorher + z.n) * 1000 / z.alle)
	zeile.Store(fmt.Sprintf("%s: %d von %d MB", z.name, z.n>>20, z.größe()>>20))
	return len(b), nil
}
func (z *zähler) größe() int64 {
	for _, s := range stücke {
		if strings.HasSuffix(z.name, s.name) {
			return s.größe
		}
	}
	return z.n
}

func holen(s stück, ziel string, nr int, vorher int64) error {
	var alle int64
	for _, t := range stücke {
		alle += t.größe
	}
	hin := filepath.Join(ziel, s.ziel)
	if _, err := os.Stat(filepath.Join(hin, "source.properties")); err == nil {
		return nil // schon da
	}
	os.MkdirAll(filepath.Join(ziel, "laden"), 0o755)
	paket := filepath.Join(ziel, "laden", filepath.Base(s.datei))
	r, err := http.Get(google + s.datei)
	if err != nil {
		return err
	}
	defer r.Body.Close()
	if r.StatusCode != 200 {
		return fmt.Errorf("%s: Google antwortet mit %s", s.name, r.Status)
	}
	f, err := os.Create(paket)
	if err != nil {
		return err
	}
	h := sha1.New()
	z := &zähler{vorher: vorher, alle: alle, name: fmt.Sprintf("Schritt %d von %d, %s", nr, len(stücke), s.name)}
	_, err = io.Copy(io.MultiWriter(f, h, z), r.Body)
	f.Close()
	if err != nil {
		return err
	}
	if fmt.Sprintf("%x", h.Sum(nil)) != s.sha1 {
		os.Remove(paket)
		return fmt.Errorf("%s ist beschädigt angekommen", s.name)
	}
	zeile.Store(z.name + ": wird entpackt")
	halb := hin + ".neu" // erst nach dem Entpacken umbenennen, damit nichts Halbes liegen bleibt
	os.RemoveAll(halb)
	if err := entpacken(paket, halb, s.wurzel); err != nil {
		return err
	}
	if err := os.Rename(halb, hin); err != nil {
		return err
	}
	return os.Remove(paket)
}

func entpacken(paket, hin, wurzel string) error {
	a, err := zip.OpenReader(paket)
	if err != nil {
		return err
	}
	defer a.Close()
	for _, e := range a.File {
		if abbrechen.Load() {
			return fmt.Errorf("abgebrochen")
		}
		n, ok := strings.CutPrefix(e.Name, wurzel+"/")
		if !ok || n == "" || !filepath.IsLocal(n) {
			continue
		}
		p := filepath.Join(hin, filepath.FromSlash(n))
		if e.FileInfo().IsDir() {
			os.MkdirAll(p, 0o755)
			continue
		}
		os.MkdirAll(filepath.Dir(p), 0o755)
		q, err := e.Open()
		if err != nil {
			return err
		}
		f, err := os.Create(p)
		if err == nil {
			_, err = io.Copy(f, q)
			f.Close()
		}
		q.Close()
		if err != nil {
			return err
		}
	}
	return nil
}

func gerätAnlegen(ziel string) error {
	o := filepath.Join(ziel, "avd", "tv11.avd")
	if _, err := os.Stat(filepath.Join(o, "config.ini")); err == nil {
		return nil
	}
	if err := os.MkdirAll(o, 0o755); err != nil {
		return err
	}
	if err := os.WriteFile(filepath.Join(ziel, "avd", "tv11.ini"), []byte("avd.ini.encoding=UTF-8\r\npath="+o+"\r\ntarget=android-30\r\n"), 0o644); err != nil {
		return err
	}
	return os.WriteFile(filepath.Join(o, "config.ini"), []byte(avdConfig), 0o644)
}

// balken zeigt den Fortschritt, bis alles fertig ist. false: vom Nutzer abgebrochen.
func balken(fertig *atomic.Bool) bool {
	runtime.LockOSThread()
	cc := [2]uint32{8, 0x20}
	syscall.NewLazyDLL("comctl32.dll").NewProc("InitCommonControlsEx").Call(uintptr(unsafe.Pointer(&cc)))
	inst, _, _ := kern.NewProc("GetModuleHandleW").Call(0)
	dpi := ruf("GetDpiForSystem")
	d := func(n int) uintptr { return uintptr(n) * dpi / 96 }
	var text, b uintptr
	weiter := true
	k := struct {
		Size, Style                uint32
		Proc                       uintptr
		C, W                       int32
		Inst, Icon, Cursor, Hinten uintptr
		Menü, Name                 uintptr
		Klein                      uintptr
	}{Inst: inst, Cursor: ruf("LoadCursorW", 0, 32512), Hinten: 16, Name: w16("LAGZERO-TV-Einrichten")}
	k.Size = uint32(unsafe.Sizeof(k))
	k.Icon = ruf("LoadIconW", inst, w16("APP"))
	k.Proc = syscall.NewCallback(func(h, m, wp, lp uintptr) uintptr {
		switch m {
		case 0x113:
			if fertig.Load() {
				ruf("DestroyWindow", h)
				return 0
			}
			if s, _ := zeile.Load().(string); s != "" {
				ruf("SetWindowTextW", text, w16(s))
			}
			ruf("SendMessageW", b, 0x402, uintptr(stand.Load()), 0)
			return 0
		case 0x10:
			if frage("Einrichten abbrechen?\n\nBeim nächsten Start geht es mit den fertigen Teilen weiter.") {
				abbrechen.Store(true)
				weiter = false
				ruf("DestroyWindow", h)
			}
			return 0
		case 0x2:
			ruf("PostQuitMessage", 0)
			return 0
		}
		return ruf("DefWindowProcW", h, m, wp, lp)
	})
	ruf("RegisterClassExW", uintptr(unsafe.Pointer(&k)))
	x, y := (ruf("GetSystemMetrics", 0)-d(460))/2, (ruf("GetSystemMetrics", 1)-d(150))/2
	h := ruf("CreateWindowExW", 0, k.Name, w16("LAGZERO TV Fernseher wird eingerichtet"), 0x10CA0000, x, y, d(460), d(150), 0, 0, inst, 0)
	text = ruf("CreateWindowExW", 0, w16("STATIC"), w16("Verbinde mit Google …"), 0x50000000, d(20), d(20), d(410), d(22), h, 0, inst, 0)
	b = ruf("CreateWindowExW", 0, w16("msctls_progress32"), 0, 0x50000001, d(20), d(52), d(404), d(20), h, 0, inst, 0)
	schrift, _, _ := gdi.NewProc("CreateFontW").Call(uintptr(-int32(d(15))), 0, 0, 0, 400, 0, 0, 0, 0, 0, 0, 5, 0, w16("Segoe UI"))
	ruf("SendMessageW", text, 0x30, schrift, 1)
	ruf("SendMessageW", b, 0x406, 0, 1000)
	ruf("SetTimer", h, 1, 200, 0)
	var m [12]uintptr
	for int32(ruf("GetMessageW", uintptr(unsafe.Pointer(&m[0])), 0, 0, 0)) > 0 {
		ruf("TranslateMessage", uintptr(unsafe.Pointer(&m[0])))
		ruf("DispatchMessageW", uintptr(unsafe.Pointer(&m[0])))
	}
	return weiter
}
