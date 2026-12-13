# Design: obstacle-alerts

## Context
Source: `source-2026-12-13.md`, the owner's text of 13 December 2026, written for Android (CameraX, TFLite), which this app uses as written. It ends mid-sentence at "Budget Device Fallback". What is said and played, the tiers and the path screen's content are decided in VoAI-core, change `obstacle-alerts`; this change measures and draws.

**Cloud Vision first** (owner, 13 December 2026): phase 1 finds objects with Google Cloud Vision through the app server (voice-for-eyes `path-objects`, `POST /api/path`), with no models on the phone. Phase 2 adds the phone models (D2, D3, D8, D9, D13) for real-time alerts, drops and head-height hazards. D1, D4 to D7 (floor-contact parts), D10 to D12, D14 and D15 to D18 apply to phase 1.

The owner's rules for this change: add-only, and **existing flows are never impacted**; a path screen of its own, separate from the medicine view; the screen is used by voice. Cut the tag `pre-obstacle-alerts-<date>` on main before any code.

What exists: `Camera.kt` and `Light.kt` (reading camera, torch before the photo), `AimGuide.kt` (motion sensor while aiming), `CueGate.kt` (the motor never runs with the speaker, haptics D4), `Listener.kt` (listens whenever on screen), `Screens.kt`, `CoreEngine.kt` (the core in a hidden WebView), the launcher shortcut from `open-by-voice`. None of them change behaviour. The path code is new files, and it is wired in only where the path screen is drawn.

## Design decisions

### D1. Its own camera session, only on the path screen (Proposed)
`PathCamera: CameraX ImageAnalysis(rear, 640x480, YUV_420_888, STRATEGY_KEEP_ONLY_LATEST), bound iff view.screen == 'path' && looking`
Plain English: the reading camera is left exactly as it is. The path screen binds its own use case that exists only while that screen is shown, so the two never run together and the reading flow cannot be affected.

### D2. Models: Depth Anything V2 Small and a COCO detector, through LiteRT (TFLite) (Proposed, see O1)
`depth = Depth Anything V2 Small .tflite (Apache-2.0 weights; a published conversion such as Qualcomm AI Hub's, else our own) ; detector = YOLOv8n .tflite (source's choice) ; depth on the GPU delegate, detector on the CPU (XNNPACK), run together`
Plain English: these are the source's models, in the source's format. Putting them on different processors lets them run at the same time. The detector's licence is an open decision (O1).

### D3. Models fetched at build, checked, not committed (Proposed)
`gradle fetchModels: download pinned URL -> SHA-256 == pinned ; else build fails ; assets/models/ git-ignored`
Plain English: about 55 MB of model files would bloat the repository. They are downloaded when building and checked like the core release, so a changed file cannot slip in. At run time nothing is downloaded.

### D4. Metric distance from the ground the phone can see (Proposed)
```
pitch, roll   <- Sensor.TYPE_GRAVITY                (filtered, not raw accelerometer)
fy, cy        <- camera intrinsics (Camera2 LENS_INTRINSIC_CALIBRATION, else focal length and sensor size)
h = 1.3 m     (phone held at chest height)
ground row y below horizon: Z_ground(y) = h / tan(pitch_down + atan((y - cy) / fy))
depth model gives relative inverse depth d(x, y)
fit 1/Z = a*d + b on corridor rows 0.80..1.0 that look like flat ground (median of per-row fits, residual < 15%)
no good fit -> last fit if under 2 s old, else ground-contact only (D6)
```
Plain English: Depth Anything gives "nearer or farther", not metres. The ground just in front of the user is at a distance the phone can work out from how it is tilted and how high it is held. That patch of ground is the ruler that turns the depth map into metres, frame by frame. If someone stands right in front and hides the ground, the last ruler is reused for up to 2 seconds.

