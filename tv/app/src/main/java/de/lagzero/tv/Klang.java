package de.lagzero.tv;

import android.content.Context;
import android.media.*;
import android.os.*;

/** Klang der Begrüßung. Stellt den Fernseher dafür kurz auf eine feste Lautstärke und danach wieder zurück. */
final class Klang {
    static final int AUS = 0, LEISE = 20, NORMAL = 35;
    private static MediaPlayer mp; private static int gesetzt = -1; private static final Handler h = new Handler(Looper.getMainLooper());
    static int stufe(Context c) { return Ui.prefs(c).getInt("klang", NORMAL); }

    static void an(Context c0) {
        final Context c = c0.getApplicationContext(); h.removeCallbacksAndMessages(null); weg(c); int s = stufe(c); if (s == AUS) return;
        try {
            AudioManager a = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            if (!a.isVolumeFixed()) {
                int max = a.getStreamMaxVolume(AudioManager.STREAM_MUSIC), alt = a.getStreamVolume(AudioManager.STREAM_MUSIC); gesetzt = Math.max(1, Math.round(max * s / 100f));
                Ui.prefs(c).edit().putInt("laut_alt", alt).putInt("laut_neu", gesetzt).commit(); // gemerkt, falls der Strom mittendrin ausfällt
                a.setStreamVolume(AudioManager.STREAM_MUSIC, gesetzt, 0);
            }
            mp = MediaPlayer.create(c, R.raw.mehter, new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build(), a.generateAudioSessionId());
            if (mp == null) { weg(c); return; }
            mp.setOnCompletionListener(m -> weg(c)); mp.start();
        } catch (Exception e) { weg(c); }
    }
    /** Weich ausblenden, dann alte Lautstärke zurück. */
    static void aus(Context c0) {
        final Context c = c0.getApplicationContext(); h.removeCallbacksAndMessages(null); if (mp == null) { weg(c); return; }
        for (int i = 1; i <= 6; i++) { final float v = 1 - i / 6f; h.postDelayed(() -> { if (mp != null) try { mp.setVolume(v, v); } catch (Exception ignored) {} }, i * 40); }
        h.postDelayed(() -> weg(c), 270);
    }
    private static void weg(Context c) {
        if (mp != null) { try { mp.release(); } catch (Exception ignored) {} mp = null; }
        int alt = Ui.prefs(c).getInt("laut_alt", -1), neu = Ui.prefs(c).getInt("laut_neu", -1); if (alt < 0) return;
        Ui.prefs(c).edit().remove("laut_alt").remove("laut_neu").commit(); gesetzt = -1;
        try { AudioManager a = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE); if (a.getStreamVolume(AudioManager.STREAM_MUSIC) == neu) a.setStreamVolume(AudioManager.STREAM_MUSIC, alt, 0); } catch (Exception ignored) {} // hat jemand selbst gedrückt, gilt das
    }
}
