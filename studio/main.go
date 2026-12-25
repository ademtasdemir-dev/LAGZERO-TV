// LAGZERO TV Studio – führt Schritt für Schritt durch alles, was am Android-Fernseher zu tun ist.
package main

import (
	"archive/zip"
	"bytes"
	"context"
	"crypto/rand"
	"embed"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net"
	"net/http"
	"os"
	"os/exec"
	"path/filepath"
	"regexp"
	"runtime"
	"sort"
	"strings"
	"sync"
	"time"
)

//go:embed web/*
var web embed.FS

//go:embed lagzero-tv.apk
var apk []byte

const (
	version = "1.6.0"
	paket   = "de.lagzero.tv"
	dienst  = paket + "/" + paket + ".HomeKeyService"
)

var (
	token   string
	gerät   string // Seriennummer bzw. IP:Port des gewählten Fernsehers
	mu      sync.Mutex
	letzter = time.Now()
)

func ordner() string {
	d, err := os.UserConfigDir()
	if err != nil {
		d = os.TempDir()
	}
	d = filepath.Join(d, "LAGZERO TV Studio")
	os.MkdirAll(d, 0o755)
	return d
}

func neben() string {
	e, err := os.Executable()
	if err != nil {
		return "."
	}
	return filepath.Dir(e)
}

// ---------- ADB ----------

func adbName() string {
	if runtime.GOOS == "windows" {
		return "adb.exe"
	}
	return "adb"
}

func adbPfad() string {
	if p := os.Getenv("LAGZERO_ADB"); p != "" {
		return p
	}
	for _, p := range []string{filepath.Join(neben(), "platform-tools", adbName()), filepath.Join(ordner(), "platform-tools", adbName())} {
		if s, err := os.Stat(p); err == nil && !s.IsDir() {
			return p
		}
	}
	if p, err := exec.LookPath(adbName()); err == nil {
		return p
	}
	return ""
}

// Das Android-Werkzeug kommt immer direkt von Google.
func adbHolen() error {
	osn := map[string]string{"windows": "windows", "darwin": "darwin"}[runtime.GOOS]
	if osn == "" {
		osn = "linux"
	}
	c := http.Client{Timeout: 5 * time.Minute}
	r, err := c.Get("https://dl.google.com/android/repository/platform-tools-latest-" + osn + ".zip")
	if err != nil {
		return errors.New("Kein Internet, das Android-Werkzeug konnte nicht geladen werden")
	}
	defer r.Body.Close()
	if r.StatusCode != 200 {
		return fmt.Errorf("Google antwortet mit %d", r.StatusCode)
	}
	b, err := io.ReadAll(r.Body)
	if err != nil {
		return errors.New("Der Download ist abgebrochen")
	}
	z, err := zip.NewReader(bytes.NewReader(b), int64(len(b)))
	if err != nil {
		return err
	}
	ziel := ordner()
	for _, f := range z.File {
		p := filepath.Join(ziel, filepath.FromSlash(f.Name))
		if !strings.HasPrefix(p, filepath.Join(ziel, "platform-tools")) || f.FileInfo().IsDir() {
			continue
		}
		os.MkdirAll(filepath.Dir(p), 0o755)
		q, err := f.Open()
		if err != nil {
			return err
		}
		o, err := os.OpenFile(p, os.O_CREATE|os.O_TRUNC|os.O_WRONLY, 0o755)
		if err != nil {
			q.Close()
			return err
		}
		_, err = io.Copy(o, q)
		q.Close()
		o.Close()
		if err != nil {
			return err
		}
	}
	return nil
}

func adbZeit(d time.Duration, a ...string) (string, error) {
	p := adbPfad()
	if p == "" {
		return "", errors.New("Das Android-Werkzeug fehlt noch")
	}
	ctx, stopp := context.WithTimeout(context.Background(), d)
	defer stopp()
	c := exec.CommandContext(ctx, p, a...)
	versteckt(c)
	var o bytes.Buffer
	c.Stdout, c.Stderr = &o, &o
	c.WaitDelay = 2 * time.Second
	err := c.Run()
	s := strings.TrimSpace(strings.ReplaceAll(o.String(), "\r", ""))
	if ctx.Err() != nil {
		return s, errors.New("Der Fernseher antwortet nicht")
	}
	return s, err
}

func adb(a ...string) (string, error) { return adbZeit(langsam(40*time.Second), a...) }

func langsam(d time.Duration) time.Duration {
	if os.Getenv("LAGZERO_LANGSAM") != "" {
		return d * 8
	}
	return d
}

