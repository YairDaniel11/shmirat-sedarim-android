package il.ozerishi.sedarim;

import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** החודש: לוח עם פס לכל סדר, פירוט של היום המסומן, ומילוי של כמה ימים יחד. */
final class MonthScreen extends Screen implements MonthView.Listener {
    private MonthView cal;
    private LinearLayout detail;
    private Span span;
    private boolean marking;

    MonthScreen(MainActivity a) { super(a); }

    @Override View build() {
        span = Span.of(Store.get(a), a.day);
        LinearLayout col = ui.column();
        col.setPadding(ui.dp(a.keys ? 3 : 10), 0, ui.dp(a.keys ? 3 : 10), ui.dp(4));
        cal = new MonthView(a, ui, Store.get(a), span, a.day, this);
        android.util.DisplayMetrics m = a.getResources().getDisplayMetrics();
        float h = m.heightPixels / m.density;
        cal.rowDp = Math.round(a.keys ? Math.max(24, Math.min(34, (h - 150) / 6)) : Math.max(36, Math.min(56, (h - 330) / 6)));
        col.addView(cal, Ui.lp(MATCH, WRAP));
        detail = ui.column();
        col.addView(detail, Ui.lp(MATCH, WRAP));
        cal.post(() -> cal.requestFocus());
        return a.scroll(col);
    }

    @Override String center() { return marking ? "סימון" : "פתיחה"; }

    @Override void refresh() {
        Data d = Store.get(a);
        Data.Now now = Store.now(a);
        span = Span.of(d, a.day);
        cal.set(span, a.day);
        Data.Sum all = new Data.Sum();
        for (Data.Seder s : d.seders) all.add(d.sum(s.id, span.first, span.last, now));
        a.setTitles(span.title, Calc.dur(all.study) + " שעות");
        detail.removeAllViews();
        if (marking) {
            TextView t = ui.text(cal.marked.isEmpty() ? a.touch ? "נגיעה מסמנת יום" : "אישור מסמן יום, ותפריט ממלא" : cal.marked.size() == 1 ? "יום אחד מסומן" : cal.marked.size() + " ימים מסומנים", 15, ui.primary, true);
            t.setPadding(ui.dp(8), ui.dp(6), ui.dp(8), ui.dp(6));
            detail.addView(t);
            if (a.touch) {
                TextView ok = ui.filled("מילוי"), no = ui.tonal("ביטול");
                ok.setOnClickListener(v -> fill());
                no.setOnClickListener(v -> stop());
                detail.addView(ui.bar(ok, no), Ui.lp(MATCH, WRAP));
            }
            return;
        }
        LinearLayout c = ui.column();
        c.setBackgroundDrawable(ui.states(ui.surfaceContainer, ui.onSurface, 14));
        c.setPadding(ui.dp(12), ui.dp(6), ui.dp(12), ui.dp(6));
        c.addView(ui.text(Span.dayTitle(a.day), 15, ui.onSurface, true));
        List<Data.Seder> on = d.on(a.day);
        String off = d.offReason(a.day);
        if (on.isEmpty()) c.addView(ui.text("אין סדרים" + (off == null ? "" : ", " + off), 14, ui.onSurfaceVariant, false));
        for (Data.Seder s : on) {
            int k = MonthView.kind(d, a.day, s.id, now);
            TextView t = ui.text(s.name + ": " + Report.line(d, a.day, s.id, now), 14,
                    k == MonthView.FLAW || k == MonthView.ABSENT ? MonthView.color(ui, k) : ui.onSurface, false);
            c.addView(t);
        }
        if (a.touch) {
            c.setClickable(true);
            c.setFocusable(true);
            c.setOnClickListener(v -> onPick(a.day));
        }
        detail.addView(c, ui.margins(Ui.lp(MATCH, WRAP), 0, 5, 0, 6));
        if (a.touch) {
            LinearLayout r = ui.row();
            r.setGravity(Gravity.CENTER);
            chip(r, "החודש הקודם", () -> onMove(span.first - 1));
            chip(r, "החודש הבא", () -> onMove(span.last + 1));
            detail.addView(r, Ui.lp(MATCH, WRAP));
            LinearLayout r2 = ui.row();
            chip(r2, "מילוי של כמה ימים", this::start);
            detail.addView(r2, ui.margins(Ui.lp(MATCH, WRAP), 0, 6, 0, 0));
        }
        detail.addView(legend());
    }

    private void chip(LinearLayout r, String s, final Runnable f) {
        TextView t = ui.chip(s);
        t.setOnClickListener(v -> f.run());
        r.addView(t, ui.margins(Ui.lp(0, WRAP, 1), 2, 0, 2, 0));
    }

