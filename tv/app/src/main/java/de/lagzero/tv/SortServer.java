package de.lagzero.tv;

import android.content.Context;
import org.json.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

/** Kleiner Webserver für das Sortieren am Handy. Läuft nur, solange die Seite am Fernseher offen ist, und nur mit Schlüssel aus dem QR-Code. */
final class SortServer extends Thread {
    final Context c; final String schluessel; final ServerSocket s; final Runnable gespeichert; volatile boolean verbunden; final ExecutorService pool = Executors.newFixedThreadPool(4);
    SortServer(Context c, String schluessel, Runnable gespeichert) throws IOException {
        this.c = c.getApplicationContext(); this.schluessel = schluessel; this.gespeichert = gespeichert; ServerSocket x;
        try { x = new ServerSocket(); x.setReuseAddress(true); x.bind(new InetSocketAddress(8765)); } catch (IOException e) { x = new ServerSocket(0); }
        s = x; setDaemon(true); start();
    }
    static String neuerSchluessel() { StringBuilder b = new StringBuilder(); java.security.SecureRandom r = new java.security.SecureRandom(); for (int i = 0; i < 12; i++) b.append("abcdefghjkmnpqrstuvwxyz23456789".charAt(r.nextInt(31))); return b.toString(); }
    static String ip() {
        String w = null;
        try { for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) { if (!n.isUp() || n.isLoopback() || n.getName().startsWith("tun") || n.getName().startsWith("ppp")) continue;
            for (InetAddress a : Collections.list(n.getInetAddresses())) if (a instanceof Inet4Address && a.isSiteLocalAddress() && (w == null || n.getName().startsWith("wlan") || n.getName().startsWith("eth"))) w = a.getHostAddress(); } } catch (Exception ignored) {}
        return w;
    }
    String adresse() { String i = ip(); return i == null ? null : "http://" + i + ":" + s.getLocalPort() + "/" + schluessel; }
    void aus() { try { s.close(); } catch (IOException ignored) {} pool.shutdownNow(); }
    @Override public void run() { while (!s.isClosed()) try { Socket k = s.accept(); k.setSoTimeout(8000); pool.execute(() -> { try (Socket x = k) { bediene(x); } catch (Exception ignored) {} }); } catch (Exception e) { if (s.isClosed()) return; } }

    void bediene(Socket k) throws Exception {
        InputStream i = new BufferedInputStream(k.getInputStream()); String z = zeile(i); if (z == null) return; String[] a = z.split(" "); if (a.length < 2) return;
        int len = 0; String h; while ((h = zeile(i)) != null && !h.isEmpty()) if (h.toLowerCase(Locale.ROOT).startsWith("content-length:")) len = Integer.parseInt(h.substring(15).trim());
        OutputStream o = k.getOutputStream();
        if (!a[1].equals("/" + schluessel) && !a[1].startsWith("/" + schluessel + "/")) { raus(o, "403 Forbidden", "text/plain", "Bitte den QR-Code am Fernseher neu scannen.".getBytes("UTF-8")); return; }
        String w = a[1].substring(schluessel.length() + 1); verbunden = true;
        if (w.isEmpty() || w.equals("/")) { InputStream f = c.getAssets().open("sortieren.html"); raus(o, "200 OK", "text/html; charset=utf-8", alles(f)); return; }
        if (w.equals("/liste")) { raus(o, "200 OK", "application/json", liste().getBytes("UTF-8")); return; }
        if (w.equals("/speichern") && a[0].equals("POST") && len > 0 && len < 2000000) {
            byte[] b = new byte[len]; int n = 0, r; while (n < len && (r = i.read(b, n, len - n)) > 0) n += r;
            speichere(new JSONObject(new String(b, 0, n, "UTF-8"))); raus(o, "200 OK", "application/json", "{\"ok\":true}".getBytes("UTF-8")); if (gespeichert != null) gespeichert.run(); return;
        }
        if (w.equals("/quelle") && a[0].equals("POST") && len > 0 && len < 20000) {
            byte[] b = new byte[len]; int n = 0, r; while (n < len && (r = i.read(b, n, len - n)) > 0) n += r; JSONObject j = new JSONObject(new String(b, 0, n, "UTF-8")); boolean da = false; String key = j.getString("k"), q = j.optString("q");
            for (Kanal x : Sender.belegbar(c)) da |= x.key.equals(key); if (q.startsWith("app:") && !Tv.apps(c).contains(q.substring(4))) da = false;
            boolean ok = da && Sender.belege(c, key, q); raus(o, ok ? "200 OK" : "400 Bad Request", "application/json", ("{\"ok\":" + ok + "}").getBytes("UTF-8")); return;
        }
        raus(o, "404 Not Found", "text/plain", "nicht da".getBytes());
    }
    String liste() throws JSONException {
        JSONArray l = new JSONArray(); int sat = 0;
        for (Kanal k : Sender.alle(c)) { if (k.sat()) sat++; l.put(new JSONObject().put("k", k.key).put("n", k.name).put("p", Sender.platz(k.name)).put("t", k.sat() ? "sat" : k.eigen ? "eigen" : k.app() || k.kodi() ? "app" : k.yt() ? "yt" : "web").put("a", k.aus)); }
        JSONArray q = new JSONArray(), ap = new JSONArray(); for (Kanal k : Sender.belegbar(c)) q.put(new JSONObject().put("k", k.key).put("n", k.name).put("p", Sender.platz(k.name)).put("w", Sender.womit(c, k)).put("b", k.belegt).put("u", k.belegt ? k.url : ""));
        for (String p : Tv.apps(c)) ap.put(new JSONObject().put("p", p).put("n", Tv.name(c, p)));
        return new JSONObject().put("sender", l).put("sat", sat).put("quellen", q).put("apps", ap).toString();
    }
    void speichere(JSONObject j) throws JSONException {
        List<String> ord = new ArrayList<>(), aus = new ArrayList<>(); JSONArray l = j.getJSONArray("sender");
        for (int n = 0; n < l.length(); n++) { JSONObject x = l.getJSONObject(n); ord.add(x.getString("k")); if (x.optBoolean("a")) aus.add(x.getString("k")); }
        if (j.has("eigene")) { JSONArray e = new JSONArray(), q = j.getJSONArray("eigene"); for (int n = 0; n < q.length(); n++) { JSONObject x = q.getJSONObject(n); String u = x.getString("url").trim(), m = x.getString("name").trim(); if (u.matches("https?://\\S+") && !m.isEmpty()) e.put(new JSONObject().put("name", m).put("url", u)); } Ui.prefs(c).edit().putString("eigene", e.toString()).commit(); }
        Sender.speichern(c, ord, aus);
    }
    static byte[] alles(InputStream i) throws IOException { ByteArrayOutputStream o = new ByteArrayOutputStream(); byte[] b = new byte[8192]; int n; while ((n = i.read(b)) > 0) o.write(b, 0, n); i.close(); return o.toByteArray(); }
    static String zeile(InputStream i) throws IOException { ByteArrayOutputStream b = new ByteArrayOutputStream(); int x; while ((x = i.read()) >= 0) { if (x == '\n') return b.toString("ISO-8859-1").trim(); if (b.size() > 8000) return null; b.write(x); } return b.size() > 0 ? b.toString("ISO-8859-1").trim() : null; }
    static void raus(OutputStream o, String st, String typ, byte[] b) throws IOException { o.write(("HTTP/1.1 " + st + "\r\nContent-Type: " + typ + "\r\nContent-Length: " + b.length + "\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nConnection: close\r\n\r\n").getBytes()); o.write(b); o.flush(); }
}
