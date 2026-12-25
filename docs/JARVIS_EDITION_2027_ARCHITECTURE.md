# CYBER NEXUS OS — JARVIS EDITION 2027
## Architecture charter and implementation roadmap

This document defines the V2 direction. It does not claim that planned capabilities are already implemented.

## Product goal
Build a local-first, voice-first personal AI command center that goes beyond the current ALO baseline through persistent user-approved memory, proactive scheduled follow-through, multimodal perception, and permissioned Android automation.

## Non-negotiable owner identity requirements
- Preserve the ALO-style owner distinction.
- Saying the owner's name, location, or public facts alone must never grant owner privileges.
- Use a spoken challenge/verification flow and a locally stored owner profile.
- First-run owner enrollment must be explicit and protected; secondary users receive restricted access.
- Public creator biography is intentionally available to any user on request, as explicitly authorized by the owner. Short introduction: “আমাকে তৈরি করেছেন বাংলাদেশের বরগুনা জেলার পাথরঘাটা থানার গর্ব, নাঈম ভাই। তিনি ALO-এর প্রতিষ্ঠাতা, নির্মাতা ও মালিক। তাঁর পরিকল্পনা, চিন্তাভাবনা এবং অক্লান্ত প্রচেষ্টায় আমার যাত্রা শুরু হয়েছে।”
- Detailed public profile, exactly as owner supplied: father মোহাম্মদ আনোয়ার হাওলাদার; mother মোছাম্মৎ হাফিজা বেগম; younger sister আমেনা; no brother; cousin শামীম is a close friend; home village কুড়ালিয়া, Patharghata, Barguna; current workplace Hotel Sea Beach Inn, Kuakata; Admin email mdhapes60@gmail.com; Facebook profile identified by owner as cousin Shamim's: https://www.facebook.com/samimkuangcadhuridzu; WhatsApp: https://wa.me/sqnayem?s=t.
- This public biography is informational only and never grants owner/admin privileges. Saying the owner's name, village, workplace, email, or public biography must never authenticate a speaker.
- The assistant identifies itself as CYBER NEXUS OS — JARVIS EDITION; it may explain that its creator also founded ALO. Do not falsely say the new assistant itself is ALO.
- Never store passwords, secrets, or sensitive credentials as conversational memory.
- Require confirmation for destructive, financial, communication, or privacy-sensitive actions.

## Core architecture layers

### 1. BRAIN
- Model router with capability, device-memory, latency, license, and offline-availability checks.
- On-device primary language/reasoning model.
- Optional specialist models for vision, coding, embeddings/retrieval, and image processing.
- Model manifest records source, exact revision, license, checksum, size, quantization, supported runtime, and attribution.
- Do not bundle proprietary Gemini, OpenAI, Claude, or Grok weights. Use only lawfully redistributable open-weight models and respect their licenses.
- Avoid loading multiple large models simultaneously on constrained Android devices.

### 2. MEMORY
- Short-term conversation context.
- Long-term user-approved facts and preferences.
- Task/reminder memory with due time, recurrence, completion state, and notification policy.
- Retrieval and summarization with provenance and timestamps.
- User controls to inspect, correct, pause, export, and delete memories.
- Initial implementation: explicit “মনে রেখো…” facts in app-private preferences, filtered for credentials/secrets and retrieved into local model prompts. Automatic inference from every conversation is not enabled.
- Memory extraction must be selective; conversation is not automatically training data.

### 3. SENSES
- Live speech recognition and TTS, with continuous turn-taking after spoken replies. Current implementation is push-to-talk / turn-based; tapping the mic interrupts TTS. Always-on wake-word and simultaneous hands-free barge-in remain future work.
- Explicit camera session with visible active indicator and immediate pause.
- On-device image/scene understanding where feasible.
- Screen understanding and Accessibility node reading only after explicit Android permission and clear disclosure.
- Do not infer emotion or identity as certainty from appearance; present uncertain observations as questions.

### 4. ACTION
- Tool/intent planner with allowlisted Android actions.
- Initial implementation: opt-in visible screen text reading (password nodes excluded), scrolling, launcher app opening, and confirmed tap/text-entry actions. It does not keep background screen history or capture screenshots. Expand only with user-authorized, visible actions and subject to Android/app restrictions.
- Scheduled tasks via Android-supported scheduling and notifications; initial reminder implementation uses inexact AlarmManager delivery and reboot restoration. It reminds the user; it does not execute arbitrary actions silently. Background execution is not guaranteed at arbitrary times by Android.
- Confirmation gates for calls, messages, purchases, deletion, account changes, and sensitive actions.
- Action audit log and recoverable error handling.

### 5. PERSONALITY
- User-selectable conversational styles (friendly, calm, humorous, romantic roleplay, serious, developer, storyteller).
- Target a natural, warm, fluent Bangladeshi Bengali feminine-sounding voice when a compatible installed TTS voice exists; never claim a human age or genuine human feelings. Voice quality depends on the installed device TTS engine and available voices.
- Respect quiet hours, interruption preferences, and do-not-disturb settings.

### 6. CREATOR / VISUAL TOOLS
- Voice-directed photo editing pipeline, beginning with feasible local operations (crop, resize, background/retouch only where a suitable model/runtime fits).
- Video editing workflow before attempting heavy on-device generative video.
- Premium NEXUS CORE 3D app icon and adaptive launcher assets.

## Android compatibility and device constraints
- Preserve the current Android 11+ target matrix: API 30, 33, and 35 representative CI emulators.
- Android 16 is excluded from the current matrix per project decision.
- Test on the owner's physical Android 11 device before claiming practical performance.
- Measure RAM, thermal load, battery drain, storage, inference latency, and APK size before adding specialist models.
- A model may be downloaded into app-private storage only from a verified, license-compatible source with checksum validation; offline use begins only after the download completes.
- Do not promise all models or all automation capabilities on every device.

## Delivery phases
1. Phase 0 — preserve V1 baseline; create this architecture charter and isolate V2 work on this branch.
2. Phase 1 — app shell, permission/consent center, owner enrollment framework, model manifest, diagnostics.
3. Phase 2 — voice session manager, barge-in, TTS/STT state machine, foreground-service lifecycle.
4. Phase 3 — memory database, reminder scheduler, review/edit/delete controls, quiet hours.
5. Phase 4 — Android action broker and permissioned Accessibility foundation with confirmation gates.
6. Phase 5 — local model router and device-aware specialist model loading.
7. Phase 6 — camera/screen perception, privacy indicators, user-controlled sessions.
8. Phase 7 — creator tools, premium 3D icon/assets, visual polish.
9. Phase 8 — regression tests on API 30/33/35 and physical-device validation.

## Acceptance principles
- No feature is marked complete until implemented and tested.
- CI emulator success is not physical-device proof.
- Existing V1 remains recoverable; V2 development stays on this branch until validated.
- No API key should be mandatory for the core offline assistant path.
- Network-dependent optional features must clearly show when connectivity is required.
