import subprocess, re, time, xml.etree.ElementTree as ET
OUT = 'emu-out'
n = [0]
log = open(OUT + '/steps.txt', 'w')
def sh(*a):
    return subprocess.run(['adb'] + list(a), capture_output=True, text=True).stdout
def dump():
    sh('shell', 'uiautomator', 'dump', '/sdcard/ui.xml')
    x = sh('exec-out', 'cat', '/sdcard/ui.xml')
    try:
        return ET.fromstring(x)
    except Exception:
        return None
def shot(name):
    n[0] += 1
    f = '%s/%02d-%s.png' % (OUT, n[0], name)
    open(f, 'wb').write(subprocess.run(['adb', 'exec-out', 'screencap', '-p'], capture_output=True).stdout)
    t = dump()
    if t is not None:
        texts = [(e.get('text') or e.get('content-desc') or '') for e in t.iter('node')]
        open('%s/%02d-%s.txt' % (OUT, n[0], name), 'w').write('\n'.join(x for x in texts if x))
def find(t, sub):
    if t is None: return None
    for e in t.iter('node'):
        if sub in (e.get('text') or '') or sub in (e.get('content-desc') or ''):
            m = re.findall(r'\d+', e.get('bounds'))
            x1, y1, x2, y2 = map(int, m)
            return (x1 + x2) // 2, (y1 + y2) // 2
    return None
def tap(sub, wait=3):
    for _ in range(3):
        p = find(dump(), sub)
        if p:
            sh('shell', 'input', 'tap', str(p[0]), str(p[1]))
            log.write('tapped %s\n' % sub); log.flush()
            time.sleep(wait)
            return True
        time.sleep(1)
    log.write('NOT FOUND %s\n' % sub); log.flush()
    return False
shot('start')
for s in ('Allow', 'السماح', 'OK', 'موافق'):
    find(dump(), s) and tap(s)
shot('main')
tap('Download') or tap('التنزيلات')
shot('download-folder')
if tap('test.apk'):
    shot('apk-dialog')
    if tap('عرض'):
        shot('view-opened')
        tap('تجميع')
        shot('after-build-tap')
        for s in ('توقيع APK', 'توقيع'):
            if tap(s, 20):
                shot('after-sign')
                break
shot('end')
