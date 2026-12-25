package dawa.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import dawa.core.DoseId
import dawa.core.Due
import dawa.core.Event
import dawa.core.Slot
import dawa.core.State
import dawa.core.left
import java.util.Locale

/** Today: four bands, each with the sky of its hour, each medicine still lying there or its paper empty. */
class MainActivity : Activity() {
    private var voice: TextToSpeech? = null
    private var voiceReady = false

    /** True from the moment the app is opened until the day has been shown once. */
    private var fresh = false
    private var toSay: String? = null
    /** What the present time of day says when touched. */
    private var presentLine: String? = null

    override fun onCreate(state: Bundle?) {
        bare()
        super.onCreate(state)
        fresh = state == null
        runCatching {
            voice = TextToSpeech(applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) voiceReady = (voice?.setLanguage(Locale(if (words(this).hi) "hi" else "en", "IN")) ?: -1) >= 0
                if (voiceReady) toSay?.let(::say)
                toSay = null
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Opening the app is one of the moments at which rings are checked and planned.
        Alarms.wake(this)
        draw()
        val first = fresh
        fresh = false
        val schedule = schedule(Store(this))
        val now = Clock.now()
        // Someone who cannot read hears the voice and opens the app: the green button must be there.
        if (schedule.ringing(now).isNotEmpty()) return startActivity(Intent(this, RingActivity::class.java))
        if (!first) return
        // A little late, and the ringing over: the medicine comes up large and silent, without being asked for.
        val waiting = schedule.day(today()).lastOrNull { schedule.state(it.dose, now) == State.PENDING }
        if (waiting != null) open(waiting.dose) else answer()
    }

    override fun onPause() {
        toSay = null
        super.onPause()
    }

    /**
     * "Did I take it?" answered aloud, without a touch: the present time of day says its own line.
     * A screen reader is already speaking, so then we keep quiet.
     */
    private fun answer() {
        val reader = getSystemService(android.view.accessibility.AccessibilityManager::class.java)
        if (reader.isTouchExplorationEnabled) return
        val line = presentLine ?: return
        if (voiceReady) say(line) else toSay = line
    }

    /** The day turns at four in the morning: at one o'clock, last night's medicine is still "today's". */
    private fun today() = Clock.now().atZone(Clock.zone()).minusHours(4).toLocalDate()

    override fun onDestroy() {
        voice?.shutdown()
        super.onDestroy()
    }

    private fun say(line: String) {
        if (voiceReady) voice?.speak(line, TextToSpeech.QUEUE_FLUSH, null, "slot")
    }

    fun draw() {
        val store = Store(this)
        val w = words(this)
        val family = store.family()
        val plan = store.plan()
        val journal = store.journal()
        val schedule = schedule(store)
        val now = Clock.now()
        val doses = schedule.day(today())
        val present = presentSlot(now.local().hour)

        window.statusBarColor = Look.HOUSE
        window.navigationBarColor = Look.HOUSE
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        val page = column().apply {
            setBackgroundColor(Look.HOUSE)
        }.padded(dp(14), dp(14))

        if (Health.broken(this) && plan.medicines.isNotEmpty()) {
            page.addView(
                column(
                    text(w.broken + " " + w.tellFamily(family.name), 26, Look.PAPER, bold = true),
                    button(w.call(family.name), 24, Look.PAPER, Look.BROKEN, height = 56) { dial(family.phone) }.lay(params(top = dp(10))),
                ).apply {
                    background = box(Look.BROKEN, dp(16).toFloat())
                    setPadding(dp(14), dp(14), dp(14), dp(14))
                    id = ID_BROKEN
                }.lay(params()),
            )
        }
        page.addView(text(w.today, 32, bold = true).lay(params(top = dp(2))))

        if (plan.medicines.isEmpty()) {
            page.addView(text(w.noMedicines, 28).apply { gravity = Gravity.CENTER }.lay(params(height = 0, weight = 1f)))
        } else {
            presentLine = null
            for (slot in Slot.entries) {
                val mine = doses.filter { it.dose.slot == slot }
                if (mine.isEmpty() && plan.medicines.none { slot in it.slots }) continue
                page.addView(band(store, w, slot, mine, slot == present).lay(params(weight = 1f, top = dp(14))))
            }
        }

        // Running out: told here and after a dose, never in place of a ring.
        plan.medicines.mapNotNull { m -> left(plan, journal, m, now, Clock.zone())?.takeIf { it.buyNow }?.let { m to it } }.forEach { (m, l) ->
            page.addView(
                row(
                    picture(store, m.id, m.words).lay(params(dp(64), dp(64))),
                    text(w.daysLeft(l.daysLeft!!), 24, bold = true).lay(params(0, weight = 1f, left = dp(12))),
                ).apply {
                    background = box(Look.PAPER, dp(16).toFloat(), Look.WORDS, dp(2))
                    setPadding(dp(10), dp(8), dp(10), dp(8))
                }.lay(params(top = dp(12))),
            )
        }

        page.addView(
            button(w.family, 24, 0, Look.WORDS, height = 56) { startActivity(Intent(this, FamilyActivity::class.java)) }
                .apply { id = ID_FAMILY }
                .lay(params(ViewGroup.LayoutParams.WRAP_CONTENT, top = dp(14)).apply { gravity = Gravity.END }),
        )
        setContentView(scroller(page).apply { setBackgroundColor(Look.HOUSE) })
    }

    /** The time of day we are in, as people say it. */
    private fun presentSlot(hour: Int) = when (hour) {
        in 4..11 -> Slot.MORNING
        in 12..15 -> Slot.NOON
        in 16..19 -> Slot.EVENING
        else -> Slot.NIGHT
    }

    private fun picture(store: Store, medicine: String, words: String) = ImageView(this).apply {
        setImageBitmap(bitmap(store.photo(medicine), 400))
        scaleType = ImageView.ScaleType.FIT_CENTER
        contentDescription = words
    }

    private fun band(store: Store, w: Words, slot: Slot, doses: List<Due>, present: Boolean): View {
        val ink = Look.on(slot)
        val schedule = schedule(store)
        val journal = store.journal()
        val now = Clock.now()
        // With very large letters the picture goes above the words, so that words keep the width.
        val stacked = resources.configuration.fontScale > 1.3f
        val spoken = ArrayList<String>()
        val band = column(
            row(
                SkyView(this, slot).lay(params(dp(56), dp(48))),
                text(w.slot(slot), 30, ink, bold = true).lay(params(0, weight = 1f, left = dp(10))),
                // Shows that the band speaks when touched.
                SpeakerView(this, ink).lay(params(dp(36), dp(36))),
            ),
        )
        if (doses.isEmpty()) band.addView(text(w.nothingToday, 24, ink).lay(params(top = dp(6))))

        for (due in doses) {
            val m = store.plan().medicine(due.dose.medicine) ?: continue
            val state = schedule.state(due.dose, now)
            val at = due.at.local()
            val line = when (state) {
                State.TAKEN -> w.taken + ", " + w.takenAt(journal.taken(due.dose)!!.at.local())
                State.NOT_DUE -> w.willRing(at)
                State.PHONE_OFF -> w.phoneWasOff
                State.PENDING, State.LATE -> w.remainingLabel
            }
            spoken += "${m.words}, $line"
            // The medicine still lying there, or its paper empty.
            val thing = if (state == State.TAKEN) emptied(store, m.id, m.words) else picture(store, m.id, m.words)
            val name = text(m.words, 24, ink, bold = true)
            val told = column(name, text(line, 24, ink).lay(params(top = dp(4))))
            val item = if (stacked) {
                column(thing.lay(params(dp(128), dp(96))), told.lay(params(top = dp(6))))
            } else {
                row(thing.lay(params(dp(104), dp(78))), told.lay(params(0, weight = 1f, left = dp(12))))
            }
            thing.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            item.tag = due.dose
            item.isFocusable = true
            item.contentDescription = "${m.words}, $line"
            item.minimumHeight = dp(56)
            item.setOnClickListener {
                when (state) {
                    State.TAKEN -> say("${w.slot(slot)}, ${m.words}, $line")
                    State.NOT_DUE -> {
                        say(line)
                        Toast.makeText(this, line, Toast.LENGTH_LONG).show()
                    }
                    else -> open(due.dose)
                }
            }
            band.addView(item.lay(params(top = dp(10))))
        }
        val line = w.slot(slot) + ". " + spoken.ifEmpty { listOf(w.nothingToday) }.joinToString(". ")
        return band.apply {
            if (present) presentLine = line
            gravity = Gravity.CENTER_VERTICAL
            background = box(Look.sky(slot), dp(18).toFloat(), Look.WORDS, if (present) dp(6) else 0)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            minimumHeight = dp(92)
            tag = slot
            setOnClickListener { say(line) }
        }
    }

    /** Empty paper, with the medicine's picture small in its corner: two may have been taken. */
    private fun emptied(store: Store, medicine: String, words: String) = FrameLayout(this).apply {
        addView(EmptyPaper(context, Look.TAKEN), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        addView(picture(store, medicine, words).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }, FrameLayout.LayoutParams(dp(48), dp(36), Gravity.BOTTOM or Gravity.END))
    }

    private fun open(dose: DoseId) {
        startActivity(
            Intent(this, RingActivity::class.java)
                .putExtra(RingActivity.EXTRA_MEDICINE, dose.medicine)
                .putExtra(RingActivity.EXTRA_DATE, dose.date.toString())
                .putExtra(RingActivity.EXTRA_SLOT, dose.slot.name),
        )
    }

    private fun dial(phone: String) {
        runCatching { startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))) }
    }

    companion object {
        const val ID_FAMILY = 2001
        const val ID_BROKEN = 2002
    }
}
