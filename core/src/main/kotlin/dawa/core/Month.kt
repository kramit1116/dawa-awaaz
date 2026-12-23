package dawa.core

import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

/** One square of the month page. Each has its own shape, never only its own colour. */
enum class Mark { TAKEN, NO_ANSWER, PHONE_OFF, NOT_DUE, AHEAD }

data class Row(val medicine: String, val slot: Slot, val marks: List<Mark>)

/** Medicines down, days across. */
fun month(plan: Plan, journal: Journal, month: YearMonth, now: Instant, zone: ZoneId): List<Row> {
    val schedule = Schedule(plan, journal, zone)
    val days = (1..month.lengthOfMonth()).map { month.atDay(it) }
    val due = days.map { d -> schedule.day(d).map { it.dose }.toSet() }
    return plan.medicines.flatMap { m ->
        m.slots.sorted().map { slot ->
            Row(m.id, slot, days.mapIndexed { i, date ->
                val dose = DoseId(m.id, date, slot)
                when {
                    // An answer counts even if the plan has changed since.
                    journal.taken(dose) != null -> Mark.TAKEN
                    dose !in due[i] && journal.of(dose).none { it is Event.Rang } -> Mark.NOT_DUE
                    else -> when (schedule.state(dose, now)) {
                        State.NOT_DUE -> Mark.AHEAD
                        State.PHONE_OFF -> Mark.PHONE_OFF
                        else -> Mark.NO_ANSWER
                    }
                }
            })
        }
    }
}
