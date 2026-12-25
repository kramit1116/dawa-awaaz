package dawa.core

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class Due(val dose: DoseId, val at: Instant)

/** One alarm: a moment, and the medicines to show one after another. */
data class Ring(val at: Instant, val doses: List<DoseId>)

enum class State {
    /** Its time has not come. */
    NOT_DUE,

    /** Its time has come and it is not answered yet: "अभी लेनी है". */
    PENDING,

    /** More than halfway to the next dose: ask someone before taking it. */
    LATE,
    TAKEN,
    PHONE_OFF,
}

class Schedule(private val plan: Plan, private val journal: Journal, private val zone: ZoneId) {
    /** The doses of one day, in the order of the day. */
    fun day(date: LocalDate): List<Due> =
        Slot.entries.flatMap { slot ->
            plan.medicines.filter { slot in it.slots && it.onDay(date) }.mapNotNull { m ->
                val at = plan.moment(date, slot, zone)
                if (at.isBefore(m.since)) null else Due(DoseId(m.id, date, slot), at)
            }
        }.sortedBy { it.at }

    fun scheduledAt(dose: DoseId): Instant = plan.moment(dose.date, dose.slot, zone)

    /** Halfway from this dose to the next one of the same medicine. */
    fun lateAt(dose: DoseId): Instant {
        val at = scheduledAt(dose)
        val m = plan.medicine(dose.medicine) ?: return at.plus(LONGEST_WAIT)
        var date = dose.date
        repeat(16) {
            val next = m.slots.filter { m.onDay(date) }.map { plan.moment(date, it, zone) }.filter { it.isAfter(at) }.minOrNull()
            if (next != null) return at.plus(Duration.between(at, next).dividedBy(2)).coerceAtMost(at.plus(LONGEST_WAIT))
            date = date.plusDays(1)
        }
        return at.plus(LONGEST_WAIT)
    }

    /** Whether to ask someone first. A different question from why there was no ring. */
    fun isLate(dose: DoseId, now: Instant) = !now.isBefore(lateAt(dose))

    fun state(dose: DoseId, now: Instant): State {
        if (journal.taken(dose) != null) return State.TAKEN
        val at = scheduledAt(dose)
        if (now.isBefore(at)) return State.NOT_DUE
        if (journal.offAt(at) && journal.of(dose).none { it is Event.Rang }) return State.PHONE_OFF
        return if (isLate(dose, now)) State.LATE else State.PENDING
    }

    /**
     * The moments this dose should ring: at its time, then 5, 15 and 30 minutes on. "Later" (or an
     * undone "taken") starts the same ladder again, a quarter of an hour after the press. Nothing rings
     * once it is taken or late.
     *
     * A press stamped later than `now`, or earlier than the dose's own time, was made before somebody
     * moved the clock. It is not believed, or the clock could hold a ring off for days.
     */
    fun ladder(dose: DoseId, now: Instant): List<Instant> {
        if (journal.taken(dose) != null) return emptyList()
        val scheduled = scheduledAt(dose)
        val press = journal.of(dose).lastOrNull { (it is Event.Later || it is Event.Undone) && !it.at.isBefore(scheduled) && !it.at.isAfter(now.plus(SKEW)) }
        val from = maxOf(scheduled, press?.at?.plus(LATER) ?: Instant.MIN)
        val end = lateAt(dose)
        return STEPS.map { from.plus(it) }.filter { it.isBefore(end) }
    }

    private fun near(now: Instant): List<Due> {
        val today = now.atZone(zone).toLocalDate()
        return (-2L..8L).flatMap { day(today.plusDays(it)) }
    }

    /**
     * What should be ringing this very moment: a step of the ladder has come, it is less than an hour
     * old, and no ring has answered it. After the phone was off, older doses are not chased.
     */
    fun dueNow(now: Instant): List<DoseId> = near(now).filter { due ->
        val step = ladder(due.dose, now).lastOrNull { !it.isAfter(now) } ?: return@filter false
        Duration.between(step, now) < CHASE && journal.of(due.dose).none { it is Event.Rang && !it.at.isBefore(step) && !it.at.isAfter(now.plus(SKEW)) }
    }.map { it.dose }

    /**
     * The doses to put on the screen, one after another: they rang within the last hour, are not taken,
     * and nobody has said "later" since.
     */
    fun ringing(now: Instant): List<DoseId> = near(now).map { it.dose }.filter { dose ->
        if (journal.taken(dose) != null) return@filter false
        val rang = journal.of(dose).lastOrNull { it is Event.Rang && !it.at.isAfter(now.plus(SKEW)) } ?: return@filter false
        Duration.between(rang.at, now) < CHASE && journal.of(dose).none { (it is Event.Later || it is Event.Undone) && !it.at.isBefore(rang.at) && !it.at.isAfter(now.plus(SKEW)) }
    }

    /** The next alarms to set, soonest first. Each is set on its own, so one lost alarm loses only itself. */
    fun nextRings(now: Instant, count: Int = 8): List<Ring> {
        val at = sortedMapOf<Instant, MutableList<DoseId>>()
        for (due in near(now)) for (step in ladder(due.dose, now)) {
            if (step.isAfter(now)) at.getOrPut(step) { ArrayList() } += due.dose
        }
        return at.entries.take(count).map { Ring(it.key, it.value) }
    }

    companion object {
        val STEPS: List<Duration> = listOf(0L, 5L, 15L, 30L).map(Duration::ofMinutes)
        val LATER: Duration = Duration.ofMinutes(15)
        private val SKEW: Duration = Duration.ofMinutes(1)
        val CHASE: Duration = Duration.ofHours(1)

        /** For a medicine taken rarely, "late" must still come the same day or night. */
        val LONGEST_WAIT: Duration = Duration.ofHours(12)
    }
}
