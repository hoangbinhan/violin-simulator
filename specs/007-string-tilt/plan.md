# Implementation Plan: Four strings by tilting the phone

**Spec**: [spec.md](spec.md)

## Approach

- **Angle source** (`app/.../input/MotionInput.kt`): also listen to `TYPE_GAME_ROTATION_VECTOR`
  (fallback `TYPE_GRAVITY`, then `TYPE_ACCELEROMETER` low-passed) on the same high-priority motion
  thread at 100 Hz. Gravity in phone coordinates is the third row of the rotation matrix.
- **Angle maths** (`core/StringTilt.kt`, pure Kotlin, unit tested):
  - Calibration stores the gravity direction at G (`gG`) and at E (`gE`) plus the bow axis `a`.
  - Tilt axis `n = gG × gE`, made perpendicular to `a` (`n' = n - (n·a)a`). A bow swing is a
    rotation about `a`; with `n' ⟂ a` it changes the measured angle only to second order.
  - Angle of the current gravity about `n'`, measured from `gG`, divided by the angle of `gE` gives
    a position 0 (G) … 1 (E).
  - Rejected when the span is under 24° or when `n` is mostly along `a` (|n'| < 0.5).
- **String picking** (`core/StringSelector`): 4 equal zones, centres 0, 1/3, 2/3, 1, hysteresis 0.05.
- **Strings** (`core/ViolinString.kt`): G3/D4/A4/E5 open notes, first-position assignment
  `stringFor(midi)`, `Note.string` filled by `Song.build`.
- **Pitch** (`game/BowEngine.kt`): the engine keeps the note being played and its string; on every
  tilt change it sends `midi + open(current) - open(note string)` to the synth. Free play: open string.
- **Judging** (`core/Judge.kt`): `onStroke(time, dir, held, nearest)`; `checkStrings` flag; new
  `MissReason.WRONG_STRING` and `Mistake.WRONG_STRING`.
- **UI**: new `StringCalScreen`; `FreeScreen` shows the 4 strings; game screen draws 4 lanes when
  string mode is on; song card lists strings; settings switch; result tip.
- **Storage** (`data/Prefs.kt`): `string_cal` (gG, gE, axis) and `string_mode`.

## Risks to check on a real phone

- How well the game rotation vector holds the angle during a fast swing on the Xiaomi 13.
- Whether 4 zones over a comfortable wrist/elbow range are wide enough to hit reliably.
