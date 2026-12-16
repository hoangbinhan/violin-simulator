# Implementation Plan: Cheaper phones

**Spec**: [spec.md](spec.md)

- `cpp/AudioEngine.*`: `oboe::LatencyTuner` (min 2, max 8 bursts) called in the callback; xrun count
  and device id in the info string.
- `cpp/Synth.h`: `Rotor` oscillator; `PluckVoice`/`TickVoice` rewritten with it.
- `game/BowEngine.kt`: output device type via `AudioManager.getDevices`, `warnings()`.
- `ui/GameScreen.kt`: `rememberTextMeasurer(cacheSize = 48)`; latency HUD removed from the game.
