# Spec Delta

## Purpose
What the app stores, what access it asks for and how it calls for help.

## ADDED Requirements

### Requirement: Keeps only settings
The app SHALL keep no photograph, audio, transcript or label after use, and SHALL send no picture or audio in its logs.

#### Scenario: After use
- **WHEN** a strip has been read and the app closed
- **THEN** only settings are on the phone

#### Scenario: Logs
- **WHEN** log entries are sent to the server
- **THEN** they hold no picture or audio

### Requirement: Asks for access with a reason
The app SHALL ask for the camera and microphone only when first needed, with a reason TalkBack can read, and SHALL say what stops working when refused.

#### Scenario: First use
- **WHEN** the camera or microphone is first needed
- **THEN** the system asks, with the app's reason

#### Scenario: Refused
- **WHEN** access is refused
- **THEN** the app says what it cannot do and how to allow it

### Requirement: Calls the emergency number
The app SHALL start a call to the number the core gives when asked, and SHALL tell the core when the phone cannot call.

#### Scenario: Called
- **WHEN** the user asks to call
- **THEN** the dialler opens with that number

#### Scenario: Cannot call
- **WHEN** the device cannot make calls
- **THEN** the core is told no call started and says the number

#### Scenario: Said before the dialler
- **WHEN** the core asks for a call and then speaks
- **THEN** the dialler opens after that sentence
