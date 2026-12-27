package il.ozerishi.sedarim;

import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** תיקון של סדר ביום מסוים: שעות, יציאה וחזרה, "הייתי בכל הסדר", חיסור והערה. */
public final class EditActivity extends BaseActivity {
    private long rd;
    private String id;
    private Data d;
    private Calc.Def def;
    private Data.Rec r;
    private String original;
    private LinearLayout col;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        // מהעוזר (OpenSeder) מגיעים seder ו-date; בלי date היום הוא היום
        rd = getIntent().getLongExtra("rd", Store.now(this).rd);
        try {
            rd = getIntent().hasExtra("date") ? Link.day(Store.now(this), getIntent().getStringExtra("date")) : rd;
        } catch (Link.No e) {
            Files.log("תאריך מהעוזר: " + e.code);
        }
        id = getIntent().getStringExtra("id");
        if (id == null) id = getIntent().getStringExtra("seder");
        d = Store.get(this);
        def = id == null ? null : d.def(id, rd);
        if (def == null || d.seder(id) == null) {
            finish();
            return;
        }
        if (getIntent().getBooleanExtra("reminder", false)) Reminders.clear(this);
        r = d.rec(rd, id) == null ? new Data.Rec() : d.rec(rd, id).copy();
        original = sign();
        if (b != null) {
            r.ev.clear();
            for (int x : b.getIntArray("ev")) r.ev.add(x);
            r.auto = b.getBoolean("auto");
            r.absent = b.getBoolean("absent");
            r.ok = b.getBoolean("ok");
            r.extra = b.getInt("extra");
            r.note = b.getString("note");
        }
        LinearLayout all = ui.column();
        col = ui.column();
        col.setPadding(ui.dp(8), ui.dp(6), ui.dp(8), ui.dp(6));
        ScrollView sv = scroll(col);
        all.addView(sv, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setScreen(d.seder(id).name, all);
        TextView date = ui.text(Span.dayTitle(rd), 14, ui.onSurfaceVariant, false);
        date.setGravity(Gravity.CENTER_VERTICAL);
        addTitleButton(date);
        softkeys.set("תפריט", "בחירה", "חזרה");
        paint();
        if (b == null && "mid".equals(getIntent().getStringExtra("add")) && canMiddle()) addMiddle();
    }

