# Blackout: end-to-end build plan (#BuildHybridAI 2026)

## Context

`firebase-hybrid-ai-hackathon/` holds only docs: the hackathon brief (README, rules, requirements, judging) and the design doc for our entry, **Blackout** (`blackout.md`). Blackout is an emergency companion: an Android survivor app that keeps working offline on Gemini Nano 4, plus a Web/Chrome coordinator console that merges synced reports with the cloud model. No code, no Firebase project, no git repo yet.

This plan turns the design doc into an ordered, day-by-day build that one person can finish before the **fixed deadline: Mon Nov 30, 2:00 PM PT (Tue Dec 1, 3:00 AM GMT+5)**. Target submit: **Mon 10:00 AM PT (Mon 11:00 PM GMT+5)**.

Inputs: solo builder · Nano 4-capable phone ready · nothing set up yet (no Firebase CLI, Android Studio or adb on the Mac; system Java is 25).

The design doc (`blackout.md`) stays the product spec. This plan covers **order, files, gates and verification**, and records the changes below.

### Changes to the design doc

1. **F6 Help chat: `PREFER_IN_CLOUD`, not `PREFER_ON_DEVICE`.** With `PREFER_ON_DEVICE` and the model downloaded, chat never reaches the cloud, so the "badge flips to Cloud when back online" shot (§6.4, video 2:00) can't happen. `PREFER_IN_CLOUD` gives richer answers online and falls back to Nano offline. Android then uses three of the four modes and Web uses two, so all four are covered.
2. **Coordinator allow-list = `coordinators/{uid}` Firestore docs**, not emails written into the rules (that would put PII in a public repo). Judges get a test email/password account, added in the Firebase console, with its login in the Devpost testing instructions only.
3. **Status without a backend:** reports are written with `status: "received"`. The phone shows **queued** while `metadata.hasPendingWrites` is true, and **received** once the write syncs. No Cloud Function needed.
4. **Fewer dependencies:** Google code scanner (`play-services-code-scanner`) instead of CameraX + ML Kit for QR scanning; `TakePicturePreview` instead of CameraX for photos; `zxing:core` only to *draw* the QR code.
5. **Web App Check:** debug provider on localhost, **reCAPTCHA v3** on Firebase Hosting, so judges can use the live URL.

---

## Repo layout (one public monorepo, Apache-2.0)

```
blackout/
├── LICENSE                     Apache-2.0 (GitHub detects it in About)
├── README.md                   problem, value, architecture, per-feature inference mode, setup
├── .gitignore                  google-services.json, .env*, local.properties, build/, node_modules/
├── firebase.json / .firebaserc hosting (web/dist) + firestore rules
├── firestore.rules
├── shared/protocol_cards.json  single source of first-aid cards (8 cards, cited)
├── docs/                       blackout.md (moved here), architecture.png, screenshots
├── android/                    Gradle project, one :app module
│   └── app/src/main/java/app/blackout/
│       ├── MainActivity.kt     Compose NavHost + emergency-number button + connectivity banner
│       ├── Ai.kt               one model factory per feature, battery-aware option, inferenceSource badge
│       ├── Triage.kt           prompt, JSON parse/validate, DecisionTree fallback (same JSON shape)
│       ├── Sos.kt              packet build/parse (BLK1 format, ≤160 GSM-7)
│       ├── Reports.kt          Firestore writes/listeners, QR payload encode/decode
│       ├── Config.kt           Remote Config defaults (from shared/ via assets) + fetch
│       └── ui/                 Readiness, Triage, Card, Sos(SMS+QR), Photo, Chat, Relay screens
│   └── app/src/test/…          SosTest.kt, DecisionTreeTest.kt (plain JUnit)
└── web/                        Vite + vanilla TS
    ├── index.html
    └── src/
        ├── main.ts             auth, Firestore listeners (persistent cache), Leaflet map, UI
        ├── ai.ts               App Check + mergeModel (ONLY_IN_CLOUD) + briefModel (PREFER_IN_CLOUD)
        ├── cluster.ts          distance/time grouping (haversine)
        ├── cluster.test.ts     `node --test` (Node 24 runs TS directly)
        └── seed.ts             `?demo=seed`: writes demo reports (6 at one site, mixed languages)
```

Android reads `shared/` as an assets dir (`sourceSets["main"].assets.srcDirs("../../shared")`), so the offline default cards and the Remote Config value come from the same file. Paste the file into the Remote Config `protocol_cards_json` parameter once.

