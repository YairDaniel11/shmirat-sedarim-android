package il.ozerishi.sedarim;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * כל הנתונים: הסדרים, הכללים (שעות וספים, עם תאריך התחלה), תקופות ורישומים. מחלקה טהורה, בלי אנדרואיד.
 * יום = RD (כמו HebDate). כללים נשמרים לפי תאריך, כמו בתוסף "שמירת סדרים": שינוי בשעות חל מיום מסוים
 * והלאה, וימים שכבר נרשמו ממשיכים להישפט לפי הכלל שהיה בהם.
 */
final class Data {
    /** 2: סדר גמיש. קובץ בלי סדר גמיש נשמר כ-1, וגרסאות קודמות קוראות אותו. */
    static final int VERSION = 2;
    static final int SLACK = 60;
    /** מהשעה הזו בערב שבת וערב חג אין סדר ואין תזכורת. */
    static final int EVE = 15 * 60 + 30;
    /** סדר גמיש שנשאר פתוח: נסגר אחרי 8 שעות, או ב-5 בבוקר. */
    static final int FLEX_OPEN = 8 * 60, FLEX_NIGHT = Calc.DAY + 5 * 60;

    static final class Seder {
        String id, name;
        boolean remindStart = true, remindEnd = true;
        /** בסדר גמיש אין שעת התחלה, ולכן זו השעה שבה מזכירים אם עוד לא נרשם. */
        int remindAt = 21 * 60 + 30;

