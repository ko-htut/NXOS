"""NX pack sounds: a ringtone, a notification sound, an alarm and five UI sounds for every character pack.

Like make_sounds.py, everything is synthesized here: no samples and no borrowed melodies. Each pack gets its own
instruments and scale so its sounds are recognisable next to its wallpaper and icons:

  pack       instruments                          scale
  mowmow     kalimba, bubble pops, a synthesized "mew"   G major pentatonic
  naruto     bamboo flute, taiko                  D minor pentatonic
  erosensi   music box, soft pad                  F major pentatonic
  rouge      electric piano (tremolo), glass      A minor seventh chords
  panda      bamboo marimba, wind chime           C major pentatonic
  mandalay   saung (harp pluck), si and wa (bell and clapper), pat waing drum   C D E G A
  bagan      temple bells, gong, wind chime       E minor pentatonic
  luffy      squeeze box, ship bell, handclaps    G major (sea-shanty feel)
  cypher     square-wave synth, data blips, sub pulse   A minor

Output (copied into the super by work/nx-system/build_nx_system.py):
  out/packs/ringtones/NXP_<pack>_ring.ogg       -> /product/media/audio/ringtones/
  out/packs/notifications/NXP_<pack>_notify.ogg -> /product/media/audio/notifications/
  out/packs/alarms/NXP_<pack>_alarm.ogg         -> /product/media/audio/alarms/
  out/packs/ui/<pack>/{Lock,Unlock,ChargingStarted,WirelessChargingStarted,LowBattery}.ogg
                                                -> /product/media/audio/ui/nx/<pack>/
The NX pack itself uses the original NX sounds from make_sounds.py.

    python3 -I make_pack_sounds.py [pack ...]     # needs ffmpeg with libopus
"""
import math
import random
import struct
import subprocess
import sys
import wave
from array import array
from pathlib import Path

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE))
from make_sounds import RATE, Track, freq  # noqa: E402

OUT = HERE / "out" / "packs"
TITLES = {  # pack: (display name, ringtone, notification, alarm)
    "mowmow": ("Mow Mow", "Playtime", "Mew", "Wake Up Mew"),
    "naruto": ("Naruto", "Ninja Dash", "Ninja Scroll", "Ninja Dawn"),
    "erosensi": ("Erosensi", "Sketchbook", "Pen Tap", "Morning Desk"),
    "rouge": ("Rouge", "Night Window", "Glass", "City Sunrise"),
    "panda": ("Panda", "Bamboo Grove", "Bamboo Tap", "Bamboo Morning"),
    "mandalay": ("Mandalay", "Saung", "Si Wa", "Palace Dawn"),
    "bagan": ("Bagan", "Temple Bells", "Chime", "Sunrise Gong"),
    "luffy": ("Luffy", "Set Sail", "Ship Bell", "Morning Tide"),
    "cypher": ("Nuclear Cypher", "Decrypt", "Packet", "Core Boot"),
}
UI = ("Lock", "Unlock", "ChargingStarted", "WirelessChargingStarted", "LowBattery")


