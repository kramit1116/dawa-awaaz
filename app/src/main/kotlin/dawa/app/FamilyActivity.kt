package dawa.app

import android.Manifest
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import dawa.core.Days
import dawa.core.Meal
import dawa.core.Medicine
import dawa.core.Plan
import dawa.core.Slot
import dawa.core.Stock
import dawa.core.VoiceFault
import dawa.core.left
import java.io.File
import java.io.FileOutputStream
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

/** What a medicine being added or changed looks like before it is saved. */
class Draft(
    var id: String = "",
    var words: String = "",
    var quarters: Int = 4,
    var slots: Set<Slot> = emptySet(),
    var meal: Meal = Meal.ANY,
    var days: String = "every",
    var weekdays: Set<DayOfWeek> = emptySet(),
    var course: String = "",
    var stock: String = "",
    var warnDays: Int = 5,
    var old: Medicine? = null,
)

/** Set up once, one question on a page. */
class FamilyActivity : Gated() {
    private lateinit var store: Store
    private var page = "home"
    private var draft = Draft()
    private var recorder: Recorder? = null
    private var listening: Caller? = null
    private var heard = ""
    private var shown = YearMonth.now()
    /** Asked about themselves on the way to the first medicine: carry on to it afterwards. */
    private var toFirst = false

