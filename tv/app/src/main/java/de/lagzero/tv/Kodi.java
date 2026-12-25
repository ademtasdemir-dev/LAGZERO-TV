package de.lagzero.tv;

import android.content.*;
import android.os.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.util.*;

/** Spricht mit Kodi auf demselben Gerät (JSON-RPC, Port 9090, von außen nicht nötig). Quelle: kodi:{"n":Name,"a":media|fenster|pvr,"p":Pfad,"w":Fenster} */
final class Kodi {
    static final String PAKET = Tv.KODI[0]; private static volatile int auftrag;
    static boolean da(Context c) { return Tv.start(c, PAKET) != null; }
    static JSONObject teile(String url) { try { return new JSONObject(url.substring(5)); } catch (Exception e) { return new JSONObject(); } }
    static String name(String url) { return teile(url).optString("n", "Sender"); }
    /** Läuft der Sender direkt los? Ordner öffnen sich nur, dort muss Kodi bedienbar bleiben. */
    static boolean direkt(String url) { return !"fenster".equals(teile(url).optString("a")); }

    static JSONObject frage(String methode, JSONObject p) throws Exception {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress("127.0.0.1", 9090), 1500); s.setSoTimeout(6000); JSONObject q = new JSONObject().put("jsonrpc", "2.0").put("id", 7).put("method", methode); if (p != null) q.put("params", p);
            s.getOutputStream().write(q.toString().getBytes("UTF-8")); s.getOutputStream().flush(); InputStream i = new BufferedInputStream(s.getInputStream()); long ende = SystemClock.elapsedRealtime() + 12000;
            while (SystemClock.elapsedRealtime() < ende) { String t = objekt(i); if (t == null) break; JSONObject o = new JSONObject(t); if (o.optInt("id") == 7) { if (o.has("error")) throw new IOException(o.getJSONObject("error").optString("message")); return o; } } // dazwischen schickt Kodi eigene Meldungen
        }
        throw new IOException("Kodi antwortet nicht");
    }
    /** Kodi trennt Antworten nicht: Klammern zählen, Texte überspringen. */
    static String objekt(InputStream i) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream(); int tief = 0, b; boolean text = false, flucht = false;
        while ((b = i.read()) >= 0) { if (tief == 0 && b != '{') continue; o.write(b); if (text) { if (flucht) flucht = false; else if (b == '\\') flucht = true; else if (b == '"') text = false; } else if (b == '"') text = true; else if (b == '{') tief++; else if (b == '}' && --tief == 0) return o.toString("UTF-8"); if (o.size() > 8000000) return null; }
        return null;
    }
    static boolean wach() { try { return "pong".equals(frage("JSONRPC.Ping", null).optString("result")); } catch (Exception e) { return false; } }

    /** Favoriten und Fernsehsender aus Kodi, fertig als Quelle. */
    static List<String> liste() throws Exception {
        List<String> r = new ArrayList<>(); JSONArray f = frage("Favourites.GetFavourites", new JSONObject().put("properties", new JSONArray(Arrays.asList("path", "window", "windowparameter")))).getJSONObject("result").optJSONArray("favourites");
        for (int i = 0; f != null && i < f.length(); i++) {
            JSONObject x = f.getJSONObject(i); String t = x.optString("type"), n = sauber(x.optString("title"));
            if ("media".equals(t)) r.add("kodi:" + new JSONObject().put("n", n).put("a", "media").put("p", x.optString("path")));
            else if ("window".equals(t)) r.add("kodi:" + new JSONObject().put("n", n).put("a", "fenster").put("w", x.optString("window")).put("p", x.optString("windowparameter")));
        }
        try { JSONArray k = frage("PVR.GetChannels", new JSONObject().put("channelgroupid", "alltv")).getJSONObject("result").optJSONArray("channels"); for (int i = 0; k != null && i < k.length(); i++) r.add("kodi:" + new JSONObject().put("n", k.getJSONObject(i).optString("label")).put("a", "pvr")); } catch (IOException ohneTv) {}
        return r;
    }
    static String sauber(String s) { return s.replaceAll("\\[/?(COLOR|B|I|UPPERCASE|LOWERCASE|CAPITALIZE|LIGHT)[^\\]]*\\]", "").trim(); }

    private static void spiele(String url) throws Exception {
        JSONObject q = teile(url), item = new JSONObject(); String a = q.optString("a");
        if ("fenster".equals(a)) { JSONObject p = new JSONObject().put("window", q.getString("w")); if (!q.optString("p").isEmpty()) p.put("parameters", new JSONArray().put(q.getString("p"))); frage("GUI.ActivateWindow", p); return; }
        if ("pvr".equals(a)) { JSONArray k = frage("PVR.GetChannels", new JSONObject().put("channelgroupid", "alltv")).getJSONObject("result").getJSONArray("channels"); for (int i = 0; i < k.length(); i++) if (k.getJSONObject(i).optString("label").equals(q.optString("n"))) item.put("channelid", k.getJSONObject(i).getInt("channelid")); if (item.length() == 0) throw new IOException("Sender nicht gefunden"); }
        else item.put("file", q.getString("p"));
        frage("Player.Open", new JSONObject().put("item", item));
    }
    /** Kodi nach vorne holen, warten bis es bereit ist, dann genau diesen Sender starten. */
    static boolean starte(Context c0, String url) {
        final Context c = c0.getApplicationContext(); final int n = ++auftrag; if (!Tv.oeffne(c0, Tv.start(c0, PAKET))) return false;
        new Thread(() -> { long ende = SystemClock.elapsedRealtime() + 60000; Exception f = null;
            while (n == auftrag && SystemClock.elapsedRealtime() < ende) { if (wach()) for (int v = 0; v < 6 && n == auftrag; v++) try { spiele(url); return; } catch (Exception e) { f = e; SystemClock.sleep(1500); } SystemClock.sleep(700); if (f != null) break; } // Add-ons brauchen nach dem Start manchmal noch etwas
            if (n == auftrag) new Handler(Looper.getMainLooper()).post(() -> Ui.toast(c, name(url) + " açılamadı")); }).start();
        return true;
    }
    /** Beim Verlassen anhalten, sonst läuft der Ton im Hintergrund weiter. */
    static void stopp() { auftrag++; new Thread(() -> { try { JSONArray p = frage("Player.GetActivePlayers", null).getJSONArray("result"); for (int i = 0; i < p.length(); i++) frage("Player.Stop", new JSONObject().put("playerid", p.getJSONObject(i).getInt("playerid"))); } catch (Exception ignored) {} }).start(); }
}
