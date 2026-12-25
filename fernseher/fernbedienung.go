package main

// Deutsche Fernbedienung neben dem Fernseher. Sie nimmt der Tastatur nie den Fokus weg.

import (
	"bytes"
	_ "embed"
	"fmt"
	"image"
	"image/png"
	"os"
	"path/filepath"
	"strings"
	"sync/atomic"
	"syscall"
	"time"
	"unsafe"

	"golang.org/x/image/draw"
)

//go:embed bild/normal.png
var pngNormal []byte

//go:embed bild/hell.png
var pngHell []byte

//go:embed bild/druck.png
var pngDruck []byte

//go:embed bild/tasten.txt
var tastenText string

const breite, höhe = 248, 740

var (
	gdi     = syscall.NewLazyDLL("gdi32.dll")
	leitung atomic.Pointer[steuerung]
	nummer  atomic.Value // Gerätenummer für adb
	tasten  []taste

	hier, tv      uintptr
	faktor        float64
	bilder        [3]*image.RGBA // normal, hell, gedrückt
	über, unten   = -1, -1
	platz         rechteck
	verschoben    bool
	dx, dy        int32
	zieht         bool
	zugX, zugY    int32
	sichtbarJetzt bool
)

type taste struct {
	name       string
	x, y, b, h int
}
type rechteck struct{ L, O, R, U int32 }
type punkt struct{ X, Y int32 }

func ruf(name string, a ...uintptr) uintptr { r, _, _ := user.NewProc(name).Call(a...); return r }
func rahmen(h uintptr) (r rechteck) {
	// ohne den unsichtbaren Rand, den Windows mitzählt
	if e, _, _ := syscall.NewLazyDLL("dwmapi.dll").NewProc("DwmGetWindowAttribute").Call(h, 9, uintptr(unsafe.Pointer(&r)), 16); e != 0 {
		ruf("GetWindowRect", h, uintptr(unsafe.Pointer(&r)))
	}
	return
}

// Tastencodes des Fernsehers (Linux evdev)
var codes = map[string]int{"an": 116, "stumm": 113, "hoch": 103, "runter": 108, "links": 105, "rechts": 106, "ok": 28, "zurueck": 158, "menu": 139,
	"laut": 115, "leise": 114, "pp": 164, "weg": 14, "eingabe": 28,
	"z1": 2, "z2": 3, "z3": 4, "z4": 5, "z5": 6, "z6": 7, "z7": 8, "z8": 9, "z9": 10, "z0": 11}

func drücken(n string, runter bool) {
	if c := codes[n]; c != 0 {
		if s := leitung.Load(); s != nil {
			s.taste(c, runter)
		}
		return
	}
	if runter {
		return
	}
	g, _ := nummer.Load().(string)
	sh := func(b string) { go adb("-s", g, "shell", b) }
	switch n {
	case "kplus":
		go kanal(g, 166, 103)
	case "kminus":
		go kanal(g, 167, 108)
	case "rw":
		sh("input keyevent 89")
	case "ff":
		sh("input keyevent 90")
	case "klein":
		ruf("ShowWindow", tv, 6)
	case "zu":
		if s := leitung.Load(); s != nil && g != "" {
			go adb("-s", g, "emu", "kill")
		} else {
			ruf("PostMessageW", tv, 0x10, 0, 0)
		}
	case "einst":
		sh("am start -a android.settings.SETTINGS")
	case "app", "home":
		sh("am start -f 0x14000000 -n " + paket + "/.HomeActivity --ez intro false")
	case "tube":
		sh("monkey -p org.smarttube.stable -c android.intent.category.LEANBACK_LAUNCHER 1")
	case "kodi":
		sh("monkey -p org.xbmc.kodi -c android.intent.category.LEANBACK_LAUNCHER 1")
	case "foto":
		go foto(g)
	case "mehr":
		if s := leitung.Load(); s != nil {
			go s.ruf("android.emulation.control.UiController/showExtendedControls", nil)
		}
	}
}

