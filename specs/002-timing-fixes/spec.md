# Feature Specification: Timing fixes (offset and song clock)

**Feature Branch**: `002-timing-fixes`
**Created**: 2026-12-16
**Status**: Implemented (not yet run on a real phone)
**Input**: First real-phone readout (Xiaomi 13, Android 16): swing→sound ~42 ms, but "Lệch đã
chỉnh: 0 ms" and "Đồng hồ bài: ước tính". Hoang asked the game to tune itself, since there are no
testers to calibrate with.

## Findings

- **Offset 0 ms**: no maths bug. The offset is only saved when calibration step 2 matches ≥ 6 of
  16 clicks, and Play unlocks after step 1, so a skipped or failed step 2 leaves 0 ms. Nothing on
  screen showed that strokes were being counted during step 2.
- **"ước tính"**: the readout only reported the anchor taken during a song. Outside a song (where
  the readout is read) it always said "estimated", even on phones with real timestamps.

## User Scenarios & Testing

### User Story 1 - The game learns the offset by itself (Priority: P1)

**Acceptance Scenarios**:
1. **Given** a finished song with ≥ 12 hits whose mean timing error is ≥ 8 ms, **Then** the offset
   moves halfway toward the error (clamped ±250 ms), is saved as "tự học sau bài", and the results
   screen says so.
2. **Given** fewer hits or a smaller error, **Then** the offset stays as it is.

### User Story 2 - Step 2 shows that it hears the strokes (Priority: P1)

**Acceptance Scenarios**:
1. **Given** step 2 is running, **When** a stroke is detected, **Then** "Đã nhận N cú vung" counts
   up and flashes green.
2. **Given** too few matches, **Then** the player can skip and is told the game will learn instead.
3. The readout shows where the offset came from: chưa đo / đã đo / tự học sau bài.

### User Story 3 - Honest song clock (Priority: P2)

**Acceptance Scenarios**:
1. **Given** the readout outside a song, **Then** it asks the stream for a timestamp right then.
2. **Given** a single failed timestamp query during a song, **Then** the clock keeps the last real
   timestamp (up to 2 s old) instead of switching to the frame estimate.

## Success Criteria
- SC-001: after 1–2 songs a player who skipped step 2 gets an offset within ~10 ms of their real one.
- SC-002: on AAudio phones the readout says "timestamp của loa".
