package il.ozerishi.sedarim;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * החיבור לעוזר האישי: content://il.ozerishi.sedarim.link, רק דרך ContentResolver.call. החוזה: docs/link.md.
 * המערכת לא אוכפת הרשאות על call(), ולכן הבדיקה כאן, בכל קריאה.
 */
public final class LinkProvider extends ContentProvider {
    /** 2: ימים שעברו (date) וחיסור (absent). 3: סדר גמיש, וזמן לימוד בלי שעות (add). */
    static final int API = 3;
    static final String PERMISSION = "il.ozerishi.permission.LINK";

    @Override public boolean onCreate() { return true; }

    @Override public Bundle call(final String method, String arg, Bundle extras) {
        final Context c = getContext();
        if (c == null) return error("no_answer", "unavailable");
        if (c.checkCallingOrSelfPermission(PERMISSION) != PackageManager.PERMISSION_GRANTED) {
            throw new SecurityException("נדרשת ההרשאה " + PERMISSION);
        }
        final Bundle in = extras == null ? new Bundle() : extras;
        // הנתונים נקראים ונכתבים רק מה-thread הראשי
        FutureTask<Bundle> t = new FutureTask<>(() -> handle(c, method == null ? "" : method, in));
        if (Looper.myLooper() == Looper.getMainLooper()) t.run();
        else new Handler(Looper.getMainLooper()).post(t);
        try {
            return t.get(4, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            // מה שלא התחיל לא ירוץ אחרי שכבר אמרנו שזה לא הצליח
            t.cancel(false);
            return error("no_answer", "האפליקציה שמירת סדרים לא ענתה.");
        } catch (Exception e) {
            Files.log("חיבור " + method + ": " + e);
            return error("internal", "משהו השתבש בשמירת סדרים.");
        }
    }

    private static Bundle ok() {
        Bundle b = new Bundle();
        b.putBoolean("ok", true);
        b.putInt("api", API);
        return b;
    }

    private static Bundle error(String code, String m) {
        Bundle b = new Bundle();
        b.putBoolean("ok", false);
        b.putInt("api", API);
        b.putString("error", m);
        b.putString("code", code);
        return b;
    }

    private static String str(Bundle in, String k) {
        Object v = in.get(k);
        return v == null || String.valueOf(v).trim().length() == 0 ? null : String.valueOf(v).trim();
    }

    /** מספר, או מחרוזת של מספר. בלעדיו -1. */
    private static int minutes(Bundle in, String k) {
        try {
            String v = str(in, k);
            return v == null ? -1 : Math.max(0, Integer.parseInt(v));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static Bundle handle(Context c, String method, Bundle in) throws Exception {
        Files.initLog(c);
        Data.Now now = Store.now(c);
        Data d = Store.get(c);
        Bundle b = ok();
        try {
            long rd = Link.day(now, str(in, "date"));
            switch (method) {
                case "info":
                    b.putString("version", c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName);
                    b.putString("summary", Link.summary(d, now));
                    return b;
                case "sedarim":
                    b.putString("json", Link.seders(d, rd).toString());
                    return b;
                case "today":
                    b.putString("json", Link.today(d, now, rd).toString());
                    return b;
                case "arrive": {
                    Link.Did o = Link.arrive(d, now, rd, str(in, "seder"), str(in, "time"), minutes(in, "late_minutes"), Boolean.parseBoolean(str(in, "excused")));
                    save(c, o, true);
                    b.putInt("late", o.late);
                    b.putInt("after", o.after);
                    b.putBoolean("excused", o.excused);
                    b.putString("closed", o.closed);
                    return result(b, o);
                }
                case "leave": {
                    Link.Did o = Link.leave(d, now, rd, str(in, "seder"), str(in, "time"));
                    save(c, o, false);
                    return result(b, o);
                }
                case "back": {
                    Link.Did o = Link.back(d, now, rd, str(in, "seder"), str(in, "time"));
                    save(c, o, true);
                    return result(b, o);
                }
                case "absent": {
                    Link.Did o = Link.absent(d, now, rd, str(in, "seder"));
                    save(c, o, false);
                    return result(b, o);
                }
                case "add": {
                    Link.Did o = Link.add(d, now, rd, str(in, "seder"), minutes(in, "minutes"));
                    save(c, o, false);
                    b.putInt("minutes", o.min);
                    b.putInt("total", d.eval(rd, str(in, "seder"), now).study);
                    return result(b, o);
                }
                case "study": {
                    JSONArray a = Link.study(d, now, str(in, "period"), str(in, "seder"));
                    int n = 0;
                    for (int i = 0; i < a.length(); i++) n += a.getJSONObject(i).getInt("minutes");
                    b.putInt("minutes", n);
                    b.putString("json", a.toString());
                    return b;
                }
                case "pay":
                    b.putString("json", Link.pay(d, now, str(in, "period"), str(in, "kollel")).toString());
                    return b;
                case "undo": {
                    Link.Did o = Link.undo(d, now, str(in, "seder"), log(c));
                    Prefs.store(c).edit().putString("link_log", o.undo.getJSONArray("log").toString()).commit();
                    Store.last = null;
                    Store.save(c);
                    b.putString("what", o.what);
                    b.putString("name", o.name);
                    b.putString("time", o.time);
                    return b;
                }
                default:
                    return error("unsupported", "unsupported");
            }
        } catch (Link.No e) {
            b = error(e.code, e.getMessage());
            b.putString("name", e.name);
            if (e.json != null) b.putString("json", e.json.toString());
            return b;
        }
    }

    private static Bundle result(Bundle b, Link.Did o) {
        b.putString("name", o.name);
        b.putString("time", o.time);
        b.putBoolean("already", o.already);
        return b;
    }

    /** נשמר, כי בין הרישום לביטול התהליך של האפליקציה בדרך כלל כבר נסגר. */
    private static JSONArray log(Context c) {
        try {
            return new JSONArray(Prefs.store(c).getString("link_log", "[]"));
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    private static void save(Context c, Link.Did o, boolean in) throws JSONException {
        if (o.undo == null) return;
        long today = Store.now(c).rd;
        Prefs.store(c).edit().putString("link_log", Link.push(log(c), o.undo, today).toString()).commit();
        Store.last = null;
        // הביטול במסך "היום" מכיר לחיצה פשוטה של היום: בלי אישור איחור או חיסור, ובלי תיקון של יציאה שנרשמה לבד
        JSONObject before = o.undo.getJSONObject("before").getJSONObject(o.undo.getString("id"));
        if (o.rd == today && !o.what.equals("excuse") && !o.what.equals("absent") && !o.what.equals("add") && !before.optBoolean("auto")) {
            Store.Last l = new Store.Last();
            l.rd = o.rd;
            l.id = o.undo.getString("id");
            l.min = o.min;
            l.in = in;
            l.at = SystemClock.elapsedRealtime();
            for (java.util.Iterator<String> it = o.undo.getJSONObject("before").keys(); it.hasNext(); ) {
                String k = it.next();
                if (!k.equals(l.id)) l.other = k;
            }
            Store.last = l;
        }
        Store.save(c);
        Reminders.clear(c);
    }

    // ---------- רק call ----------

    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    @Override public String getType(Uri u) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