    @Override protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        if (r == null) return;
        int[] v = new int[r.ev.size()];
        for (int i = 0; i < v.length; i++) v[i] = r.ev.get(i);
        b.putIntArray("ev", v);
        b.putBoolean("auto", r.auto);
        b.putBoolean("absent", r.absent);
        b.putBoolean("ok", r.ok);
        b.putInt("extra", r.extra);
        b.putString("note", r.note);
    }

    private String sign() {
        return r.ev + "/" + r.absent + "/" + r.ok + "/" + r.extra + "/" + r.note;
    }

    private Data.Now now() { return Store.now(this); }

    private TextView chip(String label, int min, final int index) {
        TextView t = ui.chip(label + " " + (min < 0 ? "עוד לא" : Calc.hm(min)));
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16 * ui.scale);
        t.setPadding(ui.dp(4), ui.dp(6), ui.dp(4), ui.dp(6));
        t.setTag("t" + index);
        t.setOnClickListener(v -> time(index));
        return t;
    }

    private TextView line(String label, String tag, View.OnClickListener l) {
        TextView t = ui.text(label, 16, ui.onSurface, false);
        t.setMinHeight(ui.dp(42));
        t.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        t.setPadding(ui.dp(14), ui.dp(6), ui.dp(14), ui.dp(6));
        t.setFocusable(true);
        t.setClickable(true);
        t.setTag(tag);
        t.setBackgroundDrawable(ui.states(ui.surfaceContainer, ui.onSurface, 14));
        t.setOnClickListener(l);
        col.addView(t, ui.margins(Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT), 0, 0, 0, 6));
        return t;
    }

    /** בונה את המסך מחדש ומחזיר את המיקוד למקומו. */
    private void paint() {
        View f = getCurrentFocus();
        Object tag = f == null ? null : f.getTag();
        col.removeAllViews();
        final Data.Now now = now();
        boolean future = rd > now.rd;
        if (!r.absent && !future) {
            for (int i = 0; i < r.ev.size(); i += 2) {
                LinearLayout row = ui.row();
                row.addView(chip(def.flex ? "התחלה" : i == 0 ? "הגעה" : "חזרה", r.ev.get(i), i), ui.margins(Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1), 0, 0, 3, 0));
                row.addView(chip(def.flex ? "סיום" : "יציאה", i + 1 < r.ev.size() ? r.ev.get(i + 1) : -1, i + 1), ui.margins(Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1), 3, 0, 0, 0));
                col.addView(row, ui.margins(Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT), 0, 0, 0, 6));
            }
        }
        String err = r.absent ? null : error(now);
        String sum;
        boolean late = false;
        if (err != null) sum = err;
        else if (r.absent) sum = r.ok ? "חיסור מאושר, לא מוריד בצפי התשלום" : "חיסור";
        else if (def.flex) sum = flexSum(now, future);
        else if (r.ev.isEmpty()) sum = "הסדר " + Calc.range(def.start, def.end) + (future ? ", עוד לא הגיע" : ". עוד לא נרשם כלום.");
        else {
            Calc.Eval v = Data.eval(def, r, rd == now.rd ? now.min : -1);
            late = v.isLate;
            String x = Report.flaws(d, v);
            sum = "היית " + Calc.words(v.study) + (x.length() > 0 ? ", " + x : "") + (r.auto ? ". היציאה נרשמה לבד." : "");
        }
        TextView s = ui.text(sum, 14, err != null ? ui.error : ui.onSurfaceVariant, false);
        s.setPadding(ui.dp(8), 0, ui.dp(8), ui.dp(6));
        col.addView(s);
        if (late || r.absent) {
            String what = r.absent ? "חיסור" : "איחור";
            line(r.ok ? "ביטול האישור של ה" + what : what + " מאושר, בלי הורדה", "ok", v -> {
                r.ok = !r.ok;
                paint();
            });
        }
        if (!r.absent && !future && def.flex) {
            line(r.extra == 0 ? "רישום זמן לימוד" : "זמן בלי שעות: " + Calc.words(r.extra), "extra", v -> extra());
            if (!Calc.isOpen(r.ev)) line(r.ev.isEmpty() ? "רישום לפי שעות" : "עוד לימוד לפי שעות", "add", v -> addArrival());
        } else if (!r.absent && !future) {
            if (r.ev.isEmpty()) line("הוספת הגעה", "add", v -> addArrival());
            else if (!Calc.isOpen(r.ev)) line("הוספת חזרה", "add", v -> addArrival());
            if (canMiddle()) line("הוספת יציאה באמצע", "mid", v -> addMiddle());
            line("הייתי בכל הסדר", "full", v -> full());
        }
        line(r.absent ? "ביטול החיסור" : def.flex ? "לא למדתי (חיסור)" : future ? "לא אגיע (חיסור)" : "חיסור", "abs", v -> absent());
        line(r.note.length() == 0 ? "הערה" : "הערה: " + r.note, "note", v -> note());
        TextView ok = ui.filled("שמירה"), no = ui.tonal("ביטול");
        ok.setTag("ok");
        no.setTag("no");
        ok.setOnClickListener(v -> save());
        no.setOnClickListener(v -> finish());
        LinearLayout bar = ui.bar(ok, no);
        bar.setPadding(0, ui.dp(2), 0, ui.dp(4));
        col.addView(bar, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        View g = tag == null ? null : col.findViewWithTag(tag);
        if (g == null && tag != null) g = ok;
        if (g == null) g = firstFocusable(col);
        if (g != null) g.requestFocus();
    }

    private static View firstFocusable(ViewGroup g) {
        ArrayList<View> l = g.getFocusables(View.FOCUS_DOWN);
        return l.isEmpty() ? null : l.get(0);
    }

    private String flexSum(Data.Now now, boolean future) {
        Calc.Eval v = Data.eval(def, r, rd == now.rd ? now.min : -1);
        String s = !r.learned() ? Report.when(def) + (future ? ", עוד לא הגיע" : ". עוד לא נרשם כלום") : "למדת " + Calc.words(v.study);
        String x = Report.flaws(d, v);
        if (r.learned() && x.length() > 0 && !Data.unfinished(r)) s += ", " + x;
        if (r.auto) s += ". הסיום לא נרשם, והזמן מההתחלה האחרונה לא נספר. אפשר לתקן את שעת הסיום";
        Data.Week w = d.week(id, rd, now);
        if (w != null && !future) {
            // המסך מציג את מה שערוך עכשיו, ולא רק את מה שכבר נשמר
            Calc.Eval saved = d.eval(rd, id, now);
            s += ". בשבוע " + Calc.dur(w.study - saved.study + v.study) + " מתוך " + Calc.dur(w.goal);
        }
        return s + ".";
    }

    /** זמן לימוד בלי שעות. */
    private void extra() {
        int left = def.weekly || def.goal == 0 ? 60 : Math.max(0, def.goal - Data.eval(def, r, rd == now().rd ? now().min : -1).study);
        Dialogs.duration(ui, this, "כמה זמן למדת?", r.extra > 0 ? r.extra : left > 0 ? left : 60, 23, m -> {
            r.extra = m;
            paint();
        }, r.extra == 0 ? null : "מחיקה", () -> {
            r.extra = 0;
            paint();
        });
    }

    private String error(Data.Now now) {
        String e = Calc.validate(r.ev);
        if (e != null) return e;
        if (rd == now.rd && !r.ev.isEmpty() && r.ev.get(r.ev.size() - 1) > now.min) {
            return "השעה " + Calc.hm(r.ev.get(r.ev.size() - 1)) + " עוד לא הגיעה";
        }
        return null;
    }

    private void time(final int i) {
        boolean has = i < r.ev.size();
        final int prev = i > 0 ? r.ev.get(i - 1) : -1;
        int v = has ? r.ev.get(i) : rd == now().rd ? now().min : def.flex ? prev + 60 : def.end;
        String name = def.flex ? i % 2 == 1 ? "שעת הסיום" : "שעת ההתחלה" : i % 2 == 1 ? "שעת היציאה" : i == 0 ? "שעת ההגעה" : "שעת החזרה";
        Dialogs.time(ui, this, name, v % Calc.DAY, m -> {
            int p = Calc.place(def, m, prev);
            if (i < r.ev.size()) r.ev.set(i, p);
            else r.ev.add(p);
            r.auto = false;
            paint();
        }, !has || (def.flex && i % 2 == 1 && i + 1 < r.ev.size()) ? null : i == 0 && r.ev.size() <= 2 ? "מחיקת הרישום" : i % 2 == 1 && i + 1 < r.ev.size() ? "מחיקת היציאה והחזרה" : "מחיקה", () -> {
            // הגעה נמחקת עם היציאה שלה; יציאה באמצע נמחקת עם החזרה שאחריה, והאחרונה נשארת פתוחה
            if (i + 1 < r.ev.size()) r.ev.remove(i + 1);
            r.ev.remove(i);
            r.auto = false;
            paint();
        });
    }

    private void addArrival() {
        final int prev = r.ev.isEmpty() ? -1 : r.ev.get(r.ev.size() - 1);
        int v = rd == now().rd ? now().min : prev >= 0 ? prev : def.flex ? 20 * 60 : def.start;
        Dialogs.time(ui, this, def.flex ? "שעת ההתחלה" : prev < 0 ? "שעת ההגעה" : "שעת החזרה", v % Calc.DAY, m -> {
            r.ev.add(Calc.place(def, m, prev));
            r.auto = false;
            paint();
            // סדר שכבר נגמר: ממשיכים מיד לשעת היציאה
            if (def.flex || rd < now().rd || now().min >= def.end) time(r.ev.size());
        }, null, null);
    }

    /** גם בסדר שעוד פתוח: יצא וחזר, ועכשיו הוא בפנים. */
    private boolean canMiddle() {
        return !def.flex && !r.absent && rd <= now().rd && (r.ev.size() >= 2 || (r.ev.size() == 1 && rd == now().rd && now().min > r.ev.get(0)));
    }

    private int endOf(int i) {
        return i + 1 < r.ev.size() ? r.ev.get(i + 1) : now().min;
    }

    private void addMiddle() {
        final int mid = (Math.max(def.start, r.ev.get(0)) + Math.min(def.end, endOf(r.ev.size() - (Calc.isOpen(r.ev) ? 1 : 2)))) / 2;
        Dialogs.time(ui, this, "מתי יצאת?", mid % Calc.DAY, m -> {
            final int out = Calc.place(def, m, -1);
            Dialogs.time(ui, this, "מתי חזרת?", out % Calc.DAY, n -> {
                int in = Calc.place(def, n, -1);
                for (int i = 0; i < r.ev.size(); i += 2) {
                    if (r.ev.get(i) <= out && out <= in && in <= endOf(i)) {
                        r.ev.add(i + 1, out);
                        r.ev.add(i + 2, in);
                        r.auto = false;
                        paint();
                        return;
                    }
                }
                ui.message("לא נוסף", in < out ? "שעת החזרה מוקדמת משעת היציאה." : "היציאה והחזרה צריכות להיות בתוך הזמן שהיית בו בסדר.");
            }, null, null);
        }, null, null);
    }

    private void full() {
        Data.Now now = now();
        if (rd == now.rd && now.min < def.start) {
            toast("הסדר עוד לא התחיל");
            return;
        }
        r.ev.clear();
        r.ev.add(def.start);
        if (rd < now.rd || now.min >= def.end) r.ev.add(def.end);
        r.auto = r.absent = r.ok = false;
        paint();
    }

    private void absent() {
        if (r.absent) {
            r.absent = r.ok = false;
            paint();
            return;
        }
        ui.input("סיבה לחיסור (לא חובה)", r.note, s -> {
            r.absent = true;
            r.ev.clear();
            r.auto = r.ok = false;
            r.extra = 0;
            r.note = s;
            paint();
        });
    }

    private void note() {
        ui.input("הערה", r.note, s -> {
            r.note = s;
            paint();
        });
    }

    private void save() {
        String e = r.absent ? null : error(now());
        if (e != null) {
            ui.message("אי אפשר לשמור", e + ".");
            return;
        }
        d = Store.get(this);
        if (!sign().equals(original)) {
            d.put(rd, id, r);
            Store.last = null;
            Store.save(this);
            Reminders.clear(this);
        }
        finish();
    }

    @Override boolean hasMenu() { return true; }

    @Override void onSoftLeft() {
        List<String> n = new ArrayList<>();
        List<Runnable> a = new ArrayList<>();
        n.add("שמירה");
        a.add(this::save);
        if (!r.empty()) {
            n.add("מחיקת הרישום");
            a.add(() -> {
                r = new Data.Rec();
                paint();
            });
        }
        MainActivity.list(this, ui, "תפריט", n, a);
    }

    @Override public void onBackPressed() {
        if (r == null || sign().equals(original)) {
            super.onBackPressed();
            return;
        }
        ui.choose("לשמור את השינויים?", new String[]{"שמירה", "יציאה בלי לשמור"}, 0, i -> {
            if (i == 0) save();
            else finish();
        });
    }
}
