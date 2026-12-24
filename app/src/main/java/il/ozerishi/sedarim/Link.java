package il.ozerishi.sedarim;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * הפעולות שהעוזר האישי מבקש (docs/link.md), על Data בלבד ובלי אנדרואיד. LinkProvider עוטף אותן.
 * העוזר מבין דיבור, וטעות אפשרית, ולכן הוא לא דורס רישום קיים ולא רושם מה שהאפליקציה הייתה שואלת עליו.
 */
final class Link {
    private Link() { }

    /** סירוב: קוד קבוע, ומשפט שאפשר להקריא. */
    static final class No extends Exception {
        final String code;
        /** שם הסדר, או רשימה שהעוזר מציג עם הסירוב. */
        String name = "";
        JSONArray json;

        No(String code, String m) {
            super(m);
            this.code = code;
        }
    }

    /** תוצאה של פעולה. */
    static final class Did {
        String name, time, what;
        /** late = האיחור שנספר; after = כמה אחרי ההתחלה, גם כשזה בתוך הסף. */
        int late, after;
        boolean excused, already;
        /** סדר אחר שהיה פתוח ונסגר. */
        String closed = "";
        /** מה לשמור לביטול, או null כשלא השתנה דבר. */
        JSONObject undo;
        long rd;
        int min;
    }

    static final int KEEP = 10;

    /** "09:06". */
    static String hhmm(int min) {
        String s = Calc.hm(min);
        return s.length() < 5 ? "0" + s : s;
    }

    private static int parse(String t) throws No {
        String[] p = t.trim().split(":");
        try {
            int h = Integer.parseInt(p[0].trim()), m = p.length == 2 ? Integer.parseInt(p[1].trim()) : -1;
            if (h >= 0 && h < 24 && m >= 0 && m < 60) return h * 60 + m;
        } catch (NumberFormatException ignored) {
        }
        throw new No("bad_time", "לא הבנתי את השעה.");
    }

    private static Data.Seder seder(Data d, String id) throws No {
        Data.Seder s = id == null ? null : d.seder(id);
        if (s == null) throw new No("no_seder", id == null ? "לא צוין איזה סדר." : "לא מצאתי את הסדר הזה.");
        return s;
    }

    private static int minute(Data d, String id, Data.Now now, String time, int prev) throws No {
        if (time == null || time.trim().length() == 0) return now.min;
        int t = Calc.place(d.def(id, now.rd), parse(time), prev);
        if (t > now.min) throw new No("future", "השעה " + Calc.hm(t) + " עוד לא הגיעה.");
        return t;
    }

    /** late = איחור שנאמר בדקות, או -1. הוא קובע את שעת ההגעה, כשלא נאמרה שעה. */
    static Did arrive(Data d, Data.Now now, String id, String time, int late, boolean excused) throws No {
        Data.Seder s = seder(d, id);
        Calc.Def f = d.def(id, now.rd);
        Data.Rec r = d.rec(now.rd, id);
        Did o = new Did();
        o.name = s.name;
        o.rd = now.rd;
        if (r != null && !r.ev.isEmpty()) {
            o.already = true;
            o.min = r.ev.get(0);
            Calc.Eval v = d.eval(now.rd, id, now);
            if (excused && v.isLate && !r.ok) {
                Map<String, Data.Rec> before = copy(d, now.rd, id);
                r.ok = true;
                done(d, o, "excuse", id, before);
            }
        } else {
            if (f == null || !d.runs(id, now.rd)) throw new No("not_today", "היום " + s.name + " לא מתקיים. אפשר לרשום אותו בתוך האפליקציה.");
            if (r != null && r.absent) throw new No("absent", s.name + " מסומן היום כחיסור. אפשר לשנות בתוך האפליקציה.");
            if (time == null && late >= 0) {
                o.min = f.start + late;
                if (o.min > now.min) throw new No("future", "איחור כזה הוא הגעה ב-" + Calc.hm(o.min) + ", והשעה עוד לא הגיעה.");
            } else o.min = minute(d, id, now, time, -1);
            if (o.min >= f.end) throw new No("ended", s.name + " נגמר ב-" + Calc.hm(f.end) + ". באיזו שעה הייתה ההגעה?");
            if (o.min < f.start - 60) throw new No("too_early", s.name + " מתחיל רק ב-" + Calc.hm(f.start) + ". לא רשמתי הגעה.");
            // סדר אחר שנשאר פתוח נסגר, כמו בלחיצה באפליקציה
            String other = null;
            for (Data.Seder x : d.seders) {
                Data.Rec q = d.rec(now.rd, x.id);
                if (x.id.equals(id) || q == null || !Calc.isOpen(q.ev) || q.ev.get(q.ev.size() - 1) > o.min) continue;
                other = x.id;
                o.closed = x.name;
            }
            Map<String, Data.Rec> before = copy(d, now.rd, id, other);
            if (other != null) d.rec(now.rd, other).ev.add(o.min);
            r = d.edit(now.rd, id);
            r.ev.add(o.min);
            r.auto = r.absent = r.ok = false;
            r.ok = excused && d.eval(now.rd, id, now).isLate;
            done(d, o, "arrive", id, before);
        }
        Calc.Eval v = d.eval(now.rd, id, now);
        o.late = v.late;
        o.after = v.lateRaw;
        o.excused = v.lateOk;
        o.time = hhmm(o.min);
        return o;
    }