// kanal: Die Tastatur des Emulators hat keine Kanaltasten. In LAGZERO TV geht es über adb.
// Läuft ein Sender in SmartTube oder Kodi, schaltet dort Pfeil hoch oder runter um.
func kanal(g string, android, pfeil int) {
	if strings.Contains(adb("-s", g, "shell", "dumpsys window | grep mCurrentFocus"), paket) {
		adb("-s", g, "shell", fmt.Sprint("input keyevent ", android))
	} else if s := leitung.Load(); s != nil {
		s.taste(pfeil, true)
		s.taste(pfeil, false)
	}
}

func foto(g string) {
	o := filepath.Join(os.Getenv("USERPROFILE"), "Pictures", "LAGZERO TV")
	os.MkdirAll(o, 0o755)
	z := filepath.Join(o, "Fernseher "+time.Now().Format("2006-01-02 15-04-05")+".png")
	adb("-s", g, "emu", "screenrecord", "screenshot", z)
	for i := 0; i < 20; i++ {
		if f, err := os.Stat(z); err == nil && f.Size() > 0 {
			notiz("Bild gespeichert: " + z)
			still2 := syscall.NewLazyDLL("shell32.dll").NewProc("ShellExecuteW")
			t, _ := syscall.UTF16PtrFromString(z)
			still2.Call(0, 0, uintptr(unsafe.Pointer(t)), 0, 0, 1)
			return
		}
		time.Sleep(200 * time.Millisecond)
	}
	meldung("Das Bild ließ sich nicht speichern.")
}

func trifft(lp uintptr) int {
	x, y := int(float64(int16(lp))/faktor), int(float64(int16(lp>>16))/faktor)
	for i, t := range tasten {
		if x >= t.x && x < t.x+t.b && y >= t.y && y < t.y+t.h {
			return i
		}
	}
	return -1
}

func laden() {
	for _, z := range strings.Split(strings.TrimSpace(tastenText), "\n") {
		var t taste
		fmt.Sscan(z, &t.name, &t.x, &t.y, &t.b, &t.h)
		tasten = append(tasten, t)
	}
}

// skalieren rechnet die Bilder auf die gewünschte Höhe um.
func skalieren(f float64) {
	faktor = f
	for i, b := range [][]byte{pngNormal, pngHell, pngDruck} {
		q, _ := png.Decode(bytes.NewReader(b))
		z := image.NewRGBA(image.Rect(0, 0, int(breite*f), int(höhe*f)))
		draw.CatmullRom.Scale(z, z.Bounds(), q, q.Bounds(), draw.Src, nil)
		bilder[i] = z
	}
}

func malen() {
	b := bilder[0].Bounds()
	w, h := b.Dx(), b.Dy()
	type kopf struct {
		Size          uint32
		W, H          int32
		Planes, Bits  uint16
		Comp, Img     uint32
		Xp, Yp        int32
		Used, Wichtig uint32
	}
	k := kopf{Size: 40, W: int32(w), H: -int32(h), Planes: 1, Bits: 32}
	var speicher unsafe.Pointer
	dc, _, _ := gdi.NewProc("CreateCompatibleDC").Call(0)
	bm, _, _ := gdi.NewProc("CreateDIBSection").Call(dc, uintptr(unsafe.Pointer(&k)), 0, uintptr(unsafe.Pointer(&speicher)), 0, 0)
	if bm == 0 {
		return
	}
	alt, _, _ := gdi.NewProc("SelectObject").Call(dc, bm)
	ziel := unsafe.Slice((*byte)(speicher), w*h*4)
	kopie := func(q *image.RGBA, r image.Rectangle) {
		r = r.Intersect(b)
		for y := r.Min.Y; y < r.Max.Y; y++ {
			for x := r.Min.X; x < r.Max.X; x++ {
				o := y*w*4 + x*4
				ziel[o], ziel[o+1], ziel[o+2], ziel[o+3] = q.Pix[o+2], q.Pix[o+1], q.Pix[o], q.Pix[o+3]
			}
		}
	}
	kopie(bilder[0], b)
	fl := func(i int) image.Rectangle {
		t := tasten[i]
		return image.Rect(int(float64(t.x)*faktor), int(float64(t.y)*faktor), int(float64(t.x+t.b)*faktor)+1, int(float64(t.y+t.h)*faktor)+1)
	}
	if unten >= 0 {
		kopie(bilder[2], fl(unten))
	} else if über >= 0 {
		kopie(bilder[1], fl(über))
	}
	größe, null, misch := punkt{int32(w), int32(h)}, punkt{}, uint32(0x01FF0000)
	ruf("UpdateLayeredWindow", hier, 0, 0, uintptr(unsafe.Pointer(&größe)), dc, uintptr(unsafe.Pointer(&null)), 0, uintptr(unsafe.Pointer(&misch)), 2)
	gdi.NewProc("SelectObject").Call(dc, alt)
	gdi.NewProc("DeleteObject").Call(bm)
	gdi.NewProc("DeleteDC").Call(dc)
}

