package de.lagzero.tv;

import android.content.*;
import android.content.pm.PackageInstaller;
import java.io.*;

/** Installiert APKs vom USB-Stick über den Installer des Systems. */
public class InstallReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        int s = i.getIntExtra(PackageInstaller.EXTRA_STATUS, -99);
        if (s == PackageInstaller.STATUS_PENDING_USER_ACTION) { Intent f = i.getParcelableExtra(Intent.EXTRA_INTENT); if (f != null) c.startActivity(f.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return; }
        Ui.init(c);
        if (s == PackageInstaller.STATUS_SUCCESS) Ui.toast(c, "Fertig installiert ✓");
        else if (s != PackageInstaller.STATUS_FAILURE_ABORTED) Ui.toast(c, "Hat nicht geklappt: " + i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
    }
    static void installiere(Context c, File f) throws IOException {
        PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        int id = pi.createSession(new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL));
        try (PackageInstaller.Session s = pi.openSession(id)) {
            try (OutputStream o = s.openWrite("app", 0, f.length()); InputStream i = new FileInputStream(f)) { byte[] b = new byte[65536]; int n; while ((n = i.read(b)) > 0) o.write(b, 0, n); s.fsync(o); }
            int fl = android.app.PendingIntent.FLAG_UPDATE_CURRENT | (android.os.Build.VERSION.SDK_INT >= 31 ? android.app.PendingIntent.FLAG_MUTABLE : 0);
            s.commit(android.app.PendingIntent.getBroadcast(c, id, new Intent(c, InstallReceiver.class), fl).getIntentSender());
        }
    }
}
