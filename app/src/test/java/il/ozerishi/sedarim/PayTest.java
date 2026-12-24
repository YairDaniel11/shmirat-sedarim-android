package il.ozerishi.sedarim;

import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.*;

/** צפי התשלום ואיחור מאושר. */
public class PayTest {
    // יום ראשון, 6.12.2026. החודש לועזי, כדי שהתאריכים יהיו פשוטים
    private static final long SUN = HebDate.fixedFromGregorian(2026, 12, 6);
    private final Data d = Data.fresh(HebDate.fixedFromGregorian(2026, 12, 1));
    private final Pay.Kollel k = new Pay.Kollel("k1", "הכולל");
    private final Pay p = new Pay();

    public PayTest() {
        d.gregorian = true;
        d.trackingFrom = SUN;
        d.kollels.add(k);
        k.seders.add("a");
    }

    private void rec(long rd, String id, int... ev) {
        for (int e : ev) d.edit(rd, id).ev.add(e);
    }

    private Pay.Forecast run(long rd) {
        k.set(p, 0);
        return Pay.forecast(d, k, Span.of(d, rd), new Data.Now(rd, 1300));
    }

    private static int line(Pay.Forecast f, String n) {
        for (Pay.Line l : f.lines) if (l.name.equals(n)) return l.sum;
        return Integer.MIN_VALUE;
    }

    @Test public void nothingSetMeansNoForecast() {
        assertNull(run(SUN));
    }

    @Test public void onlyWhatWasSwitchedOnIsShown() {
        rec(SUN, "a", 580, 780);
        p.base = 100000;
        Pay.Forecast f = run(SUN);
        assertEquals(1, f.lines.size());
        assertEquals(100000, f.total);
    }

    @Test public void lateByMinuteHourAndEach() {
        rec(SUN, "a", 570, 780); // 30 דקות
        rec(SUN + 1, "a", 545, 780); // בתוך הסף
        rec(SUN + 2, "a", 555, 700); // 15 דקות, ויצא 80 דקות לפני הסוף
        p.base = 100000;
        p.late = 100;
        p.exits = false;
        assertEquals(-4500, line(run(SUN + 2), "איחורים"));
        p.unit = Pay.HOUR;
        p.late = 2000;
        assertEquals(-1500, line(run(SUN + 2), "איחורים"));
        p.unit = Pay.EACH;
        assertEquals(-4000, line(run(SUN + 2), "איחורים"));
        assertEquals(Integer.MIN_VALUE, line(run(SUN + 2), "יציאות באמצע או מוקדם"));
        p.exits = true;
        p.unit = Pay.MINUTE;
        p.late = 100;
        assertEquals(-8000, line(run(SUN + 2), "יציאות באמצע או מוקדם"));
        assertEquals(100000 - 4500 - 8000, run(SUN + 2).total);
    }

    @Test public void approvedLatenessCostsNothing() {
        rec(SUN, "a", 600, 780);
        p.base = 100000;
        p.late = 100;
        p.keep = 20000;
        p.onTime = 500;
        assertEquals(-6000, line(run(SUN), "איחורים"));
        assertEquals(0, line(run(SUN), "שמירת סדרים"));
        d.rec(SUN, "a").ok = true;
        Pay.Forecast f = run(SUN);
        assertEquals(Integer.MIN_VALUE, line(f, "איחורים"));
        assertEquals(20000, line(f, "שמירת סדרים"));
        assertEquals(500 * (1 + f.future), line(f, "הגעה בזמן"));
        assertTrue(f.notes.toString(), f.notes.toString().contains("איחורים מאושרים, בלי הורדה: 1"));
        Data.Now now = new Data.Now(SUN, 1300);
        Calc.Eval v = d.eval(SUN, "a", now);
        assertEquals("איחור שעה, מאושר", Report.flaws(d, v));
        assertTrue(Data.flawless(v));
        Data.Sum s = d.sum("a", SUN, SUN, now);
        assertEquals(0, s.lateCount);
        assertEquals(0, s.late);
        assertEquals(1, s.okLate);
        assertEquals(60, s.okLateMin);
        assertEquals(1, s.full);
    }

    @Test public void absences() {
        d.edit(SUN, "a").absent = true;
        d.edit(SUN + 1, "a").absent = true;
        d.edit(SUN + 2, "a").absent = true;
        d.rec(SUN + 2, "a").ok = true;
        p.base = 100000;
        p.absent = 4000;
        assertEquals(-8000, line(run(SUN + 2), "חיסורים"));
        p.absentFree = 1;
        assertEquals(-4000, line(run(SUN + 2), "חיסורים"));
        p.absentHours = true; // ארבע שעות
        p.absent = 2500;
        assertEquals(-10000, line(run(SUN + 2), "חיסורים"));
    }

