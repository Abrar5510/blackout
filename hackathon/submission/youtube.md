# YouTube upload

**File:** `Blackout-demo.mp4` (2:21, 1080p) · **Thumbnail:** `youtube-thumbnail.png`

## Title

Blackout: an AI that keeps working when the network dies (Firebase AI Logic hybrid demo)

## Description

When an earthquake or flood hits, the cell network fails first, and every cloud AI assistant fails with it. Blackout is an emergency companion for survivors and community responders, built on Firebase AI Logic hybrid inference.

On the phone (Android), with no signal:
- Guided first-aid triage (ONLY_ON_DEVICE; phones without Gemini Nano fall back to a fixed decision tree, labelled "Offline rules")
- Verified, cited first-aid cards: the model picks the card, it never writes medical steps
- A 160-character SOS packet sent by SMS or shown as a QR code a neighbour can relay
- An offline queue that syncs on its own when the network returns

On the responder console (web), back online:
- One Gemini request merges duplicate, multilingual reports into ranked incidents (ONLY_IN_CLOUD)
- A situation brief that prefers the cloud, with Chrome's built-in model as the fallback (PREFER_IN_CLOUD)
- Coordinators assign incidents and the survivor's phone shows "assigned" within seconds

Recorded on a real Galaxy S24 FE and the live console. No emergency services were contacted; all reports are demo data.

Live console: https://blackout-a0bf5.web.app
Code (Apache-2.0): https://github.com/Abrar5510/blackout

Chapters:
0:00 The problem
0:10 What Blackout is
0:26 On the phone, offline → sync
1:20 Responder console: merge and rank
1:39 Situation brief and assign
1:57 Under the hood
2:10 Close

## Tags

firebase, firebase ai logic, gemini, gemini nano, on-device ai, hybrid ai, android, emergency, disaster response, offline first