// andocken hält die Fernbedienung neben dem Fernseher und beendet das Programm mit ihm.
func andocken() {
	if ruf("IsWindow", tv) == 0 {
		if tv = fenster(); tv == 0 {
			if s := leitung.Load(); s == nil || !lebt(s.pid) {
				ruf("DestroyWindow", hier)
			}
			return
		}
	}
	googleLeisteWeg()
	zeigen := ruf("IsWindowVisible", tv) != 0 && ruf("IsIconic", tv) == 0
	if !zeigen {
		if sichtbarJetzt {
			ruf("ShowWindow", hier, 0)
			sichtbarJetzt = false
		}
		return
	}
	r := rahmen(tv)
	var mi struct {
		Size       uint32
		Ganz, Frei rechteck
		F          uint32
	}
	mi.Size = 40
	ruf("GetMonitorInfoW", ruf("MonitorFromWindow", tv, 2), uintptr(unsafe.Pointer(&mi)))
	dpi := float64(ruf("GetDpiForWindow", tv)) / 96
	if dpi == 0 {
		dpi = 1
	}
	f := float64(r.U-r.O) / höhe
	if m := float64(mi.Frei.U-mi.Frei.O-16) / höhe; f < .95*dpi {
		f = min(.95*dpi, m)
	} else {
		f = min(f, 1.25*dpi, m)
	}
	f = float64(int(f*50)) / 50
	if f != faktor && !zieht {
		skalieren(f)
		malen()
	}
	b, h := int32(breite*faktor), int32(höhe*faktor)
	if !zieht {
		x, y := r.R+8, r.O
		if verschoben {
			x, y = r.L+dx, r.O+dy
		} else if x+b > mi.Frei.R {
			if r.L-b-8 >= mi.Frei.L {
				x = r.L - b - 8
			} else {
				x = mi.Frei.R - b - 8
			}
		}
		y = max(mi.Frei.O, min(y, mi.Frei.U-h))
		n := rechteck{x, y, x + b, y + h}
		if n != platz || !sichtbarJetzt {
			platz = n
			ruf("SetWindowPos", hier, 0, uintptr(x), uintptr(y), 0, 0, 0x1|0x4|0x10|0x40)
			sichtbarJetzt = true
			nachOben()
		}
	}
}

// nachOben legt die Fernbedienung über andere Fenster, wenn der Fernseher vorne ist.
func nachOben() {
	if ruf("GetForegroundWindow") == tv {
		ruf("SetWindowPos", hier, 0, 0, 0, 0, 0, 0x1|0x2|0x10)
	}
}

// googleLeisteWeg blendet die englische Knopfleiste am Emulator aus, die Fernbedienung ersetzt sie.
func googleLeisteWeg() {
	var meins uint32
	ruf("GetWindowThreadProcessId", tv, uintptr(unsafe.Pointer(&meins)))
	leisteZiel = meins
	ruf("EnumWindows", leisteCb, 0)
}

