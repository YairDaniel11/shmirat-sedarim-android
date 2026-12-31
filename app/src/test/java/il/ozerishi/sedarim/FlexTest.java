package il.ozerishi.sedarim;

import static org.junit.Assert.*;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** סדר גמיש: בלי שעות, עם יעד ליום או לשבוע או בלי יעד. */
public class FlexTest {
    // יום ראשון, 6.12.2026. אין חגים בשבועות האלה
    private static final long SUN = HebDate.fixedFromGregorian(2026, 12, 6), FRI = SUN + 5, SAT = SUN + 6;
    private final Data d = Data.fresh(SUN - 14);

    private void flex(int goal, boolean weekly, int days) {
        d.change(0, r -> {
            Data.Hours h = r.s.get("c");
            h.flex = true;
            h.goal = goal;
            h.weekly = weekly;
            h.days = days;
        });
    }

    private static Data.Now at(long rd, int h, int m) {
        return new Data.Now(rd, h * 60 + m);
    }

    private void rec(long rd, int extra, int... ev) {
        Data.Rec r = d.edit(rd, "c");
        for (int e : ev) r.ev.add(e);
        r.extra += extra;
    }

    @Test public void anyHourCountsAndNothingIsLate() {
        flex(0, false, 0x1F);
        rec(SUN, 0, 7 * 60, 8 * 60, 23 * 60, 24 * 60 + 30);
        Data.Now n = at(SUN + 1, 9, 0);
        Calc.Eval v = d.eval(SUN, "c", n);
        assertEquals(150, v.study);
        assertTrue(Data.flawless(v));
        assertEquals("", Report.flaws(d, v));
        Data.Sum s = d.sum("c", SUN, SUN, n);
        assertEquals(1, s.full);
        assertEquals(150, s.study);
        assertEquals(0, s.lateCount + s.earlyCount + s.outCount + s.noOverlap + s.lackCount);
        assertEquals("7:00–8:00, 23:00–0:30, סך הכול 2:30 שעות", Report.line(d, SUN, "c", n).replace("\u200E", ""));
    }

    @Test public void durationWithoutHours() {
        flex(90, false, 0x1F);
        d.add(SUN, "c", 40);
        d.add(SUN, "c", 45);
        Data.Now n = at(SUN + 1, 9, 0);
        assertEquals(85, d.eval(SUN, "c", n).study);
        assertEquals(0, d.eval(SUN, "c", n).lack); // בתוך 5 הדקות
        d.change(0, r -> r.s.get("c").early = 0);
        assertEquals(5, d.eval(SUN, "c", n).lack);
        assertEquals("1:25 שעות, 5 דקות פחות מהיעד", Report.line(d, SUN, "c", n));
        assertEquals(1, d.sum("c", SUN, SUN, n).lackCount);
        assertEquals(5, d.sum("c", SUN, SUN, n).lack);
    }

    @Test public void goalIsJudgedOnlyAfterTheDay() {
        flex(90, false, 0x1F);
        rec(SUN, 0, 600, 630);
        assertEquals(0, d.eval(SUN, "c", at(SUN, 12, 0)).lack);
        assertEquals(60, d.left("c", at(SUN, 12, 0)));
        assertEquals(60, d.eval(SUN, "c", at(SUN + 1, 0, 0)).lack);
    }

    @Test public void statuses() {
        flex(90, false, 0x7F);
        assertEquals(Data.Status.FUTURE, d.status(SUN, "c", at(SUN, 23, 59)));
        assertEquals(Data.Status.MISSING, d.status(SUN, "c", at(SUN + 1, 0, 0)));
        // שבת נרשמת אחריה, ולכן היא חסרה כשלא נרשמה; וערב שבת אחרי 15:30 לא רלוונטי
        assertTrue(d.runs("c", FRI));
        assertTrue(d.runs("c", SAT));
        assertEquals(Data.Status.MISSING, d.status(SAT, "c", at(SAT + 1, 9, 0)));
        d.add(SAT, "c", 90);
        assertEquals(Data.Status.RECORDED, d.status(SAT, "c", at(SAT, 20, 0)));
        d.punch("c", at(SUN, 20, 0));
        assertEquals(Data.Status.ACTIVE, d.status(SUN, "c", at(SUN, 20, 30)));
        assertEquals(30, d.eval(SUN, "c", at(SUN, 20, 30)).study);
        // חג: אין סדר
        long pesach = HebDate.rdOf(5787, HebDate.nisan(5787), 15);
        assertFalse(d.runs("c", pesach));
    }

