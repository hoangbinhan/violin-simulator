# Violin Simulator (prototype)

A funny music game where the phone is the violin bow. This first build is a **prototype** made to
answer two questions on real, cheap Android phones:

1. Does the sound come out fast enough after the swing (audio latency)?
2. Can a player read the screen while swinging the phone?

Spec: [`specs/001-bow-prototype/spec.md`](specs/001-bow-prototype/spec.md).

## Get the APK

Every push runs the **Android build** workflow (GitHub → Actions). Open the latest run and download
the artifact `violin-prototype-debug-apk`, unzip, install `app-debug.apk`.

## How to play

1. Hold the phone upright like a bow, screen facing you. Use a wrist strap or hold it tight.
2. Swing sideways from the elbow: **KÉO (pull) = to the right**, **ĐẨY (push) = to the left**.
3. Calibrate (about a minute), then play "Ode to Joy".

## Reading the latency line

Shown at the top of every bowing screen:

- **Trễ ra loa**: output latency the audio stream reports (time from our audio code to the speaker).
- **Vung→tiếng ≈**: estimate of swing-to-sound = sensor delivery + ~5 ms smoothing + half an audio
  buffer + "Trễ ra loa". Under ~50 ms usually feels immediate; over ~100 ms feels late.
- **Cảm biến**: gyroscope events per second (higher is better; 200+ is good).
- **Lệch chỉnh**: your timing offset from calibration step 2, subtracted before judging.

The full numbers (audio API, exclusive mode, buffer size) are on the "Thông số" screen and can be
shared as text.

## Build locally

```
./gradlew :core:test :app:assembleDebug   # needs Android SDK + NDK
cd core && gradle test                     # core logic only, no Android SDK needed
```

Assets and licenses: [`ASSETS_LICENSES.md`](ASSETS_LICENSES.md).
