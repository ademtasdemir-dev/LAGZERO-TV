package de.lagzero.tv;

import android.content.Context;
import android.graphics.*;
import android.os.*;
import android.view.*;
import java.util.*;

/** Unsere Kanalliste über SmartTube. Das Fernsehbild läuft dahinter weiter, die Bedienleiste von SmartTube bleibt weg. */
final class Ebene extends View {
    final WindowManager wm; final HomeKeyService s; final Handler h = new Handler(Looper.getMainLooper()); final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    List<Kanal> alle = new ArrayList<>(); int jetzt, wahl; boolean offen, hinweis, da; String getippt = ""; float oben;
    final Runnable ruhe = () -> { offen = false; zeig(); }, hinweisWeg = () -> { hinweis = false; zeig(); }, springe = this::springen;

    Ebene(HomeKeyService s) { super(s); this.s = s; wm = (WindowManager) s.getSystemService(Context.WINDOW_SERVICE); Ui.init(s); }

    /** Maus oder Touch vorhanden (Emulator, Luftmaus): dann fangen wir auch Klicks ab. */
    static boolean zeiger() { for (int id : InputDevice.getDeviceIds()) { InputDevice d = InputDevice.getDevice(id); if (d != null && ((d.getSources() & InputDevice.SOURCE_TOUCHSCREEN) == InputDevice.SOURCE_TOUCHSCREEN || (d.getSources() & InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE)) return true; } return false; }

    void start(String key) {
        alle = Sender.sichtbar(s); jetzt = 0; for (int i = 0; i < alle.size(); i++) if (alle.get(i).key.equals(key)) jetzt = i;
        offen = false; getippt = ""; hinweis = true; h.removeCallbacksAndMessages(null); h.postDelayed(hinweisWeg, 5000); zeig();
    }
    void weg() { h.removeCallbacksAndMessages(null); offen = hinweis = false; getippt = ""; if (da) { da = false; try { wm.removeViewImmediate(this); } catch (Exception ignored) {} } }
    private void zeig() {
        boolean soll = offen || hinweis || !getippt.isEmpty() || zeiger();
        if (soll && !da) {
            WindowManager.LayoutParams l = new WindowManager.LayoutParams(-1, -1, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT);
            try { wm.addView(this, l); da = true; } catch (Exception e) { da = false; }
        } else if (!soll && da) { da = false; try { wm.removeViewImmediate(this); } catch (Exception ignored) {} }
        invalidate();
    }
    private void wach() { h.removeCallbacks(ruhe); h.postDelayed(ruhe, 20000); }
    private void auf() { offen = true; hinweis = false; wahl = jetzt; wach(); zeig(); }
    private void nimm(int n) { if (n < 0 || n >= alle.size()) return; if (n == jetzt) { offen = false; zeig(); return; } s.heim("waehle", n); }
    private void springen() { int n; try { n = Integer.parseInt(getippt); } catch (Exception e) { n = 0; } getippt = ""; if (n >= 1 && n <= alle.size()) nimm(n - 1); zeig(); }

    /** true = Taste gehört uns, SmartTube bekommt sie nicht. Ausgelöst wird beim Loslassen, sonst landet das Loslassen in der nächsten App. */
    boolean taste(KeyEvent e) {
        int k = e.getKeyCode(); boolean runter = e.getAction() == KeyEvent.ACTION_DOWN, neu = runter && e.getRepeatCount() == 0; if (alle.isEmpty()) return false;
        if (k >= KeyEvent.KEYCODE_0 && k <= KeyEvent.KEYCODE_9) { if (neu && getippt.length() < 4) { getippt += k - KeyEvent.KEYCODE_0; h.removeCallbacks(springe); h.postDelayed(springe, 1600); zeig(); } return true; }
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_NUMPAD_ENTER:
                if (!runter) { if (!getippt.isEmpty()) { h.removeCallbacks(springe); springen(); } else if (offen) nimm(wahl); else auf(); } return true;
            case KeyEvent.KEYCODE_MENU: case KeyEvent.KEYCODE_GUIDE: case KeyEvent.KEYCODE_PROG_RED: if (!runter) { if (offen) { offen = false; zeig(); } else auf(); } return true;
            case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_DPAD_DOWN: if (offen) { if (runter) { wahl = (wahl + (k == KeyEvent.KEYCODE_DPAD_UP ? -1 : 1) + alle.size()) % alle.size(); wach(); zeig(); } } else if (!runter) s.heim("taste", k == KeyEvent.KEYCODE_DPAD_UP ? 1 : -1); return true;
            case KeyEvent.KEYCODE_CHANNEL_UP: if (!runter) s.heim("taste", 1); return true;
            case KeyEvent.KEYCODE_CHANNEL_DOWN: if (!runter) s.heim("taste", -1); return true;
            case KeyEvent.KEYCODE_BACK: if (!runter) { if (offen) { offen = false; zeig(); } else s.heim("taste", 0); } return true;
            case KeyEvent.KEYCODE_DPAD_LEFT: case KeyEvent.KEYCODE_DPAD_RIGHT: if (!runter && !offen) s.heim("taste", 0); return true;
        }
        return false;
    }
    private float zeile() { return Ui.d(getContext(), 52); }
    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() != MotionEvent.ACTION_UP) return true;
        if (!offen) auf(); else if (e.getX() > Ui.d(getContext(), 400)) { offen = false; zeig(); } else { int n = (int) Math.floor((e.getY() - Ui.d(getContext(), 78) + oben) / zeile()); if (n >= 0 && n < alle.size()) { wahl = n; nimm(n); } }
        return true;
    }
    /** Mausrad */
    @Override public boolean onGenericMotionEvent(MotionEvent e) {
        if (!offen || e.getAction() != MotionEvent.ACTION_SCROLL) return super.onGenericMotionEvent(e);
        wahl = Math.max(0, Math.min(alle.size() - 1, wahl - Math.round(e.getAxisValue(MotionEvent.AXIS_VSCROLL)))); wach(); zeig(); return true;
    }
    @Override protected void onDraw(Canvas c) {
        float e = Ui.d(getContext(), 1), H = getHeight(), W = getWidth();
        if (offen) {
            p.setColor(0xF514171D); c.drawRect(0, 0, 400 * e, H, p); float z = zeile(), y0 = 78 * e, platz = H - y0; oben = Math.max(0, Math.min(alle.size() * z - platz + 12 * e, wahl * z - platz * .42f));
            c.save(); c.clipRect(0, y0, 400 * e, H);
            for (int i = 0; i < alle.size(); i++) {
                float y = y0 + i * z - oben; if (y > H || y + z < y0) continue; boolean an = i == wahl;
                if (an) { p.setColor(0xFFF6F7F9); c.drawRoundRect(new RectF(16 * e, y, 384 * e, y + z), 12 * e, 12 * e, p); }
                String t = (i + 1) + "   " + alle.get(i).name; p.setTypeface(Ui.halb); p.setTextSize(25 * e); p.setColor(an ? Ui.DUNKEL : Ui.TEXT); while (p.measureText(t) > 340 * e && t.length() > 4) t = t.substring(0, t.length() - 1); c.drawText(t, 34 * e, y + z / 2 + 9 * e, p);
                if (i == jetzt && !an) { p.setColor(Ui.ROT); c.drawRoundRect(new RectF(16 * e, y + 14 * e, 20 * e, y + z - 14 * e), 2 * e, 2 * e, p); }
            }
            c.restore(); p.setTypeface(Ui.fett); p.setTextSize(28 * e); p.setColor(Ui.TEXT); c.drawText("Kanallar", 32 * e, 52 * e, p);
        } else if (hinweis && !alle.isEmpty()) {
            String a = (jetzt + 1) + "   " + alle.get(jetzt).name, b = "OK: Kanal listesi"; p.setTypeface(Ui.halb); p.setTextSize(30 * e); float w = p.measureText(a); p.setTextSize(17.4f * e); w = Math.max(w, p.measureText(b)) + 60 * e;
            RectF r = new RectF(48 * e, H - 140 * e, 48 * e + w, H - 40 * e); p.setColor(0xE616191F); c.drawRoundRect(r, 16 * e, 16 * e, p); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.5f * e); p.setColor(0xFF5A606E); c.drawRoundRect(r, 16 * e, 16 * e, p); p.setStyle(Paint.Style.FILL);
            p.setTextSize(30 * e); p.setColor(Ui.TEXT); c.drawText(a, r.left + 30 * e, r.top + 46 * e, p); p.setTextSize(17.4f * e); p.setColor(0xFFC4CAD4); c.drawText(b, r.left + 30 * e, r.top + 77 * e, p);
        }
        if (!getippt.isEmpty()) { p.setTypeface(Ui.fett); p.setTextSize(60 * e); p.setColor(Ui.TEXT); p.setShadowLayer(8 * e, 0, 2 * e, 0xC0000000); c.drawText(getippt, W - 50 * e - p.measureText(getippt), 92 * e, p); p.clearShadowLayer(); }
    }
}