    /** מקרא הצבעים. */
    private View legend() {
        android.text.SpannableStringBuilder b = new android.text.SpannableStringBuilder();
        String[] n = {"מלא", "איחור או יציאה", "חיסור", "לא נרשם"};
        for (int i = 0; i < 4; i++) {
            if (i > 0) b.append("   ");
            int st = b.length();
            b.append(i == 3 ? "□" : "■");
            b.setSpan(new android.text.style.ForegroundColorSpan(MonthView.color(ui, i)), st, st + 1, 0);
            b.append("\u00A0").append(n[i].replace(' ', '\u00A0'));
        }
        TextView t = ui.text(b, 12, ui.onSurfaceVariant, false);
        t.setPadding(ui.dp(8), ui.dp(2), ui.dp(8), ui.dp(4));
        return t;
    }

    @Override public void onMove(long rd) {
        a.day = rd;
        refresh();
    }

    @Override public void onPick(long rd) {
        a.day = rd;
        if (marking) {
            if (!cal.marked.remove(rd)) cal.marked.add(rd);
            cal.invalidate();
            refresh();
            return;
        }
        final Data d = Store.get(a);
        final List<Data.Seder> on = d.on(rd);
        if (on.size() == 1) {
            a.edit(rd, on.get(0).id);
            return;
        }
        List<String> n = new ArrayList<>();
        List<Runnable> r = new ArrayList<>();
        Data.Now now = Store.now(a);
        for (final Data.Seder s : on.isEmpty() ? d.seders : on) {
            if (d.def(s.id, rd) == null) continue;
            n.add(on.isEmpty() ? s.name : s.name + ": " + Report.line(d, rd, s.id, now));
            r.add(() -> a.edit(rd, s.id));
        }
        a.menu(on.isEmpty() ? "אין סדר ביום הזה. לרשום בכל זאת?" : Span.dayTitle(rd), n, r);
    }

    @Override public void onLong(long rd) {
        if (!marking) start();
        if (!cal.marked.contains(rd)) onPick(rd);
    }

    private void start() {
        marking = true;
        cal.marked.clear();
        a.labels();
        refresh();
        cal.requestFocus();
    }

    private void stop() {
        marking = false;
        cal.marked.clear();
        cal.invalidate();
        a.labels();
        refresh();
        cal.requestFocus();
    }

    @Override boolean back() {
        if (!marking) return false;
        stop();
        return true;
    }

    @Override boolean onCenter() {
        onPick(cal.sel);
        return true;
    }

    @Override boolean key(int code) {
        if (code == KeyEvent.KEYCODE_0) {
            onMove(Store.now(a).rd);
            return true;
        }
        return false;
    }

    @Override void menu(List<String> n, List<Runnable> r) {
        if (marking) {
            n.add("מילוי הימים המסומנים");
            r.add(this::fill);
            n.add("סימון כל ימי הסדרים בחודש");
            r.add(this::markAll);
            n.add("ביטול הסימון");
            r.add(this::stop);
            return;
        }
        n.add("מילוי של כמה ימים");
        r.add(this::start);
        n.add("חזרה להיום");
        r.add(() -> onMove(Store.now(a).rd));
        if (Store.canRevert()) {
            n.add("ביטול המחיקה, השחזור או המילוי האחרון");
            r.add(() -> {
                Store.revert(a);
                a.show(MainActivity.MONTH);
            });
        }
    }

    private void markAll() {
        Data d = Store.get(a);
        for (long x = span.first; x <= Math.min(span.last, Store.now(a).rd); x++) {
            for (Data.Seder s : d.seders) if (d.runs(s.id, x)) cal.marked.add(x);
        }
        cal.invalidate();
        refresh();
    }

    // ---------- מילוי ----------

    private void fill() {
        if (cal.marked.isEmpty()) {
            a.toast("קודם מסמנים ימים");
            return;
        }
        final Data d = Store.get(a);
        List<String> n = new ArrayList<>();
        List<Runnable> r = new ArrayList<>();
        for (final Data.Seder s : d.seders) {
            n.add(s.name);
            r.add(() -> what(Arrays.asList(s)));
        }
        n.add("כל הסדרים");
        r.add(() -> what(new ArrayList<>(d.seders)));
        a.menu("איזה סדר?", n, r);
    }

