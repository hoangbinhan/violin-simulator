# Feature Specification: Bow prototype (push/pull, one song)

**Feature Branch**: `001-bow-prototype`
**Created**: 2026-12-16
**Status**: Implemented (not yet run on a real phone)
**Input**: Requirements doc "Game violin: tài liệu nghiệp vụ" (basic mode) and the decision to first
build a throwaway prototype that tests the two biggest risks: audio latency between the swing and
the sound on cheap Android phones, and whether a player can read the screen while swinging it.

## User Scenarios & Testing

### User Story 1 - Safety warning on first launch (Priority: P1)

A new player opens the app and is told to hold the phone firmly (wrist strap or strap case) and
clear the space around them before anything moves.

**Acceptance Scenarios**:
1. **Given** a fresh install, **When** the app opens, **Then** the strap warning shows first.
2. **Given** the player confirmed once, **When** the app opens again, **Then** it goes to the menu.

### User Story 2 - Calibration (Priority: P1)

The player teaches the game how they swing (direction and strength), then how late their strokes
land compared with the beat they hear.

**Why this priority**: force and timing are judged relative to calibration; without it the
scoring is unfair and the latency compensation is unknown.

**Independent Test**: run calibration on a phone; the result screens show consistency, axis share,
typical strength, the timing offset and its spread.

**Acceptance Scenarios**:
1. **Given** step 1, **When** the player makes 8 alternating strokes as prompted (pull = right,
   push = left), **Then** the game finds the swing axis, orients it so pull is positive and stores
   the median stroke strength.
2. **Given** strokes that do not follow the prompts (< 75% match) or wobble in many directions
   (< 50% energy on one axis), **Then** step 1 asks to retry with a reason.
3. **Given** step 2, **When** the player strokes once per click (4 count-in + 16 clicks),
   **Then** the median gap between click and stroke onset is stored as the offset (clamped ±250 ms)
   and later subtracted before judging.

### User Story 3 - Play one short song with push/pull (Priority: P1)

The player bows "Ode to Joy" (Beethoven, public domain). Big arrows fall to a line; the player
swings in the arrow's direction when it reaches the line. The game picks the pitch; the player's
swing speed drives the loudness and brightness of the violin sound in real time.

**Acceptance Scenarios**:
1. **Given** a stroke within ±90 ms of a note in the right direction, **Then** it is Perfect;
   within ±180 ms it is Good; the wrong direction is a Miss with a comic squeak; a note with no
   stroke becomes a Miss when its window passes.
2. **Given** a strong (accented) note, **When** the stroke peak is under 1.1× the calibrated
   typical strength, **Then** Perfect is downgraded to Good ("not strong enough"). Wide tolerance.
3. **Given** consecutive hits, **Then** the combo multiplier grows ×1 → ×4 (every 10 hits), the
   audience meter rises on hits and drops on misses. The prototype never fails the song.
4. **Given** the song ends, **Then** the result shows score, 1–3 stars, counts, mean timing error and
   two quick tester questions (could you read the screen? did the sound match your hand?).

### User Story 4 - See and share latency numbers (Priority: P1)

Every bowing screen shows a small readout: output latency reported by the audio stream, the
estimated motion-to-sound latency, the sensor rate, and the calibrated offset. A free-bow screen
lets the player feel the latency without a song. Results and measurements can be shared as text so
testers can send them back.

### Edge Cases

- Phone without a gyroscope: fall back to the accelerometer with a leaky-integrated velocity; warn
  that detection is weaker.
- Audio stream lost (headphones plugged/unplugged, app sent to background): the song stops and the
  app returns to the menu; the stream reopens automatically.
- Bluetooth headphones: latency will be much higher; the readout shows it.

## Requirements

### Functional Requirements

- **FR-001**: Show the strap/space warning on first launch; remember confirmation locally.
- **FR-002**: Read the gyroscope at the fastest rate on a dedicated thread; fall back to the
  accelerometer when there is no gyroscope.
- **FR-003**: Detect stroke onsets and ends with hysteresis on the speed along the calibrated axis;
  timestamps interpolated to the threshold crossing.
- **FR-004**: Drive a synthesized violin voice directly from the sensor thread (no UI-thread hop);
  loudness and brightness follow swing speed.
- **FR-005**: Use a low-latency native audio stream (Oboe, LowLatency + Exclusive when available).
- **FR-006**: Map judging to what the player hears using the stream's presentation timestamps,
  then subtract the calibrated offset.
- **FR-007**: Calibration step 1 (axis + strength) and step 2 (timing offset) as in User Story 2.
- **FR-008**: One public-domain song with push/pull notes, a few strong notes, plucked
  accompaniment, count-in and optional high/low cue ticks (high = pull, low = push).
- **FR-009**: Perfect/Good/Miss, combo multiplier, audience meter, stars, result screen.
- **FR-010**: Huge, high-contrast arrows; bottom of screen tinted with the next note's direction
  color; full-screen flash per judgement.
- **FR-011**: Latency readout on bowing screens; free-bow screen; shareable measurement text;
  local log of the last 20 plays with tester answers.
- **FR-012**: No copyrighted assets; all sounds synthesized; licenses recorded.

### Key Entities

- **BowProfile**: motion source, axis, typical peak, offset.
- **Song / Note**: beat, length, pitch, direction, strong flag; accompaniment events.
- **Judge**: per-note marks, score, combo, audience, stats.

## Success Criteria

- **SC-001**: On each test phone, the readout's "Vung→tiếng" estimate and the tester's feel are
  recorded (target: under ~50 ms feels immediate; over ~100 ms is a problem to solve).
- **SC-002**: Testers answer "could you read the screen while swinging?" after each play.
- **SC-003**: At least 3 of 5 testers replay the song on their own (go-on condition from the
  requirements doc).

## Assumptions

- Phone held upright like a bow, screen toward the face, swung sideways from the elbow.
- Android 8.0+ (AAudio). Portrait only. Vietnamese UI only for the prototype.
- No purchases, menus of songs, settings or comic reactions beyond the squeak in this prototype.
