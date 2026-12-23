package il.ozerishi.sedarim;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Iterator;

/**
 * קריאת קובץ הגיבוי של התוסף "שמירת סדרים" לאוצריא (seder-backup-....json, format "otzaria-seder-tracker"),
 * מאת יעקבישראל. מיפוי השדות נבדק גם מול הייבוא שבתוסף "אברך" מאת חד בדרא.
 */
final class TrackerImport {
    private TrackerImport() { }

    static final String FORMAT = "otzaria-seder-tracker";
    private static final String[] IDS = {"a", "b", "c", "d"};

    static boolean is(JSONObject o) {
        return FORMAT.equals(o.optString("format")) && o.optJSONObject("months") != null;
    }

    static Data parse(JSONObject o, long today) throws JSONException {
        JSONObject st = o.optJSONObject("settings");
        if (st == null) throw new JSONException("בקובץ הגיבוי חסרות ההגדרות");
        int schema = o.optInt("schema", st.optInt("version", 1));
        Data d = new Data();
        d.monthStart = Math.max(1, Math.min(30, st.optInt("periodStartDay", 1)));
        d.gregorian = "gregorian".equals(st.optString("calendarKind"));
        d.name = st.optString("reporterName");
        d.trackingFrom = st.isNull("trackingFrom") ? 0 : key(st.optString("trackingFrom"), 0);
        JSONObject reminder = st.optJSONObject("reminder");
        boolean remind = reminder == null || reminder.optBoolean("enabled", true);
        JSONObject names = st.optJSONObject("sedarim");
        for (String id : IDS) {
            JSONObject s = names == null ? null : names.optJSONObject(id);
            if (s == null) continue;
            Data.Seder x = new Data.Seder(id, s.optString("label", "סדר"));
            x.remindStart = x.remindEnd = remind;
            d.seders.add(x);
        }
        if (d.seders.isEmpty()) throw new JSONException("בקובץ הגיבוי אין סדרים");

        JSONArray sch = st.optJSONArray("schedules");
        for (int i = 0; sch != null && i < sch.length(); i++) {
            JSONObject e = sch.optJSONObject(i);
            if (e == null) continue;
            Data.Rule r = new Data.Rule();
            r.from = key(e.optString("from"), 0);
            for (Data.Seder s : d.seders) {
                JSONObject q = e.optJSONObject(s.id);
                if (q == null) continue;
                int[] t = hours(q);
                if (t == null) continue;
                Data.Hours h = new Data.Hours(t[0], t[1]);
                h.days = days(e, s.id, st, schema);
                h.on = has(e.optJSONArray("sedarim"), s.id);
                h.gap = q.optInt("shortExitMinutes", 10);
                h.early = 0; // בתוסף כל דקה לפני הסוף נספרת
                h.late = grades(d, q.optJSONArray("grades"));
                JSONObject by = e.optJSONObject("byDay");
                for (int w = 0; by != null && w < 7; w++) {
                    JSONObject b = by.optJSONObject(String.valueOf(w));
                    int[] x = b == null ? null : hours(b.optJSONObject(s.id));
                    if (x != null) h.byDay.put(w, x);
                }
                r.s.put(s.id, h);
            }
            d.rules.add(r);
        }
        if (d.rules.isEmpty()) throw new JSONException("בקובץ הגיבוי אין שעות של סדרים");
        d.sortRules();
        d.rules.get(0).from = 0;

        periods(d, st.optJSONArray("periods"), false);
        if (schema < 6) periods(d, st.optJSONArray("noSeder"), true);

        JSONObject months = o.getJSONObject("months");
        for (Iterator<String> m = months.keys(); m.hasNext(); ) {
            JSONObject month = months.optJSONObject(m.next());
            if (month == null) continue;
            for (Iterator<String> k = month.keys(); k.hasNext(); ) {
                String day = k.next();
                JSONObject q = month.optJSONObject(day);
                long rd = key(day, 0);
                if (q == null || rd == 0) continue;
                for (Data.Seder s : d.seders) {
                    JSONObject x = q.optJSONObject(s.id);
                    if (x != null) d.put(rd, s.id, rec(x));
                }
            }
        }
        d.sortRules();
        return d;
    }

