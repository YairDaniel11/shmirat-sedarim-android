package il.ozerishi.sedarim;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.json.JSONArray;
import org.junit.Test;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/** 4000 מקרים אקראיים שחושבו בקוד המקורי של התוסף (calc.js 2.4.8). אותה תוצאה בדיוק. */
public class CalcParityTest {
    @Test public void sameAsOriginal() throws Exception {
        InputStream in = getClass().getResourceAsStream("/calc-vectors.json");
        JSONArray all = new JSONArray(Files.readUtf8(in));
        assertTrue(all.length() >= 4000);
        for (int i = 0; i < all.length(); i++) {
            JSONArray c = all.getJSONArray(i), d = c.getJSONArray(0);
            Calc.Def def = new Calc.Def(d.getInt(0), d.getInt(1));
            def.late = d.getInt(2);
            def.gap = d.getInt(3);
            Calc.Eval v = Calc.evaluate(def, list(c.getJSONArray(1)), d.getInt(4));
            int[] got = {b(v.hasRecord), b(v.open), b(v.isLate), b(v.noOverlap), b(v.invalid), v.lateRaw, v.late, v.early,
                    v.outside, v.shortExit, v.study, v.firstIn, v.lastOut};
            assertEquals(c.toString(), list(c.getJSONArray(2)), ints(got));
            assertEquals(c.toString(), list(c.getJSONArray(3)), ints(v.presence));
        }
    }

    private static int b(boolean x) { return x ? 1 : 0; }

    private static List<Integer> ints(int[] a) {
        List<Integer> l = new ArrayList<>();
        for (int x : a) l.add(x);
        return l;
    }

    private static List<Integer> list(JSONArray a) throws Exception {
        List<Integer> l = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) l.add(a.getInt(i));
        return l;
    }
}
