# NX Car 360: calibration mats (BYD Atto 3)

📄 [nx-car-calibration-mats.pdf](nx-car-calibration-mats.pdf) is built by `python3 make_mats_pdf.py`, which needs no libraries.

| Page | What it is | How to print |
|---|---|---|
| 1 | Layout: where the 4 mats go around the car (A3) | Normal printer |
| 2–5 | FRONT / REAR / LEFT / RIGHT mats, 1.2 m × 1.2 m with 30 cm squares (page 1.3 m) | **Flex / vinyl banner shop, at 100 % (not "fit to page")**. Check that the scale bar at the bottom measures exactly 100 mm. |

## Placing the mats
1. Park on flat, level ground (not a slope) with the steering wheel straight.
2. **FRONT**: on the car's centre line, near edge **473 mm** in front of the front bumper.
3. **REAR**: on the centre line, near edge **473 mm** behind the rear bumper.
4. **LEFT / RIGHT**: centred on the midpoint of the car's length (halfway between the bumpers), near edge **262 mm** out from the body side. Measure from the body, not the mirror.
5. On every mat, the **CAR FRONT ↑** arrow points the same way as the car.
6. A placement error becomes a camera error of the same size, so keep each mat within about 2 cm.

## Solving
NX 360 renderer → **Load frame** (5120×960 from the car) → **Detect corners + solve**.

Pipeline (`autoCalibCam` in `../bowl-renderer/index.html`):
1. Coarse photometric search over yaw, pitch and roll offsets, matching the expected black/white squares. It keeps the best 6 distinct hypotheses.
2. 6-DOF photometric alignment on a soft image (σ = 4 px blur, bilinear sampling) with Nelder–Mead.
3. Hessian saddle detector (σ = 1.6) finds X-corners at sub-pixel accuracy. They are matched one-to-one to the predicted inner corners, with the search radius shrinking from 0.45 to 0.15 squares. Then Levenberg–Marquardt runs with a mounting prior (±15 cm, ±6° around the nominal Atto 3 position) and drops outliers above max(2 px, 3 × median).
4. Of all hypotheses, it keeps the one with the lowest reprojection error and the best photometric fit. The photometric fit is what rejects one-square diagonal slips.
5. Corners hidden behind the car's own body are left out. This happens for example when the mirror cameras look past the bonnet.

### Verified on synthetic frames (2026-11-26)
The test perturbs every camera by up to ±15 cm and ±5° (roll ±4°) from the truth. The prior is the perturbed guess, not the truth.

| | Result |
|---|---|
| 160 camera solves (40 runs × 4 cameras) | **160/160 correct**, median 0.24 cm, 95th percentile 0.41 cm, worst **0.5 cm / 0.27°** |
| Time | about 265 ms per camera on a Mac (Browser pane). DiLink will be slower; this has not been measured yet. |

Not yet verified: real frames (lighting, motion blur, a wrinkled mat, the real Atto 3 lens model).
