# Spec Delta

## Purpose
What the app says through vibration, and when it must stay still.

## ADDED Requirements

### Requirement: Vibration vocabulary
The app SHALL play each cue of the `VoAI-core` vocabulary with that cue's pattern, and SHALL define no pattern of its own.

#### Scenario: Each cue
- **WHEN** a cue is played
- **THEN** its pattern is the core's

#### Scenario: Missing expiry
- **WHEN** the app concludes that the expiry date cannot be read
- **THEN** three buzzes are felt before it says so

#### Scenario: Counting taps
- **WHEN** one to ten pills are left
- **THEN** that many taps are felt

#### Scenario: No vibration motor
- **WHEN** the device cannot vibrate
- **THEN** the app works as before

#### Scenario: Saving battery
- **WHEN** battery saver is on or touch vibration is off
- **THEN** the cues are sent as accessibility feedback

### Requirement: Never over the microphone or the voice
The app SHALL not vibrate while it speaks, SHALL wait 120 ms after a vibration before opening the microphone or speaking and 150 ms after speaking before vibrating, and SHALL stop vibrating when the user speaks.

#### Scenario: Before listening
- **WHEN** a cue ends and the microphone opens
- **THEN** at least 120 ms pass between them

#### Scenario: After speech
- **WHEN** a reply ends
- **THEN** at least 150 ms pass before a cue

#### Scenario: User speaks
- **WHEN** the user starts speaking during a cue
- **THEN** the vibration stops at once

### Requirement: Guides the aim
While reading, the app SHALL vibrate for the aim signals it can detect, no more than 6 seconds in a row, and SHALL play no cue for a signal it cannot detect.

#### Scenario: Tilted
- **WHEN** the phone roughly faces down and is tilted 15 to 45 degrees from flat
- **THEN** the tilt cue repeats until it is flat

#### Scenario: Held upright
- **WHEN** the phone is more than 45 degrees from flat
- **THEN** the tilt cue is not played

#### Scenario: Off centre or wrong distance
- **WHEN** the printed text is away from the middle, or fills under 20% or over 85% of the frame
- **THEN** the move cue or the distance cue repeats until it is right

#### Scenario: Centred
- **WHEN** the strip is centred and no tilt cue applies
- **THEN** the fast ticks play for half a second and then the photo is taken

#### Scenario: Stuck
- **WHEN** 6 seconds pass without a good picture
- **THEN** the ticks stop, the stuck cue plays, the photo is taken and the core says what to do if it cannot be read

#### Scenario: Nothing found
- **WHEN** no printed text has been found for 2.5 seconds of aiming
- **THEN** the app says the core's aiming hint, once

#### Scenario: Spoken direction
- **WHEN** the text is off the middle of the camera window, too small or too large while aiming
- **THEN** the app says the core's line for the way the medicine should move: left, right, up, down, closer or back, only when the way changes and at most every 1.5 seconds

#### Scenario: Locked in
- **WHEN** the text reaches the middle after a direction was spoken
- **THEN** the app says the core's line to hold it there, once, and the photo is taken as before

#### Scenario: Far strip
- **WHEN** the text is too small while aiming
- **THEN** the camera zooms in, up to two times, before the app asks for the medicine to be brought closer, and the zoom is undone after the photo

#### Scenario: Cut off
- **WHEN** the printed text runs off an edge of the camera window while aiming
- **THEN** it does not count as centred, an arrow over the camera window and the core's spoken line show which way to move the medicine, and once it is whole the aiming goes on as before

#### Scenario: Still cut off
- **WHEN** the text is still cut off 3 seconds after the app asked to move it
- **THEN** the photo is taken at once and the core says what it could read, as before

#### Scenario: Follow-up photos
- **WHEN** the app takes a further photo of the same view, checks a label again after answering, or has counted down to the photo
- **THEN** it takes the photo at once, without aim cues

#### Scenario: Steady ticks
- **WHEN** an aim cue applies for longer than one play
- **THEN** it repeats at the core's interval, however long a frame takes to read

#### Scenario: Not detected
- **WHEN** the app cannot detect a signal
- **THEN** its cue is never played

### Requirement: Marks danger and the count
For an expired medicine the app SHALL play the danger cue before the warning is spoken, and after a spoken pill count of one to ten it SHALL tap the count.

#### Scenario: Expired
- **WHEN** the answer is that the medicine has expired
- **THEN** four heavy thuds, 450 ms, then the warning

#### Scenario: Count
- **WHEN** a count of one to ten has been spoken
- **THEN** that many taps follow
