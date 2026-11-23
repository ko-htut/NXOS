"""Bound the Pixel camera trial and retain metadata, not camera images."""

import argparse
import hashlib
import json
import re
import shlex
import struct
import subprocess
import time
import xml.etree.ElementTree as ET
from pathlib import Path


SDK = Path('/Users/minthanhtut/Library/Android/sdk')
ADB = SDK / 'platform-tools/adb'
APKSIGNER = SDK / 'build-tools/35.0.0/apksigner'
PKG = 'com.mediatek.camera'
MODEL = 'Pixel 11 Pro Fold'
APPCERT = '39c483c97b2640d0bd5384735981b822f7744eae5a80f9ef5f5d180d3f0501c0'
REMOTE_UI = '/data/local/tmp/nx-camera-pixel-trial.xml'
COLLECTION = 'content://media/external_primary/images/media'


class Trial:
    def __init__(self, target):
        self.adb = [str(ADB), '-s', target]
        listing = subprocess.check_output([ADB, 'devices', '-l'], text=True, timeout=8)
        assert any(line.split()[:2] == [target, 'device'] and 'usb:' in line
                   for line in listing.splitlines()), 'Expected authorized USB Pixel'
        assert self.shell('getprop', 'ro.product.model') == MODEL
        assert self.shell('am', 'get-current-user') == '0'
        self.android = self.shell('getprop', 'ro.build.version.release')

    def run(self, *args, timeout=20):
        return subprocess.check_output([*self.adb, *args], timeout=timeout,
                                       stderr=subprocess.PIPE)

    def shell(self, *args, timeout=20):
        return self.run('shell', shlex.join(args), timeout=timeout).decode(errors='replace').strip()

    def installed_hash(self):
        installed = self.shell('pm', 'list', 'packages', '--user', '0', PKG)
        if f'package:{PKG}' not in installed.splitlines():
            return None
        paths = self.shell('pm', 'path', '--user', '0', PKG).splitlines()
        assert len(paths) == 1 and paths[0].startswith('package:/data/app/'), paths
        return self.shell('sha256sum', paths[0][8:]).split()[0]

    def install(self, apk, sha256, previous_sha256):
        assert hashlib.sha256(apk.read_bytes()).hexdigest() == sha256, 'Wrong APK bytes'
        signer = subprocess.check_output([APKSIGNER, 'verify', '--print-certs', apk],
                                         text=True, timeout=25)
        fingerprints = re.findall(r'certificate SHA-256 digest: ([a-f0-9]+)', signer)
        assert fingerprints == [APPCERT], fingerprints
        existing_hash = self.installed_hash()
        replace = []
        if existing_hash:
            assert existing_hash in {sha256, previous_sha256}, 'A different camera build is installed'
            replace = ['-r']
        receipt = self.run('install', '--no-incremental', '--user', '0', *replace,
                           str(apk), timeout=90).decode(errors='replace')
        assert 'Success' in receipt and self.installed_hash() == sha256, receipt
        for name in ('CAMERA', 'RECORD_AUDIO'):
            self.shell('pm', 'grant', '--user', '0', PKG, 'android.permission.' + name)
        return receipt.strip()

    def is_foreground(self):
        top = self.shell('dumpsys', 'activity', 'activities')
        return any('topResumedActivity=' in line and f'{PKG}/' in line for line in top.splitlines())

    def ui(self):
        assert self.is_foreground(), 'The test Camera is not in the foreground'
        try:
            receipt = self.shell('uiautomator', 'dump', REMOTE_UI, timeout=15)
            assert 'dumped to' in receipt, receipt
            raw = self.run('exec-out', 'cat', REMOTE_UI)
            return [node.attrib for node in ET.fromstring(raw).iter('node')
                    if node.get('package') == PKG]
        finally:
            self.shell('rm', '-f', REMOTE_UI)

    def tap(self, nodes, *, label=None, resource_id=None):
        candidates = [n for n in nodes if n.get('enabled') == 'true' and
                      (label is None or label in (n.get('text'), n.get('content-desc'))) and
                      (resource_id is None or n.get('resource-id') == f'{PKG}:id/{resource_id}')]
        assert len(candidates) == 1 and self.is_foreground(), (label, resource_id, len(candidates))
        x1, y1, x2, y2 = map(int, re.findall(r'\d+', candidates[0]['bounds']))
        assert x2 > x1 and y2 > y1
        self.shell('input', 'tap', str((x1 + x2) // 2), str((y1 + y2) // 2))

    def labels(self, nodes):
        return sorted({n['text'] or n['content-desc'] for n in nodes
                       if n.get('text') or n.get('content-desc')})

    def active_camera_id(self):
        dump = self.shell('dumpsys', 'media.camera')
        active = dump.partition('Active Camera Clients:')[2].partition('Allowed user IDs:')[0]
        ids = set(re.findall(r'Camera ID:\s*([^, )]+)[^\n]+Client Package Name:\s*'
                             + re.escape(PKG) + r'\b', active))
        return next(iter(ids)) if len(ids) == 1 else None

    def facing(self, camera_id):
        if camera_id is None:
            return None
        dump = self.shell('dumpsys', 'media.camera')
        sections = re.split(r'(?m)^== Camera HAL device ', dump)
        for section in sections[1:]:
            heading = section.splitlines()[0]
            facing = re.search(r'(?m)^\s+Facing: (Front|Back)\s*$', section)
            if f'/internal/{camera_id} ' in heading and facing:
                return facing.group(1).lower()
        return None

    def watermark(self):
        assert self.is_foreground(), 'Camera no longer visible before OCR'
        output = self.run('exec-out', 'screencap', '-p', timeout=25)
        # Foldable devices can prefix the PNG with a multiple-display warning.
        start = output.find(b'\x89PNG\r\n\x1a\n')
        assert start >= 0 and self.is_foreground(), 'Camera screenshot unavailable'
        return self.watermark_in_png(output[start:])

    @staticmethod
    def watermark_in_png(frame):
        assert frame.startswith(b'\x89PNG')
        width, height = struct.unpack('>II', frame[16:24])
        rgb = subprocess.run(['/opt/homebrew/bin/ffmpeg', '-v', 'error', '-i', 'pipe:0',
                              '-frames:v', '1', '-f', 'rawvideo', '-pix_fmt', 'rgb24', 'pipe:1'],
                             input=frame, capture_output=True, check=True, timeout=25).stdout
        # The exact OEM Demo texture has saturated red text. Isolate it from the camera scene.
        assert len(rgb) == width * height * 3
        pixels = iter(rgb)
        mask = bytes(0 if r >= 140 and r - g >= 75 and r - b >= 75 else 255
                     for r, g, b in zip(pixels, pixels, pixels))
        masked = f'P5\n{width} {height}\n255\n'.encode() + mask
        for image in (masked, frame):
            ocr = subprocess.run(['/opt/homebrew/bin/tesseract', 'stdin', 'stdout', '--psm', '11'],
                                 input=image, capture_output=True, check=True, timeout=25)
            words = ocr.stdout.decode(errors='replace').lower()
            demo = re.search(r'bingcoo\s+demo', words)
            nonproduction = re.search(r'non[—–\-\s]*production\s+version', words)
            if demo or nonproduction:
                return {'present': True, 'matched_text': [name for match, name in (
                    (demo, 'Bingcoo Demo'), (nonproduction, 'Non-production version')) if match],
                        'method': 'OCR on in-memory image'}
        return {'present': None, 'method': 'OCR found neither expected phrase'}

    def photo_rows(self):
        raw = self.shell('content', 'query', '--uri', COLLECTION,
                         '--projection', '_id:mime_type:_size:is_pending:width:height',
                         '--where', f"owner_package_name='{PKG}'")
        if not raw.startswith(('Row:', 'No result found.')):
            raise RuntimeError(raw)
        rows = {}
        for line in raw.splitlines():
            media_id = re.search(r'_id=(\d+)', line)
            if media_id:
                rows[int(media_id.group(1))] = line
        return rows

    def verify_photo(self, media_id, row):
        assert 'is_pending=0' in row and 'mime_type=image/jpeg' in row, row
        data = self.run('exec-out', 'content', 'read', '--uri', f'{COLLECTION}/{media_id}', timeout=40)
        assert data.startswith(b'\xff\xd8') and len(data) < 100 * 1024 * 1024
        decode = subprocess.run(['/opt/homebrew/bin/ffmpeg', '-v', 'error', '-xerror', '-i', 'pipe:0',
                                 '-map', '0:v:0', '-frames:v', '1',
                                 '-vf', "scale='min(1440,iw)':-2", '-vcodec', 'png', '-f', 'image2pipe', '-'],
                                input=data, capture_output=True, check=True, timeout=30)
        assert not decode.stderr, decode.stderr[:400]
        return {'media_id': media_id, 'row': row, 'jpeg_bytes': len(data),
                'sha256': hashlib.sha256(data).hexdigest(), 'decoded': True, 'raw_media_retained': False,
                'demo_watermark_ocr': self.watermark_in_png(decode.stdout)}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--target', required=True)
    parser.add_argument('--apk', type=Path)
    parser.add_argument('--sha256')
    parser.add_argument('--previous-sha256')
    parser.add_argument('--launch', action='store_true')
    mode_args = parser.add_mutually_exclusive_group()
    mode_args.add_argument('--beauty', action='store_true')
    mode_args.add_argument('--night', action='store_true')
    parser.add_argument('--photo', action='store_true')
    parser.add_argument('--front', action='store_true')
    parser.add_argument('--report', type=Path, required=True)
    args = parser.parse_args()
    trial = Trial(args.target)
    report = {'device': MODEL, 'android': trial.android}
    if not args.apk and args.report.is_file():
        saved = json.loads(args.report.read_text())
        if saved.get('installed_sha256') == trial.installed_hash():
            report.update(saved)
            report.pop('error', None)

    def stage(key, value):
        report[key] = value
        print(key, json.dumps(value, ensure_ascii=False), flush=True)
        args.report.write_text(json.dumps(report, indent=2, ensure_ascii=False) + '\n')

    try:
        if args.apk:
            stage('installed', trial.install(args.apk.resolve(), args.sha256, args.previous_sha256))
            trial.shell('am', 'force-stop', '--user', '0', PKG)
        if args.apk or args.launch:
            stage('launch', trial.shell('am', 'start', '-W', '--user', '0', '-n', PKG + '/.CameraLauncher'))
            time.sleep(2)
        stage('installed_sha256', trial.installed_hash())
        stage('app_foreground', trial.is_foreground())
        ui = trial.ui()
        stage('visible_labels', trial.labels(ui))
        stage('camera_id', trial.active_camera_id())
        capture_mode = 'night' if args.night else 'beauty'
        if args.beauty or args.night or args.photo:
            tab, indicator = ('Night', 'NightMode is previewing') if args.night else ('Beauty', 'CuteFaceMode is previewing')
            if indicator not in trial.labels(ui):
                trial.tap(ui, label=tab, resource_id='shutter_text')
                time.sleep(2)
                ui = trial.ui()
            assert indicator in trial.labels(ui), trial.labels(ui)
            camera_id = trial.active_camera_id()
            facing = trial.facing(camera_id)
            if args.front and facing != 'front':
                assert facing == 'back' and camera_id is not None, 'Current lens could not be identified'
                trial.tap(ui, resource_id='camera_switcher_custom')
                time.sleep(2)
                ui = trial.ui()
                assert indicator in trial.labels(ui)
                camera_id = trial.active_camera_id()
                facing = trial.facing(camera_id)
                assert facing == 'front', 'Front camera did not become active'
            stage(capture_mode + '_preview', {'labels': trial.labels(ui), 'camera_id': camera_id, 'facing': facing})
            stage('demo_watermark', trial.watermark())
        if args.photo:
            before = trial.photo_rows()
            trial.tap(ui, resource_id='shutter_btn_custom')
            deadline = time.monotonic() + 16
            time.sleep(2)
            while time.monotonic() < deadline:
                try:
                    new = trial.photo_rows()
                except subprocess.CalledProcessError:
                    time.sleep(.5)
                    continue
                ready = [key for key in new.keys() - before.keys() if 'is_pending=0' in new[key]]
                if ready:
                    assert len(ready) == 1, ready
                    stage(capture_mode + '_photo', trial.verify_photo(ready[0], new[ready[0]]))
                    break
                time.sleep(.5)
            else:
                raise RuntimeError('No new published image owned by the test Camera')
    except (AssertionError, RuntimeError, subprocess.SubprocessError) as error:
        stage('error', str(error))
        raise


if __name__ == '__main__':
    main()