    private void what(final List<Data.Seder> which) {
        List<String> n = new ArrayList<>();
        List<Runnable> r = new ArrayList<>();
        boolean flex = which.size() == 1 && Store.get(a).flex(which.get(0).id, a.day);
        Calc.Def f = flex ? Store.get(a).def(which.get(0).id, a.day) : null;
        if (f == null || (f.goal > 0 && !f.weekly)) {
            n.add(flex ? "השלמתי את היעד" : "הייתי בכל הסדר");
            r.add(() -> ask(which, 0, 0, 0));
        }
        if (flex) {
            n.add("זמן לימוד, אותו זמן בכל יום");
            r.add(() -> Dialogs.duration(ui, a, "כמה זמן בכל יום?", f.goal > 0 && !f.weekly ? f.goal : 60, 23, m -> {
                if (m > 0) ask(which, 4, m, 0);
            }, null, null));
        } else if (which.size() == 1) {
            n.add("בשעות אחרות");
            r.add(() -> hours(which));
        }
        n.add("חיסור");
        r.add(() -> ask(which, 2, 0, 0));
        n.add("מחיקת הרישום");
        r.add(() -> ask(which, 3, 0, 0));
        a.menu("מה לרשום?", n, r);
    }

    private void hours(final List<Data.Seder> which) {
        Calc.Def f = Store.get(a).def(which.get(0).id, a.day);
        final int st = f == null ? 540 : f.start, en = f == null ? 780 : f.end % Calc.DAY;
        Dialogs.time(ui, a, "שעת ההגעה", st, x ->
                Dialogs.time(ui, a, "שעת היציאה", en, y -> ask(which, 1, x, y), null, null), null, null);
    }

    private void ask(final List<Data.Seder> which, final int kind, final int in, final int out) {
        final Data d = Store.get(a);
        final Data.Now now = Store.now(a);
        int has = 0;
        for (long x : cal.marked) for (Data.Seder s : which) if (Data.written(d.rec(x, s.id))) has++;
        if (kind == 3) {
            if (has == 0) a.toast("אין רישומים בימים המסומנים");
            else ui.confirmRisky("מחיקת רישומים", "יימחקו " + (has == 1 ? "רישום אחד" : has + " רישומים") + " מהימים המסומנים.", "מחיקה",
                    () -> apply(d, now, which, kind, in, out, true));
        } else if (has > 0) {
            ui.choose((has == 1 ? "סדר אחד כבר רשום" : has + " סדרים כבר רשומים") + " בימים האלה", new String[]{"למלא רק מה שחסר", "להחליף גם אותם"}, 0,
                    i -> apply(d, now, which, kind, in, out, i == 1));
        } else {
            apply(d, now, which, kind, in, out, true);
        }
    }

    private void apply(Data d, Data.Now now, List<Data.Seder> which, int kind, int in, int out, boolean over) {
        Store.snapshot(a);
        int n = 0;
        for (long x : cal.marked) {
            for (Data.Seder s : which) {
                Calc.Def f = d.def(s.id, x);
                boolean written = Data.written(d.rec(x, s.id));
                if (f == null || (written && !over)) continue;
                if (kind == 3) {
                    if (written) n++;
                    d.put(x, s.id, null);
                    continue;
                }
                if (!d.runs(s.id, x) && !written) continue;
                if (f.flex && kind != 2) {
                    // בלי יעד יומי אין "כל הסדר", וצריך לומר כמה
                    int min = kind == 4 ? in : kind == 0 && !f.weekly ? f.goal : 0;
                    if (min == 0 || x > now.rd) continue;
                    Data.Rec q = new Data.Rec();
                    if (written) q.note = d.rec(x, s.id).note;
                    q.extra = min;
                    d.put(x, s.id, q);
                    n++;
                    continue;
                }
                if (kind == 4) continue;
                int from = kind == 1 ? Calc.place(f, in, -1) : f.start, to = kind == 1 ? Calc.place(f, out, from) : f.end;
                // סדר שעוד לא נגמר לא ממלאים מראש, ורק חיסור אפשר לרשום לעתיד
                if (kind != 2 && (x > now.rd || (x == now.rd && now.min < to) || to < from)) continue;
                Data.Rec r = new Data.Rec();
                if (written) r.note = d.rec(x, s.id).note;
                if (kind == 2) r.absent = true;
                else {
                    r.ev.add(from);
                    r.ev.add(to);
                }
                d.put(x, s.id, r);
                n++;
            }
        }
        Store.last = null;
        if (n > 0) Store.save(a);
        a.toast(n == 0 ? "לא היה מה למלא בימים האלה" : kind == 3 ? "נמחקו " + n + " רישומים" : n == 1 ? "נרשם סדר אחד" : "נרשמו " + n + " סדרים");
        stop();
    }
}
