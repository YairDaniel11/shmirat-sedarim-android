#!/usr/bin/env python3
"""בדיקה במכשיר מדומה: התקנה, נתונים לדוגמה, מעבר על המסכים וצילום שלהם. ארגומנטים: apk, תיקיית פלט, keys|touch."""
import json, os, re, subprocess, sys, time, xml.etree.ElementTree as ET

apk, out, mode = sys.argv[1:4]
release = sys.argv[4] if len(sys.argv) > 4 else None
PKG = 'il.ozerishi.sedarim'
os.makedirs(out, exist_ok=True)
errors = []


def sh(cmd):
    try:
        p = subprocess.run(['adb', 'shell', cmd], stdout=subprocess.PIPE, stderr=subprocess.STDOUT, timeout=40)
    except subprocess.TimeoutExpired:
        errors.append(f'המכשיר לא ענה: {cmd[:60]}')
        print('TIMEOUT', cmd)
        return ''
    return p.stdout.decode('utf8', 'replace').replace('\r', '')


def adb(*a):
    return subprocess.run(['adb', *a], stdout=subprocess.PIPE, stderr=subprocess.STDOUT, timeout=300).stdout.decode('utf8', 'replace')


def shot(name):
    time.sleep(1.2)
    sh('screencap -p /data/local/tmp/s.png')
    adb('pull', '/data/local/tmp/s.png', f'{out}/{name}.png')
    print('shot', name)


KEYS = dict(up=19, down=20, left=21, right=22, ok=23, back=4, menu=82, star=17, pound=18, **{str(i): 7 + i for i in range(10)})


def key(*names):
    for n in names:
        sh(f'input keyevent {KEYS[n]}')
        time.sleep(0.35)


def dump():
    for _ in range(4):
        sh('uiautomator dump /data/local/tmp/u.xml')
        t = sh('cat /data/local/tmp/u.xml')
        i = t.find('<?xml')
        if i >= 0:
            try:
                return ET.fromstring(t[i:].strip())
            except ET.ParseError:
                pass
        time.sleep(1)
    return ET.Element('x')


def texts():
    return [n.get('text') for n in dump().iter('node') if n.get('text')]


def find(text):
    for n in dump().iter('node'):
        if text in (n.get('text') or '') or text in (n.get('content-desc') or ''):
            return [int(x) for x in re.findall(r'\d+', n.get('bounds'))]


def calm():
    """סוגר הודעות קריסה של תהליכי המערכת במכשיר המדומה (מסך הבית, אנשי קשר). קריסה של האפליקציה עצמה נבדקת ביומן ונשארת שגיאה"""
    for _ in range(4):
        t = ' '.join(texts())
        if 'Unfortunately' not in t or 'שמירת סדרים' in t:
            return
        print('SYSTEM DIALOG', t[:120])
        tap('OK')
        time.sleep(1)


def tap(text, long=False):
    b = find(text)
    if not b:
        errors.append(f'לא נמצא על המסך: {text}')
        print('MISSING', text, texts()[:30])
        return
    x, y = (b[0] + b[2]) // 2, (b[1] + b[3]) // 2
    sh(f'input swipe {x} {y} {x} {y} 900' if long else f'input tap {x} {y}')
    time.sleep(0.8)


def reveal(text):
    w, h = (240, 320) if mode == 'keys' else (1080, 2400)
    for _ in range(14):
        b = find(text)
        if b and b[3] < h * 0.905 and b[3] - b[1] > 8:
            return
        sh(f'input swipe {w // 2} {int(h * .7)} {w // 2} {int(h * .45)} 400')
        time.sleep(.6)
    errors.append(f'לא נמצא בגלילה: {text}')
    print('NOT REVEALED', text)


def press(text):
    reveal(text)
    tap(text)


def expect(text, where=''):
    t = ' | '.join(texts())
    if text not in t:
        errors.append(f'{where}: חסר "{text}"')
        print('EXPECT FAILED', where, repr(text), 'in', t[:600])
    else:
        print('ok', where, text)


def refuse(text, where=''):
    t = ' | '.join(texts())
    if text in t:
        errors.append(f'{where}: לא אמור להופיע "{text}"')
        print('UNEXPECTED', where, repr(text), 'in', t[:600])
    else:
        print('ok', where, 'בלי', text)


def focused():
    """הכיתוב של מה שבמיקוד"""
    for n in dump().iter('node'):
        if n.get('focused') == 'true':
            return ' '.join(x.get('text') for x in n.iter('node') if x.get('text'))
    return ''


def focus(text, where):
    f = focused()
    if f != text:
        errors.append(f'{where}: המיקוד על "{f[:40]}" ולא על "{text}"')
        print('FOCUS FAILED', where, repr(f[:200]), 'instead of', repr(text))
    else:
        print('ok', where, 'מיקוד על', text)


def walk(text, where, most=40):
    """יורד בחצים עד סוף המסך: שורת הכפתורים צריכה להתחיל בכפתור הראשי"""
    for _ in range(most):
        if focused() in (text, 'ביטול'):
            break
        key('down')
    focus(text, where)