    @Test public void allowanceForKeeping() {
        rec(SUN, "a", 600, 780);
        rec(SUN + 1, "a", 540, 780);
        p.keep = 20000;
        p.keepFree = 1;
        assertEquals(20000, run(SUN + 1).total);
        d.edit(SUN + 1, "a").ev.set(0, 600);
        assertEquals(0, run(SUN + 1).total);
    }

    @Test public void keepingBySeder() {
        rec(SUN, "a", 600, 780); // איחור
        rec(SUN + 1, "a", 540, 780); // מלא
        rec(SUN + 2, "a", 540, 700); // יצא מוקדם
        rec(SUN + 3, "a", 600, 780); // איחור מאושר
        d.rec(SUN + 3, "a").ok = true;
        d.edit(SUN + 4, "a").absent = true;
        d.rec(SUN + 4, "a").ok = true; // חיסור מאושר: לא יורד, וגם לא סדר מלא
        p.keep = 1000;
        p.keepEach = true;
        Pay.Forecast f = run(SUN + 4);
        assertEquals(1000 * (2 + f.future), line(f, "שמירת סדרים"));
    }

    @Test public void futureIsOnTimeAndMissingIsNoted() {
        rec(SUN, "a", 540, 780);
        p.onTime = 100;
        Pay.Forecast f = run(SUN + 1);
        // מיום שלישי 8.12 עד 31.12, ראשון עד חמישי
        assertEquals(18, f.future);
        assertEquals(1900, f.total);
        assertTrue(f.notes.contains("סדר אחד לא נרשם, ולא נכנס לחישוב."));
    }

    @Test public void neverBelowZeroAndExams() {
        d.edit(SUN, "a").absent = true;
        p.base = 1000;
        p.absent = 5000;
        assertEquals(0, run(SUN).total);
        k.exams.add(new Pay.Exam(SUN, 10000));
        k.exams.add(new Pay.Exam(SUN - 60, 7000));
        assertEquals(6000, run(SUN).total);
    }

    @Test public void severalSedersInOneKollelAndTwoKollels() {
        k.seders.add("b");
        rec(SUN, "a", 600, 780);
        rec(SUN, "b", 1020, 1140);
        rec(SUN, "c", 1260, 1290);
        p.base = 100000;
        p.late = 100;
        assertEquals(-12000, line(run(SUN), "איחורים"));
        Pay.Kollel x = new Pay.Kollel("k2", "ערב");
        x.seders.add("c");
        x.set(p, 0);
        assertEquals(-6000, line(Pay.forecast(d, x, Span.of(d, SUN), new Data.Now(SUN, 1300)), "איחורים"));
    }

    @Test public void changeFromThisMonthKeepsThePast() {
        Pay a = new Pay(), b = new Pay();
        a.base = 100000;
        b.base = 120000;
        k.set(a, 0);
        k.set(b, Span.of(d, SUN).first);
        assertEquals(100000, k.at(SUN - 30).base);
        assertEquals(120000, k.at(SUN).base);
        k.set(a, 0);
        assertEquals(100000, k.at(SUN).base);
        assertEquals(1, k.pays.size());
    }

    @Test public void money() {
        assertEquals("1,035", Pay.money(103500));
        assertEquals("1,234,567.05", Pay.money(123456705));
        assertEquals("0.50", Pay.money(50));
        assertEquals(150, Pay.parse("1.5"));
        assertEquals(150, Pay.parse(" 1,5 "));
        assertEquals(0, Pay.parse(""));
        assertEquals(-1, Pay.parse("."));
        assertEquals(-1, Pay.parse("-3"));
    }

    @Test public void saved() throws Exception {
        rec(SUN, "a", 600, 780);
        d.rec(SUN, "a").ok = true;
        p.base = 100000;
        p.late = 150;
        p.unit = Pay.HOUR;
        p.exits = false;
        p.absent = 7;
        p.absentHours = true;
        p.absentFree = 2;
        p.onTime = 3;
        p.keep = 4;
        p.keepFree = 5;
        p.keepEach = true;
        p.exam = 6;
        k.set(p, 0);
        k.exams.add(new Pay.Exam(SUN, 10000));
        String s = d.toJson().toString();
        Data x = Data.fromJson(new JSONObject(s));
        assertEquals(new JSONObject(s).toString(), x.toJson().toString());
        assertTrue(x.rec(SUN, "a").ok);
        assertEquals(p.toJson().toString(), x.kollel("k1").at(SUN).toJson().toString());
        // גיבוי של 1.0, בלי תשלום
        JSONObject old = new JSONObject(s);
        old.remove("kollels");
        assertTrue(Data.fromJson(old).kollels.isEmpty());
    }

    @Test public void approvedInMessageAndExcel() {
        rec(SUN, "a", 600, 780);
        d.rec(SUN, "a").ok = true;
        Data.Now now = new Data.Now(SUN, 1300);
        String m = Report.message(d, Span.of(d, SUN), now, null);
        assertTrue(m, m.contains("איחורים מאושרים"));
        assertTrue(m, !m.contains("ש\"ח"));
    }
}