    /** id = null: הסדר שפתוח עכשיו. */
    static Did leave(Data d, Data.Now now, String id, String time) throws No {
        if (id == null) {
            for (Data.Seder x : d.seders) {
                Data.Rec q = d.rec(now.rd, x.id);
                if (q != null && Calc.isOpen(q.ev)) id = x.id;
            }
            if (id == null) throw new No("none_open", "אין סדר פתוח עכשיו.");
        }
        Data.Seder s = seder(d, id);
        Data.Rec r = d.rec(now.rd, id);
        if (r == null || r.ev.isEmpty()) throw new No("no_arrival", "עוד לא נרשמה היום הגעה ל" + s.name + ".");
        Did o = new Did();
        o.name = s.name;
        o.rd = now.rd;
        int last = r.ev.get(r.ev.size() - 1);
        boolean open = Calc.isOpen(r.ev);
        // יציאה שנרשמה לבד בסוף הסדר היא ניחוש, ושעה שנאמרה מתקנת אותה
        boolean fix = !open && r.auto && time != null && time.trim().length() > 0;
        if (!open && !fix) {
            o.already = true;
            o.min = last;
        } else {
            int in = open ? last : r.ev.get(r.ev.size() - 2);
            o.min = minute(d, id, now, time, in);
            if (o.min < in) throw new No("before_arrival", "ההגעה ל" + s.name + " רשומה ב-" + Calc.hm(in) + ", אחרי " + Calc.hm(o.min) + ".");
            Map<String, Data.Rec> before = copy(d, now.rd, id);
            if (fix) r.ev.remove(r.ev.size() - 1);
            r.ev.add(o.min);
            r.auto = false;
            done(d, o, "leave", id, before);
        }
        o.time = hhmm(o.min);
        return o;
    }

    private static No noLeave(Data.Seder s) {
        No n = new No("no_leave", "לא זוהתה יציאה באמצע " + s.name + ".");
        n.name = s.name;
        return n;
    }

    /** חזרה אחרי יציאה באמצע. בלי יציאה רשומה - no_leave, והעוזר מציע לפתוח את מסך התיקון. */
    static Did back(Data d, Data.Now now, String id, String time) throws No {
        Data.Seder s = seder(d, id);
        Data.Rec r = d.rec(now.rd, id);
        if (r == null || r.ev.isEmpty()) throw new No("no_arrival", "עוד לא נרשמה היום הגעה ל" + s.name + ".");
        Did o = new Did();
        o.name = s.name;
        o.rd = now.rd;
        int last = r.ev.get(r.ev.size() - 1);
        if (Calc.isOpen(r.ev)) {
            if (r.ev.size() == 1) throw noLeave(s);
            o.already = true;
            o.min = last;
        } else {
            if (r.auto) throw noLeave(s);
            Calc.Def f = d.def(id, now.rd);
            o.min = minute(d, id, now, time, last);
            if (o.min >= f.end) throw new No("ended", s.name + " נגמר ב-" + Calc.hm(f.end) + ". באיזו שעה הייתה החזרה?");
            if (o.min < last) throw new No("before_exit", "היציאה מ" + s.name + " רשומה ב-" + Calc.hm(last) + ", אחרי " + Calc.hm(o.min) + ".");
            for (Data.Seder x : d.seders) {
                Data.Rec q = d.rec(now.rd, x.id);
                if (q != null && Calc.isOpen(q.ev)) throw new No("other_open", x.name + " עוד פתוח. קודם צריך לרשום ממנו יציאה.");
            }
            Map<String, Data.Rec> before = copy(d, now.rd, id);
            r.ev.add(o.min);
            done(d, o, "back", id, before);
        }
        o.time = hhmm(o.min);
        return o;
    }

    // ---------- ביטול ----------

    private static Map<String, Data.Rec> copy(Data d, long rd, String... ids) {
        Map<String, Data.Rec> m = new LinkedHashMap<>();
        for (String id : ids) {
            if (id == null) continue;
            Data.Rec r = d.rec(rd, id);
            m.put(id, r == null ? new Data.Rec() : r.copy());
        }
        return m;
    }

