package il.ozerishi.sedarim;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * לוח של חודש: שורה לכל שבוע (ראשון מימין), ובכל יום פס לכל סדר. החצים עוברים בין ימים וממשיכים לחודש
 * הבא או הקודם. משמש גם לבחירת תאריך (data = null: בלי פסים, עם תאריך לועזי קטן).
 */
final class MonthView extends View {
    static final int FULL = 0, FLAW = 1, ABSENT = 2, MISSING = 3;

    interface Listener {
        /** היום המסומן השתנה (אולי לחודש אחר). */
        void onMove(long rd);
        void onPick(long rd);
        void onLong(long rd);
    }

    private final Ui ui;
    private final Data data;
    private final Listener cb;
    private Span span;
    long sel;
    final Set<Long> marked = new HashSet<>();
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final GestureDetector touch;
    /** גובה שורה מבוקש. */
    int rowDp = 36;

    MonthView(Context c, Ui ui, Data data, Span span, long sel, final Listener cb) {
        super(c);
        this.ui = ui;
        this.data = data;
        this.span = span;
        this.sel = sel;
        this.cb = cb;
        setFocusable(true);
        setClickable(true);
        if (android.os.Build.VERSION.SDK_INT >= 26) setDefaultFocusHighlightEnabled(false);
        touch = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { return true; }

            @Override public boolean onSingleTapUp(MotionEvent e) {
                long d = at(e.getX(), e.getY());
                if (d == 0) return false;
                if (d == MonthView.this.sel) cb.onPick(d);
                else move(d);
                return true;
            }

            @Override public void onLongPress(MotionEvent e) {
                long d = at(e.getX(), e.getY());
                if (d == 0) return;
                move(d);
                cb.onLong(d);
            }

            @Override public boolean onFling(MotionEvent a, MotionEvent b, float vx, float vy) {
                if (a == null || Math.abs(vx) < 1.5f * Math.abs(vy) || Math.abs(b.getX() - a.getX()) < ui().dp(50)) return false;
                // מימין לשמאל: החלקה ימינה מביאה את החודש הבא
                move(vx > 0 ? MonthView.this.span.last + 1 : MonthView.this.span.first - 1);
                return true;
            }
        });
    }

    private Ui ui() { return ui; }

    void set(Span s, long day) {
        boolean size = rows(s) != rows(span);
        span = s;
        sel = day;
        if (size) requestLayout();
        invalidate();
    }

    private void move(long d) {
        sel = d;
        invalidate();
        cb.onMove(d);
    }

    private static int rows(Span s) {
        return (int) ((s.last - weekStart(s)) / 7) + 1;
    }

    private static long weekStart(Span s) {
        return s.first - Data.weekday(s.first);
    }

    private int head() { return ui.dp(20 * ui.scale); }
    private int row() { return ui.dp(rowDp); }

    @Override protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getSize(w), head() + rows(span) * row() + ui.dp(2));
    }

    private long at(float x, float y) {
        if (y < head()) return 0;
        int col = 6 - Math.max(0, Math.min(6, (int) (x * 7 / getWidth()))), row = (int) ((y - head()) / row());
        long d = weekStart(span) + row * 7 + col;
        return d < span.first || d > span.last ? 0 : d;
    }

    static int color(Ui ui, int kind) {
        switch (kind) {
            case FULL: return ui.dark ? 0xFF7CC98A : 0xFF2E7D32;
            case FLAW: return ui.dark ? 0xFFFFB74D : 0xFFE08600;
            case ABSENT: return ui.dark ? 0xFFF28B82 : 0xFFC62828;
            default: return ui.outline;
        }
    }

    /** איך סדר מצויר ביום, או -1. */
    static int kind(Data d, long rd, String id, Data.Now now) {
        switch (d.status(rd, id, now)) {
            case ABSENT: return ABSENT;
            case MISSING: return MISSING;
            case ACTIVE:
            case RECORDED: return Data.flawless(d.eval(rd, id, now)) ? FULL : FLAW;
            default: return -1;
        }
    }

    private void text(float sp, int color, boolean bold) {
        p.setStyle(Paint.Style.FILL);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp * ui.scale, getResources().getDisplayMetrics()));
        p.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        p.setColor(color);
    }

    @Override protected void onDraw(Canvas c) {
        float cw = getWidth() / 7f, top = head(), rh = row();
        long start = weekStart(span), today = Store.today();
        Data.Now now = data == null ? null : Store.now(getContext());
        for (int i = 0; i < 7; i++) {
            text(12, ui.onSurfaceVariant, true);
            c.drawText(Span.LETTERS[i], getWidth() - cw * (i + 0.5f), top - ui.dp(5), p);
        }
        for (long d = span.first; d <= span.last; d++) {
            int col = Data.weekday(d), row = (int) ((d - start) / 7);
            float x = getWidth() - cw * (col + 1), y = top + row * rh, m = ui.dp(1);
            r.set(x + m, y + m, x + cw - m, y + rh - m);
            boolean off = data == null ? RestDays.restDay(d) : data.offReason(d) != null;
            boolean mk = marked.contains(d);
            p.setStyle(Paint.Style.FILL);
            p.setColor(mk ? ui.primary : off ? ui.surfaceHigh : ui.surfaceContainer);
            c.drawRoundRect(r, ui.dp(5), ui.dp(5), p);
            if (d == today) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(ui.dp(1.5f));
                p.setColor(ui.primary);
                c.drawRoundRect(r, ui.dp(5), ui.dp(5), p);
            }
            if (d == sel) {
                RectF f = new RectF(r);
                f.inset(ui.dp(1), ui.dp(1));
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(ui.dp(isFocused() || isInTouchMode() ? 3 : 1.5f));
                p.setColor(ui.ring);
                c.drawRoundRect(f, ui.dp(5), ui.dp(5), p);
            }
            int fg = mk ? ui.onPrimary : off ? ui.onSurfaceVariant : ui.onSurface;
            text(Math.min(14, rowDp * 0.36f), fg, d == today);
            Paint.FontMetrics fm = p.getFontMetrics();
            String s = HebDate.gematria(HebDate.of(HebDate.toCalendar(d)).day);
            float mid = data == null ? r.top + rh * 0.36f : r.top + (rh - ui.dp(8)) * 0.46f;
            c.drawText(s, r.centerX(), mid - (fm.ascent + fm.descent) / 2, p);
            if (data == null) {
                text(9.5f, mk ? ui.onPrimary : ui.onSurfaceVariant, false);
                c.drawText(String.valueOf(HebDate.toCalendar(d).get(java.util.Calendar.DAY_OF_MONTH)), r.centerX(), r.bottom - ui.dp(4), p);
                continue;
            }
            List<Data.Seder> on = data.on(d);
            int n = on.size();
            if (n == 0) continue;
            float bw = (r.width() - ui.dp(6)) / n, by = r.bottom - ui.dp(9), bh = ui.dp(5);
            for (int i = 0; i < n; i++) {
                int k = kind(data, d, on.get(i).id, now);
                if (k < 0) continue;
                float right = r.right - ui.dp(3) - i * bw;
                RectF b = new RectF(right - bw + ui.dp(0.7f), by, right - ui.dp(0.7f), by + bh);
                p.setColor(color(ui, k));
                if (k == MISSING) {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(ui.dp(1));
                    b.inset(ui.dp(0.5f), ui.dp(0.5f));
                } else {
                    p.setStyle(Paint.Style.FILL);
                }
                c.drawRoundRect(b, ui.dp(1.5f), ui.dp(1.5f), p);
            }
        }
    }

    @Override protected void onFocusChanged(boolean g, int dir, android.graphics.Rect prev) {
        super.onFocusChanged(g, dir, prev);
        invalidate();
    }

    @SuppressWarnings("ClickableViewAccessibility")
    @Override public boolean onTouchEvent(MotionEvent e) {
        return touch.onTouchEvent(e) || super.onTouchEvent(e);
    }

    @Override public boolean onKeyDown(int code, KeyEvent e) {
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_RIGHT: move(sel - 1); return true;
            case KeyEvent.KEYCODE_DPAD_LEFT: move(sel + 1); return true;
            case KeyEvent.KEYCODE_DPAD_UP: move(sel - 7); return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                // במסך מגע עם מקשים: מהשבוע האחרון יורדים לכפתורים שמתחת ללוח
                if (sel + 7 > span.last && focusSearch(FOCUS_DOWN) != null && focusSearch(FOCUS_DOWN) != this && !BaseActivity.keypad(getContext())) return false;
                move(sel + 7);
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                if (e.getRepeatCount() == 0) e.startTracking();
                return true;
            default: return super.onKeyDown(code, e);
        }
    }

    @Override public boolean onKeyLongPress(int code, KeyEvent e) {
        if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) {
            cb.onLong(sel);
            return true;
        }
        return super.onKeyLongPress(code, e);
    }

    @Override public boolean onKeyUp(int code, KeyEvent e) {
        if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) {
            if (e.isTracking() && !e.isCanceled()) cb.onPick(sel);
            return true;
        }
        return super.onKeyUp(code, e);
    }
}
