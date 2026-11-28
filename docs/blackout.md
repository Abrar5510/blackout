# Blackout: an AI that keeps working when the network goes down

> #BuildHybridAI 2026 entry: design doc
> Platforms: **Android** (survivor app) + **Web/Chrome** (responder console) · Firebase AI Logic hybrid inference
> Deadline: **Mon Nov 30, 2:00 PM PT** (Dec 1, 3:00 AM GMT+5)

---

## 1. Summary

**Blackout** is an emergency companion for disasters.

- When the network fails, the phone's **on-device model** keeps helping people. It walks them through first aid and triage, and turns their situation into a short SOS message that fits in a text and can be handed to another phone.
- When the connection returns, every report queued on the phone syncs on its own.
- A **cloud model** then merges hundreds of scattered reports into a ranked incident map for responders.

**Pitch:** *Cloud AI fails exactly when you need it most. Blackout is built for the moment the network dies.*

---

## 2. The problem

1. **Networks fail first.** Earthquakes, floods, hurricanes and grid failures take down towers and overload mobile data. Phones keep working; the internet often doesn't.
2. **AI assistants vanish with the network.** Every popular assistant needs the cloud, so people lose access to guidance in the minutes that matter most.
3. **Responders drown in noise.** When connectivity returns, coordinators get a flood of duplicate, unstructured, multilingual messages ("help", "building down near the school") and sort them by hand.
4. **Lone survivors don't know what to report.** Panicked people leave out what matters: how many people, injuries, hazards, exact location.

There are two gaps: **guidance offline** and **structured information to responders**. One hybrid SDK covers both.

---

## 3. Users

| Persona | Context | What they need |
|---|---|---|
| **Survivor** | Phone working, no data or weak signal, scared, possibly injured or trapped | Calm step-by-step guidance; a way to call for help that actually gets through |
| **Volunteer responder** (community response team, neighbor with first-aid training) | Moving between sites, unreliable connection | Quick triage support, logging reports for others, relaying SOS messages |
| **Coordinator** (local emergency operations, NGO dispatcher) | Laptop at a command post, connection that comes and goes | One de-duplicated, ranked picture of what's happening and where |

Primary audience for the demo: **people in earthquake- and flood-prone areas, plus the community responders who serve them.**

---

## 4. Why hybrid is essential, not a fallback

Most entries will treat on-device inference as a backup. In Blackout, **each side does the job it's uniquely good at**:

| Job | Why on-device | Why cloud |
|---|---|---|
| Triage and first-aid guidance | Must work with **zero connectivity**; instant; free | — |
| SOS compression | Runs at the moment there's no network to call | — |
| Photo → hazard tags | Works offline; photos never leave the device | Better detail when online |
| Free-form help questions | Works offline | Richer answers when online (`PREFER_IN_CLOUD`) |
| Merging and ranking reports | — | Needs large context across **many** reports, a stronger model, and all the data in one place |
| Command-post briefing | Runs on the laptop if the post loses its link | Better quality when online (`PREFER_IN_CLOUD`) |

**Two hybrid ideas judges won't see elsewhere:**

1. **Battery-aware model choice.** Below a battery threshold, set in Remote Config, the app switches from the full on-device model (`PREVIEW`, Nano 4 Full) to the fast, lighter one (`PREVIEW_FAST`, Nano 4 Fast). In a disaster, battery life is survival time.
2. **QR relay.** A phone with no signal shows its SOS as a QR code. Any phone with signal scans it and uploads it for them. Hybrid reach across devices, with no Bluetooth mesh needed.

---

## 5. Product overview

