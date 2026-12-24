package il.ozerishi.sedarim;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** צפי התשלום של חודש, שורה שורה, לכל כולל. כאן גם רושמים מבחנים. */
public final class ForecastActivity extends BaseActivity {
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT, WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    private long day;
    private LinearLayout col;

    static void open(Activity a, long day) {
        a.startActivity(new Intent(a, ForecastActivity.class).putExtra("day", day));
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        day = getIntent().getLongExtra("day", Store.now(this).rd);
        col = ui.column();
        col.setPadding(ui.dp(8), ui.dp(6), ui.dp(8), ui.dp(8));
        setScreen("צפי תשלום", scroll(col));
        softkeys.set("תפריט", "בחירה", "חזרה");
    }

    @Override protected void onResume() {
        super.onResume();
        paint();
    }

    private LinearLayout pair(String right, String left, float sp, int color, boolean bold) {
        TextView r = ui.text(right, sp, color, bold), l = ui.text(left, sp, color, bold);
        r.setPadding(0, 0, ui.dp(8), 0);
        return Screen.pair(ui, r, l);
    }

    private TextView note(String s) {
        TextView t = ui.text(s, 14, ui.onSurfaceVariant, false);
        t.setPadding(ui.dp(8), ui.dp(2), ui.dp(8), ui.dp(2));
        return t;
    }

    private void paint() {
        Data d = Store.get(this);
        Data.Now now = Store.now(this);
        Span sp = Span.of(d, day);
        View f = getCurrentFocus();
        Object tag = f == null ? null : f.getTag();
        col.removeAllViews();
        TextView m = ui.text(sp.title, 16, ui.primary, true);
        m.setGravity(Gravity.CENTER);
        col.addView(m, ui.margins(Ui.lp(MATCH, WRAP), 0, 0, 0, 6));
        int total = 0, n = 0;
        View first = null;
        for (final Pay.Kollel k : d.kollels) {
            Pay.Forecast x = Pay.forecast(d, k, sp, now);
            if (x == null) continue;
            n++;
            total += x.total;
            LinearLayout c = ui.column();
            c.setTag(k.id);
            if (first == null) first = c;
            c.setFocusable(true);
            c.setClickable(true);
            c.setBackgroundDrawable(ui.states(ui.surfaceContainer, ui.onSurface, 14));
            c.setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(8));
            c.addView(ui.text(k.name, 16, ui.primary, true));
            for (Pay.Line l : x.lines) {
                c.addView(pair(l.name, Pay.money(l.sum), 16, ui.onSurface, false), ui.margins(Ui.lp(MATCH, WRAP), 0, 4, 0, 0));
                if (l.detail.length() > 0) c.addView(ui.text(l.detail, 13, ui.onSurfaceVariant, false));
            }
            View line = new View(this);
            line.setBackgroundColor(ui.onSurfaceVariant);
            c.addView(line, ui.margins(Ui.lp(MATCH, Math.max(1, ui.dp(0.7f))), 0, 6, 0, 4));
            c.addView(pair("צפי", Pay.shekel(x.total), 17, ui.onSurface, true));
            for (String t : x.notes) c.addView(ui.text(t, 13, ui.onSurfaceVariant, false));
            c.setOnClickListener(v -> menu(k.id));
            col.addView(c, ui.margins(Ui.lp(MATCH, WRAP), 0, 0, 0, 8));
        }
        if (n > 1) col.addView(pair("צפי מכל הכוללים", Pay.shekel(total), 17, ui.onSurface, true), ui.margins(Ui.lp(MATCH, WRAP), 8, 2, 8, 6));
        if (n == 0) {
            col.addView(note("כאן יופיע כמה צפוי להתקבל מהכולל החודש. קודם מגדירים מה מקבלים בכולל, מה יורד ומה נוסף."));
            TextView b = ui.filled("הגדרת התשלום");
            b.setTag("set");
            first = b;
            b.setOnClickListener(v -> PayActivity.pick(this, ui));
            col.addView(b, ui.margins(Ui.lp(MATCH, WRAP), 0, 10, 0, 0));
        } else col.addView(note("זה חישוב משוער לפי הרישומים וההגדרות שלך. הסכום שקובע הוא של הכולל."));
        View g = tag == null ? null : col.findViewWithTag(tag);
        if (g == null) g = first;
        if (g != null) g.requestFocus();
    }

    /** הפעולות של כולל אחד. */
    private void menu(final String id) {
        final Data d = Store.get(this);
        Span sp = Span.of(d, day);
        final Pay.Kollel k = d.kollel(id);
        final Pay p = k.at(sp.last);
        List<String> n = new ArrayList<>();
        List<Runnable> r = new ArrayList<>();
        final long now = Store.now(this).rd;
        if (p.exam > 0 && sp.first <= now) {
            n.add("הוספת מבחן");
            r.add(() -> exam(k, null, Math.min(now, sp.last), p.exam));
        }
        for (final Pay.Exam e : k.exams) {
            if (e.rd < sp.first || e.rd > sp.last) continue;
            n.add("מבחן, " + Span.hebDay(e.rd) + ": " + Pay.shekel(e.sum));
            r.add(() -> ui.choose("מבחן, " + Span.hebDay(e.rd), new String[]{"שינוי הסכום", "מחיקה"}, 0, i -> {
                if (i == 0) exam(k, e, e.rd, e.sum);
                else {
                    k.exams.remove(e);
                    Store.save(this);
                    paint();
                }
            }));
        }
        n.add("שינוי ההגדרות");
        r.add(() -> PayActivity.open(this, id));
        MainActivity.list(this, ui, k.name, n, r);
    }

    private void exam(final Pay.Kollel k, final Pay.Exam old, final long rd, int sum) {
        Dialogs.money(ui, this, "כמה מקבלים על המבחן?", null, sum, v -> {
            Pay.Exam x = new Pay.Exam(rd, v);
            int i = old == null ? -1 : k.exams.indexOf(old);
            if (i >= 0) k.exams.set(i, x);
            else k.exams.add(x);
            Store.save(this);
            paint();
        });
    }

    @Override boolean hasMenu() { return true; }

    @Override void onSoftLeft() {
        View f = getCurrentFocus();
        if (f != null && f.getTag() instanceof String && Store.get(this).kollel((String) f.getTag()) != null) menu((String) f.getTag());
        else if (Store.get(this).kollels.size() == 1) menu(Store.get(this).kollels.get(0).id);
        else PayActivity.pick(this, ui);
    }
}
