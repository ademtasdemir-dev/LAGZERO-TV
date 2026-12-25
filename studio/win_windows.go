package main

import (
	"os"
	"os/exec"
	"path/filepath"
	"syscall"
	"unsafe"
)

func versteckt(c *exec.Cmd) { c.SysProcAttr = &syscall.SysProcAttr{HideWindow: true, CreationFlags: 0x08000000} }

func öffne(u string) {
	for _, p := range []string{
		filepath.Join(os.Getenv("ProgramFiles"), `Google\Chrome\Application\chrome.exe`), filepath.Join(os.Getenv("ProgramFiles(x86)"), `Google\Chrome\Application\chrome.exe`), filepath.Join(os.Getenv("LocalAppData"), `Google\Chrome\Application\chrome.exe`),
		filepath.Join(os.Getenv("ProgramFiles(x86)"), `Microsoft\Edge\Application\msedge.exe`), filepath.Join(os.Getenv("ProgramFiles"), `Microsoft\Edge\Application\msedge.exe`)} {
		if _, err := os.Stat(p); err == nil {
			if exec.Command(p, "--app="+u, "--window-size=1180,820").Start() == nil {
				return
			}
		}
	}
	c := exec.Command("rundll32", "url.dll,FileProtocolHandler", u)
	versteckt(c)
	c.Start()
}

// sticks liefert nur Wechseldatenträger, nie feste Platten.
func sticks() []map[string]string {
	k := syscall.NewLazyDLL("kernel32.dll")
	art, name, frei := k.NewProc("GetDriveTypeW"), k.NewProc("GetVolumeInformationW"), k.NewProc("GetDiskFreeSpaceExW")
	l := []map[string]string{}
	for b := 'D'; b <= 'Z'; b++ {
		p := string(b) + `:\`
		w, _ := syscall.UTF16PtrFromString(p)
		if t, _, _ := art.Call(uintptr(unsafe.Pointer(w))); t != 2 {
			continue
		}
		var n [260]uint16
		if r, _, _ := name.Call(uintptr(unsafe.Pointer(w)), uintptr(unsafe.Pointer(&n[0])), 260, 0, 0, 0, 0, 0); r == 0 {
			continue
		}
		var f, g, x uint64
		frei.Call(uintptr(unsafe.Pointer(w)), uintptr(unsafe.Pointer(&f)), uintptr(unsafe.Pointer(&g)), uintptr(unsafe.Pointer(&x)))
		s := syscall.UTF16ToString(n[:])
		if s == "" {
			s = "USB-Stick"
		}
		l = append(l, map[string]string{"id": p, "name": s, "info": p + " · " + gb(g) + " GB, davon " + gb(f) + " GB frei"})
	}
	return l
}