def prefs(**kv):
    """כותב העדפות, אחרי הפעלה ראשונה."""
    sh(f'am force-stop {PKG}')
    x = '<map>' + ''.join(f'<boolean name="{k}" value="{str(v).lower()}" />' if isinstance(v, bool) else f'<int name="{k}" value="{v}" />' for k, v in kv.items()) + '</map>'
    open('/tmp/sedarim.xml', 'w').write(x)
    adb('push', '/tmp/sedarim.xml', '/data/local/tmp/sedarim.xml')
    sh('chmod 644 /data/local/tmp/sedarim.xml')
    sh(f"run-as {PKG} sh -c 'cat /data/local/tmp/sedarim.xml > shared_prefs/sedarim.xml'")


SDK = int(sh('getprop ro.build.version.sdk').strip())


def clock(hms):
    if SDK < 23:
        sh(f'date -s 20261223.{hms}')
    else:
        sh(f'date 1223{hms[:4]}2026.{hms[4:]}')
    sh('am broadcast -a android.intent.action.TIME_SET' + ('' if SDK < 26 else f' -p {PKG}'))
    time.sleep(1)


def start():
    if SDK < 23:
        calm()
    sh(f'am start -n {PKG}/.MainActivity')
    time.sleep(3)
    if SDK < 23:
        calm()


def demo():
    sh(f'am force-stop {PKG}')
    adb('push', os.path.join(os.path.dirname(__file__), 'demo.json'), '/data/local/tmp/demo.json')
    sh('chmod 644 /data/local/tmp/demo.json')
    print(sh(f"run-as {PKG} sh -c 'cat /data/local/tmp/demo.json > files/data.json; ls -l files'"))


adb('root')
time.sleep(3)
adb('wait-for-device')
sh('settings put global auto_time 0; settings put global auto_time_zone 0; settings put global window_animation_scale 0; '
   'settings put global hide_error_dialogs 1; settings put global transition_animation_scale 0; settings put global animator_duration_scale 0')
sh('service call alarm 3 s16 Asia/Jerusalem; setprop persist.sys.timezone Asia/Jerusalem')
if mode == 'keys':
    print(sh('wm size; wm density'))
sh('input keyevent 82')
adb('uninstall', PKG)
print(adb('install', '-r', apk))
if SDK >= 33:
    sh(f'pm grant {PKG} android.permission.POST_NOTIFICATIONS')
if SDK >= 23:
    sh(f'pm grant {PKG} android.permission.WRITE_EXTERNAL_STORAGE; pm grant {PKG} android.permission.READ_EXTERNAL_STORAGE')
adb('logcat', '-c')
if SDK >= 34:
    time.sleep(30)  # שהמערכת תסיים לעלות
for _ in range(3):
    if "isn't responding" not in ' '.join(texts()):
        break
    tap('Wait')
    time.sleep(10)
clock('122000')
print(sh('date'))

# התקנה חדשה
start()
shot('01-first-run')
expect('9:00', 'פתיחה ראשונה')
# המקש הראשון רק יוצא ממצב מגע
key('down', 'right', 'ok') if mode == 'keys' else tap('מתאים לי')
time.sleep(1)
shot('02-empty-today')
expect('התחיל לפני', 'היום ריק')
if mode == 'keys':
    key('ok')
else:
    tap('הגעתי')
time.sleep(1)
shot('03-arrived')
expect('בפנים מ-12:20', 'הגעה')
expect('איחור', 'איחור')
if mode == 'keys':
    key('0')
else:
    tap('ביטול')
time.sleep(1)
expect('התחיל לפני', 'ביטול הרישום')

demo()
start()
shot('10-today')
expect('3:14', 'היום')
if mode == 'keys':
    expect('תפריט | אישור | יציאה', 'שורת המקשים')
    key('menu'); shot('11-menu'); key('back')
    key('down', 'ok'); shot('12-confirm-early'); key('back')
    key('pound')
else:
    refuse('יציאה', 'בלי שורת מקשים במגע')
    tap('החודש')
time.sleep(1)
shot('20-month')
expect('טבת', 'החודש')
if mode == 'touch':
    tap('תפריט'); shot('20-dots'); expect('חזרה להיום', '3 נקודות'); key('back')
if mode == 'keys':
    key('right'); shot('21-month-yesterday')
    key('ok'); shot('22-day-list'); key('ok')
else:
    key('right', 'right')  # הראשון רק יוצא ממצב מגע
    shot('21-month-yesterday')
    key('ok')
    shot('22-day-list')
    tap("סדר א'")
time.sleep(1)
shot('23-edit')
expect('הגעה 9:08', 'תיקון')
if mode == 'touch':
    tap('תפריט'); expect('מחיקת הרישום', '3 נקודות בתיקון'); key('back')
if mode == 'keys':
    key('down', 'down', 'ok'); shot('24-mid-exit'); key('back')
    key('down', 'down', 'down', 'down', 'down', 'down'); shot('25-edit-bottom')
    key('back')
    key('menu', 'ok', 'ok', 'right', 'ok'); shot('26-marking')
    key('menu', 'ok'); shot('27-fill-which'); key('ok'); shot('28-fill-what'); key('back'); key('back')
    key('pound')
else:
    tap('הוספת יציאה באמצע'); shot('24-mid-exit'); key('back')
    key('back')
    tap('מילוי של כמה ימים'); shot('26-marking'); tap('ביטול')
    tap('סיכום')
