package dawa.core

import java.time.Instant

/** What happened. The journal is only ever added to. */
sealed interface Event {
    val at: Instant

    sealed interface OfDose : Event {
        val dose: DoseId
    }

    data class Rang(override val dose: DoseId, override val at: Instant) : OfDose

    /** `quarters` is kept here, so that editing the plan never changes what was answered before. */
    data class Taken(override val dose: DoseId, override val at: Instant, val quarters: Int) : OfDose
    data class Later(override val dose: DoseId, override val at: Instant) : OfDose

    /** "Pressed by mistake". */
    data class Undone(override val dose: DoseId, override val at: Instant) : OfDose

    /**
     * No code of ours ran between these two moments. `sure` means the phone said it was shutting down.
     * Without that nobody knows whether it was off or had stopped the app, and a ring that did not come
     * in such a stretch is still a missed ring.
     */
    data class Off(val from: Instant, override val at: Instant, val sure: Boolean = false) : Event
}

/** The journal, indexed by dose so that it stays quick after years. */
class Journal(events: List<Event> = emptyList()) {
    private val all = ArrayList<Event>()
    private val doses = HashMap<DoseId, MutableList<Event.OfDose>>()
    private val offs = ArrayList<Event.Off>()

    init {
        events.forEach(::add)
    }

    val events: List<Event> get() = all

    fun add(event: Event) {
        all += event
        when (event) {
            is Event.OfDose -> doses.getOrPut(event.dose) { ArrayList() } += event
            is Event.Off -> offs += event
        }
    }

    fun of(dose: DoseId): List<Event.OfDose> = doses[dose] ?: emptyList()

    /** The answer that stands: taken, unless it was undone afterwards. */
    fun taken(dose: DoseId): Event.Taken? {
        var taken: Event.Taken? = null
        for (e in of(dose)) when (e) {
            is Event.Taken -> if (taken == null) taken = e
            is Event.Undone -> taken = null
            else -> Unit
        }
        return taken
    }

    fun offAt(moment: Instant) = offs.any { !moment.isBefore(it.from) && moment.isBefore(it.at) }

    /** The phone itself said it was shutting down before this moment. */
    fun surelyOffAt(moment: Instant) = offs.any { it.sure && !moment.isBefore(it.from) && moment.isBefore(it.at) }

    /** Every dose that was answered "taken" and still stands. */
    fun allTaken(): List<Event.Taken> = doses.keys.mapNotNull(::taken)
}