func tv(a ...string) (string, error) {
	mu.Lock()
	g := gerät
	mu.Unlock()
	if g == "" {
		return "", errors.New("Noch kein Fernseher verbunden")
	}
	return adb(append([]string{"-s", g}, a...)...)
}
func shell(s string) (string, error) { return tv("shell", s) }

type Tv struct {
	Id, Status, Name, Android string
}

func geräte() []Tv {
	o, _ := adb("devices", "-l")
	var l []Tv
	for _, z := range strings.Split(o, "\n") {
		f := strings.Fields(z)
		if len(f) < 2 || strings.HasPrefix(z, "List of") || strings.HasPrefix(z, "*") {
			continue
		}
		t := Tv{Id: f[0], Status: f[1]}
		if m := regexp.MustCompile(`model:(\S+)`).FindStringSubmatch(z); m != nil {
			t.Name = strings.ReplaceAll(m[1], "_", " ")
		}
		if t.Status == "device" {
			x, err := adb("-s", t.Id, "shell", "getprop ro.product.manufacturer; getprop ro.product.model; getprop ro.build.version.release")
			if z := strings.Split(x, "\n"); err == nil && len(z) >= 3 {
				t.Name = strings.TrimSpace(z[0] + " " + z[1])
				t.Android = z[2]
			}
		}
		l = append(l, t)
	}
	return l
}

var ipMuster = regexp.MustCompile(`^(\d{1,3}\.){3}\d{1,3}(:\d{2,5})?$`)

func suche() []string {
	var netze []net.IP
	is, _ := net.Interfaces()
	for _, i := range is {
		if i.Flags&net.FlagUp == 0 || i.Flags&net.FlagLoopback != 0 {
			continue
		}
		as, _ := i.Addrs()
		for _, a := range as {
			if n, ok := a.(*net.IPNet); ok && n.IP.To4() != nil && n.IP.IsPrivate() {
				netze = append(netze, n.IP.To4())
			}
		}
	}
	var wg sync.WaitGroup
	var m sync.Mutex
	set := map[string]bool{}
	platz := make(chan bool, 128)
	for _, n := range netze {
		for i := 1; i < 255; i++ {
			ip := fmt.Sprintf("%d.%d.%d.%d:5555", n[0], n[1], n[2], i)
			if net.IPv4(n[0], n[1], n[2], byte(i)).Equal(n) {
				continue
			}
			wg.Add(1)
			go func() {
				defer wg.Done()
				platz <- true
				defer func() { <-platz }()
				if c, err := net.DialTimeout("tcp", ip, 700*time.Millisecond); err == nil {
					c.Close()
					m.Lock()
					set[ip] = true
					m.Unlock()
				}
			}()
		}
	}
	wg.Wait()
	if o, err := adbZeit(8*time.Second, "mdns", "services"); err == nil {
		for _, z := range strings.Split(o, "\n") {
			if f := strings.Fields(z); len(f) >= 3 && strings.Contains(z, "_adb") && !strings.Contains(z, "pairing") && ipMuster.MatchString(f[len(f)-1]) {
				set[f[len(f)-1]] = true
			}
		}
	}
	l := []string{}
	for k := range set {
		l = append(l, k)
	}
	sort.Strings(l)
	return l
}

func verbinde(ip string) error {
	ip = strings.TrimSpace(ip)
	if !ipMuster.MatchString(ip) {
		return errors.New("Das ist keine gültige Adresse. Beispiel: 192.168.178.45")
	}
	if !strings.Contains(ip, ":") {
		ip += ":5555"
	}
	o, err := adb("connect", ip)
	if err != nil || (!strings.Contains(o, "connected to")) {
		return errors.New("Keine Verbindung. Ist „USB-Debugging“ am Fernseher eingeschaltet und beides im selben WLAN?")
	}
	for i := 0; i < 45; i++ {
		s, _ := adb("-s", ip, "get-state")
		if s == "device" {
			mu.Lock()
			gerät = ip
			mu.Unlock()
			return nil
		}
		time.Sleep(time.Second)
	}
	return errors.New("Am Fernseher muss noch „Zulassen“ gedrückt werden. Danach hier noch einmal versuchen.")
}

// ---------- Aufgaben am Fernseher ----------

type Schritt struct {
	Text string `json:"text"`
	Gut  bool   `json:"gut"`
	Info string `json:"info,omitempty"`
}
type Bericht struct {
	Schritte []Schritt `json:"schritte"`
	Ok       bool      `json:"ok"`
	Fazit    string    `json:"fazit"`
}