time.sleep(1)
shot('30-summary')
expect('שעות', 'סיכום')
if mode == 'keys':
    key('down', 'down', 'down', 'down'); shot('31-summary-bottom')
    key('up', 'up', 'up', 'up', 'up'); key('right'); shot('32-summary-prev'); key('left')
    key('menu', 'down', 'down', 'down', 'ok'); shot('33-which'); expect('אילו סדרים', 'בחירת סדרים')
    key('up', 'ok'); shot('33-which-two'); key('down', 'ok'); shot('33-excel'); key('ok'); time.sleep(2); shot('34-excel-saved'); key('ok')
    key('pound')
else:
    tap('קובץ אקסל'); shot('33-which'); tap("סדר ג'"); tap('אישור'); shot('33-excel'); tap('שמירה'); time.sleep(2); shot('34-excel-saved'); tap('סגירה')
    tap('הגדרות')
time.sleep(1)
print(sh('ls -l /sdcard/Download /sdcard/Ozer'))
shot('40-settings')
expect('9:00', 'הגדרות')
if mode == 'keys':
    key('ok')
else:
    tap("סדר א'")
time.sleep(1)
shot('41-seder')
if mode == 'keys':
    key('down', 'down', 'down')
    shot('42-seder-late')
    key('ok'); shot('43-late-wheel'); key('1', '5'); time.sleep(1); shot('44-late-15'); key('ok')
    key('down', 'ok', 'up', 'ok'); time.sleep(1); shot('45-gap-9')
    key('menu'); time.sleep(1); shot('46-from-when'); key('ok')
else:
    tap('איחור נספר'); shot('43-late-wheel'); tap('ביטול')
    tap('יציאה באמצע נספרת'); shot('44-gap-wheel'); tap('ביטול')
    key('back')
time.sleep(1)
if mode == 'keys':
    for i in range(3):
        key('down', 'down', 'down', 'down', 'down')
        shot(f'47-settings-{i}')
    key('star', 'star', 'star')

# תזכורת: סדר ב' מתחיל ב-16:00, הסדר הראשון נרשם
clock('125900')
start()
if mode == 'keys':
    key('ok')
else:
    tap('היום')
    tap('יצאתי')
time.sleep(1)
expect('נרשמה יציאה', 'יציאה')
shot('50-left')
if mode == 'keys':
    tap('היום')  # נגיעה לפני התזכורת: המיקוד צריך להיות על "הגעתי" גם אז, והלחיצה הראשונה רושמת
sh('input keyevent 3')
clock('155950')
print(sh(f'dumpsys alarm | grep -A3 {PKG} | head -20'))
time.sleep(25)
shot('51-reminder')
if mode == 'keys':
    expect('הגעת?', 'תזכורת')
    focus('הגעתי', 'תזכורת')
    key('ok')
else:
    sh('cmd statusbar expand-notifications')
    time.sleep(2)
    shot('52-notification')
    expect('הגעת?', 'תזכורת בהתראה')
    tap('הגעתי')
    sh('cmd statusbar collapse')
time.sleep(2)
start()
if mode == 'touch':
    tap('היום')
shot('53-after-reminder')
expect('נרשמה הגעה, 16:0', 'הגעה מהתזכורת')

# סוף הסדר, ומסך כבוי. במכשיר החדש גם במצב שקט: רטט בלי צליל
if SDK >= 34:
    print('ringer', sh('cmd audio set-ringer-mode SILENT; dumpsys audio | grep -i -m3 "ringer mode"'))
# במכשיר המדומה של 4.4 מסך כבוי מנתק את החיבור, ולכן שם המסך נשאר דולק
if SDK >= 23:
    sh('input keyevent 26')
clock('185950')
time.sleep(25)
if SDK >= 23:
    awake = sh('dumpsys power | grep mWakefulness=')
    print('מסך אחרי תזכורת:', awake)
    if 'Awake' not in awake:
        errors.append('התזכורת לא הדליקה את המסך')
        sh('input keyevent 224')
expect('עוד לא נרשמה יציאה', 'תזכורת בסוף')
shot('54-end-reminder')
clock('201500')
if SDK >= 23:
    sh('input keyevent 224')
    sh('input keyevent 82')
sh(f'am force-stop {PKG}')
start()
time.sleep(4)
shot('55-auto-close')
expect('16:0', 'סגירה לבד')

# הגדרות: סדר חדש אחרי חצות, תקופה, דרגות, ייבוא מהתוסף
adb('push', os.path.join(os.path.dirname(__file__), 'plugin-backup.json'), '/sdcard/Download/seder-backup.json')
demo()
clock('122000')
start()
if mode == 'keys':
    key('star')
else:
    tap('הגדרות')
press('הוספת סדר')
time.sleep(1)
expect('6:00', 'סדר חדש')
press('6:00')
shot('70-time')
tap('אישור'); tap('אישור')
time.sleep(1)
press('יציאה לפני הסוף'); shot('71-early'); tap('אישור')
press('שמירה') if mode == 'touch' else key('menu')
time.sleep(1)
expect("סדר ד'", 'סדר נוסף')
press('הוספת תקופה'); time.sleep(1); shot('72-period')
tap('עד תאריך'); time.sleep(1); shot('73-date'); tap('אישור')
tap('בתקופה הזאת'); time.sleep(1); shot('74-period-hours')
press("סדר ב'"); tap('אישור'); tap('אישור')
key('menu') if mode == 'keys' else press('שמירה')
time.sleep(1)
expect('שעות אחרות', 'תקופה')
press('דרגות איחור'); tap('אישור'); tap('אישור'); time.sleep(1)
expect('עד 20', 'דרגות')
press('גיבוי עכשיו'); time.sleep(2); shot('75-backup'); expect('הגיבוי נשמר', 'גיבוי'); tap('סגירה')
if mode == 'keys':
    press('שחזור או ייבוא'); time.sleep(2); shot('76-import'); expect('גיבוי של התוסף', 'ייבוא')
    tap('גיבוי של התוסף'); time.sleep(1); shot('77-import-how'); tap('להוסיף רק'); time.sleep(1)
    expect('נוספו 3 רישומים', 'ייבוא'); shot('78-import-done'); tap('סגירה')
