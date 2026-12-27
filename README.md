# Dawa Awaaz · दवा आवाज़

Medicine reminders in the voice of someone who loves you.

For an older person who cannot read the box, and the son, daughter or grandchild who worries from another city. At eight in the evening the phone
rings like a spoon in a steel tumbler, shows the medicine's own photo as big as a hand, and speaks in your voice: "Dadi, the white one, with food."
One large green button. Once it is pressed there is nothing left to press, and the day page answers "did I take it?" at a glance.

![The ringing screen, the empty paper after "taken", the day page, and "in a little while"](docs/img/screens.png)

*These pictures are drawn by the test build with a made-up strip of pills. The app has not been tried on a real phone or by a real person yet.*

It reminds. It gives no medical advice, never changes a dose, and does not replace a doctor. For the medicine itself, ask the doctor.

## Get it

CI builds the APK: open the latest run of the **build** workflow and download `dawa-awaaz-apk` (kept 14 days). It needs Android 8 or later.
The file is signed with the build machine's throwaway key, so a later build cannot update it in place: save a backup first (below), uninstall, install.
A release meant for keeping needs a signing key of your own.

## Set it up (family, once)

1. Press **परिवार** and type the two numbers shown.
2. Add each medicine: photo of the strip, your own words for it, how many, when, and your voice.
3. Do the trial ring, then restart the phone and, without unlocking it, do it again.
4. Open **क्या घंटी चल रही है?** and fix anything with a stop sign.

## What it does

- With no voice recorded, the tumbler rings and the phone reads the family's words aloud, if it has speech in that language.
- Rings over the lock screen, repeats after 5, 15 and 30 minutes, and then rests. It is never called "missed", only "still to take".
- While the phone is in use, a note with the medicine's picture and name appears; opening the app then shows the green button.
- Late (more than halfway to the next dose): asks to phone the family or the doctor first, also on a page that was left open all day.
- Counts pills and says, a few days early, that they will run out.
- A month page for the doctor, as PDF or picture. Shapes, not colours. It shows what was pressed, not what was swallowed.
- A new voice note sent from far away can be shared into the app from any messenger.
- Everything, photos and voices included, can be saved to one zip file and brought back on a new phone.

No account, no ads, no internet permission. Photos and voices stay on the phone, outside the screen lock's protection, so that it can ring after a restart.

## How it tries not to fail

A reminder that silently stops is the real danger, so nothing hangs on one thing: each ring is set as its own alarm; a foreground service plays
the sound; if that may not start, the system's notification channel rings instead. Restarts, updates, changed clocks and time zones plan everything again.
A watchman compares rings planned with rings that came, and tells both sides. The family's page counts the doses of the last 30 days for which no ring came.

## Limits

- Some makers stop apps that are left unused. No app can promise otherwise: do the trial, and look at "last ring" when you visit.
- If the lock screen is already lit when a dose comes, Android may show a small note and not the whole page. The sound plays all the same. This was seen once on the emulator, after a restart.
- Do not force stop the app: nothing rings until it is opened again.
- After a restart the app cannot always tell "the phone was off" from "the phone had stopped the app". It then warns, even if it was only a flat battery.
- One person per phone. Tablets and capsules only; no syrups or injections.
- Hindi and English. The Hindi has not been checked by a second person ([what to check](docs/for-people.md)).
- Not tried on a real phone. A voice note in a compressed format is decoded by the phone and has not been tried.

## Build and test

Without the Android SDK (JDK 21 and Gradle 8.14): the whole app is compiled against a full Android jar and driven by Robolectric.

    cd session && gradle --no-daemon :core:test :app:test      # screenshots land in app/build/shots

With the Android SDK:

    ./gradlew :core:test :app:assembleRelease

On an emulator with the debug APK: `python3 ci/alarms.py app/build/outputs/apk/debug/app-debug.apk`.

## How it is made

`core/` is plain Kotlin: plan, answers, the ring ladder, stock, the watchman, sound. `app/` is plain Android views, no AndroidX. The ring is
synthesised in code. Why it is this way: [docs/design.md](docs/design.md). Credits: [CREDITS.md](CREDITS.md). Licence: MIT.

## Measured

| What | Result | From |
|---|---|---|
| Made-up lives through the scheduling core (power cuts, moved clocks, time zones) | 10,000 lives: 0 rings after "taken", 0 doses lost | [results/core.json](results/core.json) |
| The ring's sound | 99.9% of its energy between 500 and 2000 Hz; nobody has listened to it | [results/ring.json](results/ring.json) |
| Rings on an Android 15 emulator, PIN-locked: ordinary, in deep Doze, under Do Not Disturb, after a restart nobody unlocked | 4 of 4: page over the lock, stopped by the press. The app's own clock says 0 s late in all four. The test script, looking from outside about once a second on a slow machine, saw the sound within 4 s and the page after 8 to 12 s. No real phone has been tried | [results/alarms.json](results/alarms.json) |
| A ring on the same emulator while it was unlocked and another app was open | the note carried the medicine and was seen 1 s after the sound; opening the app showed the button, and the press stopped it | [results/alarms.json](results/alarms.json) |
