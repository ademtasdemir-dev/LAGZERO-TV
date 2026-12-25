package de.lagzero.tv;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.*;
import android.widget.*;

/** Farben, Schriften und die Tasten-Optik im Stil von Pad Studio. */
final class Ui {
    static final int BG = 0xFF0A0B0E, TEXT = 0xFFF3F5F9, GRAU = 0xFFA6ADBA, ROT = 0xFFE31B23, HELLROT = 0xFFFF3A42, TINTE = 0xFF4D8DFF, GRUEN = 0xFF35D07F;
    static Typeface normal, halb, fett;

    static void init(Context c) {
        if (normal != null) return;
        normal = Typeface.createFromAsset(c.getAssets(), "schrift/inter_regular.otf");
        halb = Typeface.createFromAsset(c.getAssets(), "schrift/inter_semibold.otf");
        fett = Typeface.createFromAsset(c.getAssets(), "schrift/inter_extrabold.otf");
    }

    static float d(Context c, float v) { return v * c.getResources().getDisplayMetrics().density; }
    static int dp(Context c, float v) { return Math.round(d(c, v)); }
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("lagzero", 0); }

    static TextView text(Context c, String s, float size, int color, Typeface f) {
        TextView t = new TextView(c);
        t.setText(s); t.setTextColor(color); t.setTypeface(f);
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, size);
        t.setLineSpacing(0, 1.15f);
        return t;
    }

    static LinearLayout.LayoutParams lp(Context c, int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w < 0 ? w : dp(c, w), h < 0 ? h : dp(c, h));
        p.setMargins(dp(c, l), dp(c, t), dp(c, r), dp(c, b));
        return p;
    }

    /** Vollbild ohne Leisten. */
    static void voll(android.app.Activity a) {
        a.getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    /** Ruhiger dunkler Hintergrund. Fein gekörnt, damit auf großen Fernsehern keine Farbstufen sichtbar werden. */
    static class Grund extends Drawable {
        private static Bitmap fertig; private final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG); private final Rect ganz = new Rect(0, 0, 1280, 720);
        private static synchronized Bitmap bild() {
            if (fertig != null) return fertig;
            int w = 1280, h = 720; int[] a = new int[w * h]; long z = 88172645463325252L;
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                float dx = (x - w * .72f) / (w * .75f), dy = (y - h * .12f) / (h * 1.0f), m = Math.max(0, 1 - (float) Math.sqrt(dx * dx + dy * dy)); m = m * m * (3 - 2 * m);
                z ^= z << 13; z ^= z >>> 7; z ^= z << 17; float n = ((z & 1023) + ((z >> 10) & 1023)) / 1023f - 1;
                int r = (int) (13 + 34 * m + n * 1.3f + .5f), g = (int) (15 + 27 * m + n * 1.3f + .5f), b = (int) (20 + 38 * m + n * 1.3f + .5f);
                a[y * w + x] = 0xFF000000 | Math.max(0, r) << 16 | Math.max(0, g) << 8 | Math.max(0, b);
            }
            return fertig = Bitmap.createBitmap(a, w, h, Bitmap.Config.ARGB_8888);
        }
        @Override public void draw(Canvas c) { c.drawBitmap(bild(), ganz, getBounds(), p); }
        @Override public void setAlpha(int a) { p.setAlpha(a); }
        @Override public void setColorFilter(ColorFilter f) {}
        @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }

    static final int DUNKEL = 0xFF14171D;
    /** Flächige Taste. Ausgewählt: weiß mit dunkler Schrift, das erkennt man auch vom Sofa aus. */
    static void taste(Canvas c, RectF r, float rad, boolean an, float den, Paint p) {
        p.reset(); p.setAntiAlias(true);
        if (an) {
            for (int i = 6; i >= 1; i--) { RectF g = new RectF(r); g.inset(-i * 1.6f * den, -i * 1.2f * den); g.offset(0, 5 * den); p.setColor(0x0E000000); c.drawRoundRect(g, rad + i * 1.6f * den, rad + i * 1.6f * den, p); }
            p.setColor(0xFFF6F7F9); c.drawRoundRect(r, rad, rad, p);
        } else { p.setColor(0x17FFFFFF); c.drawRoundRect(r, rad, rad, p); }
    }

    static void symbol(Context c, Canvas cv, int id, float cx, float cy, float size, int color) {
        Drawable d = c.getDrawable(id).mutate();
        d.setColorFilter(color, PorterDuff.Mode.SRC_IN);
        d.setBounds((int) (cx - size / 2), (int) (cy - size / 2), (int) (cx + size / 2), (int) (cy + size / 2));
        d.draw(cv);
    }

    /** Wortmarke LAG|ZERØ TV. */
    static void marke(Canvas c, float x, float y, float size, Paint p, boolean tv) {
        p.reset(); p.setAntiAlias(true); p.setTypeface(fett); p.setTextSize(size);
        String[] t = tv ? new String[]{"LAG", "|", "ZERØ", " TV"} : new String[]{"LAG", "|", "ZERØ"};
        int[] f = {TEXT, HELLROT, TEXT, HELLROT};
        for (int i = 0; i < t.length; i++) { p.setColor(f[i]); c.drawText(t[i], x, y, p); x += p.measureText(t[i]); }
    }
    static float markeBreite(float size, boolean tv) {
        Paint p = new Paint(); p.setTypeface(fett); p.setTextSize(size); float w = 0;
        for (String s : tv ? new String[]{"LAG", "|", "ZERØ", " TV"} : new String[]{"LAG", "|", "ZERØ"}) w += p.measureText(s);
        return w;
    }

    /** Große drückbare Taste. Hochformat (Startseite) oder als Zeile (Menüs). */
    static class Taste extends View {
        final Paint p = new Paint(); final int icon; Drawable bild; String titel, unter; final boolean zeile; int iconFarbe = TEXT; boolean haupt;
        Taste(Context c, int icon, String titel, String unter, boolean zeile, Runnable klick) {
            super(c); this.icon = icon; this.titel = titel; this.unter = unter; this.zeile = zeile;
            setFocusable(true); setFocusableInTouchMode(true); setClickable(true); setSoundEffectsEnabled(true);
            setContentDescription(titel + (unter == null ? "" : ", " + unter));
            if (klick != null) setOnClickListener(v -> klick.run());
            if (android.os.Build.VERSION.SDK_INT >= 26) setDefaultFocusHighlightEnabled(false);
        }
        @Override protected void onFocusChanged(boolean an, int dir, Rect r) {
            super.onFocusChanged(an, dir, r);
            float s = an ? (zeile ? 1.015f : 1.05f) : 1f;
            animate().scaleX(s).scaleY(s).setDuration(130).start(); invalidate();
        }
        /** Mausklick oder Tippen löst sofort aus, ohne erst nur auszuwählen. */
        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getAction() == MotionEvent.ACTION_DOWN) { requestFocus(); setPressed(true); }
            else if (e.getAction() == MotionEvent.ACTION_UP) { setPressed(false); if (e.getX() >= 0 && e.getY() >= 0 && e.getX() <= getWidth() && e.getY() <= getHeight()) performClick(); }
            else if (e.getAction() == MotionEvent.ACTION_CANCEL) setPressed(false);
            return true;
        }
        @Override protected void drawableStateChanged() { super.drawableStateChanged(); invalidate(); }
        @Override protected void onDraw(Canvas c) {
            Context x = getContext(); float e = d(x, 1), m = 14 * e; boolean an = isFocused() || isPressed();
            RectF r = zeile ? new RectF(m, 5 * e, getWidth() - m, getHeight() - 7 * e) : new RectF(m, m, getWidth() - m, getHeight() - m);
            if (haupt && !an) { taste(c, r, 14 * e, false, e, p); p.setColor(ROT); c.drawRoundRect(r, 14 * e, 14 * e, p); }
            else taste(c, r, zeile ? 14 * e : 20 * e, an, e, p);
            p.reset(); p.setAntiAlias(true);
            if (zeile) {
                float s = Math.min(34 * e, r.height() * .6f), cx = r.left + 34 * e, left = r.left + 66 * e;
                if (bild != null) { bild.setBounds((int) (cx - s / 2), (int) (r.centerY() - s / 2), (int) (cx + s / 2), (int) (r.centerY() + s / 2)); bild.draw(c); }
                else if (icon != 0) symbol(x, c, icon, cx, r.centerY(), s * .8f, an ? ROT : iconFarbe); else left = r.left + 24 * e;
                boolean u = unter != null && !unter.isEmpty();
                zeichne(c, titel, left, r.centerY() + (u ? -3 : 6) * e, 18 * e, halb, an ? DUNKEL : TEXT, r.right - left - 14 * e, false);
                if (u) zeichne(c, unter, left, r.centerY() + 17 * e, 14 * e, normal, an ? 0xFF59606D : haupt ? 0xFFFFD5D7 : GRAU, r.right - left - 14 * e, false);
            } else {
                boolean u = unter != null && !unter.isEmpty();
                float cy = r.top + r.height() * .40f, s = r.height() * .40f;
                if (bild != null) {
                    float bw = bild.getIntrinsicWidth(), bh = bild.getIntrinsicHeight();
                    if (bw <= 0 || bh <= 0) bw = bh = 1;
                    float h = r.height() * .46f, w = h * bw / bh; if (w > r.width() * .78f) { w = r.width() * .78f; h = w * bh / bw; }
                    bild.setBounds((int) (r.centerX() - w / 2), (int) (cy - h / 2), (int) (r.centerX() + w / 2), (int) (cy + h / 2)); bild.draw(c);
                } else if (icon != 0) symbol(x, c, icon, r.centerX(), cy, s, an ? ROT : iconFarbe);
                zeichne(c, titel, r.centerX(), r.bottom - (u ? 34 : 24) * e, 24 * e, halb, an ? DUNKEL : TEXT, r.width() - 24 * e, true);
                if (u) zeichne(c, unter, r.centerX(), r.bottom - 14 * e, 14 * e, normal, an ? 0xFF59606D : GRAU, r.width() - 24 * e, true);
            }
        }
        void zeichne(Canvas c, String s, float x, float y, float size, Typeface f, int col, float max, boolean mitte) {
            android.text.TextPaint t = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG); t.setTypeface(f); t.setTextSize(size); t.setColor(col);
            while (t.measureText(s) > max && t.getTextSize() > size * .82f) t.setTextSize(t.getTextSize() - 1);
            String o = android.text.TextUtils.ellipsize(s, t, max, android.text.TextUtils.TruncateAt.END).toString();
            if (mitte) t.setTextAlign(Paint.Align.CENTER);
            c.drawText(o, x, y, t);
        }
    }

    static void toast(Context c, String s) {
        Toast t = new Toast(c); TextView v = text(c, s, 18, TEXT, halb);
        v.setPadding(dp(c, 28), dp(c, 16), dp(c, 28), dp(c, 16));
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(0xF21C1F27); g.setCornerRadius(d(c, 14)); g.setStroke(dp(c, 1.5f), 0xFF5A606E); v.setBackground(g);
        t.setView(v); t.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, 0, dp(c, 262)); t.setDuration(Toast.LENGTH_LONG); t.show();
    }
}