class PackTrack(Track):
    """make_sounds.Track plus the pack instruments."""

    def __init__(self, seconds, seed=7):
        super().__init__(seconds)
        self.rng = random.Random(seed)

    def _out(self, length):
        return array("f", [0.0]) * int(length * RATE)

    def pluck(self, start, note, vel=0.5, length=1.6, bright=0.5, decay=0.996):
        """Karplus-Strong string: the saung (Burmese harp) and other plucks."""
        f = freq(note) if isinstance(note, str) else note
        period = max(2, int(RATE / f))
        buf = [self.rng.uniform(-1, 1) for _ in range(period)]
        # Soften the excitation for a rounder, gut-string tone.
        for _ in range(int((1 - bright) * 3)):
            buf = [(buf[i] + buf[i - 1]) / 2 for i in range(period)]
        out = self._out(length)
        for i in range(len(out)):
            j = i % period
            v = buf[j]
            buf[j] = decay * (v + buf[j - 1]) / 2
            out[i] = vel * v * min(1.0, i / (RATE * 0.002))
        self.add(start, out)

    def flute(self, start, note, vel=0.4, length=0.5, vib=5.5):
        """Bamboo flute: breathy attack, sine with a little 2nd harmonic, vibrato after the attack."""
        f = freq(note)
        out = self._out(length)
        phase, noise = 0.0, 0.0
        for i in range(len(out)):
            t = i / RATE
            depth = 0.012 * min(1.0, max(0.0, (t - 0.12) / 0.15))
            phase += 2 * math.pi * f * (1 + depth * math.sin(2 * math.pi * vib * t)) / RATE
            noise = 0.85 * noise + 0.15 * self.rng.uniform(-1, 1)
            env = min(1.0, t / 0.045) * min(1.0, (length - t) / 0.08)
            breath = noise * (0.35 * math.exp(-t / 0.05) + 0.06)
            out[i] = vel * env * (math.sin(phase) + 0.18 * math.sin(2 * phase) + breath)
        self.add(start, out)

    def drum(self, start, f0=150, f1=58, vel=0.7, length=0.45, tau=0.16, slap=0.25):
        """Taiko / pat waing drum: a pitch-dropping sine body and a short noise slap."""
        out = self._out(length)
        phase, lp = 0.0, 0.0
        for i in range(len(out)):
            t = i / RATE
            f = f1 + (f0 - f1) * math.exp(-t / 0.045)
            phase += 2 * math.pi * f / RATE
            lp = 0.7 * lp + 0.3 * self.rng.uniform(-1, 1)
            out[i] = vel * (math.sin(phase) * math.exp(-t / tau) + slap * lp * math.exp(-t / 0.012))
        self.add(start, out)

    def musicbox(self, start, note, vel=0.4, length=1.6):
        """Music box tine: bright, quick metallic attack, long soft tail."""
        f = freq(note)
        out = self._out(length)
        for i in range(len(out)):
            t = i / RATE
            s = (math.sin(2 * math.pi * f * t) * math.exp(-t / 0.7)
                 + 0.25 * math.sin(2 * math.pi * 3.0 * f * t) * math.exp(-t / 0.18)
                 + 0.18 * math.sin(2 * math.pi * 6.3 * f * t) * math.exp(-t / 0.03))
            out[i] = vel * min(1.0, t / 0.002) * s
        self.add(start, out)

    def epiano(self, start, note, vel=0.35, length=1.6, trem=4.6):
        """Electric piano: sine body, a bell-like bark on the attack, slow tremolo."""
        f = freq(note)
        out = self._out(length)
        for i in range(len(out)):
            t = i / RATE
            tr = 1 - 0.14 * (1 - math.cos(2 * math.pi * trem * t)) / 2
            s = (math.sin(2 * math.pi * f * t) * math.exp(-t / 1.1)
                 + 0.3 * math.sin(2 * math.pi * 2 * f * t) * math.exp(-t / 0.4)
                 + 0.1 * math.sin(2 * math.pi * 14 * f * t) * math.exp(-t / 0.015))
            out[i] = vel * min(1.0, t / 0.004) * tr * s * min(1.0, (length - t) / 0.06)
        self.add(start, out)

    def marimba(self, start, note, vel=0.5, length=0.7):
        """Bamboo marimba: a woody sine with a quick 4th-partial knock."""
        f = freq(note)
        out = self._out(length)
        for i in range(len(out)):
            t = i / RATE
            s = (math.sin(2 * math.pi * f * t) * math.exp(-t / 0.22)
                 + 0.45 * math.sin(2 * math.pi * 4 * f * t) * math.exp(-t / 0.03)
                 + 0.15 * math.sin(2 * math.pi * 9.9 * f * t) * math.exp(-t / 0.008))
            out[i] = vel * min(1.0, t / 0.002) * s
        self.add(start, out)

    def gong(self, start, note, vel=0.4, length=4.0):
        """Temple gong: inharmonic partials with slow decays and a gentle beat."""
        f = freq(note)
        out = self._out(length)
        parts = ((1.0, 1.0, 2.6), (1.006, .6, 2.4), (1.48, .45, 1.6), (2.13, .3, 1.1), (2.76, .22, .8), (3.55, .12, .5))
        for i in range(len(out)):
            t = i / RATE
            s = sum(a * math.sin(2 * math.pi * f * r * t) * math.exp(-t / d) for r, a, d in parts)
            out[i] = vel * min(1.0, t / 0.02) * s * min(1.0, (length - t) / 0.2)
        self.add(start, out)

    def mew(self, start, f0=620, peak=880, f1=520, vel=0.45, length=0.38):
        """A small synthesized kitten 'mew': a rising then falling glide with soft harmonics and vibrato."""
        out = self._out(length)
        phase = 0.0
        for i in range(len(out)):
            t = i / RATE
            k = t / length
            f = f0 + (peak - f0) * math.sin(math.pi * min(1.0, k / 0.55) / 2) if k < 0.55 else \
                peak + (f1 - peak) * (k - 0.55) / 0.45
            f *= 1 + 0.01 * math.sin(2 * math.pi * 7 * t)
            phase += 2 * math.pi * f / RATE
            open_ = min(1.0, k / 0.25)  # the "m": harmonics open up after the start
            s = (math.sin(phase) + open_ * (0.45 * math.sin(2 * phase) + 0.25 * math.sin(3 * phase)
                                            + 0.12 * math.sin(4 * phase)))
            env = math.sin(math.pi * min(1.0, k)) ** 0.6
            out[i] = vel * env * s
        self.add(start, out)

    def clapper(self, start, vel=0.5, length=0.08):
        """Wa: the Burmese bamboo clapper, a short bright knock."""
        out = self._out(length)
        hp, last = 0.0, 0.0
        for i in range(len(out)):
            t = i / RATE
            n = self.rng.uniform(-1, 1)
            hp = 0.6 * (hp + n - last)
            last = n
            out[i] = vel * (hp * 0.5 + math.sin(2 * math.pi * 1800 * t)) * math.exp(-t / 0.012)
        self.add(start, out)

    def accordion(self, start, note, vel=0.35, length=0.5, beat=5.2):
        """Squeeze box: two slightly detuned reeds (odd-heavy harmonics) with a bellows swell."""
        f = freq(note)
        out = self._out(length)
        p1 = p2 = 0.0
        for i in range(len(out)):
            t = i / RATE
            p1 += 2 * math.pi * f / RATE
            p2 += 2 * math.pi * f * 1.004 / RATE
            reed = sum((math.sin(k * p1) + math.sin(k * p2)) / k ** 1.25 for k in (1, 2, 3, 5))
            env = min(1.0, t / 0.03) * min(1.0, (length - t) / 0.05) * (0.9 + 0.1 * math.sin(2 * math.pi * beat * t))
            out[i] = vel * 0.3 * env * reed
        self.add(start, out)

    def clap(self, start, vel=0.4):
        """Handclap: three quick noise bursts through a crude band-pass."""
        for k, d in enumerate((0.0, 0.011, 0.023)):
            out = self._out(0.16 if k == 2 else 0.02)
            lp = hp = last = 0.0
            for i in range(len(out)):
                t = i / RATE
                n = self.rng.uniform(-1, 1)
                lp = 0.55 * lp + 0.45 * n
                hp = 0.8 * (hp + lp - last)
                last = lp
                out[i] = vel * hp * math.exp(-t / (0.045 if k == 2 else 0.006))
            self.add(start + d, out)

    def chip(self, start, note, vel=0.3, length=0.2, duty=0.25, slide=0.0):
        """Square-ish synth lead: band-limited pulse (odd/even partials), fast attack, short release."""
        f = freq(note) if isinstance(note, str) else note
        out = self._out(length)
        phase = 0.0
        for i in range(len(out)):
            t = i / RATE
            phase += 2 * math.pi * f * (1 + slide * t / length) / RATE
            wave = sum(math.sin(k * math.pi * duty) * math.sin(k * phase) / k for k in range(1, 9))
            env = min(1.0, t / 0.004) * min(1.0, (length - t) / 0.03)
            out[i] = vel * 0.7 * env * wave
        self.add(start, out)

    def blip(self, start, f0=2400, f1=1200, vel=0.3, length=0.05):
        """A data blip: a fast falling sine chirp."""
        out = self._out(length)
        phase = 0.0
        for i in range(len(out)):
            t = i / RATE
            phase += 2 * math.pi * (f0 + (f1 - f0) * t / length) / RATE
            out[i] = vel * math.sin(phase) * (1 - t / length)
        self.add(start, out)

    def sub(self, start, note, vel=0.5, length=0.4):
        """Sub pulse: a low sine with a quick pitch drop."""
        f = freq(note)
        out = self._out(length)
        phase = 0.0
        for i in range(len(out)):
            t = i / RATE
            phase += 2 * math.pi * f * (1 + 0.6 * math.exp(-t / 0.02)) / RATE
            out[i] = vel * math.sin(phase) * math.exp(-t / (length * 0.45))
        self.add(start, out)

    def chimes(self, start, notes, vel=0.25, spread=0.09):
        """A wind chime: a few bell notes in a loose, seeded order."""
        for i, n in enumerate(notes):
            self.bell(start + i * spread + self.rng.uniform(0, spread * 0.4), n, vel * self.rng.uniform(.7, 1), 1.6)

    def save(self, path, title, target=-13.0, peak=0.85, fade_out=0.04):
        buf = self.buf
        n = len(buf)
        fo = int(fade_out * RATE)
        for i in range(fo):
            buf[n - 1 - i] *= i / fo
        m = max(abs(x) for x in buf) or 1.0
        scale = peak / m
        path.parent.mkdir(parents=True, exist_ok=True)
        wav = path.with_suffix(".wav")
        with wave.open(str(wav), "wb") as w:
            w.setnchannels(1)
            w.setsampwidth(2)
            w.setframerate(RATE)
            w.writeframes(b"".join(struct.pack("<h", int(max(-1, min(1, x * scale)) * 32767)) for x in buf))
        # Two-pass loudness: measure (EBU R128), then gain to the target with a limiter at -2 dBFS (Opus can overshoot by about 1 dB), so every
        # pack's sounds play about as loud as the NX ones.
        # R128 measures in 400 ms blocks, so UI sounds shorter than that are padded with silence for the meter.
        meter = subprocess.run(["ffmpeg", "-hide_banner", "-nostats", "-i", str(wav), "-af", "apad=pad_dur=0.6,ebur128",
                                "-f", "null", "-"], capture_output=True, text=True).stderr
        lufs = float(meter.rsplit("I:", 1)[1].split("LUFS")[0])
        if lufs < -50:
            raise SystemExit(f"{path.name}: loudness not measurable ({lufs} LUFS)")
        gain = min(target - lufs, 12.0)
        subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", str(wav),
                        "-af", f"volume={gain:.2f}dB,alimiter=limit=0.79:attack=1:release=40:level=false",
                        "-c:a", "libopus", "-b:a", "96k", "-metadata", f"title={title}", "-metadata", "artist=NX OS",
                        str(path)], check=True)
        wav.unlink()
        print(f"{path.relative_to(OUT)}  {n / RATE:.2f}s  {lufs:+.1f} -> {target:.0f} LUFS  {title}")