---

## Day 1: Thu Nov 26: setup + offline triage

**Start first (it runs in the background):** enroll the phone in the **AICore Developer Preview** and let Nano 4 download.

### Setup (~2 h)
- Install **Android Studio** and use its bundled JDK 21 for Gradle (AGP may not support the system Java 25). Install platform-tools (adb) and run `npm i -g firebase-tools` + `firebase login`.
- Firebase console: create project (Spark plan) → **AI Logic** with the Gemini Developer API → register the Android app (`app.blackout`) and the Web app → Auth: **Anonymous**, **Google**, **Email/Password** → **Firestore** (production mode) → **Remote Config** → **App Check**: debug provider (Android) and reCAPTCHA v3 (Web). Turn on enforcement for AI Logic and Firestore once both apps work.
- Check `gemini-3.8-flash` is **"billing not required"** on the models page. If not, pick the free Flash model listed there and put its name in the `cloud_model_name` RC key.
- Repo: `git init`, LICENSE, .gitignore, `gh repo create blackout --public`, push. **Push at least once a day.** Clone `FirebaseExtended/FriendlyMeals-Android` *outside* the repo as the reference for exact SDK calls (model status check / download, `OnDeviceConfig`).

### Android skeleton
- Compose app, minSdk 26. Pin exactly: `firebase-ai:18.2.0`, `firebase-ai-ondevice:16.0.0-beta08`, `firebase-appcheck-debug:20.1.0`, Firebase BoM for Auth/Firestore/Remote Config.
- `Application.onCreate`: Firebase init, App Check debug provider, anonymous sign-in. Register the logcat debug token in the console (**never commit it**).

### Spike: GO/NO-GO gate (do this before any UI)
One `ONLY_ON_DEVICE` `generateContent("say hi")` **in airplane mode** returns text with `inferenceSource == ON_DEVICE`.
- Pass → continue.
- Fail by end of day → switch to `OnDeviceModelOption.STABLE`, note it in the README (Firebase said older Nano through the AI Logic SDK is fine), continue.

### Features
- **F3 cards:** write `shared/protocol_cards.json`: 8 cards (severe bleeding, not breathing/CPR, shock, burns, fracture, crush/trapped, gas leak, smoke/fire). Fields: `id, title, steps[], do_not[], source, locale`. Steps paraphrased in your own words from one published guideline (e.g. IFRC First Aid Guidelines) and cited in `source`. `Config.kt`: defaults from assets, fetch + activate when online.
- **F2 triage (`ONLY_ON_DEVICE`):** `Triage.kt` builds the prompt from the answers so far + card IDs, asks for the JSON in §F2, then **validates in code** (known card IDs, enum urgency, options non-empty). On parse failure or when the model is unavailable → `DecisionTree` (hard-coded, same shape). Big-button UI → Card screen.
- **Badge:** small composable fed by `response.inferenceSource`, shown on every AI screen (`DecisionTree` shows "Offline rules").

**Day 1 done when:** airplane mode on → "I need help" → 3–5 questions → correct card shown, badge says **On-device**. Kill the model (or force a bad parse) → decision tree finishes the flow.

---

## Day 2: Fri Nov 27: SOS, offline queue, readiness, chat

