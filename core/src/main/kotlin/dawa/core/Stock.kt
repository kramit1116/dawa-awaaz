package dawa.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

data class Left(
    val quarters: Int,
    /** The first day on which there is not enough for a dose, or null if it lasts beyond the course. */
    val runsOut: LocalDate?,
    val daysLeft: Long?,
    val buyNow: Boolean,
)

/** How many are left, and when they end, by walking the plan forward day by day. */
fun left(plan: Plan, journal: Journal, medicine: Medicine, now: Instant, zone: ZoneId): Left? {
    val stock = medicine.stock ?: return null
    val used = journal.allTaken().filter { it.dose.medicine == medicine.id && it.at.isAfter(stock.countedAt) }.sumOf { it.quarters }
    var rest = maxOf(0, stock.quarters - used)
    val quarters = rest
    val today = now.atZone(zone).toLocalDate()
    // Last evening's "night" may still be ahead, when night is after midnight.
    var date = today.minusDays(1)
    var runsOut: LocalDate? = null
    var walked = 0
    while (runsOut == null && walked < 3660 && (medicine.until == null || !date.isAfter(medicine.until))) {
        if (medicine.onDay(date)) for (slot in medicine.slots.sortedBy { plan.moment(date, it, zone) }) {
            val dose = DoseId(medicine.id, date, slot)
            // Doses that are already taken, or already past, need no pills any more.
            if (journal.taken(dose) != null) continue
            if (plan.moment(date, slot, zone).isBefore(now.minus(Schedule.CHASE))) continue
            if (rest < medicine.quartersPerDose) {
                runsOut = date
                break
            }
            rest -= medicine.quartersPerDose
        }
        date = date.plusDays(1)
        walked++
    }
    val days = runsOut?.let { ChronoUnit.DAYS.between(today, it).coerceAtLeast(0) }
    return Left(quarters, runsOut, days, days != null && days <= medicine.warnDays)
}
