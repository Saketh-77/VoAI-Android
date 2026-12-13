# Design: server-client

## Context
Contract: `docs/api/contract.md` in `voice-for-eyes`. The cloud server answers `401` without the token. A token inside an app can be extracted, and rate limits are shared by all users.

## Design decisions

### D1. Host name committed, token not (Agreed)
`server.properties: VOAI_SERVER_HOST ; local.properties (ignored): VOAI_APP_TOKEN`
The host name is already in public certificate logs; the token is what protects the server.

### D2. No address field in the app (Agreed)
`host = BuildConfig.SERVER_HOST`
A blind user should not have to type an address.

### D3. OkHttp (Agreed)
`OkHttpClient: calls and the WebSocket`
Android has no built-in client for a WebSocket that sends a header. It is the one network library.

### D4. No token in a release build, and none in CI (Agreed)
`buildTypes.release: APP_TOKEN = ""`
Only a debug build made on the owner's computer is signed in. The APK built on GitHub cannot call the server.

## High-level architecture flow
```
server.properties + local.properties --> BuildConfig --> ServerClient --HTTPS/WSS, Bearer--> Caddy --> backend
```

## Low-level component design
- `ServerConfig`: reads the two values, adds `https://`.
- `ServerClient`: one function per route; every failure is one `ServerError`.
- `SpeechStream`: sends 16 kHz PCM frames, receives transcripts.

## Data contracts
Request and response models exactly as in contract version 1. Decoding ignores unknown keys.

## Tool schemas
None.

## Agent flow
None.

## Open decisions
- How a shipped app signs in. A release build has no token, so it says it is not set up. Decide before the app is given to anyone.
- A domain in place of `sslip.io`, for the same reason.
- Two scenarios ask the app to say "cannot sign in" and "not set up". The core has no such sentences, so this app, like VoAI-iOS, only says voice input is unavailable. The wording belongs in `VoAI-core`.

## Risks
- Anyone who takes a debug APK apart gets the token and can spend on the server's keys. Enough for testing, not for a public release.
