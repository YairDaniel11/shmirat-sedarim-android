package il.ozerishi.sedarim;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** כולל: השם, הסדרים שלומדים בו, ומה מקבלים. מוצגים רק המרכיבים שנוספו, וכל אחד מוסיף מה שקיים אצלו. */
public final class PayActivity extends BaseActivity {
    private static final String[] UNIT = {"לדקה", "לשעה", "לכל איחור"};

    /** null = כולל חדש. */
    private String id;
    private String name;
    private final Set<String> seders = new LinkedHashSet<>();
    private Pay p;
    private String original;
    private LinearLayout col;

    /** בוחר כולל, או פותח חדש כשעוד אין. */
    static void pick(final Activity a, Ui ui) {
        Data d = Store.get(a);
        if (d.kollels.isEmpty()) {
            open(a, null);
            return;
        }
        List<String> n = new ArrayList<>();
        List<Runnable> r = new ArrayList<>();
        for (final Pay.Kollel k : d.kollels) {
            n.add(k.name);
            r.add(() -> open(a, k.id));
        }
        n.add("הוספת כולל");
        r.add(() -> open(a, null));
        MainActivity.list(a, ui, "איזה כולל?", n, r);
    }

    static void open(Activity a, String id) {
        a.startActivity(new Intent(a, PayActivity.class).putExtra("id", id));
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        id = getIntent().getStringExtra("id");
        Data d = Store.get(this);
        Pay.Kollel k = id == null ? null : d.kollel(id);
        if (id != null && k == null) {
            finish();
            return;
        }
        if (k == null) {
            name = d.kollels.isEmpty() ? "הכולל שלי" : "כולל " + (d.kollels.size() + 1);
            p = new Pay();
            // סדר שעוד לא שייך לכולל אחר
            for (Data.Seder s : d.seders) {
                boolean used = false;
                for (Pay.Kollel x : d.kollels) used |= x.seders.contains(s.id);
                if (!used) seders.add(s.id);
            }
        } else {
            name = k.name;
            seders.addAll(k.seders);
            p = k.at(Store.now(this).rd).copy();
        }
        original = sign();
        if (b != null) {
            try {
                JSONObject o = new JSONObject(b.getString("kollel"));
                name = o.getString("name");
                p = Pay.fromJson(o.getJSONObject("pay"));
                seders.clear();
                for (int i = 0; i < o.getJSONArray("seders").length(); i++) seders.add(o.getJSONArray("seders").getString(i));
            } catch (JSONException ignored) {
            }
        }
        col = ui.column();
        setScreen(id == null ? "כולל חדש" : name, scroll(col));
        softkeys.set("שמירה", "בחירה", "חזרה");
        paint();
    }

    private String sign() {
        try {
            JSONArray s = new JSONArray();
            for (String x : seders) s.put(x);
            return new JSONObject().put("name", name).put("seders", s).put("pay", p.toJson()).toString();
        } catch (JSONException e) {
            return "";
        }
    }

