# Design: open by shortcut

## Context
On iOS an App Shortcut gives a Siri phrase. Android has no equivalent that needs no setup: custom Assistant phrases need App Actions and a published app. "Hey Google, open VoAI" already works for any installed app.

## Design decisions

### D1. A launcher shortcut (Agreed)
`shortcuts.xml: "Read my medicine" -> MainActivity(action=READ)`
A long press on the icon offers it, and it can be dragged to the Home Screen.

### D2. The same request as the on-screen button (Agreed)
`camera on; server status known or 3 s passed; engine.hear(strings.defaultQuestion)`
The core decides what happens, so nothing new is said or decided in the app.

## High-level architecture flow
```
shortcut -> MainActivity -> AppModel (camera on) -> core
```

## Low-level component design
- `MainActivity`: takes the request from the intent.
- `AppModel`: serves it once, after the camera starts.

## Data contracts
None.

## Tool schemas
None.

## Agent flow
None.

## Open decisions
- A spoken phrase of its own, once the app is published.

## Risks
- Some launchers do not show shortcuts.
