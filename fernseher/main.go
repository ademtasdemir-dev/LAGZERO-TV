// LAGZERO TV Fernseher: startet den Android-TV-Emulator als Fernseher auf dem PC und holt LAGZERO TV nach vorne.
package main

import (
	"crypto/sha256"
	_ "embed"
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"strings"
	"syscall"
	"time"
	"unsafe"
)

//go:embed daten/lagzero-tv.apk
var app []byte

const paket = "de.lagzero.tv"

var (
	user             = syscall.NewLazyDLL("user32.dll")
	kern             = syscall.NewLazyDLL("kernel32.dll")
	avd              = "tv11"
	basis, protokoll string
)

func still(c *exec.Cmd) *exec.Cmd {
	c.SysProcAttr = &syscall.SysProcAttr{HideWindow: true, CreationFlags: 0x08000000}
	return c
}
func meldung(s string) {
	t, _ := syscall.UTF16PtrFromString(s)
	k, _ := syscall.UTF16PtrFromString("LAGZERO TV Fernseher")
	user.NewProc("MessageBoxW").Call(0, uintptr(unsafe.Pointer(t)), uintptr(unsafe.Pointer(k)), 0x40|0x10000)
}
func notiz(s string) {
	if f, err := os.OpenFile(protokoll, os.O_APPEND|os.O_CREATE|os.O_WRONLY, 0o644); err == nil {
		f.WriteString(time.Now().Format("2006-01-02 15:04:05 ") + s + "\r\n")
		f.Close()
	}
}

// adb mit Zeitgrenze, damit nichts hängen bleibt.
func adb(arg ...string) string {
	c := still(exec.Command(filepath.Join(basis, "platform-tools", "adb.exe"), arg...))
	t := time.AfterFunc(15*time.Second, func() {
		if c.Process != nil {
			c.Process.Kill()
		}
	})
	defer t.Stop()
	o, _ := c.Output()
	return strings.TrimSpace(string(o))
}

// gerät sucht genau unseren Fernseher, nicht irgendein Android-Gerät am PC.
func gerät() string {
	for _, z := range strings.Split(adb("devices"), "\n") {
		f := strings.Fields(z)
		if len(f) == 2 && strings.HasPrefix(f[0], "emulator-") && f[1] == "device" && strings.TrimSpace(strings.SplitN(adb("-s", f[0], "emu", "avd", "name"), "\n", 2)[0]) == avd {
			return f[0]
		}
	}
	return ""
}

func fenster() uintptr {
	var treffer uintptr
	text := user.NewProc("GetWindowTextW")
	sichtbar := user.NewProc("IsWindowVisible")
	cb := syscall.NewCallback(func(h, _ uintptr) uintptr {
		var b [200]uint16
		text.Call(h, uintptr(unsafe.Pointer(&b[0])), 200)
		if v, _, _ := sichtbar.Call(h); v != 0 && strings.HasPrefix(syscall.UTF16ToString(b[:]), "Android Emulator - "+avd+":") {
			treffer = h
			return 0
		}
		return 1
	})
	user.NewProc("EnumWindows").Call(cb, 0)
	return treffer
}
func nachVorne(h uintptr) {
	if m, _, _ := user.NewProc("IsIconic").Call(h); m != 0 {
		user.NewProc("ShowWindow").Call(h, 9)
	}
	user.NewProc("SetForegroundWindow").Call(h)
}

func appStart(g string) {
	if !strings.Contains(adb("-s", g, "shell", "pm path "+paket), "package:") {
		notiz("LAGZERO TV ist in diesem Fernseher nicht installiert")
		return
	}
	if !strings.Contains(adb("-s", g, "shell", "dumpsys activity activities | grep mResumedActivity"), paket) {
		adb("-s", g, "shell", "am start -n "+paket+"/.HomeActivity")
		notiz("LAGZERO TV geöffnet")
	}
}

