#!/usr/bin/env python3
"""A virtual phone, to try the display before a new version reaches the real one.

    tools/virtual_phone.py create         download Android 16 and create the phone (once; about 6 GB on disk)
    tools/virtual_phone.py start          turn it on, without a window, and wait until it is ready
    tools/virtual_phone.py install        build the app and install it, already set up
    tools/virtual_phone.py check          use it as a person would, and say what fails
    tools/virtual_phone.py shot out.png   save what is on its screen
    tools/virtual_phone.py stop           turn it off
    tools/virtual_phone.py delete         remove it (its Android image stays: other phones may use it)

The screen of the desk phone (Xiaomi 13T) with half the pixels per side, as its graphics are drawn by the processor, and
plain Android: what HyperOS adds (autostart, its installer) can only be tried on the real one. Home, GitHub and the
calendar are played by this script, with made-up data.
"""
import html
import http.server
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import threading
import time
from datetime import datetime
from pathlib import Path
from zoneinfo import ZoneInfo

NAME = 'desktest36'
IMAGE = 'system-images;android-36;google_apis;x86_64'
DEVICES = Path(os.environ.get('ANDROID_AVD_HOME', '~/.android/avd')).expanduser()
PORT = 5584
HOME_PORT = 8390   # also in app/src/virtualPhone/res/values/config.xml
SERIAL = f'emulator-{PORT}'
APP = 'it.achar0.desk'
ROOT = Path(__file__).resolve().parent.parent
APK = ROOT / 'app/build/outputs/apk/virtualPhone/app-virtualPhone.apk'
NEXT_APK, NEXT = ROOT / 'app/build/virtual-phone/next.apk', 9999   # the same app with a higher version, for the update


# ---- The Android SDK and the phone ----

def first_dir(*candidates):
    for c in candidates:
        if c and Path(c).expanduser().is_dir():
            return Path(c).expanduser()
    return None


def sdk():
    """The Android SDK that holds the phone's image, or else the one to download it into."""
    candidates = [os.environ.get('ANDROID_HOME'), '~/.local/share/android-sdk', '~/Android/Sdk', '~/Library/Android/sdk']
    found = [Path(c).expanduser() for c in candidates if c and (Path(c).expanduser() / 'cmdline-tools').is_dir()]
    if not found:
        sys.exit('No Android SDK with its command-line tools: set ANDROID_HOME to one.')
    return next((s for s in found if (s / IMAGE.replace(';', '/')).is_dir()), found[0])


def environment():
    """For the Android tools, which otherwise disagree on where the SDK and the virtual devices are."""
    java = os.environ.get('JAVA_HOME') or first_dir('/usr/lib/jvm/java-21-openjdk', '/usr/lib/jvm/java-17-openjdk')
    return dict(os.environ, ANDROID_HOME=str(sdk()), ANDROID_SDK_ROOT=str(sdk()), ANDROID_AVD_HOME=str(DEVICES),
                **({'JAVA_HOME': str(java)} if java else {}))


def sdk_tool(name, *args):
    """sdkmanager or avdmanager."""
    tool = sorted(sdk().glob('cmdline-tools/*/bin/' + name))[-1]
    subprocess.run([tool, *args], env=environment(), check=True, input=b'no\n')   # no custom hardware


