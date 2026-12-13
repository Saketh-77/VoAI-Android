# Proposal: voice

## Why
The app is used by ear and voice. It must hear the question, speak the answer and not run up cost when nobody is using it.

## What changes
- Speech in through the server's stream, speech out with the server's voice or the device's, stopping when the user speaks, and not listening when unused.

Not included: Understanding what was said (`VoAI-core`), and vibration cues (`haptics`).

## Capabilities
### New capabilities
- `voice`: How the app listens and speaks, and when it stops listening.
### Modified capabilities
None.

## Impact
New app code in this repository.
