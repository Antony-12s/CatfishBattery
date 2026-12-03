"""Own a read-only Android 11 emulator for the entire release-APK visual sweep; never touch the car.
Usage: python3 battery/tools/emulator-ui-check.py APK OUTPUT_DIRECTORY
"""
import json
import os
from pathlib import Path
import re
import shutil
import socket
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

SDK = Path(os.environ.get('ANDROID_HOME') or Path.home() / 'Android/Sdk')
ADB = Path(shutil.which('adb', path=str(SDK / 'platform-tools')) or shutil.which('adb') or SDK / 'platform-tools/adb')
SERIAL = 'emulator-5580'
PACKAGE = 'com.catfish.battery'
output = Path(sys.argv[2]).resolve()
output.mkdir(parents=True, exist_ok=True)


def adb(*args, timeout=30):
    return subprocess.run([str(ADB), '-s', SERIAL, *args], capture_output=True, check=True, timeout=timeout).stdout


def nodes():
    # The animated schematic can keep uiautomator from reaching idle; retry instead of failing the sweep on one dump.
    for attempt in range(4):
        raw = adb('exec-out', 'uiautomator', 'dump', '/dev/tty', timeout=45).decode(errors='replace')
        if '<?xml' in raw and '</hierarchy>' in raw:
            break
        time.sleep(2)
    else:
        raise AssertionError('uiautomator dump failed: ' + raw[-200:])
    text = raw[raw.index('<?xml'):]
    text = text[:text.index('</hierarchy>') + len('</hierarchy>')]
    return ET.fromstring(text).iter('node')


# The Status page animates continuously, so on a software-GPU emulator uiautomator may never see it idle.
# Only for the Pack switch and the tabs, fall back to their positions on the 2560x1600 AVD (checked by screenshot).
FALLBACK = {'Schematic': (1880, 352), 'Cells': (2120, 352),
            'battery_tab_summary': (714, 146), 'battery_tab_status': (1042, 146), 'battery_tab_charging': (1370, 146),
            'battery_tab_history': (1698, 146), 'battery_tab_health': (2026, 146), 'battery_tab_settings': (2352, 146)}


