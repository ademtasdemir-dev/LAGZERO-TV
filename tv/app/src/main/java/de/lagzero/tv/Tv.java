package de.lagzero.tv;

import android.content.*;
import android.content.pm.*;
import android.graphics.drawable.Drawable;
import android.media.tv.TvContract;
import android.net.Uri;
import java.util.*;

/** Startet Apps, die Original-TV-App und YouTube-Livekanäle. */
final class Tv {
    static final String[] SMARTTUBE = {"org.smarttube.stable", "org.smarttube.beta", "app.smarttube.fdroid", "app.smarttube"};
    static final String[] KODI = {"org.xbmc.kodi"}, VYPN = {"net.vypn.app"};

    /** VYPN ist von Haus aus ausgeblendet, alles andere sichtbar. */
    static boolean zeigen(Context c, String kachel) { return Ui.prefs(c).getBoolean("zeigen_" + kachel, !kachel.equals("vypn")); }
    static String paket(Context c, String kachel, String[] namen) {
        String w = Ui.prefs(c).getString("kachel_" + kachel, null);
        if (w != null && start(c, w) != null) return w;
        for (String n : namen) if (start(c, n) != null) return n;
        return null;
    }
    static Intent start(Context c, String p) {
        PackageManager m = c.getPackageManager(); Intent i = m.getLeanbackLaunchIntentForPackage(p);
        return i != null ? i : m.getLaunchIntentForPackage(p);
    }
    static Drawable bild(Context c, String p) {
        PackageManager m = c.getPackageManager();
        try { Intent i = start(c, p); if (i != null) { Drawable d = m.getActivityBanner(i); if (d != null) return d; }
            Drawable d = m.getApplicationBanner(p); return d != null ? d : m.getApplicationIcon(p); } catch (Exception e) { return null; }
    }
    static Drawable icon(Context c, String p) { try { return c.getPackageManager().getApplicationIcon(p); } catch (Exception e) { return null; } }
    static String name(Context c, String p) { try { return c.getPackageManager().getApplicationLabel(c.getPackageManager().getApplicationInfo(p, 0)).toString(); } catch (Exception e) { return p; } }

    static boolean oeffne(Context c, Intent i) {
        if (i == null) return false;
        try { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return true; } catch (Exception e) { return false; }
    }
    static List<String> apps(Context c) {
        PackageManager m = c.getPackageManager(); LinkedHashSet<String> s = new LinkedHashSet<>();
        for (String k : new String[]{"android.intent.category.LEANBACK_LAUNCHER", Intent.CATEGORY_LAUNCHER})
            for (ResolveInfo r : m.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(k), 0)) if (!r.activityInfo.packageName.equals(c.getPackageName())) s.add(r.activityInfo.packageName);
        List<String> l = new ArrayList<>(s); Collections.sort(l, (a, b) -> name(c, a).compareToIgnoreCase(name(c, b))); return l;
    }

    /** Original-TV-App des Herstellers, auf Wunsch direkt mit einem Sender. */
    static boolean tvApp(Context c, Kanal k) {
        String w = Ui.prefs(c).getString("kachel_tv", null);
        if (k != null && k.sat()) { Intent i = new Intent(Intent.ACTION_VIEW, TvContract.buildChannelUri(k.id)); if (oeffne(c, i)) return true; }
        if (w != null && oeffne(c, start(c, w))) return true;
        Intent v = new Intent(Intent.ACTION_VIEW, TvContract.Channels.CONTENT_URI);
        if (oeffne(c, v)) return true;
        for (ApplicationInfo a : c.getPackageManager().getInstalledApplications(0)) {
            String p = a.packageName.toLowerCase(Locale.ROOT);
            if ((p.contains("livetv") || p.contains("live.tv") || p.contains("tvplayer") || p.contains("dtv") || p.contains("wwtv") || p.contains(".tvapp") || p.contains("android.tv")) && !p.contains("settings") && !p.contains("launcher"))
                if (oeffne(c, start(c, a.packageName))) return true;
        }
        return false;
    }

    /** Andere Startbildschirme (für "alten Startbildschirm öffnen" und die Home-Taste). */
    static List<ResolveInfo> andereHome(Context c) {
        List<ResolveInfo> l = new ArrayList<>();
        for (ResolveInfo r : c.getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)) {
            String p = r.activityInfo.packageName;
            if (!p.equals(c.getPackageName()) && !p.contains("settings") && !p.contains("setupwraith") && !p.contains("provision")) l.add(r);
        }
        return l;
    }

    /** Laufende Live-Sendung eines YouTube-Kanals suchen ("KanalId/bekannteVideoId"). Nicht auf dem Haupt-Thread aufrufen. */
    static String youtubeLive(String spez) {
        if (spez.startsWith("!")) return spez.substring(1); // genau dieses Video
        String[] t = spez.split("/"); String bekannt = t.length > 1 ? t[1] : null;
        try {
            java.net.HttpURLConnection h = (java.net.HttpURLConnection) new java.net.URL("https://www.youtube.com/" + (t[0].startsWith("@") ? t[0] : "channel/" + t[0]) + "/streams").openConnection();
            h.setConnectTimeout(8000); h.setReadTimeout(10000);
            h.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/130 Safari/537.36"); h.setRequestProperty("Cookie", "SOCS=CAI");
            java.io.InputStream i = h.getInputStream(); java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(); byte[] b = new byte[16384]; int n;
            while ((n = i.read(b)) > 0 && o.size() < 4000000) o.write(b, 0, n); i.close();
            String id = liveId(o.toString("UTF-8"), bekannt); return id != null ? id : bekannt;
        } catch (Exception e) { return bekannt; }
    }
    /** Alle laufenden Sendungen: erst die bekannte Dauersendung, sonst die mit "Canlı Yayın" im Titel, sonst die erste. */
    static String liveId(String html, String bekannt) {
        String erste = null, titel = null; int p = 0;
        while ((p = html.indexOf("THUMBNAIL_OVERLAY_BADGE_STYLE_LIVE", p + 1)) > 0) {
            int v = html.lastIndexOf("/vi/", p); if (v < 0 || p - v > 8000 || v + 15 > html.length()) continue;
            String id = html.substring(v + 4, v + 15); if (!id.matches("[\\w-]{11}")) continue;
            if (id.equals(bekannt)) return id; if (erste == null) erste = id;
            String danach = html.substring(p, Math.min(html.length(), p + 5000)).toLowerCase(new Locale("tr"));
            if (titel == null && (danach.contains("canlı yayın") || danach.contains("canlı tv"))) titel = id;
        }
        return titel != null ? titel : erste;
    }
    static boolean youtube(Context c, String id) {
        Uri u = Uri.parse("https://www.youtube.com/watch?v=" + id); String s = paket(c, "smarttube", SMARTTUBE);
        HomeKeyService.ytPaket = s; if (s != null && oeffne(c, new Intent(Intent.ACTION_VIEW, u).setPackage(s))) return true;
        for (String p : new String[]{"com.google.android.youtube.tv", "com.google.android.youtube"}) { HomeKeyService.ytPaket = p; if (oeffne(c, new Intent(Intent.ACTION_VIEW, u).setPackage(p))) return true; }
        return oeffne(c, new Intent(Intent.ACTION_VIEW, u));
    }
}
