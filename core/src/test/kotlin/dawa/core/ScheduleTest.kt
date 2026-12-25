package dawa.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId

private val india: ZoneId = ZoneId.of("Asia/Kolkata")
private fun at(text: String, zone: ZoneId = india): Instant = LocalDateTime.parse(text).atZone(zone).toInstant()
private fun med(id: String = "white", vararg slots: Slot = arrayOf(Slot.EVENING), stock: Stock? = null, days: Days = Days.Every) =
    Medicine(id, "the white one", 4, slots.toSet(), since = at("2026-01-01T00:00"), stock = stock, days = days)

class ScheduleTest {
    private val day = LocalDate.parse("2026-03-05")
    private val dose = DoseId("white", day, Slot.EVENING)

    @Test fun ringsAtItsTimeThenFiveFifteenAndThirtyMinutesOn() {
        val s = Schedule(Plan(listOf(med())), Journal(), india)
        assertEquals(listOf("18:00", "18:05", "18:15", "18:30").map { at("2026-03-05T$it") }, s.nextRings(at("2026-03-05T12:00"), 4).map { it.at })
    }

    @Test fun laterRingsAQuarterHourAfterThePress() {
        val journal = Journal(listOf(Event.Later(dose, at("2026-03-05T18:00:20"))))
        assertEquals(at("2026-03-05T18:15:20"), Schedule(Plan(listOf(med())), journal, india).nextRings(at("2026-03-05T18:01")).first().at)
    }

    @Test fun takenNeverRingsAgainAndUndoBringsItBack() {
        val journal = Journal(listOf(Event.Taken(dose, at("2026-03-05T18:00:05"), 4)))
        val s = Schedule(Plan(listOf(med())), journal, india)
        assertTrue(s.nextRings(at("2026-03-05T17:00")).none { dose in it.doses })
        assertEquals(State.TAKEN, s.state(dose, at("2026-03-05T22:00")))
        journal.add(Event.Undone(dose, at("2026-03-05T18:00:09")))
        assertEquals(at("2026-03-05T18:15:09"), s.nextRings(at("2026-03-05T18:01")).first().at)
    }

    @Test fun lateIsHalfwayToTheNextDose() {
        val s = Schedule(Plan(listOf(med(slots = arrayOf(Slot.MORNING, Slot.EVENING)))), Journal(), india)
        val morning = DoseId("white", day, Slot.MORNING)
        assertEquals(State.PENDING, s.state(morning, at("2026-03-05T12:59")))
        assertEquals(State.LATE, s.state(morning, at("2026-03-05T13:00")))
    }

    @Test fun afterAPowerCutOnlyTheLastHourRings() {
        val s = Schedule(Plan(listOf(med(slots = arrayOf(Slot.MORNING, Slot.NOON)))), Journal(listOf(Event.Off(at("2026-03-05T07:00"), at("2026-03-05T13:40")))), india)
        assertEquals(listOf(DoseId("white", day, Slot.NOON)), s.dueNow(at("2026-03-05T13:40")))
        assertEquals(State.PHONE_OFF, s.state(DoseId("white", day, Slot.MORNING), at("2026-03-05T09:00")))
    }

    @Test fun aSkippedHourRingsAtTheNextRealMinuteAndARepeatedOneOnce() {
        val london = ZoneId.of("Europe/London")
        assertEquals(Instant.parse("2026-03-29T01:00:00Z"), momentOf(LocalDate.parse("2026-03-29"), LocalTime.of(1, 30), london))
        assertEquals(Instant.parse("2026-10-25T00:30:00Z"), momentOf(LocalDate.parse("2026-10-25"), LocalTime.of(1, 30), london))
    }

    @Test fun anotherZoneMovesDosesAndKeepsAnswers() {
        val journal = Journal(listOf(Event.Taken(dose, at("2026-03-05T18:00"), 4)))
        val dubai = Schedule(Plan(listOf(med())), journal, ZoneId.of("Asia/Dubai"))
        assertEquals(State.TAKEN, dubai.state(dose, at("2026-03-05T19:00")))
        assertEquals(at("2026-03-06T18:00", ZoneId.of("Asia/Dubai")), dubai.nextRings(at("2026-03-05T19:00")).first().at)
    }

    @Test fun nothingBeforeTheFamilyAddedItWasEverDue() {
        val m = med(slots = arrayOf(Slot.MORNING, Slot.EVENING)).copy(since = at("2026-03-05T15:00"))
        assertEquals(listOf(dose), Schedule(Plan(listOf(m)), Journal(), india).day(day).map { it.dose })
    }

