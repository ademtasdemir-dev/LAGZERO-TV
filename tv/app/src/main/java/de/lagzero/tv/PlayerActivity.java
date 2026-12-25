package de.lagzero.tv;

import android.graphics.Bitmap;
import android.app.Activity;
import android.content.*;
import android.media.*;
import android.media.tv.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Fernsehen in Adems Reihenfolge: hoch/runter = Sender, OK = Liste, Zahlen = direkt. */
public abstract class PlayerActivity extends Activity {
    List<Kanal> alle = new ArrayList<>(); int pos; FrameLayout w; TvView tv; SurfaceView bild; MediaPlayer mp; ListView liste; LinearLayout leiste; TextView info, zahl, nachricht;
    final Handler h = new Handler(); boolean flaeche, laeuft, reserve, gewollt; String getippt = ""; Kanal jetzt; int lauf;


    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); Ui.init(this); getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        w = new FrameLayout(this); w.setBackground(new Ui.Grund()); getWindow().setFormat(android.graphics.PixelFormat.RGBA_8888); setContentView(w);
        bild = new SurfaceView(this); w.addView(bild, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        bild.getHolder().addCallback(new SurfaceHolder.Callback() {
            public void surfaceCreated(SurfaceHolder s) { flaeche = true; if (mp != null) mp.setDisplay(s); }
            public void surfaceChanged(SurfaceHolder s, int f, int x, int y) {}
            public void surfaceDestroyed(SurfaceHolder s) { flaeche = false; if (mp != null) mp.setDisplay(null); }
        });
        nachricht = Ui.text(this, "", 26, Ui.TEXT, Ui.halb); nachricht.setGravity(Gravity.CENTER); w.addView(nachricht, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        info = Ui.text(this, "", 30, Ui.TEXT, Ui.halb); info.setPadding(Ui.dp(this, 30), Ui.dp(this, 16), Ui.dp(this, 30), Ui.dp(this, 16)); info.setBackground(kasten());
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START); p.setMargins(Ui.dp(this, 48), 0, 0, Ui.dp(this, 40)); w.addView(info, p); info.setVisibility(View.GONE);
        zahl = Ui.text(this, "", 60, Ui.TEXT, Ui.fett); p = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END); p.setMargins(0, Ui.dp(this, 30), Ui.dp(this, 50), 0); w.addView(zahl, p);
        leiste = new LinearLayout(this); leiste.setOrientation(LinearLayout.VERTICAL); leiste.setBackgroundColor(0xF514171D); leiste.setPadding(Ui.dp(this, 16), Ui.dp(this, 22), Ui.dp(this, 16), 0); leiste.setVisibility(View.GONE);
        TextView t = Ui.text(this, "Kanallar", 28, Ui.TEXT, Ui.fett); leiste.addView(t, Ui.lp(this, -1, -2, 16, 0, 0, 8));
        liste = new ListView(this); liste.setDivider(null); liste.setSelector(new android.graphics.drawable.ColorDrawable(0)); liste.setVerticalScrollBarEnabled(false); leiste.addView(liste, new LinearLayout.LayoutParams(-1, -1));
        liste.setOnItemClickListener((a, v, i, id) -> { zu(); waehle(i); });
        w.addView(leiste, new FrameLayout.LayoutParams(Ui.dp(this, 400), -1));
        laden(null);
    }
    void laden(String key) {
        alle = Sender.sichtbar(this); if (key == null) key = Ui.prefs(this).getString("zuletzt", ""); pos = 0; boolean da = false;
        for (int i = 0; i < alle.size(); i++) if (alle.get(i).key.equals(key)) { pos = i; da = true; }
        if (!da) for (int i = 0; i < alle.size() && !da; i++) if (!alle.get(i).fremd()) { pos = i; da = true; }
        liste.setAdapter(new BaseAdapter() {
            public int getCount() { return alle.size(); } public Object getItem(int i) { return alle.get(i); } public long getItemId(int i) { return i; }
            public View getView(int i, View v, ViewGroup g) {
                TextView t = v != null ? (TextView) v : Ui.text(PlayerActivity.this, "", 25, Ui.TEXT, Ui.halb); t.setTextColor(new android.content.res.ColorStateList(new int[][]{{android.R.attr.state_selected}, {android.R.attr.state_pressed}, {}}, new int[]{Ui.DUNKEL, Ui.DUNKEL, Ui.TEXT}));
                t.setText((i + 1) + "   " + alle.get(i).name); t.setSingleLine(); t.setPadding(Ui.dp(PlayerActivity.this, 18), Ui.dp(PlayerActivity.this, 11), 8, Ui.dp(PlayerActivity.this, 11));
                android.graphics.drawable.StateListDrawable s = new android.graphics.drawable.StateListDrawable(); s.addState(new int[]{android.R.attr.state_selected}, rot()); s.addState(new int[]{android.R.attr.state_pressed}, rot()); t.setBackground(s);
                t.setLayoutParams(new AbsListView.LayoutParams(-1, -2)); return t;
            }
        });
    }
    android.graphics.drawable.GradientDrawable rot() { android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(); g.setColor(0xFFF6F7F9); g.setCornerRadius(Ui.d(this, 12)); return g; }
    android.graphics.drawable.GradientDrawable kasten() { android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(); g.setColor(0xE616191F); g.setCornerRadius(Ui.d(this, 16)); g.setStroke(Ui.dp(this, 1.5f), 0xFF5A606E); return g; }

    @Override protected void onStart() { super.onStart(); laeuft = true; Ui.voll(this); }
    @Override protected void onStop() { super.onStop(); laeuft = false; stopp(); }
    /** Vom Zuschauer ausgesucht: darf auch SmartTube oder die Original-TV-App öffnen. */
    void waehle(int i) { gewollt = true; starte(i); }
    /** Ohne Home-Tasten-Dienst überspringt hoch/runter die SmartTube-Sender, weil man dort sonst nicht weiterschalten könnte. */
    void weiter(int d) { gewollt = false; if (alle.isEmpty()) return; int n = alle.size(), i = pos; for (int k = 0; k < n; k++) { i = (i + d + n) % n; if (!alle.get(i).fremd() || ((alle.get(i).yt() || (alle.get(i).kodi() && Kodi.direkt(alle.get(i).url))) && HomeKeyService.aktiv(this))) break; } starte(i); }
    void starte(int i) {
        if (alle.isEmpty()) { sag("Kanal bulunamadı"); return; }
        pos = ((i % alle.size()) + alle.size()) % alle.size(); reserve = false; Kanal k = alle.get(pos); spiele(k);
        if (!k.fremd()) Ui.prefs(this).edit().putString("zuletzt", k.key).apply();
        android.text.SpannableStringBuilder z = new android.text.SpannableStringBuilder((pos + 1) + "   " + k.name + "\nOK: Kanal listesi"); int zn = z.toString().indexOf('\n');
        z.setSpan(new android.text.style.RelativeSizeSpan(.58f), zn, z.length(), 0); z.setSpan(new android.text.style.ForegroundColorSpan(0xFFC4CAD4), zn, z.length(), 0); info.setText(z); senderInfo(); h.removeCallbacks(infoWeg); h.postDelayed(infoWeg, 4000);
    }
    void senderInfo() { info.setVisibility(View.VISIBLE); }
    final Runnable infoWeg = () -> info.setVisibility(View.GONE);

    void spiele(Kanal k) {
        stopp(); jetzt = k; final int l = ++lauf; sag("Yükleniyor…");
        if (k.sat()) {
            tv = new TvView(this); tv.setFocusable(false); w.addView(tv, 0, new FrameLayout.LayoutParams(-1, -1)); bild.setVisibility(View.GONE);
            tv.setCallback(new TvView.TvInputCallback() {
                public void onConnectionFailed(String in) { fehler(l); } public void onDisconnected(String in) { fehler(l); }
                public void onVideoAvailable(String in) { if (l == lauf) { Ui.prefs(PlayerActivity.this).edit().putBoolean("satok", true).apply(); h.removeCallbacksAndMessages("z"); sag(""); } }
                public void onVideoUnavailable(String in, int grund) { if (l == lauf && grund == TvInputManager.VIDEO_UNAVAILABLE_REASON_AUDIO_ONLY) { h.removeCallbacksAndMessages("z"); sag(jetzt.name); } }
            });
            try { tv.tune(k.input, TvContract.buildChannelUri(k.id)); } catch (Exception e) { fehler(l); return; }
            uhr(l, 14000);
        } else if (k.web()) { bild.setVisibility(View.GONE); seite(k.url.substring(4), l); uhr(l, 40000);
        } else if (k.app()) {
            bild.setVisibility(View.GONE); final String pk = k.url.substring(4);
            h.postAtTime(() -> { if (l != lauf || !laeuft) return; h.removeCallbacksAndMessages("z"); if (!gewollt || !Tv.oeffne(this, Tv.start(this, pk))) keinBild(k); }, "z", SystemClock.uptimeMillis() + 150);
        } else if (k.kodi()) {
            bild.setVisibility(View.GONE);
            h.postAtTime(() -> { if (l != lauf || !laeuft) return; h.removeCallbacksAndMessages("z"); if (Kodi.direkt(k.url)) { HomeKeyService.ytPaket = Kodi.PAKET; HomeKeyService.ytKanal = k.key; } if (!Kodi.starte(this, k.url)) { HomeKeyService.ytKanal = null; keinBild(k); } }, "z", SystemClock.uptimeMillis() + 400);
        } else if (k.yt()) {
            bild.setVisibility(View.GONE); final String handle = k.url.substring(3);
            new Thread(() -> { String id = Tv.youtubeLive(handle); h.post(() -> {
                if (l != lauf || !laeuft) return;
                HomeKeyService.ytKanal = k.key; if (id == null || !Tv.youtube(this, id)) { HomeKeyService.ytKanal = null; fehler(l); }
            }); }).start(); uhr(l, 22000);
        } else {
            bild.setVisibility(View.VISIBLE); mp = new MediaPlayer();
            try {
                mp.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build());
                mp.setDataSource(this, Uri.parse(k.url)); if (flaeche) mp.setDisplay(bild.getHolder());
                mp.setOnVideoSizeChangedListener((m, x, y) -> { if (l == lauf) groesse(x, y); });
                mp.setOnPreparedListener(m -> { if (l == lauf) { h.removeCallbacksAndMessages("z"); sag(""); m.start(); } });
                mp.setOnErrorListener((m, a, b) -> { h.post(() -> fehler(l)); return true; });
                mp.setOnCompletionListener(m -> h.post(() -> fehler(l)));
                mp.prepareAsync(); uhr(l, 20000);
            } catch (Exception e) { fehler(l); }
        }
    }
    void uhr(int l, long ms) { h.postAtTime(() -> fehler(l), "z", SystemClock.uptimeMillis() + ms); }
    void groesse(int x, int y) {
        if (x <= 0 || y <= 0) return; float f = Math.min(w.getWidth() / (float) x, w.getHeight() / (float) y);
        bild.setLayoutParams(new FrameLayout.LayoutParams(Math.round(x * f), Math.round(y * f), Gravity.CENTER));
    }
    /** Läuft ein Sender nicht, erst die Internet-Reserve, dann die Original-TV-App, sonst klare Meldung. */
    void fehler(int l) {
        if (l != lauf || !laeuft) return; h.removeCallbacksAndMessages("z"); Kanal k = jetzt; stopp();
        if (k.sat() && !reserve) {
            // Hat Sat-Empfang hier noch nie geklappt, sperrt der Hersteller seinen Tuner: dann übernimmt auf Wunsch seine eigene TV-App.
            boolean app = "app".equals(Ui.prefs(this).getString("satweg", "")), satok = Ui.prefs(this).getBoolean("satok", false); Kanal r = Sender.reserve(this, k); if (r != null && r.yt() && !gewollt) r = null;
            if (gewollt && (app || (r == null && !satok)) && Tv.tvApp(this, k)) return;
            if (r == null && !satok && !gewollt) r = Sender.streams(this).get(0);
            if (r != null) { reserve = true; spiele(r); return; }
        }
        keinBild(k);
    }
    void keinBild(Kanal k) {
        sag(k.name + "\nşu anda yayın yok.\nBaşka kanal için yukarı veya aşağı basın.");
    }
    void stopp() {
        lauf++; h.removeCallbacksAndMessages("z");
        if (tv != null) { try { tv.reset(); } catch (Exception ignored) {} w.removeView(tv); tv = null; }
        if (mp != null) { try { mp.release(); } catch (Exception ignored) {} mp = null; }
        if (web != null) { android.webkit.WebView x = web; web = null; w.removeView(x); try { x.stopLoading(); x.loadUrl("about:blank"); x.destroy(); } catch (Exception ignored) {} }
    }
    android.webkit.WebView web;
    /** Offizielle Live-Seite des Senders. Dessen eigener Player füllt den Bildschirm, wie bei Vollbild im Browser. */
    @android.annotation.SuppressLint("SetJavaScriptEnabled") void seite(String url, final int l) {
        try {
            final android.webkit.WebView x = new android.webkit.WebView(this); web = x; x.setFocusable(false); x.setFocusableInTouchMode(false); x.setBackgroundColor(0xFF000000); x.setOnTouchListener((v, e) -> { if (e.getAction() == MotionEvent.ACTION_UP) w.performClick(); return true; });
            android.webkit.WebSettings s = x.getSettings(); s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setMediaPlaybackRequiresUserGesture(false); s.setUseWideViewPort(true); s.setLoadWithOverviewMode(true); s.setAllowFileAccess(false);
            final String heim = ("" + Uri.parse(url).getHost()).replaceFirst("^(www|m)\\.", "");
            x.setWebChromeClient(new android.webkit.WebChromeClient() { @Override public Bitmap getDefaultVideoPoster() { return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888); } });
            x.setWebViewClient(new android.webkit.WebViewClient() {
                @Override public boolean shouldOverrideUrlLoading(android.webkit.WebView v, android.webkit.WebResourceRequest r) { return r.isForMainFrame() && !("." + r.getUrl().getHost()).endsWith("." + heim); }
                @Override public void onReceivedError(android.webkit.WebView v, android.webkit.WebResourceRequest r, android.webkit.WebResourceError e) { if (r.isForMainFrame()) h.post(() -> fehler(l)); }
                @Override public boolean onRenderProcessGone(android.webkit.WebView v, android.webkit.RenderProcessGoneDetail d) { h.post(() -> fehler(l)); return true; }
            });
            w.addView(x, 0, new FrameLayout.LayoutParams(-1, -1)); x.loadUrl(url); h.postDelayed(new Runnable() { boolean lief; public void run() {
                if (l != lauf || web != x) return;
                x.evaluateJavascript(VOLLBILD, r -> { if (l == lauf && !lief && "1".equals(r)) { lief = true; h.removeCallbacksAndMessages("z"); sag(""); } }); h.postDelayed(this, lief ? 5000 : 800);
            } }, 1500);
        } catch (Exception e) { web = null; h.post(() -> fehler(l)); }
    }
    static final String VOLLBILD = "(function(){var v=document.querySelectorAll('video'),p=document.querySelector('.tv8-live-player-wrap')||(v[0]&&v[0].parentElement);if(!p)return 0;if(!p.lz){p.lz=1;for(var e=p.parentElement;e;e=e.parentElement){e.style.setProperty('transform','none','important');e.style.setProperty('filter','none','important');e.style.setProperty('overflow','hidden','important');if(e!==document.documentElement&&e!==document.body){e.style.setProperty('position','static','important');e.style.setProperty('z-index','auto','important');e.style.setProperty('contain','none','important')}}"
        + "p.style.cssText+=';position:fixed!important;left:0!important;top:0!important;right:0!important;bottom:0!important;width:100vw!important;height:100vh!important;max-width:none!important;border-radius:0!important;z-index:2147483647!important;background:#000!important'}var ok=0;for(var i=0;i<v.length;i++){if(!v[i].paused&&v[i].readyState>2&&v[i].currentTime>0)ok=1}if(!ok&&v[0]&&v[0].paused&&v[0].readyState>1){var q=v[0].play();if(q&&q.catch)q.catch(function(){})}return ok})()";
    void sag(String s) { nachricht.setText(s); }
    void auf() { nachricht.setPadding(Ui.dp(this, 400), 0, 0, 0); liste.setItemChecked(pos, true); leiste.setVisibility(View.VISIBLE); liste.setSelection(Math.max(0, pos)); liste.requestFocus(); liste.setSelectionFromTop(pos, Ui.dp(this, 150)); }
    void zu() { nachricht.setPadding(0, 0, 0, 0); leiste.setVisibility(View.GONE); }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode(); boolean runter = e.getAction() == KeyEvent.ACTION_DOWN, offen = leiste.getVisibility() == View.VISIBLE;
        if (k >= KeyEvent.KEYCODE_0 && k <= KeyEvent.KEYCODE_9) { if (runter && e.getRepeatCount() == 0) ziffer(k - KeyEvent.KEYCODE_0); return true; }
        if (offen) { if (k == KeyEvent.KEYCODE_BACK) { if (!runter) zu(); return true; } return super.dispatchKeyEvent(e); }
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_CHANNEL_UP: if (runter && e.getRepeatCount() == 0) weiter(1); return true;
            case KeyEvent.KEYCODE_DPAD_DOWN: case KeyEvent.KEYCODE_CHANNEL_DOWN: if (runter && e.getRepeatCount() == 0) weiter(-1); return true;
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_NUMPAD_ENTER: case KeyEvent.KEYCODE_SPACE: case KeyEvent.KEYCODE_MENU: case KeyEvent.KEYCODE_GUIDE: case KeyEvent.KEYCODE_PROG_RED: case KeyEvent.KEYCODE_TV: if (!runter) { if (!getippt.isEmpty()) { h.removeCallbacks(springe); springe.run(); } else auf(); } return true;
                    }
        return super.dispatchKeyEvent(e);
    }
    void ziffer(int z) { if (getippt.length() >= 4) return; getippt += z; zahl.setText(getippt); h.removeCallbacks(springe); h.postDelayed(springe, 1600); }
    final Runnable springe = () -> { int n; try { n = Integer.parseInt(getippt); } catch (Exception e) { n = 0; } getippt = ""; zahl.setText(""); zu(); if (n >= 1 && n <= alle.size()) waehle(n - 1); };
}
