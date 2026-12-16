# Feature Specification: Stage reactions, audience and results

**Feature Branch**: `003-stage-and-results`
**Created**: 2026-12-16
**Status**: Partly superseded by [006-quiet-feedback](../006-quiet-feedback/spec.md): the comic
reactions (User Story 1) and the sad horn were removed at the player's request. Walkout and results remain.
**Input**: Requirements doc (game nhạc hài: audience meter, funny reactions, results screen) and the
coordinator's list: screech, string snap, sandals, audience meter that can fail, combo, results with
stars, common mistakes and replay. Resolves the doc's open question "fail mid-song or not": yes,
by default, with a setting to turn it off.

## User Scenarios & Testing

### User Story 1 - The audience reacts (Priority: P1)

**Acceptance Scenarios** (rules live in `core/Stage.kt`, sounds are synthesized):
1. Wrong direction → comic squeak and "SAI CHIỀU!".
2. Every 3rd miss in a row → a string snaps ("PỰC! Đứt dây").
3. Audience below 35 and a miss, stray or too-hard stroke → a sandal or tomato flies in from a
   bottom corner and lands with "BỘP!" (at most one per second, alternating).
4. Combo 10, 20… → applause banner; combo 30, 60… → "BRAVO" with whistles.
5. A stroke over 2.4× the typical strength (3× on strong notes) → the violin screeches.
6. Song finished with 3 stars → ovation (roses, bravo sound); 1–2 stars → applause.

### User Story 2 - The audience can walk out (Priority: P1)

**Acceptance Scenarios**:
1. The meter starts at 60: +3 Perfect, +1.5 Good, −9 miss, −2 stray, −4 too hard, −1 wrong strength.
2. During the first 6 notes it cannot drop below 1 (no instant fail while finding the rhythm).
3. **Given** the meter reaches 0, **Then** the music stops, a sad horn plays, "Khán giả bỏ về hết!"
   shows for ~2.8 s, then the results with 0 stars.
4. The practice song and the setting "Khán giả có thể bỏ về giữa bài" (off) never fail.
5. The meter is a face (😍 … 🤬) plus a bar at the top, readable from arm's length.

### User Story 3 - Results that say what to fix (Priority: P1)

**Acceptance Scenarios**:
1. Shows song, stars, score (and "kỷ lục mới!"), the audience's verdict, accuracy %, counts, best combo.
2. Lists up to 3 mistakes that happened ≥ 2 times, most frequent first, each with a one-line tip.
3. Buttons: Chơi lại, Chọn bài khác, Khoe điểm (share text; a funny one when they walked out).
4. Best score and stars are saved per song. The prototype's tester questions are gone.

### User Story 4 - Pause and resume (Priority: P2)

**Acceptance Scenarios**:
1. A "Dừng" button pauses; leaving the app or an audio route change also pauses (the prototype
   dropped back to the menu).
2. Resume plays a 3-beat count-in, then continues from where it stopped.