func main() {
	runtime.LockOSThread()                                          // Fenster und Tastatur gehören zu einem Faden
	user.NewProc("SetProcessDpiAwarenessContext").Call(^uintptr(3)) // je Bildschirm richtig skaliert
	if a := os.Getenv("LAGZERO_AVD"); a != "" {
		avd = a
	}
	n, _ := syscall.UTF16PtrFromString("LAGZERO-TV-Fernseher-" + avd)
	if _, _, e := kern.NewProc("CreateMutexW").Call(0, 0, uintptr(unsafe.Pointer(n))); e == syscall.Errno(183) {
		if h := fenster(); h != 0 { // Fernbedienung läuft schon, nur nach vorne holen
			nachVorne(h)
		}
		return
	}
	ich, _ := os.Executable()
	for _, p := range []string{os.Getenv("LAGZERO_EMULATOR"), filepath.Dir(ich), filepath.Join(filepath.Dir(ich), "Emulator"), filepath.Join(os.Getenv("LOCALAPPDATA"), "LAGZERO TV Emulator"), `C:\Workspace\04_ANDROID_TV\Emulator`} {
		_, e1 := os.Stat(filepath.Join(p, "emulator", "emulator.exe"))
		if _, e2 := os.Stat(filepath.Join(p, "avd", "tv11.avd", "config.ini")); p != "" && e1 == nil && e2 == nil {
			basis = p
			break
		}
	}
	neu := os.Getenv("LAGZERO_ZIEL") // nur zum Testen: anderer Ordner
	if neu != "" {
		basis = ""
		if _, err := os.Stat(filepath.Join(neu, "avd", "tv11.avd", "config.ini")); err == nil {
			basis = neu
		}
	} else {
		neu = filepath.Join(os.Getenv("LOCALAPPDATA"), "LAGZERO TV Emulator")
	}
	if basis == "" {
		if !einrichten(neu) {
			return
		}
		basis = neu
	}
	protokoll = filepath.Join(basis, "fernseher-start.txt")
	os.Remove(protokoll)

	lief := fenster()
	if lief != 0 {
		nachVorne(lief)
		notiz("Fernseher läuft schon")
	} else if !starten() {
		return
	}
	go bereitmachen(lief != 0)
	fernbedienung()
}

// starten öffnet den Emulator und wartet, bis sein Fenster da ist.
func starten() bool {
	os.Setenv("ANDROID_HOME", basis)
	os.Setenv("ANDROID_SDK_ROOT", basis)
	if os.Getenv("ANDROID_AVD_HOME") == "" || avd == "tv11" {
		os.Setenv("ANDROID_AVD_HOME", filepath.Join(basis, "avd"))
	}
	aus, _ := os.Create(filepath.Join(basis, "fernseher-emulator.txt"))
	// VirtioTablet: echte Maus mit Zeiger und Rad statt nachgemachter Fingerberührung
	arg := []string{"-avd", avd, "-no-boot-anim", "-no-snapshot", "-no-metrics", "-gpu", "host", "-feature", "VirtioTablet"}
	arg = append(arg, strings.Fields(os.Getenv("LAGZERO_EXTRA"))...)
	c := still(exec.Command(filepath.Join(basis, "emulator", "emulator.exe"), arg...))
	c.Stdout, c.Stderr = aus, aus
	if err := c.Start(); err != nil {
		meldung("Der Fernseher ließ sich nicht starten.\n\n" + err.Error())
		return false
	}
	notiz("Fernseher wird gestartet")
	ende := make(chan struct{})
	go func() { c.Wait(); close(ende) }()
	for start := time.Now(); time.Since(start) < 2*time.Minute; time.Sleep(300 * time.Millisecond) {
		if h := fenster(); h != 0 {
			nachVorne(h)
			notiz("Fenster ist da")
			return true
		}
		select {
		case <-ende:
			b, _ := os.ReadFile(aus.Name())
			z := strings.TrimSpace(string(b))
			if len(z) > 500 {
				z = z[len(z)-500:]
			}
			meldung("Der Fernseher ist beim Start wieder ausgegangen.\n\nWarte kurz und versuch es noch einmal. Bleibt es dabei, schick diese Meldung in den Claude-Chat:\n\n" + z)
			return false
		default:
		}
	}
	meldung("Der Fernseher braucht zu lange zum Starten. Schließ ihn und versuch es noch einmal.")
	return false
}