```
┌───────────────────────────────┐          ┌──────────────────────────────────┐
│  BLACKOUT (Android)           │          │  BLACKOUT CONSOLE (Web/Chrome)   │
│  Survivor + volunteer app     │          │  Coordinator dashboard           │
│                               │          │                                  │
│  • Readiness check            │  sync    │  • Live incident map             │
│  • Guided triage (on-device)  │ ───────► │  • Merge + rank reports (cloud)  │
│  • First-aid cards (grounded) │ Firestore│  • Situation brief (hybrid)      │
│  • SOS packet → SMS / QR      │          │  • Report status updates         │
│  • Photo → hazard tags        │ ◄─────── │                                  │
│  • Help chat (hybrid)         │  status  │                                  │
│  • QR relay scanner           │          │                                  │
└───────────────────────────────┘          └──────────────────────────────────┘
```

---

## 6. User journeys

### 6.1 Before the disaster (online): "Readiness"
1. User installs the app and is signed in anonymously (no sign-up form).
2. The **readiness screen** checks and shows:
   - On-device model: `available` / `downloading x%` / `downloadable` (starts the download), or `unsupported` (warns that offline AI won't work on this phone)
   - Protocol cards cached (version from Remote Config)
   - Emergency contacts and local emergency number
3. A green "Ready for blackout" badge appears once everything is local.

> This follows the official guidance: check the model status at app start and download in the background so offline fallback works right away.

### 6.2 During: the network goes down
1. The connectivity banner turns red and the inference badge shows **On-device**.
2. User taps **"I need help"** and the **guided triage** starts:
   - Short questions with big buttons: *Is anyone injured? Is the person breathing? Heavy bleeding? Are you trapped? Smell gas? Fire?*
   - Each answer goes to the on-device model with the triage state so far. It returns structured JSON: the next question or a recommended action, an urgency level, and which protocol card to show.
3. The **first-aid card** appears (e.g. "Severe bleeding: apply direct pressure..."). The text comes from **verified cards cached on the device**. The model only picks and orders cards and fills in the specifics; it never writes medical steps.
4. Optional: user takes a **photo** of damage or an injury. The on-device model tags it (`structural_collapse`, `fire`, `flooding`, `injury_bleeding`...) as structured output.
5. The app builds the **SOS packet** (§10): GPS location (works without data), people, injuries, hazards, needs, and a free-text note squeezed into 160 characters by the on-device model.
6. User sends it by:
   - **SMS**: opens the phone's own messaging app with the packet pre-filled to emergency contacts or a local number. Text messages often get through when data doesn't.
   - **QR**: a full-screen QR code for any nearby phone with signal to scan (§11).
7. The full report (triage answers, tags, packet) is written to **Firestore while offline**, so it's queued on the device automatically.

### 6.3 Relay: a neighbor has signal
1. A neighbor or volunteer opens **Relay** and scans the survivor's QR code.
2. Their phone uploads the report to Firestore on the survivor's behalf, marked as relayed.

### 6.4 After: the connection returns
1. Firestore syncs all queued reports automatically.
2. The badge flips to **Cloud** for free-form help questions, which get richer answers.
3. The survivor sees the report status change from `queued` to `received`, then `responder assigned`, as the console updates it.

### 6.5 Command post: the coordinator
1. Reports stream onto the **live map** as phones reconnect or relay.
2. Every N new reports, or on demand, the console asks the **cloud model** to:
   - merge duplicates into **incidents** ("6 reports, same building collapse on Elm St"),
   - rank incidents by priority, giving reasons,
   - summarize needs (medical, rescue, fire, water).
3. A **situation brief** (top 5 incidents and resource needs) is generated with `PREFER_IN_CLOUD`. If the command post loses its link, it **falls back to Chrome's on-device model** and keeps working.
4. The coordinator marks incidents `assigned` / `resolved`, and the status syncs back to survivors' phones.

---

## 7. Feature specs

Each feature has its own model instance, because the configuration is fixed for the life of an instance. On-device inference handles **one prompt at a time (no chat)**, so all multi-step flows keep their state in the app and resend it with each prompt.

### F1. Readiness check (Android)
- Checks on-device model status at startup and starts the background download if needed.
- Shows a checklist: model, protocols, contacts, location permission.
- No AI call; part of the design and judges notice it.

### F2. Guided triage (Android): `ONLY_ON_DEVICE`
- **Input:** triage state (answers so far) + the latest answer + list of card IDs.
- **Output (structured JSON):**
  ```json
  {
    "next_question": "Is the person breathing normally?",
    "options": ["Yes", "No", "Not sure"],
    "urgency": "critical | urgent | stable",
    "protocol_card_ids": ["bleeding_severe", "shock"],
    "done": false
  }
  ```
- **Why on-device only:** must behave the same with or without a network; no answer should ever wait on the cloud.
- **Safety net:** if the model is unavailable, a **fixed decision tree** (same JSON shape) takes over. The triage flow never dead-ends.

### F3. First-aid cards (Android): no generation
- Cards stored in Remote Config (JSON) and cached for offline use.
- Each card: `id`, `title`, `steps[]`, `do_not[]`, `source`, `locale`.
- **Content must come from a reputable published first-aid guideline**, and each card shows its source. Never let the model write the steps.

### F4. SOS packet builder (Android): `ONLY_ON_DEVICE`
- **Input:** triage result, photo tags, GPS, the user's free-text note.
- **Output:** a compressed note of at most 60 characters plus the coded fields (§10).
- The code assembles the packet and checks it's ≤160 characters (GSM-7 safe); it doesn't trust the model to count.

### F5. Photo → hazard tags (Android): `PREFER_ON_DEVICE`
- On-device models accept **one image** with text on Android. Output is an enum list of hazard tags plus a one-line description.
- Online, it may use the cloud for a better description; offline, the photo never leaves the phone.

### F6. Help chat (Android): `PREFER_IN_CLOUD` (changed from `PREFER_ON_DEVICE` so the badge visibly flips to Cloud when back online)
- Free-form questions ("How do I purify water?", "Is it safe to go back inside after an aftershock?").
- Single-turn prompts that include a short summary of the conversation, since on-device can't do chat.
- The **badge** shows `ON_DEVICE` / `IN_CLOUD` using the response's `inferenceSource` field.

### F7. Battery-aware model choice (Android)
- `battery < battery_fast_threshold` (Remote Config, default 25%) → rebuild the on-device models with `OnDeviceModelOption.PREVIEW_FAST`, otherwise `PREVIEW`.
- The UI shows "Power-saver AI on".

### F8. QR relay (Android)
- **Show:** packet + report ID as a QR code.
- **Scan:** a phone with signal decodes the QR code and writes the report to Firestore with `relayedBy`.
- Duplicates are prevented by using the report ID as the Firestore document ID, so a second write is harmless.

### F9. Report merging and ranking (Web console): `ONLY_IN_CLOUD`
- **Step 1, plain code:** group reports by distance (e.g. within 150 m and 30 min) to keep prompts small. This simple grouping slows down past a few thousand reports; spatial indexing can come later if needed.
- **Step 2, cloud model:** for each group of candidate reports, return structured JSON:
  ```json
  {
    "incidents": [{
      "report_ids": ["r1","r4","r9"],
      "title": "Partial building collapse, 2 trapped",
      "priority": 1,
      "priority_reason": "Trapped persons + gas smell",
      "needs": ["extraction","medical","gas_shutoff"],
      "people_estimate": 5
    }]
  }
  ```
- Results are saved to `incidents/` so every coordinator sees the same picture.
- Reports in other languages are translated as part of the same prompt.

### F10. Situation brief (Web console): `PREFER_IN_CLOUD`
- Top incidents plus resource summary as a short text brief.
- Falls back to **Chrome's on-device model** when the command post is offline. This makes the web app properly hybrid too, which matters for Best Web/Chrome.

---

## 8. Inference strategy

| Feature | Platform | Mode | On-device model | Cloud model |
|---|---|---|---|---|
| F2 Triage | Android | `ONLY_ON_DEVICE` | Nano 4 (`PREVIEW` / `PREVIEW_FAST`) | — |
| F4 SOS compression | Android | `ONLY_ON_DEVICE` | Nano 4 | — |
| F5 Photo tags | Android | `PREFER_ON_DEVICE` | Nano 4 (image) | `gemini-3.8-flash` |
| F6 Help chat | Android | `PREFER_IN_CLOUD` | Nano 4 | `gemini-3.8-flash` |
| F9 Merge + rank | Web | `ONLY_IN_CLOUD` | — | `gemini-3.8-flash` |
| F10 Situation brief | Web | `PREFER_IN_CLOUD` | Chrome built-in (Nano) | `gemini-3.8-flash` |

Check each cloud model against the models list (https://firebase.google.com/docs/ai-logic/models) for "billing not required" before using it. Stay on the free tier unless you get a quota account.

**Model setup (Android, from the official docs):**
```kotlin
fun triageModel(fast: Boolean) = Firebase.ai(backend = GenerativeBackend.googleAI())
    .generativeModel(
        modelName = "gemini-3.8-flash", // cloud model name is required for PREFER_* / ONLY_IN_CLOUD
        onDeviceConfig = OnDeviceConfig(
            mode = InferenceMode.ONLY_ON_DEVICE,
            modelOption = if (fast) OnDeviceModelOption.PREVIEW_FAST else OnDeviceModelOption.PREVIEW
        )
    )

// after each call:
val source = result.response.inferenceSource // ON_DEVICE | IN_CLOUD → drives the badge
```

**Web (console):**
```js
const briefModel = getGenerativeModel(ai, {
  mode: InferenceMode.PREFER_IN_CLOUD,
  inCloudParams: { model: "gemini-3.8-flash" },
});
const res = await briefModel.generateContent(prompt);
badge(res.response.inferenceSource); // ON_DEVICE | IN_CLOUD
```

---

## 9. Architecture

```mermaid
flowchart LR
  subgraph Phone["Android: Blackout"]
    UI[Triage / SOS / Chat UI]
    OD[On-device model<br/>Nano 4 via ML Kit Prompt API]
    RC[(Remote Config cache<br/>protocol cards, thresholds)]
    FS1[(Firestore offline cache<br/>queued reports)]
    UI --> OD
    UI --> RC
    UI --> FS1
  end

  subgraph Relay["Neighbor phone"]
    QR[QR scanner] --> FS2[(Firestore)]
  end

  subgraph Firebase["Firebase"]
    AILogic[Firebase AI Logic<br/>+ App Check]
    Store[(Cloud Firestore)]
    Auth[Anonymous / Google Auth]
    Remote[Remote Config]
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
  Remote --> RC
  Store -- status updates --> FS1
```

**No backend server.** Both apps call Firebase AI Logic directly from the client, protected by App Check. That's less to build and less to break.

---

## 10. SOS packet format

A message that's readable by a person and parseable by code, ≤160 characters:

```
BLK1 #A7F3 28.61390,77.20900 ±15m 14:32Z P4 I2(1C) T1 H:GAS,FIR N:MED,EXT "2F stairs blocked, child w/ leg wound"
```

| Field | Meaning |
|---|---|
| `BLK1` | Format version |
| `#A7F3` | Short report ID (also the Firestore document ID suffix) |
| `lat,lng ±acc` | GPS position; works without data |
| `14:32Z` | Time (UTC) |
| `P4` | People at the location |
| `I2(1C)` | Injured: 2, of which 1 critical |
| `T1` | Trapped: 1 |
| `H:` | Hazards: `GAS`, `FIR`, `FLD`, `COL`, `ELE`, `CHM` |
| `N:` | Needs: `MED`, `EXT` (extraction), `H2O`, `SHL`, `EVA` |
| `"..."` | On-device compressed note (≤60 characters) |

The code builds this from structured fields; the model only writes the note. A unit test checks the round trip (fields → packet → parse back) and the ≤160-character limit.

---

## 11. QR relay

- The QR code carries the SOS packet, the full report ID and a small JSON block (triage summary, hazard tags).
- The scanner (ML Kit barcode scanning) parses it and writes `reports/{reportId}` with `relayedBy: <scannerUid>`, `channel: "qr"`.
- Using the report ID as the document ID means scanning twice, or the survivor syncing later, never creates duplicates.

---

## 12. Data model

### Firestore
```
reports/{reportId}
  ownerUid, createdAt, syncedAt, channel: "app" | "qr" | "sms_manual"
  relayedBy?: uid
  location: { lat, lng, accuracyM }
  people, injured, critical, trapped
  hazards: ["GAS","FIR"], needs: ["MED","EXT"]
  note, photoTags[], triageSummary
  inferenceSources: { triage: "ON_DEVICE", sos: "ON_DEVICE", photo: "IN_CLOUD" }
  status: "queued" | "received" | "assigned" | "resolved"
  incidentId?

incidents/{incidentId}
  reportIds[], title, priority, priorityReason, needs[], peopleEstimate
  centroid: { lat, lng }, updatedAt, status, assignedTo?

briefs/{briefId}
  text, createdAt, inferenceSource
```

### Remote Config keys
| Key | Example |
|---|---|
| `protocol_cards_json` | Verified first-aid cards (with sources) |
| `protocol_cards_version` | `3` |
| `battery_fast_threshold` | `25` |
| `cluster_radius_m` / `cluster_window_min` | `150` / `30` |
| `emergency_number` | Per region, e.g. `112` |
| `cloud_model_name` | `gemini-3.8-flash` (switch without shipping a new app version) |

### Security rules (outline)
- `reports`: any signed-in user can **create**; owners can read their own; **relayers** can create with `relayedBy == request.auth.uid`; only **coordinators** (allow-list or custom claim) can read all and update `status`/`incidentId`.
- `incidents`, `briefs`: coordinators only.

---

## 13. Firebase products used

| Product | Role |
|---|---|
| **Firebase AI Logic** | All inference, with four configurations across two platforms |
| **App Check** | Required; debug provider for development (never commit the debug token) |
| **Authentication** | Anonymous for survivors (works offline once signed in); Google sign-in plus allow-list for coordinators |
| **Cloud Firestore** | Offline queue (built-in caching) and live sync to the console |
| **Remote Config** | Protocol cards, thresholds, model name, emergency number; cached for offline use |

---

## 14. Safety and privacy

- **Never replace emergency services.** A permanent "Call {emergency_number}" button. The app adds information; it doesn't take the place of a call.
- **Grounded medical content.** The model chooses and orders verified cards; it never writes treatment steps.
- **Fixed decision tree as backup** if on-device AI is unavailable.
- **Photos stay local by default**; only tags are synced.
- **Data minimization:** reports contain location and situation data, no names or phone numbers.
- **No secrets in the repo:** no App Check debug tokens, service-account keys, `google-services.json` with sensitive settings, or `.env`. Document setup in the README instead.

---

## 15. Tech stack

**Android**
- Kotlin + Jetpack Compose, minSdk **26** (required by `firebase-ai-ondevice`)
- `com.google.firebase:firebase-ai:18.2.0`
- `com.google.firebase:firebase-ai-ondevice:16.0.0-beta08` (not in the BoM yet)
- `com.google.firebase:firebase-appcheck-debug:20.1.0`
- Firestore, Auth, Remote Config (BoM)
- ML Kit barcode scanning, CameraX, Fused Location
- Device: a Nano 4-capable phone enrolled in the **AICore Developer Preview** (required for `PREVIEW` / `PREVIEW_FAST`)

**Web console**
- Vite + vanilla TS or React; `firebase` JS SDK ≥ v13 (`firebase/ai`)
- Map: Leaflet + OpenStreetMap tiles
- On-device fallback needs **desktop Chrome 139+** with the Prompt API / "Gemma 4 for Built-in AI" flag enabled
- Hosting: Firebase Hosting (gives judges a live URL)

---

## 16. How it scores on each judging criterion

| Criterion (1–5 each) | How Blackout earns a 5 |
|---|---|
| **Technological Implementation** | Four inference modes across two platforms, each with a stated reason. Uses `inferenceSource` for a live badge. Battery-aware model choice. Structured output for triage, tags and merging. Distance grouping before the model call. Firestore offline queue with automatic sync. Firebase products working together, not bolted on. |
| **Design** | A full loop from readiness to blackout to relay to sync to response. Calm, high-contrast emergency UI with big buttons. Readiness screen. Status flows back to the survivor. |
| **Potential Impact** | A specific audience (people in disaster zones and community responders) facing a real, well-understood failure (networks go down in disasters). The demo shows the problem being solved, not just described. |
| **Quality of the Idea** | Treats the network failing as the main design condition. QR relay and battery-aware models show real understanding of the problem. |

**Multi-platform:** Android (on-device Nano 4) + Web (Chrome on-device fallback + cloud), so it's eligible for **Best Android**, **Best Web/Chrome** and gets the multi-platform consideration for the Grand Prize.

---

## 17. Demo video script (≤3:00)

| Time | Shot | Voiceover / on-screen text |
|---|---|---|
| 0:00–0:15 | Black screen, then a "No service" icon | "When disaster strikes, the network dies first. And every AI assistant dies with it." |
| 0:15–0:30 | Title card + phone and laptop | "Blackout keeps helping people when the network fails, using Firebase AI Logic hybrid inference on Android and the web." |
| 0:30–0:45 | Readiness screen, all green | "Before disaster: the model and verified first-aid protocols are downloaded." |
| 0:45–1:25 | **Airplane mode on, on camera.** Triage: injured → bleeding → card. Badge: **On-device** | "No network. Triage runs entirely on the phone with Gemini Nano 4. Medical steps come from verified protocols, never invented." |
| 1:25–1:45 | Photo of debris → tags; SOS packet appears; SMS composer opens | "A photo becomes hazard tags, still offline. The whole situation fits in one text message." |
| 1:45–2:00 | Second phone scans the QR code; "Relayed" | "No signal at all? Any nearby phone can carry your SOS." |
| 2:00–2:30 | **Airplane mode off.** Reports sync; console map fills in; cloud merges 6 reports into 1 incident, priority 1 | "Back online: reports sync on their own, and the cloud merges the noise into ranked incidents." |
| 2:30–2:45 | Console brief; laptop goes offline; badge flips to Chrome on-device | "Even the command post keeps working offline." |
| 2:45–3:00 | Architecture diagram + closing card | "On-device when it matters, cloud when it helps. Blackout." |

Record on real devices and keep the inference badge visible in every AI shot.

---

## 18. Build plan (Nov 26 → Nov 30)

| Day | Date | Deliverables |
|---|---|---|
| **1** | Thu Nov 26 | Firebase project, AI Logic, App Check debug, anonymous Auth. Android skeleton (Compose). Enroll the device in the AICore preview. F2 triage on-device with structured output plus fixed decision tree. F3 cards from Remote Config. Badge. |
| **2** | Fri Nov 27 | F4 SOS packet and its unit test. SMS composer. Firestore offline write and sync. F1 readiness screen. F6 help chat. |
| **3** | Sat Nov 28 | Web console: Firebase Hosting, Google sign-in, live map, F9 grouping and cloud merging, F10 brief with Chrome fallback. Status sync back to the phone. |
| **4** | Sun Nov 29 | F8 QR relay, F5 photo tags, F7 battery mode. Security rules. UI polish. README with setup and architecture, Apache-2.0 license. |
| **5** | Mon Nov 30 (AM PT) | Record and edit the video, upload to YouTube early, write the submission text, **submit by ~10 AM PT** with buffer. |

**Order to cut if behind:** F7 → F5 → F8 → F10's offline fallback. **Never cut:** triage offline, SOS, sync, console merging. That's the core loop.

---

## 19. Submission checklist

- [ ] Public GitHub repo, **Apache-2.0** license visible in About
- [ ] README: problem, value, architecture diagram, how hybrid is used per feature, setup steps (create Firebase project, enable AI Logic, App Check debug token, AICore preview, Chrome flags)
- [ ] Firebase AI Logic visibly imported **and called** in both apps
- [ ] No secrets committed (check `.gitignore` for `google-services.json` if needed, `.env`, debug tokens)
- [ ] YouTube video ≤3:00, public, English
- [ ] Console hosted on Firebase Hosting (live URL for judges); APK link or test instructions for Android
- [ ] Platforms selected: **Android** + **Web**
- [ ] Description text (draft below)

---

## 20. Submission description (draft)

> **Blackout** is an emergency companion that keeps working when the network fails, the exact moment cloud-only AI disappears.
>
> **How we use Firebase AI Logic:** each feature uses the inference mode that suits it. Guided triage and SOS compression run `ONLY_ON_DEVICE` on Gemini Nano 4 so they behave the same with zero connectivity. Photo hazard tagging uses `PREFER_ON_DEVICE` so the photo stays on the phone, and help chat uses `PREFER_IN_CLOUD`: richer answers online, Nano 4 when offline. The coordinator console merges and ranks reports with `ONLY_IN_CLOUD` (large context across many reports), and generates situation briefs with `PREFER_IN_CLOUD`, falling back to Chrome's built-in model if the command post loses its link. A live badge reads `inferenceSource` so users always know where their AI ran. On low battery the app switches to Nano 4 Fast to save power.
>
> **Features:** readiness check · grounded first-aid triage · 160-character SOS over SMS · QR relay through nearby phones · offline report queue with automatic sync (Firestore) · cloud report merging into a live incident map · situation briefs.
>
> **Also uses:** App Check, Authentication, Cloud Firestore (offline storage), Remote Config (protocol cards, thresholds, model name).
>
> **Value:** survivors get help without a network; responders get one ranked picture instead of hundreds of duplicate messages.

---

## 21. Risks and mitigations

| Risk | Mitigation |
|---|---|
| No Nano 4-capable phone, or AICore preview enrollment is slow | Check today. Fall back to `STABLE` (Nano 3/2) and say so honestly. Firebase confirmed older Nano is fine if accessed through the AI Logic SDK. Chrome desktop on-device as a second on-device demo. |
| On-device model not downloaded during demo | Readiness screen; download the day before; record that step. |
| On-device handles one prompt at a time, with a limited context window | Keep triage state short; summarize the conversation into each prompt. |
| Structured output differs between on-device and cloud | Validate JSON in code; fall back to the decision tree when it fails to parse. |
| Free-tier rate limits on console merging | Group by distance first (fewer, smaller calls); retry with backoff on 429/503. |
| Experimental hybrid SDK changes | Pin exact versions (§15). |
| Medical liability perception | Verified, cited cards only; permanent emergency-number button; disclaimer. |
| Time | Strict cut order (§18). Submit Monday morning PT, not at the deadline. |

---

## 22. Stretch goals (after the deadline, or if far ahead)

- iOS version with Apple Foundation Models (all three platforms).
- SMS gateway intake so the console can read text-message SOS packets directly.
- Phone-to-phone mesh via Nearby Connections (Bluetooth/Wi-Fi Direct).
- Offline map tiles for the survivor app.
- Multilingual triage UI.
