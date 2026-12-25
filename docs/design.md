# Design: Dawa Awaaz

Hindi name **दवा आवाज़**. Medicine reminders in the voice of someone who loves you.

## Who it is for

**Dadi**, 74. She cannot read the box. Her eyes and ears are weaker, her hands shake a little, and she is not a "user" of anything: the phone rings and she answers it.
She has four or five medicines, and her real fear is not forgetting. It is *not remembering whether she already took it*.

**Rinku**, her granddaughter, in another city. She visits, sets this up in one afternoon, and leaves. After that she cannot touch the phone. So
whatever can go wrong must be found that afternoon, or say so out loud later to someone who can ring her.

## The moment

Eight in the evening. A spoon stirs in a steel tumbler, coming closer. The screen lights over the lock: Rinku's face, and the medicine as big as a hand. Then her
voice: "Dadi, the white one, with food." One large green button: **ले ली**. She presses it. The voice stops, the photo is gone, and an empty creased paper with
a tick is left: "रात वाली ले ली।"

## The idea that holds it together

**The medicine's own picture is there until it is taken; then its paper is empty.** Everything on Dadi's side is this one picture. It rings: the picture is large.
She presses: the paper is empty. She opens the phone at ten and wonders: the evening shows an empty paper with a tick and the time, or the medicine still lying there. No
reading, no colour needed, no calendar.

### What the prototype showed

`prototype/look` was pressed by a script and looked at in pictures; no person has tried it.

- My first idea was a folded paper packet, the पुड़िया of the old chemist, closed and then open. On the screen a closed one looks exactly like an **email**. So: the photo itself lies on the paper.
- On a 320×568 phone the photo was cropped until the pill could not be recognised. **The photo is never cropped**, and on a small screen the words shrink first. The pill count became a label at
  the edge of the photo; in the prototype it still covers part of the voice bars, so give it a place of its own.
- After "taken" there is no button at all, so a second press can do nothing. A press in the first 0.7 seconds is ignored: a hand reaching for the phone lands there.
- The tumbler sound has nearly all its strength between 500 and 2000 Hz, and grows by about 9 dB over 20 seconds. Older ears lose high notes first. Nobody has heard it yet.
- **Android screens can be built, run and photographed in the session.** `prototype/android-in-session` compiles Kotlin against API 36, sets an alarm, starts an activity and draws
  Hindi to a PNG, with Robolectric from the Maven mirror. This changes the plan: most of the app can be tested before CI.

## Dadi's side

**Ringing.** Top: who is speaking, face and name. Middle: the photo, whole. Then the family's words in large type, and how many, drawn (one, two, half) with the number. Bottom:
"थोड़ी देर बाद" as an outline, a clear gap, then "ले ली", 128 dp high, the whole width. Nothing else. Back and swipe do not answer it.

- Sound: tumbler (about 6 s), voice, 4 s of quiet, voice again, quiet; for one minute. The volume climbs. Touching the photo says it again.
- No answer: it rings again after 5, 15 and 30 minutes, then rests. The medicine stays on the day screen. It is never called missed; it is "अभी लेनी है".
- "Later" rings again in 15 minutes and says when: "8:15 पर फिर घंटी बजेगी", with a small clock. It can be pressed any number of times until the dose rests.
- Several medicines at once come **one after the other**, each with its own photo, voice and button. There is no "all taken" button.
- "ग़लती से दब गया" is a small outlined button on the taken screen for 10 seconds, away from where the thumb was. It asks once. After that only the family side can change an answer.

**The day** (opening the app). Four bands, each with the sky of its hour: सुबह, दोपहर, शाम, रात. In each lie its medicines, or their empty papers with a tick and the
time. The present band has a thick edge. Touching a band says it aloud: "सुबह वाली ले ली, आठ बजकर चार मिनट पर."

- A medicine whose time has come but was not answered can be touched: it opens the same large screen.
- One that is not due yet only says when it will ring. It cannot be marked early by a touch.
- If it is **late**, more than halfway to the next dose of the same medicine, the screen changes: "देर हो गई है। पहले रिंकू या डॉक्टर से पूछिए।" with a button that opens the
  dialler at the family number. "Taken" is still there, smaller. The app gives no opinion on late doses.
