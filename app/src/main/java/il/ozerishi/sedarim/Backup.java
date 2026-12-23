package il.ozerishi.sedarim;

import android.content.Context;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** גיבוי לקובץ Ozer/sedarim-backup.json, ושחזור ממנו או מגיבוי של התוסף "שמירת סדרים" לאוצריא. */
final class Backup {
    private Backup() { }

    static final String FILE = "sedarim-backup.json";
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static Context app;
    private static final Runnable write = () -> {
        try {
            Data d = Store.get(app);
            // לא דורסים גיבוי קודם כשעוד אין מה לגבות
            if (!d.days.isEmpty()) Files.writeAtomic(file(app), d.toJson().toString(1));
        } catch (Throwable t) {
            Files.log("גיבוי אוטומטי: " + t);
        }
    };

    static File file(Context c) {
        return new File(Files.dataDir(c), FILE);
    }

    static void auto(Context c) {
        if (!Prefs.autoBackup(c)) return;
        app = c.getApplicationContext();
        main.removeCallbacks(write);
        main.postDelayed(write, 4000);
    }

    static final class Found {
        File file;
        Data data;
        boolean plugin;
    }

    static Found parse(String s) throws JSONException {
        JSONObject o;
        try {
            o = new JSONObject(s);
        } catch (JSONException e) {
            throw new JSONException("זה לא קובץ גיבוי");
        }
        Found f = new Found();
        f.plugin = TrackerImport.is(o);
        f.data = f.plugin ? TrackerImport.parse(o, Store.today()) : Data.fromJson(o);
        return f;
    }

    /** קובצי גיבוי שנמצאו בתיקיית Ozer, בהורדות ובשורש האחסון. */
    static List<Found> scan(Context c) {
        List<Found> l = new ArrayList<>();
        File sd = Environment.getExternalStorageDirectory();
        List<File> dirs = new ArrayList<>();
        dirs.add(Files.dataDir(c));
        File down = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        for (File d : new File[]{new File(sd, "Ozer"), down, sd}) if (!dirs.contains(d)) dirs.add(d);
        for (File d : dirs) {
            File[] fs = d.listFiles();
            if (fs == null) continue;
            for (File f : fs) {
                if (!f.getName().endsWith(".json") || f.length() > 20 * 1024 * 1024 || f.length() < 20) continue;
                try {
                    String s = Files.readUtf8(f);
                    if (!s.contains(TrackerImport.FORMAT) && !s.contains("il.ozerishi.sedarim")) continue;
                    Found x = parse(s);
                    x.file = f;
                    l.add(x);
                } catch (Throwable ignored) {
                }
            }
        }
        Collections.sort(l, (a, b) -> a.file.lastModified() > b.file.lastModified() ? -1 : a.file.lastModified() < b.file.lastModified() ? 1 : 0);
        return l;
    }

    static int count(Data d) {
        int n = 0;
        for (Map<String, Data.Rec> m : d.days.values()) n += m.size();
        return n;
    }

    /** מוסיף רק רישומים שחסרים. מחזיר כמה נוספו. */
    static int merge(Data to, Data from) {
        int n = 0;
        for (Map.Entry<Long, Map<String, Data.Rec>> d : from.days.entrySet()) {
            for (Map.Entry<String, Data.Rec> e : d.getValue().entrySet()) {
                if (to.def(e.getKey(), d.getKey()) == null || Data.written(to.rec(d.getKey(), e.getKey()))) continue;
                to.put(d.getKey(), e.getKey(), e.getValue().copy());
                n++;
            }
        }
        return n;
    }
}