def at(t, start, beat, notes, voice, **kw):
    """notes: (beat, note) or (beat, note, vel)."""
    for item in notes:
        extra = dict(kw)
        if len(item) > 2:
            extra["vel"] = item[2]
        getattr(t, voice)(start + item[0] * beat, item[1], **extra)


# ---------------------------------------------------------------- Mow Mow: kalimba, bubbles, mews (G pentatonic)

def mowmow():
    beat = 60 / 124
    ring = PackTrack(beat * 8 + 0.7)
    at(ring, .05, beat, [(0, "G5"), (.5, "B5"), (1, "D6"), (1.5, "B5"), (2, "E6"), (2.5, "D6"), (3, "B5"),
                         (4, "A5"), (4.5, "B5"), (5, "D6"), (5.5, "E6"), (6, "D6"), (6.5, "B5"), (7, "G5")], "kalimba", vel=.45)
    ring.mew(.05 + 3.4 * beat, 640, 920, 560, .4, .34)
    ring.mew(.05 + 7.3 * beat, 700, 1000, 640, .42, .36)
    for b in (1.75, 5.75):
        ring.bubble(.05 + b * beat, 600, 1300, .22)
    for b, n in ((0, "G2"), (2, "E3"), (4, "C3"), (6, "D3")):
        ring.pad(.05 + b * beat, n, .1, beat * 2)
    notify = PackTrack(.75)
    notify.bubble(.01, 520, 1250, .4, .12)
    notify.mew(.1, 700, 1040, 680, .5, .32)
    alarm = PackTrack(beat * 16 + .8)
    for p in range(4):
        v = .25 + .1 * p
        at(alarm, .05 + p * 4 * beat, beat, [(0, "G5"), (.5, "B5"), (1, "D6"), (2, "E6"), (2.5, "D6")], "kalimba", vel=v)
        alarm.mew(.05 + (p * 4 + 3) * beat, 620 + 40 * p, 940 + 60 * p, 600, v + .1, .36)
    ui = {}
    t = PackTrack(.4); t.mew(.01, 760, 820, 520, .45, .26); ui["Lock"] = t
    t = PackTrack(.4); t.mew(.01, 560, 980, 900, .45, .26); ui["Unlock"] = t
    t = PackTrack(.7); t.bubble(.01, 420, 900, .35, .12); t.kalimba(.1, "D6", .35, .45, .12); t.mew(.2, 700, 1000, 760, .35, .3)
    ui["ChargingStarted"] = t
    t = PackTrack(.7); t.bubble(.01, 420, 900, .35, .12); t.kalimba(.1, "G6", .35, .45, .12); t.mew(.2, 760, 1080, 820, .35, .3)
    ui["WirelessChargingStarted"] = t
    t = PackTrack(.7); t.mew(.01, 700, 720, 420, .45, .55); ui["LowBattery"] = t
    return ring, notify, alarm, ui


