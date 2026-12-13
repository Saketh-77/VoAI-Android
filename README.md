# VoAI-Android

The Android app of [Voice for Eyes](https://github.com/sowmya-dev/voice-for-eyes), a voice assistant that reads medicine strips for blind and low-vision people. It does what [VoAI-iOS](https://github.com/Saketh-77/VoAI-iOS) does.

**Status:** first version. Tested on an Android emulator; **not yet run on a real phone**, so the camera, microphone, voice, vibration, TalkBack, a Bluetooth headset and an emergency call are untried. What each spec still needs is noted in its `tasks.md` under [openspec/changes/](openspec/changes/).

| File or folder | What it holds |
|---|---|
| [`app/src/main/kotlin`](app/src/main/kotlin/io/github/saketh77/voai) | The app: core engine, server client, camera, microphone, speaker, vibration, screens |
| [`app/src/main/assets`](app/src/main/assets) | The released VoAI-core and the script that connects it to the app |
| [`app/src/test`](app/src/test) | Tests that need no phone |
| [`app/src/androidTest`](app/src/androidTest) | Tests of the core, label reading and screens, on a phone or emulator |

## Build

Once:

1. Install [Android Studio](https://developer.android.com/studio), or a JDK 17 and the Android command-line tools.
2. Put the server's token in `local.properties` (never committed), beside the `sdk.dir` line that Android Studio writes:

       VOAI_APP_TOKEN=...

   Without it the app reads labels on the phone but cannot hear you or call the server.

Then:

    ./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk

## Run it on a phone

1. On the phone, tap **Settings → About phone → Build number** seven times, then turn on **Developer options → USB debugging**.
2. Connect it by cable and allow the computer.
3. `./gradlew installDebug`, or press **Run** in Android Studio.

The phone needs Android 8.0 or later. A long press on the app's icon offers **Read my medicine**.

## Test

    ./gradlew testDebugUnitTest            # no phone needed
    ./gradlew connectedDebugAndroidTest    # with a phone or emulator

GitHub runs both on every pull request and keeps the debug APK it built. That APK carries no token.

The core is the released file in `app/src/main/assets/vendor`; the build fails if it does not match its checksum. To take a newer release, replace that file and its `SHA256SUMS` and `VERSION`.

## How it fits

- The app supplies the camera, microphone, speaker, screens and vibration.
- [VoAI-core](https://github.com/Saketh-77/VoAI-core) decides what to do and say. It runs in a WebView that is never shown.
- The server in [voice-for-eyes](https://github.com/sowmya-dev/voice-for-eyes) holds the service keys ([API contract](https://github.com/sowmya-dev/voice-for-eyes/blob/main/docs/api/contract.md)).

See the [architecture diagrams](docs/architecture/c4.md).

## Which server the app calls

| Setting | File | In git |
|---|---|---|
| `VOAI_SERVER_HOST` | [`server.properties`](server.properties) | Yes. Change it here if the server moves |
| `VOAI_APP_TOKEN` | `local.properties` | Never. The server's owner gives it out |

**The token goes only into a debug build.** A release build carries none, so it cannot use the server. **Never commit the token to git, anywhere.**
