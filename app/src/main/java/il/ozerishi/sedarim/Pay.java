package il.ozerishi.sedarim;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * תשלום של כולל, על סדר אחד או כמה, בנוי ממרכיבים: מדליקים רק מה שקיים בכולל. סכומים באגורות,
 * ו-0 = המרכיב כבוי. הצפי של חודש מחושב לפי ההגדרות שתקפות בסופו. מחלקה טהורה.
 */
final class Pay {
    static final int MINUTE = 0, HOUR = 1, EACH = 2;

    int base;
    /** הורדה על איחור, ולפי מה: לדקה, לשעה (חלק יחסי) או לכל איחור. הסף הוא "איחור נספר" של הסדר. */
    int late, unit;
    /** אותו תעריף גם על יציאה באמצע ולפני הסוף, ועל זמן שחסר ליעד של סדר גמיש. */
    boolean exits = true;
    int absent, absentFree;
    /** absent הוא לשעה, וחיסור יורד לפי אורך הסדר. */
    boolean absentHours;
    int onTime;
    /** תוספת על שמירת סדרים: סכום לחודש, כשיש עד keepFree חריגות, או (keepEach) לכל סדר בלי חריגה. */
    int keep, keepFree;
    boolean keepEach;
    int exam;

    boolean empty() {
        return base == 0 && late == 0 && absent == 0 && onTime == 0 && keep == 0 && exam == 0;
    }

    Pay copy() {
        Pay p = new Pay();
        p.base = base;
        p.late = late;
        p.unit = unit;
        p.exits = exits;
        p.absent = absent;
        p.absentFree = absentFree;
        p.absentHours = absentHours;
        p.onTime = onTime;
        p.keep = keep;
        p.keepFree = keepFree;
        p.keepEach = keepEach;
        p.exam = exam;
        return p;
    }

    JSONObject toJson() throws JSONException {
        return new JSONObject().put("base", base).put("late", late).put("unit", unit).put("exits", exits).put("absent", absent)
                .put("absentFree", absentFree).put("absentHours", absentHours).put("onTime", onTime).put("keep", keep)
                .put("keepFree", keepFree).put("keepEach", keepEach).put("exam", exam);
    }

    static Pay fromJson(JSONObject o) {
        Pay p = new Pay();
        if (o == null) return p;
        p.base = o.optInt("base");
        p.late = o.optInt("late");
        p.unit = o.optInt("unit");
        p.exits = o.optBoolean("exits", true);
        p.absent = o.optInt("absent");
        p.absentFree = o.optInt("absentFree");
        p.absentHours = o.optBoolean("absentHours");
        p.onTime = o.optInt("onTime");
        p.keep = o.optInt("keep");
        p.keepFree = o.optInt("keepFree");
        p.keepEach = o.optBoolean("keepEach");
        p.exam = o.optInt("exam");
        return p;
    }

    /** מבחן שנרשם: מתי וכמה. */
    static final class Exam {
        final long rd;
        final int sum;

        Exam(long rd, int sum) {
            this.rd = rd;
            this.sum = sum;
        }
    }

    /** כולל: שם, הסדרים שלומדים בו, ומה מקבלים. יש מי שלומד בכמה כוללים. */
    static final class Kollel {
        final String id;
        String name;
        final Set<String> seders = new LinkedHashSet<>();
        /** התשלום לפי תאריך התחלה, כמו הכללים של הסדרים. */
        final TreeMap<Long, Pay> pays = new TreeMap<>();
        final List<Exam> exams = new ArrayList<>();

        Kollel(String id, String name) {
            this.id = id;
            this.name = name;
        }

        Pay at(long rd) {
            Map.Entry<Long, Pay> e = pays.floorEntry(rd);
            return e == null ? new Pay() : e.getValue();
        }

        /** from = 0: גם על חודשים שעברו. */
        void set(Pay p, long from) {
            pays.tailMap(from, true).clear();
            pays.put(from, p.copy());
        }

        JSONObject toJson() throws JSONException {
            JSONArray s = new JSONArray(), p = new JSONArray(), x = new JSONArray();
            for (String i : seders) s.put(i);
            for (Map.Entry<Long, Pay> e : pays.entrySet()) p.put(e.getValue().toJson().put("from", e.getKey()));
            for (Exam e : exams) x.put(new JSONObject().put("rd", e.rd).put("sum", e.sum));
            return new JSONObject().put("id", id).put("name", name).put("seders", s).put("pay", p).put("exams", x);
        }

