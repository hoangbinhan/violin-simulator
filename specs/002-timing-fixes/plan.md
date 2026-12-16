# Implementation Plan: Timing fixes

**Spec**: [spec.md](spec.md)

- `core/OffsetCalibrator.kt`: `OffsetLearner.adjust(currentMs, meanErrorMs, hits)` (pure, tested).
- `core/Judge.kt`: `meanErrorMs` and `hitCount` over Perfect/Good hits (already offset-corrected,
  so the mean is the residual error).
- `game/GameSession.kt`: on finish, call the learner and save through `BowEngine.setOffset`.
- `data/Prefs.kt`: `offsetSource` (NONE / MEASURED / LEARNED).
- `audio/SongClock.kt`: keep a timestamp anchor < 2 s old when a query fails; `probeTimestamps()`.
- `ui/CalibrationScreens.kt`: live stroke counter and flash; skip text.

Risk: a player who is late on purpose (or just late) drags the offset with them. That is fine for
a fun game: it makes the judge more forgiving, and the learner only moves halfway each song.
