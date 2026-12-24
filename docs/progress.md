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
- Known: PdfDocument does not work under Robolectric, so the PDF is checked only on the emulator. A voice note that is
  not WAV is decoded by the phone and has not been tried on any device.

## Run

    cd session && gradle --no-daemon :core:test :app:test     # no Android SDK needed
    ./gradlew :app:assembleRelease                            # with the SDK
