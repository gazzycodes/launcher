"""The move from the real build 13 to today's release build, done and judged from outside, as a person with two hands and two eyes would. move.py <api> <old apk> <new apk> <folder for pictures>"""
import html, json, os, re, subprocess, sys, time
api, old_apk, new_apk, shots = int(sys.argv[1]), sys.argv[2], sys.argv[3], sys.argv[4]; OLD, NEW = 'com.uruj.launcher', 'com.urujlabs.unplain'; os.makedirs(shots, exist_ok=True); bad = []; count = 0
def adb(*a): return subprocess.run(['adb', *a], capture_output=True, text=True, timeout=180).stdout
def sh(c): return adb('shell', c).strip()
def shot(n):
    global count; count += 1
    with open(f'{shots}/{count:02d}-{n}.png', 'wb') as f: subprocess.run(['adb', 'exec-out', 'screencap', '-p'], stdout=f)
def check(ok, what):
    print(('ok: ' if ok else 'FAIL: ') + what, flush=True)
    if not ok: bad.append(what); shot('bad-' + re.sub('[^a-z]', '', what.lower())[:24])
class Node:
    def __init__(s, a): s.a = a; s.id = a.get('resource-id', ''); s.text = a.get('text', ''); s.desc = a.get('content-desc', ''); s.pkg = a.get('package', ''); s.box = [int(x) for x in re.findall(r'\d+', a['bounds'])]
    def tap(s): sh(f'input tap {(s.box[0] + s.box[2]) // 2} {(s.box[1] + s.box[3]) // 2}'); time.sleep(1.6)
def nodes():
    for _ in range(6):
        sh('rm -f /sdcard/u.xml; uiautomator dump /sdcard/u.xml'); x = sh('cat /sdcard/u.xml')
        if '<node' in x: return [Node({k: html.unescape(v) for k, v in re.findall(r'([\w-]+)="([^"]*)"', t)}) for t in re.findall(r'<node [^>]*>', x)]
        time.sleep(1)
    return []
W, H = [int(x) for x in re.findall(r'(\d+)x(\d+)', sh('wm size'))[-1]]
def find(id=None, text=None, pkg=None): return next((n for n in nodes() if (id is None or n.id == id) and (text is None or re.fullmatch(text, n.text, re.I | re.S)) and (pkg is None or n.pkg == pkg) and n.box[2] > n.box[0] and n.box[3] > n.box[1]), None) # what lies out of sight has no size
def see(id=None, text=None, pkg=None, s=14):
    end = time.time() + s
    while True:
        n = find(id, text, pkg)
        if n or time.time() > end: return n
        time.sleep(.5)
def need(**k):
    n = see(**k)
    if not n: shot('missing'); print('FAIL: not on screen:', k, 'but', sorted({x.id or x.text for x in nodes()} - {''})[:40]); sys.exit(1)
    return n
def down(id, pkg=None):
    for _ in range(16):
        n = find(id, None, pkg)
        if n and 0 < n.box[3] < H * .9:
            time.sleep(1); m = find(id, None, pkg) # it may still have been gliding
            return m or n
        sh(f'input swipe {W // 2} {int(H * .68)} {W // 2} {int(H * .42)} 400'); time.sleep(.6)
    shot('missing'); print('FAIL: can\'t be scrolled to:', id); sys.exit(1)
def leave(id, pkg=None):
    """Presses something that opens a window of Android's. A press right after a scroll can be lost on a slow phone, so it is tried again."""
    focus = lambda: sh('dumpsys window | grep mCurrentFocus | head -1'); was = focus()
    for _ in range(3):
        n = down(id, pkg); shot('press'); print('pressing', id, n.box, flush=True); n.tap()
        for _ in range(8):
            if focus() != was and 'null' not in focus(): time.sleep(1); return
            time.sleep(.6)
        m = find(id, None, pkg); shot('pressed'); print('pressed once more:', id, m and m.box, sh('logcat -d -t 400 -v brief | grep -E "ActivityManager|ActivityTaskManager|Input" | tail -5'), flush=True)