press('אודות'); shot('79-about'); key('back')

# האייקון במגירת האפליקציות
sh('input keyevent 3')
time.sleep(2)
if mode == 'touch':
    sh('input swipe 540 1700 540 500 250')
    time.sleep(3)
    shot('80-launcher')
else:
    b = find('Apps')
    if b:
        sh(f'input tap {(b[0] + b[2]) // 2} {(b[1] + b[3]) // 2}')
        time.sleep(3)
    if find('OK'):
        tap('OK')  # הדרכה של מסך הבית בפעם הראשונה
    for i in range(2):  # הדף שאחרי האפליקציות הוא ווידג'טים, ומסך הבית של 4.4 קורס בו במסך קטן
        if any('שמירת סדרים' in t for t in texts()):
            break
        sh('input swipe 200 160 40 160 200')
        time.sleep(1.5)
    shot('80-launcher')

if mode == 'keys':
    # מסך קטן עם מגע: בלי שורה, ותפריט ב-3 נקודות (הנגיעות שלמעלה כבר סימנו שיש מגע)
    demo()
    clock('122000')
    prefs(welcomed=True, touched=True, keyed=True)
    start()
    shot('81-small-touch')
    refuse('יציאה', 'מסך מגע קטן')
    refuse('אישור', 'מסך מגע קטן')
    tap('תפריט'); shot('82-small-touch-menu'); expect('הגדרות', '3 נקודות במסך קטן')
    tap('החודש'); shot('83-small-touch-month')
    sh('input swipe 120 280 120 100 400'); time.sleep(1); expect('מילוי של כמה ימים', 'כפתורים בחודש')
    tap('תפריט'); tap('הגדרות')
    press('שורת המקשים למטה'); shot('84-bar-on'); expect('מוצגת', 'הצגת השורה')
    # מכשיר מקשים שבו הסתירו את השורה: המקשים ממשיכים לעבוד
    prefs(welcomed=True, keyed=True, bar=2)
    start()
    shot('85-keys-hidden')
    refuse('יציאה', 'שורה מוסתרת')
    key('down', 'menu'); shot('86-keys-hidden-menu'); expect('סיכום', 'מקש שמאלי כשהשורה מוסתרת'); key('back')
    key('pound'); time.sleep(1); expect('טבת', 'סולמית כשהשורה מוסתרת')
    # הנגיעה הראשונה במכשיר מקשים מעבירה למגע
    prefs(welcomed=True, keyed=True)
    start()
    expect('אישור | יציאה', 'לפני נגיעה')
    tap('היום'); time.sleep(1); shot('87-first-touch')
    refuse('אישור', 'אחרי נגיעה')
    # המיקוד הראשון: שורת הכפתורים מתחילה בשמירה, וטקסט ארוך נפתח בתחילתו
    prefs(welcomed=True, keyed=True)
    start()
    key('pound', 'ok', 'ok'); time.sleep(1)
    walk('שמירה', 'תיקון סדר'); shot('88-edit-save')
    key('right'); focus('ביטול', 'ימינה משמירה'); key('left'); focus('שמירה', 'שמאלה מביטול')
    prefs(welcomed=True, keyed=True)
    start()
    key('star'); time.sleep(1); expect('הגדרות', 'מסך ההגדרות')
    press('הוספת סדר'); time.sleep(1)
    walk('שמירה', 'סדר חדש'); shot('88-new-save')
    key('back'); time.sleep(1)
    press('עזרה'); time.sleep(1); shot('89-help'); refuse('סגירה', 'עזרה נפתחת בתחילתה')
    key('down', 'down'); shot('89-help-down'); walk('סגירה', 'סוף העזרה'); shot('89-help-end'); key('ok'); time.sleep(1)
    press('אודות'); time.sleep(1); refuse('סגירה', 'אודות נפתח בתחילתו'); walk('סגירה', 'סוף האודות'); shot('89-about-end'); key('ok'); time.sleep(1)
    refuse('סגירה', 'אודות נסגר')
    prefs(welcomed=True)

# ---------- צפי תשלום, איחור מאושר, והחיבור לעוזר ----------

def money(v):
    """מקליד סכום בחלון ומאשר"""
    time.sleep(1)
    sh(f'input text {v}')
    time.sleep(.5)
    sh('input keyevent 66')
    time.sleep(1)


probes = 0


