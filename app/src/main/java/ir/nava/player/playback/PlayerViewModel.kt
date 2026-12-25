package ir.nava.player.playback

import android.app.Application
import android.content.ComponentName
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import ir.nava.player.data.AudioTrack
import ir.nava.player.data.LibraryStore
import ir.nava.player.data.LinkEntry
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class AbRepeat(val a: Long? = null, val b: Long? = null) {
    val active: Boolean get() = a != null && b != null
    val started: Boolean get() = a != null
}

data class PlayerUiState(
    val connected: Boolean = false,
    val isPlaying: Boolean = false,
    val buffering: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val artworkUri: String? = null,
    val mediaId: String? = null,
    val durationMs: Long = 0L,
    val shuffle: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val speed: Float = 1f,
    val pitch: Float = 1f,
    val hasNext: Boolean = false,
    val hasPrevious: Boolean = false,
    val queueSize: Int = 0
) {
    val hasMedia: Boolean get() = mediaId != null
}

/** Saved position of a track waiting for the user's resume/restart choice. */
data class ResumePrompt(val trackId: Long, val positionMs: Long)

/**
 * Single source of truth for playback in the UI. Talks to [PlaybackService]
 * through a MediaController, so the same state drives the mini player,
 * the full player and the notification.
 */
class PlayerViewModel(app: Application) : AndroidViewModel(app) {

    private val context = app.applicationContext
    private val store = LibraryStore(context)

    private var controllerFuture: ListenableFuture<MediaController>? = null
    var controller: MediaController? = null
        private set

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private val _queue = MutableStateFlow<List<MediaItem>>(emptyList())
    val queue: StateFlow<List<MediaItem>> = _queue.asStateFlow()

    private val _resumePrompt = MutableStateFlow<ResumePrompt?>(null)
    val resumePrompt: StateFlow<ResumePrompt?> = _resumePrompt.asStateFlow()

    private val _sleepRemaining = MutableStateFlow(0)
    val sleepRemaining: StateFlow<Int> = _sleepRemaining.asStateFlow()

    /**
     * True when the user closed the mini player bar. Only the bar is hidden:
     * playback keeps running until the user pauses it, and the bar can be
     * brought back with the small pill on the home tabs.
     */
    private val _miniHidden = MutableStateFlow(false)
    val miniHidden: StateFlow<Boolean> = _miniHidden.asStateFlow()

    // ---------- A-B repeat ----------

    private val _abRepeat = MutableStateFlow(AbRepeat())
    val abRepeat: StateFlow<AbRepeat> = _abRepeat.asStateFlow()

    fun hideMiniPlayer() {
        _miniHidden.value = true
    }

    fun showMiniPlayer() {
        _miniHidden.value = false
    }

