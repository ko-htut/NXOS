"""Decode a selected test capture owned by the port; retain metadata only."""
import argparse
import hashlib
import json
from pathlib import Path
import shlex
import statistics
import subprocess
import tempfile
import time

ADB = '/Users/minthanhtut/Library/Android/sdk/platform-tools/adb'
DIRECTORY = Path(__file__).resolve().parent / 'media-qa'


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--kind', choices=['photo', 'video'], required=True)
    parser.add_argument('--id', type=int, required=True)
    parser.add_argument('--lens', choices=['back', 'front'], required=True)
    parser.add_argument('--target', default='192.168.1.82:35467')
    parser.add_argument('--name', required=True)
    args = parser.parse_args()

    def call(*command):
        result = subprocess.run([ADB, '-s', args.target, *command],
                                capture_output=True, timeout=40)
        result.check_returncode()
        return result.stdout

    assert call('shell', 'getprop', 'ro.serialno').decode().strip() == 'TLF2608A000083'
    assert call('shell', 'getprop', 'ro.build.version.sdk').decode().strip() == '37'
    assert args.id > 0
    collection = 'images' if args.kind == 'photo' else 'video'
    uri = f'content://media/external_primary/{collection}/media'
    query = ['content', 'query', '--uri', uri,
             '--projection', '_id:mime_type:_size:is_pending:width:height',
             '--where', f"_id={args.id} AND owner_package_name='com.mediatek.camera'"]
    row = call('shell', shlex.join(query)).decode().strip()
    assert row.startswith('Row: 0 ') and 'Row: 1 ' not in row, row
    assert f'_id={args.id},' in row and 'is_pending=0' in row, row
    content = call('exec-out', 'content', 'read', '--uri', uri + '/' + str(args.id))
    assert 0 < len(content) < 100 * 1024 * 1024
    suffix = '.jpg' if args.kind == 'photo' else '.mp4'
    with tempfile.NamedTemporaryFile(suffix=suffix) as temporary:
        temporary.write(content)
        temporary.flush()
        probe = subprocess.run([
            '/opt/homebrew/bin/ffprobe', '-v', 'error', '-count_frames',
            '-show_entries',
            'stream=codec_name,codec_type,width,height,r_frame_rate,duration,nb_read_frames,sample_rate,channels:format=duration,size',
            '-of', 'json', temporary.name], capture_output=True, timeout=60)
        probe.check_returncode()
        metadata = json.loads(probe.stdout)
        decode = subprocess.run([
            '/opt/homebrew/bin/ffmpeg', '-v', 'error', '-i', temporary.name,
            '-map', '0:v:0', '-vf', 'scale=96:96,format=gray',
            '-frames:v', '1', '-f', 'rawvideo', 'pipe:1'],
            capture_output=True, timeout=30)
        decode.check_returncode()
    assert len(decode.stdout) == 96 * 96
    video = [s for s in metadata['streams'] if s['codec_type'] == 'video']
    assert len(video) == 1 and int(video[0]['nb_read_frames']) > 0
    if args.kind == 'video':
        assert float(metadata['format']['duration']) > 1
        assert int(video[0]['nb_read_frames']) > 20
        assert any(s['codec_type'] == 'audio' for s in metadata['streams'])
    result = {
        'time': time.time(), 'kind': args.kind, 'lens': args.lens,
        'owned_media_id': args.id, 'published': True, 'row': row,
        'bytes': len(content), 'sha256': hashlib.sha256(content).hexdigest(),
        'probe': metadata, 'decoded_sample_extrema': [min(decode.stdout), max(decode.stdout)],
        'decoded_sample_stddev': statistics.pstdev(decode.stdout),
        'media_retained_on_host': False, 'pass': True,
    }
    DIRECTORY.mkdir(exist_ok=True)
    (DIRECTORY / (args.name + '.json')).write_text(json.dumps(result, indent=2) + '\n')
    print(json.dumps(result, indent=2))


if __name__ == '__main__':
    main()
