package il.ozerishi.sedarim;

import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/** תקופה שבה אין סדרים (בין הזמנים) או שהשעות בה אחרות (אלול). */
public final class PeriodActivity extends BaseActivity {
    private int index;
    private Data.Period p;
    private LinearLayout col;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        index = getIntent().getIntExtra("i", -1);
        Data d = Store.get(this);
        p = new Data.Period();
        if (index >= 0 && index < d.periods.size()) copy(d.periods.get(index), p);
        else {
            index = -1;
            p.from = p.to = Store.now(this).rd;
        }
        if (b != null) {
            p.name = b.getString("name");
            p.from = b.getLong("from");
            p.to = b.getLong("to");
            p.off = b.getBoolean("off");
        }
        col = ui.column();
        setScreen(index < 0 ? "תקופה חדשה" : "תקופה", scroll(col));
        softkeys.set("שמירה", "בחירה", "חזרה");
        paint();
    }

    private static void copy(Data.Period a, Data.Period b) {
        b.name = a.name;
        b.from = a.from;
        b.to = a.to;
        b.off = a.off;
        b.hours.putAll(a.hours);
    }

    @Override protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putString("name", p.name);
        b.putLong("from", p.from);
        b.putLong("to", p.to);
        b.putBoolean("off", p.off);
    }

    private void row(String title, String value, Runnable r) {
        View v = (View) Dialogs.row(ui, col, title, value, x -> r.run()).getParent();
        v.setTag(title);
        v.setPadding(ui.dp(16), ui.dp(7), ui.dp(16), ui.dp(7));
        v.setMinimumHeight(ui.dp(46));
    }

    private static String date(long rd) {
        return Span.dayTitle(rd) + " " + HebDate.gematria(HebDate.yearOf(rd) % 1000);
    }

    private void paint() {
        View f = getCurrentFocus();
        Object tag = f == null ? null : f.getTag();
        col.removeAllViews();
        row("שם", p.name.length() == 0 ? "למשל בין הזמנים" : p.name, () -> ui.input("שם התקופה", p.name, s -> {
            p.name = s;
            paint();
        }));
        row("מתאריך", date(p.from), () -> DatePick.show(ui, this, "היום הראשון", p.from, rd -> {
            p.from = rd;
            if (p.to < rd) p.to = rd;
            paint();
        }));
        row("עד תאריך", date(p.to), () -> DatePick.show(ui, this, "היום האחרון", p.to, rd -> {
            p.to = rd;
            if (p.from > rd) p.from = rd;
            paint();
        }));
        row("בתקופה הזאת", p.off ? "אין סדרים" : "יש סדרים, בשעות אחרות", () -> {
            p.off = !p.off;
            paint();
        });
        final Data d = Store.get(this);
        if (!p.off) {
            for (final Data.Seder s : d.seders) {
                Data.Hours h = d.rule(p.from).s.get(s.id);
                if (h == null || !h.on) continue;
                final int[] t = p.hours.get(s.id), now = t != null ? t : new int[]{h.start, h.end};
                row(s.name, Calc.range(now[0], now[1]) + (t == null ? ", כרגיל" : ""), () -> {
                    if (t == null) hours(s, now);
                    else ui.choose(s.name, new String[]{"שינוי השעות", "חזרה לשעות הרגילות"}, 0, i -> {
                        if (i == 0) hours(s, now);
                        else {
                            p.hours.remove(s.id);
                            paint();
                        }
                    });
                });
            }
        }
        if (index >= 0) row("מחיקת התקופה", "", () -> ui.confirm("מחיקת התקופה", "השעות הרגילות יחזרו לימים האלה. הרישומים נשארים.", "מחיקה", "ביטול", () -> {
            d.periods.remove(index);
            Store.save(this);
            finish();
        }, null));
        TextView ok = ui.filled("שמירה"), no = ui.tonal("ביטול");
        ok.setOnClickListener(v -> save());
        no.setOnClickListener(v -> finish());
        col.addView(ui.bar(ok, no), ui.margins(Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT), 0, 10, 0, 10));
        View g = tag == null ? null : col.findViewWithTag(tag);
        (g == null ? col.findViewWithTag("שם") : g).requestFocus();
    }

    private void hours(final Data.Seder s, final int[] t) {
        Dialogs.time(ui, this, s.name + ", התחלה", t[0], x -> Dialogs.time(ui, this, s.name + ", סוף", t[1], y -> {
            if (x == y) {
                ui.message("השעות לא נשמרו", "שעת הסוף זהה לשעת ההתחלה.");
                return;
            }
            p.hours.put(s.id, new int[]{x, y});
            paint();
        }, null, null), null, null);
    }

    private void save() {
        Data d = Store.get(this);
        if (index >= 0) d.periods.set(index, p);
        else d.periods.add(p);
        d.sortRules();
        Store.save(this);
        finish();
    }

    @Override void onSoftLeft() {
        save();
    }
}
