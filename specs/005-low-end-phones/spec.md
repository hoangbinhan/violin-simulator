# Feature Specification: Cheaper phones

**Feature Branch**: `005-low-end-phones`
**Created**: 2026-12-16
**Status**: Implemented (only tested on a flagship so far)
**Input**: The only real test was a Xiaomi 13. Cheap Androids have slower CPUs, bigger audio
buffers, slower sensors, and many players use Bluetooth earbuds.

## User Scenarios & Testing

### User Story 1 - No crackles on slow phones (Priority: P1)
1. The stream starts at 2 bursts; each glitch (underrun) adds a burst, up to 8 (Oboe LatencyTuner).
2. The synth's accompaniment and clicks use no sin/exp per sample (rotating oscillator,
   multiplicative envelopes), so a full chord costs far less CPU.
3. Game screen text layouts are cached instead of re-measured every frame.

### User Story 2 - Say why it feels late (Priority: P1)
Home (top 2) and the readout list plain warnings:
1. Sound going to Bluetooth (or a Bluetooth device connected) → 150–300 ms delay, use the speaker.
2. Swing→sound over 80 ms → scoring is still fair (offset), but the sound lags the hand.
3. No AAudio low-latency stream.
4. Glitches so far, and the buffer the tuner raised it to.
5. Motion sensor under 100 Hz.

## Success Criteria
- SC-001: no audible crackle on a 2019-era budget phone during Jingle Bells.
- SC-002: a Bluetooth player sees the warning before playing.