def home(): sh('input keyevent HOME'); time.sleep(2.2)
def pick(name):
    time.sleep(1.5); n = see(text=re.escape(name) + '|' + re.escape(name.rsplit('.', 1)[0])); shot('picker')
    if not n: print('FAIL: the picker has no', name, sorted({x.text for x in nodes()} - {''})[:40]); sys.exit(1)
    n.tap(); time.sleep(2)
def save(pkg, name):
    """Saves a backup through the app's own settings, and brings the file here."""
    sh(f'rm -f /sdcard/Download/{name}'); home(); sh(f'am start -n {pkg}/{pkg}.MainActivity'); time.sleep(2.5); need(id='Apps', pkg=pkg).tap(); need(id='Settings', pkg=pkg).tap(); leave('Save a backup', pkg); time.sleep(1.5); need(text='save').tap(); time.sleep(2); return json.loads(sh(f'cat /sdcard/Download/{name}'))
def overlays(p): return sum(1 for w in sh('dumpsys window windows').split('Window #') if f'package={p} ' in w and 'ty=APPLICATION_OVERLAY' in w and 'mHasSurface=true' in w)
def default(): return sh('cmd package resolve-activity --brief -c android.intent.category.HOME -a android.intent.action.MAIN').split('\n')[-1].split('/')[0]
for s in ('secure immersive_mode_confirmations confirmed', 'global heads_up_notifications_enabled 0'): sh('settings put ' + s)
sh('rm -f /sdcard/Download/unplain-backup*')

print('--- build 13 as people have it ---'); print(adb('install', old_apk)); sh(f'appops set {OLD} SYSTEM_ALERT_WINDOW allow'); sh(f'cmd package set-home-activity {OLD}/.MainActivity'); home(); time.sleep(4); shot('first-start')
if find(id='start'): need(id='Go on').tap()
for _ in range(12):
    if find(id='Skip to the dials'): need(id='Skip to the dials').tap()
    elif find(id='Later'): need(id='Later').tap()
    elif find(id='Done'): need(id='Done').tap()
    elif find(id='Skip'): need(id='Skip').tap()
    else: break
home(); first = save(OLD, 'unplain-backup.json'); k = first['home']; print('starts with', len(k), 'apps')
rich = dict(first); rich.update({'home': [k[0], 'folder:1'] + k[4:9], 'folders': {'folder:1': {'name': 'Daily', 'apps': [k[1], k[2]]}}, 'hidden': [k[3]], 'own': {k[0]: {'label': 'Mine', 'color': 2}}, 'scenes': [{'id': 's1', 'name': 'Night', 'look': {'d': 4, 'e': 22, 's': 66, 'seed': 3, 'pins': {'palette': 1}}, 'from': 180, 'to': 181}], 'clockColor': 3394730})
p = dict(rich.get('prefs', {})); p.update({'edge': True, 'edgeAt': 62, 'edgeItems': [k[0], 'tool:torch'], 'ring': True, 'ringKind': 3, 'ringColor': 16746496, 'badges': 1, 'clock24': True, 'lights': True, 'gestures': {**{'up': 'apps', 'down': 'notifications', 'double': 'lock', 'left': 'board', 'right': 'none', 'hold': 'style', 'clock': 'alarms'}, 'right': 'search'}, 'met': sorted(set(p.get('met', [])) | {'guide', 'news13', 'pay', 'ring', 'edge', 'apps', 'board', 'dials', 'shade'})}); rich['prefs'] = p
open('/tmp/rich.json', 'w').write(json.dumps(rich)); adb('push', '/tmp/rich.json', '/sdcard/Download/rich.json'); sh('am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Download/rich.json'); home(); need(id='Apps', pkg=OLD).tap(); need(id='Settings', pkg=OLD).tap(); leave('Load a backup', OLD)
pick('rich.json'); home(); shot('old-home'); was = None

