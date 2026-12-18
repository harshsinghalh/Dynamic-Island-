# Dynamic Island 1.8 for Android

This branch extends the native Kotlin and Jetpack Compose app at commit `6d30be0f8f4e68b27811edfaa5bd522a411367a1`. The package remains `com.akira.island`. Android 8.0 (API 26) is the minimum and API 35 is the target.

## Try the build

1. On the setup screen, tap **Voice preview**. Use **Play demo** to run through simulated speech, transcription, processing and a result. Hold any stage or select another palette. The microphone stays off.
2. Switch to **Island**. Expand and collapse the player, move the light across the glass, and select Clock, Message or Timer. These samples cannot change device state. **Metal** shows the reflective send button.
3. Return to setup. Read the access disclosures. Accessibility draws the overlay and can read screen content, including navigation cues via screenshots. Notification access enables events, playback and replies and can read private messages. Background use is optional. Setup opens Android settings and checks for actual grants on return.
4. Tap the idle island to see Brief. Switch to Controls for levels and shortcuts or Voice to dictate. Microphone permission is requested for real input. Speech availability and language packs depend on the device. The app prefers an installed on-device recognition service. The system speech route may use the network.
5. Try “Set a timer for ten minutes” or “कृपया मेरे लिए पाँच मिनट का टाइमर सेट कर दो”. A supported request proposes a duration. Starting it requires a separate confirmation. Other text can be copied or saved to Pocket. The sample result in the demo never starts a timer.
6. Use **Home → Pocket** or share plain text to **Island Pocket**. Confirm the save. Pin, copy, share or remove entries. Each entry is limited to 4,096 UTF-16 units. A full Pocket asks you to free space before saving a thirteenth entry. Notes stay in app-private preferences and are deleted if the app's data is erased. They do not appear on the lock screen.

## Implementation map

| Area | Source under app/src/main/java/com/akira/island | Behavior |
| --- | --- | --- |
| Material | island/GlassSurface.kt, LensMaterial.kt, IslandSurface.kt and service/IslandBackdropBlur.kt | Smoked body, camera mask, shaped directional rim, touch light and a readability floor. Android 12+ can supply cross-window blur where available. Older devices use Canvas optics. |
| Owned artwork | ui/VoiceShowcase.kt | Android 13+ shader displaces the app's own artwork near the lens. Other apps' pixels are never sampled for this effect. |
| Interaction | ui/SakugaMotion.kt, Components.kt and island/Shelf*.kt | Release ticks distinguish completion from cancellation. Slider speed controls stretch. Device writes are serialized and coalesced. Tab changes retarget the indicator. The timer has drag and step inputs. |
| Music | island/Expanded.kt | Drag to preview, seek once on release, check the active media session and track before committing. |
| Speech | voice/VoiceSession.kt, VoiceCaptureActivity.kt, VoicePanel.kt and VoiceField.kt | Session identifiers reject late callbacks. Partial text stays transient. Listening uses a bounded dot buffer and a pool of ten sparks. The field pauses when the host stops. |
| Send | island/IslandMetal.kt | Analytic reflection, touch-centered light, finite pressure and release phases, static fallback. |
| Pocket | pocket/Pocket.kt and PocketActivity.kt | Explicit save, no clipboard monitor, no eviction on overflow. Secure window and concealed lock-screen content. |
| Settings | ui/setup/SetupScreen.kt, ui/screens/HomeScreen.kt and CapsuleScreen.kt | Interactive previews before grants, optional system colors, optional Sakuga accents. Existing appearance choices are retained. |

## Reproduce

Use JDK 17 or a compatible newer JDK, the Android SDK with platform 35, and the repository's Gradle wrapper.

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest
./gradlew -PrenderChecks :app:testDebugUnitTest --tests com.akira.island.IslandRenderTest
./gradlew :app:assembleRelease
```

The opt-in rendering checks use Robolectric's Android 13 native software renderer and write PNGs to `app/build/render-checks/`. They exercise app composition independently of a phone's GPU and compositor. For hardware verification, run the device tests and check animation pacing, rapid reversals, overlapping media sessions, notification replies, microphone interruption, screen lock, battery saver and the physical camera cutout on the intended phone.

The release build enables R8 and resource shrinking. Sign the unsigned output with the intended distribution key. No private key is in this repository. Android requires a matching certificate to update an installed app of the same package. The automatic upstream update check defaults to off for new installations of this branch because the preview signer differs.

## Design credits

The design adapts interaction ideas from the supplied Sakuga VFX library by Justin Finkelman, including press anticipation, follow-through, glints and speed-dependent deformation. Its MIT notice is included in `app/src/main/assets/third-party/sakuga-vfx-license.txt`. The Android code implements these behaviors natively. The supplied Artefact glass reference informed the material layering. Droppy informed the temporary shelf and activity switching. The supplied rainbow voice and liquid-metal briefs informed the demo, palettes, action feedback and stage sequence.

The decluttering pass adapts design process guidance from [Unslop by Damir Sokolovsky (@heydamir)](https://github.com/heydamir/unslop), [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). It separates the time, device controls and voice tasks, retains the requested glass and wave effects and limits impact accents to direct interaction.
