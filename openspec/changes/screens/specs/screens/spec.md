# Spec Delta

## Purpose
What the app shows and how it is used without sight.

## ADDED Requirements

### Requirement: Shows what the core says
The app SHALL draw each screen of the core's View, take every fact and sentence on it from the View and the core's screen text, and follow `docs/design/voai/` of `voice-for-eyes`.

#### Scenario: Every screen
- **WHEN** the core shows any of its screens
- **THEN** the app has a screen for it

#### Scenario: Warning
- **WHEN** the View's tone is a warning or emergency
- **THEN** it is unmistakable without relying on colour alone

#### Scenario: Language
- **WHEN** the language changes
- **THEN** the screen text changes with it

#### Scenario: System back
- **WHEN** Android's back button or gesture is used on any screen but home
- **THEN** the app goes back as its own back button does

### Requirement: Usable without sight
Every control SHALL have a spoken label for TalkBack and a target of at least 56 dp, text SHALL follow the system's size, and the app SHALL not talk over TalkBack.

#### Scenario: TalkBack
- **WHEN** TalkBack is on
- **THEN** every control is reachable and named

#### Scenario: Large text
- **WHEN** the largest text size is set
- **THEN** nothing is cut off

#### Scenario: Two voices
- **WHEN** TalkBack is speaking
- **THEN** the app's reply is not read twice, and is turned down under TalkBack

#### Scenario: Work in progress
- **WHEN** the app starts to read a label or count tablets
- **THEN** it says the core's "Reading the label…" in the reply language, without cutting off a sentence

#### Scenario: Listening shown
- **WHEN** the app is listening
- **THEN** the microphone is drawn filled, and as an outline when it is not

### Requirement: Settings are kept
The app SHALL offer speech speed, cloud help, always listening and the torch at start, keep them between runs and leave cloud help off until the user turns it on.

#### Scenario: Kept
- **WHEN** the app is closed and opened again
- **THEN** the settings are as they were left

#### Scenario: First run
- **WHEN** the app is opened for the first time
- **THEN** cloud help is off

### Requirement: App icon
The app SHALL have its own icon: a white microphone, drawn as on the web, on the accent colour.

#### Scenario: Home Screen
- **WHEN** the app is installed
- **THEN** the Home Screen shows the icon above the name VoAI
