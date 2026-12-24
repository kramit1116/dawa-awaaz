package dawa.app

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings

/** One line of "is it working?". `essential` ones also show the red strip on the older person's side. */
data class Check(val name: String, val ok: Boolean, val essential: Boolean, val fix: Intent?)

object Health {
    /** Asked through here so that a test can answer for the system. */
    var fullScreen: (NotificationManager) -> Boolean = { Build.VERSION.SDK_INT < 34 || it.canUseFullScreenIntent() }

    fun checks(context: Context): List<Check> {
        val w = words(context)
        val notes = context.getSystemService(NotificationManager::class.java)
        val audio = context.getSystemService(AudioManager::class.java)
        val power = context.getSystemService(PowerManager::class.java)
        val store = Store(context)
        val app = Uri.parse("package:${context.packageName}")
        val notifySettings = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        val ringChannelOn = listOf(RingService.LOUD, RingService.QUIET).all { notes.getNotificationChannel(it)?.importance != NotificationManager.IMPORTANCE_NONE }
        return listOf(
            Check(w.hNotify, notes.areNotificationsEnabled() && ringChannelOn, true, notifySettings),
            Check(w.hExact, Alarms.allowed(context), true, if (Build.VERSION.SDK_INT >= 31) Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, app) else null),
            Check(w.hFull, fullScreen(notes), true, if (Build.VERSION.SDK_INT >= 34) Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, app) else null),
            Check(w.hVolume, audio.getStreamVolume(AudioManager.STREAM_ALARM) > 0, false, Intent(Settings.ACTION_SOUND_SETTINGS)),
            // Alarms pass the usual Do Not Disturb. "Total silence" stops them too.
            Check(w.hDnd, notes.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_NONE, true, Intent("android.settings.ZEN_MODE_SETTINGS")),
            Check(w.hBattery, power.isIgnoringBatteryOptimizations(context.packageName), false, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)),
            // Set when our own sound would not start, and the phone rang with its plain ring instead.
            Check(w.hSound, !store.status.has("soundFailed"), true, null),
            // The strip on the older person's page goes with the next ring that comes. The family's count stays.
            store.doses(came = false).values.let { lost ->
                val name = if (lost.isEmpty()) w.hWatch
                else w.missedRings(lost.size, lost.size + store.doses(came = true).size, java.time.Instant.ofEpochMilli(lost.max()).atZone(Clock.zone()).toLocalDate())
                val now = store.status.has("missedAt")
                Check(name, lost.isEmpty() && !now, now, null)
            },
        )
    }

    fun broken(context: Context) = checks(context).any { it.essential && !it.ok }

    /** Makers known to stop apps that are not opened for a while (dontkillmyapp.com). */
    fun maker(): String? = Build.MANUFACTURER.takeIf { m ->
        listOf("xiaomi", "redmi", "poco", "oppo", "realme", "vivo", "oneplus", "samsung", "huawei", "honor", "infinix", "tecno").any { m.equals(it, ignoreCase = true) }
    }?.replaceFirstChar { it.uppercase() }
}
