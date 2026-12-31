package de.lagzero.tv;

import android.animation.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;

/** Startseite: Das Fernsehbild läuft immer weiter, unten schiebt sich eine Leiste mit großen Karten darüber. Alles auf Türkisch. */
public class HomeActivity extends PlayerActivity {
    static boolean introGezeigt, vorne; static final Locale TR = new Locale("tr", "TR"); static final long WARTEN = 20000;
    FrameLayout decke; LinearLayout reihe; HorizontalScrollView schieber; TextView uhr, datum, nummer, sender; Pfeil links, rechts; IntroView intro; final List<Karte> karten = new ArrayList<>(); boolean offen, listeGleich, still; View gedrueckt; int fokus; String stand = "";
    final Runnable tick = new Runnable() { public void run() { zeit(); h.postDelayed(this, 60000 - System.currentTimeMillis() % 60000 + 50); } };
    final Runnable ruhe = () -> { if (nachricht.getText().length() == 0) leisteZu(); else wach(); };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); decke = new FrameLayout(this); decke.setVisibility(View.GONE); decke.setClipChildren(false);
        decke.setBackground(new Schatten()); w.addView(decke, w.indexOfChild(leiste), new FrameLayout.LayoutParams(-1, -1));
        // oben: Marke und Uhr
        // Marke rechts neben der Uhr: oben links steht bei fast allen Sendern das Senderlogo.
        FrameLayout.LayoutParams kp = new FrameLayout.LayoutParams(Ui.dp(this, 260), Ui.dp(this, 100), Gravity.TOP | Gravity.END); kp.rightMargin = Ui.dp(this, 262); decke.addView(new Kopf(this), kp);
        LinearLayout z = new LinearLayout(this); z.setOrientation(LinearLayout.VERTICAL); z.setGravity(Gravity.END);
        uhr = Ui.text(this, "", 46, -1, Ui.halb); uhr.setIncludeFontPadding(false); datum = Ui.text(this, "", 18, 0xFFDDE1E8, Ui.normal); z.addView(uhr); z.addView(datum); uhr.setGravity(Gravity.END); datum.setGravity(Gravity.END); datum.setSingleLine(); schatten(uhr); schatten(datum);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END); p.setMargins(0, Ui.dp(this, 28), Ui.dp(this, 48), 0); decke.addView(z, p);
        // darüber: was gerade läuft
        LinearLayout s = new LinearLayout(this); s.setGravity(Gravity.CENTER_VERTICAL); nummer = Ui.text(this, "", 24, -1, Ui.fett); nummer.setGravity(Gravity.CENTER); GradientDrawable r = new GradientDrawable(); r.setColor(Ui.ROT); r.setCornerRadius(Ui.d(this, 10)); nummer.setBackground(r); nummer.setMinWidth(Ui.dp(this, 48)); nummer.setPadding(Ui.dp(this, 10), Ui.dp(this, 5), Ui.dp(this, 10), Ui.dp(this, 5));
        sender = Ui.text(this, "", 36, -1, Ui.fett); schatten(sender); sender.setSingleLine(); sender.setMaxWidth(Ui.dp(this, 290)); sender.setEllipsize(android.text.TextUtils.TruncateAt.END); s.addView(nummer, Ui.lp(this, -2, -2, 0, 0, 16, 0)); s.addView(sender);
        p = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START); p.setMargins(Ui.dp(this, 48), 0, 0, Ui.dp(this, 206)); decke.addView(s, p);
        TextView hilfe = Ui.text(this, "▲▼ Kanal     OK Seç     Geri Tam ekran", 16, 0xFFDDE1E8, Ui.normal); schatten(hilfe); p = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END); p.setMargins(0, 0, Ui.dp(this, 48), Ui.dp(this, 214)); decke.addView(hilfe, p);
        // unten: die Leiste
        schieber = new HorizontalScrollView(this); schieber.setHorizontalScrollBarEnabled(false); schieber.setClipChildren(false); schieber.setClipToPadding(false); schieber.setFocusable(false); schieber.setSmoothScrollingEnabled(true); schieber.setOverScrollMode(View.OVER_SCROLL_NEVER);
        reihe = new LinearLayout(this); reihe.setClipChildren(false); reihe.setClipToPadding(false); reihe.setPadding(Ui.dp(this, 34), Ui.dp(this, 30), Ui.dp(this, 34), Ui.dp(this, 30)); reihe.setGravity(Gravity.BOTTOM); schieber.addView(reihe, new ViewGroup.LayoutParams(-2, -1)); reihe.addOnLayoutChangeListener((v, a1, a2, a3, a4, a5, a6, a7, a8) -> { if (a3 - a1 != a7 - a5) schieber.post(() -> mitte(false)); });
        decke.addView(schieber, new FrameLayout.LayoutParams(-1, Ui.dp(this, 206), Gravity.BOTTOM));
        schieber.setOnGenericMotionListener((v, e) -> { if (e.getAction() != MotionEvent.ACTION_SCROLL) return false; float d = e.getAxisValue(MotionEvent.AXIS_VSCROLL); if (d != 0) huepf(d < 0 ? 1 : -1); return true; }); // Mausrad
        // Pfeile für Maus und Finger, mittig über den Karten
        links = new Pfeil(this, -1); rechts = new Pfeil(this, 1); int g = Ui.dp(this, 46);
        for (Pfeil f : new Pfeil[]{links, rechts}) { p = new FrameLayout.LayoutParams(g, g, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL); p.bottomMargin = Ui.dp(this, 192); decke.addView(f, p); f.setTranslationX(f.wohin * Ui.d(this, 32)); }
        // Maus oder Finger auf dem Bild: Leiste holen, noch einmal: wieder weg
        w.setOnClickListener(v -> { if (intro != null) return; if (leiste.getVisibility() == View.VISIBLE) zu(); else if (offen) leisteZu(); else leisteAuf(); });
        if (!introGezeigt) intro();
        introGezeigt = true;
    }
    static void schatten(TextView t) { t.setShadowLayer(8, 0, 2, 0xB0000000); }

    /** Senderliste neu laden, falls sich in den Einstellungen etwas geändert hat. */
    void frisch() {
        String neu = Ui.prefs(this).getString("ordnung", "") + Ui.prefs(this).getString("aus", "") + Ui.prefs(this).getString("eigene", "") + Ui.prefs(this).getString("quellen", "") + Sender.darfLesen(this); if (!neu.equals(stand)) { stand = neu; laden(null); }
    }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); frisch(); int t = i.getIntExtra("taste", 0); if (i.hasExtra("waehle") && intro == null) { zu(); leisteSofortZu(); still = true; waehle(i.getIntExtra("waehle", 0)); } else if (t == 9 && intro == null) listeGleich = true; else if (Math.abs(t) == 1 && intro == null) { zu(); leisteSofortZu(); still = true; weiter(t); } else if (i.getBooleanExtra("intro", false)) intro(); else if (intro == null) { zu(); leisteAuf(); } }
    void intro() {
        if (intro != null || !Ui.prefs(this).getBoolean("intro", true)) return;
        stopp(); sag(""); info.setVisibility(View.GONE); leisteSofortZu();
        intro = new IntroView(this, () -> { if (intro == null) return; View v = intro; intro = null; v.animate().alpha(0).setDuration(450).withEndAction(() -> w.removeView(v)).start(); los(); });
        w.addView(intro, new FrameLayout.LayoutParams(-1, -1)); intro.requestFocus();
    }
    boolean ersteinrichtung() { if (!vorne || Ui.prefs(this).getBoolean("eingerichtet", false)) return false; startActivity(new Intent(this, SettingsActivity.class).putExtra("seite", "start")); return true; }
    /** Bild starten und Leiste zeigen. */
    void los() { if (ersteinrichtung()) return; if (still) { still = false; return; } if (laeuft && mp == null && tv == null && web == null) { gewollt = false; if (!alle.isEmpty() && alle.get(pos).fremd()) laden(null); starte(pos); } if (listeGleich) { listeGleich = false; auf(); } else leisteAuf(); }
    @Override void auf() { leisteSofortZu(); super.auf(); }

    @Override protected void onResume() {
        super.onResume(); vorne = true; HomeKeyService.ytEnde(); Ui.voll(this); zeit(); h.removeCallbacks(tick); h.post(tick);
        frisch();
        kartenBauen(); if (intro == null) los();
    }
    @Override protected void onPause() { super.onPause(); vorne = false; h.removeCallbacks(tick); h.removeCallbacks(ruhe); }

    void zeit() { Date d = new Date(); uhr.setText(new SimpleDateFormat("HH:mm", TR).format(d)); datum.setText(new SimpleDateFormat("d MMMM EEEE", TR).format(d)); }
    @Override void senderInfo() { nummer.setText("" + (pos + 1)); sender.setText(alle.get(pos).name); info.setVisibility(offen ? View.GONE : View.VISIBLE); }
    @Override void sag(String s) { super.sag(s); if (nachricht != null) nachricht.setTranslationY(offen ? -Ui.d(this, 60) : 0); }

    // ---------- Leiste ----------
    void leisteAuf() {
        if (intro != null) return; info.setVisibility(View.GONE); if (!alle.isEmpty()) { nummer.setText("" + (pos + 1)); sender.setText(alle.get(pos).name); }
        if (!offen) { offen = true; decke.setVisibility(View.VISIBLE); decke.animate().cancel(); decke.setAlpha(0); decke.animate().alpha(1).setDuration(180).withEndAction(null).start(); schieber.setTranslationY(Ui.d(this, 150)); schieber.animate().translationY(0).setDuration(300).setInterpolator(new DecelerateInterpolator(2)).start(); nachricht.setTranslationY(-Ui.d(this, 60)); }
        if (!karten.isEmpty()) karten.get(Math.min(fokus, karten.size() - 1)).requestFocus(); wach();
    }
    void leisteZu() { if (!offen) return; offen = false; h.removeCallbacks(ruhe); nachricht.setTranslationY(0); schieber.animate().translationY(Ui.d(this, 150)).setDuration(220).start(); decke.animate().alpha(0).setDuration(220).withEndAction(() -> { if (!offen) decke.setVisibility(View.GONE); }).start(); w.requestFocus(); }
    void leisteSofortZu() { offen = false; h.removeCallbacks(ruhe); decke.animate().cancel(); decke.setVisibility(View.GONE); }
    /** Ohne Tastendruck verschwindet die Leiste von selbst. Läuft kein Bild, bleibt sie stehen. */
    void wach() { h.removeCallbacks(ruhe); h.postDelayed(ruhe, WARTEN); }

    /** Ausgewählte Karte in die Mitte schieben. */
    void mitte(boolean weich) { if (karten.isEmpty()) return; View k = karten.get(Math.min(fokus, karten.size() - 1)); if (k.getWidth() == 0) return; int x = Math.max(0, k.getLeft() + k.getWidth() / 2 - schieber.getWidth() / 2); if (weich) schieber.smoothScrollTo(x, 0); else schieber.scrollTo(x, 0); }

    /** Eine Karte nach links oder rechts. */
    boolean huepf(int wohin) { wach(); int n = fokus + wohin; if (n < 0 || n >= karten.size()) return false; (wohin < 0 ? links : rechts).blinken(); karten.get(n).requestFocus(); return true; }

    String gebaut = "";
    void kartenBauen() {
        String m = Ui.prefs(this).getString("tvmodus", "auto"); boolean sat = !Sender.ausTv(this).isEmpty(); StringBuilder g = new StringBuilder(m + sat + alle.size());
        String[] ids = {"smarttube", "kodi", "vypn"}; String[][] pk = {Tv.SMARTTUBE, Tv.KODI, Tv.VYPN}; for (int i = 0; i < 3; i++) g.append(Tv.zeigen(this, ids[i])).append(Tv.paket(this, ids[i], pk[i])).append(Ui.prefs(this).contains("kachel_" + ids[i]));
        if (g.toString().equals(gebaut)) return; gebaut = g.toString(); // nichts geändert: Karten und Auswahl bleiben stehen
        karten.clear(); reihe.removeAllViews();
        if (m.equals("app") || (m.equals("auto") && !sat)) karte(R.drawable.karte_tv, "Televizyon", "Uydu kanalları", () -> { if (!Tv.tvApp(this, null)) Ui.toast(this, "Televizyon uygulaması bulunamadı"); });
        karte(R.drawable.karte_kanallar, "Kanallar", alle.size() + " kanal", () -> { leisteZu(); auf(); });
        karte(R.drawable.karte_trt, "TRT 1", "Canlı yayın", () -> { Kanal k = Sender.trt1(this); int n = -1; for (int i = 0; k != null && i < alle.size(); i++) if (alle.get(i).key.equals(k.key)) n = i; if (n >= 0) { waehle(n); leisteZu(); } else Ui.toast(this, "TRT 1 listede yok"); });
        app("smarttube", R.drawable.karte_video, "SmartTube", "Videolar", Tv.SMARTTUBE); app("kodi", R.drawable.karte_kodi, "Kodi", "Film ve dizi", Tv.KODI); app("vypn", R.drawable.karte_vypn, "VYPN", "Güvenli internet", Tv.VYPN);
        karte(R.drawable.karte_apps, "Uygulamalar", "Yükle ve aç", () -> startActivity(new Intent(this, SettingsActivity.class).putExtra("seite", "apps")));
        karte(R.drawable.karte_ayarlar, "Ayarlar", "Sadece Adem", () -> startActivity(new Intent(this, SettingsActivity.class)));
        if (offen && !karten.isEmpty()) reihe.post(() -> { if (offen && !karten.isEmpty()) karten.get(Math.min(fokus, karten.size() - 1)).requestFocus(); });
    }
    void app(String id, int bild, String titel, String unter, String[] pakete) {
        if (!Tv.zeigen(this, id)) return; String p = Tv.paket(this, id, pakete); boolean anders = p != null && Ui.prefs(this).contains("kachel_" + id);
        Karte k = karte(anders ? R.drawable.karte_app : bild, anders ? Tv.name(this, p) : titel, p == null ? "Henüz yüklü değil" : unter, () -> { Intent st = p == null ? null : Tv.start(this, p); if (st != null && p.equals(HomeKeyService.ytPaket) && HomeKeyService.ytZuletzt) { HomeKeyService.ytZuletzt = false; HomeKeyService.videosBis = android.os.SystemClock.elapsedRealtime() + 9000; } /* sonst liefe dort noch der letzte Sender */ if (st == null || !Tv.oeffne(this, st)) Ui.toast(this, titel + " henüz yüklü değil. Adem yükleyecek."); });
        if (anders) k.icon = Tv.icon(this, p);
    }
    Karte karte(int bild, String t, String u, Runnable r) { Karte k = new Karte(this, bild, t, u, r); reihe.addView(k, Ui.lp(this, 212, 130, 14, 0, 14, 0)); karten.add(k); k.index = karten.size() - 1; return k; }

    /** Karte mit eigener Grafik. Ausgewählt hebt sie sich an und bekommt einen weißen Rahmen. */
    class Karte extends View {
        final Bitmap bild; final String titel, unter; Drawable icon; int index; float a; final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG); final Path pf = new Path();
        Karte(Context c, int id, String t, String u, Runnable r) {
            super(c); BitmapFactory.Options o = new BitmapFactory.Options(); o.inScaled = false; bild = BitmapFactory.decodeResource(getResources(), id, o); titel = t; unter = u; setFocusable(true); setFocusableInTouchMode(true); setClickable(true); setContentDescription(t + ", " + u); setOnClickListener(v -> { fokus = index; wach(); r.run(); });
            if (Build.VERSION.SDK_INT >= 26) setDefaultFocusHighlightEnabled(false);
        }
        @Override public boolean onTouchEvent(MotionEvent e) { if (e.getAction() == MotionEvent.ACTION_DOWN) { requestFocus(); return true; } if (e.getAction() == MotionEvent.ACTION_UP) { performClick(); return true; } return true; }
        @Override protected void onFocusChanged(boolean an, int d, Rect r) {
            super.onFocusChanged(an, d, r); ValueAnimator v = ValueAnimator.ofFloat(a, an ? 1 : 0); v.setDuration(190); v.setInterpolator(new DecelerateInterpolator()); v.addUpdateListener(x -> { a = (float) x.getAnimatedValue(); float s = 1 + .13f * a; setPivotX(getWidth() / 2f); setPivotY(getHeight()); setScaleX(s); setScaleY(s); setTranslationZ(a * 10); invalidate(); }); v.start();
            if (an) { fokus = index; links.invalidate(); rechts.invalidate(); schieber.post(() -> mitte(true)); }
        }
        @Override protected void onDraw(Canvas c) {
            float e = Ui.d(getContext(), 1), W = getWidth(), H = getHeight(), rad = 14 * e; RectF r = new RectF(0, 0, W, H);
            pf.rewind(); pf.addRoundRect(r, rad, rad, Path.Direction.CW); c.save(); c.clipPath(pf); p.setAlpha(255); p.setStyle(Paint.Style.FILL); c.drawBitmap(bild, null, r, p); if (a < 1) { p.setColor(Color.argb((int) (56 * (1 - a)), 0, 0, 0)); c.drawRect(r, p); }
            if (icon != null) { int s = (int) (54 * e); icon.setBounds((int) (W - s - 20 * e), (int) (18 * e), (int) (W - 20 * e), (int) (18 * e + s)); icon.draw(c); } c.restore();
            android.text.TextPaint t = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG); t.setColor(-1); t.setTypeface(Ui.fett); t.setTextSize(23 * e); t.setShadowLayer(6, 0, 2, 0x90000000); c.drawText(android.text.TextUtils.ellipsize(titel, t, W - 32 * e, android.text.TextUtils.TruncateAt.END).toString(), 16 * e, H - 35 * e, t);
            t.setTypeface(Ui.halb); t.setTextSize(14.5f * e); t.setColor(0xFFE3E6EC); c.drawText(android.text.TextUtils.ellipsize(unter, t, W - 32 * e, android.text.TextUtils.TruncateAt.END).toString(), 16 * e, H - 14 * e, t);
            p.setStyle(Paint.Style.STROKE); if (a > 0) { p.setColor(Color.argb((int) (255 * a), 255, 255, 255)); p.setStrokeWidth(3.2f * e); r.inset(1.6f * e, 1.6f * e); c.drawRoundRect(r, rad - e, rad - e, p); } else { p.setColor(0x2EFFFFFF); p.setStrokeWidth(e); r.inset(.5f * e, .5f * e); c.drawRoundRect(r, rad, rad, p); }
        }
    }

    /** Runder Pfeil über den Karten: Ein Klick springt eine Karte weiter, gedrückt halten läuft weiter. Am Ende der Reihe wird er blass. */
    class Pfeil extends View {
        final int wohin; boolean druck, drauf; final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); final Runnable aus = () -> { druck = false; invalidate(); };
        final Runnable lauf = new Runnable() { public void run() { if (druck && huepf(wohin)) { druck = true; removeCallbacks(aus); postDelayed(this, 230); } } };
        Pfeil(Context c, int wohin) { super(c); this.wohin = wohin; setClickable(true); setContentDescription(wohin < 0 ? "Sola" : "Sağa"); }
        void blinken() { druck = true; invalidate(); removeCallbacks(aus); postDelayed(aus, 160); }
        @Override public boolean onTouchEvent(MotionEvent e) {
            int a = e.getAction();
            if (a == MotionEvent.ACTION_DOWN) { huepf(wohin); druck = true; removeCallbacks(aus); removeCallbacks(lauf); postDelayed(lauf, 450); invalidate(); }
            else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) { removeCallbacks(lauf); removeCallbacks(aus); aus.run(); }
            return true;
        }
        @Override public boolean onHoverEvent(MotionEvent e) { drauf = e.getAction() != MotionEvent.ACTION_HOVER_EXIT; wach(); invalidate(); return true; }
        @Override protected void onDraw(Canvas c) {
            float e = Ui.d(getContext(), 1), m = getWidth() / 2f; boolean geht = wohin < 0 ? fokus > 0 : fokus < karten.size() - 1;
            p.setStyle(Paint.Style.FILL); p.setColor(druck ? 0xFFF6F7F9 : drauf && geht ? 0xF2434857 : 0xD91C1F27); c.drawCircle(m, m, m - 1.5f * e, p);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.4f * e); p.setColor(druck ? 0xFFFFFFFF : geht ? 0x80FFFFFF : 0x33FFFFFF); c.drawCircle(m, m, m - 1.5f * e, p);
            p.setStrokeWidth(3.2f * e); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND); p.setColor(druck ? Ui.ROT : geht ? 0xFFFFFFFF : 0x55FFFFFF);
            Path w = new Path(); w.moveTo(m - 3.5f * e * wohin, m - 8 * e); w.lineTo(m + 4.5f * e * wohin, m); w.lineTo(m - 3.5f * e * wohin, m + 8 * e); c.drawPath(w, p);
        }
    }

    // ---------- Fernbedienung ----------
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode(); boolean runter = e.getAction() == KeyEvent.ACTION_DOWN;
        if (intro != null) return intro.dispatchKeyEvent(e) || k == KeyEvent.KEYCODE_BACK;
        if (k == KeyEvent.KEYCODE_SETTINGS || k == KeyEvent.KEYCODE_F10) { if (!runter) startActivity(new Intent(this, SettingsActivity.class)); return true; } // Zahnrad-Taste
        if (leiste.getVisibility() == View.VISIBLE) return super.dispatchKeyEvent(e);
        if (offen) {
            wach();
            switch (k) {
                case KeyEvent.KEYCODE_BACK: if (!runter) leisteZu(); return true;
                case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_NUMPAD_ENTER: case KeyEvent.KEYCODE_SPACE: case KeyEvent.KEYCODE_BUTTON_A: if (!getippt.isEmpty()) break; View f = getCurrentFocus(); if (f instanceof Karte) { if (runter) gedrueckt = f; else if (gedrueckt == f) { gedrueckt = null; f.performClick(); } return true; } if (runter) karten.get(Math.min(fokus, karten.size() - 1)).requestFocus(); return true;
                case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_DPAD_RIGHT: if (runter) huepf(k == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1); return true;
            }
        } else if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT || k == KeyEvent.KEYCODE_MENU) { if (!runter) leisteAuf(); return true; }
        return super.dispatchKeyEvent(e);
    }

    /** Weiche Abdunklung oben und unten, damit Schrift über jedem Fernsehbild lesbar bleibt. */
    static class Schatten extends Drawable {
        final Paint o = new Paint(), u = new Paint(); { o.setDither(true); u.setDither(true); }
        @Override protected void onBoundsChange(Rect b) { float H = b.height(); o.setShader(new LinearGradient(0, 0, 0, H * .26f, new int[]{0xB8000000, 0x66000000, 0}, new float[]{0, .45f, 1}, Shader.TileMode.CLAMP)); u.setShader(new LinearGradient(0, H * .42f, 0, H, new int[]{0, 0x70000000, 0xD9000000, 0xF0000000}, new float[]{0, .32f, .62f, 1}, Shader.TileMode.CLAMP)); }
        @Override public void draw(Canvas c) { Rect b = getBounds(); c.drawRect(0, 0, b.width(), b.height() * .26f, o); c.drawRect(0, b.height() * .42f, b.width(), b.height(), u); }
        @Override public void setAlpha(int a) {} @Override public void setColorFilter(ColorFilter f) {} @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
    /** Marke, darunter dauerhaft die Unterschrift. */
    static class Kopf extends View {
        final Paint p = new Paint(); final Bitmap logo;
        Kopf(Context c) { super(c); Feder.von(c); BitmapFactory.Options o = new BitmapFactory.Options(); o.inScaled = false; logo = BitmapFactory.decodeResource(getResources(), R.drawable.logo, o); }
        @Override protected void onDraw(Canvas c) { float e = Ui.d(getContext(), 1); p.reset(); p.setFilterBitmap(true); p.setAntiAlias(true); c.drawBitmap(logo, null, new RectF(0, 26 * e, 56 * e, 82 * e), p); Ui.marke(c, 68 * e, 54 * e, 27 * e, p, true); Feder.von(getContext()).male(c, 68 * e, 56 * e, 118 * e, 1, 0xFFDCE6FF, false); }
    }
}
