# VoAI-Android

Before proposing a feature, check [`docs/where-to-work.md`](docs/where-to-work.md): what the app understands, decides or says belongs in VoAI-core; the server belongs in voice-for-eyes.

Spec-first with OpenSpec: no feature code until the change's spec and design are reviewed and agreed. The ground rules are in `openspec/config.yaml`.

`docs/architecture/c4.md` holds two diagrams only and is identical in every Voice for Eyes repository: change it in `voice-for-eyes` first, then copy.

Checks: `node openspec/check-rules.js` and `openspec validate --all --strict`.

The Android app does what [VoAI-iOS](https://github.com/Saketh-77/VoAI-iOS) does: check its specs before adding or changing a feature.

Build and test: `./gradlew test assembleDebug`; with a phone or emulator, `./gradlew connectedDebugAndroidTest`.

Never commit `local.properties`, and never put the server token in any other file.

## Write lock (G4)

When more than one agent is running, only one may write at a time. Before the first write: `mkdir .agent-write.lock` (if it fails, do not write), then put your name in `.agent-write.lock/owner`. Release it with `rm -r .agent-write.lock` when your whole unit of work is checked. Release only your own.
