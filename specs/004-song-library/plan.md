# Implementation Plan: Song library and settings

**Spec**: [spec.md](spec.md)

- `core/Song.kt`: `Dynamic` (NORMAL/STRONG/SOFT), `Difficulty`, `Song.id/blurb/canFail`,
  `Song.build(..., chords, strongAt, softAt, beatsPerBar, ...)`, `resumeEvents()`.
- `core/Songs.kt`: four songs + `byId`. Every note alternates pull/push; tests check the songs are
  well formed (contiguous, violin range, no stroke faster than 0.25 s).
- `ui/MenuScreens.kt`: `SongCard` list on Home, `SettingsScreen`.
- `data/Prefs.kt`: best score/stars per song (migrates the prototype's single best score),
  `audienceCanLeave`, `leftHanded`.
- `ui/Components.kt`: `Hand.left`, `pointsRight()`, `arrowLabel()` used by every arrow and bar.
