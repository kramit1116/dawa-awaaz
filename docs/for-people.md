# What only a person can judge

Not tested with real people yet, and not yet run on a real phone.

## Try it (about half an hour, on the phone that will be used)

1. Install the APK. Open it, press **परिवार**, type the two numbers, add one medicine with a real photo and your own voice.
2. Do the trial: lock the phone, put it down, wait two minutes.
3. Restart the phone, **do not unlock it**, wait for the next ring.
4. Leave it untouched for three days with the morning and night doses set. Did every ring come?
5. Ring it at night with the phone across the room. Loud enough? Is the tumbler pleasant or alarming?
6. Hand it to the person it is for and say nothing. Do they press the green button without being told? An hour later ask "did you take it?" and watch whether the day page answers them.
7. Turn TalkBack on and answer one ring.
8. Ring it while someone is using another app. Is the small note noticed? Does she find the green button?
9. Open the app without ringing. It says the present time of day aloud by itself: is that a comfort, or a surprise?
10. At night, is the dim screen that slowly brightens still enough to find the green button?
11. Restart the phone, leave it locked with the screen **lit**, and wait for a ring. Android may then show only a small note and not the whole page (seen once on the
    emulator, run 51701077070; the other checks put the screen to sleep first). Does the person notice the note? Is the sound enough to make them pick the phone up?
12. Switch the phone off overnight across a dose. In the morning, is the warning understandable, or frightening?

Also ask: did the voice make them smile, or did it make them sad?

## Hindi to check

All words are in `app/src/main/kotlin/dawa/app/Words.kt`. Please read these aloud; they are the ones I am least sure of:

- अभी लेनी है (still to take; was अभी बाक़ी, changed so that बाक़ी and बची are not used for two things), थोड़ी देर बाद (in a little while), ले ली (taken)
- "देर हो गई है। पहले रिंकू या डॉक्टर से पूछिए।"
- "घंटी बंद है। रिंकू को बताइए।"
- "घंटी नहीं आई: फ़ोन बंद था, या उसने ऐप रोक दिया था", "यहाँ दबाइए", "यह आवाज़ हटाएँ", "हटाई हुई आवाज़ वापस लाएँ", "पहले की आवाज़ें", "यही आवाज़ रखें", "यह दवा हटाएँ", "इसकी सारी आवाज़ें भी मिट जाएँगी"
- "डॉक्टर साहब, क्या इस महीने की दवाएँ ठीक चल रही हैं?" (the month page), "पिछली घंटी आज सुबह 8:00 बजे आई थी।", "आप उन्हें क्या कहकर बुलाते हैं?"
- गोली is used for every tablet or capsule. Syrups and injections have no word or picture yet.
- ‘परेशान न करें’, ‘ज़बरदस्ती बंद’, ‘ऑटोस्टार्ट’: do these match what the phone's own settings say?

## Questions for the owner

- Should the family be told when a dose is not answered? It needs a server or SMS, so it was left out.
- If it ever goes to Google Play: does a medicine reminder count as an alarm app for the `USE_EXACT_ALARM` permission?