def adb(*args, check=True, binary=False, timeout=60):
    done = subprocess.run([sdk() / 'platform-tools/adb', '-s', SERIAL, *map(str, args)], timeout=timeout,
                          stdin=subprocess.DEVNULL, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
    out = done.stdout if binary else done.stdout.decode(errors='replace').replace('\r', '').strip()
    if check and done.returncode:
        sys.exit(f"adb {' '.join(map(str, args))}: {out}")
    return out


def sh(command, **kw):
    return adb('shell', command, check=False, **kw)


def wait_for(condition, seconds):
    """True as soon as the condition holds, False when the time is over."""
    end = time.monotonic() + seconds
    while time.monotonic() < end:
        if condition():
            return True
        time.sleep(0.4)
    return bool(condition())


def create():
    DEVICES.mkdir(parents=True, exist_ok=True)
    sdk_tool('sdkmanager', 'platform-tools', 'emulator', IMAGE)
    sdk_tool('avdmanager', 'create', 'avd', '--name', NAME, '--package', IMAGE, '--device', 'pixel', '--force')
    config = DEVICES / f'{NAME}.avd/config.ini'
    ours = {'hw.ramSize': '2048', 'hw.lcd.width': '610', 'hw.lcd.height': '1356', 'hw.lcd.density': '220',
            'hw.keyboard': 'yes', 'disk.dataPartition.size': '3G'}
    kept = [line for line in config.read_text().splitlines() if line.split('=')[0].strip() not in (*ours, 'skin.name', 'skin.path')]
    config.write_text('\n'.join([*kept, *(f'{k}={v}' for k, v in ours.items()), 'skin.name=610x1356', 'skin.path=_no_skin', '']))


def start():
    if sh('getprop sys.boot_completed') != '1':
        log = open(Path(tempfile.gettempdir()) / 'virtual-phone.log', 'w')
        subprocess.Popen([sdk() / 'emulator/emulator', '-avd', NAME, '-port', str(PORT), '-no-window', '-no-audio',
                          '-no-boot-anim', '-no-snapshot', '-gpu', 'swangle'],   # plain SwiftShader dies on the weather's sky
                         env=environment(), stdin=subprocess.DEVNULL, stdout=log, stderr=log, start_new_session=True)
        if not wait_for(lambda: sh('getprop sys.boot_completed') == '1', 300):
            sys.exit(f'The virtual phone did not start: see {log.name}')
    adb('root')   # to write the app's settings
    adb('wait-for-device')
    print('The virtual phone is on.')


def stop():
    adb('emu', 'kill', check=False)
    print('The virtual phone is off.')


def delete():
    stop()
    sdk_tool('avdmanager', 'delete', 'avd', '--name', NAME)


# ---- The app ----

def build(version=None):
    env = environment() | ({'DESK_VERSION_CODE': str(version)} if version else {})
    subprocess.run(['./gradlew', 'assembleVirtualPhone', '-q', '--console=plain'], cwd=ROOT, env=env, check=True)


def install():
    build(NEXT)
    NEXT_APK.parent.mkdir(parents=True, exist_ok=True)
    shutil.copy(APK, NEXT_APK)
    build()
    clean_install()
    print('The app is on the virtual phone.')


def clean_install():
    """As install leaves it, whatever the last check did (it updates the app to version 9999)."""
    adb('uninstall', APP, check=False)
    adb('install', APK, timeout=180)
    adb('emu', 'sensor', 'set', 'light', '200')
    sh('settings put global auto_time 0; settings put secure immersive_mode_confirmations confirmed; '
       'settings put system screen_off_timeout 600000; cmd alarm set-timezone Europe/Rome; '
       f'pm grant {APP} android.permission.READ_CALENDAR; appops set {APP} REQUEST_INSTALL_PACKAGES allow; '
       f'appops set {APP} SYSTEM_ALERT_WINDOW allow')
    set_up()


def set_up():
    """Its settings, as if typed: Home's address and token. The autostart line, tapped."""
    version, data = installed(), f'/data/data/{APP}'
    prefs = (f'<map><string name="url">http://10.0.2.2:{HOME_PORT}</string><string name="token">made-up</string>'
             f'<int name="seen_version" value="{version}" /></map>')
    sh(f"am force-stop {APP}; mkdir -p {data}/shared_prefs; echo '{prefs}' > {data}/shared_prefs/desk.xml; "
       f'chown -R $(stat -c %u:%g {data}) {data}/shared_prefs; restorecon -R {data}/shared_prefs')


def installed():
    match = re.search(r'versionCode=(\d+)', sh(f'dumpsys package {APP}'))
    return int(match[1]) if match else 0


# ---- What a person does and sees ----

def open_app():
    sh(f'input keyevent KEYCODE_WAKEUP; wm dismiss-keyguard; am start -n {APP}/.MainActivity')


def in_front(name=APP):
    return name in sh('dumpsys window | grep mCurrentFocus')


def nodes():
    """What can be read on the screen, and where."""
    dump = sh('uiautomator dump /data/local/tmp/screen.xml >/dev/null 2>&1 && cat /data/local/tmp/screen.xml')
    return [(html.unescape(m[1]), (int(m[2]) + int(m[4])) // 2, (int(m[3]) + int(m[5])) // 2) for m in
            re.finditer(r'<node [^>]*?text="([^"]+)"[^>]*?bounds="\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]"', dump)]


def sees(*words, seconds=8):
    """Whether all of these can be read, somewhere on the screen."""
    return wait_for(lambda: all(any(w in text for text, _, _ in seen) for w in words) if (seen := nodes()) else False, seconds)


def tap(words):
    for text, x, y in nodes():
        if words in text:
            sh(f'input tap {x} {y}')
            return True
    return False


def swipe(direction):
    """To the next or previous page, or to the next face."""
    path = {'next': '1050 330 300 330', 'back': '300 330 1050 330', 'up': '1000 480 1000 120'}[direction]
    sh(f'input swipe {path} 350')
    time.sleep(1.2)


def set_clock(when):
    """when: MMDDhhmm of 2026, a Tuesday in March."""
    sh(f'date {when}2026.00 >/dev/null')


def picture():
    return adb('exec-out', 'screencap', binary=True)[16:]   # RGBA, after width, height, format and colour space


def pid():
    return sh(f'pidof {APP}')


def memory_mb():
    match = re.search(r'TOTAL PSS:\s+(\d+)', sh(f'dumpsys meminfo {APP}'))
    return int(match[1]) / 1024 if match else 0


class Played:
    """Home and GitHub, with made-up answers."""

    def __init__(self):
        self.on, self.problems, self.trip, self.apk, self.downloads, self.batteries = True, [], None, None, 0, 0
        played = self

        class Server(http.server.BaseHTTPRequestHandler):
            def do_GET(self):
                body = played.answer(self.path)
                self.send_response(200 if body else 404)
                self.send_header('Content-Length', str(len(body)))
                self.end_headers()
                self.wfile.write(body)

            def do_POST(self):
                self.rfile.read(int(self.headers['Content-Length']))
                played.batteries += 1
                self.send_response(204)
                self.end_headers()

            def log_message(self, *args):
                pass
        server = http.server.ThreadingHTTPServer(('127.0.0.1', HOME_PORT), Server)
        threading.Thread(target=server.serve_forever, daemon=True).start()

    def answer(self, path):
        noon = int(time.mktime((2026, 3, 10, 12, 0, 0, 0, 0, -1)))
        days = [{'date': '2026-03-11', 'icon': '\U0001f327', 'min': 4, 'max': 9, 'rain': 70}]
        answers = {
            '/api/desk': {'status': {'ok': not self.problems, 'items': [{'title': p} for p in self.problems]}, 'trip': self.trip,
                          'weather': {'now': {'temp': 9, 'icon': '\U0001f324'}, 'tip': {'it': 'Porta un ombrello'}}},
            '/api/desk/details': {
                'now': noon,
                'weather': {'hours': [{'t': noon + i * 3600, 'icon': '\U0001f327', 'temp': 7 - i % 4, 'rain': 60} for i in range(12)], 'days': days},
                'storage': {'free': 2.6e12, 'size': 4e12, 'raid': [2, 2], 'smart_ok': True, 'temps': [38, 43]},
                'network': {'down': 540e6, 'median': 850e6, 'ping': 4.0, 'rx': 2.4e6, 'tx': 0.6e6, 'netwatch': 0},
                'tailscale': [{'name': 'laptop', 'online': True, 'seen': None}], 'lan': [{'name': 'printer', 'ip': '10.0.0.10'}]},
            '/releases/latest': {'tag_name': f'v{NEXT if self.apk else 1}', 'assets': [
                {'name': 'desk.apk', 'browser_download_url': f'http://10.0.2.2:{HOME_PORT}/desk.apk'}]},
        }
        if not self.on:
            return b''
        if path == '/desk.apk':
            self.downloads += 1
            return self.apk
        return json.dumps(answers[path]).encode() if path in answers else b''


def moment(hour, minute):
    """Seconds since 1970, on the 10th of March."""
    return int(datetime(2026, 3, 10, hour, minute, tzinfo=ZoneInfo('Europe/Rome')).timestamp())


def fill_calendar():
    """One calendar, an event now and one in the afternoon of the 10th of March."""
    uri = 'content://com.android.calendar'
    account = 'account_name=desk&account_type=LOCAL'
    sh(f'content delete --uri "{uri}/calendars?caller_is_syncadapter=true&{account}"')
    sh(f'content insert --uri "{uri}/calendars?caller_is_syncadapter=true&{account}" --bind account_name:s:desk '
       '--bind account_type:s:LOCAL --bind name:s:Prove --bind calendar_displayName:s:Prove --bind calendar_color:i:-16737793 '
       '--bind calendar_access_level:i:700 --bind ownerAccount:s:desk --bind visible:i:1 --bind sync_events:i:1')
    number = re.search(r'_id=(\d+)', sh(f'content query --uri {uri}/calendars --projection _id'))[1]
    for title, start, end in (('Laboratorio', 11, 13), ('Palestra', 17, 18)):
        at = [moment(h, 0) * 1000 for h in (start, end)]
        sh(f'content insert --uri {uri}/events --bind calendar_id:i:{number} --bind title:s:{title} --bind dtstart:l:{at[0]} '
           f'--bind dtend:l:{at[1]} --bind eventTimezone:s:Europe/Rome --bind eventLocation:s:Aula_Magna')


def check():
    failed = []

    def expect(what, ok, detail=''):
        print(f"  {'ok    ' if ok else 'FAILED'}  {what}{f' ({detail})' if detail else ''}", flush=True)
        if not ok:
            failed.append(what)

    def later(when):
        """The time goes by at once: Home is asked again, the plan is read again."""
        set_clock(when)
        open_app()

    home = Played()
    set_clock('03101200')
    clean_install()
    fill_calendar()
    sh('logcat -c')
    open_app()
    expect('it opens with the plan, the weather and the NAS', sees('Laboratorio', 'Palestra', '9°', 'NAS ✓ tutto ok', seconds=20))
    expect('the battery reaches Home', wait_for(lambda: home.batteries > 0, 5))
    for title, content in (('CALENDARIO', 'Oggi'), ('METEO', '70%'), ('NAS', '2/2 dischi attivi'), ('RETE', '540'), ('DISPOSITIVI', 'printer')):
        swipe('next')
        expect(f'a swipe opens {title.title()}', sees(title, content))
    later('03101206')
    expect('left alone for five minutes, it goes back to the main screen', sees('Laboratorio', 'NAS ✓ tutto ok'))

    tap('Laboratorio')
    sees('CALENDARIO')
    tap('Laboratorio')
    expect('a tap on an event opens its card', sees('Aula_Magna'))
    sh('input keyevent KEYCODE_BACK')
    sh('input keyevent KEYCODE_BACK')
    expect('Back closes it, and does not leave the display', in_front() and not sees('Aula_Magna', seconds=0))
    swipe('back')

    home.problems = ['Disco 2: settori riallocati', 'Backup non riuscito']
    later('03101215')
    expect('a problem of the NAS is on the main screen', sees('Disco 2: settori riallocati +1'))
    tap('Disco 2')
    expect('a tap lists them all', sees('Attenzione', 'Backup non riuscito'))
    sh('input keyevent KEYCODE_BACK')
    home.problems = []

    home.trip = {'leave': moment(12, 45), 'arrive': moment(13, 20), 'title': 'Analisi', 'way': 'M1 12:50 → S5 13:02',
                 'live': 'M1 12:50 ✓ → S5 13:02 (+6)', 'checked': moment(12, 19), 'trouble': ''}
    later('03101220')
    expect('it says when to leave home, and the delays', sees('Esci tra 25 min · 12:45', '(+6)', 'Analisi · arrivi alle 13:20', 'Palestra'))
    home.trip['trouble'] = 'cancelled'
    later('03101224')
    expect('a cancelled run is said', sees('Esci tra 21 min', 'Una corsa è cancellata'))
    home.on = False
    later('03101236')
    expect('with the NAS off the time to leave stays, without the old delays', sees('Esci tra 9 min') and not sees('(+6)', seconds=0))
    later('03101250')
    expect('five minutes after it is gone', sees('Laboratorio') and not sees('Esci', seconds=0))
    home.on, home.trip = True, None

    wait_for(lambda: 'name="face" value="2"' in sh(f'cat /data/data/{APP}/shared_prefs/desk.xml') or swipe('up'), 20)
    later('03101255')
    time.sleep(2)
    frames = [picture(), time.sleep(1), picture()]
    expect('the second hand moves', frames[0] != frames[2])
    size = memory_mb()
    expect('it stays small', 0 < size < 130, f'{size:.0f} MB')

    adb('emu', 'sensor', 'set', 'light', '0')
    expect('in the dark it turns red', wait_for(lambda: not any((p := picture())[1::4]) and any(p[0::4]), 40))
    adb('emu', 'sensor', 'set', 'light', '200')
    expect('with the light its colours come back', wait_for(lambda: any(picture()[1::4]), 15))

    home.apk = NEXT_APK.read_bytes()[:-1000]
    sh(f'am force-stop {APP}')
    open_app()
    wait_for(lambda: home.downloads == 1, 20)
    expect('a broken download is not offered', in_front() and not sees('Aggiorna', seconds=3))
    home.apk, home.downloads = NEXT_APK.read_bytes(), 0
    for _ in range(2):
        sh(f'am force-stop {APP}')
        open_app()
        offered = sees(f'Aggiorna a v{NEXT}', seconds=20)
        time.sleep(3)
    expect('a new version is downloaded once and offered', offered and home.downloads == 1, f'{home.downloads} downloads')
    tap('Aggiorna a v')
    wait_for(lambda: any(tap(b) for b in ('Update', 'Install')), 20)
    expect('a tap installs it', wait_for(lambda: installed() == NEXT, 60))
    expect('the display comes back by itself, with its settings', wait_for(in_front, 70) and sees('NAS ✓ tutto ok', seconds=20))

    sh('input keyevent KEYCODE_HOME')
    wait_for(lambda: not in_front(), 5)
    sh(f'am kill {APP}; am broadcast -a android.intent.action.BOOT_COMPLETED -p {APP}')
    expect('it opens when the phone turns on', wait_for(in_front, 20))
    sh('input keyevent KEYCODE_HOME; input keyevent KEYCODE_SLEEP')
    set_clock('03110559')
    sh('date 031105592026.55 >/dev/null')
    expect('it opens at 06:00, turning the screen on', wait_for(lambda: 'Awake' in sh('dumpsys power | grep mWakefulness=') and in_front(), 30))

    display = pid()
    log = sh(f'monkey -p {APP} -s 7 --throttle 40 --pct-touch 40 --pct-motion 50 --pct-majornav 10 --pct-appswitch 0 --pct-syskeys 0 '
             '--pct-nav 0 --pct-trackball 0 --pct-flip 0 --pct-anyevent 0 --pct-pinchzoom 0 400', timeout=180)
    expect('400 random touches do not stop it', 'Events injected: 400' in log and pid() == display != '')
    expect('it never crashed', 'name="last"' not in sh(f'cat /data/data/{APP}/shared_prefs/crash.xml'))

    set_up()
    open_app()
    sees('NAS')
    for crash in (1, 2, 3):
        was = pid()
        sh(f'am crash {APP}')
        back = wait_for(lambda: pid() not in ('', was) and in_front(), 25)
        if crash == 1:
            expect('after a crash it opens again', back and sees('NAS ✓ tutto ok', seconds=15))
    expect('after three it only looks for a new version', sees('Desk continua a chiudersi', 'Nessuna versione nuova', seconds=15))
    tap('RIPROVA') or tap('Riprova')
    expect('and can be tried again', sees('NAS ✓ tutto ok', seconds=15))
    print(f"{len(failed)} failed: {'; '.join(failed)}" if failed else 'Everything works.')
    return 1 if failed else 0


def shot(path):
    Path(path).write_bytes(adb('exec-out', 'screencap -p', binary=True))


if __name__ == '__main__':
    commands = {f.__name__: f for f in (create, start, install, check, shot, stop, delete)}
    if len(sys.argv) < 2 or sys.argv[1] not in commands or (sys.argv[1] == 'shot') != (len(sys.argv) == 3):
        sys.exit(__doc__)
    sys.exit(commands[sys.argv[1]](*sys.argv[2:]))
