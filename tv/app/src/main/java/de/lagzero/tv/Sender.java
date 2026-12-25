package de.lagzero.tv;

import android.content.*;
import android.database.Cursor;
import android.media.tv.TvContract;
import org.json.*;
import java.util.*;

/** Liest die Sender, merkt sich Reihenfolge und ausgeblendete Sender. */
final class Sender {
    static final String RECHT = "android.permission.READ_TV_LISTINGS";
    /** Türkische Standardliste. Je Zeile: Anzeigename, dann alle Namen, unter denen der Sender auftauchen kann (Türkei- und Europa-Version). */
    static final String[][] TUERKISCH = {
        {"TRT 1", "TRT1"}, {"Kanal D", "KANALD", "EUROD"}, {"ATV", "ATV", "ATVAVRUPA", "ATVEUROPA"}, {"Star TV", "STARTV", "STAR", "EUROSTAR", "EUROSTARTV"},
        {"Show TV", "SHOWTV", "SHOW", "SHOWTURK"}, {"Kanal 7", "KANAL7", "KANAL7AVRUPA", "KANAL7INT"}, {"TGRT Haber", "TGRTHABER", "TGRT", "TGRTEU", "TGRTHABERTV"},
        {"Habertürk", "HABERTURK", "HABERTURKTV"}, {"Haber Global", "HABERGLOBAL"}, {"TRT Haber", "TRTHABER"}, {"NOW", "NOW", "NOWTV", "FOX", "FOXTV", "FOXTURK", "FOXTURKIYE"},
        {"TV8", "TV8", "TV8INT"}, {"A Haber", "AHABER"}, {"Beyaz TV", "BEYAZTV", "BEYAZ"}, {"TRT Türk", "TRTTURK", "TRTAVAZ"}, {"CNN Türk", "CNNTURK"}, {"NTV", "NTV"}};
    /** Offizielle freie Streams der Sender als Reserve. yt: = offizieller YouTube-Kanal, öffnet in SmartTube. web: = Live-Seite mit dem Player des Senders. app: = App. Leer = noch keine freie Quelle, erscheint erst, wenn sie belegt ist (TV8 sperrt sein Livebild außerhalb seiner Region). */
    static final String[][] STREAMS = {
        {"TRT 1", "https://tv-trt1.medya.trt.com.tr/master.m3u8"},
        {"Kanal D", "yt:UCFoe1tg8MuHjRzmqXtV816A/xITTBmPRij0"},
        {"ATV", "https://rnttwmjcin.turknet.ercdn.net/lcpmvefbyo/atv/atv.m3u8"},
        {"Star TV", "yt:UCsFINj3y7SjBaeUxiSdRjlA/82O6yOy_XwE"},
        {"Show Türk", "https://rmtftbjlne.turknet.ercdn.net/bpeytmnqyp/showturk/showturk.m3u8"},
        {"Kanal 7", "https://kanal7-live.daioncdn.net/kanal7/kanal7.m3u8"},
        {"TGRT Haber", "yt:UCzgrZ-CndOoylh2_e72nSBQ/WX29nlgdqho"},
        {"Habertürk", "yt:UCn6dNfiRE_Xunu7iMyvD7AA/RNVNlJSUFoE"},
        {"Haber Global", "yt:UCtc-a9ZUIg0_5HpsPxEO7Qg/EqoCJ8BPxtE"},
        {"TRT Haber", "https://tv-trthaber.medya.trt.com.tr/master.m3u8"},
        {"NOW", "https://uycyyuuzyh.turknet.ercdn.net/nphindgytw/nowtv/nowtv.m3u8"},
        {"TV8", ""},
        {"A Haber", "https://rnttwmjcin.turknet.ercdn.net/lcpmvefbyo/ahaber/ahaber.m3u8"},
        {"Beyaz TV", "https://beyaztv-live.daioncdn.net/beyaztv/beyaztv.m3u8"},
        {"TRT Türk", "https://tv-trtturk.medya.trt.com.tr/master.m3u8"},
        {"CNN Türk", "yt:UCV6zcRug6Hqp1UX_FdyUeBg/6N8_r2uwLEc"},
        {"NTV", "yt:UC9TDTjbOjFB9jADmPhSAPsw/pqq5c6k70kk"},
        {"Euro D", "https://live.duhnet.tv/S2/HLS_LIVE/eurodnp/playlist.m3u8"}};

    static boolean darfLesen(Context c) { return c.checkSelfPermission(RECHT) == android.content.pm.PackageManager.PERMISSION_GRANTED; }

