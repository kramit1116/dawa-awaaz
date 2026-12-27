package dawa.app

import dawa.core.Meal
import dawa.core.Slot
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

/** Every word the app shows or says, in Hindi and in English, side by side. */
class Words(val hi: Boolean) {
    private fun p(h: String, e: String) = if (hi) h else e

    val appName get() = p("दवा आवाज़", "Dawa Awaaz")

    // ---- Dadi's side ----
    val taken get() = p("ले ली", "Taken")
    val pressHere get() = p("यहाँ दबाइए", "Press here")
    val later get() = p("थोड़ी देर बाद", "In a little while")
    val mistake get() = p("ग़लती से दब गया", "Pressed by mistake")
    val mistakeAsk get() = p("क्या यह ग़लती से दब गया था?", "Was that pressed by mistake?")
    val yesMistake get() = p("हाँ, ग़लती से", "Yes, by mistake")
    val noKeep get() = p("नहीं, ले ली है", "No, I took it")
    val remainingLabel get() = p("अभी लेनी है", "Still to take")
    val lateTitle get() = p("देर हो गई है। पहले घर वालों या डॉक्टर से पूछिए।", "It is late. Ask your family or the doctor first.")
    fun lateTitle(name: String) = if (name.isBlank()) lateTitle else p("देर हो गई है। पहले $name या डॉक्टर से पूछिए।", "It is late. Ask $name or the doctor first.")
    fun call(name: String) = if (name.isBlank()) p("घर पर फ़ोन करें", "Phone home") else p("$name को फ़ोन करें", "Phone $name")
    fun ringingAgain(time: LocalTime) = p("${at(time)} फिर घंटी बजेगी", "It will ring again at ${clock(time)}")
    fun willRing(time: LocalTime) = p("${at(time)} घंटी बजेगी", "Rings at ${clock(time)}")
    fun takenAt(time: LocalTime) = p("${at(time)}", "at ${clock(time)}")
    fun slotTaken(slot: Slot) = p("${slot(slot)} वाली ले ली।", "${slot(slot)} medicine taken.")
    val nothingToday get() = p("आज कुछ नहीं", "Nothing today")
    val today get() = p("आज की दवा", "Today's medicines")
    val phoneWasOff get() = p("घंटी नहीं आई: फ़ोन बंद था, या उसने ऐप रोक दिया था", "No ring: the phone was off, or it had stopped this app")
    val family get() = p("परिवार", "Family")
    fun daysLeft(days: Long) = when {
        days <= 0 -> p("दवा ख़त्म हो गई है", "No pills left")
        days == 1L -> p("1 दिन की बची है", "1 day left")
        else -> p("$days दिन की बची है", "$days days left")
    }
    val broken get() = p("घंटी बंद है।", "The alarm is not working.")
    fun tellFamily(name: String) = if (name.isBlank()) p("घर वालों को बताइए।", "Tell your family.") else p("$name को बताइए।", "Tell $name.")
    val noMedicines get() = p("अभी कोई दवा नहीं है। घर का कोई ‘परिवार’ दबाकर जोड़े।", "No medicines yet. Someone in the family can press “Family” and add one.")

    /** "½ गोली", "2 गोली". */
    fun count(quarters: Int): String {
        val number = fraction(quarters)
        return p("$number गोली", if (quarters <= 4) "$number tablet" else "$number tablets")
    }

    fun fraction(quarters: Int): String {
        val whole = quarters / 4
        val part = when (quarters % 4) {
            1 -> "¼"
            2 -> "½"
            3 -> "¾"
            else -> ""
        }
        return if (whole == 0 && part.isNotEmpty()) part else "$whole$part"
    }

    fun slot(slot: Slot) = when (slot) {
        Slot.MORNING -> p("सुबह", "Morning")
        Slot.NOON -> p("दोपहर", "Afternoon")
        Slot.EVENING -> p("शाम", "Evening")
        Slot.NIGHT -> p("रात", "Night")
    }