    override fun onCreate(state: Bundle?) {
        store = Store(this)
        shown = YearMonth.from(Clock.now().atZone(Clock.zone()))
        // An old phone may throw this screen away while the camera is open: come back where we were.
        page = state?.getString("page") ?: "home"
        toFirst = state?.getBoolean("toFirst") == true
        state?.getBundle("draft")?.let { draft = draftOf(it) }
        super.onCreate(state)
        if (Build.VERSION.SDK_INT >= 33) onBackInvokedDispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT) { goBack() }
    }

    override fun onSaveInstanceState(out: Bundle) {
        typed?.invoke()
        super.onSaveInstanceState(out)
        out.putString("page", page)
        out.putBoolean("toFirst", toFirst)
        out.putBundle("draft", bundle(draft))
    }

    private fun bundle(d: Draft) = Bundle().apply {
        putString("id", d.id)
        putString("words", d.words)
        putInt("quarters", d.quarters)
        putStringArray("slots", d.slots.map { it.name }.toTypedArray())
        putString("meal", d.meal.name)
        putString("days", d.days)
        putStringArray("weekdays", d.weekdays.map { it.name }.toTypedArray())
        putString("course", d.course)
        putString("stock", d.stock)
        putInt("warn", d.warnDays)
        putString("old", d.old?.id)
    }

    private fun draftOf(b: Bundle) = Draft(
        b.getString("id")!!, b.getString("words")!!, b.getInt("quarters"),
        b.getStringArray("slots")!!.map(Slot::valueOf).toSet(), Meal.valueOf(b.getString("meal")!!), b.getString("days")!!,
        b.getStringArray("weekdays")!!.map(DayOfWeek::valueOf).toSet(), b.getString("course")!!, b.getString("stock")!!,
        b.getInt("warn"), b.getString("old")?.let { store.plan().medicine(it) },
    )

    override fun opened() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), ASK_NOTIFY)
        }
        when (page) {
            in STEPS -> step(page)
            "you" -> you()
            "trial" -> trial()
            else -> home()
        }
    }

    override fun onResume() {
        super.onResume()
        // Coming back from a settings page or from the trial ring.
        if (passed && page == "health") health()
        if (passed && page == "trial") trial()
        if (passed && page == "home") home()
    }

    override fun onStop() {
        super.onStop()
        recorder?.stop()
        listening?.stop()
        listening = null
    }

    // Android 13 and later ask the callback registered in onCreate; older ones come here.
    @Deprecated("Steps back through the pages")
    @Suppress("DEPRECATION")
    @android.annotation.SuppressLint("MissingSuperCall", "GestureBackNavigation")
    override fun onBackPressed() = goBack()

    /** One page back; from the first page, away. */
    fun goBack() {
        when {
            !passed || page == "home" -> finish()
            page in STEPS -> {
                val i = STEPS.indexOf(page)
                if (i == 0) home() else step(STEPS[i - 1])
            }
            else -> home()
        }
    }

    // ---- home ----
    fun home() {
        page = "home"
        typed = null
        w = words(this)
        val family = store.family()
        val plan = store.plan()
        val page = page(w.family)
        if (Health.broken(this) && plan.medicines.isNotEmpty()) {
            page.addView(button(w.broken + " " + w.health, 20, Look.BROKEN, Look.PAPER, border = Look.BROKEN) { health() }.lay(params(top = dp(12))))
        }
        toFirst = false
        if (plan.medicines.isEmpty()) page.addView(say(w.aboutText.substringBefore("\n")).lay(params(top = dp(12))))
        else {
            page.addView(say(lastChecked()).lay(params(top = dp(12))))
            lastCame()?.let { page.addView(say(it).lay(params(top = dp(6)))) }
            if (family.phone.isBlank()) page.addView(button(w.noPhone, 20, 0, Look.BROKEN, height = 52) { you() }.lay(params(top = dp(12))))
        }
        page.addView(say(w.medicines, 22).lay(params(top = dp(16))))
        for (m in plan.medicines) {
            page.addView(medicineRow(store, m) { edit(m) }.lay(params(top = dp(8))))
            left(plan, store.journal(), m, Clock.now(), Clock.zone())?.daysLeft?.let { days ->
                page.addView(say(w.daysLeft(days)).lay(params(top = dp(4))))
            }
        }
        page.addView(main("+ " + w.addMedicine) { add() }.apply { id = ID_ADD }.lay(params(top = dp(12))))
        val items = listOf(
            w.aboutYou to { you() },
            (if (family.trialDone) "✓ " + w.trialTitle else w.trialTitle) to { trial() },
            w.health to { health() },
            w.monthPage to { monthPage() },
            w.backup to { backup() },
            w.about to { about() },
            w.language to {
                store.save(family.copy(hindi = !family.hindi))
                RingService.channels(this)
                home()
            },
        )
        items.forEachIndexed { i, (label, act) -> page.addView(plain(label) { act() }.apply { id = ID_MENU + i }.lay(params(top = dp(if (i == 0) 24 else 10)))) }
        show(page)
    }

    /** Said on the family's first page each time it is opened, from a check made at that moment. */
    private fun lastChecked(): String {
        val now = Clock.now().atZone(Clock.zone())
        return w.lastChecked(w.date(now.toLocalDate()), now.toLocalTime(), !Health.broken(this))
    }

    /** When a ring last came: easier to believe than a list of permissions. */
    private fun lastCame(): String? {
        val status = store.status
        if (!status.has("lastRingAt")) return null
        val t = java.time.Instant.ofEpochMilli(status.getLong("lastRingAt")).atZone(Clock.zone())
        return w.cameAt(if (t.toLocalDate() == today()) null else w.date(t.toLocalDate()), t.toLocalTime())
    }

    /** The first medicine is preceded by who is speaking: a name, a number to phone, a face. */
    private fun add() {
        val family = store.family()
        if (store.plan().medicines.isEmpty() && family.name.isBlank() && family.phone.isBlank()) {
            toFirst = true
            you()
        } else {
            edit(null)
        }
    }

    // ---- about you ----
    private fun you() {
        page = "you"
        typed = null
        val family = store.family()
        val view = page(w.aboutYou)
        view.addView(say(w.yourName).lay(params(top = dp(14))))
        val name = field(family.name, w.yourName, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS)
        view.addView(name.lay(params(top = dp(4))))
        view.addView(say(w.yourPhone).lay(params(top = dp(14))))
        val phone = field(family.phone, w.yourPhone, InputType.TYPE_CLASS_PHONE)
        view.addView(phone.lay(params(top = dp(4))))
        view.addView(say(w.theirName).lay(params(top = dp(14))))
        val called = field(family.called, w.theirNameHint, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS)
        view.addView(called.lay(params(top = dp(4))))
        view.addView(say(w.yourFace).lay(params(top = dp(14))))
        if (store.face.exists()) view.addView(FaceView(this, bitmap(store.face, 400)).lay(params(dp(96), dp(96), top = dp(6))))
        fun keep() = store.save(store.family().copy(name = name.text.toString().trim().take(24), phone = w.plainDigits(phone.text.toString()).filter { it.isDigit() || it == '+' }.take(16), called = called.text.toString().trim().take(16)))
        view.addView(plain(w.takePhoto) { keep(); camera(ASK_FACE_CAMERA) }.lay(params(top = dp(8))))
        view.addView(plain(w.choosePhoto) { keep(); gallery(ASK_FACE_PICK) }.lay(params(top = dp(8))))
        // What has been typed survives the camera and a turn of the phone.
        typed = { keep() }
        view.addView(main(if (toFirst) w.next else w.save) { keep(); typed = null; if (toFirst) { toFirst = false; edit(null) } else home() }.apply { id = ID_NEXT }.lay(params(top = dp(20))))
        show(view)
    }

    // ---- one medicine, one question on a page ----
    fun edit(m: Medicine?) {
        draftPhoto.delete()
        draftVoice.delete()
        draft = if (m == null) {
            Draft(id = newId())
        } else {
            store.photo(m.id).takeIf { it.exists() }?.copyTo(draftPhoto, overwrite = true)
            store.voice(m.id).takeIf { it.exists() }?.copyTo(draftVoice, overwrite = true)
            Draft(
                id = m.id, words = m.words, quarters = m.quartersPerDose, slots = m.slots, meal = m.meal,
                days = when (m.days) { Days.Every -> "every"; is Days.Weekdays -> "weekdays"; is Days.Alternate -> "alternate" },
                weekdays = (m.days as? Days.Weekdays)?.days ?: emptySet(),
                course = m.until?.let { maxOf(1, java.time.temporal.ChronoUnit.DAYS.between(today(), it) + 1).toString() } ?: "",
                stock = left(store.plan(), store.journal(), m, Clock.now(), Clock.zone())?.let { w.fraction(it.quarters) } ?: "",
                warnDays = m.warnDays, old = m,
            )
        }
        step("photo")
    }

    private val draftPhoto get() = store.photo(DRAFT)
    private val draftVoice get() = store.voice(DRAFT)
    private fun today() = Clock.now().atZone(Clock.zone()).toLocalDate()
    private fun newId() = java.util.UUID.randomUUID().toString().replace("-", "").take(12)

    private var typed: (() -> Unit)? = null

    private fun step(name: String, keepSound: Boolean = false) {
        page = name
        typed = null
        if (!keepSound) {
            listening?.stop()
            listening = null
        }
        val d = draft
        val view = when (name) {
            "photo" -> page(w.photoTitle).apply {
                addView(say(w.photoHint).lay(params(top = dp(8))))
                if (draftPhoto.exists()) {
                    addView(ImageView(context).apply {
                        setImageBitmap(bitmap(draftPhoto, 900))
                        scaleType = ImageView.ScaleType.FIT_CENTER
                        contentDescription = w.photoTitle
                    }.lay(params(height = dp(240), top = dp(12))))
                }
                addView(main(w.takePhoto) { camera(ASK_CAMERA) }.lay(params(top = dp(12))))
                addView(plain(w.choosePhoto) { gallery(ASK_PICK) }.lay(params(top = dp(8))))
            }
            "words" -> page(w.wordsTitle).apply {
                val box = field(d.words, w.wordsHint)
                addView(say(w.wordsHint).lay(params(top = dp(8))))
                addView(box.apply { id = ID_WORDS }.lay(params(top = dp(8))))
                typed = { d.words = box.text.toString().trim().take(40) }
            }
            "count" -> page(w.howMany).apply {
                for ((q, label) in listOf(1 to "¼", 2 to "½", 3 to "¾", 4 to "1", 6 to "1½", 8 to "2", 12 to "3", 16 to "4")) {
                    addView(choice(w.count(q), d.quarters == q) { d.quarters = q; step(name) }.lay(params(top = dp(8))))
                }
            }
            "when" -> page(w.whenTitle).apply {
                val times = store.plan()
                for (slot in Slot.entries) {
                    addView(
                        row(
                            SkyView(context, slot).lay(params(dp(48), dp(40))),
                            choice("${w.slot(slot)} ${w.clock(times.time(slot))}", slot in d.slots) {
                                d.slots = if (slot in d.slots) d.slots - slot else d.slots + slot
                                step(name)
                            }.apply { id = ID_SLOT + slot.ordinal }.lay(params(0, weight = 1f, left = dp(8))),
                        ).lay(params(top = dp(10))),
                    )
                    if (slot in d.slots) addView(plain(w.changeTime) { pickTime(slot) }.lay(params(top = dp(4), left = dp(56))))
                }
                addView(say(w.foodTitle, 22).lay(params(top = dp(20))))
                for (meal in Meal.entries) addView(choice(w.meal(meal), d.meal == meal) { d.meal = meal; step(name) }.lay(params(top = dp(8))))
            }
            "days" -> page(w.daysTitle).apply {
                for ((key, label) in listOf("every" to w.everyDay, "alternate" to w.alternate, "weekdays" to w.someDays)) {
                    addView(choice(label, d.days == key) { typed?.invoke(); d.days = key; step(name) }.lay(params(top = dp(8))))
                }
                if (d.days == "weekdays") {
                    DayOfWeek.entries.forEach { day ->
                        addView(choice(w.weekdayNames[day.ordinal], day in d.weekdays) {
                            typed?.invoke()
                            d.weekdays = if (day in d.weekdays) d.weekdays - day else d.weekdays + day
                            step(name)
                        }.lay(params(top = dp(6), left = dp(24))))
                    }
                }
                addView(say(w.courseEnd).lay(params(top = dp(20))))
                val box = field(d.course, w.courseEnd, InputType.TYPE_CLASS_NUMBER)
                addView(box.lay(params(top = dp(6))))
                typed = { d.course = box.text.toString().trim().take(4) }
            }
            "stock" -> page(w.stockTitle).apply {
                addView(say(w.stockHint).lay(params(top = dp(8))))
                val box = field(d.stock, w.stockHint, InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
                addView(box.apply { id = ID_STOCK }.lay(params(top = dp(8))))
                typed = { d.stock = box.text.toString().trim().take(6) }
                addView(say(w.warnBefore).lay(params(top = dp(20))))
                for (n in listOf(3, 5, 7)) addView(choice(w.days(n), d.warnDays == n) { typed?.invoke(); d.warnDays = n; step(name) }.lay(params(top = dp(8))))
            }
            else -> voicePage()
        }
        val last = name == STEPS.last()
        view.addView(
            main(if (last) w.save else w.next) {
                typed?.invoke()
                val missing = when (name) {
                    "photo" -> w.needPhoto.takeIf { !draftPhoto.exists() }
                    "words" -> w.needWords.takeIf { d.words.isBlank() }
                    "when" -> w.needSlot.takeIf { d.slots.isEmpty() }
                    else -> null
                }
                if (missing != null) toast(missing) else if (last) saveDraft() else step(STEPS[STEPS.indexOf(name) + 1])
            }.apply { id = ID_NEXT }.lay(params(top = dp(24))),
        )
        view.addView(plain(w.back) { typed?.invoke(); goBack() }.lay(params(top = dp(10))))
        // Two touches from the first page: the medicine, then this.
        if (name == "photo") d.old?.let { old -> voiceSwitch(old.id, name)?.let { view.addView(it.lay(params(top = dp(32)))) } }
        d.old?.let { old -> view.addView(plain(w.removeMedicine) {
            val voices = store.voice(old.id).exists() || store.awayVoices(old.id).isNotEmpty()
            confirm(w.removeMedicine + ": " + old.words + if (voices) "\n" + w.voicesGoToo else "") { remove(old) }
        }.lay(params(top = dp(32)))) }
        show(view)
    }

    private fun voicePage(): LinearLayout = page(w.voiceTitle).apply {
        addView(text(w.voiceLine(draft.words, draft.meal, store.family().called), 28, bold = true).lay(params(top = dp(14))))
        val recording = recorder != null
        addView(
            main(if (recording) w.stopRecording else w.record) { if (recording) recorder?.stop() else record() }
                .apply { id = ID_RECORD }.lay(params(top = dp(18))),
        )
        if (draftVoice.exists() && !recording) {
            val playing = listening != null && heard == DRAFT
            addView(plain(if (playing) w.stopRecording else w.listen) { if (playing) step("voice") else listen() }.apply { id = ID_LISTEN }.lay(params(top = dp(10))))
        } else if (!recording) {
            addView(say(w.noVoice).lay(params(top = dp(14))))
        }
        if (!recording) voiceSwitch(draft.old?.id, "voice")?.let { addView(it.lay(params(top = dp(24)))) }
        if (!recording) draft.old?.let { earlierVoices(it.id) }
    }

    /** Once through, as the start of a ring sounds. */
    private fun listen(recording: String = DRAFT) {
        val c = runCatching { Caller(this, store, recording, once = true) }.getOrNull() ?: return
        listening?.stop()
        listening = c
        heard = recording
        runCatching {
            c.start {
                runOnUiThread {
                    c.stop()
                    if (listening === c) {
                        listening = null
                        if (page == "voice") step("voice")
                    }
                }
            }
        }.onFailure { c.stop(); listening = null }
        step("voice", keepSound = true)
    }

    /**
     * Stops using a voice, or takes it up again. A saved recording is only put away, never destroyed:
     * it may be all there is left of somebody.
     */
    private fun voiceSwitch(medicine: String?, onPage: String): View? {
        val latest = medicine?.let { store.awayVoices(it).firstOrNull() }
        val inUse = draftVoice.exists() || medicine?.let { store.voice(it).exists() } == true
        return when {
            inUse -> plain(w.removeVoice) {
                if (medicine != null) putVoicesAway(medicine) else draftVoice.delete()
                step(onPage)
            }.apply { id = ID_VOICE_AWAY }
            latest != null -> plain(w.bringVoiceBack) { takeUp(medicine, latest); step(onPage) }.apply { id = ID_VOICE_BACK }
            else -> null
        }
    }

    /** The saved voice, and then a newer one not yet saved, so that the newest comes back first. */
    private fun putVoicesAway(medicine: String) {
        val saved = store.voice(medicine)
        val unsaved = draftVoice.exists() && !(saved.exists() && saved.readBytes().contentEquals(draftVoice.readBytes()))
        store.putAway(medicine, saved)
        if (unsaved) store.putAway(medicine, draftVoice) else draftVoice.delete()
    }

    /** An earlier recording becomes the voice again; the one it replaces is kept. */
    private fun takeUp(medicine: String, recording: File) {
        val held = File(store.media, "$medicine.taking")
        check(recording.renameTo(held)) { "could not take up the recording" }
        putVoicesAway(medicine)
        check(held.renameTo(store.voice(medicine))) { "could not take up the recording" }
        store.voice(medicine).copyTo(draftVoice, overwrite = true)
    }

    /** The other recordings, when "bring the voice back" alone would not reach them all. */
    private fun LinearLayout.earlierVoices(medicine: String) {
        val kept = store.awayVoices(medicine)
        val inUse = draftVoice.exists() || store.voice(medicine).exists()
        if (kept.isEmpty() || (!inUse && kept.size == 1)) return
        addView(say(w.earlierVoices, 22).lay(params(top = dp(28))))
        kept.forEachIndexed { i, file ->
            val day = w.date(java.time.Instant.ofEpochMilli(file.lastModified()).atZone(Clock.zone()).toLocalDate())
            val key = file.name.removeSuffix(".wav")
            addView(say(w.voiceFrom(day, i + 1)).lay(params(top = dp(14))))
            val playing = listening != null && heard == key
            addView(plain(if (playing) w.stopRecording else w.listen) { if (playing) step("voice") else listen(key) }.apply { id = ID_EARLIER_LISTEN + i }.lay(params(top = dp(4))))
            addView(plain(w.useThisVoice) { takeUp(medicine, file); step("voice") }.apply { id = ID_EARLIER_USE + i }.lay(params(top = dp(4))))
        }
    }

    private fun record() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), ASK_MIC)
            return
        }
        listening?.stop()
        val r = Recorder()
        val started = r.start { clip ->
            val fault = Voice.keep(clip, draftVoice)
            runOnUiThread {
                recorder = null
                toast(when (fault) { VoiceFault.NONE -> w.voiceSaved; VoiceFault.TOO_QUIET -> w.tooQuiet; VoiceFault.TOO_SHORT -> w.tooShort })
                if (page == "voice") step("voice")
            }
        }
        if (started) {
            recorder = r
            step("voice")
        } else {
            toast(w.micRefused)
        }
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        if (code == ASK_MIC) {
            if (results.firstOrNull() == PackageManager.PERMISSION_GRANTED) record() else toast(w.micRefused)
        }
    }

    private fun pickTime(slot: Slot) {
        val now = store.plan().time(slot)
        TimePickerDialog(this, { _, h, m ->
            setTime(slot, LocalTime.of(h, m))
        }, now.hour, now.minute, false).show()
    }

    /** Keeps the four times in the order their names promise. */
    fun setTime(slot: Slot, time: LocalTime) {
        val plan = store.plan()
        val times = plan.times + (slot to time)
        if (Plan.outOfOrder(times) != null) return toast(w.timeOrder)
        store.save(plan.copy(times = times))
        Alarms.wake(this)
        step("when")
    }

    fun saveDraft() {
        val d = draft
        val old = d.old
        val now = Clock.now()
        val days = when {
            d.days == "weekdays" && d.weekdays.isNotEmpty() -> Days.Weekdays(d.weekdays)
            d.days == "alternate" -> Days.Alternate((old?.days as? Days.Alternate)?.first ?: today())
            else -> Days.Every
        }
        val count = w.plainDigits(d.stock).replace("½", ".5").replace("¼", ".25").replace("¾", ".75").toDoubleOrNull()
        val quarters = count?.let { (it * 4).toInt().coerceIn(0, 4000) }
        // The count is only "counted now" if somebody typed a different number.
        val before = old?.let { left(store.plan(), store.journal(), it, now, Clock.zone())?.quarters }
        val stock = when {
            quarters == null -> null
            old?.stock != null && quarters == before -> old.stock
            else -> Stock(quarters, now)
        }
        val medicine = Medicine(
            d.id, d.words, d.quarters, d.slots, d.meal, days,
            since = old?.since ?: now,
            until = w.plainDigits(d.course).toLongOrNull()?.takeIf { it > 0 }?.let { today().plusDays(it - 1) },
            stock = stock, warnDays = d.warnDays,
        )
        draftPhoto.takeIf { it.exists() }?.copyTo(store.photo(d.id), overwrite = true)
        if (draftVoice.exists()) {
            val saved = store.voice(d.id)
            // An unchanged voice is left alone: its date is how one is told from another.
            if (!saved.exists() || !saved.readBytes().contentEquals(draftVoice.readBytes())) {
                // Recorded over: the one before is kept.
                if (saved.exists()) store.putAway(d.id, saved)
                draftVoice.copyTo(saved, overwrite = true)
            }
        }
        draftPhoto.delete()
        draftVoice.delete()
        val plan = store.plan()
        val list = if (old == null) plan.medicines + medicine else plan.medicines.map { if (it.id == medicine.id) medicine else it }
        store.save(plan.copy(medicines = list))
        Alarms.wake(this)
        if (store.family().trialDone) home() else trial()
    }

    private fun remove(m: Medicine) {
        val plan = store.plan()
        store.save(plan.copy(medicines = plan.medicines.filter { it.id != m.id }))
        store.photo(m.id).delete()
        store.voice(m.id).delete()
        store.awayVoices(m.id).forEach { it.delete() }
        // Its planned rings are no longer owed.
        store.savePlanned(emptyList())
        Alarms.wake(this)
        home()
    }

    // ---- the trial ----
    private fun trial() {
        page = "trial"
        val family = store.family()
        val view = page(w.trialTitle)
        val armed = store.status.optBoolean("trialArmed")
        view.addView(say(if (family.trialDone) w.trialDone else w.trialNotDone, 22).lay(params(top = dp(12))))
        val status = store.status
        if (family.trialDone && status.has("trialAt")) {
            val at = java.time.Instant.ofEpochMilli(status.getLong("trialAt")).atZone(Clock.zone()).toLocalTime()
            view.addView(text(w.trialRang(at, status.optBoolean("trialLocked"), status.optBoolean("trialVoice")), 26, Look.TAKEN, bold = true).lay(params(top = dp(12))))
        }
        view.addView(say(w.trialText).lay(params(top = dp(12))))
        if (armed) view.addView(say(w.trialWaiting, 22).lay(params(top = dp(12))))
        view.addView(
            main(w.trialStart) {
                if (store.plan().medicines.isEmpty()) toast(w.addMedicine) else {
                    store.save(store.family().copy(trialDone = false))
                    Alarms.trial(this)
                    trial()
                }
            }.apply { id = ID_TRIAL }.lay(params(top = dp(16))),
        )
        view.addView(say(w.restartText).lay(params(top = dp(24))))
        Health.maker()?.let { maker ->
            view.addView(say(w.makerText(maker)).lay(params(top = dp(24))))
            view.addView(plain(w.appSettings) { open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) }.lay(params(top = dp(8))))
        }
        view.addView(say(w.forceStop).lay(params(top = dp(24))))
        view.addView(plain(w.health) { health() }.lay(params(top = dp(16))))
        view.addView(plain(w.back) { home() }.lay(params(top = dp(10))))
        show(view)
    }

    // ---- is it working ----
    private fun health() {
        page = "health"
        RingService.channels(this)
        Alarms.wake(this)
        val view = page(w.health)
        val status = store.status
        val zone = Clock.zone()
        val last = if (!status.has("lastRingAt")) w.lastRingNever else {
            val t = java.time.Instant.ofEpochMilli(status.getLong("lastRingAt")).atZone(zone)
            w.lastRing(w.date(t.toLocalDate()), w.clock(t.toLocalTime()), status.optLong("lastRingLate"))
        }
        view.addView(text(last, 22, bold = true).lay(params(top = dp(12))))
        schedule(store).nextRings(Clock.now(), 1).firstOrNull()?.let {
            val t = it.at.atZone(zone)
            view.addView(say(w.nextRing(w.date(t.toLocalDate()), w.clock(t.toLocalTime())), 20).lay(params(top = dp(6))))
        }
        for (check in Health.checks(this)) {
            // A tick or a stop sign, and words: never colour alone.
            val words = check.name + ": " + if (check.ok) w.ok else w.notOk
            view.addView(text(if (check.ok) "✓  $words" else stopSign(this, words), 20, if (check.ok) Look.TAKEN else Look.BROKEN, bold = true).lay(params(top = dp(18))))
            val fix = check.fix
            if (!check.ok && fix != null) view.addView(plain(w.fix) { open(fix) }.lay(params(top = dp(6))))
        }
        if (status.has("missedAt") || status.has("soundFailed")) {
            view.addView(plain(w.trialTitle) { store.update { remove("missedAt") }; trial() }.lay(params(top = dp(12))))
        }
        view.addView(say(w.ringLoudness, 22).lay(params(top = dp(24))))
        val family = store.family()
        for ((level, label) in listOf(100 to w.loud, 85 to w.medium, 55 to w.soft)) {
            view.addView(choice(label, family.volume == level) { store.save(family.copy(volume = level)); health() }.lay(params(top = dp(8))))
        }
        view.addView(say(w.forceStop).lay(params(top = dp(24))))
        view.addView(plain(w.back) { home() }.lay(params(top = dp(16))))
        show(view)
    }

    // ---- the month page ----
    private fun monthPage() {
        page = "month"
        val painter = MonthPainter(this, shown)
        val view = page(w.month(shown))
        view.addView(
            ImageView(this).apply {
                setImageBitmap(painter.picture(2))
                adjustViewBounds = true
                contentDescription = w.monthPage
                background = box(android.graphics.Color.WHITE, 0f, Look.WORDS, dp(1))
            }.lay(params(top = dp(10))),
        )
        view.addView(main(w.sharePdf) { painter.pdf(Files.out(this, Files.PDF)); share(Files.PDF, "application/pdf") }.lay(params(top = dp(12))))
        view.addView(plain(w.sharePicture) { painter.png(Files.out(this, Files.PNG)); share(Files.PNG, "image/png") }.lay(params(top = dp(8))))
        view.addView(plain(w.previousMonth) { shown = shown.minusMonths(1); monthPage() }.lay(params(top = dp(16))))
        view.addView(plain(w.nextMonth) { shown = shown.plusMonths(1); monthPage() }.lay(params(top = dp(8))))
        view.addView(plain(w.back) { home() }.lay(params(top = dp(16))))
        show(view)
    }

    private fun share(name: String, type: String) {
        val uri = Files.uri(this, name)
        val send = Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = android.content.ClipData.newRawUri(name, uri)
        open(Intent.createChooser(send, w.monthPage).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }

    // ---- take it with you ----
    private fun backup() {
        page = "backup"
        val view = page(w.backup)
        view.addView(main(w.exportAll) {
            startFor(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip").putExtra(Intent.EXTRA_TITLE, "dawa-awaaz-${today()}.zip"), ASK_EXPORT)
        }.lay(params(top = dp(16))))
        view.addView(plain(w.importAll) {
            confirm(w.importReplaces) { startFor(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), ASK_IMPORT) }
        }.lay(params(top = dp(12))))
        view.addView(plain(w.back) { home() }.lay(params(top = dp(24))))
        show(view)
    }

    private fun about() {
        page = "about"
        val view = page(w.about)
        view.addView(say(w.aboutText, 20).lay(params(top = dp(12))))
        view.addView(plain(w.back) { home() }.lay(params(top = dp(24))))
        show(view)
    }

    // ---- other apps ----
    private fun camera(code: Int) {
        val file = Files.out(this, Files.CAMERA)
        file.delete()
        file.createNewFile()
        val uri = Files.uri(this, Files.CAMERA)
        val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, uri)
            .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        intent.clipData = android.content.ClipData.newRawUri("photo", uri)
        startFor(intent, code)
    }

    private fun gallery(code: Int) = startFor(Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), code)

    private fun startFor(intent: Intent, code: Int) {
        runCatching {
            @Suppress("DEPRECATION")
            startActivityForResult(intent, code)
        }.onFailure { toast(w.cannotRead) }
    }

    private fun open(intent: Intent) {
        runCatching { startActivity(intent) }
    }

    @Deprecated("The plain framework way, without AndroidX")
    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        if (result != RESULT_OK) return
        when (code) {
            ASK_CAMERA, ASK_PICK, ASK_FACE_CAMERA, ASK_FACE_PICK -> {
                val face = code == ASK_FACE_CAMERA || code == ASK_FACE_PICK
                val uri = if (code == ASK_CAMERA || code == ASK_FACE_CAMERA) Uri.fromFile(Files.out(this, Files.CAMERA)) else data?.data ?: return
                val ok = runCatching { keepPhoto(uri, if (face) store.face else draftPhoto) }.isSuccess
                Files.out(this, Files.CAMERA).delete()
                if (!ok) toast(w.cannotRead)
                if (face) you() else step("photo")
            }
            ASK_EXPORT -> {
                val uri = data?.data ?: return
                val ok = runCatching { contentResolver.openOutputStream(uri, "wt")!!.use { Backup.write(store, it) } }.isSuccess
                toast(if (ok) w.exported else w.cannotRead)
            }
            ASK_IMPORT -> {
                val uri = data?.data ?: return
                val ok = runCatching { contentResolver.openInputStream(uri)!!.use { Backup.read(store, it) } }.getOrDefault(false)
                if (ok) {
                    store.savePlanned(emptyList())
                    // A new phone has not been tried yet.
                    store.save(store.family().copy(trialDone = false))
                    Alarms.wake(this)
                    w = words(this)
                    toast(w.imported)
                    trial()
                } else {
                    toast(w.badBackup)
                }
            }
        }
    }

    /** Upright, no larger than needed, as a JPEG of our own. */
    fun keepPhoto(uri: Uri, into: File) {
        val picture = if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, uri)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = maxOf(info.size.width, info.size.height)
                if (longest > 1400) decoder.setTargetSize(info.size.width * 1400 / longest, info.size.height * 1400 / longest)
            }
        } else {
            oldDecode(uri)
        }
        into.parentFile!!.mkdirs()
        FileOutputStream(into).use { picture.compress(Bitmap.CompressFormat.JPEG, 88, it) }
    }

    /** Android 8: decode small, then turn it the way the camera says it was held. */
    private fun oldDecode(uri: Uri): Bitmap {
        val temp = File(cacheDir, "picked")
        contentResolver.openInputStream(uri)!!.use { input -> temp.outputStream().use { input.copyTo(it) } }
        val small = bitmap(temp, 1400) ?: error("not a picture")
        val turn = when (android.media.ExifInterface(temp.path).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) {
            3 -> 180f
            6 -> 90f
            8 -> 270f
            else -> 0f
        }
        temp.delete()
        if (turn == 0f) return small
        return Bitmap.createBitmap(small, 0, 0, small.width, small.height, android.graphics.Matrix().apply { postRotate(turn) }, true)
    }

    private fun confirm(question: String, yes: () -> Unit) {
        AlertDialog.Builder(this).setMessage(question).setPositiveButton(android.R.string.ok) { _, _ -> yes() }.setNegativeButton(w.cancel, null).show()
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    companion object {
        val STEPS = listOf("photo", "words", "count", "when", "days", "stock", "voice")
        private const val DRAFT = "draft"
        private const val ASK_NOTIFY = 1
        private const val ASK_MIC = 2
        private const val ASK_CAMERA = 3
        private const val ASK_PICK = 4
        private const val ASK_FACE_CAMERA = 5
        private const val ASK_FACE_PICK = 6
        private const val ASK_EXPORT = 7
        private const val ASK_IMPORT = 8
        const val ID_ADD = 4001
        const val ID_NEXT = 4002
        const val ID_WORDS = 4003
        const val ID_STOCK = 4004
        const val ID_RECORD = 4005
        const val ID_TRIAL = 4006
        const val ID_SLOT = 4100
        const val ID_MENU = 4200
        const val ID_LISTEN = 4300
        const val ID_VOICE_AWAY = 4301
        const val ID_VOICE_BACK = 4302
        const val ID_EARLIER_LISTEN = 4400
        const val ID_EARLIER_USE = 4500
    }
}
