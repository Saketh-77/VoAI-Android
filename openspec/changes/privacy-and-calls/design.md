# Design: privacy-and-calls

## Context
The web app opens a `tel:` link.

## Design decisions

### D1. SharedPreferences for settings, nothing else (Agreed)
`persist(settings) only ; allowBackup=false`
There is nothing else to keep, and nothing is copied off the phone.

### D2. The dialler opens with the number (Agreed)
`ACTION_DIAL(tel:108) -> the person presses call`
It needs no permission and no call is placed by mistake. Calling directly would need the `CALL_PHONE` permission.

### D3. The dialler waits for the sentence (Agreed)
`dial -> hold ; next say ends (or 3 s of silence) -> ACTION_DIAL`
The core dials before it speaks. iOS lays its prompt over the running app; Android's dialler replaces it and would cut the sentence off.

### D4. The reason is spoken before the question (Agreed)
`first ask: say(why) -> requestPermission`
Android's question takes no text of the app's. The reasons are the ones in VoAI-iOS's Info.plist, in English as there.

## High-level architecture flow
```
core: dial(number) --> a dialler exists? --> ACTION_DIAL --> true | false
```

## Low-level component design
- `AppSettings`, the permission request and the dial intent.

## Data contracts
Settings: speech speed, cloud help, always listening, torch at start.

## Tool schemas
None.

## Agent flow
None.

## Open decisions
- Whether an emergency call should be placed without the second press. It needs a permission and a decision by the owner.

## Risks
- Opening the dialler puts the app in the background, which cuts off a sentence being spoken. The session is kept (core-bridge D6).
- The server logs the words and label text it is sent. That is the server's behaviour and is stated in its contract.