def link(want, m, **kv):
    """קריאה לממשק של העוזר, ובדיקה של התשובה"""
    global probes
    probes += 1
    x = ''.join(f' --ei {k} {v}' if isinstance(v, int) and not isinstance(v, bool) else f' --ez {k} {str(v).lower()}' if isinstance(v, bool) else f' --es {k} "{v}"' for k, v in kv.items())
    sh(f'am broadcast -n {PKG}/.LinkProbe --es n {probes} --es m {m}{x}')
    a = ''
    for _ in range(8):
        time.sleep(1)
        l = [y for y in adb('logcat', '-d', '-v', 'time', '-s', 'SedarimLink:I').splitlines() if f'#{probes} ' in y]
        if l:
            a = l[-1].split(' -> ', 1)[1]
            break
    good = all(w in a for w in (want if isinstance(want, list) else [want]))
    print('ok' if good else 'LINK FAILED', m, kv, '->', a)
    if not good:
        errors.append(f'חיבור {m} {kv}: {a[:200]}')


demo()
clock('122000')
start()
if mode == 'keys':
    key('star')
else:
    tap('הגדרות')
press('כמה מקבלים בכולל')
time.sleep(1); shot('100-kollel-empty'); expect('הכולל שלי', 'כולל חדש'); refuse('חיסור', 'רק מה שנוסף')
press('הוספת מרכיב'); time.sleep(1); shot('101-parts')
tap('סכום חודשי'); time.sleep(1); shot('102-money'); money('1500')
expect('1,500', 'סכום חודשי')
press('הוספת מרכיב'); tap('הורדה על איחור'); time.sleep(1); shot('103-late-how'); tap('סכום לשעה'); money('20')
expect('לשעה', 'הורדה לפי שעות')
press('הוספת מרכיב'); tap('הורדה על חיסור'); tap('סכום קבוע'); money('40')
press('הוספת מרכיב'); tap('שמירת סדרים'); time.sleep(1); shot('103-keep-how'); tap('סכום לכל סדר'); money('200')
expect('לכל סדר מלא', 'שמירת סדרים לכל סדר')
press('תוספת על שמירת סדרים'); time.sleep(1); shot('103-keep-menu'); tap('לפי: כל סדר'); tap('סכום אחד לחודש'); time.sleep(1)
expect('לחודש, בלי אף חריגה', 'שמירת סדרים לחודש')
press('הוספת מרכיב'); tap('הגעה בזמן')
if mode == 'keys':
    time.sleep(1); key('2', 'star', '5'); shot('103-money-keys'); key('ok'); time.sleep(1)
else:
    money('2.5')
expect('2.50', 'סכום עם אגורות')
press('הוספת מרכיב'); tap('מבחנים'); money('100')
shot('104-kollel-full')
refuse('הוספת מרכיב', 'כשהכול נוסף')
press('הורדה על חיסור'); shot('105-absent-menu'); tap('הסכום'); time.sleep(1); shot('106-money-edit'); key('back')
key('menu') if mode == 'keys' else press('שמירה')
time.sleep(1)
if any('ממתי זה נכון' in t for t in texts()):
    tap('גם על חודשים')
    time.sleep(1)
expect('הכולל שלי', 'הגדרות אחרי שמירה')
# מחיקה: המיקוד על "ביטול"
press('הכולל שלי'); time.sleep(1); tap('הכולל שלי'); time.sleep(1); press('מחיקת הכולל'); time.sleep(1); shot('106-delete')
if mode == 'keys':
    focus('ביטול', 'מחיקת כולל')
tap('ביטול'); expect('מחיקת הכולל', 'ביטול המחיקה'); key('back'); time.sleep(1)
expect('הכולל שלי', 'הכולל לא נמחק')
if mode == 'keys':
    # מכשיר מקשים שלא נגעו בו: הכול במקשים
    prefs(welcomed=True, keyed=True)
    start()
    key('pound', 'pound', 'up', 'up', 'up', 'down')
    time.sleep(1); shot('107-summary-forecast')
    key('ok')
    time.sleep(1); shot('108-forecast'); expect('סכום חודשי', 'צפי'); expect('תפריט | בחירה | חזרה', 'שורת המקשים בצפי')
    key('down', 'down', 'down', 'down', 'down'); shot('108-forecast-bottom'); expect('1,560.84', 'סוף הצפי במקשים')
    key('ok'); time.sleep(1); shot('109-forecast-menu'); expect('הוספת מבחן', 'תפריט הצפי')
    key('ok'); time.sleep(1); key('ok')
else:
    tap('סיכום')
    time.sleep(1)
    reveal('צפי תשלום'); shot('107-summary-forecast')
    tap('צפי תשלום'); time.sleep(1); shot('108-forecast')
    expect('שמירת סדרים', 'צפי'); expect('סכום חודשי', 'צפי')
    tap('תפריט'); time.sleep(1); shot('109-forecast-menu')
    key('back'); tap('סכום חודשי')
    time.sleep(1)
    tap('הוספת מבחן'); money('')
time.sleep(1); shot('110-exam'); expect('מבחן אחד', 'מבחן')
key('back')

# איחור מאושר מתוך התיקון
clock('122000')
demo()
start()
if mode == 'keys':
    key('pound', 'right', 'right', 'ok')
    time.sleep(1); shot('111-day')
    key('back')
link('opened', 'open', screen='EDIT_DAY', seder='a')
time.sleep(2); shot('112-edit-from-assistant'); expect('הגעה 9:06', 'פתיחה מהעוזר'); expect('הוספת יציאה באמצע', 'יציאה באמצע בסדר פתוח')
key('back')
link('opened', 'open', screen='EDIT_DAY', seder='a', add='mid')
time.sleep(2); shot('113-mid-from-assistant'); expect('מתי יצאת', 'יציאה וחזרה מהעוזר'); tap('אישור'); time.sleep(1); expect('מתי חזרת', 'חזרה'); tap('אישור'); time.sleep(1)
shot('114-mid-added')
key('back'); time.sleep(1); tap('יציאה בלי לשמור')