- **F4 SOS (`ONLY_ON_DEVICE`):** model writes only the ≤60-char note; `Sos.kt` assembles `BLK1 #ID lat,lng ±acc HH:MMZ P I(C) T H: N: "note"`, truncates the note until the packet is ≤160 chars and GSM-7 only. Location: `FusedLocationProviderClient.getCurrentLocation` (works without data). `SosTest.kt`: round trip fields → packet → parse, worst-case length ≤160, non-GSM characters stripped.
- **SMS:** `Intent(ACTION_SENDTO, "smsto:<contacts>")` with the packet as body (no SMS permission needed).
- **Firestore offline queue (`Reports.kt`):** doc ID = full report ID (UUID); `set()` the §12 report shape with `status:"received"`, `createdAt` (client), `syncedAt: serverTimestamp()`, `inferenceSources`. Snapshot listener on own reports with `includeMetadataChanges` → show queued/received/assigned/resolved.
- **F1 readiness:** model status (`available` / `downloading %` / `downloadable` → start download / `unsupported`), cards version, location permission, emergency contacts (stored in DataStore or SharedPreferences), RC `emergency_number`. Green "Ready for blackout" badge. Permanent **Call {emergency_number}** button (`ACTION_DIAL`).
- **F6 chat (`PREFER_IN_CLOUD`):** single-turn prompts, each one carrying a short summary of the last few turns. Badge shows where it ran.
- **`firestore.rules` v1** (deploy with `firebase deploy --only firestore:rules`):
  ```
  function signedIn() { return request.auth != null; }
  function coord() { return signedIn() && exists(/databases/$(database)/documents/coordinators/$(request.auth.uid)); }
  match /reports/{id} {
    allow create: if signedIn() && (request.resource.data.ownerUid == request.auth.uid
                                 || request.resource.data.relayedBy == request.auth.uid);
    allow read:   if coord() || (signedIn() && resource.data.ownerUid == request.auth.uid);
    // owner re-sync after a relay; coordinators change status only
    allow update: if (signedIn() && resource.data.ownerUid == request.auth.uid
                      && !request.resource.data.diff(resource.data).affectedKeys().hasAny(['status','incidentId','relayedBy']))
                  || (coord() && request.resource.data.diff(resource.data).affectedKeys().hasOnly(['status','incidentId']));
  }
  match /incidents/{id} { allow read, write: if coord(); }
  match /briefs/{id}    { allow read, write: if coord(); }
  match /coordinators/{uid} { allow read: if signedIn() && request.auth.uid == uid; }
  ```
  Survivor writes use `SetOptions.merge()` so a later sync after a QR relay doesn't fail.

**Day 2 done when:** airplane on → triage → SOS packet ≤160 → SMS composer opens pre-filled → report shows **queued**. Airplane off → doc appears in the Firestore console and the phone shows **received**. Chat online = **Cloud**, offline = **On-device**. `./gradlew test` passes.

---

## Day 3: Sat Nov 28: Web console

- `npm create vite@latest web -- --template vanilla-ts`; add `firebase`, `leaflet`.
- **`ai.ts`:** `initializeApp`, App Check (`self.FIREBASE_APPCHECK_DEBUG_TOKEN = true` only when `import.meta.env.DEV`; `ReCaptchaV3Provider` otherwise), `getAI(app, { backend: new GoogleAIBackend() })`.
  - `mergeModel`: `mode: ONLY_IN_CLOUD`, JSON `responseSchema` for the §F9 shape.
  - `briefModel`: `mode: PREFER_IN_CLOUD`, `inCloudParams: { model }`.
  - Both read `cloud_model_name` from Remote Config (web SDK) with the model name as default.
