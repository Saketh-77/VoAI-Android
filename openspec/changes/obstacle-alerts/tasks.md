# Tasks

Before any code: the owner agrees the Proposed decisions and O1, the tag `pre-obstacle-alerts-<date>` is cut on main, and the VoAI-core release with `obstacle-alerts` is pinned. Existing tests and the existing phone checks must pass unchanged. No task is ticked until each of its scenarios has been checked on the Galaxy A54. Phase 1 (Cloud Vision) needs voice-for-eyes `path-objects` deployed; phase 2 (phone models) comes after phase 1 is tried with users.

## 1. Phase 1: Cloud Vision
- [ ] 1.1 [Requirement: Path screen on the phone] Add `PathScreen`, its buttons and TalkBack labels, and the keep-screen-on flag. Verify: "Drawn from the View", "Buttons", "Screen stays on", "Other screens unchanged".
- [ ] 1.2 [Requirement: Camera wakes only when needed] Add `PathWatcher`, `PathCamera` and `Walking`, active on the path screen only. Verify: "Asked", "Stopped walking", "Walking on", "Leaving the screen", "Medicine camera untouched".
- [ ] 1.3 [Requirement: Held upright] Add `Pose` from gravity and proximity. Verify: "Upright", "Pointing down", "Covered", "Corrected".
- [ ] 1.4 [Requirement: Torch in the dark] Add the brightness and torch rule to `PathCamera`. Verify: "Dark street", "No flicker", "Still dark", "Look ends".
- [ ] 1.5 [Requirement: Cloud Vision check] Add `PathCloud`: sharpest-frame pick with the existing sharpness measure, JPEG at 640 px, `POST /api/path`, floor-contact distance, generic-box and late-reply rules, error mapping. Verify: "Chair ahead", "Cloud help off", "No internet", "Late reply", "Server errors", "Generic box", "Not on the floor", "Far away", "Photo not kept".
- [ ] 1.6 [Requirement: Hazards in the walking corridor] Add `PathGeometry` corridor, floor-contact distance, plane and free side, with unit tests on synthetic frames, then a measured walk; depth calibration and the depth-only scenarios are checked in phase 2. Verify: "In the corridor", "Off to the side", "Partly in the corridor", "Head height", "Free side", "Background bleed".
- [ ] 1.7 [Requirement: Watch window] Add the look timers, newest-frame-only processing, the cloud rhythm, `pathFrame` and `pathEnd`. Verify: "Nothing there", "Hazard stays", "Stopped by the user", "Cloud rhythm", "Slow frames".
- [ ] 1.8 [Requirement: Look by shortcut or volume keys] Add the "What's ahead" shortcut and the path-screen volume-key rule. Verify: "Shortcut", "Double press", "Single press", "Elsewhere unchanged".

## 2. Phase 2: phone models
- [ ] 2.1 [Requirement: Models on the phone] Add the Gradle model-fetch task with pinned checksums and `PathModels`. Verify: "Offline", "No frame leaves", "Model missing".
- [ ] 2.2 [Requirement: Hazards without a name] Add drops, overhangs and unnamed hazards to `PathGeometry`. Verify: "Steps down", "Branch", "Unnamed post", "Flat road".
- [ ] 2.3 [Requirement: Approaching vehicle] Add tracking and the growth-rate rule. Verify: "Car coming", "Walking towards a parked car", "Outside the corridor".
- [ ] 2.4 [Requirement: Speed, heat and battery] Add timing logs, the speed ladder, and the thermal and battery checks. Verify: "Budget", "Slow phone", "Hot", "Low battery".
