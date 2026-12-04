# Resources

Source: https://firebasehybridaihackathon.devpost.com/resources

## Build Session (recording)

Cynthia Jiang (Firebase) builds a hybrid app live with Firebase AI Logic: on-device first, cloud fallback. About 30 min code walkthrough + 15 min Q&A. Beginner to intermediate.
- Recording: https://youtu.be/lEsZMYkftiU
- Android sample code: https://github.com/FirebaseExtended/FriendlyMeals-Android (iOS/web samples "to be added")

## Inspiration

- Finnish IT and Jojo Apps (AI Logic text-to-speech): https://firebase.blog/posts/2026/09/ai-logic-text-to-speech/
- Karrot (translation feature with Gemini + Firebase AI Logic): https://developer.android.com/blog/posts/gemini-and-firebase-ai-logic-enabled-karrot-to-increase-sales-with-a-translation-feature

### Free-tier project ideas (no billing required)

- Real-time voice and camera coach: Gemini Live API + function calling
- PDF reader with read-aloud: `gemini-3.8-flash` + `gemini-3.1-flash-tts-preview`
- Multiplayer AI tabletop game master: `gemini-3.5-flash-lite` + `gemini-3.1-flash-tts-preview`

Pair any of these with on-device inference to make it hybrid. Check the models list for "billing required" vs "billing not required": https://firebase.google.com/docs/ai-logic/models

## Firebase AI Logic docs

| Topic | Link |
|---|---|
| Product overview (SDK, supported models) | https://firebase.google.com/products/firebase-ai-logic |
| Understanding hybrid inference (blog) | https://firebase.blog/posts/2025/10/understand-ai-logic-hybrid-inference/ |
| Hybrid AI prompting (Chrome docs) | https://developer.chrome.com/docs/ai/firebase-ai-logic |
| Hybrid docs: setup and fallback behavior | https://firebase.google.com/docs/ai-logic/hybrid |
| Models list | https://firebase.google.com/docs/ai-logic/models |
| Firebase Agent Skills (Antigravity, Claude Code, Codex, Cursor...) | https://firebase.google.com/docs/ai-assistance/agent-skills |
| Production checklist (App Check, Remote Config, Firestore, Auth) | https://firebase.google.com/docs/ai-logic/production-checklist |

## Platform guides

| Platform | Link |
|---|---|
| Web (Chrome) | https://firebase.google.com/docs/ai-logic/hybrid/web/get-started |
| Android (video) | https://www.youtube.com/watch?v=UHYXjmWW0PQ |
| iOS | https://firebase.google.com/docs/ai-logic/hybrid/ios/get-started |
| iOS: Apple Foundation Models | https://firebase.google.com/docs/ai-logic/apple-foundation-models-framework/get-started?api=dev |
| Android device: direct Gemini Nano access (ML Kit GenAI Prompt) | https://developers.google.com/ml-kit/genai/prompt/android/get-started |

## Technical notes (from FAQ + forum)

- **Inference modes:** `PREFER_ON_DEVICE`, `PREFER_IN_CLOUD`, `ONLY_ON_DEVICE`, `ONLY_IN_CLOUD`. Create a separate model instance per mode; pick per feature.
- `PREFER_ON_DEVICE` runs locally when available and falls back to cloud otherwise, with no extra UI branching.
- **Chrome + Gemini Nano 4:** via the Chrome Prompt API. In `chrome://flags`, enable **"Gemma 4 for Built-in AI"**. Only works on Chrome versions/devices that support Nano.
- Forum: Firebase confirmed (via Discord) that an older `v3Nano` component is acceptable **as long as the model is accessed through the Firebase AI Logic SDK**.
- **Android devices with Nano 4:** Pixel 10/11, Galaxy S26+, Z Fold8, Z Flip8, and others.
- **Offline readiness (Android):** check model status at startup; if downloadable, start the background download so offline fallback works. See the FriendlyMeals view model.
- **Errors (429/503/model not found):** verify the model name against the models list, retry 503s with exponential backoff, check whether the model requires billing.

## Google Account Quota (optional, for billing-required models)

For image generation, TTS and other advanced models. Form: https://forms.gle/uPcDhaYW3iVo2AYw5

**Process:**
1. Register for #BuildHybridAI on Devpost
2. Submit the Quota form (say which feature you need)
3. Devpost eligibility check
4. Identity verification by a third-party partner (photo ID + selfie)
5. Approval email naming your round
6. Credentials emailed on your round's start day
7. Sign in using an incognito window, create a project, add Firebase, follow AI Logic docs (setup guide: https://docs.google.com/document/d/1JyzIo3cNCpZw6joAD65848hiduCajaDPyJ53j9sJZko/edit?usp=sharing)

**Terms:** valid **4 days** from issue · one per entrant (or team Representative) per project per sprint · not guaranteed · **you pay any fees beyond quota or after 4 days**.

| Sprint | Request by (PT) | Account sent / active |
|---|---|---|
| Sprint 1 | Wed Nov 11, 12:00 AM | Thu Nov 12 |
| Sprint 2 | Wed Nov 18, 10:00 AM | Changed: active Fri Nov 20 → Mon Nov 23 midnight PT |
| **Sprint 3 (final)** | **Wed Nov 25, 10:00 AM** | Fri Nov 27 |

Quota issues → Discord.

## Who to contact

- General Firebase developer support: https://firebase.google.com/community
- Firebase product questions: https://groups.google.com/g/firebase-talk
- Billing/account holds: https://firebase.google.com/support
- Hackathon questions: Discord `#hackathon-help` with the #BuildHybridAI tag: https://discord.gg/Mfbaz3AaC
- Hackathon manager: keshya@devpost.com
