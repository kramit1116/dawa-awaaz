# Progress

- Done: core (milestone 1), the moment (2), family side (4), month page and backup (5), screen-reader and large-letter checks (6).
- Milestone 3: CI run 51619334997 on `fd5efc6` is green, four rings of four including deep Doze (`results/alarms.json`).
  Since then only one small change not yet run in CI: playing a recording back restores the alarm volume (session test).
  Next: review.
- Done since: the phone's own speech when no voice is recorded (not heard on any device).
- Core decisions beyond the design: the ring steps are 0, 5, 15, 30 minutes from the dose's time; nothing rings once
  it is late; "late" is at most 12 hours on; a press stamped before the dose's time or after "now" is ignored.
- App decisions beyond the design: the sound is owned by the service alone (the page only shows); with several medicines
  the "by mistake" button stays 4 seconds before the next one, not 10; the day page turns at 4 a.m.
- Review fixes (2026-12-24): findings 1-10, 12 and 13 are fixed, each with a test in `session/`. Finding 11 and the emulator half of 5
  (a fifth ring, unlocked with another app open, pictures `shots/unlocked-*.png`) wait for a green CI run. Run 51695784752: the four locked
  rings green; in the fifth no ring had come by the time the app was opened, and opening it started one. Probable cause, not proven: the
  script reopened the app behind a locked or dark screen, so it never planned the ring (the same household planned it correctly in a
  session test). `ci/alarms.py` now wakes the screen, checks the plan, and prints why if silent. Third push of 2026-12-25 sent.
  Green (look at the two pictures where they can be downloaded, update `results/alarms.json`), then `done dawa-awaaz recheck`.
- Run 51701077070 (third of 2026-12-25): locked, deep Doze and Do Not Disturb green. The ring after a restart sounded but its
  page did not come: the lock screen was lit with the shade down, and the script, unlike for the other rings, had not put the
  screen to sleep. The unlock that followed failed too, so the fifth ring never ran. `ci/alarms.py` now sleeps the screen
  before that ring and checks that the unlock took. Not yet run: push `claude/build:claude/ci` on 2026-12-26 or later.
  Until then finding 11 and the emulator half of 5 stay unproven.
- Recheck 1 (2026-12-25): A to E fixed, each with a test. A: put-away and recorded-over voices are kept under numbers
  (`<id>.awayN.wav`, in the backup with their dates) and listed on the voice page. B: a shutdown note is good for one
  restart, and is dropped if the phone did not go down. C: stock uses the evening a night belongs to. D: the last ring
  to stop puts the volume back. E: "Remove this medicine", and its question says the voices go too.
  Still owed: the CI run below (finding 11 and the emulator half of 5).
- Experience list from the first review, done early (2026-12-25, while CI waited): 1 (opening the app when a dose is a
  little late shows it large and silent; a ring page already on the screen stays there; no new note after a restart),
  2 (the day page says the present time of day by itself, unless a screen reader is on; a loudspeaker on each band),
  3, 4, 5, 6, 7, 8, 9, 10. Tests in `ExperienceTest` and `FamilyTest`; pictures looked at. Not yet built by the real
  Android build or lint: the next CI run does that. Speech and screen brightness are untried on any device.
- Run 51883051189 (third of 2026-12-26, `3a1985c`): the four locked rings green. In the fifth (phone in hand) the sound
  came and the app, once opened, showed the page and stopped it, but no note with the medicine was seen 2 seconds after
  the sound. Cause: Android 12 and later hold a foreground service's note back about 10 seconds. Fixed afterwards with
  `FOREGROUND_SERVICE_IMMEDIATE` (test in `SoundStartsTest`); `ci/alarms.py` now waits at most 6 seconds for the note.
  Owed: push `claude/build:claude/ci` on 2026-12-27 or later, read the fifth ring, and copy the printed JSON into
  `results/alarms.json`. That the delay was the cause is not proven until then.
- Recheck 2 (2026-12-26): G fixed (two restarts since we last ran: the stretch is written as unknown, so its rings
  count as missed) and H fixed (an unchanged voice keeps its file and date), each with a test. Still owed: F, the CI run.
- Known: a time changed by the family re-plans, so rings of the old plan that had not yet been judged are forgotten.
- Known: PdfDocument does not work under Robolectric, so the PDF is checked only on the emulator. A voice note that is
  not WAV is decoded by the phone and has not been tried on any device.

- CI run 52030523288 (2026-12-27, `eb97faf`) is green: all five rings, including the unlocked one (note with the medicine
  seen as the sound started). F and finding 11 are closed. The pictures could not be downloaded here. Next: recheck.

- Polish (2026-12-27): the six small things of recheck 3 are done (README picture, lit lock screen in the limits, button
  words centred, a drawn stop sign, no middle dots and a legend for days to come, "1 dose"). All core and session tests
  pass; pictures looked at.
- CI run 52044352108 (2026-12-27, `5116a3c`) built the polish with the real Android plugin: release build, emulator, PDF
  and lint (0 errors) green. `results/alarms.json` and the README table are from this run. Next: final.

## Run

    cd session && gradle --no-daemon :core:test :app:test     # no Android SDK needed
    ./gradlew :app:assembleRelease                            # with the SDK
