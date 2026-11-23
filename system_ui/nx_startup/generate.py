"""Generate original code-native Cute NX startup/lockscreen assets.

No device operations, OS image modifications, raster photo edits or downloads.
"""
from pathlib import Path
import hashlib
import json
import math
import shutil
import struct
import subprocess
import zipfile

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
OUT = ROOT / 'outputs/nx-cute-startup'
GENERATED = HERE / 'generated'
WIDTH, HEIGHT, FPS = 540, 1168, 30
INTRO_FRAMES, LOOP_FRAMES = 60, 90
COLORS = {'background': '#F4F6F5', 'ink': '#35594D', 'mint': '#B9E4CF',
          'leaf': '#85BEA6', 'mint_paper': '#E4F1E7', 'cream': '#FFFCF1',
          'lavender': '#D9D1F1', 'pink': '#F1CAD8', 'peach': '#F6D2B8',
          'butter': '#F5E6AD'}


def svg(body, width=WIDTH, height=HEIGHT):
    return (f'<svg xmlns="http://www.w3.org/2000/svg" width="{width}" height="{height}" '
            f'viewBox="0 0 {width} {height}">{body}</svg>')


def spark(x, y, radius, color, opacity=1):
    return (f'<path transform="translate({x},{y})" opacity="{opacity:.3f}" fill="{color}" '
            f'd="M0,{-radius} Q1,-1 {radius},0 Q1,1 0,{radius} Q-1,1 {-radius},0 Q-1,-1 0,{-radius}Z"/>')


def mascot(cx, cy, scale, rotation=0, eye=1, leaf=0, opacity=1):
    # Original geometry from nx_icons.dart: _generic and _face, on its 64-unit canvas.
    stroke = COLORS['ink']
    face = (f'<ellipse cx="26" cy="34" rx="1.45" ry="{max(.16, 1.45*eye):.3f}" fill="{stroke}"/>'
            f'<ellipse cx="38" cy="34" rx="1.45" ry="{max(.16, 1.45*eye):.3f}" fill="{stroke}"/>'
            f'<circle cx="22.6" cy="37" r="2" fill="{COLORS["pink"]}"/>'
            f'<circle cx="41.4" cy="37" r="2" fill="{COLORS["pink"]}"/>'
            f'<path d="M29.6,37 Q32,39.6 34.4,37" fill="none" stroke="{stroke}" stroke-width="1.6" stroke-linecap="round"/>')
    return (f'<g opacity="{opacity:.4f}" transform="translate({cx:.3f},{cy:.3f}) scale({scale:.5f}) rotate({rotation:.3f}) translate(-32,-32)">'
            f'<g stroke="{stroke}" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round">'
            f'<rect x="10" y="14" width="44" height="42" rx="13" fill="{COLORS["mint"]}"/>'
            f'<g transform="rotate({leaf:.3f},32,18)">'
            f'<path d="M31,17 C22,18 21,8 22,6 C33,6 36,13 31,17Z" fill="{COLORS["mint"]}"/>'
            f'<path d="M33,16 C33,7 43,7 47,9 C46,18 37,21 33,16Z" fill="{COLORS["leaf"]}"/>'
            f'</g></g>{face}</g>')


def wallpaper():
    body = ('<defs><linearGradient id="paper" x1="0" y1="0" x2="0" y2="1">'
            '<stop offset="0" stop-color="#F8FAF6"/><stop offset="1" stop-color="#E4F1E7"/>'
            '</linearGradient></defs><rect width="540" height="1168" fill="url(#paper)"/>')
    # Every decorative foreground element begins below y=500, leaving native clock/notch room.
    body += '<ellipse cx="270" cy="807" rx="207" ry="182" fill="#D9EDE0" opacity=".72"/>'
    body += '<path d="M0,1070 Q135,1013 270,1056 Q405,1098 540,1029 V1168 H0Z" fill="#D8EADB"/>'
    body += '<ellipse cx="270" cy="921" rx="108" ry="13" fill="#B6D1BD" opacity=".32"/>'
    body += mascot(270, 786, 4.05, rotation=-2)
    body += spark(108, 694, 13, COLORS['butter'])
    body += spark(431, 770, 12, COLORS['peach'])
    body += spark(397, 656, 7, COLORS['lavender'])
    body += '<circle cx="106" cy="898" r="5" fill="#F1CAD8"/><circle cx="421" cy="936" r="4" fill="#D9D1F1"/>'
    return svg(body)


def smooth(t):
    return t*t*(3-2*t)


