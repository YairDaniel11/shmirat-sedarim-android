package il.ozerishi.sedarim;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

/** זמן של תזכורת, כפתורים בהתראה, ואירועי מערכת שמחייבים תזמון מחדש (הדלקה, שינוי שעה, עדכון). */
public final class RemindReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        Files.initLog(c);
        String a = i.getAction();
        try {
            if (Reminders.ACT.equals(a)) {
                String s = Reminders.act(c, i.getStringExtra("key"), i.getStringExtra("do"));
                if (s != null) Toast.makeText(c, s, Toast.LENGTH_LONG).show();
            } else if (Reminders.FIRE.equals(a)) {
                Wake.acquire(c, 15000);
                Reminders.fire(c);
            } else {
                Reminders.update(c);
            }
        } catch (Throwable t) {
            Files.log("RemindReceiver " + a + ": " + t);
        }
    }
}