link(['ok=true', 'api=3', 'summary=היום נרשמו 1'], 'info')
link(['"start":"16:00"', '"id":"b"'], 'sedarim')
link(['already=true', 'time=09:06'], 'arrive', seder='a')
link(['ok=false', 'code=too_early'], 'arrive', seder='b')
link(['ok=false', 'code=no_leave'], 'back', seder='a')
link(['ok=true', 'already=false', 'time=11:00'], 'leave', seder='a', time='11:00')
link(['ok=true', 'time=11:30'], 'back', seder='a', time='11:30')
link(['ok=true', '"open":true', 'minutes=164'], 'study', period='today')
sh(f'am force-stop {PKG}')
link(['ok=true', 'what=back', 'time=11:30'], 'undo')
link(['"leave":"11:00"'], 'today')
link(['ok=true', 'json=[]'], 'pay')
link(['error=unsupported'], 'xyz')
# חיסור וימים שעברו: 22.12.2026 הוא אתמול במכשיר המדומה
link(['"today":true'], 'sedarim', date='2026-12-22')
link(['"seder":"a"'], 'today', date='2026-12-22')
link(['ok=false', 'code=future'], 'absent', seder='c', date='2026-12-24')
link(['ok=true', 'already=false', 'name=סדר ג'], 'absent', seder='c')
link(['"absent":true'], 'today')
link(['ok=true', 'what=absent'], 'undo')
link(['ok=false', 'code=has_arrival'], 'absent', seder='a')
start()  # מאנדרואיד 10 אי אפשר לפתוח מסך מהרקע, והעוזר פותח מהמסך שלו
link('opened', 'open', screen='EDIT_DAY', seder='a', date='2026-12-22')
time.sleep(2); shot('116-yesterday-from-assistant'); expect('שלישי', 'יום שעבר מהעוזר'); key('back')
clock('164000')
link(['late=30', 'excused=true', 'time=16:30'], 'arrive', seder='b', late_minutes=30, excused=True)
start()
if mode == 'touch':
    tap('היום')
time.sleep(1); shot('115-approved'); expect('איחור 30 דקות, מאושר', 'איחור מאושר במסך היום')
clock('122000')

# ---------- סדר גמיש ----------

def settings():
    if mode == 'keys':
        key('star')
    else:
        tap('הגדרות')
    time.sleep(1)


def low(text):
    """כפתור בתחתית: גלילה עד הסוף, ונגיעה"""
    w, h = (240, 320) if mode == 'keys' else (1080, 2400)
    sh(f'input swipe {w // 2} {int(h * .65)} {w // 2} {int(h * .35)} 400')
    time.sleep(1)
    tap(text)


def to(text, most=8):
    """יורד בחצים עד שהמיקוד על מה שמכיל את הטקסט"""
    for _ in range(most):
        if text in focused():
            return
        key('down')
    errors.append(f'המיקוד לא הגיע אל {text}')
    print('FOCUS FAILED', text, focused()[:200])


def save_seder():
    key('menu') if mode == 'keys' else press('שמירה')
    time.sleep(1)
    tap('גם על ימים שעברו')
    time.sleep(1)


demo()
clock('122000')
if mode == 'keys':
    prefs(welcomed=True, keyed=True)
start()
settings()
press("סדר ג'"); time.sleep(1)
press('סוג'); time.sleep(1); shot('120-kind'); tap('גמיש, בלי תלות'); time.sleep(1)
shot('121-flex-seder'); expect('בלי יעד', 'סדר גמיש'); refuse('איחור נספר', 'אין איחור בסדר גמיש'); refuse('שעות אחרות', 'אין שעות בסדר גמיש')
press('יעד'); time.sleep(1); shot('122-goal'); tap('יעד לכל יום'); time.sleep(1); shot('123-goal-wheels'); tap('אישור'); time.sleep(1)
expect('1:30 שעות ביום', 'יעד יומי')
press('ימים'); time.sleep(1); tap('שישי'); tap('שבת'); low('אישור'); time.sleep(1)
expect('כל השבוע', 'ימים')
reveal('אם עוד לא נרשם'); shot('124-flex-reminders'); expect('21:30', 'שעת התזכורת')
save_seder()
expect('גמיש, יעד 1:30 שעות ביום', 'הגדרות'); shot('125-settings')

if mode == 'keys':
    # הכול במקשים: התחלה, ביטול, וזמן בלי שעות
    prefs(welcomed=True, keyed=True)
    start()
    to("סדר ג'"); time.sleep(1); shot('126-today'); expect('יעד 1:30', 'כרטיס גמיש'); expect('תפריט, רישום זמן', 'רמז במקשים')
    key('ok'); time.sleep(1); shot('127-started'); expect('בלימוד מ-12:2', 'התחלה')  # שורת הביטול מעל המסך, והמקש 0 פועל בלעדיה
    key('0'); time.sleep(1); expect('עוד לא נרשם היום', 'ביטול ההתחלה')
