package il.ozerishi.sedarim;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.*;

/** מה שהעוזר האישי מבקש. סדר א' 9:00-13:00, ב' 16:00-19:00, ג' 20:00-21:30. */
public class LinkTest {
    private static final long MON = HebDate.fixedFromGregorian(2026, 12, 7);
    private final Data d = Data.fresh(MON - 30);
    private JSONArray log = new JSONArray();
    /** היום שבו נרשמת הפעולה */
    private long now = MON;

    private static Data.Now at(int h, int m) {
        return new Data.Now(MON, h * 60 + m);
    }

    private Link.Did keep(Link.Did o) throws Exception {
        if (o.undo != null) log = Link.push(log, new JSONObject(o.undo.toString()), now);
        return o;
    }

    private Link.Did arrive(Data.Now n, String id, String time, int late, boolean ok) throws Exception {
        return keep(Link.arrive(d, n, n.rd, id, time, late, ok));
    }

    private Link.Did undo(Data.Now n, String id) throws Exception {
        Link.Did o = Link.undo(d, n, id, log);
        log = o.undo.getJSONArray("log");
        return o;
    }

    interface Act { void run() throws Exception; }

    private static Link.No no(String code, Act a) throws Exception {
        try {
            a.run();
        } catch (Link.No e) {
            assertEquals(e.getMessage(), code, e.code);
            assertTrue(e.getMessage().length() > 5);
            return e;
        }
        fail("לא סירב: " + code);
        return null;
    }

    @Test public void arriveNow() throws Exception {
        Link.Did o = arrive(at(16, 5), "b", null, -1, false);
        assertEquals("סדר ב'", o.name);
        assertEquals("16:05", o.time);
        assertEquals(0, o.late);
        assertEquals(5, o.after);
        assertFalse(o.already);
        assertEquals("[965]", d.rec(MON, "b").ev.toString());
    }

    @Test public void arriveDoesNotOverwrite() throws Exception {
        arrive(at(9, 6), "a", null, -1, false);
        Link.Did o = arrive(at(10, 0), "a", "09:30", -1, false);
        assertTrue(o.already);
        assertEquals("09:06", o.time);
        assertNull(o.undo);
        assertEquals("[546]", d.rec(MON, "a").ev.toString());
    }

    @Test public void arriveAtAnotherTimeAndExcused() throws Exception {
        Link.Did o = arrive(at(17, 0), "b", "16:40", -1, true);
        assertEquals(40, o.late);
        assertTrue(o.excused);
        assertTrue(d.rec(MON, "b").ok);
        // בזמן: אין מה לאשר
        o = arrive(at(20, 2), "c", null, -1, true);
        assertFalse(o.excused);
        assertFalse(d.rec(MON, "c").ok);
    }

    @Test public void excuseLater() throws Exception {
        arrive(at(9, 40), "a", null, -1, false);
        Link.Did o = arrive(at(11, 0), "a", null, -1, true);
        assertTrue(o.already && o.excused);
        assertEquals("09:40", o.time);
        assertEquals(40, o.late);
        assertEquals("excuse", undo(at(11, 1), null).what);
        assertFalse(d.rec(MON, "a").ok);
        assertEquals("arrive", undo(at(11, 1), null).what);
        assertNull(d.rec(MON, "a"));
    }

    @Test public void lateByMinutes() throws Exception {
        Link.Did o = arrive(at(20, 40), "c", null, 15, false);
        assertEquals("20:15", o.time);
        assertEquals(15, o.late);
        // גם אחרי שהסדר נגמר
        o = arrive(at(20, 41), "a", null, 15, false);
        assertEquals("09:15", o.time);
        no("future", () -> arrive(at(16, 5), "b", null, 15, false));
        assertNull(d.rec(MON, "b"));
    }

