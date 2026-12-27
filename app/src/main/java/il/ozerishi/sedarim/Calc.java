package il.ozerishi.sedarim;

import java.util.List;

/**
 * חישוב של סדר אחד ביום אחד. תרגום לג'אווה של calc.js מתוך התוסף "שמירת סדרים" 2.4.8 מאת יעקבישראל
 * (באישור המפתח). CalcParityTest משווה את התוצאות לתוצאות של המקור.
 *
 * העיקרון: איחור, יציאה מוקדמת ויציאה באמצע הם שלושה דברים נפרדים, ורק מה שבתוך שעות הסדר נספר.
 * הזמנים בדקות מחצות של יום הסדר. נוסף על המקור: סדר שנמשך אחרי חצות (end ואירועים מעל 1440),
 * וסף ליציאה מוקדמת (במקור תמיד 0).
 */
final class Calc {
    private Calc() { }

    static final int DAY = 1440;

    /** שעות הסדר והספים ביום מסוים. end גדול מ-1440 כשהסדר נגמר אחרי חצות. */
    static final class Def {
        int start, end;
        /** איחור של עד כמה דקות לא נחשב, יציאה באמצע, ויציאה לפני הסוף. */
        int late = 10, gap = 10, early = 0;
        /** סדר גמיש: בלי שעות, ורק זמן הלימוד נספר. goal = יעד בדקות (0 = בלי יעד), ליום או לשבוע. */
        boolean flex, weekly;
        int goal;

        Def(int start, int end) {
            this.start = start;
            this.end = end <= start ? end + DAY : end;
        }
    }

    static final class Eval {
        boolean hasRecord, open, isLate, noOverlap, invalid;
        /** האיחור סומן כמאושר (למשל הסעה של הכולל). לא חלק מהחישוב עצמו. */
        boolean lateOk;
        int lateRaw, late, early, outside, shortExit, study;
        /** בסדר גמיש: כמה חסר ליעד של היום, אחרי שהיום עבר. */
        int lack;
        int firstIn = -1, lastOut = -1;
        /** קטעי הנוכחות בתוך שעות הסדר, זוגות של התחלה וסוף (יציאות קצרות מאוחדות). */
        int[] presence = new int[0];
    }

    /** null = תקין; אחרת הסבר בעברית. */
    static String validate(List<Integer> ev) {
        for (int i = 1; i < ev.size(); i++) {
            if (ev.get(i) < ev.get(i - 1)) {
                return (i % 2 == 1 ? "היציאה ב-" : "ההגעה ב-") + hm(ev.get(i)) + " מוקדמת מהשעה שלפניה, " + hm(ev.get(i - 1));
            }
        }
        return null;
    }

    static boolean isOpen(List<Integer> ev) {
        return ev != null && ev.size() % 2 == 1;
    }

    /** now = הדקה הנוכחית ביום הסדר, או -1 כשהיום כבר עבר. */
    static Eval evaluate(Def d, List<Integer> ev, int now) {
        Eval o = new Eval();
        if (ev == null || ev.isEmpty()) return o;
        o.hasRecord = true;
        o.open = isOpen(ev);
        o.invalid = validate(ev) != null;
        int n = (ev.size() + 1) / 2;
        int[] a = new int[n], b = new int[n];
        for (int i = 0; i < n; i++) {
            a[i] = ev.get(2 * i);
            b[i] = 2 * i + 1 < ev.size() ? ev.get(2 * i + 1) : -1;
        }
        int live = -1;
        if (b[n - 1] < 0) {
            if (now < 0) n--;
            else {
                b[n - 1] = Math.min(now, d.end);
                live = n - 1;
            }
        }
        if (n == 0) return o;
        o.firstIn = a[0];
        o.lastOut = b[n - 1];

        int[] ca = new int[n], cb = new int[n];
        int k = 0;
        for (int i = 0; i < n; i++) {
            int x = Math.max(a[i], d.start), y = Math.min(b[i], d.end);
            boolean inside = a[i] >= d.start && a[i] < d.end;
            if (y > x || (y == x && (i == live || inside))) {
                ca[k] = x;
                cb[k++] = y;
            }
        }
        if (k == 0) {
            // הגיע מוקדם ומחכה שהסדר יתחיל: אין מה לספור, אבל גם אין שום טעות
            if (live >= 0 && b[live] <= d.start) return o;
            o.noOverlap = true;
            return o;
        }

        o.lateRaw = Math.max(0, ca[0] - d.start);
        o.isLate = o.lateRaw > d.late;
        o.late = o.isLate ? o.lateRaw : 0;

        if (!o.open) {
            int e = Math.max(0, d.end - Math.min(cb[k - 1], d.end));
            o.early = e > d.early ? e : 0;
        }

        // כל יציאה נשפטת לבד: שלוש יציאות של ארבע דקות אינן יציאה של שתים עשרה
        int[] p = new int[2 * k];
        int m = 0;
        for (int i = 0; i < k; i++) {
            if (i > 0) {
                int gap = ca[i] - cb[i - 1];
                if (gap > 0) {
                    if (gap <= d.gap) o.shortExit += gap;
                    else o.outside += gap;
                }
                if (ca[i] - p[m - 1] <= d.gap) {
                    p[m - 1] = cb[i];
                    continue;
                }
            }
            p[m++] = ca[i];
            p[m++] = cb[i];
        }
        o.presence = java.util.Arrays.copyOf(p, m);
        o.study = Math.max(0, cb[k - 1] - ca[0] - o.outside);
        return o;
    }

