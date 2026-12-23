package dawa.app

import android.content.Context
import dawa.core.Schedule
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/** The clock the whole app reads, so that tests can set it. */
object Clock {
    var now: () -> Instant = Instant::now
    var zone: () -> ZoneId = ZoneId::systemDefault
}

fun Instant.local(): LocalTime = atZone(Clock.zone()).toLocalTime()

fun schedule(store: Store) = Schedule(store.plan(), store.journal(), Clock.zone())

fun words(context: Context) = Words(Store(context).family().hindi)
