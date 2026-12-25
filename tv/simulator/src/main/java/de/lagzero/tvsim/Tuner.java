package de.lagzero.tvsim;
import android.content.Context; import android.database.Cursor; import android.graphics.*; import android.media.tv.*; import android.net.Uri; import android.view.Surface;
public class Tuner extends TvInputService {
    @Override public Session onCreateSession(String id) { return new S(this); }
    class S extends Session { Surface s; String n = ""; S(Context c) { super(c); } @Override public void onRelease() {} @Override public void onSetStreamVolume(float v) {} @Override public void onSetCaptionEnabled(boolean e) {}
        @Override public boolean onSetSurface(Surface x) { s = x; mal(); return true; } @Override public void onSurfaceChanged(int f, int w, int h) { mal(); }
        @Override public boolean onTune(Uri u) { try (Cursor q = getContentResolver().query(u, new String[]{"display_name"}, null, null, null)) { n = q != null && q.moveToFirst() ? q.getString(0) : "?"; } notifyVideoUnavailable(TvInputManager.VIDEO_UNAVAILABLE_REASON_TUNING); if (n.startsWith("Defekt")) return true; mal(); notifyVideoAvailable(); android.util.Log.i("TVSIM", "tune " + n); return true; }
        void mal() { if (s == null || !s.isValid() || n.isEmpty()) return; try { Canvas c = s.lockCanvas(null); int[] f = {0xFFBFBFBF,0xFFBFBF00,0xFF00BFBF,0xFF00BF00,0xFFBF00BF,0xFFBF0000,0xFF0000BF}; Paint p = new Paint(1); for (int i = 0; i < 7; i++) { p.setColor(f[i]); c.drawRect(c.getWidth() * i / 7f, 0, c.getWidth() * (i + 1) / 7f, c.getHeight(), p); } p.setColor(-1); p.setTextSize(c.getHeight() / 7f); p.setTextAlign(Paint.Align.CENTER); p.setShadowLayer(9, 3, 3, 0xFF000000); c.drawText(n, c.getWidth() / 2f, c.getHeight() / 2f, p); s.unlockCanvasAndPost(c); } catch (Exception ignored) {} } }
}