        static Kollel fromJson(JSONObject o) throws JSONException {
            Kollel k = new Kollel(o.getString("id"), o.optString("name"));
            JSONArray a = o.getJSONArray("seders");
            for (int i = 0; i < a.length(); i++) k.seders.add(a.getString(i));
            a = o.getJSONArray("pay");
            for (int i = 0; i < a.length(); i++) k.pays.put(a.getJSONObject(i).getLong("from"), Pay.fromJson(a.getJSONObject(i)));
            a = o.optJSONArray("exams");
            for (int i = 0; a != null && i < a.length(); i++) k.exams.add(new Exam(a.getJSONObject(i).getLong("rd"), a.getJSONObject(i).getInt("sum")));
            return k;
        }
    }

    // ---------- סכומים ----------

    /** 103550 -> "1,035.50". */
    static String money(int a) {
        int x = Math.abs(a), sh = x / 100, ag = x % 100;
        String s = String.valueOf(sh);
        for (int i = s.length() - 3; i > 0; i -= 3) s = s.substring(0, i) + "," + s.substring(i);
        if (ag > 0) s += "." + (ag < 10 ? "0" : "") + ag;
        return (a < 0 ? "\u200E-" + s + "\u200E" : s);
    }

    static String shekel(int a) { return money(a) + " ש\"ח"; }