    @Test public void refusals() throws Exception {
        no("no_seder", () -> arrive(at(9, 0), null, null, -1, false));
        no("no_seder", () -> arrive(at(9, 0), "z", null, -1, false));
        no("too_early", () -> arrive(at(9, 0), "b", null, -1, false));
        no("ended", () -> arrive(at(14, 0), "a", null, -1, false));
        no("future", () -> arrive(at(9, 0), "a", "9:30", -1, false));
        no("bad_time", () -> arrive(at(9, 0), "a", "25:00", -1, false));
        no("bad_time", () -> arrive(at(9, 0), "a", "תשע", -1, false));
        no("not_today", () -> keep(Link.arrive(d, new Data.Now(MON + 4, 560), MON + 4, "a", null, -1, false)));
        d.edit(MON, "a").absent = true;
        no("absent", () -> arrive(at(9, 5), "a", null, -1, false));
        assertTrue(d.rec(MON, "a").absent);
        assertEquals(0, log.length());
    }

    @Test public void arriveClosesTheOpenSeder() throws Exception {
        d.change(0, r -> r.s.get("b").start = 780);
        arrive(at(9, 0), "a", null, -1, false);
        Link.Did o = arrive(at(13, 0), "b", null, -1, false);
        assertEquals("סדר א'", o.closed);
        assertEquals("[540, 780]", d.rec(MON, "a").ev.toString());
        undo(at(13, 1), "b");
        assertEquals("[540]", d.rec(MON, "a").ev.toString());
        assertNull(d.rec(MON, "b"));
    }

    @Test public void leave() throws Exception {
        no("no_arrival", () -> Link.leave(d, at(12, 0), MON, "a", null));
        no("none_open", () -> Link.leave(d, at(12, 0), MON, null, null));
        arrive(at(9, 0), "a", null, -1, false);
        no("before_arrival", () -> Link.leave(d, at(12, 0), MON, "a", "8:50"));
        Link.Did o = keep(Link.leave(d, at(12, 50), MON, null, "12:45"));
        assertEquals("12:45", o.time);
        assertEquals("[540, 765]", d.rec(MON, "a").ev.toString());
        assertTrue(Link.leave(d, at(12, 55), MON, "a", null).already);
        assertEquals("leave", undo(at(12, 56), null).what);
        assertEquals("[540]", d.rec(MON, "a").ev.toString());
    }

    @Test public void leaveFixesTheAutomaticEnd() throws Exception {
        arrive(at(9, 0), "a", null, -1, false);
        assertTrue(d.autoClose(MON, 15 * 60));
        assertTrue(Link.leave(d, at(15, 1), MON, "a", null).already);
        keep(Link.leave(d, at(15, 1), MON, "a", "12:30"));
        assertEquals("[540, 750]", d.rec(MON, "a").ev.toString());
        assertFalse(d.rec(MON, "a").auto);
        undo(at(15, 2), null);
        assertEquals("[540, 780]", d.rec(MON, "a").ev.toString());
        assertTrue(d.rec(MON, "a").auto);
    }

    @Test public void back() throws Exception {
        no("no_arrival", () -> Link.back(d, at(17, 0), MON, "b", null));
        arrive(at(16, 0), "b", null, -1, false);
        assertEquals("סדר ב'", no("no_leave", () -> Link.back(d, at(17, 0), MON, "b", null)).name);
        keep(Link.leave(d, at(17, 0), MON, "b", null));
        no("before_exit", () -> Link.back(d, at(17, 30), MON, "b", "16:50"));
        Link.Did o = keep(Link.back(d, at(17, 30), MON, "b", null));
        assertEquals("17:30", o.time);
        assertEquals("[960, 1020, 1050]", d.rec(MON, "b").ev.toString());
        assertTrue(Link.back(d, at(17, 31), MON, "b", null).already);
        assertEquals("back", undo(at(17, 32), "b").what);
        no("ended", () -> Link.back(d, at(19, 5), MON, "b", null));
        d.rec(MON, "b").ev.clear();
        d.rec(MON, "b").ev.add(960);
        d.autoClose(MON, 1210);
        no("no_leave", () -> Link.back(d, at(20, 15), MON, "b", null));
    }

