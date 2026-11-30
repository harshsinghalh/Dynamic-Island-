# GitHub Copilot Autonomous Android Engineering Directive

This Android application is being reshaped into the Dynamic Liquid Glass companion suite. The source PDF (`md1.pdf`) names the following target systems:

- Liquid-glass / Framer-loop / minimal notch rendering modes
- A teleprompter with voice-paced reading and correction feedback
- A multi-format clipboard and file tray
- A Bauhaus-inspired analog clock
- A unified component and motion language

The companion UI now includes a selectable notch preview, teleprompter script editor and pace controls, a user-triggered clipboard import/save tray, and an analog clock/stopwatch. System-level overlay, microphone recognition, long-term clipboard history, and file URI handling need platform permission design and device validation; they must not be represented as active until implemented and tested.

## Build and verification

Use JDK 17 and Android SDK 35:

```bash
./gradlew --no-daemon testDebugUnitTest lintDebug assembleDebug assembleRelease
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Release APK signing is handled in CI using configured repository secrets; never commit signing keys.
