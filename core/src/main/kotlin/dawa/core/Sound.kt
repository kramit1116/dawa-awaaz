package dawa.core

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Mono sound as samples between -1 and 1. */
class Clip(val samples: FloatArray, val rate: Int) {
    val seconds get() = samples.size / rate.toDouble()
    fun peak() = samples.maxOfOrNull { abs(it) } ?: 0f
    fun rms(from: Int = 0, to: Int = samples.size): Double {
        if (to <= from) return 0.0
        var sum = 0.0
        for (i in from until to) sum += samples[i] * samples[i].toDouble()
        return sqrt(sum / (to - from))
    }
}

fun db(amplitude: Double) = if (amplitude <= 0) -120.0 else 20 * log10(amplitude)

/**
 * The ring: a spoon stirring in a steel tumbler, coming closer. Its partials are low on purpose, because
 * older ears lose the high notes first. Six seconds, the same every time.
 */
fun tumbler(rate: Int = 22_050, seconds: Double = 6.0): Clip {
    val out = FloatArray((rate * seconds).toInt())
    val notes = doubleArrayOf(620.0, 700.0, 620.0, 780.0, 700.0, 930.0)
    val partials = arrayOf(doubleArrayOf(1.0, 1.0, 0.34), doubleArrayOf(1.52, 0.5, 0.22), doubleArrayOf(2.4, 0.18, 0.12))
    var t = 0.0
    var i = 0
    while (t < seconds) {
        val n = i++ % 8
        if (n >= 6) {
            t += 0.55
            continue
        }
        // Coming closer: from a third of full strength to all of it.
        val near = 0.33 + 0.67 * min(1.0, t / (seconds * 0.85))
        val start = (t * rate).toInt()
        for ((ratio, gain, decay) in partials) {
            val w = 2 * PI * notes[n] * ratio / rate
            val length = min((decay * rate).toInt(), out.size - start)
            for (k in 0 until length) {
                val attack = min(1.0, k / (rate * 0.004))
                out[start + k] += (sin(w * k) * attack * exp(-6.9 * k / (decay * rate)) * gain * near).toFloat()
            }
        }
        t += 0.2
    }
    return Clip(out, rate).atPeak(0.89f)
}

fun Clip.atPeak(peak: Float): Clip {
    val now = peak()
    if (now <= 0f) return this
    val k = peak / now
    return Clip(FloatArray(samples.size) { samples[it] * k }, rate)
}

/** What is wrong with a voice recording, if anything. */
enum class VoiceFault { NONE, TOO_QUIET, TOO_SHORT }

data class Levelled(val clip: Clip, val fault: VoiceFault)

/**
 * Makes a family recording as loud as it can be without tearing: silence is trimmed from both ends, the
 * gain brings speech near full, and the few loudest peaks are bent over softly instead of clipped.
 */
fun level(recording: Clip): Levelled {
    val window = max(1, recording.rate / 50)
    val loud = ArrayList<Double>()
    var i = 0
    while (i < recording.samples.size) {
        loud += recording.rms(i, min(i + window, recording.samples.size))
        i += window
    }
    val top = loud.maxOrNull() ?: 0.0
    if (db(top) < -38) return Levelled(recording, VoiceFault.TOO_QUIET)
    val gate = max(top * 0.08, 0.003)
    val first = loud.indexOfFirst { it > gate }
    val last = loud.indexOfLast { it > gate }
    val from = max(0, first - 5) * window
    val to = min(recording.samples.size, (last + 8) * window)
    if ((last - first + 1) * window < recording.rate * 0.6) return Levelled(recording, VoiceFault.TOO_SHORT)

    val speaking = loud.subList(first, last + 1).filter { it > gate }
    val typical = speaking.sorted()[speaking.size * 3 / 4]
    val gain = (0.28 / typical).coerceAtMost(40.0)
    val out = FloatArray(to - from) { soft((recording.samples[from + it] * gain).toFloat()) }
    return Levelled(Clip(out, recording.rate), VoiceFault.NONE)
}

/** Straight up to 0.7, then bending towards 0.98. */
private fun soft(x: Float): Float {
    val a = abs(x)
    if (a <= 0.7f) return x
    val bent = 0.7f + 0.28f * (1f - exp(-(a - 0.7f) / 0.28f))
    return if (x < 0) -bent else bent
}

enum class Part { TUMBLER, VOICE, QUIET }

/** One stretch of the call, and how loud it is played, from 0 to 1. */
data class Beat(val part: Part, val seconds: Double, val gain: Float)

/**
 * One minute of ringing: tumbler, voice, four seconds of quiet, voice again, quiet, and round again,
 * each round a little louder. With no voice recorded the tumbler rings alone.
 */
fun call(tumblerSeconds: Double, voiceSeconds: Double, total: Double = 60.0): List<Beat> {
    val beats = ArrayList<Beat>()
    var t = 0.0
    var round = 0
    while (t < total) {
        val gain = min(1f, 0.55f + 0.2f * round)
        val parts = if (voiceSeconds > 0) {
            listOf(Part.TUMBLER to tumblerSeconds, Part.VOICE to voiceSeconds, Part.QUIET to 4.0, Part.VOICE to voiceSeconds, Part.QUIET to 3.0)
        } else {
            listOf(Part.TUMBLER to tumblerSeconds, Part.QUIET to 3.0)
        }
        for ((part, seconds) in parts) {
            if (t >= total) break
            beats += Beat(part, seconds, gain)
            t += seconds
        }
        round++
    }
    return beats
}

/** 16-bit mono WAV. */
fun wav(clip: Clip): ByteArray {
    val b = ByteBuffer.allocate(44 + clip.samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
    b.put("RIFF".toByteArray()).putInt(36 + clip.samples.size * 2).put("WAVEfmt ".toByteArray())
    b.putInt(16).putShort(1).putShort(1).putInt(clip.rate).putInt(clip.rate * 2).putShort(2).putShort(16)
    b.put("data".toByteArray()).putInt(clip.samples.size * 2)
    for (s in clip.samples) b.putShort((s.coerceIn(-1f, 1f) * 32767).toInt().toShort())
    return b.array()
}

/** Reads back what [wav] writes. Null for anything else. */
fun readWav(bytes: ByteArray): Clip? {
    if (bytes.size < 44 || String(bytes, 0, 4) != "RIFF" || String(bytes, 8, 4) != "WAVE") return null
    val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    if (b.getShort(20).toInt() != 1 || b.getShort(22).toInt() != 1 || b.getShort(34).toInt() != 16 || String(bytes, 36, 4) != "data") return null
    val rate = b.getInt(24)
    val count = min(b.getInt(40), bytes.size - 44) / 2
    if (rate <= 0 || count < 0) return null
    return Clip(FloatArray(count) { b.getShort(44 + it * 2) / 32767f }, rate)
}

/** Straight-line resampling, enough for speech. */
fun Clip.resample(to: Int): Clip {
    if (to == rate || samples.isEmpty()) return Clip(samples, to)
    val n = (samples.size.toLong() * to / rate).toInt()
    return Clip(
        FloatArray(n) {
            val at = it.toDouble() * rate / to
            val i = at.toInt()
            val f = (at - i).toFloat()
            samples[i] * (1 - f) + samples[min(i + 1, samples.size - 1)] * f
        },
        to,
    )
}
