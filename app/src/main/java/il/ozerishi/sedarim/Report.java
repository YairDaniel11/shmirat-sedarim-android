package il.ozerishi.sedarim;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** מילים וטבלאות מתוך הנתונים: תיאור של סדר, הודעה לשליחה וקובץ אקסל. מחלקה טהורה. */
final class Report {
    private Report() { }

    /** "9:00–10:30, 11:10–13:00". */
    static String times(Data.Rec r) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < r.ev.size(); i += 2) {
            if (b.length() > 0) b.append(", ");
            if (i + 1 < r.ev.size()) b.append(Calc.range(r.ev.get(i), r.ev.get(i + 1)));
            else b.append("מ-").append(Calc.hm(r.ev.get(i)));
        }
        return b.toString();
    }

    static String flaws(Data d, Calc.Eval v) {
        List<String> l = new ArrayList<>();
        if (v.noOverlap) l.add("מחוץ לשעות הסדר, לא נספר");
        if (v.isLate) {
            int g = d.grade(v.late);
            l.add("איחור " + Calc.words(v.late) + (v.lateOk ? ", מאושר" : g < 0 ? "" : ", דרגה " + Span.LETTERS[g] + "'"));
        }
        if (v.outside > 0) l.add("בחוץ " + Calc.words(v.outside));
        if (v.early > 0) l.add("יצאת " + Calc.words(v.early) + " לפני הסוף");
        return join(l, ", ");
    }

    static String join(List<String> l, String sep) {
        StringBuilder b = new StringBuilder();
        for (String s : l) {
            if (b.length() > 0) b.append(sep);
            b.append(s);
        }
        return b.toString();
    }

    /** שורה אחת על סדר ביום. */
    static String line(Data d, long rd, String id, Data.Now now) {
        Data.Rec r = d.rec(rd, id);
        String note = r == null || r.note.length() == 0 ? "" : " (" + r.note + ")";
        switch (d.status(rd, id, now)) {
            case ABSENT: return (r.ok ? "חיסור מאושר" : "חיסור") + note;
            case MISSING: return "לא נרשם" + note;
            case UNTRACKED: return "לא נספר" + note;
            case NONE: return "אין סדר";
            case FUTURE: return Calc.range(d.def(id, rd).start, d.def(id, rd).end) + note;
            default:
                String f = flaws(d, d.eval(rd, id, now));
                return times(r) + (f.length() > 0 ? ", " + f : "") + note;
        }
    }

    static List<String[]> facts(Data d, Data.Sum s) {
        List<String[]> l = new ArrayList<>();
        l.add(new String[]{"איחורים", count(s.lateCount, s.late)});
        if (s.okLate > 0) l.add(new String[]{"איחורים מאושרים", count(s.okLate, s.okLateMin)});
        if (d.grades && s.lateCount > 0) {
            l.add(new String[]{"לפי דרגות", "א' " + s.grade[0] + ", ב' " + s.grade[1] + ", ג' " + s.grade[2]});
        }
        l.add(new String[]{"יציאה מוקדמת", count(s.earlyCount, s.early)});
        l.add(new String[]{"יציאה באמצע", count(s.outCount, s.outside)});
        l.add(new String[]{"חיסורים", s.absent + (s.okAbsent > 0 ? ", מהם מאושרים: " + s.okAbsent : "")});
        l.add(new String[]{"לא נרשם", String.valueOf(s.missing)});
        if (s.noOverlap > 0) l.add(new String[]{"מחוץ לשעות", String.valueOf(s.noOverlap)});
        return l;
    }

    static String count(int n, int min) {
        return n == 0 ? "0" : (n == 1 ? "פעם אחת" : n + " פעמים") + ", " + Calc.dur(min);
    }

    /** שמות הסדרים שנבחרו, או "" כשנבחרו כולם. only = מזהים, או null לכל הסדרים. */
    static String names(Data d, java.util.Set<String> only) {
        List<String> l = new ArrayList<>();
        if (only != null) for (Data.Seder s : d.seders) if (only.contains(s.id)) l.add(s.name);
        return join(l, ", ");
    }

    private static String title(Data d, Span sp, java.util.Set<String> only) {
        String n = names(d, only);
        return sp.title + (n.length() == 0 ? "" : ", " + n);
    }

    /** הסדרים שהיו בחודש הזה, מתוך מה שנבחר. */
    static List<Data.Seder> used(Data d, Span sp, java.util.Set<String> only) {
        List<Data.Seder> l = new ArrayList<>();
        for (Data.Seder s : d.seders) {
            if (only != null && !only.contains(s.id)) continue;
            boolean any = false;
            for (long rd = sp.first; rd <= sp.last && !any; rd++) any = d.on(rd).contains(s);
            if (any) l.add(s);
        }
        return l;
    }

    static String message(Data d, Span sp, Data.Now now) { return message(d, sp, now, null); }

    static String message(Data d, Span sp, Data.Now now, java.util.Set<String> only) {
        StringBuilder b = new StringBuilder("שמירת סדרים, " + title(d, sp, only) + "\n");
        if (d.name.length() > 0) b.append(d.name).append('\n');
        Data.Sum all = new Data.Sum();
        for (Data.Seder s : d.seders) {
            if (only != null && !only.contains(s.id)) continue;
            Data.Sum x = d.sum(s.id, sp.first, sp.last, now);
            if (x.days == 0) continue;
            all.add(x);
            b.append('\n').append(s.name).append(": ").append(Calc.dur(x.study)).append(" שעות, ")
                    .append(x.recorded).append(" מתוך ").append(x.days).append(" סדרים");
        }
        b.append("\n\nסך הכול: ").append(Calc.dur(all.study)).append(" שעות");
        for (String[] f : facts(d, all)) b.append('\n').append(f[0]).append(": ").append(f[1]);
        return b.toString();
    }

    static List<List<List<Object>>> sheets(Data d, Span sp, Data.Now now) { return sheets(d, sp, now, null); }

    static List<List<List<Object>>> sheets(Data d, Span sp, Data.Now now, java.util.Set<String> only) {
        List<Data.Seder> used = used(d, sp, only);
        List<List<Object>> month = new ArrayList<>();
        if (d.name.length() > 0) month.add(row(d.name));
        month.add(row("שמירת סדרים, " + title(d, sp, only)));
        List<Object> head = row("תאריך עברי", "תאריך", "יום");
        for (Data.Seder s : used) head.addAll(Arrays.<Object>asList(s.name, "פירוט", "שעות לימוד", "הערה"));
        month.add(head);
        for (long rd = sp.first; rd <= sp.last; rd++) {
            List<Object> r = row(Span.hebDay(rd), Span.gregDay(rd), Span.DAYS[Data.weekday(rd)]);
            String off = d.offReason(rd);
            for (Data.Seder s : used) {
                Data.Rec q = d.rec(rd, s.id);
                String note = q == null ? "" : q.note;
                Data.Status st = d.status(rd, s.id, now);
                if (st == Data.Status.RECORDED || st == Data.Status.ACTIVE) {
                    Calc.Eval v = d.eval(rd, s.id, now);
                    r.addAll(Arrays.<Object>asList(times(q).replace("\u200E", ""), flaws(d, v), Calc.dur(v.study), note));
                } else {
                    String t = st == Data.Status.ABSENT ? (q.ok ? "חיסור מאושר" : "חיסור") : st == Data.Status.MISSING ? "לא נרשם"
                            : st == Data.Status.NONE ? (off != null ? off : "אין סדר") : "";
                    r.addAll(Arrays.<Object>asList(t, "", "", note));
                }
            }
            month.add(r);
        }
        List<List<Object>> sum = new ArrayList<>();
        sum.add(row("סיכום, " + title(d, sp, only)));
        List<Object> h = row("");
        List<Data.Sum> sums = new ArrayList<>();
        Data.Sum all = new Data.Sum();
        for (Data.Seder s : used) {
            h.add(s.name);
            Data.Sum x = d.sum(s.id, sp.first, sp.last, now);
            sums.add(x);
            all.add(x);
        }
        h.add("סך הכול");
        sums.add(all);
        sum.add(h);
        String[] labels = {"שעות לימוד", "סדרים שנרשמו", "מתוך", "מספר איחורים", "סך איחורים", "יציאה מוקדמת", "יציאה באמצע", "חיסורים", "לא נרשם"};
        for (int i = 0; i < labels.length; i++) {
            List<Object> r = row(labels[i]);
            for (Data.Sum x : sums) {
                r.add(i == 0 ? Calc.dur(x.study) : i == 1 ? (Object) x.recorded : i == 2 ? (Object) x.days : i == 3 ? (Object) x.lateCount
                        : i == 4 ? Calc.dur(x.late) : i == 5 ? Calc.dur(x.early) : i == 6 ? Calc.dur(x.outside) : i == 7 ? (Object) x.absent : (Object) x.missing);
            }
            sum.add(r);
        }
        if (all.okLate > 0) {
            List<Object> r = row("איחורים מאושרים");
            for (Data.Sum x : sums) r.add(x.okLate);
            sum.add(r);
        }
        if (all.okAbsent > 0) {
            List<Object> r = row("חיסורים מאושרים");
            for (Data.Sum x : sums) r.add(x.okAbsent);
            sum.add(r);
        }
        for (int g = 0; d.grades && g < 3; g++) {
            List<Object> r = row("איחור בדרגה " + Span.LETTERS[g] + "'");
            for (Data.Sum x : sums) r.add(x.grade[g]);
            sum.add(r);
        }
        List<List<List<Object>>> out = new ArrayList<>();
        out.add(month);
        out.add(sum);
        return out;
    }

    private static List<Object> row(Object... v) {
        return new ArrayList<>(Arrays.asList(v));
    }
}
