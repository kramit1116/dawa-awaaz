package dawa.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class SoundTest {
    /** Power at one frequency (Goertzel), to see where the ring's strength lies. */
    private fun power(c: Clip, hz: Double): Double {
        val k = 2 * cos(2 * PI * hz / c.rate)
        var a = 0.0
        var b = 0.0
        for (s in c.samples) {
            val x = s + k * a - b
            b = a
            a = x
        }
        return a * a + b * b - k * a * b
    }

    private fun voiceLike(amplitude: Float, seconds: Double = 2.0, rate: Int = 16_000) =
        Clip(FloatArray((rate * seconds).toInt()) { i -> (amplitude * sin(2 * PI * 210 * i / rate) * (if ((i / 1600) % 4 == 3) 0.05 else 1.0)).toFloat() }, rate)

    @Test fun theRingSitsWhereOldEarsHear() {
        val c = tumbler()
        val bands = linkedMapOf("100-500" to (100..495), "500-2000" to (500..1995), "2000-4000" to (2000..3995), "4000-8000" to (4000..7995))
        val energy = bands.mapValues { (_, r) -> r.step(5).sumOf { power(c, it.toDouble()) } }
        val total = energy.values.sum()
        val share = energy.mapValues { it.value / total }
        assertTrue("$share", share.getValue("500-2000") > 0.8)
        val first = db(c.rms(0, c.rate))
        val last = db(c.rms(c.samples.size - c.rate, c.samples.size))
        assertTrue("$first $last", last - first > 5)
        assertTrue(c.peak() <= 0.9f)
        System.getProperty("results.dir")?.let { dir ->
            File(dir).mkdirs()
            File(dir, "ring.json").writeText(
                """
                |{
                |  "what": "the tumbler ring as synthesised by core/src/main/kotlin/dawa/core/Sound.kt, measured by SoundTest.kt",
                |  "seconds": ${"%.1f".format(c.seconds)},
                |  "peakDbfs": ${"%.1f".format(db(c.peak().toDouble()))},
                |  "rmsDbfs": ${"%.1f".format(db(c.rms()))},
                |  "firstSecondRmsDbfs": ${"%.1f".format(first)},
                |  "lastSecondRmsDbfs": ${"%.1f".format(last)},
                |  "energyShareByHz": { ${share.entries.joinToString(", ") { "\"${it.key}\": ${"%.3f".format(it.value)}" }} },
                |  "heardByAPerson": false
                |}
                |
                """.trimMargin(),
            )
            File(rootBuild(), "tumbler.wav").writeBytes(wav(c))
        }
    }

    private fun rootBuild() = File("build").apply { mkdirs() }

    @Test fun aQuietVoiceIsBroughtUpAndNeverTorn() {
        val out = level(voiceLike(0.06f))
        assertEquals(VoiceFault.NONE, out.fault)
        assertTrue("${db(out.clip.rms())}", db(out.clip.rms()) > -16)
        assertTrue(out.clip.peak() < 0.99f)
        val shouted = level(voiceLike(1f))
        assertTrue(shouted.clip.peak() < 0.99f)
    }

    @Test fun silenceAndAScrapAreSaidSo() {
        assertEquals(VoiceFault.TOO_QUIET, level(Clip(FloatArray(32_000), 16_000)).fault)
        assertEquals(VoiceFault.TOO_QUIET, level(voiceLike(0.008f)).fault)
        assertEquals(VoiceFault.TOO_QUIET, level(Clip(FloatArray(0), 16_000)).fault)
        val scrap = FloatArray(32_000).also { for (i in 100 until 2000) it[i] = 0.5f * sin(i / 10.0).toFloat() }
        assertEquals(VoiceFault.TOO_SHORT, level(Clip(scrap, 16_000)).fault)
    }

    @Test fun silenceAtBothEndsIsCutOff() {
        val voice = voiceLike(0.3f).samples
        val padded = FloatArray(16_000 + voice.size + 16_000).also { voice.copyInto(it, 16_000) }
        val out = level(Clip(padded, 16_000)).clip
        assertTrue("${out.seconds}", out.seconds < 2.4 && out.seconds > 1.8)
    }

    @Test fun theCallClimbsAndKeepsItsMinute() {
        val beats = call(6.0, 3.0)
        assertEquals(Part.TUMBLER, beats.first().part)
        assertEquals(listOf(Part.TUMBLER, Part.VOICE, Part.QUIET, Part.VOICE), beats.take(4).map { it.part })
        assertTrue(beats.zipWithNext().all { (a, b) -> b.gain >= a.gain })
        assertEquals(1f, beats.last().gain)
        assertTrue(beats.sumOf { it.seconds } in 60.0..66.0)
        assertTrue(call(6.0, 0.0).none { it.part == Part.VOICE })
    }

    @Test fun wavGoesThereAndBackAndRubbishIsRefused() {
        val c = voiceLike(0.5f, 0.3)
        val back = readWav(wav(c))!!
        assertEquals(c.rate, back.rate)
        assertEquals(c.samples.size, back.samples.size)
        assertTrue(c.samples.indices.all { kotlin.math.abs(c.samples[it] - back.samples[it]) < 0.001f })
        assertNull(readWav(ByteArray(10)))
        assertNull(readWav(ByteArray(200) { 7 }))
    }
}
