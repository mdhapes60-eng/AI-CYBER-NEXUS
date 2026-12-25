# CYBER NEXUS OS — JARVIS EDITION 2027

Android app foundation for a personal AI command-center concept.

## Included in the current source
- JARVIS 2027 dashboard refresh: layered glass panels, animated holographic core, multi-axis energy rings, and a CSS-built holographic female-avatar illustration. This is not yet a rigged 3D character or real-time 3D scene.
- Bengali (Bangladesh) speech recognition through Android SpeechRecognizer, subject to the device speech service and microphone permission.
- Bengali text-to-speech using the installed Android TTS engine; the app prefers an available Bengali voice whose name suggests a feminine voice, then falls back to another Bengali voice. Actual naturalness and gender depend on installed TTS voices.
- Voice-first local AI turn-taking: one-shot Bengali SpeechRecognizer input is sent to the bundled local model; the answer is spoken, then listening resumes while the session remains active. Tapping the microphone interrupts current TTS; there is no always-on wake word or simultaneous hands-free barge-in yet.
- Selectable conversational styles (friendly, romantic roleplay, firm/forceful, funny, storyteller, calm, developer) influence local prompts and available TTS pitch/rate presets. These are expressive styles, not claims of genuine human emotions.
- Voice shortcuts to open the app's local workspaces.
- Local Vault notes, task-plan drafts, and activity history stored in WebView local storage.
- Cyber Lab: DNS lookup and passive HTTPS response-header inspection for public domains; non-standard ports, private/local IP results, and non-HTTPS targets are rejected. This is not a vulnerability scanner.
- Phone Agent shortcuts to Android Wi-Fi/system settings plus voice-driven launching of installed apps.
- Dialer and SMS composer launch only after an in-app confirmation; the app does not place calls or send messages automatically.
- Accessibility Phone Agent is opt-in. On explicit request it reads visible screen text, skips password nodes, and can scroll. A visible-item tap or focused-field text entry always requires a confirmation dialog; it does not keep a screen history or capture screenshots. Calls/SMS are not sent automatically.
- Voice commands can open installed launcher apps (subject to Android package visibility) and use limited screen actions when Accessibility is enabled.
- Live Intelligence fetches the public CISA all-advisories RSS feed, checks HTTP status and response size, parses RSS/Atom entries, and only presents HTTPS links on www.cisa.gov. Feed availability depends on network access.
- Nexus AI integrates LiteRT-LM 0.21.0 with the Apache-2.0 Qwen3-0.6B dynamic-INT4 model. GitHub Actions fetches the model during the build and bundles it as an uncompressed APK asset; the model is not stored in the source repository. On first initialization, the app copies it into private `filesDir` because LiteRT-LM requires a filesystem path. This makes the APK roughly 328 MiB larger and requires additional app storage. Inference uses the CPU backend on a background single-thread executor; actual speed and memory must still be measured on a physical device. A limited rule-based offline helper remains as a fallback.
- Report Center exports the local activity log as a text file.
- Owner/creator profile is publicly viewable on request inside the app, with the owner-approved short and detailed biography. Public biography is informational only and never grants owner/admin access.
- Local JARVIS Memory: users can explicitly say “মনে রেখো…” or enter a fact in Nexus Vault. Approved facts are stored in app-private preferences, can be viewed/deleted, and are added to subsequent on-device AI prompts. Passwords, OTPs, API keys, and secrets are rejected. This is selective memory, not automatic model training or indiscriminate recording.
- Time-based reminder notifications: users can schedule a reminder with a date/time in Auto Agent; pending reminders are restored after reboot. Android may delay inexact alarms under battery/Doze policy; reminders notify the user and do not silently execute arbitrary phone actions.
- Premium NEXUS CORE adaptive launcher icon with layered shield, orbital rings, luminous core, and Android monochrome icon support.
- Network and device information are read from Android at runtime; no fabricated threat metrics.

## On-device AI feasibility
Google LiteRT-LM supports Android API 24+; this app itself has minSdk 30 (Android 11). The selected LiteRT Community Qwen3-0.6B dynamic-INT4 artifact is Apache-2.0 licensed and listed at about 328 MiB. GitHub Actions bundles it into the APK at build time; on first use the app copies it to private storage before loading it with the CPU backend. The app checks available RAM before loading; low available RAM blocks model initialization. Reported peak memory on other devices is not a guarantee for this phone. Physical-device inference testing is still required.

## Android compatibility validation
The CI matrix targets representative Android 11 (API 30), Android 13 (API 33), and Android 15 (API 35) emulators. This is not proof for every Android version or every physical device. The owner's physical Android 11 device still requires installation, voice, accessibility, notification, and model-performance testing.

## Important limitations
This remains an evolving local Android foundation, not a complete autonomous AI operating system. Accessibility automation is limited to explicit user-directed visible UI actions; arbitrary autonomous workflows, background wake-word listening, unrestricted cross-app control, vulnerability scanning, encrypted vault, cloud sync, and remote agent execution are not connected. The avatar is a CSS illustration, not a rigged 3D character. Do not treat locally generated task plans as executed actions. Build success does not replace physical-device runtime testing.

## Build
GitHub Actions workflow: `.github/workflows/android.yml` (push to `main` or manual dispatch). It produces a debug APK artifact, not a signed release build.


## JARVIS Edition 2027 work in progress
Development is isolated on the `jarvis-edition-2027` branch. The current visual refresh, creator profile, adaptive icon, Bengali TTS preference, initial local memory, time-based reminders, voice turn-taking, personality presets, and limited permissioned Phone Agent are initial implementation steps only. The next major work is secure Owner enrollment, a stronger multi-model router, on-device camera/vision, photo editing, a true rigged 3D avatar, and more robust streaming speech/barge-in. None of those should be described as complete until implemented and tested.

The owner-approved public creator profile is available to all users on request. It is not an authentication mechanism. Owner/admin privileges must use a separate challenge/verification process, and the challenge answers must be enrolled by the owner rather than guessed or hardcoded.

### Model strategy
The current APK continues to bundle only the existing Qwen3-0.6B LiteRT-LM model. Candidate specialist models are tracked in `models/model-manifest.json`; they are not bundled until their exact source revision, license, file size, runtime compatibility, checksum, and target-device RAM/performance have been verified. Proprietary Gemini, OpenAI, Claude, and Grok weights cannot be copied into this APK. No API key is required for the existing local model path.