// bereitmachen verbindet die Steuerung, stellt die deutsche Tastatur ein und öffnet LAGZERO TV.
func bereitmachen(lief bool) {
	go func() {
		for i := 0; i < 240; i++ {
			if s := findeSteuerung(avd); s != nil {
				leitung.Store(s)
				notiz("Steuerung verbunden")
				s.halten()
				leitung.Store(nil)
				return
			}
			time.Sleep(500 * time.Millisecond)
		}
		notiz("Steuerung nicht gefunden")
	}()
	for start := time.Now(); time.Since(start) < 4*time.Minute; time.Sleep(1500 * time.Millisecond) {
		g := gerät()
		if g == "" || adb("-s", g, "shell", "getprop sys.boot_completed") != "1" {
			continue
		}
		nummer.Store(g)
		notiz("Fernseher ist bereit")
		deutscheTastatur(g)
		appAktuell(g)
		if lief {
			adb("-s", g, "shell", "input keyevent 224") // aufwecken, falls er im Standby ist
		} else {
			time.Sleep(9 * time.Second) // LAGZERO TV startet normalerweise von selbst
		}
		appStart(g)
		return
	}
	notiz("Fernseher brauchte zu lange")
}

// appAktuell spielt LAGZERO TV ein, wenn im Fernseher eine andere Fassung steckt als in diesem Programm.
func appAktuell(g string) {
	hier := fmt.Sprintf("%x", sha256.Sum256(app))
	neu := !strings.Contains(adb("-s", g, "shell", "pm path "+paket), "package:")
	if !neu && strings.HasPrefix(adb("-s", g, "shell", "sha256sum $(pm path "+paket+" | cut -d: -f2)"), hier) {
		return
	}
	datei := filepath.Join(basis, "lagzero-tv.apk")
	if os.WriteFile(datei, app, 0o644) != nil {
		return
	}
	defer os.Remove(datei)
	if o := adb("-s", g, "install", "-r", "-g", datei); !strings.Contains(o, "Success") {
		notiz("LAGZERO TV nicht aktualisiert: " + o)
		return
	}
	notiz("LAGZERO TV eingespielt")
	// Nach dem Einspielen verbindet Android den Dienst für Home-Taste und Kanalliste nur neu, wenn er kurz aus war.
	const dienst = paket + "/.HomeKeyService"
	alt := adb("-s", g, "shell", "settings get secure enabled_accessibility_services")
	andere := []string{}
	for _, d := range strings.Split(alt, ":") {
		if d != "" && d != "null" && !strings.HasPrefix(d, paket+"/") {
			andere = append(andere, d)
		}
	}
	rest := strings.Join(andere, ":")
	if rest == "" {
		adb("-s", g, "shell", "settings delete secure enabled_accessibility_services")
	} else {
		adb("-s", g, "shell", "settings put secure enabled_accessibility_services "+rest)
	}
	time.Sleep(time.Second)
	adb("-s", g, "shell", "settings put secure enabled_accessibility_services "+strings.Join(append(andere, dienst), ":")+"; settings put secure accessibility_enabled 1")
}

// deutscheTastatur stellt beide Tastaturen des Fernsehers auf Deutsch (Android hat das Layout an Bord, zeigt es am Fernseher aber nirgends an).
func deutscheTastatur(g string) {
	const l = "com.android.inputdevices/com.android.inputdevices.InputDeviceReceiver/keyboard_layout_german"
	for _, t := range [][3]string{{"e9ac6dde47cf0ffa91b87f7b85e6f8de0933fc98", "1575", "1"}, {"485d69228e24f5e46da1598745890b214130dbc4", "1", "1"}} {
		adb("-s", g, "shell", "service call input 16 i32 1 s16 "+t[0]+" i32 "+t[1]+" i32 "+t[2]+" s16 "+l)
	}
	if strings.Contains(adb("-s", g, "shell", "dumpsys input | grep -A14 ': qwerty2'"), "HaveKeyboardLayoutOverlay: true") {
		notiz("Tastatur: Deutsch")
	} else {
		notiz("Tastatur: Layout nicht gesetzt")
	}
}
