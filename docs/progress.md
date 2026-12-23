# Progress

- Done: milestone 1 (core). `cd session && gradle --no-daemon :core:test`; 10,000 made-up lives in `results/core.json`.
- Next: milestone 2 (the moment): `app/` and the Robolectric build in `session/`.
- Core decisions beyond the design: the ring steps are 0, 5, 15, 30 minutes from the dose's time; nothing rings once
  it is late; "late" is at most 12 hours on; a press stamped before the dose's time or after "now" is ignored
  (somebody moved the clock).
