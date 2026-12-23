#!/usr/bin/env python3
"""תזכורת כשהמסך כבוי, באנדרואיד 4.4. נעילת ערות של הליבה משאירה את החיבור פעיל כשהמסך כבה. ארגומנטים: apk, תיקיית פלט."""
import os, subprocess, sys, time

apk, out = sys.argv[1:3]
PKG = 'il.ozerishi.sedarim'
os.makedirs(out, exist_ok=True)


def adb(*a):
    return subprocess.run(['adb', *a], stdout=subprocess.PIPE, stderr=subprocess.STDOUT, timeout=60).stdout.decode('utf8', 'replace').replace('\r', '')


def sh(cmd):
    return adb('shell', cmd)


def clock(hms):
    sh(f'date -s 20261223.{hms}')
    sh('am broadcast -a android.intent.action.TIME_SET')


def state():
    return ' '.join(sh("dumpsys power | grep -E 'mWakefulness=|mScreenOn='").split())


adb('root')
time.sleep(3)
adb('wait-for-device')
sh('settings put global auto_time 0; settings put global auto_time_zone 0; setprop persist.sys.timezone Asia/Jerusalem; service call alarm 3 s16 Asia/Jerusalem')
sh('echo sedarim > /sys/power/wake_lock')
print('wake_lock', sh('cat /sys/power/wake_lock'))
print(adb('install', '-r', apk))
sh('input keyevent 82')
clock('155800')
sh(f'am start -n {PKG}/.MainActivity')
time.sleep(4)
sh(f'am force-stop {PKG}')
adb('push', os.path.join(os.path.dirname(__file__), 'demo.json'), '/data/local/tmp/demo.json')
sh('chmod 644 /data/local/tmp/demo.json')
sh(f"run-as {PKG} sh -c 'cat /data/local/tmp/demo.json > files/data.json'")
clock('155935')
sh(f'am start -n {PKG}/.MainActivity')
time.sleep(4)
sh('input keyevent 3')
print('ON ', sh('date +%H:%M:%S').strip(), state())
sh('input keyevent 26')
off = on = False
for _ in range(30):
    time.sleep(1)
    t, s = sh('date +%H:%M:%S').strip(), state()
    print(t, s)
    if t < '16:00:00' and 'Asleep' in s:
        off = True
    if t >= '16:00:00' and 'Awake' in s:
        on = True
        break
time.sleep(2)
sh('screencap -p /data/local/tmp/s.png')
adb('pull', '/data/local/tmp/s.png', f'{out}/92-screen-off.png')
print(sh('cat /sdcard/Ozer/sedarim-log.txt')[-300:])
print('SCREEN OFF BEFORE:', off, '| REMINDER WOKE IT:', on)
sys.exit(0 if off and on else 1)
