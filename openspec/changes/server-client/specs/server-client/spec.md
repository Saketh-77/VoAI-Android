# Spec Delta

## Purpose
How the app finds the server, signs its calls and copes when a call fails.

## ADDED Requirements

### Requirement: Address and token from the build
The app SHALL take the server's address and token from its build configuration. The token SHALL never be committed, and a release build SHALL carry none.

#### Scenario: One place
- **WHEN** the server moves to a new address
- **THEN** one line in `server.properties` changes it

#### Scenario: Token kept out
- **WHEN** the repository is searched
- **THEN** no token is found

#### Scenario: Not in a shipped build
- **WHEN** the app is built for release
- **THEN** it carries no token, even on a Mac that has one

#### Scenario: Not configured
- **WHEN** the app is built without a token
- **THEN** it says it is not set up, and calls nothing

### Requirement: Calls follow contract version 1
The app SHALL call the server only over HTTPS and WSS, send the token on every request and on the speech stream, ignore fields it does not know and use `/api/status` to learn what the server can do.

#### Scenario: Token sent
- **WHEN** any route or the speech stream is called
- **THEN** it carries `Authorization: Bearer`

#### Scenario: Unknown field
- **WHEN** a reply carries a new field
- **THEN** the app works as before

#### Scenario: At start
- **WHEN** the app starts or the network returns
- **THEN** it asks `/api/status` and turns off what is not available

#### Scenario: Missed at start
- **WHEN** the status call fails while the phone is online
- **THEN** it is asked again after 2, 4, 8, 16 and 32 seconds until it answers

#### Scenario: Back again
- **WHEN** the app is opened again and the first status call fails
- **THEN** what the server could do before still holds

### Requirement: Every failure has a fallback
The app SHALL treat a refused, slow, failed or unreachable call as the contract's `unavailable`, within the contract's waiting times, and SHALL never be left silent.

#### Scenario: Offline
- **WHEN** there is no network
- **THEN** the app says what it cannot do and reads labels on the device

#### Scenario: Refused
- **WHEN** the server answers 401
- **THEN** the app says it cannot sign in to the server

#### Scenario: Slow
- **WHEN** a call passes its waiting time
- **THEN** the app stops waiting and uses its fallback