    @Override protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        if (p != null) b.putString("kollel", sign());
    }

    private String sederNames() {
        StringBuilder b = new StringBuilder();
        for (Data.Seder s : Store.get(this).seders) if (seders.contains(s.id)) b.append(b.length() == 0 ? "" : ", ").append(s.name);
        return b.length() == 0 ? "לא נבחר" : b.toString();
    }

    private void which() {
        final List<Data.Seder> l = Store.get(this).seders;
        final String[] n = new String[l.size()];
        final boolean[] on = new boolean[n.length];
        for (int i = 0; i < n.length; i++) {
            n[i] = l.get(i).name;
            on[i] = seders.contains(l.get(i).id);
        }
        Dialogs.multi(ui, this, "אילו סדרים בכולל הזה?", n, on, () -> {
            seders.clear();
            for (int i = 0; i < n.length; i++) if (on[i]) seders.add(l.get(i).id);
            paint();
        });
    }

    private void row(String title, String value, Runnable r) {
        View v = (View) Dialogs.row(ui, col, title, value, x -> r.run()).getParent();
        v.setTag(title);
        v.setPadding(ui.dp(16), ui.dp(7), ui.dp(16), ui.dp(7));
        v.setMinimumHeight(ui.dp(46));
    }

    private void money(String title, String hint, int value, Dialogs.OnTime cb) {
        Dialogs.money(ui, this, title, hint, value, v -> {
            cb.onTime(v);
            paint();
        });
    }

    private void number(String title, String hint, int value, Dialogs.OnTime cb) {
        Dialogs.number(ui, this, title, hint, 0, 30, value, v -> {
            cb.onTime(v);
            paint();
        });
    }

    /** מה אפשר לשנות במרכיב שכבר נוסף. */
    private void edit(String title, List<String> n, List<Runnable> r, Runnable remove) {
        n.add("הסרה");
        r.add(() -> {
            remove.run();
            paint();
        });
        MainActivity.list(this, ui, title, n, r);
    }

    private void base() { money("סכום חודשי", "כמה מקבלים בחודש מלא, לפני הורדות ותוספות.", p.base, v -> p.base = v); }

    private void lateUnit(boolean then) {
        ui.choose("איך מורידים על איחור?", new String[]{"סכום לכל דקה", "סכום לשעה, לפי הדקות", "סכום קבוע לכל איחור"}, p.unit, i -> {
            p.unit = i;
            if (then) lateSum();
            else paint();
        });
    }

    private void lateSum() { money("כמה יורד " + UNIT[p.unit] + "?", null, p.late, v -> p.late = v); }

    private void absentKind(boolean then) {
        ui.choose("איך מורידים על חיסור?", new String[]{"סכום קבוע לחיסור", "סכום לשעה, לפי אורך הסדר"}, p.absentHours ? 1 : 0, i -> {
            p.absentHours = i == 1;
            if (then) absentSum();
            else paint();
        });
    }

    private void absentSum() { money(p.absentHours ? "כמה יורד לשעה?" : "כמה יורד על חיסור?", null, p.absent, v -> p.absent = v); }

    private void onTime() { money("תוספת על הגעה בזמן", "כמה מוסיפים על כל הגעה בלי איחור. סדר גמיש לא נכלל כאן.", p.onTime, v -> p.onTime = v); }

    private void keepKind(boolean then) {
        ui.choose("איך מחושבת שמירת סדרים?", new String[]{"סכום אחד לחודש", "סכום לכל סדר"}, p.keepEach ? 1 : 0, i -> {
            p.keepEach = i == 1;
            if (then) keepSum();
            else paint();
        });
    }

    private void keepSum() {
        money("תוספת על שמירת סדרים", p.keepEach ? "כמה מוסיפים על כל סדר בלי איחור ובלי יציאה." : "כמה מוסיפים בחודש, למי ששמר על הסדרים.", p.keep, v -> p.keep = v);
    }

    private void exam() { money("סכום למבחן", "את המבחנים עצמם רושמים במסך צפי התשלום.", p.exam, v -> p.exam = v); }

    private void paint() {
        View f = getCurrentFocus();
        Object tag = f == null ? null : f.getTag();
        col.removeAllViews();
        final List<String> n = new ArrayList<>();
        final List<Runnable> r = new ArrayList<>();
        row("שם הכולל", name, () -> ui.input("שם הכולל", name, s -> {
            if (s.length() > 0) name = s;
            paint();
        }));
        row("סדרים", sederNames(), this::which);
        TextView h = ui.section("מה מקבלים ומה יורד");
        h.setPadding(ui.dp(16), ui.dp(10), ui.dp(16), ui.dp(2));
        col.addView(h);
        if (p.empty()) {
            TextView t = ui.text("מוסיפים רק את מה שקיים בכולל שלך.", 14, ui.onSurfaceVariant, false);
            t.setPadding(ui.dp(16), ui.dp(10), ui.dp(16), ui.dp(6));
            col.addView(t);
        }

        if (p.base > 0) row("סכום חודשי", Pay.shekel(p.base), this::base);
        else {
            n.add("סכום חודשי");
            r.add(this::base);
        }

        if (p.late > 0) {
            row("הורדה על איחור", Pay.shekel(p.late) + " " + UNIT[p.unit] + (p.exits ? ", גם על יציאות" : ""), () -> {
                List<String> a = new ArrayList<>();
                List<Runnable> b = new ArrayList<>();
                a.add("הסכום: " + Pay.shekel(p.late));
                b.add(this::lateSum);
                a.add("לפי: " + UNIT[p.unit]);
                b.add(() -> lateUnit(false));
                a.add(p.exits ? "לא להוריד על יציאות" : "להוריד גם על יציאות");
                b.add(() -> {
                    p.exits = !p.exits;
                    paint();
                });
                edit("הורדה על איחור", a, b, () -> p.late = 0);
            });
        } else {
            n.add("הורדה על איחור");
            r.add(() -> lateUnit(true));
        }

        if (p.absent > 0) {
            row("הורדה על חיסור", Pay.shekel(p.absent) + (p.absentHours ? " לשעה" : " לחיסור")
                    + (p.absentFree == 0 ? "" : p.absentFree == 1 ? ". הראשון בחודש בלי הורדה" : ". " + p.absentFree + " הראשונים בחודש בלי הורדה"), () -> {
                List<String> a = new ArrayList<>();
                List<Runnable> b = new ArrayList<>();
                a.add("הסכום: " + Pay.shekel(p.absent));
                b.add(this::absentSum);
                a.add("לפי: " + (p.absentHours ? "שעות" : "סכום קבוע"));
                b.add(() -> absentKind(false));
                a.add("חיסורים בלי הורדה: " + p.absentFree);
                b.add(() -> number("כמה חיסורים בלי הורדה?", "בכל חודש, החיסורים הראשונים לא יורדים.", p.absentFree, v -> p.absentFree = v));
                edit("הורדה על חיסור", a, b, () -> p.absent = 0);
            });
        } else {
            n.add("הורדה על חיסור");
            r.add(() -> absentKind(true));
        }

        if (p.onTime > 0) row("תוספת על הגעה בזמן", Pay.shekel(p.onTime) + " לכל הגעה", this::onTime);
        else {
            n.add("תוספת על הגעה בזמן");
            r.add(this::onTime);
        }

        if (p.keep > 0) {
            row("תוספת על שמירת סדרים", Pay.shekel(p.keep) + (p.keepEach ? " לכל סדר מלא" : " לחודש, ") + (p.keepEach ? "" : p.keepFree == 0 ? "בלי אף חריגה" : p.keepFree == 1 ? "עד חריגה אחת" : "עד " + p.keepFree + " חריגות"), () -> {
                List<String> a = new ArrayList<>();
                List<Runnable> b = new ArrayList<>();
                a.add("הסכום: " + Pay.shekel(p.keep));
                b.add(this::keepSum);
                a.add("לפי: " + (p.keepEach ? "כל סדר" : "חודש"));
                b.add(() -> keepKind(false));
                if (!p.keepEach) a.add("חריגות מותרות: " + p.keepFree);
                if (!p.keepEach) b.add(() -> number("כמה חריגות מותרות?", "חריגה: סדר עם איחור, יציאה או חיסור. מה שמאושר לא נספר.", p.keepFree, v -> p.keepFree = v));
                edit("תוספת על שמירת סדרים", a, b, () -> p.keep = 0);
            });
        } else {
            n.add("תוספת על שמירת סדרים");
            r.add(() -> keepKind(true));
        }

        if (p.exam > 0) row("מבחנים", Pay.shekel(p.exam) + " למבחן", this::exam);
        else {
            n.add("מבחנים");
            r.add(this::exam);
        }

        if (!n.isEmpty()) row("הוספת מרכיב", "", () -> MainActivity.list(this, ui, "מה יש בכולל שלך?", n, r));
        if (id != null) row("מחיקת הכולל", "", this::delete);
        TextView ok = ui.filled("שמירה"), no = ui.tonal("ביטול");
        ok.setTag("ok");
        ok.setOnClickListener(v -> save());
        no.setOnClickListener(v -> finish());
        col.addView(ui.bar(ok, no), ui.margins(Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT), 0, 10, 0, 10));
        View g = tag == null ? null : col.findViewWithTag(tag);
        if (g == null) g = col.findViewWithTag("הוספת מרכיב");
        (g == null ? ok : g).requestFocus();
    }

    private void save() {
        final Data d = Store.get(this);
        final long first = Span.of(d, Store.now(this).rd).first;
        if (sign().equals(original) || (id == null && p.empty())) {
            finish();
            return;
        }
        if (seders.isEmpty()) {
            ui.message("אי אפשר לשמור", "צריך לבחור לפחות סדר אחד.");
            return;
        }
        if (id == null || !d.hasRecordsBefore(first)) {
            done(d, 0);
            return;
        }
        ui.choose("ממתי זה נכון?", new String[]{"מהחודש הזה והלאה", "גם על חודשים שעברו"}, 0, i -> done(d, i == 0 ? first : 0));
    }

    private void done(Data d, long from) {
        Pay.Kollel k = id == null ? null : d.kollel(id);
        if (k == null) {
            int n = 1;
            while (d.kollel("k" + n) != null) n++;
            d.kollels.add(k = new Pay.Kollel("k" + n, name));
        }
        k.name = name;
        k.seders.clear();
        k.seders.addAll(seders);
        k.set(p, from);
        Store.save(this);
        finish();
    }

    private void delete() {
        ui.confirmRisky("מחיקת הכולל", name + " וצפי התשלום שלו יימחקו. הרישומים של הסדרים נשארים.", "מחיקה", () -> {
            Data d = Store.get(this);
            d.kollels.remove(d.kollel(id));
            Store.save(this);
            finish();
        });
    }

    @Override void onSoftLeft() {
        save();
    }

    @Override public void onBackPressed() {
        if (p == null || sign().equals(original)) {
            super.onBackPressed();
            return;
        }
        ui.choose("לשמור את השינויים?", new String[]{"שמירה", "יציאה בלי לשמור"}, 0, i -> {
            if (i == 0) save();
            else finish();
        });
    }
}
