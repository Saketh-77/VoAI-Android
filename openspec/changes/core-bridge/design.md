# Design: core-bridge

## Context
The app pins `VoAI-core` v1.5.0, the same release as iOS. It publishes `voai-core.js`, one script that defines `VoAICore`, and `SHA256SUMS`. It needs ES2022, Unicode property patterns and `Intl` (list, date and relative-time formats in Indian locales), and has no DOM, network or timers.

## Design decisions

### D1. A hidden WebView runs the released script (Agreed)
`WebView(not shown) <- evaluateJavascript(voai-core.js)`
It is on every Android phone and runs V8, as the web app does in Chrome. Light engines such as QuickJS lack `Intl`. The Jetpack JavaScript sandbox has no direct way for the script to call the app. The WebView loads nothing from the network.

### D2. The release file is committed with its checksum (Agreed)
`app/src/main/assets/vendor/voai-core.js + SHA256SUMS ; gradle verifyCore`
A build needs no network and cannot silently take another version.

### D3. One bridge script, two calls (Agreed)
`Native.get(name, json) -> json ; Native.call(name, json, id) ... resolve(id, json)`
The script is the iOS one over an Android shim: `get` answers at once on the WebView's own thread, `call` later. Only JSON crosses.

### D4. Kotlin reaches the script from the main thread (Agreed)
`main: evaluateJavascript(js)`
A WebView is used from the main thread only. Slow host functions run in coroutines, so the screen is never blocked.

### D5. A new core for each session (Agreed)
`background -> engine.end(); engine = CoreEngine(ports)`
The web app starts afresh on a reload. A new core is the same, with nothing to clear by hand.

### D6. A call does not end the session (Agreed)
`dial (in the app's task) -> onStop keeps core and View, stops mic, camera, voice ; return < 30 min -> resume`
iOS lays its call prompt over the running app. Android's dialler replaces the app, so the app waits for the person instead of starting again, and opens the dialler in its own task so that Back leads here.

## High-level architecture flow
```
Kotlin: camera, speech, network, screen  <-- host functions -->  hidden WebView: voai-core.js
utterance --> assistant.hear(...)
core --> onView(view) --> Compose
```

## Low-level component design
- `CoreEngine`: creates the WebView, loads the two scripts, creates the assistant.
- `HostPorts`: one Kotlin function per function of `docs/host-ports.md` in `VoAI-core`.
- `bridge.js`: the host functions over `get` and `call`.
- `console.error` is mapped to the app's log.

## Data contracts
The View, Reading and text-line shapes of the core's `src/contract.js` and `docs/host-ports.md`, as JSON.

## Tool schemas
None.

## Agent flow
None.

## Open decisions
- Whether to take the version the server offers instead of the committed one, as in VoAI-iOS.

## Risks
- The core has been run in an emulator only. Old WebViews may lack a feature the core needs; the app then says it could not load.