    /** "1.5" -> 150. ריק = 0, ולא מספר = -1. */
    static int parse(String t) {
        String s = t.trim().replace(',', '.');
        if (s.length() == 0) return 0;
        try {
            double v = Double.parseDouble(s);
            return v < 0 || v > 1000000 ? -1 : (int) Math.round(v * 100);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** כמה יורד על זמן שחסר. */
    int cost(int minutes, int times) {
        if (unit == EACH) return late * times;
        return unit == MINUTE ? late * minutes : perHour(late, minutes);
    }

    private static int perHour(int rate, int minutes) {
        return (int) Math.round(rate * (minutes / 60.0));
    }

    // ---------- צפי ----------

    static final class Line {
        final String name, detail;
        final int sum;

        Line(String name, String detail, int sum) {
            this.name = name;
            this.detail = detail;
            this.sum = sum;
        }
    }

    static final class Forecast {
        final List<Line> lines = new ArrayList<>();
        final List<String> notes = new ArrayList<>();
        int total;
        /** סדרים שעוד לא היו החודש. */
        int future;
    }

    private static String times(int n) {
        return n == 1 ? "פעם אחת" : n + " פעמים";
    }

    /** הצפי של כולל בחודש, או null כשלא הוגדר תשלום. */
    static Forecast forecast(Data d, Kollel k, Span sp, Data.Now now) {
        Pay p = k.at(sp.last);
        if (p.empty()) return null;
        Forecast f = new Forecast();
        int lateN = 0, lateMin = 0, okLate = 0, exitN = 0, exitMin = 0, abs = 0, paidAbsMin = 0, okAbs = 0;
        int onTime = 0, flaws = 0, full = 0, missing = 0, off = 0;
        // בסדר גמיש אין הגעה בזמן, ולכן הסדרים שעוד יהיו נספרים בנפרד
        int lackN = 0, lackMin = 0, futureOnTime = 0;
        for (long rd = sp.first; rd <= sp.last; rd++) {
            for (String id : k.seders) {
                Calc.Def def = d.def(id, rd);
                if (def == null) continue;
                Data.Rec r = d.rec(rd, id);
                if (def.weekly) {
                    // יעד שבועי: השבוע כולו הוא יחידה אחת, ביום שבו הוא מסתכם
                    Data.Week w = d.week(id, rd, now);
                    if (w.last == rd && rd >= now.rd) f.future++;
                    int less = d.weekLack(id, rd, now);
                    if (less > 0) {
                        lackN++;
                        lackMin += less;
                        flaws++;
                    } else if (w.last == rd && rd < now.rd && w.study > 0 && !w.unfinished) full++;
                }
                switch (d.status(rd, id, now)) {
                    case FUTURE:
                        if (def.weekly || !d.runs(id, rd)) break;
                        f.future++;
                        if (!def.flex) futureOnTime++;
                        break;
                    case MISSING: missing++; break;
                    case ABSENT:
                        if (r.ok) {
                            okAbs++;
                            break;
                        }
                        flaws++;
                        if (++abs > p.absentFree) paidAbsMin += !def.flex ? def.end - def.start
                                : def.weekly ? def.goal / Math.max(1, Integer.bitCount(d.rule(rd).s.get(id).days)) : def.goal;
                        break;
                    case ACTIVE:
                    case RECORDED:
                        Calc.Eval v = d.eval(rd, id, now);
                        if (def.flex) {
                            if (v.lack > 0) {
                                lackN++;
                                lackMin += v.lack;
                                flaws++;
                            } else if (!def.weekly) full++;
                            break;
                        }
                        if (v.noOverlap) {
                            off++;
                            break;
                        }
                        boolean late = v.isLate && !v.lateOk;
                        if (late) {
                            lateN++;
                            lateMin += v.late;
                        } else onTime++;
                        if (v.lateOk) okLate++;
                        int out = v.early + v.outside;
                        if (out > 0) {
                            exitN++;
                            exitMin += out;
                        }
                        if (late || out > 0) flaws++;
                        else full++;
                        break;
                    default: break;
                }
            }
        }
        if (p.base > 0) f.lines.add(new Line("סכום חודשי", "", p.base));
        if (p.late > 0 && lateN > 0) f.lines.add(new Line("איחורים", times(lateN) + ", " + Calc.words(lateMin), -p.cost(lateMin, lateN)));
        if (p.late > 0 && p.exits && exitN > 0) f.lines.add(new Line("יציאות באמצע או מוקדם", times(exitN) + ", " + Calc.words(exitMin), -p.cost(exitMin, exitN)));
        if (p.late > 0 && p.exits && lackN > 0) f.lines.add(new Line("פחות מהיעד", times(lackN) + ", " + Calc.words(lackMin), -p.cost(lackMin, lackN)));
        int paidAbs = Math.max(0, abs - p.absentFree);
        if (p.absent > 0 && abs > 0) {
            f.lines.add(new Line("חיסורים", times(abs) + (abs > paidAbs ? ", מהם " + (abs - paidAbs) + " בלי הורדה" : ""),
                    -(p.absentHours ? perHour(p.absent, paidAbsMin) : p.absent * paidAbs)));
        }
        if (p.onTime > 0) {
            f.lines.add(new Line("הגעה בזמן", times(onTime) + (futureOnTime > 0 ? ", ועוד " + futureOnTime + " צפויות" : ""), p.onTime * (onTime + futureOnTime)));
        }
        if (p.keep > 0 && p.keepEach) {
            f.lines.add(new Line("שמירת סדרים", (full == 1 ? "סדר מלא אחד" : full + " סדרים מלאים") + (f.future > 0 ? ", ועוד " + f.future + " צפויים" : ""), p.keep * (full + f.future)));
        } else if (p.keep > 0) {
            boolean ok = flaws <= p.keepFree;
            f.lines.add(new Line("שמירת סדרים", flaws == 0 ? "בלי חריגות" : (flaws == 1 ? "חריגה אחת" : flaws + " חריגות")
                    + (p.keepFree > 0 ? ", מותר עד " + p.keepFree : ""), ok ? p.keep : 0));
        }
        int n = 0, sum = 0;
        for (Exam e : k.exams) {
            if (e.rd < sp.first || e.rd > sp.last) continue;
            n++;
            sum += e.sum;
        }
        if (p.exam > 0 || n > 0) f.lines.add(new Line("מבחנים", n == 0 ? "עוד לא נרשמו" : n == 1 ? "מבחן אחד" : n + " מבחנים", sum));
        for (Line l : f.lines) f.total += l.sum;
        f.total = Math.max(0, f.total);
        if (f.future > 0) f.notes.add(f.future == 1 ? "נשאר החודש סדר אחד, והצפי מניח שתגיע אליו בזמן." : "נשארו החודש " + f.future + " סדרים, והצפי מניח שתגיע אליהם בזמן.");
        if (okLate > 0) f.notes.add("איחורים מאושרים, בלי הורדה: " + okLate + ".");
        if (okAbs > 0) f.notes.add("חיסורים מאושרים, בלי הורדה: " + okAbs + ".");
        if (missing > 0) f.notes.add(missing == 1 ? "סדר אחד לא נרשם, ולא נכנס לחישוב." : missing + " סדרים לא נרשמו, ולא נכנסו לחישוב.");
        if (off > 0) f.notes.add("רישומים מחוץ לשעות הסדר, שלא נכנסו לחישוב: " + off + ".");
        return f;
    }
}