print('--- today\'s build beside it ---'); print(adb('install', new_apk)); check(f'package:{OLD}\n' in adb('shell', 'pm list packages') + '\n' and NEW in adb('shell', 'pm list packages'), 'both are on the phone'); check(overlays(OLD) > 0, 'build 13 draws its ring and panel'); sh(f'am start -n {NEW}/.MainActivity'); time.sleep(4); check(see(id='move') is not None, 'it finds the old Unplain by itself'); shot('bring')
need(id='Make it my home screen').tap(); time.sleep(1.5); shot('question')
if api >= 29:
    l = [n for n in nodes() if n.text == 'Unplain']; cur = find(text='Current default.*'); mine = max(l, key=lambda n: abs(n.box[1] - cur.box[1]) if cur else 0); mine.tap(); (find(id='android:id/button1') or need(text='Set as default')).tap(); time.sleep(2)
else: sh(f'cmd package set-home-activity {NEW}/.MainActivity')
home(); check(default() == NEW, 'it is the home screen: ' + default()); check(see(id='move') is not None, 'Home leads back to the page')
leave('Open the old Unplain'); time.sleep(2); need(id='Apps', pkg=OLD).tap(); need(id='Settings', pkg=OLD).tap(); sh('rm -f /sdcard/Download/unplain-backup.json'); leave('Save a backup', OLD); time.sleep(1.5); need(text='save').tap(); time.sleep(2); was = json.loads(sh('cat /sdcard/Download/unplain-backup.json')); home(); need(id='move'); leave('Pick the backup'); pick('unplain-backup.json'); check(see(id='came') is not None, 'the setup came over'); shot('came')
# broken off right here
sh(f'am force-stop {NEW}'); home(); time.sleep(2); check(see(id='hint') is not None, 'after a stop in the middle, home says how to go on'); shot('home'); check(any(n.desc.startswith('Daily') for n in nodes()) and any(n.desc.startswith('Mine') for n in nodes()), 'the folder and the renamed app are there')
need(id='Go on').tap(); down("It's all there").tap(); home(); sh(f'appops set {NEW} SYSTEM_ALERT_WINDOW allow'); sh(f'am start -n {NEW}/.MainActivity'); time.sleep(1.5); check(overlays(NEW) == 0, 'ours rest while the old one is here')
need(id='Apps', pkg=NEW).tap(); need(id='App or command').tap(); sh('input text old%sunplain'); time.sleep(1.5); check(any('Old Unplain' in (n.text + n.desc) for n in nodes()), 'the app list calls the other one Old Unplain'); shot('list'); home()
if find(id='hint'): need(id='Go on').tap()
else: need(id='Apps', pkg=NEW).tap(); need(id='Settings', pkg=NEW).tap(); need(id='Finish moving').tap()
leave('Remove the old one'); time.sleep(1.5); shot('android-asks'); (find(id='android:id/button1') or need(text='ok|uninstall')).tap(); time.sleep(6); check(OLD + '\n' not in adb('shell', 'pm list packages') + '\n', 'the old one is gone'); shot('gone'); check(overlays(NEW) > 0, 'ring and panel start at once'); home(); shot('home-after'); check(default() == NEW, 'home is still ours')
got = save(NEW, 'unplain-backup.json')
def same(at, a, b):
    if at in ('.version', '.prefs.met'): return [] if at == '.version' or set(a) <= set(b or []) else [f'{at} lost {set(a) - set(b or [])}']
    if isinstance(a, dict): return sum((same(f'{at}.{x}', v, (b or {}).get(x)) for x, v in a.items()), [])
    return [] if a == b else [f'{at} was {a} and is {b}']
d = same('', was, got); check(not d, f'the backup of both is the same, {len(json.dumps(was))} letters' + ''.join('\n  ' + x for x in d[:10]))
time.sleep(12); sh('sync'); adb('reboot'); adb('wait-for-device')
for _ in range(90):
    if sh('getprop sys.boot_completed') == '1': break
    time.sleep(2)
time.sleep(14); sh('wm dismiss-keyguard'); home(); check(see(id='Apps', pkg=NEW, s=40) is not None, 'home after a restart'); shot('restarted'); check(any(n.desc.startswith('Daily') for n in nodes()), 'with the setup on it')
# and the build again over itself, as the next update will come
print(adb('install', '-r', new_apk)); time.sleep(3); home(); check(see(id='Apps', pkg=NEW) is not None and any(n.desc.startswith('Daily') for n in nodes()), 'an update over it keeps everything')
print(f'{len(bad)} wrong'); sys.exit(len(bad) > 0)
