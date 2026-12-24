package il.ozerishi.sedarim;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** 3 הנקודות של התפריט. מצוירות, כי בגופן של אנדרואיד 4.4 התו לא תמיד קיים. */
final class Dots extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float r, gap;

    Dots(Context c, Ui ui) {
        super(c);
        p.setColor(ui.onSurface);
        r = ui.dp(2.2f);
        gap = ui.dp(7);
        setBackgroundDrawable(ui.ghost(20));
        setClickable(true);
        // במקשים התפריט נפתח במקש השמאלי, ולא עוצרים כאן בדרך
        setFocusable(false);
        setContentDescription("תפריט");
    }

    @Override protected void onDraw(Canvas c) {
        for (int i = -1; i <= 1; i++) c.drawCircle(getWidth() / 2f, getHeight() / 2f + i * gap, r, p);
    }
}
