package ir.nava.player.ui.video

import android.graphics.Color as AndroidColor
import kotlinx.coroutines.withContext
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import ir.nava.player.R
import ir.nava.player.data.AccountApi
import ir.nava.player.data.AccountStore
import ir.nava.player.data.OnlineSubtitles
import ir.nava.player.ai.AiTranslator
import android.app.PictureInPictureParams
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Rational
import android.util.TypedValue
import android.view.PixelCopy
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import ir.nava.player.data.LibraryStore
import ir.nava.player.data.LinkEntry
import ir.nava.player.data.VideoItem
import ir.nava.player.security.AppLock
import ir.nava.player.ui.theme.NavaTheme
import ir.nava.player.util.formatDuration
import ir.nava.player.util.formatSpeed
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

class VideoPlayerActivity : ComponentActivity() {

    private lateinit var player: ExoPlayer
    private lateinit var playerView: PlayerView
    private lateinit var store: LibraryStore
    private var videoId: Long = -1L
    private var mediaUri: Uri = Uri.EMPTY
    private var mediaTitle: String = ""
    /** MIME type detected by the browser for a direct link (HLS, DASH, ...). */
    private var mediaMime: String? = null
    private val inPip = mutableStateOf(false)

    // Video queue: the list the user was browsing when they tapped a video.
    private data class QueueEntry(
        val uri: Uri,
        val title: String,
        val id: Long,
        val mime: String? = null
    )
    private val queue = ArrayList<QueueEntry>()
    private var queueIndex = 0
    /** Changes every time a new queue item is loaded, so the UI can reset. */
    internal val mediaVersion = mutableIntStateOf(0)
    internal val currentTitle = mutableStateOf("")
    internal val queueIndexState = mutableIntStateOf(0)
    internal val queueSizeState = mutableIntStateOf(1)
    internal val autoNext = mutableStateOf(true)

    // External subtitle state, read by the Compose UI.
    internal val subtitleUri = mutableStateOf<Uri?>(null)
    internal val subtitleCharset = mutableStateOf("UTF-8")
    internal val subtitleShift = mutableStateOf(0L)
    internal val subtitleSize = mutableStateOf(18f)
    internal val subtitleColor = mutableStateOf(AndroidColor.WHITE)
    internal val subtitleOn = mutableStateOf(false)

    // Playback extras.
    internal val nightMode = mutableStateOf(false)
    internal val boostDb = mutableStateOf(0)
    internal val backgroundPlay = mutableStateOf(true)
    internal val videoSkipMs = mutableStateOf(10_000)
    /** Saved position waiting for the user's resume/restart choice, or null. */
    internal val resumePromptMs = mutableStateOf<Long?>(null)

    private var enhancer: LoudnessEnhancer? = null
    private val workScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var syncCode: String? = null
    private var syncHost: Boolean = false
    private var syncJob: kotlinx.coroutines.Job? = null

    // Casting to a TV on the same Wi-Fi (DLNA / UPnP).
    internal data class CastUiState(
        val visible: Boolean = false,
        val busy: Boolean = false,
        val devices: List<DlnaDevice> = emptyList(),
        val activeName: String? = null,
        val message: String? = null
    )
    internal val castUi = mutableStateOf(CastUiState())
    private var castServer: LocalMediaServer? = null
    private var castDevice: DlnaDevice? = null

    /** Progress text shown next to the AI / online subtitle buttons. */
    internal val subtitleBusy = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val uriString = intent.getStringExtra(EXTRA_URI) ?: run {
            finish()
            return
        }
        mediaUri = Uri.parse(uriString)
        mediaTitle = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        videoId = intent.getLongExtra(EXTRA_ID, -1L)
        mediaMime = intent.getStringExtra(EXTRA_MIME)
        val uris = intent.getStringArrayListExtra(EXTRA_QUEUE_URIS)
        val titles = intent.getStringArrayListExtra(EXTRA_QUEUE_TITLES)
        val ids = intent.getLongArrayExtra(EXTRA_QUEUE_IDS)
        val mimes = intent.getStringArrayListExtra(EXTRA_QUEUE_MIMES)
        if (uris != null && titles != null && ids != null) {
            for (i in 0 until minOf(uris.size, titles.size, ids.size)) {
                queue.add(
                    QueueEntry(
                        uri = Uri.parse(uris[i]),
                        title = titles[i],
                        id = ids[i],
                        mime = mimes?.getOrNull(i)?.takeIf { it.isNotBlank() }
                    )
                )
            }
        }
        if (queue.isEmpty()) {
            queue.add(QueueEntry(Uri.parse(uriString), mediaTitle, videoId, mediaMime))
        }
        queueIndex = intent.getIntExtra(EXTRA_QUEUE_INDEX, 0).coerceIn(0, queue.lastIndex)
        mediaUri = queue[queueIndex].uri
        mediaTitle = queue[queueIndex].title
        videoId = queue[queueIndex].id
        mediaMime = queue[queueIndex].mime
        store = LibraryStore(this)

        nightMode.value = store.nightMode
        boostDb.value = store.videoBoostDb
        backgroundPlay.value = store.backgroundPlayback
        videoSkipMs.value = store.videoSkipMs
        autoNext.value = store.videoAutoNext

        player = ExoPlayer.Builder(this)
            .setRenderersFactory(ir.nava.player.playback.NavaRenderersFactory(this))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .build()

        // Jumping to the nearest keyframe avoids the long decoder flush that
        // used to make playback stutter after dragging the timeline.
        player.setSeekParameters(SeekParameters.CLOSEST_SYNC)

        // Loudness boost follows whatever audio session ExoPlayer opens.
        player.addAnalyticsListener(object : AnalyticsListener {
            override fun onAudioSessionIdChanged(
                eventTime: AnalyticsListener.EventTime,
                audioSessionId: Int
            ) {
                attachEnhancer(audioSessionId)
            }
        })

        // TextureView (set in the layout) keeps the picture visible while the
        // Compose layer zooms, rotates or mirrors it. A SurfaceView turned
        // black behind that layer, which was the "black screen" bug.
        playerView = layoutInflater.inflate(R.layout.view_video_player, null) as PlayerView
        playerView.apply {
            useController = false
            keepScreenOn = true
            subtitleView?.setStyle(captionStyle(subtitleColor.value))
            subtitleView?.setFixedTextSize(TypedValue.COMPLEX_UNIT_DIP, subtitleSize.value)
        }
        playerView.player = player

        prepareCurrent(forceStartOver = false)

        hideSystemBars()
        applyNightMode(nightMode.value)

