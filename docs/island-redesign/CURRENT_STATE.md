# Baseline

Public checkout `Arusaky/Dynamic-Island-` at `ed882f03d15cb00fa6375febb97a0269c8af7a76` matches the package `com.akira.island`, version 1.7.4 (53), Android API 26–35, Gradle 8.14.3 and branch name recorded in the audit. The original ZIP and hash manifest were unavailable for byte-for-byte comparison.

`IslandService` hosts the drawing and touch accessibility windows. The native blur helper attaches a media subwindow, checks its actual placement, and controls its blur independently. `IslandOverlay` and `IslandBus` own activity arbitration and geometry. `Compact.kt` passes notification replies to the existing `Controls.sendReply`. `Expanded.kt` routes actual timers, media, notifications and external recordings to their existing actions.

The repository's `docs/maintenance-1.7.0/previews/brief-standard-clock.png` shows the nested clock card and large stock sliders. The brief's original screenshot was unavailable. `Expanded.kt`, `BriefPanel.kt`, `IdleExtras.kt` and `PinnedShortcutRow.kt` account for those visible elements. Both settings stores stay in place (`island/settings_v1` and `island_extras/settings`). Production voice has a separate lifecycle from notification-driven external recording controls.
