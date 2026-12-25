package ir.nava.player.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Gives this install a stable random id and reports install/launch events to
 * the AVA server so the admin panel can show every device that installed the app.
 * No personal data is collected here — only device model, Android version and
 * app version.
 */
object DeviceTracker {
    private const val PREFS = "ava_device_track"

    fun init(context: Context) {
        val app = context.applicationContext
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        var id = prefs.getString("id", null)
        if (id.isNullOrBlank()) {
            id = UUID.randomUUID().toString().replace("-", "")
            prefs.edit().putString("id", id).apply()
        }
        AccountApi.deviceId = id
        val firstLaunch = !prefs.getBoolean("installed", false)
        if (firstLaunch) prefs.edit().putBoolean("installed", true).apply()
        val event = if (firstLaunch) "install" else "launch"
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { AccountApi.trackDevice(app, event) }
        }
    }
}