# ---------------------------------------------------------------- Naruto: bamboo flute and taiko (D minor pentatonic)

def naruto():
    beat = 60 / 136
    ring = PackTrack(beat * 8 + .7)
    for bar in range(4):
        for b, v in ((0, .7), (1.5, .45), (2, .6)) if bar % 2 == 0 else ((0, .7), (.75, .4), (1, .5), (1.5, .55)):
            ring.drum(.05 + (bar * 2 + b) * beat, vel=v)
    at(ring, .05, beat, [(0, "D5"), (.5, "F5"), (1, "G5"), (1.5, "A5"), (2, "C6"), (3, "A5"), (3.5, "G5"),
                         (4, "A5"), (4.5, "C6"), (5, "D6"), (6, "C6"), (6.5, "A5"), (7, "D6")], "flute", vel=.42, length=beat * .9)
    notify = PackTrack(.9)
    notify.drum(.01, 190, 70, .55, .35, .12)
    notify.flute(.08, "A5", .45, .18); notify.flute(.24, "D6", .5, .55)
    alarm = PackTrack(beat * 16 + .8)
    for p in range(4):
        v = .3 + .1 * p
        for b in range(0, 4):
            alarm.drum(.05 + (p * 4 + b) * beat, vel=v + .1)
        at(alarm, .05 + p * 4 * beat, beat, [(0, "D5"), (1, "F5"), (1.5, "G5"), (2, "A5"), (3, "D6" if p > 1 else "C6")],
           "flute", vel=v, length=beat * .9)
    ui = {}
    t = PackTrack(.35); t.drum(.01, 320, 180, .5, .3, .06, .4); ui["Lock"] = t
    t = PackTrack(.4); t.flute(.01, "A5", .45, .12); t.flute(.1, "D6", .45, .22); ui["Unlock"] = t
    t = PackTrack(.8); t.drum(.01, 200, 70, .5, .4, .12); t.flute(.1, "D6", .4, .12); t.flute(.2, "F6", .4, .12); t.flute(.3, "A6", .45, .3)
    ui["ChargingStarted"] = t
    t = PackTrack(.8); t.drum(.01, 200, 70, .5, .4, .12); t.flute(.1, "G6", .4, .12); t.flute(.2, "A6", .4, .12); t.flute(.3, "D7", .45, .3)
    ui["WirelessChargingStarted"] = t
    t = PackTrack(.9); t.flute(.01, "A5", .45, .3); t.flute(.3, "D5", .45, .5); ui["LowBattery"] = t
    return ring, notify, alarm, ui


