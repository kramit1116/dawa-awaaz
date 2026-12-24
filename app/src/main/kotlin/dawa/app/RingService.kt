package dawa.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log

/**
 * The second of the three ways to be heard: a foreground service that owns the sound. The first is the
 * full-screen page it asks for. The third is the loud notification channel, used only if our own sound
 * cannot start, so that two never play at once.
 */
class RingService : Service() {
    private var caller: Caller? = null
    private var sounding: String? = null
    private val handler = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val store = Store(this)
        val trial = intent?.getBooleanExtra(EXTRA_TRIAL, false) == true
        val show = intent?.getStringExtra(EXTRA_MEDICINE)
        val medicine = show
            ?: (if (trial) store.plan().medicines.firstOrNull()?.id else schedule(store).ringing(Clock.now()).firstOrNull()?.medicine)
        channels(this)
        // The full-screen page asks for the same medicine a moment after the ring began: let it play on.
        val same = caller != null && medicine == sounding && intent?.getBooleanExtra(EXTRA_AGAIN, false) != true
        val playing = if (same) caller else {
            caller?.stop()
            runCatching { Caller(this, store, medicine).also { it.start { handler.post(::fallQuiet) } } }
                .onFailure { Log.w("dawa", "our own ring could not start", it) }
                .also { started -> store.update { if (started.isSuccess) remove("soundFailed") else put("soundFailed", true) } }
                .getOrNull()
        }
        caller = playing
        sounding = medicine
        val note = notification(this, if (playing != null) QUIET else LOUD, trial, ongoing = true)
        if (Build.VERSION.SDK_INT >= 34) startForeground(NOTE, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED)
        else startForeground(NOTE, note)
        return START_NOT_STICKY
    }

    /** The minute is over. The note stays on the screen; the sound and the service go. */
    private fun fallQuiet() {
        caller?.stop()
        caller = null
        stopForeground(STOP_FOREGROUND_DETACH)
        stopSelf()
    }

    override fun onDestroy() {
        caller?.stop()
        caller = null
        super.onDestroy()
    }

    companion object {
        const val NOTE = 1
        const val LOUD = "ring_loud"
        const val QUIET = "ring_quiet"
        const val EXTRA_TRIAL = "trial"
        const val EXTRA_MEDICINE = "medicine"
        const val EXTRA_AGAIN = "again"

        fun start(context: Context, trial: Boolean = false, medicine: String? = null, again: Boolean = false) {
            val i = Intent(context, RingService::class.java).putExtra(EXTRA_TRIAL, trial).putExtra(EXTRA_MEDICINE, medicine).putExtra(EXTRA_AGAIN, again)
            try {
                context.startForegroundService(i)
            } catch (e: RuntimeException) {
                // Not allowed to start: the system can still ring for us.
                channels(context)
                context.getSystemService(NotificationManager::class.java).notify(NOTE, notification(context, LOUD, trial, ongoing = false))
            }
        }

        /** Answered: nothing more to hear or to see in the notification shade. */
        fun stop(context: Context) {
            context.stopService(Intent(context, RingService::class.java))
            context.getSystemService(NotificationManager::class.java).cancel(NOTE)
        }

        private fun alarmAudio() = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()

        fun channels(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java)
            val w = words(context)
            manager.createNotificationChannel(
                NotificationChannel(LOUD, w.channelRing, NotificationManager.IMPORTANCE_HIGH).apply {
                    setSound(Uri.parse("android.resource://${context.packageName}/raw/tumbler"), alarmAudio())
                    enableVibration(true)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    setBypassDnd(true)
                },
            )
            manager.createNotificationChannel(
                NotificationChannel(QUIET, w.channelQuiet, NotificationManager.IMPORTANCE_HIGH).apply {
                    setSound(null, null)
                    enableVibration(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    setBypassDnd(true)
                },
            )
        }

        fun notification(context: Context, channel: String, trial: Boolean, ongoing: Boolean): Notification {
            val open = PendingIntent.getActivity(
                context, if (trial) 2 else 1,
                Intent(context, RingActivity::class.java).putExtra(EXTRA_TRIAL, trial).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val w = words(context)
            val note = Notification.Builder(context, channel)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(w.channelRing)
                .setContentText(w.remainingLabel)
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(open)
                .setFullScreenIntent(open, true)
                .setOngoing(ongoing)
                .build()
            // The third way keeps sounding until somebody looks.
            if (channel == LOUD) note.flags = note.flags or Notification.FLAG_INSISTENT
            return note
        }
    }
}
