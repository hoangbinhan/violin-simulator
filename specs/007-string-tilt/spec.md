# Feature Specification: Four strings by tilting the phone

**Feature Branch**: `007-string-tilt`
**Created**: 2026-12-16
**Status**: Implemented (not yet run on a real phone)
**Input**: Hoang: "violin có 4 dây, người chơi kéo vĩ điều chỉnh góc độ để đàn cho 4 dây đó" and
"ok làm 1 bản có thể đổi nốt nhạc với 4 góc độ tôi test thử" (make a build that changes notes with
4 angles so I can test it).

## Idea

A real violinist reaches the G, D, A and E strings by changing the angle of the bow. Here the phone
is the bow, so the angle the phone is tilted to picks one of 4 strings. The swing itself (push/pull)
still makes the sound; the tilt only decides which string sounds.

## User Scenarios & Testing

### User Story 1 - Set the string angles once (Priority: P1)

The player tells the game where their lowest and highest strings are, holding the phone the way
they bow.

**Acceptance Scenarios**:
1. **Given** a new screen "Chỉnh góc 4 dây", **When** the player holds the phone at the angle they
   want for the G string (Sol) and taps "Đo", **Then** after a 3-2-1 countdown (so the tap does not
   move the phone) the game averages the angle for about 0.7 s and stores it.
2. The same for the E string (Mi). The two middle strings sit evenly in between.
3. **Given** the two angles are less than 24° apart, **Then** the game says the gap is too small and
   asks to tilt further. Nothing is saved.
4. **Given** the player tilted the phone around the same axis they bow with (so bowing would change
   the string), **Then** the game warns and asks them to tilt the other way (raise or lower the
   elbow), and nothing is saved.
5. After saving, a live view shows the 4 strings and which one the current angle picks.

### User Story 2 - The tilt picks the string while bowing (Priority: P1)

**Acceptance Scenarios**:
1. The angle is read from the phone's fused orientation (Android game rotation vector, i.e. gyro +
   accelerometer, no compass), with the gravity sensor and then a smoothed accelerometer as fallbacks.
2. The angle is measured around an axis kept at right angles to the calibrated bow axis, so the
   push/pull swing itself barely moves the angle.
3. Each string owns an equal quarter of the range. Leaving a string needs 5% of the range past the
   border (hysteresis), so the string does not flicker at a border.
4. Angles beyond G or beyond E stay on G or E.

### User Story 3 - Free play on 4 strings (Priority: P1)

**Acceptance Scenarios**:
1. "Kéo tự do" shows the 4 strings (Sol, Rê, La, Mi) with the one picked by the tilt highlighted
   and a marker for the current angle. Bowing plays that open string: G3, D4, A4, E5.
2. Changing tilt mid-stroke changes the note right away (smooth glide, no click).
3. If the string angles were not set yet, the screen offers the 4 buttons as before and a button to
   set the angles.

### User Story 4 - Songs that need string changes (Priority: P1)

**Acceptance Scenarios**:
1. Every melody note gets the string a violinist would use in first position: G for G3–C#4,
   D for D4–G#4, A for A4–D#5, E for E5 and up.
2. **Given** string mode is on (angles set and the setting on), **Then** notes fall in 4 lanes, one
   per string, left to right G D A E, and the lane of the current tilt is lit. The bottom label says
   the direction and the string ("KÉO → · La").
3. **Given** a stroke with the right direction and timing but the wrong string, **Then** it is a miss
   ("sai dây"), shown in the same small still word as other judgements (spec 006: no sound effect).
   A stroke counts as the right string if either the held string or the nearest string (without
   hysteresis) matches, a little slack at borders.
4. **Given** the player bows on another string, **Then** the violin plays the note shifted by the
   interval between the strings (same finger, other string), as on a real violin. This is the violin
   tone itself, not a judging sound.
5. Two new practice songs: "Bốn dây buông" (open strings G D A E, slow, the audience never leaves)
   and "Gam Sol trưởng 2 quãng tám" (G major scale up and down, uses all 4 strings). Easy songs keep
   to 2 strings (Twinkle, Jingle Bells use D and A); Ode to Joy uses 3; Canon uses 3.
6. The song list shows which strings each song uses ("dây Rê, La").
7. The result screen counts "sai dây" mistakes with a tip.

### User Story 5 - Turn it off (Priority: P2)

**Acceptance Scenarios**:
1. Settings has "Đổi dây bằng nghiêng máy" (on by default). Off, or angles not set: the game plays as
   in v0.2.1 (one lane, the game picks the pitch, strings are not judged).

## Out of scope

- Playing two strings at once (double stops), left-hand fingers, vibrato control.
- Per-song tilt sensitivity or a 2-string-only mode with wider zones.

## Success Criteria

- SC-001: On a real phone, holding still at each of the 4 calibrated positions gives the matching
  string every time; bowing normally at one position does not switch strings.
- SC-002: Pure-logic tests cover the angle maths (including a full push/pull swing not changing
  the string), hysteresis, string assignment and judging the wrong string.