        setContent {
            NavaTheme(
                themeMode = store.themeMode,
                accentId = store.accentId
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    VideoPlayerScreen(
                        activity = this,
                        player = player,
                        playerView = playerView,
                        title = currentTitle.value,
                        inPip = inPip.value,
                        onBack = { finish() },
                        onSavePosition = { position ->
                            if (videoId > 0) store.savePosition(videoId, position)
                        },
                        resumePromptMs = resumePromptMs.value,
                        onResumeChoice = { continuePlay, remember ->
                            chooseResume(continuePlay, remember)
                        },
                        onTogglePip = { enterPip() },
                        mediaVersion = mediaVersion.intValue,
                        queueIndex = queueIndexState.intValue,
                        queueSize = queueSizeState.intValue,
                        hasNext = hasNext(),
                        hasPrevious = hasPrevious(),
                        autoNext = autoNext.value,
                        onNext = { playQueueIndex(queueIndex + 1) },
                        onPrevious = { playQueueIndex(queueIndex - 1) },
                        onAutoNext = { value ->
                            autoNext.value = value
                            store.videoAutoNext = value
                        },
                        initialSpeed = store.videoSpeed,
                        cast = castUi.value
                    )
                }
            }
        }

        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) updatePipParams()
            }
        })

        // Synchronized watch room: the host streams his position, members follow it.
        val code = intent.getStringExtra(EXTRA_SYNC_CODE)?.takeIf { it.isNotBlank() }
        if (code != null) {
            syncCode = code
            syncHost = intent.getBooleanExtra(EXTRA_SYNC_HOST, false)
            startSync(code)
        }
    }

    /* ---------------- synchronized watch ---------------- */

    private fun startSync(code: String) {
        val account = AccountStore(this)
        val token = account.token.ifBlank { null }
        val guestKey = if (token == null) account.guestKey else ""
        syncJob?.cancel()
        syncJob = workScope.launch {
            var since = 0
            while (true) {
                if (syncHost) {
                    if (token == null) break
                    val updated = withContext(Dispatchers.IO) {
                        runCatching {
                            AccountApi.syncUpdate(
                                token = token,
                                code = code,
                                action = "state",
                                positionMs = player.currentPosition.coerceAtLeast(0L),
                                playing = player.playWhenReady
                            )
                        }
                    }
                    val err = (updated.exceptionOrNull() as? AccountApi.ApiError)?.code
                    if (err == "room_closed" || err == "room_not_found" || err == "unauthorized") break
                    if (updated.isSuccess) since = updated.getOrNull()?.version ?: since
                    delay(1000L)
                } else {
                    val res = withContext(Dispatchers.IO) {
                        runCatching {
                            AccountApi.syncState(token, code, since = since, wait = true, guestKey = guestKey)
                        }
                    }
                    val room = res.getOrNull()
                    val err = (res.exceptionOrNull() as? AccountApi.ApiError)?.code
                    if (err == "room_closed" || err == "room_not_found") {
                        runOnUiThread {
                            Toast.makeText(this@VideoPlayerActivity, "میزبان اتاق را بست.", Toast.LENGTH_SHORT).show()
                            finish()
                        }
                        break
                    }
                    if (room != null) {
                        since = room.version
                        // The server already moves the position forward for the
                        // time passed since the last update.
                        val want = room.positionMs.coerceAtLeast(0L)
                        val drift = want - player.currentPosition
                        if (kotlin.math.abs(drift) > 1500L) {
                            player.seekTo(want)
                        }
                        if (room.playing && !player.playWhenReady) {
                            player.play()
                        } else if (!room.playing && player.playWhenReady) {
                            player.pause()
                        }
                    }
                    delay(250L)
                }
            }
        }
    }

    /** Loads the queue item at [queueIndex] into the player. */
    private fun prepareCurrent(forceStartOver: Boolean) {
        currentTitle.value = mediaTitle
        queueIndexState.intValue = queueIndex
        queueSizeState.intValue = queue.size
        resumePromptMs.value = null

        // Restore the subtitle the user picked last time for this video; a
        // different video starts clean.
        val savedSub = if (videoId > 0) store.subtitleFor(videoId) else null
        subtitleUri.value = savedSub?.let { Uri.parse(it) }
        subtitleCharset.value = if (videoId > 0) store.subtitleCharsetFor(videoId) else "UTF-8"
        subtitleShift.value = 0L
        subtitleOn.value = savedSub != null

        buildMediaItem()
        if (videoId > 0) {
            store.lastVideoId = videoId
            val saved = store.positionFor(videoId)
            val resumeAt = if (saved > 3_000L) saved else 0L
            when {
                forceStartOver || resumeAt <= 0L -> player.playWhenReady = true
                store.videoResumeMode == LibraryStore.RESUME_ALWAYS -> {
                    player.seekTo(resumeAt)
                    player.playWhenReady = true
                }
                store.videoResumeMode == LibraryStore.RESUME_RESTART -> player.playWhenReady = true
                else -> {
                    player.playWhenReady = false
                    resumePromptMs.value = resumeAt
                }
            }
        } else {
            player.playWhenReady = true
        }
        player.setPlaybackSpeed(store.videoSpeed)
        playerView.resizeMode = store.videoResizeMode
        player.prepare()
        mediaVersion.intValue++
    }

    internal fun hasNext(): Boolean = queueIndex < queue.lastIndex
    internal fun hasPrevious(): Boolean = queueIndex > 0

    /**
     * Switches to another video in the queue. The current video's position is
     * saved first so returning to it later resumes where the user left off.
     * [auto] is true when the previous video simply finished.
     */
    internal fun playQueueIndex(newIndex: Int, auto: Boolean = false) {
        if (newIndex !in queue.indices || newIndex == queueIndex) return
        if (videoId > 0) {
            runCatching { store.savePosition(videoId, player.currentPosition) }
        }
        // The TV is showing the previous file; stop it before loading a new one.
        if (castDevice != null) stopCast() else stopCastServer()
        queueIndex = newIndex
        val entry = queue[queueIndex]
        mediaUri = entry.uri
        mediaTitle = entry.title
        videoId = entry.id
        mediaMime = entry.mime
        prepareCurrent(forceStartOver = auto)
    }

    internal fun setPlaybackSpeed(value: Float) {
        store.videoSpeed = value
        player.setPlaybackSpeed(value)
    }

    /** Remembers the aspect-ratio mode so every next video uses it too. */
    internal fun setVideoResizeMode(mode: Int) {
        store.videoResizeMode = mode
        playerView.resizeMode = mode
    }

    internal fun playNext(auto: Boolean = false) {
        if (hasNext()) playQueueIndex(queueIndex + 1, auto)
    }

    /** Applies the user's answer to the resume prompt and starts playback. */
    internal fun chooseResume(continuePlay: Boolean, remember: Boolean) {
        val target = resumePromptMs.value ?: 0L
        resumePromptMs.value = null
        if (remember) {
            store.videoResumeMode = if (continuePlay) {
                LibraryStore.RESUME_ALWAYS
            } else {
                LibraryStore.RESUME_RESTART
            }
        }
        if (continuePlay && target > 0L) player.seekTo(target)
        player.play()
    }

    /* ---------------- media + subtitles ---------------- */

    private fun buildMediaItem() {
        val builder = MediaItem.Builder()
            .setUri(mediaUri)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(mediaTitle).build())

        // Tell ExoPlayer the exact stream type for links that came from the
        // browser, so HLS/DASH links without a clear file extension still play.
        val mime = mediaMime ?: when (ir.nava.player.data.LinkEntry.detectKind(mediaUri.toString())) {
            ir.nava.player.data.LinkEntry.KIND_HLS -> MimeTypes.APPLICATION_M3U8
            ir.nava.player.data.LinkEntry.KIND_DASH -> MimeTypes.APPLICATION_MPD
            else -> null
        }
        if (mime != null) builder.setMimeType(mime)

        val external = currentSubtitleFile()
        if (external != null) {
            builder.setSubtitleConfigurations(
                listOf(
                    MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(external))
                        .setMimeType(MimeTypes.APPLICATION_SUBRIP)
                        .setLanguage("fa")
                        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                        .build()
                )
            )
        }
        player.setMediaItem(builder.build())
    }

    /** Re-encodes the picked subtitle with the current charset and delay. */
    private fun currentSubtitleFile(): File? {
        val uri = subtitleUri.value ?: return null
        return SubtitleTools.prepare(this, uri, subtitleCharset.value, subtitleShift.value)
    }

    /** Opens the video editor on the file being played. */
    internal fun openEditor() {
        val position = runCatching { player.currentPosition }.getOrDefault(0L)
        if (position > 0) {
            if (videoId > 0) store.savePosition(videoId, position)
        }
        runCatching {
            startActivity(
                ir.nava.player.ui.editor.VideoEditorActivity.intent(
                    context = this,
                    uri = mediaUri,
                    title = mediaTitle,
                    durationMs = runCatching { player.duration }.getOrDefault(0L)
                )
            )
        }
    }

    /** Turns a decoder error into one short sentence a person can act on. */
    internal fun friendlyPlaybackError(error: androidx.media3.common.PlaybackException): String {
        return when (error.errorCode) {
            androidx.media3.common.PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            androidx.media3.common.PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ->
                "این فرمت روی گوشی رمزگشا ندارد؛ نه سخت‌افزار و نه FFmpeg نتوانستند آن را بخوانند."

            androidx.media3.common.PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ->
                "رمزگشای این فایل باز نشد. ممکن است فایل خراب یا رمزگذاری‌شده باشد."

            androidx.media3.common.PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
            androidx.media3.common.PlaybackException.ERROR_CODE_IO_NO_PERMISSION ->
                "فایل پیدا نشد یا اجازهٔ خواندنش را نداریم."

            androidx.media3.common.PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            androidx.media3.common.PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            androidx.media3.common.PlaybackException.ERROR_CODE_IO_UNSPECIFIED ->
                "اتصال به لینک برقرار نشد؛ اینترنت و آدرس لینک را بررسی کن."

            androidx.media3.common.PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ->
                "سرور این لینک را نداد؛ ممکن است لینک منقضی یا محدود شده باشد."

            androidx.media3.common.PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED ->
                "اندروید اجازهٔ پخش این لینک http را نداد؛ نسخهٔ https را امتحان کن."

            androidx.media3.common.PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE ->
                "این آدرس فایل صوتی یا ویدیویی مستقیم نیست."

            androidx.media3.common.PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
            androidx.media3.common.PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED ->
                "فایل پخش HLS یا DASH خراب است یا پشتیبانی نمی‌شود."

            androidx.media3.common.PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ->
                "فایل خراب است یا کامل دانلود نشده."

            else -> "پخش این فایل با موتور داخلی ممکن نشد."
        }
    }

    /** Hands the file to whatever video player the user has installed. */
    internal fun openWithAnotherPlayer() {
        val mime = runCatching { contentResolver.getType(mediaUri) }.getOrNull()
            ?: "video/*"
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(mediaUri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "باز کردن با")
        runCatching { startActivity(chooser) }
            .onFailure {
                Toast.makeText(this, "برنامهٔ دیگری برای پخش ویدیو نصب نیست", Toast.LENGTH_LONG)
                    .show()
            }
    }

    /** Reloads the media item so a new or shifted subtitle takes effect. */    fun applySubtitle() {
        val position = player.currentPosition
        val wasPlaying = player.isPlaying
        buildMediaItem()
        player.seekTo(position)
        player.prepare()
        if (wasPlaying) player.play()
        subtitleOn.value = subtitleUri.value != null
    }

    fun setSubtitle(uri: Uri) {
        val file = SubtitleTools.prepare(this, uri, subtitleCharset.value, subtitleShift.value)
        if (file == null) {
            Toast.makeText(this, "این فایل زیرنویس خوانده نشد", Toast.LENGTH_SHORT).show()
            return
        }
        subtitleUri.value = uri
        subtitleOn.value = true
        if (videoId > 0) {
            store.setSubtitleFor(videoId, uri.toString())
            store.setSubtitleCharsetFor(videoId, subtitleCharset.value)
        }
        applySubtitle()
        Toast.makeText(this, "زیرنویس اضافه شد", Toast.LENGTH_SHORT).show()
    }

    fun clearSubtitle() {
        subtitleUri.value = null
        subtitleOn.value = false
        subtitleShift.value = 0L
        if (videoId > 0) store.setSubtitleFor(videoId, null)
        applySubtitle()
    }

    /** Translates the loaded subtitle with the user's AI key and reloads it. */
    fun translateSubtitleWithAi() {
        val source = subtitleUri.value ?: run {
            Toast.makeText(this, "اول یک فایل زیرنویس اضافه کن", Toast.LENGTH_SHORT).show()
            return
        }
        if (!AiTranslator.isConfigured(this)) {
            Toast.makeText(
                this,
                "کلید هوش مصنوعی را در تنظیمات ← هوش مصنوعی بگذار",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        if (subtitleBusy.value != null) return
        subtitleBusy.value = "در حال ترجمه…"
        workScope.launch {
            val target = store.aiTargetLanguage
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val text = SubtitleTools.readText(this@VideoPlayerActivity, source, subtitleCharset.value)
                        ?: error("فایل زیرنویس خوانده نشد")
                    val translated = AiTranslator.translateSrt(this@VideoPlayerActivity, text, target)
                    val dir = File(cacheDir, "subtitles").apply { mkdirs() }
                    val file = File(dir, "ai_${System.currentTimeMillis()}.srt")
                    file.writeText(translated, Charsets.UTF_8)
                    file
                }
            }
            subtitleBusy.value = null
            result.onSuccess { file ->
                subtitleShift.value = 0L
                subtitleUri.value = Uri.fromFile(file)
                subtitleOn.value = true
                if (videoId > 0) store.setSubtitleFor(videoId, subtitleUri.value.toString())
                applySubtitle()
                Toast.makeText(this@VideoPlayerActivity, "زیرنویس ترجمه شد", Toast.LENGTH_SHORT).show()
            }.onFailure { error ->
                Toast.makeText(
                    this@VideoPlayerActivity,
                    error.message ?: "ترجمه ناموفق بود",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    /** Searches SubSource/SubDL for this video and loads the chosen file. */
    fun searchOnlineSubtitles(
        query: String,
        onResults: (List<OnlineSubtitles.Result>) -> Unit
    ) {
        if (subtitleBusy.value != null) return
        subtitleBusy.value = "در حال جست‌وجو…"
        workScope.launch {
            val results = runCatching {
                OnlineSubtitles.search(this@VideoPlayerActivity, query, store.onlineSubLanguage)
            }.getOrDefault(emptyList())
            subtitleBusy.value = null
            if (results.isEmpty()) {
                Toast.makeText(
                    this@VideoPlayerActivity,
                    "زیرنویسی پیدا نشد یا کلید سرویس تنظیم نشده",
                    Toast.LENGTH_LONG
                ).show()
            } else {
                onResults(results)
            }
        }
    }

    fun loadOnlineSubtitle(result: OnlineSubtitles.Result) {
        if (subtitleBusy.value != null) return
        subtitleBusy.value = "در حال دانلود…"
        workScope.launch {
            val file = runCatching {
                OnlineSubtitles.download(this@VideoPlayerActivity, result)
            }.getOrNull()
            subtitleBusy.value = null
            if (file == null) {
                Toast.makeText(this@VideoPlayerActivity, "دانلود زیرنویس ناموفق بود", Toast.LENGTH_SHORT).show()
            } else {
                setSubtitle(Uri.fromFile(file))
            }
        }
    }

    fun setSubtitleCharset(name: String) {
        subtitleCharset.value = name
        if (videoId > 0) store.setSubtitleCharsetFor(videoId, name)
        if (subtitleUri.value != null) applySubtitle()
    }

    fun setSubtitleShift(ms: Long) {
        subtitleShift.value = ms
        if (subtitleUri.value != null) applySubtitle()
    }

    fun setSubtitleSize(size: Float) {
        subtitleSize.value = size
        playerView.subtitleView?.setFixedTextSize(TypedValue.COMPLEX_UNIT_DIP, size)
    }

    fun setSubtitleColor(color: Int) {
        subtitleColor.value = color
        playerView.subtitleView?.setStyle(captionStyle(color))
    }

    private fun captionStyle(color: Int) = CaptionStyleCompat(
        color,
        AndroidColor.TRANSPARENT,
        AndroidColor.TRANSPARENT,
        CaptionStyleCompat.EDGE_TYPE_OUTLINE,
        AndroidColor.BLACK,
        null
    )

    /* ---------------- audio boost + night mode ---------------- */

    private fun attachEnhancer(audioSessionId: Int) {
        enhancer?.release()
        enhancer = null
        if (audioSessionId == C.AUDIO_SESSION_ID_UNSET || audioSessionId <= 0) return
        val db = boostDb.value
        if (db <= 0) return
        enhancer = runCatching {
            LoudnessEnhancer(audioSessionId).apply {
                setTargetGain(db * 100)
                enabled = true
            }
        }.getOrNull()
    }

    fun setBoost(db: Int) {
        boostDb.value = db
        store.videoBoostDb = db
        val session = runCatching { player.audioSessionId }.getOrDefault(0)
        attachEnhancer(session)
    }

    fun setNightMode(enabled: Boolean) {
        nightMode.value = enabled
        store.nightMode = enabled
        applyNightMode(enabled)
    }

    private fun applyNightMode(enabled: Boolean) {
        val lp = window.attributes
        lp.screenBrightness = if (enabled) 0.35f else -1f
        window.attributes = lp
    }

    fun setBackgroundPlayback(enabled: Boolean) {
        backgroundPlay.value = enabled
        store.backgroundPlayback = enabled
    }

    fun setVideoSkip(ms: Int) {
        videoSkipMs.value = ms
        store.videoSkipMs = ms
    }

    /* ---------------- screenshot ---------------- */

    /**
     * Saves the frame at the current playback position. The clean frame is
     * pulled straight from the video file (full resolution, no controls or
     * black bars); only if that fails do we fall back to copying the screen.
     */
    fun captureFrame() {
        val uri = mediaUri
        if (uri == Uri.EMPTY) return
        val positionMs = if (::player.isInitialized) {
            player.currentPosition.coerceAtLeast(0L)
        } else {
            0L
        }
        Toast.makeText(this, "در حال گرفتن عکس…", Toast.LENGTH_SHORT).show()
        workScope.launch {
            val frame = withContext(Dispatchers.IO) { extractVideoFrame(uri, positionMs) }
            if (frame != null) {
                val saved = withContext(Dispatchers.IO) { saveBitmapToGallery(frame) }
                Toast.makeText(
                    this@VideoPlayerActivity,
                    if (saved) "عکس در گالری ذخیره شد" else "ذخیرهٔ عکس ناموفق بود",
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                captureWindowFrame()
            }
        }
    }

    /** Decodes the exact frame at [positionMs] out of the file itself. */
    private fun extractVideoFrame(uri: Uri, positionMs: Long): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(this, uri)
            retriever.getFrameAtTime(
                positionMs * 1000L,
                MediaMetadataRetriever.OPTION_CLOSEST
            )
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    /** Last-resort fallback: copy what is on screen right now. */
    private fun captureWindowFrame() {
        val view = window.decorView
        if (view.width <= 0 || view.height <= 0) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            Toast.makeText(this, "این قابلیت روی این نسخهٔ اندروید نیست", Toast.LENGTH_SHORT).show()
            return
        }
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        PixelCopy.request(window, bitmap, { result ->
            if (result == PixelCopy.SUCCESS) {
                val ok = saveBitmapToGallery(bitmap)
                Toast.makeText(
                    this,
                    if (ok) "عکس در گالری ذخیره شد" else "ذخیرهٔ عکس ناموفق بود",
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                Toast.makeText(this, "گرفتن عکس ناموفق بود", Toast.LENGTH_SHORT).show()
            }
        }, Handler(Looper.getMainLooper()))
    }

    private fun saveBitmapToGallery(bitmap: Bitmap): Boolean {
        val name = "nava_${System.currentTimeMillis()}.jpg"
        return runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Nava")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val target = contentResolver.insert(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
            ) ?: return@runCatching false
            contentResolver.openOutputStream(target)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                contentResolver.update(target, values, null, null)
            }
            true
        }.getOrDefault(false)
    }

    /* ---------------- window / lifecycle ---------------- */

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    private fun updatePipParams() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val size = player.videoSize
        val ratio = if (size.width > 0 && size.height > 0) {
            Rational(size.width, size.height)
        } else {
            Rational(16, 9)
        }
        val builder = PictureInPictureParams.Builder().setAspectRatio(ratio)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(player.isPlaying)
        }
        runCatching { setPictureInPictureParams(builder.build()) }
    }

    private fun enterPip() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val size = player.videoSize
        val ratio = if (size.width > 0 && size.height > 0) {
            Rational(size.width, size.height)
        } else {
            Rational(16, 9)
        }
        val params = PictureInPictureParams.Builder()
            .setAspectRatio(ratio)
            .build()
        runCatching { enterPictureInPictureMode(params) }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (player.isPlaying) enterPip()
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip.value = isInPictureInPictureMode
    }

    override fun onStop() {
        super.onStop()
        if (!store.backgroundPlayback) player.pause()
        if (videoId > 0) store.savePosition(videoId, player.currentPosition)
    }

    /* ---------------- cast to TV (DLNA on the local Wi-Fi) ---------------- */

    private fun startCastServer(): Int? {
        val existing = castServer
        if (existing != null && existing.port > 0) return existing.port
        val server = LocalMediaServer(this, mediaUri)
        val port = server.start() ?: return null
        castServer = server
        return port
    }

    private fun stopCastServer() {
        castServer?.stop()
        castServer = null
    }

    private fun castUrl(): String? {
        val ip = localWifiAddress() ?: return null
        val port = startCastServer() ?: return null
        return "http://$ip:$port/video"
    }

    internal fun openCastDialog() {
        castUi.value = CastUiState(
            visible = true,
            busy = true,
            activeName = castDevice?.name,
            message = null
        )
        workScope.launch {
            val url = withContext(Dispatchers.IO) { castUrl() }
            if (url == null) {
                castUi.value = castUi.value.copy(
                    visible = true,
                    busy = false,
                    message = "اتصال به Wi‑Fi لازم است تا تلویزیون پیدا شود."
                )
                return@launch
            }
            val found = DlnaCaster.discover(this@VideoPlayerActivity)
            castUi.value = castUi.value.copy(
                visible = true,
                busy = false,
                devices = found,
                message = if (found.isEmpty()) {
                    "تلویزیونی پیدا نشد. مطمئن شو گوشی و تلویزیون به یک Wi‑Fi وصل‌اند " +
                        "و تلویزیون روشن است."
                } else null
            )
        }
    }

    internal fun castTo(device: DlnaDevice) {
        castUi.value = castUi.value.copy(busy = true, message = null)
        workScope.launch {
            val url = withContext(Dispatchers.IO) { castUrl() }
            if (url == null) {
                castUi.value = castUi.value.copy(
                    busy = false,
                    message = "اتصال به Wi‑Fi برقرار نیست."
                )
                return@launch
            }
            val ok = DlnaCaster.play(device, url, currentTitle.value.ifBlank { mediaTitle })
            if (ok) {
                castDevice = device
                // The TV plays the video now; the phone's own player pauses.
                player.pause()
                castUi.value = castUi.value.copy(
                    busy = false,
                    activeName = device.name,
                    message = "ویدیو روی «${device.name}» در حال پخش است. گوشی را روشن نگه دار."
                )
            } else {
                castUi.value = castUi.value.copy(
                    busy = false,
                    message = "ارسال به «${device.name}» انجام نشد. تلویزیون را دوباره امتحان کن."
                )
            }
        }
    }

    internal fun stopCast() {
        val device = castDevice ?: return
        castDevice = null
        castUi.value = castUi.value.copy(activeName = null, message = "ارسال به تلویزیون متوقف شد.")
        Thread {
            runCatching { kotlinx.coroutines.runBlocking { DlnaCaster.stop(device) } }
        }.start()
        stopCastServer()
    }

    /** Opens the phone's own screen-cast / Smart View settings if available. */
    internal fun openScreenCast() {
        castUi.value = castUi.value.copy(visible = false)
        val opened = runCatching {
            startActivity(Intent(android.provider.Settings.ACTION_CAST_SETTINGS))
            true
        }.getOrDefault(false)
        if (!opened) {
            val fallback = runCatching {
                startActivity(
                    Intent(android.provider.Settings.ACTION_WIFI_SETTINGS)
                )
                true
            }.getOrDefault(false)
            if (!fallback) Toast.makeText(this, "بازتاب صفحه در این گوشی پیدا نشد", Toast.LENGTH_SHORT).show()
        }
    }

    internal fun dismissCastDialog() {
        castUi.value = castUi.value.copy(visible = false)
    }

    override fun onDestroy() {
        syncJob?.cancel()
        syncCode?.takeIf { it.isNotBlank() }?.let { roomCode ->
            val account = AccountStore(this)
            val token = account.token.ifBlank { null }
            val guestKey = if (token == null) account.guestKey else ""
            if (token != null || guestKey.isNotBlank()) {
                val close = syncHost
                Thread {
                    runCatching { AccountApi.syncLeave(token, roomCode, close = close, guestKey = guestKey) }
                }.start()
            }
            syncCode = null
        }
        workScope.coroutineContext.cancelChildren()
        castDevice?.let { device ->
            Thread {
                runCatching { kotlinx.coroutines.runBlocking { DlnaCaster.stop(device) } }
            }.start()
            castDevice = null
        }
        stopCastServer()
        enhancer?.release()
        enhancer = null
        playerView.player = null
        player.release()
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_URI = "extra_uri"
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_ID = "extra_id"
        private const val EXTRA_MIME = "extra_mime"
        private const val EXTRA_QUEUE_URIS = "extra_queue_uris"
        private const val EXTRA_QUEUE_TITLES = "extra_queue_titles"
        private const val EXTRA_QUEUE_IDS = "extra_queue_ids"
        private const val EXTRA_QUEUE_MIMES = "extra_queue_mimes"
        private const val EXTRA_QUEUE_INDEX = "extra_queue_index"
        private const val EXTRA_SYNC_CODE = "extra_sync_code"
        private const val EXTRA_SYNC_HOST = "extra_sync_host"
        private const val MAX_QUEUE = 200

        fun intent(
            context: Context,
            video: VideoItem,
            playlist: List<VideoItem> = emptyList()
        ): Intent =
            Intent(context, VideoPlayerActivity::class.java).apply {
                putExtra(EXTRA_URI, video.uri.toString())
                putExtra(EXTRA_TITLE, video.title)
                putExtra(EXTRA_ID, video.id)

                // Keep the list the user was browsing so "next video" follows
                // the same order. Very long lists are trimmed around the
                // current item to stay inside the Intent size limit.
                val source = playlist.ifEmpty { listOf(video) }
                var start = source.indexOfFirst { it.id == video.id }
                if (start < 0) start = 0
                val from = maxOf(0, minOf(start - MAX_QUEUE / 2, source.size - MAX_QUEUE))
                val slice = source.subList(from, minOf(source.size, from + MAX_QUEUE))
                val uris = ArrayList<String>(slice.size)
                val titles = ArrayList<String>(slice.size)
                val ids = LongArray(slice.size)
                slice.forEachIndexed { i, item ->
                    uris.add(item.uri.toString())
                    titles.add(item.title)
                    ids[i] = item.id
                }
                putStringArrayListExtra(EXTRA_QUEUE_URIS, uris)
                putStringArrayListExtra(EXTRA_QUEUE_TITLES, titles)
                putExtra(EXTRA_QUEUE_IDS, ids)
                putExtra(EXTRA_QUEUE_INDEX, (start - from).coerceIn(0, slice.lastIndex))
            }

        /** Opens a direct video link from the built-in browser. */
        fun intentForUrl(
            context: Context,
            url: String,
            title: String,
            mime: String? = null
        ): Intent =
            Intent(context, VideoPlayerActivity::class.java).apply {
                putExtra(EXTRA_URI, url)
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_ID, -1L)
                if (mime != null) putExtra(EXTRA_MIME, mime)
            }

        /** Opens a video inside a synchronized watch room. */
        fun intentForSync(
            context: Context,
            url: String,
            title: String,
            mime: String? = null,
            code: String,
            isHost: Boolean
        ): Intent = intentForUrl(context, url, title, mime).apply {
            putExtra(EXTRA_SYNC_CODE, code)
            putExtra(EXTRA_SYNC_HOST, isHost)
        }

        /**
         * Opens a list of internet video links in the normal video player.
         * They play back-to-back with the same next/previous and auto-next
         * controls as videos from the phone.
         */
        fun intentForUrls(
            context: Context,
            entries: List<LinkEntry>,
            startIndex: Int = 0
        ): Intent {
            if (entries.isEmpty()) return intentForUrl(context, "", "")
            val safeStart = startIndex.coerceIn(0, entries.lastIndex)
            val from = maxOf(0, minOf(safeStart - MAX_QUEUE / 2, entries.size - MAX_QUEUE))
            val slice = entries.subList(from, minOf(entries.size, from + MAX_QUEUE))
            val uris = ArrayList<String>(slice.size)
            val titles = ArrayList<String>(slice.size)
            val mimes = ArrayList<String>(slice.size)
            val ids = LongArray(slice.size)
            slice.forEachIndexed { i, entry ->
                uris.add(entry.url)
                titles.add(entry.title.ifBlank { LinkEntry.titleFor(entry.url) })
                mimes.add(entry.mime.orEmpty())
                ids[i] = -1L
            }
            val index = (safeStart - from).coerceIn(0, slice.lastIndex)
            return Intent(context, VideoPlayerActivity::class.java).apply {
                putExtra(EXTRA_URI, uris[index])
                putExtra(EXTRA_TITLE, titles[index])
                putExtra(EXTRA_ID, -1L)
                mimes[index].takeIf { it.isNotBlank() }?.let { putExtra(EXTRA_MIME, it) }
                putStringArrayListExtra(EXTRA_QUEUE_URIS, uris)
                putStringArrayListExtra(EXTRA_QUEUE_TITLES, titles)
                putStringArrayListExtra(EXTRA_QUEUE_MIMES, mimes)
                putExtra(EXTRA_QUEUE_IDS, ids)
                putExtra(EXTRA_QUEUE_INDEX, index)
            }
        }

        /** Plays any video URI, used after the editor saves a new file. */
        fun intentForUri(context: Context, uri: android.net.Uri, title: String): Intent =
            Intent(context, VideoPlayerActivity::class.java).apply {
                putExtra(EXTRA_URI, uri.toString())
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_ID, -1L)
            }
    }
}

