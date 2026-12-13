# Spec Delta

## Purpose
How the app listens and speaks, and when it stops listening.

## ADDED Requirements

### Requirement: Listens and passes on what was said
The app SHALL stream microphone audio to the server while listening and give the core each finished sentence with its language.

#### Scenario: At launch
- **WHEN** the app is opened
- **THEN** it listens without a tap

#### Scenario: Greeting
- **WHEN** the app first listens after being opened, other than for the read shortcut
- **THEN** it says the core's greeting

#### Scenario: Microphone not ready
- **WHEN** the microphone does not open
- **THEN** it is tried again three times, and the log says so if it still will not

#### Scenario: Wait traced
- **WHEN** a spoken question is answered
- **THEN** the log says how long it was until the voice started

#### Scenario: A question
- **WHEN** the user asks something
- **THEN** the core receives the words and the language

#### Scenario: Voice input unavailable
- **WHEN** the server cannot take speech
- **THEN** the app says so and the controls still work

#### Scenario: No permission
- **WHEN** microphone access is refused
- **THEN** the app says so and how to allow it

#### Scenario: Bluetooth headset
- **WHEN** a Bluetooth headset with a microphone is connected
- **THEN** the app listens through it and replies play in it

#### Scenario: Headset removed
- **WHEN** that headset is disconnected
- **THEN** the app goes back to the phone's microphone and speaker

### Requirement: Speaks exactly what the core says
The app SHALL speak the core's words unchanged, with the server's voice and, when that fails, the device's.

#### Scenario: Server voice
- **WHEN** the server can speak
- **THEN** the reply is played from it

#### Scenario: No server voice
- **WHEN** the server voice fails or is too slow
- **THEN** the device speaks the same words

#### Scenario: Loud enough
- **WHEN** a reply is played while the app is listening
- **THEN** echo cancellation turns it down as little as the phone allows

#### Scenario: Other sound
- **WHEN** another app is playing
- **THEN** it pauses while VoAI is on screen

#### Scenario: Sound taken
- **WHEN** a phone call or another app takes the sound
- **THEN** VoAI stops speaking and listening until it has it back or the screen is tapped

#### Scenario: Volume keys
- **WHEN** a volume key is pressed
- **THEN** the replies' volume changes

### Requirement: Stops when the user speaks
The app SHALL stop speaking when the core asks it to, not merely because the user starts to speak, and SHALL not take its own voice or a screen reader's for a question.

#### Scenario: Barge-in
- **WHEN** the user says "stop" during a reply
- **THEN** the app stops speaking and listens

#### Scenario: Another question
- **WHEN** the user asks something else during a reply
- **THEN** the reply is finished, then the question is answered

#### Scenario: Own voice
- **WHEN** the microphone picks up the reply
- **THEN** it is not answered as a question

#### Scenario: Screen reader's voice
- **WHEN** TalkBack speaks through the phone's speaker
- **THEN** what it says is not taken as the user's words

#### Scenario: Screen reader in a headset
- **WHEN** TalkBack speaks into a headset
- **THEN** the app goes on listening

### Requirement: Listens while on screen
The app SHALL listen for as long as it is on screen and has the sound, with no setting to turn that off, and SHALL close the microphone when it leaves the screen.

#### Scenario: Left the screen
- **WHEN** the app is in the background or the phone is locked
- **THEN** the microphone and the stream are closed

#### Scenario: Quiet
- **WHEN** nothing is said for 2 minutes
- **THEN** the app goes on listening, and the phone may lock as usual, which closes the microphone

#### Scenario: Start again
- **WHEN** another app took the sound and the user taps the screen or a button
- **THEN** it listens again

### Requirement: Keeps listening between questions
The app SHALL keep the speech stream open as the web app does: asking for the language by the name the server knows, opening it again without a sound when it drops, and reporting it only when it will not come back at once.

#### Scenario: Next question
- **WHEN** a question has been answered
- **THEN** the next one is heard without a tap

#### Scenario: Language known
- **WHEN** the core names a language, such as Telugu
- **THEN** the stream is opened again at once as `te-IN`, with no cue

#### Scenario: Stream drops
- **WHEN** the server or the network closes the stream
- **THEN** it is opened again after 1 s, doubling to at most 15 s, with no cue and no spoken notice

#### Scenario: Key missing
- **WHEN** the server says its speech key is missing or wrong
- **THEN** it is not tried again, and the app says voice input is unavailable

#### Scenario: Microphone stops
- **WHEN** the microphone stops by itself
- **THEN** the app no longer says it is listening, and a tap starts it again
