# Design: camera-and-reading

## Context
The web app reads through `/api/ocr` with PaddleOCR in the browser as its fallback, and counts through `/api/vision/fallback`. The core supplies `readCloud`, `readOriented`, `readWith` and `countFrames` for combining frames.

## Design decisions

### D1. CameraX for capture (Agreed)
`ImageAnalysis(back) -> frames`
It gives frames and torch control on the many Android cameras.

### D2. ML Kit reads on the device (Agreed)
`TextRecognition(Devanagari) -> [TextLine]`
The model is built into the app, so it works offline and on first run. The Devanagari reader also reads Latin text.

### D3. Sharpness is measured on the device (Agreed)
`pick max(laplacianVariance(frames))`
A blurred frame is never sent. Measured on a copy 960 px wide, as on iOS.

### D4. The torch before the photo (Agreed)
`mean(frame) < 60 -> torch on, settle 400 ms, aim, photos ; 5 s idle -> torch off`
Torch after a dark photo wasted that photo. A torch on every photo would glare off foil strips.

## High-level architecture flow
```
core: capture() --> camera frames --> sharpest two --> /api/ocr  (else ML Kit) --> core combine --> {reading, quality}
```

## Low-level component design
- `Camera`: use cases, torch, latest frame.
- `Photos`: the frames of one look: quality, server pages, lines on the device, pills.

## Data contracts
JPEG, base64, at most 4,000,000 characters each. Text line: `{ text, score, box: { x, y, w, h } }` in camera-frame pixels.

## Tool schemas
None.

## Agent flow
None.

## Open decisions
- ML Kit reads no Telugu, Kannada or Tamil script. Labels are mostly printed in English; check on real strips.

## Risks
- The on-device reader may do worse than the server on foil and embossed expiry dates.
- Cameras differ widely between Android phones; the first frames of some are dark or soft.