- Running out: the photo with few pills left and "5 दिन की बची है", after a dose is taken and on the day screen. Never in place of a ring.
- If alarms cannot work: a dark red strip, "घंटी बंद है। रिंकू को बताइए।", with the dial button. She can act on that; "permission denied" she cannot.

**The way to the family side** is one small button, परिवार. It shows two numbers as words ("सात, तीन") to be typed as digits. It is not a secret, only a gate against a stray thumb, and it works with a screen reader.

## The family's side

Set up in one sitting, one question on a page, in Hindi or English.

1. **You**: your name, your face (optional), your phone number for the dial button.
2. **A medicine**: photograph the strip (a frame helps; it can be taken again), your own words for it, how many (halves too), when.
3. **When**: the four skies, each with a clock time that starts at 8:00, 13:00, 18:00, 21:00; with food, before, after. Every day, chosen weekdays, or every second day; with an end date if it is a course.
4. **Your voice**: a large record button. It suggests a line, "दादी, सफ़ेद वाली, खाने के साथ", then plays it back as it will sound at full ring. Up to 20 seconds. Loudness is levelled; a recording
   too quiet to hear is said so at once. No voice yet? The tumbler rings, with the phone's own speech if it has one.
5. **How many are left**, and warn 3, 5 or 7 days before the end.
6. **The trial.** Set-up is not finished without it: "Lock the phone and put it down. It will ring in two minutes." Only a real ring, answered, turns the page. Then, offered and
   recommended: "Now restart it and do not unlock it. It will ring again." On phones known to stop apps (Xiaomi, Redmi, Oppo, Realme, Vivo, Samsung) this page comes with the exact settings to open.

**A new voice from far away.** Rinku can send a voice note through any messenger; whoever is near Dadi shares it to Dawa Awaaz and picks the photo it belongs to. No network
in our app, and the voice can be fresh each month. Same gate as the family side.

**The month page.** Medicines down, days across: filled = marked taken, ring = no answer, dash = not due, cross-hatch = no ring came: the phone was off, or had stopped the app. Shapes, not colours. Shared as an A4 PDF or a
picture. At the bottom: "This shows what was pressed on the phone, not what was swallowed."

**Is it working?** One page in plain words, a tick or a stop sign for each: rings are allowed, over the lock screen, alarm volume, Do Not Disturb, battery, restarted
properly. At the top the honest line: **"Last ring: today 8:00, 1 second late. Next: 21:00."**

## Reliability: three separate ways to be heard

A silent failure is the only real disaster here, so nothing hangs on one thread.