        Seder(String id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    /** שעות וספים של סדר אחד, בתוך כלל. */
    static final class Hours {
        boolean on = true;
        int start, end;
        int days = 0x1F; // ביט 0 = ראשון ... 6 = שבת
        int late = 10, gap = 10, early = 5;
        /** סדר גמיש, בלי תלות בשעות. goal = יעד בדקות ליום, או לשבוע (weekly). 0 = בלי יעד. */
        boolean flex, weekly;
        int goal;
        /** שעות אחרות ביום מסוים בשבוע: יום -> {התחלה, סיום}. */
        final Map<Integer, int[]> byDay = new HashMap<>();

        Hours(int start, int end) {
            this.start = start;
            this.end = end;
        }

        Hours copy() {
            Hours h = new Hours(start, end);
            h.on = on;
            h.days = days;
            h.late = late;
            h.gap = gap;
            h.early = early;
            h.flex = flex;
            h.weekly = weekly;
            h.goal = goal;
            for (Map.Entry<Integer, int[]> e : byDay.entrySet()) h.byDay.put(e.getKey(), e.getValue().clone());
            return h;
        }
    }

    static final class Rule {
        long from;
        final Map<String, Hours> s = new LinkedHashMap<>();

        Rule copy(long newFrom) {
            Rule r = new Rule();
            r.from = newFrom;
            for (Map.Entry<String, Hours> e : s.entrySet()) r.s.put(e.getKey(), e.getValue().copy());
            return r;
        }
    }

    static final class Period {
        String name = "";
        long from, to;
        boolean off = true;
        final Map<String, int[]> hours = new HashMap<>();
    }

    static final class Rec {
        final List<Integer> ev = new ArrayList<>();
        /** היציאה האחרונה נרשמה לבד בסוף הסדר. */
        boolean auto, absent;
        /** האיחור או החיסור מאושר: נרשם, ולא מוריד. */
        boolean ok;
        /** סדר גמיש: דקות לימוד שנרשמו בלי שעות (למשל מה שלמדו בשבת). */
        int extra;
        String note = "";

        boolean empty() {
            return !learned() && !absent && note.length() == 0;
        }

        /** נרשם בו לימוד, בשעות או בזמן כולל. */
        boolean learned() {
            return !ev.isEmpty() || extra > 0;
        }

        Rec copy() {
            Rec r = new Rec();
            r.ev.addAll(ev);
            r.auto = auto;
            r.absent = absent;
            r.ok = ok;
            r.extra = extra;
            r.note = note;
            return r;
        }
    }

    /** רגע: יום ודקה בו. min יכול לעבור 1440 כשהיום הוא היום שבו התחיל סדר לילה. */
    static final class Now {
        final long rd;
        final int min;

        Now(long rd, int min) {
            this.rd = rd;
            this.min = min;
        }
    }

    enum Status { NONE, FUTURE, ACTIVE, RECORDED, ABSENT, MISSING, UNTRACKED }

    final List<Seder> seders = new ArrayList<>();
    final List<Rule> rules = new ArrayList<>();
    final List<Period> periods = new ArrayList<>();
    final TreeMap<Long, Map<String, Rec>> days = new TreeMap<>();
    int monthStart = 1;
    boolean gregorian, cholOff = true, grades;
    int grade1 = 20, grade2 = 30;
    long trackingFrom;
    final List<Pay.Kollel> kollels = new ArrayList<>();
    String name = "";

    /** התקנה חדשה: שלושה סדרים, ראשון עד חמישי. */
    static Data fresh(long today) {
        Data d = new Data();
        d.trackingFrom = today;
        Rule r = new Rule();
        d.rules.add(r);
        String[] n = {"סדר א'", "סדר ב'", "סדר ג'"};
        int[][] h = {{540, 780}, {960, 1140}, {1200, 1290}};
        for (int i = 0; i < 3; i++) {
            String id = String.valueOf((char) ('a' + i));
            d.seders.add(new Seder(id, n[i]));
            r.s.put(id, new Hours(h[i][0], h[i][1]));
        }
        return d;
    }

    // ---------- כללים ----------

    static int weekday(long rd) {
        return (int) (rd % 7);
    }

    Seder seder(String id) {
        for (Seder s : seders) if (s.id.equals(id)) return s;
        return null;
    }

    Rule rule(long rd) {
        Rule best = rules.get(0);
        for (Rule r : rules) if (r.from <= rd) best = r;
        return best;
    }

    Period period(long rd) {
        Period best = null;
        for (Period p : periods) if (p.from <= rd && rd <= p.to && (best == null || p.from >= best.from)) best = p;
        return best;
    }

    /** השעות והספים ביום מסוים, או null אם הסדר לא היה קיים אז. יום בשבוע גובר על תקופה, ותקופה על הרגיל. */
    Calc.Def def(String id, long rd) {
        Hours h = rule(rd).s.get(id);
        if (h == null) return null;
        if (h.flex) {
            Calc.Def d = new Calc.Def(0, Calc.DAY);
            d.flex = true;
            d.goal = h.goal;
            d.weekly = h.weekly && h.goal > 0;
            d.early = h.early;
            return d;
        }
        int[] t = h.byDay.get(weekday(rd));
        if (t == null) {
            Period p = period(rd);
            if (p != null) t = p.hours.get(id);
        }
        Calc.Def d = t == null ? new Calc.Def(h.start, h.end) : new Calc.Def(t[0], t[1]);
        d.late = h.late;
        d.gap = h.gap;
        d.early = h.early;
        return d;
    }

    /** למה אין סדרים ביום הזה, או null. */
    String offReason(long rd) {
        if (RestDays.yomTov(rd)) return "חג";
        if (cholOff && RestDays.cholHamoed(rd)) return "חול המועד";
        Period p = period(rd);
        if (p != null && p.off) return p.name.length() > 0 ? p.name : "תקופה בלי סדרים";
        if (weekday(rd) == 6) return "שבת";
        return null;
    }

    /** האם הסדר מתקיים ביום הזה לפי ההגדרות והלוח. */
    boolean runs(String id, long rd) {
        Hours h = rule(rd).s.get(id);
        if (h == null || !h.on || (h.days >> weekday(rd) & 1) == 0) return false;
        if (RestDays.yomTov(rd) || (cholOff && RestDays.cholHamoed(rd))) return false;
        Period p = period(rd);
        if (p != null && p.off) return false;
        return h.flex || !(RestDays.restDay(rd + 1) && !RestDays.restDay(rd) && def(id, rd).start >= EVE);
    }

    Rec rec(long rd, String id) {
        Map<String, Rec> m = days.get(rd);
        return m == null ? null : m.get(id);
    }

    Rec edit(long rd, String id) {
        Map<String, Rec> m = days.get(rd);
        if (m == null) days.put(rd, m = new LinkedHashMap<>());
        Rec r = m.get(id);
        if (r == null) m.put(id, r = new Rec());
        return r;
    }

    void put(long rd, String id, Rec r) {
        Map<String, Rec> m = days.get(rd);
        if (r == null || r.empty()) {
            if (m != null) {
                m.remove(id);
                if (m.isEmpty()) days.remove(rd);
            }
            return;
        }
        if (m == null) days.put(rd, m = new LinkedHashMap<>());
        m.put(id, r);
    }

    static boolean written(Rec r) {
        return r != null && !r.empty();
    }

    /** הסדרים שמוצגים ביום: אלה שמתקיימים, וכל סדר שנרשם בו משהו. */
    List<Seder> on(long rd) {
        List<Seder> l = new ArrayList<>();
        for (Seder s : seders) {
            if (def(s.id, rd) != null && (runs(s.id, rd) || written(rec(rd, s.id)))) l.add(s);
        }
        return l;
    }

    Status status(long rd, String id, Now now) {
        Rec r = rec(rd, id);
        if (!written(r) && !runs(id, rd)) return Status.NONE;
        if (r != null && r.absent) return Status.ABSENT;
        Calc.Def f = def(id, rd);
        if (r != null && r.learned()) {
            if (rd == now.rd && Calc.isOpen(r.ev)) return Status.ACTIVE;
            return f != null && f.flex && unfinished(r) ? Status.MISSING : Status.RECORDED;
        }
        if (rd > now.rd) return Status.FUTURE;
        if (f != null && f.flex) {
            // בסדר גמיש גם שבת נספרת, כי אפשר לרשום אחריה כמה למדו
            if (rd == now.rd) return Status.FUTURE;
            if (rd < trackingFrom) return Status.UNTRACKED;
            if (!f.weekly) return Status.MISSING;
            Week w = week(id, rd, now);
            return w.last == rd && !w.any ? Status.MISSING : Status.UNTRACKED;
        }
        if (rd == now.rd && now.min < def(id, rd).end) return Status.FUTURE;
        // בשבת ובחג אי אפשר לרשום, ולכן זה לא רישום חסר
        if (rd < trackingFrom || RestDays.restDay(rd)) return Status.UNTRACKED;
        return Status.MISSING;
    }

    Calc.Eval eval(long rd, String id, Now now) {
        return eval(def(id, rd), rec(rd, id), rd == now.rd ? now.min : -1);
    }

    static Calc.Eval eval(Calc.Def f, Rec r, int min) {
        if (f.flex) return Calc.flexible(f, r == null ? new ArrayList<>() : r.ev, r == null ? 0 : r.extra, min);
        Calc.Eval v = Calc.evaluate(f, r == null ? null : r.ev, min);
        v.lateOk = r != null && r.ok && v.isLate;
        return v;
    }

    // ---------- סדר גמיש ----------

    boolean flex(String id, long rd) {
        Calc.Def f = def(id, rd);
        return f != null && f.flex;
    }

    /** התחילו ולא נרשם סיום, ואין לדעת כמה למדו. לא נספר לטובה ולא לרעה עד שמשלימים. */
    static boolean unfinished(Rec r) {
        return r.auto && r.extra == 0 && Calc.flexStudy(r.ev, 0, -1) == 0;
    }

    /** שבוע של סדר גמיש עם יעד שבועי, מראשון עד שבת. */
    static final class Week {
        /** היום האחרון שבו הסדר מתקיים בשבוע הזה, ובו השבוע מסתכם. 0 = לא מתקיים בו. */
        long last;
        /** היעד, אחרי הפחתה של ימים שבהם אין סדר (חג, תקופה) ושל חיסורים, שנספרים בעצמם. */
        int goal, study;
        boolean any, unfinished;
    }

    /** null כשאין יעד שבועי ביום הזה. */
    Week week(String id, long rd, Now now) {
        Calc.Def f = def(id, rd);
        if (f == null || !f.weekly) return null;
        Week w = new Week();
        int run = 0;
        long first = rd - weekday(rd);
        for (long x = first; x < first + 7; x++) {
            Calc.Def g = def(id, x);
            if (g == null || !g.weekly) continue;
            Rec r = rec(x, id);
            if (runs(id, x)) {
                w.last = x;
                if (r == null || !r.absent) run++;
            }
            if (!written(r)) continue;
            w.any |= r.learned() || r.absent;
            if (r.learned() && !Calc.isOpen(r.ev) && unfinished(r)) w.unfinished = true;
            w.study += Calc.flexStudy(r.ev, r.extra, x == now.rd ? now.min : -1);
        }
        int set = Integer.bitCount(rule(rd).s.get(id).days);
        w.goal = set == 0 ? 0 : Math.round(f.goal * run / (float) set);
        return w;
    }

    /** כמה חסר ליעד השבועי, ביום שבו השבוע מסתכם ורק אחרי שעבר. אחרת 0. */
    int weekLack(String id, long rd, Now now) {
        if (rd >= now.rd || rd < trackingFrom) return 0;
        Week w = week(id, rd, now);
        if (w == null || w.last != rd || !w.any || w.unfinished) return 0;
        return w.goal - w.study > def(id, rd).early ? w.goal - w.study : 0;
    }

    /** כמה עוד נשאר ללמוד היום (או השבוע) כדי להגיע ליעד. 0 = הושלם, או שאין יעד. */
    int left(String id, Now now) {
        Calc.Def f = def(id, now.rd);
        if (f == null || !f.flex || f.goal == 0) return 0;
        Week w = week(id, now.rd, now);
        return Math.max(0, w != null ? w.goal - w.study : f.goal - eval(now.rd, id, now).study);
    }

    /** דרגת איחור 0-2, או -1. */
    int grade(int late) {
        return !grades || late <= 0 ? -1 : late <= grade1 ? 0 : late <= grade2 ? 1 : 2;
    }

    // ---------- סיכום ----------

    static final class Sum {
        int days, recorded, full, missing, absent, lateCount, late, earlyCount, early, outCount, outside, study, noOverlap;
        /** איחורים מאושרים, נספרים בנפרד. okAbsent הם חלק מ-absent. */
        int okLate, okLateMin, okAbsent;
        /** סדר גמיש: ימים או שבועות שלא הגיעו ליעד, וכמה חסר. */
        int lackCount, lack;
        final int[] grade = new int[3];

        void add(Sum o) {
            days += o.days;
            recorded += o.recorded;
            full += o.full;
            missing += o.missing;
            absent += o.absent;
            lateCount += o.lateCount;
            late += o.late;
            earlyCount += o.earlyCount;
            early += o.early;
            outCount += o.outCount;
            outside += o.outside;
            study += o.study;
            noOverlap += o.noOverlap;
            okLate += o.okLate;
            okLateMin += o.okLateMin;
            okAbsent += o.okAbsent;
            lackCount += o.lackCount;
            lack += o.lack;
            for (int i = 0; i < 3; i++) grade[i] += o.grade[i];
        }
    }

    static boolean flawless(Calc.Eval v) {
        return (!v.isLate || v.lateOk) && v.early == 0 && v.outside == 0 && v.lack == 0 && !v.noOverlap;
    }

    Sum sum(String id, long from, long to, Now now) {
        Sum s = new Sum();
        for (long rd = from; rd <= Math.min(to, now.rd); rd++) {
            if (def(id, rd) == null) continue;
            int week = weekLack(id, rd, now);
            if (week > 0) {
                s.lackCount++;
                s.lack += week;
            }
            switch (status(rd, id, now)) {
                case ABSENT:
                    s.days++;
                    s.absent++;
                    if (rec(rd, id).ok) s.okAbsent++;
                    break;
                case MISSING: s.days++; s.missing++; break;
                case ACTIVE:
                case RECORDED:
                    s.days++;
                    Calc.Eval v = eval(rd, id, now);
                    if (v.noOverlap) { s.noOverlap++; break; }
                    s.recorded++;
                    if (flawless(v)) s.full++;
                    if (v.lateOk) {
                        s.okLate++;
                        s.okLateMin += v.late;
                    } else if (v.isLate) {
                        s.late += v.late;
                        s.lateCount++;
                        int g = grade(v.late);
                        if (g >= 0) s.grade[g]++;
                    }
                    if (v.early > 0) s.earlyCount++;
                    if (v.outside > 0) s.outCount++;
                    if (v.lack > 0) s.lackCount++;
                    s.lack += v.lack;
                    s.early += v.early;
                    s.outside += v.outside;
                    s.study += v.study;
                    break;
                default: break;
            }
        }
        return s;
    }

    // ---------- רישום ----------

    /** היום שאליו שייך הרגע הזה: אחרי חצות, כל עוד סדר של אתמול עוד נמשך, זה עדיין אתמול. */
    Now logical(long today, int min) {
        if (min < 12 * 60) {
            long y = today - 1;
            int m = min + Calc.DAY;
            for (Seder s : seders) {
                Calc.Def d = def(s.id, y);
                if (d == null) continue;
                Rec r = rec(y, s.id);
                boolean open = r != null && Calc.isOpen(r.ev);
                if ((open && m < closeAt(s.id, y)) || (d.end > Calc.DAY && m < d.end + SLACK && (runs(s.id, y) || open))) {
                    return new Now(y, m);
                }
            }
        }
        return new Now(today, min);
    }

    /** הדקה שבה סדר פתוח נסגר לבד: שעה אחרי הסוף, או כשמתחיל הסדר הבא. */
    int closeAt(String id, long rd) {
        Calc.Def d = def(id, rd);
        if (d.flex) {
            Rec r = rec(rd, id);
            int in = r == null || r.ev.isEmpty() ? 0 : r.ev.get(r.ev.size() - 1);
            return Math.min(in + FLEX_OPEN, Math.max(FLEX_NIGHT, in + SLACK));
        }
        int at = d.end + SLACK;
        for (Seder s : seders) {
            if (s.id.equals(id) || !runs(s.id, rd) || flex(s.id, rd)) continue;
            int st = def(s.id, rd).start;
            if (st >= d.end && st < at) at = Math.max(st, d.end + 1);
        }
        return at;
    }

    /** סוגר סדרים שנשארו פתוחים, בשעת הסוף הרשמית. בסדר גמיש אין סוף, ולכן הזמן מההתחלה לא נספר. מחזיר אם משהו השתנה. */
    boolean autoClose(long today, int min) {
        boolean changed = false;
        for (Map.Entry<Long, Map<String, Rec>> day : days.headMap(today, true).entrySet()) {
            long passed = (today - day.getKey()) * Calc.DAY + min;
            for (Map.Entry<String, Rec> e : day.getValue().entrySet()) {
                Rec r = e.getValue();
                if (!Calc.isOpen(r.ev)) continue;
                Calc.Def d = def(e.getKey(), day.getKey());
                if (d == null) continue;
                int in = r.ev.get(r.ev.size() - 1);
                if (passed < Math.max(closeAt(e.getKey(), day.getKey()), in + 1)) continue;
                r.ev.add(d.flex ? in : Math.max(d.end, in));
                r.auto = true;
                changed = true;
            }
        }
        return changed;
    }

    /** לחיצה: הגעה או יציאה. מחזיר true אם נרשמה הגעה. */
    boolean punch(String id, Now now) {
        Rec r = edit(now.rd, id);
        boolean in = !Calc.isOpen(r.ev);
        r.ev.add(now.min);
        if (r.absent) r.ok = false;
        r.absent = false;
        r.auto = false;
        return in;
    }

    /** מוחק את האירוע האחרון, אם הוא עדיין זה שנרשם. */
    boolean undo(long rd, String id, int min) {
        Rec r = rec(rd, id);
        if (r == null || r.ev.isEmpty() || r.ev.get(r.ev.size() - 1) != min) return false;
        r.ev.remove(r.ev.size() - 1);
        r.auto = false;
        put(rd, id, r);
        return true;
    }

    /** "הייתי בכל הסדר". */
    void full(long rd, String id) {
        Calc.Def d = def(id, rd);
        Rec r = edit(rd, id);
        r.ev.clear();
        r.ev.add(d.start);
        r.ev.add(d.end);
        r.auto = r.absent = r.ok = false;
    }

    /** מוסיף זמן לימוד בלי שעות, לסדר גמיש. */
    void add(long rd, String id, int minutes) {
        Rec r = edit(rd, id);
        r.extra += minutes;
        r.absent = r.ok = false;
    }

    Pay.Kollel kollel(String id) {
        for (Pay.Kollel k : kollels) if (k.id.equals(id)) return k;
        return null;
    }

    // ---------- שינוי כללים ----------

    interface Change {
        void apply(Rule r);
    }

    /** from = 0: על כל הימים, גם שעברו. אחרת מהיום הזה והלאה, כולל כללים שכבר נקבעו לעתיד. */
    void change(long from, Change c) {
        if (from > 0) {
            boolean exists = false;
            for (Rule r : rules) if (r.from == from) exists = true;
            if (!exists) rules.add(rule(from).copy(from));
            sortRules();
        }
        for (Rule r : rules) if (r.from >= from) c.apply(r);
    }

    void sortRules() {
        Collections.sort(rules, (a, b) -> a.from < b.from ? -1 : a.from > b.from ? 1 : 0);
        Collections.sort(periods, (a, b) -> a.from < b.from ? -1 : a.from > b.from ? 1 : 0);
    }

    boolean hasRecordsBefore(long rd) {
        return !days.headMap(rd).isEmpty();
    }

    String freeId() {
        for (char c = 'a'; c <= 'z'; c++) if (seder(String.valueOf(c)) == null) return String.valueOf(c);
        return "x" + seders.size();
    }

    /** כמה ימים רשומים בסדר הזה. */
    int records(String id) {
        int n = 0;
        for (Map<String, Rec> m : days.values()) if (written(m.get(id))) n++;
        return n;
    }

    /** מוחק סדר מכל מקום, כולל הרישומים שלו: המזהה שלו פנוי מעכשיו לסדר חדש. */
    void removeSeder(String id) {
        seders.remove(seder(id));
        for (Rule r : rules) r.s.remove(id);
        for (Period p : periods) p.hours.remove(id);
        for (Pay.Kollel k : kollels) k.seders.remove(id);
        for (Iterator<Map<String, Rec>> i = days.values().iterator(); i.hasNext(); ) {
            Map<String, Rec> m = i.next();
            m.remove(id);
            if (m.isEmpty()) i.remove();
        }
    }

    // ---------- JSON ----------

    JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("app", "il.ozerishi.sedarim").put("version", hasFlex() ? VERSION : 1);
        o.put("monthStart", monthStart).put("gregorian", gregorian).put("cholOff", cholOff);
        o.put("grades", grades).put("grade1", grade1).put("grade2", grade2);
        o.put("trackingFrom", trackingFrom).put("name", name);
        JSONArray a = new JSONArray();
        for (Seder s : seders) {
            a.put(new JSONObject().put("id", s.id).put("name", s.name).put("rs", s.remindStart).put("re", s.remindEnd).put("ra", s.remindAt));
        }
        o.put("seders", a);
        a = new JSONArray();
        for (Rule r : rules) {
            JSONObject m = new JSONObject();
            for (Map.Entry<String, Hours> e : r.s.entrySet()) {
                Hours h = e.getValue();
                JSONObject b = new JSONObject();
                for (Map.Entry<Integer, int[]> x : h.byDay.entrySet()) b.put(String.valueOf(x.getKey()), pair(x.getValue()));
                JSONObject j = new JSONObject();
                if (h.flex) j.put("flex", true).put("goal", h.goal).put("weekly", h.weekly);
                m.put(e.getKey(), j.put("on", h.on).put("start", h.start).put("end", h.end).put("days", h.days)
                        .put("late", h.late).put("gap", h.gap).put("early", h.early).put("byDay", b));
            }
            a.put(new JSONObject().put("from", r.from).put("s", m));
        }
        o.put("rules", a);
        a = new JSONArray();
        for (Period p : periods) {
            JSONObject h = new JSONObject();
            for (Map.Entry<String, int[]> x : p.hours.entrySet()) h.put(x.getKey(), pair(x.getValue()));
            a.put(new JSONObject().put("name", p.name).put("from", p.from).put("to", p.to).put("off", p.off).put("hours", h));
        }
        o.put("periods", a);
        JSONObject ds = new JSONObject();
        for (Map.Entry<Long, Map<String, Rec>> d : days.entrySet()) {
            JSONObject m = new JSONObject();
            for (Map.Entry<String, Rec> e : d.getValue().entrySet()) {
                Rec r = e.getValue();
                if (r.empty()) continue;
                m.put(e.getKey(), recJson(r));
            }
            if (m.length() > 0) ds.put(String.valueOf(d.getKey()), m);
        }
        o.put("days", ds);
        a = new JSONArray();
        for (Pay.Kollel k : kollels) a.put(k.toJson());
        if (a.length() > 0) o.put("kollels", a);
        return o;
    }

