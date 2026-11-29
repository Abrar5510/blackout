# Blackout: an AI that keeps working when the network goes down

[![CI](https://github.com/Abrar5510/blackout/actions/workflows/ci.yml/badge.svg)](https://github.com/Abrar5510/blackout/actions/workflows/ci.yml)
[![License: Apache-2.0](https://img.shields.io/badge/license-Apache--2.0-blue.svg)](LICENSE)
![Platforms](https://img.shields.io/badge/platforms-Android%20%7C%20Web%2FChrome-black)
![Firebase AI Logic](https://img.shields.io/badge/Firebase%20AI%20Logic-hybrid%20inference-orange)

> #BuildHybridAI 2026 entry · **Android** (survivor app) + **Web/Chrome** (responder console) · Firebase AI Logic hybrid inference

**Cloud AI fails exactly when you need it most. Blackout is built for the moment the network dies.**

- When the network fails, the phone's **on-device model (Gemini Nano 4)** walks people through first-aid triage and squeezes their situation into a 160-character SOS that fits in one text message, or a QR code another phone can relay.
- Every report is queued on the phone and **syncs on its own** when the connection returns.
- A **cloud model** merges hundreds of scattered, duplicate, multilingual reports into a **ranked incident map** for responders.

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/android-triage.jpg" width="200" alt="Triage question with an Offline rules badge"><br><sub>Triage, no network</sub></td>
    <td align="center"><img src="docs/screenshots/android-card.jpg" width="200" alt="Severe bleeding first-aid card, urgency critical"><br><sub>Cited first-aid card</sub></td>
    <td align="center"><img src="docs/screenshots/android-sos.jpg" width="200" alt="160-character SOS packet and relay QR code"><br><sub>SMS packet + relay QR</sub></td>
  </tr>
  <tr>
    <td colspan="3" align="center"><img src="docs/screenshots/console-merged.jpg" width="640" alt="Responder console: 9 reports merged into 4 ranked incidents on a map"><br><sub>Responder console: 9 reports, 6 of them about one collapse, become 4 ranked incidents</sub></td>
  </tr>
</table>

<sub>Screenshots are from an Android emulator without Gemini Nano (so triage shows the <b>Offline rules</b> fallback) and the console running on the local Firebase emulators.</sub>

## How it works

1. **Before** (online): the readiness screen downloads the on-device model and caches first-aid cards, location permission and emergency contacts.
2. **During** (offline): "I need help" → 3–6 big-button questions run **on-device** → verified first-aid cards → an SOS packet built by code, sent by SMS or shown as a QR code for a neighbour to relay.
3. **After** (back online): queued reports sync on their own. The console groups them by distance and time, the **cloud model** merges duplicates (translating Urdu/Spanish/…) and ranks them, and coordinators **assign** incidents. The survivor's phone shows *assigned* within seconds.

Full design: [docs/blackout.md](docs/blackout.md) · build plan: [docs/build-plan.md](docs/build-plan.md).

## How Firebase AI Logic is used

Each feature uses the inference mode that suits it. All four modes are used across the two platforms.

| Feature | Platform | Mode | Why |
|---|---|---|---|
| Guided triage | Android | `ONLY_ON_DEVICE` | Must behave the same with zero connectivity. A fixed decision tree takes over if the model is missing or returns bad JSON. |
| SOS note compression | Android | `ONLY_ON_DEVICE` | Runs at the moment there's no network. Code (not the model) assembles the packet and enforces ≤160 GSM-7 characters. |
| Photo → hazard tags | Android | `PREFER_ON_DEVICE` | The photo never leaves the phone; cloud only if the phone has no on-device model. |
| Help chat | Android | `PREFER_IN_CLOUD` | Richer answers online; falls back to Nano offline. |
| Merge + rank reports | Web | `ONLY_IN_CLOUD` | Needs a large context across many reports and a stronger model. Structured JSON output. If the cloud is unreachable, code groups and ranks instead. |
| Situation brief | Web | `PREFER_IN_CLOUD` | Falls back to Chrome's built-in model if the command post loses its link. |

Every AI result shows a badge read from the response's `inferenceSource`, so users always see where their AI ran. On low battery (threshold in Remote Config) the phone switches from Nano 4 (`PREVIEW`) to Nano 4 Fast (`PREVIEW_FAST`).

Code: [`android/.../Ai.kt`](android/app/src/main/java/app/blackout/Ai.kt) · [`web/src/ai.ts`](web/src/ai.ts)

**Model output is never trusted blindly.** Triage JSON is validated in code (known card IDs, enum urgency, non-empty options) and replaced by a decision tree when it fails. The SOS packet is assembled and length-checked by code. Merge results are checked so no report goes missing.

**Safety:** first-aid steps come only from verified, cited cards ([shared/protocol_cards.json](shared/protocol_cards.json)). The model picks cards; it never writes medical steps. A permanent "Call {emergency number}" button is always on screen.

**Also uses:** App Check · Authentication (anonymous for survivors, Google/email for coordinators) · Cloud Firestore (offline queue + live sync) · Remote Config (first-aid cards, thresholds, model name, emergency number).

## Architecture

```mermaid
flowchart LR
  subgraph Phone["Android: Blackout"]
    UI[Triage / SOS / Chat UI]
    OD[On-device model<br/>Gemini Nano 4]
    RC[(Remote Config cache<br/>cards, thresholds)]
    FS1[(Firestore offline cache<br/>queued reports)]
    UI --> OD
    UI --> RC
    UI --> FS1
  end
  subgraph Relay["Neighbour phone"]
    QR[QR scanner] --> FS2[(Firestore)]
  end
  subgraph Firebase["Firebase"]
    AILogic[Firebase AI Logic<br/>+ App Check]
    Store[(Cloud Firestore)]
  end
  subgraph Console["Web: Blackout Console"]
    Map[Live map]
    Rank[Merge + rank]
    Brief[Situation brief]
    Chrome[Chrome built-in model]
  end
  UI -- SOS as QR --> QR
  UI -- SOS via SMS --> SMS((Emergency contacts))
  FS1 -- auto-sync when online --> Store
  FS2 --> Store
  UI -- PREFER_* when online --> AILogic
  Store --> Map
  Map --> Rank -- ONLY_IN_CLOUD --> AILogic
  Rank --> Store
  Brief -- PREFER_IN_CLOUD --> AILogic
  Brief -. offline fallback .-> Chrome
  Store -- status updates --> FS1
```

No backend server: both apps call Firebase AI Logic directly, protected by App Check.

**The SOS packet** (one SMS, readable by people and parseable by code):

```
BLK1 #A7F3 28.61390,77.20900(15m) 14:32Z P4 I2(1C) T1 H:GAS,COL N:MED,EXT "2F stairs blocked"
      id   location (accuracy)   time   people injured(critical) trapped hazards needs  note
```

## Try the console in 2 minutes (no Firebase project needed)

Needs Node 24, Java 21+ and `npm i -g firebase-tools`.

```bash
./scripts/emulator.sh
```

```bash
cd web && npm install && npm run dev
```

Open <http://localhost:5173/?emulator&demo=seed>, sign in with the local demo coordinator printed by the script, and click **Seed demo reports**. The 6 reports about one building collapse become a single P1 incident. Without a real project the AI calls can't run, so the console shows its rule-based fallback; with a project (below) the cloud model writes titles, translations and priority reasons.

## Repo layout

```
android/          Kotlin + Jetpack Compose survivor app (minSdk 26)
  app/src/main/java/app/blackout/
    Ai.kt           one model per feature/inference mode, battery-aware, inferenceSource badge
    Triage.kt       on-device prompt + JSON validation + DecisionTree fallback
    Sos.kt          BLK1 packet build/parse (≤160 GSM-7)
    Reports.kt      Firestore offline queue, status listener, QR relay
    Config.kt       Remote Config with offline defaults from shared/
    ui/Screens.kt   readiness, triage, cards, SOS, chat, relay
  app/src/test/     JUnit: decision tree, SOS packet, triage JSON parsing
web/              Vite + TypeScript coordinator console (Leaflet map)
  src/ai.ts         App Check, merge model (ONLY_IN_CLOUD), brief model (PREFER_IN_CLOUD)
  src/main.ts       auth, live map, merge/rank, assign/resolve, brief
  src/cluster.ts    distance/time grouping (+ cluster.test.ts)
  src/rules.test.ts Firestore security rules tests (emulator)
shared/           protocol_cards.json: first-aid cards (offline default + Remote Config value)
scripts/          emulator.sh: local Auth/Firestore emulators + demo coordinator
firestore.rules   survivors own their reports; coordinators allow-listed by uid
```

## Tests

| What | Command | Count |
|---|---|---|
| Android unit tests (decision tree, SOS packet, triage JSON) | `cd android && ./gradlew testDebugUnitTest` | 15 |
| Report clustering | `cd web && npm test` | 3 |
| Firestore security rules (emulator) | `cd web && npm run test:rules` | 7 |
| Console type-check + production build | `cd web && npm run build` | n/a |

All of these run in [CI](.github/workflows/ci.yml) on every push.

## Full setup

### 1. Firebase project
1. Create a Firebase project. Enable **Firebase AI Logic** with the **Gemini Developer API**.
2. Register an **Android app** (`app.blackout`) and a **Web app**.
3. **Authentication:** enable Anonymous, Google and Email/Password.
4. **Firestore:** create a database, put your project ID in `.firebaserc`, and run `firebase deploy --only firestore:rules`.
5. **Remote Config:** optional. Parameters `protocol_cards_json` (contents of `shared/protocol_cards.json`), `battery_fast_threshold` (25), `emergency_number` (112), `cloud_model_name`, `cluster_radius_m` (150), `cluster_window_min` (30). The apps ship with these defaults.
6. **App Check:** Android uses the debug provider; Web uses reCAPTCHA Enterprise / Fraud Defense (create a score-based site key for your Hosting domains and `localhost`, then register it under App Check > Fraud Defense). Enforce App Check for AI Logic and Firestore.
7. Check the models page and use a cloud model marked "billing not required" (default `gemini-3.8-flash`; change it with `cloud_model_name`).

### 2. Android app
1. Phone: best on a Gemini Nano 4-capable device (Pixel 10/11, Galaxy S26+, …) enrolled in the **AICore Developer Preview**. Phones with the regular Gemini Nano (e.g. Galaxy S24 series) use it automatically (`OnDeviceModelOption.STABLE`). On other phones and emulators the app still works, with triage on the offline decision tree.
2. Download `google-services.json` from the Firebase console into `android/app/` (it is git-ignored).
3. Open `android/` in Android Studio (or run `./gradlew installDebug` with JDK 21+) and run on the phone.
4. On first run, copy the **App Check debug token** from logcat (`DebugAppCheckProvider`) into Firebase console > App Check > Manage debug tokens. Never commit it.
5. Open the app once **with network** (anonymous sign-in), tap **Download on-device model** if offered, allow location and add an emergency contact. The screen turns to **✅ Ready for blackout**.

### 3. Web console
1. Fill `web/src/firebase-config.ts` with your web app config and reCAPTCHA site key (both public by design).
2. `cd web && npm install && npm run dev`. On first load, register the App Check debug token printed in the browser console.
3. Sign in, then create a Firestore document `coordinators/{your uid}` (the console shows your uid) to get access.
4. On-device fallback for the brief: desktop Chrome 139+, enable **"Gemma 4 for Built-in AI"** in `chrome://flags`.
5. Demo data: open `/?demo=seed` and click **Seed demo reports**.
6. Deploy: `firebase deploy --only hosting`.

## Testing instructions (judges)

- **Web console:** hosted URL and a coordinator test login are in the Devpost testing instructions. Open `/?demo=seed` to load demo reports, then **Merge reports** and **Situation brief**.
- **Android:** needs a Nano 4 phone with the AICore Developer Preview for on-device inference; build from source as above. The demo video shows the full offline flow.

## Disclosure

Built from scratch for #BuildHybridAI between Nov 26 and Nov 30, 2026. Gradle wrapper and dependency versions follow the official [FriendlyMeals-Android](https://github.com/FirebaseExtended/FriendlyMeals-Android) sample. First-aid card text is paraphrased from the IFRC International First Aid, Resuscitation and Education Guidelines (2020) and Ready.gov (FEMA) guidance, as cited on each card. Blackout gives general first-aid information and is not a substitute for emergency services.

## License

[Apache-2.0](LICENSE)
