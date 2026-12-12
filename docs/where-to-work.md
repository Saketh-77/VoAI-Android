# Which repository does a new feature go in?

**If it changes what the assistant understands, decides, remembers or says, start in [VoAI-core](https://github.com/Saketh-77/VoAI-core). If it changes how something is captured, drawn, played or sent, or what the server does with an outside service, start in [voice-for-eyes](https://github.com/sowmya-dev/voice-for-eyes) (web and backend) or in the app's own repository.**

Each repository holds the specs, design and code for its own features. A change is proposed in the repository that carries it out. A capability name can appear in both: each holds only its own side.

## By feature

| You want to change | Repository | Specs to look at |
|---|---|---|
| Safety, expiry, dose rules, risk question, emergencies | VoAI-core | `safety-rules`, `expiry-soon-warning` |
| What is read from a label, which readings are trusted | VoAI-core | `medicine-label-reading`, `label-image-processing`, `label-reading-screen` |
| What the user can say, offers, small talk, rules without a model | VoAI-core | `conversational-agent`, `voice-interaction` |
| What is remembered during a session | VoAI-core | `session-memory` |
| Reply wording, screen text, which language is answered in | VoAI-core | `language-support`, `medicine-label-reading` |
| How tablet counts are agreed, retries, "cannot read" steps | VoAI-core | `pill-count-flow`, `failure-recovery` |
| Which screen is shown and what is on it | VoAI-core | `ui-screens` |
| Look and layout of the web screens, accessibility of the page | voice-for-eyes | `ui-screens`, `react-ui` |
| Browser camera, torch, microphone, image cleanup, on-device OCR | voice-for-eyes | `label-image-processing`, `voice-interaction`, `faster-label-reading` |
| Backend routes and the API contract | voice-for-eyes | `api-contract` |
| Model prompts, speech recognition, language identification, voice | voice-for-eyes | `conversational-agent`, `language-support`, `medicine-label-reading` |
| Label and strip detection services | voice-for-eyes | `vision-model-pill-count`, `pill-count-flow`, `label-image-processing` |
| Keys, limits, health checks, server logs, Docker, CI, cloud server | voice-for-eyes | `platform-and-privacy`, `service-health-checks`, `flow-metrics`, `log-streams`, `ci-cd-pipeline` |
| iOS or Android camera, speech, screens, haptics | VoAI-iOS, VoAI-Android (planned) | their own |

## Features that need both

| Example | In VoAI-core | In voice-for-eyes |
|---|---|---|
| A new thing the user can ask for | the action and what it does | the action in the model's tool list (a test fails if they differ) |
| A new language | reply and screen text | the server's language list |
| A new screen | the View | drawing it |
| A new thing the core needs from the device | the host contract (`docs/host-ports.md`) | supplying it in `web/js/io/ports.js`, and in each app |

Order of work:
1. If the backend needs something new, add it there first. The contract only grows, so nothing breaks.
2. Change the core and publish a release.
3. Raise the pinned version in the web app (`web/package.json`), and later in each app.

## Issues

File an issue in the repository where the work happens. One that spans several goes in voice-for-eyes.
