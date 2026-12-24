# CYBER NEXUS OS

Android application foundation for a personal AI command-center concept.

## Included in the current source
- Dark navy / cyan / violet dashboard with animated core and six workspace panels.
- Bengali (Bangladesh) speech recognition through Android SpeechRecognizer, subject to the device speech service and microphone permission.
- Bengali text-to-speech using the installed Android TTS engine.
- Voice shortcuts to open the app's local workspaces.
- Local Vault notes, task-plan drafts, and activity history stored in WebView local storage.
- Cyber Lab: domain DNS lookup and passive HTTPS response-header inspection for public domains; non-standard ports, private/local IP results, and non-HTTPS targets are rejected. This is not a vulnerability scanner.
- Phone Agent shortcuts to Android Wi-Fi settings, system settings, and this app's settings page.
- Dialer and SMS composer launch only after an in-app confirmation; the app does not place calls or send messages automatically.
- Live Intelligence attempts to load public CISA cybersecurity advisories. Availability depends on network/feed access; this is not device threat detection.
- Report Center export of the local activity log as a text file.
- Network and device information are read from Android at runtime; no fabricated threat metrics.

## Important limitations
This remains a functional local Android UI foundation, not a complete autonomous AI operating system. Nexus AI is a small rule-based offline helper, not a full language model. No on-device LLM, Accessibility service, background wake-word listener, cross-app automation, vulnerability scanner, encrypted vault, cloud sync, or remote agent execution is connected. The avatar is a CSS illustration, not a rigged 3D character. Do not treat locally generated task plans as executed actions. Build success does not replace runtime testing on a physical Android device.

## Build
GitHub Actions workflow: `.github/workflows/android.yml` (push to `main` or manual dispatch). The workflow currently produces a debug APK as a workflow artifact; it is not a signed release build.