1. **The alarm.** `AlarmManager.setAlarmClock`, for each of the next 8 rings separately with its own intent, not a chain where one lost link ends everything. Permission: `USE_EXACT_ALARM` (13+), which is given at
   install and cannot be taken back, and `SCHEDULE_EXACT_ALARM` up to 12 ([Android guide](https://developer.android.com/training/scheduling/alarms)). Play allows the first only for alarm and calendar
   apps; whether a medicine alarm counts is for the owner to ask if it ever goes to Play.
2. **The sound.** (a) A full-screen activity that is visible plays tumbler and voice; (b) a foreground service plays them if the activity cannot come up; (c) the notification channel itself has the tumbler as its sound
   with alarm usage, so the *system* rings even if our own audio is refused. Never two at once: (c) stops when (a) or (b) is heard.
3. **The watchman.** Each ring is written down when it is planned (about 200 ahead, far more than are set as alarms) and again when it happens. Whenever our code runs (a ring, a restart, the app opened, a silent check once at 4 a.m.) the two lists are compared. A planned ring that
   never came turns on the strip on Dadi's side and the stop sign on the family's. The strip goes with the next ring that comes; the family's page keeps a count of thirty days.
   It excuses a ring only when it knows why: the running app heard the phone shut down, or the clock was moved over that moment (wall time against uptime). After a restart it did not hear about,
   it cannot know whether the phone was off or had stopped the app, and says exactly that. A flat battery therefore raises the strip too; that is the honest side to err on.

Plan everything again on: restart (`LOCKED_BOOT_COMPLETED` and `BOOT_COMPLETED`), app update, time set, time zone, permission change, any edit. **Medicines, photos and voices live in device-protected storage**, so it rings
after a power cut at night, before anyone has unlocked the phone. The family page says that they are therefore not hidden behind the screen lock.

Found by search while planning; the pages could not be opened here. The builder checks each one again and proves it on the emulator:

| Fact | What follows |
|---|---|
| Android 14+: full-screen intents are for calling and alarm apps, and can be switched off ([AOSP](https://source.android.com/docs/core/permissions/fsi-limits)) | check `canUseFullScreenIntent()`, open its settings page, keep (b) and (c) |
| Android 15: some foreground service types may not start from `BOOT_COMPLETED` ([page](https://developer.android.com/about/versions/15/changes/foreground-service-types)) | after a restart never play directly: set an alarm a few seconds ahead. Find out which service type an alarm app may use |
| **Android 17 silences background audio**, without an error. The page seems to excuse alarm apps in one place and not in another ([page](https://developer.android.com/about/versions/17/changes/bg-audio)) | target API 36; rely on the visible activity and on (c); test with `cmd audio set-enable-hardening` if an Android 17 emulator image is there |
| Taking away `SCHEDULE_EXACT_ALARM` deletes the alarms | the watchman checks at every start |
| Some makers stop apps that are not used for days ([dontkillmyapp.com](https://dontkillmyapp.com/)) | no code can prove it is safe there: the trial and "last ring" are the answer. "Force stop" is likely to end all rings until the app is opened. Say so |
| Do Not Disturb usually lets alarms through; "total silence" does not (from memory, no source) | read the state and say it plainly |
| Alarm volume may be zero | at the ring set it to the family's level, and put it back afterwards |

## Rules of the core

Plain Kotlin and `java.time`, no Android in it. A dose is known by **medicine, local date, time of day**, never by a moment in time. From this follow:

- One dose has at most one "taken". It never rings again after that, whatever the clock does.
- Another time zone: doses move to the new local time; today's answered ones stay answered. A summer-time gap rings at the next real minute, a repeated hour rings once.
- Phone off, or the app stopped: on return only what is due within the last hour rings. Older doses are not chased; they say no ring came, and past halfway they ask to phone first like any late dose.
- A page left open grows late where it lies. A night time after midnight belongs to the evening before; the four times must keep their order.
- Clock moved forward by days: no storm of rings. Moved back: nothing answered is asked again.
- Pills are counted in quarters, as whole numbers. "Runs out on" is found by walking the plan forward, so weekdays and course ends are right. The count never goes below zero, and it never stops a ring.
- Editing a plan never changes what was answered before.

## Look

Not a clinic: no white and blue, no crosses, no hearts. The house itself, at four times of day.

| Role | Colour |
|---|---|
| सुबह / दोपहर / शाम / रात | mango `#f7dd98` / pale sky `#cfe6e4` / clay `#eeb294` / indigo `#232d4d` |
| Paper | `#fcf8ee` · Words `#1c2233`; on indigo, words in the paper colour |
| Taken, and only that | leaf green `#0f5a3a` |
| Not working, and only that | dark red `#9c2f1c` |

The ringing screen has the colour of its hour. Type: **Anek Devanagari** (OFL, `@fontsource/anek-devanagari` 5.3.1), at weight 700 for what matters, in both scripts; the prototype pictures use a system
font, so look again. On Dadi's side nothing is smaller than 24 sp and buttons are words; the family side starts at 18 sp. System font size is followed up to 200%; past what fits, words scroll and the photo and the green button stay.

One movement only: the photo lifts off and the paper opens, in half a second. None with reduced motion. **Sound:** the tumbler, the voice, and at "taken" one soft tap of the spoon laid down. The phone shakes in the rhythm of stirring.

## How it is built

- Kotlin, plain Android views drawn by us, **no AndroidX, no Compose** in the app. The screens are few and large; the app stays small and quick on old phones; and it can be compiled and tested here. minSdk 26, targetSdk 36.
- `core/` (plain Kotlin: plan, answers, stock, watchman, month page as shapes) · `app/` (screens, alarm, sound, storage) · `session/` (a Gradle build that compiles `app/src` against `android-all` and runs Robolectric with
  native graphics; the start of it is in the prototype). `app/` itself is an ordinary Android Studio project, built in CI. Choose the Android Gradle plugin from its release notes on the day.
- Storage: one JSON file for the plan, and a journal of answers that is only added to. Write to a new file, then rename, keep the last good copy: a battery that dies during writing must not lose the plan.
- "Take it with you": one zip with the plan, photos, voices and journal, through the system's file picker, and back in on a new phone. No permission for the network at all, so the claim can be checked in the manifest.
- Permissions: alarms, full screen, notifications, microphone and camera (each asked when first needed), restart, vibration, foreground service.

## Never

No medical advice, dose change, interaction warning, or opinion on a late dose. First page and "About": "This only reminds you, in the voice of someone you love. For the medicine itself, ask the doctor." No claim that a family voice makes people take
their medicine: a short search found no controlled study of it.

## Choices not taken

- **Telling the family over the internet or by SMS when a dose is not answered.** The most useful thing we leave out. It needs a server, or a permission to send SMS that costs money and trust. Put it in `for-people.md` as a question for the owner.
- **A swipe or a long press** to stop double presses: shaking hands cannot do it. Removing the button after one press does it better.
- **Recognising the medicine from the photo**: a wrong answer here is dangerous.
- **A synthetic copy of the voice**: she should hear a person who sat down and said it.
- **Streaks, percentages, praise.** She is not at school.

## Risks

| Risk | What we do |
|---|---|
| It does not ring | the three ways, the trial, the watchman, and honest words |
| "Taken" pressed from habit, without taking | nothing can prevent it; the voice says "with food", the photo stays until the press, the month page says what it shows |
| The voice of someone who has died, or a quarrel in the family | a voice can be changed, or put away in two touches (the recording is kept and can be brought back); the tumbler alone is a full reminder |
| Two people use one phone | not supported in this version. Say so |
| The family never comes back to refill the stock count | the count can say "do not know" and be quiet; it never blocks |

## Milestones

1. **Core.** *Check:* property tests over at least 10,000 made-up lives: random plans, zones, clock jumps, restarts, power cuts, answers. No dose rings after "taken"; none is lost while the phone is on; month ends and 29 February; the stock date equals
   day-by-day counting. Results in `results/core.json`.
2. **The moment.** The session build, the ringing screen, tumbler and voice, taken, later, the day. *Check:* Robolectric drives: alarm fires → screen with whole photo → press → no "taken" button left → day shows the empty paper; a press before 0.7 s does nothing.
   Pictures at 320×568, 390×844 and 200% text in four skies and both languages, looked at. The ring's loudness and frequencies in `results/ring.json`.
3. **It always rings.** All three ways, replanning, protected storage, watchman, the "is it working?" page. *Check:* every broadcast in Robolectric; first CI run on an emulator: alarm, **restart without unlocking**, alarm again, with sound seen in `dumpsys`; also in deep
   Doze (`dumpsys deviceidle force-idle`) and with Do Not Disturb on. Seconds of delay in `results/alarms.json`.
4. **The family.** Set-up, camera, recording and levelling, the trial, the gate, voice notes shared in, stock. *Check:* a whole set-up by script in both languages; a recording that is silent, clipped or missing; wrong files shared in.
5. **To the doctor and to a new phone.** Month page as PDF and picture, export and import. *Check:* the PDF is turned into a picture and looked at, with 1 and 9 medicines and long names; export → fresh install → import gives the same plan and answers.
6. **Everyone.** TalkBack labels and order, 200% text, phones without speech, small screens; then "Done means" in RULES.md. APK in CI. Delete `prototype/`.

`docs/for-people.md` should ask: did it ring on your own phone at night, after a restart, after three days untouched; did she press without being told; could she say at once whether she took it; did the voice make her smile, or sad; is the
Hindi hers.
