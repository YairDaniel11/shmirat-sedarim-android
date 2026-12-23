package il.ozerishi.sedarim;

import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/** אחד מארבעת המסכים הראשיים. MainActivity מחזיק אותו ומציג את התוכן שלו. */
abstract class Screen {
    final MainActivity a;
    final Ui ui;

    Screen(MainActivity a) {
        this.a = a;
        this.ui = a.ui;
    }

    abstract View build();
    abstract void refresh();

    /** פעולות של המסך בתפריט, לפני המעבר למסכים האחרים. */
    void menu(List<String> names, List<Runnable> acts) { }

    /** תווית המקש האמצעי. */
    String center() { return "בחירה"; }

    /** אמצע בסרגל המקשים. true = טופל. */
    boolean onCenter() { return false; }

    boolean key(int code) { return false; }

    /** חזרה: true = טופל בתוך המסך. */
    boolean back() { return false; }

    // ---------- רכיבים ----------

    static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT, WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    /** שורה: טקסט מימין וערך משמאל. */
    static LinearLayout pair(Ui ui, View right, View left) {
        LinearLayout r = ui.row();
        r.addView(right, Ui.lp(0, WRAP, 1));
        r.addView(left, Ui.lp(WRAP, WRAP));
        return r;
    }

    LinearLayout pair(String right, String left, float sp, boolean bold) {
        TextView l = ui.text(left, sp, ui.onSurface, bold);
        l.setPadding(ui.dp(8), 0, 0, 0);
        return pair(ui, ui.text(right, sp, bold ? ui.onSurface : ui.onSurfaceVariant, bold), l);
    }

    int pad() { return a.keys ? 8 : 16; }
}
