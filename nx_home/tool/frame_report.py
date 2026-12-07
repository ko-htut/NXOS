"""Report for tool/drawer_bench.sh: thread CPU time and per-motion frame gaps (HWUI framestats).

The Flutter raster thread shows up as "JNISurfaceTextu": in texture mode the SurfaceTexture callback attaches
it to the JVM under that name.
"""
import sys

cpu_file, gfx_file = sys.argv[1:3]
times = {}
for line in open(cpu_file):
    p = line.split()
    if len(p) >= 5 and p[0] in ("before", "after"):
        times.setdefault(p[1], {})[p[0]] = int(p[2])
for name, v in times.items():
    if len(v) == 2:
        print(f"cpu {name:16s} {(v['after'] - v['before']) / 1e6:8.1f} ms")

header = None
frames = {}
for line in open(gfx_file):
    if line.startswith("Flags,"):
        header = line.strip().split(",")
        continue
    if header and line[:1].isdigit():
        row = dict(zip(header, line.strip().split(",")))
        if row.get("Flags") == "0":
            frames[int(row["IntendedVsync"])] = row
vsyncs = sorted(frames)
gaps = [(b - a) / 1e6 for a, b in zip(vsyncs, vsyncs[1:])]
motions, current = [], []
for g in gaps:
    if g > 150:
        if current:
            motions.append(current)
        current = []
    else:
        current.append(g)
if current:
    motions.append(current)
total = 0
for i, m in enumerate(motions, 1):
    missed = sum(max(0, round(g / 16.67) - 1) for g in m[:-1])  # the last gap is after the motion stopped
    total += missed
    print(f"motion {i}: {len(m) + 1} frames, missed {missed}: " + " ".join(f"{g:.0f}" for g in m))
print(f"total: {len(motions)} motions, {len(vsyncs)} frames, {total} missed vsyncs while moving")
