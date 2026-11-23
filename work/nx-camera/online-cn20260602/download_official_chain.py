#!/usr/bin/env python3
"""Download only the six exact OEM-offered NX1 CN OTA stages; no phone I/O.

No registration or unique device identifiers are sent. Exact CDN query strings
are retained only in mode-0600 files and never printed. No HTTP retries, guessed
hosts, fabricated versions, or payload modification are used.
"""
import concurrent.futures
import hashlib
import importlib.util
import json
import os
from pathlib import Path
import ssl
import threading
import urllib.parse
import urllib.request

ROOT = Path(__file__).resolve().parent
HELPER = Path('/Users/minthanhtut/Documents/Codex/2026-11-15/fufishjpsw-x20/work/alternate-rom/ota-local/cn_fota_envelope_offline.py')
assert hashlib.sha256(HELPER.read_bytes()).hexdigest() == 'b92392b883fc370598b101ee5b4f79ff73182e616f74ac90c30cafbd6f57f016'
spec = importlib.util.spec_from_file_location('stock_public_envelope', HELPER)
envelope = importlib.util.module_from_spec(spec)
spec.loader.exec_module(envelope)
ENDPOINT = 'https://fota5p.adups.com/otainter-5.0/fota5/detectSchedule.do'
PROJECT = 'waterworld$MTK$15.0_BLUEFOX$NX1_zh-CN_other'
STAGES = [
    ('20250728_20250728-1818', '20250829_20250829-1709', 92855445, '3bb888c4fc709bf34bc8eda4a608971c2d2bf445b32ddbfaf3312511e0e52a6c'),
    ('20250829_20250829-1709', '20250919_20250919-1105', 16718967, '72b016653451287f3142b88c638cf02bf251108d4c7bd77cc29d356b1876a83a'),
    ('20250919_20250919-1105', '20251105_20251105-1239', 29635952, 'd170899455fae5a51b9b909e68e3720cb38c72f1794d8a89d3800f7a19ca9dd4'),
    ('20251105_20251105-1239', '20260114_20260114-1101', 21476511, '6558457bccfe6470fa4b824b6be698a3be1893e0d8b4793e401c00afec5ebd4b'),
    ('20260114_20260114-1101', '20260325_20260325-1616', 136927154, '9969ca71ea2a33e47a9602d1a1380f5b2551cd80bf3e61f4a29b471abd080980'),
    ('20260325_20260325-1616', '20260602_20260602-1937', 19043475, '93438792bae1f9ef6550ae28214ead0043518636b1540d7eef238192eb20ee07'),
]
assert sum(stage[2] for stage in STAGES) == 316657504
STOP = threading.Event()


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        return None


def opener():
    return urllib.request.build_opener(NoRedirect(), urllib.request.HTTPSHandler(context=ssl.create_default_context()))


def digest(path):
    h = hashlib.sha256()
    with path.open('rb') as f:
        for b in iter(lambda: f.read(4 * 1024 * 1024), b''):
            h.update(b)
    return h.hexdigest()


def one(stage):
    before, after, size, expected = stage
    label = before[:8] + '_to_' + after[:8]
    path = ROOT / ('CN_' + label + '_official.zip')
    report = dict(source_version='T69_S39_BLUEFOX_NX1_' + before,
                  target_version='T69_S39_BLUEFOX_NX1_' + after,
                  bytes=size, server_sha256=expected, path=str(path))
    try:
        if path.exists():
            assert path.stat().st_size == size and digest(path) == expected
            report.update(verified=True, already_downloaded=True)
            return report
        if STOP.is_set():
            return dict(report, skipped=True)
        plain = ('&project=' + PROJECT + '&version=' + report['source_version']).encode()
        form = urllib.parse.urlencode(envelope.encode(plain, 0, b'\1\2\3')).encode()
        request = urllib.request.Request(ENDPOINT, data=form, headers={
            'Content-Type': 'application/x-www-form-urlencoded', 'User-Agent': 'okhttp/2.7.5'})
        with opener().open(request, timeout=12) as response:
            raw = response.read(512 * 1024 + 1)
        assert len(raw) <= 512 * 1024
        data = json.loads(raw)
        version = data['version']
        assert data['status'] == 1000 and version['versionName'] == report['target_version']
        assert int(version['filesize']) == size and version['sha'] == expected
        url = urllib.parse.urlsplit(version['deltaurl'])
        assert url.scheme in ('http', 'https') and url.hostname == 'cloudflare.mayitek.com'
        assert not url.username and not url.password
        private = ROOT / ('private-official-' + label + '-response.json')
        fd = os.open(private, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
        with os.fdopen(fd, 'wb') as f:
            f.write(raw)
        report.update(public_url_without_query=urllib.parse.urlunsplit((url.scheme, url.netloc, url.path, '', '')),
                      isFull=data.get('flag', {}).get('isFull'), exact_offered_URL_used=True)
        request = urllib.request.Request(version['deltaurl'], headers={
            'User-Agent': 'okhttp/2.7.5', 'Range': 'bytes=0-'})
        part = path.with_suffix('.zip.part')
        count = 0
        h = hashlib.sha256()
        with opener().open(request, timeout=30) as response, part.open('xb') as f:
            report['http_status'] = response.status
            while True:
                block = response.read(1024 * 1024)
                if not block:
                    break
                count += len(block)
                assert count <= size
                f.write(block)
                h.update(block)
        assert count == size and h.hexdigest() == expected
        part.replace(path)
        report.update(verified=True, actual_sha256=h.hexdigest())
    except Exception as error:
        STOP.set()
        # Do not print exception repr: URL errors can contain signed queries.
        report.update(verified=False, error_type=type(error).__name__)
        if hasattr(error, 'code'):
            report['http_status'] = error.code
    finally:
        (ROOT / ('download-' + label + '.json')).write_text(json.dumps(report, indent=2) + '\n')
    return report


if __name__ == '__main__':
    results = []
    with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:
        for result in pool.map(one, STAGES):
            results.append(result)
            print(json.dumps(result), flush=True)
    report = dict(phone_IO=False, device_identifiers=False, registration=False,
                  aggregate_expected_bytes=sum(s[2] for s in STAGES), stages=results,
                  all_verified=all(r.get('verified') is True for r in results))
    (ROOT / 'official-chain-download-report.json').write_text(json.dumps(report, indent=2) + '\n')
