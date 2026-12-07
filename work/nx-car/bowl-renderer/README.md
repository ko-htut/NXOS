# NX 360 Bowl Renderer (Mac prototype)

This is the bowl projection renderer for the BYD Atto 3's 4 cameras. It is a single WebGL2 file, [index.html](index.html), that you open in a browser. The GLSL in it is written as GLES 3.00, so it can be carried to DiLink (Android, `GL_TEXTURE_EXTERNAL_OES`).

## Run
Open `index.html` in Chrome or Safari, or in the Claude Browser pane. It has no dependencies and needs no network.

## What it does
1. **Synthetic Atto 3 generator** (`GEN_FS`): ray-traces a test world through 4 fisheye cameras placed where an Atto 3 has them. It outputs the **5120×960 strip** exactly as the OverDrive notes describe the HAL output, with slices rear · left · right · front. The world has lanes, 4 checkerboard calibration mats, cars, a pillar and a cone.
2. **Bowl renderer** (`BOWL_VS`/`BOWL_FS`): the bowl has a flat ground ellipse and a curved wall. Every bowl point is projected into each of the 4 cameras (fisheye equidistant or pinhole) and sampled from its slice. Overlapping cameras are blended with angle weights, and the area under the car is blacked out.
3. **Ego car**: a 2-box Atto 3 outline (4455×1875×1615 mm) in NX colours with a mint belt line.
4. **Strip preview**: the bottom quarter of the screen shows the raw strip.

## Tesla-style mode (default)
- Only the flat camera ground is used. The bowl wall is removed, and the far ground fades into the night.
- **Occlusion masking**: if the line from a camera to a ground point passes through a detected object, that camera's pixel is skipped there, because the camera is seeing the object, not the ground. When every camera is blocked, neutral asphalt is drawn. This removes the stretched "smear" of other cars.
- Detected objects are drawn as clean 3D models with glowing blue edges: vehicles as body + cabin, other objects as boxes. In synthetic mode the true box positions stand in for AI detection. Real frames need a detector, which is the next step (YOLO-class model on the DiLink GPU/NPU, with distance taken from the calibrated ground plane).
- The HUD shows PRND, km/h and the NX Drive View label as placeholders.
- **Ego car**: a low-poly Atto 3 lofted from 8 cross-sections (4455×1875×1615 mm, 2720 mm wheelbase). It has a glass greenhouse and windscreen, a full-width red tail light, an emissive NX mint belt line, a mint rim light, and 4 wheels.
- **NX Drive View UI** (HTML overlay, Burmese): PRND + battery, speed, speed-limit sign, turn card, time/temperature, a media card, a navigation card with "End trip", and a bottom dock with climate on each side and app buttons. The values are placeholders, to be filled later from BYD gear/speed/battery and NX Car.
- The chase camera sits low behind the car so the ego car stays above the cards. Objects within 3.5 m of the virtual camera are not drawn.
- Checked 2026-11-26: no console errors, 144 fps in the Browser pane.

## Atto 3 model v2
- The body is lofted from 12 profile points and resampled about every 8 cm. Round **wheel arches** are cut into the sides, with **black cladding** along the lower body and arch trim.
- **Wheels** have tyres and 5-spoke alloys (2720 mm wheelbase, 1575 mm track). The model also has **mirrors**, **roof rails**, an underbody, a glass greenhouse, windscreen and rear window, a front **LED bar**, and a full-width **tail light**.
- Paint shading is Blinn-Phong, glass has fresnel sky reflection, the mint belt line and lights are emissive, and there is an NX mint rim light.
- Colours: NX, Ski white, Surf blue, Boulder grey, Red. The names are close to Atto 3 paints; the RGB values are approximate.

## Calibration solver
- **Floor layout (standard NX mats):** four 1.2 m × 1.2 m checkerboards with 0.3 m squares, flat on the ground. Positions are in car coordinates (x forward from the car centre, y left):
  front x 2.7…3.9 / y −0.6…0.6 · rear x −3.9…−2.7 / y −0.6…0.6 · left x −0.6…0.6 / y 1.2…2.4 · right x −0.6…0.6 / y −2.4…−1.2.
- **Solver:** Levenberg–Marquardt, solved per camera over x, y, z, yaw, pitch and **roll** (roll was added to the camera model), using a numeric Jacobian. Its projection is the same maths as the shaders.
- **Synthetic test:** `truth` (the generator's real cameras) is kept separate from `calib` (the renderer's estimate). *Perturb cameras* adds about ±15 cm and ±5° per camera, which breaks the seams. *Auto-solve* uses all mat grid corners with 0.5 px noise.
- **Manual click (real frames):** the predicted mat corners are numbered on the slice. Click where each one really is (or Skip), then press Solve this camera.

### Verified (2026-11-26, Browser pane)
| Test | Result |
|---|---|
| Perturb + Auto-solve, fisheye, 3 runs | every camera recovered to ≤ 0.5 cm and ≤ 0.26° (RMS ≈ 0.5–0.9 px, about the noise level) |
| Perturb + Auto-solve, pinhole | ≤ 0.2 cm, ≤ 0.11° |
| Manual click, every camera (simulated clicks at true corners) | front 4 pts: 0.3 cm / 0.12° · right 12 pts: 0.4 cm · rear 4 pts: 0.8 cm / 0.43° · left 11 pts: 0.4 cm |