    @Test public void forgottenEndIsNotCountedEitherWay() {
        flex(90, false, 0x1F);
        d.punch("c", at(SUN, 22, 0));
        assertFalse(d.autoClose(SUN + 1, 4 * 60 + 59));
        // עד אז הלילה עוד שייך לאתמול
        assertEquals(SUN, d.logical(SUN + 1, 60).rd);
        assertTrue(d.autoClose(SUN + 1, 5 * 60));
        assertEquals(SUN + 1, d.logical(SUN + 1, 5 * 60).rd);
        Data.Now n = at(SUN + 1, 9, 0);
        assertEquals(Data.Status.MISSING, d.status(SUN, "c", n));
        assertEquals("מ-22:00, הסיום לא נרשם", Report.line(d, SUN, "c", n));
        Data.Sum s = d.sum("c", SUN, SUN, n);
        assertEquals(1, s.missing);
        assertEquals(0, s.lackCount);
        // בוקר: אחרי 8 שעות
        d.punch("c", at(SUN + 1, 9, 0));
        assertFalse(d.autoClose(SUN + 1, 16 * 60 + 59));
        assertTrue(d.autoClose(SUN + 1, 17 * 60));
    }

    @Test public void fixedSedersAreNotCutByAFlexibleOne() {
        flex(0, false, 0x1F);
        assertEquals(1140 + 60, d.closeAt("b", SUN));
    }

    @Test public void weekOfFridayAndShabbat() {
        flex(180, true, 0x60);
        Data.Now sun = at(SAT + 1, 9, 0);
        // כלום בכל השבוע: רישום חסר אחד, ביום האחרון
        assertEquals(Data.Status.UNTRACKED, d.status(FRI, "c", sun));
        assertEquals(Data.Status.MISSING, d.status(SAT, "c", sun));
        assertEquals(0, d.weekLack("c", SAT, sun));
        d.add(FRI, "c", 60);
        assertEquals(Data.Status.UNTRACKED, d.status(SAT, "c", sun));
        assertEquals(120, d.weekLack("c", SAT, sun));
        assertEquals(0, d.weekLack("c", SAT, at(SAT, 22, 0)));
        assertEquals(0, d.weekLack("c", FRI, sun));
        d.add(SAT, "c", 100);
        assertEquals(20, d.weekLack("c", SAT, sun));
        assertEquals("1:40 שעות. בשבוע הזה 2:40 מתוך 3:00", Report.line(d, SAT, "c", sun));
        Data.Sum s = d.sum("c", SUN, SAT, sun);
        assertEquals(160, s.study);
        assertEquals(2, s.recorded);
        assertEquals(1, s.lackCount);
        assertEquals(20, s.lack);
        d.add(SAT, "c", 20);
        assertEquals(0, d.weekLack("c", SAT, sun));
    }

    @Test public void weekGoalShrinksWithDaysOffAndAbsence() {
        flex(600, true, 0x1F);
        Data.Period p = new Data.Period();
        p.from = p.to = SUN + 4;
        d.periods.add(p);
        Data.Week w = d.week("c", SUN, at(SUN, 9, 0));
        assertEquals(480, w.goal);
        assertEquals(SUN + 3, w.last);
        d.edit(SUN, "c").absent = true;
        assertEquals(360, d.week("c", SUN, at(SUN, 9, 0)).goal);
        d.add(SUN + 1, "c", 100);
        assertEquals(260, d.left("c", at(SUN + 1, 12, 0)));
    }

    @Test public void backupKeepsItAndOldFilesStayOld() throws Exception {
        assertEquals(1, d.toJson().getInt("version"));
        flex(180, true, 0x60);
        d.seder("c").remindAt = 1200;
        d.add(FRI, "c", 75);
        JSONObject o = new JSONObject(d.toJson().toString());
        assertEquals(2, o.getInt("version"));
        Data x = Data.fromJson(o);
        Calc.Def f = x.def("c", FRI);
        assertTrue(f.flex && f.weekly);
        assertEquals(180, f.goal);
        assertEquals(1200, x.seder("c").remindAt);
        assertEquals(75, x.rec(FRI, "c").extra);
        assertTrue(Data.same(d.rec(FRI, "c"), x.rec(FRI, "c")));
        assertFalse(x.flex("a", FRI));
        // השעות הקודמות נשמרות, למי שחוזר לסדר רגיל
        assertEquals(1200, x.rule(FRI).s.get("c").start);
        assertEquals(o.toString(), new JSONObject(x.toJson().toString()).toString());
    }