- **Auth:** Google sign-in + email/password (judge account). If no `coordinators/{uid}` doc → "Not authorized" screen showing the uid to add.
- **`main.ts`:** `initializeFirestore(app, { localCache: persistentLocalCache() })` so the map survives the link going down. Live `onSnapshot` on reports + incidents → Leaflet markers (colored by urgency) + incident list sorted by priority with Assign / Resolve buttons (update `status` on the incident and its reports in one batch).
- **F9 merge:** `cluster.ts` groups unresolved reports within `cluster_radius_m` / `cluster_window_min`. One cloud call per group (prompt includes the reports' fields + notes, and asks for translation to English). Validate the JSON, then batch-write `incidents/{firstSortedReportId}` + set `incidentId` on its reports. Retry 429/503 with backoff (3 tries). Trigger: "Merge now" button + automatic every 5 new reports. `cluster.test.ts`: two near reports group together, a far one doesn't, an old one doesn't.
  `// ponytail: O(n²) grouping + full recompute on each merge; fine for demo scale, spatial index past a few thousand reports`
- **F10 brief:** top 5 incidents + needs → `briefModel` → `briefs/` doc + badge. Turn on the Chrome flag **"Gemma 4 for Built-in AI"** (desktop Chrome 139+) and confirm the on-device model is downloaded. Then turn Wi-Fi off → brief again → badge **On-device**.
- **`seed.ts`:** `?demo=seed` writes 6 reports around one point (mixed English/Urdu/Spanish notes) + 3 scattered ones, with the coordinator's uid as `ownerUid`.
- `firebase deploy --only hosting` → live URL. Add the Hosting domain to the reCAPTCHA v3 key.

**Day 3 done when:** hosted URL → sign in → seed → Merge → the 6 reports become **1 incident, priority 1**, with a reason. Assign → survivor phone shows **assigned**. Wi-Fi off → brief still generates on-device. `node --test web/src/cluster.test.ts` passes.

---

## Day 4: Sun Nov 29: remaining features, hardening, docs, raw footage

Timebox each feature to 2 h. **If over, cut it, in this order: F7 → F5 → F8 → F10 offline fallback.** Never cut: offline triage, SOS, sync, console merge.

- **F8 QR relay:** Show = `zxing:core` `QRCodeWriter` → full-screen bitmap of `{packet, reportId, ownerUid, triageSummary, hazards}` as compact JSON. Scan = `GmsBarcodeScanning.getClient(ctx).startScan()` → `set(reports/{reportId}, …, relayedBy = myUid, channel = "qr")`. Test needs any second Android phone (no Nano needed).
- **F5 photo (`PREFER_ON_DEVICE`):** `TakePicturePreview` → bitmap + text prompt → JSON `{tags: enum[], description}` → validate tags against the hazard enum → feeds into the SOS `H:` field. The photo itself is never uploaded.
- **F7 battery:** read `BatteryManager.BATTERY_PROPERTY_CAPACITY` when an AI screen opens; below `battery_fast_threshold` → build models with `PREVIEW_FAST`, show "Power-saver AI on".
- **Rules check:** in the console Rules Playground: anonymous user can't read another user's report; non-coordinator can't read incidents; relayer can create with `relayedBy == uid`; owner can't change `status`.
- **Polish:** high-contrast theme, big tap targets, content descriptions on icon buttons, disclaimer line on cards.
- **README:** problem → value → architecture diagram (export the §9 mermaid diagram) → per-feature inference mode table → setup (Firebase project, AI Logic, App Check debug token, AICore preview, Chrome flag, `coordinators` doc, `firebase deploy`) → testing instructions → disclosure of pre-existing code ("none; built Nov 26–30").
- **Release:** signed debug-provider APK on GitHub Releases, with a note that running it needs its debug token registered (judges may rely on the video).
- **Evening: record raw footage** on real devices, following the §17 shot list. Keep the badge visible in every AI shot; turn airplane mode on and off on camera.

**Day 4 done when:** the whole §17 story plays through once without cuts, and the README lets a fresh clone run both apps.

---

## Day 5: Mon Nov 30 (morning PT): ship

1. Edit to ≤3:00, English captions. The first 30 s must cover who it's for, the problem and the hybrid idea. Use no third-party logos. **Upload to YouTube by ~8 AM PT** (processing can take hours). Set it to Public.
2. Secrets scan:
   `git ls-files | grep -E 'google-services.json|\.env|local.properties'` must print nothing.
   `git log -p | grep -iE 'debug.?token|private_key|BEGIN PRIVATE'` must print nothing.
   (The web Firebase config and the reCAPTCHA site key are public by design.)
3. Check the repo About shows Apache-2.0.
4. Devpost form: platforms **Android + Web**; description (§20, updated for the F6 change); repo URL; video URL; hosted URL + judge login in the testing instructions only.
5. **Submit by 10 AM PT.** Make no commits after the deadline (they aren't evaluated).

---

## Verification (end-to-end acceptance run, Sunday night)

| # | Step | Expect |
|---|---|---|
| 1 | Fresh install, online | Readiness all green; Nano `available` |
| 2 | Airplane on → triage | Badge On-device; correct cited card |
| 3 | Photo → tags | On-device tags appear in the SOS `H:` field |
| 4 | SOS | Packet ≤160 chars; SMS composer pre-filled; report **queued** |
| 5 | Second phone scans the QR | Report in Firestore with `relayedBy`, no duplicate |
| 6 | Airplane off | Survivor's own write merges into the same doc; phone **received** |
| 7 | Chat online / offline | Cloud / On-device |
| 8 | Console seed → Merge | 1 incident, priority 1, translated title |
| 9 | Assign | Phone shows **assigned** within seconds |
| 10 | Laptop Wi-Fi off → brief | Badge On-device (Chrome built-in) |
| 11 | Battery below threshold | "Power-saver AI on", calls still work |
| 12 | `./gradlew test` + `node --test` | Green |

---

## Top risks

| Risk | Response |
|---|---|
| Day 1 spike fails | `STABLE` model option, say so honestly; the Chrome on-device demo still covers Nano 4 |
| SDK API names differ from the design doc | FriendlyMeals-Android and the official docs win; versions pinned |
| On-device JSON drifts | Code validation + decision tree; never trust the model's counts |
| Free-tier 429s during the console demo | Grouping keeps calls few; backoff; seed small |
| Solo time overrun | Daily "done when" gates; cut order fixed; video footage recorded Sunday, not Monday |
