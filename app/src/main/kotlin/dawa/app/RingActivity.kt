package dawa.app

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.window.OnBackInvokedDispatcher
import dawa.core.DoseId
import dawa.core.Event
import dawa.core.Medicine
import dawa.core.Slot
import dawa.core.State
import dawa.core.left
import java.time.LocalDate

/**
 * The page the older person answers: who is speaking, the medicine's own picture, the family's words,
 * and one large green button. Once pressed, there is no button left to press again.
 */
class RingActivity : Activity() {
    private lateinit var store: Store
    private lateinit var w: Words
    private val handler = Handler(Looper.getMainLooper())
    private var shownAt = 0L
    private var current: DoseId? = null
    private var trial = false

    /** True while the plain "Taken" button is on the screen. */
    private var asking = false

    /** A dose opened by hand from the day page: shown without ringing. */
    private var chosen: DoseId? = null

    override fun onCreate(state: Bundle?) {
        bare()
        super.onCreate(state)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // Back and swipe do not answer a ring.
        if (Build.VERSION.SDK_INT >= 33) onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) { if (chosen != null) finish() }
        store = Store(this)
        w = words(this)
        read(intent)
        next()
    }

    /**
     * A page left lying on the shelf grows old where it is. Asked again whenever it comes back to the
     * screen, and while it shows: a dose that has become late must not keep its plain green button.
     */
    private val lookAgain = object : Runnable {
        override fun run() {
            val dose = current ?: return
            if (!asking) return
            val medicine = store.plan().medicine(dose.medicine) ?: return finish()
            val schedule = schedule(store)
            when {
                schedule.state(dose, Clock.now()) == State.TAKEN -> return finish()
                schedule.isLate(dose, Clock.now()) -> {
                    late(dose, medicine)
                    shownAt = SystemClock.elapsedRealtime()
                }
                else -> handler.postDelayed(this, LOOK_MS)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        handler.removeCallbacks(lookAgain)
        lookAgain.run()
    }

    override fun onStop() {
        handler.removeCallbacks(lookAgain)
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        read(intent)
        next()
    }

    // Android 13 and later ask the callback registered above; older ones come here.
    @Deprecated("Back does not answer a ring")
    @Suppress("DEPRECATION")
    @android.annotation.SuppressLint("MissingSuperCall", "GestureBackNavigation")
    override fun onBackPressed() {
        if (chosen != null) finish()
    }

    private fun read(intent: Intent) {
        trial = intent.getBooleanExtra(RingService.EXTRA_TRIAL, false)
        val medicine = intent.getStringExtra(EXTRA_MEDICINE)
        chosen = if (medicine == null) null else DoseId(medicine, LocalDate.parse(intent.getStringExtra(EXTRA_DATE)), Slot.valueOf(intent.getStringExtra(EXTRA_SLOT)!!))
    }

    /** The next medicine to answer. Several come one after the other: there is no "all taken". */
    private fun next() {
        handler.removeCallbacksAndMessages(null)
        settleLight()
        asking = false
        val plan = store.plan()
        val schedule = schedule(store)
        val now = Clock.now()
        val dose = when {
            trial -> plan.medicines.firstOrNull()?.let { DoseId(it.id, now.atZone(Clock.zone()).toLocalDate(), it.slots.first()) }
            chosen != null -> chosen?.takeIf { schedule.state(it, now) != State.TAKEN }
            else -> schedule.ringing(now).firstOrNull()
        }
        val medicine = dose?.let { plan.medicine(it.medicine) }
        if (dose == null || medicine == null) {
            // A notification touched long after the ring: show the day, never nothing.
            if (chosen == null && !trial && current == null) startActivity(Intent(this, MainActivity::class.java))
            finish()
            return
        }
        current = dose
        // An unanswered page lets the screen sleep after two minutes, to save the battery.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        handler.postDelayed({ window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }, 120_000)
        if (chosen == null) RingService.start(this, trial, medicine.id)
        if (!trial && schedule.isLate(dose, now)) late(dose, medicine) else ringing(dose, medicine)
        shownAt = SystemClock.elapsedRealtime()
    }

    private val small get() = resources.configuration.screenHeightDp < 640

    /** Very large letters on a small phone: the words give way first, never the photo or the button. */
    private val tight get() = small && resources.configuration.fontScale > 1.3f

    /** A size in sp that stops growing where the photo would be pushed out. */
    private fun fitted(sp: Int) = if (tight) (sp * 1.3f / resources.configuration.fontScale).toInt() else sp

    private fun moving() = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f

    private fun page(fill: Int): LinearLayout {
        window.statusBarColor = fill
        window.navigationBarColor = fill
        return column().apply {
            setBackgroundColor(fill)
        }.padded(dp(16), dp(if (small) 10 else 16), dp(16))
    }

    private fun photo(medicine: Medicine) = ImageView(this).apply {
        setImageBitmap(bitmap(store.photo(medicine.id)))
        // Never cropped: a cropped pill cannot be recognised.
        scaleType = ImageView.ScaleType.FIT_CENTER
        background = box(Look.PAPER, dp(14).toFloat())
        setPadding(dp(6), dp(6), dp(6), dp(6))
        contentDescription = medicine.words
        id = ID_PHOTO
    }

    private fun words(medicine: Medicine): String {
        val meal = if (medicine.meal == dawa.core.Meal.ANY) "" else ", " + w.meal(medicine.meal).let { if (w.hi) it else it.lowercase() }
        return medicine.words + meal
    }

    private fun howMany(medicine: Medicine, ink: Int): View = row(
        Pills(this, medicine.quartersPerDose),
        text(w.count(medicine.quartersPerDose), fitted(28), ink, bold = true).lay(params(ViewGroup.LayoutParams.WRAP_CONTENT, left = dp(12))),
    ).apply { gravity = Gravity.CENTER }

    private fun ringing(dose: DoseId, medicine: Medicine) {
        // From here the plain green button is on the screen, until it is answered or grows late.
        asking = !trial
        handler.removeCallbacks(lookAgain)
        if (asking) handler.postDelayed(lookAgain, LOOK_MS)
        val fill = Look.sky(dose.slot)
        val ink = Look.on(dose.slot)
        val page = page(fill)
        val family = store.family()
        val face = if (small) 52 else 72
        page.addView(
            row(
                FaceView(this, bitmap(store.face, 400)).lay(params(dp(face), dp(face))),
                column(
                    text(family.name.ifBlank { w.appName }, fitted(28), ink, bold = true),
                    VoiceBars(this, ink, moving()).lay(params(dp(108), dp(24), top = dp(4))),
                ).lay(params(0, weight = 1f, left = dp(14))),
                SkyView(this, dose.slot).lay(params(dp(56), dp(48))),
            ),
        )
        page.addView(
            photo(medicine).apply {
                setOnClickListener { if (chosen == null) RingService.start(this@RingActivity, trial, medicine.id, again = true) }
            }.lay(params(height = 0, weight = 1f, top = dp(10))),
        )
        val said = text("“${words(medicine)}”", fitted(if (small) 26 else 34), ink, bold = true, centre = true)
        // Long words or very large type scroll; the photo and the green button stay.
        page.addView(Capped(this, (resources.displayMetrics.heightPixels * if (tight) 0.13f else 0.2f).toInt()).apply { addView(said) }.lay(params(top = dp(8))))
        page.addView(howMany(medicine, ink).lay(params(top = dp(if (small) 4 else 8))))
        page.addView(
            button(w.later, fitted(if (small) 22 else 24), 0, ink, height = if (small) 56 else 64) { later(dose) }.apply { id = ID_LATER }.lay(params(top = dp(if (small) 8 else 14))),
        )
        page.addView(
            button(w.taken, fitted(44), Look.TAKEN, Look.PAPER, border = Look.PAPER, height = if (small) 104 else 128) { taken(dose) }
                .apply { id = ID_TAKEN }.lay(params(top = dp(if (small) 16 else 24))),
        )
        setContentView(page)
        if (dose.slot == Slot.NIGHT && chosen == null) brighten()
    }

    /** At night the screen comes up dim and grows brighter with the sound, so that it does not startle. */
    private fun brighten() {
        handler.removeCallbacks(ramp)
        level = DIM
        ramp.run()
    }

    private var level = DIM
    private val ramp = object : Runnable {
        override fun run() {
            light(level)
            if (level >= BRIGHT) return
            level = minOf(BRIGHT, level + (BRIGHT - DIM) / RAMP_STEPS)
            handler.postDelayed(this, RAMP_MS / RAMP_STEPS)
        }
    }

    /** -1 gives the screen back to the phone's own setting. */
    private fun light(level: Float) {
        window.attributes = window.attributes.apply { screenBrightness = level }
    }

    private fun settleLight() {
        handler.removeCallbacks(ramp)
        light(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE)
    }

    /** More than halfway to the next dose. The app gives no opinion: ask someone. */
    private fun late(dose: DoseId, medicine: Medicine) {
        asking = false
        settleLight()
        RingService.stop(this)
        val family = store.family()
        val ink = Look.on(dose.slot)
        val page = page(Look.sky(dose.slot))
        page.addView(Capped(this, (resources.displayMetrics.heightPixels * if (tight) 0.24f else 0.34f).toInt()).apply { addView(text(w.lateTitle(family.name), fitted(if (small) 26 else 32), ink, bold = true, centre = true)) })
        page.addView(photo(medicine).lay(params(height = 0, weight = 1f, top = dp(12))))
        page.addView(Capped(this, (resources.displayMetrics.heightPixels * if (tight) 0.09f else 0.16f).toInt()).apply { addView(text(words(medicine), fitted(26), ink, bold = true, centre = true)) }.lay(params(top = dp(8))))
        page.addView(button(w.call(family.name), fitted(28), Look.PAPER, Look.WORDS, border = Look.WORDS, height = if (small) 72 else 96) { dial(family.phone) }.lay(params(top = dp(14))))
        page.addView(button(w.taken, fitted(26), Look.TAKEN, Look.PAPER, border = Look.PAPER, height = 64) { taken(dose) }.apply { id = ID_TAKEN }.lay(params(top = dp(24))))
        setContentView(page)
    }

    private fun dial(phone: String) {
        runCatching { startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** A hand reaching for the phone lands on it: the first moment is not a press. */
    private fun tooSoon() = SystemClock.elapsedRealtime() - shownAt < GUARD_MS

    private fun taken(dose: DoseId) {
        if (tooSoon() || current != dose) return
        current = null
        asking = false
        RingService.stop(this)
        val medicine = store.plan().medicine(dose.medicine) ?: return finish()
        if (trial) {
            store.save(store.family().copy(trialDone = true))
            // Kept for the family: what this one ring showed to work.
            val locked = getSystemService(android.app.KeyguardManager::class.java).isKeyguardLocked
            store.update {
                put("trialArmed", false)
                put("trialAt", Clock.now().toEpochMilli())
                put("trialLocked", locked)
                put("trialVoice", store.voice(medicine.id).exists())
            }
        } else {
            store.add(Event.Taken(dose, Clock.now(), medicine.quartersPerDose))
            Alarms.wake(this)
        }
        tap()
        done(dose, medicine)
    }

    private fun later(dose: DoseId) {
        if (tooSoon() || current != dose) return
        current = null
        asking = false
        RingService.stop(this)
        val now = Clock.now()
        val again = if (trial) {
            Alarms.trial(this)
            now.plusSeconds(120)
        } else {
            store.add(Event.Later(dose, now))
            Alarms.wake(this)
            schedule(store).ladder(dose, now).firstOrNull { it.isAfter(now) }
        }
        val ink = Look.on(dose.slot)
        val page = page(Look.sky(dose.slot))
        page.gravity = Gravity.CENTER
        if (again == null) {
            page.addView(text(w.remainingLabel, 40, ink, bold = true, centre = true))
        } else {
            val t = again.local()
            page.addView(ClockFace(this, t.hour, t.minute, ink).lay(params(dp(220), dp(220))))
            page.addView(text(w.ringingAgain(t), 36, ink, bold = true, centre = true).lay(params(top = dp(24))))
        }
        settleLight()
        setContentView(page)
        handler.postDelayed({ advance(dose) }, LATER_MS)
    }

    /** On to the next medicine of this ring, or away. */
    private fun advance(after: DoseId) {
        val more = !trial && chosen == null && schedule(store).ringing(Clock.now()).any { it != after }
        if (more) {
            current = after
            next()
        } else finish()
    }

    /** The photo is gone and an empty paper is left. */
    private fun done(dose: DoseId, medicine: Medicine) {
        settleLight()
        val ink = Look.on(dose.slot)
        val page = page(Look.sky(dose.slot))
        val undo = button(w.mistake, 24, 0, ink, height = 56) { askUndo(dose, medicine) }.apply { id = ID_UNDO }
        // Away from where the thumb was.
        page.addView(undo.lay(params(ViewGroup.LayoutParams.WRAP_CONTENT)).also { if (trial) it.visibility = View.INVISIBLE })
        val paper = EmptyPaper(this, Look.TAKEN)
        // The paper is empty; the medicine's own picture stays small in its corner, to say which one it was.
        val sheet = FrameLayout(this).apply {
            addView(paper, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(
                photo(medicine).apply { id = ID_WHICH },
                FrameLayout.LayoutParams(dp(if (small) 88 else 120), dp(if (small) 66 else 90), Gravity.BOTTOM or Gravity.END),
            )
        }
        val which = FrameLayout(this).apply {
            addView(sheet, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        }
        val middle = column(
            which.lay(params(height = 0, weight = 1f)),
            text(w.slotTaken(dose.slot), 36, ink, bold = true, centre = true).lay(params(top = dp(16))),
            text(w.takenAt(Clock.now().local()), 28, ink, centre = true).lay(params(top = dp(8))),
        ).apply { gravity = Gravity.CENTER }
        left(store.plan(), store.journal(), medicine, Clock.now(), Clock.zone())?.takeIf { it.buyNow }?.let {
            middle.addView(runningOut(medicine, it.daysLeft!!, ink).lay(params(top = dp(16))))
        }
        page.addView(middle.lay(params(height = 0, weight = 1f)))
        setContentView(page)
        if (moving()) ValueAnimator.ofFloat(0f, 1f).apply { duration = 500; addUpdateListener { paper.opened = it.animatedValue as Float } }.start()
        val more = !trial && chosen == null && schedule(store).ringing(Clock.now()).isNotEmpty()
        handler.postDelayed({ advance(dose) }, if (more) NEXT_MS else UNDO_MS)
    }

    private fun runningOut(medicine: Medicine, days: Long, ink: Int) = row(
        ImageView(this).apply {
            setImageBitmap(bitmap(store.photo(medicine.id), 300))
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = medicine.words
        }.lay(params(dp(72), dp(72))),
        text(w.daysLeft(days), 26, ink, bold = true).lay(params(ViewGroup.LayoutParams.WRAP_CONTENT, left = dp(12))),
    ).apply { gravity = Gravity.CENTER }

    private fun askUndo(dose: DoseId, medicine: Medicine) {
        handler.removeCallbacksAndMessages(null)
        val ink = Look.on(dose.slot)
        val page = page(Look.sky(dose.slot))
        page.gravity = Gravity.CENTER
        page.addView(photo(medicine).lay(params(height = 0, weight = 1f)))
        page.addView(text(w.mistakeAsk, 32, ink, bold = true, centre = true).lay(params(top = dp(16))))
        page.addView(button(w.noKeep, 28, Look.TAKEN, Look.PAPER, border = Look.PAPER, height = 96) { done(dose, medicine) }.apply { id = ID_KEEP }.lay(params(top = dp(20))))
        page.addView(
            button(w.yesMistake, 26, 0, ink, height = 64) {
                store.add(Event.Undone(dose, Clock.now()))
                Alarms.wake(this)
                current = dose
                ringing(dose, medicine)
                shownAt = SystemClock.elapsedRealtime()
            }.apply { id = ID_YES }.lay(params(top = dp(24))),
        )
        setContentView(page)
        handler.postDelayed({ done(dose, medicine) }, 30_000)
    }

    /** One soft tap of the spoon laid down. */
    private fun tap() {
        window.decorView.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM.takeIf { Build.VERSION.SDK_INT >= 30 } ?: android.view.HapticFeedbackConstants.VIRTUAL_KEY)
        runCatching { Tap.play() }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    companion object {
        const val GUARD_MS = 700L
        const val LOOK_MS = 30_000L
        const val UNDO_MS = 10_000L
        const val NEXT_MS = 4_000L
        const val LATER_MS = 6_000L
        const val EXTRA_MEDICINE = "open_medicine"
        const val EXTRA_DATE = "open_date"
        const val EXTRA_SLOT = "open_slot"
        const val ID_TAKEN = 1001
        const val ID_LATER = 1002
        const val ID_UNDO = 1003
        const val ID_PHOTO = 1004
        const val ID_KEEP = 1005
        const val ID_YES = 1006
        const val ID_WHICH = 1007
        const val DIM = 0.08f
        const val BRIGHT = 0.7f
        const val RAMP_MS = 20_000L
        const val RAMP_STEPS = 40
    }
}

/** Words up to a height: the letters get smaller to fit it, down to a readable size, and scroll after that. */
class Capped(context: android.content.Context, private val max: Int) : android.widget.ScrollView(context) {
    override fun onMeasure(w: Int, h: Int) {
        val words = getChildAt(0) as? TextView
        if (words != null) {
            val smallest = 24 * resources.displayMetrics.density
            val width = MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(w), MeasureSpec.EXACTLY)
            val free = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
            words.measure(width, free)
            while (words.measuredHeight > max && words.textSize > smallest) {
                words.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, words.textSize * 0.92f)
                words.measure(width, free)
            }
        }
        super.onMeasure(w, MeasureSpec.makeMeasureSpec(max, MeasureSpec.AT_MOST))
    }
}
