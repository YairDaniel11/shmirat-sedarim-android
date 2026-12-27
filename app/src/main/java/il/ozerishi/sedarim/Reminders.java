package il.ozerishi.sedarim;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.os.Build;
import android.os.PowerManager;
import android.os.VibrationEffect;
import android.os.Vibrator;

import org.json.JSONObject;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * תזכורות: בתחילת סדר אם לא נרשמה הגעה, ובסופו אם לא נרשמה יציאה. תמיד מתוזמנת התראה אחת, לקרובה ביותר,
 * ואחרי כל שינוי מחשבים מחדש. טלפון במצב שקט או רטט: רטט בלבד, כדי לא להשמיע צליל בבית המדרש.
 */
final class Reminders {
    private Reminders() { }

    static final String FIRE = "il.ozerishi.sedarim.FIRE", ACT = "il.ozerishi.sedarim.ACT";
    static final String CH = "remind";
    static final int ID = 1;
    /** התזכורת שמוצגת עכשיו, או null. */
    static String showing;

    static int flags() {
        return PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
    }

    private static Map<String, Long> state(Context c) {
        Map<String, Long> m = new HashMap<>();
        try {
            JSONObject o = new JSONObject(Prefs.reminders(c));
            for (Iterator<String> it = o.keys(); it.hasNext(); ) {
                String k = it.next();
                m.put(k, o.getLong(k));
            }
        } catch (Throwable ignored) {
        }
        return m;
    }

    private static void set(Context c, String key, long v) {
        Map<String, Long> m = state(c);
        m.put(key, v);
        JSONObject o = new JSONObject();
        long old = Store.today() - 6;
        try {
            for (Map.Entry<String, Long> e : m.entrySet()) {
                if (Long.parseLong(e.getKey().substring(0, e.getKey().indexOf(':'))) >= old) o.put(e.getKey(), e.getValue());
            }
        } catch (Throwable t) {
            Files.log("תזכורות: " + t);
        }
        Prefs.setReminders(c, o.toString());
    }

