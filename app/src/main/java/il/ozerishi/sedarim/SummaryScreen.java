package il.ozerishi.sedarim;

import android.view.KeyEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** סיכום החודש: שעות, פס לכל סדר, איחורים וחיסורים, שליחה כהודעה וקובץ אקסל. */
final class SummaryScreen extends Screen {
    private LinearLayout col;
    private Span span;

    SummaryScreen(MainActivity a) { super(a); }

    @Override View build() {
        col = ui.column();
        col.setPadding(ui.dp(pad()), ui.dp(4), ui.dp(pad()), ui.dp(10));
        return a.scroll(col);
    }

    @Override void refresh() {
        final Data d = Store.get(a);
        Data.Now now = Store.now(a);
        View f = a.getCurrentFocus();
        Object tag = f == null ? null : f.getTag();
        span = Span.of(d, a.day);
        a.setTitles("סיכום", "");
        col.removeAllViews();

        TextView m = ui.text(span.title, 17, ui.primary, true);
        m.setTag("month");
        m.setGravity(android.view.Gravity.CENTER);
        m.setFocusable(true);
        m.setClickable(true);
        m.setBackgroundDrawable(ui.ghost(14));
        m.setPadding(ui.dp(6), ui.dp(6), ui.dp(6), ui.dp(6));
        m.setOnClickListener(v -> a.show(MainActivity.MONTH));
        m.setOnKeyListener((v, code, e) -> {
            boolean r = code == KeyEvent.KEYCODE_DPAD_RIGHT, l = code == KeyEvent.KEYCODE_DPAD_LEFT;
            if (!r && !l) return false;
            if (e.getAction() == KeyEvent.ACTION_DOWN) go(l);
            return true;
        });
        LinearLayout head = ui.row();
        // מימין לשמאל: החודש הקודם מימין
        head.addView(arrow("▶", "החודש הקודם", false), Ui.lp(WRAP, WRAP));
        head.addView(m, Ui.lp(0, WRAP, 1));
        head.addView(arrow("◀", "החודש הבא", true), Ui.lp(WRAP, WRAP));
        col.addView(head, Ui.lp(MATCH, WRAP));

        Data.Sum all = new Data.Sum();
        LinearLayout bars = ui.column();
        for (Data.Seder s : d.seders) {
            Data.Sum x = d.sum(s.id, span.first, span.last, now);
            if (x.days == 0) continue;
            all.add(x);
            bars.addView(pair(s.name, Calc.dur(x.study), 16, true), ui.margins(Ui.lp(MATCH, WRAP), 0, 8, 0, 3));
            bars.addView(bar(x), Ui.lp(MATCH, ui.dp(9)));
        }
        if (all.days == 0) {
            TextView t = ui.text(span.first > now.rd ? "החודש הזה עוד לא הגיע." : "אין עדיין רישומים בחודש הזה.", 16, ui.onSurfaceVariant, false);
            t.setPadding(ui.dp(6), ui.dp(16), ui.dp(6), ui.dp(16));
            col.addView(t);
        } else {
            LinearLayout big = ui.row();
            TextView h = ui.text(Calc.dur(all.study), 30, ui.onSurface, true);
            big.addView(h);
            TextView l = ui.text(span.last >= now.rd ? "שעות לימוד עד עכשיו" : "שעות לימוד", 14, ui.onSurfaceVariant, false);
            l.setPadding(ui.dp(8), 0, ui.dp(8), 0);
            big.addView(l);
            col.addView(big, ui.margins(Ui.lp(MATCH, WRAP), 6, 0, 6, 0));
            col.addView(bars, ui.margins(Ui.lp(MATCH, WRAP), 6, 0, 6, 8));
            for (String[] x : Report.facts(d, all)) col.addView(pair(x[0], x[1], 15, false), ui.margins(Ui.lp(MATCH, WRAP), 6, 1, 6, 1));
            forecast(d, now);
            LinearLayout b = ui.row();
            button(b, "שליחה", "send", this::send);
            button(b, "קובץ אקסל", "xlsx", this::excel);
            col.addView(b, ui.margins(Ui.lp(MATCH, WRAP), 0, 10, 0, 0));
        }
        View g = tag == null ? null : col.findViewWithTag(tag);
        (g == null ? m : g).requestFocus();
    }

