package il.ozerishi.sedarim;

import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** הגדרות: סדרים, תקופות, חישוב, תזכורות, מראה וגיבוי. */
final class SettingsScreen extends Screen {
    static final int REQ_FILE = 71;
    private LinearLayout col;
    private ScrollView sv;

    SettingsScreen(MainActivity a) { super(a); }

    @Override View build() {
        col = ui.column();
        col.setPadding(0, 0, 0, ui.dp(12));
        sv = a.scroll(col);
        return sv;
    }

    private void row(String title, String value, Runnable r) {
        View v = (View) Dialogs.row(ui, col, title, value, x -> r.run()).getParent();
        v.setTag(title);
        v.setPadding(ui.dp(16), ui.dp(7), ui.dp(16), ui.dp(7));
        v.setMinimumHeight(ui.dp(46));
    }

    private void section(String s) {
        TextView t = ui.section(s);
        t.setPadding(ui.dp(16), ui.dp(12), ui.dp(16), ui.dp(2));
        col.addView(t);
    }

    static String days(int mask) {
        if (mask == 0x1F) return "ראשון עד חמישי";
        if (mask == 0x3F) return "ראשון עד שישי";
        if (mask == 0x7F) return "כל השבוע";
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 7; i++) if ((mask >> i & 1) != 0) b.append(b.length() > 0 ? ", " : "").append(i == 6 ? "שבת" : Span.LETTERS[i] + "'");
        return b.length() == 0 ? "אין ימים" : b.toString();
    }

    @Override void refresh() {
        final Data d = Store.get(a);
        final long today = Store.now(a).rd;
        View f = a.getCurrentFocus();
        Object tag = f == null ? null : f.getTag();
        int y = sv.getScrollY();
        a.setTitles("הגדרות", "");
        col.removeAllViews();

        section("סדרים");
        for (final Data.Seder s : d.seders) {
            Data.Hours h = d.rule(today).s.get(s.id);
            if (h == null) continue;
            row(s.name, h.on ? (h.flex ? Report.when(d.def(s.id, today)) : Calc.range(h.start, h.end)) + ", " + days(h.days) : "לא פעיל",
                    () -> a.startActivity(new Intent(a, SederActivity.class).putExtra("id", s.id)));
        }
        if (d.seders.size() < 6) row("הוספת סדר", "", () -> a.startActivity(new Intent(a, SederActivity.class)));

        section("תקופות עם שעות אחרות");
        for (int i = 0; i < d.periods.size(); i++) {
            final int k = i;
            Data.Period p = d.periods.get(i);
            row(p.name.length() == 0 ? "תקופה" : p.name, Span.hebDay(p.from) + " עד " + Span.hebDay(p.to) + (p.off ? ", בלי סדרים" : ", שעות אחרות"),
                    () -> a.startActivity(new Intent(a, PeriodActivity.class).putExtra("i", k)));
        }
        row("הוספת תקופה", d.periods.isEmpty() ? "למשל בין הזמנים, או שעות מיוחדות באלול" : "", () -> a.startActivity(new Intent(a, PeriodActivity.class)));

        section("לוח וחישוב");
        row("סדרים בחול המועד", d.cholOff ? "אין" : "יש, כרגיל", () -> {
            d.cholOff = !d.cholOff;
            save();
        });
        row("דרגות איחור", d.grades ? "עד " + d.grade1 + " דקות, עד " + d.grade2 + ", ויותר" : "כבוי", this::grades);
        row("החודש מתחיל ביום", (d.gregorian ? d.monthStart + " בחודש הלועזי" : HebDate.gematria(d.monthStart) + " בחודש העברי"), this::monthStart);
        row("ספירה מתאריך", d.trackingFrom == 0 ? "מהתחלה" : Span.dayTitle(d.trackingFrom) + " " + HebDate.gematria(HebDate.yearOf(d.trackingFrom) % 1000),
                () -> DatePick.show(ui, a, "ממתי לספור \"לא נרשם\"", d.trackingFrom == 0 ? today : d.trackingFrom, rd -> {
                    d.trackingFrom = rd;
                    save();
                }));
        row("השם בדוח", d.name.length() == 0 ? "בלי שם" : d.name, () -> ui.input("השם בדוח", d.name, s -> {
            d.name = s;
            save();
        }));

        section("צפי תשלום");
        StringBuilder on = new StringBuilder();
        for (Pay.Kollel k : d.kollels) on.append(on.length() == 0 ? "" : ", ").append(k.name);
        row("כמה מקבלים בכולל", on.length() == 0 ? "כבוי. הורדות ותוספות, וצפי לחודש" : on.toString(), () -> PayActivity.pick(a, ui));

        section("תזכורות");
        blocked();
        row("צליל", Prefs.sound(a) ? "כשהטלפון שקט: רטט בלבד" : "רטט בלבד, תמיד", () -> {
            Prefs.setBool(a, "sound", !Prefs.sound(a));
            refresh();
        });
        row("\"עוד מעט\" מזכיר אחרי", Calc.words(Prefs.snooze(a)), () -> Dialogs.number(ui, a, "אחרי כמה דקות להזכיר שוב?", null, 1, 60, Prefs.snooze(a), v -> {
            Prefs.setInt(a, "snooze", v);
            refresh();
        }));
        row("בדיקת תזכורת", "רטט וצליל, כמו בתזכורת אמיתית", () -> Reminders.signal(a));

        section("מראה");
        row("צבע", Ui.PALETTE_NAMES[Prefs.palette(a)], () -> ui.choose("צבע", Ui.PALETTE_NAMES, Prefs.palette(a), i -> looks("palette", i)));
        row("רקע", Prefs.MODE_NAMES[Prefs.mode(a)], () -> ui.choose("רקע", Prefs.MODE_NAMES, Prefs.mode(a), i -> looks("mode", i)));
        row("גודל הכתב", Prefs.SIZE_NAMES[Prefs.textSize(a)], () -> ui.choose("גודל הכתב", Prefs.SIZE_NAMES, Prefs.textSize(a), i -> looks("size", i)));

        // שורת המקשים קיימת רק במסך קטן, ובמגע בלי מקשים אין בה צורך
        final boolean bar = BaseActivity.bar(a);
        if (BaseActivity.keypad(a) && (bar || BaseActivity.hardKeys(a))) {
            row("שורת המקשים למטה", bar ? "מוצגת" : "מוסתרת", () -> {
                Prefs.setInt(a, "bar", bar ? Prefs.BAR_HIDE : Prefs.BAR_SHOW);
                a.applyBar();
                refresh();
                if (bar) a.toast("השורה הוסתרה. המקשים ממשיכים לעבוד: השמאלי לתפריט, הימני לחזרה.");
            });
        }

        section("גיבוי");
        row("גיבוי לבד", Prefs.autoBackup(a) ? "פועל, אחרי כל שינוי" : "כבוי", () -> {
            Prefs.setBool(a, "auto_backup", !Prefs.autoBackup(a));
            refresh();
        });
        row("גיבוי עכשיו", "", () -> a.withStorage(this::backup));
        row("שחזור או ייבוא", "מגיבוי, או מהתוסף \"שמירת סדרים\" לאוצריא", () -> a.withStorage(this::scan));

        section("כללי");
        row("עזרה", "", this::help);
        row("אודות", "גרסה " + version(), this::about);

        View g = tag == null ? null : col.findViewWithTag(tag);
        if (g == null) g = col.findViewWithTag(d.seders.isEmpty() ? "הוספת סדר" : d.seders.get(0).name);
        if (g != null) g.requestFocus();
        sv.scrollTo(0, y);
    }

    private void save() {
        Store.save(a);
        refresh();
    }

    private void looks(String key, int v) {
        Prefs.setInt(a, key, v);
        a.recreate();
    }

    private String version() {
        try {
            android.content.pm.PackageInfo p = a.getPackageManager().getPackageInfo(a.getPackageName(), 0);
            // סימני כיוון, כדי ש-"v1.0 (9)" לא יתהפך בתוך עברית
            return "\u200E" + p.versionName + "\u200E";
        } catch (Throwable t) {
            return "";
        }
    }

    /** הרשאות חסרות שימנעו תזכורת. */
    private void blocked() {
        NotificationManager nm = (NotificationManager) a.getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 24 && !nm.areNotificationsEnabled()) {
            row("התזכורות חסומות", "אין הרשאת התראות. אישור פותח את ההגדרה.", () -> open(Build.VERSION.SDK_INT >= 26
                    ? new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, a.getPackageName())
                    : new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.getPackageName()))));
        } else if (!Reminders.canExact(a)) {
            row("התזכורות עלולות לאחר", "אין הרשאת שעון מדויק. אישור פותח את ההגדרה.", () ->
                    open(new Intent("android.settings.REQUEST_SCHEDULE_EXACT_ALARM", Uri.parse("package:" + a.getPackageName()))));
        } else if (Build.VERSION.SDK_INT >= 34 && !nm.canUseFullScreenIntent()) {
            row("התזכורת לא תפתח חלון", "חסרה הרשאה להתראה במסך מלא. אישור פותח את ההגדרה.", () ->
                    open(new Intent("android.settings.MANAGE_APP_USE_FULL_SCREEN_INTENT", Uri.parse("package:" + a.getPackageName()))));
        }
    }

    private void open(Intent i) {
        try {
            a.startActivity(i);
        } catch (Throwable t) {
            a.toast("ההגדרה לא נפתחה. אפשר למצוא אותה בהגדרות הטלפון.");
        }
    }

    private void grades() {
        final Data d = Store.get(a);
        if (d.grades) {
            ui.choose("דרגות איחור", new String[]{"שינוי הדרגות", "כיבוי"}, 0, i -> {
                if (i == 0) gradeLimits();
                else {
                    d.grades = false;
                    save();
                }
            });
        } else {
            gradeLimits();
        }
    }

    private void gradeLimits() {
        final Data d = Store.get(a);
        Dialogs.number(ui, a, "דרגה א'", "איחור של עד כמה דקות?", 1, 90, d.grade1, x ->
                Dialogs.number(ui, a, "דרגה ב'", "איחור של עד כמה דקות? יותר מזה הוא דרגה ג'.", x + 1, 120, Math.max(x + 1, d.grade2), y -> {
                    d.grade1 = x;
                    d.grade2 = y;
                    d.grades = true;
                    save();
                }));
    }

    private void monthStart() {
        final Data d = Store.get(a);
        ui.choose("איזה חודש?", new String[]{"חודש עברי", "חודש לועזי"}, d.gregorian ? 1 : 0, i ->
                Dialogs.number(ui, a, "באיזה יום מתחיל החודש?", "למשל 20, לדוח מכ' עד י\"ט. בדרך כלל 1.", 1, 30, d.monthStart, v -> {
                    d.gregorian = i == 1;
                    d.monthStart = v;
                    save();
                }));
    }

    // ---------- גיבוי ----------

    private void backup() {
        try {
            byte[] b = Store.get(a).toJson().toString(1).getBytes("UTF-8");
            String where;
            if (Build.VERSION.SDK_INT >= 29) {
                where = Out.save(a, Backup.FILE, "application/json", b);
            } else {
                Files.writeAtomic(Backup.file(a), new String(b, "UTF-8"));
                where = "בתיקייה " + Backup.file(a).getParentFile().getName() + ": " + Backup.FILE;
            }
            ui.message("הגיבוי נשמר", where);
        } catch (Throwable t) {
            Files.log("גיבוי: " + t);
            ui.message("הגיבוי לא נשמר", "אי אפשר לכתוב לאחסון. ייתכן שחסרה הרשאה או מקום.");
        }
    }

    private void scan() {
        List<String> n = new ArrayList<>();
        List<Runnable> r = new ArrayList<>();
        for (final Backup.Found f : Backup.scan(a)) {
            java.util.Calendar k = java.util.Calendar.getInstance();
            k.setTimeInMillis(f.file.lastModified());
            n.add((f.plugin ? "גיבוי של התוסף, " : "גיבוי של האפליקציה, ") + Span.gregDay(HebDate.rdOf(k)) + ", " + records(Backup.count(f.data)));
            r.add(() -> found(f));
        }
        n.add("בחירת קובץ אחר");
        r.add(() -> {
            try {
                a.startActivityForResult(Intent.createChooser(new Intent(Intent.ACTION_GET_CONTENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE), "בחירת קובץ גיבוי"), REQ_FILE);
            } catch (Throwable t) {
                ui.message("אין בטלפון אפליקציה לבחירת קובץ", "אפשר להעתיק את קובץ הגיבוי לתיקייה Ozer או Download, ולנסות שוב.");
            }
        });
        if (n.size() == 1 && BaseActivity.keypad(a)) {
            ui.message("לא נמצא גיבוי", "מעתיקים את קובץ הגיבוי לתיקייה Ozer או Download בטלפון, ומנסים שוב.");
            return;
        }
        a.menu(n.size() == 1 ? "לא נמצא גיבוי בתיקיות הרגילות" : "איזה קובץ?", n, r);
    }

    static String records(int n) {
        return n == 1 ? "רישום אחד" : n + " רישומים";
    }

    void picked(Uri u) {
        try {
            java.io.InputStream in = a.getContentResolver().openInputStream(u);
            try {
                found(Backup.parse(Files.readUtf8(in)));
            } finally {
                in.close();
            }
        } catch (org.json.JSONException e) {
            String m = e.getMessage();
            ui.message("הקובץ לא נקרא", m != null && m.length() > 0 && m.charAt(0) >= 'א' && m.charAt(0) <= 'ת' ? m : "זה לא קובץ גיבוי של \"שמירת סדרים\".");
        } catch (Throwable t) {
            Files.log("קריאת גיבוי: " + t);
            ui.message("הקובץ לא נקרא", "לא הצלחתי לפתוח את הקובץ.");
        }
    }

    private void found(final Backup.Found f) {
        final int have = Backup.count(Store.get(a)), n = Backup.count(f.data);
        String what = "בקובץ " + records(n) + (n == 0 ? "" : ", מ-" + Span.hebDay(f.data.days.firstKey()) + " עד " + Span.hebDay(f.data.days.lastKey())) + ".";
        if (have == 0) {
            ui.confirmRisky("שחזור", what + " גם השעות וההגדרות יילקחו ממנו.", "שחזור", () -> replace(f));
            return;
        }
        ui.choose(what + " באפליקציה כבר יש " + records(have) + ".",
                new String[]{"להוסיף רק רישומים שחסרים", "להחליף הכול, גם את השעות", "ביטול"}, 0, i -> {
                    if (i == 0) {
                        Store.snapshot(a);
                        int added = Backup.merge(Store.get(a), f.data);
                        save();
                        ui.message("הייבוא הסתיים", added == 0 ? "לא היה מה להוסיף." : "נוספו " + records(added) + ".");
                    } else if (i == 1) {
                        replace(f);
                    }
                });
    }

    private void replace(Backup.Found f) {
        Store.replace(a, f.data);
        refresh();
        ui.message("השחזור הסתיים", "נטענו " + records(Backup.count(f.data)) + ". אפשר לבטל בתפריט, כל עוד האפליקציה פתוחה.");
    }

    @Override void menu(List<String> n, List<Runnable> r) {
        if (!Store.canRevert()) return;
        n.add("ביטול המחיקה, השחזור או המילוי האחרון");
        r.add(() -> {
            Store.revert(a);
            refresh();
        });
    }

    // ---------- טקסטים ----------

    private void help() {
        ui.message("עזרה", ui.headed("#היום\n"
                + "אישור על סדר רושם הגעה, ואחר כך יציאה. המקשים 1, 2 ו-3 רושמים בסדר הראשון, השני והשלישי. 0 מבטל את הרישום האחרון. לחיצה ארוכה פותחת תיקון.\n\n"
                + "#מה נחשב איחור\n"
                + "לכל סדר יש בהגדרות מספר דקות. איחור עד המספר הזה לא נספר. איחור ארוך יותר נספר כולו.\n\n"
                + "#סדר גמיש\n"
                + "סדר בלי שעות קבועות, למשל סדר ג' או לימוד של שישי ושבת. בהגדרות של הסדר בוחרים בסוג \"גמיש\", ואפשר לקבוע לו יעד ליום או לשבוע. לומדים מתי שרוצים, וגם כמה פעמים ביום, ונספר זמן הלימוד עצמו. אין בו איחורים.\n"
                + "אפשר ללחוץ בהתחלה ובסיום, או לרשום רק כמה זמן למדת, בתפריט של היום או בתיקון של כל יום אחר. מה שלמדת בשבת רושמים כך אחרי צאת השבת.\n"
                + "אם לא נרשם סיום, הזמן הזה לא נספר עד שמשלימים אותו. ביעד לשבוע, החשבון נסגר בסוף השבוע, ובשבוע שיש בו חג היעד קטן בהתאם.\n\n"
                + "#רישום דרך העוזר האישי\n"
                + "בגרסאות החדשות של האפליקציה עוזר אישי אפשר לומר לה שהגעת לסדר, איחרת, יצאת, חזרת או לא היית, גם על יום שעבר, ולשאול כמה למדת היום וכמה צפוי להתקבל החודש. היא לא משנה הגעה שכבר רשומה.\n\n"
                + "#איחור מאושר\n"
                + "איחור שלא נחשב, למשל בגלל ההסעה של הכולל. מסמנים אותו בתפריט של היום, או בתיקון של הסדר. הוא נשאר רשום, ומופיע בסיכום כמאושר.\n\n"
                + "#צפי תשלום\n"
                + "בהגדרות, לכל כולל בנפרד. מוסיפים רק את המרכיבים שקיימים בכולל שלך, והצפי מופיע במסך הסיכום. זה חישוב משוער, והסכום שקובע הוא של הכולל.\n\n"
                + "#יציאה באמצע\n"
                + "גם לה יש מספר דקות. כל יציאה נבדקת לבד, והיא לא מתערבבת עם האיחור.\n\n"
                + "#שכחת לרשום יציאה\n"
                + "שעה אחרי הסוף, או כשמתחיל הסדר הבא, האפליקציה רושמת יציאה בשעת הסוף ומסמנת שזה נעשה לבד.\n\n"
                + "#החודש\n"
                + "החצים עוברים בין ימים, ואישור פותח יום לתיקון. בתפריט אפשר לסמן כמה ימים ולמלא אותם יחד. 0 חוזר להיום.\n\n"
                + "#שבת וחג\n"
                + "אין בהם תזכורות, והם לא נחשבים חסרים, חוץ מסדר גמיש שנקבע גם לשבת. בערב שבת ובערב חג אין סדר שמתחיל אחרי 15:30.\n\n"
                + "#מעבר בין המסכים\n"
                + "במקשים: כוכבית וסולמית, או התפריט במקש השמאלי. במגע: 3 הנקודות למעלה.\n\n"
                + "#שורת המקשים\n"
                + "במכשיר מקשים אפשר להסתיר את השורה שלמטה, בהגדרות, תחת מראה. המקשים ממשיכים לעבוד."));
    }

    private void about() {
        ui.message("שמירת סדרים", ui.headed("גרסה " + version() + "\nרישום הגעה ויציאה בסדרי הלימוד. האפליקציה לא משתמשת ברשת, והרישומים נשארים בטלפון.\n\n"
                + "תודה למפתחי התוספים לאוצריא, שממרכיביהם נבנתה האפליקציה באישורם:\n\n"
                + "#יעקבישראל, \"שמירת סדרים\"\nהרעיון, השם, חישוב האיחורים והנוכחות, התקופות, הדרגות ומבנה הגיבוי.\n\n"
                + "#חד בדרא, \"אברך\"\nסדר שנמשך אחרי חצות, \"הייתי בכל הסדר\", רישום בשעה אחרת ומילוי של כמה ימים."));
    }
}
