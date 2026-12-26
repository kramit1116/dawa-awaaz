package dawa.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.os.SystemClock
import dawa.core.Event
import dawa.core.Ring
import dawa.core.missed
import dawa.core.momentOf
import java.time.Duration
import java.time.Instant
import java.time.LocalTime

/**
 * The one door through which everything passes: an alarm, a restart, the app being opened, the quiet
 * check at four in the morning. It rings what is due, then plans the next rings again.
 */
object Alarms {
    const val RINGS = 8

    /** Far more than are set as alarms, so that after days of silence the watchman still knows what did not come. */
    private const val REMEMBERED = 200
    private const val CHECK = 100
    private const val TRIAL = 101
    private const val SHUTTING_DOWN_MS = 5 * 60_000L

    const val ACTION_RING = "dawa.RING"
    const val ACTION_CHECK = "dawa.CHECK"
    const val ACTION_TRIAL = "dawa.TRIAL"
    const val EXTRA_AT = "at"

    private fun manager(context: Context) = context.getSystemService(AlarmManager::class.java)

    fun allowed(context: Context) = Build.VERSION.SDK_INT < 31 || manager(context).canScheduleExactAlarms()

    private fun intent(context: Context, code: Int, action: String, at: Instant?): PendingIntent {
        val i = Intent(context, AlarmReceiver::class.java).setAction(action).addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
        if (at != null) i.putExtra(EXTRA_AT, at.toEpochMilli())
        return PendingIntent.getBroadcast(context, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun show(context: Context): PendingIntent =
        PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)

    private fun set(context: Context, code: Int, action: String, at: Instant) {
        val am = manager(context)
        val op = intent(context, code, action, at)
        if (allowed(context)) {
            am.setAlarmClock(AlarmManager.AlarmClockInfo(at.toEpochMilli(), show(context)), op)
        } else {
            // Not on time, but better than silence. The app says loudly that the permission is missing.
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), op)
        }
    }

    /** `alarmAt` is the moment the alarm that woke us was set for, if one did. */
    fun wake(context: Context, alarmAt: Instant? = null) {
        val store = Store(context)
        val now = Clock.now()
        val zone = Clock.zone()

        Caller.restoreVolume(context)
        settleShutdownNote(context, store, now)
        // A clock moved forward jumps over rings that never had their time.
        val heardUntil = now.minus(clockJump(context, store, now))

        val due = schedule(store).dueNow(now)
        due.forEach { store.add(Event.Rang(it, now)) }
        if (due.isNotEmpty()) {
            store.remember(came = true, due, now)
            store.update {
                put("lastRingAt", now.toEpochMilli())
                put("lastRingLate", if (alarmAt == null) 0 else maxOf(0, (now.toEpochMilli() - alarmAt.toEpochMilli()) / 1000))
            }
        }

        val journal = store.journal()
        val lost = missed(store.planned(), journal, heardUntil)
        if (lost.isNotEmpty()) {
            lost.forEach { store.remember(came = false, it.doses, it.at) }
            store.update { put("missedAt", lost.last().at.toEpochMilli()) }
        }
        // A ring that came on time clears an old complaint.
        else if (due.isNotEmpty() && alarmAt != null) store.update { remove("missedAt") }

        replan(context, store, now)
        val check = momentOf(now.atZone(zone).toLocalDate().plusDays(1), LocalTime.of(4, 0), zone)
        manager(context).let { am ->
            if (allowed(context)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, check.toEpochMilli(), intent(context, CHECK, ACTION_CHECK, null))
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, check.toEpochMilli(), intent(context, CHECK, ACTION_CHECK, null))
        }
        store.update {
            put("alive", now.toEpochMilli())
            put("aliveUptime", SystemClock.elapsedRealtime())
            put("aliveBoot", bootCount(context))
        }

        if (due.isNotEmpty()) RingService.start(context)
    }

    private fun bootCount(context: Context) = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)

    /**
     * How far the clock has been moved forward since the last sign of life: what the wall clock says
     * has passed, less what really passed. Zero after a restart, where nothing can be compared.
     */
    private fun clockJump(context: Context, store: Store, now: Instant): Duration {
        val status = store.status
        if (!status.has("aliveUptime") || status.optInt("aliveBoot") != bootCount(context)) return Duration.ZERO
        val real = SystemClock.elapsedRealtime() - status.getLong("aliveUptime")
        val wall = now.toEpochMilli() - status.getLong("alive")
        return Duration.ofMillis(maxOf(0, wall - real))
    }

    /** Each ring is set on its own, so one lost alarm loses only itself. */
    private fun replan(context: Context, store: Store, now: Instant) {
        val am = manager(context)
        val rings: List<Ring> = schedule(store).nextRings(now, REMEMBERED)
        for (code in 0 until RINGS) am.cancel(intent(context, code, ACTION_RING, null))
        rings.take(RINGS).forEachIndexed { code, ring -> set(context, code, ACTION_RING, ring.at) }
        store.savePlanned(rings)
    }

    /** The family's trial: a real ring two minutes from now. */
    fun trial(context: Context) {
        set(context, TRIAL, ACTION_TRIAL, Clock.now().plusSeconds(120))
        Store(context).update { put("trialArmed", true) }
    }

    /** Heard only by a running app: the phone is going down, so what it misses from now it could not have rung. */
    fun shuttingDown(context: Context) = Store(context).update { put("shutdown", Clock.now().toEpochMilli()) }

    /** The stretch from the last sign of life to the restart. */
    private fun writeStretch(context: Context, store: Store, boot: Instant) {
        val status = store.status
        if (!status.has("alive")) return
        val alive = Instant.ofEpochMilli(status.getLong("alive"))
        // More than one restart since we last ran: the phone was up in between and said nothing, so
        // the note of one shutdown cannot answer for the whole stretch.
        val oneRestart = !status.has("aliveBoot") || bootCount(context) - status.optInt("aliveBoot") <= 1
        val down = if (oneRestart && status.has("shutdown")) Instant.ofEpochMilli(status.getLong("shutdown")).coerceAtLeast(alive) else null
        // Up to the shutdown, or to the restart if none was heard, nobody knows why nothing ran.
        val unknown = down ?: boot
        if (alive.isBefore(unknown)) store.add(Event.Off(alive, unknown))
        if (down != null && down.isBefore(boot)) store.add(Event.Off(down, boot, sure = true))
    }

    /**
     * A note of a shutdown is good for one restart. Some phones send no word after it: if we are
     * running and the phone has restarted since, close that stretch now. If it never did restart,
     * the note is dropped, so that it cannot excuse rings missed days later.
     */
    private fun settleShutdownNote(context: Context, store: Store, now: Instant) {
        val status = store.status
        if (!status.has("shutdown")) return
        if (status.has("aliveBoot") && status.optInt("aliveBoot") != bootCount(context)) {
            writeStretch(context, store, now.minusMillis(SystemClock.elapsedRealtime()))
        } else if (now.toEpochMilli() - status.getLong("shutdown") < SHUTTING_DOWN_MS) {
            return
        }
        store.update { remove("shutdown") }
    }

    /** After a restart: write down the stretch in which nothing ran, then carry on. */
    fun booted(context: Context) {
        val store = Store(context)
        val now = Clock.now()
        val boot = now.minusMillis(SystemClock.elapsedRealtime())
        writeStretch(context, store, boot)
        store.update {
            remove("shutdown")
            put("bootedAt", boot.toEpochMilli())
            // The trial must survive the restart it is testing.
            if (optBoolean("trialArmed")) put("trialAfterBoot", true)
        }
        if (store.status.optBoolean("trialArmed")) trial(context)
        wake(context)
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val at = intent.getLongExtra(Alarms.EXTRA_AT, 0).takeIf { it > 0 }?.let(Instant::ofEpochMilli)
        when (intent.action) {
            Alarms.ACTION_RING -> Alarms.wake(context, at)
            Alarms.ACTION_CHECK -> Alarms.wake(context)
            Alarms.ACTION_TRIAL -> RingService.start(context, trial = true)
        }
    }
}

/** Restart, update, a changed clock or time zone, a permission given back: plan everything again. */
class SystemReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_LOCKED_BOOT_COMPLETED -> Alarms.booted(context)
            Intent.ACTION_BOOT_COMPLETED -> {
                // Unlocking brings a second message about the same restart.
                val boot = Clock.now().toEpochMilli() - SystemClock.elapsedRealtime()
                if (kotlin.math.abs(Store(context).status.optLong("bootedAt") - boot) > 60_000) Alarms.booted(context) else Alarms.wake(context)
            }
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
            -> Alarms.wake(context)
        }
    }
}
