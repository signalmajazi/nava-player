package ir.nava.player.ui.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.view.LayoutInflater
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SwitchVideo
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import ir.nava.player.R
import ir.nava.player.audio.AudioEditor
import ir.nava.player.audio.EditConfig
import ir.nava.player.audio.OutputFormat
import ir.nava.player.data.AudioTrack
import ir.nava.player.data.LibraryStore
import ir.nava.player.data.MediaStoreSource
import ir.nava.player.playback.NavaRenderersFactory
import ir.nava.player.ui.theme.NavaTheme
import ir.nava.player.ui.video.faDigits
import ir.nava.player.util.formatDuration
import ir.nava.player.video.AudioOnlyFormat
import ir.nava.player.video.TextPosition
import ir.nava.player.video.VideoEditConfig
import ir.nava.player.video.VideoEditor
import ir.nava.player.video.VideoFilter
import ir.nava.player.video.VideoOutputFormat
import ir.nava.player.video.VideoQuality
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/**
 * The video editor. Every change is previewed live in the player and the
 * final file is rendered on the phone, saved to Movies/Nava and never
 * uploaded anywhere.
 */
class VideoEditorActivity : ComponentActivity() {

    private lateinit var player: ExoPlayer
    private lateinit var sourceUri: Uri
    private var sourceTitle: String = "ویدیو"
    private var durationHint: Long = 0L
    private var exportJob: Job? = null

    private val exporting = mutableStateOf(false)
    private val progress = mutableStateOf(0f)
    private val status = mutableStateOf<String?>(null)
    private val doneUri = mutableStateOf<Uri?>(null)
    private val doneIsAudio = mutableStateOf(false)
    /** Duration read from the file itself when the caller did not know it. */
    private val probedDuration = mutableStateOf(0L)
    /** Every song of the phone library, for the background-music picker. */
    private val musicTracks = mutableStateOf<List<AudioTrack>>(emptyList())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val uriString = intent.getStringExtra(EXTRA_URI) ?: run {
            finish()
            return
        }
        sourceUri = Uri.parse(uriString)
        sourceTitle = intent.getStringExtra(EXTRA_TITLE) ?: "ویدیو"
        durationHint = intent.getLongExtra(EXTRA_DURATION, 0L)

        player = ExoPlayer.Builder(this)
            .setRenderersFactory(NavaRenderersFactory(this))
            .build()
        player.setMediaItem(MediaItem.fromUri(sourceUri))
        player.prepare()

        lifecycleScope.launch {
            val list = runCatching { MediaStoreSource.loadAudio(applicationContext) }
                .getOrDefault(emptyList())
            musicTracks.value = list
        }

        // Some callers cannot know the length (the player reports "unknown"
        // until it has read the file). Reading it from the file here keeps the
        // trim bar and the clock from showing 00:00.
        if (durationHint <= 0L || durationHint == C.TIME_UNSET) {
            lifecycleScope.launch {
                val probed = withContext(Dispatchers.IO) { probeDuration(this@VideoEditorActivity, sourceUri) }
                if (probed > 0L) probedDuration.value = probed
            }
        }

        val store = LibraryStore(this)
        setContent {
            NavaTheme(themeMode = store.themeMode, accentId = store.accentId) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    VideoEditorScreen(
                        activity = this,
                        player = player,
                        title = sourceTitle,
                        durationHint = if (probedDuration.value > 0L) probedDuration.value else durationHint,
                        exporting = exporting.value,
                        progress = progress.value,
                        status = status.value,
                        doneUri = doneUri.value,
                        doneIsAudio = doneIsAudio.value,
                        musicTracks = musicTracks.value,
                        onBack = { finish() },
                        onExport = { config -> startExport(config) },
                        onCancelExport = { exportJob?.cancel() },
                        onDismissDone = { doneUri.value = null }
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        exportJob?.cancel()
        runCatching { player.release() }
        super.onDestroy()
    }

    private fun probeDuration(context: Context, uri: Uri): Long = runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val text = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            text?.toLongOrNull() ?: 0L
        } finally {
            runCatching { retriever.release() }
        }
    }.getOrDefault(0L)

    /* ---------------- export ---------------- */

    private fun startExport(config: VideoEditConfig) {
        if (exporting.value) return
        exporting.value = true
        progress.value = 0f
        status.value = null
        doneUri.value = null
        runCatching { player.pause() }
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        exportJob = lifecycleScope.launch {
            val stamp = System.currentTimeMillis()
            val tempExtension = if (config.audioOnly) {
                AudioOnlyFormat.M4A.extension
            } else {
                config.format.extension
            }
            val temp = File(cacheDir, "nava_edit_$stamp.$tempExtension")
            var convertedFile: File? = null
            try {
                val result = VideoEditor.export(this@VideoEditorActivity, sourceUri, temp, config) { p ->
                    progress.value = p
                }

                if (result.isFailure) {
                    status.value = result.exceptionOrNull()?.message ?: "ویرایش انجام نشد"
                    return@launch
                }

                var finalFile = temp
                var mime =
                    if (config.audioOnly) config.audioFormat.mimeType else config.format.mimeType
                var extension =
                    if (config.audioOnly) config.audioFormat.extension else config.format.extension
                var conversionFailed = false

                if (config.audioOnly && config.audioFormat != AudioOnlyFormat.M4A) {
                    val target =
                        File(cacheDir, "nava_edit_$stamp.${config.audioFormat.extension}")
                    convertedFile = target
                    val converted = withContext(Dispatchers.IO) {
                        AudioEditor.export(
                            this@VideoEditorActivity,
                            Uri.fromFile(temp),
                            target,
                            EditConfig(
                                startMs = 0L,
                                endMs = 24L * 60 * 60 * 1000,
                                format = audioOutputFormat(config.audioFormat),
                                bitrateKbps = if (config.audioBitrateKbps > 0) {
                                    config.audioBitrateKbps
                                } else {
                                    192
                                }
                            )
                        )
                    }
                    if (converted.isSuccess) {
                        runCatching { temp.delete() }
                        finalFile = target
                    } else {
                        runCatching { target.delete() }
                        convertedFile = null
                        mime = AudioOnlyFormat.M4A.mimeType
                        extension = AudioOnlyFormat.M4A.extension
                        conversionFailed = true
                    }
                }

                val saved = withContext(Dispatchers.IO) {
                    publish(finalFile, mime, extension, config.audioOnly)
                }

                if (saved != null) {
                    doneIsAudio.value = config.audioOnly
                    doneUri.value = saved
                    status.value = when {
                        conversionFailed ->
                            "تبدیل به ${config.audioFormat.label} ممکن نشد؛ فایل M4A ذخیره شد."
                        config.audioOnly -> "صدا در پوشهٔ Music/Nava ذخیره شد"
                        else -> "ویدیو در پوشهٔ Movies/Nava ذخیره شد"
                    }
                    setResult(RESULT_OK)
                } else {
                    status.value = "فایل ساخته شد اما در گالری ثبت نشد."
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Throwable) {
                // Out-of-memory or a codec failure must show a message here
                // instead of closing the whole editor.
                status.value = error.message?.takeIf { it.isNotBlank() }
                    ?: "ویرایش انجام نشد؛ حافظه یا کدک دستگاه پاسخ نداد."
            } finally {
                exporting.value = false
                progress.value = 0f
                window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                runCatching { temp.delete() }
                convertedFile?.let { runCatching { it.delete() } }
            }
        }
    }

    private fun publish(temp: File, mime: String, extension: String, audio: Boolean): Uri? {
        val displayName = buildFileName(extension)
        val directory = if (audio) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_MOVIES

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, "$directory/Nava")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val collection = if (audio) {
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            val uri = contentResolver.insert(collection, values) ?: return null
            runCatching {
                contentResolver.openOutputStream(uri)?.use { out ->
                    temp.inputStream().use { it.copyTo(out) }
                }
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                contentResolver.update(uri, values, null, null)
            }.onFailure {
                runCatching { contentResolver.delete(uri, null, null) }
                return null
            }
            runCatching { temp.delete() }
            return uri
        }

        return runCatching {
            val dir = File(
                Environment.getExternalStoragePublicDirectory(directory),
                "Nava"
            )
            dir.mkdirs()
            val dest = File(dir, displayName)
            temp.copyTo(dest, overwrite = true)
            MediaScannerConnection.scanFile(
                this,
                arrayOf(dest.absolutePath),
                arrayOf(mime),
                null
            )
            temp.delete()
            Uri.fromFile(dest)
        }.getOrNull()
    }

    private fun buildFileName(extension: String): String {
        val safe = sourceTitle.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().take(50)
        val base = safe.ifBlank { "nava" }
        return "$base-edited-${System.currentTimeMillis() / 1000}.$extension"
    }

    /** Opens the finished file in the built-in player (or a music app for audio). */
    fun playResult(uri: Uri, audio: Boolean) {
        val intent = if (audio) {
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "audio/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            ir.nava.player.ui.video.VideoPlayerActivity.intentForUri(this, uri, sourceTitle)
        }
        runCatching { startActivity(intent) }
    }

    fun shareResult(uri: Uri, mime: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            startActivity(Intent.createChooser(intent, "هم‌رسانی ویدیو"))
        }
    }

    companion object {
        const val EXTRA_URI = "video_uri"
        const val EXTRA_TITLE = "video_title"
        const val EXTRA_DURATION = "video_duration"

        fun intent(context: Context, uri: Uri, title: String, durationMs: Long): Intent =
            Intent(context, VideoEditorActivity::class.java).apply {
                putExtra(EXTRA_URI, uri.toString())
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_DURATION, durationMs)
            }
    }
}

