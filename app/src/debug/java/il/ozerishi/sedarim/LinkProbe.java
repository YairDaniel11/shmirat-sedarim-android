package il.ozerishi.sedarim;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;

/** בדיקה: קורא לממשק של העוזר, כמו שהעוזר קורא לו, וכותב את התשובה ליומן. */
public final class LinkProbe extends BroadcastReceiver {
    @Override public void onReceive(final Context c, final Intent i) {
        new Thread(() -> {
            String s;
            try {
                Bundle in = i.getExtras() == null ? new Bundle() : i.getExtras();
                Bundle b = c.getContentResolver().call(Uri.parse("content://il.ozerishi.sedarim.link"), in.getString("m"), null, in);
                StringBuilder o = new StringBuilder();
                for (String k : new java.util.TreeSet<>(b.keySet())) o.append(k).append('=').append(b.get(k)).append("; ");
                s = o.toString();
            } catch (Throwable t) {
                s = "THROW " + t;
            }
            Log.i("SedarimLink", in(i) + " -> " + s);
        }).start();
    }

    private static String in(Intent i) {
        return "#" + i.getStringExtra("n") + " " + i.getStringExtra("m");
    }
}
