package il.ozerishi.sedarim;

import android.app.Dialog;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** המסך הראשי: היום, החודש, סיכום והגדרות. במקשים: תפריט, ו-✱/# עוברים ביניהם. במגע: 3 נקודות, ובמסך גדול גם שורת ניווט למטה. */
public final class MainActivity extends BaseActivity {
    static final String[] TABS = {"היום", "החודש", "סיכום", "הגדרות"};
    static final int TODAY = 0, MONTH = 1, SUMMARY = 2, SETTINGS = 3;

    /** היום שמסומן בחודש, משותף לחודש ולסיכום. */
    long day;
    int tab;
    Screen screenNow;
    private FrameLayout frame;
    private LinearLayout nav;
    private TextView side;
    private int minute = -1;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            int m = Store.minute();
            if (m != minute && tab == TODAY && minute >= 0) screenNow.refresh();
            minute = m;
            main.postDelayed(this, 1000);
        }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        day = b == null ? Store.now(this).rd : b.getLong("day");
        frame = new FrameLayout(this);
        LinearLayout col = ui.column();
        col.addView(frame, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        if (!keys) {
            nav = ui.row();
            nav.setBackgroundColor(ui.surfaceContainer);
            col.addView(nav, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        setScreen("", col);
        side = ui.text("", 14, ui.onSurfaceVariant, false);
        side.setSingleLine(true);
        side.setGravity(Gravity.CENTER_VERTICAL);
        addTitleButton(side);
        show(b == null ? TODAY : b.getInt("tab"));
        // אחרי שהמסך עצמו כבר מצויר
        if (b == null) frame.post(this::welcome);
    }

    @Override protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putInt("tab", tab);
        b.putLong("day", day);
    }

    @Override protected void onResume() {
        super.onResume();
        if (isFinishing()) return;
        if (screenNow instanceof TodayScreen) ((TodayScreen) screenNow).placed = false;
        screenNow.refresh();
        Reminders.update(this);
        minute = Store.minute();
        main.removeCallbacks(tick);
        main.postDelayed(tick, 1000);
        if (Store.problem != null) {
            ui.message("שימו לב", Store.problem);
            Store.problem = null;
        }
    }

    @Override protected void onPause() {
        super.onPause();
        main.removeCallbacks(tick);
    }

    void show(int t) {
        tab = t;
        screenNow = t == MONTH ? new MonthScreen(this) : t == SUMMARY ? new SummaryScreen(this) : t == SETTINGS ? new SettingsScreen(this) : new TodayScreen(this);
        setTitles(TABS[t], "");
        frame.removeAllViews();
        frame.addView(screenNow.build());
        screenNow.refresh();
        labels();
        if (nav != null) paintNav();
    }

    void labels() {
        softkeys.set("תפריט", screenNow.center(), tab == TODAY ? "יציאה" : "חזרה");
    }

    void setTitles(String t, String s) {
        setTitleText(t);
        side.setText(s);
    }

    private void paintNav() {
        nav.removeAllViews();
        for (int i = 0; i < TABS.length; i++) {
            final int k = i;
            TextView t = ui.text(TABS[i], 15, i == tab ? ui.onPrimaryContainer : ui.onSurfaceVariant, i == tab);
            t.setGravity(Gravity.CENTER);
            t.setSingleLine(true);
            t.setMinHeight(ui.dp(48));
            t.setFocusable(true);
            t.setClickable(true);
            t.setBackgroundDrawable(i == tab ? ui.states(ui.primaryContainer, ui.onPrimaryContainer, 16) : ui.ghost(16));
            t.setOnClickListener(v -> show(k));
            nav.addView(t, ui.margins(Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1), 4, 6, 4, 6));
        }
    }

    @Override boolean hasMenu() { return true; }

    @Override void onInputFound() { screenNow.refresh(); }

    @Override void onSoftLeft() {
        final List<String> names = new ArrayList<>();
        final List<Runnable> acts = new ArrayList<>();
        screenNow.menu(names, acts);
        final boolean own = !names.isEmpty();
        for (int i = 0; i < TABS.length; i++) {
            final int k = i;
            // כשיש שורת ניווט המסכים כבר מוצגים בה
            if (i == tab || (nav != null && own)) continue;
            names.add(TABS[i]);
            acts.add(() -> show(k));
        }
        menu("תפריט", names, acts);
    }

    /** רשימת פעולות. */
    Dialog menu(String title, List<String> names, final List<Runnable> acts) {
        return list(this, ui, title, names, acts);
    }

    static Dialog list(android.app.Activity a, Ui ui, String title, List<String> names, final List<Runnable> acts) {
        LinearLayout l = ui.column();
        final Dialog[] d = new Dialog[1];
        View first = null;
        for (int i = 0; i < names.size(); i++) {
            final Runnable r = acts.get(i);
            TextView t = ui.text(names.get(i), 17, ui.onSurface, false);
            t.setFocusable(true);
            t.setClickable(true);
            t.setMinHeight(ui.dp(46));
            t.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            t.setPadding(ui.dp(16), ui.dp(6), ui.dp(16), ui.dp(6));
            t.setBackgroundDrawable(ui.ghost(16));
            t.setOnClickListener(v -> {
                d[0].dismiss();
                r.run();
            });
            l.addView(t, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            if (first == null) first = t;
        }
        android.widget.ScrollView sv = new android.widget.ScrollView(a);
        // המיקוד תמיד על שורה, לא על הרשימה כולה
        sv.setFocusable(false);
        sv.addView(l);
        d[0] = Dialogs.base(ui, a, title, sv);
        d[0].show();
        if (first != null) first.requestFocus();
        return d[0];
    }

    @Override void onSoftCenter() {
        if (!screenNow.onCenter()) super.onSoftCenter();
    }

    @Override public void onBackPressed() {
        if (screenNow.back()) return;
        if (tab != TODAY) show(TODAY);
        else super.onBackPressed();
    }

    @Override public boolean onKeyDown(int code, KeyEvent e) {
        if (e.getRepeatCount() == 0) {
            if (screenNow.key(code)) return true;
            if (code == KeyEvent.KEYCODE_STAR || code == KeyEvent.KEYCODE_POUND) {
                show((tab + (code == KeyEvent.KEYCODE_POUND ? 1 : 3)) % 4);
                return true;
            }
        }
        return super.onKeyDown(code, e);
    }

    void edit(long rd, String id) {
        startActivity(new Intent(this, EditActivity.class).putExtra("rd", rd).putExtra("id", id));
    }

    @Override protected void onActivityResult(int req, int res, Intent i) {
        super.onActivityResult(req, res, i);
        if (req != SettingsScreen.REQ_FILE || res != RESULT_OK || i == null || i.getData() == null) return;
        if (tab != SETTINGS) show(SETTINGS);
        ((SettingsScreen) screenNow).picked(i.getData());
    }

    private void welcome() {
        if (Prefs.welcomed(this)) return;
        Prefs.setBool(this, "welcomed", true);
        Data d = Store.get(this);
        StringBuilder s = new StringBuilder("כך הוגדרו הסדרים, בימים ראשון עד חמישי:\n");
        for (Data.Seder x : d.seders) {
            Calc.Def f = d.def(x.id, day);
            s.append(x.name).append(", ").append(Calc.range(f.start, f.end)).append('\n');
        }
        s.append("אפשר לשנות הכול בהגדרות.");
        ui.confirm("שמירת סדרים", s.toString(), "לשנות שעות", "מתאים לי",
                () -> {
                    show(SETTINGS);
                    askNotifications();
                }, this::askNotifications);
    }
}
