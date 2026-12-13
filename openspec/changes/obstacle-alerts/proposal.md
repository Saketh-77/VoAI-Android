# Proposal: obstacle-alerts

## Why
A white cane misses things at head height and gives no warning of what is further ahead. The owner asked on 13 December 2026 for camera-based warnings from 20 metres down to under 3 metres, worked out on the phone with no network (`source-2026-12-13.md` in this change).

## What changes
Everything is added. **Existing flows are never affected**: the medicine screens, their camera, aiming, reading, voice, haptics, volume keys and launcher shortcut behave exactly as today.
- Draws the core's new path screen, reached and used by voice, with buttons as a fallback.
- On that screen only: the rear camera wakes when the user asks what is ahead, or stops walking.
- **Phase 1, Cloud Vision first** (owner, 13 December 2026): the sharpest recent photo goes through the app server to Google Cloud Vision, only with cloud help on. Distance comes from where each object meets the floor and the phone's tilt, up to 10 metres, so a chair in the way is found and placed without any model on the phone.
- **Phase 2:** on-device models find hazards and measure their distance in a 1-metre-wide walking corridor up to 20 metres ahead, including drops and things at head height. Each frame's hazards go to the core, which decides what is played and said.
- Checks that the phone is held upright, lights the torch in the dark, slows down or stops when the phone is slow, hot or low on battery, and says why through the core.
- A second launcher shortcut, "What's ahead", opens the path screen and looks. On the path screen only, pressing volume down twice quickly starts a look.

Not included: waking near a destination or a road crossing (no route exists; see the core's O2), and depth sensors (the Galaxy A54 has none).

## Capabilities
### New capabilities
- `obstacle-detection`: Finding and measuring hazards on the walking path with the camera, on the path screen only.
### Modified capabilities
None.

## Impact
New app code. Phase 1 needs voice-for-eyes `path-objects` on the server. Phase 2 adds two bundled models (about 55 MB, fetched at build time and checked against pinned checksums, not committed). Needs VoAI-core with `obstacle-alerts` (path screen, `watchPath`, `pathFrame`, `pathEnd`, path cues).
