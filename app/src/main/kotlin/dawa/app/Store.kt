package dawa.app

import android.content.Context
import dawa.core.Days
import dawa.core.DoseId
import dawa.core.Event
import dawa.core.Journal
import dawa.core.Meal
import dawa.core.Medicine
import dawa.core.Plan
import dawa.core.Ring
import dawa.core.Slot
import dawa.core.Stock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/** Who set this phone up. */
data class Family(val name: String = "", val phone: String = "", val hindi: Boolean = true, val volume: Int = 85, val trialDone: Boolean = false, val called: String = "")

/**
 * Everything the app knows, as files in device-protected storage, so that it can ring after a restart,
 * before anyone has unlocked the phone. A file is written beside itself and renamed, and the last good
 * copy is kept: a battery that dies during writing must not lose the plan.
 */
class Store(val dir: File) {
    constructor(context: Context) : this(File(context.createDeviceProtectedStorageContext().filesDir, "dawa"))

    val media = File(dir, "media")
    private val planFile = File(dir, "plan.json")
    private val journalFile = File(dir, "journal.log")

    fun photo(medicine: String) = File(media, "$medicine.jpg")
    fun voice(medicine: String) = File(media, "$medicine.wav")

    /** Every recording that was put away or recorded over for this medicine, the latest first. */
    fun awayVoices(medicine: String): List<File> {
        val name = Regex(Regex.escape(medicine) + """\.away(\d+)\.wav""")
        return media.listFiles().orEmpty()
            .mapNotNull { f -> name.matchEntire(f.name)?.let { it.groupValues[1].toInt() to f } }
            .sortedByDescending { it.first }.map { it.second }
    }

    /**
     * Sets a recording aside under a new number. Nothing is written over: it may be all there is left
     * of somebody. A copy of one already aside takes its place as the latest.
     */
    fun putAway(medicine: String, recording: File) {
        if (!recording.exists()) return
        val kept = awayVoices(medicine)
        val next = 1 + (kept.firstOrNull()?.name?.removePrefix("$medicine.away")?.removeSuffix(".wav")?.toInt() ?: 0)
        val bytes = recording.readBytes()
        check(recording.renameTo(File(media, "$medicine.away$next.wav"))) { "could not keep the recording" }
        kept.filter { it.readBytes().contentEquals(bytes) }.forEach { it.delete() }
    }
    val face get() = File(media, "family.jpg")

    private fun write(file: File, text: String) {
        file.parentFile!!.mkdirs()
        val next = File(file.path + ".new")
        FileOutputStream(next).use {
            it.write(text.toByteArray())
            it.fd.sync()
        }
        if (file.exists() && readObject(file) != null) file.copyTo(File(file.path + ".bak"), overwrite = true)
        check(next.renameTo(file)) { "could not save ${file.name}" }
    }

    private fun readObject(file: File): JSONObject? = runCatching { JSONObject(file.readText()) }.getOrNull()

    /** The file, or its last good copy. */
    private fun read(name: String): JSONObject? {
        val file = File(dir, name)
        return readObject(file) ?: readObject(File(file.path + ".bak"))
    }

    // ---- plan and family ----
    fun plan(): Plan = read("plan.json")?.let(::planOf) ?: Plan(emptyList())

    fun family(): Family {
        val o = read("plan.json")?.optJSONObject("family") ?: return Family()
        return Family(o.optString("name"), o.optString("phone"), o.optBoolean("hindi", true), o.optInt("volume", 85), o.optBoolean("trialDone"), o.optString("called"))
    }

    fun save(plan: Plan, family: Family = family()) {
        val o = JSONObject()
        o.put("version", 1)
        o.put("family", JSONObject().put("name", family.name).put("phone", family.phone).put("hindi", family.hindi).put("volume", family.volume).put("trialDone", family.trialDone).put("called", family.called))
        o.put("times", JSONObject().also { t -> plan.times.forEach { (slot, time) -> t.put(slot.name, time.toString()) } })
        o.put("medicines", JSONArray().also { a -> plan.medicines.forEach { a.put(json(it)) } })
        write(planFile, o.toString(1))
    }

    fun save(family: Family) = save(plan(), family)

    private fun json(m: Medicine) = JSONObject().apply {
        put("id", m.id)
        put("words", m.words)
        put("quarters", m.quartersPerDose)
        put("slots", JSONArray(m.slots.sorted().map { it.name }))
        put("meal", m.meal.name)
        when (val d = m.days) {
            Days.Every -> put("days", "every")
            is Days.Weekdays -> put("days", "weekdays").put("weekdays", JSONArray(d.days.sorted().map { it.name }))
            is Days.Alternate -> put("days", "alternate").put("first", d.first.toString())
        }
        put("since", m.since.toEpochMilli())
        m.until?.let { put("until", it.toString()) }
        m.stock?.let { put("stock", it.quarters).put("countedAt", it.countedAt.toEpochMilli()) }
        put("warnDays", m.warnDays)
    }

    private fun planOf(o: JSONObject): Plan {
        val times = o.getJSONObject("times")
        val list = o.getJSONArray("medicines")
        return Plan(
            (0 until list.length()).map { medicineOf(list.getJSONObject(it)) },
            Slot.entries.associateWith { slot -> if (times.has(slot.name)) LocalTime.parse(times.getString(slot.name)) else Plan.DEFAULT_TIMES.getValue(slot) },
        )
    }

