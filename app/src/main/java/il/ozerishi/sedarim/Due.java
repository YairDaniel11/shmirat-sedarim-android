package il.ozerishi.sedarim;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Map;

/** מתי תזכורת צריכה לעלות. מחלקה טהורה (נבדקת ב-DueTest). */
final class Due {
    static final long STALE = 25 * 60000L;

    final long rd, at;
    final String id;
    final boolean end;

    private Due(long rd, String id, boolean end, long at) {
        this.rd = rd;
        this.id = id;
        this.end = end;
        this.at = at;
    }

    String key() {
        return key(rd, id, end);
    }

    static String key(long rd, String id, boolean end) {
        return rd + ":" + id + ":" + (end ? "e" : "s");
    }

    static long time(long rd, int min) {
        Calendar k = HebDate.toCalendar(rd);
        k.set(Calendar.HOUR_OF_DAY, min / 60 % 24);
        k.set(Calendar.MINUTE, min % 60);
        if (min >= Calc.DAY) k.add(Calendar.DAY_OF_MONTH, min / Calc.DAY);
        return k.getTimeInMillis();
    }

    /** אין תזכורת בשבת ובחג, ולא מ-15:30 בערב שלהם. */
    static boolean quiet(long rd, int min) {
        long day = rd + min / Calc.DAY;
        return RestDays.restDay(day) || (RestDays.restDay(day + 1) && min % Calc.DAY >= Data.EVE);
    }

    /** כל התזכורות שעוד לא הוצגו, מאתמול ועד count ימים קדימה, לפי הזמן. */
    static List<Due> list(Data d, Map<String, Long> state, long today, int count) {
        List<Due> l = new ArrayList<>();
        for (long rd = today - 1; rd <= today + count; rd++) {
            for (Data.Seder s : d.seders) {
                Data.Rec r = d.rec(rd, s.id);
                boolean runs = d.runs(s.id, rd), open = r != null && Calc.isOpen(r.ev);
                Calc.Def f = d.def(s.id, rd);
                if (f == null) continue;
                if (s.remindStart && runs && (r == null || (r.ev.isEmpty() && !r.absent))) add(l, state, rd, s.id, false, f.start, f.end);
                if (s.remindEnd && open) add(l, state, rd, s.id, true, f.end, d.closeAt(s.id, rd));
            }
        }
        java.util.Collections.sort(l, (a, b) -> a.at < b.at ? -1 : a.at > b.at ? 1 : 0);
        return l;
    }

    private static void add(List<Due> l, Map<String, Long> state, long rd, String id, boolean end, int min, int until) {
        if (quiet(rd, min)) return;
        Long st = state.get(key(rd, id, end));
        if (st != null && st < 0) return;
        long at = st == null ? time(rd, min) : st;
        // תזכורת שנדחתה אל אחרי סוף הסדר (או אחרי הסגירה) כבר לא מועילה
        if (at < time(rd, until)) l.add(new Due(rd, id, end, at));
    }
}
