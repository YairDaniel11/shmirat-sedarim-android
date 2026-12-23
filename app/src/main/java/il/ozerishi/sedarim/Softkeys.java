package il.ozerishi.sedarim;

import android.content.Context;
import android.os.Build;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * סרגל מקשי התוכנה בתחתית המסך: שלוש תוויות - שמאל, אמצע (אישור) וימין - לפי הסדר הפיזי של המקשים,
 * ולכן הסרגל עצמו LTR גם בממשק RTL. התוויות לא מקבלות מיקוד; במגע, לחיצה על תווית עושה מה שהמקש עושה.
 */
final class Softkeys extends LinearLayout {
    static final int LEFT = 0, CENTER = 1, RIGHT = 2;

    interface OnKey {
        void onSoftkey(int which);
    }

    private final TextView[] labels = new TextView[3];

    Softkeys(Context c, Ui ui, final OnKey cb) {
        super(c);
        setOrientation(HORIZONTAL);
        if (Build.VERSION.SDK_INT >= 17) setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        setBackgroundColor(ui.surfaceContainer);
        setMinimumHeight(ui.dp(40));
        setGravity(Gravity.CENTER_VERTICAL);
        int[] gravity = {Gravity.LEFT | Gravity.CENTER_VERTICAL, Gravity.CENTER, Gravity.RIGHT | Gravity.CENTER_VERTICAL};
        for (int i = 0; i < 3; i++) {
            final int which = i;
            TextView t = ui.text("", 15, i == CENTER ? ui.primary : ui.onSurface, true);
            t.setGravity(gravity[i]);
            t.setSingleLine(true);
            t.setEllipsize(TextUtils.TruncateAt.END);
            t.setFocusable(false);
            t.setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(8));
            if (Build.VERSION.SDK_INT >= 17) t.setTextDirection(View.TEXT_DIRECTION_RTL);
            t.setOnClickListener(new OnClickListener() {
                @Override public void onClick(View v) {
                    if (labels[which].getText().length() > 0) cb.onSoftkey(which);
                }
            });
            labels[i] = t;
            addView(t, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
        }
    }

    void set(String left, String center, String right) {
        labels[LEFT].setText(left == null ? "" : left);
        labels[CENTER].setText(center == null ? "" : center);
        labels[RIGHT].setText(right == null ? "" : right);
    }

    void setRight(String right) {
        labels[RIGHT].setText(right == null ? "" : right);
    }
}