def tap(*, resource=None, text=None):
    try:
        found = list(nodes())
    except AssertionError:
        key = text or resource
        if key not in FALLBACK:
            raise
        adb('shell', 'input', 'tap', *map(str, FALLBACK[key]))
        time.sleep(1)
        return
    for node in found:
        if (resource and node.get('resource-id') == PACKAGE + ':id/' + resource) or (text and node.get('text') == text):
            left, top, right, bottom = map(int, re.findall(r'\d+', node.get('bounds', '')))
            if right > left and bottom > top:
                adb('shell', 'input', 'tap', str((left + right) // 2), str((top + bottom) // 2))
                time.sleep(1)
                return
    raise AssertionError('Control not found: ' + str(resource or text))


def screenshot(name):
    path = output / (name + '.png')
    path.write_bytes(adb('exec-out', 'screencap', '-p'))
    print(path, flush=True)


# Fail before starting or cleaning up anything if another session owns this transport/port.
devices = subprocess.check_output([str(ADB), 'devices'], text=True)
if SERIAL in devices:
    raise RuntimeError('Emulator transport already in use: ' + SERIAL)
for port in (5580, 5581):
    with socket.socket() as probe:
        probe.bind(('127.0.0.1', port))

log = (output / 'emulator.log').open('w')
process = subprocess.Popen([str(SDK / 'emulator/emulator'), '-avd', os.environ.get('CATFISH_AVD', 'geely_a11'), '-port', '5580',
                            '-read-only', '-no-snapshot', '-no-window', '-no-audio', '-no-boot-anim',
                            '-gpu', 'swiftshader', '-memory', '2048'], stdout=log, stderr=subprocess.STDOUT)
try:
    deadline = time.monotonic() + 160
    while time.monotonic() < deadline:
        if process.poll() is not None:
            raise RuntimeError('Owned emulator exited: ' + str(process.returncode))
        try:
            if adb('shell', 'getprop', 'sys.boot_completed', timeout=5).strip() == b'1':
                break
        except (subprocess.SubprocessError, OSError):
            pass
        time.sleep(2)
    else:
        raise TimeoutError('Owned emulator boot timed out')
    assert adb('shell', 'getprop', 'ro.kernel.qemu').strip() == b'1'
    adb('shell', 'input', 'keyevent', 'KEYCODE_WAKEUP')
    adb('shell', 'wm', 'dismiss-keyguard')
    # This disposable read-only AVD inherited developer display overlays; they can intercept test taps.
    adb('shell', 'settings', 'delete', 'global', 'overlay_display_devices')
    # The schematic's energy-flow animation keeps uiautomator from ever reaching idle on a software GPU.
    for scale in ('window_animation_scale', 'transition_animation_scale', 'animator_duration_scale'):
        adb('shell', 'settings', 'put', 'global', scale, '0')
    time.sleep(2)
    adb('install', '-r', str(Path(sys.argv[1]).resolve()), timeout=90)
    adb('shell', 'logcat', '-c')
    adb('shell', 'am', 'start', '-n', PACKAGE + '/.BatteryActivity')
    time.sleep(10)
    # Summary is the first page on a fresh install.
    assert any(node.get('text') == 'Summary' and node.get('selected') == 'true' for node in nodes()) or \
        any(node.get('text') == 'The battery and charging at a glance' for node in nodes()), 'Summary is not the first page'
    coverage = []
    for theme, mode in [('day', 'no'), ('night', 'yes')]:
        adb('shell', 'cmd', 'uimode', 'night', mode)
        time.sleep(4)
        for page in ['summary', 'status', 'charging', 'history', 'health', 'settings']:
            tap(resource='battery_tab_' + page)
            time.sleep(2)
            if page == 'status':
                tap(text='Schematic')
                screenshot('status-schematic-' + theme)
                tap(text='Cells')
                screenshot('status-cells-' + theme)
                tap(text='Schematic')
            else:
                screenshot(page + '-' + theme)
            coverage.append(theme + '/' + page)
    # Types a price with the in-app keypad and saves it on this throwaway emulator, never on the car.
    # Save is disabled until something changes, so an edit is needed to prove the save round trip.
    def price_field():
        for node in nodes():
            if node.get('class') == 'android.widget.EditText' and (node.get('hint') == 'Price' or node.get('text') in ('Price', '7.5')
                                                                   or re.fullmatch(r'\d+(\.\d+)?', node.get('text', ''))):
                return node
        raise AssertionError('No price field on Chargers & prices')

    def saved_shown():
        return any('Saved' in node.get('text', '') for node in nodes())

    tap(text='Chargers & prices')
    field = price_field()
    left, top, right, bottom = map(int, re.findall(r'\d+', field.get('bounds')))
    adb('shell', 'input', 'tap', str((left + right) // 2), str((top + bottom) // 2))
    time.sleep(1)
    # uiautomator only dumps the activity window, not the pad's PopupWindow, so the keys are tapped by their
    # place under the box (2560x1600 AVD, density 240; checked against keypad-night.png).
    key_offsets = {'1': (80, 72), '7': (80, 300), '.': (80, 414), '5': (214, 186), 'back': (346, 414), 'Done': (214, 530)}

    def pad(key):
        dx, dy = key_offsets[key]
        adb('shell', 'input', 'tap', str(left + dx), str(bottom + dy))
        time.sleep(0.7)

    for _ in ('' if field.get('text') == 'Price' else field.get('text', '')):
        pad('back')
    for key in ('7', '.', '5'):
        pad(key)
    screenshot('keypad-night')
    pad('Done')
    assert price_field().get('text') == '7.5', 'Keypad did not type 7.5'
    tap(text='Save')
    time.sleep(2)
    assert saved_shown(), 'Save did not show Saved'
    tap(resource='battery_tab_status')
    tap(resource='battery_tab_settings')
    assert saved_shown(), 'Saved settings did not survive navigation'
    tap(text='Chargers & prices')
    assert price_field().get('text') == '7.5', 'Saved price did not survive navigation'
    logs = adb('logcat', '-d').decode(errors='replace')
    (output / 'logcat.txt').write_text(logs)
    assert 'FATAL EXCEPTION' not in logs, 'Runtime crash; inspect logcat.txt'
    (output / 'coverage.json').write_text(json.dumps({'coverage': coverage, 'saveRoundTrip': True, 'crashes': False}, indent=2))
    print('PASS: actual release APK, 6 tabs x day/night, Summary first; Schematic/Cells; keypad 7.5; Save and reopen; no runtime crash.', flush=True)
except Exception:
    try:
        screenshot('FAILED-state')
        (output / 'failed-logcat.txt').write_bytes(adb('logcat', '-d'))
    except (subprocess.SubprocessError, OSError):
        pass
    raise
finally:
    try:
        adb('emu', 'kill', timeout=8)
    except (subprocess.SubprocessError, OSError):
        process.terminate()
    try:
        process.wait(timeout=20)
    except subprocess.TimeoutExpired:
        process.kill()
    log.close()
