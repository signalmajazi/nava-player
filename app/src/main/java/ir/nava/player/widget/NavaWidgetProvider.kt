package ir.nava.player.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.view.KeyEvent
import android.widget.RemoteViews
import ir.nava.player.MainActivity
import ir.nava.player.R
import ir.nava.player.data.LibraryStore

/**
 * Home-screen widget with the last played track and three transport buttons.
 * Buttons go through the system media session, so they work even when the
 * app process is not in the foreground.
 */
class NavaWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        appWidgetIds.forEach { id ->
            appWidgetManager.updateAppWidget(id, buildViews(context))
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_PREV -> {
                sendKey(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
                refresh(context)
            }
            ACTION_NEXT -> {
                sendKey(context, KeyEvent.KEYCODE_MEDIA_NEXT)
                refresh(context)
            }
            ACTION_TOGGLE -> {
                sendKey(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                // The title may change a moment later; a second pass picks it up.
                refresh(context)
            }
            else -> super.onReceive(context, intent)
        }
    }

    private fun sendKey(context: Context, keyCode: Int) {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        runCatching {
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        }
    }

    private fun refresh(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(
            ComponentName(context, NavaWidgetProvider::class.java)
        )
        ids.forEach { manager.updateAppWidget(it, buildViews(context)) }
    }

    private fun buildViews(context: Context): RemoteViews {
        val store = LibraryStore(context)
        val views = RemoteViews(context.packageName, R.layout.widget_player)

        views.setTextViewText(
            R.id.widget_title,
            store.lastTitle.ifBlank { "آوا پلیر" }
        )
        views.setTextViewText(
            R.id.widget_artist,
            store.lastArtist.ifBlank { "برای پخش ضربه بزن" }
        )

        views.setOnClickPendingIntent(R.id.widget_prev, action(context, ACTION_PREV, 1))
        views.setOnClickPendingIntent(R.id.widget_toggle, action(context, ACTION_TOGGLE, 2))
        views.setOnClickPendingIntent(R.id.widget_next, action(context, ACTION_NEXT, 3))
        views.setOnClickPendingIntent(R.id.widget_title, openApp(context, 4))
        views.setOnClickPendingIntent(R.id.widget_artist, openApp(context, 5))
        return views
    }

    private fun action(context: Context, action: String, code: Int): PendingIntent {
        val intent = Intent(context, NavaWidgetProvider::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context, code, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun openApp(context: Context, code: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        return PendingIntent.getActivity(
            context, code, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val ACTION_PREV = "ir.nava.player.widget.PREV"
        const val ACTION_NEXT = "ir.nava.player.widget.NEXT"
        const val ACTION_TOGGLE = "ir.nava.player.widget.TOGGLE"

        /** Called by the player so the widget shows the current track. */
        fun update(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(
                ComponentName(context, NavaWidgetProvider::class.java)
            )
            if (ids.isEmpty()) return
            val provider = NavaWidgetProvider()
            ids.forEach { manager.updateAppWidget(it, provider.buildViews(context)) }
        }
    }
}