    @Test public void undoOnlyWhatTheAssistantWroteToday() throws Exception {
        no("nothing", () -> undo(at(9, 0), null));
        arrive(at(9, 0), "a", null, -1, false);
        no("nothing", () -> undo(at(9, 1), "b"));
        d.rec(MON, "a").ev.set(0, 541);
        no("changed", () -> undo(at(9, 1), null));
        d.rec(MON, "a").ev.set(0, 540);
        no("nothing", () -> Link.undo(d, new Data.Now(MON + 1, 600), null, log));
        undo(at(9, 1), null);
        assertEquals(0, log.length());
    }

    @Test public void absent() throws Exception {
        Link.Did o = keep(Link.absent(d, at(12, 0), MON, "b"));
        assertEquals("", o.time);
        assertFalse(o.already);
        assertTrue(d.rec(MON, "b").absent);
        assertTrue(Link.absent(d, at(12, 1), MON, "b").already);
        o = undo(at(12, 2), null);
        assertEquals("absent", o.what);
        assertEquals("", o.time);
        assertNull(d.rec(MON, "b"));
        // הגעה רשומה לא נדרסת, ויום בלי הסדר לא נרשם
        arrive(at(9, 6), "a", null, -1, false);
        assertTrue(no("has_arrival", () -> Link.absent(d, at(12, 0), MON, "a")).getMessage().contains("9:06"));
        assertEquals("[546]", d.rec(MON, "a").ev.toString());
        no("not_today", () -> Link.absent(d, at(12, 0), MON - 2, "a"));
        no("no_seder", () -> Link.absent(d, at(12, 0), MON, null));
        // הערה שכבר נכתבה נשארת
        d.edit(MON, "c").note = "הערה";
        Link.absent(d, at(12, 0), MON, "c");
        assertEquals("הערה", d.rec(MON, "c").note);
    }

    @Test public void yesterday() throws Exception {
        final long y = Link.day(at(8, 0), "2026-12-06");
        assertEquals(MON - 1, y);
        assertEquals(MON, Link.day(at(8, 0), null));
        assertEquals(MON, Link.day(at(8, 0), "2026-12-07"));
        no("future", () -> Link.day(at(8, 0), "2026-12-08"));
        for (String x : new String[]{"אתמול", "2026-13-01", "2026-12-00", "06/12/2026"}) no("bad_date", () -> Link.day(at(8, 0), x));

        // "לא הייתי אתמול סדר ג'", בבוקר שאחרי
        keep(Link.absent(d, at(8, 0), y, "c"));
        assertTrue(d.rec(y, "c").absent);
        assertNull(d.rec(MON, "c"));
        assertTrue(no("absent", () -> Link.arrive(d, at(8, 0), y, "c", "20:10", -1, false)).getMessage().contains("אתמול"));

        // הגעה בלי שעה לא מנוחשת; עם שעה הסדר נסגר בסוף שלו, ושעת יציאה מתקנת
        no("need_time", () -> Link.arrive(d, at(8, 0), y, "a", null, -1, false));
        assertNull(d.rec(y, "a"));
        Link.Did o = keep(Link.arrive(d, at(8, 0), y, "a", "09:20", -1, false));
        assertEquals(20, o.late);
        assertEquals("[560, 780]", d.rec(y, "a").ev.toString());
        assertTrue(d.rec(y, "a").auto);
        assertFalse(d.autoClose(MON, 480));
        o = keep(Link.leave(d, at(8, 1), y, "a", "12:30"));
        assertFalse(o.already);
        assertEquals("[560, 750]", d.rec(y, "a").ev.toString());
        keep(Link.back(d, at(8, 2), y, "a", "12:40"));
        assertEquals("[560, 750, 760, 780]", d.rec(y, "a").ev.toString());
        no("no_seder", () -> Link.leave(d, at(8, 0), y, null, "12:00"));
        assertTrue(no("no_arrival", () -> Link.leave(d, at(8, 0), y, "b", "18:00")).getMessage().contains("אתמול"));
        o = keep(Link.arrive(d, at(8, 0), y, "b", null, 15, true));
        assertEquals("16:15", o.time);
        assertTrue(o.excused);

        JSONArray t = Link.today(d, at(8, 0), y);
        assertEquals("09:20", t.getJSONObject(0).getString("arrive"));
        assertTrue(t.getJSONObject(2).getBoolean("absent"));
        assertFalse(Link.seders(d, MON - 2).getJSONObject(0).getBoolean("today"));

        // הביטול לפי היום שבו אמרו, ומחזיר גם יום שעבר
        String[] what = {"arrive", "back", "leave", "arrive", "absent"};
        for (String x : what) assertEquals(x, undo(at(8, 5), null).what);
        assertNull(d.rec(y, "a"));
        assertNull(d.rec(y, "b"));
        assertNull(d.rec(y, "c"));
        no("nothing", () -> undo(at(8, 6), null));
    }

