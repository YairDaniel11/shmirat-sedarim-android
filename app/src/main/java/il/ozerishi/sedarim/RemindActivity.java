package il.ozerishi.sedarim;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** חלון התזכורת, גם מעל מסך נעול. אישור = הכפתור המסומן; חזור = סגירה בלי לרשום. */
public final class RemindActivity extends Activity {
    private static RemindActivity open;
    private String key;
    private Ui ui;
    private View main;

    static void close() {
        if (open != null) open.finish();
    }

    @SuppressWarnings("deprecation")
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        open = this;
        build();
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        build();
    }

    @Override protected void onDestroy() {
        if (open == this) open = null;
        super.onDestroy();
    }

    private void build() {
        key = getIntent().getStringExtra("key");
        String[] t = key == null ? null : Reminders.texts(this, key);
        if (t == null) {
            finish();
            return;
        }
        ui = new Ui(this);
        getWindow().setBackgroundDrawable(new ColorDrawable(0x99000000));
        LinearLayout card = ui.card(ui.surfaceHigh);
        if (Build.VERSION.SDK_INT >= 17) card.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        card.setClickable(true);
        card.setFocusable(false);
        card.addView(ui.text(t[0], 21, ui.onSurface, true));
        TextView sub = ui.text(t[1], 16, ui.onSurfaceVariant, false);
        sub.setPadding(0, ui.dp(2), 0, ui.dp(12));
        card.addView(sub);
        TextView yes = ui.filled(t[2]);
        on(yes, "punch");
        TextView later = ui.tonal(t[3]);
        on(later, "snooze");
        LinearLayout bar = ui.bar(yes, later);
        bar.setPadding(0, 0, 0, 0);
        card.addView(bar, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        String absent = Reminders.absent(this, key);
        if (absent != null) {
            TextView no = ui.tonal(absent);
            on(no, "absent");
            card.addView(no, ui.margins(Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT), 0, 8, 0, 0));
        }
        FrameLayout root = new FrameLayout(this);
        root.setOnClickListener(v -> finish());
        root.setSoundEffectsEnabled(false);
        root.setFocusable(false);
        int w = Math.min(getResources().getDisplayMetrics().widthPixels - ui.dp(20), ui.dp(380));
        root.addView(card, new FrameLayout.LayoutParams(w, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        root.setBackgroundColor(Color.TRANSPARENT);
        setContentView(root);
        main = yes;
        ui.first(yes);
    }

    /** המסך נדלק או נפתח מעל אפליקציה אחרת: המיקוד מתחיל תמיד ב"הגעתי". */
    @Override public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        if (has && main != null) ui.first(main);
    }

    private void on(View v, final String what) {
        v.setOnClickListener(x -> {
            android.content.Intent form = "punch".equals(what) ? Reminders.form(this, key) : null;
            if (form != null) {
                startActivity(form);
                finish();
                return;
            }
            String s = Reminders.act(this, key, what);
            if (s != null) Toast.makeText(this, s, Toast.LENGTH_LONG).show();
            finish();
        });
    }

    @Override public boolean onKeyDown(int code, KeyEvent e) {
        // המסך נפתח באמצע הקלדה או לחיצה: מקש שהוחזק לא ירשום הגעה
        if (e.getRepeatCount() > 0) return true;
        return super.onKeyDown(code, e);
    }
}
