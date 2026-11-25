"""NX pack haptics: a ringtone vibration pattern for every pack (OS theme features, phase C).

Android 17's Ringtone plays a vibration from the ringtone URI's `vibration_uri` query parameter
(Utils.parseVibrationEffect -> VibrationXmlParser) and repeats it while the phone rings; Telecom's Ringer checks the
default ringtone URI for that parameter (hasExplicitVibration). Two conditions on NX1:
  * android.media.audio enable_ringtone_haptics_customization: read-only, true in this build;
  * framework bool config_ringtoneVibrationSettingsSupported: false in the GSI, set true by the NX haptics overlay.

The NX1 vibrator has no amplitude control and no primitives, so each pattern is on/off timing only
(amplitude "default" or 0). Patterns are one cycle; Ringtone repeats them (applyRepeatingIndefinitely).

Output: out/packs/vibrations/<pack>.ahv -> /product/media/audio/vibrations/nx/<pack>.ahv (outputs() for the super).

    python3 -I make_pack_haptics.py
"""
from pathlib import Path

HERE = Path(__file__).resolve().parent
OUT = HERE / "out" / "packs" / "vibrations"
DEVICE_DIR = "/product/media/audio/vibrations/nx"

# pack: (on, off, on, off, ...) in ms, one cycle; the last pause separates the repeats.
PATTERNS = {
    "nx": (150, 120, 150, 1100),                                  # ba-dum: a friendly heartbeat
    "mowmow": (50, 70, 50, 70, 50, 70, 50, 900),                  # four little paw taps
    "naruto": (80, 60, 80, 60, 320, 800),                         # quick steps, then a dash
    "erosensi": (450, 1200),                                      # one soft page turn
    "rouge": (260, 180, 260, 1000),                               # a slow swing
    "panda": (90, 130, 90, 130, 90, 1000),                        # bamboo knocks
    "mandalay": (120, 360, 120, 1100),                            # si and wa
    "bagan": (800, 1400),                                         # the temple gong
    "luffy": (400, 80, 80, 80, 80, 1000),                         # a long rubber stretch, then a bounce
    "cypher": (60, 60, 60, 60, 60, 60, 300, 900),                 # a data burst, then a hold
}


def xml(pattern):
    entries = "".join(
        f'<waveform-entry durationMs="{ms}" amplitude="{"default" if i % 2 == 0 else 0}"/>'
        for i, ms in enumerate(pattern))
    return f'<?xml version="1.0" encoding="utf-8"?>\n<vibration-effect><waveform-effect>{entries}</waveform-effect></vibration-effect>\n'


def device_path(pack):
    return f"{DEVICE_DIR}/{pack}.ahv"


def outputs():
    """Super image paths -> files, for build_nx_system.py."""
    return {f"/system{device_path(p)}": OUT / f"{p}.ahv" for p in PATTERNS}


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    for pack, pattern in PATTERNS.items():
        assert len(pattern) % 2 == 0, f"{pack}: patterns end with a pause"
        (OUT / f"{pack}.ahv").write_text(xml(pattern))
        print(f"{pack:9s} {sum(pattern):5d} ms  {pattern}")


if __name__ == "__main__":
    main()