private data class TrackOption(
    val group: Tracks.Group,
    val index: Int,
    val label: String
)

private data class VideoFacts(
    val resolution: String,
    val videoCodec: String,
    val frameRate: String,
    val videoBitrate: String,
    val audioCodec: String,
    val audioDetails: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VideoPlayerScreen(
    activity: VideoPlayerActivity,
    player: ExoPlayer,
    playerView: PlayerView,
    title: String,
    inPip: Boolean,
    onBack: () -> Unit,
    onSavePosition: (Long) -> Unit,
    resumePromptMs: Long?,
    onResumeChoice: (Boolean, Boolean) -> Unit,
    onTogglePip: () -> Unit,
    mediaVersion: Int,
    queueIndex: Int,
    queueSize: Int,
    hasNext: Boolean,
    hasPrevious: Boolean,
    autoNext: Boolean,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onAutoNext: (Boolean) -> Unit,
    initialSpeed: Float,
    cast: VideoPlayerActivity.CastUiState
) {
    val context = LocalContext.current
    val audioManager = remember {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val lock = remember { AppLock(context) }

    val accent = MaterialTheme.colorScheme.primary
    val accentSecondary = MaterialTheme.colorScheme.secondary

    var isPlaying by remember { mutableStateOf(player.isPlaying) }
    var ended by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(false) }
    // Position, duration and buffer are state objects read only in the draw
    // phase or in tiny leaf composables, so playback ticks never recompose
    // the whole player screen.
    val positionState = remember {
        mutableLongStateOf(player.currentPosition.coerceAtLeast(0L))
    }
    val durationState = remember { mutableLongStateOf(0L) }
    val bufferedState = remember { mutableLongStateOf(0L) }
    var controlsVisible by remember { mutableStateOf(true) }
    var locked by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(initialSpeed) }
    val currentSpeed by rememberUpdatedState(speed)
    var resizeMode by remember { mutableIntStateOf(playerView.resizeMode) }
    var showSettings by remember { mutableStateOf(false) }
    var showTracks by remember { mutableStateOf(false) }
    var showMore by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }
    var showUnlock by remember { mutableStateOf(false) }
    var onlineResults by remember { mutableStateOf<List<OnlineSubtitles.Result>>(emptyList()) }
    var showOnline by remember { mutableStateOf(false) }
    var unlockPin by remember { mutableStateOf("") }
    var unlockError by remember { mutableStateOf<String?>(null) }

    val feedbackState = remember { mutableStateOf<FeedbackMsg?>(null) }
    fun showFeedback(text: String) {
        feedbackState.value = FeedbackMsg(text, (feedbackState.value?.id ?: 0) + 1)
    }
    val dragPreviewState = remember { mutableStateOf<Long?>(null) }
    val seekDeltaState = remember { mutableIntStateOf(0) }
    val gestureModeState = remember { mutableIntStateOf(0) }
    val gesturePercentState = remember { mutableFloatStateOf(0f) }
    var scrubbing by remember { mutableStateOf(false) }
    var interactionTick by remember { mutableIntStateOf(0) }
    fun touchControls() { interactionTick++ }

    var playError by remember { mutableStateOf<String?>(null) }
    var textOptions by remember { mutableStateOf<List<TrackOption>>(emptyList()) }
    var audioOptions by remember { mutableStateOf<List<TrackOption>>(emptyList()) }
    var subtitleOff by remember { mutableStateOf(true) }
    var rotation by remember { mutableIntStateOf(0) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var zoomOffsetX by remember { mutableFloatStateOf(0f) }
    var zoomOffsetY by remember { mutableFloatStateOf(0f) }
    var rememberResume by remember { mutableStateOf(false) }
    var mirrorH by remember { mutableStateOf(false) }
    var mirrorV by remember { mutableStateOf(false) }
    var abStart by remember { mutableStateOf<Long?>(null) }
    var abEnd by remember { mutableStateOf<Long?>(null) }
    var repeatOne by remember { mutableStateOf(false) }
    var skipMs by remember { mutableIntStateOf(activity.videoSkipMs.value) }

    // Sleep timer: minutes to wait, seconds left, or stop at end of video.
    var sleepMinutes by remember { mutableIntStateOf(0) }
    var sleepGeneration by remember { mutableIntStateOf(0) }
    val sleepRemaining = remember { mutableIntStateOf(0) }
    val sleepAtEnd = remember { mutableStateOf(false) }

    fun togglePlayPause() {
        when {
            ended -> {
                ended = false
                player.seekTo(0L)
                player.play()
            }
            player.isPlaying -> player.pause()
            else -> player.play()
        }
        touchControls()
    }

    fun skipBy(deltaMs: Long) {
        val total = durationState.longValue
        val target = (player.currentPosition + deltaMs).let { next ->
            if (total > 0L) next.coerceIn(0L, total) else next.coerceAtLeast(0L)
        }
        player.seekTo(target)
        val secs = faDigits((kotlin.math.abs(deltaMs) / 1000L).toString())
        showFeedback(if (deltaMs < 0) "−$secs ثانیه" else "+$secs ثانیه")
        touchControls()
    }

    val subtitlePicker = androidx.activity.compose.rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            activity.setSubtitle(uri)
        }
    }

    fun cycleOrientation() {
        when (activity.requestedOrientation) {
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE -> {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                showFeedback("حالت عمودی")
            }
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT -> {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                showFeedback("چرخش خودکار")
            }
            else -> {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                showFeedback("حالت افقی")
            }
        }
        touchControls()
    }

    var startVolume by remember { mutableIntStateOf(0) }
    var maxVolume by remember { mutableIntStateOf(15) }
    var startBrightness by remember { mutableFloatStateOf(-1f) }
    var brightnessLevel by remember { mutableFloatStateOf(0.5f) }

    fun refreshTracks(tracks: Tracks) {
        val text = ArrayList<TrackOption>()
        val audio = ArrayList<TrackOption>()
        for (group in tracks.groups) {
            if (group.type == C.TRACK_TYPE_TEXT) {
                for (i in 0 until group.length) {
                    val format = group.getTrackFormat(i)
                    text.add(
                        TrackOption(
                            group, i,
                            format.label ?: format.language ?: "زیرنویس ${text.size + 1}"
                        )
                    )
                }
            } else if (group.type == C.TRACK_TYPE_AUDIO) {
                for (i in 0 until group.length) {
                    val format = group.getTrackFormat(i)
                    audio.add(
                        TrackOption(
                            group, i,
                            format.label ?: format.language ?: "صدا ${audio.size + 1}"
                        )
                    )
                }
            }
        }
        textOptions = text
        audioOptions = audio
        subtitleOff = text.isEmpty() || text.none { it.group.isTrackSelected(it.index) }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                // Pausing brings the controls back and keeps them on screen.
                if (!playing) controlsVisible = true
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                buffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_ENDED) {
                    when {
                        sleepAtEnd.value -> {
                            sleepAtEnd.value = false
                            showFeedback("تایمر خواب: پایان ویدیو")
                            // Stay on the last frame; dragging the bar back or
                            // tapping replay starts it again.
                            ended = true
                            controlsVisible = true
                        }
                        autoNext && activity.hasNext() -> {
                            // A tiny pause lets the last frame settle, then the
                            // next video in the browsed list starts by itself.
                            Handler(Looper.getMainLooper()).postDelayed(
                                { activity.playNext(auto = true) },
                                180
                            )
                        }
                        else -> {
                            // Stay on the last frame instead of jumping back to
                            // the start. Tap replay or drag the bar to the left
                            // to watch again.
                            ended = true
                            controlsVisible = true
                        }
                    }
                } else if (playbackState == Player.STATE_READY) {
                    ended = false
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                refreshTracks(tracks)
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                // Both the hardware and the FFmpeg decoder gave up on this
                // file. Say it in plain words and offer another player.
                playError = activity.friendlyPlaybackError(error)
            }
        }
        player.addListener(listener)
        refreshTracks(player.currentTracks)
        onDispose { player.removeListener(listener) }
    }

    LaunchedEffect(Unit) {
        while (true) {
            positionState.longValue = player.currentPosition.coerceAtLeast(0L)
            durationState.longValue = player.duration.coerceAtLeast(0L)
            bufferedState.longValue = player.bufferedPosition.coerceAtLeast(0L)
            delay(80)
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            if (player.isPlaying) onSavePosition(player.currentPosition)
            delay(5_000)
        }
    }

    LaunchedEffect(abStart, abEnd) {
        while (true) {
            val start = abStart
            val end = abEnd
            if (start != null && end != null && player.currentPosition >= end) {
                player.seekTo(start)
            }
            delay(200)
        }
    }

    // A different video was loaded by "next" / "previous" / auto-advance.
    LaunchedEffect(mediaVersion) {
        buffering = false
        playError = null
        showOnline = false
        showMore = false
        showInfo = false
        showSettings = false
        showTracks = false
        scrubbing = false
        ended = false
        positionState.longValue = 0L
        durationState.longValue = 0L
        bufferedState.longValue = 0L
        controlsVisible = true
    }

    LaunchedEffect(
        controlsVisible, isPlaying, locked, scrubbing,
        showSettings, showTracks, showMore, interactionTick
    ) {
        if (controlsVisible && isPlaying && !locked && !scrubbing &&
            !showSettings && !showTracks && !showMore
        ) {
            delay(3_500)
            controlsVisible = false
        }
    }

    LaunchedEffect(sleepMinutes, sleepGeneration) {
        if (sleepMinutes <= 0) {
            sleepRemaining.intValue = 0
            return@LaunchedEffect
        }
        sleepRemaining.intValue = sleepMinutes * 60
        while (sleepRemaining.intValue > 0) {
            delay(1_000)
            sleepRemaining.intValue -= 1
        }
        player.pause()
        showFeedback("تایمر خواب: پخش متوقف شد")
        sleepMinutes = 0
    }

    LaunchedEffect(repeatOne) {
        player.repeatMode = if (repeatOne) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }

    // Subtitle appearance follows the settings chosen in the sheet.
    SideEffect {
        playerView.subtitleView?.setFixedTextSize(
            TypedValue.COMPLEX_UNIT_DIP, activity.subtitleSize.value
        )
    }

    val rootFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        // Gives the remote control (Android TV) a focus target for D-pad keys.
        runCatching { rootFocus.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocus)
            .onPreviewKeyEvent { event ->
                if (locked) return@onPreviewKeyEvent false
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                        if (!controlsVisible) {
                            controlsVisible = true
                            touchControls()
                        } else {
                            togglePlayPause()
                        }
                        true
                    }
                    Key.DirectionLeft -> {
                        skipBy(-skipMs.toLong())
                        true
                    }
                    Key.DirectionRight -> {
                        skipBy(skipMs.toLong())
                        true
                    }
                    Key.DirectionUp, Key.DirectionDown -> {
                        if (!controlsVisible) {
                            controlsVisible = true
                            touchControls()
                        }
                        true
                    }
                    Key.MediaNext -> {
                        onNext()
                        true
                    }
                    Key.MediaPrevious -> {
                        onPrevious()
                        true
                    }
                    Key.MediaPlayPause, Key.MediaPlay, Key.MediaPause -> {
                        togglePlayPause()
                        true
                    }
                    else -> false
                }
            }
            .focusable()
    ) {
        AndroidView(
            factory = { playerView },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = zoom * if (mirrorH) -1f else 1f
                    scaleY = zoom * if (mirrorV) -1f else 1f
                    translationX = zoomOffsetX
                    translationY = zoomOffsetY
                    rotationZ = rotation.toFloat()
                }
        )

        // Night mode: amber wash over the picture, like a blue-light filter.
        if (activity.nightMode.value) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x33FF9E2C))
            )
        }

        if (!inPip) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(locked) {
                        if (locked) return@pointerInput
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            var zooming = false
                            do {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.count { it.pressed }
                                if (pressed >= 2) {
                                    if (!zooming) {
                                        zooming = true
                                        gestureModeState.intValue = 0
                                        dragPreviewState.value = null
                                        seekDeltaState.intValue = 0
                                    }
                                    val zoomChange = event.calculateZoom()
                                    val pan = event.calculatePan()
                                    val next = (zoom * zoomChange).coerceIn(1f, 4f)
                                    zoom = next
                                    if (next <= 1.001f) {
                                        zoomOffsetX = 0f
                                        zoomOffsetY = 0f
                                    } else {
                                        val limitX = size.width * (next - 1f) / 2f
                                        val limitY = size.height * (next - 1f) / 2f
                                        zoomOffsetX = (zoomOffsetX + pan.x)
                                            .coerceIn(-limitX, limitX)
                                        zoomOffsetY = (zoomOffsetY + pan.y)
                                            .coerceIn(-limitY, limitY)
                                    }
                                    event.changes.forEach { if (it.pressed) it.consume() }
                                } else if (zooming) {
                                    zooming = false
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    }
                    .pointerInput(locked) {
                        if (locked) return@pointerInput
                        coroutineScope {
                            var boosting = false
                            detectTapGestures(
                                onPress = {
                                    val boostJob = launch {
                                        delay(420)
                                        boosting = true
                                        player.setPlaybackSpeed(2f)
                                        showFeedback("پخش سریع ۲×")
                                    }
                                    tryAwaitRelease()
                                    boostJob.cancel()
                                    if (boosting) {
                                        boosting = false
                                        player.setPlaybackSpeed(currentSpeed)
                                    }
                                },
                                onTap = {
                                    controlsVisible = !controlsVisible
                                    if (controlsVisible) touchControls()
                                },
                                onDoubleTap = { offset ->
                                    when {
                                        offset.x < size.width / 3f -> skipBy(-skipMs.toLong())
                                        offset.x > size.width * 2f / 3f -> skipBy(skipMs.toLong())
                                        else -> togglePlayPause()
                                    }
                                }
                            )
                        }
                    }
                    .pointerInput(locked) {
                        if (locked) return@pointerInput
                        var totalX = 0f
                        var totalY = 0f
                        var startPos = 0L
                        var startX = 0f
                        var preview = 0L
                        detectDragGestures(
                            onDragStart = { offset ->
                                gestureModeState.intValue = 0
                                totalX = 0f
                                totalY = 0f
                                startPos = player.currentPosition
                                startX = offset.x
                                startVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                    .coerceAtLeast(1)
                                startBrightness = activity.window.attributes.screenBrightness
                                brightnessLevel = if (startBrightness < 0f) 0.6f else startBrightness
                                preview = startPos
                                dragPreviewState.value = startPos
                                seekDeltaState.intValue = 0
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                totalX += dragAmount.x
                                totalY += dragAmount.y
                                if (gestureModeState.intValue == 0) {
                                    if (abs(totalX) > 24f || abs(totalY) > 24f) {
                                        gestureModeState.intValue = when {
                                            abs(totalX) > abs(totalY) -> 1
                                            startX < size.width / 2f -> 2
                                            else -> 3
                                        }
                                    }
                                }
                                when (gestureModeState.intValue) {
                                    1 -> {
                                        val delta = (totalX / size.width * 90_000).toLong()
                                        preview = (startPos + delta).coerceIn(
                                            0L,
                                            durationState.longValue.coerceAtLeast(0L)
                                        )
                                        dragPreviewState.value = preview
                                        seekDeltaState.intValue = (preview - startPos).toInt()
                                    }
                                    2 -> {
                                        val next = (brightnessLevel - totalY / size.height * 1.2f)
                                            .coerceIn(0.05f, 1f)
                                        brightnessLevel = next
                                        val lp = activity.window.attributes
                                        lp.screenBrightness = next
                                        activity.window.attributes = lp
                                        gesturePercentState.floatValue = next
                                    }
                                    3 -> {
                                        val next = (startVolume -
                                            (totalY / size.height * maxVolume * 1.5f).roundToInt())
                                            .coerceIn(0, maxVolume)
                                        audioManager.setStreamVolume(
                                            AudioManager.STREAM_MUSIC, next, 0
                                        )
                                        gesturePercentState.floatValue =
                                            next.toFloat() / maxVolume.coerceAtLeast(1)
                                    }
                                }
                            },
                            onDragEnd = {
                                if (gestureModeState.intValue == 1) player.seekTo(preview)
                                gestureModeState.intValue = 0
                                dragPreviewState.value = null
                                seekDeltaState.intValue = 0
                            },
                            onDragCancel = {
                                gestureModeState.intValue = 0
                                dragPreviewState.value = null
                                seekDeltaState.intValue = 0
                            }
                        )
                    }
            )

            GestureHud(
                mode = gestureModeState,
                percent = gesturePercentState,
                previewMs = dragPreviewState,
                deltaMs = seekDeltaState,
                durationMs = durationState,
                accent = accent
            )

            if (buffering) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(62.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(38.dp)
                    )
                }
            }

            // Soft scrim behind the controls, fades with them.
            AnimatedVisibility(
                visible = controlsVisible && !locked,
                enter = fadeIn(tween(240)),
                exit = fadeOut(tween(180))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.62f),
                                    Color.Transparent,
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.78f)
                                )
                            )
                        )
                )
            }

            // Top bar: back, title, rotate, lock, PIP.
            AnimatedVisibility(
                visible = controlsVisible && !locked,
                enter = fadeIn(tween(220)) + slideInVertically(tween(260)) { -it / 4 },
                exit = fadeOut(tween(160)) + slideOutVertically(tween(200)) { -it / 4 },
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompactIconButton(
                        icon = Icons.Filled.ArrowForward,
                        contentDescription = "بازگشت",
                        onClick = onBack
                    )
                    Text(
                        text = title,
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp)
                    )
                    if (queueSize > 1) {
                        Text(
                            text = "${faDigits((queueIndex + 1).toString())} از ${faDigits(queueSize.toString())}",
                            color = Color.White.copy(alpha = 0.75f),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                    CompactIconButton(
                        icon = Icons.Filled.ScreenRotation,
                        contentDescription = "چرخش صفحه",
                        onClick = { cycleOrientation() }
                    )
                    CompactIconButton(
                        icon = Icons.Filled.Lock,
                        contentDescription = "قفل کودک",
                        onClick = {
                            if (lock.hasPin) {
                                locked = true
                                controlsVisible = false
                                showFeedback("قفل کودک فعال شد")
                            } else {
                                showFeedback("اول در تنظیمات امنیت رمز بگذار")
                            }
                        }
                    )
                    CompactIconButton(
                        icon = Icons.Filled.PictureInPictureAlt,
                        contentDescription = "تصویر در تصویر",
                        onClick = {
                            touchControls()
                            onTogglePip()
                        }
                    )
                }
            }

            // Center: rewind, play/pause (or replay), forward.
            AnimatedVisibility(
                visible = controlsVisible && !locked,
                enter = fadeIn(tween(180)) + scaleIn(tween(220), initialScale = 0.88f),
                exit = fadeOut(tween(140)) + scaleOut(tween(160), targetScale = 0.9f),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                            .clickable(enabled = hasPrevious) {
                                touchControls()
                                onPrevious()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipPrevious,
                            contentDescription = "ویدیوی قبلی",
                            tint = Color.White.copy(alpha = if (hasPrevious) 1f else 0.3f),
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                            .clickable { skipBy(-skipMs.toLong()) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FastRewind,
                            contentDescription = "عقب",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.4f))
                            .padding(4.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(listOf(accent, accentSecondary))
                            )
                            .clickable { togglePlayPause() },
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedContent(
                            targetState = when {
                                ended -> 2
                                isPlaying -> 1
                                else -> 0
                            },
                            transitionSpec = {
                                (fadeIn(tween(140)) + scaleIn(tween(160), initialScale = 0.75f))
                                    .togetherWith(
                                        fadeOut(tween(110)) + scaleOut(tween(130), targetScale = 0.75f)
                                    )
                            },
                            label = "playPause"
                        ) { state ->
                            Icon(
                                imageVector = when (state) {
                                    1 -> Icons.Filled.Pause
                                    2 -> Icons.Filled.Replay
                                    else -> Icons.Filled.PlayArrow
                                },
                                contentDescription = when (state) {
                                    1 -> "توقف"
                                    2 -> "پخش دوباره"
                                    else -> "پخش"
                                },
                                tint = Color.White,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                            .clickable { skipBy(skipMs.toLong()) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FastForward,
                            contentDescription = "جلو",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f))
                            .clickable(enabled = hasNext) {
                                touchControls()
                                onNext()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SkipNext,
                            contentDescription = "ویدیوی بعدی",
                            tint = Color.White.copy(alpha = if (hasNext) 1f else 0.3f),
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
            }

            // Bottom: one slim timeline row + one compact action row.
            AnimatedVisibility(
                visible = controlsVisible && !locked,
                enter = fadeIn(tween(220)) + slideInVertically(tween(280)) { it / 3 },
                exit = fadeOut(tween(160)) + slideOutVertically(tween(220)) { it / 3 },
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 10.dp)
                        .padding(bottom = 2.dp)
                ) {
                    PlayerTimeline(
                        positionMs = positionState,
                        bufferedMs = bufferedState,
                        durationMs = durationState,
                        accent = accent,
                        accentSecondary = accentSecondary,
                        onScrubChanged = { active ->
                            scrubbing = active
                            if (active) touchControls()
                        },
                        onSeek = { target ->
                            player.seekTo(target)
                            touchControls()
                        }
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CompactIconButton(
                            icon = Icons.Filled.Subtitles,
                            contentDescription = "زیرنویس",
                            tint = if (!subtitleOff || activity.subtitleOn.value) accent else Color.White,
                            onClick = { showTracks = true }
                        )
                        Box(
                            modifier = Modifier
                                .padding(start = 2.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White.copy(alpha = 0.10f))
                                .clickable {
                                    touchControls()
                                    showSettings = true
                                }
                                .padding(horizontal = 9.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = formatSpeed(speed),
                                color = if (speed != 1f) accent else Color.White,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        CompactIconButton(
                            icon = Icons.Filled.CameraAlt,
                            contentDescription = "عکس از فریم",
                            onClick = {
                                touchControls()
                                activity.captureFrame()
                            }
                        )
                        CompactIconButton(
                            icon = Icons.Filled.Edit,
                            contentDescription = "ویرایش ویدیو",
                            onClick = {
                                touchControls()
                                activity.openEditor()
                            }
                        )
                        CompactIconButton(
                            icon = Icons.Filled.Repeat,
                            contentDescription = "تکرار A-B",
                            tint = if (abStart != null) accent else Color.White,
                            onClick = {
                                val start = abStart
                                when {
                                    start == null -> {
                                        abStart = player.currentPosition
                                        abEnd = null
                                        showFeedback("نقطه A ثبت شد")
                                    }
                                    abEnd == null -> {
                                        val end = player.currentPosition
                                        if (end > start + 1_000L) {
                                            abEnd = end
                                            showFeedback("تکرار A-B فعال شد")
                                        } else {
                                            abStart = null
                                            showFeedback("بازه خیلی کوتاه بود")
                                        }
                                    }
                                    else -> {
                                        abStart = null
                                        abEnd = null
                                        showFeedback("تکرار A-B خاموش شد")
                                    }
                                }
                                touchControls()
                            }
                        )
                        if (repeatOne) {
                            CompactIconButton(
                                icon = Icons.Filled.RepeatOne,
                                contentDescription = "تکرار ویدیو",
                                tint = accent,
                                onClick = {
                                    repeatOne = false
                                    showFeedback("تکرار ویدیو خاموش شد")
                                    touchControls()
                                }
                            )
                        }
                        if (activity.nightMode.value) {
                            Icon(
                                imageVector = Icons.Filled.NightsStay,
                                contentDescription = "حالت شب",
                                tint = Color(0xFFFFB74D),
                                modifier = Modifier
                                    .padding(horizontal = 6.dp)
                                    .size(18.dp)
                            )
                        }
                        SleepBadge(
                            remainingSeconds = sleepRemaining,
                            atEnd = sleepAtEnd,
                            accent = accent,
                            modifier = Modifier.padding(start = 6.dp)
                        )
                        Spacer(Modifier.weight(1f))
                        CompactIconButton(
                            icon = Icons.Filled.MoreVert,
                            contentDescription = "امکانات بیشتر",
                            onClick = {
                                showMore = true
                                touchControls()
                            }
                        )
                    }
                }
            }

            if (locked) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 16.dp)
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.5f))
                        .clickable {
                            unlockPin = ""
                            unlockError = null
                            showUnlock = true
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.LockOpen,
                        contentDescription = "باز کردن قفل",
                        tint = Color.White.copy(alpha = 0.85f)
                    )
                }
            }

            FeedbackPill(
                feedback = feedbackState,
                modifier = Modifier.align(Alignment.Center)
            )
        }
    }

    val resumeAt = resumePromptMs
    if (resumeAt != null && resumeAt > 0L) {
        AlertDialog(
            onDismissRequest = { onResumeChoice(false, false) },
            title = { Text("ادامه از آخرین لحظه؟") },
            text = {
                Column {
                    Text(
                        "این ویدیو قبلاً تا ${formatDuration(resumeAt)} دیده شده. " +
                            "از همان‌جا ادامه بدی یا از اول شروع کنی؟"
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { rememberResume = !rememberResume }
                            .padding(vertical = 2.dp)
                    ) {
                        Checkbox(
                            checked = rememberResume,
                            onCheckedChange = { rememberResume = it }
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "انتخابم را یادت باشه، دیگر نپرس",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { onResumeChoice(true, rememberResume) }) {
                    Text("ادامه از ${formatDuration(resumeAt)}")
                }
            },
            dismissButton = {
                TextButton(onClick = { onResumeChoice(false, rememberResume) }) {
                    Text("شروع از اول")
                }
            }
        )
    }

    if (showMore) {
        VideoPlayerMoreSheet(
            accent = accent,
            sleepMinutes = sleepMinutes,
            sleepRemaining = sleepRemaining.intValue,
            sleepAtEnd = sleepAtEnd.value,
            onPickSleep = { minutes, atEnd ->
                sleepAtEnd.value = atEnd
                sleepMinutes = if (atEnd) 0 else minutes
                sleepGeneration++
                if (atEnd && repeatOne) {
                    repeatOne = false
                }
                showFeedback(
                    when {
                        atEnd -> "تایمر خواب: پایان ویدیو"
                        minutes > 0 -> "تایمر خواب: ${faDigits(minutes.toString())} دقیقه"
                        else -> "تایمر خواب خاموش شد"
                    }
                )
            },
            repeatOne = repeatOne,
            onRepeatOne = { value ->
                repeatOne = value
                showFeedback(if (value) "تکرار همین ویدیو" else "تکرار خاموش شد")
            },
            autoNext = autoNext,
            onAutoNext = { value ->
                onAutoNext(value)
                showFeedback(if (value) "ویدیوی بعدی خودکار پخش می‌شود" else "پخش خودکار خاموش شد")
            },
            queueIndex = queueIndex,
            queueSize = queueSize,
            skipMs = skipMs,
            onSkipMs = { value ->
                skipMs = value
                activity.setVideoSkip(value)
                showFeedback("پرش زمانی: ${faDigits((value / 1000).toString())} ثانیه")
            },
            speed = speed,
            onSpeed = { option ->
                speed = option
                activity.setPlaybackSpeed(option)
            },
            mirrorH = mirrorH,
            mirrorV = mirrorV,
            onMirrorH = { value ->
                mirrorH = value
                showFeedback(if (value) "قرینهٔ افقی روشن شد" else "قرینهٔ افقی خاموش شد")
            },
            onMirrorV = { value ->
                mirrorV = value
                showFeedback(if (value) "قرینهٔ عمودی روشن شد" else "قرینهٔ عمودی خاموش شد")
            },
            rotation = rotation,
            onRotation = { value ->
                rotation = value
                showFeedback("چرخش تصویر: ${faDigits(value.toString())} درجه")
            },
            resizeMode = resizeMode,
            onResizeMode = { mode ->
                resizeMode = mode
                activity.setVideoResizeMode(mode)
                showFeedback(
                    when (mode) {
                        AspectRatioFrameLayout.RESIZE_MODE_FILL -> "نسبت تصویر: پر کردن"
                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "نسبت تصویر: برش"
                        else -> "نسبت تصویر: اصلی"
                    }
                )
            },
            zoom = zoom,
            onZoom = { value ->
                zoom = value
                zoomOffsetX = 0f
                zoomOffsetY = 0f
                showFeedback("بزرگ‌نمایی: ${formatSpeed(value)}")
            },
            onResetPicture = {
                mirrorH = false
                mirrorV = false
                zoom = 1f
                zoomOffsetX = 0f
                zoomOffsetY = 0f
                rotation = 0
                showFeedback("تصویر بازنشانی شد")
            },
            onCapture = {
                showMore = false
                activity.captureFrame()
            },
            onInfo = {
                showMore = false
                showInfo = true
            },
            onPip = {
                showMore = false
                onTogglePip()
            },
            onEditor = {
                showMore = false
                activity.openEditor()
            },
            onOpenWith = {
                showMore = false
                activity.openWithAnotherPlayer()
            },
            onOpenSettings = {
                showMore = false
                showSettings = true
            },
            castActiveName = cast.activeName,
            onCast = {
                showMore = false
                activity.openCastDialog()
            },
            onScreenCast = {
                showMore = false
                activity.openScreenCast()
            },
            onDismiss = { showMore = false }
        )
    }

    if (cast.visible) {
        AlertDialog(
            onDismissRequest = { activity.dismissCastDialog() },
            title = { Text("ارسال به تلویزیون") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (cast.activeName != null) {
                        Text(
                            "در حال پخش روی «${cast.activeName}»",
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (cast.busy) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("در حال جست‌وجوی تلویزیون‌ها…")
                        }
                    }
                    cast.devices.forEach { device ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(enabled = !cast.busy) { activity.castTo(device) }
                                .padding(vertical = 10.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Tv,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = device.name,
                                modifier = Modifier.weight(1f)
                            )
                            if (device.name == cast.activeName) {
                                Text("✓")
                            }
                        }
                    }
                    cast.message?.let { text ->
                        Text(
                            text = text,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                if (cast.activeName != null) {
                    TextButton(onClick = { activity.stopCast() }) { Text("توقف ارسال") }
                } else {
                    TextButton(onClick = { activity.dismissCastDialog() }) { Text("بستن") }
                }
            },
            dismissButton = {
                TextButton(onClick = { activity.openScreenCast() }) { Text("بازتاب صفحه") }
            }
        )
    }

    /* ---------------- sheets ---------------- */

    if (showSettings) {
        ModalBottomSheet(
            onDismissRequest = { showSettings = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Color(0xFF1A1F2A)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 620.dp)
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 32.dp)
            ) {
                Text(
                    text = "تنظیمات پخش",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White
                )
                Spacer(Modifier.height(14.dp))
                SheetLabel("سرعت")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f, 3f)) { option ->
                        FilterChip(
                            selected = speed == option,
                            onClick = {
                                speed = option
                                activity.setPlaybackSpeed(option)
                            },
                            label = { Text("${option}×") }
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
                SheetLabel("نسبت تصویر")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        AspectRatioFrameLayout.RESIZE_MODE_FIT to "اصلی",
                        AspectRatioFrameLayout.RESIZE_MODE_FILL to "پر کردن",
                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM to "برش"
                    ).forEach { (mode, label) ->
                        FilterChip(
                            selected = resizeMode == mode,
                            onClick = {
                                resizeMode = mode
                                activity.setVideoResizeMode(mode)
                            },
                            label = { Text(label) }
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
                SheetLabel("بزرگ‌نمایی تصویر")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf(1f, 1.25f, 1.5f, 2f)) { option ->
                        FilterChip(
                            selected = zoom == option,
                            onClick = {
                                zoom = option
                                zoomOffsetX = 0f
                                zoomOffsetY = 0f
                            },
                            label = { Text("${option}×") }
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
                SheetLabel("چرخش تصویر")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0, 90, 180, 270).forEach { option ->
                        FilterChip(
                            selected = rotation == option,
                            onClick = { rotation = option },
                            label = { Text("$option°") }
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))
                SheetDivider()
                Spacer(Modifier.height(14.dp))
                SheetLabel("زیرنویس")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = false,
                        onClick = {
                            subtitlePicker.launch(
                                arrayOf(
                                    "application/x-subrip",
                                    "text/plain",
                                    "text/vtt",
                                    "text/x-ssa",
                                    "*/*"
                                )
                            )
                        },
                        label = { Text("انتخاب فایل زیرنویس") }
                    )
                    if (activity.subtitleUri.value != null) {
                        FilterChip(
                            selected = false,
                            onClick = { activity.clearSubtitle() },
                            label = { Text("حذف") }
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = false,
                        onClick = {
                            activity.searchOnlineSubtitles(title) {
                                onlineResults = it
                                showOnline = true
                            }
                        },
                        label = { Text("زیرنویس آنلاین") }
                    )
                    if (activity.subtitleUri.value != null) {
                        FilterChip(
                            selected = false,
                            onClick = { activity.translateSubtitleWithAi() },
                            label = { Text("ترجمه با هوش مصنوعی") }
                        )
                    }
                }
                activity.subtitleBusy.value?.let { busy ->
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = busy,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFA78BFA)
                    )
                }
                if (activity.subtitleUri.value != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "فایل انتخاب‌شده برای این ویدیو یادآوری می‌شود.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.55f)
                    )
                    Spacer(Modifier.height(10.dp))
                    SheetLabel("انکودینگ متن")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(SubtitleTools.charsets) { (value, label) ->
                            FilterChip(
                                selected = activity.subtitleCharset.value == value,
                                onClick = { activity.setSubtitleCharset(value) },
                                label = { Text(label) }
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    SheetLabel("تأخیر زیرنویس")
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(-500L, -200L, -100L, 100L, 200L, 500L).forEach { delta ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    val next = (activity.subtitleShift.value + delta)
                                        .coerceIn(-30_000L, 30_000L)
                                    activity.setSubtitleShift(next)
                                },
                                label = {
                                    Text(if (delta > 0) "+${delta / 100}" else "${delta / 100}")
                                }
                            )
                        }
                        Text(
                            text = "جاری: ${activity.subtitleShift.value / 100}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFA78BFA)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    SheetLabel("اندازهٔ زیرنویس")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(14f to "کوچک", 18f to "متوسط", 22f to "بزرگ", 26f to "خیلی بزرگ")
                            .forEach { (size, label) ->
                                FilterChip(
                                    selected = activity.subtitleSize.value == size,
                                    onClick = { activity.setSubtitleSize(size) },
                                    label = { Text(label) }
                                )
                            }
                    }
                    Spacer(Modifier.height(10.dp))
                    SheetLabel("رنگ زیرنویس")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            AndroidColor.WHITE to "سفید",
                            AndroidColor.YELLOW to "زرد",
                            AndroidColor.parseColor("#2DD4BF") to "فیروزه‌ای"
                        ).forEach { (color, label) ->
                            FilterChip(
                                selected = activity.subtitleColor.value == color,
                                onClick = { activity.setSubtitleColor(color) },
                                label = { Text(label) }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))
                SheetDivider()
                Spacer(Modifier.height(14.dp))
                SheetLabel("صدا")
                if (audioOptions.size <= 1) {
                    Text(
                        text = "این ویدیو یک ترک صدا دارد.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.6f)
                    )
                } else {
                    audioOptions.forEach { option ->
                        val selected = option.group.isTrackSelected(option.index)
                        TrackRowItem(
                            label = option.label,
                            selected = selected,
                            onClick = {
                                val params = player.trackSelectionParameters.buildUpon()
                                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                                    .setOverrideForType(
                                        TrackSelectionOverride(
                                            option.group.mediaTrackGroup,
                                            option.index
                                        )
                                    )
                                player.trackSelectionParameters = params.build()
                                showSettings = false
                            }
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                SheetLabel("تقویت صدا")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "خاموش", 3 to "+۳", 6 to "+۶", 10 to "+۱۰").forEach { (db, label) ->
                        FilterChip(
                            selected = activity.boostDb.value == db,
                            onClick = { activity.setBoost(db) },
                            label = { Text(label) }
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))
                SheetDivider()
                Spacer(Modifier.height(10.dp))
                ToggleRow(
                    icon = Icons.Filled.NightsStay,
                    title = "حالت شب",
                    subtitle = "نور کم و فیلتر نور آبی برای تماشا در تاریکی",
                    checked = activity.nightMode.value,
                    onCheckedChange = { activity.setNightMode(it) }
                )
                ToggleRow(
                    icon = Icons.Filled.MusicNote,
                    title = "پخش در پس‌زمینه",
                    subtitle = "اگر از برنامه بیرون بروی، صدا ادامه پیدا می‌کند",
                    checked = activity.backgroundPlay.value,
                    onCheckedChange = { activity.setBackgroundPlayback(it) }
                )

                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = false,
                        onClick = {
                            showSettings = false
                            onTogglePip()
                        },
                        label = { Text("تصویر در تصویر") }
                    )
                    FilterChip(
                        selected = false,
                        onClick = {
                            activity.captureFrame()
                            showSettings = false
                        },
                        label = { Text("عکس از فریم") }
                    )
                    FilterChip(
                        selected = false,
                        onClick = { showInfo = true },
                        label = { Text("اطلاعات ویدیو") }
                    )
                    FilterChip(
                        selected = false,
                        onClick = {
                            showSettings = false
                            activity.openEditor()
                        },
                        label = { Text("ویرایش ویدیو") }
                    )
                }

                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "تکرار بازه A-B",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                        Text(
                            text = when {
                                abStart == null -> "در پخش، دکمهٔ تکرار را بزن تا نقطه A ثبت شود."
                                abEnd == null -> "نقطه A ثبت شد؛ برای ثبت نقطه B دوباره بزن."
                                else -> "تکرار بین ${formatDuration(abStart!!)} و ${formatDuration(abEnd!!)}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.6f)
                        )
                    }
                    if (abStart != null) {
                        Text(
                            text = "خاموش",
                            color = Color(0xFF2DD4BF),
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    abStart = null
                                    abEnd = null
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }

    if (showTracks) {
        ModalBottomSheet(
            onDismissRequest = { showTracks = false },
            sheetState = rememberModalBottomSheetState(),
            containerColor = Color(0xFF1A1F2A)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 32.dp)
            ) {
                Text(
                    text = "زیرنویس",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White
                )
                Spacer(Modifier.height(8.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = false,
                        onClick = {
                            showTracks = false
                            subtitlePicker.launch(
                                arrayOf(
                                    "application/x-subrip",
                                    "text/plain",
                                    "text/vtt",
                                    "text/x-ssa",
                                    "*/*"
                                )
                            )
                        },
                        label = { Text("افزودن زیرنویس از فایل") }
                    )
                }
                Spacer(Modifier.height(10.dp))

                if (textOptions.isEmpty() && activity.subtitleUri.value == null) {
                    Text(
                        text = "زیرنویسی داخل فایل نیست. با دکمهٔ بالا یک فایل .srt یا .vtt از گوشی انتخاب کن.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.6f)
                    )
                } else {
                    TrackRowItem(
                        label = "خاموش",
                        selected = subtitleOff && !activity.subtitleOn.value,
                        onClick = {
                            val params = player.trackSelectionParameters.buildUpon()
                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                            player.trackSelectionParameters = params.build()
                            subtitleOff = true
                            activity.subtitleOn.value = false
                            showTracks = false
                        }
                    )
                    if (activity.subtitleUri.value != null) {
                        TrackRowItem(
                            label = "زیرنویس انتخابی (خارجی)",
                            selected = activity.subtitleOn.value,
                            onClick = {
                                activity.subtitleOn.value = true
                                activity.applySubtitle()
                                showTracks = false
                            }
                        )
                    }
                    textOptions.forEach { option ->
                        TrackRowItem(
                            label = option.label,
                            selected = !subtitleOff && option.group.isTrackSelected(option.index),
                            onClick = {
                                val params = player.trackSelectionParameters.buildUpon()
                                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                    .setOverrideForType(
                                        TrackSelectionOverride(
                                            option.group.mediaTrackGroup,
                                            option.index
                                        )
                                    )
                                player.trackSelectionParameters = params.build()
                                subtitleOff = false
                                activity.subtitleOn.value = false
                                showTracks = false
                            }
                        )
                    }
                }
            }
        }
    }

    if (playError != null) {
        AlertDialog(
            onDismissRequest = { playError = null },
            title = { Text("این فایل پخش نشد") },
            text = {
                Column {
                    Text(playError!!, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "آوا همهٔ فرمت‌های رایج را با موتور خودش و FFmpeg می‌خواند. " +
                            "اگر فایل سالم باشد و باز هم پخش نشد، با یک پخش‌کنندهٔ دیگر بازش کن.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    playError = null
                    activity.openWithAnotherPlayer()
                }) { Text("باز کردن با پخش‌کنندهٔ دیگر") }
            },
            dismissButton = {
                TextButton(onClick = { playError = null }) { Text("بستن") }
            }
        )
    }

    if (showOnline) {
        AlertDialog(
            onDismissRequest = { showOnline = false },
            title = { Text("زیرنویس‌های آنلاین") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    if (onlineResults.isEmpty()) {
                        Text(
                            text = "نتیجه‌ای نیست.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    onlineResults.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    showOnline = false
                                    activity.loadOnlineSubtitle(item)
                                }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${item.provider} · ${item.language}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "دانلود",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showOnline = false }) { Text("بستن") }
            }
        )
    }

    if (showInfo) {
        val videoFormat = player.videoFormat
        val audioFormat = player.audioFormat
        val facts = VideoFacts(
            resolution = if (videoFormat != null && videoFormat.width > 0) {
                "${videoFormat.width} × ${videoFormat.height}"
            } else "نامشخص",
            videoCodec = videoFormat?.codecs ?: videoFormat?.sampleMimeType ?: "نامشخص",
            frameRate = videoFormat?.frameRate?.takeIf { it > 0f }
                ?.let { "${it.roundToInt()} فریم" } ?: "نامشخص",
            videoBitrate = videoFormat?.bitrate?.takeIf { it > 0 }
                ?.let { "${it / 1000} kbps" } ?: "نامشخص",
            audioCodec = audioFormat?.codecs ?: audioFormat?.sampleMimeType ?: "ندارد",
            audioDetails = audioFormat?.let {
                "${it.channelCount} کانال · ${it.sampleRate} هرتز"
            } ?: "ندارد"
        )
        AlertDialog(
            onDismissRequest = { showInfo = false },
            title = { Text("اطلاعات ویدیو") },
            text = {
                Column {
                    FactRow("رزولوشن", facts.resolution)
                    FactRow("کدک تصویر", facts.videoCodec)
                    FactRow("نرخ فریم", facts.frameRate)
                    FactRow("بیت‌ریت تصویر", facts.videoBitrate)
                    FactRow("کدک صدا", facts.audioCodec)
                    FactRow("مشخصات صدا", facts.audioDetails)
                }
            },
            confirmButton = {
                TextButton(onClick = { showInfo = false }) { Text("باشه") }
            }
        )
    }

    if (showUnlock) {
        AlertDialog(
            onDismissRequest = { showUnlock = false },
            title = { Text("باز کردن قفل کودک") },
            text = {
                Column {
                    Text(
                        text = "رمز چهاررقمی برنامه را وارد کن.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = unlockPin,
                        onValueChange = {
                            unlockPin = it.filter { c -> c.isDigit() }.take(4)
                            unlockError = null
                        },
                        label = { Text("رمز") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.NumberPassword
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (unlockError != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = unlockError!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val remaining = lock.lockoutRemaining()
                    when {
                        remaining > 0 -> {
                            unlockError = "برای تلاش دوباره ${remaining / 1000 + 1} ثانیه صبر کن"
                        }
                        unlockPin.length == 4 && lock.verifyPin(unlockPin) -> {
                            lock.resetFailures()
                            locked = false
                            controlsVisible = true
                            showUnlock = false
                        }
                        else -> {
                            val blocked = lock.recordFailure()
                            unlockError = if (blocked) {
                                "پنج بار اشتباه شد؛ ۳۰ ثانیه صبر کن"
                            } else {
                                "رمز درست نیست"
                            }
                        }
                    }
                }) { Text("باز کن") }
            },
            dismissButton = {
                TextButton(onClick = { showUnlock = false }) { Text("انصراف") }
            }
        )
    }
}

@Composable
private fun SheetLabel(text: String) {
    Text(text = text, style = MaterialTheme.typography.labelLarge, color = Color.White)
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun SheetDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(Color.White.copy(alpha = 0.10f))
    )
}

@Composable
private fun ToggleRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = Color.White)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, color = Color.White, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                color = Color.White.copy(alpha = 0.55f),
                style = MaterialTheme.typography.bodySmall
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun FactRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun TrackRowItem(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(vertical = 12.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = if (selected) Color(0xFFA78BFA) else Color.White,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Text("✓", color = Color(0xFFA78BFA))
        }
    }
}
