package dawa.app

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** The spoon laid down on the table. */
object Tap {
    fun samples(rate: Int = 22_050) = ShortArray(rate / 4) { i ->
        val t = i / rate.toDouble()
        (9000 * exp(-t * 28) * (sin(2 * PI * 520 * t) + 0.4 * sin(2 * PI * 1310 * t))).toInt().toShort()
    }

    fun play() {
        val s = samples()
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(22_050).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(s.size * 2).build()
        track.write(s, 0, s.size)
        track.play()
        Handler(Looper.getMainLooper()).postDelayed({ track.release() }, 600)
    }
}
