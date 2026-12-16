# Build and verification

Baseline source was the matching public branch at `ed882f03d15cb00fa6375febb97a0269c8af7a76`. Both the baseline and the redesign were compiled with the repository's Gradle 8.14.3 wrapper, JDK 17 and Android SDK 35.

| Check | Result |
| --- | --- |
| Baseline `./gradlew :app:assembleDebug :app:testDebugUnitTest` | Passed, 358 JVM tests |
| Redesign `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest` | Passed, 359 JVM tests. Instrumentation APK compiled. |
| `apksigner verify` on the redesign APK | Passed, one debug signer and verified APK Signature Scheme v2 |
| `git diff --check` and patch apply check against baseline | Passed |
| Reference visual inspection | Opened both animation keyframe sheets and sampled frames from both source videos |
| Device under test | Android 15 API 35 Google APIs x86_64 emulator, software CPU emulation, 1080 × 2400, 420 dpi, font scale 1.0 |
| Emulator install and service registration | The baseline and redesign installed. Android reported Dynamic Island as a bound accessibility service during the redesign run. The final install command timed out, but the installed APK's SHA-256 matched the delivered file exactly. |
| Targeted Brief instrumentation | The first run was interrupted by package replacement. On a sequential retry with the verified APK, Android reported that the process failed to complete startup and killed it for a background ANR. The runner returned `Process crashed` before any test assertion. The API 33 emulator timed out connecting to ADB. |
| Native visual and interaction review | The repository reference screenshot was inspected. The software emulator reported multiple system-app ANRs and an app launch timeout. Captures showed launcher error UI or startup, so none establish that Brief, Controls, voice or the metal renderer passed visual review. |

The JVM run covers existing geometry, media and notification models, settings compatibility and the new local timer parser. Device-level overlay gestures, microphone capture, OEM blur and steady-state or battery measurements require separate verification. No configured AI provider was used.

Build with `./gradlew :app:assembleDebug`. The artifact is `app/build/outputs/apk/debug/app-debug.apk`. Install on a compatible device or emulator using `adb install -r app/build/outputs/apk/debug/app-debug.apk`. Android requires a matching signing key for an in-place update. Enable Dynamic Island in the app's setup or Android accessibility settings to exercise its overlay. The voice and metal specimens are under Settings → Extra controls → Animation demo.