    static String norm(String s) {
        s = s == null ? "" : s.replace('ı', 'i').replace('İ', 'I').toUpperCase(Locale.ROOT);
        s = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        s = s.replaceAll("\\b(FULL ?HD|FHD|UHD|HEVC|HD|SD|4K)\\b", " ").replaceAll("[^A-Z0-9]", "");
        return s.length() > 4 && s.endsWith("HD") ? s.substring(0, s.length() - 2) : s;
    }
    /** Platz in der türkischen Standardliste, sonst -1. */
    static int platz(String name) {
        String n = norm(name);
        for (int i = 0; i < TUERKISCH.length; i++) for (int k = 1; k < TUERKISCH[i].length; k++) if (n.equals(TUERKISCH[i][k])) return i;
        return -1;
    }

    /** Sender aus dem Fernseher. Leer, wenn der Hersteller sie nicht freigibt. */
    static List<Kanal> ausTv(Context c) {
        List<Kanal> l = new ArrayList<>(); if (!darfLesen(c)) return l; Set<String> da = new HashSet<>();
        String[] f = {"_id", "input_id", "type", "service_type", "original_network_id", "transport_stream_id", "service_id", "display_number", "display_name"};
        try (Cursor q = c.getContentResolver().query(TvContract.Channels.CONTENT_URI, f, null, null, null)) {
            while (q != null && q.moveToNext()) {
                String typ = q.getString(2), art = q.getString(3), name = q.getString(8);
                if ("TYPE_PREVIEW".equals(typ) || "SERVICE_TYPE_AUDIO".equals(art) || name == null || name.trim().isEmpty()) continue;
                Kanal k = new Kanal(); k.id = q.getLong(0); k.input = q.getString(1); k.nr = q.getString(7); k.name = name.trim();
                boolean tripel = q.getInt(6) > 0;
                k.key = "s|" + k.input + "|" + (tripel ? q.getInt(4) + "|" + q.getInt(5) + "|" + q.getInt(6) : k.nr + "|" + norm(k.name));
                if (da.add(k.key)) l.add(k);
            }
        } catch (Exception e) { android.util.Log.w("LAGZERO", "Senderliste nicht lesbar: " + e); }
        Collections.sort(l, (a, b) -> Float.compare(zahl(a.nr), zahl(b.nr)));
        return l;
    }
    static float zahl(String s) { try { return Float.parseFloat(s.replace('-', '.')); } catch (Exception e) { return 1e9f; } }

    static List<Kanal> streams(Context c) {
        List<Kanal> l = new ArrayList<>();
        for (String[] s : STREAMS) { Kanal k = new Kanal(); k.name = s[0]; k.url = s[1]; k.key = "w|" + norm(s[0]); l.add(k); }
        try { JSONArray a = new JSONArray(Ui.prefs(c).getString("eigene", "[]"));
            for (int i = 0; i < a.length(); i++) { Kanal k = new Kanal(); k.name = a.getJSONObject(i).getString("name"); String u = a.getJSONObject(i).getString("url"); k.url = quelle(u); if (k.url == null) k.url = u; k.key = "e|" + u; k.eigen = true; l.add(k); }
        } catch (JSONException ignored) {}
        return l;
    }

