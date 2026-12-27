# חיבור לעוזר האישי

`content://il.ozerishi.sedarim.link`, דרך `ContentResolver.call(uri, method, null, extras)` בלבד. מוגן בהרשאה `il.ozerishi.permission.LINK` (`signature`), ולכן פתוח רק לאפליקציה שחתומה באותו מפתח. מגרסה 1.1.

כל תשובה היא `Bundle` עם `ok` ו-`api` (3; בגרסה 1.2 זה 2, ובגרסה 1.1 זה 1). בסירוב `ok=false`, `error` הוא משפט בעברית להקראה (או `unsupported` למתודה לא מוכרת), ו-`code` קבוע. שעות: `"HH:mm"`. `json`: מחרוזת של מערך.

| מתודה | פרמטרים | מחזירה |
|---|---|---|
| `info` | | `version`, `summary` |
| `sedarim` | `date` | `json`: `[{id, name, start, end, today}]`, לפי הסדר ביום. `today`: האם מתקיים ביום הזה. סדר גמיש בא אחרון, `start` ו-`end` שלו ריקים, ויש בו גם `flexible`, `goal` (דקות, 0 = בלי יעד), `weekly` |
| `arrive` | `seder`, `date`, `time` או `late_minutes` (רשות; בלעדיהם עכשיו), `excused` | `name`, `time`, `late` (מה שנספר), `after` (כמה אחרי ההתחלה), `excused`, `already`, `closed` (סדר אחר שהיה פתוח ונסגר) |
| `leave` | `seder` (רשות היום: הסדר הפתוח), `date`, `time` | `name`, `time`, `already` |
| `back` | `seder`, `date`, `time` | `name`, `time`, `already`. בלי יציאה רשומה: `code=no_leave`, `name` |
| `absent` | `seder`, `date` | `name`, `already`. מ-`api` 2 |
| `add` | `seder`, `minutes`, `date` | `name`, `minutes`, `total` (כל הלימוד בסדר הזה באותו יום). זמן לימוד בלי שעות, לסדר גמיש בלבד, מצטרף למה שכבר נרשם. מ-`api` 3 |
| `today` | `date` | `json`: `[{seder, name, arrive, leave, late, excused, absent, minutes, flexible}]`. `minutes` ו-`flexible` מ-`api` 3. בסדר גמיש ייתכן לימוד בלי `arrive` |
| `study` | `period`: `today` / `yesterday` / `week` / `month`, `seder` | `minutes`, `json`: `[{seder, name, minutes, open}]` |
| `pay` | `period`: `month` / `last_month`, `kollel` (השם כמו שנשמע) | `json`: `[{kollel, amount, lines, notes}]`, בשקלים. ריק כשלא הוגדר תשלום. שם שלא נמצא: `code=no_kollel`, ו-`json` עם השמות |
| `undo` | `seder` | `name`, `what` (`arrive` / `leave` / `back` / `excuse` / `absent` / `add`), `time` (ריק בחיסור וב-`add`) |

`date` (מ-`api` 2): `"yyyy-MM-dd"`, רשות. בלעדיו היום. יום שעוד לא הגיע: `future`, תאריך לא תקין: `bad_date`.

כללים:
- ביום שעבר צריך לומר שעה (או `late_minutes`), אחרת `need_time`. הסדר לא נשאר פתוח: היציאה נרשמת לבד בשעת הסוף, ו-`leave` עם שעה מתקן אותה.
- סדר גמיש (מ-`api` 3): אין בו שעות, איחור, `too_early` ו-`ended`. `late_minutes` נדחה ב-`flexible`. `arrive` אחרי יציאה מתחיל לימוד נוסף באותו יום, ובלי שעת סיום הזמן לא נספר עד שאומרים `leave`. ביום שעבר `arrive` צריך גם `leave` עם שעה, או פשוט `add`. `add` על סדר בשעות קבועות נדחה ב-`not_flexible`.
- חיסור לא דורס הגעה רשומה: `has_arrival`.
- הגעה רשומה לא נדרסת: `already=true` והשעה הרשומה. `excused=true` רק מסמן את האיחור כמאושר.
- מה שהאפליקציה הייתה שואלת עליו לא נרשם, וחוזר סירוב: `not_today`, `absent`, `too_early` (יותר משעה לפני), `ended`, `future`.
- יציאה שנרשמה לבד בסוף הסדר מתוקנת כשנאמרת שעה.
- `undo` מבטל רק מה שנאמר היום לעוזר, גם על יום שעבר (עד 10 פעולות), ורק אם הרישום לא השתנה מאז (`changed`).
- שאר הקודים: `no_seder`, `bad_time`, `no_arrival`, `none_open`, `before_arrival`, `before_exit`, `other_open`, `nothing`, `bad_period`, `no_answer`, `internal`.

מסכים שהעוזר יכול לפתוח (אותה הרשאה, `setPackage("il.ozerishi.sedarim")`):
- `il.ozerishi.sedarim.action.EDIT_DAY`, extra `seder`, ו-`date` (מ-`api` 2): תיקון הסדר של היום, או של היום הזה. עם `add="mid"` נפתחת מיד השאלה מתי יצאת ומתי חזרת.
- `il.ozerishi.sedarim.action.FORECAST`: פירוט צפי התשלום.
