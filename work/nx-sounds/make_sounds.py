"""NX sound pack: original, synthesized NX sounds (no samples).

Timbres:
  kalimba  - sine + 2nd/3rd harmonics + a quick inharmonic "tine" click, exponential decay
  bell     - partials 1 : 2.76 : 5.4 with separate decays (soft glass bell)
  bubble   - short sine with an upward pitch glide (the NX "pop")

All melodies use the C major pentatonic scale (C D E G A), the friendly NX palette.
Output: out/<group>/<Name>.ogg (Opus, 48 kHz mono) plus .wav previews in out/wav/.

    python3 make_sounds.py        # needs ffmpeg with libopus on PATH
"""
import math
import struct
import subprocess
import wave
from array import array
from pathlib import Path

RATE = 48000
HERE = Path(__file__).resolve().parent
OUT = HERE / "out"

NOTE = {"C": 0, "D": 2, "E": 4, "F": 5, "G": 7, "A": 9, "B": 11}


def freq(name):
    """'A4' -> 440 Hz; 'C#5' style sharps allowed."""
    pitch, octave = name[:-1], int(name[-1])
    semis = NOTE[pitch[0]] + (1 if "#" in pitch else 0)
    return 440.0 * 2 ** ((semis + 12 * (octave + 1) - 69) / 12)


class Track:
    def __init__(self, seconds):
        self.buf = array("f", [0.0]) * int(seconds * RATE)

    def add(self, start, samples):
        i0 = int(start * RATE)
        n = min(len(samples), len(self.buf) - i0)
        for i in range(n):
            self.buf[i0 + i] += samples[i]

    def kalimba(self, start, note, vel=0.5, length=1.4, tau=0.45):
        f = freq(note)
        n = int(length * RATE)
        out = array("f", [0.0]) * n
        for i in range(n):
            t = i / RATE
            atk = min(1.0, t / 0.004)
            body = (math.sin(2 * math.pi * f * t) + 0.22 * math.sin(2 * math.pi * 2 * f * t) * math.exp(-t / (tau * 0.5))
                    + 0.08 * math.sin(2 * math.pi * 3 * f * t) * math.exp(-t / (tau * 0.3)))
            tine = 0.12 * math.sin(2 * math.pi * 5.4 * f * t) * math.exp(-t / 0.02)
            out[i] = vel * atk * math.exp(-t / tau) * (body + tine)
        self.add(start, out)

    def bell(self, start, note, vel=0.4, length=2.2):
        f = freq(note)
        n = int(length * RATE)
        out = array("f", [0.0]) * n
        for i in range(n):
            t = i / RATE
            atk = min(1.0, t / 0.003)
            s = (math.sin(2 * math.pi * f * t) * math.exp(-t / 0.9)
                 + 0.35 * math.sin(2 * math.pi * 2.76 * f * t) * math.exp(-t / 0.35)
                 + 0.12 * math.sin(2 * math.pi * 5.4 * f * t) * math.exp(-t / 0.12))
            out[i] = vel * atk * s
        self.add(start, out)

    def bubble(self, start, f0, f1, vel=0.5, length=0.16):
        n = int(length * RATE)
        out = array("f", [0.0]) * n
        phase = 0.0
        for i in range(n):
            t = i / RATE
            k = t / length
            f = f0 * (f1 / f0) ** min(1.0, k * 1.6)
            phase += 2 * math.pi * f / RATE
            env = min(1.0, t / 0.003) * math.exp(-t / (length * 0.35))
            out[i] = vel * env * math.sin(phase)
        self.add(start, out)

    def pad(self, start, note, vel=0.12, length=2.0):
        """Very soft sustained low tone under the melody."""
        f = freq(note)
        n = int(length * RATE)
        out = array("f", [0.0]) * n
        for i in range(n):
            t = i / RATE
            env = math.sin(math.pi * min(1.0, t / length))
            out[i] = vel * env * (math.sin(2 * math.pi * f * t) + 0.3 * math.sin(2 * math.pi * 2 * f * t))
        self.add(start, out)

    def write(self, group, name, peak=0.85, fade_out=0.04):
        buf = self.buf
        n = len(buf)
        fo = int(fade_out * RATE)
        for i in range(fo):
            buf[n - 1 - i] *= i / fo
        m = max(abs(x) for x in buf) or 1.0
        scale = peak / m
        wav = OUT / "wav" / f"{name}.wav"
        wav.parent.mkdir(parents=True, exist_ok=True)
        with wave.open(str(wav), "wb") as w:
            w.setnchannels(1)
            w.setsampwidth(2)
            w.setframerate(RATE)
            w.writeframes(b"".join(struct.pack("<h", int(max(-1, min(1, x * scale)) * 32767)) for x in buf))
        ogg = OUT / group / f"{name}.ogg"
        ogg.parent.mkdir(parents=True, exist_ok=True)
        subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", str(wav), "-c:a", "libopus", "-b:a", "96k",
                        "-metadata", f"title={name.replace('_', ' ')}", str(ogg)], check=True)
        print(f"{group}/{name}.ogg  {n / RATE:.2f}s")