    private static void done(Data d, Did o, String what, String id, Map<String, Data.Rec> before) {
        o.what = what;
        try {
            JSONObject b = new JSONObject(), a = new JSONObject();
            for (Map.Entry<String, Data.Rec> e : before.entrySet()) {
                b.put(e.getKey(), Data.recJson(e.getValue()));
                a.put(e.getKey(), Data.recJson(d.rec(o.rd, e.getKey())));
            }
            o.undo = new JSONObject().put("rd", o.rd).put("id", id).put("what", what).put("min", o.min).put("before", b).put("after", a);
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    /** מוסיף פעולה לרשימה שנשמרת. נשמרות רק פעולות של היום. */
    static JSONArray push(JSONArray log, JSONObject x) throws JSONException {
        List<JSONObject> l = new ArrayList<>();
        for (int i = 0; i < log.length(); i++) if (log.getJSONObject(i).getLong("rd") == x.getLong("rd")) l.add(log.getJSONObject(i));
        l.add(x);
        JSONArray o = new JSONArray();
        for (int i = Math.max(0, l.size() - KEEP); i < l.size(); i++) o.put(l.get(i));
        return o;
    }

    /** מבטל את הפעולה האחרונה של היום (או של הסדר הזה), אם הרישום לא השתנה מאז. o.undo = הרשימה שנשארה, ב-"log". */
    static Did undo(Data d, Data.Now now, String id, JSONArray log) throws No, JSONException {
        if (id != null) seder(d, id);
        JSONArray left = new JSONArray();
        JSONObject x = null;
        for (int i = log.length() - 1; i >= 0; i--) {
            JSONObject q = log.getJSONObject(i);
            if (x == null && q.getLong("rd") == now.rd && (id == null || id.equals(q.getString("id")))) x = q;
            else left.put(q);
        }
        Data.Seder s = x == null ? null : d.seder(x.getString("id"));
        if (s == null) throw new No("nothing", "אין היום רישום של העוזר שאפשר לבטל" + (id == null ? "." : " ב" + d.seder(id).name + "."));
        JSONObject before = x.getJSONObject("before"), after = x.getJSONObject("after");
        List<String> ids = new ArrayList<>();
        for (java.util.Iterator<String> it = after.keys(); it.hasNext(); ) ids.add(it.next());
        for (String k : ids) {
            if (!Data.same(Data.recFrom(after.getJSONObject(k)), d.rec(now.rd, k))) {
                throw new No("changed", "הרישום של " + s.name + " השתנה מאז. אפשר לתקן אותו בתוך האפליקציה.");
            }
        }
        for (String k : ids) d.put(now.rd, k, Data.recFrom(before.getJSONObject(k)));
        Did o = new Did();
        o.name = s.name;
        o.what = x.getString("what");
        o.rd = now.rd;
        o.min = x.getInt("min");
        o.time = hhmm(o.min);
        JSONArray l = new JSONArray();
        for (int i = left.length() - 1; i >= 0; i--) l.put(left.get(i));
        o.undo = new JSONObject().put("log", l);
        return o;
    }

    // ---------- שאלות ----------

    /** הסדרים שפועלים, לפי הסדר ביום. */
    static JSONArray seders(Data d, Data.Now now) throws JSONException {
        List<Data.Seder> l = new ArrayList<>();
        for (Data.Seder s : d.seders) {
            Data.Hours h = d.rule(now.rd).s.get(s.id);
            if (h != null && h.on) l.add(s);
        }
        final Data x = d;
        final long rd = now.rd;
        Collections.sort(l, (a, b) -> x.def(a.id, rd).start - x.def(b.id, rd).start);
        JSONArray o = new JSONArray();
        for (Data.Seder s : l) {
            Calc.Def f = d.def(s.id, now.rd);
            o.put(new JSONObject().put("id", s.id).put("name", s.name).put("start", hhmm(f.start)).put("end", hhmm(f.end)).put("today", d.runs(s.id, now.rd)));
        }
        return o;
    }

    static JSONArray today(Data d, Data.Now now) throws JSONException {
        JSONArray o = new JSONArray();
        for (Data.Seder s : d.on(now.rd)) {
            Data.Rec r = d.rec(now.rd, s.id);
            boolean has = r != null && !r.ev.isEmpty();
            Calc.Eval v = d.eval(now.rd, s.id, now);
            o.put(new JSONObject().put("seder", s.id).put("name", s.name).put("arrive", has ? hhmm(r.ev.get(0)) : "")
                    .put("leave", has && !Calc.isOpen(r.ev) ? hhmm(r.ev.get(r.ev.size() - 1)) : "")
                    .put("late", v.late).put("excused", r != null && r.ok && (v.lateOk || r.absent)).put("absent", r != null && r.absent));
        }
        return o;
    }

    /** זמן הלימוד בפועל, לפי סדר, בלי מה שמחוץ לסדר. סדר פתוח נספר עד עכשיו. id = null: כל הסדרים. */
    static JSONArray study(Data d, Data.Now now, String period, String id) throws No, JSONException {
        if (id != null) seder(d, id);
        long from = now.rd, to = now.rd;
        if ("yesterday".equals(period)) from = to = now.rd - 1;
        else if ("week".equals(period)) from = now.rd - Data.weekday(now.rd);
        else if ("month".equals(period)) from = Span.of(d, now.rd).first;
        else if (period != null && !"today".equals(period)) throw new No("bad_period", "לא הבנתי על איזה זמן מדובר.");
        JSONArray o = new JSONArray();
        for (Data.Seder s : d.seders) {
            if (id != null && !id.equals(s.id)) continue;
            Data.Sum x = d.sum(s.id, from, to, now);
            Data.Rec r = d.rec(now.rd, s.id);
            if (x.days == 0) continue;
            o.put(new JSONObject().put("seder", s.id).put("name", s.name).put("minutes", x.study).put("open", to == now.rd && r != null && Calc.isOpen(r.ev)));
        }
        return o;
    }

    private static String plain(String s) {
        // "הכולל", "בכולל" ו"כולל" לא חלק מהשם
        return s.replaceAll("(^| )[בלמה]?כולל(?= |$)", " ").replaceAll("[^\\p{L}\\p{Nd}]+", " ").trim();
    }

    /** הצפי של החודש או של החודש הקודם. name = שם הכולל כמו שנשמע, גם חלק ממנו; null = כל הכוללים. ריק כשלא הוגדר. */
    static JSONArray pay(Data d, Data.Now now, String period, String name) throws No, JSONException {
        Span sp = Span.of(d, now.rd);
        if ("last_month".equals(period)) sp = sp.prev(d);
        else if (period != null && !"month".equals(period)) throw new No("bad_period", "אפשר לחשב רק את החודש הזה או את הקודם.");
        List<Pay.Kollel> all = new ArrayList<>(), l = new ArrayList<>();
        for (Pay.Kollel k : d.kollels) if (!k.at(sp.last).empty()) all.add(k);
        JSONArray o = new JSONArray();
        if (all.isEmpty()) return o;
        String q = name == null ? "" : plain(name);
        if (q.length() == 0) l = all;
        // קודם שם זהה, אחר כך חלק מהשם, ואחר כך שגיאת שמיעה קטנה
        for (int step = 0; step < 3 && l.isEmpty(); step++) {
            for (Pay.Kollel k : all) {
                String n = plain(k.name);
                if (step == 0 ? n.equals(q) : step == 1 ? n.length() > 0 && ((" " + n + " ").contains(" " + q + " ") || (" " + q + " ").contains(" " + n + " "))
                        : distance(n, q) <= Math.max(n.length(), q.length()) / 4) l.add(k);
            }
        }
        if (l.isEmpty()) {
            No n = new No("no_kollel", "לא מצאתי כולל כזה בשמירת סדרים.");
            n.json = new JSONArray();
            for (Pay.Kollel k : all) n.json.put(new JSONObject().put("kollel", k.name));
            throw n;
        }
        for (Pay.Kollel k : l) {
            Pay.Forecast f = Pay.forecast(d, k, sp, now);
            JSONArray t = new JSONArray(), m = new JSONArray();
            for (Pay.Line x : f.lines) t.put(x.name + ": " + Pay.shekel(x.sum) + (x.detail.length() > 0 ? " (" + x.detail + ")" : ""));
            for (String x : f.notes) m.put(x);
            o.put(new JSONObject().put("kollel", k.name).put("amount", f.total / 100.0).put("lines", t).put("notes", m));
        }
        return o;
    }

    private static int distance(String a, String b) {
        int[] p = new int[b.length() + 1];
        for (int j = 0; j < p.length; j++) p[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            int x = p[0];
            p[0] = i;
            for (int j = 1; j < p.length; j++) {
                int y = p[j];
                p[j] = Math.min(Math.min(p[j], p[j - 1]) + 1, x + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
                x = y;
            }
        }
        return p[b.length()];
    }

    static String summary(Data d, Data.Now now) {
        int n = 0, all = 0;
        for (Data.Seder s : d.on(now.rd)) {
            all++;
            if (Data.written(d.rec(now.rd, s.id))) n++;
        }
        return all == 0 ? "היום אין סדרים" : n == 0 ? "היום עוד לא נרשם כלום" : "היום נרשמו " + n + " מתוך " + all + " סדרים";
    }
}