    @Test public void undoLogFromAnOlderVersion() throws Exception {
        // רשימה שנשמרה ב-1.1, בלי "on"
        Link.Did o = Link.arrive(d, at(9, 0), MON, "a", null, -1, false);
        log.put(new JSONObject(o.undo.toString()));
        assertEquals("arrive", undo(at(9, 1), null).what);
        assertNull(d.rec(MON, "a"));
    }

    @Test public void questions() throws Exception {
        d.edit(MON - 1, "a").ev.add(540);
        d.edit(MON - 1, "a").ev.add(780);
        arrive(at(9, 0), "a", null, -1, false);
        keep(Link.leave(d, at(10, 0), MON, "a", null));
        keep(Link.back(d, at(10, 30), MON, "a", null));
        JSONArray t = Link.today(d, at(11, 0), MON);
        assertEquals(3, t.length());
        assertEquals("09:00", t.getJSONObject(0).getString("arrive"));
        assertEquals("", t.getJSONObject(0).getString("leave"));
        JSONArray s = Link.study(d, at(11, 0), "today", null);
        assertEquals(1, s.length());
        assertEquals(90, s.getJSONObject(0).getInt("minutes"));
        assertTrue(s.getJSONObject(0).getBoolean("open"));
        assertEquals(240, Link.study(d, at(11, 0), "yesterday", "a").getJSONObject(0).getInt("minutes"));
        assertEquals(330, Link.study(d, at(11, 0), "week", "a").getJSONObject(0).getInt("minutes"));
        no("bad_period", () -> Link.study(d, at(11, 0), "year", null));
        JSONArray l = Link.seders(d, MON);
        assertEquals("16:00", l.getJSONObject(1).getString("start"));
        assertEquals("היום נרשמו 1 מתוך 3 סדרים", Link.summary(d, at(11, 0)));
    }

    @Test public void pay() throws Exception {
        assertEquals(0, Link.pay(d, at(11, 0), null, null).length());
        String[] names = {"כולל אור יצחק", "כולל ערב"};
        for (int i = 0; i < 2; i++) {
            Pay.Kollel k = new Pay.Kollel("k" + i, names[i]);
            Pay p = new Pay();
            p.base = 100050 * (i + 1);
            k.seders.add("a");
            k.set(p, 0);
            d.kollels.add(k);
        }
        JSONArray a = Link.pay(d, at(11, 0), "month", null);
        assertEquals(2, a.length());
        assertEquals(1000.5, a.getJSONObject(0).getDouble("amount"), 0);
        for (String q : new String[]{"אור יצחק", "בכולל אור יצחק", "יצחק", "אור יצחקי"}) {
            a = Link.pay(d, at(11, 0), null, q);
            assertEquals(q, 1, a.length());
            assertEquals("כולל אור יצחק", a.getJSONObject(0).getString("kollel"));
        }
        assertEquals("סכום חודשי: 1,000.50 ש\"ח", a.getJSONObject(0).getJSONArray("lines").getString(0));
        assertEquals(2, no("no_kollel", () -> Link.pay(d, at(11, 0), null, "חזון")).json.length());
        assertEquals(2, Link.pay(d, at(11, 0), "last_month", "בכולל").length());
    }
}