### D5. The corridor is a box in the world, not a fixed shape on the image (Proposed)
`corridor = { |X| <= 0.5 m, 0 <= height <= 2.1 m, 0.5 m <= Z <= 20 m } ; projected each frame with pitch and intrinsics`
`in corridor iff box's [X_left, X_right] at its distance overlaps [-0.5, 0.5] and its height span overlaps [0, 2.1]`
Plain English: the source's trapezoid (`y` from 0.35) cuts off everything above about 1.6 metres when the phone is held level, which is exactly where signboards hit heads. A wide car whose centre is outside the line but whose side is in it would also be dropped by a centre test. A real 1 × 2.1 × 20 metre box, redrawn as the phone tilts, catches both. The source's trapezoid is the fallback when the intrinsics are unknown.

### D6. Distance: inner half median, cross-checked with where it meets the ground (Proposed)
`D_depth = median(Z over inner 50% of box) ; D_ground = Z_ground(box.bottom) if bottom below horizon and box not cut by frame edge ; D = min(D_depth, D_ground) when they differ > 40%, else D_depth`
Plain English: the inner half avoids picking up the wall behind a pole, as the source asks. Where the object stands on the ground, its foot gives a second, geometric distance. When the two disagree, the nearer one is used, because warning early is the safer mistake.

