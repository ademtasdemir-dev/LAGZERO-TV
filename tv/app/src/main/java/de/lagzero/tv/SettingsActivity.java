package de.lagzero.tv;

import android.app.Activity;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import com.google.zxing.*;
import com.google.zxing.common.BitMatrix;
import java.io.File;
import java.util.*;

/** "Was hast du vor?" – Einstellungen für Adem, jeder Knopf führt Schritt für Schritt zum Ziel. */
public class SettingsActivity extends Activity {
    FrameLayout w; LinearLayout inhalt; ScrollView roll; final Handler h = new Handler(); final ArrayDeque<Runnable> weg = new ArrayDeque<>(); Runnable seite; SortServer server; boolean offen, assistent; Runnable beiRueckkehr; String knopf;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); Ui.init(this); w = new FrameLayout(this); w.setBackground(new Ui.Grund()); setContentView(w);
        String s = getIntent().getStringExtra("seite"); ComponentName cn = getIntent().getComponent();
        if (cn != null && cn.getClassName().endsWith(".Sortieren")) { offen = true; geh(this::menue); geh(() -> sortieren(getIntent().getStringExtra("schluessel"))); }
        else if ("start".equals(s) && !Ui.prefs(this).getBoolean("eingerichtet", false)) { offen = true; assistent = true; int n = Ui.prefs(this).getInt("schritt", 0); geh(n == 2 ? this::sender : n == 3 ? this::home : n == 4 ? this::usb : this::willkommen); }
        else if ("apps".equals(s)) geh(this::apps);
        else if (Ui.prefs(this).contains("pin")) geh(() -> pin("PIN eingeben", "Nur für Adem", p -> { if (hash(p).equals(Ui.prefs(this).getString("pin", ""))) { offen = true; weg.clear(); seite = null; geh(this::menue); } else { Ui.toast(this, "Falsche PIN"); neu(); } }));
        else { offen = true; geh(this::menue); }
    }
    /** Sobald eine App dazukommt oder verschwindet, stimmt die offene App-Liste sofort wieder. */
    boolean appSeite; final BroadcastReceiver paketNeu = new BroadcastReceiver() { public void onReceive(Context c, Intent i) { if (appSeite && beiRueckkehr == null && !isFinishing()) neu(); } };
    @Override protected void onStart() { super.onStart(); IntentFilter f = new IntentFilter(Intent.ACTION_PACKAGE_ADDED); f.addAction(Intent.ACTION_PACKAGE_REMOVED); f.addDataScheme("package"); registerReceiver(paketNeu, f); }
    @Override protected void onResume() { super.onResume(); Ui.voll(this); if (beiRueckkehr != null) { Runnable r = beiRueckkehr; beiRueckkehr = null; r.run(); } }
    @Override protected void onStop() { super.onStop(); unregisterReceiver(paketNeu); if (server != null) { server.aus(); server = null; if (seite != null) beiRueckkehr = this::neu; } }

    void geh(Runnable s) { if (seite != null) weg.push(seite); knopf = null; zeig(s); }
    void zeig(Runnable s) { if (server != null) { server.aus(); server = null; } h.removeCallbacksAndMessages(null); seite = s; s.run(); }
    void neu() { View f = getCurrentFocus(); knopf = f instanceof Ui.Taste ? ((Ui.Taste) f).titel : null; zeig(seite); }
    void zurueck() { knopf = null; if (weg.isEmpty()) finish(); else zeig(weg.pop()); }
    @Override public void onBackPressed() { zurueck(); }

    // ---------- Bausteine ----------
    void blatt(String titel, String unter) { appSeite = false;
        w.removeAllViews(); LinearLayout v = new LinearLayout(this); v.setOrientation(LinearLayout.VERTICAL); v.setPadding(Ui.dp(this, 48), Ui.dp(this, 26), Ui.dp(this, 48), 0); v.setClipChildren(false); v.setClipToPadding(false); w.addView(v, new FrameLayout.LayoutParams(-1, -1));
        v.addView(Ui.text(this, titel, 32, Ui.TEXT, Ui.fett)); if (unter != null) v.addView(Ui.text(this, unter, 17, Ui.GRAU, Ui.normal), Ui.lp(this, -1, -2, 0, 2, 0, 0));
        roll = new ScrollView(this); roll.setVerticalScrollBarEnabled(false); roll.setClipToPadding(false); roll.setPadding(0, 0, 0, Ui.dp(this, 24)); roll.setFocusable(false); LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, 0, 1); rl.setMargins(-Ui.dp(this, 34), 0, -Ui.dp(this, 34), 0); v.addView(roll, rl);
        roll.addOnLayoutChangeListener((x, l, o, r, u, a, b, c, d) -> x.setClipBounds(new Rect(0, 0, r - l, u - o))); // gescrollte Karten bleiben unter der Überschrift
        inhalt = new LinearLayout(this); inhalt.setOrientation(LinearLayout.VERTICAL); inhalt.setClipChildren(false); inhalt.setClipToPadding(false); inhalt.setPadding(Ui.dp(this, 34), Ui.dp(this, 10), Ui.dp(this, 34), Ui.dp(this, 20)); roll.addView(inhalt);
    }
    Ui.Taste taste(int icon, String t, String u, Runnable r) {
        Ui.Taste k = new Ui.Taste(this, icon, t, u, true, r); inhalt.addView(k, Ui.lp(this, -1, u == null ? 62 : 72, -14, inhalt.getChildCount() > 0 && !(inhalt.getChildAt(inhalt.getChildCount() - 1) instanceof Ui.Taste) ? 10 : 0, -14, 0));
        if (inhalt.findFocus() == null || t.equals(knopf)) k.requestFocus(); return k;
    }
    void schritt(int n, String s) {
        LinearLayout z = new LinearLayout(this); z.setGravity(Gravity.CENTER_VERTICAL); TextView k = Ui.text(this, "" + n, 18, Ui.TEXT, Ui.fett); k.setGravity(Gravity.CENTER); GradientDrawable g = new GradientDrawable(); g.setColor(Ui.ROT); g.setShape(GradientDrawable.OVAL); k.setBackground(g);
        z.addView(k, Ui.lp(this, 34, 34, 0, 0, 16, 0)); z.addView(Ui.text(this, s, 20, Ui.TEXT, Ui.normal), new LinearLayout.LayoutParams(0, -2, 1)); inhalt.addView(z, Ui.lp(this, -1, -2, 0, 7, 0, 7));
    }
    void status(boolean gut, String s) { TextView t = Ui.text(this, (gut ? "✓  " : "") + s, 18, gut ? Ui.GRUEN : 0xFFFFC04D, Ui.halb); inhalt.addView(t, Ui.lp(this, -1, -2, 0, 8, 0, 10)); }
    void absatz(String s) { inhalt.addView(Ui.text(this, s, 18, Ui.GRAU, Ui.normal), Ui.lp(this, -1, -2, 0, 6, 0, 10)); }
    void auf(Intent i, String pfad) { beiRueckkehr = this::neu; try { startActivity(i); } catch (Exception e) { beiRueckkehr = null; Ui.toast(this, "Bitte von Hand öffnen: " + pfad); } }

    // ---------- Menü ----------
    void menue() {
        blatt("Was hast du vor?", "Wähle aus, dann führe ich dich Schritt für Schritt.");
        GridLayout g = new GridLayout(this); g.setColumnCount(2); g.setClipChildren(false); inhalt.addView(g, Ui.lp(this, -1, -2, -14, 0, -14, 0));
        punkt(g, R.drawable.i_sort, "Sender sortieren", "Bequem am Handy", () -> geh(() -> sortieren(null)));
        punkt(g, R.drawable.i_dish, "Sender suchen", "Sendersuchlauf starten", () -> geh(this::suchlauf));
        punkt(g, R.drawable.i_play, "Sender belegen", "App, YouTube oder Adresse je Sender", () -> geh(this::belegen));
        punkt(g, R.drawable.i_usb, "Apps installieren", "Play Store, Browser, Link oder USB-Stick", () -> geh(this::usb));
        punkt(g, R.drawable.i_remote, "Sender mit Fernbedienung sortieren", "Ohne Handy", () -> geh(this::fernbedienung));
        punkt(g, R.drawable.i_home, "Home-Taste einrichten", HomeKeyService.aktiv(this) ? "Ist aktiv" : "Noch nicht aktiv", () -> geh(this::home));
        punkt(g, R.drawable.i_tiles, "Tasten der Startseite ändern", "Andere App auswählen", () -> geh(this::kacheln));
        punkt(g, R.drawable.i_pen, "Begrüßung", "Unterschrift und Mehter-Klang", () -> geh(this::begruessung));
        punkt(g, R.drawable.i_tv, "Fernsehen: wie soll es laufen?", "Karte für die Original-TV-App", () -> geh(this::modus));
        punkt(g, R.drawable.i_lock, "PIN ändern", null, () -> geh(() -> neuePin(this::zurueck)));
        punkt(g, R.drawable.i_gear, "Einstellungen des Fernsehers", "WLAN, Bild, Ton", () -> auf(new Intent(Settings.ACTION_SETTINGS), "Einstellungen"));
        punkt(g, R.drawable.i_back, "Alten Startbildschirm öffnen", "Home-Taste bringt dich zurück", this::alterStart);
        punkt(g, R.drawable.i_check, "Fertig", "Zurück zur Startseite", this::finish);
    }
    void punkt(GridLayout g, int icon, String t, String u, Runnable r) {
        Ui.Taste k = new Ui.Taste(this, icon, t, u, true, r); GridLayout.LayoutParams p = new GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f)); p.width = 0; p.height = Ui.dp(this, 78); g.addView(k, p);
        if (g.getChildCount() == 1 || t.equals(knopf)) k.requestFocus();
    }

    // ---------- Sender belegen ----------
    void belegen() {
        blatt("Sender belegen", "Womit soll welcher Sender laufen? Sender auswählen und OK drücken.");
        List<Kanal> l = Sender.belegbar(this); Collections.sort(l, (a, b) -> Integer.compare(a.leer() ? 0 : a.belegt ? 1 : 2, b.leer() ? 0 : b.belegt ? 1 : 2)); for (Kanal k : l) taste(k.app() ? R.drawable.i_tiles : k.sat() ? R.drawable.i_dish : R.drawable.i_play, k.name, Sender.womit(this, k), () -> geh(() -> beleg(k.key)));
    }
    void beleg(String key) {
        Kanal k = null; for (Kanal x : Sender.belegbar(this)) if (x.key.equals(key)) k = x; if (k == null) { zurueck(); return; } final Kanal f = k;
        blatt(k.name, Sender.womit(this, k));
        taste(R.drawable.i_tiles, "App auswählen", "Zum Beispiel Kodi oder die App des Senders. OK auf dem Sender öffnet sie dann.", () -> geh(() -> belegApp(f)));
        if (Kodi.da(this)) taste(R.drawable.i_film, "Sender aus Kodi wählen", "Startet genau diesen Sender in Kodi", () -> geh(() -> belegKodi(f)));
        taste(R.drawable.i_pen, "YouTube-Link oder Internet-Adresse eingeben", "Hier am Fernseher", () -> geh(() -> belegText(f)));
        taste(R.drawable.i_sort, "Lieber am Handy eingeben", "QR-Code scannen, dann oben auf „Sender belegen“ tippen", () -> geh(() -> sortieren(null)));
        if (!k.leer()) taste(R.drawable.i_tv, "Testen", "Sender jetzt öffnen", () -> { List<Kanal> l = Sender.sichtbar(this); for (int i = 0; i < l.size(); i++) if (l.get(i).key.equals(key)) { startActivity(new Intent(this, HomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP).putExtra("waehle", i)); finish(); return; } Ui.toast(this, "Der Sender ist ausgeblendet"); });
        if (k.belegt) taste(R.drawable.i_back, "Zurück auf automatisch", "Deine Belegung entfernen", () -> { Sender.belege(this, key, ""); Ui.toast(this, "Wieder automatisch ✓"); zurueck(); });
    }
    void gemerkt(Kanal k, String q) { tastaturZu(); if (Sender.belege(this, k.key, q)) { Ui.toast(this, k.name + " gespeichert ✓"); zurueck(); } else Ui.toast(this, "Das ist keine gültige Adresse. Sie beginnt mit https:// oder @"); }
    // ---------- Sender aus Kodi ----------
    void belegKodi(Kanal k) {
        blatt(k.name + ": Sender aus Kodi", "Kodi wird gefragt …"); final Runnable hier = seite;
        new Thread(() -> { List<String> l = null; try { l = Kodi.liste(); } catch (Exception ignored) {} final List<String> f = l; h.post(() -> { if (seite != hier || isFinishing()) return; kodiListe(k, f); }); }).start();
    }
    void kodiListe(Kanal k, List<String> l) {
        if (l == null) { blatt(k.name + ": Sender aus Kodi", "Kodi muss dafür einmal gestartet sein"); taste(R.drawable.i_film, "Kodi starten und Sender holen", "Kodi öffnet sich kurz, danach geht es hier von selbst weiter", this::kodiHolen); return; }
        blatt(k.name + ": Sender aus Kodi", l.isEmpty() ? "In Kodi gibt es noch keine Favoriten und keine Fernsehsender" : "Deine Kodi-Favoriten und Kodi-Fernsehsender");
        for (String q : l) taste(Kodi.direkt(q) ? R.drawable.i_play : R.drawable.i_tiles, Kodi.name(q), Kodi.direkt(q) ? "Startet direkt" : "Ordner: öffnet sich nur, den Sender wählst du dort", () -> gemerkt(k, q));
        if (l.isEmpty()) { schritt(1, "In Kodi den gewünschten Sender markieren"); schritt(2, "OK lange gedrückt halten, „Zu Favoriten hinzufügen“ wählen"); schritt(3, "Hierher zurückkommen: „Ayarlar“, „Sender belegen“"); }
        taste(R.drawable.i_film, "Kodi öffnen", "Um dort einen Sender als Favorit zu merken", () -> Tv.oeffne(this, Tv.start(this, Kodi.PAKET)));
    }
    void kodiHolen() {
        beiRueckkehr = this::neu; if (!Tv.oeffne(this, Tv.start(this, Kodi.PAKET))) { beiRueckkehr = null; return; } final Context c = getApplicationContext();
        new Thread(() -> { long ende = SystemClock.elapsedRealtime() + 60000; while (SystemClock.elapsedRealtime() < ende && !Kodi.wach()) SystemClock.sleep(700); SystemClock.sleep(2500);
            new Handler(Looper.getMainLooper()).post(() -> { Context s = HomeKeyService.an != null ? HomeKeyService.an : c; try { s.startActivity(new Intent(s, SettingsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_NO_ANIMATION)); } catch (Exception ignored) {} }); }).start();
    }
    // ---------- Apps: holen und öffnen (Karte auf der Startseite, deshalb Türkisch) ----------
    static final String BROWSER = "com.phlox.tvwebbrowser", LADEN = "com.android.vending";
    void apps() {
        blatt("Uygulamalar", "Yeni uygulama yükle veya yüklü olanı aç"); appSeite = true;
        taste(R.drawable.i_tiles, "Google Play Store", "Uygulama bul ve yükle", () -> store("Bu televizyonda Play Store yok"));
        taste(R.drawable.i_pen, "Play Store'da ara", "Uygulamanın adını yaz", () -> geh(() -> suche(true)));
        String b = browser(); taste(R.drawable.i_globe, "İnternet tarayıcısı", b != null ? Tv.name(this, b) : "Önce Play Store'dan yüklenir", this::surfen);
        taste(R.drawable.i_usb, "Başka kaynaktan yükle", "Bağlantı, indirilenler veya USB bellek", () -> geh(this::usb));
        List<String> l = Tv.apps(this); l.remove(LADEN); Iterator<String> it = l.iterator(); while (it.hasNext()) if (technik(it.next())) it.remove(); if (l.isEmpty()) return;
        inhalt.addView(Ui.text(this, "Yüklü uygulamalar", 20, Ui.GRAU, Ui.halb), Ui.lp(this, -1, -2, 0, 18, 0, 0));
        for (String p : l) { Ui.Taste t = taste(R.drawable.i_tiles, Tv.name(this, p), null, () -> { beiRueckkehr = this::neu; if (!Tv.oeffne(this, Tv.start(this, p))) { beiRueckkehr = null; Ui.toast(this, "Uygulama açılamadı"); } }); t.bild = Tv.icon(this, p); }
    }
    /** Systemteile ohne Fernseh-Oberfläche, zum Beispiel der Fernbedienungsdienst. */
    boolean technik(String p) { try { return getPackageManager().getLeanbackLaunchIntentForPackage(p) == null && (getPackageManager().getApplicationInfo(p, 0).flags & ApplicationInfo.FLAG_SYSTEM) != 0; } catch (Exception e) { return true; } }
    void store(String fehlt) { beiRueckkehr = this::neu; if (!Tv.oeffne(this, Tv.start(this, LADEN))) { beiRueckkehr = null; Ui.toast(this, fehlt); } }
    void suche(boolean tr) {
        blatt(tr ? "Play Store'da ara" : "Im Play Store suchen", tr ? "Uygulamanın adını yaz, sonra “Ara”" : "Name der App eingeben, dann „Suchen“"); final EditText e = feld(tr ? "Örnek: Disney+" : "Zum Beispiel Disney+");
        e.setInputType(android.text.InputType.TYPE_CLASS_TEXT); e.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH | android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        Runnable los = () -> { String q = e.getText().toString().trim(); if (q.isEmpty()) { Ui.toast(this, tr ? "Önce bir ad yaz" : "Bitte zuerst einen Namen eingeben"); return; } tastaturZu(); markt("market://search?q=" + Uri.encode(q) + "&c=apps"); };
        e.setOnEditorActionListener((v, a, x) -> { if (x != null && x.getAction() != KeyEvent.ACTION_DOWN) return true; los.run(); return true; });
        taste(R.drawable.i_check, tr ? "Ara" : "Suchen", null, los); e.requestFocus();
    }
    /** Installierter Webbrowser. Apps, die nur ihre eigenen Seiten öffnen, zählen nicht. */
    String browser() {
        if (da(BROWSER)) return BROWSER;
        for (ResolveInfo r : getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.example.com/")).addCategory(Intent.CATEGORY_BROWSABLE), PackageManager.MATCH_ALL)) { String p = r.activityInfo.packageName; if (!p.contains("stub") && !Arrays.asList(Tv.VYPN).contains(p) && !p.equals(getPackageName()) && Tv.start(this, p) != null) return p; }
        return null;
    }
    void surfen() { String b = browser(); if (b == null) { laden(BROWSER); return; } beiRueckkehr = this::neu; if (!Tv.oeffne(this, Tv.start(this, b))) { beiRueckkehr = null; Ui.toast(this, "Der Browser ließ sich nicht öffnen"); } }
    // ---------- Neue App holen ----------
    void neueApp(Kanal k) {
        blatt("Neue App holen", "Danach zurück und die App für " + k.name + " auswählen");
        taste(R.drawable.i_tiles, "„" + k.name + "“ im Play Store suchen", "Dort auf „Installieren“ drücken", () -> markt("market://search?q=" + Uri.encode(k.name) + "&c=apps"));
        taste(R.drawable.i_tiles, "Google Play Store öffnen", "Selbst suchen", () -> { beiRueckkehr = this::neu; if (!Tv.oeffne(this, Tv.start(this, "com.android.vending"))) { beiRueckkehr = null; Ui.toast(this, "Kein Play Store auf diesem Fernseher"); } });
        taste(R.drawable.i_usb, "APK vom USB-Stick installieren", "Auch SmartTube und Kodi", () -> geh(this::usb));
        taste(R.drawable.i_pen, "APK über einen Link laden", "Direkter Link zur APK-Datei vom Hersteller", () -> geh(this::apkLink));
    }
    void markt(String u) { beiRueckkehr = this::neu; if (!Tv.oeffne(this, new Intent(Intent.ACTION_VIEW, Uri.parse(u)).setPackage("com.android.vending")) && !Tv.oeffne(this, new Intent(Intent.ACTION_VIEW, Uri.parse(u)))) { beiRueckkehr = null; Ui.toast(this, "Kein Play Store auf diesem Fernseher"); } }
    void apkLink() {
        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) { usb(); return; }
        blatt("APK über einen Link laden", "Der Link muss mit https:// beginnen"); final EditText e = feld("https://…/app.apk"); e.setOnEditorActionListener((v, a, x) -> { if (x != null && x.getAction() != KeyEvent.ACTION_DOWN) return true; apkLaden(e.getText().toString().trim()); return true; });
        taste(R.drawable.i_check, "Laden", null, () -> apkLaden(e.getText().toString().trim())); einfuegen(e); absatz("Nur Dateien direkt vom Hersteller laden. Seiten mit „Mod“- oder „Premium gratis“-Apps verteilen oft Schadsoftware."); e.requestFocus();
    }
    void apkLaden(String u) {
        if (!u.matches("(?i)https://[^\\s/]+\\.[^\\s]+")) { Ui.toast(this, "Das ist kein gültiger https-Link"); return; } tastaturZu();
        blatt("App wird geladen", Uri.parse(u).getHost()); final TextView t = Ui.text(this, "Verbindung wird aufgebaut …", 24, Ui.TEXT, Ui.halb); inhalt.addView(t, Ui.lp(this, -1, -2, 0, 20, 0, 20)); final Runnable hier = seite;
        new Thread(() -> { File z = new File(getCacheDir(), "link.apk"); try { java.net.HttpURLConnection c = holen(u); long g = c.getContentLength(), n = 0; int alt = -1;
            try (java.io.InputStream i = c.getInputStream(); java.io.FileOutputStream o = new java.io.FileOutputStream(z)) { byte[] b = new byte[65536]; int m; while ((m = i.read(b)) > 0) { if (seite != hier) return; o.write(b, 0, m); n += m; if (n > 500000000L) throw new Exception("Die Datei ist zu groß"); int p = g > 0 ? (int) (n * 100 / g) : (int) (n >> 20); if (p != alt) { alt = p; final String s = "Lädt … " + p + (g > 0 ? " %" : " MB"); h.post(() -> t.setText(s)); } } }
            PackageInfo p = getPackageManager().getPackageArchiveInfo(z.getPath(), 0); if (p == null) throw new Exception("Der Link führt nicht zu einer APK-Datei"); p.applicationInfo.sourceDir = p.applicationInfo.publicSourceDir = z.getPath(); final String name = getPackageManager().getApplicationLabel(p.applicationInfo) + " " + p.versionName;
            h.post(() -> { t.setText(name + "\nJetzt „Installieren“ bestätigen."); beiRueckkehr = this::zurueck; }); InstallReceiver.installiere(this, z);
        } catch (Exception e) { h.post(() -> { if (seite != hier) return; zurueck(); Ui.toast(this, e instanceof java.io.IOException ? "Laden hat nicht geklappt" : e.getMessage()); }); } finally { z.delete(); } }).start();
    }
    void tastaturZu() { android.view.inputmethod.InputMethodManager im = (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE); if (im != null) im.hideSoftInputFromWindow(w.getWindowToken(), 0); }
    EditText feld(String hinweis) {
        EditText e = new EditText(this); e.setSingleLine(); e.setTextColor(Ui.TEXT); e.setHintTextColor(Ui.GRAU); e.setHint(hinweis); e.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.d(this, 22)); e.setTypeface(Ui.normal); e.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI); e.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE | android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        GradientDrawable g = new GradientDrawable(); g.setColor(0x22FFFFFF); g.setCornerRadius(Ui.d(this, 14)); g.setStroke(Ui.dp(this, 2), 0x55FFFFFF); e.setBackground(g); e.setPadding(Ui.dp(this, 20), Ui.dp(this, 14), Ui.dp(this, 20), Ui.dp(this, 14)); inhalt.addView(e, Ui.lp(this, -1, -2, 0, 8, 0, 14)); return e;
    }
    void einfuegen(EditText e) { taste(R.drawable.i_pen, "Aus der Zwischenablage einfügen", null, () -> { android.content.ClipData d = ((android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).getPrimaryClip(); CharSequence t = d == null || d.getItemCount() == 0 ? null : d.getItemAt(0).coerceToText(this); if (t == null || t.length() == 0) Ui.toast(this, "Die Zwischenablage ist leer"); else { e.setText(t.toString().trim()); e.requestFocus(); } }); }
    void belegApp(Kanal k) { blatt(k.name + ": App auswählen", "Diese Apps sind auf dem Fernseher installiert"); taste(R.drawable.i_usb, "Neue App holen", "Play Store, APK vom USB-Stick oder Link", () -> geh(() -> neueApp(k))); for (String p : Tv.apps(this)) { Ui.Taste t = taste(R.drawable.i_tiles, Tv.name(this, p), null, () -> gemerkt(k, "app:" + p)); t.bild = Tv.icon(this, p); } }
    void belegText(Kanal k) {
        blatt(k.name + ": Adresse", "YouTube-Link, @Kanalname oder Videoadresse (.m3u8). Webseiten klappen nur bei manchen Sendern."); final EditText e = feld("https://… oder @kanal");
        if (k.belegt && !k.app() && !k.kodi()) e.setText(klar(k.url)); e.setOnEditorActionListener((v, a, x) -> { if (x != null && x.getAction() != KeyEvent.ACTION_DOWN) return true; gemerkt(k, e.getText().toString()); return true; });
        taste(R.drawable.i_check, "Speichern", null, () -> { if (e.getText().toString().trim().isEmpty()) { Ui.toast(this, "Erst eine Adresse eingeben"); e.requestFocus(); } else gemerkt(k, e.getText().toString()); });
        einfuegen(e);
        e.requestFocus();
    }
    static String klar(String q) { return q.startsWith("yt:!") ? "https://www.youtube.com/watch?v=" + q.substring(4) : q.startsWith("yt:@") ? q.substring(3) : q.startsWith("yt:") ? "https://www.youtube.com/channel/" + q.substring(3).split("/")[0] : q.startsWith("web:") ? q.substring(4) : q; }

    // ---------- Ersteinrichtung ----------
    void willkommen() {
        blatt("Willkommen, Adem", "Vier kurze Schritte, dann ist der Fernseher fertig."); schritt(1, "PIN für die Einstellungen festlegen"); schritt(2, "Erlauben, dass die Senderliste gelesen wird"); schritt(3, "Home-Taste auf LAGZERO TV legen"); schritt(4, "SmartTube und andere Apps installieren");
        taste(R.drawable.i_check, "Los geht’s", null, () -> geh(() -> neuePin(() -> geh(this::sender)))).haupt = true; taste(R.drawable.i_back, "Später", null, this::finish);
    }
    void merk(int n) { if (assistent) Ui.prefs(this).edit().putInt("schritt", n).apply(); }
    void sender() { merk(2);
        blatt("Senderliste lesen", assistent ? "Schritt 2 von 4" : null); int n = Sender.ausTv(this).size();
        if (!Sender.darfLesen(this)) { absatz("Damit LAGZERO TV die Satellitensender anzeigen kann, braucht es deine Erlaubnis. Tippe im nächsten Fenster auf „Zulassen“."); taste(R.drawable.i_check, "Erlaubnis geben", null, () -> requestPermissions(new String[]{Sender.RECHT}, 1)).haupt = true; }
        else if (n > 0) status(true, n + " Sender vom Fernseher gelesen"); else { status(false, "Der Fernseher gibt keine Satellitensender frei."); absatz("Kein Beinbruch: „Televizyon“ öffnet dann die Original-TV-App, TRT 1 läuft über das Internet. Falls noch kein Suchlauf gemacht wurde, hol ihn nach und schau danach hier noch einmal rein."); }
        if (assistent) taste(R.drawable.i_check, "Weiter", null, () -> geh(this::home));
    }
    @Override public void onRequestPermissionsResult(int c, String[] p, int[] g) {
        if (g.length > 0 && g[0] != PackageManager.PERMISSION_GRANTED && !shouldShowRequestPermissionRationale(p[0])) { Ui.toast(this, "Bitte unter „Berechtigungen“ erlauben"); auf(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())), "Einstellungen > Apps > LAGZERO TV > Berechtigungen"); }
        else neu();
    }
    void home() { merk(3);
        blatt("Home-Taste einrichten", assistent ? "Schritt 3 von 4" : null); boolean an = HomeKeyService.aktiv(this);
        if (an) { status(true, "Aktiv. Die Home-Taste öffnet LAGZERO TV."); boolean s = Ui.prefs(this).getBoolean("beimstart", true); if (!assistent) taste(R.drawable.i_tv, "Beim Einschalten LAGZERO TV zeigen: " + (s ? "An" : "Aus"), "Zum Umschalten OK drücken", () -> { Ui.prefs(this).edit().putBoolean("beimstart", !s).commit(); knopf = "Beim Einschalten LAGZERO TV zeigen: " + (!s ? "An" : "Aus"); zeig(seite); }); }
        else { boolean halb = HomeKeyService.eingeschaltet(this); if (halb) { final Runnable hier = seite; h.postDelayed(() -> { if (seite == hier && !isFinishing() && HomeKeyService.aktiv(this)) zeig(seite); }, 1500); }
            status(false, halb ? "Eingeschaltet, aber nicht verbunden: einmal aus- und wieder einschalten" : "Noch nicht aktiv"); schritt(1, direkteHilfen() ? "Unten auf „Einstellungen öffnen“ drücken" : "Unten auf „Einstellungen öffnen“, dann „Geräteeinstellungen“, dann „Bedienungshilfen“"); schritt(2, "Ganz unten „LAGZERO TV“ auswählen, einschalten und mit OK bestätigen"); schritt(3, "Mit der Zurück-Taste hierher zurückkommen"); taste(R.drawable.i_home, "Einstellungen öffnen", "Es werden keine Bildschirminhalte mitgelesen", this::hilfen).haupt = true; }
        if (assistent) taste(R.drawable.i_check, an ? "Weiter" : "Überspringen", null, () -> geh(this::usb));
    }
    /** Echte Seite der Bedienungshilfen, falls vorhanden. Android TV 11 hat dort nur einen leeren Platzhalter, dann über die Haupteinstellungen. */
    boolean direkteHilfen() { ComponentName c = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).resolveActivity(getPackageManager()); return c != null && !c.getPackageName().contains("stubs") && !c.getClassName().contains("Stub"); }
    void hilfen() { if (direkteHilfen()) auf(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS), "Einstellungen > Geräteeinstellungen > Bedienungshilfen"); else auf(new Intent(Settings.ACTION_SETTINGS), "Einstellungen"); }
    void fertig() { Ui.prefs(this).edit().putBoolean("eingerichtet", true).commit(); Ui.toast(this, "Alles eingerichtet ✓"); finish(); }

    // ---------- PIN ----------
    interface MitText { void ok(String s); }
    static String hash(String p) { try { byte[] d = java.security.MessageDigest.getInstance("SHA-256").digest(("lagzero-tv:" + p).getBytes("UTF-8")); return android.util.Base64.encodeToString(d, android.util.Base64.NO_WRAP); } catch (Exception e) { return p; } }
    void neuePin(Runnable danach) {
        pin("Neue PIN festlegen", assistent ? "Schritt 1 von 4: vier Ziffern, die du dir merkst" : "Vier Ziffern, die du dir merkst", a -> pin("PIN wiederholen", "Noch einmal dieselben vier Ziffern", b -> {
            if (a.equals(b)) { Ui.prefs(this).edit().putString("pin", hash(a)).commit(); Ui.toast(this, "PIN gespeichert ✓"); danach.run(); } else { Ui.toast(this, "Die PINs waren verschieden. Bitte noch einmal."); zeig(seite); } }));
    }
    String ein = "";
    void pin(String titel, String unter, MitText ok) {
        blatt(titel, unter); ein = ""; TextView p = Ui.text(this, "○ ○ ○ ○", 44, Ui.TEXT, Ui.fett); p.setGravity(Gravity.CENTER); inhalt.addView(p, Ui.lp(this, -1, -2, 0, 0, 0, 6));
        GridLayout g = new GridLayout(this); g.setColumnCount(3); g.setClipChildren(false); LinearLayout.LayoutParams l = Ui.lp(this, -2, -2, 0, 0, 0, 0); l.gravity = Gravity.CENTER_HORIZONTAL; inhalt.addView(g, l);
        tipp = z -> { if (z.equals("⌫")) { if (!ein.isEmpty()) ein = ein.substring(0, ein.length() - 1); } else if (ein.length() < 4) ein += z; StringBuilder s = new StringBuilder(); for (int i = 0; i < 4; i++) s.append(i > 0 ? " " : "").append(i < ein.length() ? "●" : "○"); p.setText(s); if (ein.length() == 4) { String e = ein; ein = ""; tipp = null; h.postDelayed(() -> ok.ok(e), 180); } };
        for (String z : new String[]{"1", "2", "3", "4", "5", "6", "7", "8", "9", "Zurück", "0", "⌫"}) {
            Zahl k = new Zahl(this, z); k.setOnClickListener(v -> { if (z.equals("Zurück")) zurueck(); else if (tipp != null) tipp.ok(z); }); GridLayout.LayoutParams q = new GridLayout.LayoutParams(); q.width = Ui.dp(this, 118); q.height = Ui.dp(this, 74); g.addView(k, q); if (z.equals("5")) k.requestFocus();
        }
    }
    MitText tipp;
    @Override public boolean onKeyDown(int k, KeyEvent e) { if (tipp != null && k >= KeyEvent.KEYCODE_0 && k <= KeyEvent.KEYCODE_9) { tipp.ok("" + (k - KeyEvent.KEYCODE_0)); return true; } return super.onKeyDown(k, e); }
    static class Zahl extends Ui.Taste {
        Zahl(Context c, String t) { super(c, 0, t, null, true, null); }
        @Override protected void onDraw(Canvas c) { float e = Ui.d(getContext(), 1); RectF r = new RectF(6 * e, 5 * e, getWidth() - 6 * e, getHeight() - 5 * e); Ui.taste(c, r, 14 * e, isFocused() || isPressed(), e, p); zeichne(c, titel, r.centerX(), r.centerY() + (titel.length() > 1 ? 6 : 9) * e, (titel.length() > 1 ? 17 : 26) * e, Ui.halb, isFocused() || isPressed() ? Ui.DUNKEL : Ui.TEXT, r.width() - 10 * e, true); }
    }

    // ---------- Sender sortieren am Handy ----------
    void sortieren(String schluessel) {
        if (!Sender.darfLesen(this)) { sender(); return; }
        blatt("Sender sortieren am Handy", "Handy und Fernseher müssen im selben WLAN sein.");
        try { server = new SortServer(this, schluessel != null && schluessel.matches("[a-z0-9]{12,40}") ? schluessel : SortServer.neuerSchluessel(), () -> h.post(() -> Ui.toast(this, "Neue Senderliste gespeichert ✓"))); } catch (Exception e) { status(false, "Konnte nicht starten: " + e.getMessage()); return; }
        String a = server.adresse(); if (a == null) { status(false, "Der Fernseher hat gerade kein WLAN."); taste(R.drawable.i_gear, "WLAN einrichten", null, () -> auf(new Intent(Settings.ACTION_WIFI_SETTINGS), "Einstellungen > Netzwerk")); return; }
        LinearLayout z = new LinearLayout(this); z.setGravity(Gravity.CENTER_VERTICAL); ImageView q = new ImageView(this); q.setImageBitmap(qr(a, Ui.dp(this, 270))); q.setBackgroundColor(-1); q.setContentDescription("QR-Code"); z.addView(q, Ui.lp(this, 270, 270, 0, 8, 40, 0));
        LinearLayout alt = inhalt; LinearLayout re = new LinearLayout(this); re.setOrientation(LinearLayout.VERTICAL); re.setClipChildren(false); inhalt = re; schritt(1, "Handy-Kamera öffnen und den QR-Code scannen"); schritt(2, "„Türkische Standardliste“ antippen oder Sender selbst ziehen"); schritt(3, "„Speichern“ antippen, fertig"); absatz("Klappt der Code nicht? Diese Adresse im Handy-Browser eingeben:\n" + a.replace("http://", "")); taste(R.drawable.i_check, "Fertig", null, this::zurueck); inhalt = alt;
        z.addView(re, new LinearLayout.LayoutParams(0, -2, 1)); z.setClipChildren(false); inhalt.addView(z);
    }
    static Bitmap qr(String s, int px) {
        try { Map<EncodeHintType, Object> m = new HashMap<>(); m.put(EncodeHintType.MARGIN, 2); BitMatrix b = new MultiFormatWriter().encode(s, BarcodeFormat.QR_CODE, px, px, m); int[] p = new int[px * px]; for (int y = 0; y < px; y++) for (int x = 0; x < px; x++) p[y * px + x] = b.get(x, y) ? 0xFF000000 : -1; return Bitmap.createBitmap(p, px, px, Bitmap.Config.ARGB_8888); } catch (Exception e) { return null; }
    }

    // ---------- Sender sortieren mit der Fernbedienung ----------
    void fernbedienung() { if (!Sender.darfLesen(this)) { sender(); return; } liste(0); }
    void liste(int fokus) {
        List<Kanal> l = Sender.alle(this); blatt("Sender sortieren", "OK drücken, dann die neue Platznummer eingeben.");
        LinearLayout v = (LinearLayout) roll.getParent(); v.removeView(roll);
        Ui.Taste tr = new Ui.Taste(this, R.drawable.i_sort, "Türkische Standardliste übernehmen", "TRT 1, Kanal D, ATV, Star TV, Show TV, Kanal 7 …", true, () -> { speichere(Sender.standard(l)); Ui.toast(this, "Türkische Sender stehen jetzt oben ✓"); liste(0); }); v.addView(tr, Ui.lp(this, -1, 74, -14, 4, -14, 2));
        ListView lv = new ListView(this); lv.setDivider(null); lv.setVerticalScrollBarEnabled(false); GradientDrawable g = new GradientDrawable(); g.setColor(0x33FFFFFF); g.setCornerRadius(Ui.d(this, 12)); g.setStroke(Ui.dp(this, 2), -1); final Drawable leer = new ColorDrawable(0); lv.setSelector(leer); lv.setOnFocusChangeListener((x, an) -> lv.setSelector(an ? g : leer)); v.addView(lv, new LinearLayout.LayoutParams(-1, 0, 1));
        lv.setAdapter(new BaseAdapter() { public int getCount() { return l.size(); } public Object getItem(int i) { return l.get(i); } public long getItemId(int i) { return i; }
            public View getView(int i, View c, ViewGroup p) { TextView t = c != null ? (TextView) c : Ui.text(SettingsActivity.this, "", 21, Ui.TEXT, Ui.halb); Kanal k = l.get(i); t.setText((i + 1) + "   " + k.name + (k.aus ? "   (ausgeblendet)" : k.sat() ? "" : "   · Internet")); t.setAlpha(k.aus ? .5f : 1); t.setPadding(Ui.dp(SettingsActivity.this, 18), Ui.dp(SettingsActivity.this, 9), 0, Ui.dp(SettingsActivity.this, 9)); return t; } });
        lv.setOnItemClickListener((a, x, i, id) -> geh(() -> platz(l, i))); if (fokus > 0) { lv.setSelection(fokus); lv.requestFocus(); } else tr.requestFocus();
    }
    void platz(List<Kanal> l, int i) {
        Kanal k = l.get(i); blatt(k.name, "Jetzt auf Platz " + (i + 1)); taste(R.drawable.i_sort, "Auf Platz 1 setzen", null, () -> schieb(l, i, 0)); if (i > 0) taste(R.drawable.i_sort, "Einen Platz nach oben", null, () -> schieb(l, i, i - 1)); if (i < l.size() - 1) taste(R.drawable.i_sort, "Einen Platz nach unten", null, () -> schieb(l, i, i + 1));
        taste(R.drawable.i_remote, "Platznummer eingeben", null, () -> { final EditText e = new EditText(this); e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER); new android.app.AlertDialog.Builder(this).setTitle("Neuer Platz für " + k.name).setView(e).setPositiveButton("OK", (d, x) -> { try { schieb(l, i, Math.max(1, Math.min(l.size(), Integer.parseInt(e.getText().toString().trim()))) - 1); } catch (NumberFormatException ignored) {} }).setNegativeButton("Abbrechen", null).show(); });
        taste(R.drawable.i_check, k.aus ? "Wieder einblenden" : "Ausblenden", null, () -> { k.aus = !k.aus; schieb(l, i, i); });
    }
    void schieb(List<Kanal> l, int von, int nach) { Kanal k = l.remove(von); l.add(nach, k); speichere(l); knopf = null; if (!weg.isEmpty()) weg.pop(); zeig(() -> liste(nach)); seite = this::fernbedienung; }
    void speichere(List<Kanal> l) { List<String> o = new ArrayList<>(), a = new ArrayList<>(); for (Kanal k : l) { o.add(k.key); if (k.aus) a.add(k.key); } Sender.speichern(this, o, a); }

    // ---------- Suchlauf ----------
    void suchlauf() {
        blatt("Sender suchen", "Der Suchlauf selbst läuft in der TV-App des Herstellers."); schritt(1, "Unten die TV-App öffnen"); schritt(2, "Dort Menü oder Einstellungen, dann „Kanäle“ oder „Kanalsuche“"); schritt(3, "Satellit „Türksat 42° Ost“ wählen, am DiSEqC-Schalter Eingang A oder B"); schritt(4, "Nur freie Sender suchen, danach hierher zurück und sortieren");
        absatz("Achtung: Ein neuer Suchlauf kann die alte Liste im Fernseher löschen."); taste(R.drawable.i_tv, "TV-App öffnen", null, () -> { beiRueckkehr = this::neu; if (!Tv.tvApp(this, null)) { beiRueckkehr = null; Ui.toast(this, "Keine TV-App gefunden. Bitte unter „Tasten der Startseite ändern“ auswählen."); } }).haupt = true;
        taste(R.drawable.i_gear, "Einstellungen des Fernsehers öffnen", "Falls die Kanalsuche dort liegt", () -> auf(new Intent(Settings.ACTION_SETTINGS), "Einstellungen")); taste(R.drawable.i_sort, "Fertig gesucht, jetzt sortieren", null, () -> geh(() -> sortieren(null)));
    }

    // ---------- USB ----------
    void usb() { merk(4);
        blatt("Apps installieren", assistent ? "Schritt 4 von 4" : null); appSeite = true;
        if (!assistent) {
            taste(R.drawable.i_tiles, "Google Play Store öffnen", "Apps suchen und installieren", () -> store("Kein Play Store auf diesem Fernseher"));
            taste(R.drawable.i_pen, "Im Play Store suchen", "Name der App eingeben", () -> geh(() -> suche(false)));
            String b = browser(); taste(R.drawable.i_globe, b != null ? "Webbrowser öffnen" : "Webbrowser TV Bro im Play Store öffnen", b != null ? Tv.name(this, b) + " · geladene APKs erscheinen danach hier" : "Danach hier starten", this::surfen);
        }
        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) { absatz("Einmalig nötig: Der Fernseher muss LAGZERO TV erlauben, Apps zu installieren."); schritt(1, "Unten auf „Erlauben“ drücken"); schritt(2, "„LAGZERO TV“ einschalten"); schritt(3, "Mit der Zurück-Taste hierher zurück"); taste(R.drawable.i_check, "Erlauben", null, () -> auf(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName())), "Einstellungen > Apps > Sicherheit > Unbekannte Quellen")).haupt = true; }
        else {
            if (!assistent) taste(R.drawable.i_pen, "APK über einen Link laden", "Direkter Link zur APK-Datei, beginnt mit https://", () -> geh(this::apkLink));
            boolean st = da("org.smarttube.stable") || da("org.smarttube.beta");
            taste(R.drawable.i_play, st ? "SmartTube ist installiert ✓" : "SmartTube aus dem Internet laden", st ? "Zum Aktualisieren OK drücken" : "Direkt vom Entwickler, rund 35 MB, Echtheit wird geprüft", this::smarttube);
            boolean ko = da("org.xbmc.kodi"); taste(R.drawable.i_film, ko ? "Kodi ist installiert ✓" : "Kodi im Play Store öffnen", ko ? null : "Dort auf „Installieren“ drücken", () -> laden("org.xbmc.kodi"));
            if (stickLesbar()) {
                List<File> f = apks(); if (f.isEmpty()) absatz("Keine APK gefunden, weder in den Downloads noch auf einem Stick. Stick einstecken, zehn Sekunden warten und neu suchen.");
                for (File x : f) { PackageInfo p = getPackageManager().getPackageArchiveInfo(x.getPath(), 0); String n = x.getName(), u = Math.round(x.length() / 1048576f) + " MB"; Drawable d = null; if (p != null) { p.applicationInfo.sourceDir = p.applicationInfo.publicSourceDir = x.getPath(); n = getPackageManager().getApplicationLabel(p.applicationInfo).toString(); u = (x.getPath().startsWith(Environment.getExternalStorageDirectory().getPath()) ? "Heruntergeladen" : "Vom Stick") + " · Version " + p.versionName + " · " + u + (da(p.packageName) ? " · schon installiert" : ""); d = getPackageManager().getApplicationIcon(p.applicationInfo); }
                    Ui.Taste k = taste(R.drawable.i_usb, n, u, () -> { Ui.toast(this, "Wird vorbereitet …"); beiRueckkehr = this::neu; new Thread(() -> { try { InstallReceiver.installiere(this, x); } catch (Exception e) { h.post(() -> Ui.toast(this, "Hat nicht geklappt: " + e.getMessage())); } }).start(); }); k.bild = d; }
                taste(R.drawable.i_usb, "Downloads und Stick neu durchsuchen", null, this::neu);
            } else if (Build.VERSION.SDK_INT < 30 || new Intent("android.settings.MANAGE_APP_ALL_FILES_ACCESS_PERMISSION", Uri.parse("package:" + getPackageName())).resolveActivity(getPackageManager()) != null)
                taste(R.drawable.i_usb, "Apps aus Downloads und vom USB-Stick zeigen", "Einmal „LAGZERO TV“ einschalten, dann zurück", () -> { if (Build.VERSION.SDK_INT < 30) requestPermissions(new String[]{"android.permission.READ_EXTERNAL_STORAGE"}, 2); else auf(new Intent("android.settings.MANAGE_APP_ALL_FILES_ACCESS_PERMISSION", Uri.parse("package:" + getPackageName())), "Einstellungen > Apps > Zugriff auf alle Dateien"); });
            else { boolean x = da("com.lonelycatgames.Xplore"); taste(R.drawable.i_usb, x ? "Stick mit X-plore öffnen" : "Dateimanager X-plore im Play Store öffnen", "Andere Apps vom Stick: dort die APK-Datei antippen", () -> { if (x) { beiRueckkehr = this::neu; Tv.oeffne(this, Tv.start(this, "com.lonelycatgames.Xplore")); } else laden("com.lonelycatgames.Xplore"); }); }
        }
        if (assistent) taste(R.drawable.i_check, "Einrichtung abschließen", null, this::fertig);
    }
    boolean stickLesbar() { return Build.VERSION.SDK_INT >= 30 ? Environment.isExternalStorageManager() : checkSelfPermission("android.permission.READ_EXTERNAL_STORAGE") == PackageManager.PERMISSION_GRANTED; }
    void laden(String p) { beiRueckkehr = this::neu; if (!Tv.oeffne(this, new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + p)))) { beiRueckkehr = null; Ui.toast(this, "Der Play Store ließ sich nicht öffnen"); } }

    /** Fingerabdruck der Entwickler-Unterschrift. Ende 2025 gab es manipulierte Ausgaben mit dem alten Schlüssel. */
    static final String SMARTTUBE_ECHT = "109735aa24fe85e2e1623ebb3b1ecc4bf4263f4c6374e4411d646bfa2eda482a";
    void smarttube() {
        blatt("SmartTube wird geladen", "Direkt von der Seite des Entwicklers"); TextView t = Ui.text(this, "Verbindung wird aufgebaut …", 24, Ui.TEXT, Ui.halb); inhalt.addView(t, Ui.lp(this, -1, -2, 0, 20, 0, 20)); final Runnable hier = seite; beiRueckkehr = this::neu;
        new Thread(() -> { File z = new File(getCacheDir(), "smarttube.apk"); try {
            String j = new String(SortServer.alles(holen("https://api.github.com/repos/yuliskov/SmartTube/releases?per_page=20").getInputStream()), "UTF-8"), u = null; org.json.JSONArray r = new org.json.JSONArray(j);
            for (int i = 0; i < r.length() && u == null; i++) { org.json.JSONArray a = r.getJSONObject(i).getJSONArray("assets"); for (int k = 0; k < a.length(); k++) if (a.getJSONObject(k).getString("name").matches("SmartTube_stable_.*_universal\\.apk")) u = a.getJSONObject(k).getString("browser_download_url"); }
            if (u == null) throw new Exception("Keine Ausgabe gefunden");
            java.net.HttpURLConnection c = holen(u); long g = c.getContentLength(), n = 0; int alt = -1; try (java.io.InputStream i = c.getInputStream(); java.io.FileOutputStream o = new java.io.FileOutputStream(z)) { byte[] b = new byte[65536]; int m; while ((m = i.read(b)) > 0) { o.write(b, 0, m); n += m; int p = g > 0 ? (int) (n * 100 / g) : 0; if (p != alt) { alt = p; h.post(() -> t.setText("Lädt … " + p + " %")); } } }
            if (!SMARTTUBE_ECHT.equals(fingerabdruck(z))) throw new Exception("Die Echtheitsprüfung ist fehlgeschlagen. Nichts wurde installiert.");
            h.post(() -> t.setText("Echt ✓  Jetzt am Fernseher „Installieren“ bestätigen.")); InstallReceiver.installiere(this, z);
            h.postDelayed(() -> { if (seite == hier && !isFinishing()) neu(); }, 6000);
        } catch (Exception e) { h.post(() -> { neu(); Ui.toast(this, e instanceof java.io.IOException ? "Kein Internet oder Download abgebrochen" : e.getMessage()); }); } finally { z.delete(); } }).start();
    }
    static java.net.HttpURLConnection holen(String u) throws java.io.IOException { java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(u).openConnection(); c.setConnectTimeout(15000); c.setReadTimeout(20000); c.setRequestProperty("User-Agent", "LAGZERO-TV"); if (c.getResponseCode() != 200) throw new java.io.IOException("HTTP " + c.getResponseCode()); return c; }
    String fingerabdruck(File f) throws Exception {
        android.content.pm.Signature[] s; if (Build.VERSION.SDK_INT >= 28) { PackageInfo p = getPackageManager().getPackageArchiveInfo(f.getPath(), PackageManager.GET_SIGNING_CERTIFICATES); s = p == null || p.signingInfo == null || p.signingInfo.hasMultipleSigners() ? null : p.signingInfo.getApkContentsSigners(); } else { PackageInfo p = getPackageManager().getPackageArchiveInfo(f.getPath(), PackageManager.GET_SIGNATURES); s = p == null ? null : p.signatures; }
        if (s == null || s.length != 1) return ""; StringBuilder b = new StringBuilder(); for (byte x : java.security.MessageDigest.getInstance("SHA-256").digest(s[0].toByteArray())) b.append(String.format("%02x", x)); return b.toString();
    }
    boolean da(String p) { try { getPackageManager().getPackageInfo(p, 0); return true; } catch (Exception e) { return false; } }
    List<File> apks() {
        LinkedHashSet<File> orte = new LinkedHashSet<>(); File[] s = new File("/storage").listFiles(); if (s != null) orte.addAll(Arrays.asList(s)); for (File f : getExternalFilesDirs(null)) if (f != null) { String p = f.getPath(); int i = p.indexOf("/Android/"); if (i > 0) orte.add(new File(p.substring(0, i))); } orte.add(Environment.getExternalStorageDirectory());
        LinkedHashMap<String, File> r = new LinkedHashMap<>(); for (File o : orte) such(o, 0, r); List<File> l = new ArrayList<>(r.values()); Collections.sort(l, (a, b) -> a.getName().compareToIgnoreCase(b.getName())); return l;
    }
    void such(File o, int tief, Map<String, File> r) { File[] l = o.listFiles(); if (l == null || tief > 4 || r.size() > 60) return; for (File f : l) { if (f.getName().startsWith(".") || f.getName().equals("Android")) continue; if (f.isDirectory()) such(f, tief + 1, r); else if (f.getName().toLowerCase(Locale.ROOT).endsWith(".apk")) r.put(f.getName() + f.length(), f); } }

    // ---------- Rest ----------
    void kacheln() {
        blatt("Tasten der Startseite ändern", "Welche Taste soll eine andere App öffnen?"); String[][] k = {{"tv", "Televizyon (Original-TV-App)"}, {"smarttube", "SmartTube"}, {"kodi", "Kodi"}, {"vypn", "VYPN"}};
        for (String[] x : k) { String p = Ui.prefs(this).getString("kachel_" + x[0], null); taste(R.drawable.i_tiles, x[1], (x[0].equals("tv") || Tv.zeigen(this, x[0]) ? "" : "Ausgeblendet · ") + (p == null ? "Standard" : "Öffnet jetzt: " + Tv.name(this, p)), () -> geh(() -> waehle(x[0], x[1]))); }
    }
    void waehle(String id, String name) {
        blatt(name, "Welche App soll sich öffnen?"); boolean an = Tv.zeigen(this, id);
        if (!id.equals("tv")) taste(an ? R.drawable.i_back : R.drawable.i_check, an ? "Taste ausblenden" : "Taste einblenden", an ? "Verschwindet von der Startseite" : "Ist gerade nicht auf der Startseite", () -> { Ui.prefs(this).edit().putBoolean("zeigen_" + id, !an).commit(); Ui.toast(this, "Gespeichert ✓"); zurueck(); }); taste(R.drawable.i_check, "Standard", "Automatisch die passende App", () -> { Ui.prefs(this).edit().remove("kachel_" + id).commit(); zurueck(); });
        for (String p : Tv.apps(this)) { Ui.Taste k = taste(R.drawable.i_tiles, Tv.name(this, p), null, () -> { Ui.prefs(this).edit().putString("kachel_" + id, p).commit(); Ui.toast(this, "Gespeichert ✓"); zurueck(); }); k.bild = Tv.icon(this, p); }
    }
    static String kname(int s) { return s == Klang.AUS ? "Aus" : s == Klang.LEISE ? "Leise" : "Normal"; }
    void begruessung() {
        blatt("Begrüßung", null); boolean an = Ui.prefs(this).getBoolean("intro", true); taste(R.drawable.i_play, "Jetzt ansehen", null, () -> { IntroView[] i = new IntroView[1]; i[0] = new IntroView(this, () -> { w.removeView(i[0]); neu(); }); w.addView(i[0], new FrameLayout.LayoutParams(-1, -1)); i[0].requestFocus(); });
        taste(R.drawable.i_pen, "Beim Einschalten zeigen: " + (an ? "An" : "Aus"), "Zum Umschalten OK drücken", () -> { Ui.prefs(this).edit().putBoolean("intro", !an).commit(); knopf = "Beim Einschalten zeigen: " + (!an ? "An" : "Aus"); zeig(seite); });
        final int ks = Klang.stufe(this), kn = ks == Klang.NORMAL ? Klang.LEISE : ks == Klang.LEISE ? Klang.AUS : Klang.NORMAL; taste(R.drawable.i_tv, "Mehter-Klang: " + kname(ks), "Immer gleich laut, egal wie der Fernseher eingestellt ist. Zum Umschalten OK drücken", () -> { Ui.prefs(this).edit().putInt("klang", kn).commit(); knopf = "Mehter-Klang: " + kname(kn); zeig(seite); });
    }
    void modus() {
        String m = Ui.prefs(this).getString("tvmodus", "auto"); blatt("Fernsehen: wie soll es laufen?", "Unten in der Leiste gibt es dafür die Karte „Televizyon“."); String[][] x = {{"auto", "Automatisch (empfohlen)", "Zusatz-Karte für die Original-TV-App nur, wenn die Satellitensender nicht lesbar sind"}, {"eigen", "Ohne Original-TV-App", "Karte nie zeigen"}, {"app", "Mit Original-TV-App", "Karte „Televizyon“ immer als erste zeigen"}};
        for (String[] y : x) { Ui.Taste t = taste(y[0].equals(m) ? R.drawable.i_check : R.drawable.i_tv, y[1], y[2], () -> { Ui.prefs(this).edit().putString("tvmodus", y[0]).commit(); neu(); }); if (y[0].equals(m)) t.iconFarbe = Ui.GRUEN; }
        boolean app = "app".equals(Ui.prefs(this).getString("satweg", "")); taste(R.drawable.i_dish, "Wenn ein Sat-Sender kein Bild zeigt: " + (app ? "Original-TV-App" : "Internet-Stream"), "Zum Umschalten OK drücken", () -> { Ui.prefs(this).edit().putString("satweg", app ? "" : "app").commit(); knopf = "Wenn ein Sat-Sender kein Bild zeigt: " + (!app ? "Original-TV-App" : "Internet-Stream"); zeig(seite); });
    }
    void alterStart() {
        List<ResolveInfo> l = Tv.andereHome(this); if (l.isEmpty()) { Ui.toast(this, "Kein anderer Startbildschirm vorhanden"); return; } HomeKeyService.frei = SystemClock.elapsedRealtime() + 600000; ActivityInfo a = l.get(0).activityInfo;
        Tv.oeffne(this, new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setComponent(new ComponentName(a.packageName, a.name)));
    }
}
