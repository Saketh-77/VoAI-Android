# Spec Delta

## Purpose
How the app takes pictures and turns them into the readings the core judges.

## ADDED Requirements

### Requirement: Takes the pictures
The app SHALL take sharp frames from the rear camera when the core asks for a reading, use the torch in dim light and report each picture's quality.

#### Scenario: Reading asked
- **WHEN** the core asks for a capture
- **THEN** the app returns frames' text with sharpness, contrast, brightness and motion

#### Scenario: Reading heard
- **WHEN** a read starts
- **THEN** a soft tone sounds and the screen says it is reading

#### Scenario: Slow read traced
- **WHEN** a read ends
- **THEN** the log says how long the aiming, the pictures and the reading took

#### Scenario: Dim light
- **WHEN** a reading, a count or a look around is asked for in dim light
- **THEN** the torch is on before the aim is guided and the pictures are taken

#### Scenario: Light off after
- **WHEN** no further picture is taken for 5 seconds
- **THEN** the torch the app turned on goes off, unless it was asked for at start

#### Scenario: No permission
- **WHEN** camera access is refused
- **THEN** the app says so and how to allow it

### Requirement: Text is read by the server, else on the device
The app SHALL read label text through the server when it offers it and on the device otherwise, and SHALL let the core decide which fields are accepted.

#### Scenario: Server reader
- **WHEN** the server offers text reading
- **THEN** the pictures are read there

#### Scenario: Server cannot
- **WHEN** the server is off, slow or unreachable
- **THEN** the text is read on the device

#### Scenario: Fields agree
- **WHEN** two pictures are read
- **THEN** a field counts only as the core's rule allows

### Requirement: Pills are counted only through the server
The app SHALL count pills only when the server can, by the core's agreement rule, and SHALL never give a count of its own.

#### Scenario: Counted
- **WHEN** the user asks how many are left and the server can count
- **THEN** the app gives the core's answer

#### Scenario: Cannot count
- **WHEN** the server cannot count
- **THEN** the core is told so
