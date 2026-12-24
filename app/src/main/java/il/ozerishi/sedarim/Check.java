package il.ozerishi.sedarim;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/** תיבת סימון. מצוירת, כי בגופן של אנדרואיד 4.4 אין תווים של תיבת סימון. */
final class Check extends Drawable {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Ui ui;
    private final boolean on;

    Check(Ui ui, boolean on) {
        this.ui = ui;
        this.on = on;
        setBounds(0, 0, ui.dp(20), ui.dp(20));
    }

    @Override public void draw(Canvas c) {
        RectF r = new RectF(getBounds());
        float s = r.width(), w = s / 10;
        r.inset(w, w);
        p.setStrokeWidth(w);
        p.setStyle(on ? Paint.Style.FILL_AND_STROKE : Paint.Style.STROKE);
        p.setColor(on ? ui.primary : ui.onSurfaceVariant);
        c.drawRoundRect(r, s / 5, s / 5, p);
        if (!on) return;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(w * 1.4f);
        p.setColor(ui.onPrimary);
        Path v = new Path();
        float x = getBounds().left, y = getBounds().top;
        v.moveTo(x + s * .27f, y + s * .52f);
        v.lineTo(x + s * .44f, y + s * .69f);
        v.lineTo(x + s * .75f, y + s * .33f);
        c.drawPath(v, p);
    }

    @Override public void setAlpha(int a) { }
    @Override public void setColorFilter(ColorFilter f) { }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