    /** זמן הלימוד בסדר גמיש: כל קטע לפי אורכו, ועוד זמן שנרשם בלי שעות. now כמו ב-evaluate. */
    static int flexStudy(List<Integer> ev, int extra, int now) {
        int n = extra;
        for (int i = 0; i < ev.size(); i += 2) {
            int out = i + 1 < ev.size() ? ev.get(i + 1) : now;
            n += Math.max(0, out - ev.get(i));
        }
        return n;
    }

    /** סדר גמיש ביום אחד. אין בו איחור ואין יציאה; יעד יומי נבדק רק אחרי שהיום עבר (now = -1). */
    static Eval flexible(Def d, List<Integer> ev, int extra, int now) {
        Eval o = new Eval();
        if (ev.isEmpty() && extra == 0) return o;
        o.hasRecord = true;
        o.open = isOpen(ev);
        o.invalid = validate(ev) != null;
        o.study = flexStudy(ev, extra, now);
        if (!ev.isEmpty()) {
            o.firstIn = ev.get(0);
            o.lastOut = o.open ? now : ev.get(ev.size() - 1);
        }
        int miss = d.weekly ? 0 : d.goal - o.study;
        o.lack = now < 0 && miss > d.early ? miss : 0;
        return o;
    }

    /**
     * שעה שנבחרה (0-1439) לדקה ביום הסדר: בסדר שנמשך אחרי חצות, שעות הלילה שייכות ליום שבו הסדר התחיל.
     * prev = האירוע הקודם באותו סדר, או -1.
     */
    static int place(Def d, int t, int prev) {
        if (d.end > DAY && t < (d.end - DAY + d.start) / 2) return t + DAY;
        // סדר שנגמר לפני חצות, ומי שנשאר יצא אחרי חצות
        if (prev >= 0 && t < prev && t < 5 * 60 && prev >= 18 * 60) return t + DAY;
        return t;
    }

    /** 9:06. דקות שאחרי חצות מוצגות כשעה רגילה. */
    static String hm(int min) {
        int m = ((min % DAY) + DAY) % DAY;
        return (m / 60) + ":" + (m % 60 < 10 ? "0" : "") + (m % 60);
    }

    /** משך: 3:14 (שעות ודקות). */
    static String dur(int min) {
        int m = Math.max(0, min);
        return (m / 60) + ":" + (m % 60 < 10 ? "0" : "") + (m % 60);
    }

    /** טווח שעות שנשאר משמאל לימין גם בתוך עברית. */
    static String range(int a, int b) {
        return "\u200E" + hm(a) + "–" + hm(b) + "\u200E";
    }

    /** "20 דקות", "דקה", או "1:12 שעות". */
    static String words(int min) {
        if (min == 1) return "דקה";
        if (min == 60) return "שעה";
        return min < 60 ? min + " דקות" : dur(min) + " שעות";
    }
}
