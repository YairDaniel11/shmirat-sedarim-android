package il.ozerishi.sedarim;

// מועתק מ-ozer-clock-android, בלי חלון הטיימר, ועם בחירת מספר דקות.

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * רכיבים נוספים מעל Ui (שמועתק מהעוזר ונשאר זהה): שורת הגדרה, בחירה מרובה, וחלון עם שדות.
 * באותו סגנון ובאותה תמיכה במקשים.
 */
final class Dialogs {
    private Dialogs() { }

    /** שורת הגדרה: כותרת וערך מתחתיה, לחיצה פותחת בחירה. מחזיר את שדה הערך (לעדכון). */
    static TextView row(Ui ui, LinearLayout parent, String title, String value, View.OnClickListener l) {
        Context c = parent.getContext();
        LinearLayout r = ui.column();
        r.setFocusable(true);
        r.setClickable(true);
        r.setBackgroundDrawable(ui.ghost(16));
        r.setPadding(ui.dp(20), ui.dp(10), ui.dp(20), ui.dp(10));
        r.setMinimumHeight(ui.dp(56));
        TextView t = ui.text(title, 16, ui.onSurface, false);
        r.addView(t);
        TextView v = ui.text(value, 14, ui.onSurfaceVariant, false);
        r.addView(v);
        if (value == null || value.length() == 0) v.setVisibility(View.GONE);
        r.setOnClickListener(l);
        parent.addView(r, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return v;
    }

    static void setValue(TextView v, String value) {
        v.setText(value);
        v.setVisibility(value == null || value.length() == 0 ? View.GONE : View.VISIBLE);
    }

    static String onOff(boolean b) {
        return b ? "פועל" : "כבוי";
    }

    static Dialog base(Ui ui, Context ctx, String title, View content) {
        final Dialog d = new Dialog(ctx);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box = ui.column();
        box.setBackgroundDrawable(ui.shape(ui.surfaceHigh, 28));
        box.setPadding(ui.dp(8), ui.dp(20), ui.dp(8), ui.dp(12));
        if (Build.VERSION.SDK_INT >= 17) box.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        TextView t = ui.text(title, 20, ui.onSurface, true);
        t.setPadding(ui.dp(16), 0, ui.dp(16), ui.dp(12));
        box.addView(t);
        box.addView(content);
        d.setContentView(box);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int width = (int) (ctx.getResources().getDisplayMetrics().widthPixels * 0.92f);
            w.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        return d;
    }

    /** בחירה מרובה (למשל ימים בשבוע): אישור במקש על שורה מסמן/מבטל; "אישור" שומר. */
    static Dialog multi(final Ui ui, Context ctx, String title, final String[] items, final boolean[] checked,
                        final Runnable onOk) {
        LinearLayout inner = ui.column();
        final Dialog[] holder = new Dialog[1];
        View first = null;
        for (int i = 0; i < items.length; i++) {
            final int idx = i;
            final TextView row = ui.text("", 17, ui.onSurface, false);
            row.setFocusable(true);
            row.setClickable(true);
            row.setMinHeight(ui.dp(50));
            row.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            row.setPadding(ui.dp(16), ui.dp(6), ui.dp(16), ui.dp(6));
            row.setBackgroundDrawable(ui.ghost(16));
            final Runnable paint = new Runnable() {
                @Override public void run() {
                    row.setText(items[idx]);
                    row.setContentDescription(items[idx] + (checked[idx] ? ", מסומן" : ", לא מסומן"));
                    Check k = new Check(ui, checked[idx]);
                    if (android.os.Build.VERSION.SDK_INT >= 17) row.setCompoundDrawablesRelative(k, null, null, null);
                    else row.setCompoundDrawables(null, null, k, null);
                    row.setCompoundDrawablePadding(ui.dp(12));
                    row.setTextColor(checked[idx] ? ui.primary : ui.onSurface);
                }
            };
            paint.run();
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    checked[idx] = !checked[idx];
                    paint.run();
                }
            });
            inner.addView(row, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            if (first == null) first = row;
        }
        TextView ok = ui.filled("אישור");
        ok.setTag("ok");
        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                holder[0].dismiss();
                onOk.run();
            }
        });
        ScrollView sv = new ScrollView(ctx);
        sv.addView(inner);
        holder[0] = base(ui, ctx, title, sv);
        inner.addView(ui.bar(ok, ui.cancelButton(holder[0], null)));
        holder[0].show();
        if (first != null) first.requestFocus();
        return holder[0];
    }

    static EditText field(Ui ui, Context ctx, String value) {
        EditText e = new EditText(ctx);
        e.setText(value);
        e.setSingleLine(true);
        e.setTextColor(ui.onSurface);
        e.setHintTextColor(ui.onSurfaceVariant);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        return e;
    }

    static LinearLayout.LayoutParams fieldLp(Ui ui) {
        LinearLayout.LayoutParams p = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.setMargins(ui.dp(16), 0, ui.dp(16), ui.dp(8));
        return p;
    }

    interface OnTime {
        void onTime(int minutes);
    }

    /**
     * בחירת שעה: שני גלגלים (שעות ודקות) - גוללים במגע, או חצים למעלה/למטה במקשים, או מקלידים ספרות.
     * אישור = Enter, חץ שמאלה/ימינה בקצה = לכפתורים. altLabel/alt - כפתור נוסף (למשל "לפי זמני היום").
     */
    static Dialog time(Ui ui, Context ctx, String title, int minutes, OnTime cb, String altLabel, Runnable alt) {
        return wheels(ui, ctx, title, null, 23, minutes >= 0 ? minutes : 6 * 60 + 30, cb, altLabel, alt);
    }

    /** משך: שעות ודקות, באותם גלגלים. */
    static Dialog duration(Ui ui, Context ctx, String title, int minutes, int maxHours, OnTime cb, String altLabel, Runnable alt) {
        return wheels(ui, ctx, title, "שעות ודקות", maxHours, minutes, cb, altLabel, alt);
    }

    private static Dialog wheels(final Ui ui, Context ctx, String title, String hint, int maxHours, int m0, final OnTime cb, String altLabel, final Runnable alt) {
        LinearLayout inner = ui.column();
        if (hint != null) {
            TextView h = ui.text(hint, 14, ui.onSurfaceVariant, false);
            h.setGravity(Gravity.CENTER);
            inner.addView(h, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        final Wheel hp = new Wheel(ctx, ui, 0, maxHours, m0 / 60);
        final Wheel mp = new Wheel(ctx, ui, 0, 59, m0 % 60);
        inner.addView(wheelsRow(ui, ctx, hp, mp), Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        final Dialog[] holder = new Dialog[1];
        final TextView ok = ui.filled("אישור");
        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                holder[0].dismiss();
                cb.onTime(hp.getValue() * 60 + mp.getValue());
            }
        });
        ScrollView sv = new ScrollView(ctx);
        sv.addView(inner);
        holder[0] = base(ui, ctx, title, sv);
        TextView cancel = ui.cancelButton(holder[0], null);
        if (altLabel != null) {
            // כפתור רחב משלו (בשורה נפרדת) כדי שהכיתוב לא ייחתך
            TextView other = ui.tonal(altLabel);
            other.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    holder[0].dismiss();
                    alt.run();
                }
            });
            LinearLayout.LayoutParams lp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(ui.dp(16), ui.dp(4), ui.dp(16), ui.dp(4));
            inner.addView(other, lp);
        }
        inner.addView(ui.bar(ok, cancel));
        wire(hp, mp, ok, cancel);
        holder[0].show();
        hp.requestFocus();
        return holder[0];
    }

    /** סכום בשקלים, אפשר עם נקודה. במקשים כוכבית היא נקודה. מחזיר אגורות. */
    static Dialog money(final Ui ui, final Context ctx, String title, String hint, int value, final OnTime cb) {
        LinearLayout inner = ui.column();
        if (hint != null) {
            TextView h = ui.text(hint, 14, ui.onSurfaceVariant, false);
            h.setPadding(ui.dp(16), 0, ui.dp(16), ui.dp(4));
            inner.addView(h);
        }
        final EditText e = field(ui, ctx, value == 0 ? "" : Pay.money(value).replace(",", ""));
        e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        e.setHint("סכום בש\"ח");
        e.setSelection(e.getText().length());
        inner.addView(e, fieldLp(ui));
        final Dialog d = base(ui, ctx, title, inner);
        TextView ok = ui.filled("אישור");
        ok.setOnClickListener(v -> {
            int x = Pay.parse(e.getText().toString());
            if (x < 0) {
                android.widget.Toast.makeText(ctx, "צריך לכתוב מספר", android.widget.Toast.LENGTH_SHORT).show();
                return;
            }
            d.dismiss();
            cb.onTime(x);
        });
        final boolean[] down = new boolean[1];
        e.setOnKeyListener((v, code, k) -> {
            boolean press = k.getAction() == android.view.KeyEvent.ACTION_DOWN;
            if (code == android.view.KeyEvent.KEYCODE_STAR) {
                if (press && e.getText().toString().indexOf('.') < 0) e.append(".");
                return true;
            }
            if (code != android.view.KeyEvent.KEYCODE_DPAD_CENTER) return false;
            if (press) down[0] = true;
            else if (down[0]) ok.performClick();
            return true;
        });
        e.setOnEditorActionListener((v, act, k) -> {
            ok.performClick();
            return true;
        });
        inner.addView(ui.bar(ok, ui.cancelButton(d, null)));
        d.show();
        e.requestFocus();
        return d;
    }

    /** בחירת מספר בגלגל אחד, עם הסבר מעליו. altLabel = כפתור נוסף, או null. */
    static Dialog number(final Ui ui, Context ctx, String title, String hint, int min, int max, int value, final OnTime cb) {
        LinearLayout inner = ui.column();
        if (hint != null) {
            TextView h = ui.text(hint, 14, ui.onSurfaceVariant, false);
            h.setPadding(ui.dp(16), 0, ui.dp(16), ui.dp(4));
            inner.addView(h);
        }
        final Wheel w = new Wheel(ctx, ui, min, max, value);
        LinearLayout row = ui.row();
        row.setGravity(Gravity.CENTER);
        row.addView(w);
        inner.addView(row, Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        final Dialog[] holder = new Dialog[1];
        final TextView ok = ui.filled("אישור");
        ok.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                holder[0].dismiss();
                cb.onTime(w.getValue());
            }
        });
        ScrollView sv = new ScrollView(ctx);
        sv.addView(inner);
        holder[0] = base(ui, ctx, title, sv);
        TextView cancel = ui.cancelButton(holder[0], null);
        inner.addView(ui.bar(ok, cancel));
        w.leftTarget = ok;
        w.rightTarget = cancel;
        w.onEnter = new Runnable() {
            @Override public void run() { ok.performClick(); }
        };
        w.onFilled = new Runnable() {
            @Override public void run() { ok.requestFocus(); }
        };
        holder[0].show();
        w.requestFocus();
        return holder[0];
    }

    /** שורת "שעות : דקות" (שעות משמאל, בלי קשר לכיוון הטקסט). */
    private static LinearLayout wheelsRow(Ui ui, Context ctx, Wheel hp, Wheel mp) {
        LinearLayout wheels = ui.row();
        wheels.setGravity(Gravity.CENTER);
        if (Build.VERSION.SDK_INT >= 17) wheels.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        TextView colon = ui.text(":", 32, ui.onSurface, true);
        colon.setPadding(ui.dp(8), 0, ui.dp(8), 0);
        wheels.addView(hp);
        wheels.addView(colon);
        wheels.addView(mp);
        return wheels;
    }

    /** חיווט המקשים: שמאלה מהשעות -> אישור, ימינה מהדקות -> ביטול, Enter -> אישור, מילוי ספרות -> הבא. */
    private static void wire(final Wheel hp, final Wheel mp, final TextView ok, TextView cancel) {
        hp.leftTarget = ok;
        hp.rightTarget = mp;
        mp.leftTarget = hp;
        mp.rightTarget = cancel;
        hp.onFilled = new Runnable() {
            @Override public void run() { mp.requestFocus(); }
        };
        mp.onFilled = new Runnable() {
            @Override public void run() { ok.requestFocus(); }
        };
        Runnable enter = new Runnable() {
            @Override public void run() { ok.performClick(); }
        };
        hp.onEnter = enter;
        mp.onEnter = enter;
    }

    /** כרטיס אזהרה עם כפתור (הרשאה חסרה וכו'). */
    static LinearLayout warning(Ui ui, String text, String button, View.OnClickListener l) {
        LinearLayout card = ui.card(ui.errorContainer);
        TextView t = ui.text(text, 14, ui.onErrorContainer, false);
        card.addView(t);
        TextView b = ui.filled(button);
        b.setOnClickListener(l);
        FrameLayout wrap = new FrameLayout(card.getContext());
        wrap.setPadding(0, ui.dp(8), 0, 0);
        wrap.addView(b, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.END));
        card.addView(wrap);
        return card;
    }
}
