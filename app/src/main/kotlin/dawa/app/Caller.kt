package dawa.app

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import dawa.core.Beat
import dawa.core.Clip
import dawa.core.Part
import dawa.core.call
import dawa.core.readWav
import dawa.core.resample
import dawa.core.tumbler
import kotlin.concurrent.thread

/**
 * The minute of ringing for one medicine: tumbler, voice, quiet, voice, at alarm volume. Throws if the
 * sound cannot be set up, so that the caller can fall back to the system's own ring.
 */
class Caller(private val context: Context, private val store: Store, medicine: String?) {
    private val ring = tumbler()
    val voice: Clip? = medicine?.let { store.voice(it) }?.takeIf { it.exists() }?.let { readWav(it.readBytes()) }?.resample(ring.rate)
    val beats: List<Beat> = call(ring.seconds, voice?.seconds ?: 0.0)

    private val audio = context.getSystemService(AudioManager::class.java)
    @Volatile private var track: AudioTrack? = null
    private var volumeBefore: Int? = null
    private var wake: PowerManager.WakeLock? = null

    @Volatile private var stopped = false

    fun samples(beat: Beat): FloatArray {
        val source = when (beat.part) {
            Part.TUMBLER -> ring.samples
            Part.VOICE -> voice!!.samples
            Part.QUIET -> return FloatArray((beat.seconds * ring.rate).toInt())
        }
        return FloatArray(source.size) { source[it] * beat.gain }
    }

    fun start(done: () -> Unit) {
        val format = AudioFormat.Builder().setSampleRate(ring.rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
        // Half a second of 16-bit mono, in bytes. It must be whole samples: an odd number is refused.
        val size = maxOf(AudioTrack.getMinBufferSize(ring.rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT), ring.rate / 2 * 2)
        val t = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(format).setBufferSizeInBytes(size).setTransferMode(AudioTrack.MODE_STREAM).build()
        check(t.state == AudioTrack.STATE_INITIALIZED) { "no audio" }
        track = t
        // An alarm volume somebody turned to nothing would make this silent. Set it, and put it back after.
        runCatching {
            volumeBefore = audio.getStreamVolume(AudioManager.STREAM_ALARM)
            val wanted = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM) * store.family().volume / 100
            audio.setStreamVolume(AudioManager.STREAM_ALARM, maxOf(1, wanted), 0)
        }
        wake = context.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "dawa:ring").apply { acquire(90_000) }
        stir()
        t.play()
        thread(name = "dawa-call") {
            val played = runCatching {
                for (beat in beats) {
                    val s = samples(beat)
                    val pcm = ShortArray(s.size) { (s[it].coerceIn(-1f, 1f) * 32767).toInt().toShort() }
                    var at = 0
                    while (!stopped && at < pcm.size) {
                        val n = t.write(pcm, at, minOf(pcm.size - at, ring.rate / 10))
                        if (n <= 0) break
                        at += n
                    }
                    if (stopped) break
                }
            }
            played.onFailure { if (!stopped) Log.w("dawa", "the ring broke off", it) }
            // Only this thread writes to the track, so only this thread may let it go.
            runCatching { t.release() }
            if (!stopped) done()
        }
    }

    /** The phone shakes in the rhythm of stirring. */
    private fun stir() = runCatching {
        val v = context.getSystemService(Vibrator::class.java)
        val pattern = longArrayOf(0, 90, 110, 90, 110, 90, 110, 90, 110, 90, 110, 90, 900)
        @Suppress("DEPRECATION")
        v.vibrate(VibrationEffect.createWaveform(pattern, 0), AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
    }

    fun stop() {
        if (stopped) return
        stopped = true
        runCatching { context.getSystemService(Vibrator::class.java).cancel() }
        // Stops the sound at once, and lets a waiting write return.
        runCatching { track?.run { pause(); flush() } }
        runCatching { volumeBefore?.let { audio.setStreamVolume(AudioManager.STREAM_ALARM, it, 0) } }
        runCatching { wake?.takeIf { it.isHeld }?.release() }
    }
}
