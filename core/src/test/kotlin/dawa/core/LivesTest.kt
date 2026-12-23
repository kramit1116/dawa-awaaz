package dawa.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Random

/**
 * Made-up lives: random medicines, time zones, power cuts, clock changes and answers, with the phone
 * doing exactly what the app will do: ring what is due now, then set the next alarms.
 */
class LivesTest {
    private val zones = listOf("Asia/Kolkata", "Europe/London", "America/New_York", "Australia/Lord_Howe", "Asia/Kathmandu", "Pacific/Chatham", "America/Santiago").map(ZoneId::of)

    private class Count {
        var wakes = 0L
        var rings = 0L
        var checked = 0L
        var taken = 0L
        var powerCuts = 0L
        var clockChanges = 0L
        var stockDates = 0L
    }

    @Test fun tenThousandLives() {
        val count = Count()
        val started = System.nanoTime()
        for (seed in 1L..LIVES) live(seed, count)
        val seconds = (System.nanoTime() - started) / 1e9
        System.getProperty("results.dir")?.let {
            File(it).mkdirs()
            File(it, "core.json").writeText(
                """
                |{
                |  "what": "made-up lives run through the scheduling core (core/src/test/kotlin/dawa/core/LivesTest.kt), seeds 1 to $LIVES",
                |  "lives": $LIVES,
                |  "wakes": ${count.wakes},
                |  "rings": ${count.rings},
                |  "dosesCheckedForNotBeingLost": ${count.checked},
                |  "takenPresses": ${count.taken},
                |  "powerCuts": ${count.powerCuts},
                |  "clockAndZoneChanges": ${count.clockChanges},
                |  "stockDatesCompared": ${count.stockDates},
                |  "ringsAfterTaken": 0,
                |  "dosesLost": 0,
                |  "seconds": ${"%.1f".format(seconds)}
                |}
                |
                """.trimMargin(),
            )
        }
        assertTrue(count.rings > LIVES)
    }

    private fun randomPlan(r: Random, start: Instant, startDate: LocalDate): Plan {
        val times = Plan.DEFAULT_TIMES.mapValues { (_, t) -> t.plusMinutes((r.nextInt(9) - 4) * 30L) } +
            // Some families set the night dose just before or after midnight, or inside a summer-time gap.
            if (r.nextInt(5) == 0) mapOf(Slot.NIGHT to LocalTime.of(if (r.nextBoolean()) 23 else 0, r.nextInt(60))) else if (r.nextInt(8) == 0) mapOf(Slot.MORNING to LocalTime.of(1, 30)) else emptyMap()
        val meds = (0..r.nextInt(3)).map { i ->
            val days = when (r.nextInt(5)) {
                0 -> Days.Weekdays(DayOfWeek.entries.filter { r.nextInt(3) == 0 }.toSet() + DayOfWeek.entries[r.nextInt(7)])
                1 -> Days.Alternate(startDate.plusDays(r.nextInt(3).toLong()))
                else -> Days.Every
            }
            Medicine(
                id = "m$i", words = "m$i", quartersPerDose = listOf(2, 4, 8)[r.nextInt(3)],
                slots = Slot.entries.filter { r.nextInt(3) == 0 }.toSet() + Slot.entries[r.nextInt(4)],
                days = days, since = start, until = if (r.nextInt(6) == 0) startDate.plusDays(r.nextInt(6).toLong()) else null,
                stock = if (r.nextInt(3) == 0) null else Stock(r.nextInt(120), start), warnDays = listOf(3, 5, 7)[r.nextInt(3)],
            )
        }
        return Plan(meds, times)
    }

