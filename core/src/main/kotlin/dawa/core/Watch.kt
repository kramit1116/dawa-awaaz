package dawa.core

import java.time.Duration
import java.time.Instant

/**
 * The watchman: rings that were planned and never came, although the phone was on and the dose was still
 * unanswered. `planned` is what was last handed to the system, so replanning replaces it. A stretch in
 * which no code ran excuses nothing, unless the phone is known to have been shutting down.
 */
fun missed(planned: List<Ring>, journal: Journal, now: Instant, patience: Duration = Duration.ofMinutes(10)): List<Ring> =
    planned.filter { ring ->
        ring.at.plus(patience).isBefore(now) && !journal.surelyOffAt(ring.at) && ring.doses.any { dose ->
            val events = journal.of(dose)
            val answeredBefore = events.any { e -> e is Event.Taken && !e.at.isAfter(ring.at.plus(patience)) } && journal.taken(dose) != null
            val laterBefore = events.any { e -> (e is Event.Later || e is Event.Undone) && e.at.isAfter(ring.at.minus(Schedule.LATER)) && !e.at.isAfter(ring.at) }
            !answeredBefore && !laterBefore && events.none { e -> e is Event.Rang && !e.at.isBefore(ring.at.minusSeconds(60)) }
        }
    }
