#!/usr/bin/env python3
"""Read-only diagnostics for the verified NX1 Android 17 DSU guest."""
import argparse
import datetime
import json
import os
from pathlib import Path
import subprocess

ADB = "/Users/minthanhtut/Library/Android/sdk/platform-tools/adb"
SERIAL = "TLF2608A000083"
OUT = Path(__file__).resolve().parent

parser = argparse.ArgumentParser()
parser.add_argument("target")
parser.add_argument("--port", default="5038")
args = parser.parse_args()


def run(command, timeout=20):
    p = subprocess.run(
        [ADB, "-P", args.port, "-s", args.target, *command],
        capture_output=True, text=True, timeout=timeout,
    )
    return {"returncode": p.returncode, "stdout": p.stdout, "stderr": p.stderr}


raw = run(["shell", "getprop"])
props = {}
for line in raw["stdout"].splitlines():
    if line.startswith("[") and "]: [" in line:
        key, value = line[1:-1].split("]: [", 1)
        props[key] = value
assert raw["returncode"] == 0 and props.get("ro.serialno") == SERIAL
assert props.get("ro.build.version.sdk") == "37"
assert "CP3A.260905.010" in props.get("ro.system.build.fingerprint", "")
gsi_status = run(["shell", "gsi_tool", "status"])
assert gsi_status["returncode"] == 0 and "running" in gsi_status["stdout"].splitlines()
assert props.get("sys.boot_completed") == "1"

report = {
    "time_utc": datetime.datetime.now(datetime.timezone.utc).isoformat(),
    "target": args.target, "ADB_port": args.port,
    "identity_and_Android17_DSU_guards_passed": True,
    "native_DSU_status_guard": gsi_status,
    "DSU_status_note": "Native status is authoritative; this guest leaves ro.gsid.image_running empty.",
    "properties": {key: props.get(key, "") for key in [
        "ro.serialno", "ro.product.model", "ro.build.display.id",
        "ro.system.build.fingerprint", "ro.vendor.build.fingerprint",
        "ro.build.version.sdk", "ro.build.version.security_patch",
        "ro.gsid.image_running", "sys.boot_completed", "gsm.sim.state",
        "sys.system_server.start_count",
    ]},
    "checks": {},
}
commands = {
    "gsi_status": ["shell", "gsi_tool", "status"],
    "kernel": ["shell", "uname", "-a"],
    "SELinux": ["shell", "getenforce"],
    "data_storage": ["shell", "df", "-k", "/data"],
    "battery": ["shell", "dumpsys", "battery"],
    "WiFi": ["shell", "cmd", "wifi", "status"],
    "camera_service": ["shell", "dumpsys", "media.camera"],
    "camera_activity": ["shell", "cmd", "package", "resolve-activity", "--brief",
                        "-a", "android.media.action.STILL_IMAGE_CAMERA"],
    "Bluetooth_service": ["shell", "dumpsys", "bluetooth_manager"],
    "sensor_service": ["shell", "dumpsys", "sensorservice"],
    "audio_service": ["shell", "dumpsys", "media.audio_flinger"],
    "uptime": ["shell", "cat", "/proc/uptime"],
    "boot_id": ["shell", "cat", "/proc/sys/kernel/random/boot_id"],
    "system_server_pid": ["shell", "pidof", "system_server"],
}
for name, command in commands.items():
    try:
        report["checks"][name] = run(command)
    except subprocess.TimeoutExpired:
        report["checks"][name] = {"timed_out": True}
    print(name + ": " + str(report["checks"][name].get("returncode", "timeout")), flush=True)

path = OUT / "guest-runtime-diagnostics.json"
path.write_text(json.dumps(report, indent=2) + "\n")
os.chmod(path, 0o600)
print("Saved guarded read-only diagnostics to " + str(path), flush=True)
