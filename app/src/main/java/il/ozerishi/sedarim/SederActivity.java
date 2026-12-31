package il.ozerishi.sedarim;

import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** הגדרת סדר: שם, שעות, ימים, מה נחשב איחור ויציאה, ותזכורות. שום דבר לא משתנה עד "שמירה". */
public final class SederActivity extends BaseActivity {
    private String id;
    private String name;
    private boolean start = true, end = true;
    private int at = 21 * 60 + 30;
    private Data.Hours h;
    private String original, rules;
    private LinearLayout col;

    /** מה שערוך עכשיו, נשמר כשהמסך מסתובב. */
    private static SederActivity kept;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        id = getIntent().getStringExtra("id");
        Data d = Store.get(this);
        long today = Store.now(this).rd;
        if (id == null) {
            name = "סדר " + (d.seders.size() < 6 ? Span.LETTERS[d.seders.size()] + "'" : "");
            h = new Data.Hours(6 * 60, 7 * 60);
        } else {
            Data.Seder s = d.seder(id);
            Data.Hours x = s == null ? null : d.rule(today).s.get(id);
            if (x == null) {
                finish();
                return;
            }
            name = s.name;
            start = s.remindStart;
            end = s.remindEnd;
            at = s.remindAt;
            h = x.copy();
        }
        original = sign();
        rules = ruleSign();
        if (b != null && kept != null) {
            name = kept.name;
            start = kept.start;
            end = kept.end;
            at = kept.at;
            h = kept.h;
        }
        kept = null;
        col = ui.column();
        setScreen(id == null ? "סדר חדש" : name, scroll(col));
        softkeys.set("שמירה", "בחירה", "חזרה");
        paint();
    }

    @Override protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        kept = this;
    }

    private String ruleSign() {
        StringBuilder s = new StringBuilder().append(h.on).append(h.start).append('-').append(h.end).append('/').append(h.days)
                .append('/').append(h.late).append('/').append(h.gap).append('/').append(h.early)
                .append('/').append(h.flex ? h.goal + (h.weekly ? "w" : "d") : "");
        for (int i = 0; i < 7; i++) if (h.byDay.get(i) != null) s.append('/').append(i).append(':').append(h.byDay.get(i)[0]).append('-').append(h.byDay.get(i)[1]);
        return s.toString();
    }

    private String sign() {
        return name + "|" + start + "|" + end + "|" + at + "|" + ruleSign();
    }

    private void row(String title, String value, Runnable r) {
        View v = (View) Dialogs.row(ui, col, title, value, x -> r.run()).getParent();
        v.setTag(title);
        v.setPadding(ui.dp(16), ui.dp(7), ui.dp(16), ui.dp(7));
        v.setMinimumHeight(ui.dp(46));
    }

    private void section(String s) {
        TextView t = ui.section(s);
        t.setPadding(ui.dp(16), ui.dp(10), ui.dp(16), ui.dp(2));
        col.addView(t);
    }

    private static String after(int m) {
        return m == 0 ? "מהדקה הראשונה" : "אחרי " + Calc.words(m);
    }

    private void paint() {
        View f = getCurrentFocus();
        Object tag = f == null ? null : f.getTag();
        col.removeAllViews();
        row("שם", name, () -> ui.input("שם הסדר", name, s -> {
            if (s.length() > 0) name = s;
            paint();
        }));
        row("סוג", h.flex ? "גמיש, בלי שעות קבועות" : "בשעות קבועות", () ->
                ui.choose("איזה סוג סדר?", new String[]{"בשעות קבועות", "גמיש, בלי תלות בשעות"}, h.flex ? 1 : 0, i -> {
                    h.flex = i == 1;
                    paint();
                }));
        if (h.flex) flexible();
        else fixed();
        if (id != null) {
            section("הסדר עצמו");
            row(h.on ? "הפסקת הסדר" : "הפעלת הסדר", h.on ? "הרישומים שכבר נרשמו נשארים" : "כרגע לא פעיל", () -> {
                h.on = !h.on;
                paint();
            });
            int n = Store.get(this).records(id);
            row("מחיקת הסדר", n == 0 ? "אין בו רישומים" : "גם " + SettingsScreen.records(n) + " שלו", this::delete);
        }
        TextView ok = ui.filled("שמירה"), no = ui.tonal("ביטול");
        ok.setTag("ok");
        ok.setOnClickListener(v -> save());
        no.setOnClickListener(v -> finish());
        col.addView(ui.bar(ok, no), ui.margins(Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT), 0, 10, 0, 10));
        View g = tag == null ? null : col.findViewWithTag(tag);
        if (g == null) g = col.findViewWithTag(id == null ? "שם" : h.flex ? "יעד" : "שעות");
        g.requestFocus();
    }

    /** סדר גמיש: יעד במקום שעות, ותזכורת בשעה שנבחרה. */
    private void flexible() {
        row("יעד", h.goal == 0 ? "בלי יעד, רק ספירה של הזמן" : Calc.words(h.goal) + (h.weekly ? " בשבוע" : " ביום"), () ->
                ui.choose("כמה צריך ללמוד?", new String[]{"בלי יעד", "יעד לכל יום", "יעד לכל שבוע"}, h.goal == 0 ? 0 : h.weekly ? 2 : 1, i -> {
                    if (i == 0) {
                        h.goal = 0;
                        h.weekly = false;
                        paint();
                        return;
                    }
                    int v = h.goal > 0 && h.weekly == (i == 2) ? h.goal : i == 2 ? 180 : 90;
                    Dialogs.duration(ui, this, i == 2 ? "יעד לשבוע" : "יעד ליום", v, i == 2 ? 80 : 23, x -> {
                        h.goal = x;
                        h.weekly = i == 2 && x > 0;
                        paint();
                    }, null, null);
                }));
        row("ימים", SettingsScreen.days(h.days), this::days);
        if (h.goal > 0) {
            section("מה נספר");
            row("זמן שחסר ליעד נספר", after(h.early), () -> Dialogs.number(ui, this, "כמה דקות מותר שיחסרו?",
                    "חוסר של עד המספר הזה לא נספר. חוסר גדול יותר נספר כולו. 0: כל דקה.", 0, 90, h.early, v -> {
                        h.early = v;
                        paint();
                    }));
        }
        section("תזכורות");
        row(h.goal > 0 && h.weekly ? "בסוף השבוע, אם חסר ליעד" : "אם עוד לא נרשם לימוד", start ? "ב-" + Calc.hm(at) + ". בשבת וחג: ביום שאחריהם" : "כבוי", () -> {
            if (!start) remindAt();
            else ui.choose("תזכורת", new String[]{"שינוי השעה", "כיבוי"}, 0, i -> {
                if (i == 0) remindAt();
                else {
                    start = false;
                    paint();
                }
            });
        });
        row(h.goal > 0 ? "כשהיעד הושלם, אם לא נרשם סיום" : "אחרי שעתיים, אם לא נרשם סיום", Dialogs.onOff(end), () -> {
            end = !end;
            paint();
        });
    }

    private void remindAt() {
        Dialogs.time(ui, this, "באיזו שעה להזכיר?", at, v -> {
            at = v;
            start = true;
            paint();
        }, null, null);
    }

    private void fixed() {
        row("שעות", Calc.range(h.start, h.end) + (h.end <= h.start ? ", נגמר אחרי חצות" : ""), () ->
                hours("התחלת הסדר", "סוף הסדר", h.start, h.end, (a, b) -> {
                    h.start = a;
                    h.end = b;
                    paint();
                }));
        row("ימים", SettingsScreen.days(h.days), this::days);
        row("שעות אחרות ביום מסוים", byDay(), this::pickDay);

        section("מה נספר");
        row("איחור נספר", after(h.late), () -> Dialogs.number(ui, this, "מה נחשב איחור?",
                "איחור של עד המספר הזה לא נספר. איחור ארוך יותר נספר כולו. 0: כל דקה.", 0, 90, h.late, v -> {
                    h.late = v;
                    paint();
                }));
        row("יציאה באמצע נספרת", after(h.gap), () -> Dialogs.number(ui, this, "מה נחשב יציאה באמצע?",
                "יציאה וחזרה תוך המספר הזה לא נספרות. יציאה ארוכה יותר נספרת כולה. 0: כל דקה.", 0, 90, h.gap, v -> {
                    h.gap = v;
                    paint();
                }));
        row("יציאה לפני הסוף נספרת", after(h.early), () -> Dialogs.number(ui, this, "מה נחשב יציאה מוקדמת?",
                "מי שיצא עד המספר הזה לפני סוף הסדר לא נחשב שיצא מוקדם. 0: כל דקה.", 0, 90, h.early, v -> {
                    h.early = v;
                    paint();
                }));

        section("תזכורות");
        row("בתחילת הסדר", Dialogs.onOff(start), () -> {
            start = !start;
            paint();
        });
        row("בסוף, אם לא נרשמה יציאה", Dialogs.onOff(end), () -> {
            end = !end;
            paint();
        });
    }

    interface OnHours {
        void on(int a, int b);
    }

    private void hours(String t1, String t2, int a, final int b, final OnHours cb) {
        Dialogs.time(ui, this, t1, a, x -> Dialogs.time(ui, this, t2, b, y -> {
            if (x == y) ui.message("השעות לא נשמרו", "שעת הסוף זהה לשעת ההתחלה.");
            else cb.on(x, y);
        }, null, null), null, null);
    }

    private void days() {
        final boolean[] on = new boolean[7];
        for (int i = 0; i < 7; i++) on[i] = (h.days >> i & 1) != 0;
        Dialogs.multi(ui, this, "באילו ימים?", Span.DAYS, on, () -> {
            h.days = 0;
            for (int i = 0; i < 7; i++) if (on[i]) h.days |= 1 << i;
            paint();
        });
    }

    private String byDay() {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 7; i++) {
            int[] t = h.byDay.get(i);
            if (t != null) b.append(b.length() > 0 ? ", " : "").append(Span.DAYS[i]).append(' ').append(Calc.range(t[0], t[1]));
        }
        return b.length() == 0 ? "אין" : b.toString();
    }

    private void pickDay() {
        List<String> n = new ArrayList<>();
        List<Runnable> r = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            if ((h.days >> i & 1) == 0) continue;
            final int k = i;
            final int[] t = h.byDay.get(i);
            n.add(Span.DAYS[i] + ": " + (t == null ? "כרגיל" : Calc.range(t[0], t[1])));
            r.add(() -> {
                if (t == null) {
                    setDay(k, h.start, h.end);
                    return;
                }
                ui.choose(Span.DAYS[k], new String[]{"שינוי השעות", "חזרה לשעות הרגילות"}, 0, i2 -> {
                    if (i2 == 0) setDay(k, t[0], t[1]);
                    else {
                        h.byDay.remove(k);
                        paint();
                    }
                });
            });
        }
        MainActivity.list(this, ui, "באיזה יום השעות אחרות?", n, r);
    }

    private void setDay(final int k, int a, int b) {
        hours("התחלה ביום " + Span.DAYS[k], "סוף ביום " + Span.DAYS[k], a, b, (x, y) -> {
            h.byDay.put(k, new int[]{x, y});
            paint();
        });
    }

    private void save() {
        final Data d = Store.get(this);
        final long today = Store.now(this).rd;
        if (sign().equals(original) && id != null) {
            finish();
            return;
        }
        if (id == null) {
            id = d.freeId();
            d.seders.add(new Data.Seder(id, name));
            names(d);
            // סדר חדש מתחיל היום; בימים קודמים הוא לא היה קיים, ולא ייחשב חסר
            d.change(today, r -> r.s.put(id, h.copy()));
            done();
            return;
        }
        if (ruleSign().equals(rules)) {
            names(d);
            done();
            return;
        }
        if (!d.hasRecordsBefore(today)) {
            apply(d, 0);
            return;
        }
        ui.choose("ממתי השינוי חל?", new String[]{"מהיום והלאה", "גם על ימים שעברו"}, 0, i -> apply(d, i == 0 ? today : 0));
    }

    private void names(Data d) {
        Data.Seder s = d.seder(id);
        s.name = name;
        s.remindStart = start;
        s.remindEnd = end;
        s.remindAt = at;
    }

    private void apply(Data d, long from) {
        names(d);
        d.change(from, r -> {
            if (!r.s.containsKey(id) && from == 0) return;
            r.s.put(id, h.copy());
        });
        done();
    }

    private void done() {
        Store.save(this);
        finish();
    }

    private void delete() {
        final Data d = Store.get(this);
        if (d.seders.size() < 2) {
            ui.message("מחיקת הסדר", "זה הסדר היחיד. כדי למחוק אותו מוסיפים קודם סדר אחר.");
            return;
        }
        int n = d.records(id);
        String s = d.seder(id).name;
        ui.confirmRisky("מחיקת הסדר", n == 0 ? s + " יימחק מההגדרות." : s + " יימחק, וגם " + SettingsScreen.records(n)
                + " שלו. כדי שהרישומים יישארו, בוחרים \"הפסקת הסדר\".", "מחיקה", () -> {
            Store.snapshot(this);
            d.removeSeder(id);
            // "ביטול" של הלחיצה האחרונה, ותזכורת שמוצגת עכשיו, יכולים להיות של הסדר שנמחק
            Store.last = null;
            Reminders.clear(this);
            done();
        });
    }

    @Override void onSoftLeft() {
        save();
    }

    @Override public void onBackPressed() {
        if (h == null || sign().equals(original)) {
            super.onBackPressed();
            return;
        }
        ui.choose("לשמור את השינויים?", new String[]{"שמירה", "יציאה בלי לשמור"}, 0, i -> {
            if (i == 0) save();
            else finish();
        });
    }
}
