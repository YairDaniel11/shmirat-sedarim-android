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
    /** בסיום של סדר גמיש: דקת ההתחלה, כי אפשר ללמוד בו כמה פעמים ביום. ובתזכורת לרישום: f, כדי שלא תתערבב עם זו של שעה קבועה. */
    private String tag = "";

    private Due(long rd, String id, boolean end, long at) {
        this.rd = rd;
        this.id = id;
        this.end = end;
        this.at = at;
    }

    String key() {
        return key(rd, id, end) + tag;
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
        for (long rd = today - 4; rd <= today + count; rd++) {
            for (Data.Seder s : d.seders) {
                Data.Rec r = d.rec(rd, s.id);
                boolean runs = d.runs(s.id, rd), open = r != null && Calc.isOpen(r.ev);
                Calc.Def f = d.def(s.id, rd);
                if (f == null) continue;
                if (f.flex) {
                    flex(l, d, state, rd, s, f, r);
                    continue;
                }
                if (rd < today - 1) continue;
                if (s.remindStart && runs && (r == null || (r.ev.isEmpty() && !r.absent))) add(l, state, rd, s.id, false, f.start, f.end);
                if (s.remindEnd && open) add(l, state, rd, s.id, true, f.end, d.closeAt(s.id, rd));
            }
        }
        java.util.Collections.sort(l, (a, b) -> a.at < b.at ? -1 : a.at > b.at ? 1 : 0);
        return l;
    }

    static final int LONG = 120, KEEP = 180;

    /**
     * בסדר גמיש אין שעות. אם עוד לא נרשם לימוד - תזכורת בשעה שנבחרה, ואם זו שבת, חג או הערב שלהם, באותה שעה
     * ביום החול שאחריהם. ביעד שבועי - רק ביום האחרון של השבוע, ורק אם היעד עוד לא הושלם.
     * ואם התחילו ולא נרשם סיום - כשהיעד מושלם, ובלי יעד אחרי שעתיים.
     */
    private static void flex(List<Due> l, Data d, Map<String, Long> state, long rd, Data.Seder s, Calc.Def f, Data.Rec r) {
        boolean open = r != null && Calc.isOpen(r.ev);
        if (open && s.remindEnd) {
            int in = r.ev.get(r.ev.size() - 1);
            Data.Week w = d.week(s.id, rd, new Data.Now(rd, in));
            int left = w != null ? w.goal - w.study : f.goal - Calc.flexStudy(r.ev, r.extra, in);
            int min = in + (left > 0 ? left : LONG);
            if (quiet(rd, min)) return;
            Due x = new Due(rd, s.id, true, 0);
            Long st = state.get(x.key() + ":" + in);
            x = new Due(rd, s.id, true, st == null ? time(rd, min) : st);
            x.tag = ":" + in;
            if ((st == null || st >= 0) && x.at < time(rd, d.closeAt(s.id, rd))) l.add(x);
        }
        if (open || !s.remindStart || !d.runs(s.id, rd) || (r != null && r.absent)) return;
        if (f.weekly) {
            Data.Week w = d.week(s.id, rd, new Data.Now(rd, 0));
            if (w.last != rd || w.study >= w.goal) return;
        } else if (r != null && r.learned()) return;
        long day = rd;
        while (quiet(day, s.remindAt)) day++;
        Long st = state.get(key(rd, s.id, false) + ":f");
        if (st != null && st < 0) return;
        Due x = new Due(rd, s.id, false, st == null ? time(day, s.remindAt) : st);
        x.tag = ":f";
        if (x.at < time(day, s.remindAt + KEEP)) l.add(x);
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