    /** Macht aus dem, was jemand eintippt, eine Quelle: YouTube-Link, Videoadresse oder Live-Seite. null = unbrauchbar. */
    static String quelle(String s) {
        if (s == null) return null; s = s.trim(); if (s.startsWith("app:") || s.startsWith("kodi:{") || s.startsWith("yt:") || s.startsWith("web:")) return s;
        if (s.matches("@[\\w.\\-·]{2,60}")) return "yt:" + s; if (s.matches("(www\\.|m\\.)?(youtube\\.com|youtu\\.be)/\\S+")) s = "https://" + s; if (!s.matches("(?i)https?://[^\\s/]+\\.[^\\s]+")) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?i)^https?://(?:www\\.|m\\.)?(?:youtu\\.be/|youtube\\.com/(?:watch\\?(?:\\S*&)?v=|live/|embed/|shorts/))([\\w-]{11})").matcher(s); if (m.find()) return "yt:!" + m.group(1);
        m = java.util.regex.Pattern.compile("(?i)^https?://(?:www\\.|m\\.)?youtube\\.com/(?:channel/(UC[\\w-]{22})|(@[^/?#\\s]+))").matcher(s); if (m.find()) return "yt:" + (m.group(1) != null ? m.group(1) : m.group(2));
        if (s.matches("(?i)^https?://(www\\.|m\\.)?youtube\\.com.*")) return null;
        return s.matches("(?i).*\\.(m3u8|mp4|ts|mkv|m3u)([?#].*)?") ? s : "web:" + s;
    }
    static JSONObject quellen(Context c) { try { return new JSONObject(Ui.prefs(c).getString("quellen", "{}")); } catch (JSONException e) { return new JSONObject(); } }
    /** Sender belegen. Leer = wieder automatisch. false = Eingabe unbrauchbar. */
    static boolean belege(Context c, String key, String eingabe) {
        JSONObject j = quellen(c); try { if (eingabe == null || eingabe.trim().isEmpty()) j.remove(key); else { String q = quelle(eingabe); if (q == null) return false; j.put(key, q); } } catch (JSONException e) { return false; }
        Ui.prefs(c).edit().putString("quellen", j.toString()).commit(); return true;
    }
    /** Kurz und verständlich, womit ein Sender läuft. */
    static String womit(Context c, Kanal k) {
        String v = k.belegt ? "Von dir belegt: " : "Automatisch: "; if (k.leer()) return "Noch keine Quelle"; if (k.sat()) return v + "Satellit"; if (k.app()) return v + Tv.name(c, k.url.substring(4)); if (k.kodi()) return v + "Kodi, " + Kodi.name(k.url); if (k.yt()) return v + "YouTube über SmartTube";
        try { return v + java.net.URI.create((k.web() ? k.url.substring(4) : k.url).split("[?#]")[0]).getHost(); } catch (Exception e) { return v + "Internet"; }
    }

    /** Alle Sender in gespeicherter Reihenfolge, auch ausgeblendete. */
    static List<Kanal> alle(Context c) { List<Kanal> r = new ArrayList<>(); for (Kanal k : belegbar(c)) if (!k.leer()) r.add(k); return r; }
    /** Wie alle(), dazu Sender, die noch auf eine Quelle warten. */
    static List<Kanal> belegbar(Context c) {
        List<Kanal> l = ausTv(c); boolean sat = !l.isEmpty(); l.addAll(streams(c)); JSONObject qu = quellen(c);
        Map<String, Integer> ord = new HashMap<>(); Set<String> aus = new HashSet<>();
        try { JSONArray a = new JSONArray(Ui.prefs(c).getString("ordnung", "[]")); for (int i = 0; i < a.length(); i++) ord.put(a.getString(i), i);
            a = new JSONArray(Ui.prefs(c).getString("aus", "[]")); for (int i = 0; i < a.length(); i++) aus.add(a.getString(i)); } catch (JSONException ignored) {}
        if (ord.isEmpty()) l = standard(l);
        else { List<Kanal> neu = l; Collections.sort(neu, (a, b) -> Integer.compare(ord.containsKey(a.key) ? ord.get(a.key) : 1 << 20, ord.containsKey(b.key) ? ord.get(b.key) : 1 << 20)); }
        for (Kanal k : l) k.aus = aus.contains(k.key) || (sat && !ord.containsKey(k.key) && !k.sat() && !k.eigen && !qu.has(k.key) && hatSat(l, k.name));
        for (Kanal k : l) if (qu.has(k.key)) { k.url = qu.optString(k.key); k.id = -1; k.belegt = true; }
        return l;
    }
    static boolean hatSat(List<Kanal> l, String name) { int p = platz(name); if (p < 0) return false; for (Kanal k : l) if (k.sat() && platz(k.name) == p) return true; return false; }

    static List<Kanal> sichtbar(Context c) { List<Kanal> r = new ArrayList<>(); for (Kanal k : alle(c)) if (!k.aus) r.add(k); return r; }

    /** Türkische Standardliste nach oben: pro Platz erst der beste Treffer, weitere Versionen direkt nach dem Block. */
    static List<Kanal> standard(List<Kanal> l) {
        List<Kanal> oben = new ArrayList<>(), rest = new ArrayList<>(l), zweit = new ArrayList<>();
        for (int i = 0; i < TUERKISCH.length; i++) {
            List<Kanal> t = new ArrayList<>(); for (Kanal k : l) if (platz(k.name) == i) t.add(k);
            final String[] z = TUERKISCH[i];
            Collections.sort(t, (a, b) -> Integer.compare(guete(a, z), guete(b, z)));
            if (!t.isEmpty()) { oben.add(t.get(0)); zweit.addAll(t.subList(1, t.size())); rest.removeAll(t); }
        }
        oben.addAll(zweit); oben.addAll(rest); return oben;
    }
    private static int guete(Kanal k, String[] z) {
        int n = k.sat() ? 0 : 100; String m = norm(k.name); for (int i = 1; i < z.length; i++) if (m.equals(z[i])) { n += i * 2; break; }
        return n + (k.name.toUpperCase(Locale.ROOT).contains("HD") ? 0 : 1);
    }

    static void speichern(Context c, List<String> ordnung, Collection<String> aus) {
        Ui.prefs(c).edit().putString("ordnung", new JSONArray(ordnung).toString()).putString("aus", new JSONArray(aus).toString()).commit();
    }
    static Kanal trt1(Context c) { Kanal w = null; for (Kanal k : alle(c)) if (platz(k.name) == 0) { if (k.sat()) return k; if (w == null) w = k; } return w; }
    /** Internet-Reserve zu einem Sat-Sender. */
    static Kanal reserve(Context c, Kanal s) { int p = platz(s.name); if (p >= 0) for (Kanal k : streams(c)) if (platz(k.name) == p && !k.leer()) return k; return null; }
}