**Automatic corner detection** is done: the *Detect corners + solve* button runs from image pixels only, with no ground truth. 160 out of 160 synthetic camera solves were correct, the worst at 0.5 cm / 0.27°. Pipeline, mat layout and print PDF: [../calibration/README.md](../calibration/README.md). Manual click is kept as a fallback.

## Game (high) view
- A high third-person camera, in the style of open-world driving games: about 13 m behind the car and 26° down, FOV 60°. Only the camera angle and feel are borrowed; no game assets are used.
- All views ease smoothly into each other (exponential, about 180 ms time constant).
- Fog distance follows the camera distance, so the end of the real camera ground (about 8–11 m out) fades into the night instead of showing an edge.
- Limitation: the Atto 3 cameras only see the nearby ground. Anything farther away is fog, or 3D models from detection. A wider "world" around the car would need a map-based road layer (lanes and buildings from map data), which is a possible later step.

## Map layer (Tesla-style views)
- **Roads**: flat strips at z −3 cm. **Buildings**: polygon footprints extruded to their height, with ear-clipped roofs.
- **Night-city shader**: walls have lit windows (3 m × 3.2 m cells; mostly warm, some NX mint, the rest dark) and an NX mint glow along each roof line. Everything fades into fog by distance (roughly 40–260 m, set by camera distance).
- **Blending**: the camera ground's alpha goes from 1 to 0 where the old fog started, so the real camera image dissolves into the map road underneath with no visible edge.
- **Synthetic city**: procedural, built along the synthetic road (14 m main road, cross streets every ~110 m, two rows of buildings each side). 73 buildings, 5 roads. Checked 2026-11-26: no console errors, 144 fps.
- **OpenStreetMap**: load an Overpass API JSON (`out geom;`) and give the car's lat, lon and heading (compass °). Ways tagged `building` are extruded using `height`, or `building:levels` × 3.2 m, or 9 m by default. Ways tagged `highway` become roads with a width per class. Only data within 350 m is kept. When OSM data is shown, the attribution "© OpenStreetMap contributors" appears (ODbL).
- **`man_made=stupa`** is drawn as a **floodlit golden stupa** (lathe: terraces, bell, spire; height from `height` or 2.1 × footprint radius) and fades less with distance than the other buildings.
- **Tested with real data (2026-11-26)**: [`osm-sule-400m.json`](osm-sule-400m.json), downloaded from the Overpass API: buildings and highways within 400 m of Sule Pagoda, 572 KB, © OpenStreetMap contributors, ODbL. The car was placed on Maha Bandula Road west of Sule, heading 97°. Result: 603 buildings, 113 roads and 1 stupa (Sule, about 18.6 m radius, 39 m estimated height); 144 fps, no console errors. Screenshot: [screens/sule-osm-night.png](screens/sule-osm-night.png).
- Data gap: none of the 748 buildings in this area has `height`, and only 73 have `building:levels`, so most use the 9 m default.
- To view it locally: the `nx-car-renderer` entry in `.claude/launch.json` serves this folder on :8765. A file:// page can't `fetch()` the JSON; use **OpenStreetMap…** to pick the file instead.

## Measured-data-only policy (2026-11-26, user request: "no guessing")
- A building is drawn in 3D **only if it has a mapped `height`**. Without one it is drawn as a 0.4 m footprint outline with a mint top line, not given an invented height. `building:levels` is reported but not converted to metres.
- A stupa is drawn as a golden stupa only with a mapped `height`; otherwise it is an outline too.
- The procedural "synthetic city" was removed. The synthetic *camera* world stays, but only as a test fixture for calibration and rendering.
- Result for Sule (Yangon) data: **0 of 604** buildings have a measured height, so everything is outlines. Real heights need a better source (see the Thailand data plan in chat / CAMERA-360.md).

## Region: Thailand (2026-11-26)
- The car UI is **English only**, at the user's request.
- **RHD** (right-hand drive, traffic keeps left) is the default. PRND and speed sit on the driver's (right) side, and the time and turn card are mirrored. An LHD button switches the layout back.
- The speed sign is a circular red-ring sign (Vienna convention, as used in Thailand). The sample route is Sukhumvit Rd → Siam Paragon.

## Controls
- View: 3D chase / Top-down / Front. Drag to orbit, scroll to zoom.
- Source: **Load frame…** swaps in a real 5120×960 frame from the car (PNG/JPG).
- Lens model: fisheye vs pinhole. We don't yet know whether the HAL output is already dewarped, so check this against a real frame (K3).
- Bowl: flat radius, wall height, seam blend, Show cameras (tints each camera's coverage).
- Calibration JSON: camera position, yaw, pitch, f, cx, cy and θmax. Apply / Download.

## Checked (2026-11-26, Mac, Browser pane)
- Renders at about 144 fps (Mac GPU, full 5120×960 generation every frame plus the bowl). The console shows no errors.
- In top-down view the 4 checkerboard mats sit in the right places around the car, and the lane lines join across camera seams. So the generator and renderer camera math agree.
- Expected bowl-projection artefacts appear: tall objects such as other cars and the pillar get stretched onto the ground and the wall.

## Next
- K3: load a real frame from the car to decide the lens model.
- Calibration solver: detect the 4 mats and fit camera pose per car.
- Port to Android: SurfaceTexture → `samplerExternalOES`, the same shader.
- Overlay the NX Drive View UI.
