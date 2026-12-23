package il.ozerishi.sedarim;

import android.content.Context;

import org.json.JSONObject;

import java.io.File;
import java.util.Calendar;

/** הנתונים בזיכרון ובקובץ פנימי אחד (files/data.json). הכול נקרא ונכתב מה-thread הראשי. */
final class Store {
    private Store() { }

    private static Data data;
    /** מצב לפני השינוי הגדול האחרון (מילוי כמה ימים, שחזור), לביטול. */
    private static String before;
    /** הודעה חד-פעמית על קובץ פגום. */
    static String problem;

    static final class Last {
        long rd;
        String id;
        /** סדר אחר שנסגר באותה לחיצה. */
        String other;
        int min;
        boolean in;
        long at;
    }

    /** הלחיצה האחרונה על הגעתי/יצאתי, לביטול ולמניעת לחיצה כפולה. */
    static Last last;

    private static File file(Context c) { return new File(c.getFilesDir(), "data.json"); }
    private static File old(Context c) { return new File(c.getFilesDir(), "data-old.json"); }

    static long today() {
        return HebDate.rdOf(Calendar.getInstance());
    }

    static int minute() {
        Calendar k = Calendar.getInstance();
        return k.get(Calendar.HOUR_OF_DAY) * 60 + k.get(Calendar.MINUTE);
    }

    static Data get(Context c) {
        if (data != null) return data;
        File f = file(c);
        if (f.isFile() || old(c).isFile()) {
            for (File x : new File[]{f, old(c)}) {
                try {
                    data = Data.fromJson(new JSONObject(Files.readUtf8(x)));
                    break;
                } catch (Throwable t) {
                    Files.log("קריאת " + x.getName() + ": " + t);
                }
            }
            if (data == null || !readable(f)) {
                File bad = new File(c.getFilesDir(), "data-broken.json");
                f.renameTo(bad);
                problem = data == null ? "קובץ הרישומים נפגם ולא נקרא. אפשר לשחזר מהגיבוי בהגדרות."
                        : "קובץ הרישומים נפגם. נטען העותק שלפניו, וייתכן שחסר הרישום האחרון.";
            }
        }
        if (data == null) data = Data.fresh(today());
        return data;
    }

    private static boolean readable(File f) {
        try {
            Data.fromJson(new JSONObject(Files.readUtf8(f)));
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** שומר, מתזמן מחדש את התזכורות ומגבה. */
    static void save(Context c) {
        try {
            File f = file(c);
            // העותק הקודם נשמר לפני כל החלפה
            if (f.isFile()) f.renameTo(old(c));
            Files.writeAtomic(f, get(c).toJson().toString());
        } catch (Throwable t) {
            Files.log("שמירה: " + t);
            problem = "הרישום לא נשמר. ייתכן שאין מקום פנוי בטלפון.";
        }
        Reminders.update(c);
        Backup.auto(c);
    }

    /** הרגע הנוכחי ביום הסדר, אחרי סגירה של סדרים שנשארו פתוחים. */
    static Data.Now now(Context c) {
        Data d = get(c);
        long t = today();
        int m = minute();
        if (d.autoClose(t, m)) save(c);
        return d.logical(t, m);
    }

    static void replace(Context c, Data d) {
        snapshot(c);
        data = d;
        last = null;
        save(c);
    }

    static void snapshot(Context c) {
        try {
            before = get(c).toJson().toString();
        } catch (Throwable t) {
            before = null;
        }
    }

    static boolean canRevert() {
        return before != null;
    }

    static void revert(Context c) {
        try {
            data = Data.fromJson(new JSONObject(before));
            before = null;
            save(c);
        } catch (Throwable t) {
            Files.log("ביטול: " + t);
        }
    }
}
