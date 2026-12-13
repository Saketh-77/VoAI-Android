# Design: screens

## Context
The core's View has screens 1, 1b, reading, 2, 3, 4, 5, 5b, 5c, 5d and 6. The design export has phone layouts at 390 points wide and colour tokens in `tokens.css`.

## Design decisions

### D1. Jetpack Compose, Android 8.0 or later (Agreed)
`screen(coreView) -> composable`
One screen per core screen id.

### D2. Colours from the design tokens (Agreed)
`tokens.css -> Color(accent), Color(warning)`
The apps look alike.

### D3. Icon drawn from the web's mic (Agreed)
`adaptive icon: white mic on accent`
The same icon as on iOS, as vector resources.

### D4. Android's back is the app's back (Agreed)
`BackHandler(screen != 1) -> hear("back")`
iOS has no system back. Without this a swipe from the edge closes the session and loses the answer.

## High-level architecture flow
```
core.onView(view) --> ViewModel state --> composable for view.screen
```

## Low-level component design
- `AppModel`: holds the last View.
- `Screens.kt`: one composable per screen id, sharing the header, tiles and camera pane.

## Data contracts
`View` as in the core's `src/contract.js`.

## Tool schemas
None.

## Agent flow
None.

## Open decisions
- The design is for the web. Camera and answer share one phone screen there; confirm this works with TalkBack.

## Risks
- TalkBack and the app's own voice competing is hard to get right without testing with users.
