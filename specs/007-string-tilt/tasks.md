# Tasks: Four strings by tilting the phone

- [x] T001 Spec, plan, tasks (this folder)
- [x] T002 `ViolinString` + first-position `stringFor(midi)`; `Note.string` filled in `Song.build`
- [x] T003 `StringTilt` calibration maths + `StringSelector` with hysteresis
- [x] T004 Unit tests: zone mapping, hysteresis, swing about the bow axis keeps the string, rejects small span and tilt about the bow axis
- [x] T005 Judge: wrong string = miss (`WRONG_STRING`), slack via nearest string; tests
- [x] T006 Songs: "Bốn dây buông", "Gam Sol trưởng 2 quãng tám"; `Song.strings` for the song list
- [x] T007 MotionInput: game rotation vector / gravity / accel fallback on the motion thread
- [x] T008 BowEngine: selector, pitch follows string (note + string shift), free-play open strings
- [x] T009 Prefs: save string calibration and the string-mode setting
- [x] T010 StringCalScreen (3-2-1 countdown, average 0.7 s, warnings, live 4-string view)
- [x] T011 FreeScreen with live 4-string view; game screen 4 lanes + lit current string; "sai dây" word
- [x] T012 Settings switch, home button, song card strings, result tip; version 0.3.0
- [ ] T013 Real phone: hold still at each of the 4 positions, bow at each, check no flicker (Hoang)
