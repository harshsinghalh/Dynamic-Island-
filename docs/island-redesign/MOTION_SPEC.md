# Motion and capability notes

- The overlay uses the existing camera-anchored movement and window-bounds samplers. The initial glass default applies on first install. Saved material values continue to load from the existing store. When system blur is off or the blur window rejects attachment, the material uses a denser readable fill.
- The material settings sample applies a lens to its own background on API 33 and higher. The text is drawn above it. This effect never receives pixels from other apps.
- Chrome rests with a static face and a thin highlight. A pointer or press moves the light. Press scales to 94 percent and releases with a Compose spring. A sweep-gradient rim works on older API levels and software canvases.
- Voice reacts with a bounded press-scale spring and touch lean. The demo's mouse tilt has a four-degree limit. The particle renderer uses one Canvas, a 96-column cap, at most eight dot levels, fixed 20-spark storage, a 320 ms lifetime and an 80 ms emission interval.
- Speech level attack and release are 45 and 155 ms. The Android provider can omit its RMS callback. The status then indicates that capture is active and the quiet dot field stays low. Motion runs only during listening, transcription or demo processing.
- The real recognizer lives in a visible Activity. Every callback checks its session ID. Closing, switching tasks, hiding or locking the island, calls, and destroying the Activity or service cancel the active work. Stop requests a final transcript. Timer confirmation checks for an existing timer before using the app's current timer engine.
- Animated voice effects and metal motion respect the island's Reduce effects setting and Android's disabled animator setting. Static labels and actions remain available.