func (b *Bericht) plus(t string, gut bool, info string) {
	b.Schritte = append(b.Schritte, Schritt{t, gut, info})
}

func instFehler(o string) string {
	switch {
	case strings.Contains(o, "INSUFFICIENT_STORAGE"):
		return "Auf dem Fernseher ist zu wenig Speicher frei."
	case strings.Contains(o, "UPDATE_INCOMPATIBLE"):
		return "Es ist schon eine andere Ausgabe dieser App installiert. Bitte am Fernseher erst deinstallieren."
	case strings.Contains(o, "NO_MATCHING_ABIS"):
		return "Diese APK passt nicht zum Prozessor des Fernsehers. Nimm die Ausgabe „universal“ oder „armeabi-v7a“."
	case strings.Contains(o, "OLDER_SDK"):
		return "Diese App braucht ein neueres Android."
	case strings.Contains(o, "VERSION_DOWNGRADE"):
		return "Auf dem Fernseher ist schon eine neuere Ausgabe."
	case strings.Contains(o, "USER_RESTRICTED"), strings.Contains(o, "VERIFICATION"):
		return "Der Fernseher blockiert die Installation. Bitte am Fernseher bestätigen."
	}
	if len(o) > 200 {
		o = o[len(o)-200:]
	}
	return o
}

func installiere(pfad string) (string, error) {
	mu.Lock()
	g := gerät
	mu.Unlock()
	if g == "" {
		return "", errors.New("Noch kein Fernseher verbunden")
	}
	o, err := adbZeit(langsam(5*time.Minute), "-s", g, "install", "-r", "-g", pfad)
	if err != nil || !strings.Contains(o, "Success") {
		return o, errors.New(instFehler(o))
	}
	return o, nil
}

func andereHome() []string {
	o, _ := shell("cmd package query-activities --brief --components -a android.intent.action.MAIN -c android.intent.category.HOME 2>/dev/null || cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME")
	var l []string
	for _, m := range regexp.MustCompile(`(?m)^\s*([\w.]+)/([\w.$]+)\s*$`).FindAllStringSubmatch(o, -1) {
		if p := m[1]; p != paket && !strings.Contains(p, "settings") && !strings.Contains(p, "setup") && !strings.Contains(p, "provision") {
			l = append(l, p)
		}
	}
	return l
}

func merkDatei() string { return filepath.Join(ordner(), "abgeschaltet.json") }
func gemerkt() map[string][]string {
	m := map[string][]string{}
	b, _ := os.ReadFile(merkDatei())
	json.Unmarshal(b, &m)
	return m
}
func seriennummer() string { s, _ := shell("getprop ro.serialno"); return s }

// Der Schalter allein genügt nicht: Android zeigt den Dienst manchmal als an, obwohl er nicht verbunden ist.
func dienstVerbunden() bool {
	o, _ := shell("dumpsys accessibility | grep -c 'label=LAGZERO'")
	return strings.TrimSpace(o) != "" && strings.TrimSpace(o) != "0"
}

func dienstAn() error {
	for i := 0; i < 3; i++ {
		o, _ := shell("settings get secure enabled_accessibility_services")
		var rest []string
		dabei := false
		for _, x := range strings.Split(strings.TrimSpace(o), ":") {
			if strings.HasPrefix(x, paket+"/") {
				dabei = true
			} else if x != "" && x != "null" {
				rest = append(rest, x)
			}
		}
		if dabei && dienstVerbunden() {
			return nil
		}
		if dabei { // erst aus, sonst merkt Android die Änderung nicht
			if len(rest) > 0 {
				shell("settings put secure enabled_accessibility_services '" + strings.Join(rest, ":") + "'")
			} else {
				shell("settings delete secure enabled_accessibility_services")
			}
			time.Sleep(langsam(1500 * time.Millisecond))
		}
		shell("settings put secure enabled_accessibility_services '" + strings.Join(append(rest, dienst), ":") + "'; settings put secure accessibility_enabled 1")
		for k := 0; k < 8; k++ {
			time.Sleep(langsam(700 * time.Millisecond))
			if dienstVerbunden() {
				return nil
			}
		}
	}
	return errors.New("Der Fernseher lässt das nicht per Laptop zu")
}

