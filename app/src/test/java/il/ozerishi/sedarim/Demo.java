package il.ozerishi.sedarim;

import java.io.File;

/** נתונים לדוגמה לצילומי המסך (tools/demo.json), ליום רביעי י"ג בטבת תשפ"ז. הרצה: main עם שם הקובץ. */
public final class Demo {
    public static void main(String[] a) throws Exception {
        long today = HebDate.fixedFromGregorian(2026, 12, 23), first = HebDate.rdOf(5787, 4, 3);
        Data d = Data.fresh(first);
        int[][] in = {{542, 780, 963, 1140, 1201, 1290}, {540, 630, 670, 780, 965, 1140, 1200, 1290}, {0, 0, 960, 1140, 1200, 1290},
                {545, 780, 985, 1140, 1200, 1290}, {540, 780, 960, 1140}};
        int day = 0;
        for (long rd = first; rd < today; rd++) {
            if (!d.runs("a", rd)) continue;
            int[] t = in[day % in.length];
            if (day == 7) t = new int[]{548, 760, 960, 1140, 1202, 1290};
            if (day % in.length == 1 && day != 7) {
                for (int i = 0; i < 4; i++) d.edit(rd, "a").ev.add(t[i]);
                d.edit(rd, "b").ev.add(t[4]);
                d.edit(rd, "b").ev.add(t[5]);
                d.edit(rd, "c").ev.add(t[6]);
                d.edit(rd, "c").ev.add(t[7]);
            } else {
                String[] ids = {"a", "b", "c"};
                for (int i = 0; i + 1 < Math.min(6, t.length); i += 2) {
                    if (t[i] == 0) {
                        d.edit(rd, ids[i / 2]).absent = true;
                        d.edit(rd, ids[i / 2]).note = "נסיעה";
                        continue;
                    }
                    d.edit(rd, ids[i / 2]).ev.add(t[i]);
                    d.edit(rd, ids[i / 2]).ev.add(t[i + 1]);
                }
            }
            day++;
        }
        d.edit(today, "a").ev.add(546);
        Files.writeAtomic(new File(a[0]), d.toJson().toString());
    }
}
