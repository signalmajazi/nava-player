package ir.nava.player.playback

import android.media.AudioAttributes as PlatformAudioAttributes
import android.app.PendingIntent
import android.content.Intent
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionError
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import ir.nava.player.MainActivity
import ir.nava.player.NavaApp
import ir.nava.player.R
import ir.nava.player.data.AudioTrack as NavaAudioTrack
import ir.nava.player.data.LibraryStore
import ir.nava.player.data.MediaStoreSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Background playback host. Media3 builds the notification and lock-screen
 * controls from this session, so audio keeps playing when the app is closed.
 *
 * Audio focus is handled here by hand instead of by ExoPlayer, because Nava
 * keeps playing while a camera app is recording: the camera takes a
 * transient focus grant, and obeying it would silence the music right when
 * the user is filming. Permanent loss (another player, a call) still pauses.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {

    private var mediaSession: MediaLibrarySession? = null
    private var player: ExoPlayer? = null
    private lateinit var store: LibraryStore
    private lateinit var audioManager: AudioManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var focusRequest: AudioFocusRequest? = null
    private var hasFocus = false
    private var resumeAfterTransient = false
    private var ducked = false
    private var lostWhileCamera = false
    private var crossfadeJob: Job? = null
    /** Media id the equalizer was last auto-tuned for; repeat does not reset a manual pick. */
    private var eqTrackMediaId: String? = null

    override fun onCreate() {
        super.onCreate()
        store = LibraryStore(this)
        audioManager = getSystemService(AudioManager::class.java)
        CameraMonitor.ensureStarted(this)

        val exo = ExoPlayer.Builder(this)
            .setRenderersFactory(NavaRenderersFactory(this))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                // Focus is managed below, so ExoPlayer must not pause on its own.
                false
            )
            .setHandleAudioBecomingNoisy(true)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .build()
        player = exo
        exo.skipSilenceEnabled = store.skipSilence

        exo.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) {
                    requestFocus()
                } else {
                    abandonFocus()
                    AudioLevel.reset()
                }
            }

            override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
                val mediaId = mediaItem?.mediaId
                if (mediaId != eqTrackMediaId) {
                    eqTrackMediaId = mediaId
                    EqualizerController.onTrackChanged(
                        mediaItem?.mediaMetadata?.extras?.getString("genre"),
                        mediaItem?.mediaId?.toLongOrNull(),
                        mediaItem?.mediaMetadata?.title?.toString()
                    )
                }
                if (store.crossfadeEnabled) {
                    exo.volume = 0f
                    fadeTo(1f, store.crossfadeMs)
                }
            }
        })

        // Once the camera is free again, take the focus back if we skipped it.
        scope.launch {
            CameraMonitor.inUse.collect { inUse ->
                if (!inUse && lostWhileCamera) {
                    lostWhileCamera = false
                    requestFocus()
                }
            }
        }
        startCrossfadeWatcher()

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(NavaApp.CHANNEL_ID)
            .setChannelName(R.string.notif_channel_name)
            .setNotificationId(NOTIFICATION_ID)
            .build()
        notificationProvider.setSmallIcon(R.drawable.ic_stat_nava)
        setMediaNotificationProvider(notificationProvider)

        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        mediaSession = MediaLibrarySession.Builder(this, exo, LibraryCallback())
            .setSessionActivity(sessionActivity)
            .build()

        EqualizerController.attach(exo)
    }

    /* ---------------- audio focus ---------------- */

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        val exo = player ?: return@OnAudioFocusChangeListener
        val cameraBusy = CameraMonitor.inUse.value && store.keepPlayingDuringCamera
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                resumeAfterTransient = false
                ducked = false
                exo.volume = 1f
                exo.pause()
            }

            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                if (cameraBusy) {
                    // The camera took the focus; keep the music for the video.
                    lostWhileCamera = true
                } else {
                    resumeAfterTransient = exo.isPlaying
                    exo.pause()
                }
            }

            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                if (!cameraBusy) {
                    ducked = true
                    exo.volume = 0.25f
                }
            }

            AudioManager.AUDIOFOCUS_GAIN -> {
                if (ducked) {
                    ducked = false
                    exo.volume = 1f
                }
                if (resumeAfterTransient) {
                    resumeAfterTransient = false
                    exo.play()
                }
            }
        }
    }

    private fun requestFocus() {
        if (hasFocus) return
        val attrs = PlatformAudioAttributes.Builder()
            .setUsage(PlatformAudioAttributes.USAGE_MEDIA)
            .setContentType(PlatformAudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(attrs)
                .setOnAudioFocusChangeListener(focusListener)
                .setWillPauseWhenDucked(false)
                .build()
            focusRequest = request
            audioManager.requestAudioFocus(request)
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(
                focusListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN
            )
        }
        hasFocus = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonFocus() {
        if (!hasFocus) return
        hasFocus = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(focusListener)
        }
    }

    /* ---------------- fades ---------------- */

    private fun fadeTo(target: Float, durationMs: Int) {
        val exo = player ?: return
        scope.launch {
            val start = exo.volume
            val steps = 12
            val stepMs = (durationMs / steps).coerceAtLeast(16)
            repeat(steps) { i ->
                if (!scope.isActive) return@launch
                exo.volume = (start + (target - start) * ((i + 1f) / steps))
                    .coerceIn(0f, 1f)
                delay(stepMs.toLong())
            }
            exo.volume = target
        }
    }

    /** Fades the last seconds of a track out when crossfade is on. */
    private fun startCrossfadeWatcher() {
        crossfadeJob?.cancel()
        crossfadeJob = scope.launch {
            while (isActive) {
                delay(200)
                val exo = player ?: continue
                // "Skip silence" can be switched on or off while a song plays.
                val skip = store.skipSilence
                if (exo.skipSilenceEnabled != skip) exo.skipSilenceEnabled = skip
                if (!store.crossfadeEnabled || !exo.isPlaying) continue
                val duration = exo.duration
                if (duration <= 0L) continue
                val remaining = duration - exo.currentPosition
                val window = store.crossfadeMs.toLong()
                if (remaining in 0..window) {
                    exo.volume = (remaining.toFloat() / window).coerceIn(0f, 1f)
                } else if (exo.volume < 1f && remaining > window) {
                    // Recover if the user seeked away from the fade-out zone.
                    exo.volume = 1f
                }
            }
        }
    }

    /* ---------------- session lifecycle ---------------- */

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? =
        mediaSession

    /* ---------------- Android Auto / car browsing ---------------- */

    private fun rootItem(): MediaItem = MediaItem.Builder()
        .setMediaId(ROOT_ID)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle("آوا")
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .build()
        )
        .build()

    private fun categoryItem(mediaId: String): MediaItem = MediaItem.Builder()
        .setMediaId(mediaId)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(
                    when (mediaId) {
                        SONGS_ID -> "همهٔ آهنگ‌ها"
                        FAVORITES_ID -> "علاقه‌مندی‌ها"
                        else -> "آوا"
                    }
                )
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .build()
        )
        .build()

    private fun toMediaItem(track: NavaAudioTrack): MediaItem = MediaItem.Builder()
        .setMediaId("audio:${track.id}")
        .setUri(track.uri)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(track.title)
                .setArtist(track.artist)
                .setAlbumTitle(track.album)
                .setDurationMs(track.durationMs)
                .setArtworkUri(runCatching { track.artworkUri }.getOrNull()?.takeIf { it.toString().isNotBlank() })
                .setExtras(Bundle().apply { putString("genre", track.genre) })
                .setIsBrowsable(false)
                .setIsPlayable(true)
                .build()
        )
        .build()

    /** Applies pagination shared by the library folders and voice search. */
    private fun paged(
        items: List<NavaAudioTrack>,
        page: Int,
        pageSize: Int,
        params: LibraryParams?
    ): LibraryResult<ImmutableList<MediaItem>> {
        val from = (page.coerceAtLeast(0) * pageSize).coerceAtMost(items.size)
        val slice = items.subList(from, minOf(items.size, from + pageSize.coerceAtLeast(1)))
        val out = ArrayList<MediaItem>(slice.size)
        slice.forEach { out.add(toMediaItem(it)) }
        return LibraryResult.ofItemList(ImmutableList.copyOf(out), params)
    }

    private inner class LibraryCallback : MediaLibrarySession.Callback {

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<MediaItem>> =
            Futures.immediateFuture(LibraryResult.ofItem(rootItem(), params))

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val item = when (mediaId) {
                ROOT_ID, SONGS_ID, FAVORITES_ID -> categoryItem(mediaId)
                else -> null
            }
            return Futures.immediateFuture(
                if (item != null) {
                    LibraryResult.ofItem(item, null)
                } else {
                    LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
                }
            )
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            if (parentId == ROOT_ID) {
                val children = ImmutableList.of(categoryItem(SONGS_ID), categoryItem(FAVORITES_ID))
                return Futures.immediateFuture(LibraryResult.ofItemList(children, params))
            }
            if (parentId != SONGS_ID && parentId != FAVORITES_ID) {
                return Futures.immediateFuture(LibraryResult.ofError(SessionError.ERROR_BAD_VALUE))
            }
            val future = SettableFuture.create<LibraryResult<ImmutableList<MediaItem>>>()
            scope.launch {
                val result = runCatching {
                    val all = MediaStoreSource.loadAudio(this@PlaybackService)
                    val filtered = if (parentId == FAVORITES_ID) {
                        val favorites = store.favorites()
                        all.filter { it.id in favorites }
                    } else {
                        all
                    }
                    paged(filtered, page, pageSize, params)
                }
                future.set(
                    result.getOrElse {
                        LibraryResult.ofError(SessionError.ERROR_UNKNOWN, params)
                    }
                )
            }
            return future
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<Void>> =
            Futures.immediateFuture(LibraryResult.ofVoid(params))

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val future = SettableFuture.create<LibraryResult<ImmutableList<MediaItem>>>()
            scope.launch {
                val result = runCatching {
                    val q = query.trim()
                    val all = MediaStoreSource.loadAudio(this@PlaybackService)
                    val matches = if (q.isEmpty()) emptyList() else all.filter {
                        it.title.contains(q, ignoreCase = true) ||
                            it.artist.contains(q, ignoreCase = true) ||
                            it.album.contains(q, ignoreCase = true)
                    }
                    paged(matches, page, pageSize, params)
                }
                future.set(
                    result.getOrElse {
                        LibraryResult.ofError(SessionError.ERROR_UNKNOWN, params)
                    }
                )
            }
            return future
        }

        /** Turns a browsed item (mediaId only) into a playable item with its URI. */
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>
        ): ListenableFuture<List<MediaItem>> {
            val needsLookup = mediaItems.any {
                it.localConfiguration == null && it.mediaId.startsWith("audio:")
            }
            if (!needsLookup) return Futures.immediateFuture(mediaItems)
            val future = SettableFuture.create<List<MediaItem>>()
            scope.launch {
                val result = runCatching {
                    val byId = MediaStoreSource.loadAudio(this@PlaybackService)
                        .associateBy { "audio:${it.id}" }
                    mediaItems.map { item ->
                        if (item.localConfiguration != null) {
                            item
                        } else {
                            byId[item.mediaId]?.let { toMediaItem(it) } ?: item
                        }
                    }
                }
                future.set(result.getOrElse { mediaItems })
            }
            return future
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val current = mediaSession?.player
        if (current == null || !current.playWhenReady || current.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        crossfadeJob?.cancel()
        scope.cancel()
        EqualizerController.detach()
        abandonFocus()
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        player = null
        super.onDestroy()
    }

    private companion object {
        const val NOTIFICATION_ID = 1101
        const val ROOT_ID = "root"
        const val SONGS_ID = "songs"
        const val FAVORITES_ID = "favorites"
    }
}