# ---------------------------------------------------------------- Erosensi: music box and soft pad (F major pentatonic)

def erosensi():
    beat = 60 / 96
    ring = PackTrack(beat * 8 + 1.2)
    at(ring, .05, beat, [(0, "F5"), (.5, "A5"), (1, "C6"), (2, "D6"), (2.5, "C6"), (3, "A5"),
                         (4, "G5"), (4.5, "A5"), (5, "C6"), (5.5, "F6"), (6, "D6"), (7, "C6")], "musicbox", vel=.42)
    for b, n in ((0, "F3"), (2, "D3"), (4, "A#2"), (6, "C3")):
        ring.pad(.05 + b * beat, n, .1, beat * 2)
    notify = PackTrack(1.3)
    notify.clapper(.01, .18, .05)
    notify.musicbox(.06, "C6", .4, 1.2); notify.musicbox(.2, "F6", .4, 1.1)
    alarm = PackTrack(beat * 16 + 1.2)
    for p in range(4):
        at(alarm, .05 + p * 4 * beat, beat, [(0, "F5"), (.5, "A5"), (1, "C6"), (2, "D6"), (2.5, "F6" if p > 1 else "C6"), (3, "A5")],
           "musicbox", vel=.25 + .1 * p)
        alarm.pad(.05 + p * 4 * beat, "F3", .08 + .02 * p, beat * 4)
    ui = {}
    t = PackTrack(.5); t.musicbox(.01, "A6", .4, .45); t.musicbox(.08, "F6", .35, .4); ui["Lock"] = t
    t = PackTrack(.5); t.musicbox(.01, "F6", .35, .45); t.musicbox(.08, "C7", .4, .4); ui["Unlock"] = t
    t = PackTrack(.9); at(t, .01, .08, [(0, "F6"), (1, "A6"), (2, "C7")], "musicbox", vel=.35, length=.8); ui["ChargingStarted"] = t
    t = PackTrack(.9); at(t, .01, .08, [(0, "C6"), (1, "F6"), (2, "C7")], "musicbox", vel=.35, length=.8); ui["WirelessChargingStarted"] = t
    t = PackTrack(1.0); t.musicbox(.01, "C6", .4, .8); t.musicbox(.25, "F5", .4, .7); ui["LowBattery"] = t
    return ring, notify, alarm, ui


# ---------------------------------------------------------------- Rouge: electric piano and glass (A minor 7ths)

def rouge():
    beat = 60 / 84
    ring = PackTrack(beat * 8 + 1.4)
    chords = (("A3", "C4", "E4", "G4"), ("D3", "F4", "A4", "C5"), ("G3", "B3", "D4", "F4"), ("C3", "E4", "G4", "B4"))
    for bar, ch in enumerate(chords):
        for i, n in enumerate(ch):
            ring.epiano(.05 + bar * 2 * beat + i * .03, n, .22, beat * 2)
    at(ring, .05, beat, [(.5, "E5"), (1, "G5"), (1.5, "A5"), (2.5, "C6"), (3, "A5"), (4.5, "B5"), (5, "D6"),
                         (6.5, "E6"), (7, "D6")], "epiano", vel=.3, length=beat * 1.2)
    notify = PackTrack(1.4)
    notify.bell(.01, "E7", .3, .9)
    for i, n in enumerate(("A4", "C5", "E5", "G5")):
        notify.epiano(.06 + i * .04, n, .22, 1.2)
    alarm = PackTrack(beat * 16 + 1.4)
    for p in range(4):
        for bar in range(2):
            ch = chords[(p * 2 + bar) % 4]
            for i, n in enumerate(ch):
                alarm.epiano(.05 + (p * 4 + bar * 2) * beat + i * .04, n, .15 + .05 * p, beat * 2)
        alarm.epiano(.05 + (p * 4 + 1) * beat, ("E5", "G5", "A5", "C6")[p], .25 + .05 * p, beat * 2)
    ui = {}
    t = PackTrack(.5); t.epiano(.01, "E5", .35, .45); t.epiano(.08, "A4", .3, .4); ui["Lock"] = t
    t = PackTrack(.5); t.epiano(.01, "A4", .3, .45); t.epiano(.08, "E5", .35, .4); ui["Unlock"] = t
    t = PackTrack(1.0); t.bell(.01, "E7", .2, .6)
    for i, n in enumerate(("A4", "C5", "E5", "G5")):
        t.epiano(.05 + i * .06, n, .25, .9)
    ui["ChargingStarted"] = t
    t = PackTrack(1.0); t.bell(.01, "B7", .2, .6)
    for i, n in enumerate(("C5", "E5", "G5", "B5")):
        t.epiano(.05 + i * .06, n, .25, .9)
    ui["WirelessChargingStarted"] = t
    t = PackTrack(1.0); t.epiano(.01, "E5", .35, .5); t.epiano(.28, "A4", .35, .7); ui["LowBattery"] = t
    return ring, notify, alarm, ui


