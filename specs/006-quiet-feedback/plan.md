# Implementation Plan: Quiet feedback

**Branch**: `006-quiet-feedback` | **Date**: 2026-12-16 | **Spec**: [spec.md](spec.md)

## Summary

Delete the comic reactions end to end instead of hiding them behind a flag: the player asked for
them gone, and dead sound code is easy to re-wire by mistake.

## Changes

| Layer | File | Change |
| --- | --- | --- |
| core | `Stage.kt` | Deleted (`Reaction`, `StageDirector`); its test removed from `GameplayTest` |
| native | `Synth.h` | `SqueakVoice`, `FxType`, `FxVoice` deleted |
| native | `AudioEngine.h/.cpp` | Squeak/FX request counters, voices and mixing removed |
| native | `native-lib.cpp` | `nativeSqueak`, `nativeFx` JNI functions removed |
| app | `NativeAudio.kt` | `nativeSqueak`, `nativeFx`, `Fx`, `fx()` removed |
| app | `GameSession.kt` | No `StageDirector`, no shows, no strength notes, no sounds on finish or walkout |
| app | `GameScreen.kt` | `drawStage`, flash and strength remarks removed; small still judgement word; plain walkout text, 2 s |
| app | `MenuScreens.kt` | Walkout setting text no longer mentions sandals |

Judging, scoring, the audience meter and the results screen are unchanged.

## Verification

- `core` unit tests (JUnit) on the desktop.
- `clang++ -fsyntax-only` on `AudioEngine.cpp` and `native-lib.cpp` against Oboe headers.
- CI builds the debug APK. Not run on a real phone.
