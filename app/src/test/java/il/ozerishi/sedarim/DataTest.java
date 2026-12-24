package il.ozerishi.sedarim;

import static org.junit.Assert.*;

import org.json.JSONObject;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class DataTest {
    // יום שני, 7.12.2026
    private static final long MON = HebDate.fixedFromGregorian(2026, 12, 7);

    private static Data.Now at(long rd, int h, int m) {
        return new Data.Now(rd, h * 60 + m);
    }

    private static Data data() {
        return Data.fresh(MON - 30);
    }

    @Test public void weekday() {
        assertEquals(1, Data.weekday(MON));
        assertEquals("שני, " + Span.hebDay(MON), Span.dayTitle(MON));
        assertEquals("7/12/2026", Span.gregDay(MON));
    }

    @Test public void lateSettingDecidesWhatIsLate() {
        Data d = data();
        d.punch("a", at(MON, 9, 12));
        d.punch("a", at(MON, 13, 0));
        assertEquals(12, d.eval(MON, "a", at(MON, 14, 0)).late);
        d.change(0, r -> r.s.get("a").late = 15);
        assertEquals(0, d.eval(MON, "a", at(MON, 14, 0)).late);
        assertTrue(Data.flawless(d.eval(MON, "a", at(MON, 14, 0))));
    }

    @Test public void midExitSettingDecidesWhatIsOut() {
        Data d = data();
        for (int[] t : new int[][]{{9, 0}, {10, 0}, {10, 14}, {13, 0}}) d.punch("a", at(MON, t[0], t[1]));
        assertEquals(14, d.eval(MON, "a", at(MON, 14, 0)).outside);
        assertEquals(226, d.eval(MON, "a", at(MON, 14, 0)).study);
        d.change(0, r -> r.s.get("a").gap = 14);
        assertEquals(0, d.eval(MON, "a", at(MON, 14, 0)).outside);
        assertEquals(240, d.eval(MON, "a", at(MON, 14, 0)).study);
    }

    @Test public void earlySetting() {
        Data d = data();
        d.punch("a", at(MON, 9, 0));
        d.punch("a", at(MON, 12, 50));
        assertEquals(10, d.eval(MON, "a", at(MON, 14, 0)).early);
        d.change(0, r -> r.s.get("a").early = 10);
        assertEquals(0, d.eval(MON, "a", at(MON, 14, 0)).early);
    }

    @Test public void changeFromTodayKeepsThePast() {
        Data d = data();
        d.change(MON, r -> { r.s.get("a").late = 3; r.s.get("a").start = 600; });
        assertEquals(10, d.def("a", MON - 1).late);
        assertEquals(540, d.def("a", MON - 1).start);
        assertEquals(3, d.def("a", MON).late);
        assertEquals(600, d.def("a", MON + 50).start);
        d.change(MON, r -> r.s.get("a").late = 4);
        assertEquals(2, d.rules.size());
    }

    @Test public void statuses() {
        Data d = data();
        assertEquals(Data.Status.FUTURE, d.status(MON, "a", at(MON, 9, 30)));
        assertEquals(Data.Status.MISSING, d.status(MON, "a", at(MON, 13, 0)));
        assertEquals(Data.Status.UNTRACKED, d.status(MON - 35, "a", at(MON, 13, 0)));
        long sat = MON + 5;
        assertEquals(Data.Status.NONE, d.status(sat, "a", at(sat + 2, 9, 0)));
        d.change(0, r -> r.s.get("a").days = 0x7F);
        assertEquals(Data.Status.UNTRACKED, d.status(sat, "a", at(sat + 2, 9, 0)));
        d.punch("b", at(MON, 16, 0));
        assertEquals(Data.Status.ACTIVE, d.status(MON, "b", at(MON, 17, 0)));
        d.edit(MON, "c").absent = true;
        assertEquals(Data.Status.ABSENT, d.status(MON, "c", at(MON, 17, 0)));
    }

    @Test public void eveOfRestDayHasNoLateSeder() {
        Data d = data();
        d.change(0, r -> { for (Data.Hours h : r.s.values()) h.days = 0x3F; });
        long fri = MON + 4;
        assertTrue(d.runs("a", fri));
        assertFalse(d.runs("b", fri));
        // תשרי תשפ"ז: ערב יום כיפור וחול המועד
        long yk = HebDate.rdOf(5787, 1, 10);
        assertFalse(d.runs("a", yk));
        assertFalse(d.runs("c", yk - 1));
        long chol = HebDate.rdOf(5787, 1, 17);
        assertFalse(d.runs("a", chol));
        d.cholOff = false;
        assertTrue(d.runs("a", chol) || Data.weekday(chol) == 6);
    }

    @Test public void nightSederBelongsToTheDayItBegan() {
        Data d = data();
        d.change(0, r -> { r.s.get("c").start = 22 * 60; r.s.get("c").end = 60; });
        Calc.Def c = d.def("c", MON);
        assertEquals(1500, c.end);
        d.punch("c", d.logical(MON, 22 * 60 + 5));
        Data.Now n = d.logical(MON + 1, 45);
        assertEquals(MON, n.rd);
        assertEquals(Calc.DAY + 45, n.min);
        d.punch("c", n);
        Calc.Eval v = d.eval(MON, "c", d.logical(MON + 1, 600));
        assertEquals(160, v.study);
        assertEquals(15, v.early);
        assertEquals(0, v.late);
        assertEquals(MON + 1, d.logical(MON + 1, 121).rd);
        assertEquals(Calc.DAY + 30, Calc.place(c, 30, -1));
        assertEquals(21 * 60 + 50, Calc.place(c, 21 * 60 + 50, -1));
    }

    @Test public void autoCloseWaitsAndThenUsesTheOfficialEnd() {
        Data d = data();
        d.punch("a", at(MON, 9, 0));
        assertFalse(d.autoClose(MON, 13 * 60 + 59));
        assertTrue(d.autoClose(MON, 14 * 60));
        assertEquals(Arrays.asList(540, 780), d.rec(MON, "a").ev);
        assertTrue(d.rec(MON, "a").auto);
        assertEquals(240, d.eval(MON, "a", at(MON, 15, 0)).study);
        // סדר ב' נגמר ב-19:00, וסדר ג' ב-20:00: אין חריגה מהשעה
        d.punch("b", at(MON, 16, 0));
        assertEquals(20 * 60, d.closeAt("b", MON));
        // יום אחר
        assertTrue(d.autoClose(MON + 1, 5));
        assertEquals(Integer.valueOf(1140), d.rec(MON, "b").ev.get(1));
    }

    @Test public void lateArrivalAfterEndClosesWithoutBreaking() {
        Data d = data();
        d.punch("a", at(MON, 15, 0));
        assertTrue(d.autoClose(MON, 15 * 60 + 1));
        assertEquals(Arrays.asList(900, 900), d.rec(MON, "a").ev);
        assertTrue(d.eval(MON, "a", at(MON, 16, 0)).noOverlap);
    }

    @Test public void undo() {
        Data d = data();
        d.punch("a", at(MON, 9, 0));
        assertTrue(d.undo(MON, "a", 540));
        assertTrue(d.days.isEmpty());
        assertFalse(d.undo(MON, "a", 540));
    }

    @Test public void summary() {
        Data d = Data.fresh(MON);
        d.full(MON, "a");
        d.punch("a", at(MON + 1, 9, 25));
        d.punch("a", at(MON + 1, 12, 30));
        d.edit(MON + 2, "a").absent = true;
        d.grades = true;
        Data.Sum s = d.sum("a", MON, MON + 3, at(MON + 3, 14, 0));
        assertEquals(4, s.days);
        assertEquals(2, s.recorded);
        assertEquals(1, s.full);
        assertEquals(1, s.absent);
        assertEquals(1, s.missing);
        assertEquals(25, s.late);
        assertEquals(1, s.grade[1]);
        assertEquals(30, s.early);
        assertEquals(240 + 185, s.study);
        assertTrue(Report.message(d, Span.of(d, MON), at(MON + 3, 14, 0)).contains("7:05"));
    }

    @Test public void spans() {
        Data d = data();
        Span s = Span.of(d, MON);
        assertEquals("כסלו תשפ\"ז", s.title);
        assertEquals(s.first, s.next(d).prev(d).first);
        d.monthStart = 20;
        s = Span.of(d, MON);
        assertTrue(s.first <= MON && MON <= s.last);
        for (int m : new int[]{1, 15, 30}) for (boolean g : new boolean[]{false, true}) {
            d.monthStart = m;
            d.gregorian = g;
            Span x = Span.of(d, MON - 800);
            for (int i = 0; i < 40; i++) {
                Span y = x.next(d);
                assertEquals(x.last + 1, y.first);
                assertTrue(y.last - y.first >= 26 && y.last - y.first <= 31);
                x = y;
            }
        }
    }

    @Test public void jsonRoundTrip() throws Exception {
        Data d = data();
        d.punch("a", at(MON, 9, 25));
        d.edit(MON, "b").absent = true;
        d.edit(MON, "b").note = "הערה \"עם\" גרשיים";
        d.change(MON, r -> { r.s.get("c").byDay.put(4, new int[]{1200, 1320}); r.s.get("c").gap = 7; });
        Data.Period p = new Data.Period();
        p.name = "בין הזמנים";
        p.from = MON + 100;
        p.to = MON + 120;
        d.periods.add(p);
        String s = d.toJson().toString();
        assertEquals(new JSONObject(s).toString(), Data.fromJson(new JSONObject(s)).toJson().toString());
        assertFalse(d.runs("a", MON + 105));
        assertEquals("בין הזמנים", d.offReason(MON + 105));
    }

    @Test public void importFromThePlugin() throws Exception {
        String j = "{'format':'otzaria-seder-tracker','version':1,'schema':7,'settings':{'reporterName':'פלוני','trackingFrom':'2026-11-01',"
                + "'periodStartDay':20,'sedarim':{'a':{'label':'בוקר'},'b':{'label':'צהריים'}},"
                + "'schedules':[{'from':'2020-01-01','sedarim':['a','b'],'a':{'start':'09:15','end':'13:00','shortExitMinutes':7,"
                + "'grades':[{'maxMinutes':5},{'maxMinutes':15,'isLate':true},{'maxMinutes':25,'isLate':true},{'maxMinutes':null,'isLate':true}]},"
                + "'b':{'start':'15:30','end':'19:00','shortExitMinutes':10,'grades':[{'maxMinutes':null}]},"
                + "'byDay':{'5':{'sedarim':['a'],'a':{'start':'09:00','end':'11:30'}},'6':{'sedarim':[]}}}],"
                + "'periods':[{'label':'בין הזמנים','from':'2027-04-07','to':'2027-04-30','noSeder':true}]},"
                + "'months':{'2026-12':{'2026-12-07':{'a':{'events':[{'k':'in','t':'09:30'},{'k':'out','t':'13:00','auto':true}],'absent':false,'note':''},"
                + "'b':{'events':[],'absent':true,'note':'נסיעה'}}}}}";
        JSONObject o = new JSONObject(j);
        assertTrue(TrackerImport.is(o));
        Data d = TrackerImport.parse(o, MON);
        assertEquals("בוקר", d.seders.get(0).name);
        assertEquals(0x3F, d.rule(MON).s.get("a").days);
        assertEquals(0x1F, d.rule(MON).s.get("b").days);
        assertEquals(690, d.def("a", MON + 4).end);
        assertEquals(5, d.def("a", MON).late);
        assertEquals(7, d.def("a", MON).gap);
        assertTrue(d.grades);
        assertEquals(25, d.grade2);
        assertEquals(15, d.eval(MON, "a", at(MON + 1, 0, 0)).late);
        assertTrue(d.rec(MON, "a").auto);
        assertEquals("נסיעה", d.rec(MON, "b").note);
        assertEquals(1, d.periods.size());
        assertEquals(HebDate.fixedFromGregorian(2026, 11, 1), d.trackingFrom);
        Data.fromJson(d.toJson());
    }

    @Test public void exportOfSomeSeders() {
        Data d = data();
        d.punch("a", at(MON, 9, 0));
        d.punch("a", at(MON, 13, 0));
        d.punch("b", at(MON, 16, 0));
        d.punch("b", at(MON, 18, 0));
        Data.Now now = at(MON, 20, 0);
        Span sp = Span.of(d, MON);
        java.util.Set<String> a = java.util.Collections.singleton("a");
        String all = Report.message(d, sp, now), one = Report.message(d, sp, now, a);
        assertEquals(all, Report.message(d, sp, now, null));
        assertTrue(all, all.contains("סך הכול: 6:00"));
        assertTrue(one, one.contains("סך הכול: 4:00"));
        assertTrue(one, one.startsWith("שמירת סדרים, " + sp.title + ", " + d.seder("a").name + "\n"));
        assertFalse(one, one.contains(d.seder("b").name));
        // שלוש עמודות תאריך וארבע לכל סדר; בסיכום: תווית, הסדר, וסך הכול
        assertEquals(3 + 4, Report.sheets(d, sp, now, a).get(0).get(1).size());
        assertEquals(3 + 4 * 3, Report.sheets(d, sp, now).get(0).get(1).size());
        assertEquals("4:00", Report.sheets(d, sp, now, a).get(1).get(2).get(2));
        assertEquals(2, Report.used(d, sp, new java.util.HashSet<>(Arrays.asList("a", "c"))).size());
    }

    @Test public void xlsx() throws Exception {
        Data d = Data.fresh(MON);
        d.name = "א & ב";
        d.full(MON, "a");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Xlsx.write(out, new String[]{"פירוט", "סיכום"}, Report.sheets(d, Span.of(d, MON), at(MON, 20, 0)));
        ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(out.toByteArray()));
        int n = 0;
        for (ZipEntry e; (e = z.getNextEntry()) != null; n++) {
            javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder()
                    .parse(new ByteArrayInputStream(Files.readUtf8(z).getBytes("UTF-8")));
        }
        assertEquals(6, n);
        assertEquals("AA", Xlsx.col(26));
    }
}
