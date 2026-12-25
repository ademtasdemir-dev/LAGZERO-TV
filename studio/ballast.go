// Ballast abschalten: listet alles auf, schaltet aber nur ab, was hier in der geprüften Liste steht.
// Unbekanntes bleibt immer an. Nichts wird gelöscht, jede App lässt sich mit einem Klick zurückholen.
package main

import (
	"encoding/json"
	"errors"
	"fmt"
	"os"
	"path/filepath"
	"regexp"
	"sort"
	"strconv"
	"strings"
	"time"
)

type Ballast struct {
	Paket  string `json:"paket"`
	Name   string `json:"name"`
	Info   string `json:"info"`   // was es ist und was dann fehlt
	Gruppe string `json:"gruppe"` // sicher, wahl, bleibt
	Aus    bool   `json:"aus"`
}

// Sicher entbehrlich: Beim Fernsehen fehlt danach nichts.
var sicher = map[string][2]string{
	"com.google.android.tvrecommendations":                {"Google-Empfehlungen", "Werbung und Vorschläge für den alten Startbildschirm"},
	"com.google.android.feedback":                         {"Google Feedback", "Schickt Fehlerberichte an Google"},
	"com.google.android.play.games":                       {"Google Play Spiele", "Spielstände und Erfolge"},
	"com.google.android.videos":                           {"Google TV / Play Filme", "Filme kaufen und leihen bei Google"},
	"com.google.android.music":                            {"Google Play Musik", "Den Dienst gibt es nicht mehr"},
	"com.google.android.syncadapters.calendar":            {"Kalender-Abgleich", "Gleicht Google-Termine ab"},
	"com.google.android.syncadapters.contacts":            {"Kontakte-Abgleich", "Gleicht Google-Kontakte ab"},
	"com.android.printspooler":                            {"Drucken", "Drucker am Fernseher"},
	"com.google.android.printservice.recommendation":      {"Drucker-Vorschläge", "Sucht nach Drucker-Apps"},
	"com.android.egg":                                     {"Android-Spielerei", "Verstecktes Spiel in den Einstellungen"},
	"com.android.traceur":                                 {"Entwickler-Aufzeichnung", "Nur für App-Entwickler"},
	"com.android.wallpaperbackup":                         {"Hintergrundbild-Sicherung", "Am Fernseher ohne Nutzen"},
	"com.android.providers.partnerbookmarks":              {"Werbe-Lesezeichen", "Lesezeichen des Herstellers für den Browser"},
	"com.android.bookmarkprovider":                        {"Alte Lesezeichen", "Rest eines früheren Browsers"},
	"com.android.dreams.basic":                            {"Einfacher Bildschirmschoner", "Bunte Farben im Leerlauf"},
	"com.android.dreams.phototable":                       {"Foto-Bildschirmschoner", "Fotos im Leerlauf"},
	"com.google.android.leanbacklauncher.recommendations": {"Alte Google-Empfehlungen", "Vorschläge für den alten Startbildschirm"},
}

// Nur, wenn es niemand nutzt. Ist nie vorausgewählt.
var wahl = map[string][2]string{
	"com.google.android.youtube.tv":      {"YouTube", "Mit Werbung. SmartTube läuft weiter"},
	"com.google.android.youtube.tvmusic": {"YouTube Music", "Musik von YouTube"},
	"com.google.android.youtube.tvkids":  {"YouTube Kids", "YouTube für Kinder"},
	"com.google.android.katniss":         {"Google-Sprachsuche", "Danach geht die Mikrofon-Taste nicht mehr"},
	"com.google.android.backdrop":        {"Google-Bildschirmschoner", "Fotos und Uhr im Leerlauf"},
	"com.google.android.marvin.talkback": {"TalkBack", "Liest den Bildschirm für Blinde vor"},
	"com.netflix.ninja":                  {"Netflix", "Netflix lässt sich dann nicht öffnen"},
	"com.amazon.amazonvideo.livingroom":  {"Prime Video", "Prime Video lässt sich dann nicht öffnen"},
	"com.disney.disneyplus":              {"Disney+", "Disney+ lässt sich dann nicht öffnen"},
	"com.wbd.stream":                     {"HBO Max", "HBO Max lässt sich dann nicht öffnen"},
	"com.spotify.tv.android":             {"Spotify", "Spotify lässt sich dann nicht öffnen"},
	"tv.pluto.android":                   {"Pluto TV", "Pluto TV lässt sich dann nicht öffnen"},
	"tv.wuaki.apptv":                     {"Rakuten TV", "Rakuten TV lässt sich dann nicht öffnen"},
	"com.dazn":                           {"DAZN", "DAZN lässt sich dann nicht öffnen"},
	"tv.twitch.android.app":              {"Twitch", "Twitch lässt sich dann nicht öffnen"},
	"com.facebook.katana":                {"Facebook", "Facebook lässt sich dann nicht öffnen"},
}