def seq(track, start, beat, notes, voice="kalimba", vel=0.5):
    """notes: list of (beats_from_start, note) or (beats, note, vel)."""
    for item in notes:
        b, note = item[0], item[1]
        v = item[2] if len(item) > 2 else vel
        getattr(track, voice)(start + b * beat, note, v)


# ---------------------------------------------------------------- ringtones

def nx_hello():
    """Main NX ringtone: a happy kalimba phrase, 2 bars, loops cleanly (ends on silence)."""
    beat = 60 / 116
    t = Track(beat * 8 + 0.6)
    melody = [(0, "G4"), (0.5, "C5"), (1, "E5"), (1.5, "G5"), (2, "A5"), (2.5, "G5"), (3, "E5"),
              (4, "D5"), (4.5, "E5"), (5, "G5"), (5.5, "E5"), (6, "C5"), (6.5, "D5"), (7, "C5", 0.55)]
    seq(t, 0.05, beat, melody, vel=0.5)
    for b, n in [(0, "C3"), (2, "A2"), (4, "G2"), (6, "C3")]:
        t.pad(0.05 + b * beat, n, length=beat * 2)
    t.write("ringtones", "NX_Hello")


def nx_bubbles():
    """Second ringtone: bubbly arpeggios with bubble pops on the off-beats."""
    beat = 60 / 128
    t = Track(beat * 8 + 0.6)
    arps = [("C5", "E5", "G5", "C6"), ("A4", "C5", "E5", "A5"), ("D5", "G5", "A5", "D6"), ("C5", "E5", "G5", "E6")]
    for bar, chord in enumerate(arps):
        for i, n in enumerate(chord):
            t.kalimba(0.05 + (bar * 2 + i * 0.5) * beat, n, 0.42, tau=0.3)
        t.bubble(0.05 + (bar * 2 + 1.75) * beat, 600, 1400, 0.25)
    t.write("ringtones", "NX_Bubbles")


# ---------------------------------------------------------------- notifications

def nx_pop():
    t = Track(0.7)
    t.bubble(0.02, 500, 1300, 0.55, 0.14)
    t.kalimba(0.12, "A6", 0.35, length=0.55, tau=0.18)
    t.write("notifications", "NX_Pop")


def nx_chime():
    t = Track(1.6)
    t.bell(0.02, "E6", 0.45, 1.5)
    t.bell(0.16, "A6", 0.35, 1.4)
    t.write("notifications", "NX_Chime")


def nx_leaf():
    t = Track(1.0)
    for i, n in enumerate(["G5", "C6", "E6"]):
        t.kalimba(0.02 + i * 0.09, n, 0.45, length=0.8, tau=0.22)
    t.write("notifications", "NX_Leaf")


# ---------------------------------------------------------------- alarm

def nx_morning():
    """Gentle wake-up: the NX Hello motif rising an octave, getting louder over 4 phrases."""
    beat = 60 / 100
    t = Track(beat * 16 + 0.8)
    motif = [(0, "C5"), (0.5, "E5"), (1, "G5"), (1.5, "A5"), (2, "G5"), (3, "E5"), (3.5, "G5")]
    for p in range(4):
        vel = 0.25 + 0.1 * p
        shift = ["", "", "1", "1"][p]
        for b, n in motif:
            note = n[:-1] + str(int(n[-1]) + (1 if shift else 0))
            t.kalimba(0.05 + (p * 4 + b) * beat, note, vel)
        t.pad(0.05 + p * 4 * beat, "C3", 0.08 + 0.03 * p, beat * 4)
    t.write("alarms", "NX_Morning")


# ---------------------------------------------------------------- UI (same names as stock, replace them)

def ui_sounds():
    t = Track(0.35); t.kalimba(0.01, "E6", 0.45, 0.3, 0.07); t.kalimba(0.07, "C6", 0.4, 0.28, 0.07)
    t.write("ui", "Lock")
    t = Track(0.35); t.kalimba(0.01, "C6", 0.4, 0.28, 0.07); t.kalimba(0.07, "G6", 0.45, 0.28, 0.07)
    t.write("ui", "Unlock")
    t = Track(0.6); t.bubble(0.01, 400, 900, 0.45, 0.12)
    for i, n in enumerate(["C6", "E6", "G6"]):
        t.kalimba(0.08 + i * 0.07, n, 0.35, 0.45, 0.12)
    t.write("ui", "ChargingStarted")
    t = Track(0.6); t.bubble(0.01, 400, 900, 0.45, 0.12)
    for i, n in enumerate(["C6", "G6", "C7"]):
        t.kalimba(0.08 + i * 0.07, n, 0.33, 0.45, 0.12)
    t.write("ui", "WirelessChargingStarted")
    t = Track(0.9); t.bell(0.01, "A4", 0.4, 0.8); t.bell(0.28, "E4", 0.4, 0.6)
    t.write("ui", "LowBattery")


if __name__ == "__main__":
    for make in (nx_hello, nx_bubbles, nx_pop, nx_chime, nx_leaf, nx_morning, ui_sounds):
        make()