    fun meal(meal: Meal) = when (meal) {
        Meal.ANY -> p("खाने का कोई नियम नहीं", "With or without food")
        Meal.BEFORE -> p("खाने से पहले", "Before food")
        Meal.WITH -> p("खाने के साथ", "With food")
        Meal.AFTER -> p("खाने के बाद", "After food")
    }

    /** Digits from any keyboard, as the plain ones. */
    fun plainDigits(s: String) = s.map { c -> Character.digit(c, 10).let { if (it >= 0) '0' + it else c } }.joinToString("")

    fun clock(t: LocalTime): String {
        val h = (t.hour + 11) % 12 + 1
        val m = "%02d".format(t.minute)
        return if (hi) "$h:$m" else "$h:$m ${if (t.hour < 12) "am" else "pm"}"
    }

    /** "रात 9:00 बजे" */
    fun at(t: LocalTime): String {
        val part = when (t.hour) {
            in 4..11 -> "सुबह"
            in 12..15 -> "दोपहर"
            in 16..19 -> "शाम"
            else -> "रात"
        }
        return "$part ${clock(t)} बजे"
    }

    private val hiMonths = listOf("जनवरी", "फ़रवरी", "मार्च", "अप्रैल", "मई", "जून", "जुलाई", "अगस्त", "सितंबर", "अक्तूबर", "नवंबर", "दिसंबर")
    private val enMonths = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
    fun month(m: YearMonth) = "${(if (hi) hiMonths else enMonths)[m.monthValue - 1]} ${m.year}"
    fun date(d: LocalDate) = "${d.dayOfMonth} ${(if (hi) hiMonths else enMonths)[d.monthValue - 1]}"