// Zweites Netz: Was so heißt, wird nie abgeschaltet, selbst wenn es oben stünde.
var nie = []struct {
	muster *regexp.Regexp
	grund  string
}{
	{regexp.MustCompile(`^(de\.lagzero\.|org\.smarttube\.|org\.xbmc\.|com\.liskovsoft\.)`), "Gehört zu LAGZERO TV"},
	{regexp.MustCompile(`(?i)tuner|dtv|dvb|livetv|live\.tv|tvinput|tv\.input|\.tis|hbbtv|channel|satellite|broadcast|^com\.android\.tv$`), "Tuner und Fernsehprogramm"},
	{regexp.MustCompile(`(?i)wifi|wlan|network|connectivity|captive|vpndialogs|tethering|ethernet|resolv`), "WLAN und Netzwerk"},
	{regexp.MustCompile(`(?i)remote|rcu|keymap|bluetooth|inputdevices|inputmethod|latin|leanbackime|keyboard|\.ir\.`), "Fernbedienung und Tastatur"},
	{regexp.MustCompile(`(?i)audio|sound|dolby|dts|display|picture|panel|hdmi|cec|codec|drm|media`), "Bild und Ton"},
	{regexp.MustCompile(`(?i)ota|updat|upgrade|firmware|bootloader|recovery|factory|vending|packageinstaller|dynsystem|modulemetadata`), "Updates und Firmware"},
	{regexp.MustCompile(`(?i)gms|gsf|webview|permission|settings|systemui|shell|provider|keychain|certinstaller|overlay|setup|provision|launcher|backup|^android$`), "Wird vom System gebraucht"},
}

// Ausnahmen vom zweiten Netz: einzeln geprüft, der Name klingt nur ähnlich
var geprüft = map[string]bool{"com.android.dreams.phototable": true, "com.android.providers.partnerbookmarks": true, "com.android.bookmarkprovider": true, "com.android.wallpaperbackup": true, "com.google.android.leanbacklauncher.recommendations": true}

func geschützt(p string) string {
	for _, n := range nie {
		if n.muster.MatchString(p) && !geprüft[p] {
			return n.grund
		}
	}
	return ""
}

var paketMuster = regexp.MustCompile(`^[A-Za-z][\w.]{2,150}$`)

func pakete(art string) map[string]bool {
	o, _ := shell("pm list packages " + art)
	m := map[string]bool{}
	for _, z := range strings.Split(o, "\n") {
		if p := strings.TrimSpace(strings.TrimPrefix(strings.TrimSpace(z), "package:")); paketMuster.MatchString(p) {
			m[p] = true
		}
	}
	return m
}

// Was gerade gebraucht wird, bleibt an, egal was in der Liste steht: TV-Eingänge, Tastatur, Startbildschirm, Bedienungshilfen, laufende App.
func inBenutzung() (map[string]string, error) {
	m := map[string]string{}
	such := func(o, grund string) {
		for _, x := range regexp.MustCompile(`([A-Za-z][\w.]+)/[\w.$]+`).FindAllStringSubmatch(o, -1) {
			if m[x[1]] == "" {
				m[x[1]] = grund
			}
		}
	}
	tvEin, err := shell("cmd package query-services --brief --components -a android.media.tv.TvInputService 2>/dev/null || cmd package query-services --brief -a android.media.tv.TvInputService")
	if err != nil {
		return nil, errors.New("Der Fernseher antwortet nicht")
	}
	such(tvEin, "Tuner und Fernsehprogramm")
	o, _ := shell("settings get secure default_input_method; settings get secure enabled_input_methods")
	such(strings.ReplaceAll(o, ":", "\n"), "Eingeschaltete Tastatur")
	o, _ = shell("settings get secure enabled_accessibility_services")
	such(strings.ReplaceAll(o, ":", "\n"), "Eingeschaltete Bedienungshilfe")
	o, _ = shell("cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME")
	such(o, "Startbildschirm")
	for _, p := range andereHome() {
		if m[p] == "" {
			m[p] = "Startbildschirm, dafür gibt es einen eigenen Knopf"
		}
	}
	return m, nil
}