    private fun medicineOf(o: JSONObject): Medicine {
        fun strings(a: JSONArray) = (0 until a.length()).map(a::getString)
        val id = o.getString("id")
        require(ID.matches(id)) { "bad id" }
        return Medicine(
            id = id,
            words = o.getString("words"),
            quartersPerDose = o.getInt("quarters"),
            slots = strings(o.getJSONArray("slots")).map(Slot::valueOf).toSet(),
            meal = Meal.valueOf(o.getString("meal")),
            days = when (o.getString("days")) {
                "weekdays" -> Days.Weekdays(strings(o.getJSONArray("weekdays")).map(DayOfWeek::valueOf).toSet())
                "alternate" -> Days.Alternate(LocalDate.parse(o.getString("first")))
                else -> Days.Every
            },
            since = Instant.ofEpochMilli(o.getLong("since")),
            until = if (o.has("until")) LocalDate.parse(o.getString("until")) else null,
            stock = if (o.has("stock")) Stock(o.getInt("stock"), Instant.ofEpochMilli(o.getLong("countedAt"))) else null,
            warnDays = o.optInt("warnDays", 5),
        )
    }

    /** True if these files would load: used before a backup replaces anything. */
    fun loads(): Boolean = runCatching {
        planOf(JSONObject(planFile.readText()))
    }.isSuccess

    // ---- journal ----
    fun journal(): Journal = Journal(
        if (journalFile.exists()) journalFile.readLines().mapNotNull { runCatching { eventOf(JSONObject(it)) }.getOrNull() } else emptyList(),
    )

    /** One line per event, only ever added. A line cut short by a dead battery is skipped on reading. */
    fun add(event: Event) {
        dir.mkdirs()
        val o = JSONObject()
        o.put("at", event.at.toEpochMilli())
        o.put("kind", event.javaClass.simpleName)
        if (event is Event.OfDose) o.put("med", event.dose.medicine).put("date", event.dose.date.toString()).put("slot", event.dose.slot.name)
        if (event is Event.Taken) o.put("quarters", event.quarters)
        if (event is Event.Off) o.put("from", event.from.toEpochMilli()).put("sure", event.sure)
        val torn = journalFile.length() > 0 && java.io.RandomAccessFile(journalFile, "r").use {
            it.seek(it.length() - 1)
            it.read() != '\n'.code
        }
        FileOutputStream(journalFile, true).use {
            it.write(((if (torn) "\n" else "") + o.toString() + "\n").toByteArray())
            it.fd.sync()
        }
    }

    private fun eventOf(o: JSONObject): Event {
        val at = Instant.ofEpochMilli(o.getLong("at"))
        fun dose() = DoseId(o.getString("med"), LocalDate.parse(o.getString("date")), Slot.valueOf(o.getString("slot")))
        return when (o.getString("kind")) {
            "Rang" -> Event.Rang(dose(), at)
            "Taken" -> Event.Taken(dose(), at, o.getInt("quarters"))
            "Later" -> Event.Later(dose(), at)
            "Undone" -> Event.Undone(dose(), at)
            "Off" -> Event.Off(Instant.ofEpochMilli(o.getLong("from")), at, o.optBoolean("sure"))
            else -> error("unknown event")
        }
    }

    // ---- what the watchman remembers ----
    private fun note(name: String): JSONObject = read(name) ?: JSONObject()

    fun planned(): List<Ring> {
        val a = note("planned.json").optJSONArray("rings") ?: return emptyList()
        return (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            val doses = o.getJSONArray("doses")
            Ring(
                Instant.ofEpochMilli(o.getLong("at")),
                (0 until doses.length()).map { doses.getString(it).split(' ').let { (m, d, s) -> DoseId(m, LocalDate.parse(d), Slot.valueOf(s)) } },
            )
        }
    }

    fun savePlanned(rings: List<Ring>) {
        val a = JSONArray()
        rings.forEach { r -> a.put(JSONObject().put("at", r.at.toEpochMilli()).put("doses", JSONArray(r.doses.map { "${it.medicine} ${it.date} ${it.slot.name}" }))) }
        write(File(dir, "planned.json"), JSONObject().put("rings", a).toString())
    }

    var status: JSONObject
        get() = note("status.json")
        set(value) = write(File(dir, "status.json"), value.toString())

    fun update(change: JSONObject.() -> Unit) {
        status = status.apply(change)
    }

    /**
     * The doses of the last thirty days that a ring came for, or none did, each with when. A dose rings
     * up to four times, so it is doses that are counted: one that rang at any step is not a lost one.
     */
    fun doses(came: Boolean): Map<String, Long> {
        val o = status.optJSONObject(if (came) "came" else "lost") ?: return emptyMap()
        val from = Clock.now().minus(java.time.Duration.ofDays(30)).toEpochMilli()
        val all = o.keys().asSequence().associateWith(o::getLong).filterValues { it >= from }
        return if (came) all else all - doses(came = true).keys
    }

    fun remember(came: Boolean, doses: List<DoseId>, at: Instant) {
        val all = doses(came).toMutableMap()
        doses.forEach { all.putIfAbsent("${it.medicine} ${it.date} ${it.slot.name}", at.toEpochMilli()) }
        update { put(if (came) "came" else "lost", JSONObject(all as Map<*, *>)) }
    }

    companion object {
        /** Ids name files, so they are kept plain. */
        val ID = Regex("[a-z0-9]{1,24}")
    }
}