    // ---- the family's side ----
    val gateTitle get() = p("ये दो अंक लिखिए", "Type these two numbers")
    private val hiDigits = listOf("शून्य", "एक", "दो", "तीन", "चार", "पाँच", "छह", "सात", "आठ", "नौ")
    private val enDigits = listOf("zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine")
    fun gateWords(a: Int, b: Int) = (if (hi) hiDigits else enDigits).let { "${it[a]}, ${it[b]}" }
    val open get() = p("खोलें", "Open")
    val back get() = p("पीछे", "Back")
    val next get() = p("आगे", "Next")
    val save get() = p("सहेजें", "Save")
    val cancel get() = p("रहने दें", "Cancel")
    val addMedicine get() = p("दवा जोड़ें", "Add a medicine")
    val medicines get() = p("दवाएँ", "Medicines")
    val aboutYou get() = p("आपके बारे में", "About you")
    val yourName get() = p("आपका नाम, जैसा वे बुलाते हैं", "Your name, as they call you")
    val yourPhone get() = p("आपका फ़ोन नंबर", "Your phone number")
    val yourFace get() = p("आपकी तस्वीर (ज़रूरी नहीं)", "Your photo (optional)")
    val takePhoto get() = p("तस्वीर खींचें", "Take a photo")
    val choosePhoto get() = p("फ़ोन से चुनें", "Choose from the phone")
    val photoTitle get() = p("दवा की पत्ती की तस्वीर", "Photo of the medicine strip")
    val photoHint get() = p("पत्ती पास से, रोशनी में। यही तस्वीर घंटी के साथ दिखेगी।", "Close up, in good light. This picture is what rings.")
    val needPhoto get() = p("पहले तस्वीर लीजिए।", "Take the photo first.")
    val wordsTitle get() = p("आप इसे क्या कहते हैं?", "What do you call it?")
    val wordsHint get() = p("जैसे: सफ़ेद वाली", "For example: the white one")
    val needWords get() = p("एक नाम लिखिए।", "Write a name for it.")
    val howMany get() = p("एक बार में कितनी?", "How many each time?")
    val whenTitle get() = p("कब लेनी है?", "When is it taken?")
    val needSlot get() = p("कम से कम एक समय चुनिए।", "Choose at least one time.")
    val changeTime get() = p("समय बदलें", "Change time")
    val foodTitle get() = p("खाने के साथ का नियम", "Food")
    val daysTitle get() = p("किस दिन?", "Which days?")
    val everyDay get() = p("रोज़", "Every day")
    val alternate get() = p("एक दिन छोड़कर", "Every second day")
    val someDays get() = p("चुने हुए दिन", "Chosen weekdays")
    val weekdayNames get() = if (hi) listOf("सोम", "मंगल", "बुध", "गुरु", "शुक्र", "शनि", "रवि") else listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    val courseEnd get() = p("कितने दिन तक? (खाली = हमेशा)", "For how many days? (empty = always)")
    val stockTitle get() = p("अभी कितनी गोलियाँ बची हैं?", "How many tablets are left now?")
    val stockHint get() = p("पता न हो तो खाली छोड़ें।", "Leave empty if you do not know.")
    val warnBefore get() = p("ख़त्म होने से कितने दिन पहले बताएँ?", "Say how many days before they run out?")
    fun days(n: Int) = p("$n दिन", "$n days")
    val voiceTitle get() = p("अपनी आवाज़ में बोलिए", "Say it in your own voice")
    /** `called` is what the family calls the person the phone is for: Dadi unless they say otherwise. */
    fun voiceLine(words: String, meal: Meal, called: String = "") = if (hi) {
        "“${called.ifBlank { "दादी" }}, $words${if (meal == Meal.ANY) "" else ", " + meal(meal)}।”"
    } else {
        "“${called.ifBlank { "Dadi" }}, $words${if (meal == Meal.ANY) "" else ", " + meal(meal).lowercase()}.”"
    }
    val theirName get() = p("आप उन्हें क्या कहकर बुलाते हैं? (दादी, नानी, बाबा, अम्मा…)", "What do you call them? (Dadi, Nani, Baba, Amma…)")
    val theirNameHint get() = p("दादी", "Dadi")
    val noPhone get() = p("अपना फ़ोन नंबर जोड़िए: उसके बिना ‘फ़ोन करें’ वाला बटन किसी को नहीं लगेगा।", "Add your phone number: without it the Phone button calls nobody.")
    val record get() = p("रिकॉर्ड करें", "Record")
    val stopRecording get() = p("रोकें", "Stop")
    val listen get() = p("सुनें, जैसी घंटी में लगेगी", "Hear it as it will ring")
    val removeVoice get() = p("यह आवाज़ हटाएँ", "Remove this voice")
    val bringVoiceBack get() = p("हटाई हुई आवाज़ वापस लाएँ", "Bring the voice back")
    val earlierVoices get() = p("पहले की आवाज़ें", "Earlier voices")
    fun voiceFrom(date: String, n: Int) = p("$n. $date की रिकॉर्डिंग", "$n. Recorded $date")
    val useThisVoice get() = p("यही आवाज़ रखें", "Use this voice")
    val removeMedicine get() = p("यह दवा हटाएँ", "Remove this medicine")
    val voicesGoToo get() = p("इसकी सारी आवाज़ें भी मिट जाएँगी।", "Its voice recordings are deleted too.")
    val timeOrder get() = p("सुबह, दोपहर, शाम, रात: समय इसी क्रम में रखें। रात 4 बजे से पहले तक हो सकती है।", "Keep the order morning, afternoon, evening, night. Night may run up to 4 am.")
    val tooQuiet get() = p("आवाज़ बहुत धीमी है। फ़ोन पास रखकर फिर बोलिए।", "Too quiet. Hold the phone closer and say it again.")
    val tooShort get() = p("बहुत छोटा रह गया। फिर बोलिए।", "Too short. Say it again.")
    val voiceSaved get() = p("आवाज़ ठीक है।", "The voice is good.")
    val noVoice get() = p("अभी आवाज़ नहीं है। गिलास की घंटी बजेगी, और हो सका तो फ़ोन आपके लिखे शब्द पढ़ेगा।", "No voice yet. The tumbler will ring, and the phone will read your words if it can.")
    val micRefused get() = p("माइक की इजाज़त नहीं मिली। फ़ोन की सेटिंग में इजाज़त दें।", "The microphone was not allowed. Allow it in the phone's settings.")
    val cannotRead get() = p("यह फ़ाइल पढ़ी नहीं जा सकी।", "That file could not be read.")
    val trialTitle get() = p("अब आज़माइए", "Now try it")
    val trialText get() = p("फ़ोन को लॉक करके रख दीजिए। 2 मिनट में घंटी बजेगी। उसे दबाने पर ही यह पूरा होगा।", "Lock the phone and put it down. It will ring in two minutes. Answering it finishes this step.")
    val trialStart get() = p("घंटी लगाएँ", "Set the trial ring")
    val trialWaiting get() = p("घंटी लग गई। अब फ़ोन लॉक करें।", "The ring is set. Now lock the phone.")
    val trialDone get() = p("आज़माइश हो गई: घंटी बजी और दबाई गई।", "Tried: it rang and was answered.")
    fun trialRang(time: LocalTime, locked: Boolean, voice: Boolean): String {
        val how = if (hi) {
            (if (locked) " लॉक स्क्रीन के ऊपर," else "") + if (voice) " आपकी आवाज़ में।" else "।"
        } else {
            (if (locked) ", over the lock" else "") + (if (voice) ", in your voice" else "") + "."
        }
        return p("${at(time)} घंटी बजी,$how", "It rang at ${clock(time)}$how")
    }
    fun cameAt(day: String?, time: LocalTime) = p(
        "पिछली घंटी ${day ?: "आज"} ${at(time)} आई थी।",
        "The last ring came ${day?.let { "on $it" } ?: "today"} at ${clock(time)}.",
    )
    val askDoctor get() = p("डॉक्टर साहब, क्या इस महीने की दवाएँ ठीक चल रही हैं?", "Doctor, is this month's medicine going as it should?")
    val trialNotDone get() = p("अभी आज़माया नहीं गया है।", "Not tried yet.")
    val restartText get() = p("अब फ़ोन बंद करके चालू करें और लॉक खोले बिना फिर 2 मिनट रुकें।", "Now restart the phone and, without unlocking it, wait two minutes again.")
    fun makerText(maker: String) = p("$maker फ़ोन ऐप बंद कर सकते हैं। ऐप की सेटिंग में ‘ऑटोस्टार्ट’ चालू करें और बैटरी पर ‘कोई रोक नहीं’ चुनें।", "$maker phones can stop apps. In this app's settings turn on Autostart and set Battery to No restrictions.")
    val appSettings get() = p("ऐप की सेटिंग खोलें", "Open app settings")