    /** הצפי של החודש, אם הוגדר תשלום. אישור פותח את הפירוט. */
    private void forecast(Data d, Data.Now now) {
        int total = 0, n = 0;
        for (Pay.Kollel k : d.kollels) {
            Pay.Forecast f = Pay.forecast(d, k, span, now);
            if (f == null) continue;
            n++;
            total += f.total;
        }
        if (n == 0) return;
        LinearLayout c = ui.column();
        c.setTag("pay");
        c.setFocusable(true);
        c.setClickable(true);
        c.setBackgroundDrawable(ui.states(ui.surfaceContainer, ui.onSurface, 14));
        c.setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(8));
        c.addView(pair("צפי תשלום", Pay.shekel(total), 17, true));
        c.addView(ui.text("חישוב משוער. לפירוט", 13, ui.onSurfaceVariant, false));
        c.setOnClickListener(v -> ForecastActivity.open(a, a.day));
        col.addView(c, ui.margins(Ui.lp(MATCH, WRAP), 0, 8, 0, 0));
    }

    private void button(LinearLayout b, String s, String tag, final Runnable r) {
        TextView t = ui.tonal(s);
        t.setTag(tag);
        t.setPadding(ui.dp(4), ui.dp(8), ui.dp(4), ui.dp(8));
        t.setOnClickListener(v -> r.run());
        b.addView(t, ui.margins(Ui.lp(0, WRAP, 1), 3, 0, 3, 0));
    }

    private TextView arrow(String s, String desc, final boolean next) {
        TextView t = ui.text(s, 15, ui.primary, true);
        t.setContentDescription(desc);
        t.setPadding(ui.dp(14), ui.dp(10), ui.dp(14), ui.dp(10));
        t.setClickable(true);
        t.setFocusable(false);
        t.setOnClickListener(v -> go(next));
        return t;
    }

    private void go(boolean next) {
        a.day = next ? span.last + 1 : span.first - 1;
        refresh();
    }

    /** מתוך הסדרים שהיו אמורים להיות: מלאים, עם איחור או יציאה, חיסורים, ולא נרשמו. */
    private View bar(Data.Sum x) {
        LinearLayout b = ui.row();
        b.setBackgroundDrawable(ui.shape(ui.surfaceHigh, 5));
        int[] n = {x.full, x.recorded - x.full + x.noOverlap, x.absent, x.missing};
        for (int i = 0; i < 4; i++) {
            if (n[i] == 0) continue;
            View v = new View(a);
            android.graphics.drawable.GradientDrawable g = ui.shape(i == 3 ? 0 : MonthView.color(ui, i), 4);
            if (i == 3) g.setStroke(ui.dp(1), ui.outline);
            v.setBackgroundDrawable(g);
            LinearLayout.LayoutParams p = Ui.lp(0, MATCH, n[i]);
            p.setMargins(ui.dp(0.5f), 0, ui.dp(0.5f), 0);
            b.addView(v, p);
        }
        return b;
    }

    @Override void menu(List<String> n, List<Runnable> r) {
        n.add("החודש הקודם");
        r.add(() -> go(false));
        n.add("החודש הבא");
        r.add(() -> go(true));
        n.add("שליחה כהודעה");
        r.add(this::send);
        n.add("קובץ אקסל");
        r.add(this::excel);
        n.add("צפי תשלום");
        r.add(() -> ForecastActivity.open(a, a.day));
    }

    interface OnSeders {
        /** null = כל הסדרים. */
        void on(Set<String> only);
    }

    /** אילו סדרים ייכנסו, למי שלומד בכמה כוללים. הבחירה נזכרת לפעם הבאה. */
    private void which(final OnSeders cb) {
        final List<Data.Seder> l = Report.used(Store.get(a), span, null);
        if (l.size() < 2) {
            cb.on(null);
            return;
        }
        final Set<String> off = new HashSet<>(Arrays.asList(Prefs.store(a).getString("export_off", "").split(",")));
        final String[] names = new String[l.size()];
        final boolean[] on = new boolean[l.size()];
        boolean any = false;
        for (int i = 0; i < names.length; i++) {
            names[i] = l.get(i).name;
            on[i] = !off.contains(l.get(i).id);
            any |= on[i];
        }
        if (!any) Arrays.fill(on, true);
        android.app.Dialog w = Dialogs.multi(ui, a, "אילו סדרים לכלול?", names, on, () -> {
            Set<String> in = new HashSet<>();
            for (int i = 0; i < on.length; i++) {
                if (on[i]) in.add(l.get(i).id);
                else off.add(l.get(i).id);
                if (on[i]) off.remove(l.get(i).id);
            }
            if (in.isEmpty()) {
                ui.message("לא נבחר סדר", "צריך לסמן לפחות סדר אחד.");
                return;
            }
            off.remove("");
            Prefs.store(a).edit().putString("export_off", android.text.TextUtils.join(",", off)).apply();
            cb.on(in.size() == on.length ? null : in);
        });
        // מי שלא משנה את הבחירה ממשיך בלחיצה אחת
        View ok = w.getWindow().getDecorView().findViewWithTag("ok");
        if (ok != null) ok.requestFocus();
    }

    private void send() {
        which(only -> {
            String m = Out.text(a, Report.message(Store.get(a), span, Store.now(a), only));
            if (m != null) ui.message("הסיכום הועתק", m);
        });
    }

    private void excel() {
        which(only -> ui.choose("קובץ אקסל, " + span.title, new String[]{"שמירה בתיקיית ההורדות", "שליחה"}, 0, i -> {
            if (i == 0) a.withStorage(() -> file(true, only));
            else file(false, only);
        }));
    }

    private void file(boolean save, Set<String> only) {
        try {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            Xlsx.write(o, new String[]{"פירוט", "סיכום"}, Report.sheets(Store.get(a), span, Store.now(a), only));
            String n = Report.names(Store.get(a), only);
            String name = "סדרים " + (span.title + (n.length() == 0 ? "" : ", " + n)).replaceAll("[\"'/\\\\:*?<>|]", "") + ".xlsx";
            if (save) ui.message("הקובץ נשמר", Out.save(a, name, Out.XLSX, o.toByteArray()));
            else Out.share(a, "sedarim.xlsx", Out.XLSX, o.toByteArray());
        } catch (Throwable t) {
            Files.log("אקסל: " + t);
            ui.message("הקובץ לא נוצר", save ? "אי אפשר לכתוב לתיקיית ההורדות. ייתכן שחסרה הרשאה או מקום." : "אין בטלפון אפליקציה שיכולה לשלוח קובץ. אפשר לשמור אותו בהורדות.");
        }
    }
}
