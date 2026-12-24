# CYBER NEXUS OS

Android app foundation for a personal AI command-center concept.

## Included in the current source
- Dark navy / cyan / violet dashboard with animated core and six workspace panels.
- Bengali (Bangladesh) speech recognition through Android SpeechRecognizer, subject to the device speech service and microphone permission.
- Bengali text-to-speech using the installed Android TTS engine.
- Voice shortcuts to open the app's local workspaces.
- Local Vault notes, task-plan drafts, and activity history stored in WebView local storage.
- Cyber Lab: DNS lookup and passive HTTPS response-header inspection for public domains; non-standard ports, private/local IP results, and non-HTTPS targets are rejected. This is not a vulnerability scanner.
- Phone Agent shortcuts to Android Wi-Fi settings, system settings, and this app's settings page.
- Dialer and SMS composer launch only after an in-app confirmation; the app does not place calls or send messages automatically.
- Accessibility service is declared as a privacy-first foundation. It is opt-in and currently does not read screen text, inspect node trees, click, gesture, capture screens, or transmit accessibility data.
- Live Intelligence fetches the public CISA all-advisories RSS feed, checks HTTP status and response size, parses RSS/Atom entries, and only presents HTTPS links on www.cisa.gov. Feed availability depends on network access.
- Nexus AI integrates LiteRT-LM 0.21.0 with the Apache-2.0 Qwen3-0.6B dynamic-INT4 model. GitHub Actions fetches the model during the build and bundles it as an uncompressed APK asset; the model is not stored in the source repository. On first initialization, the app copies it into private `filesDir` because LiteRT-LM requires a filesystem path. This makes the APK roughly 328 MiB larger and requires additional app storage. Inference uses the CPU backend on a background single-thread executor; actual speed and memory must still be measured on a physical device. A limited rule-based offline helper remains as a fallback.
- Report Center exports the local activity log as a text file.
- Network and device information are read from Android at runtime; no fabricated threat metrics.

## On-device AI feasibility
Google LiteRT-LM supports Android API 24+; this app now targets minSdk 24 and Android 11 (API 30) meets that OS baseline. The selected LiteRT Community Qwen3-0.6B dynamic-INT4 artifact is Apache-2.0 licensed and listed at about 328 MiB. GitHub Actions bundles it into the APK at build time; on first use the app copies it to private storage before loading it with the CPU backend. The app checks available RAM before loading; low available RAM blocks model initialization. Reported peak memory on other devices is not a guarantee for this phone. Physical-device inference testing is still required.

## Android 11 validation
GitHub Actions builds the APK and runs an Android 11 (API 30) emulator install/launch smoke test. It also checks that the public CISA feed returns parseable XML. Emulator success does not prove performance on every physical Android 11 device.

## Important limitations
This remains a functional local Android UI foundation, not a complete autonomous AI operating system. No interactive Accessibility automation, background wake-word listener, cross-app control, vulnerability scanner, encrypted vault, cloud sync, or remote agent execution is connected. The avatar is a CSS illustration, not a rigged 3D character. Do not treat locally generated task plans as executed actions. Build success does not replace physical-device runtime testing.

## Build
GitHub Actions workflow: `.github/workflows/android.yml` (push to `main` or manual dispatch). It produces a debug APK artifact, not a signed release build.
