# Requirements & Submission

Source: Overview page + Official Rules §6

## What to build

A **Gen AI application using Firebase AI Logic**, optionally with other Firebase products: **App Check** (required for AI Logic), **Remote Config**, **Firestore**, **Authentication**.

| Platform | On-device model | Notes |
|---|---|---|
| Web (Chrome) | Gemini Nano 4 | Web app or Chrome extension |
| Android | Gemini Nano 4 | |
| iOS | Apple Foundation Models | Gemini Nano is not available on iPhone |

- Multi-platform preferred, not required.
- Windows, macOS and other native platforms do **not** qualify.
- **App Check is required**; debug tokens accepted in submissions.
- **All AI inference must go through Firebase AI Logic.** Don't call other model APIs directly.
- Judges want to see **both on-device and cloud** inference. You choose per feature (e.g. sensitive data on-device only, other features hybrid or cloud).

## How to build

Any IDE or AI coding tool is allowed (Antigravity, Android Studio, Claude Code, Codex, Cursor...) as long as the app's AI runs on Firebase AI Logic. Google tools are recommended; Firebase Agent Skills are built into Antigravity and Android Studio.

## What to submit

1. **Project** built with the required tools that meets the requirements.
2. **Platform selection:** at least one (the submission is associated with it; organizers may reassign categories).
3. **Existing apps:**
   - Existed before Nov 11 → summary of what was built during the submission period.
   - Already has public usage → describe the core value the existing app brings to the new project (usage numbers optional).
   - Disclose any pre-existing code (frameworks, libraries, templates and AI assistants are fine).
4. **Text description:** how you used Firebase AI Logic, features and functionality, value proposition.
5. **Code repo URL** (GitHub or GitLab):
   - Public, with an **open-source license file** detectable in the About section (Apache preferred; any OSS license OK)
   - All source, assets and instructions needed to run it; describes the value proposition
   - Must show Firebase AI Logic **imported and actually called at runtime** (library import, app/backend entry point, or loaded agent/flow/MCP config), not just named in the README
6. **Demo video:**
   - Shows the project working on the platform(s) you built for
   - **≤ 3 minutes** (only the first 3 min may be evaluated)
   - Public on **YouTube**, linked in the form
   - English or English subtitles
   - No third-party logos, trademarks or content you lack rights to
   - Tip from the Build Session: in the **first 30 seconds**, show who it's for, the problem, and how Firebase AI Logic makes it work. Judges may judge from the video alone.
   - Upload early; YouTube processing can take hours.

## Strongly encouraged (optional)

- A **hosted URL** for testing (web UI, Chrome extension, test build). If login is needed, put credentials in the testing instructions.
- Google IDEs (Antigravity, Android Studio)
- Coding agents with Firebase Agent Skills

## Other rules

- **Functionality:** must install and run consistently and behave as shown in the video/description.
- **Testing access:** free and unrestricted for the Sponsor, Administrator and Judges until judging ends. Judges aren't required to test.
- **No secrets/PII:** no production API keys, live Google Cloud secrets, confidential data or PII in the repo, form or instructions.
- **Language:** the app must support English; all materials in English (or with English translations).
- **Multiple submissions:** allowed if each is substantially different.
- **Teams:** all members must be eligible and added to the Devpost project; one Representative submits.
- **IP:** original work, owned by you; open source OK if licenses are followed and you build on top of it.
- **No Google/Devpost funding:** projects funded, contracted or licensed by the Sponsor/Administrator are ineligible.
- **Content:** nothing offensive, unlawful, infringing, or showing third-party ads/logos/endorsements.
- **After the deadline:** the submission is locked and commits after the deadline are **not evaluated**. To keep building, clone into a new repo.