func ballastDatei() string { return filepath.Join(ordner(), "ballast.json") }
func ballastGemerkt() map[string][]string {
	m := map[string][]string{}
	b, _ := os.ReadFile(ballastDatei())
	json.Unmarshal(b, &m)
	return m
}
func ballastMerke(m map[string][]string) error {
	b, _ := json.MarshalIndent(m, "", " ")
	if err := os.WriteFile(ballastDatei()+".neu", b, 0o644); err != nil {
		return err
	}
	return os.Rename(ballastDatei()+".neu", ballastDatei())
}

func ballastListe() ([]Ballast, error) {
	alle, aus := pakete("-a"), pakete("-d")
	if len(alle) == 0 {
		alle = pakete("")
	}
	if len(alle) == 0 {
		return nil, errors.New("Der Fernseher hat keine App-Liste geliefert")
	}
	for p := range aus {
		alle[p] = true
	}
	nutzt, err := inBenutzung()
	if err != nil {
		return nil, err
	}
	fremd := pakete("-3")
	l := []Ballast{}
	for p := range alle {
		b := Ballast{Paket: p, Name: p, Gruppe: "bleibt", Aus: aus[p]}
		g := geschützt(p)
		if nutzt[p] != "" {
			g = nutzt[p]
		}
		s, istS := sicher[p]
		w, istW := wahl[p]
		switch {
		case istS:
			b.Name = s[0]
		case istW:
			b.Name = w[0]
		}
		switch {
		case g != "":
			b.Info = g
		case istS:
			b.Info, b.Gruppe = s[1], "sicher"
		case istW:
			b.Info, b.Gruppe = w[1], "wahl"
		case fremd[p]:
			b.Info = "Selbst installiert"
		default:
			b.Info = "Nicht bekannt, bleibt sicherheitshalber an"
		}
		l = append(l, b)
	}
	sort.Slice(l, func(a, b int) bool {
		if l[a].Info != l[b].Info && l[a].Gruppe == "bleibt" && l[b].Gruppe == "bleibt" {
			return l[a].Info < l[b].Info
		}
		return strings.ToLower(l[a].Name) < strings.ToLower(l[b].Name)
	})
	return l, nil
}

func freierSpeicher() int {
	o, _ := shell("grep MemAvailable /proc/meminfo")
	f := strings.Fields(o)
	if len(f) < 2 {
		return 0
	}
	n, _ := strconv.Atoi(f[1])
	return n / 1024
}
func tvEingänge() int {
	o, _ := shell("cmd package query-services --brief --components -a android.media.tv.TvInputService 2>/dev/null")
	return len(regexp.MustCompile(`(?m)^\s*[\w.]+/[\w.$]+\s*$`).FindAllString(o, -1))
}