// SmartTube und Kodi aus dem Ordner „Apps“ gleich mit aufspielen. Klappt eine nicht, ist LAGZERO TV trotzdem fertig.
func appsMit(b *Bericht) {
	for _, x := range [][3]string{{"SmartTube", "smarttube", "org.smarttube.stable"}, {"Kodi", "kodi", "org.xbmc.kodi"}} {
		for _, p := range stickDateien() {
			if !strings.Contains(strings.ToLower(filepath.Base(p)), x[1]) {
				continue
			}
			if o, _ := shell("pm path " + x[2]); strings.HasPrefix(o, "package:") {
				b.plus(x[0]+" ist schon da", true, "")
			} else if _, err := installiere(p); err != nil {
				b.plus(x[0]+" installieren", false, err.Error())
			} else {
				b.plus(x[0]+" installiert", true, "")
			}
			break
		}
	}
}

func lagzeroInstallieren() Bericht {
	var b Bericht
	p := filepath.Join(ordner(), "lagzero-tv.apk")
	if err := os.WriteFile(p, apk, 0o644); err != nil {
		b.plus("Datei vorbereiten", false, err.Error())
		b.Fazit = "Auf dem Laptop konnte nicht gespeichert werden."
		return b
	}
	if _, err := installiere(p); err != nil {
		b.plus("LAGZERO TV installieren", false, err.Error())
		b.Fazit = "Installation hat nicht geklappt. Am Fernseher wurde nichts verändert."
		return b
	}
	b.plus("LAGZERO TV installiert", true, "")
	shell("pm grant " + paket + " android.permission.READ_TV_LISTINGS; pm grant " + paket + " android.permission.READ_EXTERNAL_STORAGE 2>/dev/null; appops set " + paket + " MANAGE_EXTERNAL_STORAGE allow; appops set " + paket + " REQUEST_INSTALL_PACKAGES allow")
	o, _ := shell("dumpsys package " + paket + " | grep 'READ_TV_LISTINGS: granted'")
	b.plus("Darf die Senderliste lesen", strings.Contains(o, "granted=true"), "")
	appsMit(&b)
	if err := dienstAn(); err != nil {
		b.plus("Home-Taste auf LAGZERO TV", false, "Bitte am Fernseher unter „Home-Taste einrichten“ einschalten.")
	} else {
		b.plus("Home-Taste auf LAGZERO TV", true, "")
	}
	shell("am start -n " + paket + "/.HomeActivity")
	b.plus("LAGZERO TV gestartet", true, "")
	b.Ok = true
	b.Fazit = "Fertig. Am Fernseher läuft jetzt die Begrüßung, danach legst du deine PIN fest."
	return b
}

func alterAus() Bericht {
	var b Bericht
	if o, _ := shell("pm path " + paket); !strings.HasPrefix(o, "package:") {
		b.plus("LAGZERO TV ist noch nicht installiert", false, "")
		b.Fazit = "Bitte erst LAGZERO TV installieren, sonst hat der Fernseher keinen Startbildschirm mehr."
		return b
	}
	if err := dienstAn(); err != nil {
		b.plus("Home-Taste auf LAGZERO TV", false, "Bitte am Fernseher unter „Home-Taste einrichten“ einschalten.")
	} else {
		b.plus("Home-Taste auf LAGZERO TV", true, "")
	}
	shell("cmd package set-home-activity " + paket + "/.HomeActivity")
	m, sn := gemerkt(), seriennummer()
	for _, p := range andereHome() {
		o, _ := shell("pm disable-user --user 0 " + p)
		gut := strings.Contains(o, "disabled")
		b.plus(p+" abgeschaltet", gut, "")
		if gut {
			da := false
			for _, x := range m[sn] {
				da = da || x == p
			}
			if !da {
				m[sn] = append(m[sn], p)
			}
		}
	}
	j, _ := json.Marshal(m)
	os.WriteFile(merkDatei(), j, 0o644)
	shell("input keyevent KEYCODE_HOME")
	time.Sleep(langsam(1500 * time.Millisecond))
	o, _ := shell("cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME")
	b.Ok = strings.Contains(o, paket)
	b.plus("LAGZERO TV ist der Startbildschirm", b.Ok, "")
	if b.Ok {
		b.Fazit = "Der alte Startbildschirm samt Werbung ist aus. Mit „Alles zurück“ holst du ihn wieder."
	} else {
		b.Fazit = "Der Fernseher hält am alten Startbildschirm fest. Die Home-Taste geht trotzdem zu LAGZERO TV, wenn sie dort eingerichtet ist."
	}
	return b
}