var leisteZiel uint32
var leisteCb = syscall.NewCallback(func(h, _ uintptr) uintptr {
	var p uint32
	ruf("GetWindowThreadProcessId", h, uintptr(unsafe.Pointer(&p)))
	if p == leisteZiel && h != tv && ruf("IsWindowVisible", h) != 0 {
		var b [100]uint16
		ruf("GetWindowTextW", h, uintptr(unsafe.Pointer(&b[0])), 100)
		r := rahmen(h)
		if t := syscall.UTF16ToString(b[:]); t == "Emulator" && r.R-r.L < 160 && r.U-r.O > 3*(r.R-r.L) {
			ruf("ShowWindow", h, 0)
		}
	}
	return 1
})

func ablauf(h, m, wp, lp uintptr) uintptr {
	switch m {
	case 0x21: // WM_MOUSEACTIVATE
		return 3
	case 0x113:
		andocken()
		tastenPrüfen()
	case 0x200:
		if zieht {
			var p punkt
			ruf("GetCursorPos", uintptr(unsafe.Pointer(&p)))
			platz.L, platz.O = p.X-zugX, p.Y-zugY
			ruf("SetWindowPos", hier, 0, uintptr(platz.L), uintptr(platz.O), 0, 0, 0x1|0x4|0x10)
			return 0
		}
		if i := trifft(lp); i != über {
			über = i
			malen()
			t := struct {
				S, F uint32
				H    uintptr
				Z    uint32
			}{24, 2, hier, 0}
			ruf("TrackMouseEvent", uintptr(unsafe.Pointer(&t)))
		}
	case 0x2A3:
		über = -1
		malen()
	case 0x201, 0x203:
		ruf("SetCapture", hier)
		if unten = trifft(lp); unten >= 0 {
			drücken(tasten[unten].name, true)
			malen()
		} else {
			zieht, zugX, zugY = true, int32(int16(lp)), int32(int16(lp>>16))
		}
	case 0x202, 0x215:
		if zieht {
			zieht, verschoben = false, true
			r := rahmen(tv)
			dx, dy = platz.L-r.L, platz.O-r.O
		}
		if unten >= 0 {
			n := tasten[unten].name
			if m == 0x215 || codes[n] != 0 || trifft(lp) == unten { // Befehle nur, wenn auch auf dem Knopf losgelassen wurde
				if m == 0x202 || codes[n] != 0 {
					drücken(n, false)
				}
			}
			unten = -1
			malen()
		}
		if m == 0x202 {
			ruf("ReleaseCapture")
		}
	case 0x2:
		ruf("PostQuitMessage", 0)
	default:
		return ruf("DefWindowProcW", h, m, wp, lp)
	}
	return 0
}

func fernbedienung() {
	tv = fenster()
	laden()
	name, _ := syscall.UTF16PtrFromString("LAGZERO-TV-Fernbedienung")
	titel, _ := syscall.UTF16PtrFromString("LAGZERO TV Fernbedienung")
	inst, _, _ := kern.NewProc("GetModuleHandleW").Call(0)
	k := struct {
		Size, Style                uint32
		Proc                       uintptr
		C, W                       int32
		Inst, Icon, Cursor, Hinten uintptr
		Menü, Name                 *uint16
		Klein                      uintptr
	}{Style: 0, Proc: syscall.NewCallback(ablauf), Inst: inst, Cursor: ruf("LoadCursorW", 0, 32649), Name: name}
	k.Size = uint32(unsafe.Sizeof(k))
	ruf("RegisterClassExW", uintptr(unsafe.Pointer(&k)))
	hier = ruf("CreateWindowExW", 0x80000|0x8000000|0x80, uintptr(unsafe.Pointer(name)), uintptr(unsafe.Pointer(titel)), 0x80000000, 0, 0, 10, 10, 0, 0, inst, 0)
	andocken()
	ruf("SetTimer", hier, 1, 60, 0)
	hakenAn()
	notiz("Fernbedienung ist da")
	var m [12]uintptr
	for int32(ruf("GetMessageW", uintptr(unsafe.Pointer(&m[0])), 0, 0, 0)) > 0 {
		ruf("TranslateMessage", uintptr(unsafe.Pointer(&m[0])))
		ruf("DispatchMessageW", uintptr(unsafe.Pointer(&m[0])))
	}
	allesLoslassen()
	hakenAus()
	notiz("Fernseher aus")
}
