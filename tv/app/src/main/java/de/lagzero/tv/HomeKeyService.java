package de.lagzero.tv;

import android.accessibilityservice.AccessibilityService;
import android.content.*;
import android.content.pm.ResolveInfo;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;
import java.util.*;

/** Bringt Home-Taste und Einschalten zu LAGZERO TV. */
public class HomeKeyService extends AccessibilityService {
    /** Ein Sender läuft gerade in SmartTube: dann gehören die Tasten uns und unsere Liste liegt darüber. */
    /** SmartTube holt beim Öffnen den letzten Sender zurück. Wer die Karte SmartTube drückt, will aber Videos aussuchen. */
    static boolean ytZuletzt; static long videosBis; static String ytKanal, ytPaket; String vorn = ""; Ebene ebene;
    /** Nur im Emulator: Android 11 verliert beim Weiterreichen jeder Taste das deutsche Layout der PC-Tastatur. Deshalb horcht der Dienst dort nur, solange unsere Kanalliste die Tasten braucht. Am echten Fernseher horcht er immer. */
    static final boolean EMULATOR = "ranchu".equals(android.os.Build.HARDWARE) || "goldfish".equals(android.os.Build.HARDWARE); private Boolean horcht;
    void horchen(boolean soll) {
        if (!EMULATOR || horcht != null && horcht == soll) return;
        android.accessibilityservice.AccessibilityServiceInfo i = getServiceInfo(); if (i == null) return; int f = android.accessibilityservice.AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;
        i.flags = soll ? i.flags | f : i.flags & ~f; setServiceInfo(i); horcht = soll;
    }
    boolean ytSichtbar() { return ytKanal != null && !HomeActivity.vorne && vorn.equals(ytPaket); }
    static void ytEnde() { if (ytKanal != null) { if (Kodi.PAKET.equals(ytPaket)) Kodi.stopp(); else ytZuletzt = true; } ytKanal = null; if (an != null) { an.vorn = ""; if (an.ebene != null) an.ebene.weg(); an.horchen(false); } }
    void heim(String was, int n) { if (ebene != null) ebene.weg(); startActivity(new Intent(this, HomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NO_ANIMATION).putExtra(was, n)); }
    static HomeKeyService an; static long frei;           // bis dahin darf der alte Startbildschirm offen bleiben
    final Set<String> alte = new HashSet<>(); BroadcastReceiver wach;
    /** Eingeschaltet und wirklich verbunden. Android zeigt den Schalter manchmal als an, obwohl der Dienst nicht läuft. */
    static boolean aktiv(Context c) { return an != null && eingeschaltet(c); }
    static boolean eingeschaltet(Context c) {
        String s = android.provider.Settings.Secure.getString(c.getContentResolver(), "enabled_accessibility_services");
        return s != null && s.contains(c.getPackageName() + "/");
    }
    @Override protected void onServiceConnected() {
        an = this; horcht = null; horchen(ytSichtbar()); for (ResolveInfo r : Tv.andereHome(this)) alte.add(r.activityInfo.packageName);
        if (wach == null) { wach = new BroadcastReceiver() { public void onReceive(Context c, Intent i) { if (Ui.prefs(c).getBoolean("beimstart", true)) los(true); } }; registerReceiver(wach, new IntentFilter(Intent.ACTION_SCREEN_ON)); }
        if (android.os.SystemClock.elapsedRealtime() < 180000 && Ui.prefs(this).getBoolean("beimstart", true) && !HomeActivity.vorne) los(false);
    }
    void los(boolean intro) {
        startActivity(new Intent(this, HomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NO_ANIMATION).putExtra("intro", intro));
    }
    @Override protected boolean onKeyEvent(KeyEvent e) {
        int k = e.getKeyCode(); if (k != KeyEvent.KEYCODE_HOME && ytSichtbar() && ebene != null && ebene.taste(e)) return true;
        if (k != KeyEvent.KEYCODE_HOME) return false;
        frei = 0; if (e.getAction() == KeyEvent.ACTION_UP) los(false); return true;
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        String q = e.getPackageName() == null ? "" : e.getPackageName().toString();
        if (!q.isEmpty() && !q.equals(getPackageName()) && !q.equals("android") && !q.equals("com.android.systemui")) {
            if (videosBis > 0 && q.equals(ytPaket) && e.getClassName() != null && e.getClassName().toString().contains("PlaybackActivity")) {
                if (android.os.SystemClock.elapsedRealtime() < videosBis) new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> { if (!HomeActivity.vorne) performGlobalAction(GLOBAL_ACTION_BACK); }, 900); videosBis = 0;
            }
            boolean vorher = ytSichtbar(); vorn = q; if (ytSichtbar()) { if (!vorher) { if (ebene == null) ebene = new Ebene(this); ebene.start(ytKanal); } } else if (ebene != null) ebene.weg();
            horchen(ytSichtbar());
        }
        if (e.getPackageName() == null || !alte.contains(e.getPackageName().toString()) || HomeActivity.vorne) return;
        if (android.os.SystemClock.elapsedRealtime() > frei) los(false);
    }
    @Override public void onInterrupt() {}
    @Override public void onDestroy() { an = null; if (ebene != null) ebene.weg(); if (wach != null) unregisterReceiver(wach); super.onDestroy(); }
}
