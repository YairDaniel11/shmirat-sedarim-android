package il.ozerishi.sedarim;

import android.content.Context;
import android.content.SharedPreferences;

/** העדפות של המכשיר הזה (מראה, תזכורות, גיבוי). הסדרים והרישומים עצמם ב-Store. */
final class Prefs {
    private Prefs() { }

    static final int MODE_SYSTEM = 0, MODE_LIGHT = 1, MODE_DARK = 2;
    static final String[] MODE_NAMES = {"לפי המערכת", "בהיר", "כהה"};
    static final String[] SIZE_NAMES = {"רגיל", "גדול", "גדול מאוד"};
    static final float[] SIZES = {1.0f, 1.18f, 1.36f};

    static SharedPreferences store(Context c) {
        return c.getSharedPreferences("sedarim", Context.MODE_PRIVATE);
    }

    static int palette(Context c) { return store(c).getInt("palette", 2); }
    static int mode(Context c) { return store(c).getInt("mode", MODE_SYSTEM); }
    static int textSize(Context c) { return store(c).getInt("size", 0); }

    static void setInt(Context c, String key, int v) { store(c).edit().putInt(key, v).apply(); }
    static void setBool(Context c, String key, boolean v) { store(c).edit().putBoolean(key, v).apply(); }

    /** שורת המקשים למטה: 0 לפי המכשיר, 1 מוצגת, 2 מוסתרת. */
    static final int BAR_AUTO = 0, BAR_SHOW = 1, BAR_HIDE = 2;
    static int bar(Context c) { return store(c).getInt("bar", BAR_AUTO); }
    /** נגעו פעם במסך: יש כאן מסך מגע אמיתי, גם אם יש מקשים. */
    static boolean touched(Context c) { return store(c).getBoolean("touched", false); }

    /** לחצו פעם על מקש חיצים, תוכנה או מספר: יש כאן מקשים, גם אם המערכת לא מדווחת עליהם. */
    static boolean keyed(Context c) { return store(c).getBoolean("keyed", false); }

    /** משתנה כשמשהו שמשפיע על המראה משתנה, כדי לבנות את המסך מחדש. */
    static String looksKey(Context c) {
        return palette(c) + "/" + mode(c) + "/" + textSize(c) + "/" + Ui.systemDark(c);
    }

    /** "עוד מעט" בתזכורת: כמה דקות. */
    static int snooze(Context c) { return store(c).getInt("snooze", 10); }
    /** צליל בתזכורת כשהטלפון לא במצב שקט. */
    static boolean sound(Context c) { return store(c).getBoolean("sound", true); }
    static boolean autoBackup(Context c) { return store(c).getBoolean("auto_backup", true); }

    static boolean welcomed(Context c) { return store(c).getBoolean("welcomed", false); }

    /** מצב התזכורות: "יום:סדר:s/e" -> -1 כבר הוצגה, או הזמן שאליו נדחתה. */
    static String reminders(Context c) { return store(c).getString("reminders", "{}"); }
    static void setReminders(Context c, String v) { store(c).edit().putString("reminders", v).apply(); }
}