def boot_frame(index, intro):
    phase = 0 if intro else index / LOOP_FRAMES
    t = index / (INTRO_FRAMES - 1) if intro else 1
    reveal = smooth(max(0, min(1, (t-.08)/.68))) if intro else 1
    wave = math.sin(phase*math.tau)
    scale = 3.8 * ((.72+.28*reveal) if intro else (1+.015*wave))
    cy = 510 + (35*(1-reveal) if intro else 4*wave)
    tilt = -5*(1-reveal) if intro else 1.6*math.sin(phase*math.tau)
    leaf = 0 if intro else 2.2*math.sin(phase*math.tau)
    blink_position = t if intro else phase
    blink = max(0, 1-abs(blink_position-.79)/.035)
    eye = 1-.93*blink
    body = f'<rect width="540" height="1168" fill="{COLORS["background"]}"/>'
    body += f'<ellipse cx="270" cy="534" rx="181" ry="183" fill="{COLORS["mint_paper"]}" opacity="{.78*reveal:.4f}"/>'
    body += f'<ellipse cx="270" cy="637" rx="91" ry="11" fill="#C8DDCE" opacity="{.3*reveal:.4f}"/>'
    body += mascot(270, cy, scale, tilt, eye, leaf, reveal)
    for x,y,r,c,shift in [(117,451,11,'butter',0),(423,537,10,'peach',.27),(380,383,7,'lavender',.52)]:
        alpha = reveal*(.72+.28*math.sin((phase+shift)*math.tau)) if not intro else reveal*.72
        body += spark(x, y, r, COLORS[c], alpha)
    text_alpha = smooth(max(0,min(1,(t-.30)/.50))) if intro else 1
    body += (f'<g fill="{COLORS["ink"]}" opacity="{text_alpha:.4f}" font-family="Arial Rounded MT Bold,Arial,sans-serif" text-anchor="middle">'
             '<text x="274" y="679" font-size="49" font-weight="700" letter-spacing="8">NX</text>'
             '<text x="270" y="720" font-size="16" font-weight="400" letter-spacing="1.3">starting up</text></g>')
    for n,x in enumerate([252,270,288]):
        alpha = (.28+.72*(.5+.5*math.sin((phase-n/3)*math.tau))) * text_alpha
        body += f'<circle cx="{x}" cy="758" r="3.2" fill="{COLORS["ink"]}" opacity="{alpha:.4f}"/>'
    return svg(body)


def png_size(path):
    raw = path.read_bytes()
    assert raw[:8] == b'\x89PNG\r\n\x1a\n'
    assert raw[12:16] == b'IHDR'
    width,height,depth,color = struct.unpack('>IIBB',raw[16:26])
    assert (width,height)==(WIDTH,HEIGHT) and depth==8
    return width,height,depth,color


def main():
    OUT.mkdir(parents=True,exist_ok=True);GENERATED.mkdir(exist_ok=True)
    (OUT/'nx-lock-wallpaper.svg').write_text(wallpaper())
    (HERE/'mascot.svg').write_text(svg(mascot(32,32,1),64,64))
    for part,count in [('part0',INTRO_FRAMES),('part1',LOOP_FRAMES)]:
        folder=GENERATED/part;folder.mkdir(exist_ok=True)
        for i in range(count):(folder/f'{i:05d}.svg').write_text(boot_frame(i,part=='part0'))
    (OUT/'nx-boot-poster.svg').write_text(boot_frame(0,False))
    subprocess.run(['swift',str(HERE/'render_assets.swift'),str(GENERATED),str(OUT)],check=True)
    description='540 1168 30\np 1 0 part0 #F4F6F5\np 0 0 part1 #F4F6F5\n'
    (OUT/'desc.txt').write_text(description)
    archive=OUT/'bootanimation.zip'
    with zipfile.ZipFile(archive,'w',compression=zipfile.ZIP_STORED) as z:
        def add(name,raw):
            info=zipfile.ZipInfo(name,(2026,11,16,0,0,0));info.compress_type=zipfile.ZIP_STORED
            info.external_attr=0o100644<<16;z.writestr(info,raw)
        add('desc.txt',description.encode())
        for part,count in [('part0',INTRO_FRAMES),('part1',LOOP_FRAMES)]:
            for i in range(count):
                path=GENERATED/part/f'{i:05d}.png';png_size(path);add(f'{part}/{i:05d}.png',path.read_bytes())
    png_size(OUT/'nx-lock-wallpaper.png');png_size(OUT/'nx-boot-poster.png')
    with zipfile.ZipFile(archive) as z:
        assert z.testzip() is None
        assert len(z.infolist())==1+INTRO_FRAMES+LOOP_FRAMES
        assert all(i.compress_type==zipfile.ZIP_STORED for i in z.infolist())
        assert all('..' not in i.filename and not i.filename.startswith('/') for i in z.infolist())
        entries=[{'path':i.filename,'bytes':i.file_size,'stored':i.compress_type==zipfile.ZIP_STORED,
                  'sha256':hashlib.sha256(z.read(i.filename)).hexdigest()} for i in z.infolist()]
    manifest={'schema':'nx-cute-startup-assets-v1','geometry':[WIDTH,HEIGHT],'fps':FPS,
              'intro_frames':INTRO_FRAMES,'intro_seconds':INTRO_FRAMES/FPS,
              'loop_frames':LOOP_FRAMES,'loop_seconds':LOOP_FRAMES/FPS,
              'desc':description,'wallpaper_clear_top_px':500,'all_png_geometry_verified':True,
              'all_zip_entries_stored':True,'zip_crc_test_passed':True,'zip_entries':entries,
              'palette':COLORS,'mascot_sources':['nx_home/lib/nx_icons.dart:_generic/_face','nx_home/lib/nx_home_widgets.dart'],
              'boot_format_source':'https://android.googlesource.com/platform/frameworks/base/+/70908ddf269e69d3a177f0c873cddc48a79d6f78/cmds/bootanimation/FORMAT.md',
              'device_operations':False,'boot_animation_installed':False,'wallpaper_installed_by_asset_generator':False,
              'gif_preview':'intro+one loop, repeated for viewing; Android repeats part1 only',
              'artifacts':{p.name:{'bytes':p.stat().st_size,'sha256':hashlib.sha256(p.read_bytes()).hexdigest()}
                           for p in OUT.iterdir() if p.suffix in ['.svg','.png','.gif','.zip','.txt']}}
    (OUT/'validation.json').write_text(json.dumps(manifest,indent=2)+'\n')
    print(json.dumps({k:v for k,v in manifest.items() if k not in ['zip_entries','artifacts','palette']},indent=2))


if __name__=='__main__':main()
