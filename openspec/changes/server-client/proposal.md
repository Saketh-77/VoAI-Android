# Proposal: server-client

## Why
The app holds no service keys. It calls the server for speech, label reading and understanding, and must find that server without a person typing an address.

## What changes
- The app takes the server's address and token from its build configuration, follows contract version 1 and has a fallback for every failed call.

Not included: What the app does with each reply (the other changes), and any change to the server.

## Capabilities
### New capabilities
- `server-client`: How the app finds the server, signs its calls and copes when a call fails.
### Modified capabilities
None.

## Impact
New app code in this repository.
