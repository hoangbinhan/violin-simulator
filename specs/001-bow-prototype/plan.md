# Implementation Plan: Bow prototype

**Branch**: `001-bow-prototype` | **Spec**: [spec.md](spec.md)

## Technical Context

- **Language**: Kotlin 2.1 (app + core), C++17 (audio).
- **Dependencies**: AndroidX Compose (UI), Oboe 1.9.3 via prefab (audio). No other libraries.
- **Build**: Gradle 8.11.1, AGP 8.7.3, compileSdk/targetSdk 35, minSdk 26, NDK via AGP default.
- **Testing**: JUnit 4 on the pure-Kotlin `core` module (CI). No device tests yet.
- **Target**: Android phones, portrait.

## Structure

```
core/   pure Kotlin, no Android: Vec3, BowDir, BowProfile, StrokeDetector, AxisCalibrator,
        OffsetCalibrator, AccelVelocityEstimator, Song/Songs, Judge (+ unit tests)
app/src/main/cpp/   Oboe stream + synth (ViolinVoice, SqueakVoice, PluckVoice, TickVoice) + sequencer
app/src/main/java/.../
  audio/   NativeAudio (JNI), SongClock (stream timestamps → song time)
  input/   MotionInput (sensor thread, gyro or accel fallback)
  game/    BowEngine (sensor → detector → synth), GameSession, OffsetSession
  data/    Prefs (SharedPreferences)
  ui/      Compose screens: Strap, Home, AxisCal, OffsetCal, Game, Result, Free, Info
```

## Key decisions

1. **Gyroscope, not accelerometer, as the main signal.** Bowing with a phone is mostly a rotation
   around the elbow; angular velocity is clean, needs no integration, and responds within a sample.
2. **Axis learned by PCA** during calibration, so the grip does not have to be exact; pull is
   oriented positive by voting against the prompts.
3. **Sound driven on the sensor thread.** The detector runs in the sensor callback and writes the
   bow level to an atomic read by the audio callback. Worst-case added delay ≈ one audio burst.
4. **Song clock from presentation timestamps** (`AudioStream::getTimestamp(CLOCK_MONOTONIC)`),
   so judging lines up with what the player hears; falls back to frames written − latency.
5. **Offset calibration** absorbs sensor filtering, human reaction and any latency the timestamps
   miss; judged relative to the player.
6. **Motion-to-sound estimate** shown on screen = sensor delivery delay + ~5 ms smoothing + half
   an audio burst + stream output latency. It is an estimate, not an acoustic measurement.

## Risks

- Oboe output latency estimate can be wrong on some devices (OpenSL ES, Bluetooth).
- Cheap phones without a gyroscope get noticeably worse detection.
- Not built or run on a real device from the cloud session; CI builds the APK.
