# FAQs (condensed)

Source: https://firebasehybridaihackathon.devpost.com/details/faqs

## Eligibility & schedule

- **Dates:** submissions Nov 11 (1:30 PM PT) → **Mon Nov 30, 2:00 PM PT**. Judging Dec 10–16. Winners ~Dec 21, 12:00 PM PT.
- **Deadline extension / edits after?** No. You can save drafts until the deadline, then everything is locked. Post-deadline commits aren't evaluated; clone into a new repo to keep building.
- **Who can enter:** anyone above the age of majority where they live (20 in Taiwan) with Internet access. **Excluded residents:** Brazil, Italy, Quebec, Crimea, Cuba, Iran, Syria, North Korea, Sudan, Belarus, Russia, any OFAC-sanctioned country, and anyone under US export controls/sanctions.
- **Residence vs citizenship:** based on where you live.
- **Minors:** not allowed, even with parental consent or on an adult's team.
- **Google/Devpost/contest staff, families, households, government employees:** not eligible.
- **Companies/orgs:** allowed; your employer must know and consent. Projects funded/contracted/licensed by Google or Devpost are ineligible.

## Submissions & what to build

- **Build:** a gen-AI app with Firebase AI Logic combining on-device and cloud inference. All AI inference through Firebase AI Logic.
- **Multiple platforms?** Not required; multi-platform preferred.
- **Windows/macOS?** No. Only iOS, Android, Web (Chrome incl. extensions).
- **App Check?** Required; debug tokens OK. Never commit debug tokens, service-account keys or `.env` files.
- **Other Firebase products?** Encouraged, optional.
- **Cloud-only OK?** Firebase wants both, and hybrid usage is scored. Choose per feature.
- **Existing app?** Yes, if significantly updated after Nov 11. Summarize new work and disclose pre-existing code.
- **Third-party APIs/OSS?** Yes if licensed, and you build on them rather than repackaging. No direct calls to other model APIs.
- **What Firebase hopes to see:** practical everyday-task AI apps; creative, non-obvious hybrid use for a specific audience.
- **New to AI Logic?** Get something running first. Platform hybrid guide → Build Session recording → Discord.
- **What to submit:** platform(s), text description, public repo, ≤3-min YouTube video, plus a new-work summary for existing apps. Hosted URL optional but encouraged.
- **Repo:** GitHub/GitLab, public, OSS license visible in About, all source/assets/instructions, AI Logic imported and called at runtime.
- **Video:** ≤3 min, public YouTube, English or subtitles, shows the app on the target platform(s), no unlicensed third-party content.
- **First 30 s of the video:** who it's for, the problem, and how Firebase AI Logic makes it work. Show hybrid features early.
- **Hosting:** encouraged, not required. Judges may judge on description, images and video only. Put login credentials in testing instructions; never production keys or PII.
- **Language:** the app must support English; materials in English.
- **More than one project:** yes, if substantially different.
- **Delete a draft / withdraw:** delete drafts in My Projects; to withdraw, contact managers in `#hackathon-help`; to leave entirely, use the unregister link in any hackathon email.

## Tools & technology

- **AI coding assistants (Claude Code, Cursor, Codex)?** Yes. Firebase Agent Skills work with them.
- **On-device:** Gemini Nano 4 (Android, Chrome), Apple Foundation Models (iOS). **Cloud:** Gemini models supported by AI Logic. No Gemini Nano on iPhone.
- **Combining:** use `PREFER_ON_DEVICE`; it runs locally when possible and falls back to cloud.
- **Nano 4 in Chrome:** Chrome Prompt API. In `chrome://flags`, enable "Gemma 4 for Built-in AI".
- **Devices:** Pixel 10/11, Galaxy S26+, Z Fold8/Flip8, and more. Others fall back to cloud. The video must show the target platform.
- **Sample code:** Android: https://github.com/FirebaseExtended/FriendlyMeals-Android (iOS/web TBA).
- **Model ready before offline (Android):** check status at app start, download in the background if downloadable.
- **Different modes per feature?** Yes: separate model instance per mode (prefer on-device, prefer cloud, on-device only, cloud only).
- **429/503/model not found:** check the model name, back off and retry 503s, check billing requirements; request a quota account for billing-required models.

## Google Account Quota

- **Need to pay?** No purchase necessary. Free tier covers the required tools; text inference is free within limits.
- **Credits?** No credits; request a quota account instead (https://forms.gle/uPcDhaYW3iVo2AYw5). Register first. 4 days validity, not guaranteed, overage is on you.
- **Deadlines:** S1 Wed Nov 11 2:00 PM PT (sent Nov 12)\*; S2 Wed Nov 18 10:00 AM PT (sent Nov 19); **S3 (final) Wed Nov 25 10:00 AM PT (sent Fri Nov 27)**.
- **One per entrant (or team rep) per project per sprint**; you can re-apply in a later sprint for a new project.
- **Card rejected / account blocked:** handled by Google; contact Firebase support. You can still build on the free tier.

\*The FAQ says 2:00 PM PT for Sprint 1; the overview and rules say 12:00 AM PT. Sprint 1 has passed, so it no longer matters.

## Judging & prizes

- **Stage 1:** pass/fail completeness. **Stage 2:** 1–5 on Technological Implementation, Design, Potential Impact, Quality of the Idea (equal weight; ties broken in that order). May include AI-assisted analysis.
- **Prizes:** see [prizes-and-judging.md](prizes-and-judging.md). One grand + up to one "Best of" per project.
- **Payment:** forms within 10 business days, delivery within 60 days; W-9/W-8BEN; winners handle taxes and fees; the Representative splits team prizes.
- **Feedback/scores:** generally not shared.
