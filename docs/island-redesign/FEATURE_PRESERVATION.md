# Feature preservation

| Surface | Existing path | Redesign behavior |
| --- | --- | --- |
| Overlay | Accessibility service, separate touch window and optional blur child | Same host, geometry and gesture routing. Brief content now opens in three sections. |
| Media and lyrics | Media session controller and existing timeline | Playback and album actions continue through the controller. Album art, type and narrow layout receive a small polish. |
| Notifications and message replies | Notification listener, notice queue and RemoteInput | Keep actual target and reply action. Add a labeled metal send control, preserve the draft while its notification remains open and clear it when locked or sent. |
| Internal timer, stopwatch, torch | IslandBus and Controls | Timer has a progress rail and labeled controls. Voice timer confirmation calls the existing timer. |
| External recording | Chrono notification models and source PendingIntents | External start/stop control belongs to its source app. Cancelling the island's speech session affects only its recognizer. |
| Other activities | Existing call, navigation, ride, delivery, battery, transfer, hotspot and alarm state | Keep the existing selection and routing. |
| Brief and settings | `SettingsRepo` and `ExtrasRepo` | Keep preferences, migrations and saved choices. Move volume, brightness, history and quick actions to Controls. Preserve clock styles, steps, weather and shortcuts. |
| Shelf and AI provider | No configured provider or selected shelf scope | Deferred. Production Voice displays recognized speech and supports only the explicit local timer confirmation. |
