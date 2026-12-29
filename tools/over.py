#!/usr/bin/env python3
"""הקובץ הסופי מעל קובץ הבדיקה הציבורי: מותקן, הרישומים נשארים, ובמסך "אודות" רק שם הגרסה. ארגומנטים: הציבורי, הסופי, שם הגרסה."""
import os, re, subprocess, sys, time, xml.etree.ElementTree as ET

old, new, version = sys.argv[1:4]
PKG = 'il.ozerishi.sedarim'


def adb(*a):
    return subprocess.run(['adb', *a], stdout=subprocess.PIPE, stderr=subprocess.STDOUT, timeout=200).stdout.decode('utf8', 'replace').replace('\r', '')


def sh(c):
    return adb('shell', c)


def nodes():
    for _ in range(5):
        sh('uiautomator dump /data/local/tmp/u.xml')
        t = sh('cat /data/local/tmp/u.xml')
        i = t.find('<?xml')
        try:
            return [n for n in ET.fromstring(t[i:].strip()).iter('node') if n.get('text')]
        except ET.ParseError:
            time.sleep(1)
    return []


def text():
    return ' | '.join(n.get('text') for n in nodes())


def tap(t):
    for n in nodes():
        if t in n.get('text'):
            b = [int(x) for x in re.findall(r'\d+', n.get('bounds'))]
            sh(f'input tap {(b[0] + b[2]) // 2} {(b[1] + b[3]) // 2}')
            time.sleep(1.5)
            return True
    return False


def need(ok, what):
    print('ok' if ok else 'FAILED', what)
    if not ok:
        sys.exit(1)


def installed():
    return re.search(r'versionName=(.*)', sh(f'dumpsys package {PKG}')).group(1).strip()


adb('root')
time.sleep(3)
adb('wait-for-device')
sh('date -s 20261223.122000')
sh('input keyevent 82')
need('Success' in adb('install', old), 'התקנת הקובץ הציבורי')
print('הציבורי:', installed())
sh(f'am start -n {PKG}/.MainActivity')
time.sleep(4)
sh(f'am force-stop {PKG}')
# הנתונים לדוגמה נכתבים כשהקובץ הישן מותקן
adb('push', os.path.join(os.path.dirname(os.path.abspath(__file__)), 'demo.json'), '/data/local/tmp/demo.json')
sh('chmod 644 /data/local/tmp/demo.json')
print(sh(f"run-as {PKG} sh -c 'cat /data/local/tmp/demo.json > files/data.json; ls -l files'"))
need('Success' in adb('install', '-r', new), 'התקנת הסופי מעליו')
need(installed() == version, f'הגרסה המותקנת היא {version}')
sh(f'am start -n {PKG}/.MainActivity')
time.sleep(4)
t = text()
need('9:06' in t, 'הרישומים נשארו: ' + t[:200])
# כוכבית עוברת מהיום להגדרות. המקש הראשון רק יוצא ממצב מגע
sh('input keyevent 20')
time.sleep(1)
sh('input keyevent 17')
time.sleep(2)
need('הוספת סדר' in text(), 'מסך ההגדרות: ' + text()[:120])
for _ in range(14):
    if any('אודות' == n.get('text') for n in nodes()):
        break
    sh('input swipe 120 240 120 90 300')
    time.sleep(1)
sh('input swipe 120 240 120 90 300')
time.sleep(1)
t = text()
need(f'גרסה \u200e{version}\u200e' in t and '(' not in t, 'בהגדרות: ' + t[-120:])
tap('אודות')
t = text()
need(f'גרסה \u200e{version}\u200e' in t and '(' not in t, 'באודות: ' + t[:160])
