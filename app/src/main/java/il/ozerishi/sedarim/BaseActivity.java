package il.ozerishi.sedarim;

// לפי BaseActivity של ozer-notes-android.

import android.app.Activity;
import android.os.Build;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * בסיס לכל המסכים: ערכת הנושא, פס כותרת, סרגל מקשים, ותרגום מקשים לפעולות במקום אחד:
 * תוכנה שמאלי / תפריט = אפשרויות; תוכנה ימני = הפעולה הימנית (חזרה/מחיקה); חזרה = onBackPressed.
 */
abstract class BaseActivity extends Activity implements Softkeys.OnKey {
    Ui ui;
    Softkeys softkeys;
    TextView titleView;
    /** שורת הכותרת: הכותרת מימין, ומקום לכפתור משמאל (addTitleButton). */
    LinearLayout titleBar;
    LinearLayout screen;

    private String looks;
    /** false במסך מגע גדול, שבו יש שורת ניווט וכפתורים על המסך במקום סרגל מקשים. */
    boolean keys;

    @Override protected void onCreate(Bundle b) {
        Ui.applyTheme(this);
        super.onCreate(b);
        Files.initLog(this);
        looks = Prefs.looksKey(this);
        ui = new Ui(this);
        ui.styleWindow(this);
        keys = keypad(this);
    }

    /** מכשיר מקשים: בלי מסך מגע, או מסך קטן. */
    static boolean keypad(android.content.Context c) {
        android.content.res.Configuration g = c.getResources().getConfiguration();
        return g.touchscreen == android.content.res.Configuration.TOUCHSCREEN_NOTOUCH
                || Math.min(g.screenWidthDp, g.screenHeightDp) < 320 || Math.max(g.screenWidthDp, g.screenHeightDp) < 460;
    }

    @Override protected void onResume() {
        super.onResume();
        if (!looks.equals(Prefs.looksKey(this))) recreate();
    }

    /** בונה את המסך: כותרת (אם title לא null), תוכן שממלא את המקום, וסרגל המקשים. */
    void setScreen(String title, View content) {
        screen = ui.column();
        screen.setBackgroundColor(ui.surface);
        if (Build.VERSION.SDK_INT >= 35) screen.setFitsSystemWindows(true);
        if (title != null) {
            titleView = ui.text(title, 18, ui.onSurface, true);
            titleView.setSingleLine(true);
            titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
            titleView.setPadding(ui.dp(14), ui.dp(8), ui.dp(14), ui.dp(6));
            titleBar = ui.row();
            titleBar.setBackgroundColor(ui.surfaceContainer);
            titleBar.setGravity(android.view.Gravity.CENTER_VERTICAL);
            titleBar.addView(titleView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            screen.addView(titleBar, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        screen.addView(content, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        softkeys = new Softkeys(this, ui, this);
        if (keys) screen.addView(softkeys, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(screen);
    }

    /** כפתור בצד שמאל של שורת הכותרת (השורה RTL, ולכן הוא נוסף בסוף). */
    void addTitleButton(View b) {
        if (titleBar == null) return;
        LinearLayout.LayoutParams lp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(ui.dp(6), ui.dp(4), ui.dp(6), ui.dp(4));
        titleBar.addView(b, lp);
    }

    void setTitleText(String t) {
        if (titleView != null) titleView.setText(t);
    }

    /** מקש תוכנה שמאלי / תפריט. */
    void onSoftLeft() { }

    /** אמצע: ברירת מחדל - כמו אישור על הפריט הממוקד. */
    void onSoftCenter() {
        View f = getCurrentFocus();
        if (f != null) f.performClick();
    }

    /** מקש תוכנה ימני. ברירת מחדל - חזרה. */
    void onSoftRight() {
        onBackPressed();
    }

    @Override public void onSoftkey(int which) {
        if (which == Softkeys.LEFT) onSoftLeft();
        else if (which == Softkeys.CENTER) onSoftCenter();
        else onSoftRight();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int code = e.getKeyCode();
        if (code == KeyEvent.KEYCODE_SOFT_LEFT || code == KeyEvent.KEYCODE_MENU) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) onSoftLeft();
            return true;
        }
        if (code == KeyEvent.KEYCODE_SOFT_RIGHT) {
            if (e.getAction() == KeyEvent.ACTION_DOWN) onSoftRightKey(e.getRepeatCount());
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    /** מקש ימני פיזי (עם חזרות בהחזקה). ברירת מחדל - רק בלחיצה הראשונה. */
    void onSoftRightKey(int repeat) {
        if (repeat == 0) onSoftRight();
    }

    // ---------- הרשאות לפי דרישה ----------

    private static final int REQ_STORAGE = 501, REQ_NOTIFY = 502;
    private Runnable afterStorage;

    /**
     * אנדרואיד 6-10: כתיבה ל-/sdcard/Ozer דורשת הרשאה בזמן ריצה. מבקשים לפני גיבוי/ייצוא/ייבוא,
     * וממשיכים בכל מקרה (בלי הרשאה Files.dataDir נופל לתיקייה הפרטית).
     */
    void withStorage(Runnable r) {
        if (Build.VERSION.SDK_INT >= 23 && Build.VERSION.SDK_INT <= 29
                && checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            afterStorage = r;
            requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE,
                    android.Manifest.permission.READ_EXTERNAL_STORAGE}, REQ_STORAGE);
            return;
        }
        r.run();
    }

    /** אנדרואיד 13+: הרשאת התראות (לתזכורות). */
    void askNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_NOTIFY);
        }
    }

    @Override public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        if (req == REQ_STORAGE && afterStorage != null) {
            Runnable r = afterStorage;
            afterStorage = null;
            r.run();
        }
    }

    /** שורות ההגדרות במסך (RTL, רקע אחיד). */
    android.widget.ScrollView scroll(LinearLayout inner) {
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.setFillViewport(true);
        sv.setFocusable(false);
        sv.addView(inner);
        return sv;
    }

    void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }
}
