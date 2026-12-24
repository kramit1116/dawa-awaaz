package dawa.app

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter

/**
 * Android tells only a running app that the phone is shutting down. When it does, the next start-up can
 * say for certain that the phone was off. When the app was not running, nobody can, and it says so.
 */
class DawaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        registerReceiver(
            object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    if (intent.action == Intent.ACTION_SHUTDOWN) Alarms.shuttingDown(context)
                }
            },
            IntentFilter(Intent.ACTION_SHUTDOWN),
        )
    }
}