else:
    tap('היום'); time.sleep(1)
    reveal('רישום זמן'); shot('126-today'); expect('יעד 1:30', 'כרטיס גמיש')
    b = find("סדר ג'")
    press('התחלתי'); time.sleep(1); shot('127-started'); expect('בלימוד מ-12:2', 'התחלה')
    tap('ביטול'); time.sleep(1); expect('עוד לא נרשם היום', 'ביטול ההתחלה')

# התזכורת: אין שעת התחלה, ולכן בשעה שנבחרה, והכפתור פותח את הרישום
sh('input keyevent 3')
clock('212950')
time.sleep(25)
shot('128-reminder')
if mode == 'keys':
    expect('עוד לא נרשם לימוד היום', 'תזכורת גמישה'); expect('לא למדתי', 'תזכורת גמישה')
    focus('רישום', 'תזכורת גמישה')
    key('ok')
else:
    sh('cmd statusbar expand-notifications'); time.sleep(2); shot('128-notification')
    expect('עוד לא נרשם לימוד היום', 'תזכורת גמישה')
    tap('רישום')
    sh('cmd statusbar collapse')
time.sleep(2)
shot('129-form'); expect('רישום זמן לימוד', 'הרישום מהתזכורת'); expect('לא למדתי', 'הרישום מהתזכורת')
if mode == 'keys':
    focus('רישום זמן לימוד', 'הרישום מהתזכורת')
    key('ok'); time.sleep(1); shot('130-duration'); expect('כמה זמן למדת', 'משך'); key('ok')
    time.sleep(1); expect('למדת 1:30 שעות', 'משך'); shot('131-filled')
    walk('שמירה', 'רישום גמיש'); key('ok')
else:
    tap('רישום זמן לימוד'); time.sleep(1); shot('130-duration'); expect('כמה זמן למדת', 'משך'); tap('אישור')
    time.sleep(1); expect('למדת 1:30 שעות', 'משך'); shot('131-filled'); press('שמירה')
time.sleep(1)
start()
if mode == 'touch':
    tap('היום')
time.sleep(1)
reveal('היעד הושלם'); shot('132-done')
if mode == 'keys':
    # תפריט: רישום זמן שמצטרף
    prefs(welcomed=True, keyed=True)
    start()
    key('up', 'up'); to("סדר ג'"); time.sleep(1); shot('133-focus')
    key('menu'); time.sleep(1); shot('133-menu'); expect("רישום זמן לסדר ג'", 'תפריט היום'); key('back')

# שבת שעברה, והעוזר
start()
link('opened', 'open', screen='EDIT_DAY', seder='c', date='2026-12-19')
time.sleep(2); shot('134-shabbat'); expect('שבת', 'רישום של שבת'); expect('עוד לא נרשם כלום', 'רישום של שבת')
press('רישום לפי שעות'); time.sleep(1); shot('135-from'); expect('שעת ההתחלה', 'לפי שעות'); tap('אישור'); time.sleep(1); expect('שעת הסיום', 'לפי שעות'); tap('אישור'); time.sleep(1)
shot('136-hours'); expect('למדת שעה', 'לפי שעות'); expect('30 דקות פחות מהיעד', 'חוסר ביעד')
low('שמירה'); time.sleep(1)
link(['"flexible":true', '"start":""'], 'sedarim')
link(['ok=true', 'minutes=30', 'total=90'], 'add', seder='c', minutes=30, date='2026-12-19')
link(['ok=true', 'what=add'], 'undo')
link(['ok=false', 'code=not_flexible'], 'add', seder='a', minutes=30)
link(['ok=false', 'code=flexible'], 'arrive', seder='c', late_minutes=10, date='2026-12-18')

# יעד לשבוע, החודש והסיכום
start()
if mode == 'touch':
    tap('הגדרות'); time.sleep(1)
else:
    prefs(welcomed=True, keyed=True); start(); key('star'); time.sleep(1)
press("סדר ג'"); time.sleep(1)
press('יעד'); time.sleep(1); tap('יעד לכל שבוע'); time.sleep(1); shot('137-week-wheels'); tap('אישור'); time.sleep(1)
expect('3:00 שעות בשבוע', 'יעד שבועי'); shot('138-week-seder')
save_seder()
if mode == 'keys':
    prefs(welcomed=True, keyed=True); start(); key('pound')
else:
    tap('היום'); time.sleep(1); tap('החודש')
time.sleep(1); shot('139-month'); reveal('השבוע')
if mode == 'keys':
    key('pound')
else:
    tap('סיכום')
time.sleep(1); shot('140-summary')
reveal('חיסורים'); shot('141-summary-facts')
print(sh(f"run-as {PKG} sh -c 'cat files/data.json'")[:1500])

# מחיקת סדר שיש בו רישומים: עם אזהרה, והביטול בתפריט מחזיר הכול
def to_settings():
    if mode == 'keys':
        prefs(welcomed=True, keyed=True); start(); key('star'); time.sleep(1)
    else:
        start(); tap('הגדרות'); time.sleep(1)


def saved():
    return json.loads(sh(f"run-as {PKG} sh -c 'cat files/data.json'"))


def kept(where, want):
    d = saved()
    has = 'c' in [x['id'] for x in d['seders']], '"c"' in json.dumps(d['days'])
    print('SEDER C', where, has)
    if has != (want, want):
        errors.append(f'{where}: {has}')