    static JSONObject recJson(Rec r) throws JSONException {
        JSONObject q = new JSONObject();
        if (!r.ev.isEmpty()) {
            JSONArray t = new JSONArray();
            for (int v : r.ev) t.put(v);
            q.put("t", t);
        }
        if (r.auto) q.put("auto", true);
        if (r.absent) q.put("abs", true);
        if (r.ok) q.put("ok", true);
        if (r.extra > 0) q.put("min", r.extra);
        if (r.note.length() > 0) q.put("note", r.note);
        return q;
    }

    static Rec recFrom(JSONObject q) throws JSONException {
        Rec r = new Rec();
        JSONArray t = q.optJSONArray("t");
        for (int i = 0; t != null && i < t.length(); i++) r.ev.add(t.getInt(i));
        r.auto = q.optBoolean("auto");
        r.absent = q.optBoolean("abs");
        r.ok = q.optBoolean("ok");
        r.extra = Math.max(0, q.optInt("min"));
        r.note = q.optString("note");
        return r;
    }

    static boolean same(Rec a, Rec b) {
        if (!written(a) || !written(b)) return written(a) == written(b);
        return a.ev.equals(b.ev) && a.auto == b.auto && a.absent == b.absent && a.ok == b.ok && a.extra == b.extra && a.note.equals(b.note);
    }