func allesZurück(auchWeg bool) Bericht {
	var b Bericht
	m, sn := gemerkt(), seriennummer()
	set := map[string]bool{}
	for _, p := range m[sn] {
		set[p] = true
	}
	// Auch ohne Merkzettel (anderer Laptop): bekannte Startbildschirme wieder einschalten
	aus, _ := shell("pm list packages -d")
	for _, p := range []string{"com.google.android.tvlauncher", "com.google.android.apps.tv.launcherx", "com.google.android.leanbacklauncher", "com.google.android.tvrecommendations"} {
		if strings.Contains(aus+"\n", "package:"+p+"\n") {
			set[p] = true
		}
	}
	alle := true
	if len(ballastGemerkt()[sn]) > 0 {
		x := ballastAn()
		b.Schritte = append(b.Schritte, x.Schritte...)
		alle = x.Ok
	}
	for p := range set {
		o, _ := shell("pm enable --user 0 " + p)
		gut := strings.Contains(o, "enabled")
		alle = alle && gut
		b.plus(p+" wieder an", gut, "")
	}
	if !alle {
		b.Fazit = "Nicht alles ließ sich zurückholen. LAGZERO TV bleibt deshalb drauf, damit der Fernseher bedienbar bleibt. Bitte noch einmal versuchen."
		return b
	}
	o, _ := shell("settings get secure enabled_accessibility_services")
	var rest []string
	for _, x := range strings.Split(o, ":") {
		if x != "" && x != "null" && !strings.HasPrefix(x, paket+"/") {
			rest = append(rest, x)
		}
	}
	if len(rest) > 0 {
		shell("settings put secure enabled_accessibility_services '" + strings.Join(rest, ":") + "'")
	} else {
		shell("settings delete secure enabled_accessibility_services; settings put secure accessibility_enabled 0")
	}
	b.plus("Home-Taste wieder normal", true, "")
	h := andereHome()
	if len(h) == 0 {
		b.plus("Alter Startbildschirm gefunden", false, "")
		b.Fazit = "Es wurde kein anderer Startbildschirm gefunden. LAGZERO TV bleibt deshalb drauf."
		return b
	}
	if auchWeg {
		o, _ = tv("uninstall", paket)
		b.plus("LAGZERO TV entfernt", strings.Contains(o, "Success"), "")
	}
	shell("input keyevent KEYCODE_HOME")
	delete(m, sn)
	j, _ := json.Marshal(m)
	os.WriteFile(merkDatei(), j, 0o644)
	b.Ok = true
	b.Fazit = "Der Fernseher ist wieder wie vorher."
	return b
}

func prüfbericht() string {
	var s strings.Builder
	fmt.Fprintf(&s, "LAGZERO TV Studio %s – Prüfbericht %s\n\n", version, time.Now().Format("02.01.2006 15:04"))
	for _, x := range [][2]string{
		{"Gerät", "getprop ro.product.brand; getprop ro.product.manufacturer; getprop ro.product.model; getprop ro.product.board; getprop ro.board.platform; getprop ro.build.version.release; getprop ro.build.display.id; getprop ro.product.cpu.abilist"},
		{"LAGZERO TV", "dumpsys package " + paket + " | grep -E 'versionName|granted=|lastUpdate'"},
		{"Bedienungshilfen", "settings get secure enabled_accessibility_services; dumpsys accessibility | grep 'label=LAGZERO' | cut -c1-160"},
		{"Startbildschirme", "cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME"},
		{"Abgeschaltete Apps", "pm list packages -d"},
		{"TV-Eingänge", "dumpsys tv_input | grep -E 'mId|TvInputInfo|inputId' | head -60"},
		{"Apps", "pm list packages -f | grep -iE 'tv|dtv|live|launcher|smarttube|kodi|xbmc|vypn' | head -80"},
		{"Senderliste (Anzahl, erste 40)", "content query --uri content://android.media.tv/channel --projection display_number:display_name:type:input_id | tee /data/local/tmp/lz.txt | wc -l; head -40 /data/local/tmp/lz.txt; rm -f /data/local/tmp/lz.txt"},
		{"Speicher", "df -h /data | tail -1"},
		{"Meldungen", "logcat -d -t 1500 | grep -iE 'LAGZERO|AndroidRuntime|" + paket + "|TvInput' | tail -150"},
	} {
		o, err := shell(x[1])
		if err != nil && o == "" {
			o = "(" + err.Error() + ")"
		}
		fmt.Fprintf(&s, "=== %s ===\n%s\n\n", x[0], o)
	}
	return s.String()
}

func dokumente() string {
	h, _ := os.UserHomeDir()
	for _, p := range []string{filepath.Join(h, "Desktop"), filepath.Join(h, "OneDrive", "Desktop"), h} {
		if s, err := os.Stat(p); err == nil && s.IsDir() {
			return p
		}
	}
	return ordner()
}

