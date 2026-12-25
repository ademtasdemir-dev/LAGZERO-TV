package main

// Direkte Leitung zum Emulator (seine gRPC-Steuerung): echte Tastencodes statt übersetzter Zeichen.

import (
	"bytes"
	"context"
	"crypto/tls"
	"encoding/binary"
	"fmt"
	"io"
	"net"
	"net/http"
	"os"
	"path/filepath"
	"regexp"
	"strings"
	"time"
	"unsafe"

	"golang.org/x/net/http2"
)

type steuerung struct {
	port, schlüssel, pid string
	aus                  chan []byte
}

// findeSteuerung liest, wo der laufende Fernseher seine Steuerung anbietet.
func findeSteuerung(name string) (s *steuerung) {
	fs, _ := filepath.Glob(filepath.Join(os.Getenv("LOCALAPPDATA"), "Temp", "avd", "running", "pid_*.ini"))
	for _, f := range fs {
		b, _ := os.ReadFile(f)
		g := func(k string) string {
			if m := regexp.MustCompile(`(?m)^` + k + `=(.*?)\r?$`).FindSubmatch(b); m != nil {
				return string(m[1])
			}
			return ""
		}
		p := strings.TrimSuffix(strings.TrimPrefix(filepath.Base(f), "pid_"), ".ini")
		if g(`avd\.id`) == name && g(`grpc\.port`) != "" && lebt(p) {
			s = &steuerung{port: g(`grpc\.port`), schlüssel: g(`grpc\.token`), pid: p, aus: make(chan []byte, 256)}
		}
	}
	return
}
func lebt(pid string) bool {
	var n uint32
	fmt.Sscan(pid, &n)
	h, _, _ := kern.NewProc("OpenProcess").Call(0x1000, 0, uintptr(n))
	if h == 0 {
		return false
	}
	defer kern.NewProc("CloseHandle").Call(h)
	var code uint32
	kern.NewProc("GetExitCodeProcess").Call(h, uintptr(unsafe.Pointer(&code)))
	return code == 259
}

func zahl(b []byte, feld byte, v int) []byte {
	if v == 0 {
		return b
	}
	b = append(b, feld<<3)
	return binary.AppendUvarint(b, uint64(int64(v)))
}
func paketRahmen(feld byte, m []byte) []byte {
	m = append([]byte{feld<<3 | 2, byte(len(m))}, m...)
	r := make([]byte, 5, 5+len(m))
	binary.BigEndian.PutUint32(r[1:], uint32(len(m)))
	return append(r, m...)
}

// taste schickt einen Linux-Tastencode (evdev), gedrückt oder losgelassen.
func (s *steuerung) taste(code int, runter bool) {
	m := []byte{1 << 3, 1}
	if !runter {
		m = zahl(m, 2, 1)
	}
	s.schick(paketRahmen(1, zahl(m, 3, code)))
}
func (s *steuerung) maus(x, y, knopf int) {
	s.schick(paketRahmen(3, zahl(zahl(zahl(nil, 1, x), 2, y), 3, knopf)))
}
func (s *steuerung) rad(dy int) { s.schick(paketRahmen(6, zahl(nil, 2, dy))) }
func (s *steuerung) schick(b []byte) {
	select {
	case s.aus <- b:
	default: // Leitung hängt: lieber eine Taste verlieren als Windows bremsen
	}
}

func (s *steuerung) anfrage(weg string, inhalt io.Reader) *http.Request {
	q, _ := http.NewRequest("POST", "http://127.0.0.1:"+s.port+"/"+weg, inhalt)
	q.Header.Set("Content-Type", "application/grpc")
	q.Header.Set("TE", "trailers")
	if s.schlüssel != "" {
		q.Header.Set("Authorization", "Bearer "+s.schlüssel)
	}
	return q
}
func (s *steuerung) kunde() http.Client {
	return http.Client{Transport: &http2.Transport{AllowHTTP: true, DialTLSContext: func(_ context.Context, n, a string, _ *tls.Config) (net.Conn, error) {
		return net.DialTimeout(n, a, 3*time.Second)
	}}}
}

// ruf schickt einen einzelnen Befehl.
func (s *steuerung) ruf(weg string, m []byte) {
	r := make([]byte, 5)
	binary.BigEndian.PutUint32(r[1:], uint32(len(m)))
	k := s.kunde()
	if x, err := k.Do(s.anfrage(weg, bytes.NewReader(append(r, m...)))); err != nil {
		notiz(weg + ": " + err.Error())
	} else {
		io.Copy(io.Discard, x.Body)
		x.Body.Close()
		if g := x.Header.Get("Grpc-Status") + x.Trailer.Get("Grpc-Status"); g != "0" {
			notiz(weg + ": " + g + " " + x.Header.Get("Grpc-Message") + x.Trailer.Get("Grpc-Message"))
		}
	}
}

// halten hält die Leitung offen und baut sie nach einem Abbruch neu auf.
func (s *steuerung) halten() {
	k := s.kunde()
	for lebt(s.pid) {
		r, w := io.Pipe()
		q := s.anfrage("android.emulation.control.EmulatorController/streamInputEvent", r)
		zu := make(chan struct{})
		go func() {
			x, err := k.Do(q)
			if err != nil {
				notiz("Steuerung: " + err.Error())
			} else {
				io.Copy(io.Discard, x.Body)
				x.Body.Close()
				notiz("Steuerung beendet: " + x.Header.Get("Grpc-Status") + x.Trailer.Get("Grpc-Status") + " " + x.Header.Get("Grpc-Message") + x.Trailer.Get("Grpc-Message"))
			}
			r.Close()
			close(zu)
		}()
	schleife:
		for {
			select {
			case b := <-s.aus:
				if _, err := w.Write(b); err != nil {
					break schleife
				}
			case <-zu:
				break schleife
			}
		}
		w.Close()
		time.Sleep(time.Second)
	}
}