    val health get() = p("क्या घंटी चल रही है?", "Is it working?")
    val hNotify get() = p("घंटी दिखाने की इजाज़त", "Allowed to ring")
    val hExact get() = p("ठीक समय पर बजने की इजाज़त", "Allowed to ring on time")
    val hFull get() = p("लॉक स्क्रीन के ऊपर दिखना", "Shows over the lock screen")
    val hVolume get() = p("अलार्म की आवाज़", "Alarm volume")
    val hDnd get() = p("‘परेशान न करें’ में भी बजेगी", "Rings during Do Not Disturb")
    val hBattery get() = p("बैटरी बचाने से रोक नहीं", "Not held back by battery saving")
    val hSound get() = p("अपनी आवाज़ में घंटी बज पाती है", "The ring with the family’s voice can play")
    val hWatch get() = p("कोई घंटी छूटी नहीं", "No ring has been missed")
    fun missedRings(lost: Int, all: Int, last: LocalDate) = p(
        "पिछले 30 दिन में $all में से $lost खुराक पर घंटी नहीं आई। आख़िरी: ${date(last)}। फ़ोन बंद था, या उसने ऐप रोक दिया था",
        "In the last 30 days no ring came for $lost of $all ${if (all == 1) "dose" else "doses"}, the last on ${date(last)}. The phone was off, or it stopped this app",
    )
    val ok get() = p("ठीक है", "Fine")
    val notOk get() = p("ठीक करें", "Needs fixing")
    val fix get() = p("सेटिंग खोलें", "Open settings")
    val lastRingNever get() = p("अभी तक कोई घंटी नहीं बजी।", "No ring yet.")
    fun lastRing(date: String, time: String, late: Long) = p("पिछली घंटी: $date, $time, $late सेकंड देर से।", "Last ring: $date $time, $late s late.")
    fun nextRing(date: String, time: String) = p("अगली: $date, $time", "Next: $date $time")
    fun lastChecked(date: String, time: LocalTime, fine: Boolean) = if (fine) {
        p("पिछली जाँच $date, ${at(time)}: घंटी ठीक है।", "Last checked $date ${clock(time)}: alarms are working.")
    } else {
        p("पिछली जाँच $date, ${at(time)}: घंटी में गड़बड़ है।", "Last checked $date ${clock(time)}: alarms are NOT working.")
    }
    val ringLoudness get() = p("घंटी कितनी तेज़ हो", "How loud to ring")
    val loud get() = p("पूरी", "Full")
    val medium get() = p("तेज़", "Loud")
    val soft get() = p("धीमी", "Soft")
    val forceStop get() = p("ऐप को ‘ज़बरदस्ती बंद’ न करें: तब घंटी नहीं बजेगी जब तक ऐप फिर न खोलें।", "Do not force stop the app: nothing will ring until it is opened again.")

