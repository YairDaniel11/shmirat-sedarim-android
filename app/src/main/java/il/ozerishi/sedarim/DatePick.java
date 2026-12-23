package il.ozerishi.sedarim;

import android.app.Dialog;
import android.content.Context;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** בחירת תאריך עברי מלוח של חודש. */
final class DatePick {
    private DatePick() { }

    interface OnDate {
        void onDate(long rd);
    }

    static void show(final Ui ui, Context c, String title, long rd, final OnDate cb) {
        final Data plain = new Data();
        LinearLayout inner = ui.column();
        final TextView head = ui.text("", 15, ui.primary, true);
        head.setPadding(ui.dp(12), 0, ui.dp(12), ui.dp(2));
        inner.addView(head);
        final Dialog[] d = new Dialog[1];
        final MonthView[] v = new MonthView[1];
        final Runnable paint = () -> {
            Span s = Span.of(plain, v[0].sel);
            head.setText(Span.dayTitle(v[0].sel) + " " + HebDate.gematria(HebDate.yearOf(v[0].sel) % 1000));
            v[0].set(s, v[0].sel);
        };
        v[0] = new MonthView(c, ui, null, Span.of(plain, rd), rd, new MonthView.Listener() {
            @Override public void onMove(long x) { paint.run(); }
            @Override public void onPick(long x) {
                d[0].dismiss();
                cb.onDate(x);
            }
            @Override public void onLong(long x) { }
        });
        v[0].rowDp = 32;
        inner.addView(v[0], Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        ScrollView sv = new ScrollView(c);
        sv.addView(inner);
        d[0] = Dialogs.base(ui, c, title, sv);
        TextView ok = ui.filled("אישור");
        ok.setOnClickListener(x -> {
            d[0].dismiss();
            cb.onDate(v[0].sel);
        });
        inner.addView(ui.bar(ok, ui.cancelButton(d[0], null)));
        paint.run();
        d[0].show();
        v[0].requestFocus();
    }
}
