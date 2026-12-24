# CYBER NEXUS OS

Android application foundation for a personal AI command-center concept.

## Included in this build
- Dark navy / cyan / violet dashboard with animated core and six workspace panels.
- Bengali (Bangladesh) speech recognition through Android SpeechRecognizer, subject to the device speech service and microphone permission.
- Bengali text-to-speech using the installed Android TTS engine.
- Voice shortcuts to open the app's local workspaces.
- Local Vault notes, task-plan drafts, and activity history stored in WebView local storage.
- Cyber Lab URL validation and local target bookmarking for websites the user owns or is authorized to assess. This does not perform a security scan.
- Phone Agent shortcuts to Android Wi-Fi settings, system settings, and this app's settings page.
- Report Center export of the local activity log as a text file.
- Network status reflects the actual browser online/offline state; no fabricated threat metrics.

## Important limitations
This is a functional local Android UI foundation, not a complete autonomous AI operating system. No online AI provider, live threat-intelligence feed, vulnerability scanner, Accessibility service, background wake-word listener, cross-app automation, encrypted vault, cloud sync, or remote agent execution is connected in this build. The avatar is a CSS illustration, not a rigged 3D character. Do not treat locally generated task plans as executed actions.

## Build
GitHub Actions workflow: `.github/workflows/android.yml` (push to `main` or manual dispatch). The debug APK is uploaded as a workflow artifact.