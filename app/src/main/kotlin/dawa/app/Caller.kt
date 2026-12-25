package dawa.app

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.speech.tts.TextToSpeech
import android.util.Log
import dawa.core.Beat
import dawa.core.Clip
import dawa.core.Meal
import dawa.core.Part
import dawa.core.call
import dawa.core.readWav
import dawa.core.resample
import dawa.core.tumbler
import java.util.Locale
import kotlin.concurrent.thread

/**
 * The minute of ringing for one medicine: tumbler, voice, quiet, voice, at alarm volume. Throws if the
 * sound cannot be set up, so that the caller can fall back to the system's own ring.
 */
class Caller(private val context: Context, private val store: Store, medicine: String?, once: Boolean = false) {
    private val ring = tumbler()
    val voice: Clip? = medicine?.let { store.voice(it) }?.takeIf { it.exists() }?.let { readWav(it.readBytes()) }?.resample(ring.rate)
    /** The whole minute, or only up to the first time the voice speaks: enough to hear how it sounds. */
    val beats: List<Beat> = call(ring.seconds, voice?.seconds ?: 0.0).let { all ->
        val first = all.indexOfFirst { it.part == Part.VOICE }
        if (once) all.take(if (first < 0) 1 else first + 1) else all
    }

    private val audio = context.getSystemService(AudioManager::class.java)
    @Volatile private var track: AudioTrack? = null
    private var volumeBefore: Int? = null
    private var wake: PowerManager.WakeLock? = null

    @Volatile private var stopped = false

    /** With no voice recorded, the phone reads the family's words in the gaps, if it has speech. */
    private val line: String? = medicine.takeIf { voice == null }?.let { id -> store.plan().medicines.firstOrNull { it.id == id } }?.let { m ->
        val w = words(context)
        if (m.meal == Meal.ANY) m.words else "${m.words}, ${w.meal(m.meal)}"
    }
    private var speech: TextToSpeech? = null
    private var speechReady = false
    private val handler = Handler(Looper.getMainLooper())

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
            // Written down first: if the app dies in this minute, the next one to wake puts it back. A
            // number still written down is the owner's own, from a minute that never ended.
            val status = store.status
            volumeBefore = if (status.has("volumeBefore")) status.getInt("volumeBefore") else audio.getStreamVolume(AudioManager.STREAM_ALARM)
            val wanted = maxOf(1, audio.getStreamMaxVolume(AudioManager.STREAM_ALARM) * store.family().volume / 100)
            store.update { put("volumeBefore", volumeBefore); put("volumeSet", wanted) }
            ringing.add(this)
            audio.setStreamVolume(AudioManager.STREAM_ALARM, wanted, 0)
        }
        wake = context.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "dawa:ring").apply { acquire(90_000) }
        stir()
        readAloud()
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
            // Whoever started it calls stop(), which puts the volume back and lets the speech go.
            if (!stopped) done()
        }
    }

    private fun readAloud() {
        val text = line?.takeIf { it.isNotBlank() } ?: return
        runCatching {
            speech = TextToSpeech(context.applicationContext) { status ->
                val s = speech
                if (status != TextToSpeech.SUCCESS || s == null || stopped) return@TextToSpeech
                speechReady = s.setLanguage(Locale(if (words(context).hi) "hi" else "en", "IN")) >= 0
                s.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            }
        }.onFailure { Log.w("dawa", "no speech", it) }
        // Timed from the beats, as the recorded voice would be: after each stirring of the tumbler.
        var at = 0.0
        for (beat in beats) {
            if (beat.part == Part.QUIET) handler.postDelayed({ if (speechReady && !stopped) speech?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "medicine") }, (at * 1000).toLong())
            at += beat.seconds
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
        handler.removeCallbacksAndMessages(null)
        runCatching { speech?.run { stop(); shutdown() } }
        // Stops the sound at once, and lets a waiting write return.
        runCatching { track?.run { pause(); flush() } }
        runCatching {
            volumeBefore?.let {
                ringing.remove(this)
                // While another of us is still ringing, the volume stays up; the last one puts it back.
                if (ringing.isEmpty()) {
                    audio.setStreamVolume(AudioManager.STREAM_ALARM, it, 0)
                    store.update { remove("volumeBefore"); remove("volumeSet") }
                }
            }
        }
        runCatching { wake?.takeIf { it.isHeld }?.release() }
    }

    companion object {
        /** Those of us who have the alarm volume turned up at this moment. Empty in a new process. */
        private val ringing = java.util.Collections.synchronizedSet(mutableSetOf<Caller>())

        /** The app died while ringing: give the phone its own alarm volume back, unless somebody has changed it since. */
        fun restoreVolume(context: Context) {
            if (ringing.isNotEmpty()) return
            val store = Store(context)
            val status = store.status
            if (!status.has("volumeBefore")) return
            runCatching {
                val audio = context.getSystemService(AudioManager::class.java)
                if (audio.getStreamVolume(AudioManager.STREAM_ALARM) == status.optInt("volumeSet")) {
                    audio.setStreamVolume(AudioManager.STREAM_ALARM, status.getInt("volumeBefore"), 0)
                }
            }
            store.update { remove("volumeBefore"); remove("volumeSet") }
        }
    }
}