func ballastAus(wunsch []string) Bericht {
	var b Bericht
	l, err := ballastListe()
	if err != nil {
		b.plus("App-Liste lesen", false, err.Error())
		b.Fazit = "Es wurde nichts verändert."
		return b
	}
	will := map[string]bool{}
	for _, p := range wunsch {
		will[p] = true
	}
	ziel := []Ballast{}
	for _, x := range l { // Entscheidend ist nur die Prüfung hier, nicht was die Seite schickt
		if will[x.Paket] && x.Gruppe != "bleibt" && !x.Aus {
			ziel = append(ziel, x)
		}
	}
	if len(ziel) == 0 {
		b.Ok, b.Fazit = true, "Es gibt nichts abzuschalten."
		return b
	}
	sn := seriennummer()
	if sn == "" {
		b.plus("Fernseher erkennen", false, "")
		b.Fazit = "Der Fernseher hat sich nicht gemeldet. Es wurde nichts verändert."
		return b
	}
	// Erst merken, dann abschalten. So klappt das Zurückholen auch, wenn mittendrin der Strom weg ist.
	m := ballastGemerkt()
	da := map[string]bool{}
	for _, p := range m[sn] {
		da[p] = true
	}
	for _, x := range ziel {
		if !da[x.Paket] {
			m[sn] = append(m[sn], x.Paket)
		}
	}
	if err := ballastMerke(m); err != nil {
		b.plus("Merkzettel schreiben", false, "")
		b.Fazit = "Auf dem Laptop konnte nicht gespeichert werden. Es wurde nichts verändert."
		return b
	}
	b.plus("Merkzettel zum Zurückholen gespeichert", true, "")
	vorTv, vorFrei, n := tvEingänge(), freierSpeicher(), 0
	for _, x := range ziel {
		o, _ := shell("pm disable-user --user 0 " + x.Paket)
		gut := strings.Contains(o, "disabled")
		i := ""
		if gut {
			n++
		} else {
			i = "Der Fernseher lässt das nicht zu. Es bleibt an."
		}
		b.plus(x.Name+" abgeschaltet", gut, i)
	}
	if jetzt := tvEingänge(); jetzt < vorTv { // darf nicht passieren, deshalb wird es geprüft
		ballastAn()
		b.plus("Fernsehprogramm geprüft", false, "Ein TV-Eingang fehlte. Alles wurde sofort zurückgeholt.")
		b.Fazit = "Sicherheitshalber ist alles wieder an."
		return b
	}
	b.plus("Tuner und TV-Eingänge unverändert", true, "")
	time.Sleep(langsam(1500 * time.Millisecond))
	b.Ok = n > 0
	b.Fazit = fmt.Sprintf("%d von %d abgeschaltet. Mit „Ballast wieder einschalten“ ist alles sofort zurück.", n, len(ziel))
	if f := freierSpeicher(); f > vorFrei && vorFrei > 0 {
		b.Fazit += fmt.Sprintf(" Freier Arbeitsspeicher: vorher %d MB, jetzt %d MB.", vorFrei, f)
	}
	return b
}

func ballastAn() Bericht {
	var b Bericht
	m, sn := ballastGemerkt(), seriennummer()
	if sn == "" {
		b.plus("Fernseher erkennen", false, "")
		b.Fazit = "Der Fernseher hat sich nicht gemeldet. Bitte noch einmal versuchen."
		return b
	}
	aus, set := pakete("-d"), map[string]bool{}
	for _, p := range m[sn] {
		if paketMuster.MatchString(p) && aus[p] {
			set[p] = true
		}
	}
	if len(m[sn]) == 0 { // anderer Laptop, kein Merkzettel: alles aus der geprüften Liste, was aus ist
		for p := range aus {
			if _, a := sicher[p]; a {
				set[p] = true
			} else if _, a := wahl[p]; a {
				set[p] = true
			}
		}
	}
	l := []string{}
	for p := range set {
		l = append(l, p)
	}
	sort.Strings(l)
	rest := []string{}
	for _, p := range l {
		o, _ := shell("pm enable --user 0 " + p)
		gut := strings.Contains(o, "enabled")
		n := p
		if x, ok := sicher[p]; ok {
			n = x[0]
		} else if x, ok := wahl[p]; ok {
			n = x[0]
		}
		b.plus(n+" wieder an", gut, "")
		if !gut {
			rest = append(rest, p)
		}
	}
	if len(rest) > 0 {
		m[sn] = rest
	} else {
		delete(m, sn)
	}
	ballastMerke(m)
	b.Ok = len(rest) == 0
	switch {
	case !b.Ok:
		b.Fazit = "Nicht alles ließ sich zurückholen. Bitte noch einmal versuchen."
	case len(l) == 0:
		b.Fazit = "Es war nichts abgeschaltet."
	default:
		b.Fazit = "Alles ist wieder eingeschaltet, wie vorher."
	}
	return b
}