    @Test fun stockCountsTonightWhenNightIsAfterMidnight() {
        val m = med(stock = Stock(2 * 4, at("2026-03-05T10:00")))
            .copy(slots = setOf(Slot.NIGHT))
        val now = at("2026-03-05T10:00")
        for (night in listOf("23:30", "00:30")) {
            val plan = Plan(listOf(m), Plan.DEFAULT_TIMES + (Slot.NIGHT to LocalTime.parse(night)))
            assertEquals(night, 2L, left(plan, Journal(), m, now, india)!!.daysLeft)
        }
        // Ten past midnight: the dose of the evening just gone is still to come, and takes one.
        val plan = Plan(listOf(m), Plan.DEFAULT_TIMES + (Slot.NIGHT to LocalTime.parse("00:30")))
        assertEquals(1L, left(plan, Journal(), m, at("2026-03-06T00:10"), india)!!.daysLeft)
    }

    @Test fun stockWalksThePlanForward() {
        val m = med(stock = Stock(3 * 4, at("2026-03-05T12:00")))
        val now = at("2026-03-05T12:00")
        val l = left(Plan(listOf(m)), Journal(), m, now, india)!!
        assertEquals(LocalDate.parse("2026-03-08"), l.runsOut)
        assertTrue(l.buyNow)
    }

    @Test fun theWatchmanNoticesARingThatNeverCame() {
        val planned = listOf(Ring(at("2026-03-05T18:00"), listOf(dose)))
        assertEquals(planned, missed(planned, Journal(), at("2026-03-05T20:00")))
        assertTrue(missed(planned, Journal(listOf(Event.Rang(dose, at("2026-03-05T18:00:02")))), at("2026-03-05T20:00")).isEmpty())
        assertTrue(missed(planned, Journal(listOf(Event.Off(at("2026-03-05T17:00"), at("2026-03-05T19:00"), sure = true))), at("2026-03-05T20:00")).isEmpty())
        // Nobody knows why no code ran: the ring was still missed.
        assertEquals(planned, missed(planned, Journal(listOf(Event.Off(at("2026-03-05T17:00"), at("2026-03-05T19:00")))), at("2026-03-05T20:00")))
    }

    @Test fun aNightAfterMidnightBelongsToTheEveningBefore() {
        val plan = Plan(listOf(med(slots = arrayOf(Slot.MORNING, Slot.NIGHT))), Plan.DEFAULT_TIMES + (Slot.NIGHT to LocalTime.of(0, 0)))
        val s = Schedule(plan, Journal(), india)
        val tonight = DoseId("white", day, Slot.NIGHT)
        assertEquals(at("2026-03-06T00:00"), s.scheduledAt(tonight))
        assertEquals(State.NOT_DUE, s.state(tonight, at("2026-03-05T22:00")))
        assertEquals(listOf(Slot.MORNING, Slot.NIGHT), s.day(day).map { it.dose.slot })
        assertEquals(listOf(tonight), s.dueNow(at("2026-03-06T00:00")))
        assertEquals(at("2026-03-06T04:00"), s.lateAt(tonight))
    }

    @Test fun theFourTimesMustFollowOneAnother() {
        assertEquals(null, Plan.outOfOrder(Plan.DEFAULT_TIMES))
        assertEquals(null, Plan.outOfOrder(Plan.DEFAULT_TIMES + (Slot.NIGHT to LocalTime.of(0, 30))))
        assertEquals(Slot.NIGHT, Plan.outOfOrder(Plan.DEFAULT_TIMES + (Slot.NIGHT to LocalTime.of(17, 0))))
        assertEquals(Slot.EVENING, Plan.outOfOrder(Plan.DEFAULT_TIMES + (Slot.EVENING to LocalTime.of(12, 0))))
        // Three in the morning is still last night, so a "morning" there would come after everything.
        assertEquals(Slot.NOON, Plan.outOfOrder(Plan.DEFAULT_TIMES + (Slot.MORNING to LocalTime.of(3, 0))))
    }

    @Test fun lateIsAskedEvenOfADoseThePhoneWasOffFor() {
        val s = Schedule(Plan(listOf(med(slots = arrayOf(Slot.MORNING, Slot.NIGHT)))), Journal(listOf(Event.Off(at("2026-03-05T06:00"), at("2026-03-05T20:00")))), india)
        val morning = DoseId("white", day, Slot.MORNING)
        assertEquals(State.PHONE_OFF, s.state(morning, at("2026-03-05T20:00")))
        assertTrue(s.isLate(morning, at("2026-03-05T20:00")))
    }

    @Test fun theMonthPageHasAShapeForEachDayIncludingTheTwentyNinthOfFebruary() {
        val m = med(days = Days.Alternate(LocalDate.parse("2028-02-01"))).copy(since = at("2028-01-01T00:00"))
        val journal = Journal(listOf(Event.Taken(DoseId("white", LocalDate.parse("2028-02-29"), Slot.EVENING), at("2028-02-29T18:01"), 4)))
        val row = month(Plan(listOf(m)), journal, YearMonth.of(2028, 2), at("2028-03-02T00:00"), india).single()
        assertEquals(29, row.marks.size)
        assertEquals(listOf(Mark.NO_ANSWER, Mark.NOT_DUE), row.marks.take(2))
        assertEquals(Mark.TAKEN, row.marks.last())
    }
}