# ---------------------------------------------------------------- Panda: bamboo marimba and wind chime (C pentatonic)

def panda():
    beat = 60 / 112
    ring = PackTrack(beat * 8 + .9)
    at(ring, .05, beat, [(0, "C5"), (.5, "E5"), (1, "G5"), (1.5, "E5"), (2, "A5"), (2.5, "G5"), (3, "E5"), (3.5, "D5"),
                         (4, "E5"), (4.5, "G5"), (5, "A5"), (5.5, "C6"), (6, "A5"), (6.5, "G5"), (7, "C6")], "marimba", vel=.5)
    at(ring, .05, beat, [(0, "C3"), (2, "A2"), (4, "F2"), (6, "G2")], "marimba", vel=.4, length=1.0)
    ring.chimes(.05 + 7.4 * beat, ["C7", "E7", "G7", "A7"], .15)
    notify = PackTrack(1.1)
    notify.marimba(.01, "C6", .55, .5); notify.marimba(.11, "G6", .55, .6)
    notify.chimes(.25, ["E7", "A7"], .12)
    alarm = PackTrack(beat * 16 + .9)
    for p in range(4):
        at(alarm, .05 + p * 4 * beat, beat, [(0, "C5"), (.5, "E5"), (1, "G5"), (2, "A5"), (2.5, "G5"), (3, "C6")],
           "marimba", vel=.3 + .1 * p)
        alarm.chimes(.05 + (p * 4 + 3.5) * beat, ["C7", "E7", "G7"], .1 + .03 * p)
    ui = {}
    t = PackTrack(.4); t.marimba(.01, "G5", .5, .3); t.marimba(.07, "C5", .45, .3); ui["Lock"] = t
    t = PackTrack(.4); t.marimba(.01, "C5", .45, .3); t.marimba(.07, "G5", .5, .3); ui["Unlock"] = t
    t = PackTrack(.9); at(t, .01, .07, [(0, "C6"), (1, "E6"), (2, "G6")], "marimba", vel=.45, length=.4); t.chimes(.25, ["C7", "G7"], .12)
    ui["ChargingStarted"] = t
    t = PackTrack(.9); at(t, .01, .07, [(0, "G5"), (1, "C6"), (2, "G6")], "marimba", vel=.45, length=.4); t.chimes(.25, ["E7", "A7"], .12)
    ui["WirelessChargingStarted"] = t
    t = PackTrack(.8); t.marimba(.01, "E5", .5, .4); t.marimba(.25, "C5", .5, .5); ui["LowBattery"] = t
    return ring, notify, alarm, ui


# ---------------------------------------------------------------- Mandalay: saung, si and wa, pat waing (C D E G A)

def mandalay():
    beat = 60 / 108
    ring = PackTrack(beat * 8 + 1.0)
    at(ring, .05, beat, [(0, "E5"), (.5, "G5"), (1, "A5"), (1.5, "G5"), (2, "E5"), (2.5, "D5"), (3, "C5"),
                         (4, "D5"), (4.5, "E5"), (5, "G5"), (5.5, "A5"), (6, "C6"), (6.5, "A5"), (7, "G5")], "pluck", vel=.5, bright=.7)
    at(ring, .05, beat, [(0, "C4"), (2, "A3"), (4, "G3"), (6, "C4")], "pluck", vel=.35, bright=.3, length=2.0)
    for b in range(8):  # si on the beat, wa off the beat: the Burmese time-keeping pair
        ring.bell(.05 + b * beat, "E7", .14, .5)
        ring.clapper(.05 + (b + .5) * beat, .2)
    for b in (0, 3.5, 4, 7.5):
        ring.drum(.05 + b * beat, 260, 170, .35, .35, .1, .2)
    notify = PackTrack(1.1)
    notify.bell(.01, "E7", .25, .6)
    notify.pluck(.06, "G5", .5, 1.0, .7); notify.pluck(.2, "C6", .5, .9, .7)
    alarm = PackTrack(beat * 16 + 1.0)
    for p in range(4):
        at(alarm, .05 + p * 4 * beat, beat, [(0, "C5"), (.5, "D5"), (1, "E5"), (1.5, "G5"), (2, "A5"), (3, "C6" if p > 1 else "G5")],
           "pluck", vel=.3 + .1 * p, bright=.7)
        for b in range(4):
            alarm.bell(.05 + (p * 4 + b) * beat, "E7", .08 + .03 * p, .4)
        alarm.drum(.05 + p * 4 * beat, 260, 170, .25 + .08 * p, .35, .1, .2)
    ui = {}
    t = PackTrack(.4); t.clapper(.01, .45); t.pluck(.04, "C5", .4, .35, .6); ui["Lock"] = t
    t = PackTrack(.4); t.bell(.01, "E7", .25, .3); t.pluck(.03, "G5", .4, .35, .7); ui["Unlock"] = t
    t = PackTrack(.9); t.bell(.01, "E7", .2, .5); at(t, .04, .07, [(0, "C6"), (1, "E6"), (2, "G6")], "pluck", vel=.4, length=.6, bright=.7)
    ui["ChargingStarted"] = t
    t = PackTrack(.9); t.bell(.01, "A7", .2, .5); at(t, .04, .07, [(0, "G5"), (1, "C6"), (2, "A6")], "pluck", vel=.4, length=.6, bright=.7)
    ui["WirelessChargingStarted"] = t
    t = PackTrack(.9); t.pluck(.01, "E5", .45, .5, .6); t.pluck(.28, "C5", .45, .6, .5); ui["LowBattery"] = t
    return ring, notify, alarm, ui