    private fun live(seed: Long, count: Count) {
        val r = Random(seed)
        var zone = zones[r.nextInt(zones.size)]
        // Starts spread over three years, many of them near month ends, 29 February and clock changes.
        val anchors = listOf("2028-02-27", "2027-12-30", "2027-03-27", "2027-10-30", "2027-03-13", "2027-11-06", "2027-04-03", "2027-09-04", "2027-06-29")
        val startDate = if (r.nextBoolean()) LocalDate.parse(anchors[r.nextInt(anchors.size)]) else LocalDate.of(2027, 1, 1).plusDays(r.nextInt(900).toLong())
        var now = momentOf(startDate, LocalTime.of(r.nextInt(24), r.nextInt(60)), zone)
        val plan = randomPlan(r, now, startDate)
        val journal = Journal()
        var alarms = emptyList<Ring>()

        fun schedule() = Schedule(plan, journal, zone)

        /** The app is running: ring what is due, take answers, set the next alarms. */
        fun wake() {
            count.wakes++
            val due = schedule().dueNow(now)
            assertTrue("seed $seed: a storm of ${due.size} rings", due.size <= plan.medicines.size * 4)
            for (dose in due) {
                assertTrue("seed $seed: $dose rang after it was taken", journal.taken(dose) == null)
                journal.add(Event.Rang(dose, now))
                count.rings++
                val answered = now.plusSeconds(1L + r.nextInt(40))
                when (r.nextInt(10)) {
                    in 0..4 -> {
                        journal.add(Event.Taken(dose, answered, plan.medicine(dose.medicine)!!.quartersPerDose))
                        count.taken++
                        if (r.nextInt(15) == 0) journal.add(Event.Undone(dose, answered.plusSeconds(5)))
                    }
                    5, 6 -> journal.add(Event.Later(dose, answered))
                }
            }
            alarms = schedule().nextRings(now)
            alarms.forEach { ring ->
                assertTrue("seed $seed: an alarm in the past", ring.at.isAfter(now))
                ring.doses.forEach { assertTrue("seed $seed: an alarm for a taken dose", journal.taken(it) == null) }
            }
        }

        wake()
        val end = now.plus(Duration.ofDays(2L + r.nextInt(5)))
        while (now < end) {
            // The next thing that happens: an alarm (or the quiet 4 a.m. check), or some trouble first.
            val check = momentOf(now.atZone(zone).toLocalDate().plusDays(1), LocalTime.of(4, 0), zone)
            val alarm = minOf(alarms.firstOrNull()?.at ?: check, check)
            val trouble = r.nextInt(12)
            val span = Duration.between(now, alarm).toMillis().coerceAtLeast(1)
            val before = now + Duration.ofMillis((r.nextDouble() * span).toLong())
            when (trouble) {
                0 -> { // the battery dies, and comes back minutes or days later
                    count.powerCuts++
                    val back = before.plusSeconds(60L + r.nextInt(if (r.nextInt(4) == 0) 260_000 else 20_000))
                    journal.add(Event.Off(before, back))
                    now = back
                    wake()
                }
                1 -> { // someone sets the clock, or the phone travels
                    count.clockChanges++
                    now = before
                    if (r.nextBoolean()) zone = zones[r.nextInt(zones.size)] else now = now.plusSeconds((r.nextInt(400_000) - 200_000).toLong())
                    wake()
                }
                2 -> { // the app is opened at some ordinary moment
                    check(seed, schedule(), journal, now, before, count)
                    now = before
                    wake()
                }
                else -> {
                    check(seed, schedule(), journal, now, alarm, count)
                    now = alarm
                    wake()
                }
            }
        }
        for (m in plan.medicines) compareStock(seed, plan, journal, m, now, zone, count)
    }

    /**
     * The phone was on and its clock steady from `from` to `to`, and no alarm lay in between. So every dose
     * whose time falls in that stretch must be ringing at `to`, unless it was already taken. None is lost.
     */
    private fun check(seed: Long, schedule: Schedule, journal: Journal, from: Instant, to: Instant, count: Count) {
        val zoneDays = (-1L..1L).map { LocalDate.ofInstant(to, ZoneId.of("UTC")).plusDays(it) }
        // A dose that had already rung before the clock was set back has been told; it is not owed again.
        val owed = zoneDays.flatMap(schedule::day).filter { due ->
            due.at > from && due.at <= to && journal.taken(due.dose) == null && journal.of(due.dose).none { it is Event.Rang && it.at >= due.at }
        }
        if (owed.isEmpty()) return
        val rung = schedule.dueNow(to)
        for (due in owed) {
            count.checked++
            assertEquals("seed $seed: ${due.dose} due at ${due.at} must not be skipped over", to, due.at)
            assertTrue("seed $seed: ${due.dose} is lost", due.dose in rung)
        }
    }

    /** The same answer as counting the pills out one dose at a time. */
    private fun compareStock(seed: Long, plan: Plan, journal: Journal, m: Medicine, now: Instant, zone: ZoneId, count: Count) {
        val got = left(plan, journal, m, now, zone)
        val stock = m.stock ?: return assertTrue(got == null)
        var pills = stock.quarters
        for (t in journal.allTaken()) if (t.dose.medicine == m.id) pills -= t.quarters
        pills = maxOf(0, pills)
        assertEquals("seed $seed: pills left", pills, got!!.quarters)
        val today = now.atZone(zone).toLocalDate()
        val doses = (0L..900L).map(today::plusDays).filter(m::onDay).flatMap { date -> m.slots.map { DoseId(m.id, date, it) to momentOf(date, plan.time(it), zone) } }
            .filter { (dose, at) -> journal.taken(dose) == null && !(dose.date == today && at < now - Duration.ofHours(1)) }
            .sortedBy { it.second }
        var expected: LocalDate? = null
        for ((i, d) in doses.withIndex()) if ((i + 1) * m.quartersPerDose > pills) {
            expected = d.first.date
            break
        }
        assertEquals("seed $seed: the day they run out", expected, got.runsOut)
        count.stockDates++
    }

    companion object {
        const val LIVES = 10_000L
    }
}