    val monthPage get() = p("महीने का पन्ना (डॉक्टर के लिए)", "Month page (for the doctor)")
    val sharePdf get() = p("PDF भेजें", "Share as PDF")
    val sharePicture get() = p("तस्वीर भेजें", "Share as picture")
    val previousMonth get() = p("पिछला महीना", "Previous month")
    val nextMonth get() = p("अगला महीना", "Next month")
    val legendTaken get() = p("ले ली", "Marked taken")
    val legendNoAnswer get() = p("जवाब नहीं", "No answer")
    val legendAhead get() = p("आने वाले दिन", "Days to come")
    val legendOff get() = p("घंटी नहीं आई: फ़ोन बंद या ऐप रुका था", "No ring: phone off, or app stopped")
    val legendNot get() = p("दवा का दिन नहीं", "Not due")
    val honest get() = p("यह पन्ना बताता है कि फ़ोन पर क्या दबाया गया, यह नहीं कि क्या निगला गया।", "This shows what was pressed on the phone, not what was swallowed.")
    val backup get() = p("साथ ले जाएँ (बैकअप)", "Take it with you (backup)")
    val exportAll get() = p("फ़ाइल में सहेजें", "Save to a file")
    val importAll get() = p("फ़ाइल से वापस लाएँ", "Bring back from a file")
    val importReplaces get() = p("इस फ़ोन की दवाएँ इस फ़ाइल वाली से बदल जाएँगी।", "The medicines on this phone will be replaced by the file's.")
    val imported get() = p("वापस आ गया। अब घंटी आज़माइए।", "Restored. Now try the ring.")
    val exported get() = p("फ़ाइल सहेज ली गई।", "Saved.")
    val badBackup get() = p("यह दवा आवाज़ की फ़ाइल नहीं है। कुछ नहीं बदला।", "This is not a Dawa Awaaz file. Nothing was changed.")
    val about get() = p("इस ऐप के बारे में", "About")
    val aboutText get() = p(
        "यह सिर्फ़ अपनों की आवाज़ में याद दिलाता है। दवा के बारे में डॉक्टर से पूछिए।\n\nयह कोई इंटरनेट इस्तेमाल नहीं करता। तस्वीरें और आवाज़ इसी फ़ोन पर रहती हैं, और स्क्रीन लॉक के पीछे छिपी नहीं हैं, ताकि फ़ोन के दोबारा चालू होने पर भी घंटी बजे।",
        "This only reminds you, in the voice of someone you love. For the medicine itself, ask the doctor.\n\nIt uses no internet. Photos and voices stay on this phone, and are not hidden behind the screen lock, so that it can ring after a restart.",
    )
    val language get() = p("English", "हिन्दी")
    val shareTitle get() = p("यह आवाज़ किस दवा के लिए है?", "Which medicine is this voice for?")
    val channelRing get() = p("दवा की घंटी", "Medicine ring")
    val channelQuiet get() = p("घंटी चल रही है", "Ringing now")
}
