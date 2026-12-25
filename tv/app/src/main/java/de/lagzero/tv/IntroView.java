package de.lagzero.tv;

import android.content.Context;
import android.graphics.*;
import android.view.*;

/** Begrüßung: Logo leuchtet auf, die Unterschrift schreibt sich schräg darüber. */
final class IntroView extends View {
    static final long LOGO = 900, SCHRIFT = 2700, HALT = 6150, WEG = 350, GESAMT = LOGO + SCHRIFT + HALT + WEG;
    private long start = -1; private final Runnable fertig; private boolean aus; private final Paint p = new Paint(); private final Bitmap logo; long testzeit = -1;
    IntroView(Context c, Runnable fertig) {
        super(c); this.fertig = fertig; setFocusable(true); setFocusableInTouchMode(true); setClickable(true); setOnClickListener(v -> ende());
        BitmapFactory.Options o = new BitmapFactory.Options(); o.inScaled = false; logo = BitmapFactory.decodeResource(getResources(), R.drawable.logo, o);
        Feder.von(c); setBackground(new Ui.Grund());
    }
    @Override protected void onDetachedFromWindow() { super.onDetachedFromWindow(); if (!aus) { aus = true; Klang.aus(getContext()); } }
    void ende() { if (aus) return; aus = true; Klang.aus(getContext()); post(fertig); }
    @Override public boolean onKeyDown(int k, KeyEvent e) { if (k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN) return false; ende(); return true; }
    static float weich(float t) { t = Math.max(0, Math.min(1, t)); return 1 - (1 - t) * (1 - t) * (1 - t); }
    @Override protected void onDraw(Canvas c) {
        long jetzt = android.os.SystemClock.uptimeMillis(); if (start < 0) { start = jetzt; if (testzeit < 0) Klang.an(getContext()); }
        long t = testzeit >= 0 ? testzeit : jetzt - start; float W = getWidth(), H = getHeight(), e = Ui.d(getContext(), 1);
        float a = weich(t / (float) LOGO), raus = t > GESAMT - WEG ? 1 - (t - GESAMT + WEG) / (float) WEG : 1;
        int ebene = c.saveLayerAlpha(0, 0, W, H, (int) (255 * Math.max(0, Math.min(a, raus))));
        // Schein hinter dem Logo
        p.reset(); p.setDither(true);
        p.setShader(new RadialGradient(W / 2, H * .44f, W * .36f, new int[]{Color.argb((int) (34 * a), 150, 175, 230), 0x0096AFE6}, null, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, W, H, p); p.setShader(null);
        float g = H * .34f * (.9f + .1f * a), oben = H * .13f;
        p.reset(); p.setAntiAlias(true); p.setFilterBitmap(true);
        c.drawBitmap(logo, null, new RectF(W / 2 - g / 2, oben, W / 2 + g / 2, oben + g), p);
        float size = H * .165f, b = Ui.markeBreite(size, true), x = W / 2 - b / 2, y = H * .665f;
        Ui.marke(c, x, y, size, p, true);
        // Lichtstreifen läuft einmal über den Schriftzug
        float l = (t - 350) / 1000f;
        if (l > 0 && l < 1) {
            float lx = x - b * .3f + l * b * 1.6f; int k = c.saveLayer(x, y - size, x + b, y + size * .3f, null); Ui.marke(c, x, y, size, p, true);
            p.reset(); p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
            p.setShader(new LinearGradient(lx - size, 0, lx + size, size * .5f, new int[]{0x00FFFFFF, 0xCCFFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
            c.drawRect(x, y - size, x + b, y + size * .3f, p); c.restoreToCount(k);
        }
        // Unterschrift wie auf einem Kunstwerk: rechts unten, feiner, halb durchsichtig, streift nur das Ende des Schriftzugs
        float s = (t - LOGO) / (float) SCHRIFT, sb = W * .40f, sx = x + b - sb * .86f, sy = H * .655f;
        c.save(); c.rotate(-5, sx + sb / 2, sy);
        int k2 = c.saveLayerAlpha(0, 0, W, H * 1.2f, 190);
        Feder.von(getContext()).male(c, sx, sy, sb, s, 0xFF9DBEFF, false);
        c.restoreToCount(k2);
        c.restore(); c.restoreToCount(ebene);
        if (testzeit >= 0) return;
        if (t >= GESAMT) ende(); else postInvalidateOnAnimation();
    }
}