/* ======================== screen ======================== */

private enum class Tool(val label: String, val icon: ImageVector) {
    SPEED("سرعت", Icons.Filled.Speed),
    SIZE("اندازه", Icons.Filled.Movie),
    FORMAT("فرمت", Icons.Filled.SwitchVideo),
    QUALITY("کیفیت", Icons.Filled.HighQuality),
    ASPECT("نسبت", Icons.Filled.AspectRatio),
    ROTATE("چرخش", Icons.Filled.RotateRight),
    FILTER("فیلتر", Icons.Filled.Tune),
    CAPTION("متن", Icons.Filled.TextFields),
    TUNE("رنگ‌ونور", Icons.Filled.Palette),
    STICKER("برچسب", Icons.Filled.EmojiEmotions),
    AUDIO("صدای ویدیو", Icons.Filled.VolumeUp),
    IMAGE("عکس اول", Icons.Filled.Image),
    MUSIC("آهنگ", Icons.Filled.MusicNote),
    APPEND("چسباندن", Icons.Filled.PlaylistAdd)
}

private val speedOptions = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
private val sizeOptions = listOf(
    null to "اصلی",
    2160 to "2160p 4K",
    1440 to "1440p 2K",
    1080 to "1080p",
    720 to "720p",
    480 to "480p"
)
private val aspectOptions = listOf(
    null to "اصلی",
    16f / 9f to "16:9",
    9f / 16f to "9:16",
    1f to "1:1",
    4f / 3f to "4:3",
    3f / 4f to "3:4",
    4f / 5f to "4:5",
    21f / 9f to "21:9"
)
private val audioBitrateOptions = listOf(
    0 to "خودکار",
    128 to "۱۲۸",
    192 to "۱۹۲",
    256 to "۲۵۶"
)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun VideoEditorScreen(
    activity: VideoEditorActivity,
    player: ExoPlayer,
    title: String,
    durationHint: Long,
    exporting: Boolean,
    progress: Float,
    status: String?,
    doneUri: Uri?,
    doneIsAudio: Boolean,
    musicTracks: List<AudioTrack>,
    onBack: () -> Unit,
    onExport: (VideoEditConfig) -> Unit,
    onCancelExport: () -> Unit,
    onDismissDone: () -> Unit
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()

    var duration by remember { mutableLongStateOf(if (durationHint > 0) durationHint else 0L) }
    // The length may arrive later (probed from the file), so pick it up then.
    LaunchedEffect(durationHint) {
        if (durationHint > 0L && durationHint != C.TIME_UNSET && duration <= 0L) {
            duration = durationHint
        }
    }
    var startFraction by remember { mutableFloatStateOf(0f) }
    var endFraction by remember { mutableFloatStateOf(1f) }

    var speed by remember { mutableFloatStateOf(1f) }
    var targetHeight by remember { mutableStateOf<Int?>(null) }
    var aspectRatio by remember { mutableStateOf<Float?>(null) }
    var rotation by remember { mutableFloatStateOf(0f) }
    var flip by remember { mutableStateOf(false) }
    var flipVertical by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf(VideoFilter.NONE) }
    var outputFormat by remember { mutableStateOf(VideoOutputFormat.MP4_H264) }
    var quality by remember { mutableStateOf(VideoQuality.AUTO) }
    var audioBitrate by remember { mutableIntStateOf(0) }
    var caption by remember { mutableStateOf("") }
    var captionPosition by remember { mutableStateOf(TextPosition.BOTTOM) }
    var captionX by remember { mutableFloatStateOf(0.5f) }
    var captionY by remember { mutableFloatStateOf(0.85f) }
    var captionScale by remember { mutableFloatStateOf(1.6f) }
    var captionColor by remember { mutableIntStateOf(AndroidColor.WHITE) }
    var mute by remember { mutableStateOf(false) }
    var volume by remember { mutableFloatStateOf(1f) }
    var audioOnly by remember { mutableStateOf(false) }
    var audioFormat by remember { mutableStateOf(AudioOnlyFormat.M4A) }
    var appendUri by remember { mutableStateOf<Uri?>(null) }
    var appendTitle by remember { mutableStateOf("") }

    var brightness by remember { mutableFloatStateOf(0f) }
    var saturation by remember { mutableFloatStateOf(0f) }
    var hue by remember { mutableFloatStateOf(0f) }
    var contrast by remember { mutableFloatStateOf(0f) }
    var warmth by remember { mutableFloatStateOf(0f) }
    var sticker by remember { mutableStateOf("") }
    var stickerPosition by remember { mutableStateOf(TextPosition.TOP) }
    var stickerX by remember { mutableFloatStateOf(0.5f) }
    var stickerY by remember { mutableFloatStateOf(0.15f) }
    var stickerScale by remember { mutableFloatStateOf(1.2f) }
    var stickerColor by remember { mutableIntStateOf(AndroidColor.parseColor("#FFD54F")) }
    var bgMusicUri by remember { mutableStateOf<Uri?>(null) }
    var bgMusicTitle by remember { mutableStateOf("") }
    var bgMusicVolume by remember { mutableFloatStateOf(0.4f) }
    var bgMusicLoop by remember { mutableStateOf(true) }
    var pitchSemitones by remember { mutableFloatStateOf(0f) }
    var showMusicPicker by remember { mutableStateOf(false) }
    var introImageUri by remember { mutableStateOf<Uri?>(null) }
    var introImageTitle by remember { mutableStateOf("") }
    var introSeconds by remember { mutableFloatStateOf(1.5f) }

    var activeTool by remember { mutableStateOf<Tool?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0L) }
    var videoAspect by remember { mutableFloatStateOf(16f / 9f) }
    var videoHeight by remember { mutableIntStateOf(0) }

    val total = duration.coerceAtLeast(0L)
    val minLen = if (total > 0L) minOf(300L, total) else 0L
    val startMs = if (total > 0L) {
        (total * startFraction).toLong().coerceIn(0L, (total - minLen).coerceAtLeast(0L))
    } else {
        0L
    }
    val endMs = if (total > 0L) {
        (total * endFraction).toLong().coerceIn(startMs + minLen, total)
    } else {
        0L
    }

    val config = VideoEditConfig(
        startMs = startMs,
        endMs = endMs,
        speed = speed,
        rotationDegrees = rotation,
        flipHorizontal = flip,
        flipVertical = flipVertical,
        aspectRatio = aspectRatio,
        targetHeight = targetHeight,
        filter = filter,
        format = outputFormat,
        quality = quality,
        audioBitrateKbps = audioBitrate,
        mute = mute,
        volume = volume,
        caption = caption.ifBlank { null },
        captionPosition = captionPosition,
        captionX = captionX,
        captionY = captionY,
        captionScale = captionScale,
        captionColor = captionColor,
        audioOnly = audioOnly,
        audioFormat = audioFormat,
        appendUri = appendUri,
        brightness = brightness,
        saturation = saturation,
        hue = hue,
        contrast = contrast,
        warmth = warmth,
        sticker = sticker.ifBlank { null },
        stickerPosition = stickerPosition,
        stickerX = stickerX,
        stickerY = stickerY,
        stickerScale = stickerScale,
        stickerColor = stickerColor,
        introImageUri = introImageUri,
        introDurationMs = (introSeconds * 1000f).toLong(),
        bgMusicUri = bgMusicUri,
        bgMusicVolume = bgMusicVolume,
        bgMusicLoop = bgMusicLoop,
        pitchSemitones = pitchSemitones
    )

    val hasEdits = startFraction > 0.001f || endFraction < 0.999f || speed != 1f ||
        targetHeight != null || aspectRatio != null || rotation != 0f || flip || flipVertical ||
        filter != VideoFilter.NONE || outputFormat != VideoOutputFormat.MP4_H264 ||
        quality != VideoQuality.AUTO || audioBitrate != 0 || caption.isNotBlank() || mute ||
        volume != 1f || audioOnly || appendUri != null || brightness != 0f ||
        saturation != 0f || hue != 0f || contrast != 0f || warmth != 0f ||
        sticker.isNotBlank() || bgMusicUri != null || introImageUri != null ||
        pitchSemitones != 0f

    fun resetAll() {
        startFraction = 0f
        endFraction = 1f
        speed = 1f
        targetHeight = null
        aspectRatio = null
        rotation = 0f
        flip = false
        flipVertical = false
        filter = VideoFilter.NONE
        outputFormat = VideoOutputFormat.MP4_H264
        quality = VideoQuality.AUTO
        audioBitrate = 0
        caption = ""
        captionPosition = TextPosition.BOTTOM
        captionX = 0.5f
        captionY = 0.85f
        captionScale = 1.6f
        captionColor = AndroidColor.WHITE
        mute = false
        volume = 1f
        audioOnly = false
        audioFormat = AudioOnlyFormat.M4A
        appendUri = null
        appendTitle = ""
        brightness = 0f
        saturation = 0f
        hue = 0f
        contrast = 0f
        warmth = 0f
        sticker = ""
        stickerPosition = TextPosition.TOP
        stickerX = 0.5f
        stickerY = 0.15f
        stickerScale = 1.2f
        stickerColor = AndroidColor.parseColor("#FFD54F")
        introImageUri = null
        introImageTitle = ""
        introSeconds = 1.5f
        bgMusicUri = null
        bgMusicTitle = ""
        bgMusicVolume = 0.4f
        bgMusicLoop = true
        pitchSemitones = 0f
        runCatching { player.seekTo(0L) }
    }

    fun isToolChanged(tool: Tool): Boolean = when (tool) {
        Tool.SPEED -> speed != 1f
        Tool.SIZE -> targetHeight != null
        Tool.FORMAT -> outputFormat != VideoOutputFormat.MP4_H264
        Tool.QUALITY -> quality != VideoQuality.AUTO
        Tool.ASPECT -> aspectRatio != null
        Tool.ROTATE -> rotation != 0f || flip || flipVertical
        Tool.FILTER -> filter != VideoFilter.NONE
        Tool.CAPTION -> caption.isNotBlank()
        Tool.TUNE -> brightness != 0f || saturation != 0f || hue != 0f ||
            contrast != 0f || warmth != 0f
        Tool.STICKER -> sticker.isNotBlank()
        Tool.AUDIO -> mute || volume != 1f || audioOnly || audioBitrate != 0 ||
            pitchSemitones != 0f
        Tool.IMAGE -> introImageUri != null
        Tool.MUSIC -> bgMusicUri != null
        Tool.APPEND -> appendUri != null
    }

    val appendPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            appendUri = uri
            appendTitle = queryName(context, uri)
        }
    }

    val musicPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            bgMusicUri = uri
            bgMusicTitle = queryName(context, uri)
        }
    }

    val introImagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            introImageUri = uri
            introImageTitle = queryName(context, uri)
        }
    }

    BackHandler {
        if (!exporting) onBack()
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val known = player.duration
                if (playbackState == Player.STATE_READY && known > 0L && known != C.TIME_UNSET) {
                    duration = known
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    val ratio = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
                    if (ratio.isFinite() && ratio > 0f) videoAspect = ratio
                    videoHeight = videoSize.height
                }
            }
        }
        player.addListener(listener)
        // The player was prepared before this screen attached, so STATE_READY
        // may already have passed; read the duration once right away.
        val known = player.duration
        if (player.playbackState == Player.STATE_READY && known > 0L && known != C.TIME_UNSET) {
            duration = known
        }
        val initialSize = player.videoSize
        if (initialSize.width > 0 && initialSize.height > 0) {
            val ratio = initialSize.width * initialSize.pixelWidthHeightRatio / initialSize.height
            if (ratio.isFinite() && ratio > 0f) videoAspect = ratio
            videoHeight = initialSize.height
        }
        onDispose { player.removeListener(listener) }
    }

    val latestStartMs by rememberUpdatedState(startMs)
    val latestEndMs by rememberUpdatedState(endMs)

    // Keep the preview inside the trimmed range, refresh the clock and pick
    // up the real duration as soon as the player knows it. The loop runs on
    // the player alone, so dragging the trim handles never restarts it.
    LaunchedEffect(player) {
        while (true) {
            val known = runCatching { player.duration }.getOrDefault(C.TIME_UNSET)
            if (known > 0L && known != C.TIME_UNSET && known != duration) {
                duration = known
            }
            val current = runCatching { player.currentPosition }.getOrDefault(0L)
            if (player.isPlaying && latestEndMs > latestStartMs && current >= latestEndMs) {
                runCatching { player.seekTo(latestStartMs) }
            }
            position = current
            delay(120)
        }
    }

    // The chosen intro image is decoded once (downsampled, so a 50 MP photo
    // never exhausts memory) and then shown only while the clip is inside the
    // intro window. Decoding it inside that short window re-ran every tick and
    // could crash the editor.
    val introBitmap by produceState<Bitmap?>(initialValue = null, introImageUri) {
        val uri = introImageUri
        value = if (uri == null) {
            null
        } else {
            withContext(Dispatchers.IO) { decodeSampledBitmap(context, uri, 720) }
        }
    }

    // Live preview of rotation, crop and colour filters while the user
    // tweaks them. The caption itself is drawn by the preview overlay below.
    LaunchedEffect(
        rotation, flip, flipVertical, filter, aspectRatio,
        brightness, saturation, hue, contrast, warmth
    ) {
        runCatching {
            player.setVideoEffects(VideoEditor.previewEffects(config))
        }
    }

    // Speed and volume preview matches what will be exported.
    LaunchedEffect(speed) {
        runCatching { player.setPlaybackSpeed(speed) }
    }
    LaunchedEffect(mute, volume) {
        player.volume = if (mute) 0f else volume.coerceIn(0f, 1f)
    }

    // Bring a freshly opened tool panel into view.
    LaunchedEffect(activeTool) {
        if (activeTool != null) {
            delay(260)
            runCatching { scrollState.animateScrollTo(scrollState.maxValue) }
        }
    }

    val clipLength = (endMs - startMs).coerceAtLeast(0L)
    val clipPosition = if (clipLength > 0L) {
        (position - startMs).coerceIn(0L, clipLength)
    } else {
        position.coerceAtLeast(0L)
    }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {

                /* ---- top bar ---- */
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, enabled = !exporting) {
                        Icon(
                            imageVector = Icons.Filled.ArrowBack,
                            contentDescription = "بازگشت",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ویرایش ویدیو",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(
                        onClick = {
                            resetAll()
                            activeTool = null
                        },
                        enabled = !exporting && hasEdits
                    ) {
                        Text("بازنشانی")
                    }
                }

                /* ---- scrollable body ---- */
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(scrollState)
                        .padding(horizontal = 12.dp)
                ) {
                    Spacer(Modifier.height(4.dp))

                    /* ---- preview ---- */
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(205.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.Black)
                    ) {
                        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                            val boxWidth = maxWidth
                            val boxHeight = maxHeight
                            val turned = ((rotation % 360f) + 360f) % 360f
                            val quarterTurn = turned == 90f || turned == 270f
                            val baseAspect = if (quarterTurn) {
                                if (videoAspect > 0f) 1f / videoAspect else 9f / 16f
                            } else {
                                videoAspect
                            }
                            val frameAspect = (aspectRatio ?: baseAspect).let {
                                if (it.isFinite() && it > 0.01f) it else 16f / 9f
                            }
                            val boxRatio = boxWidth.value / boxHeight.value.coerceAtLeast(0.001f)
                            val frameWidth: Dp
                            val frameHeight: Dp
                            if (boxRatio > frameAspect) {
                                frameHeight = boxHeight
                                frameWidth = boxHeight * frameAspect
                            } else {
                                frameWidth = boxWidth
                                frameHeight = boxWidth / frameAspect
                            }

                            Box(
                                modifier = Modifier
                                    .size(frameWidth, frameHeight)
                                    .align(Alignment.Center)
                            ) {
                                AndroidView(
                                    factory = { ctx ->
                                        (LayoutInflater.from(ctx)
                                            .inflate(R.layout.view_editor_preview, null) as PlayerView)
                                            .apply {
                                                useController = false
                                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                                setShutterBackgroundColor(AndroidColor.BLACK)
                                                this.player = player
                                            }
                                    },
                                    update = { view ->
                                        // When the user picks a new aspect ratio the
                                        // frame changes shape; ZOOM makes the picture
                                        // fill (crop to) that frame instead of
                                        // staying letterboxed inside it.
                                        view.resizeMode = if (aspectRatio != null) {
                                            AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                        } else {
                                            AspectRatioFrameLayout.RESIZE_MODE_FIT
                                        }
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )

                                // The chosen intro image is shown at the very
                                // start of the clip so the user sees where it goes.
                                val shownIntro = introBitmap
                                if (introImageUri != null && shownIntro != null &&
                                    clipPosition <= (introSeconds * 1000f).toLong()
                                ) {
                                    Image(
                                        bitmap = shownIntro.asImageBitmap(),
                                        contentDescription = "عکس ابتدای ویدیو",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }

                                // Caption and sticker are drawn as Compose text so
                                // they are visible while typing, drag with the
                                // finger, and export at the same spot and colour.
                                val captionText = caption.trim()
                                if (captionText.isNotEmpty()) {
                                    DraggableOverlay(
                                        text = captionText,
                                        color = Color(captionColor),
                                        scale = captionScale,
                                        x = captionX,
                                        y = captionY,
                                        frameWidth = frameWidth,
                                        frameHeight = frameHeight,
                                        onMove = { nx, ny ->
                                            captionX = nx
                                            captionY = ny
                                        }
                                    )
                                } else if (activeTool == Tool.CAPTION) {
                                    DraggableOverlay(
                                        text = "متن شما اینجا نمایش داده می‌شود",
                                        color = Color.White.copy(alpha = 0.65f),
                                        scale = 0.7f,
                                        x = captionX,
                                        y = captionY,
                                        frameWidth = frameWidth,
                                        frameHeight = frameHeight,
                                        onMove = { _, _ -> },
                                        placeholder = true,
                                        draggable = false
                                    )
                                }

                                val stickerText = sticker.trim()
                                if (stickerText.isNotEmpty()) {
                                    DraggableOverlay(
                                        text = stickerText,
                                        color = Color(stickerColor),
                                        scale = stickerScale,
                                        x = stickerX,
                                        y = stickerY,
                                        frameWidth = frameWidth,
                                        frameHeight = frameHeight,
                                        onMove = { nx, ny ->
                                            stickerX = nx
                                            stickerY = ny
                                        }
                                    )
                                } else if (activeTool == Tool.STICKER) {
                                    DraggableOverlay(
                                        text = "برچسب شما اینجا نمایش داده می‌شود",
                                        color = Color.White.copy(alpha = 0.65f),
                                        scale = 0.7f,
                                        x = stickerX,
                                        y = stickerY,
                                        frameWidth = frameWidth,
                                        frameHeight = frameHeight,
                                        onMove = { _, _ -> },
                                        placeholder = true,
                                        draggable = false
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.45f))
                                .clickable {
                                    if (player.isPlaying) {
                                        player.pause()
                                    } else {
                                        if (endMs > startMs &&
                                            player.currentPosition !in (startMs until endMs)
                                        ) {
                                            player.seekTo(startMs)
                                        }
                                        player.play()
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Filled.Pause
                                else Icons.Filled.PlayArrow,
                                contentDescription = if (isPlaying) "توقف" else "پخش",
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }

                        Text(
                            text = "${formatDuration(clipPosition)} / ${formatDuration(clipLength)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(10.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black.copy(alpha = 0.5f))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }

                    /* ---- trim ---- */
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.ContentCut,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "برش",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "مدت: ${formatDuration(clipLength)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        // A timeline always runs left to right, like a ruler.
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Column {
                                RangeSlider(
                                    value = startFraction..endFraction,
                                    onValueChange = { range ->
                                        startFraction = range.start.coerceIn(0f, 1f)
                                        endFraction = range.endInclusive
                                            .coerceIn(startFraction, 1f)
                                        if (!player.isPlaying && total > 0L) {
                                            val target = (total * startFraction).toLong()
                                                .coerceIn(0L, (total - minLen).coerceAtLeast(0L))
                                            player.seekTo(target)
                                        }
                                    },
                                    valueRange = 0f..1f
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "شروع ${formatDuration(startMs)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "پایان ${formatDuration(endMs)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    /* ---- tools (all visible, no sideways clipping) ---- */
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Tool.entries.toList().chunked(4).forEach { rowTools ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowTools.forEach { tool ->
                                    ToolCard(
                                        tool = tool,
                                        selected = activeTool == tool,
                                        changed = isToolChanged(tool),
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            activeTool = if (activeTool == tool) null else tool
                                        }
                                    )
                                }
                                repeat(4 - rowTools.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    /* ---- tool panel ---- */
                    AnimatedVisibility(
                        visible = activeTool != null,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .padding(14.dp)
                        ) {
                            when (activeTool) {
                                Tool.SPEED -> {
                                    PanelTitle("سرعت پخش")
                                    ChipRow(
                                        options = speedOptions.map { it to "${it}×" },
                                        selected = speed,
                                        onSelect = { speed = it }
                                    )
                                    Hint("سرعت صدا و تصویر با هم تغییر می‌کند تا هماهنگ بمانند.")
                                }

                                Tool.SIZE -> {
                                    PanelTitle("اندازهٔ خروجی")
                                    ChipRow(
                                        options = sizeOptions,
                                        selected = targetHeight,
                                        onSelect = { height ->
                                            targetHeight = height
                                            quality = VideoQuality.fromHeight(height)
                                        }
                                    )
                                    Hint("اندازه و کیفیت یکی هستند: با انتخاب هر اندازه، بیت‌ریت همان کیفیت هم تنظیم می‌شود. «اصلی» یعنی همان کیفیت فایل ورودی.")
                                }

                                Tool.FORMAT -> {
                                    PanelTitle("فرمت خروجی")
                                    if (audioOnly) {
                                        Hint("چون «فقط صدا» روشن است، فرمت فایل صوتی در بخش «صدا» انتخاب می‌شود.")
                                    } else {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            VideoOutputFormat.entries.forEach { item ->
                                                FilterChip(
                                                    selected = outputFormat == item,
                                                    onClick = { outputFormat = item },
                                                    label = { Text(item.label) }
                                                )
                                            }
                                        }
                                        Hint(outputFormat.hint)
                                    }
                                }

                                Tool.QUALITY -> {
                                    PanelTitle("افزایش کیفیت (Upscale)")
                                    val effectiveHeight = targetHeight
                                        ?: quality.height.takeIf { it > 0 }
                                        ?: videoHeight
                                    val nextHeight = sizeOptions
                                        .mapNotNull { it.first }
                                        .filter { it > effectiveHeight }
                                        .minOrNull()
                                    if (nextHeight != null) {
                                        val nextQuality = VideoQuality.fromHeight(nextHeight)
                                        val fromLabel = if (effectiveHeight > 0) {
                                            "${faDigits(effectiveHeight.toString())}p"
                                        } else {
                                            "کیفیت فعلی"
                                        }
                                        Button(
                                            onClick = {
                                                quality = nextQuality
                                                targetHeight = nextHeight
                                            },
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.HighQuality,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text("افزایش کیفیت $fromLabel ← ${nextQuality.label}")
                                        }
                                        Hint("تصویر با ابعاد و بیت‌ریت بالاتر ذخیره می‌شود؛ روی گوشی و صفحه‌های بزرگ واضح‌تر دیده می‌شود، ولی جزئیات محو ساخته نمی‌شود. بالاترین حد 4K است.")
                                    } else {
                                        Hint("خروجی همین حالا در بالاترین کیفیت (2160p 4K) است.")
                                    }

                                    Spacer(Modifier.height(12.dp))
                                    PanelTitle("کیفیت ویدیو")
                                    ChipRow(
                                        options = VideoQuality.entries.map { it to it.label },
                                        selected = quality,
                                        onSelect = { picked ->
                                            quality = picked
                                            targetHeight = if (picked.height > 0) {
                                                picked.height
                                            } else {
                                                null
                                            }
                                        }
                                    )
                                    Hint(quality.hint)
                                    Hint("اندازه و کیفیت با هم یکی می‌شوند؛ انتخاب هر کیفیت، اندازهٔ خروجی را هم همان مقدار می‌گذارد.")
                                }

                                Tool.ASPECT -> {
                                    PanelTitle("نسبت تصویر")
                                    ChipRow(
                                        options = aspectOptions,
                                        selected = aspectRatio,
                                        onSelect = { aspectRatio = it }
                                    )
                                    Hint("برای استوری و ریلز، ۹:۱۶ انتخاب کن. تصویر برش می‌خورد، کشیده نمی‌شود. پیش‌نمایش و فایل خروجی هر دو همین نسبت را دارند.")
                                }

                                Tool.ROTATE -> {
                                    PanelTitle("چرخش و آینه")
                                    ChipRow(
                                        options = listOf(
                                            0f to "۰°",
                                            90f to "۹۰°",
                                            180f to "۱۸۰°",
                                            270f to "۲۷۰°"
                                        ),
                                        selected = rotation,
                                        onSelect = { rotation = it }
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    SwitchRow(
                                        label = "آینه‌ای کردن افقی",
                                        checked = flip,
                                        icon = Icons.Filled.SwapHoriz,
                                        onCheckedChange = { flip = it }
                                    )
                                    SwitchRow(
                                        label = "آینه‌ای کردن عمودی",
                                        checked = flipVertical,
                                        icon = Icons.Filled.SwapHoriz,
                                        onCheckedChange = { flipVertical = it }
                                    )
                                }

                                Tool.FILTER -> {
                                    PanelTitle("فیلتر رنگ")
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        VideoFilter.entries.forEach { item ->
                                            FilterChip(
                                                selected = filter == item,
                                                onClick = { filter = item },
                                                label = { Text(item.label) }
                                            )
                                        }
                                    }
                                }

                                Tool.CAPTION -> {
                                    PanelTitle("نوشته روی ویدیو")
                                    OutlinedTextField(
                                        value = caption,
                                        onValueChange = { caption = it.take(120) },
                                        placeholder = { Text("مثلاً: آوا پلیر") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        trailingIcon = {
                                            if (caption.isNotEmpty()) {
                                                IconButton(onClick = { caption = "" }) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Close,
                                                        contentDescription = "پاک کردن متن"
                                                    )
                                                }
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    PanelSubtitle("جای متن در تصویر")
                                    val captionPreset = when {
                                        captionY < 0.33f -> TextPosition.TOP
                                        captionY > 0.66f -> TextPosition.BOTTOM
                                        else -> TextPosition.MIDDLE
                                    }
                                    ChipRow(
                                        options = TextPosition.entries.map { it to it.label },
                                        selected = captionPreset,
                                        onSelect = { picked ->
                                            captionPosition = picked
                                            captionX = 0.5f
                                            captionY = when (picked) {
                                                TextPosition.TOP -> 0.15f
                                                TextPosition.MIDDLE -> 0.5f
                                                TextPosition.BOTTOM -> 0.85f
                                            }
                                        }
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    PanelSubtitle(
                                        "اندازهٔ متن: ${faDigits((captionScale * 10).roundToInt().toString())}"
                                    )
                                    Slider(
                                        value = captionScale,
                                        onValueChange = { captionScale = it },
                                        valueRange = 0.6f..4f
                                    )
                                    PanelSubtitle("رنگ متن")
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        VideoEditor.captionColors.forEach { (label, color) ->
                                            val selected = captionColor == color
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable { captionColor = color }
                                                    .padding(horizontal = 2.dp, vertical = 2.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(30.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(color))
                                                        .border(
                                                            width = if (selected) 3.dp else 1.dp,
                                                            color = if (selected) {
                                                                MaterialTheme.colorScheme.primary
                                                            } else {
                                                                MaterialTheme.colorScheme.outline
                                                            },
                                                            shape = CircleShape
                                                        )
                                                )
                                                Spacer(Modifier.height(2.dp))
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (selected) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    }
                                                )
                                            }
                                        }
                                    }
                                    Hint("متن را با انگشت روی پیش‌نمایش بکش تا هر جایی که می‌خواهی قرار بگیرد؛ خروجی هم دقیقاً همان‌جا چاپ می‌شود.")
                                }

                                Tool.TUNE -> {
                                    PanelTitle("تنظیم رنگ و نور")
                                    PanelSubtitle(
                                        "روشنایی: ${faDigits(brightness.roundToInt().toString())}"
                                    )
                                    Slider(
                                        value = brightness,
                                        onValueChange = { brightness = it },
                                        valueRange = -50f..50f
                                    )
                                    PanelSubtitle(
                                        "اشباع رنگ: ${faDigits(saturation.roundToInt().toString())}"
                                    )
                                    Slider(
                                        value = saturation,
                                        onValueChange = { saturation = it },
                                        valueRange = -100f..100f
                                    )
                                    PanelSubtitle(
                                        "کنتراست: ${faDigits(contrast.roundToInt().toString())}"
                                    )
                                    Slider(
                                        value = contrast,
                                        onValueChange = { contrast = it },
                                        valueRange = -100f..100f
                                    )
                                    PanelSubtitle(
                                        "گرمی رنگ: ${faDigits(warmth.roundToInt().toString())}"
                                    )
                                    Slider(
                                        value = warmth,
                                        onValueChange = { warmth = it },
                                        valueRange = -100f..100f
                                    )
                                    PanelSubtitle(
                                        "چرخش رنگ: ${faDigits(hue.roundToInt().toString())}°"
                                    )
                                    Slider(
                                        value = hue,
                                        onValueChange = { hue = it },
                                        valueRange = -45f..45f
                                    )
                                    if (brightness != 0f || saturation != 0f || hue != 0f ||
                                        contrast != 0f || warmth != 0f
                                    ) {
                                        Spacer(Modifier.height(4.dp))
                                        TextButton(onClick = {
                                            brightness = 0f
                                            saturation = 0f
                                            hue = 0f
                                            contrast = 0f
                                            warmth = 0f
                                        }) { Text("بازگرداندن رنگ به حالت عادی") }
                                    }
                                    Hint("این تنظیم‌ها روی فیلتر انتخابی هم اعمال می‌شوند و از فیلتر جدایند.")
                                }

                                Tool.STICKER -> {
                                    PanelTitle("برچسب روی ویدیو")
                                    OutlinedTextField(
                                        value = sticker,
                                        onValueChange = { sticker = it.take(60) },
                                        placeholder = { Text("مثلاً: یادگاری ✨") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        trailingIcon = {
                                            if (sticker.isNotEmpty()) {
                                                IconButton(onClick = { sticker = "" }) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Close,
                                                        contentDescription = "پاک کردن برچسب"
                                                    )
                                                }
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    PanelSubtitle("جای برچسب در تصویر")
                                    val stickerPreset = when {
                                        stickerY < 0.33f -> TextPosition.TOP
                                        stickerY > 0.66f -> TextPosition.BOTTOM
                                        else -> TextPosition.MIDDLE
                                    }
                                    ChipRow(
                                        options = TextPosition.entries.map { it to it.label },
                                        selected = stickerPreset,
                                        onSelect = { picked ->
                                            stickerPosition = picked
                                            stickerX = 0.5f
                                            stickerY = when (picked) {
                                                TextPosition.TOP -> 0.15f
                                                TextPosition.MIDDLE -> 0.5f
                                                TextPosition.BOTTOM -> 0.85f
                                            }
                                        }
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    PanelSubtitle(
                                        "اندازهٔ برچسب: ${faDigits((stickerScale * 10).roundToInt().toString())}"
                                    )
                                    Slider(
                                        value = stickerScale,
                                        onValueChange = { stickerScale = it },
                                        valueRange = 0.6f..4f
                                    )
                                    PanelSubtitle("رنگ برچسب")
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        VideoEditor.captionColors.forEach { (label, color) ->
                                            val selected = stickerColor == color
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable { stickerColor = color }
                                                    .padding(horizontal = 2.dp, vertical = 2.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(30.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(color))
                                                        .border(
                                                            width = if (selected) 3.dp else 1.dp,
                                                            color = if (selected) {
                                                                MaterialTheme.colorScheme.primary
                                                            } else {
                                                                MaterialTheme.colorScheme.outline
                                                            },
                                                            shape = CircleShape
                                                        )
                                                )
                                                Spacer(Modifier.height(2.dp))
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (selected) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    }
                                                )
                                            }
                                        }
                                    }
                                    Hint("برچسب مثل یک نوشتهٔ تزئینی جدا از متن اصلی است؛ با انگشت روی پیش‌نمایش بکشش تا هر جای تصویر بایستد.")
                                }

                                Tool.AUDIO -> {
                                    PanelTitle("صدا")
                                    SwitchRow(
                                        label = "حذف صدای ویدیو",
                                        checked = mute,
                                        onCheckedChange = { mute = it }
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    PanelSubtitle("بلندی صدا: ${(volume * 100).toInt()}٪")
                                    Slider(
                                        value = volume,
                                        onValueChange = { volume = it },
                                        valueRange = 0f..2f,
                                        enabled = !mute
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    PanelSubtitle("کیفیت صدا (کیلوبیت بر ثانیه)")
                                    ChipRow(
                                        options = audioBitrateOptions,
                                        selected = audioBitrate,
                                        onSelect = { audioBitrate = it }
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    SwitchRow(
                                        label = "فقط صدا را استخراج کن",
                                        checked = audioOnly,
                                        onCheckedChange = { audioOnly = it }
                                    )
                                    if (audioOnly) {
                                        Spacer(Modifier.height(4.dp))
                                        PanelSubtitle("فرمت فایل صوتی")
                                        ChipRow(
                                            options = AudioOnlyFormat.entries.map { it to it.label },
                                            selected = audioFormat,
                                            onSelect = { audioFormat = it }
                                        )
                                        Hint(
                                            when (audioFormat) {
                                                AudioOnlyFormat.M4A ->
                                                    "فایل M4A با کدک AAC؛ مناسب همهٔ گوشی‌ها."
                                                AudioOnlyFormat.MP3 ->
                                                    "فایل MP3؛ سازگار با همهٔ پخش‌کننده‌ها."
                                                AudioOnlyFormat.WAV ->
                                                    "صدای بدون افت کیفیت؛ حجم فایل بیشتر است."
                                            }
                                        )
                                    }

                                    Spacer(Modifier.height(10.dp))
                                    PanelSubtitle(
                                        "زیر و بم صدا: ${faDigits(pitchSemitones.roundToInt().toString())} نیم‌پرده"
                                    )
                                    Slider(
                                        value = pitchSemitones,
                                        onValueChange = { pitchSemitones = it },
                                        valueRange = -12f..12f
                                    )
                                    if (pitchSemitones != 0f) {
                                        TextButton(onClick = { pitchSemitones = 0f }) {
                                            Text("بازگرداندن صدا به حالت عادی")
                                        }
                                    }
                                    Hint("صدای ضبط‌شده زیرتر یا بم‌تر می‌شود ولی سرعت و مدت ویدیو عوض نمی‌شود.")
                                    Hint("برای گذاشتن آهنگ روی ویدیو، از ابزار جداگانهٔ «آهنگ» استفاده کن.")
                                }

                                Tool.IMAGE -> {
                                    PanelTitle("عکس ابتدای ویدیو")
                                    Text(
                                        text = if (introImageUri == null) {
                                            "یک عکس انتخاب کن تا قبل از شروع ویدیو، به‌عنوان تصویر اول نمایش داده شود."
                                        } else {
                                            "عکس ابتدای ویدیو: $introImageTitle"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = {
                                            introImagePicker.launch(arrayOf("image/*"))
                                        }) {
                                            Text(if (introImageUri == null) "انتخاب عکس" else "تغییر عکس")
                                        }
                                        if (introImageUri != null) {
                                            TextButton(onClick = {
                                                introImageUri = null
                                                introImageTitle = ""
                                            }) { Text("حذف") }
                                        }
                                    }
                                    if (introImageUri != null) {
                                        Spacer(Modifier.height(6.dp))
                                        PanelSubtitle(
                                            "مدت نمایش عکس: ${faDigits(introSeconds.toString().take(4))} ثانیه"
                                        )
                                        Slider(
                                            value = introSeconds,
                                            onValueChange = { introSeconds = it },
                                            valueRange = 0.5f..5f
                                        )
                                        Hint("عکس با همان نسبت تصویر و فیلتر انتخابی برش می‌خورد و صدای ویدیو از بعد از آن شروع می‌شود.")
                                    }
                                    Hint("این عکس در خروجی، قبل از ویدیوی اصلی قرار می‌گیرد و در پیش‌نمایش هم ابتدای ویدیو دیده می‌شود.")
                                }

                                Tool.MUSIC -> {
                                    PanelTitle("آهنگ روی ویدیو")
                                    Text(
                                        text = if (bgMusicUri == null) {
                                            "از آهنگ‌های کتابخانهٔ پلیر انتخاب کن تا روی صدای ویدیو میکس شود."
                                        } else {
                                            "آهنگ انتخاب‌شده: $bgMusicTitle"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { showMusicPicker = true }) {
                                            Icon(
                                                imageVector = Icons.Filled.LibraryMusic,
                                                contentDescription = null
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(if (bgMusicUri == null) "انتخاب آهنگ از پلیر" else "تغییر آهنگ")
                                        }
                                        if (bgMusicUri != null) {
                                            TextButton(onClick = {
                                                bgMusicUri = null
                                                bgMusicTitle = ""
                                            }) { Text("حذف") }
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    TextButton(onClick = { musicPicker.launch(arrayOf("audio/*")) }) {
                                        Text("انتخاب فایل صوتی از حافظه")
                                    }
                                    if (bgMusicUri != null) {
                                        Spacer(Modifier.height(4.dp))
                                        PanelSubtitle(
                                            "بلندی موسیقی پس‌زمینه: ${faDigits((bgMusicVolume * 100).roundToInt().toString())}٪"
                                        )
                                        Slider(
                                            value = bgMusicVolume,
                                            onValueChange = { bgMusicVolume = it },
                                            valueRange = 0f..1.5f
                                        )
                                        SwitchRow(
                                            label = "تکرار آهنگ تا پایان ویدیو",
                                            checked = bgMusicLoop,
                                            icon = Icons.Filled.MusicNote,
                                            onCheckedChange = { bgMusicLoop = it }
                                        )
                                    }
                                    Hint("این بخش جدا از صدای خود ویدیو است؛ هر آهنگی از کتابخانهٔ پلیر را می‌توانی روی ویدیو بگذاری.")
                                }

                                Tool.APPEND -> {
                                    PanelTitle("چسباندن ویدیوی دوم")
                                    Text(
                                        text = if (appendUri == null) {
                                            "ویدیوی دیگری انتخاب کن تا بعد از این ویدیو پخش شود."
                                        } else {
                                            "بعد از این ویدیو: $appendTitle"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { appendPicker.launch(arrayOf("video/*")) }) {
                                            Text(if (appendUri == null) "انتخاب ویدیو" else "تغییر")
                                        }
                                        if (appendUri != null) {
                                            TextButton(onClick = {
                                                appendUri = null
                                                appendTitle = ""
                                            }) { Text("حذف") }
                                        }
                                    }
                                }

                                null -> Unit
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                }

                /* ---- bottom bar ---- */
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(top = 4.dp, bottom = 8.dp)
                ) {
                    if (status != null && !exporting) {
                        Text(
                            text = status,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }
                    Button(
                        onClick = { onExport(config) },
                        enabled = !exporting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Text(
                            text = if (audioOnly) {
                                "ساخت فایل صوتی (${audioFormat.label})"
                            } else {
                                "ذخیرهٔ ویدیوی ویرایش‌شده"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (audioOnly) {
                            "خروجی ${audioFormat.label} در پوشهٔ Music/Nava ذخیره می‌شود و فایل اصلی دست‌نخورده می‌ماند."
                        } else {
                            "خروجی ${outputFormat.label} در پوشهٔ Movies/Nava ذخیره می‌شود و ویدیوی اصلی تغییر نمی‌کند."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            /* ---- export overlay ---- */
            if (exporting) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.72f))
                        .safeDrawingPadding(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 40.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(progress = { progress })
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = if (audioOnly) {
                                "در حال ساخت فایل صوتی… ${(progress * 100).toInt()}٪"
                            } else {
                                "در حال ساخت ویدیو… ${(progress * 100).toInt()}٪"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "گوشی را روشن نگه دار؛ ساخت ویدیو ممکن است چند دقیقه طول بکشد.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        TextButton(onClick = onCancelExport) { Text("لغو") }
                    }
                }
            }
        }
    }

    if (showMusicPicker) {
        MusicPickerSheet(
            tracks = musicTracks,
            onDismiss = { showMusicPicker = false },
            onPick = { track ->
                bgMusicUri = track.uri
                bgMusicTitle = track.title
                showMusicPicker = false
            },
            onBrowse = {
                showMusicPicker = false
                musicPicker.launch(arrayOf("audio/*"))
            }
        )
    }

    if (doneUri != null) {
        AlertDialog(
            onDismissRequest = onDismissDone,
            title = { Text("آماده شد") },
            text = {
                Text(
                    if (doneIsAudio) "فایل صوتی ساخته و در پوشهٔ Music/Nava ذخیره شد."
                    else "ویدیوی ویرایش‌شده در پوشهٔ Movies/Nava ذخیره شد."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    activity.playResult(doneUri, doneIsAudio)
                    onDismissDone()
                }) { Text("پخش") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        activity.shareResult(
                            doneUri,
                            if (doneIsAudio) "audio/*" else "video/*"
                        )
                    }) { Text("هم‌رسانی") }
                    TextButton(onClick = onDismissDone) { Text("بستن") }
                }
            }
        )
    }
}

/* ======================== small pieces ======================== */

@Composable
private fun ToolCard(
    tool: Tool,
    selected: Boolean,
    changed: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    val background = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .height(56.dp)
            .clip(shape)
            .background(background)
            .border(
                width = if (changed && !selected) 1.dp else 0.dp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 6.dp)
    ) {
        Icon(
            imageVector = tool.icon,
            contentDescription = null,
            tint = if (selected) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.primary
            },
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = tool.label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    icon: ImageVector? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 6.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun PanelTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface
    )
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun PanelSubtitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(4.dp))
}

@Composable
private fun Hint(text: String) {
    Spacer(Modifier.height(8.dp))
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChipRow(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEach { (value, label) ->
            FilterChip(
                selected = selected == value,
                onClick = { onSelect(value) },
                label = { Text(label) }
            )
        }
    }
}

/**
 * A caption or sticker drawn over the video preview. It can be dragged with
 * the finger; the position is stored as 0..1 fractions of the frame so the
 * export puts the text at exactly the same place.
 */
@Composable
private fun DraggableOverlay(
    text: String,
    color: Color,
    scale: Float,
    x: Float,
    y: Float,
    frameWidth: Dp,
    frameHeight: Dp,
    onMove: (Float, Float) -> Unit,
    placeholder: Boolean = false,
    draggable: Boolean = true
) {
    val density = LocalDensity.current
    val frameW = with(density) { frameWidth.toPx() }.coerceAtLeast(1f)
    val frameH = with(density) { frameHeight.toPx() }.coerceAtLeast(1f)
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    val currentX by rememberUpdatedState(x)
    val currentY by rememberUpdatedState(y)
    val currentOnMove by rememberUpdatedState(onMove)

    val sizeDp = (frameHeight * 0.06f * scale).coerceAtMost(frameHeight * 0.30f)
    val fontSize = with(density) { sizeDp.toSp() }

    Box(modifier = Modifier.fillMaxSize()) {
        Text(
            text = text,
            color = color,
            fontSize = fontSize,
            fontWeight = if (placeholder) FontWeight.Normal else FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleMedium.copy(
                shadow = Shadow(
                    color = Color.Black.copy(alpha = 0.9f),
                    offset = Offset(0f, 2f),
                    blurRadius = 6f
                )
            ),
            modifier = Modifier
                .align(Alignment.TopStart)
                .onSizeChanged { boxSize = it }
                .offset {
                    val maxX = (frameW - boxSize.width).coerceAtLeast(0f)
                    val maxY = (frameH - boxSize.height).coerceAtLeast(0f)
                    IntOffset(
                        (x * frameW - boxSize.width / 2f).roundToInt()
                            .coerceIn(0, maxX.roundToInt()),
                        (y * frameH - boxSize.height / 2f).roundToInt()
                            .coerceIn(0, maxY.roundToInt())
                    )
                }
                .then(
                    if (draggable) {
                        Modifier.pointerInput(frameW, frameH) {
                            detectDragGestures { change, drag ->
                                change.consume()
                                currentOnMove(
                                    (currentX + drag.x / frameW).coerceIn(0.05f, 0.95f),
                                    (currentY + drag.y / frameH).coerceIn(0.05f, 0.95f)
                                )
                            }
                        }
                    } else {
                        Modifier
                    }
                )
                .widthIn(max = frameWidth)
                .padding(horizontal = 4.dp, vertical = 2.dp)
                .then(
                    if (placeholder) {
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black.copy(alpha = 0.45f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    } else {
                        Modifier
                    }
                )
        )
    }
}

/** Bottom sheet with every song of the player library, for background music. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MusicPickerSheet(
    tracks: List<AudioTrack>,
    onDismiss: () -> Unit,
    onPick: (AudioTrack) -> Unit,
    onBrowse: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    val filtered = remember(tracks, query) {
        if (query.isBlank()) {
            tracks
        } else {
            tracks.filter { track ->
                track.title.contains(query, ignoreCase = true) ||
                    track.artist.contains(query, ignoreCase = true) ||
                    track.album.contains(query, ignoreCase = true)
            }
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            Text(
                text = "انتخاب آهنگ از پلیر",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("جست‌وجوی آهنگ، خواننده یا آلبوم") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            )
            TextButton(
                onClick = onBrowse,
                modifier = Modifier.padding(horizontal = 8.dp)
            ) {
                Text("انتخاب فایل صوتی از حافظه")
            }
            if (filtered.isEmpty()) {
                Text(
                    text = if (tracks.isEmpty()) {
                        "آهنگی در کتابخانه پیدا نشد. اول کتابخانه را اسکن کن یا از حافظه انتخاب کن."
                    } else {
                        "آهنگی با این نام پیدا نشد."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)
                )
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                    items(filtered, key = { it.id }) { track ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick(track) }
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${track.artist.ifBlank { "ناشناس" }} · ${formatDuration(track.durationMs)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun audioOutputFormat(format: AudioOnlyFormat): OutputFormat = when (format) {
    AudioOnlyFormat.M4A -> OutputFormat.M4A
    AudioOnlyFormat.MP3 -> OutputFormat.MP3
    AudioOnlyFormat.WAV -> OutputFormat.WAV
}

private fun queryName(context: Context, uri: Uri): String {
    return runCatching {
        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val index = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && c.moveToFirst()) c.getString(index) else null
        }
    }.getOrNull()?.substringBeforeLast('.') ?: "ویدیوی دوم"
}

/**
 * Decodes an image at most [maxSide] pixels wide/tall. A full-resolution photo
 * can take hundreds of megabytes in memory and close the app, so the bounds
 * are read first with inSampleSize.
 */
private fun decodeSampledBitmap(context: Context, uri: Uri, maxSide: Int): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, bounds)
    }
    val width = bounds.outWidth
    val height = bounds.outHeight
    if (width <= 0 || height <= 0) return@runCatching null
    var sample = 1
    while (width / (sample * 2) >= maxSide || height / (sample * 2) >= maxSide) {
        sample *= 2
    }
    val options = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, options)
    }
}.getOrNull()
