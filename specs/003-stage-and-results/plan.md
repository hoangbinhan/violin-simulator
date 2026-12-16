# Implementation Plan: Stage reactions, audience and results

**Spec**: [spec.md](spec.md)

- `core/Judge.kt`: audience rules, grace notes, `failed`, `JudgeEvent` stream to a listener,
  strength verdicts (`onStrokeEnd(note?, ratio)`), per-mistake counts, `topMistakes()`.
- `core/Stage.kt`: `StageDirector` maps events to `Reaction`s (pure, tested).
- `cpp/Synth.h`: `FxVoice` (screech, snap, applause, throw, sad horn, bravo). All synthesized: no
  recorded assets. Triggered through lock-free request counters (`AudioEngine::fx`).
- `game/GameSession.kt`: state machine READY/PLAYING/PAUSED/FAILED/FINISHED; maps reactions to
  sounds and to timed `StageShow`s; pause/resume through `Song.resumeEvents` and a song clock whose
  frame 0 may lie in the past.
- `ui/GameScreen.kt`: audience bar, flying emoji, banners, pause and walkout overlays.
- `ui/ResultScreen.kt`: rewritten; `mistakeTip()`.
