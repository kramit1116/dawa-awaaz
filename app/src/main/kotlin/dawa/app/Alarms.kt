package dawa.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import dawa.core.Event
import dawa.core.Ring
import dawa.core.missed
import dawa.core.momentOf
import java.time.Instant
import java.time.LocalTime

/**
 * The one door through which everything passes: an alarm, a restart, the app being opened, the quiet
 * check at four in the morning. It rings what is due, then plans the next rings again.
 */
object Alarms {
    const val RINGS = 8
    private const val CHECK = 100
    private const val TRIAL = 101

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

        val due = schedule(store).dueNow(now)
        due.forEach { store.add(Event.Rang(it, now)) }
        if (due.isNotEmpty()) {
            store.update {
                put("lastRingAt", now.toEpochMilli())
                put("lastRingLate", if (alarmAt == null) 0 else maxOf(0, (now.toEpochMilli() - alarmAt.toEpochMilli()) / 1000))
            }
        }

        val journal = store.journal()
        val lost = missed(store.planned(), journal, now)
        if (lost.isNotEmpty()) store.update { put("missedAt", lost.first().at.toEpochMilli()) }
        // A ring that came on time clears an old complaint.
        else if (due.isNotEmpty() && alarmAt != null) store.update { remove("missedAt") }

        replan(context, store, now)
        val check = momentOf(now.atZone(zone).toLocalDate().plusDays(1), LocalTime.of(4, 0), zone)
        manager(context).let { am ->
            if (allowed(context)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, check.toEpochMilli(), intent(context, CHECK, ACTION_CHECK, null))
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, check.toEpochMilli(), intent(context, CHECK, ACTION_CHECK, null))
        }
        store.update { put("alive", now.toEpochMilli()) }

        if (due.isNotEmpty()) RingService.start(context)
    }

    /** Each ring is set on its own, so one lost alarm loses only itself. */
    private fun replan(context: Context, store: Store, now: Instant) {
        val am = manager(context)
        val rings: List<Ring> = schedule(store).nextRings(now, RINGS)
        for (code in 0 until RINGS) am.cancel(intent(context, code, ACTION_RING, null))
        rings.forEachIndexed { code, ring -> set(context, code, ACTION_RING, ring.at) }
        store.savePlanned(rings)
    }

    /** The family's trial: a real ring two minutes from now. */
    fun trial(context: Context) {
        set(context, TRIAL, ACTION_TRIAL, Clock.now().plusSeconds(120))
        Store(context).update { put("trialArmed", true) }
    }

    /** After a restart: write down that the phone could not have rung, then carry on. */
    fun booted(context: Context) {
        val store = Store(context)
        val now = Clock.now()
        val boot = now.minusMillis(SystemClock.elapsedRealtime())
        val status = store.status
        if (status.has("alive")) {
            val alive = Instant.ofEpochMilli(status.getLong("alive"))
            val off = if (status.has("shutdown")) Instant.ofEpochMilli(status.getLong("shutdown")).coerceAtLeast(alive) else alive
            if (off.isBefore(boot)) store.add(Event.Off(off, boot))
        }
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
            Intent.ACTION_SHUTDOWN, "android.intent.action.QUICKBOOT_POWEROFF" -> Store(context).update { put("shutdown", Clock.now().toEpochMilli()) }
            Intent.ACTION_LOCKED_BOOT_COMPLETED -> Alarms.booted(context)
            Intent.ACTION_BOOT_COMPLETED -> {
                // Unlocking brings a second message about the same restart.
                val boot = Clock.now().toEpochMilli() - SystemClock.elapsedRealtime()
                if (kotlin.math.abs(Store(context).status.optLong("bootedAt") - boot) > 60_000) Alarms.booted(context) else Alarms.wake(context)
            }
            // Somebody moved the clock: rings planned by the old clock are not "missed".
            Intent.ACTION_TIME_CHANGED -> {
                Store(context).savePlanned(emptyList())
                Alarms.wake(context)
            }
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
            -> Alarms.wake(context)
        }
    }
}
