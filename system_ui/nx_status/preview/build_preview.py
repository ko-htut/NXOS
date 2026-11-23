"""Export the NX combined-status vector design, without image-generation tools."""
from pathlib import Path
import math

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[2]
OUT = ROOT / 'outputs/nx-combined-status'


def arc(start, sweep, radius=13):
    def point(angle):
        a = math.radians(angle)
        return 16 + radius * math.cos(a), 15 + radius * math.sin(a)
    x1, y1 = point(start)
    x2, y2 = point(start + sweep)
    return f'M{x1:.3f},{y1:.3f} A{radius},{radius} 0 {int(sweep > 180)},1 {x2:.3f},{y2:.3f}'


def icon(battery=68, wifi=4, sim=3, charging=False, sim_present=True,
         validated=True, wifi_connected=True, dark=False):
    ink = '#FFFCF1' if dark else '#35594D'
    active = ('#B9E4CF' if dark else '#216B48') if charging else ink
    if 0 <= battery <= 15:
        active = '#F6C4B4' if dark else '#A4513D'
    bits = [f'<g fill="none" stroke="{ink}" stroke-linecap="round" stroke-linejoin="round">']
    bits.append(f'<path d="{arc(140, 260)}" stroke-width="1.8" opacity=".20"/>')
    if battery < 0:
        bits.append(f'<path d="{arc(140, 260)}" stroke-width="1.8" opacity=".65" stroke-dasharray="1 3"/>')
    elif battery > 0:
        bits.append(f'<path d="{arc(140, 260 * battery / 100)}" stroke="{active}" stroke-width="1.8"/>')
    paths = [('M13,17 Q16,14.3 19,17', 2),
             ('M10.5,14.5 Q16,9.7 21.5,14.5', 3),
             ('M8,12 Q16,5 24,12', 4)]
    for path, level in paths:
        alpha = 1 if wifi_connected and wifi >= level else .22
        bits.append(f'<path d="{path}" stroke-width="1.7" opacity="{alpha}"/>')
    alpha = 1 if wifi_connected and wifi >= 1 else .22
    bits.append(f'<circle cx="16" cy="20" r="1.2" fill="{ink}" stroke="none" opacity="{alpha}"/>')
    if not wifi_connected:
        bits.append('<path d="M10,9 L22,21" stroke-width="1.5"/>')
    if not validated and wifi_connected:
        bits.append('<path d="M25.5,15 v3.2 M25.5,20.3 v.1" stroke-width="1.5"/>')
    if sim_present:
        for n in range(4):
            alpha = 1 if sim > n else .22
            bits.append(f'<circle cx="{11 + n * 3.3:.1f}" cy="27" r="1" fill="{ink}" stroke="none" opacity="{alpha}"/>')
    else:
        bits.append('<path d="M14,25 L18,29 M18,25 L14,29" stroke-width="1.5"/>')
    if charging:
        bits.append(f'<path d="M28.5,11 l-2,4 h2 l-1,4 3.2,-5 h-2 z" fill="{active}" stroke="{active}" stroke-width=".5"/>')
    bits.append('</g>')
    return ''.join(bits)


def svg(body, width=32, height=32):
    return f'<svg xmlns="http://www.w3.org/2000/svg" width="{width}" height="{height}" viewBox="0 0 {width} {height}">{body}</svg>'


def label(x, y, text, size=18, color='#35594D', weight=500):
    return f'<text x="{x}" y="{y}" fill="{color}" font-family="Arial, sans-serif" font-size="{size}" font-weight="{weight}">{text}</text>'


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    for name, state in [('normal', {}), ('dark', {'dark': True}),
                        ('charging', {'battery': 86, 'charging': True}),
                        ('low-battery', {'battery': 12, 'wifi': 2, 'sim': 1}),
                        ('no-sim', {'battery': 58, 'sim_present': False}),
                        ('unknown-battery', {'battery': -1, 'wifi': 3, 'sim': 2})]:
        (OUT / f'nx-combined-{name}.svg').write_text(svg(icon(**state)))
    body = ['<rect width="1280" height="740" fill="#F4F6F5"/>']
    body += [label(64, 66, 'NX  /  ONE STATUS ICON', 26, weight=700),
             label(64, 103, 'Battery ring  ·  Wi-Fi inside  ·  Cellular signal dots', 19, '#61796D')]
    for x, dark in [(64, False), (652, True)]:
        bg = '#1C352B' if dark else '#FFFFFF'
        fg = '#FFFCF1' if dark else '#35594D'
        body.append(f'<rect x="{x}" y="140" width="564" height="260" rx="30" fill="{bg}"/>')
        body.append(f'<g transform="translate({x+180},150) scale(6)">{icon(dark=dark)}</g>')
        body.append(label(x+30, 374, '68% battery · Wi-Fi 4/4 · SIM signal 3/4', 18, fg))
    states = [('CHARGING', {'battery': 86, 'charging': True}, '86% · charging'),
              ('LOW BATTERY', {'battery': 12, 'wifi': 2, 'sim': 1}, '12% · weak signal'),
              ('NO SIM', {'battery': 58, 'sim_present': False}, '58% · Wi-Fi available'),
              ('UNKNOWN BATTERY', {'battery': -1, 'wifi': 3, 'sim': 2}, 'Unavailable, not 0%')]
    for i, (title, state, caption) in enumerate(states):
        x = 64 + i * 294
        body.append(f'<rect x="{x}" y="428" width="270" height="222" rx="24" fill="#FFFFFF"/>')
        body.append(label(x+22, 461, title, 12, '#61796D', 700))
        body.append(f'<g transform="translate({x+84},474) scale(3.2)">{icon(**state)}</g>')
        body.append(label(x+22, 626, caption, 16))
    body.append(label(64, 698, 'Design preview  ·  Native drawable prepared  ·  SystemUI code integration pending', 15, '#61796D'))
    preview = OUT / 'nx-combined-status-preview.svg'
    preview.write_text(svg(''.join(body), 1280, 740))
    print(preview)


if __name__ == '__main__':
    main()
