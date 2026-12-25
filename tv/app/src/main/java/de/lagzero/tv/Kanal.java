package de.lagzero.tv;
/** Ein Sender: aus der Senderliste des Fernsehers (sat) oder als Internet-Stream. */
final class Kanal {
    String key, name, nr, input, url; long id = -1; boolean aus, eigen, belegt;
    boolean web() { return url != null && url.startsWith("web:"); }
    boolean yt() { return url != null && url.startsWith("yt:"); }
    /** Sender, den Adem mit einer App belegt hat. */
    boolean app() { return url != null && url.startsWith("app:"); }
    /** Läuft in einer anderen App. */
    boolean fremd() { return yt() || app() || kodi(); }
    /** Bestimmter Sender in Kodi. */
    boolean kodi() { return url != null && url.startsWith("kodi:"); }
    boolean leer() { return !sat() && (url == null || url.isEmpty()); }
    boolean sat() { return id >= 0; }
}