    @Test public void changeFromTodayKeepsOldDaysFixed() {
        rec(SUN, 0, 1230, 1290);
        d.change(SUN + 1, r -> r.s.get("c").flex = true);
        Data.Now n = at(SUN + 2, 9, 0);
        assertEquals(30, d.eval(SUN, "c", n).late);
        rec(SUN + 1, 0, 1230, 1290);
        assertEquals(0, d.eval(SUN + 1, "c", n).late);
    }

    // ---------- תזכורות ----------

    private List<Due> due(long rd) {
        List<Due> l = new ArrayList<>();
        for (Due x : Due.list(d, new HashMap<>(), rd, 0)) if (x.id.equals("c")) l.add(x);
        return l;
    }

    private Due only(long today, long rd) {
        Due f = null;
        for (Due x : due(today)) if (x.rd == rd) {
            assertNull(f);
            f = x;
        }
        return f;
    }

    @Test public void remindsAtTheChosenHourUntilRecorded() {
        flex(0, false, 0x1F);
        assertEquals(Due.time(SUN, 21 * 60 + 30), only(SUN, SUN).at);
        d.add(SUN, "c", 10);
        assertNull(only(SUN, SUN));
        d.seder("c").remindStart = false;
        assertNull(only(SUN + 1, SUN + 1));
    }

    @Test public void changedOnTheSameDayStillReminds() {
        Map<String, Long> st = new HashMap<>();
        st.put(Due.key(SUN, "c", false), -1L); // התזכורת של 20:00 כבר הוצגה, ואז הסדר הפך לגמיש
        flex(0, false, 0x1F);
        Due f = null;
        for (Due x : Due.list(d, st, SUN, 0)) if (x.id.equals("c") && x.rd == SUN) f = x;
        assertNotNull(f);
        st.put(f.key(), -1L);
        for (Due x : Due.list(d, st, SUN, 0)) assertFalse(x.id.equals("c") && x.rd == SUN);
    }

    @Test public void shabbatIsRemindedOnSunday() {
        flex(0, false, 0x60);
        assertEquals(Due.time(SAT + 1, 21 * 60 + 30), only(SAT + 1, SAT).at);
        assertEquals(Due.time(SAT + 1, 21 * 60 + 30), only(SAT + 1, FRI).at);
        d.seder("c").remindAt = 12 * 60;
        assertEquals(Due.time(FRI, 12 * 60), only(FRI, FRI).at);
        // לשבועיים קדימה, אף תזכורת לא בשבת ולא בערבה
        d.seder("c").remindAt = 20 * 60;
        for (long t = SUN; t < SUN + 400; t++) for (Due x : due(t)) {
            java.util.Calendar k = java.util.Calendar.getInstance();
            k.setTimeInMillis(x.at);
            assertFalse(Due.quiet(HebDate.rdOf(k), 20 * 60));
        }
    }

    @Test public void weeklyRemindsOnlyAtTheEndOfTheWeek() {
        flex(300, true, 0x1F);
        d.add(SUN, "c", 200);
        assertNull(only(SUN + 1, SUN + 1));
        assertEquals(Due.time(SUN + 4, 21 * 60 + 30), only(SUN + 4, SUN + 4).at);
        d.add(SUN + 1, "c", 100);
        assertNull(only(SUN + 4, SUN + 4));
    }

    @Test public void endReminderAtTheGoalAndForEverySession() {
        flex(90, false, 0x1F);
        rec(SUN, 30, 600);
        Due x = only(SUN, SUN);
        assertTrue(x.end);
        assertEquals(Due.time(SUN, 660), x.at);
        Map<String, Long> st = new HashMap<>();
        st.put(x.key(), -1L);
        for (Due y : Due.list(d, st, SUN, 0)) assertFalse(y.id.equals("c") && y.rd == SUN);
        rec(SUN, 0, 670, 1200); // סיום, והתחלה חדשה אחרי שהיעד הושלם
        boolean again = false;
        for (Due y : Due.list(d, st, SUN, 0)) if (y.id.equals("c") && y.rd == SUN) {
            again = true;
            assertEquals(Due.time(SUN, 1200 + 120), y.at);
        }
        assertTrue(again);
    }

