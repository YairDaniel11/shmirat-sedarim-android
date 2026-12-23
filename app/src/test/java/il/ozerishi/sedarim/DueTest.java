package il.ozerishi.sedarim;

import static org.junit.Assert.*;

import org.junit.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class DueTest {
    private static final long MON = HebDate.fixedFromGregorian(2026, 12, 7);
    private final Map<String, Long> none = new HashMap<>();

    @Test public void startUntilRecordedAndEndWhileOpen() {
        Data d = Data.fresh(MON);
        List<Due> l = Due.list(d, none, MON, 0);
        Due a = null;
        for (Due x : l) if (x.rd == MON && x.id.equals("a")) a = x;
        assertNotNull(a);
        assertFalse(a.end);
        assertEquals(Due.time(MON, 540), a.at);
        d.punch("a", new Data.Now(MON, 545));
        a = null;
        for (Due x : Due.list(d, none, MON, 0)) if (x.rd == MON && x.id.equals("a")) a = x;
        assertTrue(a.end);
        assertEquals(Due.time(MON, 780), a.at);
        d.punch("a", new Data.Now(MON, 780));
        for (Due x : Due.list(d, none, MON, 0)) assertFalse(x.rd == MON && x.id.equals("a"));
    }

    @Test public void shownSnoozedAndOff() {
        Data d = Data.fresh(MON);
        Map<String, Long> s = new HashMap<>();
        s.put(Due.key(MON, "a", false), -1L);
        s.put(Due.key(MON, "b", false), Due.time(MON, 970));
        d.seder("c").remindStart = false;
        List<Due> l = Due.list(d, s, MON, 0);
        int today = 0;
        for (Due x : l) if (x.rd == MON) {
            today++;
            assertEquals("b", x.id);
            assertEquals(Due.time(MON, 970), x.at);
        }
        assertEquals(1, today);
        // נדחתה אל אחרי הסוף
        s.put(Due.key(MON, "b", false), Due.time(MON, 1141));
        for (Due x : Due.list(d, s, MON, 0)) assertTrue(x.rd != MON);
    }

    @Test public void nothingOnShabbatFestivalsOrTheirEveAfternoon() {
        Data d = Data.fresh(MON);
        d.cholOff = false;
        d.change(0, r -> {
            for (Data.Hours h : r.s.values()) h.days = 0x7F;
            r.s.get("b").start = 14 * 60;
            r.s.get("b").end = 16 * 60 + 30;
        });
        for (long rd = MON; rd < MON + 800; rd++) d.punch("b", new Data.Now(rd, 841));
        for (Due x : Due.list(d, none, MON, 800)) {
            java.util.Calendar k = java.util.Calendar.getInstance();
            k.setTimeInMillis(x.at);
            long day = HebDate.rdOf(k);
            int min = k.get(java.util.Calendar.HOUR_OF_DAY) * 60 + k.get(java.util.Calendar.MINUTE);
            assertFalse(RestDays.restDay(day));
            if (RestDays.restDay(day + 1)) assertTrue(min < Data.EVE);
        }
    }

    @Test public void nightSederTimes() {
        assertEquals(Due.time(MON + 1, 60), Due.time(MON, 1500));
    }
}
