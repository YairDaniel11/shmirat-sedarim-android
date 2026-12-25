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
                if ("open".equals(in.getString("m"))) {
                    c.startActivity(new Intent("il.ozerishi.sedarim.action." + in.getString("screen")).setPackage(c.getPackageName())
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("seder", in.getString("seder")).putExtra("add", in.getString("add")).putExtra("date", in.getString("date")));
                    Log.i("SedarimLink", in(i) + " -> opened");
                    return;
                }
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