    // ---------- צפי תשלום ----------

    private Pay.Forecast pay(Pay p, long rd) {
        d.gregorian = true;
        d.trackingFrom = SUN;
        d.kollels.clear();
        Pay.Kollel k = new Pay.Kollel("k", "הכולל");
        k.seders.add("c");
        k.set(p, 0);
        d.kollels.add(k);
        return Pay.forecast(d, k, Span.of(d, rd), new Data.Now(rd, 600));
    }

    private static Pay.Line line(Pay.Forecast f, String n) {
        for (Pay.Line l : f.lines) if (l.name.equals(n)) return l;
        return null;
    }

    @Test public void forecastChargesWhatIsMissingFromTheGoal() {
        flex(90, false, 0x1F);
        Pay p = new Pay();
        p.base = 100000;
        p.late = 6000;
        p.unit = Pay.HOUR;
        p.absent = 2000;
        p.absentHours = true;
        p.onTime = 1000;
        d.add(SUN, "c", 60);
        d.add(SUN + 1, "c", 90);
        d.edit(SUN + 2, "c").absent = true;
        Pay.Forecast f = pay(p, SUN + 3);
        assertEquals(-3000, line(f, "פחות מהיעד").sum);
        assertEquals(-3000, line(f, "חיסורים").sum);
        assertEquals(0, line(f, "הגעה בזמן").sum);
        p.exits = false;
        assertNull(line(pay(p, SUN + 3), "פחות מהיעד"));
        p.keep = 500;
        p.keepEach = true;
        // אחד מלא, ועוד כל ימי הלימוד שנשארו עד סוף דצמבר
        int left = 0;
        for (long x = SUN + 3; x <= HebDate.fixedFromGregorian(2026, 12, 31); x++) if (d.runs("c", x)) left++;
        f = pay(p, SUN + 3);
        assertEquals(left, f.future);
        assertEquals(500 * (1 + left), line(f, "שמירת סדרים").sum);
    }

    @Test public void forecastOfAWeeklyGoalCountsWeeks() {
        flex(180, true, 0x60);
        Pay p = new Pay();
        p.late = 100;
        p.keep = 500;
        p.keepEach = true;
        d.add(FRI, "c", 100);
        d.add(SAT, "c", 80);
        d.add(FRI + 7, "c", 150);
        Pay.Forecast f = pay(p, SUN + 14); // 20.12
        assertEquals(-3000, line(f, "פחות מהיעד").sum);
        assertEquals("פעם אחת, 30 דקות", line(f, "פחות מהיעד").detail);
        // נשאר בדצמבר שבוע אחד שמסתיים בשבת 26.12
        assertEquals(1, f.future);
        assertEquals(1000, line(f, "שמירת סדרים").sum);
    }

    // ---------- דוחות והעוזר ----------

    @Test public void messageAndSheet() {
        flex(180, true, 0x60);
        d.gregorian = true;
        d.trackingFrom = SUN;
        d.add(FRI, "c", 60);
        d.add(SAT, "c", 90);
        Data.Now n = at(SAT + 1, 9, 0);
        String m = Report.message(d, Span.of(d, SUN), n);
        assertTrue(m, m.contains("סדר ג': 2:30 שעות, ב-2 ימים"));
        assertTrue(m, m.contains("פחות מהיעד: פעם אחת, 0:30"));
        String s = Report.sheets(d, Span.of(d, SUN), n).toString();
        assertTrue(s, s.contains("1:30 שעות, בשבוע הזה 30 דקות פחות מהיעד, 1:30"));
        assertTrue(s, s.contains("[פחות מהיעד, "));
    }

    private static void no(String code, LinkTest.Act a) throws Exception {
        try {
            a.run();
        } catch (Link.No e) {
            assertEquals(code, e.code);
            return;
        }
        fail(code);
    }

