package il.ozerishi.sedarim;

import android.content.Context;
import android.os.SystemClock;

/** "הגעתי" ו"יצאתי": אותו רישום מהמסך, מהמקשים ומהתזכורת. */
final class Punch {
    private Punch() { }

    /** שאלה לפני רישום חריג, או null כשאין מה לשאול. */
    static String question(Data d, String id, Data.Now now) {
        Data.Seder s = d.seder(id);
        Calc.Def f = d.def(id, now.rd);
        Data.Rec r = d.rec(now.rd, id);
        if (f == null || (r != null && Calc.isOpen(r.ev))) return null;
        if (!d.runs(id, now.rd)) return "היום " + s.name + " לא מתקיים. לרשום הגעה בכל זאת?";
        if (!f.flex && (now.min >= f.end || now.min < f.start - 60)) {
            return "עכשיו " + Calc.hm(now.min) + ", ו" + s.name + " הוא " + Calc.range(f.start, f.end) + ". לרשום הגעה בכל זאת?";
        }
        if (r != null && r.absent) return s.name + " מסומן כחיסור. לרשום הגעה במקום?";
        return null;
    }

    /** רושם ומחזיר משפט למשתמש, או null אם זו לחיצה כפולה. */
    static String go(Context c, String id) {
        Data.Now now = Store.now(c);
        Data d = Store.get(c);
        Store.Last l = Store.last;
        long t = SystemClock.elapsedRealtime();
        if (l != null && l.id.equals(id) && t - l.at < 2500) return null;
        Data.Rec r = d.rec(now.rd, id);
        if (r != null && !r.ev.isEmpty() && now.min < r.ev.get(r.ev.size() - 1)) {
            return "כבר רשומה שעה מאוחרת יותר, " + Calc.hm(r.ev.get(r.ev.size() - 1)) + ". אפשר לתקן בעריכה.";
        }
        String closed = "";
        String other = null;
        if (r == null || !Calc.isOpen(r.ev)) {
            // סדר אחר שנשאר פתוח נסגר עכשיו: אי אפשר להיות בשני סדרים
            for (Data.Seder s : d.seders) {
                Data.Rec o = d.rec(now.rd, s.id);
                if (s.id.equals(id) || o == null || !Calc.isOpen(o.ev)) continue;
                o.ev.add(Math.max(o.ev.get(o.ev.size() - 1), now.min));
                closed = " " + s.name + " נסגר.";
                other = s.id;
            }
        }
        boolean in = d.punch(id, now);
        l = new Store.Last();
        l.rd = now.rd;
        l.id = id;
        l.min = now.min;
        l.in = in;
        l.other = other;
        l.at = t;
        Store.last = l;
        Store.save(c);
        Reminders.clear(c);
        return said(d.flex(id, now.rd), in) + ", " + d.seder(id).name + ", " + Calc.hm(now.min) + "." + closed;
    }

    /** בסדר גמיש אין לאן להגיע: לומדים איפה שרוצים, ולכן "התחלתי" ו"סיימתי". */
    static String said(boolean flex, boolean in) {
        return flex ? in ? "נרשמה התחלה" : "נרשם סיום" : in ? "נרשמה הגעה" : "נרשמה יציאה";
    }

    static void undo(Context c) {
        Store.Last l = Store.last;
        Store.last = null;
        if (l == null || !Store.get(c).undo(l.rd, l.id, l.min)) return;
        if (l.other != null) Store.get(c).undo(l.rd, l.other, l.min);
        Store.save(c);
    }
}