    private static Data.Rec rec(JSONObject x) {
        Data.Rec r = new Data.Rec();
        r.absent = x.optBoolean("absent") || x.optBoolean("cancelled");
        r.note = x.isNull("note") ? "" : x.optString("note");
        JSONArray ev = x.optJSONArray("events");
        for (int i = 0; ev != null && i < ev.length(); i++) {
            JSONObject e = ev.optJSONObject(i);
            int t = e == null ? -1 : time(e.optString("t"));
            // הגעה ויציאה מתחלפות תמיד; רישום פגום נעצר במקום שבו הוא תקין
            if (t < 0 || ("in".equals(e.optString("k")) != (r.ev.size() % 2 == 0))) break;
            r.ev.add(t);
            r.auto = e.optBoolean("auto");
        }
        return r;
    }

    private static void periods(Data d, JSONArray a, boolean off) {
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject q = a.optJSONObject(i);
            if (q == null) continue;
            Data.Period p = new Data.Period();
            p.name = q.optString("label");
            p.from = key(q.optString("from"), 0);
            p.to = key(q.optString("to"), 0);
            p.off = off || q.optBoolean("noSeder");
            JSONObject h = q.optJSONObject("hours");
            for (Data.Seder s : d.seders) {
                int[] t = h == null ? null : hours(h.optJSONObject(s.id));
                if (t != null) p.hours.put(s.id, t);
            }
            if (p.from > 0 && p.to >= p.from) d.periods.add(p);
        }
    }

    /** הימים שבהם הסדר מתקיים. עד סכמה 7 נקבעו ימי הלימוד בנפרד. */
    private static int days(JSONObject e, String id, JSONObject st, int schema) {
        JSONObject by = e.optJSONObject("byDay");
        JSONArray week = e.optJSONArray("weekDays");
        if (week == null) week = st.optJSONArray("weekDays");
        int mask = 0;
        for (int w = 0; w < 7; w++) {
            JSONObject b = by == null ? null : by.optJSONObject(String.valueOf(w));
            JSONArray list = b == null ? null : b.optJSONArray("sedarim");
            boolean on = list == null || has(list, id);
            if (schema < 7 && week != null) {
                boolean in = false;
                for (int i = 0; i < week.length(); i++) in |= week.optInt(i, -1) == w;
                on &= in;
            }
            if (on) mask |= 1 << w;
        }
        return mask;
    }

    /** הדרגה הראשונה היא זמן החסד. דרגות מעבר לשתיים מפעילות את "דרגות איחור". */
    private static int grades(Data d, JSONArray g) {
        if (g == null || g.length() == 0) return 10;
        if (g.length() >= 4 && !d.grades) {
            int a = g.optJSONObject(1).optInt("maxMinutes"), b = g.optJSONObject(2).optInt("maxMinutes");
            if (a > 0 && b > a) {
                d.grades = true;
                d.grade1 = a;
                d.grade2 = b;
            }
        }
        JSONObject first = g.optJSONObject(0);
        // דרגה יחידה ופתוחה: שום איחור לא נחשב
        return first == null ? 10 : first.isNull("maxMinutes") ? 600 : first.optInt("maxMinutes", 10);
    }

    private static boolean has(JSONArray a, String id) {
        if (a == null) return true;
        for (int i = 0; i < a.length(); i++) if (id.equals(a.optString(i))) return true;
        return false;
    }

    private static int[] hours(JSONObject q) {
        if (q == null) return null;
        int a = time(q.optString("start")), b = time(q.optString("end"));
        return a < 0 || b < 0 ? null : new int[]{a, b};
    }

    static int time(String s) {
        String[] p = s.split(":");
        try {
            int h = Integer.parseInt(p[0]), m = Integer.parseInt(p[1]);
            return h < 0 || h > 23 || m < 0 || m > 59 ? -1 : h * 60 + m;
        } catch (RuntimeException e) {
            return -1;
        }
    }

    /** yyyy-MM-dd ל-RD. */
    static long key(String s, long def) {
        String[] p = s.split("-");
        try {
            int y = Integer.parseInt(p[0]);
            return y < 1900 ? def : HebDate.fixedFromGregorian(y, Integer.parseInt(p[1]), Integer.parseInt(p[2]));
        } catch (RuntimeException e) {
            return def;
        }
    }
}
