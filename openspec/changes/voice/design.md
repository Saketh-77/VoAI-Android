# Design: voice

## Context
The contract's speech stream takes 16 kHz, 16-bit mono PCM in frames of about 100 ms. Speech to text is billed by time (`voice-for-eyes` issue #57).

## Design decisions

### D1. AudioRecord with the voice-communication source (Agreed)
`AudioRecord(VOICE_COMMUNICATION, 16 kHz) + AcousticEchoCanceler`
It records in the server's format and cancels the app's own voice where the phone supports it.

### D2. Listening stops after 2 quiet minutes (Agreed)
`now - lastUse >= 120s -> stop stream, say "muted" once, allow lock`
Blind users seldom close an app, and an open stream is billed by time.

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

## High-level architecture flow
```
mic --> 16 kHz PCM --> /ws/stt --> transcript --> core.hear()
core.say(text) --> /api/tts (else device voice) --> speaker
```

## Low-level component design
- `Listener`: the microphone.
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
- A Bluetooth headset's microphone is not used, though it is on iOS. Choosing it also changes where replies play, so it is built with a headset and a phone at hand.
- TalkBack reading a button may be heard as a command. VoAI-iOS has the same risk with VoiceOver.

## Risks
- Echo cancellation differs between Android phones and is not tried on any yet.