# ---------------------------------------------------------------- Bagan: temple bells, gong, wind chime (E minor pentatonic)

def bagan():
    beat = 60 / 76
    ring = PackTrack(beat * 8 + 2.0)
    for b in (0, 4):
        ring.gong(.05 + b * beat, "E2", .35, beat * 4 + 1.5)
    at(ring, .05, beat, [(.5, "E5"), (1, "G5"), (1.5, "A5"), (2.5, "B5"), (3, "A5"),
                         (4.5, "D6"), (5, "B5"), (5.5, "A5"), (6.5, "G5"), (7, "E5")], "bell", vel=.32, length=2.2)
    ring.chimes(.05 + 3.5 * beat, ["B6", "D7", "E7", "G7"], .12)
    notify = PackTrack(1.8)
    notify.bell(.01, "B5", .4, 1.6)
    notify.chimes(.12, ["E7", "G7", "B7"], .12, .07)
    alarm = PackTrack(beat * 16 + 2.0)
    for p in range(4):
        alarm.gong(.05 + p * 4 * beat, "E2", .25 + .07 * p, beat * 4 + 1.2)
        at(alarm, .05 + p * 4 * beat, beat, [(.5, "E5"), (1, "G5"), (1.5, "B5"), (2.5, "E6" if p > 1 else "A5")],
           "bell", vel=.22 + .07 * p, length=2.0)
        alarm.chimes(.05 + (p * 4 + 3) * beat, ["B6", "E7", "G7"], .08 + .03 * p)
    ui = {}
    t = PackTrack(.6); t.bell(.01, "B5", .4, .55); ui["Lock"] = t
    t = PackTrack(.6); t.bell(.01, "E6", .4, .55); ui["Unlock"] = t
    t = PackTrack(1.0); t.gong(.01, "E3", .2, .9); t.chimes(.05, ["E6", "G6", "B6"], .25, .08); ui["ChargingStarted"] = t
    t = PackTrack(1.0); t.gong(.01, "E3", .2, .9); t.chimes(.05, ["B6", "E7", "G7"], .25, .08); ui["WirelessChargingStarted"] = t
    t = PackTrack(1.2); t.bell(.01, "B4", .4, .7); t.bell(.32, "E4", .4, .8); ui["LowBattery"] = t
    return ring, notify, alarm, ui


# ---------------------------------------------------------------- Luffy: squeeze box, ship bell, handclaps (G major)

def luffy():
    beat = 60 / 150
    tune = [(0, "D5"), (.5, "G5"), (1, "G5"), (1.5, "A5"), (2, "B5"), (2.5, "G5"), (3, "D6"),
            (4, "C6"), (4.5, "B5"), (5, "A5"), (5.5, "B5"), (6, "G5"), (7, "D5")]
    bass = [(0, "G3"), (2, "D3"), (4, "C3"), (6, "D3")]
    ring = PackTrack(beat * 16 + .8)
    for rep in range(2):
        o = .05 + rep * 8 * beat
        at(ring, o, beat, tune, "accordion", vel=.4, length=beat * .45)
        at(ring, o, beat, [(b, n) for b, n in bass], "accordion", vel=.22, length=beat * 1.8)
        for b in range(8):
            if b % 2 == 1:
                ring.clap(o + b * beat, vel=.35)
        ring.bell(o, "G5" if rep == 0 else "D6", .22, 1.4)
    notify = PackTrack(1.4)
    notify.bell(.01, "D6", .38, 1.2); notify.bell(.16, "G6", .32, 1.2)
    alarm = PackTrack(beat * 32 + 1.0)
    for p in range(4):
        o = .05 + p * 8 * beat
        v = .26 + .06 * p
        at(alarm, o, beat, tune, "accordion", vel=v, length=beat * .45)
        at(alarm, o, beat, bass, "accordion", vel=v * .55, length=beat * 1.8)
        alarm.bell(o, "G5", v * .6, 1.4)
        if p > 0:
            for b in range(1, 8, 2):
                alarm.clap(o + b * beat, vel=.2 + .06 * p)
    ui = {}
    t = PackTrack(.5); t.bell(.01, "G5", .35, .45); ui["Lock"] = t
    t = PackTrack(.5); t.accordion(.01, "D6", .32, .12); t.accordion(.11, "G6", .32, .3); ui["Unlock"] = t
    t = PackTrack(1.0); t.clap(.01, .3); at(t, .08, .1, [(0, "G5"), (1, "B5"), (2, "D6")], "accordion", vel=.3, length=.12)
    t.bell(.36, "G6", .3, .6); ui["ChargingStarted"] = t
    t = PackTrack(1.0); t.clap(.01, .3); at(t, .08, .1, [(0, "B5"), (1, "D6"), (2, "G6")], "accordion", vel=.3, length=.12)
    t.bell(.36, "B6", .3, .6); ui["WirelessChargingStarted"] = t
    t = PackTrack(1.0); t.accordion(.01, "A5", .32, .3); t.accordion(.32, "D5", .32, .5); ui["LowBattery"] = t
    return ring, notify, alarm, ui


