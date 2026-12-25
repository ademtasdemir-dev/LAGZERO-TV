package de.lagzero.tv;

import android.content.Context;
import android.graphics.*;
import java.io.InputStream;
import org.json.*;

/** Schreibt die Unterschrift Strich für Strich, als käme sie gerade aus dem Füller. */
final class Feder {
    final Bitmap bild; final int w, h; final float[][] s; final int[] ab; final int alle;
    final Paint tinte = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG), maske = new Paint(Paint.ANTI_ALIAS_FLAG), rein = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    final Path pfad = new Path();
    private static Feder eine;
    static Feder von(Context c) { if (eine == null) eine = new Feder(c.getApplicationContext()); return eine; }

    private Feder(Context c) {
        try {
            InputStream i = c.getAssets().open("unterschrift.png"); bild = BitmapFactory.decodeStream(i); i.close();
            i = c.getAssets().open("unterschrift.json"); java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(); byte[] b = new byte[8192]; int n;
            while ((n = i.read(b)) > 0) o.write(b, 0, n); i.close();
            JSONObject j = new JSONObject(o.toString("UTF-8")); w = j.getInt("w"); h = j.getInt("h");
            JSONArray a = j.getJSONArray("s"); s = new float[a.length()][]; ab = new int[a.length()]; int sum = 0;
            for (int k = 0; k < s.length; k++) {
                JSONArray q = a.getJSONArray(k); s[k] = new float[q.length()]; ab[k] = sum;
                for (int m = 0; m < q.length(); m++) s[k][m] = (float) q.getDouble(m);
                sum += q.length() / 2 + 4;      // kurze Pause beim Absetzen
            }
            alle = sum;
        } catch (Exception e) { throw new RuntimeException(e); }
        maske.setStyle(Paint.Style.STROKE); maske.setStrokeWidth(34); maske.setStrokeCap(Paint.Cap.ROUND); maske.setStrokeJoin(Paint.Join.ROUND);
        rein.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
    }

    /** t = 0..1; x/y = linke obere Ecke; breite in Pixeln. */
    void male(Canvas c, float x, float y, float breite, float t, int farbe, boolean schatten) {
        float f = breite / w; c.save(); c.translate(x, y); c.scale(f, f);
        if (t >= 1) {
            if (schatten) { tinte.setColorFilter(new PorterDuffColorFilter(0xB0000000, PorterDuff.Mode.SRC_IN)); c.drawBitmap(bild, 5, 8, tinte); }
            tinte.setColorFilter(new PorterDuffColorFilter(farbe, PorterDuff.Mode.SRC_IN)); c.drawBitmap(bild, 0, 0, tinte);
        } else if (t > 0) {
            float bis = t * alle; pfad.rewind();
            for (int k = 0; k < s.length && ab[k] < bis; k++) {
                int n = Math.min(s[k].length / 2, Math.max(1, (int) (bis - ab[k])));
                pfad.moveTo(s[k][0], s[k][1]);
                if (n == 1) pfad.lineTo(s[k][0] + .1f, s[k][1]);
                for (int m = 1; m < n; m++) pfad.lineTo(s[k][2 * m], s[k][2 * m + 1]);
            }
            if (schatten) ebene(c, 0xB0000000, 5, 8);
            ebene(c, farbe, 0, 0);
        }
        c.restore();
    }
    private void ebene(Canvas c, int farbe, float dx, float dy) {
        c.save(); c.translate(dx, dy); int l = c.saveLayer(0, 0, w, h, null);
        c.drawPath(pfad, maske); rein.setColorFilter(new PorterDuffColorFilter(farbe, PorterDuff.Mode.SRC_IN)); c.drawBitmap(bild, 0, 0, rein);
        c.restoreToCount(l); c.restore();
    }
}