    static boolean canExact(Context c) {
        if (Build.VERSION.SDK_INT < 31) return true;
        try {
            return ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).canScheduleExactAlarms();
        } catch (Throwable t) {
            return true;
        }
    }

    static void update(Context c) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            PendingIntent pi = PendingIntent.getBroadcast(c, 1, new Intent(c, RemindReceiver.class).setAction(FIRE), flags());
            long now = System.currentTimeMillis();
            Due next = null;
            for (Due d : Due.list(Store.get(c), state(c), Store.today(), 45)) {
                if (d.at > now - Due.STALE) {
                    next = d;
                    break;
                }
            }
            if (next == null) {
                am.cancel(pi);
                return;
            }
            long at = Math.max(next.at, now + 500);
            if (Build.VERSION.SDK_INT >= 23) {
                if (canExact(c)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
                else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            } else {
                am.setExact(AlarmManager.RTC_WAKEUP, at, pi);
            }
        } catch (Throwable t) {
            Files.log("תזמון תזכורת: " + t);
        }
    }

    /** מציג את מה שהגיע זמנו ומתזמן את הבא. */
    static void fire(Context c) {
        Store.now(c);
        long now = System.currentTimeMillis();
        List<Due> l = Due.list(Store.get(c), state(c), Store.today(), 0);
        Due show = null;
        for (Due d : l) {
            if (d.at > now + 1000) break;
            if (d.at > now - Due.STALE) show = d;
            set(c, d.key(), -1);
        }
        if (show != null) show(c, show.key());
        update(c);
    }

    static void snooze(Context c, String key) {
        set(c, key, System.currentTimeMillis() + Prefs.snooze(c) * 60000L);
        clear(c);
        update(c);
    }

    /** {כותרת, טקסט, הכפתור הראשי}. */
    static String[] texts(Context c, String key) {
        String[] p = key.split(":");
        Data d = Store.get(c);
        Data.Seder s = d.seder(p[1]);
        Calc.Def f = s == null ? null : d.def(p[1], Long.parseLong(p[0]));
        if (f == null) return null;
        String now = "השעה " + Calc.hm(Store.minute()) + ". ";
        if (f.flex) return flexTexts(d, s, f, Long.parseLong(p[0]), p[2].equals("e"), Store.now(c));
        return p[2].equals("e")
                ? new String[]{s.name + " נגמר", now + "עוד לא נרשמה יציאה.", "יצאתי", "עוד לא"}
                : new String[]{s.name + " התחיל", now + "הגעת?", "הגעתי", "עוד מעט"};
    }

    private static String[] flexTexts(Data d, Data.Seder s, Calc.Def f, long rd, boolean end, Data.Now now) {
        String week = Report.week(d, rd, s.id, now);
        if (end) {
            boolean done = f.goal > 0 && d.left(s.id, now) == 0;
            return new String[]{done ? s.name + ": היעד הושלם" : "עדיין ב" + s.name + "?",
                    "למדת היום " + Calc.words(d.eval(rd, s.id, now).study) + ". עוד לא נרשם סיום.", "סיימתי", "עוד לא"};
        }
        String day = rd == now.rd ? "היום" : "ביום " + Span.DAYS[Data.weekday(rd)];
        return new String[]{s.name, week.length() > 0 ? week + "." : "עוד לא נרשם לימוד " + day + ".", "רישום", "עוד מעט"};
    }

    /** תזכורת על סדר גמיש שעוד לא נרשם: הכפתור הראשי פותח את הרישום של אותו יום, כי אולי כבר למדו. אחרת null. */
    static Intent form(Context c, String key) {
        String[] p = key.split(":");
        if (!p[2].equals("s") || !Store.get(c).flex(p[1], Long.parseLong(p[0]))) return null;
        return new Intent(c, EditActivity.class).putExtra("rd", Long.parseLong(p[0])).putExtra("id", p[1]).putExtra("reminder", true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    /** הכיתוב של "חיסור" בתזכורת, או null כשהוא לא מתאים: בסוף סדר, וביעד שבועי. */
    static String absent(Context c, String key) {
        String[] p = key.split(":");
        Calc.Def f = p[2].equals("s") ? Store.get(c).def(p[1], Long.parseLong(p[0])) : null;
        return f == null || f.weekly ? null : f.flex ? "לא למדתי" : "לא אגיע היום";
    }

    private static void show(Context c, String key) {
        String[] t = texts(c, key);
        if (t == null) return;
        Files.log("תזכורת " + key);
        showing = key;
        Intent i = new Intent(c, RemindActivity.class).putExtra("key", key)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_USER_ACTION);
        try {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            Notification.Builder b;
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel ch = new NotificationChannel(CH, "תזכורות לסדרים", NotificationManager.IMPORTANCE_HIGH);
                // הצליל והרטט בקוד, לפי מצב הטלפון
                ch.setSound(null, null);
                ch.enableVibration(false);
                ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
                nm.createNotificationChannel(ch);
                b = new Notification.Builder(c, CH);
            } else {
                b = new Notification.Builder(c).setPriority(Notification.PRIORITY_MAX);
            }
            PendingIntent open = PendingIntent.getActivity(c, 2, i, flags());
            b.setSmallIcon(R.drawable.ic_notify).setContentTitle(t[0]).setContentText(t[1]).setAutoCancel(true).setContentIntent(open)
                    .setFullScreenIntent(open, true);
            if (Build.VERSION.SDK_INT >= 21) b.setCategory(Notification.CATEGORY_REMINDER).setVisibility(Notification.VISIBILITY_PUBLIC);
            Intent form = form(c, key);
            b.addAction(0, t[2], form == null ? act(c, key, "punch", 11) : PendingIntent.getActivity(c, 14, form, flags()));
            b.addAction(0, t[3], act(c, key, "snooze", 12));
            String no = absent(c, key);
            if (no != null) b.addAction(0, no, act(c, key, "absent", 13));
            nm.notify(ID, b.build());
        } catch (Throwable x) {
            Files.log("התראה: " + x);
        }
        // הדלקת המסך (מאנדרואיד 8.1 החלון עצמו מבקש אותה)
        if (Build.VERSION.SDK_INT < 27) {
            try {
                ((PowerManager) c.getSystemService(Context.POWER_SERVICE)).newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK
                        | PowerManager.ACQUIRE_CAUSES_WAKEUP | PowerManager.ON_AFTER_RELEASE, "sedarim:screen").acquire(8000);
            } catch (Throwable x) {
                Files.log("הדלקת מסך: " + x);
            }
        }
        // עד אנדרואיד 9 מותר לפתוח חלון ישירות, גם כשהמסך דולק
        if (Build.VERSION.SDK_INT < 29) {
            try {
                c.startActivity(i);
            } catch (Throwable x) {
                Files.log("חלון תזכורת: " + x);
            }
        }
        signal(c);
    }

    private static PendingIntent act(Context c, String key, String what, int code) {
        return PendingIntent.getBroadcast(c, code, new Intent(c, RemindReceiver.class).setAction(ACT).putExtra("key", key).putExtra("do", what), flags());
    }

    static void clear(Context c) {
        showing = null;
        try {
            ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).cancel(ID);
        } catch (Throwable ignored) {
        }
        RemindActivity.close();
    }

    /** מה עשו בתזכורת. מחזיר משפט למשתמש או null. */
    static String act(Context c, String key, String what) {
        String[] p = key.split(":");
        Data d = Store.get(c);
        if (d.seder(p[1]) == null) return null;
        if ("snooze".equals(what)) {
            snooze(c, key);
            return "אזכיר שוב בעוד " + Calc.words(Prefs.snooze(c));
        }
        if ("absent".equals(what)) {
            Data.Rec r = d.edit(Long.parseLong(p[0]), p[1]);
            r.absent = true;
            Store.save(c);
            clear(c);
            return "נרשם חיסור, " + d.seder(p[1]).name;
        }
        Data.Rec r = d.rec(Store.now(c).rd, p[1]);
        boolean open = r != null && Calc.isOpen(r.ev);
        // התזכורת כבר לא מתאימה (נרשם בינתיים): לא הופכים הגעה ליציאה
        if (open != p[2].equals("e")) {
            clear(c);
            return !p[2].equals("e") ? "ההגעה כבר נרשמה" : d.flex(p[1], Long.parseLong(p[0])) ? "הסיום כבר נרשם" : "היציאה כבר נרשמה";
        }
        String s = Punch.go(c, p[1]);
        clear(c);
        return s;
    }

    @SuppressWarnings("deprecation")
    static void signal(Context c) {
        boolean normal = true;
        try {
            normal = ((AudioManager) c.getSystemService(Context.AUDIO_SERVICE)).getRingerMode() == AudioManager.RINGER_MODE_NORMAL;
        } catch (Throwable ignored) {
        }
        try {
            Vibrator v = (Vibrator) c.getSystemService(Context.VIBRATOR_SERVICE);
            long[] p = {0, 350, 200, 350, 200, 500};
            if (Build.VERSION.SDK_INT >= 21) {
                // שימוש "שעון": רטט מותר גם כשהטלפון שקט
                AudioAttributes a = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build();
                if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createWaveform(p, -1), a);
                else v.vibrate(p, -1, a);
            } else {
                v.vibrate(p, -1);
            }
        } catch (Throwable t) {
            Files.log("רטט: " + t);
        }
        Files.log("תזכורת: " + (normal && Prefs.sound(c) ? "צליל ורטט" : "רטט בלבד"));
        if (!normal || !Prefs.sound(c)) return;
        try {
            Ringtone r = RingtoneManager.getRingtone(c, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION));
            if (r != null) r.play();
        } catch (Throwable t) {
            Files.log("צליל: " + t);
        }
    }
}
