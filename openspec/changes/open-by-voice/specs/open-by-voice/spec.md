# Spec Delta

## Purpose
Starting a reading without finding the button.

## ADDED Requirements

### Requirement: Read by shortcut
The app SHALL offer a launcher shortcut that opens it and reads the medicine shown.

#### Scenario: App closed
- **WHEN** the "Read my medicine" shortcut is chosen
- **THEN** the app opens and starts a reading

#### Scenario: App already open
- **WHEN** the shortcut is chosen while the app is running
- **THEN** a reading starts

#### Scenario: No network
- **WHEN** the shortcut is run with no network
- **THEN** the reading is made on the phone
