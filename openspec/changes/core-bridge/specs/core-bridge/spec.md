# Spec Delta

## Purpose
How the app runs the shared product logic and what it hands to it.

## ADDED Requirements

### Requirement: Runs the released core
The app SHALL take its product logic from the `voai-core.js` of one pinned `VoAI-core` release, checked against that release's checksum, and SHALL hold no rule of its own about safety, expiry, label reading or reply text.

#### Scenario: Same answer as the web app
- **WHEN** the same label and question are given to the app and to the web app
- **THEN** both say the same words and show the same screen

#### Scenario: Version is explicit
- **WHEN** `VoAI-core` publishes a newer release
- **THEN** the app keeps its version until it is changed in this repository

#### Scenario: Damaged file
- **WHEN** the file does not match the published checksum
- **THEN** the build fails

### Requirement: Every host function is supplied
The app SHALL supply every function of the core's host contract. One it cannot perform SHALL answer in the way the contract allows, and a failure inside one SHALL reach the core as that answer, not stop the app.

#### Scenario: Complete host
- **WHEN** the core asks for any function in the contract
- **THEN** the app answers it

#### Scenario: Cannot count
- **WHEN** the server cannot count pills
- **THEN** `countTablets` is `null` and the core says it cannot count

#### Scenario: A function fails
- **WHEN** a camera, speech or server function fails
- **THEN** the core is told in the contract's way and the app keeps working

### Requirement: The app stays responsive
The app SHALL keep its screen and controls responsive while the core waits for a slow function, and SHALL pass it one thing at a time.

#### Scenario: Slow server
- **WHEN** a reply from the server takes seconds
- **THEN** the screen still responds and can be stopped

#### Scenario: Interrupted
- **WHEN** the user says something while an answer is being prepared
- **THEN** it is handled as the core decides: a question waits its turn and both are answered

### Requirement: Closing ends the session
When the app leaves the screen for the background it SHALL end the session: nothing more is shown, said or done for it, and the next open SHALL start on the home screen with nothing remembered, as reloading the web app does. Settings are kept. Leaving for a call the app was asked to make SHALL NOT end the session: it waits, silent, for up to 30 minutes.

#### Scenario: Opened again
- **WHEN** the app is opened after being in the background or after the phone was locked
- **THEN** it shows the home screen, with no earlier answer or medicine

#### Scenario: Late reply
- **WHEN** a reply for the earlier session arrives
- **THEN** it is neither shown nor spoken

#### Scenario: A glance away
- **WHEN** a system prompt or the notification list covers the app
- **THEN** the session goes on

#### Scenario: Back from a call
- **WHEN** the user comes back within 30 minutes of the app opening the dialler
- **THEN** it shows the screen it was on

#### Scenario: Away for the call
- **WHEN** the dialler or the call is in front
- **THEN** the app neither speaks, listens nor uses the camera

#### Scenario: Call still going
- **WHEN** the user returns to the app while the call is on
- **THEN** it shows the screen and neither speaks nor listens
