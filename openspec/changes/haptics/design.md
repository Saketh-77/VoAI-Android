# Design: haptics

## Context
Source: `source-2026-12-09.md` in this change, the owner's text of 9 December. The design is that of VoAI-iOS; only the phone's parts differ. `VoAI-core` 1.3.0 has the cue vocabulary.

## Design decisions

### D1. VibrationEffect waveforms (Agreed)
`createWaveform(timings, amplitudes)`
Each cue's pulses and strengths come from the core. A phone without amplitude control plays them at full strength.

### D2. The core says when, the app says how (Agreed)
`core: ports.haptic(cue), ports.stopHaptics()`
Cues that follow from an answer or instruction are decided once for iOS and Android.

### D3. Aim cues are decided on the phone (Agreed)
`cue = f(tilt, text box)`
They follow the sensors many times a second.

### D4. The motor never overlaps; the microphone may stay open while the app speaks (Agreed)
`motor XOR (mic opening | speaker)`
The source says microphone and speaker never run together, which would end interrupting by voice.

### D5. Tilt counts only when the phone faces down (Agreed)
`tilted = 15° < angle from flat <= 45°, from the gravity sensor`
A strip on a table is photographed with the phone flat; a strip in the hand with the phone upright, which is never a fault.

### D6. The printed text stands for the strip (Agreed)
`box = union of the text lines ML Kit finds`
It gives centre and size. Glare and the wrong side are not detected.

### D7. Aiming comes before the photo, and is bounded (Agreed)
`wait for speech to end; repeat cue until centred for 0.5 s or 6 s pass; photo; captured; working while reading`
As on iOS. After 2.5 s with no text the core's hint is spoken once. Shortened from 1 s and 10 s on 2026-12-13: first reads spent the full 10 s aiming. Only the first photo on a camera screen is aimed, and nothing on a phone that cannot vibrate.

### D8. Spoken directions and zoom while aiming (Agreed)
`box small & not zoomed -> zoom 0.4/size (max 2x) ; direction(box) changed & 1.5 s since last -> say aim.<dir> ; centred after a direction -> say aim.steady ; after photo -> zoom 1`
Asked for by the owner on 2026-12-13, on top of the vibration, which stays. Directions are for the medicine, as the core's guidance gives them; "up" means toward the top of the screen, which is unclear with the phone held flat and is to be tried by hand.

### D9. A strip cut off by the window (Agreed)
`text box within 2% of an edge -> not centred ; say aim.<away from edge> + arrow over camera ; still cut 3 s later -> photo now`
Asked for by the owner on 2026-12-13, add-only, as on iOS: the arrow shows every spoken direction, and the reading after the photo is unchanged, so a strip that never fits is answered with what was read. Off both sides means "back".

## High-level architecture flow
```
core: haptic(cue) ----\
                       +--> CueGate (120 ms, 150 ms) --> Vibrator
camera, gravity sensor -/          ^
                          voice and microphone report to it
```

## Low-level component design
- `Haptics`: the only user of the motor.
- `CueGate`: knows when the app speaks.
- `AimGuide`: sensor and camera signals to cue names.

## Data contracts
The cue names and patterns are the vocabulary in `VoAI-core`.

## Tool schemas
None.

## Agent flow
None.

## Open decisions
None.

## Risks
- Motors differ far more on Android than on iPhone; on cheap phones short pulses may not be felt.
- Aiming adds 0.5 to 6 seconds to each first photo.
