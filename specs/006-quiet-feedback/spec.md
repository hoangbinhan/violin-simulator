# Feature Specification: Quiet feedback (no stage effects, no judging sounds)

**Feature Branch**: `006-quiet-feedback`
**Created**: 2026-12-16
**Status**: Implemented (not yet run on a real phone)
**Input**: Hoang, after playing v0.2.0: "bỏ các hiệu ứng effect, âm thanh chấm điểm đi. tôi thấy nó
rất phiền" (remove the effects and the scoring sounds, they are very annoying).
**Supersedes**: the reaction parts of [003-stage-and-results](../003-stage-and-results/spec.md)
(User Story 1 and the sad horn in User Story 2).

## User Scenarios & Testing

### User Story 1 - Playing is quiet apart from the music (Priority: P1)

While playing, the only sounds are the violin the player bows, the plucked accompaniment, the
count-in and (if turned on in settings) the cue ticks.

**Acceptance Scenarios**:
1. A wrong-direction stroke, a miss, a too-hard stroke or a combo milestone plays no sound.
2. Finishing a song plays no applause or bravo; the audience walking out plays no horn.
3. The native engine has no effect voices left (squeak and FX code removed), so nothing can trigger them.

### User Story 2 - No visual effects on the play screen (Priority: P1)

**Acceptance Scenarios**:
1. No full-screen color flash on a judgement, no flying sandals or tomatoes, no "BỘP!", "PỰC!",
   applause or bravo banners, no roses, no shaking text, no strength remarks.
2. The judgement is a small, still word above the hit line (hoàn hảo / tốt (sớm|trễ) / trượt /
   sai chiều) for 0.5 s, in the grade's color. It is information, not an effect.
3. Score, combo and the audience face + bar at the top stay as they were.

### User Story 3 - Walkout without fuss (Priority: P2)

**Acceptance Scenarios**:
1. **Given** the meter reaches 0, **Then** the music stops, a plain still text "Khán giả đã bỏ về /
   Bài dừng ở đây." shows for 2 s, then the results.
2. The walkout setting still works; its description no longer mentions sandals.

## Decisions (quiet option chosen where the ask was open)

- The judgement word stays, smaller (24 sp, was 44 sp) and lower-case, without the flash.
- The audience meter (face + bar) stays: it is a still indicator, not an effect.
- The results screen keeps its one-line audience verdict text; it has no sound or animation.
- Count-in and cue ticks stay: they keep time, they do not score.
- The effect code is deleted, not just switched off: `core/Stage.kt`, `FxVoice`, `SqueakVoice`,
  `nativeFx`, `nativeSqueak`.

## Success Criteria

- SC-001: Playing a full song badly and well produces no sound other than violin, accompaniment and ticks.
- SC-002: Nothing on the play screen moves except the falling notes, the bow bar, the count-in and the meter.
