# Proposal: screens

## Why
Low-vision users read the screen and blind users reach it with TalkBack. It must show what the core says and nothing else.

## What changes
- Jetpack Compose screens for every View the core produces, following the VoAI design, usable with TalkBack and large text, with the settings.
- An app icon.

Not included: The words and facts on the screens, which come from `VoAI-core`.

## Capabilities
### New capabilities
- `screens`: What the app shows and how it is used without sight.
### Modified capabilities
None.

## Impact
New app code in this repository.