# ---------------------------------------------------------------- Nuclear Cypher: square synth, blips, sub (A minor)

def cypher():
    beat = 60 / 128
    arp = ["A4", "C5", "E5", "A5", "E5", "C5", "G4", "B4", "D5", "G5", "D5", "B4",
           "F4", "A4", "C5", "F5", "C5", "A4", "E4", "G#4", "B4", "E5", "B4", "G#4"]
    ring = PackTrack(beat * 16 + .6)
    for rep in range(2):
        o = .05 + rep * 8 * beat
        for i, n in enumerate(arp):
            ring.chip(o + i * beat / 3, n, vel=.26, length=beat / 3 * .8)
        for b, n in enumerate(("A2", "A2", "G2", "G2", "F2", "F2", "E2", "E2")):
            ring.sub(o + b * beat, n, vel=.55, length=beat * .9)
        for b in range(8):
            ring.blip(o + b * beat + beat / 2, 3200, 1800, .12, .03)
    notify = PackTrack(.7)
    notify.blip(.01, 2600, 1500, .3, .05); notify.chip(.08, "E6", .3, .09); notify.chip(.18, "A6", .3, .16)
    alarm = PackTrack(beat * 32 + .8)
    for p in range(4):
        o = .05 + p * 8 * beat
        v = .16 + .05 * p
        for i, n in enumerate(arp):
            alarm.chip(o + i * beat / 3, n, vel=v, length=beat / 3 * .8)
        for b in range(8):
            alarm.sub(o + b * beat, "A2" if b < 4 else "E2", vel=v * 2, length=beat * .9)
    ui = {}
    t = PackTrack(.3); t.chip(.01, "E5", .3, .06, duty=.5); t.chip(.07, "A4", .3, .1, duty=.5); ui["Lock"] = t
    t = PackTrack(.3); t.chip(.01, "A5", .3, .06, duty=.5); t.chip(.07, "E6", .3, .1, duty=.5); ui["Unlock"] = t
    t = PackTrack(.7); t.sub(.01, "A2", .5, .3)
    for i, n in enumerate(("A5", "C6", "E6", "A6")):
        t.chip(.05 + i * .06, n, .25, .07)
    ui["ChargingStarted"] = t
    t = PackTrack(.7); t.sub(.01, "A2", .5, .3)
    for i, n in enumerate(("E6", "G6", "B6", "E7")):
        t.chip(.05 + i * .06, n, .22, .07)
    ui["WirelessChargingStarted"] = t
    t = PackTrack(.8); t.chip(.01, "E5", .3, .2, slide=-.3); t.chip(.25, "A4", .3, .35, slide=-.3); ui["LowBattery"] = t
    return ring, notify, alarm, ui


PACKS = {"mowmow": mowmow, "naruto": naruto, "erosensi": erosensi, "rouge": rouge, "panda": panda,
         "mandalay": mandalay, "bagan": bagan, "luffy": luffy, "cypher": cypher}


def outputs():
    """Super image paths -> files, for build_nx_system.py."""
    files = {}
    for pack in PACKS:
        files[f"/system/product/media/audio/ringtones/NXP_{pack}_ring.ogg"] = OUT / "ringtones" / f"NXP_{pack}_ring.ogg"
        files[f"/system/product/media/audio/notifications/NXP_{pack}_notify.ogg"] = OUT / "notifications" / f"NXP_{pack}_notify.ogg"
        files[f"/system/product/media/audio/alarms/NXP_{pack}_alarm.ogg"] = OUT / "alarms" / f"NXP_{pack}_alarm.ogg"
        for name in UI:
            files[f"/system/product/media/audio/ui/nx/{pack}/{name}.ogg"] = OUT / "ui" / pack / f"{name}.ogg"
    return files


def build(pack):
    name, ring_t, notify_t, alarm_t = TITLES[pack]
    ring, notify, alarm, ui = PACKS[pack]()
    # Targets match the NX originals: NX Hello -12.5, NX Pop -13.7 LUFS; UI sounds sit quieter.
    ring.save(OUT / "ringtones" / f"NXP_{pack}_ring.ogg", f"{name} {ring_t}", target=-13)
    notify.save(OUT / "notifications" / f"NXP_{pack}_notify.ogg", f"{name} {notify_t}", target=-13.5, fade_out=.02)
    alarm.save(OUT / "alarms" / f"NXP_{pack}_alarm.ogg", f"{name} {alarm_t}", target=-14)
    for k in UI:
        ui[k].save(OUT / "ui" / pack / f"{k}.ogg", f"{name} {k}", target=-17, fade_out=.02)


if __name__ == "__main__":
    for p in sys.argv[1:] or PACKS:
        build(p)
