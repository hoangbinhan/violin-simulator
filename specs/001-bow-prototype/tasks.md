# Tasks: Bow prototype

## Phase 1: Setup
- [x] T001 Gradle project: `app` (Android, Compose, CMake/Oboe prefab) + `core` (pure Kotlin)
- [x] T002 Spec Kit layout (`.specify/`, `specs/001-bow-prototype/`)
- [x] T003 CI workflow: core tests + debug APK artifact on every push

## Phase 2: Core (pure Kotlin, unit-tested)
- [x] T010 StrokeDetector with hysteresis, smoothing, interpolated onsets (US3)
- [x] T011 AxisCalibrator: magnitude segmentation, PCA axis, pull orientation, median peak (US2)
- [x] T012 OffsetCalibrator: median click-to-onset gap and spread (US2)
- [x] T013 AccelVelocityEstimator fallback for phones without gyroscope
- [x] T014 Song model + Ode to Joy (public domain) with bowing, accents, accompaniment (US3)
- [x] T015 Judge: Perfect/Good/Miss, wrong direction, strong notes, combo, audience, stars (US3)

## Phase 3: Audio (C++/Oboe)
- [x] T020 Low-latency stream, reopen on disconnect, timestamps and latency queries
- [x] T021 Synth: bowed violin voice, squeak, plucks, ticks; sample-accurate sequencer
- [x] T022 JNI bridge

## Phase 4: App
- [x] T030 MotionInput on a high-priority sensor thread (gyro / accel)
- [x] T031 BowEngine: detector on the sensor thread → synth; latency readout
- [x] T032 Strap warning (US1), Home, Calibration 1/2 and 2/2 (US2)
- [x] T033 Game screen with huge arrows, color tint, flash, count-in, audience meter (US3)
- [x] T034 Result with tester questions, local log, share text (US3, US4)
- [x] T035 Free bow + Info screens (US4)

## Phase 5: Verify
- [x] T040 Core unit tests pass on CI
- [x] T041 Debug APK builds on CI
- [ ] T042 Run on 2–3 cheap Android phones; record latency readout and tester answers (owner)
