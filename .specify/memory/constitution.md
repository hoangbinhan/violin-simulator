# Violin Simulator Constitution

Layout follows GitHub Spec Kit (`.specify/` + `specs/NNN-feature/`). Spec Kit was installed with
`specify init --here --integration claude` (spec-kit 1.5.2.dev0): templates and scripts live in
`.specify/`, agent skills (`/speckit-specify`, `/speckit-plan`, `/speckit-tasks`, ...) in
`.claude/skills/`. Spec 001 was written before the CLI ran and follows the same layout.

## Core principles

1. **Spec first.** Every feature gets `specs/NNN-name/spec.md` (what and why), `plan.md` (how) and
   `tasks.md` (checklist) before or alongside the code.
2. **The hand makes the sound.** Motion-to-sound latency is the product. Audio runs on a native
   low-latency path (Oboe); nothing on the sensor → audio path may wait on the UI thread.
3. **Fair judging.** Force and timing are judged relative to the player's own calibration, with
   wide tolerance. A player should never feel scored unfairly.
4. **Readable while moving.** Anything the player must read during play is huge, high-contrast and
   backed by sound or color cues.
5. **No copyrighted assets.** Only public-domain melodies, sounds synthesized in code, and assets
   whose license is recorded in `ASSETS_LICENSES.md`. Never copy another app's name, art or UI.
6. **Testable core.** Detection, calibration and scoring live in the pure-Kotlin `core` module
   with unit tests that run on CI for every push.

## Workflow

- Work lands on `master`; CI ("Android build") runs core tests and builds a debug APK artifact.
- The owner tests as an end user on real phones.

**Version**: 1.1.0 | **Ratified**: 2026-12-16 | **Last Amended**: 2026-12-16
