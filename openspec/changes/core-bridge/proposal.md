# Proposal: core-bridge

## Why
The app must give the same answers as the web app. It gets them by running the same `VoAI-core` release, not by rewriting its rules in Kotlin.

## What changes
- The app runs one pinned `VoAI-core` release and supplies every function its host contract asks for.

Not included: What each host function does with the camera, microphone, server or screen (their own changes).

## Capabilities
### New capabilities
- `core-bridge`: How the app runs the shared product logic and what it hands to it.
### Modified capabilities
None.

## Impact
New app code in this repository.
