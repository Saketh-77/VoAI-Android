# Design: voice

## Context
The contract's speech stream takes 16 kHz, 16-bit mono PCM in frames of about 100 ms. Speech to text is billed by time (`voice-for-eyes` issue #57).

## Design decisions

### D1. AudioRecord with the voice-communication source (Agreed)
`AudioRecord(VOICE_COMMUNICATION, 16 kHz) + AcousticEchoCanceler`
It records in the server's format and cancels the app's own voice where the phone supports it.

### D2. Listening lasts as long as the screen (Agreed)
`on screen -> listening ; now - lastUse >= 120s -> allow lock -> background -> microphone closed`
The owner asked on 2026-12-13 for questions always to be taken. The 2-minute mute and the "Always listening" setting are gone. A phone set never to lock goes on streaming, which is billed by time.

### D3. The phone's own voice as fallback (Agreed)
`tts(server) ?? TextToSpeech`
It works offline where the phone has a voice for the language.

### D4. The web app's reconnect rules (Agreed)
`closed -> sleep(min(2^n, 15)) -> open(language); blocked on key_not_set | invalid_subscription_key`
Taken from `web/js/io/stt.js`, as on iOS.

### D5. Replies play as media (Agreed)
`MediaPlayer(USAGE_MEDIA)`
Call audio is quiet on many phones; iOS needed a change for quiet replies. The core's echo check also drops the app's own words.

### D6. Audio focus while on screen (Agreed)
`appear: AUDIOFOCUS_GAIN_TRANSIENT ; loss -> stop speaking and listening`
iOS's audio session silences other apps and is interrupted by calls. Android does neither unless asked. The volume keys are set to the replies' stream.

### D7. A Bluetooth headset is used when there is one (Agreed)
`headset connected -> MODE_IN_COMMUNICATION + setCommunicationDevice(headset) ; voice = USAGE_VOICE_COMMUNICATION`
iOS's session allows a Bluetooth headset. Android records from the phone unless asked, and plays media in call quality only as call sound, so the volume keys follow. With no headset nothing changes.

### D8. The screen reader is told apart by the kind of sound (Agreed)
`playing(ACCESSIBILITY, not a chime) && not in a headset -> send silence ; playing -> own voice at 30 %`
Android does not say what TalkBack says, only that it is speaking. iOS cancels VoiceOver from the microphone and VoiceOver turns other sound down; this does the same by hand. After a minute without a pause the app listens again, so a sound wrongly reported cannot leave it deaf.

## High-level architecture flow
```
mic --> 16 kHz PCM --> /ws/stt --> transcript --> core.hear()
core.say(text) --> /api/tts (else device voice) --> speaker
```

## Low-level component design
- `Listener`: the microphone.
- `Headset`: routes sound to a Bluetooth headset while the app is on screen.
- `ScreenReader`: says when TalkBack is speaking.
- `SpeechLink`: keeps one `SpeechStream` open.
- `Speaker`: server audio or device voice, returns `end`, `cancelled` or `unspoken`.

## Data contracts
`hear({ text, sttLang, probability })`, as in the core's host contract.

## Tool schemas
None.

## Agent flow
None.

## Open decisions
- The right time before a quiet phone may lock, from trying it with users.
- Whether to listen over TalkBack on the speaker, if a phone's echo cancellation proves good enough.

## Risks
- Echo cancellation differs between Android phones and is not tried on any yet.
- The headset and TalkBack behaviour are not tried with a headset or TalkBack on a phone yet.
- While TalkBack speaks on the phone's speaker, the user cannot speak over it.
