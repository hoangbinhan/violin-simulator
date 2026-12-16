# Feature Specification: Song library and settings

**Feature Branch**: `004-song-library`
**Created**: 2026-12-16
**Status**: Implemented (not yet run on a real phone)
**Input**: Requirements doc (v1 = public-domain classical songs, techniques mạnh/nhẹ). Only
public-domain melodies, arranged and synthesized in code (see ASSETS_LICENSES.md).

## User Scenarios & Testing

### User Story 1 - Pick a song (Priority: P1)

**Acceptance Scenarios**:
1. Home lists the songs with title, composer, tempo, difficulty, the techniques it uses
   (kéo/đẩy, mạnh, nhẹ, nhanh) and the best score and stars.
2. Songs: Twinkle Twinkle (Bài tập, never fails), Ode to Joy (Dễ), Canon in D (Vừa, soft then
   strong), Jingle Bells (Vừa, fast eighths).
3. Songs are locked until calibration step 1 is done.

### User Story 2 - Strong and soft notes (Priority: P1)

**Acceptance Scenarios**:
1. Strong notes are wider with a white rim and "MẠNH"; soft notes are narrower, see-through,
   dashed, "nhẹ". The bottom label says "KÉO → MẠNH" / "KÉO → nhẹ".
2. A soft note bowed above 0.9× the typical strength drops Perfect to Good ("nhẹ tay thôi…");
   a strong one under 1.1× does too ("mạnh tay lên!").

### User Story 3 - Settings (Priority: P2)

**Acceptance Scenarios**:
1. Audience walkout on/off (default on), cue ticks on/off, left hand (mirrors arrows, labels and
   bars; recalibrate after switching).

## Out of scope (still)
Slurs, staccato, string crossing, own recordings, more than 4 songs, unlocks/prices (the price,
name and market are not decided).
