package il.ozerishi.sedarim;

import android.view.KeyEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** היום: כרטיס לכל סדר, והסדר של עכשיו מסומן. אישור או 1-6 רושמים הגעה או יציאה, 0 מבטל. */
final class TodayScreen extends Screen {
    private LinearLayout col;
    private ScrollView scroll;
    /** false: המיקוד עובר לסדר של עכשיו. */
    boolean placed;

    TodayScreen(MainActivity a) { super(a); }

    @Override View build() {
        col = ui.column();
        col.setPadding(ui.dp(pad()), ui.dp(8), ui.dp(pad()), ui.dp(8));
        scroll = a.scroll(col);
        return scroll;
    }

    @Override String center() { return "אישור"; }

    @Override void refresh() {
        Data.Now now = Store.now(a);
        Data d = Store.get(a);
        View f = a.getCurrentFocus();
        String focus = f != null && f.getTag() instanceof String ? (String) f.getTag() : null;
        a.setTitles("היום", Span.dayTitle(now.rd));
        col.removeAllViews();

        Store.Last l = Store.last;
        if (l != null && l.rd == now.rd && now.min - l.min <= 5) undo(d, l);

        List<Data.Seder> on = d.on(now.rd);
        String cur = current(d, now, on);
        View first = null;
        for (Data.Seder s : on) {
            View v = card(d, s, now, s.id.equals(cur));
            col.addView(v, ui.margins(Ui.lp(MATCH, WRAP), 0, 0, 0, 8));
            if (s.id.equals(placed && focus != null ? focus : cur)) first = v;
        }
        if (on.isEmpty()) {
            LinearLayout c = ui.card(ui.surfaceContainer);
            String why = d.offReason(now.rd);
            c.addView(ui.text("היום אין סדרים" + (why == null ? "" : ", " + why), 18, ui.onSurface, true));
            long n = next(d, now.rd);
            if (n > 0) c.addView(ui.text("הסדר הבא: " + Span.dayTitle(n), 15, ui.onSurfaceVariant, false));
            if (!RestDays.restDay(now.rd)) {
                TextView b = ui.tonal("לרשום סדר בכל זאת");
                b.setOnClickListener(v -> extra());
                c.addView(b, ui.margins(Ui.lp(MATCH, WRAP), 0, 12, 0, 0));
                first = b;
            } else {
                c.setFocusable(true);
                first = c;
            }
            col.addView(c);
        }
        int miss = missing(d, now);
        if (miss > 0) {
            TextView t = ui.text(miss == 1 ? "סדר אחד בשבוע האחרון לא נרשם" : miss + " סדרים בשבוע האחרון לא נרשמו", 14, ui.primary, true);
            t.setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(8));
            t.setFocusable(true);
            t.setClickable(true);
            t.setBackgroundDrawable(ui.ghost(14));
            t.setOnClickListener(v -> a.show(MainActivity.MONTH));
            col.addView(t, Ui.lp(MATCH, WRAP));
        }
        if (first != null && (!placed || f == null || focus != null || !f.isShown())) first.requestFocus();
        placed = true;
    }

    private void undo(Data d, Store.Last l) {
        LinearLayout r = ui.card(ui.primaryContainer);
        r.setPadding(ui.dp(14), ui.dp(8), ui.dp(14), ui.dp(8));
        TextView t = ui.text(Punch.said(d.flex(l.id, l.rd), l.in) + ", " + Calc.hm(l.min), 15, ui.onPrimaryContainer, true);
        TextView b = ui.text(!a.touch ? "0 לביטול" : "ביטול", 15, ui.onPrimaryContainer, true);
        b.setPadding(ui.dp(10), ui.dp(6), ui.dp(6), ui.dp(6));
        if (a.touch) b.setPaintFlags(b.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        b.setClickable(true);
        b.setFocusable(false);
        b.setOnClickListener(v -> undo());
        r.addView(pair(ui, t, b));
        col.addView(r, ui.margins(Ui.lp(MATCH, WRAP), 0, 0, 0, 8));
    }

    private void undo() {
        if (Store.last == null) return;
        Punch.undo(a);
        refresh();
    }

    /** הסדר הפתוח, ואם אין: הראשון שעוד לא נגמר ולא נרשם; אחרת האחרון. */
    private static String current(Data d, Data.Now now, List<Data.Seder> on) {
        String best = null;
        for (Data.Seder s : on) {
            Data.Rec r = d.rec(now.rd, s.id);
            if (r != null && Calc.isOpen(r.ev)) return s.id;
            boolean flex = d.flex(s.id, now.rd);
            if (best == null && !flex && now.min < d.def(s.id, now.rd).end && (r == null || !r.absent)) best = s.id;
        }
        // סדר גמיש פתוח כל היום, ולכן הוא המסומן רק כשאין סדר אחר לפניו
        if (best == null) for (Data.Seder s : on) if (d.flex(s.id, now.rd) && !Data.written(d.rec(now.rd, s.id))) return s.id;
        return best != null ? best : on.isEmpty() ? null : on.get(on.size() - 1).id;
    }

    static long next(Data d, long rd) {
        for (long x = rd + 1; x < rd + 120; x++) for (Data.Seder s : d.seders) if (d.runs(s.id, x)) return x;
        return 0;
    }

    private static int missing(Data d, Data.Now now) {
        int n = 0;
        for (long x = now.rd - 7; x < now.rd; x++) {
            for (Data.Seder s : d.on(x)) if (d.status(x, s.id, now) == Data.Status.MISSING) n++;
        }
        return n;
    }

    /** מה אפשר לרשום עכשיו בסדר הזה, או null. */
    private static String action(Data d, String id, Data.Now now) {
        Data.Rec r = d.rec(now.rd, id);
        boolean flex = d.flex(id, now.rd);
        if (r != null && Calc.isOpen(r.ev)) return flex ? "סיימתי" : "יצאתי";
        if (r != null && r.absent) return null;
        // בשבת לא רושמים התחלה, ורק אחריה רושמים כמה למדו
        if (flex) return RestDays.restDay(now.rd) ? null : "התחלתי";
        if (now.min >= d.def(id, now.rd).end) return null;
        return r != null && !r.ev.isEmpty() ? "חזרתי" : "הגעתי";
    }

    private View card(Data d, final Data.Seder s, Data.Now now, boolean cur) {
        final Calc.Def f = d.def(s.id, now.rd);
        Data.Rec r = d.rec(now.rd, s.id);
        Data.Status st = d.status(now.rd, s.id, now);
        Calc.Eval v = d.eval(now.rd, s.id, now);
        LinearLayout c = ui.column();
        int fill = cur && st == Data.Status.ACTIVE ? ui.primaryContainer : ui.surfaceContainer;
        int fg = cur && st == Data.Status.ACTIVE ? ui.onPrimaryContainer : ui.onSurface;
        c.setBackgroundDrawable(ui.states(fill, fg, 18));
        c.setPadding(ui.dp(14), ui.dp(9), ui.dp(14), ui.dp(9));
        c.setTag(s.id);
        c.setFocusable(true);
        c.setClickable(true);
        TextView h = ui.text(!f.flex ? Calc.range(f.start, f.end) : f.goal == 0 ? "גמיש" : "יעד " + Calc.dur(f.goal), 14, fg, false);
        c.addView(pair(ui, ui.text(s.name, 18, fg, true), h));

        String line;
        int color = fg;
        if (f.flex) {
            line = flexLine(d, s.id, now, st, r, v, f);
        } else if (st == Data.Status.ACTIVE) {
            int in = r.ev.get(r.ev.size() - 1);
            if (now.min < f.start) line = "הגעת ב-" + Calc.hm(in) + ", הסדר יתחיל ב-" + Calc.hm(f.start);
            else if (v.noOverlap) line = "הגעת ב-" + Calc.hm(in) + ", אחרי סוף הסדר";
            else line = "בפנים מ-" + Calc.hm(in) + (v.study == 0 ? "" : ", כבר " + Calc.words(v.study));
            if (v.isLate || v.outside > 0) line += "\n" + Report.flaws(d, v);
        } else if (st == Data.Status.RECORDED) {
            line = Report.times(r) + ", " + Calc.words(v.study);
            // לפני סוף הסדר עוד אפשר לחזור, ולכן זו לא יציאה מוקדמת
            if (now.min < f.end) v.early = 0;
            String x = Report.flaws(d, v);
            if (x.length() > 0) {
                line += "\n" + x;
                color = MonthView.color(ui, MonthView.FLAW);
            }
            if (r.auto) line += "\nהיציאה נרשמה לבד, בסוף הסדר";
        } else if (st == Data.Status.ABSENT) {
            line = r.ok ? "חיסור מאושר" : "חיסור";
        } else if (st == Data.Status.FUTURE) {
            line = now.min < f.start ? "עוד לא התחיל" : "התחיל לפני " + Calc.words(now.min - f.start);
            if (now.min == f.start) line = "מתחיל עכשיו";
        } else {
            line = "לא נרשם";
        }
        if (r != null && r.note.length() > 0) line += "\n" + r.note;
        int nl = line.indexOf('\n');
        TextView t = ui.text(nl < 0 ? line : line.substring(0, nl), 15, nl < 0 && color != fg ? color : fg, false);
        c.addView(t);
        if (nl >= 0) c.addView(ui.text(line.substring(nl + 1), 14, color != fg ? color : ui.onSurfaceVariant, false));

        String act = action(d, s.id, now);
        if (act != null && (cur || a.touch)) {
            TextView b = cur ? ui.filled(act) : ui.tonal(act);
            b.setFocusable(false);
            b.setOnClickListener(x -> punch(s.id));
            c.addView(b, ui.margins(Ui.lp(MATCH, WRAP), 0, 7, 0, 0));
        }
        if (f.flex && a.touch && st != Data.Status.ACTIVE && (r == null || !r.absent)) {
            TextView b = cur && act == null ? ui.filled("רישום זמן") : ui.tonal("רישום זמן");
            b.setFocusable(false);
            b.setOnClickListener(x -> minutes(s.id));
            c.addView(b, ui.margins(Ui.lp(MATCH, WRAP), 0, 7, 0, 0));
        }
        // נגיעה בכרטיס פותחת תיקון; אישור במקשים רושם
        c.setOnClickListener(x -> a.edit(Store.now(a).rd, s.id));
        c.setOnLongClickListener(x -> {
            a.edit(Store.now(a).rd, s.id);
            return true;
        });
        c.setOnKeyListener((x, code, e) -> {
            if (code != KeyEvent.KEYCODE_DPAD_CENTER && code != KeyEvent.KEYCODE_ENTER) return false;
            if (e.getAction() == KeyEvent.ACTION_DOWN) {
                if (e.getRepeatCount() == 0) down = true;
                else if (down && e.isLongPress()) {
                    down = false;
                    a.edit(Store.now(a).rd, s.id);
                }
            } else if (down && !e.isCanceled()) {
                down = false;
                press(s.id);
            }
            return true;
        });
        return c;
    }

    private String flexLine(Data d, String id, Data.Now now, Data.Status st, Data.Rec r, Calc.Eval v, Calc.Def f) {
        String s;
        if (st == Data.Status.ACTIVE) s = "בלימוד מ-" + Calc.hm(r.ev.get(r.ev.size() - 1)) + (v.study == 0 ? "" : ", היום " + Calc.words(v.study));
        else if (st == Data.Status.ABSENT) s = r.ok ? "חיסור מאושר" : "חיסור";
        else if (st == Data.Status.MISSING) s = "התחלת ב-" + Calc.hm(r.ev.get(r.ev.size() - 1)) + ", והסיום לא נרשם";
        else if (st == Data.Status.RECORDED) s = Report.times(r) + (r.ev.size() + (r.extra > 0 ? 1 : 0) > 2 ? "\nסך הכול " + Calc.words(v.study) : "") + (r.auto ? "\nהסיום האחרון לא נרשם, והזמן שלו לא נספר" : "");
        else s = RestDays.restDay(now.rd) ? "אחרי צאת השבת אפשר לרשום כאן כמה למדת" : "עוד לא נרשם היום";
        if (f.weekly) s += "\n" + Report.week(d, now.rd, id, now);
        else if (f.goal > 0 && r != null && r.learned()) {
            int left = d.left(id, now);
            s += "\n" + (left == 0 ? "היעד הושלם" : "עוד " + Calc.words(left) + " ליעד");
        }
        if (!a.touch && (r == null || !r.learned() && !r.absent)) s += "\nלמדת כבר? תפריט, רישום זמן";
        return s;
    }

    /** זמן לימוד בלי שעות, שמצטרף למה שכבר נרשם היום. */
    private void minutes(final String id) {
        final Data d = Store.get(a);
        int left = d.week(id, Store.now(a).rd, Store.now(a)) != null ? 0 : d.left(id, Store.now(a));
        Dialogs.duration(ui, a, "כמה זמן למדת?", left > 0 ? left : 60, 23, m -> {
            if (m == 0) return;
            d.add(Store.now(a).rd, id, m);
            Store.last = null;
            Store.save(a);
            Reminders.clear(a);
            a.toast("נרשם: " + d.seder(id).name + ", " + Calc.words(m));
            refresh();
        }, null, null);
    }

    private boolean down;

    /** אישור על כרטיס: רישום, ואם אין מה לרשום, תיקון. */
    private void press(String id) {
        Data.Now now = Store.now(a);
        Data.Rec r = Store.get(a).rec(now.rd, id);
        if (action(Store.get(a), id, now) != null) punch(id);
        else if (Store.get(a).flex(id, now.rd) && !Data.written(r)) minutes(id);
        else a.edit(now.rd, id);
    }

    private void punch(final String id) {
        if (Store.get(a).flex(id, Store.now(a).rd) && RestDays.restDay(Store.now(a).rd)) {
            minutes(id);
            return;
        }
        String q = Punch.question(Store.get(a), id, Store.now(a));
        if (q == null) go(id);
        else ui.confirm("לרשום הגעה?", q, "רישום", "ביטול", () -> go(id), null);
    }

    private void go(String id) {
        int before = Store.minute();
        String s = Punch.go(a, id);
        if (s != null && (Store.last == null || Store.last.min % Calc.DAY != before || s.startsWith("כבר") || s.endsWith("נסגר."))) a.toast(s);
        placed = false;
        refresh();
    }

    @Override boolean onCenter() {
        View f = a.getCurrentFocus();
        if (f == null || !(f.getTag() instanceof String)) return false;
        press((String) f.getTag());
        return true;
    }

    @Override boolean key(int code) {
        if (code == KeyEvent.KEYCODE_0) {
            undo();
            return true;
        }
        int i = code - KeyEvent.KEYCODE_1;
        if (i < 0 || i > 8) return false;
        List<Data.Seder> all = Store.get(a).on(Store.now(a).rd);
        if (i >= all.size()) return false;
        punch(all.get(i).id);
        return true;
    }

    private void extra() {
        final Data d = Store.get(a);
        final long rd = Store.now(a).rd;
        List<String> n = new ArrayList<>();
        List<Runnable> r = new ArrayList<>();
        for (final Data.Seder s : d.seders) {
            if (d.def(s.id, rd) == null) continue;
            n.add(s.name);
            r.add(() -> a.edit(rd, s.id));
        }
        a.menu("איזה סדר?", n, r);
    }

    @Override void menu(List<String> n, List<Runnable> r) {
        final Data.Now now = Store.now(a);
        View f = a.getCurrentFocus();
        final Data.Seder s = f != null && f.getTag() instanceof String ? Store.get(a).seder((String) f.getTag()) : null;
        if (s != null) {
            n.add("תיקון של " + s.name);
            r.add(() -> a.edit(now.rd, s.id));
        }
        final Data d = Store.get(a);
        for (final Data.Seder x : d.on(now.rd)) {
            Data.Rec q = d.rec(now.rd, x.id);
            if (!d.flex(x.id, now.rd) || (q != null && q.absent)) continue;
            n.add("רישום זמן ל" + x.name);
            r.add(() -> minutes(x.id));
        }
        for (final Data.Seder x : d.on(now.rd)) {
            final Data.Rec q = d.rec(now.rd, x.id);
            if (q == null || q.absent || !d.eval(now.rd, x.id, now).isLate) continue;
            n.add(q.ok ? "ביטול האישור לאיחור ב" + x.name : "האיחור ב" + x.name + " מאושר");
            r.add(() -> {
                q.ok = !q.ok;
                Store.save(a);
                refresh();
            });
        }
        if (Store.last != null) {
            n.add("ביטול הרישום האחרון");
            r.add(this::undo);
        }
        if (Store.get(a).on(now.rd).size() < Store.get(a).seders.size()) {
            if (!RestDays.restDay(now.rd)) {
                n.add("סדר שלא מופיע היום");
                r.add(this::extra);
            }
        }
    }
}
