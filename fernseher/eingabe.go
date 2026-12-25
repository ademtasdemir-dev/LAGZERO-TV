package main

// Tastatur und Maus des PCs direkt an den Fernseher.
// Gilt nur, solange das Fernsehfenster vorne ist. Es wird nichts gespeichert oder mitgeschrieben.

import (
	"syscall"
	"unsafe"
)

var (
	hakenT, hakenM uintptr
	gehalten       = map[int]bool{}
	vornVorher     uintptr
)

// Tasten mit Vorsatz E0 haben eigene Linux-Codes, alle anderen sind gleich dem Scancode.
var vorsatz = map[uint32]int{0x1C: 28, 0x1D: 97, 0x35: 98, 0x38: 100, 0x47: 102, 0x48: 103, 0x49: 104, 0x4B: 105, 0x4D: 106, 0x4F: 107, 0x50: 108, 0x51: 109, 0x52: 110, 0x53: 111}

func evdev(vk, scan uint32, erweitert bool) int {
	switch {
	case vk == 0x1B:
		return 158 // Esc ist überall „Zurück“
	case vk == 0x24 && erweitert:
		return 102
	case vk >= 0x60 && vk <= 0x69: // Ziffernblock wie die Zahlen auf der Fernbedienung
		return []int{11, 2, 3, 4, 5, 6, 7, 8, 9, 10}[vk-0x60]
	case vk == 0x6E:
		return 51
	case erweitert:
		return vorsatz[scan]
	case vk >= 0x21 && vk <= 0x2E: // Ziffernblock ohne Num: Pfeile, Pos1, Bild auf und ab
		return vorsatz[scan]
	case scan >= 1 && scan <= 0x58:
		return int(scan)
	}
	return 0
}

// frei sagt, welche Tasten Windows behalten soll: Windows-Taste, Alt (Alt+Tab, Alt+F4), Druck, Lautstärke des PCs, Taskmanager.
func frei(vk uint32) bool {
	unten := func(v uintptr) bool { return ruf("GetAsyncKeyState", v)&0x8000 != 0 }
	return vk == 0x5B || vk == 0x5C || vk == 0xA4 || vk == 0x2C || (vk >= 0xA6 && vk <= 0xB7) || unten(0x5B) || unten(0x5C) || (unten(0xA4) && !unten(0xA5)) || (vk == 0x1B && gehalten[29])
}

func hakenAn() {
	hakenT = ruf("SetWindowsHookExW", 13, syscall.NewCallback(tastatur), 0, 0)
	hakenM = ruf("SetWindowsHookExW", 14, syscall.NewCallback(mausrad), 0, 0)
	if hakenT == 0 {
		notiz("Tastatur ließ sich nicht verbinden")
	}
}
func hakenAus() {
	ruf("UnhookWindowsHookEx", hakenT)
	ruf("UnhookWindowsHookEx", hakenM)
}

type tastenInfo struct{ VK, Scan, Flags, Zeit uint32 }

func tastatur(n, wp uintptr, k *tastenInfo) uintptr {
	s := leitung.Load()
	if int32(n) == 0 && s != nil && ruf("GetForegroundWindow") == tv {
		runter := k.Flags&0x80 == 0
		if k.VK == 0xE7 { // eingefügter Text aus anderen Programmen, zum Beispiel Diktat
			if runter {
				zeichen(s, uint16(k.Scan))
			}
			return 1
		}
		if k.Scan&0x200 != 0 { // von Windows erfundenes Strg bei AltGr
			return 1
		}
		if c := evdev(k.VK, k.Scan&0xFF, k.Flags&1 != 0); c != 0 {
			if !runter && gehalten[c] {
				delete(gehalten, c)
				s.taste(c, false)
				return 1
			}
			if runter && gehalten[c] {
				return 1 // der Fernseher wiederholt gehaltene Tasten selbst
			}
			if runter && !frei(k.VK) {
				gehalten[c] = true
				s.taste(c, true)
				return 1
			}
		}
	}
	return ruf("CallNextHookEx", 0, n, wp, uintptr(unsafe.Pointer(k)))
}

func zeichen(s *steuerung, z uint16) {
	if z == '\r' || z == '\n' {
		s.taste(28, true)
		s.taste(28, false)
		return
	}
	v := int16(ruf("VkKeyScanW", uintptr(z)))
	if v == -1 {
		return
	}
	c := evdev(uint32(v&0xFF), uint32(ruf("MapVirtualKeyW", uintptr(v&0xFF), 0)), false)
	um, alt := v&0x100 != 0, v&0x600 == 0x600
	halt := func(an bool) {
		if um {
			s.taste(42, an)
		}
		if alt {
			s.taste(100, an)
		}
	}
	halt(true)
	s.taste(c, true)
	s.taste(c, false)
	halt(false)
}

type mausInfo struct {
	X, Y  int32
	Daten uint32
	Rest  [3]uint32
}

func aufBild(p uintptr) bool { return ruf("GetAncestor", p, 2) == tv }

// mausrad: ein Raster ist ein Schritt (der Emulator selbst macht acht daraus), die rechte Taste ist „Zurück“.
func mausrad(n, wp uintptr, m *mausInfo) uintptr {
	s := leitung.Load()
	if int32(n) == 0 && s != nil && (wp == 0x20A || wp == 0x204 || wp == 0x205) && aufBild(ruf("WindowFromPoint", uintptr(uint32(m.X))|uintptr(uint32(m.Y))<<32)) {
		switch wp {
		case 0x20A:
			s.rad(int(int16(m.Daten >> 16)))
		case 0x204:
			s.taste(158, true)
		case 0x205:
			s.taste(158, false)
		}
		return 1
	}
	return ruf("CallNextHookEx", 0, n, wp, uintptr(unsafe.Pointer(m)))
}

// tastenPrüfen lässt alles los, wenn man vom Fernseher weg wechselt, damit nichts hängen bleibt.
func tastenPrüfen() {
	v := ruf("GetForegroundWindow")
	if v != vornVorher {
		if vornVorher == tv {
			allesLoslassen()
		}
		vornVorher = v
		nachOben()
	}
}
func allesLoslassen() {
	if s := leitung.Load(); s != nil {
		for c := range gehalten {
			s.taste(c, false)
		}
	}
	clear(gehalten)
}
