# Devpost submission: Blackout

Paste each section into the matching Devpost field.

---

## Project name

Blackout

## Elevator pitch (tagline, 200 chars max)

An emergency companion whose AI keeps working when the network dies: Gemini Nano guides survivors offline, and Gemini in the cloud turns their reports into a ranked map for responders.

## Platforms

Android, Web/Chrome

## Built with

firebase-ai-logic, gemini, gemini-nano, firebase-app-check, cloud-firestore, firebase-authentication, firebase-remote-config, firebase-hosting, kotlin, jetpack-compose, typescript, vite, leaflet, openstreetmap

## Try it out (links)

- Live responder console: https://blackout-a0bf5.web.app
- Code (Apache-2.0): https://github.com/Abrar5510/blackout
- Demo video: [paste your YouTube link]

---

## About the project (story)

### Inspiration

In an earthquake or a flood, the cell network is the first thing to fail. Phones keep working, but every popular AI assistant needs the cloud, so help disappears in the minutes that matter most. When signal comes back, responders get the opposite problem: a flood of duplicate, vague, multilingual messages that they sort by hand.

Two gaps, guidance while offline and structured information for responders, are exactly what hybrid inference is for. Blackout is built for the moment the network dies.

### What it does

**Blackout (Android), for survivors and volunteers**
- **Guided triage, offline.** "I need help" starts 3–6 big-button questions chosen by the phone's own model (`ONLY_ON_DEVICE`).
- **Verified first aid.** Answers pick a cited first-aid card. The model chooses the card; it never writes medical steps.
- **SOS that fits in one text.** Code builds a packet of 160 characters or fewer (people, injuries, trapped, hazards, needs, location). It goes out as an SMS, or as a **QR code** that any neighbour with signal can scan and relay.
- **Offline queue.** Reports wait in Firestore's offline cache and sync on their own when the network returns.
- **Photo → hazard tags** (`PREFER_ON_DEVICE`: the photo stays on the phone) and a **help chat** (`PREFER_IN_CLOUD`, Nano when offline).
- A permanent **Call 112** button on every screen (the number comes from Remote Config). Blackout adds information; it never replaces emergency services.

**Blackout Console (Web), for coordinators**
- **Live map** of incoming reports.
- **Merge + rank** (`ONLY_IN_CLOUD`): code groups reports by distance and time, then one Gemini request merges duplicates, translates Urdu and Spanish, and ranks incidents P1–P5 with structured JSON output. In our demo, 9 reports (six about one collapse, in three languages) became 6 ranked incidents in about 7 seconds.
- **Situation brief** (`PREFER_IN_CLOUD`), with Chrome's built-in model as the fallback if the command post loses its link.
- **Assign / resolve.** The survivor's phone shows "assigned" within seconds.

### How we built it: Firebase AI Logic

Each feature uses the inference mode that suits it, and all four modes are used:

| Feature | Platform | Mode | Why |
|---|---|---|---|
| Guided triage | Android | `ONLY_ON_DEVICE` | Must behave the same with zero connectivity |
| SOS note compression | Android | `ONLY_ON_DEVICE` | Runs exactly when there is no network |
| Photo → hazard tags | Android | `PREFER_ON_DEVICE` | The photo never leaves the phone |
| Help chat | Android | `PREFER_IN_CLOUD` | Richer online, Nano offline |
| Merge + rank reports | Web | `ONLY_IN_CLOUD` | Large context across many reports |
| Situation brief | Web | `PREFER_IN_CLOUD` | Chrome's built-in model as fallback |

- Every AI result shows a badge read from the response's `inferenceSource`, so people always see where their AI ran.
- **Battery-aware model choice:** below a Remote Config threshold the phone switches from Nano 4 (`PREVIEW`) to Nano 4 Fast (`PREVIEW_FAST`). In a disaster, battery life is survival time. Phones without the Nano 4 preview use their stable Gemini Nano.
- **App Check** protects every call: reCAPTCHA Enterprise on the web and the debug provider on Android test builds.
- **Cloud Firestore** is the offline queue and live sync, **Authentication** is anonymous for survivors and an allow-list for coordinators, and **Remote Config** holds first-aid cards, thresholds, the cloud model name and the emergency number.
- There is no backend server. Both apps call Firebase AI Logic directly.

Stack: Kotlin + Jetpack Compose (Android), TypeScript + Vite + Leaflet/OpenStreetMap (web), Firebase Hosting.

### Model output is never trusted blindly

- Triage JSON is validated in code (known card IDs, urgency enum, non-empty options). If the model is missing or returns bad JSON, a fixed decision tree takes over.
- The SOS packet is assembled and length-checked by code, not by the model.
- Merge results are checked so no report goes missing. If the cloud is unreachable, code groups and ranks instead.

### Challenges we ran into

- **Free-tier limits.** Merging one area group per request ran into the 5-requests-per-minute limit. Sending every group in one structured request fixed it and made the merge faster.
- **An overloaded model.** One cloud model hung for minutes. Because the model name lives in Remote Config, we switched models without shipping an app, and added a timeout so the rule-based fallback runs instead of a spinner.
- **Testing "offline" honestly.** Airplane mode on Samsung phones keeps Wi-Fi on, so our first offline test wasn't offline. We now turn off Wi-Fi and data separately.
- **Phones without Nano 4.** Our test phone (Galaxy S24 FE) has no on-device Gemini Nano. The app detects this, tries the stable model, and otherwise falls back to its decision tree, with the badge saying so.

### Accomplishments we're proud of

- An end-to-end test on a real phone: an offline triage → critical first-aid card → SOS packet queued with no network → automatic sync on reconnect → merged on the console → assigned → "assigned" on the phone.
- Hybrid where each side does what only it can do, rather than on-device as a backup.
- A safety design where the model never writes medical instructions.

### What we learned

On-device and cloud models aren't a fallback pair. They're two different tools for two moments of the same disaster. Designing per feature ("what must work with zero signal?") gave a much clearer product than one global setting.

### What's next for Blackout

- Bluetooth hand-off between nearby phones, in addition to the QR relay.
- First-aid cards in more languages, reviewed by medical volunteers.
- Pilots with community emergency response teams in earthquake- and flood-prone areas.

---

## Testing instructions (for judges)

**Responder console (web):** https://blackout-a0bf5.web.app
1. Sign in with the judge account: email `[judge email]`, password `[judge password]`.
2. Click **Seed demo reports** (adds 9 sample reports; six describe one building collapse in English, Urdu and Spanish).
3. Click **Merge reports (cloud)**. About 7 seconds later, the reports become ranked incidents with cloud-written titles and translations.
4. Click **Situation brief** for a cloud-written summary (badge: Cloud).
5. Click **Assign** or **Resolve** on an incident.

**Android app:** build from the repo (`android/`, see the README). App Check uses the debug provider in test builds: register the debug token printed in Logcat in Firebase console › App Check. On-device features need a phone with Gemini Nano (e.g. Pixel 9 or later); other phones use the built-in decision tree, labelled "Offline rules".

---

## Disclosure

Built during the submission period (Nov 11 – Nov 30, 2026). No pre-existing app. Open-source libraries: Firebase SDKs, Jetpack Compose, ZXing (draws the QR), Google code scanner (scans it), Leaflet, OpenStreetMap tiles. Built with help from an AI coding assistant (Claude Code). All AI inference in the app runs through Firebase AI Logic.
