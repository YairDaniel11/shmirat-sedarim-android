package il.ozerishi.sedarim;

import java.util.Calendar;

/** "החודש" שמוצג: עברי או לועזי, ומתחיל בכל יום שנבחר (למשל מכ' עד י"ט). */
final class Span {
    final long first, last;
    final String title;

    private Span(long first, long last, String title) {
        this.first = first;
        this.last = last;
        this.title = title;
    }

    static Span of(Data d, long rd) {
        return d.gregorian ? greg(d.monthStart, rd) : heb(d.monthStart, rd);
    }

    Span prev(Data d) { return of(d, first - 1); }
    Span next(Data d) { return of(d, last + 1); }

    private static Span heb(int day, long rd) {
        HebDate h = HebDate.of(HebDate.toCalendar(rd));
        int y = h.year, m = h.month;
        long s = start(y, m, day);
        if (rd < s) {
            if (--m < 1) m = months(--y);
            s = start(y, m, day);
        }
        int y2 = y, m2 = m + 1;
        if (m2 > months(y2)) {
            y2++;
            m2 = 1;
        }
        long e = start(y2, m2, day) - 1;
        String t = day == 1 ? HebDate.monthName(y, m) + " " + HebDate.gematria(y % 1000)
                : HebDate.gematria(HebDate.of(HebDate.toCalendar(s)).day) + " " + HebDate.monthName(y, m)
                + " עד " + HebDate.gematria(HebDate.of(HebDate.toCalendar(e)).day) + " " + HebDate.monthName(y2, m2);
        return new Span(s, e, t);
    }

    private static int months(int y) {
        return HebDate.isLeap(y) ? 13 : 12;
    }

    private static long start(int y, int m, int day) {
        return HebDate.rdOf(y, m, Math.min(day, HebDate.daysInMonth(y, m)));
    }

    private static final String[] G = {"ינואר", "פברואר", "מרץ", "אפריל", "מאי", "יוני", "יולי", "אוגוסט", "ספטמבר", "אוקטובר", "נובמבר", "דצמבר"};

    private static Span greg(int day, long rd) {
        Calendar c = HebDate.toCalendar(rd);
        int y = c.get(Calendar.YEAR), m = c.get(Calendar.MONTH);
        if (rd < gStart(y, m, day) && --m < 0) {
            m = 11;
            y--;
        }
        long s = gStart(y, m, day), e = gStart(m == 11 ? y + 1 : y, (m + 1) % 12, day) - 1;
        Calendar a = HebDate.toCalendar(s), b = HebDate.toCalendar(e);
        String t = day == 1 ? G[m] + " " + y : a.get(Calendar.DAY_OF_MONTH) + " " + G[m] + " עד "
                + b.get(Calendar.DAY_OF_MONTH) + " " + G[b.get(Calendar.MONTH)];
        return new Span(s, e, t);
    }

    private static long gStart(int y, int m, int day) {
        long first = HebDate.fixedFromGregorian(y, m + 1, 1);
        long next = HebDate.fixedFromGregorian(m == 11 ? y + 1 : y, (m + 1) % 12 + 1, 1);
        return first + Math.min(day, next - first) - 1;
    }

    // ---------- שמות ימים ----------

    static final String[] DAYS = {"ראשון", "שני", "שלישי", "רביעי", "חמישי", "שישי", "שבת"};
    static final String[] LETTERS = {"א", "ב", "ג", "ד", "ה", "ו", "ש"};

    static String hebDay(long rd) {
        HebDate h = HebDate.of(HebDate.toCalendar(rd));
        return HebDate.gematria(h.day) + " " + h.monthName();
    }

    /** "שני, ד' טבת". */
    static String dayTitle(long rd) {
        return DAYS[Data.weekday(rd)] + ", " + hebDay(rd);
    }

    static String gregDay(long rd) {
        Calendar c = HebDate.toCalendar(rd);
        return c.get(Calendar.DAY_OF_MONTH) + "/" + (c.get(Calendar.MONTH) + 1) + "/" + c.get(Calendar.YEAR);
    }
}