    @Test public void assistant() throws Exception {
        flex(90, false, 0x7F);
        Data.Now n = at(SUN, 22, 0);
        JSONArray l = Link.seders(d, SUN);
        assertEquals("c", l.getJSONObject(2).getString("id"));
        assertEquals("", l.getJSONObject(2).getString("start"));
        assertTrue(l.getJSONObject(2).getBoolean("flexible"));
        assertEquals("20:00", Link.arrive(d, n, SUN, "c", "20:00", -1, false).time);
        assertTrue(Link.arrive(d, n, SUN, "c", null, -1, false).already);
        Link.leave(d, n, SUN, "c", "20:30");
        assertFalse(Link.arrive(d, n, SUN, "c", "21:00", -1, false).already);
        Link.leave(d, n, SUN, null, "21:15");
        no("before_exit", () -> Link.arrive(d, n, SUN, "c", "21:00", -1, false));
        no("flexible", () -> Link.arrive(d, n, SUN, "c", null, 10, false));
        Link.Did o = Link.add(d, n, SUN, "c", 20);
        assertEquals(65, d.eval(SUN, "c", n).study);
        assertEquals(65, Link.today(d, n, SUN).getJSONObject(2).getInt("minutes"));
        JSONArray log = Link.push(new JSONArray(), new JSONObject(o.undo.toString()), SUN);
        assertEquals("add", Link.undo(d, n, "c", log).what);
        assertEquals(45, d.eval(SUN, "c", n).study);
        no("not_flexible", () -> Link.add(d, n, SUN, "a", 20));
        no("bad_time", () -> Link.add(d, n, SUN, "c", -1));
        // אתמול: בלי שעת סיום הזמן מחכה לה
        long y = SUN - 3;
        Link.arrive(d, n, y, "c", "21:00", -1, false);
        assertEquals(Data.Status.MISSING, d.status(y, "c", n));
        Link.leave(d, n, y, "c", "22:10");
        assertEquals(70, d.eval(y, "c", n).study);
        Link.add(d, n, SUN - 1, "c", 60);
        no("has_arrival", () -> Link.absent(d, n, SUN - 1, "c"));
        no("has_arrival", () -> Link.absent(d, n, y, "c"));
    }

    @Test public void sumOfAMonthIsConsistent() {
        flex(120, false, 0x7F);
        Data.Now n = at(SUN + 20, 9, 0);
        for (int i = 0; i < 20; i++) if (i % 4 != 0) d.add(SUN + i, "c", 60 + 30 * (i % 3));
        Data.Sum s = d.sum("c", SUN, SUN + 19, n);
        assertEquals(s.days, s.recorded + s.missing + s.absent);
        assertEquals(s.recorded, s.full + s.lackCount);
    }

    @Test public void deleteWithItsRecords() throws Exception {
        flex(180, true, 0x7F);
        rec(SUN, 40);
        rec(SAT, 0, 600, 660);
        Data.Rec a = d.edit(SUN, "a");
        a.ev.add(540);
        a.ev.add(780);
        Data.Period p = new Data.Period();
        p.hours.put("c", new int[]{600, 700});
        d.periods.add(p);
        Pay.Kollel k = new Pay.Kollel("k", "כולל");
        k.seders.add("a");
        k.seders.add("c");
        d.kollels.add(k);
        assertEquals(2, d.records("c"));
        d.removeSeder("c");
        assertNull(d.seder("c"));
        assertEquals(0, d.records("c"));
        assertEquals(1, d.records("a"));
        assertFalse(d.days.containsKey(SAT));
        assertTrue(p.hours.isEmpty());
        assertEquals(1, k.seders.size());
        Data.Now n = at(SUN + 8, 9, 0);
        for (long x = SUN - 1; x <= SUN + 8; x++) for (Data.Seder q : d.on(x)) assertNotEquals("c", q.id);
        Data e = Data.fromJson(new JSONObject(d.toJson().toString()));
        assertEquals(2, e.seders.size());
        assertEquals(1, e.records("a"));
        // סדר חדש מקבל את המזהה שהתפנה, ומתחיל נקי
        assertEquals("c", e.freeId());
        e.seders.add(new Data.Seder("c", "חדש"));
        e.change(SUN + 8, r -> r.s.put("c", new Data.Hours(360, 420)));
        assertEquals(0, e.sum("c", SUN - 14, SUN + 7, n).days);
    }
}