to_settings(); press("סדר ג'"); time.sleep(1)
reveal('מחיקת הסדר'); shot('142-delete-row'); expect('רישומים שלו', 'שורת המחיקה')
press('מחיקת הסדר'); time.sleep(1); shot('143-delete-ask'); expect('הפסקת הסדר', 'שאלת המחיקה')
if mode == 'keys':
    focus('ביטול', 'שאלת המחיקה')
tap('ביטול'); time.sleep(1); kept('ביטול בשאלה', True)
press('מחיקת הסדר'); time.sleep(1); tap('מחיקה'); time.sleep(2)
shot('144-deleted'); refuse("סדר ג'", 'הגדרות אחרי מחיקה'); kept('אחרי מחיקה', False)
key('menu') if mode == 'keys' else tap('תפריט')
time.sleep(1); shot('145-undo-delete'); tap('ביטול המחיקה'); time.sleep(2)
reveal("סדר ג'"); shot('146-back'); kept('ביטול המחיקה מהתפריט', True)
press("סדר ג'"); time.sleep(1); press('מחיקת הסדר'); time.sleep(1); tap('מחיקה'); time.sleep(2); kept('מחיקה שנייה', False)
if mode == 'keys':
    prefs(welcomed=True, keyed=True); start()
else:
    tap('היום'); time.sleep(1)
shot('147-today-after'); expect("סדר ב'", 'היום אחרי מחיקה'); refuse("סדר ג'", 'היום אחרי מחיקה')
clock('122000')

if mode == 'touch':
    # תהליך אחר: root עובר, ו-shell בלי ההרשאה נדחה
    u = 'content call --uri content://il.ozerishi.sedarim.link --method '
    a = sh(u + 'info'); print('CONTENT root', a)
    if 'ok=true' not in a:
        errors.append('חיבור מתהליך אחר: ' + a[:200])
    a = sh(f"su shell {u}info"); print('CONTENT shell', a)
    if 'ok=true' in a or 'ermission' not in a:
        errors.append('חיבור בלי הרשאה לא נדחה: ' + a[:200])

if mode == 'keys':
    sh('wm density 160')
    time.sleep(8)
    demo()
    clock('122000')
    start()
    shot('60-dense-today')
    key('pound'); shot('61-dense-month')
    key('pound'); shot('62-dense-summary')
    key('pound'); shot('63-dense-settings')
else:
    sh('cmd uimode night yes')
    time.sleep(2)
    demo()
    clock('122000')
    start()
    shot('60-dark-today')
    tap('החודש'); shot('61-dark-month')
    tap('סיכום'); shot('62-dark-summary')

if release:
    print('RELEASE', adb('install', '-r', release))
    print(sh(f'dumpsys package {PKG} | grep -E "versionName|versionCode|flags=\\["'))
    sh('input keyevent 82')
    start()
    time.sleep(3)
    shot('90-release-over')
    expect("סדר א'", 'עדכון מעל גרסה קודמת')
    if 'DEBUGGABLE' in sh(f'dumpsys package {PKG} | grep "flags=\\["'):
        errors.append('גרסת release עם DEBUGGABLE')
    adb('uninstall', PKG)
    print(adb('install', release))
    start()
    time.sleep(3)
    shot('91-release-fresh')
    expect('9:00', 'התקנה נקייה של release')
    # עדכון מעל הגרסה הציבורית 1.3, עם רישום שנעשה בה
    import urllib.request
    urllib.request.urlretrieve('https://github.com/YairDaniel11/shmirat-sedarim-android/releases/download/v1.3/shmirat-sedarim.apk', '/tmp/public.apk')
    adb('uninstall', PKG)
    print('PUBLIC', adb('install', '/tmp/public.apk'))
    if SDK >= 33:
        sh(f'pm grant {PKG} android.permission.POST_NOTIFICATIONS')
    clock('122000')
    start()
    key('down', 'right', 'ok') if mode == 'keys' else tap('מתאים לי')
    time.sleep(1)
    key('ok') if mode == 'keys' else tap('הגעתי')
    time.sleep(1)
    expect('בפנים מ-12:2', 'רישום בגרסה 1.3')
    print(sh(f'dumpsys package {PKG} | grep versionName'))
    print('UPDATE', adb('install', '-r', release))
    print(sh(f'dumpsys package {PKG} | grep versionName'))
    start()
    time.sleep(3)
    shot('92-update-from-public')
    expect('בפנים מ-12:2', 'הרישום נשמר אחרי העדכון')

log = adb('logcat', '-d', '-v', 'time')
print('\n'.join(l for l in log.splitlines() if 'Sedarim' in l))
if SDK >= 34:
    print(sh(f'dumpsys vibrator_manager | grep {PKG} | tail -4')[:3000])
    if 'רטט בלבד' not in log:
        errors.append('מצב שקט: לא נרשם רטט בלבד')
open(f'{out}/logcat.txt', 'w', encoding='utf8').write('\n'.join(l for l in log.splitlines() if 'edarim' in l or 'AndroidRuntime' in l))
# רק קריסה של האפליקציה: מסך הבית של 4.4 המדומה קורס לפעמים לבד
if any(f'Process: {PKG}' in x[:400] for x in log.split('FATAL EXCEPTION')[1:]):
    errors.append('קריסה')
    print(log[log.find('FATAL EXCEPTION') - 200:][:4000])
print(sh('cat /sdcard/Ozer/sedarim-log.txt') if SDK < 29 else '')
print('ERRORS', errors)
sys.exit(1 if errors else 0)
