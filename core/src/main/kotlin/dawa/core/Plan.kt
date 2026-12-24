package dawa.core

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** The four times of day. A dose belongs to one of them, whatever the clock says it is. */
enum class Slot { MORNING, NOON, EVENING, NIGHT }

enum class Meal { ANY, BEFORE, WITH, AFTER }

sealed interface Days {
    fun includes(date: LocalDate): Boolean

    data object Every : Days {
        override fun includes(date: LocalDate) = true
    }

    data class Weekdays(val days: Set<DayOfWeek>) : Days {
        override fun includes(date: LocalDate) = date.dayOfWeek in days
    }

    /** Every second day, counted from `first`. */
    data class Alternate(val first: LocalDate) : Days {
        override fun includes(date: LocalDate) = Math.floorMod(ChronoUnit.DAYS.between(first, date), 2L) == 0L
    }
}

/** Pills are counted in quarters, as whole numbers, so that halves never drift. */
data class Stock(val quarters: Int, val countedAt: Instant)

data class Medicine(
    val id: String,
    /** The family's own words for it. */
    val words: String,
    val quartersPerDose: Int,
    val slots: Set<Slot>,
    val meal: Meal = Meal.ANY,
    val days: Days = Days.Every,
    /** When the family added it: nothing before this moment was ever due. */
    val since: Instant,
    val until: LocalDate? = null,
    /** Null means nobody knows how many are left, and nothing is said about it. */
    val stock: Stock? = null,
    val warnDays: Int = 5,
) {
    fun onDay(date: LocalDate) = days.includes(date) && (until == null || !date.isAfter(until))
}

data class Plan(
    val medicines: List<Medicine>,
    val times: Map<Slot, LocalTime> = DEFAULT_TIMES,
) {
    fun medicine(id: String) = medicines.firstOrNull { it.id == id }
    fun time(slot: Slot): LocalTime = times[slot] ?: DEFAULT_TIMES.getValue(slot)

    /** When a dose of this date and time of day happens. A night after midnight belongs to the evening before. */
    fun moment(date: LocalDate, slot: Slot, zone: ZoneId): Instant {
        val time = time(slot)
        return momentOf(if (slot == Slot.NIGHT && time.isBefore(DAY_TURNS)) date.plusDays(1) else date, time, zone)
    }

    companion object {
        /** A day, as people mean it, ends at four in the morning. */
        val DAY_TURNS: LocalTime = LocalTime.of(4, 0)

        /**
         * The first time of day that is out of order, or null. Morning, afternoon, evening and night
         * must follow one another within one day that runs from four to four.
         */
        fun outOfOrder(times: Map<Slot, LocalTime>): Slot? {
            var last = -1
            for (slot in Slot.entries) {
                val time = times[slot] ?: DEFAULT_TIMES.getValue(slot)
                val minutes = Math.floorMod(time.toSecondOfDay() / 60 - DAY_TURNS.toSecondOfDay() / 60, 24 * 60)
                if (minutes <= last) return slot
                last = minutes
            }
            return null
        }

        val DEFAULT_TIMES = mapOf(
            Slot.MORNING to LocalTime.of(8, 0),
            Slot.NOON to LocalTime.of(13, 0),
            Slot.EVENING to LocalTime.of(18, 0),
            Slot.NIGHT to LocalTime.of(21, 0),
        )
    }
}

/** A dose is known by medicine, local date and time of day, never by a moment in time. */
data class DoseId(val medicine: String, val date: LocalDate, val slot: Slot)

/** The moment a clock time happens. A time skipped by summer time happens at the next real minute. */
fun momentOf(date: LocalDate, time: LocalTime, zone: ZoneId): Instant {
    val local = date.atTime(time)
    val gap = zone.rules.getTransition(local)
    return if (gap != null && gap.isGap) gap.instant else local.atZone(zone).toInstant()
}