    private var sleepJob: Job? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            refresh(player)
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            mediaItem?.mediaId?.toLongOrNull()?.let {
                store.recordPlayed(it)
                ir.nava.player.ui.LibraryViewModel.notifyPlayed()
            }
            // A new track brings the bar back so the user can see what plays.
            _miniHidden.value = false
            _abRepeat.value = AbRepeat()
            refresh(controller)
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (!isPlaying) saveCurrentPosition()
            refresh(controller)
        }
    }

    private var pendingExternal: AudioTrack? = null
    private var pendingUrls: Pair<List<LinkEntry>, Int>? = null

    init {
        connect()
        viewModelScope.launch {
            while (isActive) {
                delay(5_000)
                if (controller?.isPlaying == true) saveCurrentPosition()
            }
        }
        // Jump back to A as soon as the song reaches B (A-B repeat).
        viewModelScope.launch {
            while (isActive) {
                delay(120)
                val c = controller ?: continue
                val ab = _abRepeat.value
                val a = ab.a
                val b = ab.b
                if (a != null && b != null && c.isPlaying && c.currentPosition >= b) {
                    c.seekTo(a)
                }
            }
        }
    }

    private fun connect() {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        controllerFuture = future
        future.addListener({
            runCatching {
                val c = future.get()
                controller = c
                c.addListener(listener)
                // Restore the user's pitch preference for this session.
                c.playbackParameters = PlaybackParameters(
                    c.playbackParameters.speed,
                    store.pitch.coerceIn(0.5f, 2f)
                )
                refresh(c)
                pendingExternal?.let { track ->
                    pendingExternal = null
                    playTrack(track)
                }
                pendingUrls?.let { (entries, startIndex) ->
                    pendingUrls = null
                    playUrls(entries, startIndex)
                }
            }
        }, ContextCompat.getMainExecutor(context))
    }

    /**
     * Plays a song handed over by another app ("Open with"). If the controller
     * is still connecting, the request is kept and played as soon as it is ready.
     */
    fun playExternal(track: AudioTrack) {
        if (controller == null) {
            pendingExternal = track
            return
        }
        playTrack(track)
    }

    private fun refresh(player: Player?) {
        val c = player ?: controller
        if (c == null) {
            _state.value = PlayerUiState()
            return
        }
        val metadata = c.currentMediaItem?.mediaMetadata
        val title = metadata?.title?.toString().orEmpty()
        val artist = metadata?.artist?.toString().orEmpty()
        if (title.isNotBlank() && title != store.lastTitle) {
            store.lastTitle = title
            store.lastArtist = artist
            ir.nava.player.widget.NavaWidgetProvider.update(context)
        }
        _state.value = PlayerUiState(
            connected = true,
            isPlaying = c.isPlaying,
            buffering = c.playbackState == Player.STATE_BUFFERING,
            title = metadata?.title?.toString().orEmpty(),
            artist = metadata?.artist?.toString().orEmpty(),
            artworkUri = metadata?.artworkUri?.toString(),
            mediaId = c.currentMediaItem?.mediaId,
            durationMs = c.duration.coerceAtLeast(0L),
            shuffle = c.shuffleModeEnabled,
            repeatMode = c.repeatMode,
            speed = c.playbackParameters.speed,
            pitch = c.playbackParameters.pitch,
            hasNext = c.hasNextMediaItem(),
            hasPrevious = c.hasPreviousMediaItem(),
            queueSize = c.mediaItemCount
        )
        _queue.value = (0 until c.mediaItemCount).map { c.getMediaItemAt(it) }
    }

    fun currentPosition(): Long = controller?.currentPosition?.coerceAtLeast(0L) ?: 0L

    /** Index of the item currently loaded in the queue, or -1. */
    fun currentIndex(): Int = controller?.currentMediaItemIndex ?: -1

    // ---------- queue ----------

    fun playTracks(tracks: List<AudioTrack>, startIndex: Int) {
        val c = controller ?: return
        if (tracks.isEmpty()) return
        val index = startIndex.coerceIn(0, tracks.lastIndex)
        val track = tracks[index]
        // Tapping the song that is already loaded must not restart it or
        // bring up the resume dialog; it only resumes if it was paused.
        val mediaId = track.id.toString()
        val currentId = c.currentMediaItem?.mediaId
        if (currentId == mediaId || currentId == "audio:$mediaId") {
            if (_resumePrompt.value == null && !c.isPlaying) {
                if (c.playbackState == Player.STATE_IDLE) c.prepare()
                c.play()
            }
            return
        }
        val items = tracks.map { it.toMediaItem() }
        c.setMediaItems(items, index, 0L)
        val saved = store.positionFor(track.id)
        val canResume = saved > 5_000L &&
            (track.durationMs <= 0L || saved < track.durationMs - 4_000L)
        when {
            !canResume -> {
                _resumePrompt.value = null
                c.prepare()
                c.play()
            }
            store.audioResumeMode == LibraryStore.RESUME_ALWAYS -> {
                _resumePrompt.value = null
                c.seekTo(index, saved)
                c.prepare()
                c.play()
            }
            store.audioResumeMode == LibraryStore.RESUME_RESTART -> {
                _resumePrompt.value = null
                c.prepare()
                c.play()
            }
            else -> {
                // Wait for the answer before making sound.
                _resumePrompt.value = ResumePrompt(track.id, saved)
                c.prepare()
            }
        }
        store.recordPlayed(track.id)
    }

    /** Applies the user's answer to the audio resume prompt. */
    fun resolveResume(continuePlay: Boolean, remember: Boolean) {
        val prompt = _resumePrompt.value ?: return
        _resumePrompt.value = null
        if (remember) {
            store.audioResumeMode = if (continuePlay) {
                LibraryStore.RESUME_ALWAYS
            } else {
                LibraryStore.RESUME_RESTART
            }
        }
        val c = controller ?: return
        if (continuePlay) {
            val dur = c.duration
            val target = if (dur > 1_000L) {
                prompt.positionMs.coerceAtMost(dur - 1_000L)
            } else {
                prompt.positionMs
            }
            c.seekTo(c.currentMediaItemIndex, target)
        }
        c.play()
    }

    fun playTrack(track: AudioTrack) = playTracks(listOf(track), 0)

    /** Plays a direct audio link from the built-in browser. */
    fun playUrl(url: String, title: String) {
        val kind = LinkEntry.detectKind(url)
        playUrls(
            listOf(
                LinkEntry(
                    url = url,
                    title = title.ifBlank { LinkEntry.titleFor(url) },
                    kind = kind,
                    mime = mimeForKind(kind)
                )
            ),
            0
        )
    }

    /**
     * Plays several internet links back-to-back in the normal music queue.
     * Next/previous, shuffle, repeat and the notification all keep working
     * because the links are ordinary MediaItems in the background service.
     */
    fun playUrls(entries: List<LinkEntry>, startIndex: Int = 0) {
        if (entries.isEmpty()) return
        val c = controller
        if (c == null) {
            pendingUrls = entries to startIndex
            return
        }
        val index = startIndex.coerceIn(0, entries.lastIndex)
        c.setMediaItems(entries.map { it.toLinkMediaItem() }, index, 0L)
        c.prepare()
        c.play()
    }

    private fun mimeForKind(kind: String): String? = when (kind) {
        LinkEntry.KIND_HLS -> androidx.media3.common.MimeTypes.APPLICATION_M3U8
        LinkEntry.KIND_DASH -> androidx.media3.common.MimeTypes.APPLICATION_MPD
        else -> null
    }

    private fun LinkEntry.toLinkMediaItem(): MediaItem {
        val mimeType = when (kind) {
            LinkEntry.KIND_HLS -> androidx.media3.common.MimeTypes.APPLICATION_M3U8
            LinkEntry.KIND_DASH -> androidx.media3.common.MimeTypes.APPLICATION_MPD
            else -> mime?.takeIf { it.isNotBlank() }
        }
        return MediaItem.Builder()
            .setMediaId("link:$url")
            .setUri(url)
            .apply { if (mimeType != null) setMimeType(mimeType) }
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title.ifBlank { LinkEntry.titleFor(url) })
                    .setArtist("پخش از لینک")
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .build()
            )
            .build()
    }

    fun playNext(track: AudioTrack) {
        val c = controller ?: return
        val insertIndex = (c.currentMediaItemIndex + 1).coerceAtMost(c.mediaItemCount)
        c.addMediaItem(insertIndex, track.toMediaItem())
        if (c.mediaItemCount == 1) {
            c.prepare()
            c.play()
        }
    }

    fun addToQueue(track: AudioTrack) {
        val c = controller ?: return
        c.addMediaItem(track.toMediaItem())
        if (!c.isPlaying && c.mediaItemCount == 1) {
            c.prepare()
            c.play()
        }
    }

    fun playQueueItem(index: Int) {
        val c = controller ?: return
        if (index in 0 until c.mediaItemCount) {
            if (index == c.currentMediaItemIndex) {
                // Already playing or paused on this item: never seek back to zero.
                if (!c.isPlaying) {
                    if (c.playbackState == Player.STATE_IDLE) c.prepare()
                    c.play()
                }
                return
            }
            c.seekTo(index, 0L)
            c.prepare()
            c.play()
        }
    }

    fun removeQueueItem(index: Int) {
        val c = controller ?: return
        if (index in 0 until c.mediaItemCount) c.removeMediaItem(index)
    }

    // ---------- transport ----------

    fun togglePlayPause() {
        val c = controller ?: return
        if (c.isPlaying) {
            c.pause()
        } else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            c.play()
        }
    }

    /** Pauses without forgetting the queue, used before a video starts. */
    fun pause() {
        controller?.pause()
    }

    fun next() = controller?.seekToNextMediaItem()

    fun previous() {
        val c = controller ?: return
        if (c.currentPosition > 4_000L) c.seekTo(0L) else c.seekToPreviousMediaItem()
    }

    fun seekTo(positionMs: Long) = controller?.seekTo(positionMs.coerceAtLeast(0L))

    fun setShuffle(enabled: Boolean) {
        controller?.shuffleModeEnabled = enabled
        refresh(controller)
    }

    fun cycleRepeat() {
        val c = controller ?: return
        c.repeatMode = when (c.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        refresh(c)
    }

    fun setSpeed(speed: Float) {
        val c = controller ?: return
        c.playbackParameters = c.playbackParameters.withSpeed(speed)
        refresh(controller)
    }

    /** Changes pitch without touching the tempo. */
    fun setPitch(pitch: Float) {
        val c = controller ?: return
        store.pitch = pitch
        c.playbackParameters = PlaybackParameters(
            c.playbackParameters.speed,
            pitch.coerceIn(0.5f, 2f)
        )
        refresh(controller)
    }

    // ---------- bookmarks ----------

    fun bookmarks(trackId: Long) = store.bookmarks(trackId)

    fun addBookmark(trackId: Long, label: String? = null) {
        val position = currentPosition()
        if (position <= 0L) return
        val text = label?.takeIf { it.isNotBlank() } ?: "نشانک ${bookmarks(trackId).size + 1}"
        store.addBookmark(trackId, position, text)
    }

    fun removeBookmark(trackId: Long, positionMs: Long) {
        store.removeBookmark(trackId, positionMs)
    }

    // ---------- A-B repeat ----------

    fun setAbStart() {
        val position = currentPosition()
        if (position <= 0L) return
        _abRepeat.value = AbRepeat(a = position, b = null)
    }

    fun setAbEnd() {
        val current = _abRepeat.value
        val a = current.a ?: return
        val position = currentPosition()
        if (position <= a + 500L) return
        _abRepeat.value = current.copy(b = position)
    }

    fun clearAbRepeat() {
        _abRepeat.value = AbRepeat()
    }

    // ---------- sleep timer ----------

    fun setSleepTimer(minutes: Int) {
        sleepJob?.cancel()
        if (minutes <= 0) {
            _sleepRemaining.value = 0
            store.sleepTimerMinutes = 0
            return
        }
        store.sleepTimerMinutes = minutes
        sleepJob = viewModelScope.launch {
            var left = minutes * 60
            while (left > 0 && isActive) {
                _sleepRemaining.value = left
                delay(1_000)
                left--
            }
            controller?.pause()
            _sleepRemaining.value = 0
            store.sleepTimerMinutes = 0
        }
    }

    // ---------- metadata refresh ----------

    /**
     * After the user edits a song's tags, swaps the metadata of the queue
     * items that belong to it so the player and queue show the new title and
     * artist immediately, without restarting playback.
     */
    fun refreshQueueMetadata(tracks: List<AudioTrack>) {
        val c = controller ?: return
        if (c.mediaItemCount == 0) return
        val byId = tracks.associateBy { it.id.toString() }
        for (i in 0 until c.mediaItemCount) {
            val item = runCatching { c.getMediaItemAt(i) }.getOrNull() ?: continue
            val updated = byId[item.mediaId] ?: continue
            val old = item.mediaMetadata
            if (old.title?.toString() == updated.title &&
                old.artist?.toString() == updated.artist &&
                old.albumTitle?.toString() == updated.album
            ) continue
            runCatching { c.replaceMediaItem(i, updated.toMediaItem()) }
        }
    }

    // ---------- resume ----------

    private fun saveCurrentPosition() {
        val c = controller ?: return
        val id = c.currentMediaItem?.mediaId?.toLongOrNull() ?: return
        val pos = c.currentPosition
        if (pos > 1_000L) store.savePosition(id, pos)
    }

    override fun onCleared() {
        saveCurrentPosition()
        controller?.removeListener(listener)
        controllerFuture?.let { runCatching { MediaController.releaseFuture(it) } }
        controllerFuture = null
        controller = null
        super.onCleared()
    }

    private fun AudioTrack.toMediaItem(): MediaItem =
        MediaItem.Builder()
            .setMediaId(id.toString())
            .setUri(uri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(artist)
                    .setAlbumTitle(album)
                    .setArtworkUri(artworkUri.takeIf { it.toString().isNotBlank() })
                    .setExtras(Bundle().apply { putString("genre", genre) })
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .build()
            )
            .build()
}
