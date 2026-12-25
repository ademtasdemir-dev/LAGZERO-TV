package de.lagzero.tvsim;
import android.app.Activity; import android.content.*; import android.media.tv.TvContract; import android.os.Bundle;
public class Setup extends Activity {
    @Override protected void onCreate(Bundle b) { super.onCreate(b); String in = TvContract.buildInputId(new ComponentName(this, Tuner.class)); getContentResolver().delete(TvContract.buildChannelsUriForInput(in), null, null);
        String[] n = {"Das Erste HD","ZDF HD","RTL","Al Jazeera","A HABER","SHOW TV","HABERTÜRK HD","Kral Pop TV","EURO D","ATV HD","ATV","Dream Türk","KANAL 7 HD","TRT HABER HD","TGRT HABER HD","STAR TV HD","TRT 1","TRT 1 HD","NOW HD","TV8 HD","BEYAZ TV","KANAL D HD","HABER GLOBAL HD","CNN TÜRK","TRT TÜRK","TRT ÇOCUK","Diyanet TV","Radyo Test","Defekt TV"};
        for (int i = 0; i < n.length; i++) { ContentValues v = new ContentValues(); v.put("input_id", in); v.put("type", "TYPE_DVB_S2"); v.put("service_type", n[i].startsWith("Radyo") ? "SERVICE_TYPE_AUDIO" : "SERVICE_TYPE_AUDIO_VIDEO"); v.put("display_number", "" + (i + 1)); v.put("display_name", n[i]); v.put("original_network_id", 1070); v.put("transport_stream_id", 100 + i / 6); v.put("service_id", 1000 + i); getContentResolver().insert(TvContract.Channels.CONTENT_URI, v); }
        setResult(RESULT_OK); android.util.Log.i("TVSIM", "angelegt " + n.length); finish(); }
}