### D7. Height plane from real height, not only the box centre (Proposed)
`plane = head if bottom edge height >= 1.0 m and top >= 1.4 m ; ground if kind == drop ; else body` (source's `centerY` thresholds used only with the trapezoid fallback)
Plain English: the box centre on the screen moves as the phone tilts. Height above the ground, worked out from the distance, does not. Something whose lower edge is above a metre is what a cane passes under.

### D8. Hazards with no name come from the depth map (Proposed)
```
drop:     ground rows within 4 m where measured Z exceeds Z_ground by > 35% over >= 8% of the corridor width, contiguous
overhang: corridor cells 1.0..2.1 m high, Z <= 4 m, with the cells below them farther than 4 m
unnamed:  corridor cells 0..2.1 m high, Z <= 10 m, rising > 0.3 m above the ground, covering >= 10% of corridor width, no detector box over them
```
Plain English: a general detector has no class for stairs, drains, poles or branches. The depth map shows them anyway: the ground suddenly falls away, something hangs with space under it, or something stands up from the ground. Small curbs and potholes are not promised (Risks).

### D9. Tracking and the approaching vehicle (Proposed)
`track: match boxes of the same class across frames by IoU >= 0.3 ; growth = h_t / h_{t-k}, k >= 2 frames, span <= 600 ms ; approaching iff vehicle && growth rate >= 1.4 per 300 ms && overlaps corridor`
Plain English: walking towards a parked car makes it grow by about 10% in 300 ms; a car driving at the user makes it grow much faster. The rate is per time, not per frame, so a slow phone still works.

### D10. Upright, pocket and torch (Proposed)
`upright iff portrait && |pitch| <= 35° ; pocket iff TYPE_PROXIMITY near || mean Y < 5 ; torch: cameraControl.enableTorch(true) iff mean Y < 45, off only when the look ends ; dark iff mean Y < 30 with torch`
Plain English: the source said "within 35°" and "more than 75° down" and left the angles in between undecided; everything outside 35° counts as held wrong. Turning the torch off as soon as the frame is bright would flicker, because the torch is what made it bright, so it stays on until the look ends. The proximity sensor is read only on the path screen.

### D11. Walking wake from the motion sensor (Proposed)
`steps: TYPE_LINEAR_ACCELERATION along gravity > 0.12 g peaks, >= 250 ms apart, 50 Hz ; walking iff >= 4 steps in 4 s ; stop iff walking then no step for 1.2 s ; at most 1 wake / 10 s`
Plain English: the source names the step detector, which needs the activity-recognition permission on Android 10 and later and can report late. Linear acceleration needs no permission and matches the iOS app. It runs only on the path screen.

### D12. Window and frame flow (Proposed)
`look: start -> frames -> end at max(start + 2 s, lastHazard + 3 s) or start + 60 s ; one frame in flight ; pathFrame through CoreEngine (evaluateJavascript, main thread) ; if its p95 > 15 ms: send only frames whose hazards changed, and at least every 250 ms`
Plain English: the source says 3 seconds clear in one place and 5 to 15 seconds in another. Here a look ends 3 seconds after the last hazard and never before 2 seconds, so a single question is answered quickly. A busy street keeps the camera on for at most a minute before it rests.

### D13. Speed ladder (Proposed, the source's fallback text is missing, see core O3)
`median(frame -> hazards) over last 30 frames: > 120 ms -> depth every other frame (reuse last depth map, shifted by tracks) ; > 200 ms -> detector only, D_ground only, limits.maxMetres = 10 ; models fail -> pathEnd no_model`
`PowerManager.currentThermalStatus MODERATE -> 7 fps ; SEVERE or worse -> pathEnd hot ; battery <= 15% && !charging -> no walking wakes, pathEnd battery once`

### D14. Shortcut and volume keys hand the core the spoken phrase (Proposed)
`shortcut "What's ahead" -> open app -> assistant.hear({ text: "What's ahead?", sttLang: current })`
`on path screen only: onKeyDown(VOLUME_DOWN) consumed; second press within 400 ms -> same as "What's ahead?" ; no second press -> lower volume one step (AudioManager.adjustStreamVolume)`
Plain English: both do exactly what saying "What's ahead?" does, so the core decides. Volume keys are only taken over on the path screen; a single press there still lowers the volume, 400 ms later.

### D15. Phase 1 check: one sharp photo, its tilt, the server (Proposed)
```
look or walking stop -> collect frames for 0.4 s -> pick the sharpest (existing sharpness measure, read only)
-> save gravity with it -> JPEG, 640 px long side, quality 0.7 (~50 KB) -> POST /api/path (3.5 s limit)
reply age > 2.5 s -> discard ; objects -> D16 -> pathFrame({ source: 'cloud', ... })
next photo >= 1.5 s after the last was sent, one in flight, while the look lasts (D12)
```
Plain English: a blurred photo from a walking user finds fewer objects, so the sharpest of a short burst is sent. The tilt is saved with that photo, because the user may tilt the phone before the answer comes. An answer older than 2.5 seconds is about where the user was, not where they are.

### D16. Distance from where the object meets the floor (Proposed)
```
v = box.y + box.h (bottom edge, fraction of image height) ; y_px = v * H
angle below horizon = pitch_down + atan((y_px - cy) / fy)
Z = h / tan(angle)                  only if angle > 2° and box bottom < 0.98 (not cut by the photo edge)
X = (centre_x_px - cx) * Z / fx      ; span = [X_left, X_right] the same way
keep iff Z <= 10 m and span overlaps [-0.5, 0.5] (D5)
```
Plain English: a chair's legs touch the floor at the bottom of its box. How far below the horizon that point is, given the phone's tilt and a holding height of 1.3 m, gives the distance. This is good to about 15% from 1 to 6 metres and rough up to 10. A box cut off by the bottom of the photo has no visible foot, and a box ending above the horizon (a signboard) does not stand on the floor, so both are skipped; head-height warnings come with phase 2.

### D17. Cloud Vision boxes into hazards (Proposed)
`drop names in {Furniture, Vehicle, Land vehicle, Wheel, Tire, Clothing, Footwear, Human face, ...generic} when a specific box overlaps them by IoU >= 0.6 ; plane = body ; free side from D5 ; approaching = false`
`track: same name and |ΔX| < 0.5 m and Z not grown by > 2 m since the last check -> same track, else new`
Plain English: Cloud Vision often adds a broad "Furniture" box over a "Chair". Keeping both would double the alerts and make a path look crowded. Photos 1.5 seconds apart cannot be matched by overlap, so a hazard counts as the same when it has the same name and is about where it would be after a few steps.

### D18. Cloud help and the network decide before any photo is sent (Proposed)
`look: !cloudState().enabled -> pathEnd cloud_off ; !online -> pathEnd offline ; server error e -> pathEnd e (off|key_not_set -> key_not_set)`
Plain English: photos of the street leave the phone in phase 1, so they are sent only when the user has switched cloud help on, as for room descriptions. Without it, the user is told why nothing happens.

## High-level architecture flow
```
voice ──> core ──> View 'path' ──> PathScreen (Compose)
                └─> ports.watchPath(walk_on | look | walk_off) ──> PathWatcher
phase 1: PathCamera ──> PathCloud ──POST /api/path──> server ──> Cloud Vision ──> PathGeometry (D16, D17) ──> pathFrame
phase 2:
PathWatcher: Walking (motion) ─┐
             Pose (gravity, proximity) ─> PathCamera ──> PathModels (detector CPU ‖ depth GPU)
                                               └──> PathGeometry (D4-D9) ──> assistant.pathFrame
core ──> ports.haptic(path_*) / say ──> CueGate / Speaker   (unchanged)
```

## Low-level component design
New files only, in `app/src/main/kotlin/io/github/saketh77/voai/path/`:
- `PathWatcher`: state machine `off -> resting -> looking -> resting`; owns the window timers, the speed ladder and the thermal and battery checks; calls `pathFrame` and `pathEnd`.
- `PathCamera`: the session from D1, torch rule from D10, mean-Y on the Y plane.
- `PathModels`: loads and checks both models, runs them concurrently, returns boxes and a depth map.
- `PathGeometry`: pure Kotlin, no Android classes; calibration, corridor, distance, plane, drops, overhangs, free side, tracks. Unit-tested with synthetic depth maps and boxes.
- `PathCloud`: phase 1, D15 to D18; uses the app's existing server client for the address and token.
- `Walking`, `Pose`: motion sensing for D10 and D11.
- `PathScreen`: draws `view.path`; large text, TalkBack labels; sets `FLAG_KEEP_SCREEN_ON` while shown.
- `PathKeys`: the volume-key rule from D14, active only on the path screen.
- Wiring: `HostPorts` adds `watchPath`, `AppModel` shows `PathScreen` for `screen == 'path'`, `shortcuts.xml` gains one shortcut, and `MainActivity.onKeyDown` hands volume keys to `PathKeys` only while the path screen is shown. No existing function changes behaviour.

## Data contracts
`pathFrame`, `pathEnd`, `watchPath` and `view.path` are defined in VoAI-core `docs/host-ports.md` (change `obstacle-alerts`). Internal:
```kotlin
data class Hazard(val track: Int, val label: String?, val kind: Kind /* OBJECT, DROP, OVERHANG */,
                  val metres: Double, val plane: Plane, val side: Side, val free: Side?, val approaching: Boolean)
```
Log line per look (no image): `{ why, frames, medianMs, p95Ms, ladderStep, hazards, endReason }`.

## Tool schemas
None.

## Agent flow
None. Requests are understood by the core.

## Open decisions
- **O1. Detector licence.** YOLOv8n (Ultralytics) is AGPL-3.0; this repository is Apache-2.0. Shipping it likely puts the app under the AGPL. Options: accept AGPL; use an Apache-2.0 detector such as EfficientDet-Lite0 (slower and less accurate on small, far objects); or use YOLOv8n only for the hackathon build. Needs the owner's decision.
- **O2. Speed on the A54.** Depth Anything V2 Small may take 80 to 150 ms on the A54's GPU. The ladder (D13) keeps alerts going if it does; the first build measures it.
- **O3. Phone height.** 1.3 m is assumed. A taller or shorter user moves all distances by the same proportion; a setting could be added later.
- **O4.** The core's O1 to O4 apply here too.

## Risks
- **Phase 1 is slow and short-sighted.** About 1 to 1.5 s per check and nothing past 10 m; no drops, head-height hazards or approaching vehicles. It suits "stand still and ask".
- **Far tiers are rough.** At 20 m the ground is about 4° below the horizon; a 1° tilt error moves it to 16 or 28 m. The core rounds far distances (its D7). A chair at 20 m is about 10 pixels tall, so far warnings are mostly people and vehicles.
- **Drops and curbs.** Monocular depth finds stairs and open drains a few metres ahead; a 15 cm curb or a pothole is not promised. The cane stays the main tool, and the app says so.
- **Heading.** The corridor follows where the phone points, not where the user walks.
- **Bridge.** Each frame crosses into the WebView on the main thread; a slow call delays the alert (D12 limits the calls).
- **Thermal.** Camera, two models and the torch together will warm the phone; long looks are capped at 60 s.
- **Testing.** The distances need a measured walk with real obstacles at 2, 3, 5, 10, 15 and 20 m, in day and night light, before any task is ticked.
