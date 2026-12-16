# Violin Simulator (Vĩ Violin)

A funny music game where the phone is the violin bow. Swing it in time with the falling arrows,
and keep the audience happy.

What's in it: 4 public-domain songs (practice, easy, medium), pull/push plus strong and soft
strokes, an audience meter that walks out if you play badly enough (no sound effects or flashes:
just the violin and the music), a results screen with your most common mistakes, pause/resume, and self-tuning timing.

## Specs (Spec Kit)

Spec Kit is installed (`.specify/`, `/speckit-*` skills in `.claude/skills/`). One folder per
feature under [`specs/`](specs/), each with `spec.md`, `plan.md` and `tasks.md`:

| Spec | What |
| --- | --- |
| [001-bow-prototype](specs/001-bow-prototype/spec.md) | Bow detection, synth, calibration, one song |
| [002-timing-fixes](specs/002-timing-fixes/spec.md) | Offset learned after each song, honest song clock |
| [003-stage-and-results](specs/003-stage-and-results/spec.md) | Audience walkout, results, pause (reactions removed in 006) |
| [004-song-library](specs/004-song-library/spec.md) | Song list, strong/soft notes, settings |
| [005-low-end-phones](specs/005-low-end-phones/spec.md) | Buffer auto-tuning, cheaper synth, latency warnings |
| [006-quiet-feedback](specs/006-quiet-feedback/spec.md) | No stage effects, no judging sounds |
| [007-string-tilt](specs/007-string-tilt/spec.md) | Tilt the phone to pick one of the 4 strings (G D A E) |

Unchecked tasks in each `tasks.md` are the checks still to do on real phones.

## Get the APK

Every push runs the **Android build** workflow (GitHub → Actions). Open the latest run and download
the artifact `violin-debug-apk`, unzip, install `app-debug.apk`.

## How to play

1. Hold the phone upright like a bow, screen facing you. Use a wrist strap or hold it tight.
2. Swing sideways from the elbow: **KÉO (pull) = to the right**, **ĐẨY (push) = to the left**.
   Left-handed? Turn on "Cầm máy tay trái" in Cài đặt and the arrows flip.
3. Calibrate (about a minute), then pick a song. Timing calibration (step 2) is optional: the game
   also learns your offset after every song.
4. Wide arrows with a white rim (MẠNH) want a bigger, faster swing; see-through dashed ones (nhẹ)
   want a small, slow one. Swinging wildly makes the violin screech.
5. Strings (v0.3): tilt the phone to pick a string, like a real bow changes angle. Run
   "Chỉnh góc 4 dây" once: hold the Sol (G) angle, then the Mi (E) angle; Rê and La sit evenly
   between. In songs, notes fall in 4 lanes (Sol Rê La Mi) and the lit lane is the string you hold.
   A note on another string is a miss ("sai dây"). Turn it off in Cài đặt to play without tilting.

## Reading the latency line

Shown on the calibration and free-bow screens (the game screen keeps it out of the way):

- **Trễ ra loa**: output latency the audio stream reports (time from our audio code to the speaker).
- **Vung→tiếng ≈**: estimate of swing-to-sound = sensor delivery + ~5 ms smoothing + half an audio
  buffer + "Trễ ra loa". Under ~50 ms usually feels immediate; over ~100 ms feels late.
- **Cảm biến**: gyroscope events per second (higher is better; 200+ is good).
- **Lệch chỉnh**: your timing offset from calibration step 2, subtracted before judging.

The full numbers (audio API, exclusive mode, buffer size, glitches, Bluetooth or speaker, where the
offset came from) are on the "Thông số âm thanh" screen, with plain warnings when something makes
the game feel late, and can be shared as text.

## Build locally

```
./gradlew :core:test :app:assembleDebug   # needs Android SDK + NDK
cd core && gradle test                     # core logic only, no Android SDK needed
```

Assets and licenses: [`ASSETS_LICENSES.md`](ASSETS_LICENSES.md).
