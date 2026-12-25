package ir.nava.player

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import ir.nava.player.ads.AdsManager
import ir.nava.player.data.DeviceTracker
import ir.nava.player.data.RemoteConfig
import ir.nava.player.playback.CameraMonitor
import ir.nava.player.playback.EqualizerController

class NavaApp : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        DeviceTracker.init(this)
        RemoteConfig.init(this)
        AdsManager.init(this)
        EqualizerController.init(this)
        // Needed even before playback starts, so a camera opened later is seen.
        CameraMonitor.ensureStarted(this)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notif_channel_desc)
                setShowBadge(false)
            }
            manager?.createNotificationChannel(channel)
        }
    }

    /** Coil can decode the first frame of a video, used for thumbnails. */
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .components { add(VideoFrameDecoder.Factory()) }
            .crossfade(180)
            .build()

    companion object {
        const val CHANNEL_ID = "nava_playback"
    }
}
