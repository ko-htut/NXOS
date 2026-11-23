"""Rebuilds the NX1's June 2026 LK offline: lk_b.img from the CN 20250728 archive (it matches the first
OTA's lk source hash) is run through all six official incremental OTAs with the project's verified OTA
engine (../nx-camera/cn20260602-rebuild/rebuild_os.py). Every stage checks the source, the blobs and the
final target hash. Outputs go under ./stages/; nothing touches a device."""
import importlib.util
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
spec = importlib.util.spec_from_file_location("rebuild_os", HERE.parent / "nx-camera/cn20260602-rebuild/rebuild_os.py")
rb = importlib.util.module_from_spec(spec)
spec.loader.exec_module(rb)
rb.OUT = HERE / "stages"
rb.OUT.mkdir(exist_ok=True)

source = HERE / "stock-20250728/lk_b.img"
for package in sorted(rb.OTA.glob("*_official.zip")):
    source = rb.rebuild(package, "lk", source)
print("June LK:", source)
