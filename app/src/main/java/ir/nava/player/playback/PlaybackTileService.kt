package ir.nava.player.playback

import android.graphics.drawable.Icon
import android.media.AudioManager
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.view.KeyEvent
import androidx.annotation.RequiresApi
import ir.nava.player.R

/**
 * Quick Settings tile: one tap toggles play/pause through the system media
 * session, and a long press opens the app.
 */
@RequiresApi(Build.VERSION_CODES.N)
class PlaybackTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            label = "آوا پلیر"
            state = Tile.STATE_INACTIVE
            icon = Icon.createWithResource(this@PlaybackTileService, R.drawable.ic_tile_play)
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        sendMediaKey()
        qsTile?.apply {
            // The real state lives in the player; keep the tile visually alive.
            state = if (state == Tile.STATE_ACTIVE) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
            updateTile()
        }
    }

    override fun onTileAdded() {
        super.onTileAdded()
        onStartListening()
    }

    private fun sendMediaKey() {
        val audio = getSystemService(AudioManager::class.java) ?: return
        val down = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        val up = KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        runCatching {
            audio.dispatchMediaKeyEvent(down)
            audio.dispatchMediaKeyEvent(up)
        }
    }

    override fun onTileRemoved() {
        super.onTileRemoved()
    }

}
