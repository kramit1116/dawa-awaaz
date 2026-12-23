package dawa.app

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaRecorder
import dawa.core.Clip
import dawa.core.Levelled
import dawa.core.VoiceFault
import dawa.core.level
import dawa.core.readWav
import dawa.core.wav
import java.io.File
import java.nio.ByteOrder
import kotlin.concurrent.thread

/** A family member's voice, from this phone's microphone or from a voice note, made loud and saved. */
object Voice {
    const val RATE = 16_000
    const val MAX_SECONDS = 20

    /** Levels and saves. Nothing is written if the recording is no good. */
    fun keep(clip: Clip, into: File): VoiceFault {
        val out: Levelled = level(clip)
        if (out.fault == VoiceFault.NONE) {
            into.parentFile!!.mkdirs()
            val next = File(into.path + ".new")
            next.writeBytes(wav(out.clip))
            check(next.renameTo(into))
        }
        return out.fault
    }

    /** A WAV directly; anything else (ogg, m4a, amr) through the phone's own decoders. Null if unreadable. */
    fun decode(file: File): Clip? = runCatching {
        readWav(file.readBytes()) ?: decodeCompressed(file)
    }.getOrNull()

    private fun decodeCompressed(file: File): Clip? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(file.path)
            val track = (0 until extractor.trackCount).firstOrNull { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: return null
            val format = extractor.getTrackFormat(track)
            extractor.selectTrack(track)
            val decoder = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec = decoder
            decoder.configure(format, null, null, 0)
            decoder.start()
            var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            val out = ArrayList<Float>()
            val info = MediaCodec.BufferInfo()
            var fed = false
            var idle = 0
            while (out.size < rate * MAX_SECONDS && idle < 200) {
                if (!fed) {
                    val i = decoder.dequeueInputBuffer(10_000)
                    if (i >= 0) {
                        val n = extractor.readSampleData(decoder.getInputBuffer(i)!!, 0)
                        if (n < 0) {
                            decoder.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            fed = true
                        } else {
                            decoder.queueInputBuffer(i, 0, n, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val o = decoder.dequeueOutputBuffer(info, 10_000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    rate = decoder.outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = decoder.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                } else if (o >= 0) {
                    idle = 0
                    val pcm = decoder.getOutputBuffer(o)!!.order(ByteOrder.nativeOrder()).asShortBuffer()
                    val frames = info.size / 2 / channels
                    for (f in 0 until frames) {
                        var sum = 0f
                        for (ch in 0 until channels) sum += pcm.get(f * channels + ch) / 32767f
                        out += sum / channels
                    }
                    decoder.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                } else {
                    idle++
                }
            }
            return if (out.isEmpty()) null else Clip(out.toFloatArray(), rate)
        } finally {
            runCatching { codec?.stop() }
            codec?.release()
            extractor.release()
        }
    }
}

/** Records until stopped or twenty seconds are up. */
class Recorder {
    @Volatile private var going = false
    private var worker: Thread? = null

    @SuppressLint("MissingPermission")
    fun start(done: (Clip) -> Unit): Boolean {
        val min = AudioRecord.getMinBufferSize(Voice.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val record = runCatching {
            AudioRecord(MediaRecorder.AudioSource.MIC, Voice.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, Voice.RATE))
        }.getOrNull() ?: return false
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            return false
        }
        going = true
        record.startRecording()
        worker = thread(name = "dawa-record") {
            val all = ShortArray(Voice.RATE * Voice.MAX_SECONDS)
            var at = 0
            while (going && at < all.size) {
                val n = record.read(all, at, minOf(all.size - at, Voice.RATE / 10))
                if (n <= 0) break
                at += n
            }
            runCatching { record.stop() }
            record.release()
            going = false
            done(Clip(FloatArray(at) { all[it] / 32767f }, Voice.RATE))
        }
        return true
    }

    fun stop() {
        going = false
    }
}
