# Progress

- Done: core (milestone 1), the moment (2), family side (4), month page and backup (5), screen-reader and large-letter checks (6).
- In progress: milestone 3 proof on an emulator (`ci/alarms.py`, branch `claude/ci`), then README with a real screenshot.
- Core decisions beyond the design: the ring steps are 0, 5, 15, 30 minutes from the dose's time; nothing rings once
  it is late; "late" is at most 12 hours on; a press stamped before the dose's time or after "now" is ignored.
- App decisions beyond the design: the sound is owned by the service alone (the page only shows); with several medicines
  the "by mistake" button stays 4 seconds before the next one, not 10; the day page turns at 4 a.m.
- Known: PdfDocument does not work under Robolectric, so the PDF is checked only on the emulator. A voice note that is
  not WAV is decoded by the phone and has not been tried on any device.

## Run

    cd session && gradle --no-daemon :core:test :app:test     # no Android SDK needed
    ./gradlew :app:assembleRelease                            # with the SDK