    private boolean hasFlex() {
        for (Rule r : rules) for (Hours h : r.s.values()) if (h.flex) return true;
        for (Map<String, Rec> m : days.values()) for (Rec r : m.values()) if (r.extra > 0) return true;
        return false;
    }

    private static JSONArray pair(int[] v) {
        return new JSONArray().put(v[0]).put(v[1]);
    }

    private static int[] pair(JSONArray a) throws JSONException {
        return new int[]{a.getInt(0), a.getInt(1)};
    }

    /** קובץ פגום או זר - חריגה, בלי לגעת בנתונים הקיימים. */
    static Data fromJson(JSONObject o) throws JSONException {
        if (!"il.ozerishi.sedarim".equals(o.optString("app"))) throw new JSONException("זה לא קובץ גיבוי של שמירת סדרים");
        if (o.optInt("version") > VERSION) throw new JSONException("הגיבוי נוצר בגרסה חדשה יותר של האפליקציה");
        Data d = new Data();
        d.monthStart = Math.max(1, Math.min(30, o.optInt("monthStart", 1)));
        d.gregorian = o.optBoolean("gregorian");
        d.cholOff = o.optBoolean("cholOff", true);
        d.grades = o.optBoolean("grades");
        d.grade1 = o.optInt("grade1", 20);
        d.grade2 = o.optInt("grade2", 30);
        d.trackingFrom = o.optLong("trackingFrom");
        d.name = o.optString("name");
        JSONArray a = o.getJSONArray("seders");
        for (int i = 0; i < a.length(); i++) {
            JSONObject s = a.getJSONObject(i);
            Seder x = new Seder(s.getString("id"), s.getString("name"));
            x.remindStart = s.optBoolean("rs", true);
            x.remindEnd = s.optBoolean("re", true);
            x.remindAt = s.optInt("ra", x.remindAt);
            d.seders.add(x);
        }
        a = o.getJSONArray("rules");
        for (int i = 0; i < a.length(); i++) {
            JSONObject q = a.getJSONObject(i), m = q.getJSONObject("s");
            Rule r = new Rule();
            r.from = q.getLong("from");
            for (Iterator<String> it = m.keys(); it.hasNext(); ) {
                String id = it.next();
                JSONObject j = m.getJSONObject(id);
                Hours h = new Hours(j.getInt("start"), j.getInt("end"));
                h.on = j.optBoolean("on", true);
                h.days = j.optInt("days", 0x1F);
                h.late = j.optInt("late", 10);
                h.gap = j.optInt("gap", 10);
                h.early = j.optInt("early", 0);
                h.flex = j.optBoolean("flex");
                h.goal = Math.max(0, j.optInt("goal"));
                h.weekly = j.optBoolean("weekly");
                JSONObject b = j.optJSONObject("byDay");
                if (b != null) for (Iterator<String> w = b.keys(); w.hasNext(); ) {
                    String k = w.next();
                    h.byDay.put(Integer.parseInt(k), pair(b.getJSONArray(k)));
                }
                r.s.put(id, h);
            }
            d.rules.add(r);
        }
        if (d.rules.isEmpty()) throw new JSONException("בקובץ אין שעות של סדרים");
        a = o.optJSONArray("periods");
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject q = a.getJSONObject(i), h = q.optJSONObject("hours");
            Period p = new Period();
            p.name = q.optString("name");
            p.from = q.getLong("from");
            p.to = q.getLong("to");
            p.off = q.optBoolean("off");
            if (h != null) for (Iterator<String> it = h.keys(); it.hasNext(); ) {
                String id = it.next();
                p.hours.put(id, pair(h.getJSONArray(id)));
            }
            d.periods.add(p);
        }
        JSONObject ds = o.getJSONObject("days");
        for (Iterator<String> it = ds.keys(); it.hasNext(); ) {
            String day = it.next();
            JSONObject m = ds.getJSONObject(day);
            for (Iterator<String> s = m.keys(); s.hasNext(); ) {
                String id = s.next();
                d.put(Long.parseLong(day), id, recFrom(m.getJSONObject(id)));
            }
        }
        a = o.optJSONArray("kollels");
        for (int i = 0; a != null && i < a.length(); i++) d.kollels.add(Pay.Kollel.fromJson(a.getJSONObject(i)));
        d.sortRules();
        return d;
    }
}
