// LAGZERO TV Fernseher: startet den Android-TV-Emulator als Fernseher auf dem PC und holt LAGZERO TV nach vorne.
package main

import (
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"syscall"
	"time"
	"unsafe"
)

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
	n, _ := syscall.UTF16PtrFromString("LAGZERO-TV-Fernseher")
	if _, _, e := kern.NewProc("CreateMutexW").Call(0, 0, uintptr(unsafe.Pointer(n))); e == syscall.Errno(183) {
		return // startet gerade schon
	}
	if a := os.Getenv("LAGZERO_AVD"); a != "" {
		avd = a
	}
	ich, _ := os.Executable()
	for _, p := range []string{os.Getenv("LAGZERO_EMULATOR"), filepath.Dir(ich), filepath.Join(filepath.Dir(ich), "Emulator"), `C:\Workspace\04_ANDROID_TV\Emulator`} {
		if _, err := os.Stat(filepath.Join(p, "emulator", "emulator.exe")); p != "" && err == nil {
			basis = p
			break
		}
	}
	if basis == "" {
		meldung("Der Ordner mit dem Test-Fernseher fehlt.\n\nEr gehört nach:\nC:\\Workspace\\04_ANDROID_TV\\Emulator")
		return
	}
	protokoll = filepath.Join(basis, "fernseher-start.txt")
	os.Remove(protokoll)

	if h := fenster(); h != 0 {
		nachVorne(h)
		notiz("Fernseher läuft schon")
		if g := gerät(); g != "" && adb("-s", g, "shell", "getprop sys.boot_completed") == "1" {
			adb("-s", g, "shell", "input keyevent 224") // aufwecken, falls er im Standby ist
			appStart(g)
		}
		return
	}

	os.Setenv("ANDROID_HOME", basis)
	os.Setenv("ANDROID_SDK_ROOT", basis)
	if os.Getenv("ANDROID_AVD_HOME") == "" || avd == "tv11" {
		os.Setenv("ANDROID_AVD_HOME", filepath.Join(basis, "avd"))
	}
	aus, _ := os.Create(filepath.Join(basis, "fernseher-emulator.txt"))
	c := still(exec.Command(filepath.Join(basis, "emulator", "emulator.exe"), "-avd", avd, "-no-boot-anim", "-no-snapshot", "-no-metrics", "-gpu", "host"))
	c.Stdout, c.Stderr = aus, aus
	if err := c.Start(); err != nil {
		meldung("Der Fernseher ließ sich nicht starten.\n\n" + err.Error())
		return
	}
	notiz("Fernseher wird gestartet")
	ende := make(chan struct{})
	go func() { c.Wait(); close(ende) }()
	vorn := false
	for start := time.Now(); time.Since(start) < 4*time.Minute; {
		select {
		case <-ende:
			if vorn {
				return // selbst wieder geschlossen
			}
			b, _ := os.ReadFile(aus.Name())
			z := strings.TrimSpace(string(b))
			if len(z) > 500 {
				z = z[len(z)-500:]
			}
			meldung("Der Fernseher ist beim Start wieder ausgegangen.\n\nWarte kurz und versuch es noch einmal. Bleibt es dabei, schick diese Meldung in den Claude-Chat:\n\n" + z)
			return
		case <-time.After(1500 * time.Millisecond):
		}
		if !vorn {
			if h := fenster(); h != 0 {
				vorn = true
				nachVorne(h)
				notiz("Fenster ist da")
			}
		}
		if g := gerät(); g != "" && adb("-s", g, "shell", "getprop sys.boot_completed") == "1" {
			notiz("Fernseher ist bereit")
			time.Sleep(9 * time.Second) // LAGZERO TV startet normalerweise von selbst
			appStart(g)
			return
		}
	}
	notiz("Fernseher brauchte zu lange")
}