// ---------- Weboberfläche ----------

func antwort(w http.ResponseWriter, v any) {
	w.Header().Set("Content-Type", "application/json; charset=utf-8")
	w.Header().Set("Cache-Control", "no-store")
	json.NewEncoder(w).Encode(v)
}
func fehler(w http.ResponseWriter, err error) { antwort(w, map[string]any{"fehler": err.Error()}) }

func zufall(n int) string { b := make([]byte, n); rand.Read(b); return hex.EncodeToString(b) }

func routen(port int) http.Handler {
	m := http.NewServeMux()
	api := func(pfad string, f func(r *http.Request) (any, error)) {
		m.HandleFunc("/api/"+pfad, func(w http.ResponseWriter, r *http.Request) {
			letzter = time.Now()
			if r.Header.Get("X-Token") != token || r.Method != "POST" {
				http.Error(w, "nein", 403)
				return
			}
			v, err := f(r)
			if err != nil {
				fehler(w, err)
				return
			}
			antwort(w, v)
		})
	}
	ok := map[string]any{"ok": true}
	feld := func(r *http.Request, n string) string {
		var j map[string]string
		json.NewDecoder(io.LimitReader(r.Body, 1<<16)).Decode(&j)
		return j[n]
	}
	m.HandleFunc("/", func(w http.ResponseWriter, r *http.Request) {
		letzter = time.Now()
		p := strings.TrimPrefix(r.URL.Path, "/")
		if p == "" {
			p = "index.html"
		}
		b, err := web.ReadFile("web/" + p)
		if err != nil {
			http.NotFound(w, r)
			return
		}
		t := map[string]string{".html": "text/html; charset=utf-8", ".png": "image/png", ".js": "text/javascript"}[filepath.Ext(p)]
		w.Header().Set("Content-Type", t)
		w.Header().Set("Cache-Control", "no-store")
		if p == "index.html" {
			if r.URL.Query().Get("t") != token {
				http.Error(w, "Bitte LAGZERO TV Studio neu starten.", 403)
				return
			}
			b = bytes.ReplaceAll(bytes.ReplaceAll(b, []byte("%%TOKEN%%"), []byte(token)), []byte("%%VERSION%%"), []byte(version))
		}
		w.Write(b)
	})
	api("stand", func(r *http.Request) (any, error) {
		s := map[string]any{"adb": adbPfad() != "", "verbunden": false}
		mu.Lock()
		g := gerät
		mu.Unlock()
		if s["adb"] == true && g != "" {
			if o, _ := adbZeit(langsam(6*time.Second), "-s", g, "get-state"); o == "device" {
				s["verbunden"] = true
				n, _ := shell("getprop ro.product.manufacturer; getprop ro.product.model")
				s["name"] = strings.Join(strings.Fields(n), " ")
				o, _ := shell("pm path " + paket)
				s["lagzero"] = strings.HasPrefix(o, "package:")
			}
		}
		return s, nil
	})
	api("puls", func(r *http.Request) (any, error) { return ok, nil })
	api("werkzeug", func(r *http.Request) (any, error) { return ok, adbHolen() })
	api("suche", func(r *http.Request) (any, error) {
		l := []map[string]string{}
		da := map[string]bool{}
		for _, t := range geräte() {
			if t.Status == "device" {
				l = append(l, map[string]string{"id": t.Id, "name": t.Name, "info": "Android " + t.Android + " · " + t.Id})
				da[t.Id] = true
			}
		}
		for _, ip := range suche() {
			if !da[ip] {
				l = append(l, map[string]string{"id": ip, "name": "Fernseher im WLAN", "info": ip})
			}
		}
		return map[string]any{"liste": l}, nil
	})
	api("verbinde", func(r *http.Request) (any, error) {
		id := feld(r, "id")
		for _, t := range geräte() {
			if t.Id == id && t.Status == "device" {
				mu.Lock()
				gerät = id
				mu.Unlock()
				return ok, nil
			}
		}
		return ok, verbinde(id)
	})
	api("koppeln", func(r *http.Request) (any, error) {
		var j struct{ Adresse, Code string }
		json.NewDecoder(io.LimitReader(r.Body, 4096)).Decode(&j)
		if !ipMuster.MatchString(j.Adresse) || !strings.Contains(j.Adresse, ":") || !regexp.MustCompile(`^\d{6}$`).MatchString(j.Code) {
			return nil, errors.New("Bitte Adresse mit Doppelpunkt (z. B. 192.168.178.45:37123) und den sechsstelligen Code eingeben")
		}
		o, err := adb("pair", j.Adresse, j.Code)
		if err != nil || !strings.Contains(o, "Successfully") {
			return nil, errors.New("Kopplung hat nicht geklappt. Der Code gilt nur, solange er am Fernseher zu sehen ist.")
		}
		return ok, nil
	})
	api("installieren", func(r *http.Request) (any, error) { return lagzeroInstallieren(), nil })
	api("altaus", func(r *http.Request) (any, error) { return alterAus(), nil })
	api("ballast", func(r *http.Request) (any, error) {
		l, err := ballastListe()
		return map[string]any{"liste": l, "frei": freierSpeicher()}, err
	})
	api("ballastaus", func(r *http.Request) (any, error) {
		var j struct{ Pakete []string }
		json.NewDecoder(io.LimitReader(r.Body, 1<<18)).Decode(&j)
		return ballastAus(j.Pakete), nil
	})
	api("ballastan", func(r *http.Request) (any, error) { return ballastAn(), nil })
	api("zurueck", func(r *http.Request) (any, error) { return allesZurück(feld(r, "weg") == "ja"), nil })
	api("apk", func(r *http.Request) (any, error) {
		n := filepath.Base(r.Header.Get("X-Name"))
		if !strings.HasSuffix(strings.ToLower(n), ".apk") {
			return nil, errors.New("Das ist keine APK-Datei")
		}
		f, err := os.CreateTemp(ordner(), "app-*.apk")
		if err != nil {
			return nil, err
		}
		defer os.Remove(f.Name())
		_, err = io.Copy(f, io.LimitReader(r.Body, 2<<30))
		f.Close()
		if err != nil {
			return nil, err
		}
		_, err = installiere(f.Name())
		return ok, err
	})
	api("mitgeliefert", func(r *http.Request) (any, error) {
		l := []map[string]any{}
		for _, p := range stickDateien() {
			s, _ := os.Stat(p)
			l = append(l, map[string]any{"name": filepath.Base(p), "mb": s.Size() / 1048576})
		}
		return map[string]any{"liste": l}, nil
	})
	api("mitinst", func(r *http.Request) (any, error) {
		n := feld(r, "name")
		for _, p := range stickDateien() {
			if filepath.Base(p) == n {
				_, err := installiere(p)
				return ok, err
			}
		}
		return nil, errors.New("Datei nicht gefunden")
	})
	api("sortieren", func(r *http.Request) (any, error) {
		k := zufall(12)
		if o, _ := shell("pm path " + paket); !strings.HasPrefix(o, "package:") {
			return nil, errors.New("Bitte erst LAGZERO TV installieren")
		}
		shell("input keyevent KEYCODE_WAKEUP; pm grant " + paket + " android.permission.READ_TV_LISTINGS")
		if o, err := shell("am start -S -W -n " + paket + "/.Sortieren --es schluessel " + k); err != nil || strings.Contains(o, "Error") {
			return nil, errors.New("Die Seite am Fernseher ließ sich nicht öffnen")
		}
		tv("forward", "--remove", "tcp:8765")
		if _, err := tv("forward", "tcp:8765", "tcp:8765"); err != nil {
			return nil, errors.New("Verbindung zur Senderliste hat nicht geklappt")
		}
		u := "http://127.0.0.1:8765/" + k
		for i := 0; i < 20; i++ {
			c := http.Client{Timeout: langsam(3 * time.Second)}
			if q, err := c.Get(u + "/liste"); err == nil {
				q.Body.Close()
				if q.StatusCode == 200 {
					return map[string]any{"url": u}, nil
				}
			}
			time.Sleep(700 * time.Millisecond)
		}
		return nil, errors.New("Der Fernseher hat die Senderliste nicht geliefert. Hat er WLAN?")
	})
	api("tvapp", func(r *http.Request) (any, error) {
		o, err := shell("input keyevent KEYCODE_WAKEUP; am start -a android.intent.action.VIEW -d content://android.media.tv/channel")
		if err != nil || strings.Contains(o, "Error") {
			shell("input keyevent KEYCODE_TV")
			return map[string]any{"ok": true, "hinweis": "Falls sich nichts öffnet: am Fernseher die TV-Taste drücken."}, nil
		}
		return ok, nil
	})
	api("taste", func(r *http.Request) (any, error) {
		t := map[string]string{"hoch": "DPAD_UP", "runter": "DPAD_DOWN", "links": "DPAD_LEFT", "rechts": "DPAD_RIGHT", "ok": "DPAD_CENTER", "zurueck": "BACK", "home": "HOME", "lauter": "VOLUME_UP", "leiser": "VOLUME_DOWN", "an": "WAKEUP"}[feld(r, "t")]
		if t == "" {
			return nil, errors.New("Unbekannte Taste")
		}
		_, err := shell("input keyevent KEYCODE_" + t)
		return ok, err
	})
	api("bericht", func(r *http.Request) (any, error) {
		if _, err := shell("true"); err != nil {
			return nil, errors.New("Noch kein Fernseher verbunden")
		}
		t := prüfbericht()
		p := filepath.Join(dokumente(), "LAGZERO-TV-Pruefbericht-"+time.Now().Format("2006-01-02_15-04")+".txt")
		return map[string]any{"pfad": p, "text": t}, os.WriteFile(p, []byte(t), 0o644)
	})
	api("sticks", func(r *http.Request) (any, error) { return map[string]any{"liste": sticks()}, nil })
	api("stick", func(r *http.Request) (any, error) {
		z := feld(r, "ziel")
		da := false
		for _, s := range sticks() {
			da = da || s["id"] == z
		}
		if !da {
			return nil, errors.New("Der Stick ist nicht mehr da")
		}
		d := filepath.Join(z, "LAGZERO TV")
		if err := os.MkdirAll(d, 0o755); err != nil {
			return nil, errors.New("Auf dem Stick kann nicht geschrieben werden")
		}
		if err := os.WriteFile(filepath.Join(d, "1 LAGZERO TV.apk"), apk, 0o644); err != nil {
			return nil, errors.New("Der Stick ist voll oder schreibgeschützt")
		}
		n := 1
		for _, p := range stickDateien() {
			b, err := os.ReadFile(p)
			if err == nil {
				err = os.WriteFile(filepath.Join(d, filepath.Base(p)), b, 0o644)
			}
			if err != nil {
				return nil, errors.New("Beim Kopieren von " + filepath.Base(p) + " ist etwas schiefgegangen")
			}
			n++
		}
		return map[string]any{"ok": true, "anzahl": n}, nil
	})
	m.HandleFunc("/bild", func(w http.ResponseWriter, r *http.Request) {
		letzter = time.Now()
		mu.Lock()
		g := gerät
		mu.Unlock()
		if r.URL.Query().Get("t") != token || g == "" {
			http.Error(w, "nein", 403)
			return
		}
		ctx, stopp := context.WithTimeout(r.Context(), langsam(12*time.Second))
		defer stopp()
		c := exec.CommandContext(ctx, adbPfad(), "-s", g, "exec-out", "screencap", "-p")
		versteckt(c)
		b, err := c.Output()
		if err != nil || !bytes.HasPrefix(b, []byte("\x89PNG")) {
			http.Error(w, "kein Bild", 503)
			return
		}
		w.Header().Set("Content-Type", "image/png")
		w.Header().Set("Cache-Control", "no-store")
		w.Write(b)
	})
	host := fmt.Sprintf("127.0.0.1:%d", port)
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if r.Host != host { // schützt vor fremden Webseiten
			http.Error(w, "nein", 403)
			return
		}
		w.Header().Set("X-Frame-Options", "DENY")
		w.Header().Set("Referrer-Policy", "no-referrer")
		m.ServeHTTP(w, r)
	})
}

// APKs aus dem Ordner „Apps“ neben dem Programm
func stickDateien() []string {
	l, _ := filepath.Glob(filepath.Join(neben(), "Apps", "*.apk"))
	r := []string{}
	for _, p := range l {
		if !strings.Contains(strings.ToLower(filepath.Base(p)), "lagzero") {
			r = append(r, p)
		}
	}
	sort.Strings(r)
	return r
}

func main() {
	token = zufall(16)
	l, err := net.Listen("tcp", "127.0.0.1:"+os.Getenv("LAGZERO_PORT"))
	if err != nil {
		l, err = net.Listen("tcp", "127.0.0.1:0")
	}
	if err != nil {
		panic(err)
	}
	port := l.Addr().(*net.TCPAddr).Port
	u := fmt.Sprintf("http://127.0.0.1:%d/?t=%s", port, token)
	if os.Getenv("LAGZERO_TEST") != "" {
		fmt.Println(u)
	} else {
		go öffne(u)
		go func() { // beendet sich, wenn das Fenster zu ist
			for {
				time.Sleep(20 * time.Second)
				if time.Since(letzter) > 3*time.Minute {
					os.Exit(0)
				}
			}
		}()
	}
	http.Serve(l, routen(port))
}
